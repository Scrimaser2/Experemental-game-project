# Architecture before implementation

Source revision `89e7e331c189f3093d921a32545540a62130be00`, recorded from a clean working tree.

```mermaid
graph TD
  core[core: domain and runtime]
  rendering[rendering: graphical adapters]
  desktop[lwjgl3: desktop adapter]
  android[android: Android adapter]
  research[research: diagnostics and visual tools]
  rendering --> core
  desktop --> rendering
  desktop --> core
  android --> rendering
  research --> rendering
  research --> core
```

At baseline, Android declared only its rendering project edge, with core available transitively through `rendering`. The other physical module edges already followed the allowlist. Baseline `architectureCheck` verified only a subset: ARCH-002/016, ARCH-019, and ARCH-022. It did not resolve runtime project components or scan compiled core symbols/JAR entries. The baseline responsibility inventory, test results, and runtime measurements are in `baseline.md`.
