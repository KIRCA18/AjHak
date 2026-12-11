package mk.ajhak.zdravje.brief;

import mk.ajhak.zdravje.api.Brief;
import mk.ajhak.zdravje.api.Fact;
import mk.ajhak.zdravje.api.Lab;
import mk.ajhak.zdravje.telemetry.SkopjeTime;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Rule-based questions the patient can ask the doctor. Phrased as questions, never as advice.
 * Also records which documents the questions rely on (for the brief's citations).
 */
public final class BriefQuestions {
    public static final int MAX = 6;

    public record Input(Brief.Stats stats, int eveningHighDays, boolean swelling, Double maxFluidLiters,
                        double fluidLimitLiters, List<Fact> facts, List<Lab> labs) {}

    public record Output(List<String> questions, Set<String> docIds) {}

    private BriefQuestions() {}

    public static Output build(Input in) {
        List<String> q = new ArrayList<>();
        Set<String> docs = new LinkedHashSet<>();
        Brief.GlucoseStats g = in.stats().glucose();
        String metformin = therapyLabel(in.facts(), "metformin", "Глукофаж (метформин)");
        String furosemide = therapyLabel(in.facts(), "furosemide", "Фуросемид");

        if (in.eveningHighDays() >= 2) {
            q.add("Шеќерот ми беше над 12 mmol/L по вечера во " + in.eveningHighDays()
                    + " вечери. Дали треба да се промени времето или дозата на " + metformin + ", или составот на вечерата?");
            docs.add(docOf(in.facts(), "therapy", "metformin", "D3"));
        }
        if (g.hypoEvents() > 0) {
            q.add("Имав " + g.hypoEvents() + (g.hypoEvents() == 1 ? " епизода" : " епизоди")
                    + " на низок шеќер (под 3,9 mmol/L). Дали треба да се прилагоди терапијата или времето на оброците?");
        }
        if (g.avg() > 0 && g.timeInRangePct() < 70) {
            q.add("Времето во целниот опсег (3,9–10,0 mmol/L) ми е " + SkopjeTime.mk(g.timeInRangePct())
                    + "%. Што можеме да промениме за да го подобриме?");
        }
        Brief.WeightStats w = in.stats().weight();
        if (w.deltaKg() != null && w.deltaKg() >= 1.0) {
            q.add("Тежината ми се зголеми за " + SkopjeTime.mk(w.deltaKg()) + " kg (" + SkopjeTime.mk(w.first()) + " → "
                    + SkopjeTime.mk(w.last()) + " kg)" + (in.swelling() ? " и имав отечени глуждови" : "")
                    + ". Дали треба да се прилагоди дозата на " + furosemide + " или внесот на течности?");
            docs.add("D8");
        }
        if (in.maxFluidLiters() != null && in.maxFluidLiters() > in.fluidLimitLiters()) {
            q.add("Еден ден внесов околу " + SkopjeTime.mk(in.maxFluidLiters()) + " L течности, над препорачаните "
                    + SkopjeTime.mk(in.fluidLimitLiters()) + " L. Колку е тоа опасно и како полесно да го следам внесот?");
            docs.add("D8");
        }
        latest(in.labs(), "K").filter(k -> k.value() >= 5.0).ifPresent(k -> {
            q.add("Калиумот ми е " + SkopjeTime.mk(k.value()) + " mmol/L (на горната граница), а пијам спиронолактон и еналаприл. "
                    + "Колку често треба да го контролирам калиумот?");
            docs.add(k.sourceDocId());
        });
        Brief.BpStats bp = in.stats().bp();
        if (bp.avgSystolic() != null && bp.avgSystolic() >= 140) {
            q.add("Просечниот притисок ми е " + Math.round(bp.avgSystolic()) + "/" + (bp.avgDiastolic() == null ? "?" : Math.round(bp.avgDiastolic()))
                    + " mmHg. Дали е потребна промена на терапијата за притисок?");
        }
        List<Lab> hba1c = sorted(in.labs(), "HbA1c");
        if (hba1c.size() >= 2 && hba1c.get(hba1c.size() - 1).value() > hba1c.get(hba1c.size() - 2).value()) {
            Lab prev = hba1c.get(hba1c.size() - 2), last = hba1c.get(hba1c.size() - 1);
            q.add("HbA1c порасна од " + SkopjeTime.mk(prev.value()) + "% на " + SkopjeTime.mk(last.value())
                    + "%. Дали е потребна промена или додавање терапија за шеќер?");
            docs.add(last.sourceDocId());
        }
        latest(in.labs(), "eGFR").filter(e -> e.value() < 60).ifPresent(e -> {
            q.add("eGFR ми е " + Math.round(e.value()) + ". Дали некој од моите лекови треба да се прилагоди поради бубрезите?");
            docs.add(e.sourceDocId());
        });
        docs.remove(null);
        return new Output(q.size() > MAX ? List.copyOf(q.subList(0, MAX)) : List.copyOf(q), docs);
    }

    private static String therapyLabel(List<Fact> facts, String ingredient, String fallback) {
        for (Fact f : facts) if ("therapy".equals(f.kind()) && ingredient.equals(f.ingredientId())) return f.label();
        return fallback;
    }

    private static String docOf(List<Fact> facts, String kind, String ingredient, String fallback) {
        for (Fact f : facts) if (kind.equals(f.kind()) && ingredient.equals(f.ingredientId()) && f.sourceDocId() != null) return f.sourceDocId();
        return fallback;
    }

    private static List<Lab> sorted(List<Lab> labs, String code) {
        List<Lab> out = new ArrayList<>();
        for (Lab l : labs) if (code.equalsIgnoreCase(l.code())) out.add(l);
        out.sort(Comparator.comparing(Lab::date));
        return out;
    }

    private static Optional<Lab> latest(List<Lab> labs, String code) {
        List<Lab> s = sorted(labs, code);
        return s.isEmpty() ? Optional.empty() : Optional.of(s.get(s.size() - 1));
    }
}
