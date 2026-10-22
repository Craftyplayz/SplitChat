# SplitChat — Plan

A client-side mod that adds a **Secondary chat** and a rule system that decides which
messages go there. Rules are edited in a browser-based **Rule editor** served locally by the
mod, and can match on regex, words, senders, message type, formatting, and server.

Terms in **bold** are defined in [GLOSSARY.md](GLOSSARY.md). Decisions with lasting impact
are in [docs/adr/](docs/adr/).

---

## 1. Goals

1. Two chats on screen at once: the **Main chat** (vanilla) and the **Secondary chat**.
2. **Rules** decide the **Route** of each incoming message: MAIN, SECONDARY, BOTH, or HIDE.
3. A **Rule editor** in the browser for adding, editing, reordering and testing rules, with
   no need to edit JSON by hand.
4. **Client-side only.** Works on any server, vanilla or modded, and in singleplayer.
5. Ships for **NeoForge 1.21.1** and **Fabric latest** from one codebase.

Out of scope for v1: other loaders or Minecraft versions, more than two chats (the design
leaves room for it), and filtering outgoing messages.

---

## 2. Version targets

Only two targets ([ADR 0001](docs/adr/0001-neoforge-1211-and-fabric-latest.md)):

| Target | Loader | Java | Build plugin |
|---|---|---|---|
| 1.21.1 | NeoForge | 21 | ModDevGradle |
| **Latest** (26.3 at time of writing) | Fabric | 25 | Fabric Loom |

**Note on versions:** Mojang moved to year-based version numbers with **26.1**, and that
release needs Java 25. Before building, check fabricmc.net/develop for the newest Minecraft
and Fabric Loader/API versions and pin them. The "latest" target moves, so it is one
Stonecutter node that is easy to bump.

