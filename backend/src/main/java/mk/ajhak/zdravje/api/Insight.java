package mk.ajhak.zdravje.api;

import java.util.List;

public record Insight(String id, String kind, String createdAt, String text, GlucoseReading reading,
                      List<String> usedFactIds, String provider) {}
