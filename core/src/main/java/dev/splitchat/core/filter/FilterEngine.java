package dev.splitchat.core.filter;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Compiles Rules once and evaluates them against incoming messages. Immutable and thread-safe;
 * build a new engine when the Rules change.
 */
public final class FilterEngine {

    /** A compiled condition. {@code detail} is null on the fast path; the live tester passes a builder. */
    @FunctionalInterface
    private interface Check {
        boolean test(IncomingMessage m, StringBuilder detail);
    }

    private record CompiledRule(String id, boolean any, Check[] checks, Route action, boolean stopHere, Modifiers modifiers) {
        boolean matches(IncomingMessage m) {
            for (Check c : checks) {
                if (c.test(m, null) == any) return any;
            }
            return !any;
        }
    }

    private final CompiledRule[] rules;
    private final Route defaultRoute;
    private final List<RuleError> errors;

    /** Compiles all Rules. Invalid enabled Rules are skipped and reported in {@link #errors()}. */
    public FilterEngine(List<Rule> rules, Route defaultRoute) {
        this.defaultRoute = Objects.requireNonNull(defaultRoute, "defaultRoute");
        List<CompiledRule> compiled = new ArrayList<>();
        List<RuleError> errs = new ArrayList<>();
        for (Rule rule : rules) {
            if (rule == null || !rule.enabled) continue;
            CompiledRule c = compile(rule, errs);
            if (c != null) compiled.add(c);
        }
        this.rules = compiled.toArray(new CompiledRule[0]);
        this.errors = List.copyOf(errs);
    }

    public Decision evaluate(IncomingMessage message) {
        Route route = null;
        Modifiers modifiers = Modifiers.NONE;
        String ruleId = null;
        for (CompiledRule rule : rules) {
            if (!rule.matches(message)) continue;
            if (route == null) {
                route = rule.action;
                ruleId = rule.id;
                modifiers = rule.modifiers;
            } else {
                modifiers = modifiers.mergeLater(rule.modifiers);
            }
            if (rule.stopHere) break;
        }
        return route == null ? new Decision(defaultRoute, Modifiers.NONE, null) : new Decision(route, modifiers, ruleId);
    }

    /** Problems found while compiling; the affected Rules are treated as disabled. */
    public List<RuleError> errors() {
        return errors;
    }

    /** Validates one Rule without building an engine (empty list = valid). */
    public static List<RuleError> validate(Rule rule) {
        List<RuleError> errs = new ArrayList<>();
        compile(rule, errs);
        return errs;
    }

    /** Evaluates a single Rule (ignoring its enabled flag) with per-condition detail, for the live tester. */
    public static RuleTestResult test(Rule rule, IncomingMessage message) {
        List<RuleError> errs = new ArrayList<>();
        CompiledRule compiled = compile(rule, errs);
        if (compiled == null) return new RuleTestResult(false, List.of(), errs);
        List<RuleTestResult.ConditionResult> results = new ArrayList<>();
        boolean all = true, any = false;
        for (int i = 0; i < compiled.checks.length; i++) {
            StringBuilder detail = new StringBuilder();
            boolean passed = compiled.checks[i].test(message, detail);
            results.add(new RuleTestResult.ConditionResult(i, passed, detail.toString()));
            all &= passed;
            any |= passed;
        }
        return new RuleTestResult(compiled.any ? any : all, results, List.of());
    }

    // ---- compilation ---------------------------------------------------------------------------

    /** Validates and compiles; adds problems to {@code errs} and returns null if there are any. */
    private static CompiledRule compile(Rule rule, List<RuleError> errs) {
        if (rule == null) {
            errs.add(new RuleError(null, -1, "Rule is empty"));
            return null;
        }
        int before = errs.size();
        String id = rule.id;
        if (rule.match == null) errs.add(new RuleError(id, -1, "Pick ALL or ANY"));
        if (rule.action == null) errs.add(new RuleError(id, -1, "Pick an action"));
        if (rule.conditions == null || rule.conditions.isEmpty()) {
            errs.add(new RuleError(id, -1, "Add at least one condition"));
            return null;
        }
        Check[] checks = new Check[rule.conditions.size()];
        for (int i = 0; i < checks.length; i++) {
            String problem;
            try {
                checks[i] = compile(rule.conditions.get(i));
                continue;
            } catch (InvalidCondition e) {
                problem = e.getMessage();
            }
            errs.add(new RuleError(id, i, problem));
        }
        if (errs.size() > before) return null;
        Modifiers mods = rule.modifiers == null ? Modifiers.NONE : rule.modifiers;
        return new CompiledRule(id, rule.match == MatchMode.ANY, checks, rule.action, rule.stopHere, mods);
    }

