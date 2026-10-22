package dev.splitchat.editor;

import dev.splitchat.SplitChatClient;
import dev.splitchat.chat.RecentMessages;
import dev.splitchat.core.config.ConfigIO;
import dev.splitchat.core.config.SplitChatConfig;
import dev.splitchat.core.filter.IncomingMessage;
import dev.splitchat.core.filter.Rule;
import dev.splitchat.core.web.EditorBackend;
import net.minecraft.client.Minecraft;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

/** Called on the Rule editor server's worker threads; config reads and writes hop to the client thread. */
final class GameEditorBackend implements EditorBackend {
    final AtomicReference<Rule> draft = new AtomicReference<>();

    static SplitChatConfig copy(SplitChatConfig config) {
        return ConfigIO.GSON.fromJson(ConfigIO.GSON.toJson(config), SplitChatConfig.class);
    }

    @Override
    public SplitChatConfig config() {
        // Copied on the client thread, where the live config is swapped.
        return Minecraft.getInstance().submit(() -> copy(SplitChatClient.config())).join();
    }

    @Override
    public void saveRules(List<Rule> rules) {
        Minecraft.getInstance().submit(() -> {
            SplitChatConfig config = copy(SplitChatClient.config());
            config.rules = new ArrayList<>(rules);
            SplitChatClient.apply(config);
        }).join();
    }

    @Override
    public List<IncomingMessage> recentMessages() {
        return RecentMessages.list();
    }

    @Override
    public Rule takeDraft() {
        return draft.getAndSet(null);
    }
}
