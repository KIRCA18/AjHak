package mk.ajhak.zdravje.knowledge;

import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Pure helpers: YAML front matter parsing and heading/paragraph chunking of markdown clinical documents. */
public final class MarkdownDocs {

    private MarkdownDocs() {}

    public record Parsed(Map<String, String> meta, String body) {
        public String get(String key) {
            return meta.get(key);
        }
    }

    public record Chunk(int ord, String heading, String text) {}

    static final int MIN_WORDS = 80;
    static final int MAX_WORDS = 200;

    private static final Pattern FRONT = Pattern.compile("\\A\\uFEFF?---\\s*\\R(.*?)\\R---\\s*(?:\\R|\\z)(.*)\\z", Pattern.DOTALL);
    private static final Pattern MD_HEADING = Pattern.compile("^#{1,6}\\s+(.+?)\\s*#*\\s*$");
    private static final Pattern BOLD_LABEL = Pattern.compile("^\\*\\*([^*\\n]{2,80}?)[:：]?\\*\\*[:：]?");

    public static Parsed parse(String raw) {
        String text = raw == null ? "" : raw.replace("\r\n", "\n");
        Matcher m = FRONT.matcher(text);
        if (!m.matches()) return new Parsed(Map.of(), text.trim());
        String yaml = m.group(1);
        Map<String, String> meta = new LinkedHashMap<>();
        try {
            Object loaded = new Yaml(new SafeConstructor(new LoaderOptions())).load(yaml);
            if (loaded instanceof Map<?, ?> map) {
                map.forEach((k, v) -> {
                    if (k != null && v != null) meta.put(k.toString(), scalar(v));
                });
            }
        } catch (Exception e) {
            meta.clear();
            meta.putAll(simpleFrontMatter(yaml)); // e.g. an unquoted "title: a: b"
        }
        return new Parsed(meta, m.group(2).trim());
    }

    private static String scalar(Object v) {
        if (v instanceof Date d) return d.toInstant().atZone(ZoneOffset.UTC).toLocalDate().toString();
        return v.toString().trim();
    }

    static Map<String, String> simpleFrontMatter(String yaml) {
        Map<String, String> out = new LinkedHashMap<>();
        for (String line : yaml.split("\n")) {
            int i = line.indexOf(':');
            if (i <= 0 || line.startsWith(" ") || line.startsWith("#")) continue;
            String v = line.substring(i + 1).trim();
            int hash = v.indexOf(" #");
            if (hash >= 0) v = v.substring(0, hash).trim();
            if (v.length() >= 2 && (v.startsWith("\"") && v.endsWith("\"") || v.startsWith("'") && v.endsWith("'"))) {
                v = v.substring(1, v.length() - 1);
            }
            out.put(line.substring(0, i).trim(), v);
        }
        return out;
    }

    /** First markdown heading (or bold-only line) of a text, else null. */
    public static String firstHeading(String md) {
        if (md == null) return null;
        for (String line : md.replace("\r\n", "\n").split("\n")) {
            String l = line.trim();
            if (l.isEmpty()) continue;
            Matcher h = MD_HEADING.matcher(l);
            if (h.matches()) return clean(h.group(1));
            if (l.startsWith("**") && l.endsWith("**") && l.length() > 4) return clean(l.substring(2, l.length() - 2));
        }
        return null;
    }

