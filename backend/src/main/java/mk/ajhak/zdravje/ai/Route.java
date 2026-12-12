package mk.ajhak.zdravje.ai;

/** Per-task model routes. Each maps to a named provider in application.yml (ai.routes.*), switchable at runtime. */
public enum Route {
    CHAT("chat"), BASELINE("baseline"), INTENT("intent"), BRIEF("brief"), INSIGHT("insight"), OCR("ocr"), DEVICE("device");

    private final String key;
    Route(String key) { this.key = key; }
    public String key() { return key; }

    public static Route fromKey(String key) {
        for (Route r : values()) if (r.key.equalsIgnoreCase(key)) return r;
        throw new IllegalArgumentException("Unknown route: " + key);
    }
}
