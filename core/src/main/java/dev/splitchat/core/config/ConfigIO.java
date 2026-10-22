package dev.splitchat.core.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonDeserializer;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.JsonSerializationContext;
import com.google.gson.JsonSerializer;
import com.google.gson.reflect.TypeToken;
import dev.splitchat.core.filter.Condition;
import dev.splitchat.core.filter.MessageType;
import dev.splitchat.core.filter.Rule;
import dev.splitchat.core.filter.TextMode;

import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;

/** Reads and writes config/splitchat.json, and Rule-set import/export. */
public final class ConfigIO {

    /** Condition "type" discriminator values. */
    private static final Map<String, Class<? extends Condition>> CONDITION_TYPES = Map.of(
            "text", Condition.Text.class,
            "sender", Condition.Sender.class,
            "messageType", Condition.Type.class,
            "server", Condition.Server.class,
            "formatting", Condition.Formatting.class);

    /** The one Gson for config files and Rule editor JSON. Conditions carry a "type" field. */
    public static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting()
            .disableHtmlEscaping()
            .registerTypeAdapter(Condition.class, new ConditionAdapter())
            .create();

    private static final Type RULE_LIST = new TypeToken<List<Rule>>() {}.getType();

    /**
     * MIGRATIONS.get(i) upgrades the JSON from schema i+1 to i+2, before binding.
     * To change the format: bump SplitChatConfig.CURRENT_SCHEMA and append a step, e.g.
     * {@code root -> root.add("profiles", new JsonObject())}.
     */
    private static final List<Consumer<JsonObject>> MIGRATIONS = List.of();

    public record LoadResult(SplitChatConfig config, List<String> warnings) {}

    private ConfigIO() {}

