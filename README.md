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

## Item pipes and crafting (experimental)

In the same world server config:

```toml
[itemPipes]
extractionRate = 512
transferRate = 512
bufferSlots = 16

[crafter]
enabled = true
intervalTicks = 1
craftsPerTick = 8
```

Ordinary Cyclic Item Cables use normal-size stacks and retain their original per-face NBT layout and filter card. Each extraction face and each output face has its own budget; the output budget is shared across incoming buffers. Existing one-slot saves expand on first tick; reducing bufferSlots retains occupied tail slots until drained. Extraction checks destination acceptance first; unexpected remainders are restored to the source or explicitly dropped with a warning instead of silently lost. No forced chunk loading. Full forward destinations apply backpressure rather than reversing flow. Block removal drains raw buffers including blocked faces. Bundled, fluid and energy cables are unchanged. Drain item pipes before removing the add-on or downgrading: vanilla Cyclic only processes slot zero of each face.

The crafter runs up to 8 successful ordinary crafts per tick with intervalTicks=1, charges the stock FE cost each time and uses the original recipe/result/output logic. Special recipes, recipes without declared ingredients and recipes with crafting remainders retain stock timing. Recipe lookup is reused only within the same tick; no persistent recipe cache. For the accelerated path, all ingredient debits are planned before mutating the input, matching the template's item and components, ignoring empty template cells, avoiding the stock failed-craft rollback and allowing completely full input inventories. Initial persisted timers may take up to 40 ticks to expire. Set enabled=false to restore stock crafter behavior.

512 items/tick = 10,240 items/s theoretical per face at 20 TPS, not a measured network rate. Actual rates depend on buffers, recipes, adjacent inventories and the server tick budget. `verifyPipeTransfer` is part of Gradle check; full game integration and throughput need testing. Back up the world before replacing the JAR.
