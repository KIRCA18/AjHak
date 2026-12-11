package mk.ajhak.zdravje.alerts;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.UUID;

/** Shared time/id helpers: ISO-8601 with the Europe/Skopje offset, short ids. */
public final class AlertTimes {
    public static final ZoneId ZONE = ZoneId.of("Europe/Skopje");
    private static final DateTimeFormatter ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX");
    private static final DateTimeFormatter HUMAN = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private AlertTimes() {}

    public static String format(Instant instant) {
        return ZonedDateTime.ofInstant(instant, ZONE).format(ISO);
    }

    public static String now() {
        return format(Instant.now());
    }

    /** "11.12.2026 10:15" for summaries; returns the input unchanged if it is not ISO. */
    public static String human(String iso) {
        if (iso == null) return "";
        try {
            return ZonedDateTime.parse(iso).withZoneSameInstant(ZONE).format(HUMAN);
        } catch (RuntimeException e) {
            return iso;
        }
    }

    /** "a-1b2c3d4e5f" style id. */
    public static String shortId(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);
    }
}