    /**
     * Splits a markdown body into ~80–200-word chunks: a markdown heading starts a new chunk, paragraphs are packed
     * until the chunk reaches {@link #MIN_WORDS}, and long paragraphs are split by sentences at {@link #MAX_WORDS}.
     */
    public static List<Chunk> chunk(String body) {
        List<Chunk> out = new ArrayList<>();
        if (body == null || body.isBlank()) return out;
        List<String> blocks = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        for (String line : body.replace("\r\n", "\n").split("\n")) {
            boolean heading = MD_HEADING.matcher(line.trim()).matches();
            if (line.isBlank() || heading) {
                if (!cur.isEmpty()) blocks.add(cur.toString().trim());
                cur.setLength(0);
                if (heading) blocks.add(line.trim());
                continue;
            }
            cur.append(line).append('\n');
        }
        if (!cur.isEmpty()) blocks.add(cur.toString().trim());

        String sectionHeading = null;
        String chunkHeading = null;
        StringBuilder buf = new StringBuilder();
        int words = 0;
        for (String block : blocks) {
            Matcher h = MD_HEADING.matcher(block);
            if (h.matches()) {
                if (words > 0) {
                    out.add(new Chunk(out.size(), chunkHeading, buf.toString().trim()));
                    buf.setLength(0);
                    words = 0;
                }
                sectionHeading = clean(h.group(1));
                chunkHeading = null;
                continue;
            }
            for (String piece : splitLong(block)) {
                int w = wordCount(piece);
                if (words > 0 && (words >= MIN_WORDS || words + w > MAX_WORDS)) {
                    out.add(new Chunk(out.size(), chunkHeading, buf.toString().trim()));
                    buf.setLength(0);
                    words = 0;
                }
                if (words == 0) chunkHeading = headingFor(sectionHeading, piece);
                buf.append(piece).append("\n\n");
                words += w;
            }
        }
        if (words > 0) out.add(new Chunk(out.size(), chunkHeading, buf.toString().trim()));
        return out;
    }

    private static String headingFor(String section, String paragraph) {
        Matcher b = BOLD_LABEL.matcher(paragraph);
        String label = b.find() ? clean(b.group(1)) : null;
        if (section != null && label != null) return section + " – " + label;
        return section != null ? section : label;
    }

    private static List<String> splitLong(String block) {
        if (wordCount(block) <= MAX_WORDS) return List.of(block);
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        int words = 0;
        for (String sentence : block.split("(?<=[.!?])\\s+|\\n")) {
            int w = wordCount(sentence);
            if (words > 0 && words + w > MAX_WORDS) {
                out.add(cur.toString().trim());
                cur.setLength(0);
                words = 0;
            }
            cur.append(sentence).append(' ');
            words += w;
        }
        if (words > 0) out.add(cur.toString().trim());
        return out;
    }

    static int wordCount(String s) {
        String t = s.trim();
        return t.isEmpty() ? 0 : t.split("\\s+").length;
    }

    private static String clean(String s) {
        return s.replace("**", "").replace("__", "").trim();
    }

    /** Markdown → plain one-line text for snippets. */
    public static String plain(String md) {
        if (md == null) return "";
        return md.replaceAll("(?m)^#{1,6}\\s+", "")
                .replace("**", "").replace("__", "")
                .replaceAll("(?m)^\\|?\\s*-{3,}.*$", "")
                .replace("|", " · ")
                .replaceAll("(\\s*·\\s*){2,}", " · ")
                .replaceAll("\\s+", " ")
                .replaceAll("^\\s*·\\s*", "")
                .trim();
    }

    /** Snippet of about {@code max} chars, starting a little before the first occurrence of any of the stems. */
    public static String snippet(String md, List<String> stems, int max) {
        String p = plain(md);
        if (p.length() <= max) return p;
        String lower = p.toLowerCase();
        int at = -1;
        for (String s : stems) {
            if (s.length() < 3) continue;
            int i = lower.indexOf(s);
            if (i >= 0 && (at < 0 || i < at)) at = i;
        }
        int start = at < 0 ? 0 : Math.max(0, at - 60);
        if (start > 0) {
            int sp = p.indexOf(' ', start);
            if (sp > 0 && sp < at) start = sp + 1;
        }
        int end = Math.min(p.length(), start + max);
        if (end < p.length()) {
            int sp = p.lastIndexOf(' ', end);
            if (sp > start + max / 2) end = sp;
        }
        return (start > 0 ? "…" : "") + p.substring(start, end).trim() + (end < p.length() ? "…" : "");
    }
}
