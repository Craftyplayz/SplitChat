# SplitChat

A client-side Minecraft mod that adds a **Secondary chat** on the right side of the screen and lets
you decide, with rules, which messages go there, stay in the main chat, show in both, or get hidden.
Rules are edited in a browser page served locally by the mod.

Builds for **NeoForge 1.21.1** and **Fabric 26.3**.

## Using it

- Open settings from the mod list (NeoForge) / Mod Menu (Fabric), the `/splitchat` command, or a
  keybind (unbound by default, under Controls → SplitChat).
- **Edit rules in browser…** opens the Rule editor. Changes go live when you click **Save**.
- Right-click any chat line while chat is open to create a rule from that message.
- `/splitchat rules` opens the Rule editor, `/splitchat clear` clears the Secondary chat.
- Config lives in `config/splitchat.json`.

## Building

Needs JDK 21 and 25 (Gradle downloads missing toolchains).

```
./gradlew build                     # both jars → versions/<node>/build/libs/
./gradlew :1.21.1-neoforge:build    # one node
./gradlew -p core test              # filter engine, config and web server tests (no Minecraft)
```

`runClient` (`./gradlew :1.21.1-neoforge:runClient`, `:26.3-fabric:runClient`) fails on NeoForge
when the project path contains a `!` (Java treats it as a jar separator). Use a path without one.

## Layout

| Path | What |
|---|---|
| `core/` | Plain Java, no Minecraft: rule model, filter engine, config IO, Rule editor HTTP server, `editor.html`. Own Gradle build + JUnit tests. |
| `src/main/java/dev/splitchat/chat/` | Routing (`ChatRouter`, `MessageNormalizer`), Secondary chat history and renderer |
| `src/main/java/dev/splitchat/gui/` | Settings, layout and sender-pattern screens |
| `src/main/java/dev/splitchat/editor/` | Starts the Rule editor server and opens the browser |
| `src/main/java/dev/splitchat/{neoforge,fabric}/` | Thin loader glue (events, keybinds, commands) |
| `src/main/java/dev/splitchat/compat/` | Small wrappers over APIs that differ between Minecraft versions |
| `src/main/java/dev/splitchat/mixin/` | Mixins (chat fallback routing, chat screen input, accessors) |
| `versions/<node>/gradle.properties` | Pinned versions per node |

Docs: [PLAN.md](PLAN.md) (design), [GLOSSARY.md](GLOSSARY.md) (terms), [docs/adr/](docs/adr/) (decisions).

## Extending

- **New condition type:** add a record to `core/.../filter/Condition.java`, a case in
  `FilterEngine.compile`, a discriminator in `ConfigIO`'s adapter, and one entry in
  `CONDITION_TYPES` in `core/src/main/resources/splitchat/editor.html`.
- **New rule template:** one entry in `TEMPLATES` in `editor.html`.
- **New message type classification:** one line in `MessageNormalizer`'s lookup tables.
- **New setting:** a field in `SplitChatConfig` and one `toggle(...)`/`slider(...)` line in `SettingsScreen`.
- **New Minecraft version / loader:** add a `node(...)` line in `settings.gradle.kts` and a
  `versions/<node>/gradle.properties`; use `//? if >=X {` blocks where APIs differ.
  Stonecutter keeps inactive branches as `/* */` comments: switch nodes with the
  "Set active project" task instead of editing them by hand, and reset to `1.21.1-neoforge` before committing.
