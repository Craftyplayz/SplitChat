package dev.splitchat.neoforge;

// Whole-file loader gate: Stonecutter comments the body out on non-NeoForge nodes, leaving only the package line.
//? if neoforge {
import dev.splitchat.SplitChatClient;
import dev.splitchat.chat.SecondaryChatRenderer;
import dev.splitchat.compat.GuiDraw;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;

/** Draws the Secondary chat as a HUD layer right above vanilla's chat layer, so F1 and layer ordering behave like chat. */
public final class NeoForgeRenderHooks {
    private NeoForgeRenderHooks() {}

    public static void register(IEventBus modBus) {
        modBus.addListener(RegisterGuiLayersEvent.class, event -> event.registerAbove(VanillaGuiLayers.CHAT,
                ResourceLocation.fromNamespaceAndPath(SplitChatClient.MOD_ID, "secondary_chat"),
                (graphics, deltaTracker) -> SecondaryChatRenderer.renderHud(new GuiDraw(graphics))));
    }
}
//?}
