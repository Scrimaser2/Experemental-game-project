# Static analysis before/after

Command (unchanged Detekt configuration `docs/architecture/detekt.yml`, SHA-256
`2e554be18ba276c9e8c73bb1ef7b6f026dcbde90ebd0ee328b135d535952fa79`):

```
./gradlew :core:detektMain :core:detektResearch :core:detekt :research:detekt \
  :rendering:detekt :lwjgl3:detekt :android:detekt --rerun-tasks --continue --no-daemon --console plain
```

## Seven-scope table

| Scope | Before (5.4.1) | After (5.4.2) | Target |
|---|---:|---:|---:|
| `:core:detektMain` | 0 | **0** | 0 |
| `:core:detektResearch` | 20 | **0** | 0 |
| `:core:detekt` (aggregate) | 19 | **0** | 0 |
| `:research:detekt` | 0 | **0** | 0 |
| `:rendering:detekt` | 7 | **7, identical identities** | 7 identical |
| `:lwjgl3:detekt` | 0 | **0** | 0 |
| `:android:detekt` | 0 | **0** | 0 |

Unique debt across scopes: 27 before (20 research + 7 rendering; the core aggregate 19 is an
overlapping subset of the research findings), **7 after** (inherited rendering only).

Raw XML: `raw/detekt/*.xml`. Console logs: `raw/detekt/baseline-research-console.log`
(the 20 original research findings) and `raw/detekt/final-seven-scope-console.log`.
The seven-scope run exits 1 only because of the inherited `:rendering:detekt` findings.

## Inherited rendering identities (unchanged)

| File | Line:col | Rule |
|---|---|---|
| `MenuScreen.kt` | 33:18 | CognitiveComplexMethod |
| `TileResolver.kt` | 26:18 | CognitiveComplexMethod |
| `TileResolver.kt` | 68:17 | CognitiveComplexMethod |
| `TileResolver.kt` | 108:17 | CyclomaticComplexMethod |
| `TileResolver.kt` | 108:17 | CognitiveComplexMethod |
| `TileResolver.kt` | 138:17 | CognitiveComplexMethod |
| `TileResolver.kt` | 138:17 | NestedBlockDepth |

No Detekt suppression, baseline entry, rule exclusion, threshold change, rename trick or
source-set move was used. `detekt-baseline.xml` files are unchanged.
