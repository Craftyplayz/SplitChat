package dev.splitchat.core.config;

import dev.splitchat.core.filter.Condition;
import dev.splitchat.core.filter.MatchMode;
import dev.splitchat.core.filter.MessageType;
import dev.splitchat.core.filter.Modifiers;
import dev.splitchat.core.filter.Route;
import dev.splitchat.core.filter.Rule;
import dev.splitchat.core.filter.TextMode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ConfigIOTest {
    @TempDir
    Path dir;

    private static Rule ruleWithAllConditions() {
        Rule r = new Rule();
        r.name = "All";
        r.match = MatchMode.ANY;
        r.action = Route.BOTH;
        r.modifiers = new Modifiers("minecraft:block.note_block.pling", null);
        r.conditions = List.of(
                new Condition.Text(TextMode.REGEX, "^\\[Party\\] <x>", true, false, true),
                new Condition.Sender(List.of("Steve", "@me"), true),
                new Condition.Type(EnumSet.of(MessageType.SYSTEM, MessageType.WHISPER_IN)),
                new Condition.Server("*.hypixel.net", true),
                new Condition.Formatting("gold", null, true));
        return r;
    }

    @Test
    void conditionsRoundTripWithTypeDiscriminator() throws Exception {
        SplitChatConfig cfg = new SplitChatConfig();
        cfg.rules.add(ruleWithAllConditions());
        Path file = dir.resolve("splitchat.json");
        ConfigIO.save(file, cfg);

        String json = Files.readString(file);
        for (String t : List.of("\"text\"", "\"sender\"", "\"messageType\"", "\"server\"", "\"formatting\"")) {
            assertTrue(json.contains("\"type\": " + t), t);
        }
        assertFalse(json.contains("highlightColor"), "nulls are not serialized");
        assertTrue(json.contains("<x>"), "no HTML escaping");

        var result = ConfigIO.load(file);
        assertEquals(List.of(), result.warnings());
        Rule back = result.config().rules.getFirst();
        Rule orig = cfg.rules.getFirst();
        assertEquals(orig.conditions, back.conditions);
        assertEquals(orig.modifiers, back.modifiers);
        assertEquals(orig.id, back.id);
        assertEquals(MatchMode.ANY, back.match);
        assertEquals(Route.BOTH, back.action);
    }

    @Test
    void missingFileWritesDefaults() {
        Path file = dir.resolve("sub/splitchat.json");
        var result = ConfigIO.load(file);
        assertTrue(Files.exists(file));
        assertEquals(SplitChatConfig.CURRENT_SCHEMA, result.config().schemaVersion);
        assertTrue(result.config().rules.isEmpty());
        assertEquals(List.of(), result.warnings());
    }

    @Test
    void corruptFileIsBackedUp() throws Exception {
        Path file = dir.resolve("splitchat.json");
        Files.writeString(file, "{ not json");
        var result = ConfigIO.load(file);
        assertEquals(1, result.warnings().size());
        assertNotNull(result.config().layout);
        try (var files = Files.list(dir)) {
            Path backup = files.filter(p -> p.getFileName().toString().startsWith("splitchat.json.broken-")).findFirst().orElseThrow();
            assertEquals("{ not json", Files.readString(backup));
        }
        assertTrue(Files.readString(file).contains("schemaVersion"), "defaults written");
    }

    @Test
    void nullsAreFilledAndUnknownConditionsSkipped() throws Exception {
        Path file = dir.resolve("splitchat.json");
        Files.writeString(file, """
                { "schemaVersion": 1, "layout": null, "defaultRoute": "NOPE", "senderPatterns": null,
                  "rules": [ null, { "id": null, "name": null, "match": null, "action": "WHAT", "modifiers": null,
                     "conditions": [ { "type": "future" }, null, { "type": "text" },
                                     { "type": "messageType", "types": ["SYSTEM", "BOGUS"] }, { "type": "sender" } ] } ] }
                """);
        var result = ConfigIO.load(file);
        assertEquals(1, result.warnings().size(), result.warnings().toString());
        SplitChatConfig cfg = result.config();
        assertNotNull(cfg.layout);
        assertEquals(Route.MAIN, cfg.defaultRoute);
        assertNotNull(cfg.senderPatterns);
        assertEquals(1, cfg.rules.size());
        Rule r = cfg.rules.getFirst();
        assertNotNull(r.id);
        assertNotNull(r.name);
        assertEquals(MatchMode.ALL, r.match);
        assertEquals(Route.SECONDARY, r.action);
        assertEquals(Modifiers.NONE, r.modifiers);
        assertEquals(List.of(
                new Condition.Text(TextMode.CONTAINS, "", false, false, false),
                new Condition.Type(Set.of(MessageType.SYSTEM)),
                new Condition.Sender(List.of(), false)), r.conditions);
    }

    @Test
    void newerSchemaLoadsWithWarning() throws Exception {
        Path file = dir.resolve("splitchat.json");
        Files.writeString(file, "{ \"schemaVersion\": 99, \"historySize\": 7, \"someNewThing\": true }");
        var result = ConfigIO.load(file);
        assertEquals(1, result.warnings().size());
        assertEquals(7, result.config().historySize);
    }

    @Test
    void importExportGivesFreshIds() {
        Rule r = ruleWithAllConditions();
        String exported = ConfigIO.exportRules(List.of(r));
        assertTrue(exported.contains("\"splitchat\": 1"));

        List<Rule> imported = ConfigIO.importRules(exported);
        assertEquals(1, imported.size());
        assertNotEquals(r.id, imported.getFirst().id);
        assertEquals(r.conditions, imported.getFirst().conditions);

        List<Rule> bare = ConfigIO.importRules("[{\"name\":\"x\",\"id\":\"same\"},{\"name\":\"y\",\"id\":\"same\"}]");
        assertEquals(2, bare.size());
        assertNotEquals(bare.get(0).id, bare.get(1).id);

        assertThrows(RuntimeException.class, () -> ConfigIO.importRules("{\"foo\": 1}"));
    }
}
