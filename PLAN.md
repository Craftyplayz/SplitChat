# SplitChat — Plan

A client-side Fabric mod that adds a **second chat window** and a rule system that decides
which messages go there. Rules are edited in-game on a settings screen and can match on
regex, words, senders, message type, and server.

---

## 1. Goals

1. Two chat panes on screen at once: the **main chat** (vanilla) and a **secondary chat**.
2. **Rules** decide where each incoming message goes: main, secondary, both, or hidden.
3. A **settings screen** for adding, editing, reordering and testing rules, with no need to
   edit JSON by hand.
4. **Client-side only.** Works on any server, vanilla or modded, and in singleplayer.
5. Supports **Minecraft 1.20.1 – 1.21.1** and the **latest Fabric release** from one codebase.

Out of scope for v1: Forge/NeoForge builds, more than two panes (the design leaves room for
it), and filtering outgoing messages.

---

## 2. Version targets

| Target | Java | Why |
|---|---|---|
| 1.20.1 | 17 | Biggest modpack version |
| 1.20.4 | 17 | Last 1.20.x before the 1.20.5 component and data changes |
| 1.20.6 | 21 | Post-1.20.5 API |
| 1.21.1 | 21 | Long-lived 1.21 modding version |
| **Latest** (26.x at time of writing) | 25 | "Fabric latest" |

**Note on versions:** Mojang moved to year-based version numbers with **26.1**, and that
release needs Java 25. Before building, check fabricmc.net/develop for the exact newest
Minecraft and Fabric Loader/API versions and pin them in `gradle.properties`. The "latest"
target moves, so it should be one Stonecutter entry that is easy to bump.

