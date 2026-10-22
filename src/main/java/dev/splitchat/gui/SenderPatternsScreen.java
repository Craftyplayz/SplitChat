package dev.splitchat.gui;

import dev.splitchat.compat.GuiCompat;
import dev.splitchat.core.filter.SenderPattern;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.HeaderAndFooterLayout;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** Edits the user's Sender patterns in the settings screen's config copy. Done stays disabled while a regex is invalid. */
public class SenderPatternsScreen extends Screen {
    private static final int ROW_HEIGHT = 33; // edit boxes + error line + spacing

    private final Screen parent;
    private final List<SenderPattern> target;
    /** label, regex, server glob per row; survives widget rebuilds. */
    private final List<String[]> rows = new ArrayList<>();
    private final List<StringWidget> errors = new ArrayList<>();
    private Button doneButton;

    public SenderPatternsScreen(Screen parent, List<SenderPattern> target) {
        super(Component.translatable("splitchat.patterns.title"));
        this.parent = parent;
        this.target = target;
        for (SenderPattern p : target) rows.add(new String[]{nz(p.label()), nz(p.regex()), nz(p.serverGlob())});
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }

    private static MutableComponent tr(String key) {
        return Component.translatable("splitchat.patterns." + key);
    }

    @Override
    protected void init() {
        HeaderAndFooterLayout layout = new HeaderAndFooterLayout(this);
        layout.addTitleHeader(title, font);
        LinearLayout list = layout.addToContents(LinearLayout.vertical().spacing(2));
        errors.clear();
        for (String[] row : rows) {
            LinearLayout line = list.addChild(LinearLayout.horizontal().spacing(4));
            line.addChild(box(row, 0, 70, "label"));
            line.addChild(box(row, 1, 150, "regex"));
            line.addChild(box(row, 2, 70, "server"));
            line.addChild(Button.builder(Component.literal("×"), b -> {
                rows.remove(row);
                rebuildWidgets();
            }).width(20).tooltip(Tooltip.create(tr("remove"))).build());
            errors.add(list.addChild(new StringWidget(326, 9, Component.empty(), font)));
        }
        Button add = list.addChild(Button.builder(tr("add"), b -> {
            rows.add(new String[]{"", "", ""});
            rebuildWidgets();
        }).width(150).build(), s -> s.alignHorizontallyCenter());
        // shortcut: no scrolling, so rows are capped by screen height; add a scroll list if people need many patterns.
        add.active = rows.size() < (height - 2 * HeaderAndFooterLayout.DEFAULT_HEADER_AND_FOOTER_HEIGHT - 24) / ROW_HEIGHT;

        LinearLayout footer = layout.addToFooter(LinearLayout.horizontal().spacing(8));
        doneButton = footer.addChild(Button.builder(Component.translatable("gui.done"), b -> save()).width(150).build());
        footer.addChild(Button.builder(Component.translatable("gui.cancel"), b -> onClose()).width(150).build());

        layout.visitWidgets(this::addRenderableWidget);
        layout.arrangeElements();
        validate();
    }

    private EditBox box(String[] row, int column, int width, String hint) {
        EditBox box = new EditBox(font, width, 20, tr(hint));
        box.setMaxLength(1024);
        box.setValue(row[column]);
        box.setHint(tr(hint).withStyle(ChatFormatting.DARK_GRAY));
        box.setResponder(value -> {
            row[column] = value;
            validate();
        });
        return box;
    }

    private void validate() {
        boolean ok = true;
        for (int i = 0; i < rows.size(); i++) {
            Component error = error(rows.get(i)[1]);
            errors.get(i).setMessage(error == null ? Component.empty() : error.copy().withStyle(ChatFormatting.RED));
            ok &= error == null;
        }
        doneButton.active = ok;
    }

    /** Null when the regex is usable (or blank: blank rows are dropped on save). */
    static Component error(String regex) {
        if (regex.isBlank()) return null;
        try {
            if (!Pattern.compile(regex).namedGroups().containsKey("name")) return tr("error.noName");
            return null;
        } catch (PatternSyntaxException e) {
            return Component.translatable("splitchat.patterns.error.syntax", e.getDescription());
        }
    }

    private void save() {
        target.clear();
        for (String[] row : rows) {
            if (row[1].isBlank()) continue;
            target.add(new SenderPattern(row[0].strip(), row[1], row[2].isBlank() ? null : row[2].strip()));
        }
        onClose();
    }

    @Override
    public void onClose() {
        GuiCompat.setScreen(parent);
    }
}
