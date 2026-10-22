package dev.splitchat.chat;

import dev.splitchat.SplitChatClient;
import dev.splitchat.compat.GuiCompat;
import dev.splitchat.compat.GuiDraw;
import dev.splitchat.core.config.LayoutConfig;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.ComponentRenderUtils;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.scores.Objective;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * Draws the Secondary chat: pinned to the right edge, bottom level with the vanilla chat, every line right-justified,
 * top edge stopping at the scoreboard sidebar. Also hit-tests it for scrolling, clicks and hovers.
 *
 * <p>Drawing happens in "pane space": origin at the pane's bottom-right corner, scaled by layout.scale, so x runs
 * from -width to 0 and y grows downwards to 0. Line 0 is the bottom (newest) line, like vanilla's trimmed list.
 */
public final class SecondaryChatRenderer {
    /** Gap between text and the pane's right (and left) edge, pane px. */
    static final int PAD = 4;
    /** Same as vanilla ChatComponent: the chat's bottom sits this far above the screen bottom. */
    static final int BOTTOM_MARGIN = 40;
    static final int FADE_TICKS = 200;
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private static final SecondaryChatRenderer HUD = new SecondaryChatRenderer();

    /** One wrapped line. {@code highlight} is an ARGB background or 0. */
    record Line(SecondaryChat.Entry entry, FormattedCharSequence text, int width, int highlight) {}

    /** Where the pane is this frame: screen px for right/bottom, pane px for the rest. */
    record Pane(int right, int bottom, float scale, int width, int rows, int lineHeight) {
        double toPaneX(double screenX) {
            return (screenX - right) / scale;
        }

        /** Distance above the pane bottom, pane px (positive = up). */
        double toPaneUp(double screenY) {
            return (bottom - screenY) / scale;
        }
    }

    private int scroll;
    // Wrap cache; the history only changes at its newest end, so newest entry + size identify it.
    private SecondaryChat.Entry cachedNewest;
    private int cachedSize = -1, cachedWidth = -1;
    private boolean cachedTimestamps;
    private List<Line> lines = List.of();

    /** The renderer for the real Secondary chat. */
    public static SecondaryChatRenderer hud() {
        return HUD;
    }

    public static void scrollToBottom() {
        HUD.scroll = 0;
    }

    /** HUD entry point: draws the faded, unfocused view. ChatScreen draws the focused view itself, like vanilla. */
    public static void renderHud(GuiDraw d) {
        if (GuiCompat.screen() instanceof ChatScreen) return;
        HUD.render(d, SecondaryChat.get().entries(), SplitChatClient.config().layout, false);
    }

    /** Focused view drawn by ChatScreen: full history, scrollable, hoverable. */
    public static void renderFocused(GuiDraw d) {
        HUD.render(d, SecondaryChat.get().entries(), SplitChatClient.config().layout, true);
    }

    public void render(GuiDraw d, List<SecondaryChat.Entry> entries, LayoutConfig layout, boolean focused) {
        Options options = Minecraft.getInstance().options;
        if (options.chatVisibility().get() == ChatVisiblity.HIDDEN) return;
        Pane p = pane(layout, d.guiWidth(), d.guiHeight());
        if (p.rows <= 0) return;
        List<Line> lines = lines(entries, p.width);
        scroll = Mth.clamp(scroll, 0, Math.max(0, lines.size() - p.rows));

        float textOpacity = (float) (options.chatOpacity().get() * 0.9 + 0.1);
        float bgOpacity = (float) (options.textBackgroundOpacity().get() * layout.backgroundOpacity);
        int textOffset = textOffset(layout.lineSpacing);
        int tick = GuiCompat.guiTicks();

        d.push(p.right, p.bottom, p.scale);
        for (int row = 0; row < p.rows && row + scroll < lines.size(); row++) {
            Line line = lines.get(row + scroll);
            float fade = focused ? 1f : (float) fadeAlpha(tick - line.entry.addedTick());
            if (fade <= 1e-5f) continue;
            int bottom = -row * p.lineHeight, top = bottom - p.lineHeight;
            d.fill(-p.width, top, 0, bottom, alpha(fade * bgOpacity) << 24);
            if (line.highlight != 0) d.fill(-p.width, top, 0, bottom, withAlpha(line.highlight, fade));
            d.text(line.text, rightAlignedX(line.width), bottom - textOffset, fade * textOpacity, focused);
        }
        if (focused && lines.size() > p.rows) {
            // Mirrors vanilla's scrollbar, on the pane's left edge since the text hugs the right.
            int viewHeight = p.rows * p.lineHeight;
            int barBottom = -scroll * viewHeight / lines.size();
            int barTop = barBottom - Math.max(1, viewHeight * p.rows / lines.size());
            d.fill(-p.width, barTop, -p.width + 2, barBottom, scroll > 0 ? 0xAACCCCCC : 0x60CCCCCC);
        }
        d.pop();
    }

    // ---- input (screen coordinates, as Screen mouse events give them) ----

    public boolean isMouseOver(double x, double y) {
        Pane p = currentPane();
        double px = p.toPaneX(x), up = p.toPaneUp(y);
        return px >= -p.width && px <= 0 && up >= 0 && up < p.rows * p.lineHeight;
    }

    public void scroll(int lines) {
        scroll += lines; // clamped on the next frame, when the line count is known
        if (scroll < 0) scroll = 0;
    }

    /** The entry of the line under the point, or null. */
    public SecondaryChat.Entry entryAt(double x, double y) {
        Line line = lineAt(currentPane(), x, y);
        return line == null ? null : line.entry;
    }

    /** The text style under the point (for click and hover events), or null. */
    public Style styleAt(double x, double y) {
        Pane p = currentPane();
        Line line = lineAt(p, x, y);
        if (line == null) return null;
        return styleAtWidth(Minecraft.getInstance().font, line.text, p.toPaneX(x) - rightAlignedX(line.width));
    }

