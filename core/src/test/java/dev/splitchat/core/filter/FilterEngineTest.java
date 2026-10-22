package dev.splitchat.core.filter;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class FilterEngineTest {

    // ---- helpers -------------------------------------------------------------------------------

    private static IncomingMessage msg(String text) {
        return new Msg(text).build();
    }

    /** Small builder so tests only spell out the fields they care about. */
    private static final class Msg {
        String text, raw, sender, server = "play.example.net", self = "Me";
        UUID uuid;
        MessageType type = MessageType.SYSTEM;
        FormattingInfo formatting = FormattingInfo.NONE;

        Msg(String text) { this.text = text; this.raw = text; }
        Msg raw(String r) { raw = r; return this; }
        Msg sender(String s) { sender = s; return this; }
        Msg uuid(UUID u) { uuid = u; return this; }
        Msg type(MessageType t) { type = t; return this; }
        Msg server(String s) { server = s; return this; }
        Msg formatting(FormattingInfo f) { formatting = f; return this; }

        IncomingMessage build() {
            return new IncomingMessage(text, raw, sender, uuid, type, server, self, formatting);
        }
    }

    private static Rule rule(String id, Route action, boolean stopHere, Condition... conditions) {
        Rule r = new Rule();
        r.id = id;
        r.action = action;
        r.stopHere = stopHere;
        r.conditions = new ArrayList<>(Arrays.asList(conditions));
        return r;
    }

    private static Condition.Text text(TextMode mode, String pattern) {
        return new Condition.Text(mode, pattern, false, false, false);
    }

    private static boolean passes(Condition c, IncomingMessage m) {
        Rule r = rule("r", Route.SECONDARY, true, c);
        RuleTestResult result = FilterEngine.test(r, m);
        assertEquals(List.of(), result.errors());
        // the fast path must agree with the tester
        assertEquals(result.matched(), new FilterEngine(List.of(r), Route.MAIN).evaluate(m).matchedRuleId() != null);
        return result.matched();
    }

    private static String detail(Condition c, IncomingMessage m) {
        return FilterEngine.test(rule("r", Route.SECONDARY, true, c), m).conditions().get(0).detail();
    }

    private static List<String> errorMessages(Rule r) {
        return FilterEngine.validate(r).stream().map(RuleError::message).toList();
    }

    // ---- text ----------------------------------------------------------------------------------

    @Test
    void plainTextModes() {
        IncomingMessage m = msg("[Party] Steve: hello");
        assertTrue(passes(text(TextMode.CONTAINS, "steve"), m));
        assertFalse(passes(text(TextMode.CONTAINS, "alex"), m));
        assertTrue(passes(text(TextMode.EXACT, "[party] steve: HELLO"), m));
        assertFalse(passes(text(TextMode.EXACT, "[Party] Steve"), m));
        assertTrue(passes(text(TextMode.STARTS_WITH, "[PARTY]"), m));
        assertFalse(passes(text(TextMode.STARTS_WITH, "Steve"), m));
        assertTrue(passes(text(TextMode.ENDS_WITH, "Hello"), m));
        assertFalse(passes(text(TextMode.ENDS_WITH, "[Party]"), m));
    }

    @Test
    void caseSensitivity() {
        IncomingMessage m = msg("Hello World");
        assertFalse(passes(new Condition.Text(TextMode.CONTAINS, "hello", true, false, false), m));
        assertTrue(passes(new Condition.Text(TextMode.CONTAINS, "Hello", true, false, false), m));
        assertFalse(passes(new Condition.Text(TextMode.REGEX, "^hello", true, false, false), m));
        assertTrue(passes(new Condition.Text(TextMode.REGEX, "^hello", false, false, false), m));
        assertFalse(passes(new Condition.Text(TextMode.WORDS, "world", true, false, false), m));
        assertTrue(passes(new Condition.Text(TextMode.WORDS, "world", false, false, false), m));
    }

    @Test
    void invertFlipsResult() {
        IncomingMessage m = msg("buy my stuff");
        assertFalse(passes(new Condition.Text(TextMode.CONTAINS, "buy", false, true, false), m));
        assertTrue(passes(new Condition.Text(TextMode.CONTAINS, "sell", false, true, false), m));
        assertTrue(passes(new Condition.Text(TextMode.REGEX, "s[e]ll", false, true, false), m));
    }

    @Test
    void matchRawUsesFormattingCodes() {
        IncomingMessage m = new Msg("Steve: hi").raw("§6Steve§r: hi").build();
        assertTrue(passes(new Condition.Text(TextMode.CONTAINS, "§6", false, false, true), m));
        assertFalse(passes(new Condition.Text(TextMode.CONTAINS, "§6", false, false, false), m));
    }

    @Test
    void regexUsesFind() {
        assertTrue(passes(text(TextMode.REGEX, "\\d{3}"), msg("code 12345 here")));
        assertFalse(passes(text(TextMode.REGEX, "^\\d"), msg("code 1")));
    }

    @Test
    void wordsMatchWholeWordsOnly() {
        Condition c = text(TextMode.WORDS, "trade, wts , wtb,,");
        assertTrue(passes(c, msg("WTS diamond sword")));
        assertTrue(passes(c, msg("anyone want to trade?")));
        assertFalse(passes(c, msg("trader joe")));
        assertFalse(passes(c, msg("nothing here")));
    }

    @Test
    void wordsEscapeRegexMetacharacters() {
        Condition c = text(TextMode.WORDS, "c++, a.b");
        assertTrue(passes(c, msg("I love c++ a lot")));
        assertTrue(passes(c, msg("c++")));
        assertTrue(passes(c, msg("see a.b now")));
        assertFalse(passes(c, msg("see axb now")), "dot must be literal");
        assertFalse(passes(c, msg("abc++")), "must be a whole word");
    }

    @Test
    @Timeout(5)
    void catastrophicBacktrackingIsCutOff() {
        IncomingMessage m = msg("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaa!");
        // Modern JDKs memoize the textbook "(a+)+$", so one more nesting level is needed to blow up.
        assertFalse(passes(text(TextMode.REGEX, "(a+)+$"), m));
        Condition evil = text(TextMode.REGEX, "((a+)+)+$");
        assertFalse(passes(evil, m));
        assertEquals("regex took too long", detail(evil, m));
        // invert must not turn a timeout into a pass
        assertFalse(passes(new Condition.Text(TextMode.REGEX, "((a+)+)+$", false, true, false), m));
    }

    // ---- sender --------------------------------------------------------------------------------

    @Test
    void senderByName() {
        Condition c = new Condition.Sender(List.of("Notch", "jeb_"), false);
        assertTrue(passes(c, new Msg("hi").sender("notch").build()));
        assertFalse(passes(c, new Msg("hi").sender("Alex").build()));
    }

    @Test
    void senderMe() {
        Condition c = new Condition.Sender(List.of("@me"), false);
        assertTrue(passes(c, new Msg("hi").sender("me").build()));
        assertFalse(passes(c, new Msg("hi").sender("Alex").build()));
    }

    @Test
    void senderByUuid() {
        UUID id = UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5");
        Condition c = new Condition.Sender(List.of(id.toString().toUpperCase()), false);
        assertTrue(passes(c, new Msg("hi").sender("Notch").uuid(id).build()));
        assertTrue(passes(c, new Msg("hi").uuid(id).build()));
        assertFalse(passes(c, new Msg("hi").sender("Notch").uuid(UUID.randomUUID()).build()));
    }

    @Test
    void senderNegateNeedsKnownSender() {
        Condition isNot = new Condition.Sender(List.of("Notch"), true);
        assertTrue(passes(isNot, new Msg("hi").sender("Alex").build()));
        assertFalse(passes(isNot, new Msg("hi").sender("Notch").build()));
        assertFalse(passes(isNot, msg("hi")));
        assertFalse(passes(new Condition.Sender(List.of("Notch"), false), msg("hi")));
        assertEquals("sender unknown", detail(isNot, msg("hi")));
        assertEquals("sender Alex", detail(isNot, new Msg("hi").sender("Alex").build()));
    }

    // ---- type / server / formatting ------------------------------------------------------------

    @Test
    void messageType() {
        Condition c = new Condition.Type(Set.of(MessageType.WHISPER_IN, MessageType.WHISPER_OUT));
        assertTrue(passes(c, new Msg("psst").type(MessageType.WHISPER_IN).build()));
        assertFalse(passes(c, new Msg("hi").type(MessageType.PLAYER_CHAT).build()));
    }

    @Test
    void serverGlob() {
        Condition c = new Condition.Server("*.hypixel.net", false);
        assertTrue(passes(c, new Msg("x").server("mc.hypixel.net").build()));
        assertTrue(passes(c, new Msg("x").server("MC.Hypixel.NET:25565").build()));
        assertFalse(passes(c, new Msg("x").server("hypixel.net.evil.com").build()));
        assertFalse(passes(c, new Msg("x").server(null).build()), "singleplayer not ticked");
        assertTrue(passes(new Condition.Server("play.ex?mple.net", false), new Msg("x").server("play.example.net").build()));
        Condition withPort = new Condition.Server("localhost:25566", false);
        assertTrue(passes(withPort, new Msg("x").server("localhost:25566").build()));
        assertFalse(passes(withPort, new Msg("x").server("localhost:25565").build()));
    }

    @Test
    void serverSingleplayer() {
        Condition spOnly = new Condition.Server("", true);
        assertTrue(passes(spOnly, new Msg("x").server(null).build()));
        assertFalse(passes(spOnly, new Msg("x").server("mc.hypixel.net").build()));
        Condition both = new Condition.Server("*.hypixel.net", true);
        assertTrue(passes(both, new Msg("x").server(null).build()));
        assertTrue(passes(both, new Msg("x").server("mc.hypixel.net").build()));
    }

    @Test
    void formatting() {
        IncomingMessage m = new Msg("x").formatting(new FormattingInfo(Set.of("gold", "#ffaa00"), true, false)).build();
        assertTrue(passes(new Condition.Formatting("GOLD", null, null), m));
        assertTrue(passes(new Condition.Formatting("#FFAA00", true, false), m));
        assertFalse(passes(new Condition.Formatting("red", null, null), m));
        assertFalse(passes(new Condition.Formatting(null, false, null), m));
        assertFalse(passes(new Condition.Formatting(null, null, true), m));
        assertEquals("no click event", detail(new Condition.Formatting(null, null, true), m));
    }

    // ---- rule combination and routing ----------------------------------------------------------

    @Test
    void allVersusAny() {
        Rule r = rule("r", Route.SECONDARY, true, text(TextMode.CONTAINS, "a"), text(TextMode.CONTAINS, "b"));
        assertFalse(FilterEngine.test(r, msg("a only")).matched());
        assertTrue(FilterEngine.test(r, msg("a and b")).matched());
        r.match = MatchMode.ANY;
        assertTrue(FilterEngine.test(r, msg("a only")).matched());
        assertFalse(FilterEngine.test(r, msg("nothing")).matched());
    }

    @Test
    void firstMatchSetsRouteAndModifiersStack() {
        Rule party = rule("party", Route.SECONDARY, false, text(TextMode.STARTS_WITH, "[Party]"));
        party.modifiers = new Modifiers(null, "#00ff00");
        Rule ping = rule("ping", Route.HIDE, false, text(TextMode.CONTAINS, "steve"));
        ping.modifiers = new Modifiers("minecraft:block.note_block.pling", "#ff0000");
        Rule stop = rule("stop", Route.BOTH, true, text(TextMode.CONTAINS, "!"));
        Rule after = rule("after", Route.MAIN, true, text(TextMode.CONTAINS, "hi"));
        after.modifiers = new Modifiers("minecraft:other", null);
        FilterEngine engine = new FilterEngine(List.of(party, ping, stop, after), Route.MAIN);

        Decision d = engine.evaluate(msg("[Party] steve: hi!"));
        assertEquals(Route.SECONDARY, d.route());
        assertEquals("party", d.matchedRuleId());
        assertEquals(new Modifiers("minecraft:block.note_block.pling", "#00ff00"), d.modifiers());

        // without "!" the stop rule doesn't match, so "after" adds nothing new (sound already set)
        assertEquals(new Modifiers("minecraft:block.note_block.pling", "#00ff00"), engine.evaluate(msg("[Party] steve: hi")).modifiers());

        // only a later rule matches: it sets the route
        Decision later = engine.evaluate(msg("hi"));
        assertEquals(Route.MAIN, later.route());
        assertEquals("after", later.matchedRuleId());
        assertEquals(new Modifiers("minecraft:other", null), later.modifiers());
    }

    @Test
    void stopHereEndsEvaluation() {
        Rule first = rule("first", Route.SECONDARY, true, text(TextMode.CONTAINS, "x"));
        Rule second = rule("second", Route.MAIN, true, text(TextMode.CONTAINS, "x"));
        second.modifiers = new Modifiers("minecraft:ding", null);
        Decision d = new FilterEngine(List.of(first, second), Route.MAIN).evaluate(msg("x"));
        assertEquals(new Decision(Route.SECONDARY, Modifiers.NONE, "first"), d);
    }

    @Test
    void noMatchUsesDefaultRoute() {
        Rule r = rule("r", Route.HIDE, true, text(TextMode.CONTAINS, "spam"));
        r.modifiers = new Modifiers("minecraft:ding", null);
        assertEquals(new Decision(Route.BOTH, Modifiers.NONE, null), new FilterEngine(List.of(r), Route.BOTH).evaluate(msg("hello")));
    }

    @Test
    void disabledAndInvalidRulesAreSkipped() {
        Rule disabled = rule("disabled", Route.HIDE, true, text(TextMode.CONTAINS, "x"));
        disabled.enabled = false;
        Rule disabledBad = rule("disabledBad", Route.HIDE, true, text(TextMode.REGEX, "("));
        disabledBad.enabled = false;
        Rule bad = rule("bad", Route.HIDE, true, text(TextMode.REGEX, "(x"));
        Rule good = rule("good", Route.SECONDARY, true, text(TextMode.CONTAINS, "x"));
        FilterEngine engine = new FilterEngine(List.of(disabled, disabledBad, bad, good), Route.MAIN);
        assertEquals("good", engine.evaluate(msg("x")).matchedRuleId());
        assertEquals(1, engine.errors().size(), "errors only for enabled rules");
        assertEquals("bad", engine.errors().get(0).ruleId());
        assertEquals(0, engine.errors().get(0).conditionIndex());
    }

    @Test
    void ruleWithoutConditionsNeverMatches() {
        Rule empty = rule("empty", Route.HIDE, true);
        FilterEngine engine = new FilterEngine(List.of(empty), Route.MAIN);
        assertNull(engine.evaluate(msg("x")).matchedRuleId());
        assertEquals(List.of(new RuleError("empty", -1, "Add at least one condition")), engine.errors());
    }

    // ---- validate ------------------------------------------------------------------------------

    @Test
    void validateBadRegexIsOneLineWithPosition() {
        List<RuleError> errs = FilterEngine.validate(rule("r", Route.MAIN, true, text(TextMode.CONTAINS, "ok"), text(TextMode.REGEX, "a[b")));
        assertEquals(1, errs.size());
        assertEquals(1, errs.get(0).conditionIndex());
        assertTrue(errs.get(0).message().startsWith("Bad regex: "), errs.get(0).message());
        assertTrue(errs.get(0).message().contains("at position"), errs.get(0).message());
        assertFalse(errs.get(0).message().contains("\n"));
    }

    @Test
    void validateEmptyValues() {
        assertEquals(List.of("Enter a regex"), errorMessages(rule("r", Route.MAIN, true, text(TextMode.REGEX, ""))));
        assertEquals(List.of("Enter at least one word"), errorMessages(rule("r", Route.MAIN, true, text(TextMode.WORDS, " , ,"))));
        assertEquals(List.of("Enter text to match"), errorMessages(rule("r", Route.MAIN, true, text(TextMode.CONTAINS, ""))));
        assertEquals(List.of("Enter at least one player name"), errorMessages(rule("r", Route.MAIN, true, new Condition.Sender(List.of(" "), false))));
        assertEquals(List.of("Pick at least one message type"), errorMessages(rule("r", Route.MAIN, true, new Condition.Type(Set.of()))));
        assertEquals(List.of("Enter a server address or tick singleplayer"), errorMessages(rule("r", Route.MAIN, true, new Condition.Server("", false))));
        assertEquals(List.of("Pick at least one formatting check"), errorMessages(rule("r", Route.MAIN, true, new Condition.Formatting(null, null, null))));
        assertEquals(List.of(), errorMessages(rule("r", Route.MAIN, true, new Condition.Server("", true))));
    }

    @Test
    void validateIsNullSafe() {
        Rule r = rule("r", null, true, (Condition) null, new Condition.Text(null, null, false, false, false),
                new Condition.Text(TextMode.CONTAINS, null, false, false, false), new Condition.Sender(null, false),
                new Condition.Type(null), new Condition.Server(null, false));
        r.name = null;
        r.match = null;
        r.modifiers = null;
        assertEquals(List.of("Pick ALL or ANY", "Pick an action", "Condition is empty", "Pick a text mode", "Enter text to match",
                "Enter at least one player name", "Pick at least one message type", "Enter a server address or tick singleplayer"), errorMessages(r));

        Rule noConditions = rule("n", Route.MAIN, true);
        noConditions.conditions = null;
        assertEquals(List.of(new RuleError("n", -1, "Add at least one condition")), FilterEngine.validate(noConditions));
        assertFalse(FilterEngine.validate(null).isEmpty());

        Rule nullModifiers = rule("m", Route.SECONDARY, true, text(TextMode.CONTAINS, "x"));
        nullModifiers.modifiers = null;
        assertEquals(Modifiers.NONE, new FilterEngine(List.of(nullModifiers), Route.MAIN).evaluate(msg("x")).modifiers());
    }

    // ---- test() --------------------------------------------------------------------------------

    @Test
    void testReportsEveryCondition() {
        Rule r = rule("r", Route.SECONDARY, true,
                text(TextMode.REGEX, "^\\[party\\]"),
                text(TextMode.CONTAINS, "alex"),
                new Condition.Sender(List.of("Steve"), false),
                new Condition.Server("*.hypixel.net", false));
        r.enabled = false; // ignored by test()
        IncomingMessage m = new Msg("[Party] Steve: hi").sender("Steve").server("mc.hypixel.net").build();
        RuleTestResult result = FilterEngine.test(r, m);
        assertFalse(result.matched());
        assertEquals(List.of(
                new RuleTestResult.ConditionResult(0, true, "matched \"[Party]\""),
                new RuleTestResult.ConditionResult(1, false, "no match"),
                new RuleTestResult.ConditionResult(2, true, "sender Steve"),
                new RuleTestResult.ConditionResult(3, true, "server mc.hypixel.net")), result.conditions());
        r.match = MatchMode.ANY;
        assertTrue(FilterEngine.test(r, m).matched());
    }

    @Test
    void testPlainDetailShowsOriginalCase() {
        assertEquals("matched \"Steve\"", detail(text(TextMode.CONTAINS, "steve"), msg("Hi Steve!")));
        assertEquals("matched \"buy\" (inverted)", detail(new Condition.Text(TextMode.CONTAINS, "buy", false, true, false), msg("buy")));
    }

    @Test
    void testWithInvalidRuleReturnsErrors() {
        RuleTestResult result = FilterEngine.test(rule("r", Route.MAIN, true, text(TextMode.REGEX, "(")), msg("x"));
        assertFalse(result.matched());
        assertTrue(result.conditions().isEmpty());
        assertEquals(1, result.errors().size());
    }
}
