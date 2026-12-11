package mk.ajhak.zdravje.telemetry;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Locale;

/** Time + number formatting shared by telemetry, journal and briefs (Europe/Skopje, ISO-8601 with offset). */
public final class SkopjeTime {
    public static final ZoneId ZONE = ZoneId.of("Europe/Skopje");
    private static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");

    private SkopjeTime() {}

    public static String format(Instant instant) {
        return ISO.format(instant.atZone(ZONE).truncatedTo(ChronoUnit.SECONDS));
    }

    public static String hhmm(Instant instant) {
        return HM.format(instant.atZone(ZONE));
    }

    public static ZonedDateTime zoned(Instant instant) {
        return instant.atZone(ZONE);
    }

    /** Lenient: "2026-12-11T10:15:00+01:00", "2026-12-11T10:15:00", "2026-12-11". */
    public static Instant parse(String s) {
        if (s == null || s.isBlank()) throw new IllegalArgumentException("empty timestamp");
        String t = s.trim();
        try {
            return OffsetDateTime.parse(t).toInstant();
        } catch (Exception ignored) { }
        try {
            return Instant.parse(t);
        } catch (Exception ignored) { }
        try {
            return LocalDateTime.parse(t).atZone(ZONE).toInstant();
        } catch (Exception ignored) { }
        return LocalDate.parse(t).atTime(LocalTime.NOON).atZone(ZONE).toInstant();
    }

    /** 15.8 → "15,8" (Macedonian decimal comma). */
    public static String mk(double v) {
        return String.format(Locale.ROOT, "%.1f", v).replace('.', ',');
    }

    public static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }

    /** утро / претпладне / попладне / вечер / ноќ. */
    public static String partOfDay(Instant instant) {
        int h = instant.atZone(ZONE).getHour();
        if (h >= 5 && h < 10) return "утро";
        if (h >= 10 && h < 12) return "претпладне";
        if (h >= 12 && h < 17) return "попладне";
        if (h >= 17 && h < 22) return "вечер";
        return "ноќ";
    }
}
