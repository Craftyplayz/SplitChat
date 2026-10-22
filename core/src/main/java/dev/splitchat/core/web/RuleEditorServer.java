package dev.splitchat.core.web;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import dev.splitchat.core.config.ConfigIO;
import dev.splitchat.core.config.SplitChatConfig;
import dev.splitchat.core.filter.FilterEngine;
import dev.splitchat.core.filter.FormattingInfo;
import dev.splitchat.core.filter.IncomingMessage;
import dev.splitchat.core.filter.MatchMode;
import dev.splitchat.core.filter.MessageType;
import dev.splitchat.core.filter.Route;
import dev.splitchat.core.filter.Rule;
import dev.splitchat.core.filter.RuleError;
import dev.splitchat.core.filter.TextMode;

import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Local HTTP server for the Rule editor page (ADR 0002). Bound to 127.0.0.1 on a random port.
 *
 * <pre>
 * Page:  GET /?token=T                     editor.html (403 without the right token)
 * API:   every /api/* request needs header X-SplitChat-Token: T. JSON, utf-8.
 *        Rule JSON = ConfigIO.GSON form (conditions carry "type": text|sender|messageType|server|formatting).
 *  GET  /api/config        -> { rules: [Rule], defaultRoute: "MAIN",
 *                               meta: { routes, messageTypes, textModes, matchModes } }   (enum names)
 *  POST /api/rules         { rules: [Rule] } -> 200 { ok: true }
 *                          | 400 { ok: false, errors: [ { ruleId, conditionIndex, message } ] }
 *                          every Rule is validated (disabled ones too); duplicate ids rejected; missing ids filled
 *  POST /api/test          { rule: Rule, message: { text, sender|null, type: "SYSTEM", server|null } }
 *                          -> { matched, conditions: [ { index, passed, detail } ], errors: [RuleError] }
 *  POST /api/test-recent   { rule: Rule } -> { total, hits: [ { text, sender, type } ] (newest first), errors: [RuleError] }
 *  GET  /api/draft         -> 200 Rule | 204 when there is no draft
 * Other errors: 400/403/404/405/413/500 with { error: "..." } (plain text for non-API paths).
 * Every request: Host must be 127.0.0.1:PORT and Origin, if present, http://127.0.0.1:PORT (else 403).
 * </pre>
 */
public final class RuleEditorServer {
    private static final System.Logger LOG = System.getLogger(RuleEditorServer.class.getName());
    static final int MAX_BODY = 1 << 20;
    private static final String CSP = "default-src 'self'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'; connect-src 'self'";
    private static final String OPEN_FROM_GAME = "Open the editor from the SplitChat settings screen in Minecraft.";

    private record Reply(int status, String contentType, byte[] body) {}

    private interface Handler {
        Reply handle(JsonElement body);
    }

    private record Endpoint(String method, Handler handler) {}

    private final EditorBackend backend;
    private final String token;
    private final Map<String, Endpoint> api;
    private HttpServer server;
    private ExecutorService executor;
    private URI url;

    public RuleEditorServer(EditorBackend backend) {
        this.backend = backend;
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        this.token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        this.api = Map.of(
                "/api/config", new Endpoint("GET", b -> getConfig()),
                "/api/rules", new Endpoint("POST", this::saveRules),
                "/api/test", new Endpoint("POST", this::test),
                "/api/test-recent", new Endpoint("POST", this::testRecent),
                "/api/draft", new Endpoint("GET", b -> draft()));
    }

    /** Starts the server if needed and returns the page URL including the token. */
    public synchronized URI start() throws IOException {
        if (server != null) return url;
        HttpServer s = HttpServer.create(new InetSocketAddress(InetAddress.getByAddress(new byte[]{127, 0, 0, 1}), 0), 0);
        executor = Executors.newFixedThreadPool(2, r -> {
            Thread t = new Thread(r, "SplitChat rule editor");
            t.setDaemon(true);
            return t;
        });
        s.setExecutor(executor);
        s.createContext("/", this::handle);
        s.start();
        server = s;
        url = URI.create("http://" + hostPort() + "/?token=" + token);
        return url;
    }

    public synchronized void stop() {
        if (server == null) return;
        server.stop(0);
        executor.shutdownNow();
        server = null;
        url = null;
    }

    /** Page URL, or null when stopped. */
    public synchronized URI url() {
        return url;
    }

