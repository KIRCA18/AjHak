package mk.ajhak.zdravje.ai.llm;

/** Best-effort cleanup for "answer with a JSON object" outputs. */
final class JsonText {
    private JsonText() {}

    /** Strips ```json fences and surrounding prose, keeping the outermost {...} if present. */
    static String clean(String text) {
        if (text == null) return "";
        String t = text.strip();
        if (t.startsWith("```")) {
            int nl = t.indexOf('\n');
            t = nl >= 0 ? t.substring(nl + 1) : t.substring(3);
            if (t.endsWith("```")) t = t.substring(0, t.length() - 3);
            t = t.strip();
        }
        int s = t.indexOf('{');
        int e = t.lastIndexOf('}');
        if (s >= 0 && e > s && (s > 0 || e < t.length() - 1)) t = t.substring(s, e + 1);
        return t;
    }
}
