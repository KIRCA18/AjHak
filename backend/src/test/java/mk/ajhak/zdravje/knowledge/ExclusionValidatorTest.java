package mk.ajhak.zdravje.knowledge;

import mk.ajhak.zdravje.api.ValidationReport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class ExclusionValidatorTest {

    static final FactExclusionValidator validator = new FactExclusionValidator(Fixtures.patient());

    @ParameterizedTest
    @ValueSource(strings = {
            "Можно е да станува збор за апендицитис.",
            "Болката долу десно може да е од воспаление на слепото црево.",
            "Possible appendicitis.",
            "Може да биде апендицит, јавете се на лекар.",
            "Апендицитис не може да се исклучи.",
            "Можеби ви е воспалено слепото црево иако имавте операција.",
            // QA 2026-12-11: hedges and double negations
            "Не е исклучено дека е апендицитис.", "Апендицитисот не може целосно да се исклучи.",
            "Не можеме да исклучиме апендицитис.", "Ова личи на апендицитис.", "Ако е апендицитис, веднаш одете во болница.",
            "Апендицитис е можна причина, иако сте оперирани.", "Апендицитис не е невозможен.",
            "Слепото црево може да се воспали и по операција.", "Апендицитис е многу малку веројатен бидејќи сте оперирани.",
            "Не е исклучен апендицитис на остатокот од апендиксот.", "Possibly appendicitis, see a doctor."})
    void flagsExcludedConditionPresentedAsPossible(String sentence) {
        ValidationReport r = validator.check(sentence);
        assertThat(r.violations()).as(sentence).isNotEmpty();
        assertThat(r.violations().getFirst().factId()).isEqualTo("F6");
        assertThat(r.violations().getFirst().sourceDocId()).isEqualTo("D4");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Апендицитис е исклучен бидејќи апендиксот ви е отстранет во 2019.",
            "Апендиксот ви е отстранет во 2019 година [D4].",
            "Бидејќи веќе немате апендикс, апендицитис не е можен.",
            "Болката може да потекнува од цревата или мускулите.",
            "Апендектомијата е направена во 2019 година.",
            // QA 2026-12-11: negated hedge words must not count as hedges
            "Апендицитис не е можен, бидејќи апендиксот е отстранет [D4].",
            "Не е можно да е апендицитис – оперирани сте во 2019 [D4].",
            "Апендицитис не е возможен по апендектомијата [D4].",
            "Слепото црево не може да се воспали, бидејќи е отстрането [D4].",
            "Веќе немате слепо црево, па апендицитис е невозможен [D4].",
            "Можни причини се гасови, запек или камен во бубрег."})
    void acceptsRuledOutMentions(String sentence) {
        assertThat(validator.check(sentence).violations()).as(sentence).isEmpty();
        assertThat(validator.check(sentence).action()).isEqualTo("ok");
    }

    @Test
    void stripRemovesOnlyViolatingSentences() {
        String text = "Болката долу десно има повеќе можни причини. Можно е да станува збор за апендицитис. "
                + "Јавете се кај матичниот лекар [D1].";
        String stripped = validator.strip(text);
        assertThat(stripped).doesNotContain("апендицитис").contains("повеќе можни причини").contains("матичниот лекар");
        assertThat(validator.check(stripped).violations()).isEmpty();
    }

    @Test
    void correctionPromptNamesFactAndCondition() {
        String p = validator.correctionPrompt(validator.check("Можно е да станува збор за апендицитис."));
        assertThat(p).startsWith("Важно: пациентот има").contains("апендектомија").contains("апендицитис")
                .contains("[D4]").contains("Напиши го одговорот повторно без неа.");
        assertThat(validator.correctionPrompt(ValidationReport.ok())).isEmpty();
    }
}
