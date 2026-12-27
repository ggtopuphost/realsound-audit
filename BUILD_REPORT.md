# Build, test and limitation report

## Build
- javac from Temurin JDK 25 (class version 69), compiled against paper-api SOURCE from PaperMC/Paper branch ver/26.1.2.
- Dependencies came from GitHub sources and Ubuntu packages, with compile-only stubs for unused BungeeCord chat,
  Checker annotations and LibraryLoader. None are in the JAR. Some versions differ from Paper's own.
- Maven and Gradle hosts were unreachable: build.gradle.kts is provided but has NOT been run.

## Tests: 11 of 11 passed (JUnit 5)
Audio math, amplifier heat model, deck queue, ownership and isolation logic, SQLite round trip and corrupt row,
resource pack contents/references/determinism, user OGG validation, pack web server, rate limiter,
YouTube and Spotify parsing against a local mock (with error and timeout for YouTube).

## NOT tested
No Paper server or Minecraft client was available. Startup, commands, GUIs, events, redstone, sound, particles,
models, pack delivery, disconnect and shutdown handling, and real API calls are all unverified.

## Limitations
- Audio is custom sounds in a resource pack. No live streaming; no YouTube/Spotify playback (search links only).
- No real EQ, mid/treble, reverb, limiter, meters or stereo pan. "Sub level" scales a separate low-frequency layer.
- Volume and position update once per loop (4 s for demos; once per track for your own files).
  Loop timing follows server ticks, so gaps or overlaps are possible.
- Pause resumes from the current loop, not the exact position. Pitch changes speed too.
- Two systems playing the same track near one player can stop each other's sound.
- Removing equipment in an unloaded chunk can leave its display entity behind.
- Pack server is plain HTTP on the configured port.

## Not implemented from the specification
Moving heads, strobes, lasers, beams, beat detection, light groups/presets; stands, racks and DJ booth models;
crafted GUI icons; speaker groups and per-channel routing/solo; favorites, history, album art, thumbnails;
MP3/WAV and direct URL sources; clone and import/export of systems; presets; schedules and auto shutdown;
indoor/outdoor profiles; permission-manager, diagnostics and settings GUIs; multiple config files and migrations.
