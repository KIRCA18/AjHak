import { Fragment, type ReactNode } from 'react'
import ReactMarkdown from 'react-markdown'
import remarkGfm from 'remark-gfm'
import type { Citation } from '../../api/types'
import { InlineStamp } from './Stamp'

const TAG = /\[((?:D|U)\d+)\]/g

/** Replaces [D4] tags inside string children with inline stamps. */
function stampify(children: ReactNode, cites: Map<string, Citation>, onOpen?: (id: string) => void): ReactNode {
  const walk = (node: ReactNode, key: number): ReactNode => {
    if (typeof node !== 'string') return node
    const parts: ReactNode[] = []
    let last = 0
    for (const m of node.matchAll(TAG)) {
      if (m.index! > last) parts.push(node.slice(last, m.index))
      parts.push(<InlineStamp key={`${key}-${m.index}`} docId={m[1]} citation={cites.get(m[1])} onOpen={onOpen} />)
      last = m.index! + m[0].length
    }
    if (!parts.length) return node
    if (last < node.length) parts.push(node.slice(last))
    return <Fragment key={key}>{parts}</Fragment>
  }
  return Array.isArray(children) ? children.map(walk) : walk(children, 0)
}

/** Assistant answer in the serif "explanation voice", with citation stamps. */
export function AnswerMarkdown({ text, citations = [], onOpenDoc, className = '' }: {
  text: string; citations?: Citation[]; onOpenDoc?: (docId: string) => void; className?: string
}) {
  const cites = new Map(citations.map(c => [c.docId, c]))
  const s = (c: ReactNode) => stampify(c, cites, onOpenDoc)
  return (
    <div className={`prose-answer ${className}`}>
      <ReactMarkdown
        remarkPlugins={[remarkGfm]}
        components={{
          p: ({ children }) => <p>{s(children)}</p>,
          li: ({ children }) => <li>{s(children)}</li>,
          strong: ({ children }) => <strong>{s(children)}</strong>,
          em: ({ children }) => <em>{s(children)}</em>,
          td: ({ children }) => <td className="border-b border-rule px-2 py-1">{s(children)}</td>,
          th: ({ children }) => <th className="border-b border-rule px-2 py-1 text-left font-sans font-semibold">{children}</th>,
          a: ({ children, href }) => <a href={href} className="text-stamp underline" target="_blank" rel="noreferrer">{children}</a>,
        }}
      >
        {text}
      </ReactMarkdown>
    </div>
  )
}
