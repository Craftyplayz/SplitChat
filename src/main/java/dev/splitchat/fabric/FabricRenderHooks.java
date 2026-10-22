package dev.splitchat.fabric;

// Whole-file loader gate: Stonecutter comments the body out on non-Fabric nodes, leaving only the package line.
//? if fabric {
/*import dev.splitchat.SplitChatClient;
import dev.splitchat.chat.SecondaryChatRenderer;
import dev.splitchat.compat.GuiDraw;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.resources.Identifier;

// Draws the Secondary chat as a HUD element attached after vanilla's chat, so F1 and ordering behave like chat.
public final class FabricRenderHooks {
    private FabricRenderHooks() {}

    public static void register() {
        HudElementRegistry.attachElementAfter(VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath(SplitChatClient.MOD_ID, "secondary_chat"),
                (graphics, deltaTracker) -> SecondaryChatRenderer.renderHud(new GuiDraw(graphics)));
    }
}
*///?}
