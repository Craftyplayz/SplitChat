package dev.splitchat.core.filter;

/**
 * A regex with a named group "name" that finds the sending player in system-message chat.
 *
 * @param label      display name in settings
 * @param regex      must contain (?&lt;name&gt;...)
 * @param serverGlob only used on matching servers; null or empty = all servers
 */
public record SenderPattern(String label, String regex, String serverGlob) {}
