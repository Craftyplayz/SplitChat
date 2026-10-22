package dev.splitchat.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.platform.InputConstants;
import dev.splitchat.chat.SecondaryChat;
import dev.splitchat.chat.SecondaryChatRenderer;
import dev.splitchat.compat.GuiDraw;
import dev.splitchat.compat.MainChatLines;
import dev.splitchat.editor.RuleEditor;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
//? if >=26.1 {
/*import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import org.spongepowered.asm.mixin.Shadow;
*///?} else {
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
//?}

/** Secondary chat while chat is open: drawing, scrolling, clicks, hovers, and right-click "create rule from message". */
@Mixin(ChatScreen.class)
public abstract class ChatScreenMixin {

    //? if >=26.1 {
    /*@Shadow
    private boolean handleComponentClicked(Style clicked, boolean allowInsertions) {
        throw new AssertionError();
    }

    @Shadow
    private boolean insertionClickMode() {
        throw new AssertionError();
    }

    @Inject(method = "extractRenderState", at = @At("HEAD"))
    private void splitchat$render(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        // Hover tooltips come from the text renderer on 26.x.
        SecondaryChatRenderer.renderFocused(new GuiDraw(graphics));
    }

    // Runs after command suggestions had their chance, before vanilla's own chat click handling.
    @ModifyExpressionValue(method = "mouseClicked", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/CommandSuggestions;mouseClicked(Lnet/minecraft/client/input/MouseButtonEvent;)Z"))
    private boolean splitchat$mouseClicked(boolean handled, @Local(argsOnly = true) MouseButtonEvent event) {
        return handled || splitchat$click(event.x(), event.y(), event.button());
    }

    private boolean splitchat$clickStyle(Style style) {
        return handleComponentClicked(style, insertionClickMode());
    }

    private static boolean splitchat$shiftDown() {
        return Minecraft.getInstance().hasShiftDown();
    }
    *///?} else {
    @Inject(method = "render", at = @At("HEAD"))
    private void splitchat$render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        SecondaryChatRenderer.renderFocused(new GuiDraw(graphics));
    }

    // Tooltips draw immediately on 1.21.1, so after everything else.
    @Inject(method = "render", at = @At("TAIL"))
    private void splitchat$renderTooltip(GuiGraphics graphics, int mouseX, int mouseY, float partialTick, CallbackInfo ci) {
        new GuiDraw(graphics).hoverTooltip(SecondaryChatRenderer.hud().styleAt(mouseX, mouseY), mouseX, mouseY);
    }

    // Runs after command suggestions had their chance, before vanilla's own chat click handling.
    @ModifyExpressionValue(method = "mouseClicked", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/components/CommandSuggestions;mouseClicked(DDI)Z"))
    private boolean splitchat$mouseClicked(boolean handled, @Local(argsOnly = true, ordinal = 0) double x,
                                           @Local(argsOnly = true, ordinal = 1) double y, @Local(argsOnly = true) int button) {
        return handled || splitchat$click(x, y, button);
    }

    private boolean splitchat$clickStyle(Style style) {
        return ((Screen) (Object) this).handleComponentClicked(style);
    }

    private static boolean splitchat$shiftDown() {
        return Screen.hasShiftDown();
    }
    //?}

    private boolean splitchat$click(double x, double y, int button) {
        SecondaryChatRenderer secondary = SecondaryChatRenderer.hud();
        if (button == InputConstants.MOUSE_BUTTON_RIGHT) {
            SecondaryChat.Entry entry = secondary.entryAt(x, y);
            if (entry != null) {
                RuleEditor.createRuleFrom(entry.message(), entry.source());
                return true;
            }
            Component message = MainChatLines.messageAt(x, y);
            if (message == null) return false;
            RuleEditor.createRuleFrom(message, null);
            return true;
        }
        if (button == InputConstants.MOUSE_BUTTON_LEFT) {
            Style style = secondary.styleAt(x, y);
            return style != null && splitchat$clickStyle(style);
        }
        return false;
    }

    @Inject(method = "mouseScrolled", at = @At("HEAD"), cancellable = true)
    private void splitchat$mouseScrolled(double x, double y, double scrollX, double scrollY, CallbackInfoReturnable<Boolean> cir) {
        SecondaryChatRenderer secondary = SecondaryChatRenderer.hud();
        if (!secondary.isMouseOver(x, y)) return;
        double amount = Mth.clamp(scrollY, -1.0, 1.0);
        secondary.scroll((int) (splitchat$shiftDown() ? amount : amount * 7.0)); // vanilla's speed
        cir.setReturnValue(true);
    }

    @Inject(method = "removed", at = @At("TAIL"))
    private void splitchat$removed(CallbackInfo ci) {
        SecondaryChatRenderer.scrollToBottom();
    }
}
