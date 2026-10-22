package dev.splitchat;

import dev.splitchat.core.config.ConfigIO;
import dev.splitchat.core.config.SplitChatConfig;
import dev.splitchat.core.filter.FilterEngine;
import dev.splitchat.core.filter.RuleError;
import dev.splitchat.core.filter.SenderExtractor;
import dev.splitchat.core.filter.SenderPattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Loader-neutral client entrypoint and owner of the live config, filter engine and sender extractor.
 * All three are swapped together through {@link #apply(SplitChatConfig)}, so readers on any thread see a consistent set.
 */
public final class SplitChatClient {
    public static final String MOD_ID = "splitchat";
    public static final Logger LOGGER = LoggerFactory.getLogger("SplitChat");

    private record State(SplitChatConfig config, FilterEngine engine, SenderExtractor extractor) {}

    private static Path configFile;
    private static volatile State state;

    private SplitChatClient() {}

    public static void init(Path configDir) {
        configFile = configDir.resolve("splitchat.json");
        ConfigIO.LoadResult loaded = ConfigIO.load(configFile);
        loaded.warnings().forEach(w -> LOGGER.warn("Config: {}", w));
        state = build(loaded.config());
        LOGGER.info("SplitChat loaded with {} rules", loaded.config().rules.size());
    }

    public static SplitChatConfig config() {
        return state.config();
    }

    public static FilterEngine engine() {
        return state.engine();
    }

    public static SenderExtractor senderExtractor() {
        return state.extractor();
    }

    /** Makes {@code config} live (rebuilding the engine and extractor) and saves it to disk. */
    public static void apply(SplitChatConfig config) {
        state = build(config);
        try {
            ConfigIO.save(configFile, config);
        } catch (IOException e) {
            LOGGER.error("Could not save {}", configFile, e);
        }
    }

    private static State build(SplitChatConfig config) {
        FilterEngine engine = new FilterEngine(config.rules, config.defaultRoute);
        for (RuleError e : engine.errors()) LOGGER.warn("Rule {} disabled: {}", e.ruleId(), e.message());
        // User patterns run before the built-in ones so they can override them.
        List<SenderPattern> patterns = new ArrayList<>(config.senderPatterns);
        patterns.addAll(SenderExtractor.defaults());
        return new State(config, engine, new SenderExtractor(patterns));
    }
}
