package dev.splitchat.gui;

import dev.splitchat.chat.SecondaryChat;
import dev.splitchat.chat.SecondaryChatRenderer;
import dev.splitchat.compat.GuiCompat;
import dev.splitchat.compat.GuiDraw;
import dev.splitchat.core.config.ConfigIO;
import dev.splitchat.core.config.LayoutConfig;
import dev.splitchat.core.filter.Modifiers;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Locale;
//? if >=26.1 {
/*import net.minecraft.client.gui.GuiGraphicsExtractor;
*///?} else {
import net.minecraft.client.gui.GuiGraphics;
//?}

/**
 * Adjusts the Secondary chat's size over a fake chat preview drawn by the real renderer. Done copies the result into
 * the settings screen's layout (which applies it on its own Done), Cancel/Esc discards. Returns to {@code parent}.
 */
public class LayoutEditScreen extends Screen {
    private final Screen parent;
    private final LayoutConfig target;
    private final LayoutConfig layout;
    private final SecondaryChatRenderer preview = new SecondaryChatRenderer();
    private final List<SecondaryChat.Entry> samples;

    public LayoutEditScreen(Screen parent, LayoutConfig target) {
        super(Component.translatable("splitchat.layout.title"));
        this.parent = parent;
        this.target = target;
        this.layout = ConfigIO.GSON.fromJson(ConfigIO.GSON.toJson(target), LayoutConfig.class);
        long now = System.currentTimeMillis();
        // Newest first, as SecondaryChat.entries() returns them.
        samples = List.of(
                sample("splitchat.layout.sample.4", new Modifiers(null, "#FFAA00"), now),
                sample("splitchat.layout.sample.3", Modifiers.NONE, now - 30_000),
                sample("splitchat.layout.sample.2", Modifiers.NONE, now - 60_000),
                sample("splitchat.layout.sample.1", Modifiers.NONE, now - 90_000));
    }

    private static SecondaryChat.Entry sample(String key, Modifiers modifiers, long time) {
        return new SecondaryChat.Entry(Component.translatable(key), null, modifiers, 0, time);
    }

    @Override
    protected void init() {
        int x = 10, y = 30;
        addRenderableWidget(new ConfigSlider(x, y, SettingsScreen.tr("width"), 80, 600, layout.width, v -> String.valueOf(Math.round(v)), v -> layout.width = (int) Math.round(v)));
        addRenderableWidget(new ConfigSlider(x, y += 24, SettingsScreen.tr("height"), 40, 400, layout.height, v -> String.valueOf(Math.round(v)), v -> layout.height = (int) Math.round(v)));
        addRenderableWidget(new ConfigSlider(x, y += 24, SettingsScreen.tr("scale"), 0.5, 1.5, layout.scale, v -> String.format(Locale.ROOT, "%.2f", v), v -> layout.scale = v));
        addRenderableWidget(new ConfigSlider(x, y += 24, SettingsScreen.tr("backgroundOpacity"), 0, 1, layout.backgroundOpacity, v -> Math.round(v * 100) + "%", v -> layout.backgroundOpacity = v));
        addRenderableWidget(new ConfigSlider(x, y += 24, SettingsScreen.tr("lineSpacing"), 0, 1, layout.lineSpacing, v -> String.format(Locale.ROOT, "%.2f", v), v -> layout.lineSpacing = v));
        y += 32;
        addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> done()).bounds(x, y, 72, 20).build());
        addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose()).bounds(x + ConfigSlider.WIDTH - 72, y, 72, 20).build());
    }

    private void done() {
        target.width = layout.width;
        target.height = layout.height;
        target.scale = layout.scale;
        target.backgroundOpacity = layout.backgroundOpacity;
        target.lineSpacing = layout.lineSpacing;
        GuiCompat.setScreen(parent);
    }

    @Override
    public void onClose() {
        GuiCompat.setScreen(parent);
    }

    // Drawn with the background so the widgets stay on top.
    private void drawPreview(GuiDraw d) {
        preview.render(d, samples, layout, true);
        d.centeredText(title, width / 2, 10, 0xFFFFFFFF);
    }

    //? if >=26.1 {
    /*@Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(graphics, mouseX, mouseY, partialTick);
        drawPreview(new GuiDraw(graphics));
    }
    *///?} else {
    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        drawPreview(new GuiDraw(graphics));
    }
    //?}
}
