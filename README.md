# Cyclic Extensions

NeoForge add-on for Cyclic item pipes, harvesters and crafters.

## Cyclic Extensions 0.4.0

Replace the previous Cyclic Extensions JAR with one copy of this version in mods. Keep Cyclic and FLIB. Install on the client for facade culling and on the server for routing. The integrated server runs in the client process. Keep a backup. Existing inventories retain the per-face NBT layout. Drain all slots before downgrading to stock Cyclic.

### Routing and compatibility

* The server keeps six independent buffers with occupied/writable masks, an active-face mask and an invalidated packed-stack count. Batch moves between matching buffers preserve stack limits and components. Large old stacks drain fully on removal. Full destinations retain their routes.
* Lookups use NeoForge capability invalidation, block state checks and chunk availability. Each face is queried lazily. Inventory implementations must invalidate changed capabilities. Unconnected equipment that never signals changes may need reconnection.
* On first traffic the router examines up to 4096 loaded item pipes in a connected component. Trees prune branches without destinations. Rings use decreasing distance to the nearest outlet. A full or filtered nearest outlet in a ring may cause backpressure even if a more distant outlet would accept the stack. Directional pipe-to-pipe extraction and oversized components fall back to local forwarding. Prefer acyclic networks with separate outlets for large farms.
* An empty hopper pot above a pipe with a single extraction face wakes its pipe after a harvest or a nonempty storage write. Passing items and invalidation wake routing. Other sources keep per-tick extraction by default. Optional Botany Pots hooks target 21.1.44. The fallback covers direct list writes and other mod versions. A push into an extraction face observes the extraction card. The card does not apply to ordinary transit.
* The client skips the stock global facade renderer on bare item pipes. Facade states, baked models and third-party renderers remain enabled. No changes to Sodium are required.
* An invisible parent criterion restores Cyclic 1.14.2's orphaned triple_effects advancement. It has no rewards or toast.

### Measurements

Use the following commands in separate runs with default settings. The stress task places blocks outside the template. Use a disposable development world only. Put Botany Pots 21.1.44, Bookshelf 21.1.81 and Prickle 21.1.11 in run/mods for the pot benchmark. Without Botany Pots the large test uses barrels. The release build excludes all three test source trees.

```sh
bash gradlew -PpipeTests -PpipeStress runGameTestServer
bash gradlew -PpipeClientChecks runData
bash gradlew clean build
```

The test rig uses real NeoForge blocks in a GameTest world. It drives 28,324 pipe tick methods in a fixed order on 240 lines of 118 and one line of four. It excludes general world ticking, crop generation, filling sources and counting results. One baseline run at d23d48d with the same initial harness and one release run produced these medians. Short timings vary with JVM warmup and the host.

| Scenario | 0.3.0 | 0.4.0 |
| --- | ---: | ---: |
| 28,324 empty hopper pots, ms per sweep | 50.473 | 0.488 |
| 12 pipes, idle, ns per pipe | 40 | 38 |
| 12 pipes, 512 logs delivered, ns per pipe | 1353 | 680 |
| 12 pipes, blocked, ns per pipe | 655 | 174 |

The empty pot run uses 20 warmups and 60 samples. Its p95 was 0.765 ms on 0.4.0. In a separate active test all 28,324 pots received one apple each before every sweep. All apples reached the barrels in each ordered sweep. Four warmups and 21 samples gave a median of 44.905 ms and a p95 of 63.463 ms. One 512-item batch per line delivered 123,392 logs in one ordered step. Blocking every barrel and reopening them recovered all 28,324 apples. Test order favors end-to-end delivery. Real tick order and modded inventories can differ. These figures do not demonstrate a universal 1% CPU share or predict FPS.

The client data launch checks 28,324 bare lookups, facade on/off and a custom renderer through the transformed Minecraft dispatcher. It does not create an OpenGL context or benchmark frames. The server suite includes filter simulation and real pushes, a ring with a removed/replaced destination, a shared output budget, blocked-face drops, NBT shrinking, randomized comparisons and 25,000 full 4096-item buffer transfers.

Use `/cyclicpipes profile` with permission level 2 to measure 600 complete server ticks. Read progress or results with `/cyclicpipes stats`. The percentage divides timed synchronous routing by elapsed time between server pre/post tick events. Sleeping dispatch is counted separately and excluded from timed routing. External inventory code invoked by a route is included. Per-call timing adds overhead. Use spark for a full server or render-thread profile.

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
idlePollTicks = 1
potIdlePollTicks = 64

[crafter]
enabled = true
intervalTicks = 1
craftsPerTick = 8
```

Ordinary Cyclic Item Cables use normal-size stacks and retain their original per-face NBT layout and filter card. Each extraction face and each output face has its own budget; the output budget is shared across incoming buffers. Existing one-slot saves expand on first tick; reducing bufferSlots retains occupied tail slots until drained. Extraction checks destination acceptance first; unexpected remainders are restored to the source or explicitly dropped with a warning instead of silently lost. No forced chunk loading. Full forward destinations apply backpressure rather than reversing flow. Block removal drains raw buffers including blocked faces. Bundled, fluid and energy cables are unchanged. Drain item pipes before removing the add-on or downgrading: vanilla Cyclic only processes slot zero of each face.

The crafter runs up to 8 successful ordinary crafts per tick with intervalTicks=1, charges the stock FE cost each time and uses the original recipe/result/output logic. Special recipes, recipes without declared ingredients and recipes with crafting remainders retain stock timing. Recipe lookup is reused only within the same tick; no persistent recipe cache. For the accelerated path, all ingredient debits are planned before mutating the input, matching the template's item and components, ignoring empty template cells, avoiding the stock failed-craft rollback and allowing completely full input inventories. Initial persisted timers may take up to 40 ticks to expire. Set enabled=false to restore stock crafter behavior.

512 items/tick = 10,240 items/s theoretical per face at 20 TPS, not a measured network rate. Actual rates depend on buffers, recipes, adjacent inventories and the server tick budget. `verifyPipeTransfer` runs as part of Gradle check. Back up the world before replacing the JAR.
