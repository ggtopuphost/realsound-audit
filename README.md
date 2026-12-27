# REALSOUND Ultimate 1.0.1-dev (development build; live-server testing pending)

## Install
1. Put the JAR in `plugins/` of a Paper 26.1.x server (Java 25) and start it.
2. In `plugins/REALSOUND-Ultimate/config.yml` set `pack.public-host` to the address players use, and open TCP port 8765.
   Or upload the generated `realsound-pack.zip` somewhere and set `pack.external-url`.
3. `/rs reload`. Players accept the pack. Without it there is no sound and no models.

## First system (op by default for create)
    /rs create club
    /rs speaker add line
    /rs speaker add sub
    /rs speaker add light
    /rs playlist add A house
    /rs dj          (press Play)

## Commands
help, gui, create, remove, rename, list, info, zone, power, volume, bass, mixer, amplifier, dj, music, lighting,
playlist add A|B, search youtube|spotify, speaker add|clear, redstone (look at a wire), adddj, removedj, pack,
myvolume, save, reload, diagnostics

## Permissions
realsound.user (everyone), .owner and .admin (op), .dj .technician .lighting .music (everyone, but only on systems
you own or were added to with /rs adddj).

## Configuration
config.yml holds pack hosting, range, limits and API credentials (YouTube Data API key; Spotify client ID and secret).
Own music: put mono Ogg Vorbis files in `music/` (up to 32 files, 10 MB each), then `/rs reload`. Only use audio you have rights to.
Mono is needed for positional sound.


## GitHub Actions build

See [README-GITHUB-BUILD.md](README-GITHUB-BUILD.md) for instructions to build this project on GitHub Actions and download the JAR artifact.
