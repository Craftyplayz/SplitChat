package dev.splitchat.mixin;

import net.minecraft.client.gui.components.ChatComponent;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;
//? if >=26.1 {
/*import net.minecraft.client.multiplayer.chat.GuiMessage;
*///?} else {
import net.minecraft.client.GuiMessage;
//?}

/** Reads the Main chat's line list, for "create rule from message" on a right-clicked line. */
@Mixin(ChatComponent.class)
public interface ChatComponentAccessor {
    @Accessor("trimmedMessages")
    List<GuiMessage.Line> splitchat$trimmedMessages();

    @Accessor("allMessages")
    List<GuiMessage> splitchat$allMessages();

    @Accessor("chatScrollbarPos")
    int splitchat$scrollPos();

    @Invoker("getScale")
    double splitchat$scale();

    @Invoker("getWidth")
    int splitchat$width();

    @Invoker("getLineHeight")
    int splitchat$lineHeight();
}
