package dev.splitchat.compat;

import dev.splitchat.mixin.ChatComponentAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.ChatVisiblity;

import java.util.List;
//? if >=26.1 {
/*import net.minecraft.client.multiplayer.chat.GuiMessage;
*///?} else {
import net.minecraft.client.GuiMessage;
//?}

/** Finds which Main chat message is under the mouse while chat is open. */
public final class MainChatLines {
    private MainChatLines() {}

    /** The whole message whose (possibly wrapped) line is at the screen point, or null. */
    public static Component messageAt(double mouseX, double mouseY) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.chatVisibility().get() == ChatVisiblity.HIDDEN) return null;
        ChatComponent chat = GuiCompat.chat();
        ChatComponentAccessor acc = (ChatComponentAccessor) chat;
        List<GuiMessage.Line> lines = acc.splitchat$trimmedMessages();

        // Same mapping as vanilla ChatComponent.getMessageLineIndexAt (screenToChatX/Y).
        double scale = acc.splitchat$scale();
        double x = mouseX / scale - 4.0;
        double y = (mc.getWindow().getGuiScaledHeight() - mouseY - 40.0) / (scale * acc.splitchat$lineHeight());
        if (x < -4.0 || x > Mth.floor(acc.splitchat$width() / scale)) return null;
        if (y < 0 || y >= Math.min(chat.getLinesPerPage(), lines.size())) return null;
        int index = Mth.floor(y) + acc.splitchat$scrollPos();
        if (index >= lines.size()) return null;

        //? if >=26.1 {
        /*return lines.get(index).parent().content();
        *///?} else {
        // 1.21.1 lines have no parent link. Lines are newest first and a message's endOfEntry line is its lowest
        // index, so the number of endOfEntry lines below the message's group is its index in allMessages.
        while (index > 0 && !lines.get(index).endOfEntry()) index--;
        int message = 0;
        for (int i = 0; i < index; i++) if (lines.get(i).endOfEntry()) message++;
        List<GuiMessage> messages = acc.splitchat$allMessages();
        return message < messages.size() ? messages.get(message).content() : null;
        //?}
    }
}
