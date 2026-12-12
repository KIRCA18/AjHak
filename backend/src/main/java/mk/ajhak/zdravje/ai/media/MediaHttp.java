package mk.ajhak.zdravje.ai.media;

import mk.ajhak.zdravje.ai.config.AiProperties.ProviderProps;
import mk.ajhak.zdravje.ai.support.Endpoints;
import mk.ajhak.zdravje.ai.support.HttpStatusException;
import mk.ajhak.zdravje.ai.support.ModelGate;

import java.io.ByteArrayOutputStream;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;

/** Small HTTP helpers shared by the embedding / STT / TTS clients. */
final class MediaHttp {
    private MediaHttp() {}

    static HttpRequest.Builder request(ProviderProps props, String path, Duration timeout) {
        HttpRequest.Builder b = HttpRequest.newBuilder(Endpoints.resolve(props.baseUrl(), path)).timeout(timeout);
        if (props.hasApiKey()) b.header("Authorization", "Bearer " + props.apiKey().trim());
        return b;
    }

    /** Sends through {@link ModelGate}: one request in flight per host + model. */
    static HttpResponse<byte[]> send(HttpClient http, HttpRequest req, String model, Duration maxWait) throws Exception {
        return ModelGate.run(ModelGate.key(req.uri().toString(), model), maxWait, () -> send(http, req));
    }

    private static HttpResponse<byte[]> send(HttpClient http, HttpRequest req) throws Exception {
        HttpResponse<byte[]> resp = http.send(req, HttpResponse.BodyHandlers.ofByteArray());
        if (resp.statusCode() / 100 != 2) {
            byte[] body = resp.body() == null ? new byte[0] : resp.body();
            throw new HttpStatusException(resp.statusCode(), new String(body, 0, Math.min(body.length, 2000), StandardCharsets.UTF_8));
        }
        return resp;
    }

    /** Minimal multipart/form-data builder. */
    static final class Multipart {
        final String boundary = "----vezilka" + UUID.randomUUID().toString().replace("-", "");
        private final ByteArrayOutputStream out = new ByteArrayOutputStream();

        Multipart field(String name, String value) {
            write("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"\r\n\r\n" + value + "\r\n");
            return this;
        }

        Multipart file(String name, String filename, String contentType, byte[] data) {
            String safe = filename == null || filename.isBlank() ? "audio.webm" : filename.replace("\"", "");
            write("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + name + "\"; filename=\"" + safe
                    + "\"\r\nContent-Type: " + (contentType == null || contentType.isBlank() ? "application/octet-stream" : contentType)
                    + "\r\n\r\n");
            out.writeBytes(data);
            write("\r\n");
            return this;
        }

        byte[] build() {
            write("--" + boundary + "--\r\n");
            return out.toByteArray();
        }

        String contentType() { return "multipart/form-data; boundary=" + boundary; }

        private void write(String s) { out.writeBytes(s.getBytes(StandardCharsets.UTF_8)); }
    }
}