**Multi-version tooling:** [Stonecutter](https://stonecutter.kikugie.dev/) with two nodes,
`1.21.1-neoforge` and `26.3-fabric` (renamed when "latest" is bumped). One source tree, comment-style blocks
(`//? if fabric {`) for loader and version differences, one jar per node. A common-module
setup (Architectury, MultiLoader template) doesn't fit, because the two jars differ in both
loader and Minecraft version.

### Differences between the two targets

| Area | NeoForge 1.21.1 | Fabric latest |
|---|---|---|
| Message events | `ClientChatReceivedEvent` (cancelable; `System` subclass for system messages) | `ChatListener` mixin (chat/system), `ClientReceiveMessageEvents.ALLOW_GAME` (action bar) |
| Rendering | Pre-1.21.6 immediate `GuiGraphics` drawing | 1.21.6+ render-state GUI pipeline |
| Input | Raw `mouseClicked(x, y, button)` / `keyPressed(...)` | 1.21.9+ event records |
| Config screen entry | `IConfigScreenFactory` in the NeoForge mod list | Mod Menu (optional dependency) |
| Client command | `RegisterClientCommandsEvent` | `ClientCommandRegistrationCallback` |
| Mappings | Mojang (+ Parchment) | Unobfuscated, Mojang names |

**Decision:** Mojang names in both, and version and loader code in a thin `compat/` layer, so
the filter engine, config, web server and most UI code are shared.

---

## 3. Architecture

```
splitchat/
├─ SplitChatClient.java        entrypoint (per loader): loads config, registers events, keybinds, command
├─ filter/                     plain Java, no Minecraft imports
│  ├─ Rule.java                one Rule (conditions + Action + Modifiers)
│  ├─ Condition.java           sealed interface: TextMatch, Sender, MessageType, Server, Formatting
│  ├─ FilterEngine.java        evaluates Rules against an IncomingMessage → Route + Modifiers
│  ├─ IncomingMessage.java     normalized message: plain text, sender, type, server, formatting facts
│  └─ SenderExtractor.java     applies Sender patterns to system-message chat (see 4.3)
├─ chat/
│  ├─ SecondaryChat.java       its own history, scroll, unread count
│  ├─ SecondaryChatRenderer.java  draws the Secondary chat (right-justified, fade, below scoreboard)
│  ├─ RecentMessages.java      last 50 received messages, for testing rules
│  └─ ChatRouter.java          receives messages, asks FilterEngine, dispatches
├─ config/
│  ├─ SplitChatConfig.java     POJO + Gson load/save, schema version + migration
│  └─ ConfigIO.java            config/splitchat.json
├─ web/
│  ├─ RuleEditorServer.java    JDK HttpServer on 127.0.0.1, token check, JSON endpoints
│  └─ (resource) editor.html   the Rule editor: one plain HTML/JS file, no build step
├─ gui/
│  ├─ SettingsScreen.java      General | Layout tabs + "Edit rules in browser" button
│  └─ LayoutEditScreen.java    adjust the Secondary chat over a fake chat preview
├─ mixin/
│  ├─ ChatComponentMixin.java  fallback for messages other mods add straight to the chat HUD
│  ├─ GuiMixin.java            renders the Secondary chat
│  └─ ChatScreenMixin.java     scroll/click/hover on the Secondary chat, right-click "rule from message"
└─ compat/                     Stonecutter-gated shims: events, render, input, text, config entry
```

### Message flow

```
Server packet
   │
   ▼
Loader message event  (NeoForge ClientChatReceivedEvent / Fabric ChatListenerMixin)
   │      gives: Component, sender UUID for signed player chat, overlay flag
   ▼
IncomingMessage (plain text with § codes stripped, sender, type, server address)
   │
   ▼
FilterEngine → Route { MAIN | SECONDARY | BOTH | HIDE } + Modifiers
   │
   ├─ MAIN / BOTH       → let vanilla handle it
   ├─ SECONDARY / BOTH  → SecondaryChat.add(component)
   ├─ SECONDARY / HIDE  → cancel vanilla
   └─ HIDE              → write to the game log only
```

On NeoForge, `ClientChatReceivedEvent` fires after vanilla's block/restriction checks, so it routes
everything. Fabric's `ALLOW_*` events fire *before* those checks and don't stop at another mod's
veto, so on Fabric chat and system messages are routed by `ChatListenerMixin`, wrapping the calls
that add to the chat HUD; `ALLOW_GAME` is used only for action-bar messages. A fallback
`ChatComponentMixin` on `addMessage` covers messages that other mods add straight to the chat HUD,
skipping ones already routed (one-shot flag).

---

## 4. Filter system

### 4.1 Rule model

```jsonc
{
  "id": "b3c1…",
  "name": "Party chat",
  "enabled": true,
  "match": "ALL",                 // ALL | ANY: how conditions combine
  "conditions": [
    { "type": "text",   "mode": "REGEX", "pattern": "^\\[Party\\]", "caseSensitive": false },
    { "type": "server", "pattern": "*.hypixel.net" }
  ],
  "action": "SECONDARY",          // MAIN | SECONDARY | BOTH | HIDE
  "stopHere": true,
  "modifiers": { "sound": "minecraft:block.note_block.pling", "highlightColor": "#FFAA00" }
}
```

Rules run **top to bottom**:

- The **first** matching Rule sets the Route. Later matches never change it.
- A matching Rule without **Stop here** lets evaluation continue, so later matching Rules can
  add **Modifiers** (sound, highlight).
- The first matching Rule with **Stop here** ends evaluation.
- If nothing matches, the **Default route** (set in General, normally MAIN) applies.

### 4.2 Condition types

| Condition | Options | Example |
|---|---|---|
| **Text** | mode `CONTAINS` / `WORDS` (whole-word, any of a list) / `EXACT` / `STARTS_WITH` / `ENDS_WITH` / `REGEX`; case sensitivity; invert | `WORDS: trade, wts, wtb` |
| **Sender** | player name list, or UUID; `is` / `is not`; "me" shortcut | `Notch, jeb_` |
| **Message type** | player chat, system, whisper (incoming/outgoing), team, action bar, `/say`, `/me`, death, advancement, join/leave | `whisper` |
| **Server** | glob on server address; singleplayer toggle | `*.hypixel.net` |
| **Formatting** | message contains color X / is bold / has a click event (catches clickable links) | `color = gold` |
| **Group** | nested ALL/ANY list for complex logic (v1.1) | — |

**WORDS mode** compiles to `\b(?:w1|w2|…)\b` with every word `Pattern.quote`-escaped, so
users get whole-word matching without writing regex.

### 4.3 Getting the sender reliably

- **Signed player chat** (vanilla servers, many modern servers): the loader event gives the
  sender's UUID directly, which is exact.
- **System-message chat** (most Spigot/Paper/Bungee servers send chat as system messages):
  `SenderExtractor` runs an ordered list of **Sender patterns**, which are regexes with a
  named group `(?<name>…)`. Built-in defaults cover the common shapes: `<Name> msg`,
  `[Rank] Name: msg`, `Name » msg`, and `From Name: msg` for whispers. Users can add their own
  per server.
- Names are checked against the tab list (`ClientPacketListener.getOnlinePlayers()`) to cut
  false positives.

### 4.4 Performance and safety

- Compile regexes once when the config loads or rules are saved, never per message.
- Bad regex: the Rule editor shows the `PatternSyntaxException` inline and Save is blocked
  while any rule is invalid. Rules loaded with a bad regex are disabled with a warning.
- Catastrophic backtracking: run the match through a `CharSequence` wrapper that throws
  after a step budget, so one bad pattern can't freeze the game.
- Strip `§` formatting codes before text matching, with a per-rule option to match the raw
  text instead.

---

## 5. The Secondary chat

- **Own history** (default 100 lines, configurable). It does not share vanilla's buffer.
- **Position:** pinned to the **right edge** of the screen. Each line is **right-justified**:
  its text ends at the right edge, and wrapped lines are right-justified too.
- **Scoreboard:** when the scoreboard sidebar is visible, the Secondary chat's top edge stops
  at the scoreboard's bottom edge, so they never overlap.
- **Layout settings:** width, height, scale, background opacity and line spacing, set
  independently of vanilla's chat options.
- **Behavior matches vanilla:** lines fade after 10 s while chat is closed; the full history
  shows and scrolls when chat is open; click events (links, `/commands`) and hover tooltips
  work. Hit-testing uses the right-justified x positions.
- **Tabs (v1.1):** let each Rule name a tab ("Party", "Trade", "Whispers") and show them as
  small tabs on the Secondary chat, with unread badges.
- **Optional extras:** timestamps, a "compact duplicates" (×3) toggle, and a keybind to
  clear the Secondary chat.

---

## 6. Settings

### 6.1 In-game settings screen

Opened from the loader's mod list (NeoForge config button / Mod Menu on Fabric), a
**keybind** (default unbound), and the `/splitchat` client command. Built by hand on vanilla
`Screen` widgets, with no config library.

1. **General:** enable mod, Default route, history size, sound on Secondary chat message,
   timestamp toggle, Sender patterns list, and the **Edit rules in browser** button.
2. **Layout:** sliders for width, height, scale and opacity, and an "Adjust…" button that
   opens `LayoutEditScreen` over a fake chat preview.

### 6.2 Rule editor (browser)

See [ADR 0002](docs/adr/0002-rules-edited-in-local-web-ui.md).

- **Server:** `com.sun.net.httpserver.HttpServer` (built into the JDK, no dependency), bound
  to `127.0.0.1` on a random free port. Starts when the button is first clicked, stops when
  the game exits.
- **Security:** a random token generated at server start is part of the URL the button
  opens. Every request must carry the token, and requests whose `Origin` is not the
  server's own address are rejected, so other websites can't read or change rules.
- **Page:** one plain HTML/JS file shipped as a jar resource. No Node, no bundler.
- **Endpoints (JSON):**
  - `GET  /api/rules`: current rule set
  - `POST /api/rules`: validate and save the whole rule set; writes config and reloads rules
    in-game. Rejected with per-rule errors if any rule is invalid.
  - `POST /api/test`: run one rule (unsaved) against a sample message, returning per-condition
    pass/fail
  - `POST /api/test-recent`: run one rule against the last 50 received messages
  - `GET  /api/draft`: a pending "rule from message" prefill, if any
- **Matching always runs in Java** through these endpoints, never in browser JavaScript, so the
  tester agrees with the game.
- **Changes apply only on Save.** A half-edited regex never goes live.

**Page layout:**

- Rule list: drag handle · enable checkbox · name · one-line summary
  (`text ~ /^\[Party\]/ → SECONDARY`) · duplicate / delete. Drag-reorder uses native HTML5
  drag events.
- Rule form: name, enabled, ALL/ANY, conditions (add/remove), Action, Stop here, Modifiers.
- **Live tester:** sample message, sender and type; re-evaluates as you type (debounced) and
  shows which condition passed or failed.
- **Test against recent chat:** lists which of the last 50 messages the rule hits.
- **Templates:** *Whispers*, *Party/Guild*, *Trade spam*, *Specific player*,
  *Server announcements*, *Death messages*.
- **Import/export** the whole rule set as JSON (copy/paste or file), so people can share
  rule sets.

### 6.3 Create rule from message

Right-click a line in either chat while chat is open. The mod stores a draft rule prefilled
with that line's sender (or text if no sender), starts the server if needed, and opens the
Rule editor with the draft loaded.

---

## 7. Config storage

- `config/splitchat.json`, written with Gson. Saved when the settings screen closes and when
  the Rule editor saves.
- `"schemaVersion"` field plus a migration step, so later releases can change the format
  without wiping users' rules.
- **Per-server profiles (v1.1):** rule sets keyed by server address, with a global set as the
  fallback.

---

## 8. Compatibility

- **Other chat mods** (Chat Patches, Chat Heads, No Chat Reports, BetterChat, ChatTabs):
  routing uses the loaders' message events, which those mods also respect. Mixins inject at
  `HEAD`/`TAIL` or use `@WrapOperation` (MixinExtras, available on both loaders) and avoid
  `@Overwrite`. Test with Chat Patches and No Chat Reports in particular.
- **Chat reporting:** the mod only changes where messages are shown, never the signature
  chain, so it can't break secure chat.
- **Narrator:** messages routed to the Secondary chat are still passed to the narrator.
- **HIDE:** hidden messages are still written to `latest.log`.

---

## 9. Milestones

| # | Milestone | Done when |
|---|---|---|
| M0 | **Scaffold** | Stonecutter project with `1.21.1-neoforge` and `26.3-fabric` nodes builds empty jars. GitHub Actions builds both |
| M1 | **Filter engine** | `Rule`, conditions and `FilterEngine` as plain Java with no Minecraft imports, and JUnit tests for every mode, first-match routing, Modifier stacking, invalid regex and the backtracking guard |
| M2 | **Routing** | Messages go to MAIN/SECONDARY/BOTH/HIDE through both loaders' events. Secondary history is kept but only logged |
| M3 | **Secondary chat rendering** | Draws right-justified, fades, scrolls and stays below the scoreboard on NeoForge 1.21.1 |
| M4 | **Fabric latest port** | Render (render-state pipeline) and input (event records) shims. Both targets at parity |
| M5 | **Config + settings screen** | JSON persistence, General/Layout tabs, mod-list entry on both loaders, layout editor |
| M6 | **Rule editor** | Local server with token + Origin check, rule list, reorder, form, Save with validation |
| M7 | **Tester + templates** | Live tester, test against recent chat, templates, import/export |
| M8 | **Sender extraction** | Default Sender patterns, user patterns, tab-list check |
| M9 | **Polish** | Click/hover on the Secondary chat, Formatting condition, sounds, highlight, timestamps, rule from message |
| M10 | **Release** | Modrinth/CurseForge jars for both targets, README with screenshots |
| v1.1 | Tabs on the Secondary chat, per-server profiles, nested condition groups |

**M1 first:** the filter engine has no Minecraft dependency, so it can be built and fully
tested before any rendering work, and both targets share it.

---

## 10. Testing

- **Unit (JUnit 5):** FilterEngine, WORDS escaping, Sender patterns, config migration, Rule
  editor request validation (token, Origin, bad JSON).
- **Game tests:** Fabric client game tests (`fabric-client-gametest-api-v1`) on the Fabric
  node to inject messages and check routing. NeoForge node: manual checklist.
- **Manual matrix:** each target × {singleplayer, vanilla server, Paper server with a chat
  plugin} × {GUI scale 1–4, chat scale 0.5–1} × {scoreboard on/off}.
