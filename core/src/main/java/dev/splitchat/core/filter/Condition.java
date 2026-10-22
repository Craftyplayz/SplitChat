package dev.splitchat.core.filter;

import java.util.List;
import java.util.Set;

/**
 * One test inside a Rule. Serialized to JSON with a "type" discriminator:
 * text, sender, messageType, server, formatting.
 * To add a condition type: add a record here, handle it in FilterEngine, the JSON adapter
 * in ConfigIO, and the rule editor page.
 */
public sealed interface Condition {

    /** @param matchRaw match against text with § codes instead of stripped text */
    record Text(TextMode mode, String pattern, boolean caseSensitive, boolean invert, boolean matchRaw) implements Condition {}

    /** @param names player names or UUIDs; "@me" means the local player. @param negate "is not" */
    record Sender(List<String> names, boolean negate) implements Condition {}

    record Type(Set<MessageType> types) implements Condition {}

    /** @param pattern glob on server address ("*.hypixel.net"); may be empty. @param singleplayer also match singleplayer */
    record Server(String pattern, boolean singleplayer) implements Condition {}

    /** Null fields are ignored; all non-null fields must hold. @param color vanilla name or "#rrggbb" */
    record Formatting(String color, Boolean bold, Boolean hasClickEvent) implements Condition {}
}
