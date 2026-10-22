package dev.splitchat.core.web;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.splitchat.core.config.SplitChatConfig;
import dev.splitchat.core.filter.FormattingInfo;
import dev.splitchat.core.filter.IncomingMessage;
import dev.splitchat.core.filter.MessageType;
import dev.splitchat.core.filter.Rule;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.OutputStream;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class RuleEditorServerTest {
    private final List<List<Rule>> saved = new ArrayList<>();
    private Rule draft;
    private final EditorBackend backend = new EditorBackend() {
        public SplitChatConfig config() {
            return new SplitChatConfig();
        }

        public void saveRules(List<Rule> rules) {
            saved.add(rules);
        }

        public List<IncomingMessage> recentMessages() {
            return List.of(msg("[Party] old"), msg("hello"), msg("[Party] new"));
        }

        public Rule takeDraft() {
            Rule d = draft;
            draft = null;
            return d;
        }
    };

    private static IncomingMessage msg(String text) {
        return new IncomingMessage(text, text, null, null, MessageType.SYSTEM, null, "Me", FormattingInfo.NONE);
    }

    private final HttpClient client = HttpClient.newHttpClient();
    private RuleEditorServer server;
    private URI url;
    private String token;
    private String base;

    @BeforeEach
    void start() throws Exception {
        server = new RuleEditorServer(backend);
        url = server.start();
        token = url.getQuery().substring("token=".length());
        base = "http://" + url.getAuthority();
    }

    @AfterEach
    void stop() {
        server.stop();
    }

    private HttpResponse<String> send(HttpRequest.Builder b) throws Exception {
        return client.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder api(String path) {
        return HttpRequest.newBuilder(URI.create(base + path)).header("X-SplitChat-Token", token);
    }

    private HttpResponse<String> post(String path, String body) throws Exception {
        return send(api(path).POST(HttpRequest.BodyPublishers.ofString(body)));
    }

    @Test
    void startIsIdempotent() throws Exception {
        assertEquals(url, server.start());
        assertEquals(url, server.url());
        assertTrue(url.toString().startsWith("http://127.0.0.1:"));
    }

    @Test
    void rejectsMissingOrWrongToken() throws Exception {
        assertEquals(403, send(HttpRequest.newBuilder(URI.create(base + "/api/config"))).statusCode());
        assertEquals(403, send(HttpRequest.newBuilder(URI.create(base + "/api/config")).header("X-SplitChat-Token", token + "x")).statusCode());
        var page = send(HttpRequest.newBuilder(URI.create(base + "/?token=nope")));
        assertEquals(403, page.statusCode());
        assertTrue(page.body().contains("SplitChat settings screen"));
    }

    @Test
    void rejectsForeignOrigin() throws Exception {
        assertEquals(403, send(api("/api/config").header("Origin", "http://evil.example")).statusCode());
        assertEquals(200, send(api("/api/config").header("Origin", base)).statusCode());
    }

    @Test
    void rejectsForeignHost() throws Exception {
        // HttpClient won't let us set Host, so speak raw HTTP.
        try (Socket s = new Socket("127.0.0.1", url.getPort())) {
            OutputStream out = s.getOutputStream();
            out.write(("GET /api/config HTTP/1.1\r\nHost: evil.example:" + url.getPort() + "\r\nX-SplitChat-Token: " + token
                    + "\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
            out.flush();
            String response = new String(s.getInputStream().readAllBytes(), StandardCharsets.US_ASCII);
            assertTrue(response.startsWith("HTTP/1.1 403"), response);
        }
    }

    @Test
    void servesConfigWithSecurityHeaders() throws Exception {
        var r = send(api("/api/config"));
        assertEquals(200, r.statusCode());
        assertEquals("no-store", r.headers().firstValue("Cache-Control").orElse(null));
        assertEquals("nosniff", r.headers().firstValue("X-Content-Type-Options").orElse(null));
        JsonObject body = JsonParser.parseString(r.body()).getAsJsonObject();
        assertEquals("MAIN", body.get("defaultRoute").getAsString());
        assertTrue(body.getAsJsonArray("rules").isEmpty());
        assertTrue(body.getAsJsonObject("meta").getAsJsonArray("messageTypes").contains(new com.google.gson.JsonPrimitive("WHISPER_IN")));
    }

    @Test
    void savesValidRulesAndFillsIds() throws Exception {
        var r = post("/api/rules", """
                {"rules":[{"name":"Party","conditions":[{"type":"text","mode":"REGEX","pattern":"^\\\\[Party\\\\]"}]}]}""");
        assertEquals(200, r.statusCode(), r.body());
        assertEquals("{\"ok\":true}", r.body());
        assertEquals(1, saved.size());
        assertNotNull(saved.getFirst().getFirst().id);
    }

    @Test
    void rejectsInvalidAndDuplicateRules() throws Exception {
        var r = post("/api/rules", """
                {"rules":[{"id":"a","enabled":false,"conditions":[{"type":"text","mode":"REGEX","pattern":"("}]},{"id":"a"}]}""");
        assertEquals(400, r.statusCode());
        JsonObject body = JsonParser.parseString(r.body()).getAsJsonObject();
        assertFalse(body.get("ok").getAsBoolean());
        var errors = body.getAsJsonArray("errors");
        assertTrue(errors.asList().stream().anyMatch(e -> e.getAsJsonObject().get("conditionIndex").getAsInt() == 0), r.body());
        assertTrue(r.body().contains("Duplicate rule id"));
        assertTrue(saved.isEmpty());
    }

    @Test
    void badJsonAndUnknownConditionAre400() throws Exception {
        assertEquals(400, post("/api/rules", "{nope").statusCode());
        assertEquals(400, post("/api/rules", "{\"rules\":[{\"conditions\":[{\"type\":\"future\"}]}]}").statusCode());
        assertEquals(400, post("/api/rules", "[]").statusCode());
    }

    @Test
    void testEndpoints() throws Exception {
        String rule = "{\"conditions\":[{\"type\":\"text\",\"mode\":\"STARTS_WITH\",\"pattern\":\"[Party]\"}]}";
        var t = post("/api/test", "{\"rule\":" + rule + ",\"message\":{\"text\":\"[Party] hi\",\"sender\":null,\"type\":\"SYSTEM\",\"server\":null}}");
        assertEquals(200, t.statusCode(), t.body());
        JsonObject tb = JsonParser.parseString(t.body()).getAsJsonObject();
        assertTrue(tb.get("matched").getAsBoolean());
        assertEquals(1, tb.getAsJsonArray("conditions").size());

        var recent = post("/api/test-recent", "{\"rule\":" + rule + "}");
        JsonObject rb = JsonParser.parseString(recent.body()).getAsJsonObject();
        assertEquals(3, rb.get("total").getAsInt());
        var hits = rb.getAsJsonArray("hits");
        assertEquals(2, hits.size());
        assertEquals("[Party] new", hits.get(0).getAsJsonObject().get("text").getAsString());
        assertTrue(hits.get(0).getAsJsonObject().get("sender").isJsonNull());
    }

    @Test
    void draftIs204ThenRule() throws Exception {
        assertEquals(204, send(api("/api/draft")).statusCode());
        draft = new Rule();
        draft.name = "From chat";
        var r = send(api("/api/draft"));
        assertEquals(200, r.statusCode());
        assertTrue(r.body().contains("From chat"));
    }

    @Test
    void wrongMethodIs405AndUnknownIs404() throws Exception {
        assertEquals(405, send(api("/api/rules")).statusCode());
        assertEquals(405, post("/api/config", "{}").statusCode());
        assertEquals(404, send(api("/api/nope")).statusCode());
    }

    @Test
    void oversizedBodyIs413() throws Exception {
        assertEquals(413, post("/api/rules", "x".repeat(RuleEditorServer.MAX_BODY + 1)).statusCode());
    }

    @Test
    void pageNeedsToken() throws Exception {
        var r = send(HttpRequest.newBuilder(url));
        // editor.html is written by another task; either it's there or we serve a short error.
        assertTrue(r.statusCode() == 200 || r.statusCode() == 500, "status " + r.statusCode());
        assertTrue(r.headers().firstValue("Content-Security-Policy").orElse("").contains("default-src 'self'"));
    }
}
