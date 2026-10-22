package dev.splitchat.fabric;

// Whole-file loader gate: Stonecutter comments the body out on non-Fabric nodes, leaving only the package line.
//? if fabric {
/*import dev.splitchat.chat.ChatRouter;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;

// Fabric registrations for routing. Chat and system messages are routed by ChatListenerMixin, after vanilla's guards.
public final class FabricRoutingHooks {
    private FabricRoutingHooks() {}

    public static void register() {
        // Action bar only: handleOverlay has no guards to wait for.
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) ->
                !overlay || ChatRouter.onReceive(message, null, null, true));
        ClientTickEvents.END_CLIENT_TICK.register(client -> ChatRouter.endTick());
    }
}
*///?}
