package mk.ajhak.zdravje.api;

/** Where a deterministic finding comes from: an external dataset entry (DDInter, openFDA label, AwareDX, FDA notice). */
public record Source(String dataset, String ref, String url, String quote) {}