**Multi-version tooling:** [Stonecutter](https://stonecutter.kikugie.dev/) on top of
Fabric Loom. One source tree with `//? if >=1.21 {` comment-style preprocessor blocks, and
one jar built per version. This is the standard approach for multi-version Fabric mods
and is much easier than separate branches.

### Version break points to plan around

| Area | What changes |
|---|---|
| Chat HUD API | `ChatHud` (Yarn) / `ChatComponent` (Mojmap): line-wrapping and `addMessage` signatures shift between versions |
| `DrawContext` / `GuiGraphics` | Rendering went through a large rewrite in **1.21.6+** (render-state GUI pipeline), so the second pane's render code needs a separate branch for it |
| Input | **1.21.9+** replaced the raw `mouseClicked(x, y, button)` / `keyPressed(key, scancode, mods)` parameters with event records, which affects screens and the pane's scroll and click handling |
| Text / components | 1.20.5 changed component serialization; 1.21.x changed click and hover events |
| Mappings | 26.x ships unobfuscated, so Yarn becomes less central. Use **Mojang mappings in all targets** to keep class names the same across versions |

**Decision:** write the mod against **Mojang mappings** everywhere, and keep version-specific
code in a thin `compat/` layer so the filter engine, config and most UI code are shared.

---

## 3. Architecture

```
splitchat/
├─ SplitChatClient.java        entrypoint: loads config, registers events and keybinds
├─ filter/
│  ├─ Rule.java                one rule (conditions + action)
│  ├─ Condition.java           sealed interface: TextMatch, Sender, MessageType, Server...
│  ├─ FilterEngine.java        evaluates rules against an IncomingMessage → Route
│  ├─ IncomingMessage.java     normalized message: plain text, raw Component, sender, type, server
│  └─ SenderExtractor.java     finds the player name in system-formatted chat (see 4.3)
├─ chat/
│  ├─ SecondaryChat.java       its own message history, scroll, unread count
│  ├─ ChatPaneRenderer.java    draws a pane (position, size, opacity, fade)
│  └─ ChatRouter.java          receives messages, asks FilterEngine, dispatches
├─ config/
│  ├─ SplitChatConfig.java     POJO + Gson load/save, schema version + migration
│  └─ ConfigIO.java            config/splitchat.json, import/export
├─ gui/
│  ├─ SettingsScreen.java      tabbed: General | Layout | Rules
│  ├─ RuleListWidget.java      reorderable list with enable toggles
│  ├─ RuleEditScreen.java      edit one rule, with a live test box
│  └─ LayoutEditScreen.java    drag and resize the second pane
├─ mixin/
│  ├─ ChatComponentMixin.java  intercepts addMessage; hides lines routed away from main
│  ├─ GuiMixin.java            renders the secondary pane next to the vanilla chat
│  └─ ChatScreenMixin.java     scroll/click/hover on the secondary pane while chat is open
└─ compat/                     Stonecutter-gated version shims (render, input, text)
```

### Message flow

```
Server packet
   │
   ▼
Fabric API ClientReceiveMessageEvents  (ALLOW_CHAT / ALLOW_GAME)
   │      gives: Component, signed sender GameProfile (player chat), overlay flag
   ▼
IncomingMessage (plain text with § codes stripped, sender, type, server address)
   │
   ▼
FilterEngine → Route { MAIN | SECONDARY | BOTH | HIDE } + optional modifiers
   │
   ├─ MAIN / BOTH → let vanilla handle it (return true)
   ├─ SECONDARY / BOTH → SecondaryChat.add(component)
   └─ SECONDARY / HIDE → cancel vanilla (return false)
```

Fabric API's `ClientReceiveMessageEvents` has existed since 1.19 and is the same across all
targets, so routing needs no mixin. Mixins are only needed for **rendering** and **input**
on the second pane. A fallback `ChatComponentMixin` on `addMessage` covers messages that
other mods inject straight into the chat HUD without going through the network events.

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
  "action": "MOVE",               // MOVE (secondary only) | COPY (both) | HIDE | KEEP (main only)
  "stopProcessing": true,         // first-match-wins when true
  "modifiers": { "sound": "minecraft:block.note_block.pling", "highlightColor": "#FFAA00" }
}
```

Rules run **top to bottom**. The first rule with `stopProcessing: true` that matches decides
the route. Rules without it can stack modifiers such as a sound or highlight. If nothing
matches, the **default route** (set in General, normally MAIN) applies.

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

- **Signed player chat** (vanilla servers, many modern servers): Fabric gives the sender's
  `GameProfile` directly, which is exact.
- **System-message chat** (most Spigot/Paper/Bungee servers send chat as system messages):
  `SenderExtractor` runs an ordered list of **sender patterns**, which are regexes with a named
  group `(?<name>…)`. Built-in defaults cover the common shapes: `<Name> msg`,
  `[Rank] Name: msg`, `Name » msg`, and `From Name: msg` for whispers. Users can add their own
  per server in the settings.
- Names are checked against the tab list (`ClientPacketListener.getOnlinePlayers()`) to cut
  false positives.

### 4.4 Performance and safety

- Compile regexes once when the config loads or a rule is saved, never per message.
- Bad regex: the rule editor shows the `PatternSyntaxException` inline and the rule cannot
  be saved while it is invalid. Rules loaded with a bad regex are disabled with a warning.
- Catastrophic backtracking: run the match through a `CharSequence` wrapper that throws
  after a step budget, so one bad pattern can't freeze the game.
- Strip `§` formatting codes before text matching, with a per-rule option to match the raw
  text instead.

---

## 5. The second chat pane

- **Own history** (default 100 lines, configurable). It does not share vanilla's buffer.
- **Layout presets:** right side of the screen (default), above the main chat, or free
  position (drag in `LayoutEditScreen`). Width, height, scale, background opacity and
  line spacing are all set independently of vanilla's chat options.
- **Behavior matches vanilla:** lines fade after 10 s while chat is closed; the full history
  shows and scrolls when chat is open; click events (links, `/commands`) and hover tooltips
  work.
- **Tabs (stretch goal):** let each rule name a tab ("Party", "Trade", "Whispers") and show
  them as small tabs on the second pane, with unread badges.
- **Optional extras:** timestamps per pane, a "compact duplicates" (×3) toggle, and a
  keybind to swap which pane has focus or to clear the second pane.

---

## 6. Settings screen

Opened from **Mod Menu** (optional dependency), a **keybind** (default unbound), and the
`/splitchat` client command.

**Library choice:** build the screens by hand on vanilla `Screen` widgets. A rule list with
drag-reorder, nested conditions and a live tester does not map well onto Cloth Config or
YACL list widgets, and avoiding them removes a dependency that would need a compatible
version for every target. Mod Menu stays an optional `modImplementation`.

### Tabs

1. **General:** enable mod, default route, history size, sound on secondary message,
   timestamp toggles, sender patterns list.
2. **Layout:** position preset, sliders for width, height, scale and opacity, and an
   "Edit position…" button that opens the drag editor over a fake chat preview.
3. **Rules**
   - List: drag handle · enable checkbox · name · one-line summary
     (`text ~ /^\[Party\]/ → MOVE`) · edit / duplicate / delete
   - "+ New rule" with **templates**: *Whispers*, *Party/Guild*, *Trade spam*,
     *Specific player*, *Server announcements*, *Death messages*
   - Import/export the whole rule set as JSON to the clipboard, so people can share rule sets

### Rule editor

```
┌ Edit rule ───────────────────────────────────────────┐
│ Name [Party chat              ]   Enabled [x]         │
│ Match [ALL ▾] of these conditions:                    │
│  [Text ▾] [Regex ▾] [^\[Party\]          ] Aa [ ] ✕   │
│  [Server ▾]         [*.hypixel.net       ]        ✕   │
│  + Add condition                                       │
│ Action [Move to 2nd chat ▾]   Stop here [x]           │
│ Sound [none ▾]   Highlight [■ #FFAA00]                │
│ ─ Test ─────────────────────────────────────────────  │
│ Message [[Party] Steve: anyone up for dungeons?]      │
│ Sender  [Steve]  Type [system ▾]                      │
│ ✔ Matches → Secondary   (regex group 0: "[Party]")    │
│ [Test against last 50 chat lines]                     │
│                         [Cancel]  [Save]              │
└───────────────────────────────────────────────────────┘
```

- The **live tester** re-evaluates on every keystroke and shows which condition passed or
  failed.
- **"Test against recent chat"** runs the rule over the last 50 received messages and lists
  hits, which is the quickest way to tune a regex.
- **"Create rule from message":** right-click (or shift-click) a chat line to get a new rule
  pre-filled with that sender or text.

---

## 7. Config storage

- `config/splitchat.json`, written with Gson. Save on screen close and when a rule is saved.
- `"schemaVersion"` field plus a migration step, so later releases can change the format
  without wiping users' rules.
- Optional **per-server profiles** (v1.1): rule sets keyed by server address, with a global
  set as the fallback.

---

## 8. Compatibility

- **Other chat mods** (Chat Patches, Chat Heads, No Chat Reports, BetterChat,
  ChatTabs): routing uses Fabric events, which those mods also respect. Mixins inject at
  `HEAD`/`TAIL` with `@WrapOperation` (MixinExtras, bundled with Fabric Loader 0.15+) and
  avoid `@Overwrite`. Test with Chat Patches and No Chat Reports in particular.
- **Chat reporting:** the mod only changes where messages are shown, never the signature
  chain, so it can't break secure chat.
- **Narrator:** messages moved to the secondary pane are still passed to the narrator.

---

## 9. Milestones

| # | Milestone | Done when |
|---|---|---|
| M0 | **Scaffold** | Stonecutter + Loom project builds empty jars for 1.20.1, 1.21.1 and latest. CI (GitHub Actions) builds every target |
| M1 | **Filter engine** | `Rule`, conditions and `FilterEngine` as plain Java with no Minecraft imports, and JUnit tests for every mode, invalid regex and the backtracking guard |
| M2 | **Routing** | Messages go to MAIN/SECONDARY/BOTH/HIDE through Fabric events. Secondary history is kept but only logged |
| M3 | **Second pane rendering** | Pane draws, fades and scrolls on 1.20.1 and 1.21.1 |
| M4 | **Latest-version port** | Render (1.21.6+ pipeline) and input (1.21.9+ events) shims. All targets at parity |
| M5 | **Config + General/Layout tabs** | JSON persistence, Mod Menu entry, layout drag editor |
| M6 | **Rules tab + rule editor** | List, reorder, templates, live tester, test-against-recent-chat |
| M7 | **Sender extraction** | Default patterns, user patterns, tab-list check |
| M8 | **Polish** | Click/hover on the secondary pane, sounds, highlight, timestamps, import/export, "rule from message" |
| M9 | **Release** | Modrinth/CurseForge jars per version, README with screenshots |
| v1.1 | Tabs on the second pane, per-server profiles, nested condition groups |

**M1 first:** the filter engine has no Minecraft dependency, so it can be built and fully
tested before any rendering work, and it is shared by every version target.

---

## 10. Testing

- **Unit (JUnit 5):** FilterEngine, WORDS escaping, sender patterns, config migration.
- **Game tests:** Fabric client game tests (`fabric-client-gametest-api-v1`, available on
  newer targets) to inject messages and check routing. On older targets, use a manual
  checklist.
- **Manual matrix:** each target × {singleplayer, vanilla server, Paper server with a chat
  plugin} × {GUI scale 1–4, chat scale 0.5–1}.

---

## 11. Open questions

1. **How far back?** This plan reads "before 1.21.1" as 1.20.1 → 1.21.1. Going down to
   1.19.x is possible, since Fabric's message events exist there, but it adds another render
   and text branch.
2. **Versions between 1.21.1 and latest** (1.21.4, 1.21.5, 1.21.8…): skip them, or add them
   as extra Stonecutter targets later?
3. **Default layout:** second pane on the right side or stacked above the main chat?
