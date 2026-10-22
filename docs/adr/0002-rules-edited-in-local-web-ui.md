# Rules are edited in a local web UI, not an in-game screen

Rules are created and edited in a browser page served by the mod itself, instead of an in-game rule editor. A drag-reorderable rule list with nested conditions and a live tester is costly to build on vanilla screen widgets and easy to build in HTML. The page is one plain HTML/JS file shipped in the jar (no Node build), served by the JDK's built-in HTTP server on 127.0.0.1 with a random port and a secret token in the URL, started from an in-game button and stopped when the game exits. Matching and regex validation run in the mod's Java filter engine through that server, never in browser JavaScript, because Java and JavaScript regex differ and the tester must agree with the game. Changes apply only when the user clicks Save. The in-game settings screen keeps only General and Layout settings plus the button that opens the editor.

## Consequences

- The mod opens a local network port while the editor is in use; the token and an Origin check are required so other websites can't read or change rules.
- Editing rules needs a browser on the same machine.