    /** Validation failure of one condition; the message is shown in the Rule editor. */
    private static final class InvalidCondition extends Exception {
        InvalidCondition(String message) {
            super(message, null, false, false);
        }
    }

    /** The one place that knows every Condition type. Add a case here for a new type. */
    private static Check compile(Condition condition) throws InvalidCondition {
        return switch (condition) {
            case null -> throw new InvalidCondition("Condition is empty");
            case Condition.Text t -> compileText(t);
            case Condition.Sender s -> compileSender(s);
            case Condition.Type t -> compileType(t);
            case Condition.Server s -> compileServer(s);
            case Condition.Formatting f -> compileFormatting(f);
        };
    }

    private static Check compileText(Condition.Text t) throws InvalidCondition {
        if (t.mode() == null) throw new InvalidCondition("Pick a text mode");
        String pattern = t.pattern();
        boolean invert = t.invert(), raw = t.matchRaw(), caseSensitive = t.caseSensitive();
        int flags = caseSensitive ? 0 : Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE;
        Pattern regex;
        switch (t.mode()) {
            case REGEX -> {
                if (pattern == null || pattern.isEmpty()) throw new InvalidCondition("Enter a regex");
                try {
                    regex = Pattern.compile(pattern, flags);
                } catch (PatternSyntaxException e) {
                    String at = e.getIndex() >= 0 ? " at position " + e.getIndex() : "";
                    throw new InvalidCondition("Bad regex: " + e.getDescription() + at);
                }
            }
            case WORDS -> {
                StringBuilder alt = new StringBuilder();
                for (String word : pattern == null ? new String[0] : pattern.split(",")) {
                    word = word.trim();
                    if (word.isEmpty()) continue;
                    if (!alt.isEmpty()) alt.append('|');
                    alt.append(Pattern.quote(word));
                }
                if (alt.isEmpty()) throw new InvalidCondition("Enter at least one word");
                // Lookarounds instead of \b so words that start or end with a symbol ("c++") still match.
                regex = Pattern.compile("(?<!\\w)(?:" + alt + ")(?!\\w)", flags | Pattern.UNICODE_CHARACTER_CLASS);
            }
            default -> {
                if (pattern == null || pattern.isEmpty()) throw new InvalidCondition("Enter text to match");
                return plainText(t.mode(), caseSensitive ? pattern : pattern.toLowerCase(Locale.ROOT), caseSensitive, raw, invert);
            }
        }
        return (m, detail) -> {
            String text = textOf(m, raw);
            boolean hit;
            try {
                Matcher matcher = regex.matcher(new BudgetedText(text));
                hit = matcher.find();
                if (detail != null) detail.append(hit ? matched(matcher.group()) : "no match");
            } catch (BudgetedText.Exceeded e) {
                if (detail != null) detail.append("regex took too long");
                return false;
            }
            if (invert && detail != null) detail.append(" (inverted)");
            return hit != invert;
        };
    }

    private static Check plainText(TextMode mode, String needle, boolean caseSensitive, boolean raw, boolean invert) {
        return (m, detail) -> {
            String text = textOf(m, raw);
            String hay = caseSensitive ? text : text.toLowerCase(Locale.ROOT);
            int at = switch (mode) {
                case CONTAINS -> hay.indexOf(needle);
                case EXACT -> hay.equals(needle) ? 0 : -1;
                case STARTS_WITH -> hay.startsWith(needle) ? 0 : -1;
                case ENDS_WITH -> hay.endsWith(needle) ? hay.length() - needle.length() : -1;
                default -> throw new IllegalStateException(mode.name());
            };
            if (detail != null) {
                // Lowercasing can change the length of a few exotic characters; then show the pattern itself.
                String shown = hay.length() == text.length() && at >= 0 ? text.substring(at, at + needle.length()) : needle;
                detail.append(at >= 0 ? matched(shown) : "no match");
                if (invert) detail.append(" (inverted)");
            }
            return (at >= 0) != invert;
        };
    }

