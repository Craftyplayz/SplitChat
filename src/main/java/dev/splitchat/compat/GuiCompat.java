package dev.splitchat.compat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;

/** Version shims for where the GUI state lives (26.x moved it from Minecraft/Gui to Gui/Hud). */
public final class GuiCompat {
    private GuiCompat() {}

    public static Screen screen() {
        //? if >=26.1 {
        /*return Minecraft.getInstance().gui.screen();
        *///?} else {
        return Minecraft.getInstance().screen;
        //?}
    }

    public static void setScreen(Screen screen) {
        //? if >=26.1 {
        /*Minecraft.getInstance().gui.setScreen(screen);
        *///?} else {
        Minecraft.getInstance().setScreen(screen);
        //?}
    }

    public static int guiTicks() {
        //? if >=26.1 {
        /*return Minecraft.getInstance().gui.hud.getGuiTicks();
        *///?} else {
        return Minecraft.getInstance().gui.getGuiTicks();
        //?}
    }

    public static ChatComponent chat() {
        //? if >=26.1 {
        /*return Minecraft.getInstance().gui.hud.getChat();
        *///?} else {
        return Minecraft.getInstance().gui.getChat();
        //?}
    }

    /** The objective vanilla shows in the sidebar (team-colour slot first), or null. Same rule as Gui's sidebar renderer. */
    public static Objective sidebarObjective() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return null;
        Scoreboard scoreboard = mc.level.getScoreboard();
        PlayerTeam team = scoreboard.getPlayersTeam(mc.player.getScoreboardName());
        DisplaySlot teamSlot = null;
        if (team != null) {
            //? if >=26.1 {
            /*teamSlot = team.getColor().map(c -> c.displaySlot()).orElse(null);
            *///?} else {
            teamSlot = DisplaySlot.teamColorToSlot(team.getColor());
            //?}
        }
        Objective objective = teamSlot != null ? scoreboard.getDisplayObjective(teamSlot) : null;
        return objective != null ? objective : scoreboard.getDisplayObjective(DisplaySlot.SIDEBAR);
    }

    /** Rows the sidebar draws for {@code objective} (vanilla caps it at 15). */
    public static int sidebarRows(Objective objective) {
        return (int) objective.getScoreboard().listPlayerScores(objective).stream().filter(s -> !s.isHidden()).limit(15).count();
    }
}