    /** Never throws: problems come back as warnings with defaults. A missing file is created; a corrupt one is backed up first. */
    public static LoadResult load(Path path) {
        List<String> warnings = new ArrayList<>();
        String json;
        try {
            json = Files.readString(path);
        } catch (NoSuchFileException e) {
            SplitChatConfig defaults = new SplitChatConfig();
            trySave(path, defaults, warnings);
            return new LoadResult(defaults, warnings);
        } catch (IOException e) {
            // Unreadable but present: don't overwrite it.
            warnings.add("Could not read " + path + " (" + e + "); using defaults");
            return new LoadResult(new SplitChatConfig(), warnings);
        }
        try {
            JsonObject root = JsonParser.parseString(json).getAsJsonObject();
            migrate(root, warnings);
            dropUnknownConditions(root.get("rules"), warnings);
            return new LoadResult(normalize(GSON.fromJson(root, SplitChatConfig.class)), warnings);
        } catch (RuntimeException e) { // malformed JSON or wrong shapes
            SplitChatConfig defaults = new SplitChatConfig();
            Path backup = path.resolveSibling(path.getFileName() + ".broken-"
                    + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss")));
            try {
                Files.move(path, backup, StandardCopyOption.REPLACE_EXISTING);
                warnings.add("Config was corrupt (" + e.getMessage() + "); moved it to " + backup.getFileName() + " and reset to defaults");
                trySave(path, defaults, warnings);
            } catch (IOException io) {
                warnings.add("Config was corrupt (" + e.getMessage() + ") and could not be backed up (" + io + "); using defaults without saving");
            }
            return new LoadResult(defaults, warnings);
        }
    }

    /** Atomic: writes a temp file next to the config, then moves it over. */
    public static void save(Path path, SplitChatConfig config) throws IOException {
        Path dir = path.toAbsolutePath().getParent();
        Files.createDirectories(dir);
        Path tmp = Files.createTempFile(dir, path.getFileName().toString(), ".tmp");
        try {
            Files.writeString(tmp, GSON.toJson(config));
            try {
                Files.move(tmp, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    /** {@code { "splitchat": 1, "rules": [...] }} for sharing. */
    public static String exportRules(List<Rule> rules) {
        JsonObject root = new JsonObject();
        root.addProperty("splitchat", 1);
        root.add("rules", GSON.toJsonTree(rules, RULE_LIST));
        return GSON.toJson(root);
    }

    /**
     * Accepts an export or a bare array of Rules. Imported Rules get fresh ids; unknown condition types are dropped.
     *
     * @throws JsonParseException if the text isn't a Rule set
     */
    public static List<Rule> importRules(String json) {
        JsonElement root = JsonParser.parseString(json);
        JsonElement rules = root.isJsonObject() ? root.getAsJsonObject().get("rules") : root;
        if (rules == null || !rules.isJsonArray()) throw new JsonParseException("Not a SplitChat rule set");
        dropUnknownConditions(rules, new ArrayList<>());
        List<Rule> result = GSON.fromJson(rules, RULE_LIST);
        result.removeIf(Objects::isNull);
        for (Rule rule : result) {
            normalize(rule).id = UUID.randomUUID().toString();
        }
        return result;
    }

    /** Fills nulls (from explicit JSON nulls or unknown enum names) with defaults so callers can trust every field. */
    public static Rule normalize(Rule rule) {
        Rule d = new Rule();
        if (rule.id == null || rule.id.isBlank()) rule.id = d.id;
        if (rule.name == null) rule.name = d.name;
        if (rule.match == null) rule.match = d.match;
        rule.conditions = rule.conditions == null ? new ArrayList<>() : new ArrayList<>(rule.conditions);
        rule.conditions.removeIf(Objects::isNull);
        if (rule.action == null) rule.action = d.action;
        if (rule.modifiers == null) rule.modifiers = d.modifiers;
        return rule;
    }

    static SplitChatConfig normalize(SplitChatConfig config) {
        SplitChatConfig d = new SplitChatConfig();
        if (config.defaultRoute == null) config.defaultRoute = d.defaultRoute;
        if (config.layout == null) config.layout = d.layout;
        config.senderPatterns = config.senderPatterns == null ? d.senderPatterns : new ArrayList<>(config.senderPatterns);
        config.senderPatterns.removeIf(Objects::isNull);
        config.rules = config.rules == null ? d.rules : new ArrayList<>(config.rules);
        config.rules.removeIf(Objects::isNull);
        config.rules.forEach(ConfigIO::normalize);
        return config;
    }

    private static void migrate(JsonObject root, List<String> warnings) {
        JsonElement v = root.get("schemaVersion");
        int version = v != null && v.isJsonPrimitive() && v.getAsJsonPrimitive().isNumber() ? Math.max(1, v.getAsInt()) : 1;
        if (version > SplitChatConfig.CURRENT_SCHEMA) {
            // Keep their number so the newer version doesn't re-migrate; settings we don't know are lost on our next save.
            warnings.add("Config was written by a newer SplitChat (schema " + version + "); loading what this version understands");
            return;
        }
        for (int i = version; i < SplitChatConfig.CURRENT_SCHEMA; i++) {
            MIGRATIONS.get(i - 1).accept(root);
        }
        root.addProperty("schemaVersion", SplitChatConfig.CURRENT_SCHEMA);
    }

    /** Removes conditions whose "type" this version doesn't know, so one future condition doesn't wipe the whole config. */
    private static void dropUnknownConditions(JsonElement rules, List<String> warnings) {
        if (rules == null || !rules.isJsonArray()) return;
        for (JsonElement rule : rules.getAsJsonArray()) {
            if (!rule.isJsonObject() || !(rule.getAsJsonObject().get("conditions") instanceof JsonArray conditions)) continue;
            for (int i = conditions.size() - 1; i >= 0; i--) {
                JsonElement c = conditions.get(i);
                if (c.isJsonNull()) continue;
                String type = typeOf(c);
                if (type == null || !CONDITION_TYPES.containsKey(type)) {
                    conditions.remove(i);
                    warnings.add("Skipped unknown condition type '" + type + "' in rule " + rule.getAsJsonObject().get("name"));
                }
            }
        }
    }

    private static String typeOf(JsonElement condition) {
        if (!condition.isJsonObject()) return null;
        JsonElement t = condition.getAsJsonObject().get("type");
        return t != null && t.isJsonPrimitive() ? t.getAsString() : null;
    }

    private static void trySave(Path path, SplitChatConfig config, List<String> warnings) {
        try {
            save(path, config);
        } catch (IOException e) {
            warnings.add("Could not write " + path + " (" + e + ")");
        }
    }

    /** Condition records as JSON objects with a "type" discriminator; missing fields become safe defaults. */
    private static final class ConditionAdapter implements JsonSerializer<Condition>, JsonDeserializer<Condition> {
        private static final Gson PLAIN = new Gson();

        @Override
        public JsonElement serialize(Condition src, Type typeOfSrc, JsonSerializationContext context) {
            JsonObject out = new JsonObject();
            CONDITION_TYPES.forEach((name, cls) -> {
                if (cls == src.getClass()) out.addProperty("type", name);
            });
            PLAIN.toJsonTree(src).getAsJsonObject().entrySet().forEach(e -> out.add(e.getKey(), e.getValue()));
            return out;
        }

        @Override
        public Condition deserialize(JsonElement json, Type typeOfT, JsonDeserializationContext context) {
            String type = typeOf(json);
            Class<? extends Condition> cls = type == null ? null : CONDITION_TYPES.get(type);
            if (cls == null) throw new JsonParseException("Unknown condition type '" + type + "'");
            return switch (PLAIN.fromJson(json, cls)) {
                case Condition.Text t -> new Condition.Text(t.mode() == null ? TextMode.CONTAINS : t.mode(),
                        t.pattern() == null ? "" : t.pattern(), t.caseSensitive(), t.invert(), t.matchRaw());
                case Condition.Sender s -> new Condition.Sender(s.names() == null ? List.of()
                        : s.names().stream().filter(Objects::nonNull).toList(), s.negate());
                case Condition.Type t -> {
                    EnumSet<MessageType> types = EnumSet.noneOf(MessageType.class);
                    if (t.types() != null) t.types().stream().filter(Objects::nonNull).forEach(types::add); // unknown names bind as null
                    yield new Condition.Type(types);
                }
                case Condition.Server s -> new Condition.Server(s.pattern() == null ? "" : s.pattern(), s.singleplayer());
                case Condition.Formatting f -> f;
            };
        }
    }
}
