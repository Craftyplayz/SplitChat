package dev.splitchat.chat;

import dev.splitchat.SplitChatClient;
import dev.splitchat.core.config.SplitChatConfig;
import dev.splitchat.core.filter.Decision;
import dev.splitchat.core.filter.IncomingMessage;
import dev.splitchat.core.filter.Route;
import net.minecraft.client.GameNarrator;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import org.jetbrains.annotations.Nullable;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * The single place incoming messages are routed. Loader hooks and the ChatComponent fallback mixin call in here.
 * Client thread only.
 */
public final class ChatRouter {
    private static final String DEFAULT_SOUND = "minecraft:block.note_block.pling";

    /** One-shot: the next main-chat add was already routed upstream, so the fallback mixin lets it through. */
    private static boolean routed;
    private static boolean errorLogged;
    private static final Set<String> unknownSounds = new HashSet<>();

    private ChatRouter() {}

    /**
     * Routes a message from a cancelable loader message event (NeoForge chat event, Fabric action bar).
     *
     * @param chatType   bound chat type for player chat, null for system messages
     * @param senderUuid signed sender, or null / nil UUID
     * @return whether vanilla should show the message (in the main chat, or the action bar if {@code overlay})
     */
    public static boolean onReceive(Component message, @Nullable ChatType.Bound chatType, @Nullable UUID senderUuid, boolean overlay) {
        Route route = route(message, chatType, senderUuid, overlay);
        // Cancelling the event also skips vanilla's narration.
        if (route == Route.SECONDARY) narrate(message, chatType != null);
        if (route.showsInMain() && !overlay) routed = true;
        return route.showsInMain();
    }

    /**
     * Routes a message vanilla is about to add to the main chat, after its own guards (Fabric ChatListener mixin).
     * The caller adds it through {@link #passThrough} if the Route shows it in the main chat, and keeps vanilla's
     * narration unless the Route is HIDE.
     */
    public static Route onListenerAdd(Component message, @Nullable ChatType.Bound chatType, @Nullable UUID senderUuid) {
        return route(message, chatType, senderUuid, false);
    }

    /** Runs a main-chat add for an already routed message, so the fallback mixin doesn't route it again. */
    public static void passThrough(Runnable add) {
        routed = true;
        try {
            add.run();
        } finally {
            routed = false;
        }
    }

    /** Fallback for messages added straight to the main chat (ChatComponentMixin). Returns whether to add it. */
    public static boolean onDirectAdd(Component message) {
        if (routed) {
            routed = false;
            return true;
        }
        // No narrate(): code that adds to the chat directly narrates by itself.
        return route(message, null, null, false).showsInMain();
    }

    /** End of client tick: drops the flag if its message never reached the main chat (e.g. another mod cancelled it). */
    public static void endTick() {
        routed = false;
    }

    private static Route route(Component message, @Nullable ChatType.Bound chatType, @Nullable UUID senderUuid, boolean overlay) {
        SplitChatConfig config = SplitChatClient.config();
        if (!config.enabled) return Route.MAIN;
        try {
            IncomingMessage in = MessageNormalizer.normalize(message, chatType, senderUuid, overlay);
            Decision decision = SplitChatClient.engine().evaluate(in);
            // Action-bar messages stay put unless a Rule matches. Servers resend them every few ticks, so they
            // never go into RecentMessages or the HIDE log.
            if (overlay && decision.matchedRuleId() == null) return Route.MAIN;
            if (!overlay) RecentMessages.record(message, in);
            Route route = decision.route();

            if (route.showsInSecondary()) SecondaryChat.get().add(message, in, decision.modifiers());
            if (route == Route.HIDE && !overlay) SplitChatClient.LOGGER.info("[SplitChat] hidden: {}", in.text());

            String sound = decision.modifiers().sound();
            boolean played = sound != null && playSound(sound, 1.0f);
            if (!played && route.showsInSecondary() && config.soundOnSecondary) playSound(DEFAULT_SOUND, 0.25f);

            return route;
        } catch (RuntimeException e) {
            if (!errorLogged) {
                errorLogged = true;
                SplitChatClient.LOGGER.error("Routing failed; showing messages in the main chat (logged once)", e);
            }
            return Route.MAIN;
        }
    }

    private static void narrate(Component message, boolean playerChat) {
        GameNarrator narrator = Minecraft.getInstance().getNarrator();
        //? if >=26.1 {
        /*if (playerChat) narrator.sayChatQueued(message);
        else narrator.saySystemChatQueued(message);
        *///?} else {
        if (playerChat) narrator.sayChat(message);
        else narrator.say(message);
        //?}
    }

    private static boolean playSound(String id, float volume) {
        //? if >=26.1 {
        /*var location = net.minecraft.resources.Identifier.tryParse(id);
        *///?} else {
        var location = net.minecraft.resources.ResourceLocation.tryParse(id);
        //?}
        Minecraft mc = Minecraft.getInstance();
        if (location == null || mc.getSoundManager().getSoundEvent(location) == null) {
            if (unknownSounds.add(id)) SplitChatClient.LOGGER.debug("Unknown sound id {}", id);
            return false;
        }
        mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvent.createVariableRangeEvent(location), 1.0f, volume));
        return true;
    }
}
