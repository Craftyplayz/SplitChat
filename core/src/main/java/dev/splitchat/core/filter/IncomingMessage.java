package dev.splitchat.core.filter;

import java.util.UUID;

/**
 * A received message, normalized for filtering. No Minecraft types.
 *
 * @param text          plain text with § codes stripped
 * @param rawText       text including legacy § codes (for rules that match raw text)
 * @param sender        player name if known (signed chat or extracted), else null
 * @param senderUuid    player UUID for signed chat, else null
 * @param type          message kind
 * @param serverAddress server address as typed by the user (lowercase), or null in singleplayer
 * @param selfName      local player's name, for the Sender condition's "@me" shortcut; may be null
 * @param formatting    formatting facts
 */
public record IncomingMessage(
        String text,
        String rawText,
        String sender,
        UUID senderUuid,
        MessageType type,
        String serverAddress,
        String selfName,
        FormattingInfo formatting) {

    public boolean singleplayer() {
        return serverAddress == null;
    }
}
