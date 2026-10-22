package dev.splitchat.editor;

import dev.splitchat.SplitChatClient;
import dev.splitchat.chat.RecentMessages;
import dev.splitchat.core.filter.Condition;
import dev.splitchat.core.filter.IncomingMessage;
import dev.splitchat.core.filter.Route;
import dev.splitchat.core.filter.Rule;
import dev.splitchat.core.filter.TextMode;
import dev.splitchat.core.web.RuleEditorServer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;

import java.io.IOException;
import java.net.URI;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Game-side glue for the browser Rule editor: starts the local server and opens the browser. */
public final class RuleEditor {
    private static final SystemToast.SystemToastId TOAST = new SystemToast.SystemToastId();
    private static final GameEditorBackend BACKEND = new GameEditorBackend();
    private static RuleEditorServer server; // client thread only

    private RuleEditor() {}

    /** Starts the server if needed and opens the Rule editor in the browser. Client thread. */
    public static void open() {
        if (server == null) server = new RuleEditorServer(BACKEND);
        URI url;
        try {
            url = server.start();
        } catch (IOException e) {
            SplitChatClient.LOGGER.error("Could not start the rule editor server", e);
            toast(Component.translatable("splitchat.editor.failed"));
            return;
        }
        CompletableFuture.supplyAsync(() -> openBrowser(url)).thenAcceptAsync(opened -> toast(opened
                ? Component.translatable("splitchat.editor.opened")
                : Component.translatableWithFallback("splitchat.editor.browserFailed", "Couldn't open your browser")),
                Minecraft.getInstance());
    }

    /**
     * Opens the URL like vanilla's openUri does, minus its logging: the URL carries the secret token, so it must never
     * reach chat or the log. Off-thread, as vanilla does it.
     */
    private static boolean openBrowser(URI url) {
        //? if >=26.1 {
        /*return org.lwjgl.sdl.SDLMisc.SDL_OpenURL(url.toString());
        *///?} else {
        String u = url.toString();
        String[] command = switch (net.minecraft.Util.getPlatform()) {
            case WINDOWS -> new String[]{"rundll32", "url.dll,FileProtocolHandler", u};
            case OSX -> new String[]{"open", u};
            default -> new String[]{"xdg-open", u};
        };
        try {
            Process process = Runtime.getRuntime().exec(command);
            process.getInputStream().close();
            process.getErrorStream().close();
            process.getOutputStream().close();
            return true;
        } catch (IOException e) {
            SplitChatClient.LOGGER.error("Could not open the rule editor in the browser: {}", e.getMessage());
            return false;
        }
        //?}
    }

    /**
     * "Create rule from message": stores a draft prefilled from this chat line and opens the editor. {@code known} is
     * the line's normalized message if the caller has it (Secondary lines), else it's looked up. Client thread.
     */
    public static void createRuleFrom(Component message, IncomingMessage known) {
        IncomingMessage normalized = known != null ? known : RecentMessages.find(message);
        String sender = normalized == null ? null : normalized.sender();
        Rule rule = new Rule();
        if (sender != null) {
            rule.name = "From " + sender;
            rule.conditions.add(new Condition.Sender(List.of(sender), false));
        } else {
            rule.name = "From chat message";
            String text = normalized != null ? normalized.text() : message.getString();
            rule.conditions.add(new Condition.Text(TextMode.CONTAINS, excerpt(text), false, false, false));
        }
        rule.action = Route.SECONDARY;
        rule.stopHere = true;
        BACKEND.draft.set(rule);
        open();
    }

    /** Stops the server; called on game exit. */
    public static void shutdown() {
        if (server != null) server.stop();
    }

    /** At most ~60 chars, cut at a word boundary when one is near the end. */
    static String excerpt(String text) {
        String t = text.strip();
        if (t.length() <= 60) return t;
        int cut = t.lastIndexOf(' ', 60);
        return t.substring(0, cut >= 30 ? cut : 60).strip();
    }

    private static void toast(Component message) {
        Minecraft mc = Minecraft.getInstance();
        //? if >=26.1 {
        /*SystemToast.addOrUpdate(mc.gui.toastManager(), TOAST, Component.literal("SplitChat"), message);
        *///?} else {
        SystemToast.addOrUpdate(mc.getToasts(), TOAST, Component.literal("SplitChat"), message);
        //?}
    }
}
