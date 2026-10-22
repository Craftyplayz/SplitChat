package dev.splitchat.neoforge;

// Whole-file loader gate: Stonecutter comments the body out on non-NeoForge nodes, leaving only the package line.
//? if neoforge {
import dev.splitchat.chat.ChatRouter;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientChatReceivedEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

/** NeoForge registrations for routing. Mod-bus listeners go on modBus, game events on NeoForge.EVENT_BUS. */
public final class NeoForgeRoutingHooks {
    private NeoForgeRoutingHooks() {}

    public static void register(IEventBus modBus) {
        // LOWEST: route what other mods have already rewritten; events they cancel never reach us.
        // The event fires after vanilla's guards (blocked players, hidden names).
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ClientChatReceivedEvent.class, NeoForgeRoutingHooks::onChat);
        NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> ChatRouter.endTick());
    }

    // Also receives the Player and System subclasses.
    private static void onChat(ClientChatReceivedEvent event) {
        boolean overlay = event instanceof ClientChatReceivedEvent.System system && system.isOverlay();
        if (!ChatRouter.onReceive(event.getMessage(), event.getBoundChatType(), event.getSender(), overlay)) event.setCanceled(true);
    }
}
//?}
