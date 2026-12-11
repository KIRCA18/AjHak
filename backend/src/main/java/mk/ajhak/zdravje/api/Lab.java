package mk.ajhak.zdravje.api;

public record Lab(String code, String name, double value, String unit, String refRange,
                  String flag, String date, String sourceDocId) {}
