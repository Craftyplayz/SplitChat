package dev.splitchat.core.filter;

/** Kind of incoming message, as classified by the loader glue before filtering. */
public enum MessageType {
    PLAYER_CHAT, SYSTEM, WHISPER_IN, WHISPER_OUT, TEAM, ACTION_BAR, SAY, EMOTE, DEATH, ADVANCEMENT, JOIN_LEAVE
}