    private static String textOf(IncomingMessage m, boolean raw) {
        String s = raw ? m.rawText() : m.text();
        return s == null ? "" : s;
    }

    private static String matched(String s) {
        return "matched \"" + (s.length() > 60 ? s.substring(0, 57) + "..." : s) + "\"";
    }

    private static Check compileSender(Condition.Sender s) throws InvalidCondition {
        Set<String> names = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        Set<UUID> uuids = new HashSet<>();
        boolean me = false;
        for (String entry : s.names() == null ? List.<String>of() : s.names()) {
            if (entry == null || entry.isBlank()) continue;
            entry = entry.trim();
            if (entry.equalsIgnoreCase("@me")) {
                me = true;
                continue;
            }
            UUID uuid = parseUuid(entry);
            if (uuid != null) uuids.add(uuid);
            else names.add(entry);
        }
        if (names.isEmpty() && uuids.isEmpty() && !me) throw new InvalidCondition("Enter at least one player name");
        boolean matchMe = me, negate = s.negate();
        return (m, detail) -> {
            String sender = m.sender();
            UUID uuid = m.senderUuid();
            // "is not X" also requires a known sender: an unknown sender is not evidence of "not X",
            // and passing would make negated rules catch every system message.
            if (sender == null && uuid == null) {
                if (detail != null) detail.append("sender unknown");
                return false;
            }
            boolean hit = (sender != null && (names.contains(sender) || (matchMe && sender.equalsIgnoreCase(m.selfName()))))
                    || (uuid != null && uuids.contains(uuid));
            if (detail != null) detail.append("sender ").append(sender != null ? sender : uuid.toString());
            return hit != negate;
        };
    }

    private static UUID parseUuid(String s) {
        if (s.length() != 36) return null; // UUID.fromString also accepts short non-canonical forms
        try {
            return UUID.fromString(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static Check compileType(Condition.Type t) throws InvalidCondition {
        EnumSet<MessageType> types = EnumSet.noneOf(MessageType.class);
        if (t.types() != null) t.types().stream().filter(Objects::nonNull).forEach(types::add);
        if (types.isEmpty()) throw new InvalidCondition("Pick at least one message type");
        return (m, detail) -> {
            if (detail != null) detail.append("type ").append(m.type());
            return types.contains(m.type());
        };
    }

    private static Check compileServer(Condition.Server s) throws InvalidCondition {
        String pattern = s.pattern() == null ? "" : s.pattern().trim();
        boolean singleplayer = s.singleplayer();
        if (pattern.isEmpty() && !singleplayer) throw new InvalidCondition("Enter a server address or tick singleplayer");
        Glob glob = pattern.isEmpty() ? null : new Glob(pattern);
        return (m, detail) -> {
            if (detail != null) detail.append(m.singleplayer() ? "singleplayer" : "server " + m.serverAddress());
            if (m.singleplayer()) return singleplayer;
            return glob != null && glob.matches(m.serverAddress());
        };
    }

    private static Check compileFormatting(Condition.Formatting f) throws InvalidCondition {
        String color = f.color() == null || f.color().isBlank() ? null : f.color().trim().toLowerCase(Locale.ROOT);
        Boolean bold = f.bold(), click = f.hasClickEvent();
        if (color == null && bold == null && click == null) throw new InvalidCondition("Pick at least one formatting check");
        return (m, detail) -> {
            FormattingInfo info = m.formatting() == null ? FormattingInfo.NONE : m.formatting();
            String failed = null;
            if (color != null && !info.colors().contains(color)) failed = "no " + color + " text";
            else if (bold != null && bold != info.bold()) failed = bold ? "not bold" : "bold";
            else if (click != null && click != info.hasClickEvent()) failed = click ? "no click event" : "has click event";
            if (detail != null) detail.append(failed == null ? "formatting matches" : failed);
            return failed == null;
        };
    }
}
