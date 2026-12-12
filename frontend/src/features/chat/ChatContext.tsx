import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from 'react'
import { api, streamChat } from '../../api/client'
import type { ChatAnswer, ChatMeta, Citation, DrugCheckResult, EmergencyPayload, Insight, StoredConversation, ValidationReport } from '../../api/types'
import { useLive } from '../../lib/useLive'
import { useEmergency } from '../emergency/EmergencyContext'

export interface UserMsg { kind: 'user'; id: string; text: string }
export interface AssistantMsg {
  kind: 'assistant'; id: string; prompt: string
  status: 'thinking' | 'streaming' | 'done' | 'error'
  text: string; citations: Citation[]; usedFactIds: string[]
  drugCheck: DrugCheckResult | null; validation: ValidationReport | null; emergency: EmergencyPayload | null
  meta: ChatMeta | null; final: ChatAnswer | null; error: string | null
}
export interface InsightMsg { kind: 'insight'; id: string; insight: Insight }
export type ChatMsg = UserMsg | AssistantMsg | InsightMsg

/**
 * One past or current conversation. The server owns the transcript (`serverId`) and builds the model's context from it;
 * this browser keeps a display copy so the list and the last answers show instantly and offline.
 */
export interface Conversation { id: string; title: string; updatedAt: number; serverId?: string; messages: ChatMsg[] }

interface ChatApi {
  messages: ChatMsg[]
  busy: boolean
  send: (text: string) => void
  retry: (assistantId: string) => void
  /** Facts used by the latest answer or insight: drives the stitched memory rail. */
  activeFactIds: string[]
  /** Changes whenever a new answer lands, so the stitch animation replays. */
  activeKey: string | null
  /** Conversations with at least one question, newest first. */
  conversations: Conversation[]
  currentId: string
  newConversation: () => void
  openConversation: (id: string) => void
  /** Forget every saved conversation in this browser and start a new one. */
  clearHistory: () => void
}

const Ctx = createContext<ChatApi | null>(null)
let seq = 0
const nid = (p: string) => `${p}-${Date.now().toString(36)}-${(seq++).toString(36)}`

const STORE = 'vz.chat.v1'
const MAX_SAVED = 30

/** An answer cut off by a reload or a switch is shown as interrupted, with the retry button. */
function settle(list: ChatMsg[]): ChatMsg[] {
  return list.map(m => m.kind === 'assistant' && (m.status === 'thinking' || m.status === 'streaming')
    ? { ...m, status: m.text ? 'done' : 'error', error: m.text ? null : 'Одговорот беше прекинат.' }
    : m)
}

function loadSaved(): Conversation[] {
  try {
    const raw = localStorage.getItem(STORE)
    const list = raw ? (JSON.parse(raw) as Conversation[]) : []
    return Array.isArray(list) ? list.map(c => ({ ...c, messages: settle(c.messages) })) : []
  } catch { return [] }
}

const titleOf = (list: ChatMsg[]) => {
  const first = list.find((m): m is UserMsg => m.kind === 'user')?.text ?? ''
  return first.length > 60 ? `${first.slice(0, 57).trimEnd()}…` : first
}

/** Rebuilds the chat from the server's transcript (another device, or a browser whose copy was cleared). */
function fromServer(conv: StoredConversation): ChatMsg[] {
  const out: ChatMsg[] = []
  for (const t of conv.turns) {
    const a = t.answer
    out.push({ kind: 'user', id: nid('u'), text: t.question })
    out.push({
      ...blankAnswer(nid('a'), t.question), status: 'done', text: t.text, final: a,
      citations: a?.citations ?? [], usedFactIds: a?.usedFactIds ?? [], drugCheck: a?.drugCheck ?? null,
      validation: a?.validation ?? null, emergency: a?.emergency ?? null,
      meta: a ? { conversationId: conv.id, messageId: a.messageId, mode: a.mode, provider: a.provider, model: a.model, intent: 'general' } : null,
    })
  }
  return out
}

const blankAnswer = (id: string, prompt: string): AssistantMsg => ({
  kind: 'assistant', id, prompt, status: 'thinking', text: '', citations: [], usedFactIds: [],
  drugCheck: null, validation: null, emergency: null, meta: null, final: null, error: null,
})

