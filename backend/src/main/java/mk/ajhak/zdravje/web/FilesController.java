package mk.ajhak.zdravje.web;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.NoSuchElementException;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/** GET /api/files/{name}: uploaded attachment bytes from app.upload-dir (flat directory, no traversal). */
@RestController
public class FilesController {

    private final Path baseDir;

    public FilesController(@Value("${app.upload-dir:./uploads}") String uploadDir) {
        this.baseDir = Paths.get(uploadDir).toAbsolutePath().normalize();
    }

    @GetMapping("/api/files/{name}")
    public ResponseEntity<Resource> file(@PathVariable String name) {
        Path file = resolve(name);
        MediaType type = MediaTypeFactory.getMediaType(file.getFileName().toString())
                .orElse(MediaType.APPLICATION_OCTET_STREAM);
        return ResponseEntity.ok()
                .contentType(type)
                .cacheControl(CacheControl.maxAge(Duration.ofHours(1)))
                .body(new FileSystemResource(file));
    }

    /** Resolves a bare file name inside the upload dir; throws NoSuchElementException (→ 404) otherwise. */
    Path resolve(String name) {
        if (name == null || name.isBlank() || name.contains("/") || name.contains("\\") || name.contains("..")
                || name.indexOf('\0') >= 0 || name.contains(":")) {
            throw new NoSuchElementException("file");
        }
        Path file = baseDir.resolve(name).normalize();
        if (!file.startsWith(baseDir) || !file.getParent().equals(baseDir)
                || !Files.isRegularFile(file) || !Files.isReadable(file)) {
            throw new NoSuchElementException("file");
        }
        return file;
    }
}
