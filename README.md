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

Install JDK 21 locally. The wrapper uses Gradle 8.14.3 and ModDevGradle 2.0.151 with official mappings. On Windows run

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

512 items/tick = 10,240 items/s theoretical per face at 20 TPS, not a measured network rate. Actual rates depend on buffers, recipes, adjacent inventories and the server tick budget. `verifyPipeTransfer` runs as part of Gradle check. Back up the world before replacing the JAR.

## Item pipe performance in 0.3.0

Stop Minecraft and replace the old Cyclic Extensions JAR. Keep Cyclic and FLIB installed. No world conversion or config reset is needed.

Each pipe indexes occupied and writable slots and reuses local routing data. Idle pipes without extraction skip neighbor lookups. Transfers batch change notifications per buffer. Full stacks can move directly between pipe buffers, including swapping an entire eligible batch into an empty buffer. External inventories still use simulated insertion and remainder recovery. No worker thread touches world state.

Run `/cyclicpipes profile` with permission level 2 to measure 600 complete server ticks across all dimensions. The result appears automatically. Use `/cyclicpipes stats` to check progress or see the last result. Times include synchronous inventory work inside item routing. Each intermediate hop counts the items again. External delivery counts accepted items, including those later re-extracted. Attempts without transfer count output calls moving zero items.

### Reproducing the benchmark

Run `./gradlew -PpipeTests runGameTestServer` in a fresh development run directory with default pipe settings. Run `./gradlew clean build` without the flag to package the mod. To reproduce the baseline, use the same test harness with only PipeBench.java and the 0.2.0 production sources at 7c1371e.

The test calls 12 connected Cyclic server tick handlers in order within one game tick. Each trial averages 700 steps per pipe. Two warmups precede seven measured trials in each of two JVMs per version. The table shows pooled medians in ns per pipe per step. Feeding the first buffer and clearing the output barrel happen outside the timed interval.

| Scenario | 0.2.0 | 0.3.0 |
| --- | ---: | ---: |
| Idle without extraction | 1636.5 | 124.5 |
| Delivering 512 logs per step | 6884 | 2058.5 |
| Full line and full barrel | 6056.5 | 381.5 |

These figures isolate routing. World tick order, extraction, external storage and other mods affect live performance. Other GameTests exercise filters, concurrent inputs sharing one output budget, disconnection, removal, NBT resizing and randomized slot comparisons.
