# SplitChat

A client-side Minecraft mod that shows a second chat on screen and decides, per incoming message, which chat shows it.

## Language

**Main chat**:
The vanilla chat display.
_Avoid_: Primary chat, vanilla pane

**Secondary chat**:
The second chat display added by the mod, pinned to the right edge of the screen below the scoreboard, with right-justified lines.
_Avoid_: 2nd chat, second pane, side chat

**Route**:
Where one incoming message is shown: MAIN, SECONDARY, BOTH or HIDE. A HIDE message appears in neither chat but is still written to the game log.
_Avoid_: Destination, target

**Rule**:
A named, ordered set of conditions plus the Route to apply when they match.
_Avoid_: Filter

**Action**:
The Route a Rule applies when it matches. Uses the Route names, never verbs.
_Avoid_: MOVE, COPY, KEEP

**Default route**:
The Route used when no Rule matches a message. It applies to chat messages only; an unmatched action-bar message stays in the action bar.

**Stop here**:
A Rule flag that ends evaluation after it matches. The first matching Rule always sets the Route; Stop here only prevents later Rules from adding Modifiers.
_Avoid_: stopProcessing (in prose)

**Modifier**:
An extra effect a matching Rule adds to a message, such as a sound or highlight colour, independent of its Route.

**Rule editor**:
The browser page, served locally by the mod, where Rules are created, ordered, tested and saved.
_Avoid_: Web UI, config page

**Sender pattern**:
A regex with a named `name` group that finds the sending player in chat a server sends as a system message.