export function ChatProvider({ children }: { children: ReactNode }) {
  const [messages, setMessages] = useState<ChatMsg[]>([])
  const [busy, setBusy] = useState(false)
  const [saved, setSaved] = useState<Conversation[]>(loadSaved)
  const [currentId, setCurrentId] = useState(() => nid('c'))
  const touched = useRef(0)
  const conversationId = useRef<string | undefined>(undefined)
  const abort = useRef<AbortController | null>(null)
  /** Bumped on every send/switch, so a late server load never overwrites a newer state. */
  const epoch = useRef(0)
  const { raise } = useEmergency()

  // Conversations stored on the server but not in this browser (another device, cleared storage) join the list.
  useEffect(() => {
    let live = true
    api.conversations().then(list => {
      if (!live || !list.length) return
      setSaved(prev => {
        const known = new Set(prev.map(c => c.serverId).filter(Boolean))
        const added: Conversation[] = list.filter(s => !known.has(s.id)).map(s => ({
          id: `srv-${s.id}`, title: s.title, updatedAt: Date.parse(s.updatedAt) || Date.now(), serverId: s.id, messages: [],
        }))
        return added.length ? [...prev, ...added].sort((a, b) => b.updatedAt - a.updatedAt).slice(0, MAX_SAVED) : prev
      })
    }).catch(() => { /* offline or no database: the browser copy is enough */ })
    return () => { live = false }
  }, [])

  const patch = useCallback((id: string, p: Partial<AssistantMsg> | ((m: AssistantMsg) => Partial<AssistantMsg>)) => {
    setMessages(list => list.map(m => m.kind === 'assistant' && m.id === id ? { ...m, ...(typeof p === 'function' ? p(m) : p) } : m))
  }, [])

  const run = useCallback(async (id: string, prompt: string) => {
    abort.current?.abort()
    const ctrl = new AbortController()
    abort.current = ctrl
    setBusy(true)
    let gotFinal = false, gotError = false, gotText = false
    try {
      await streamChat({ message: prompt, conversationId: conversationId.current, mode: 'grounded' }, {
        onMeta: m => { conversationId.current = m.conversationId; patch(id, { meta: m }) },
        onEmergency: e => { patch(id, { emergency: e }); raise(e) },
        onDrugCheck: d => patch(id, { drugCheck: d }),
        onCitations: c => patch(id, { citations: c }),
        onToken: t => { gotText = true; patch(id, m => ({ status: 'streaming', text: m.text + t })) },
        onValidation: v => patch(id, { validation: v }),
        onFinal: a => {
          gotFinal = true
          if (a.conversationId) conversationId.current = a.conversationId
          patch(id, m => ({
            status: 'done', final: a, text: a.text, citations: a.citations ?? [], usedFactIds: a.usedFactIds ?? [],
            drugCheck: a.drugCheck ?? m.drugCheck, validation: a.validation ?? m.validation, emergency: a.emergency ?? m.emergency,
          }))
        },
        onError: msg => { gotError = true; patch(id, { status: 'error', error: msg }) },
      }, ctrl.signal)
      if (!gotFinal && !gotError) {
        patch(id, gotText ? { status: 'done' } : { status: 'error', error: 'Не добив одговор од асистентот.' })
      }
    } catch (e) {
      if (ctrl.signal.aborted) return
      patch(id, { status: 'error', error: e instanceof Error && e.message && !/fetch/i.test(e.message) ? e.message : 'Не можам да се поврзам со асистентот. Проверете ја врската.' })
    } finally {
      if (abort.current === ctrl) { abort.current = null; setBusy(false) }
    }
  }, [patch, raise])

  const send = useCallback((text: string) => {
    const t = text.trim()
    if (!t || abort.current) return
    const aid = nid('a')
    epoch.current++
    touched.current = Date.now()
    setMessages(list => [...list, { kind: 'user', id: nid('u'), text: t }, blankAnswer(aid, t)])
    void run(aid, t)
  }, [run])

  const latest = useRef(messages)
  latest.current = messages
  const retry = useCallback((aid: string) => {
    if (abort.current) return
    const m = latest.current.find((x): x is AssistantMsg => x.kind === 'assistant' && x.id === aid)
    if (!m) return
    patch(aid, blankAnswer(aid, m.prompt))
    void run(aid, m.prompt)
  }, [patch, run])

  useLive('insight', (i: Insight) => {
    setMessages(list => list.some(m => m.kind === 'insight' && m.insight.id === i.id) ? list : [...list, { kind: 'insight', id: nid('i'), insight: i }])
  })
  useLive('reset', () => {
    abort.current?.abort(); abort.current = null
    conversationId.current = undefined
    setBusy(false)
    setMessages([])
    setSaved([])
    setCurrentId(nid('c'))
  })

  // Keep the current conversation in the saved list once it has a question.
  useEffect(() => {
    if (!messages.some(m => m.kind === 'user')) return
    setSaved(list => {
      const prev = list.find(c => c.id === currentId)
      const conv: Conversation = {
        id: currentId, title: titleOf(messages), messages, serverId: conversationId.current,
        updatedAt: touched.current || prev?.updatedAt || Date.now(),
      }
      return [conv, ...list.filter(c => c.id !== currentId)].sort((a, b) => b.updatedAt - a.updatedAt).slice(0, MAX_SAVED)
    })
  }, [messages, currentId])

  // Write to the browser at most twice a second, so streaming tokens don't hammer storage.
  useEffect(() => {
    const t = setTimeout(() => {
      try { localStorage.setItem(STORE, JSON.stringify(saved)) } catch { /* storage full or blocked: history stays in memory */ }
    }, 500)
    return () => clearTimeout(t)
  }, [saved])

  const stop = () => { abort.current?.abort(); abort.current = null; setBusy(false) }
  const newConversation = useCallback(() => {
    stop()
    conversationId.current = undefined
    touched.current = 0
    setMessages(list => (list.some(m => m.kind === 'user') ? [] : list))
    setCurrentId(nid('c'))
  }, [])
  const clearHistory = useCallback(() => {
    stop()
    epoch.current++
    api.clearConversations().catch(() => { /* server copy is cleared by the next demo reset */ })
    conversationId.current = undefined
    touched.current = 0
    setMessages([])
    setSaved([])
    setCurrentId(nid('c'))
  }, [])
  const openConversation = useCallback((id: string) => {
    const c = saved.find(x => x.id === id)
    if (!c || id === currentId) return
    stop()
    const my = ++epoch.current
    conversationId.current = c.serverId
    touched.current = 0
    setCurrentId(c.id)
    setMessages(settle(c.messages))
    if (!c.serverId) return
    // the server's transcript wins when it has more turns than this browser's copy
    const localTurns = c.messages.filter(m => m.kind === 'user').length
    api.conversation(c.serverId).then(conv => {
      if (epoch.current === my && conv.turns.length > localTurns) setMessages(fromServer(conv))
    }).catch(() => { /* keep the browser copy */ })
  }, [saved, currentId])
  useEffect(() => () => abort.current?.abort(), [])

  const { activeFactIds, activeKey } = useMemo(() => {
    for (let i = messages.length - 1; i >= 0; i--) {
      const m = messages[i]
      if (m.kind === 'insight') return { activeFactIds: m.insight.usedFactIds ?? [], activeKey: m.id }
      if (m.kind === 'assistant' && m.status === 'done') return { activeFactIds: m.usedFactIds, activeKey: m.id }
    }
    return { activeFactIds: [] as string[], activeKey: null }
  }, [messages])

  const value = useMemo(() => ({
    messages, busy, send, retry, activeFactIds, activeKey, conversations: saved, currentId, newConversation, openConversation, clearHistory,
  }), [messages, busy, send, retry, activeFactIds, activeKey, saved, currentId, newConversation, openConversation, clearHistory])
  return <Ctx.Provider value={value}>{children}</Ctx.Provider>
}

export function useChat(): ChatApi {
  const v = useContext(Ctx)
  if (!v) throw new Error('useChat outside ChatProvider')
  return v
}
