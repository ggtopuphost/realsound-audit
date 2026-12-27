# Media integration: what a Paper plugin can and cannot do

This document is a hard implementation boundary for REALSOUND. Never show a track as
playing in Minecraft unless audio is actually being rendered to the intended listener.

## Supported inside the Minecraft sound system

- Original bundled OGG audio and user-provided OGG files for which the server operator has distribution rights.
- Other direct audio formats only after a vetted decoder/transcoder is selected and licensing is confirmed.
- Provider metadata, search results, artwork/thumbnail references where provider terms permit, and clickable links.

## YouTube

Use the official YouTube Data API for search/metadata and the official YouTube embedded/IFrame player in a separate browser page if an external player page is implemented. A Paper server cannot render the YouTube audiovisual player inside a vanilla Minecraft client. Do not extract audio, download/cache audiovisual content, provide background playback, remove player controls/ads, or split audio from video.

## Spotify

The Spotify Web API can read metadata and, with user OAuth scopes, control a user's active Spotify Connect device. The Web Playback SDK can play in a supported browser for an eligible Premium user. These are user-authorized Spotify playback surfaces, not a source of audio for a shared Minecraft speaker. Spotify's platform rules prohibit broadcasting Spotify content and synchronizing it with visual media. Therefore REALSOUND must not relay Spotify audio into Minecraft speakers, apply DSP to Spotify content, or synchronize Spotify playback with in-game lights/video. A companion page may provide compliant account-authorized control/playback only if it stays within Spotify's current terms.

## Video in Minecraft

A Paper-only plugin cannot decode and display arbitrary YouTube/MP4 video on vanilla clients. Genuine in-game video requires a separately installed client mod or a supported external display system. Do not fake this with a static thumbnail or claim that the video is playing in-world.

## Acceptance criteria for provider features

- Distinguish SEARCHED, LINKED, AUTHORIZED, PLAYING, PAUSED, and ERROR states.
- Never equate metadata search success with playback success.
- Never store user access tokens in plaintext; use per-user OAuth, expiry handling, revocation, and redacted logs.
- Provider integrations must fail closed when authorization or policy requirements are not met.
- The shared Minecraft PA system accepts only locally supplied/licensed assets, not Spotify or extracted YouTube streams.
