package mk.ajhak.zdravje.knowledge;

import mk.ajhak.zdravje.api.ClinicalDocument;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MarkdownDocsTest {

    @Test
    void parsesFrontMatterAndChunksEverySeedDocument() throws Exception {
        File[] files = new File("../data/documents").listFiles((d, n) -> n.endsWith(".md"));
        assertThat(files).isNotEmpty();
        for (File f : files) {
            ClinicalDocument d = JdbcDocumentService.fromMarkdown(Files.readString(f.toPath(), StandardCharsets.UTF_8), f.getName());
            assertThat(d.id()).as(f.getName()).matches("D\\d+");
            assertThat(d.date()).as(f.getName()).matches("\\d{4}-\\d{2}-\\d{2}");
            assertThat(d.typeLabel()).as(f.getName()).isNotBlank();
            assertThat(d.content()).as(f.getName()).doesNotStartWith("---");
            List<MarkdownDocs.Chunk> chunks = MarkdownDocs.chunk(d.content());
            assertThat(chunks).as(f.getName()).isNotEmpty();
            for (MarkdownDocs.Chunk c : chunks) {
                assertThat(MarkdownDocs.wordCount(c.text())).as(f.getName() + "#" + c.ord()).isLessThanOrEqualTo(MarkdownDocs.MAX_WORDS);
            }
        }
    }

    @Test
    void frontMatterFallbackAndDates() {
        var p = MarkdownDocs.parse("---\nid: D4\ndate: 2019-06-15\ntitle: Наод: контрола: втора\n---\n# Наслов\n\nТекст.");
        assertThat(p.get("id")).isEqualTo("D4");
        assertThat(p.get("date")).isEqualTo("2019-06-15");
        assertThat(p.get("title")).isEqualTo("Наод: контрола: втора");
        assertThat(MarkdownDocs.firstHeading(p.body())).isEqualTo("Наслов");
    }

    @Test
    void retrieverQueryHelpers() {
        List<String> stems = HybridRetriever.queryStems("Што значат моите последни наоди од крв?");
        assertThat(stems).contains("наод", "посл").doesNotContain("што", "од");
        assertThat(HybridRetriever.tsQuery(List.of("наод", "посл"))).isEqualTo("наод:* | посл:*");
        assertThat(MarkdownDocs.snippet("**Анамнеза:** " + "збор ".repeat(100) + "апендицитис крај", List.of("апенд"), 240))
                .contains("апендицитис").hasSizeLessThanOrEqualTo(245);
    }
}
