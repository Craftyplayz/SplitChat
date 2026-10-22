package dev.splitchat.core.filter;

/**
 * Extra effects a matching Rule adds to a message. Null fields mean "not set".
 *
 * @param sound          sound id, e.g. "minecraft:block.note_block.pling"
 * @param highlightColor "#rrggbb" background highlight for the line
 */
public record Modifiers(String sound, String highlightColor) {
    public static final Modifiers NONE = new Modifiers(null, null);

    /** Fields already set here win; unset ones are filled from {@code later}. */
    public Modifiers mergeLater(Modifiers later) {
        if (later == null) return this;
        return new Modifiers(sound != null ? sound : later.sound, highlightColor != null ? highlightColor : later.highlightColor);
    }
}
