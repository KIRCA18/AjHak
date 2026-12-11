package mk.ajhak.zdravje.telemetry;

import mk.ajhak.zdravje.api.GlucoseReading;
import mk.ajhak.zdravje.api.JournalEntry;
import mk.ajhak.zdravje.brief.BriefStats;
import mk.ajhak.zdravje.journal.JournalSeedLoader;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The CGM history built from the real journal-seed.json shows the journal's two evening highs. */
class CgmSeedAlignmentTest {
    @Test
    void cgmMatchesJournalEveningHighs() throws Exception {
        List<JournalEntry> seed = new JournalSeedLoader(JsonMapper.builder().build()).load();
        if (seed.isEmpty()) return; // seed not on the classpath
        // load() shifts the seed to end today; end the CGM at noon of the seed's last day
        String lastDay = seed.get(seed.size() - 1).ts().substring(0, 10);
        CgmEngine e = new CgmEngine(CgmSimulator.modelFromJournal(seed));
        e.restart(CgmEngineTest.skopje(lastDay + "T12:00:00"));
        List<GlucoseReading> week = e.history(168, CgmEngineTest.skopje(lastDay + "T12:00:00"));
        assertEquals(2, BriefStats.eveningHighDays(week), "evening highs on the two journal days");
        {
            var g = BriefStats.glucose(week);
            assertTrue(g.max() < 15.5 && g.min() > 5.0, g.toString());
            assertTrue(g.timeInRangePct() > 70 && g.timeInRangePct() < 98, g.toString());
            assertEquals(0, g.hypoEvents());
            System.out.println("CGM week vs journal seed: " + g);
        }
    }
}
