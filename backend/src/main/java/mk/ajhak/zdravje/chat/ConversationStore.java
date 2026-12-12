package mk.ajhak.zdravje.chat;

import java.util.List;
import java.util.Optional;

import mk.ajhak.zdravje.api.ChatAnswer;

/** Durable conversations (the server owns the transcript; the browser only caches it). */
public interface ConversationStore {

    /** One turn: the question and the answer the patient was shown. {@code answer} may be null for old rows. */
    record Turn(String question, String text, ChatAnswer answer, String ts) {}

    record Summary(String id, String title, String updatedAt, int turns) {}

    record Conversation(String id, String title, String updatedAt, List<Turn> turns) {}

    /** The newest {@code maxTurns} turns, oldest first. Empty when the conversation is unknown. */
    List<Turn> recent(String conversationId, int maxTurns);

    void append(String conversationId, String question, String text, ChatAnswer answer);

    /** Newest first. */
    List<Summary> list(int limit);

    Optional<Conversation> get(String conversationId);

    boolean delete(String conversationId);

    void clear();
}
