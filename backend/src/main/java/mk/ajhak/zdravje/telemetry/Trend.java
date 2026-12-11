package mk.ajhak.zdravje.telemetry;

/** CGM trend arrow from the slope of the last 3 readings (mmol/L per minute, Dexcom-like thresholds). */
public final class Trend {
    public static final double FAST = 0.11;   // ≈ 2 mg/dL/min
    public static final double SLOW = 0.06;   // ≈ 1 mg/dL/min

    private Trend() {}

    /** @param values chronological values, 5 minutes apart; uses the last 3 (or fewer). */
    public static String of(double[] values, double minutesBetween) {
        if (values == null || values.length < 2) return "flat";
        int n = Math.min(3, values.length);
        double first = values[values.length - n];
        double last = values[values.length - 1];
        double slope = (last - first) / ((n - 1) * minutesBetween);
        return fromSlope(slope);
    }

    public static String fromSlope(double mmolPerMin) {
        if (mmolPerMin >= FAST) return "rising_fast";
        if (mmolPerMin >= SLOW) return "rising";
        if (mmolPerMin <= -FAST) return "falling_fast";
        if (mmolPerMin <= -SLOW) return "falling";
        return "flat";
    }

    public static String label(String trend) {
        return switch (trend == null ? "flat" : trend) {
            case "rising_fast" -> "брзо расте";
            case "rising" -> "расте";
            case "falling" -> "опаѓа";
            case "falling_fast" -> "брзо опаѓа";
            default -> "стабилен";
        };
    }
}
