package mk.ajhak.zdravje.journal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.UUID;

/**
 * Stores journal attachments in {@code app.upload-dir} under random names; served by {@code GET /api/files/{name}}.
 * The file type is decided by the magic bytes (the declared content type must also match the expected family).
 */
@Component
public class UploadStore {
    public static final long MAX_AUDIO_BYTES = 10L * 1024 * 1024;
    public static final long MAX_IMAGE_BYTES = 10L * 1024 * 1024;

    private final Path dir;

    public UploadStore(@Value("${app.upload-dir:./uploads}") String uploadDir) {
        this.dir = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    /** @return public URL {@code /api/files/<name>} */
    public String save(byte[] bytes, String ext) throws IOException {
        Files.createDirectories(dir);
        String name = "j-" + UUID.randomUUID().toString().replace("-", "") + "." + ext;
        Path target = dir.resolve(name).normalize();
        if (!target.startsWith(dir)) throw new IOException("bad path");
        Files.write(target, bytes);
        return "/api/files/" + name;
    }

    /** Image extension from magic bytes, or null if not a supported image. */
    public static String imageExt(byte[] b, String contentType) {
        if (contentType != null && !contentType.toLowerCase().startsWith("image/")) return null;
        if (b == null || b.length < 12) return null;
        if ((b[0] & 0xFF) == 0xFF && (b[1] & 0xFF) == 0xD8 && (b[2] & 0xFF) == 0xFF) return "jpg";
        if ((b[0] & 0xFF) == 0x89 && b[1] == 'P' && b[2] == 'N' && b[3] == 'G') return "png";
        if (ascii(b, 0, 4).equals("RIFF") && ascii(b, 8, 4).equals("WEBP")) return "webp";
        if (ascii(b, 0, 4).equals("GIF8")) return "gif";
        if (ascii(b, 4, 4).equals("ftyp")) {
            String brand = ascii(b, 8, 4);
            if (brand.startsWith("hei") || brand.startsWith("hev") || brand.equals("mif1")) return "heic";
        }
        return null;
    }

    /** Audio extension from magic bytes, or null if not a supported recording. */
    public static String audioExt(byte[] b, String contentType) {
        String ct = contentType == null ? "" : contentType.toLowerCase();
        if (!ct.isEmpty() && !ct.startsWith("audio/") && !ct.startsWith("video/webm") && !ct.startsWith("video/mp4")
                && !ct.equals("application/octet-stream")) return null;
        if (b == null || b.length < 12) return null;
        if ((b[0] & 0xFF) == 0x1A && (b[1] & 0xFF) == 0x45 && (b[2] & 0xFF) == 0xDF && (b[3] & 0xFF) == 0xA3) return "webm";
        if (ascii(b, 0, 4).equals("OggS")) return "ogg";
        if (ascii(b, 0, 4).equals("RIFF") && ascii(b, 8, 4).equals("WAVE")) return "wav";
        if (ascii(b, 0, 3).equals("ID3") || ((b[0] & 0xFF) == 0xFF && (b[1] & 0xE0) == 0xE0)) return "mp3";
        if (ascii(b, 4, 4).equals("ftyp")) return "m4a";
        return null;
    }

    public static String audioContentType(String ext) {
        return switch (ext) {
            case "webm" -> "audio/webm";
            case "ogg" -> "audio/ogg";
            case "wav" -> "audio/wav";
            case "mp3" -> "audio/mpeg";
            default -> "audio/mp4";
        };
    }

    private static String ascii(byte[] b, int off, int len) {
        if (b.length < off + len) return "";
        return new String(b, off, len, StandardCharsets.ISO_8859_1);
    }
}
