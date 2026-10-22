package dev.splitchat.chat;

import dev.splitchat.SplitChatClient;
import dev.splitchat.core.filter.IncomingMessage;
import dev.splitchat.core.filter.Modifiers;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The Secondary chat's message history (data only; drawing, wrapping and scrolling live in the renderer).
 * Client thread only.
 */
public final class SecondaryChat {

    /**
     * @param source    the normalized message, or null for lines that didn't come through routing
     * @param addedTick Gui tick count when added, for fading like vanilla
     */
    public record Entry(Component message, IncomingMessage source, Modifiers modifiers, int addedTick, long timeMillis) {}

    private static final SecondaryChat INSTANCE = new SecondaryChat();

    // Newest first; at most historySize (default 100) entries, so inserting at 0 is cheap.
    private final List<Entry> entries = new ArrayList<>();
    private final List<Entry> view = Collections.unmodifiableList(entries);

    public static SecondaryChat get() {
        return INSTANCE;
    }

    /** Adds a message, trimming history to the configured size. */
    public void add(Component message, IncomingMessage source, Modifiers modifiers) {
        entries.add(0, new Entry(message, source, modifiers == null ? Modifiers.NONE : modifiers, guiTicks(), System.currentTimeMillis()));
        int max = Math.max(1, SplitChatClient.config().historySize);
        while (entries.size() > max) entries.remove(entries.size() - 1);
    }

    /** Newest first. Read-only live view. */
    public List<Entry> entries() {
        return view;
    }

    public void clear() {
        entries.clear();
    }

    private static int guiTicks() {
        //? if >=26.1 {
        /*return Minecraft.getInstance().gui.hud.getGuiTicks();
        *///?} else {
        return Minecraft.getInstance().gui.getGuiTicks();
        //?}
    }
}
