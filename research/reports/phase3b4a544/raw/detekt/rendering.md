# detekt

## Metrics

* 12 number of kt files

* 3 number of packages

* 39 number of classes

* 126 number of functions

* 300 number of properties

## Complexity Report

* 1,529 lines of code (loc)

* 1,328 source lines of code (sloc)

* 1,085 logical lines of code (lloc)

* 38 comment lines of code (cloc)

* 317 cyclomatic complexity (mcc)

* 290 cognitive complexity

* 7 number of total findings

* 2% comment source ratio

* 292 mcc per 1,000 lloc

* 6 findings per 1,000 lloc

## Issues (7)

### complexity, CognitiveComplexMethod (5)

Prefer splitting up complex methods into smaller, easier to understand methods.

[Documentation](https://detekt.dev/docs/2.0.0-alpha.3/rules/complexity#cognitivecomplexmethod)

* Error: rendering/src/main/kotlin/com/dungeonMaster/MenuScreen.kt:33:18
```
The function show appears to be too complex based on Cognitive Complexity (complexity: 17). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
30     private var seedDialogVisible = false
31     private var seedInput = ""
32 
33     override fun show() {
!!                  ^ error
34         stage = Stage(ScreenViewport())
35         startButtonHitArea.addListener(object : InputListener() {
36             override fun touchDown(event: InputEvent, x: Float, y: Float, pointer: Int, button: Int): Boolean {

```

* Error: rendering/src/main/kotlin/com/dungeonMaster/generation/TileResolver.kt:26:18
```
The function resolvePixmap appears to be too complex based on Cognitive Complexity (complexity: 18). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
23         finally { map.dispose() }
24     }
25 
26     internal fun resolvePixmap(atlas: Pixmap, fields: NoiseFields, biomes: Array<Array<Biome>>, hydrology: Hydrology, seed: WorldSeed): Pixmap {
!!                  ^ error
27         val size = fields.size
28         val map = Pixmap(size * TILE, size * TILE, Pixmap.Format.RGBA8888)
29         map.setBlending(Pixmap.Blending.SourceOver)

```

* Error: rendering/src/main/kotlin/com/dungeonMaster/generation/TileResolver.kt:68:17
```
The function materialTile appears to be too complex based on Cognitive Complexity (complexity: 23). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
65     }
66 
67     /** Pixel-space interpolation of tile-scale weights keeps material changes off tile edges. */
68     private fun materialTile(
!!                 ^ error
69         map: Pixmap, atlas: Pixmap, variant: Int, x: Int, y: Int,
70         weights: Array<Array<TerrainMaterialResolver.Weights>>,
71         center: TerrainMaterialResolver.Weights

```

* Error: rendering/src/main/kotlin/com/dungeonMaster/generation/TileResolver.kt:108:17
```
The function drawTransitions appears to be too complex based on Cognitive Complexity (complexity: 31). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
105         return (r shl 24) or (g shl 16) or (blue shl 8) or 255
106     }
107 
108     private fun drawTransitions(map: Pixmap, atlas: Pixmap, biomes: Array<Array<Biome>>) {
!!!                 ^ error
109         val size = biomes.size
110         for (y in 0 until size) for (x in 0 until size) {
111             val current = biomes[y][x]

```

* Error: rendering/src/main/kotlin/com/dungeonMaster/generation/TileResolver.kt:138:17
```
The function drawCoastlines appears to be too complex based on Cognitive Complexity (complexity: 20). Defined maximum allowed complexity for methods is set to '15'
```
```kotlin
135      * Water depth bands are selected from the same scalar field on both sides of tile edges,
136      * so an atlas variant boundary cannot introduce a rectangular water material patch.
137      */
138     private fun drawCoastlines(
!!!                 ^ error
139         map: Pixmap,
140         atlas: Pixmap,
141         fields: NoiseFields,

```

### complexity, CyclomaticComplexMethod (1)

Prefer splitting up complex methods into smaller, easier to test methods.

[Documentation](https://detekt.dev/docs/2.0.0-alpha.3/rules/complexity#cyclomaticcomplexmethod)

* Error: rendering/src/main/kotlin/com/dungeonMaster/generation/TileResolver.kt:108:17
```
The function drawTransitions appears to be too complex based on Cyclomatic Complexity (complexity: 26). The maximum allowed complexity for methods is set to '15'
```
```kotlin
105         return (r shl 24) or (g shl 16) or (blue shl 8) or 255
106     }
107 
108     private fun drawTransitions(map: Pixmap, atlas: Pixmap, biomes: Array<Array<Biome>>) {
!!!                 ^ error
109         val size = biomes.size
110         for (y in 0 until size) for (x in 0 until size) {
111             val current = biomes[y][x]

```

### complexity, NestedBlockDepth (1)

Excessive nesting leads to hidden complexity. Prefer extracting code to make it easier to understand.

[Documentation](https://detekt.dev/docs/2.0.0-alpha.3/rules/complexity#nestedblockdepth)

* Error: rendering/src/main/kotlin/com/dungeonMaster/generation/TileResolver.kt:138:17
```
Function drawCoastlines is nested too deeply.
```
```kotlin
135      * Water depth bands are selected from the same scalar field on both sides of tile edges,
136      * so an atlas variant boundary cannot introduce a rectangular water material patch.
137      */
138     private fun drawCoastlines(
!!!                 ^ error
139         map: Pixmap,
140         atlas: Pixmap,
141         fields: NoiseFields,

```

generated with [detekt version 2.0.0-alpha.3](https://detekt.dev/) on 2026-12-21 12:00:35 UTC
