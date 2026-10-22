package dev.splitchat.gui;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import dev.splitchat.chat.SecondaryChat;
import dev.splitchat.compat.GuiCompat;
import dev.splitchat.editor.RuleEditor;
import net.minecraft.client.KeyMapping;
//? if >=26.1 {
/*import dev.splitchat.SplitChatClient;
import net.minecraft.resources.Identifier;
*///?}

/** Loader-neutral key mappings and the /splitchat command tree; the loader hooks only register them. */
public final class ClientControls {
    //? if >=26.1 {
    /*private static final KeyMapping.Category CATEGORY = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(SplitChatClient.MOD_ID, "main"));
    *///?} else {
    private static final String CATEGORY = "key.categories.splitchat";
    //?}
    public static final KeyMapping OPEN_SETTINGS = new KeyMapping("key.splitchat.open_settings", InputConstants.UNKNOWN.getValue(), CATEGORY);
    public static final KeyMapping CLEAR_SECONDARY = new KeyMapping("key.splitchat.clear_secondary", InputConstants.UNKNOWN.getValue(), CATEGORY);

    private static boolean openSettingsNextTick;

    private ClientControls() {}

    /** End of each client tick. */
    public static void tick() {
        while (OPEN_SETTINGS.consumeClick()) GuiCompat.setScreen(new SettingsScreen(null));
        while (CLEAR_SECONDARY.consumeClick()) SecondaryChat.get().clear();
        if (openSettingsNextTick) {
            openSettingsNextTick = false;
            GuiCompat.setScreen(new SettingsScreen(null));
        }
    }

    /** {@code /splitchat [rules|clear]}, generic over the loader's client command source. */
    public static <S> LiteralArgumentBuilder<S> command() {
        return LiteralArgumentBuilder.<S>literal("splitchat")
                // The chat screen closes after the command runs, so opening now would be overridden.
                .executes(c -> { openSettingsNextTick = true; return 1; })
                .then(LiteralArgumentBuilder.<S>literal("rules").executes(c -> { RuleEditor.open(); return 1; }))
                .then(LiteralArgumentBuilder.<S>literal("clear").executes(c -> { SecondaryChat.get().clear(); return 1; }));
    }
}
