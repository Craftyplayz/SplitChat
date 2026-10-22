package dev.splitchat.core.config;

import dev.splitchat.core.filter.Route;
import dev.splitchat.core.filter.Rule;
import dev.splitchat.core.filter.SenderPattern;

import java.util.ArrayList;
import java.util.List;

/** Everything stored in config/splitchat.json. Bump CURRENT_SCHEMA and add a migration in ConfigIO when the format changes. */
public class SplitChatConfig {
    public static final int CURRENT_SCHEMA = 1;

    public int schemaVersion = CURRENT_SCHEMA;
    public boolean enabled = true;
    public Route defaultRoute = Route.MAIN;
    public int historySize = 100;
    public boolean soundOnSecondary = false;
    public boolean timestamps = false;
    public List<SenderPattern> senderPatterns = new ArrayList<>();
    public LayoutConfig layout = new LayoutConfig();
    public List<Rule> rules = new ArrayList<>();
}
