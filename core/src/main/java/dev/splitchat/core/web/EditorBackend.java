package dev.splitchat.core.web;

import dev.splitchat.core.config.SplitChatConfig;
import dev.splitchat.core.filter.IncomingMessage;
import dev.splitchat.core.filter.Rule;

import java.util.List;

/**
 * What the Rule editor server needs from the game. Implemented by the mod; calls may arrive on
 * the server's worker thread, so implementations hop to the client thread where needed.
 */
public interface EditorBackend {

    /** Current config (a copy the server may serialize). */
    SplitChatConfig config();

    /** Replaces the Rules, saves the config file and rebuilds the filter engine. Rules are already validated. */
    void saveRules(List<Rule> rules);

    /** Up to the last 50 received messages, oldest first. */
    List<IncomingMessage> recentMessages();

    /** Pending "create rule from message" draft, removed once taken; null if none. */
    Rule takeDraft();
}
