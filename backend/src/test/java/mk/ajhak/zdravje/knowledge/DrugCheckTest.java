package mk.ajhak.zdravje.knowledge;

import mk.ajhak.zdravje.api.DrugCheckResult;
import mk.ajhak.zdravje.api.DrugFinding;
import mk.ajhak.zdravje.api.Fact;
import mk.ajhak.zdravje.api.PatientProfile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class DrugCheckTest {

    static final GraphDrugCheckService drugs = Fixtures.drugs();

    private static Set<String> factIds(DrugCheckResult r) {
        Set<String> s = new HashSet<>();
        for (DrugFinding f : r.findings()) if (f.patientFact().factId() != null) s.add(f.patientFact().factId());
        return s;
    }

    @Test
    void brufenIsAvoidWithHeartFailureAceDiureticAndSpironolactone() {
        DrugCheckResult r = drugs.check("Бруфен");
        assertThat(r.product().id()).isEqualTo("brufen");
        assertThat(r.status()).isEqualTo("avoid");
        assertThat(r.findings()).extracting(DrugFinding::ruleId).contains("R1", "R2", "R3", "R4", "R5");
        assertThat(factIds(r)).contains("F2", "F9", "F11", "F12"); // HF, enalapril, furosemide, spironolactone
        assertThat(r.findings().getFirst().severity()).isEqualTo("high");
        assertThat(r.alternatives()).extracting(DrugCheckResult.Alternative::productId).contains("panadol");
        // graph sanity: unique node ids, edges reference existing nodes
        Set<String> ids = new HashSet<>();
        r.graph().nodes().forEach(n -> assertThat(ids.add(n.id())).as("unique " + n.id()).isTrue());
        r.graph().edges().forEach(e -> assertThat(ids).contains(e.from(), e.to()));
        assertThat(r.graph().edges()).extracting(DrugCheckResult.GraphEdge::kind).contains("contains", "is_a", "conflicts");
    }

    @Test
    void latinAndFreeTextResolveToSameProduct() {
        for (String q : List.of("brufen", "Може ли да земам бруфен 400?", "brufen", "Бруфенот", "brufen", "BRUFEN")) {
            DrugCheckResult r = drugs.check(q);
            assertThat(r.product()).as(q).isNotNull();
            assertThat(r.product().id()).as(q).isEqualTo("brufen");
            assertThat(r.status()).as(q).isEqualTo("avoid");
        }
    }

    @Test
    void panadolIsOk() {
        DrugCheckResult r = drugs.check("Панадол");
        assertThat(r.status()).isEqualTo("ok");
        assertThat(r.findings()).isEmpty();
        assertThat(r.graph().edges()).extracting(DrugCheckResult.GraphEdge::kind).contains("ok");
    }

    @Test
    void amoxicillinIsAvoidBecauseOfPenicillinAllergy() {
        for (String q : List.of("Оспамокс", "амоксицилин", "amoxicillin", "Амоксиклав")) {
            DrugCheckResult r = drugs.check(q);
            assertThat(r.status()).as(q).isEqualTo("avoid");
            assertThat(r.findings()).as(q).anyMatch(f -> "allergy".equals(f.type()) && "F7".equals(f.patientFact().factId()));
            assertThat(r.findings().stream().filter(f -> "F7".equals(f.patientFact().factId())).count()).as(q).isEqualTo(1);
        }
    }

    @Test
    void kalivitIsAvoidBecauseOfHyperkalemiaRisk() {
        DrugCheckResult r = drugs.check("Каливит");
        assertThat(r.status()).isEqualTo("avoid");
        assertThat(r.findings()).extracting(DrugFinding::ruleId).contains("R7", "R9");
        assertThat(r.findings()).anyMatch(f -> "lab".equals(f.patientFact().kind()) && "D6".equals(f.patientFact().sourceDocId()));
    }

    @Test
    void ownTherapyIsNeverAvoid() {
        DrugCheckResult r = drugs.check("Глукофаж");
        assertThat(r.status()).isEqualTo("ok");
        assertThat(r.findings()).extracting(DrugFinding::ruleId).contains("R15"); // eGFR 52 < 60, info only
        // DDInter lists metformin interactions with her other prescriptions: shown, but only as information
        assertThat(r.findings()).allMatch(f -> "low".equals(f.severity()));
        assertThat(r.graph().edges()).anyMatch(e -> e.kind().equals("ok") && e.to().equals("fact:F8"));
        for (String own : List.of("enalapril", "bisoprolol", "furosemide", "spironolactone", "atorvastatin")) {
            DrugCheckResult o = drugs.check(own);
            assertThat(o.status()).as(own).isEqualTo("ok");
            // enalapril × spironolactone is "Major" in DDInter, but her doctor prescribed both: never alarming
            assertThat(o.findings()).as(own).allMatch(f -> "low".equals(f.severity()));
        }
    }

    @ParameterizedTest
    @CsvSource({
            "brufen,avoid", "nurofen,avoid", "voltaren,avoid", "aspirin,avoid", "aspirin_direkt,avoid",
            "kafetin_cold,avoid", "kalivit,avoid", "magnesium_potassium,avoid", "ospamox,avoid", "amoksiklav,avoid",
            "kafetin,caution", "analgin,caution", "panadol_extra,caution", "dexamethasone,caution",
            "panadol,ok", "panosen,ok", "glucophage,ok", "enalapril,ok", "bisoprolol,ok", "furosemide,ok",
            "spironolactone,ok", "atorvastatin,ok", "pantoprazole,caution", "zolpidem,caution", "lunata,caution", "jardiance,caution"})
    void expectedStatusPerProduct(String id, String status) {
        DrugCheckResult r = drugs.check(id);
        assertThat(r.product().id()).isEqualTo(id);
        assertThat(r.status()).isEqualTo(status);
    }

    @Test
    void ingredientQueryBecomesPseudoProduct() {
        DrugCheckResult r = drugs.check("ибупрофен");
        assertThat(r.product().id()).isEqualTo("ibuprofen");
        assertThat(r.status()).isEqualTo("avoid");
    }

    @Test
    void unknownDrug() {
        DrugCheckResult r = drugs.check("непостоечки лек xyz");
        assertThat(r.status()).isEqualTo("unknown");
        assertThat(r.product()).isNull();
    }

    @Test
    void detectMentionOnInflectedAndLatinForms() {
        assertThat(drugs.detectMention("Дали смеам да го земам Бруфенот за главоболка?")).contains("brufen");
        assertThat(drugs.detectMention("Ме боли глава, имам brufen 400 дома")).contains("brufen");
        assertThat(drugs.detectMention("може ли панадолот")).contains("panadol");
        assertThat(drugs.detectMention("Кафетин колд за настинка?")).contains("kafetin_cold");
        assertThat(drugs.detectMention("Кафетинот ми помага")).contains("kafetin");
        assertThat(drugs.detectMention("Аспирин директ")).contains("aspirin_direkt");
        assertThat(drugs.detectMention("Може ли ибупрофен?")).contains("ibuprofen");
        assertThat(drugs.detectMention("Што да јадам за вечера?")).isEmpty();
        assertThat(drugs.detectMention("Ме боли стомакот долу десно")).isEmpty();
    }

    @Test
    void autocomplete() {
        assertThat(drugs.search("бру")).extracting(DrugCheckService.ProductHit::id).containsExactly("brufen");
        assertThat(drugs.search("bru")).extracting(DrugCheckService.ProductHit::id).containsExactly("brufen");
        assertThat(drugs.search("пана")).extracting(DrugCheckService.ProductHit::id).contains("panadol", "panadol_extra");
        assertThat(drugs.search("")).hasSizeLessThanOrEqualTo(8);
    }

    // ------------------------------------------------------------------ QA regression (2026-12-11)

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
            "Може ли Бруфен или Панадол?|brufen", "Панадол или Бруфен?|brufen", "Наместо Панадол да земам Бруфен?|brufen",
            "Кафетин или Панадол?|kafetin", "Аугментин, алергичен сум на пеницилин|amoksiklav", "Кафетин Колд за настинка?|kafetin_cold",
            "Панадол Екстра или Панадол?|panadol_extra"})
    void severalDrugsInOneMessageShowTheRiskiest(String text, String id) {
        assertThat(drugs.detectMention(text)).as(text).contains(id);
        assertThat(drugs.check(text).product().id()).as(text).isEqualTo(id);
    }

    @Test
    void penicillinClassNameHitsTheAllergy() {
        for (String q : List.of("пеницилин", "penicilin", "Смеам ли пеницилин?", "пеницилини")) {
            DrugCheckResult r = drugs.check(q);
            assertThat(r.product()).as(q).isNotNull();
            assertThat(r.product().id()).as(q).isEqualTo("penicillins");
            assertThat(r.status()).as(q).isEqualTo("avoid");
            assertThat(r.findings()).as(q).anyMatch(f -> "F7".equals(f.patientFact().factId()));
        }
        assertThat(drugs.check("НСАИЛ").status()).isEqualTo("avoid");
        assertThat(drugs.check("кортикостероиди").status()).isEqualTo("caution");
        // umbrella names that would vouch for a whole group from one member stay unresolved
        assertThat(drugs.check("антихистаминици").status()).isEqualTo("unknown");
        assertThat(drugs.check("минерални додатоци").status()).isEqualTo("unknown");
    }

    @Test
    void potassiumAsLabValueIsNotADrugMention() {
        assertThat(drugs.detectMention("Колку ми е калиумот?")).isEmpty();
        assertThat(drugs.detectMention("Зошто ми е висок калиумот?")).isEmpty();
        assertThat(drugs.detectMention("Смеам ли калиум таблети?")).contains("kalivit");
        assertThat(drugs.detectMention("Дали да пијам калиум?")).contains("potassium");
        assertThat(drugs.detectMention("Ме фаќаат грчеви во нозете, дали да пијам Каливит?")).contains("kalivit");
        assertThat(drugs.check("калиум").status()).isEqualTo("avoid"); // explicit check = the supplement
    }

    @ParameterizedTest
    @CsvSource({"Бруфенот,avoid", "nurofen forte,avoid", "Нурофенот,avoid", "диклофенак,avoid", "Аугментин,avoid",
            "Конкор,ok", "Лазикс,ok", "Контролок,caution", "калиум хлорид,avoid", "метамизол,caution", "caffetin,caution",
            "Xyzal,unknown", "Кетонал,unknown"})
    void brandVariantsAndUnknowns(String q, String status) {
        assertThat(drugs.check(q).status()).as(q).isEqualTo(status);
    }

    // ------------------------------------------------------------------ external ontology and sex differences

    @Test
    void ddinterDecidesPairwiseSeverityWithSource() {
        DrugCheckResult kalivit = drugs.check("Каливит");
        DrugFinding r8 = kalivit.findings().stream().filter(f -> "R8".equals(f.ruleId())).findFirst().orElseThrow();
        assertThat(r8.severity()).isEqualTo("high"); // DDInter: potassium chloride × enalapril = Major
        assertThat(r8.source().dataset()).isEqualTo("DDInter 2.0");

        DrugCheckResult brufen = drugs.check("Бруфен");
        DrugFinding r2 = brufen.findings().stream().filter(f -> "R2".equals(f.ruleId())).findFirst().orElseThrow();
        assertThat(r2.severity()).isEqualTo("moderate"); // DDInter: ibuprofen × enalapril = Moderate
        DrugFinding r3 = brufen.findings().stream().filter(f -> "R3".equals(f.ruleId())).findFirst().orElseThrow();
        assertThat(r3.severity()).isEqualTo("high"); // three-drug rule keeps its cited study
        assertThat(r3.source().url()).contains("bmj.e8525");
        assertThat(brufen.findings()).allMatch(f -> f.source() != null);
    }

    @Test
    void ungradedDdinterPairsAddNothing() {
        DrugCheckResult r = drugs.check("Панадол"); // acetaminophen × her drugs: DDInter "Unknown" only
        assertThat(r.status()).isEqualTo("ok");
        assertThat(r.findings()).isEmpty();
    }

    @Test
    void zolpidemForAWomanCarriesTheLowerDose() {
        DrugCheckResult r = drugs.check("Не можам да спијам од валунзите, може ли Золпидем?");
        assertThat(r.product().id()).isEqualTo("zolpidem");
        assertThat(r.status()).isEqualTo("caution");
        DrugFinding s1 = r.findings().stream().filter(f -> "S1".equals(f.ruleId())).findFirst().orElseThrow();
        assertThat(s1.type()).isEqualTo("sex");
        assertThat(s1.patientFact().kind()).isEqualTo("sex");
        assertThat(s1.title()).contains("5 mg");
        assertThat(s1.source()).isNotNull();
        assertThat(r.graph().nodes()).anyMatch(n -> n.id().equals("sex:F") && n.kind().equals("sex"));
        assertThat(r.sexNotes()).isNotEmpty();
    }

    @Test
    void sexRulesFollowThePatientsSex() {
        GraphDrugCheckService forMan = new GraphDrugCheckService(
                new MedicationGraph(Fixtures.MAPPER, Fixtures.data("medications.json")), asMan(Fixtures.patient()));
        DrugCheckResult r = forMan.check("Золпидем");
        assertThat(r.findings()).noneMatch(f -> "sex".equals(f.type()));
        assertThat(r.graph().nodes()).noneMatch(n -> n.id().startsWith("sex:"));
        assertThat(r.sexNotes()).noneMatch(n -> n.text().startsWith("Жените"));
    }

    private static PatientRecordService asMan(PatientRecordService p) {
        PatientProfile w = p.profile();
        PatientProfile m = new PatientProfile(w.id(), w.fullName(), "M", w.dateOfBirth(), w.age(), w.city(), w.heightCm(),
                w.primaryDoctor(), w.facts(), w.labs(), w.limits(), w.devices());
        return new PatientRecordService() {
            public PatientProfile profile() { return m; }
            public List<Fact> facts() { return p.facts(); }
            public Optional<Fact> fact(String id) { return p.fact(id); }
            public String factSheet() { return p.factSheet(); }
        };
    }
}
