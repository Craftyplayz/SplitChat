package dev.splitchat.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.splitchat.chat.ChatRouter;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Fallback routing for messages added straight to the main chat without a loader message event. */
@Mixin(ChatComponent.class)
public abstract class ChatComponentMixin {
    // The overload every add path funnels into.
    //? if >=26.1 {
    /*@Inject(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageSource;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V", at = @At("HEAD"), cancellable = true)
    *///?} else {
    @Inject(method = "addMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/GuiMessageTag;)V", at = @At("HEAD"), cancellable = true)
    //?}
    private void splitchat$route(CallbackInfo ci, @Local(argsOnly = true) Component message) {
        if (!ChatRouter.onDirectAdd(message)) ci.cancel();
    }
}
