# Menu input and lifecycle contract

Source: `rendering/src/main/kotlin/com/dungeonMaster/MenuScreen.kt` at `b7e21204e3d6901b349fd11a35402ae1c603f631`. Behavior is preserved by the 5.5 extraction; the GL runtime harness asserts the same cases on both revisions.

## Input routing

- `show` installs `InputMultiplexer(stage, keyboardInput)`: the stage receives mouse events first, the keyboard adapter second.
- Mouse: `touchDown` on the start hit area returns `true` only for `Input.Buttons.LEFT`; `touchUp` sets `startGameRequested` (the original does not check the button on touch up).
- Keyboard `keyDown`:
  - Enter or Space always sets `startGameRequested` and consumes, even while the dialog is visible (second press confirms).
  - Backspace is consumed only while the dialog is visible; it removes one character when non-empty.
  - Escape is consumed only while the dialog is visible and closes it.
  - Everything else returns `false`.
- Keyboard `keyTyped`: returns `false` while the dialog is hidden. While visible it always consumes; digits append only while the length is below 18.
- `resize` updates the stage viewport and recomputes the hit-area bounds from the same button geometry used for drawing; zero or negative sizes are ignored before the stage exists.
- The stage is created in `show` and disposed in `dispose`; the shared `GameAssets` are never disposed by the screen.

## Activation state machine (render)

`startGameRequested` is reset at the start of handling:
1. First activation with the dialog hidden: show the dialog and clear the old input.
2. Activation with the dialog visible: parse the input as `Long`, falling back to `System.currentTimeMillis()` when empty or invalid, then `Main.startNewGame(seed)`.

## Case IDs asserted by the GL runtime harness

| ID | Case | Assertion |
|---|---|---|
| M01 | first/second start semantics | Enter opens the dialog without a world transition; second Enter starts exactly one world with the typed seed |
| M02 | keyboard consumption/dialog editing | digits typed, Backspace edit, Escape close, 18-character cap, non-digit consumption while visible, hidden returns `false` |
| M03 | mouse and stage event ordering | a stage hit-area click opens the dialog; non-left button is not accepted by `touchDown`; stage has priority in the multiplexer |
| M04 | resize and invalid sizes | resize to 1280x720 updates viewport and hit bounds; invalid size is a no-op |
| M05 | repeated navigation | menu -> world -> menu -> world -> menu with no duplicate activation per press |
| M06 | stage/shared asset ownership | stage disposed with the screen; shared assets survive switches and are disposed once at close |

The menu input state machine cases that do not need a GL context (consumption and editing rules) are additionally covered by direct assertions in the runtime harness event log; the pixel captures prove the visible states (initial menu, seed dialog, typed seed, first world frame, resized world, returned menu).
