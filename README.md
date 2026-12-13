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

The current foundation does not change Cyclic's behavior yet. Planned Harvester changes include bounded per-tick scanning, cached scan state, crop indexing, configurable work areas and an adaptive server-tick budget. Existing energy rules, block IDs, UI and save compatibility must be preserved. Dedicated-server and client testing are required before release.
