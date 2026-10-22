package dev.splitchat.core.filter;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds the sending player in system-message chat using Sender patterns. Immutable; rebuild when patterns change. */
public final class SenderExtractor {

    private static final String NAME = "(?<name>[A-Za-z0-9_]{1,16})";
    /** Any number of "[Rank] " tags. */
    private static final String RANKS = "(?:\\[[^\\]]*\\] ?)*";

    private record Compiled(Pattern pattern, Glob server) {}

    private final List<Compiled> patterns;

    /** Built-in patterns: "&lt;Name&gt; msg", "[Rank] Name: msg", "Name » msg", "From Name: msg". */
    public static List<SenderPattern> defaults() {
        // Most specific first: whisper shapes would otherwise be caught by the generic "Name: msg".
        return List.of(
                new SenderPattern("Whisper [Name -> me]", "^\\[" + NAME + " -> me\\] ", null),
                new SenderPattern("Whisper From Name:", "^From " + RANKS + NAME + ": ", null),
                new SenderPattern("Whisper Name whispers to you:", "^" + NAME + " whispers to you: ", null),
                new SenderPattern("<Name> msg", "^" + RANKS + "<" + NAME + "> ", null),
                new SenderPattern("Name » msg", "^" + RANKS + NAME + " ?[»>] ", null),
                // Optional prefix text ("[Guild] [VIP] ", "Owner ") ending in "]" or a space; shortest prefix wins.
                new SenderPattern("[Rank] Name: msg", "^(?:.{0,48}?[\\] ])?" + NAME + ": ", null));
    }

    /** Invalid patterns are skipped. */
    public SenderExtractor(List<SenderPattern> patterns) {
        List<Compiled> compiled = new ArrayList<>();
        for (SenderPattern p : patterns == null ? List.<SenderPattern>of() : patterns) {
            if (p == null || p.regex() == null || p.regex().isEmpty()) continue;
            try {
                Pattern pattern = Pattern.compile(p.regex());
                if (!pattern.namedGroups().containsKey("name")) continue;
                String glob = p.serverGlob();
                compiled.add(new Compiled(pattern, glob == null || glob.isBlank() ? null : new Glob(glob.trim())));
            } catch (RuntimeException e) {
                // bad regex: skipped; the settings screen validates patterns separately
            }
        }
        this.patterns = List.copyOf(compiled);
    }

    /**
     * @param plainText     message text with § codes stripped
     * @param serverAddress current server, or null in singleplayer
     * @param isOnline      tab-list check; candidates it rejects are skipped
     * @return the first accepted name, or null
     */
    public String extract(String plainText, String serverAddress, Predicate<String> isOnline) {
        if (plainText == null) return null;
        for (Compiled c : patterns) {
            if (c.server != null && !c.server.matches(serverAddress)) continue;
            String name;
            try {
                Matcher m = c.pattern.matcher(new BudgetedText(plainText));
                if (!m.find()) continue;
                name = m.group("name");
            } catch (BudgetedText.Exceeded e) {
                continue;
            }
            if (name != null && !name.isEmpty() && (isOnline == null || isOnline.test(name))) return name;
        }
        return null;
    }
}
