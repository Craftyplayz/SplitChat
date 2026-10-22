package dev.splitchat.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.FormattedCharSequence;
//? if >=26.1 {
/*import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.TextAlignment;
*///?} else {
import net.minecraft.client.gui.GuiGraphics;
//?}

/** The few draw calls SplitChat needs, over 1.21.1's GuiGraphics or 26.x's render-state GuiGraphicsExtractor. */
public final class GuiDraw {
    //? if >=26.1 {
    /*public final GuiGraphicsExtractor g;

    public GuiDraw(GuiGraphicsExtractor g) {
        this.g = g;
    }
    *///?} else {
    public final GuiGraphics g;

    public GuiDraw(GuiGraphics g) {
        this.g = g;
    }
    //?}

    public int guiWidth() {
        return g.guiWidth();
    }

    public int guiHeight() {
        return g.guiHeight();
    }

    /** Pushes the pose, then translates and scales it. Pair with {@link #pop()}. */
    public void push(float x, float y, float scale) {
        //? if >=26.1 {
        /*g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        *///?} else {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(scale, scale, 1);
        //?}
    }

    public void pop() {
        //? if >=26.1 {
        /*g.pose().popMatrix();
        *///?} else {
        g.pose().popPose();
        //?}
    }

    public void fill(int x0, int y0, int x1, int y1, int argb) {
        g.fill(x0, y0, x1, y1, argb);
    }

    /**
     * White text with shadow at {@code alpha} (0..1). With {@code hoverable}, 26.x shows the hovered style's tooltip and
     * hand cursor by itself; on 1.21.1 call {@link #hoverTooltip} instead.
     */
    public void text(FormattedCharSequence text, int x, int y, float alpha, boolean hoverable) {
        //? if >=26.1 {
        /*var renderer = g.textRenderer(hoverable ? GuiGraphicsExtractor.HoveredTextEffects.TOOLTIP_AND_CURSOR : GuiGraphicsExtractor.HoveredTextEffects.NONE);
        renderer.accept(TextAlignment.LEFT, x, y, renderer.defaultParameters().withOpacity(alpha), text);
        *///?} else {
        int a = (int) (alpha * 255);
        if (a <= 3) return; // the 1.21.1 font draws alpha < 4 as opaque
        // Above the fills, like vanilla chat; same-z text can lose the depth test to backgrounds flushed after it.
        g.pose().pushPose();
        g.pose().translate(0, 0, 50);
        g.drawString(Minecraft.getInstance().font, text, x, y, 0xFFFFFF | a << 24);
        g.pose().popPose();
        //?}
    }

    public void centeredText(Component text, int x, int y, int argb) {
        //? if >=26.1 {
        /*g.centeredText(Minecraft.getInstance().font, text, x, y, argb);
        *///?} else {
        g.drawCenteredString(Minecraft.getInstance().font, text, x, y, argb);
        //?}
    }

    /** Hover-event tooltip for {@code style} on 1.21.1; a no-op on 26.x, where hoverable {@link #text} does it. */
    public void hoverTooltip(Style style, int mouseX, int mouseY) {
        //? if <26.1 {
        if (style != null && style.getHoverEvent() != null) g.renderComponentHoverEffect(Minecraft.getInstance().font, style, mouseX, mouseY);
        //?}
    }
}
