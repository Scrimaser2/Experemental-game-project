# GL runtime qualification

## Environment

- Host: macOS 26.3.1 on Apple M1 Pro, 16 GiB, 2560x1440 main display.
- JVM: Adoptium 21.0.6 (x86_64 under Rosetta), Gradle 9.5.1, LibGDX 1.14.2, LWJGL 3.4.1.
- GL context: real LWJGL3/GLFW window with hidden visibility (`setInitialVisible(false)`), `-XstartOnFirstThread`, vsync off.
- `glGetString` observed at runtime: vendor `Apple`, renderer `Apple M1 Pro`, version `2.1 Metal - 90.5`.
- Initial window/backbuffer 1920x1080; after `setWindowedMode` 1280x720, backbuffer 1280x720. No HiDPI scaling was observed for these logical sizes in this session.

This is a real OpenGL context with the real tracked assets. It is not a headless backend, mock `GL20`, fake terrain device or CPU Pixmap substitute. Android runtime is still not tested (compile only).

## Harness

`GlRuntimeQualification` in `lwjgl3/src/test` drives the production `Main` application through `Lwjgl3Application`, injects input through the actual `Gdx.input.inputProcessor` chain, and captures the real framebuffer with `Pixmap.createFromFrameBuffer` at fixed frame numbers. Every stage asserts observable state (screen class, reflected private seed/dialog/input/camera, GL texture and program object liveness, GL errors). Any failed assertion marks the report `failed`, prints a `FAILURE` event and exits through `Gdx.app.exit`; the Gradle task then fails. The harness is byte-identical in the reference and candidate worktrees (SHA-256 `ca117b681d98204d6e381398b39b8e62eb1362c4e0fde33ec7d802604655b5d4`).

## Captures

| ID | Size | Deterministic | PNG SHA-256 (reference) |
|---|---|---|---|
| 01-menu-initial | 1920x1080 | yes | `be13d0759b13c5f2e827333a0f2853b92834356168f41df25af26ff30885468e` |
| 02-seed-dialog | 1920x1080 | yes | `48d36a38ed21b066ab771375a128fad00a9d6791c0a1ea5d7dfe2c641c45919f` |
| 03-seed-dialog-typed | 1920x1080 | yes | `412122b7a7310d17959d0842e3429f6fab9b1942336fecdc1e44c7797dbcd5d8` (differs from the empty dialog, asserted) |
| 04-world-first | 1920x1080 | yes | `ca75618af9af886661fc5bc19ce54c4e385671691bc6c74a6b2d66c0478f2a0d` |
| 05-world-panned | 1920x1080 | yes | `3e5f637dd862f81c7fbb12562088e3691ea1c1364755aceda5e94a2cd38cc328` |
| 06-world-resized | 1280x720 | yes | `2df0acf19fecfcc8989cada7ab530b55ca461f19f737d112ef9e957978ef7b42` |
| 07-menu-returned | 1280x720 | yes | `6072ac95929ca1ce3f2f8ee9f30bd7026f97da9f088d3ba6a3cf54573e80d608` |
| 08-menu-dialog-after-return | 1280x720 | yes | `784fceeb6bfda5228cc9651aac7b1f93e0fd20a52bbe5c8d387358c2fbfe9e09` |
| 09-world-time-seed | 1280x720 | **no** (time seed) | excluded from differential |
| 10-menu-final | 1280x720 | yes | `6072ac95929ca1ce3f2f8ee9f30bd7026f97da9f088d3ba6a3cf54573e80d608` |

Full framebuffer PNGs are external artifacts under `runs/ref-gl-a` and `runs/cand-gl-a` (see `external-inventory.json`).

## Repeatability

Two independent reference runs produced identical hashes for every deterministic capture. The only differences were capture `03` (intentionally retimed so the typed dialog is visible) and `09` (time-derived seed, marked nondeterministic). No driver, font or antialiasing nondeterminism was observed, so no tolerance was introduced.

## Navigation and ownership assertions (reference run, all passed)

- Right-button press on the start hit area is not accepted and does not open the dialog.
- Enter opens the seed dialog without a world transition; the dialog stays on `MenuScreen`.
- Backspace edits (empty stays empty), non-digit typing is consumed without appending, digits append, the input is capped at 18 characters, Escape closes, reopening resets.
- Typed seed `24301` is carried by the `WorldMapScreen` (reflected) and starts exactly one world.
- The new world texture is a live GL texture and the replaced one is deleted exactly once (`glIsTexture`); filters are Nearest on world and atlas.
- Invalid resize sizes (0x0, -5x10) are no-ops on the hit-area bounds.
- Drag changes the camera (2800,2800 -> 2735.1853,2832.4075) and scroll changes zoom (8.0 -> 8.96).
- Window resize reaches 1280x720 and the world frame is captured at that size.
- Escape returns to the menu; a left click reopens the dialog; an empty seed starts a world whose seed lies inside the measured `[before, after]` time interval.
- The menu stage's shader program is deleted when the screen is disposed while the shared sprite batch program stays alive; shared assets survive every screen switch.
- At close, all asset texture handles (world, atlas, background, font) are 0 and the atlas Pixmap reports disposed.
- `glGetError` was 0 at every checked stage; the report's `glErrors` array is empty.

## Candidate comparison

`tools/compare_gl_reports.py` compared the reference and candidate reports (`raw/gl/comparison.json`): `equal: true`, problems empty. All nine deterministic captures have identical framebuffer PNG SHA-256 values and identical dimensions; the sampled colors match. `09-world-time-seed` is the only excluded capture because its seed comes from the clock. An independent Python decode of `04-world-first.png` on both sides reports zero differing pixels (digest `b470f09e...` on both).

## Boundaries

- Synthetic input through the real input processor, not a physical mouse/keyboard.
- Hidden window on one GPU/driver; other platforms and Android are not qualified.
- Pixel equality is a presentation check, not a hydrology or performance qualification.
- The 3D terrain viewer has no bounded runtime scenario in this revision; adding one would be a production change outside this phase, so no native viewer claim is made (see `remaining-debt.md`).
