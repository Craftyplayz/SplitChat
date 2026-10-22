package dev.splitchat.fabric;

// Whole-file loader gate: Stonecutter comments the body out on non-Fabric nodes, leaving only the package line.
//? if fabric {
/*import dev.splitchat.SplitChatClient;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.loader.api.FabricLoader;

public class SplitChatFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        SplitChatClient.init(FabricLoader.getInstance().getConfigDir());
        FabricRoutingHooks.register();
        FabricRenderHooks.register();
        FabricSettingsHooks.register();
    }
}
*///?}
