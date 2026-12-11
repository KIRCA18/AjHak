package mk.ajhak.zdravje.ai.llm;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.anthropic.core.Timeout;
import com.anthropic.core.http.StreamResponse;
import com.anthropic.models.messages.Base64ImageSource;
import com.anthropic.models.messages.Base64PdfSource;
import com.anthropic.models.messages.CacheControlEphemeral;
import com.anthropic.models.messages.ContentBlockParam;
import com.anthropic.models.messages.DocumentBlockParam;
import com.anthropic.models.messages.ImageBlockParam;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.OutputConfig;
import com.anthropic.models.messages.RawMessageStreamEvent;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.TextBlockParam;
import mk.ajhak.zdravje.ai.LlmMessage;
import mk.ajhak.zdravje.ai.LlmProvider;
import mk.ajhak.zdravje.ai.LlmRequest;
import mk.ajhak.zdravje.ai.config.AiProperties.ProviderProps;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

/**
 * Claude via the official SDK. Rules for current models (Opus 5.5): no temperature/top_p/top_k, no assistant
 * prefill, thinking cannot be disabled — latency is controlled by {@code output_config.effort} (config, default
 * "low"). The system prompt is sent as a cached text block (prompt caching). A {@code refusal} stop reason throws
 * so the router falls back to the next provider.
 */
public class AnthropicProvider implements LlmProvider {
    /** Thinking tokens count against max_tokens on adaptive-thinking models: keep room for them. */
    static final int MIN_MAX_TOKENS = 4096;
    private static final String JSON_INSTRUCTION =
            "\n\nRespond with a single valid JSON object only: no prose, no Markdown code fences.";

    private final String name;
    private final ProviderProps props;
    private final AnthropicClient client; // null when no API key is configured

    public AnthropicProvider(String name, ProviderProps props, Duration timeout) {
        this.name = name;
        this.props = props;
        this.client = props.hasApiKey()
                ? AnthropicOkHttpClient.builder()
                    .apiKey(props.apiKey().trim())
                    .baseUrl(props.hasBaseUrl() ? props.baseUrl().trim() : "https://api.anthropic.com")
                    .maxRetries(0) // the router's fallback chain is our retry policy
                    .timeout(Timeout.builder()
                        .connect(timeout)
                        .read(timeout)              // max silence between streamed chunks
                        .write(timeout)
                        .request(timeout.multipliedBy(8)) // whole stream may run longer once tokens flow
                        .build())
                    .build()
                : null;
    }

    @Override public String name() { return name; }
    @Override public String type() { return props.typeOr("anthropic"); }
    @Override public String model() { return props.model() == null || props.model().isBlank() ? "claude-opus-5-5" : props.model().trim(); }
    @Override public boolean configured() { return client != null; }

    @Override
    public String complete(LlmRequest request) throws Exception {
        return stream(request, t -> { });
    }

    @Override
    public String stream(LlmRequest request, Consumer<String> onToken) throws Exception {
        MessageCreateParams.Builder b = base(request.maxTokens());
        String system = request.system() == null ? "" : request.system();
        if (request.jsonOutput()) system = system + JSON_INSTRUCTION;
        if (!system.isBlank()) b.systemOfTextBlockParams(List.of(cachedText(system)));

        List<LlmMessage> msgs = new ArrayList<>(request.messages());
        // no assistant prefill: conversation must start and end with a user turn
        while (!msgs.isEmpty() && !"user".equals(msgs.get(msgs.size() - 1).role())) msgs.remove(msgs.size() - 1);
        while (!msgs.isEmpty() && !"user".equals(msgs.get(0).role())) msgs.remove(0);
        if (msgs.isEmpty()) throw new IllegalArgumentException("request has no user message");
        for (LlmMessage m : msgs) {
            String c = m.content() == null || m.content().isBlank() ? "…" : m.content();
            if ("assistant".equals(m.role())) b.addAssistantMessage(c); else b.addUserMessage(c);
        }
        String text = run(b.build(), onToken);
        return request.jsonOutput() ? JsonText.clean(text) : text;
    }

    /** Image (png/jpeg/gif/webp) or PDF + instruction, used for OCR. */
    public String vision(byte[] data, String mediaType, String instruction, int maxTokens) throws Exception {
        MessageCreateParams.Builder b = base(maxTokens);
        String b64 = Base64.getEncoder().encodeToString(data);
        ContentBlockParam media = "application/pdf".equals(mediaType)
                ? ContentBlockParam.ofDocument(DocumentBlockParam.builder()
                    .source(Base64PdfSource.builder().data(b64).build()).build())
                : ContentBlockParam.ofImage(ImageBlockParam.builder()
                    .source(Base64ImageSource.builder().data(b64).mediaType(Base64ImageSource.MediaType.of(mediaType)).build())
                    .build());
        b.addUserMessageOfContentBlockParams(List.of(media, ContentBlockParam.ofText(TextBlockParam.builder().text(instruction).build())));
        return run(b.build(), t -> { });
    }

    private MessageCreateParams.Builder base(int maxTokens) {
        if (client == null) throw new IllegalStateException("provider '" + name + "' has no API key");
        return MessageCreateParams.builder()
                .model(model())
                .maxTokens(Math.max(maxTokens, MIN_MAX_TOKENS))
                .outputConfig(OutputConfig.builder().effort(OutputConfig.Effort.of(props.effortOr("low"))).build());
    }

    private static TextBlockParam cachedText(String text) {
        return TextBlockParam.builder().text(text).cacheControl(CacheControlEphemeral.builder().build()).build();
    }

    private String run(MessageCreateParams params, Consumer<String> onToken) {
        StringBuilder sb = new StringBuilder();
        AtomicReference<StopReason> stop = new AtomicReference<>();
        try (StreamResponse<RawMessageStreamEvent> stream = client.messages().createStreaming(params)) {
            stream.stream().forEach(ev -> {
                ev.contentBlockDelta().flatMap(d -> d.delta().text()).ifPresent(t -> {
                    String s = t.text();
                    if (s != null && !s.isEmpty()) {
                        sb.append(s);
                        onToken.accept(s);
                    }
                });
                ev.messageDelta().flatMap(d -> d.delta().stopReason()).ifPresent(stop::set);
            });
        }
        if (StopReason.REFUSAL.equals(stop.get())) throw new IllegalStateException("Claude refused the request (stop_reason=refusal)");
        String text = sb.toString().strip();
        if (text.isEmpty()) throw new IllegalStateException("empty response (stop_reason=" + stop.get() + ")");
        return text;
    }
}
