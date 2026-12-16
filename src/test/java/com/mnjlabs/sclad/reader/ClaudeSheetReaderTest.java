package com.mnjlabs.sclad.reader;

import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mnjlabs.sclad.dto.response.ItemRecognition;
import com.mnjlabs.sclad.dto.response.ItemRecognition.Confidence;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The real client against a local stand-in for the Claude API: what is sent and how the answer is read. */
class ClaudeSheetReaderTest {

    private static final SheetReader.Page PHOTO = new SheetReader.Page("image/jpeg", new byte[]{1, 2, 3});
    private static final List<SheetReader.Candidate> ITEMS = List.of(new SheetReader.Candidate(2, "PIZZA OVEN 100%", "KIROSKAY",
            null, null, "REF-7", "PL", 4, new BigDecimal("770")));

    private final ObjectMapper json = new ObjectMapper();
    private final AtomicReference<JsonNode> sent = new AtomicReference<>();
    private HttpServer server;
    private SheetReader reader;
    private int status = 200;
    private String stop = "end_turn";

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/v1/messages", exchange -> {
            sent.set(json.readTree(exchange.getRequestBody()));
            byte[] answer = json.writeValueAsBytes(Map.of("id", "msg_1", "type", "message", "role", "assistant",
                    "model", "claude-opus-5-5", "stop_reason", stop, "usage", Map.of("input_tokens", 1, "output_tokens", 1),
                    "content", List.of(Map.of("type", "text", "text", """
                            {"seen":"KIROSKAY","matches":[{"lineNo":2,"confidence":"HIGH","reason":"Marks"}]}"""))));
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, answer.length);
            exchange.getResponseBody().write(answer);
            exchange.close();
        });
        server.start();
        reader = new ClaudeSheetReader(AnthropicOkHttpClient.builder().apiKey("test").maxRetries(0)
                .baseUrl("http://localhost:" + server.getAddress().getPort()).build(), "claude-opus-5-5", json);
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void sendsThePhotoWithTheItemsAndReadsTheGuess() {
        ItemRecognition guess = reader.recognize(PHOTO, ITEMS, Locale.of("he"));
        assertThat(guess.matches()).containsExactly(new ItemRecognition.Match(2, Confidence.HIGH, "Marks"));

        JsonNode body = sent.get();
        assertThat(body.at("/messages/0/content/0/source/data").asText()).isEqualTo("AQID");
        assertThat(body.at("/messages/0/content/1/text").asText()).contains("PIZZA OVEN 100%", "\"lineNo\":2", "in Hebrew");
        assertThat(body.at("/output_config/effort").asText()).isEqualTo("low");
        assertThat(body.at("/output_config/format/schema/properties/matches/type").asText()).isEqualTo("array");
    }

    @Test
    void anUnfinishedOrFailedAnswerIsAnError() {
        stop = "refusal";
        assertThatThrownBy(() -> reader.recognize(PHOTO, ITEMS, Locale.ENGLISH)).isInstanceOf(SheetReadException.class);
        status = 500;
        assertThatThrownBy(() -> reader.recognize(PHOTO, ITEMS, Locale.ENGLISH)).isInstanceOf(SheetReadException.class)
                .hasMessageContaining("500");
    }
}
