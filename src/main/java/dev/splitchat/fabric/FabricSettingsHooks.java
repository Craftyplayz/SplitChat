package dev.splitchat.fabric;

// Whole-file loader gate: Stonecutter comments the body out on non-Fabric nodes, leaving only the package line.
//? if fabric {
/*import dev.splitchat.editor.RuleEditor;
import dev.splitchat.gui.ClientControls;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;

// Fabric registrations for settings. The Mod Menu config button is in ModMenuApiImpl.
public final class FabricSettingsHooks {
    private FabricSettingsHooks() {}

    public static void register() {
        KeyMappingHelper.registerKeyMapping(ClientControls.OPEN_SETTINGS);
        KeyMappingHelper.registerKeyMapping(ClientControls.CLEAR_SECONDARY);
        ClientTickEvents.END_CLIENT_TICK.register(client -> ClientControls.tick());
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, context) ->
                dispatcher.register(ClientControls.<FabricClientCommandSource>command()));
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> RuleEditor.shutdown());
    }
}
*///?}
