package dev.splitchat.chat;

import dev.splitchat.SplitChatClient;
import dev.splitchat.core.filter.FormattingInfo;
import dev.splitchat.core.filter.IncomingMessage;
import dev.splitchat.core.filter.MessageType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.ChatType;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceKey;
import org.jetbrains.annotations.Nullable;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/** Turns a received Component into the Minecraft-free {@link IncomingMessage} the filter engine works on. */
public final class MessageNormalizer {
    private static final Pattern LEGACY_CODE = Pattern.compile("§.?", Pattern.DOTALL);

    /** Signed/disguised player chat: classified by the bound chat type. Unknown (server-defined) types count as player chat. */
    private static final Map<ResourceKey<ChatType>, MessageType> CHAT_TYPES = Map.of(
            ChatType.CHAT, MessageType.PLAYER_CHAT,
            ChatType.SAY_COMMAND, MessageType.SAY,
            ChatType.EMOTE_COMMAND, MessageType.EMOTE,
            ChatType.MSG_COMMAND_INCOMING, MessageType.WHISPER_IN,
            ChatType.MSG_COMMAND_OUTGOING, MessageType.WHISPER_OUT,
            ChatType.TEAM_MSG_COMMAND_INCOMING, MessageType.TEAM,
            ChatType.TEAM_MSG_COMMAND_OUTGOING, MessageType.TEAM);

    /** System messages: classified by the root translation key's prefix. First match wins. */
    private static final List<Map.Entry<String, MessageType>> KEY_PREFIXES = List.of(
            Map.entry("death.", MessageType.DEATH),
            Map.entry("chat.type.advancement.", MessageType.ADVANCEMENT),
            Map.entry("multiplayer.player.joined", MessageType.JOIN_LEAVE),
            Map.entry("multiplayer.player.left", MessageType.JOIN_LEAVE),
            Map.entry("commands.message.display.incoming", MessageType.WHISPER_IN),
            Map.entry("commands.message.display.outgoing", MessageType.WHISPER_OUT),
            Map.entry("chat.type.announcement", MessageType.SAY),
            Map.entry("chat.type.emote", MessageType.EMOTE),
            Map.entry("chat.type.team.", MessageType.TEAM),
            Map.entry("chat.type.text", MessageType.PLAYER_CHAT));

    private MessageNormalizer() {}

    /**
     * @param chatType   bound chat type for player chat, null for system messages
     * @param senderUuid signed sender, or null / nil UUID if unknown
     * @param overlay    action-bar message
     */
    public static IncomingMessage normalize(Component message, @Nullable ChatType.Bound chatType, @Nullable UUID senderUuid, boolean overlay) {
        Minecraft mc = Minecraft.getInstance();
        ClientPacketListener connection = mc.getConnection();
        ServerData server = mc.getCurrentServer();
        String serverAddress = server == null || server.ip == null ? null : server.ip.toLowerCase(Locale.ROOT);

        String raw = message.getString();
        String text = raw.indexOf('§') < 0 ? raw : LEGACY_CODE.matcher(raw).replaceAll("");

        if (senderUuid != null && senderUuid.getMostSignificantBits() == 0 && senderUuid.getLeastSignificantBits() == 0) senderUuid = null;
        String sender;
        PlayerInfo info = senderUuid == null || connection == null ? null : connection.getPlayerInfo(senderUuid);
        if (info != null) {
            sender = profileName(info);
        } else if (chatType != null) {
            // Unknown signed sender, or disguised chat: the chat type carries the display name.
            sender = chatType.name().getString();
        } else {
            sender = SplitChatClient.senderExtractor().extract(text, serverAddress,
                    name -> connection != null && connection.getPlayerInfo(name) != null);
        }

        String selfName = mc.player == null ? null : mc.player.getName().getString();
        return new IncomingMessage(text, raw, sender, senderUuid, classify(message, chatType, overlay), serverAddress, selfName, formatting(message));
    }

    static MessageType classify(Component message, @Nullable ChatType.Bound chatType, boolean overlay) {
        if (overlay) return MessageType.ACTION_BAR;
        if (chatType != null) {
            for (Map.Entry<ResourceKey<ChatType>, MessageType> e : CHAT_TYPES.entrySet()) {
                if (chatType.chatType().is(e.getKey())) return e.getValue();
            }
            return MessageType.PLAYER_CHAT;
        }
        if (message.getContents() instanceof TranslatableContents tc) {
            String key = tc.getKey();
            for (Map.Entry<String, MessageType> p : KEY_PREFIXES) {
                if (key.startsWith(p.getKey())) return p.getValue();
            }
        }
        return MessageType.SYSTEM;
    }

    private static FormattingInfo formatting(Component message) {
        Set<String> colors = new LinkedHashSet<>();
        boolean[] boldClick = new boolean[2];
        message.visit((Style style, String part) -> {
            if (part.isEmpty()) return Optional.empty();
            TextColor color = style.getColor();
            if (color != null) colors.add(color.serialize().toLowerCase(Locale.ROOT));
            if (style.isBold()) boldClick[0] = true;
            if (style.getClickEvent() != null) boldClick[1] = true;
            return Optional.empty();
        }, Style.EMPTY);
        return new FormattingInfo(Set.copyOf(colors), boldClick[0], boldClick[1]);
    }

    private static String profileName(PlayerInfo info) {
        //? if >=26.1 {
        /*return info.getProfile().name();
        *///?} else {
        return info.getProfile().getName();
        //?}
    }
}
