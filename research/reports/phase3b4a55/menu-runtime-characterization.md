# Menu runtime characterization

Real GL runtime (`GlRuntimeQualification`, reference and candidate). Each row is an executed assertion in the harness, not a screenshot impression.

| ID | Case | Executed assertion | Result |
|---|---|---|---|
| M01 | first/second start semantics | Enter opens the seed dialog without leaving `MenuScreen`; second Enter starts exactly one world (`WorldMapScreen`, reflected seed `24301`, one texture replacement) | PASS |
| M02 | keyboard consumption/dialog editing | empty Backspace consumed and stays empty; non-digit typed is consumed without appending; digits append; Backspace removes one; 20 extra digits cap at 18; 18 Backspaces clear; Escape closes and is consumed; reopening resets the input | PASS |
| M03 | mouse and stage event ordering | right-button `touchDown` on the hit area is rejected and does not open the dialog; left click is accepted and opens it; stage is first in the multiplexer and the keyboard adapter handles only its own keys (recorded `handled` flags) | PASS |
| M04 | resize and invalid sizes | 1920x1080 -> 1280x720 real window/backbuffer resize captured; `resize(0,0)` and `resize(-5,10)` leave hit-area bounds `473.0,168.0,334.0,86.0` unchanged | PASS |
| M05 | repeated navigation | menu -> world (seed 24301) -> menu -> world (time seed) -> menu; distinct live world texture handles; no duplicate activation per press (`startGameRequested` reset observed through single transitions) | PASS |
| M06 | stage/shared asset ownership | menu stage shader program deleted after screen switch while shared sprite batch program stays live; shared assets survive every switch; at close all texture handles are 0 and the atlas Pixmap is disposed | PASS |

## Capture evidence

`01-menu-initial`, `02-seed-dialog`, `03-seed-dialog-typed` (asserted different from 02), `04-world-first`, `05-world-panned`, `06-world-resized`, `07-menu-returned`, `08-menu-dialog-after-return`, `09-world-time-seed` (nondeterministic, excluded from differential), `10-menu-final`.

## Source-level lifecycle notes

- `Main.switchTo` disposes the previous screen before `setScreen`; `MenuScreen.dispose` disposes only its own `Stage`, and the shared `GameAssets` are owned by `Main`.
- Each `showMenu` creates a new `MenuScreen`, so `show` runs once per instance on the supported path. The same-instance double-`show` listener duplication remains a theoretical source-level risk, not a reproduced defect on a supported path, so no behavior was changed for it.
- `GameAssets.generateWorld` creates the replacement texture before disposing the old one; the GL harness verifies the replaced GL texture is deleted exactly once.
