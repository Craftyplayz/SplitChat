package dev.splitchat.fabric.mixin;

// Whole-file loader gate: a Fabric-only mixin (26.x ChatListener), listed only in splitchat.fabric.mixins.json.
//? if fabric {
/*import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import dev.splitchat.chat.ChatRouter;
import dev.splitchat.core.filter.Route;
import net.minecraft.client.GameNarrator;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.ChatListener;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MessageSignature;
import net.minecraft.network.chat.PlayerChatMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

// Routes chat and system messages where vanilla adds them to the main chat: after its guards (blocked players,
// chat restrictions) and other mods' ALLOW_* vetoes, so suppressed messages have no side effects.
// Each add is followed by its narration call, which is dropped for HIDE.
@Mixin(ChatListener.class)
public abstract class ChatListenerMixin {
    @Unique
    private boolean splitchat$hidden;

    @WrapOperation(method = "showMessageToPlayer", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;addPlayerMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V"))
    private void splitchat$routeSigned(ChatComponent chat, Component message, MessageSignature signature, GuiMessageTag tag, Operation<Void> original,
                                       @Local(argsOnly = true) ChatType.Bound chatType, @Local(argsOnly = true) PlayerChatMessage signed) {
        splitchat$route(ChatRouter.onListenerAdd(message, chatType, signed.sender()), () -> original.call(chat, message, signature, tag));
    }

    // Disguised chat: no signed sender. Same lambda Fabric API's own ChatListenerMixin targets.
    @WrapOperation(method = "lambda$handleDisguisedChatMessage$0", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;addPlayerMessage(Lnet/minecraft/network/chat/Component;Lnet/minecraft/network/chat/MessageSignature;Lnet/minecraft/client/multiplayer/chat/GuiMessageTag;)V"))
    private void splitchat$routeDisguised(ChatComponent chat, Component message, MessageSignature signature, GuiMessageTag tag, Operation<Void> original,
                                          @Local(argsOnly = true) ChatType.Bound chatType) {
        splitchat$route(ChatRouter.onListenerAdd(message, chatType, null), () -> original.call(chat, message, signature, tag));
    }

    @WrapOperation(method = "handleSystemMessage", at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;addServerSystemMessage(Lnet/minecraft/network/chat/Component;)V"),
            @At(value = "INVOKE", target = "Lnet/minecraft/client/gui/components/ChatComponent;addClientSystemMessage(Lnet/minecraft/network/chat/Component;)V")})
    private void splitchat$routeSystem(ChatComponent chat, Component message, Operation<Void> original) {
        splitchat$route(ChatRouter.onListenerAdd(message, null, null), () -> original.call(chat, message));
    }

    @WrapOperation(method = {"showMessageToPlayer", "lambda$handleDisguisedChatMessage$0"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/multiplayer/chat/ChatListener;narrateChatMessage(Lnet/minecraft/network/chat/ChatType$Bound;Lnet/minecraft/network/chat/Component;)V"))
    private void splitchat$narrateChat(ChatListener listener, ChatType.Bound chatType, Component content, Operation<Void> original) {
        if (!splitchat$hidden) original.call(listener, chatType, content);
    }

    @WrapOperation(method = "handleSystemMessage", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/GameNarrator;saySystemChatQueued(Lnet/minecraft/network/chat/Component;)V"))
    private void splitchat$narrateSystem(GameNarrator narrator, Component message, Operation<Void> original) {
        if (!splitchat$hidden) original.call(narrator, message);
    }

    // SECONDARY keeps vanilla's narration (PLAN §8); only HIDE drops it.
    @Unique
    private void splitchat$route(Route route, Runnable add) {
        splitchat$hidden = route == Route.HIDE;
        if (route.showsInMain()) ChatRouter.passThrough(add);
    }
}
*///?}
