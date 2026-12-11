package mk.ajhak.zdravje.chat;

import java.util.LinkedHashSet;
import java.util.Set;
import mk.ajhak.zdravje.api.DrugCheckResult;
import mk.ajhak.zdravje.api.DrugFinding;

/** Plain-Macedonian answer built only from the knowledge-graph result (used when no model can answer). */
final class DrugAnswer {
    private DrugAnswer() {}

    static String render(DrugCheckResult d) {
        String brand = d.product().brand();
        StringBuilder sb = new StringBuilder();
        switch (d.status()) {
            case "avoid" -> sb.append("**Не земајте ").append(brand).append(" без да разговарате со вашиот матичен лекар или фармацевт.**\n\n");
            case "caution" -> sb.append("**Внимавајте со ").append(brand).append(":** пред да го земете, прашајте го вашиот матичен лекар или фармацевт.\n\n");
            case "ok" -> sb.append("Според вашиот картон, ").append(brand).append(" нема позната пречка со вашата терапија и состојби.\n\n");
            default -> sb.append("Не најдов доволно податоци за ").append(brand).append(".\n\n");
        }
        Set<String> seen = new LinkedHashSet<>();
        for (DrugFinding f : d.findings()) {
            if (!seen.add(f.title())) continue;
            String src = f.patientFact() != null && f.patientFact().sourceDocId() != null ? " [" + f.patientFact().sourceDocId() + "]" : "";
            sb.append("- **").append(f.title()).append("**").append(src).append(": ").append(f.explanation()).append("\n");
        }
        if (!d.alternatives().isEmpty() && !"ok".equals(d.status())) {
            DrugCheckResult.Alternative a = d.alternatives().get(0);
            sb.append("\nМожна алтернатива за која да прашате: **").append(a.brand()).append("**. ").append(a.note()).append("\n");
        }
        sb.append("\nОва е проверка според упатството за употреба и вашиот картон, не е препорака за терапија.");
        return sb.toString();
    }
}
