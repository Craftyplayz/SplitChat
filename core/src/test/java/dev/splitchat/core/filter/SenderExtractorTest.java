package dev.splitchat.core.filter;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

class SenderExtractorTest {

    private static final Set<String> ONLINE = Set.of("Steve", "Alex", "Notch", "jeb_", "Dinnerbone");
    private static final Predicate<String> IS_ONLINE = ONLINE::contains;
    private final SenderExtractor defaults = new SenderExtractor(SenderExtractor.defaults());

    private String extract(String line) {
        return defaults.extract(line, "play.example.net", IS_ONLINE);
    }

    @Test
    void defaultPatternsCoverCommonChatShapes() {
        assertEquals("Alex", extract("<Alex> yo"));
        assertEquals("Alex", extract("[Admin] <Alex> yo"));
        assertEquals("Steve", extract("[VIP] Steve: hi"));
        assertEquals("Steve", extract("[Guild] [VIP] Steve: hi"));
        assertEquals("Steve", extract("[VIP]Steve: hi"));
        assertEquals("Steve", extract("Steve: hi"));
        assertEquals("Steve", extract("Owner Steve: hi"));
        assertEquals("Notch", extract("Notch » hello"));
        assertEquals("Notch", extract("[Mod] Notch > hello"));
        assertEquals("jeb_", extract("From jeb_: psst"));
        assertEquals("jeb_", extract("From [MVP+] jeb_: psst"));
        assertEquals("jeb_", extract("jeb_ whispers to you: psst"));
        assertEquals("jeb_", extract("[jeb_ -> me] psst"));
    }

    @Test
    void offlineCandidatesFallThroughToLaterPatterns() {
        // "Guild" fits "Name > msg" first but is not online, so the "Name: msg" pattern finds Steve
        assertEquals("Steve", extract("Guild > Steve: hi"));
        assertNull(extract("Server restarting in 5 minutes: be ready"));
        assertNull(extract("<Herobrine> boo"));
        assertNull(extract("Welcome to the server!"));
        assertNull(extract(null));
    }

    @Test
    void userPatternsWithServerGlob() {
        SenderPattern hypixelOnly = new SenderPattern("Hypixel party", "^Party > (?:\\[[^]]+\\] )?(?<name>\\w{1,16}): ", "*.hypixel.net");
        SenderExtractor ex = new SenderExtractor(List.of(hypixelOnly));
        assertEquals("Steve", ex.extract("Party > [MVP+] Steve: hi", "mc.hypixel.net:25565", IS_ONLINE));
        assertNull(ex.extract("Party > [MVP+] Steve: hi", "play.example.net", IS_ONLINE));
        assertNull(ex.extract("Party > [MVP+] Steve: hi", null, IS_ONLINE));
    }

    @Test
    void invalidPatternsAreSkippedSilently() {
        SenderExtractor ex = new SenderExtractor(List.of(
                new SenderPattern("bad", "(", null),
                new SenderPattern("no name group", "^(\\w+): ", null),
                new SenderPattern("null", null, null),
                new SenderPattern("good", "^(?<name>\\w+) says ", "")));
        assertEquals("Alex", ex.extract("Alex says hi", "x", IS_ONLINE));
        assertNull(new SenderExtractor(null).extract("<Alex> yo", "x", IS_ONLINE));
    }

    @Test
    @Timeout(5)
    void evilUserPatternDoesNotHang() {
        SenderExtractor ex = new SenderExtractor(List.of(
                new SenderPattern("evil", "^(?<name>((a+)+)+)$", null),
                new SenderPattern("fallback", "^<(?<name>\\w+)>", null)));
        assertNull(ex.extract("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaa!", "x", s -> true));
    }
}
