package mk.ajhak.zdravje.chat;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import mk.ajhak.zdravje.ai.LlmMessage;
import mk.ajhak.zdravje.api.ChatAnswer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The model's conversation context. The {@link ConversationStore} (Postgres) is the source of truth and is read on every
 * request, so context survives restarts, redeploys and several replicas. An in-process copy of the last turns is kept
 * only as the fallback for when the database is unreachable: the demo must never die.
 *
 * <p>Context rules: at most {@code maxTurns} turns, and at most {@link #MAX_HISTORY_CHARS} characters of them (oldest
 * dropped first, the newest turn always kept). History gives continuity only; record facts and document excerpts are
 * rebuilt fresh for every question and never come from history.
 */
public class ConversationMemory {

    private static final Logger log = LoggerFactory.getLogger(ConversationMemory.class);
    private static final int MAX_CONVERSATIONS = 500;
    static final int MAX_HISTORY_CHARS = 8000;
    private static final Pattern VALID_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

    private final int maxTurns;
    private final ConversationStore store;
    private final Map<String, Deque<LlmMessage>> cache = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Deque<LlmMessage>> eldest) {
            return size() > MAX_CONVERSATIONS;
        }
    };

    public ConversationMemory(int maxTurns) {
        this(maxTurns, null);
    }

    /** {@code store} may be null (no database: in-process memory only). */
    public ConversationMemory(int maxTurns, ConversationStore store) {
        this.maxTurns = Math.max(0, maxTurns);
        this.store = store;
    }

    /** Conversation ids are opaque tokens; anything else from a client is not used as a key. */
    public static boolean validId(String id) {
        return id != null && VALID_ID.matcher(id).matches();
    }

    public List<LlmMessage> history(String conversationId) {
        if (maxTurns == 0 || !validId(conversationId)) return List.of();
        if (store != null) {
            try {
                List<LlmMessage> msgs = new ArrayList<>();
                for (ConversationStore.Turn t : store.recent(conversationId, maxTurns)) {
                    msgs.add(LlmMessage.user(t.question()));
                    msgs.add(LlmMessage.assistant(t.text()));
                }
                return budget(msgs);
            } catch (RuntimeException e) {
                log.warn("Conversation store unavailable, using in-process history: {}", e.toString());
            }
        }
        synchronized (cache) {
            Deque<LlmMessage> d = cache.get(conversationId);
            return d == null ? List.of() : budget(new ArrayList<>(d));
        }
    }

    public void append(String conversationId, String question, String text) {
        append(conversationId, question, text, null);
    }

    public void append(String conversationId, String question, String text, ChatAnswer answer) {
        if (maxTurns == 0 || !validId(conversationId) || question == null || text == null) return;
        synchronized (cache) {
            Deque<LlmMessage> d = cache.computeIfAbsent(conversationId, k -> new ArrayDeque<>());
            d.addLast(LlmMessage.user(question));
            d.addLast(LlmMessage.assistant(text));
            while (d.size() > maxTurns * 2) d.removeFirst();
        }
        if (store != null) {
            try {
                store.append(conversationId, question, text, answer);
            } catch (RuntimeException e) {
                log.warn("Could not save the conversation turn (kept in process only): {}", e.toString());
            }
        }
    }

    public ConversationStore store() {
        return store;
    }

    public void forget(String conversationId) {
        synchronized (cache) {
            cache.remove(conversationId);
        }
        if (store != null) {
            try {
                store.delete(conversationId);
            } catch (RuntimeException e) {
                log.warn("Could not delete the stored conversation: {}", e.toString());
            }
        }
    }

    public void clear() {
        synchronized (cache) {
            cache.clear();
        }
        if (store != null) {
            try {
                store.clear();
            } catch (RuntimeException e) {
                log.warn("Could not clear stored conversations: {}", e.toString());
            }
        }
    }

    /** Keeps whole user+assistant pairs, newest first, within the character budget (the newest pair always stays). */
    static List<LlmMessage> budget(List<LlmMessage> msgs) {
        int total = 0;
        int start = msgs.size();
        for (int i = msgs.size() - 2; i >= 0; i -= 2) {
            int pair = len(msgs.get(i)) + len(msgs.get(i + 1));
            if (start < msgs.size() && total + pair > MAX_HISTORY_CHARS) break;
            total += pair;
            start = i;
        }
        return List.copyOf(msgs.subList(start, msgs.size()));
    }

    private static int len(LlmMessage m) {
        return m.content() == null ? 0 : m.content().length();
    }
}
