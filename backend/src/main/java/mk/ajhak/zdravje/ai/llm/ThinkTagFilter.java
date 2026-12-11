package mk.ajhak.zdravje.ai.llm;

/**
 * Removes {@code <think>…</think>} reasoning blocks from model output, also when tags are split across
 * stream chunks (text that could be the start of a tag is held back until the next chunk decides).
 * Leading whitespace before the first visible character is dropped. Not thread-safe: one instance per response.
 */
public final class ThinkTagFilter {
    static final String OPEN = "<think>";
    static final String CLOSE = "</think>";

    private final StringBuilder buf = new StringBuilder();
    private boolean inThink;
    private boolean emittedAny;

    /** Feeds a chunk; returns the text that is now safe to show (may be empty). */
    public String feed(String chunk) {
        if (chunk != null) buf.append(chunk);
        return drain(false);
    }

    /** End of stream: returns any held-back visible text. An unclosed think block is discarded. */
    public String finish() {
        return drain(true);
    }

    /** One-shot strip for complete texts. An orphan {@code </think>} drops everything before it. */
    public static String strip(String text) {
        if (text == null) return "";
        String t = text;
        int close = t.indexOf(CLOSE);
        int open = t.indexOf(OPEN);
        if (close >= 0 && (open < 0 || close < open)) t = t.substring(close + CLOSE.length());
        ThinkTagFilter f = new ThinkTagFilter();
        return (f.feed(t) + f.finish()).strip();
    }

    private String drain(boolean end) {
        StringBuilder out = new StringBuilder();
        while (true) {
            if (inThink) {
                int i = buf.indexOf(CLOSE);
                if (i < 0) {
                    int keep = end ? 0 : Math.min(buf.length(), CLOSE.length() - 1);
                    buf.delete(0, buf.length() - keep);
                    break;
                }
                buf.delete(0, i + CLOSE.length());
                inThink = false;
                continue;
            }
            int open = buf.indexOf(OPEN);
            int close = buf.indexOf(CLOSE);
            if (close >= 0 && (open < 0 || close < open)) { // orphan closing tag: drop the tag itself
                out.append(buf, 0, close);
                buf.delete(0, close + CLOSE.length());
                continue;
            }
            if (open >= 0) {
                out.append(buf, 0, open);
                buf.delete(0, open + OPEN.length());
                inThink = true;
                continue;
            }
            int hold = end ? 0 : partialTagSuffix();
            out.append(buf, 0, buf.length() - hold);
            buf.delete(0, buf.length() - hold);
            break;
        }
        String s = out.toString();
        if (!emittedAny) {
            s = s.stripLeading();
            if (!s.isEmpty()) emittedAny = true;
        }
        return s;
    }

    /** Length of the longest buffer suffix that is a proper prefix of OPEN or CLOSE. */
    private int partialTagSuffix() {
        int max = Math.min(buf.length(), CLOSE.length() - 1);
        for (int len = max; len > 0; len--) {
            String suffix = buf.substring(buf.length() - len);
            if (OPEN.startsWith(suffix) || CLOSE.startsWith(suffix)) return len;
        }
        return 0;
    }
}