    private Line lineAt(Pane p, double x, double y) {
        if (Minecraft.getInstance().options.chatVisibility().get() == ChatVisiblity.HIDDEN || !isMouseOver(x, y)) return null;
        List<Line> lines = lines(SecondaryChat.get().entries(), p.width);
        int index = (int) (p.toPaneUp(y) / p.lineHeight) + scroll;
        return index < lines.size() ? lines.get(index) : null;
    }

    private static Pane currentPane() {
        var window = Minecraft.getInstance().getWindow();
        return pane(SplitChatClient.config().layout, window.getGuiScaledWidth(), window.getGuiScaledHeight());
    }

    // ---- layout math ----

    static Pane pane(LayoutConfig layout, int guiWidth, int guiHeight) {
        float scale = (float) Math.max(0.1, layout.scale);
        int lineHeight = lineHeight(layout.lineSpacing);
        int bottom = guiHeight - BOTTOM_MARGIN;
        int width = Math.max(2 * PAD + 1, Math.min(layout.width, (int) (guiWidth / scale)));
        int top = Math.max(bottom - Math.round(layout.height * scale), Math.max(0, scoreboardBottom(guiHeight)));
        int rows = (int) ((bottom - top) / scale / lineHeight);
        return new Pane(guiWidth, bottom, scale, width, rows, lineHeight);
    }

    /** Vanilla's chat line height for a line-spacing option value. */
    static int lineHeight(double lineSpacing) {
        return (int) (9.0 * (lineSpacing + 1.0));
    }

    /** Distance from a line's bottom to its text's top, as vanilla chat computes it. */
    static int textOffset(double lineSpacing) {
        return (int) Math.round(8.0 * (lineSpacing + 1.0) - 4.0 * lineSpacing);
    }

    /** Left x (pane space) of text {@code textWidth} wide whose end touches the right padding. */
    static int rightAlignedX(int textWidth) {
        return -PAD - textWidth;
    }

    /** Vanilla's fade: fully visible, then gone over the last tenth of 200 ticks, squared. */
    static double fadeAlpha(int ageTicks) {
        double t = Mth.clamp((1.0 - ageTicks / (double) FADE_TICKS) * 10.0, 0.0, 1.0);
        return t * t;
    }

    /** Bottom edge (screen y) of the scoreboard sidebar, or -1 if none is shown. */
    static int scoreboardBottom(int guiHeight) {
        Objective objective = GuiCompat.sidebarObjective();
        return objective == null ? -1 : sidebarBottom(guiHeight, GuiCompat.sidebarRows(objective));
    }

    /** Gui.displayScoreboardSidebar's geometry: rows of 9 px, vertically centred-ish, bottom at h/2 + height/3. */
    static int sidebarBottom(int guiHeight, int rows) {
        return guiHeight / 2 + rows * 9 / 3;
    }

    // ---- wrapping ----

    private List<Line> lines(List<SecondaryChat.Entry> entries, int paneWidth) {
        boolean timestamps = SplitChatClient.config().timestamps;
        SecondaryChat.Entry newest = entries.isEmpty() ? null : entries.get(0);
        if (newest != cachedNewest || entries.size() != cachedSize || paneWidth != cachedWidth || timestamps != cachedTimestamps) {
            cachedNewest = newest;
            cachedSize = entries.size();
            cachedWidth = paneWidth;
            cachedTimestamps = timestamps;
            lines = wrap(entries, paneWidth - 2 * PAD, timestamps);
        }
        return lines;
    }

    private static List<Line> wrap(List<SecondaryChat.Entry> entries, int maxWidth, boolean timestamps) {
        Font font = Minecraft.getInstance().font;
        List<Line> out = new ArrayList<>();
        for (SecondaryChat.Entry entry : entries) {
            Component text = entry.message();
            if (timestamps) {
                String time = TIME.format(Instant.ofEpochMilli(entry.timeMillis()).atZone(ZoneId.systemDefault()));
                text = Component.literal("[" + time + "] ").withStyle(ChatFormatting.GRAY).append(text);
            }
            int highlight = parseHighlight(entry.modifiers() == null ? null : entry.modifiers().highlightColor());
            List<FormattedCharSequence> wrapped = ComponentRenderUtils.wrapComponents(text, Math.max(1, maxWidth), font);
            // Newest first, bottom line first, matching the row order.
            for (int i = wrapped.size() - 1; i >= 0; i--) {
                out.add(new Line(entry, wrapped.get(i), font.width(wrapped.get(i)), highlight));
            }
        }
        return out;
    }

    /** "#rrggbb" to an ARGB colour with alpha 0x60, or 0 if unset or malformed. */
    static int parseHighlight(String hex) {
        if (hex == null || !hex.matches("#[0-9a-fA-F]{6}")) return 0;
        return 0x60000000 | Integer.parseInt(hex.substring(1), 16);
    }

    /** The style at {@code x} px into {@code text}, or null if x is outside it. */
    static Style styleAtWidth(Font font, FormattedCharSequence text, double x) {
        if (x < 0) return null;
        Style[] found = {null};
        float[] advance = {0};
        text.accept((index, style, codepoint) -> {
            advance[0] += font.getSplitter().stringWidth(FormattedCharSequence.codepoint(codepoint, style));
            if (advance[0] > x) {
                found[0] = style;
                return false;
            }
            return true;
        });
        return found[0];
    }

    private static int alpha(float a) {
        return Mth.clamp((int) (a * 255), 0, 255);
    }

    private static int withAlpha(int argb, float fade) {
        return alpha((argb >>> 24) / 255f * fade) << 24 | argb & 0xFFFFFF;
    }
}
