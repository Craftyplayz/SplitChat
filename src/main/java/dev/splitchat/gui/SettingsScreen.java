package dev.splitchat.gui;

import dev.splitchat.SplitChatClient;
import dev.splitchat.compat.GuiCompat;
import dev.splitchat.core.config.ConfigIO;
import dev.splitchat.core.config.SplitChatConfig;
import dev.splitchat.core.filter.Route;
import dev.splitchat.editor.RuleEditor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.layouts.GridLayout;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import java.util.function.Function;

/** General and Layout settings. Edits a copy of the config: Done applies it, Cancel/Esc discards it. */
public class SettingsScreen extends Screen {
    private static final int WIDGET_WIDTH = 150;

    private final Screen parent;
    private final SplitChatConfig config;
    private boolean layoutTab;
    private HeaderAndFooterLayout layout;

    public SettingsScreen(Screen parent) {
        super(Component.translatable("splitchat.settings.title"));
        this.parent = parent;
        this.config = copy(SplitChatClient.config());
    }

    static SplitChatConfig copy(SplitChatConfig config) {
        return ConfigIO.GSON.fromJson(ConfigIO.GSON.toJson(config), SplitChatConfig.class);
    }

    static Component tr(String key) {
        return Component.translatable("splitchat.settings." + key);
    }

    @Override
    protected void init() {
        layout = new HeaderAndFooterLayout(this, 52, 33);
        LinearLayout header = layout.addToHeader(LinearLayout.vertical().spacing(6));
        header.addChild(new StringWidget(title, font), s -> s.alignHorizontallyCenter());
        LinearLayout tabs = header.addChild(LinearLayout.horizontal().spacing(4), s -> s.alignHorizontallyCenter());
        tabs.addChild(tabButton("tab.general", false));
        tabs.addChild(tabButton("tab.layout", true));

        GridLayout grid = new GridLayout().columnSpacing(10).rowSpacing(4);
        GridLayout.RowHelper rows = grid.createRowHelper(2);
        if (!layoutTab) {
            toggle(rows, "enabled", config.enabled, v -> config.enabled = v);
            rows.addChild(routeButton());
            slider(rows, "historySize", 20, 500, config.historySize, v -> String.valueOf(Math.round(v)), v -> config.historySize = (int) Math.round(v));
            toggle(rows, "soundOnSecondary", config.soundOnSecondary, v -> config.soundOnSecondary = v);
            toggle(rows, "timestamps", config.timestamps, v -> config.timestamps = v);
            rows.addChild(Button.builder(tr("senderPatterns"),
                    b -> GuiCompat.setScreen(new SenderPatternsScreen(this, config.senderPatterns))).width(WIDGET_WIDTH).build());
            rows.addChild(Button.builder(tr("editRules"), b -> RuleEditor.open()).width(2 * WIDGET_WIDTH + 10).build(), 2);
        } else {
            var l = config.layout;
            slider(rows, "width", 80, 600, l.width, v -> String.valueOf(Math.round(v)), v -> l.width = (int) Math.round(v));
            slider(rows, "height", 40, 400, l.height, v -> String.valueOf(Math.round(v)), v -> l.height = (int) Math.round(v));
            slider(rows, "scale", 0.5, 1.5, l.scale, v -> String.format(Locale.ROOT, "%.2f", v), v -> l.scale = v);
            slider(rows, "backgroundOpacity", 0, 1, l.backgroundOpacity, v -> Math.round(v * 100) + "%", v -> l.backgroundOpacity = v);
            slider(rows, "lineSpacing", 0, 1, l.lineSpacing, v -> String.format(Locale.ROOT, "%.2f", v), v -> l.lineSpacing = v);
            rows.addChild(Button.builder(tr("adjustLayout"), b -> GuiCompat.setScreen(new LayoutEditScreen(this, l))).width(WIDGET_WIDTH).build());
        }
        layout.addToContents(grid);

        LinearLayout footer = layout.addToFooter(LinearLayout.horizontal().spacing(8));
        footer.addChild(Button.builder(Component.translatable("gui.done"), b -> done()).width(WIDGET_WIDTH).build());
        footer.addChild(Button.builder(Component.translatable("gui.cancel"), b -> onClose()).width(WIDGET_WIDTH).build());

        layout.visitWidgets(this::addRenderableWidget);
        layout.arrangeElements();
    }

    private Button tabButton(String key, boolean forLayoutTab) {
        Button button = Button.builder(tr(key), b -> {
            layoutTab = forLayoutTab;
            rebuildWidgets();
        }).width(100).build();
        button.active = layoutTab != forLayoutTab;
        return button;
    }

    private CycleButton<Route> routeButton() {
        Function<Route, Component> label = r -> tr("route." + r.name().toLowerCase(Locale.ROOT));
        //? if >=26.1 {
        /*var builder = CycleButton.builder(label, config.defaultRoute);
        *///?} else {
        var builder = CycleButton.builder(label).withInitialValue(config.defaultRoute);
        //?}
        return builder.withValues(Route.values())
                .create(0, 0, WIDGET_WIDTH, 20, tr("defaultRoute"), (b, v) -> config.defaultRoute = v);
    }

    private static void toggle(GridLayout.RowHelper rows, String key, boolean value, Consumer<Boolean> set) {
        rows.addChild(CycleButton.onOffBuilder(value).create(0, 0, WIDGET_WIDTH, 20, tr(key), (b, v) -> set.accept(v)));
    }

    private static void slider(GridLayout.RowHelper rows, String key, double min, double max, double value,
                               DoubleFunction<String> format, DoubleConsumer set) {
        rows.addChild(new ConfigSlider(0, 0, tr(key), min, max, value, format, set));
    }

    private void done() {
        // Rules aren't edited here; keep any the Rule editor saved while this screen was open.
        config.rules = SplitChatClient.config().rules;
        SplitChatClient.apply(config);
        GuiCompat.setScreen(parent);
    }

    @Override
    public void onClose() {
        GuiCompat.setScreen(parent);
    }
}