    private String hostPort() {
        return "127.0.0.1:" + server.getAddress().getPort();
    }

    private void handle(HttpExchange ex) {
        try {
            Reply reply;
            try {
                reply = route(ex);
            } catch (Exception e) {
                LOG.log(System.Logger.Level.WARNING, "Rule editor request failed", e);
                reply = error(500, "Internal error");
            }
            var h = ex.getResponseHeaders();
            h.set("Cache-Control", "no-store");
            h.set("X-Content-Type-Options", "nosniff");
            h.set("Referrer-Policy", "no-referrer");
            h.set("Content-Security-Policy", CSP);
            if (reply.body == null) {
                ex.sendResponseHeaders(reply.status, -1);
            } else {
                h.set("Content-Type", reply.contentType);
                ex.sendResponseHeaders(reply.status, reply.body.length);
                ex.getResponseBody().write(reply.body);
            }
        } catch (IOException e) {
            LOG.log(System.Logger.Level.DEBUG, "Rule editor client went away", e);
        } finally {
            ex.close();
        }
    }

    private Reply route(HttpExchange ex) throws IOException {
        var headers = ex.getRequestHeaders();
        // Host check blocks DNS rebinding; Origin check blocks other websites' fetches.
        if (!hostPort().equals(headers.getFirst("Host"))) return text(403, "Forbidden");
        String origin = headers.getFirst("Origin");
        if (origin != null && !origin.equals("http://" + hostPort())) return text(403, "Forbidden");

        String path = ex.getRequestURI().getRawPath();
        String method = ex.getRequestMethod();
        if (path.equals("/")) {
            if (!method.equals("GET")) return text(405, "Method not allowed");
            if (!tokenMatches(queryToken(ex.getRequestURI().getRawQuery()))) return text(403, OPEN_FROM_GAME);
            return page();
        }
        if (!path.startsWith("/api/")) return text(404, "Not found");
        if (!tokenMatches(headers.getFirst("X-SplitChat-Token"))) return error(403, "Forbidden");
        Endpoint endpoint = api.get(path);
        if (endpoint == null) return error(404, "Not found");
        if (!endpoint.method.equals(method)) return error(405, "Method not allowed");

        JsonElement body = null;
        if (method.equals("POST")) {
            byte[] bytes = ex.getRequestBody().readNBytes(MAX_BODY + 1);
            if (bytes.length > MAX_BODY) return error(413, "Request body too large");
            try {
                body = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8));
            } catch (JsonParseException e) {
                return error(400, "Invalid JSON: " + e.getMessage());
            }
        }
        try {
            return endpoint.handler.handle(body);
        } catch (JsonParseException e) {
            return error(400, e.getMessage());
        }
    }

    private boolean tokenMatches(String candidate) {
        return candidate != null && MessageDigest.isEqual(token.getBytes(StandardCharsets.UTF_8), candidate.getBytes(StandardCharsets.UTF_8));
    }

    private static String queryToken(String rawQuery) {
        if (rawQuery == null) return null;
        for (String part : rawQuery.split("&")) {
            if (part.startsWith("token=")) return URLDecoder.decode(part.substring(6), StandardCharsets.UTF_8);
        }
        return null;
    }

    private Reply page() throws IOException {
        try (InputStream in = RuleEditorServer.class.getResourceAsStream("/splitchat/editor.html")) {
            if (in == null) return text(500, "The Rule editor page is missing from the SplitChat jar.");
            return new Reply(200, "text/html; charset=utf-8", in.readAllBytes());
        }
    }

    // --- endpoints ---

    private Reply getConfig() {
        SplitChatConfig config = backend.config();
        JsonObject meta = new JsonObject();
        meta.add("routes", names(Route.values()));
        meta.add("messageTypes", names(MessageType.values()));
        meta.add("textModes", names(TextMode.values()));
        meta.add("matchModes", names(MatchMode.values()));
        JsonObject out = new JsonObject();
        out.add("rules", ConfigIO.GSON.toJsonTree(config.rules == null ? List.of() : config.rules));
        out.addProperty("defaultRoute", (config.defaultRoute == null ? Route.MAIN : config.defaultRoute).name());
        out.add("meta", meta);
        return json(200, out);
    }

    private Reply saveRules(JsonElement body) {
        JsonElement array = object(body).get("rules");
        if (array == null || !array.isJsonArray()) throw new JsonParseException("Expected { \"rules\": [...] }");
        List<Rule> rules = new ArrayList<>();
        for (JsonElement e : array.getAsJsonArray()) rules.add(rule(e));
        List<RuleError> errors = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        for (Rule r : rules) {
            if (!ids.add(r.id)) errors.add(new RuleError(r.id, -1, "Duplicate rule id"));
            errors.addAll(FilterEngine.validate(r));
        }
        JsonObject out = new JsonObject();
        out.addProperty("ok", errors.isEmpty());
        if (!errors.isEmpty()) {
            out.add("errors", ConfigIO.GSON.toJsonTree(errors));
            return json(400, out);
        }
        backend.saveRules(rules);
        return json(200, out);
    }

    private Reply test(JsonElement body) {
        JsonObject req = object(body);
        Rule rule = rule(req.get("rule"));
        JsonObject msg = object(req.get("message"));
        String text = string(msg, "text");
        String server = string(msg, "server");
        String typeName = string(msg, "type");
        MessageType type;
        try {
            type = typeName == null ? MessageType.SYSTEM : MessageType.valueOf(typeName);
        } catch (IllegalArgumentException e) {
            throw new JsonParseException("Unknown message type '" + typeName + "'");
        }
        List<IncomingMessage> recent = backend.recentMessages();
        String selfName = recent.isEmpty() ? null : recent.getLast().selfName();
        IncomingMessage message = new IncomingMessage(text == null ? "" : text, text == null ? "" : text, string(msg, "sender"), null,
                type, server == null ? null : server.toLowerCase(Locale.ROOT), selfName, FormattingInfo.NONE);
        return json(200, ConfigIO.GSON.toJsonTree(FilterEngine.test(rule, message)));
    }

    private Reply testRecent(JsonElement body) {
        Rule rule = rule(object(body).get("rule"));
        List<IncomingMessage> recent = backend.recentMessages();
        List<RuleError> errors = FilterEngine.validate(rule);
        JsonArray hits = new JsonArray();
        if (errors.isEmpty()) {
            for (IncomingMessage m : recent.reversed()) {
                if (!FilterEngine.test(rule, m).matched()) continue;
                JsonObject hit = new JsonObject();
                hit.addProperty("text", m.text());
                hit.addProperty("sender", m.sender());
                hit.addProperty("type", m.type() == null ? null : m.type().name());
                hits.add(hit);
            }
        }
        JsonObject out = new JsonObject();
        out.addProperty("total", recent.size());
        out.add("hits", hits);
        out.add("errors", ConfigIO.GSON.toJsonTree(errors));
        return json(200, out);
    }

    private Reply draft() {
        Rule draft = backend.takeDraft();
        return draft == null ? new Reply(204, null, null) : json(200, ConfigIO.GSON.toJsonTree(ConfigIO.normalize(draft), Rule.class));
    }

    // --- helpers ---

    private static JsonObject object(JsonElement e) {
        if (e == null || !e.isJsonObject()) throw new JsonParseException("Expected a JSON object");
        return e.getAsJsonObject();
    }

    private static Rule rule(JsonElement e) {
        Rule rule = ConfigIO.GSON.fromJson(object(e), Rule.class);
        return ConfigIO.normalize(rule);
    }

    /** Blank strings count as absent. */
    private static String string(JsonObject o, String key) {
        JsonElement e = o.get(key);
        if (e == null || e.isJsonNull()) return null;
        if (!e.isJsonPrimitive()) throw new JsonParseException("'" + key + "' must be a string");
        String s = e.getAsString();
        return s.isBlank() && !key.equals("text") ? null : s;
    }

    private static JsonArray names(Enum<?>[] values) {
        JsonArray a = new JsonArray();
        for (Enum<?> v : values) a.add(v.name());
        return a;
    }

    /** JsonElement.toString() is compact and keeps explicit nulls (e.g. "sender": null in hits). */
    private static Reply json(int status, JsonElement body) {
        return new Reply(status, "application/json; charset=utf-8", body.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static Reply error(int status, String message) {
        JsonObject o = new JsonObject();
        o.addProperty("error", message);
        return json(status, o);
    }

    private static Reply text(int status, String message) {
        return new Reply(status, "text/plain; charset=utf-8", message.getBytes(StandardCharsets.UTF_8));
    }
}
