# Cyclic Extensions

A standalone NeoForge add-on for Cyclic. The initial focus is Harvester performance without replacing existing blocks or changing saved worlds.

## Development target

- Minecraft 1.21.1
- NeoForge 21.1.268
- Java 21
- Cyclic 1.14.2
- FLIB 0.2.9

Gradle resolves the two original mods via Modrinth. They are not included in the add-on JAR.

## Development

On Windows:

```powershell
.\gradlew.bat build
.\gradlew.bat runClient
```

On Linux:

```sh
bash gradlew build
bash gradlew runClient
```

## Harvester optimization (experimental)

The server-side mixin replaces only the scan/work section after stock redstone and energy checks. Coordinates are calculated on demand in the same order as FLIB 0.2.9. The original crop handling and per-success energy cost remain in place. Unloaded targets are skipped. The original Cyclic working-area limits (radius 0–12, height 0–16, maximum 25×25×17 positions) are intentionally preserved; there is no area expansion. Block IDs, GUI and cursor NBT are unchanged.

World config: `serverconfig/cyclicextensions-server.toml`

```toml
[harvester]
enabled = true
checksPerTick = 128
harvestsPerTick = 8
```

Set `enabled = false` to restore the stock scanner. For a baseline with optimized traversal but stock throughput, set both limits to 1. Each machine has its own limits; a shared/adaptive MSPT budget and crop index are not implemented yet. Neighboring chunks must already be loaded. Larger harvest limits may increase item entity counts, so benchmark with collection enabled.

`gradlew build` includes the scan order regression test, explicitly launched with the Java 21 toolchain even if Gradle itself runs on Java 17. In-game mixin, crop compatibility, power consumption, world reload and server performance still require validation.
