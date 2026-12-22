# Pixel comparison contract

## Canonical representation

- A capture is `(width, height, pixelBytes)`.
- `pixelBytes` is row-major, top row first, four bytes per pixel in canonical `R, G, B, A` order, independent of the native in-memory channel layout.
- The native `Pixmap` buffer is the source of truth. The channel permutation is not assumed: it is derived by comparing sampled native buffer bytes against `Pixmap.getPixel` RGBA values and is accepted only when one permutation is consistent for every sample.
- PNG files are transport only. Each written PNG is re-decoded and must reproduce the identical canonical digest of the native capture; PNG compression metadata is never part of the comparison.

## Digest

```
SHA-256( ASCII("w=<width>,h=<height>;") || canonicalPixelBytes )
```

Dimensions participate in the digest so a truncated or resized image cannot collide with a valid capture.

## Equality rule

- CPU native captures: exact byte equality. Zero tolerance, no masking, no color rounding, no SSIM.
- GL framebuffer captures: exact byte equality in the same environment, driver, JVM, native libraries, window size and input sequence. Frames whose content depends on a time-derived seed are marked `deterministic=false` in the plan and are excluded from cross-revision comparison, while their navigation and ownership facts are still asserted.
- A mismatch reports the first differing pixel `(x, y)` with expected/actual RGBA, the total differing pixel count and both digests. It is a failure, not a threshold.

## Case identity and inventories

- The expected case set is fixed before candidate generation in `render-qualification-plan.json`; each case pins `id`, kind, seed, world size, output dimensions, canonical digest, PNG digest and immutable world-input digest.
- Each side must produce exactly the expected case family set. A missing, extra, duplicated or stale capture fails verification.
- Header-only or empty images cannot pass: dimensions and a non-empty pixel body are part of the digest.
- World inputs are hashed before and after rendering; a changed input digest fails the case because the renderer may not mutate domain state.
- The borrowed atlas is hashed before and after every case; it must stay unchanged and undisposed.

## Negative controls (executed)

| ID | Mutation | Expected result |
|---|---|---|
| N01 | one channel byte changed in one pixel | rejected |
| N02 | first two rows swapped | rejected |
| N03 | wrong resolution (truncated row, smaller width) | rejected |
| N04 | missing capture | rejected |
| N05 | stale receipt (manifest digest does not match the capture) | rejected |

The controls run against real renderer output in `RenderQualificationTest` and independently against real PNG files with `tools/compare_png.py`; a control that does not reject is a failure.

## Trust boundary

The comparison proves equality of decoded pixel values for the pinned inputs and environment recorded in the plan. It does not prove absence of driver-level differences on other GPUs, and it does not turn a screenshot into scientific hydrology evidence.
