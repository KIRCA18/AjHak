package mk.ajhak.zdravje.api;

import java.util.List;

public record Brief(String id, String kind, String generatedAt, String periodFrom, String periodTo, String narrative,
                    Stats stats, List<String> symptoms, List<String> questionsForDoctor, List<Citation> citations,
                    String provider) {
    public record Stats(GlucoseStats glucose, BpStats bp, WeightStats weight) {}
    public record GlucoseStats(double avg, double min, double max, double timeInRangePct, int hypoEvents, int hyperEvents) {}
    public record BpStats(Double avgSystolic, Double avgDiastolic) {}
    public record WeightStats(Double first, Double last, Double deltaKg) {}
}
