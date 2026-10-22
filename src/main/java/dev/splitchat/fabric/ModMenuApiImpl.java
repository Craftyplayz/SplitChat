package dev.splitchat.fabric;

// Whole-file loader gate: Stonecutter comments the body out on non-Fabric nodes, leaving only the package line.
//? if fabric {
/*import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import dev.splitchat.gui.SettingsScreen;

// Mod Menu's config button. Only loaded by Mod Menu, so the mod works without it.
public class ModMenuApiImpl implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return SettingsScreen::new;
    }
}
*///?}
