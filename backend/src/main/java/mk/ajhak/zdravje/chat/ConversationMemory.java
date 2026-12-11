package mk.ajhak.zdravje.chat;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import mk.ajhak.zdravje.ai.LlmMessage;

/** In-memory conversation history: last N turns (user + assistant) per conversation id. */
public class ConversationMemory {

    private static final int MAX_CONVERSATIONS = 500;

    private final int maxTurns;
    private final Map<String, Deque<LlmMessage>> conversations = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Deque<LlmMessage>> eldest) {
            return size() > MAX_CONVERSATIONS;
        }
    };

    public ConversationMemory(int maxTurns) {
        this.maxTurns = Math.max(0, maxTurns);
    }

    public synchronized List<LlmMessage> history(String conversationId) {
        Deque<LlmMessage> d = conversations.get(conversationId);
        return d == null ? List.of() : new ArrayList<>(d);
    }

    public synchronized void append(String conversationId, String user, String assistant) {
        if (maxTurns == 0 || conversationId == null) return;
        Deque<LlmMessage> d = conversations.computeIfAbsent(conversationId, k -> new ArrayDeque<>());
        d.addLast(LlmMessage.user(user));
        d.addLast(LlmMessage.assistant(assistant));
        while (d.size() > maxTurns * 2) d.removeFirst();
    }

    public synchronized void clear() {
        conversations.clear();
    }
}
