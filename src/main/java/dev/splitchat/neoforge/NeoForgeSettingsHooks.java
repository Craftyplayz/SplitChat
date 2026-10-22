package dev.splitchat.neoforge;

// Whole-file loader gate: Stonecutter comments the body out on non-NeoForge nodes, leaving only the package line.
//? if neoforge {
import dev.splitchat.editor.RuleEditor;
import dev.splitchat.gui.ClientControls;
import dev.splitchat.gui.SettingsScreen;
import net.minecraft.commands.CommandSourceStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.GameShuttingDownEvent;

/** NeoForge registrations for settings. Mod-bus listeners go on modBus, game events on NeoForge.EVENT_BUS. */
public final class NeoForgeSettingsHooks {
    private NeoForgeSettingsHooks() {}

    public static void register(IEventBus modBus, ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, (c, parent) -> new SettingsScreen(parent));
        modBus.addListener((RegisterKeyMappingsEvent e) -> {
            e.register(ClientControls.OPEN_SETTINGS);
            e.register(ClientControls.CLEAR_SECONDARY);
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> ClientControls.tick());
        NeoForge.EVENT_BUS.addListener((RegisterClientCommandsEvent e) ->
                e.getDispatcher().register(ClientControls.<CommandSourceStack>command()));
        NeoForge.EVENT_BUS.addListener((GameShuttingDownEvent e) -> RuleEditor.shutdown());
    }
}
//?}
