package dev.splitchat.neoforge;

// Whole-file loader gate: Stonecutter comments the body out on non-NeoForge nodes, leaving only the package line.
//? if neoforge {
import dev.splitchat.SplitChatClient;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;

@Mod(value = SplitChatClient.MOD_ID, dist = Dist.CLIENT)
public class SplitChatNeoForge {
    public SplitChatNeoForge(IEventBus modBus, ModContainer container) {
        SplitChatClient.init(FMLPaths.CONFIGDIR.get());
        NeoForgeRoutingHooks.register(modBus);
        NeoForgeRenderHooks.register(modBus);
        NeoForgeSettingsHooks.register(modBus, container);
    }
}
//?}
