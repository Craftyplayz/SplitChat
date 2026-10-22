package dev.splitchat.core.filter;

import java.util.Set;

/**
 * Formatting facts extracted from a message's component tree.
 * Colors are lowercase vanilla names ("gold") or "#rrggbb" for custom RGB.
 */
public record FormattingInfo(Set<String> colors, boolean bold, boolean hasClickEvent) {
    public static final FormattingInfo NONE = new FormattingInfo(Set.of(), false, false);
}
