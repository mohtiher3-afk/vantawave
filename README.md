# VantaWave — Android Music Visualizer & Video Creator

**Music. Visuals. Create.**

VantaWave is a native Android music player and layered visualizer studio for
turning local music into vertical videos for TikTok, Instagram Reels, and
YouTube Shorts.

> **Current status (stage 0+1):** the app builds and its core honesty/data-loss
> issues are fixed, but it is still a work in progress. Known limitations are
> listed at the end — please read them before relying on a feature.

---

## Key Features

### 1. Local Music Player & Library
- **MediaStore Scanner**: Scans on-device audio files across title, artist, album, and duration.
- **Built-in Demo Tracks**: Demo tracks are synthesized on-device and badged DEMO, for immediate testing with zero setup.
- **Media3 ExoPlayer Engine**: Playback, queue, shuffle, repeat, and seeking.
- **Background Playback & MediaSession**: Via `PlaybackService` with notification and lock-screen controls.
- **Favorites**: Room-persisted favorite songs. (Playlists exist in the data layer but cannot yet be opened/played — see limitations.)
- **Sleep Timer**: Auto-pause after 15m, 30m, 45m, or 60m.

### 2. Layered Visualizer Studio
- **7 layer effects** that can be combined: Spectrum Bars, Circular Spectrum,
  Neon Wave, Radial Rings, Particle Burst, Cyber Grid, and Neon Liquid Wave.
- **8 curated presets**: Cyberwave, Neon Pulse, Dark Spectrum, Aurora, Minimal
  Wave, Radial Bass, Neon Liquid, and Cyber Grid.
- **Live controls**: color palettes, sensitivity, glow, bar/particle counts,
  glitch, camera shake, and song title/artist overlay.
- **Background photo**: pick a photo via the Android Photo Picker; it is copied
  into app storage and rendered behind the layers in preview and export.
- **Projects**: save a design, restore it exactly (layers, background, karaoke
  style), update it in place, or clone it. Older projects open via a legacy
  fallback.
- The studio preview is a **preview animation — not audio-reactive yet**
  (real audio analysis is planned; see limitations).

### 3. Karaoke Lyrics (manual + template)
- Add and edit lyric lines by hand, nudge timing, and choose from 6 karaoke
  animation styles (including Arabic RTL layout).
- **Starter template**: insert clearly-labelled placeholder lines with
  estimated timing, then edit them to match the song.
- Every line records its provenance (template / edited / unknown). Timing
  spread proportionally is labelled estimated.
- **There is no automatic transcription and no AI lyric generation in this
  build.** Nothing is invented or auto-saved for a track.

### 4. Video Export (experimental)
- MediaCodec/MediaMuxer MP4 export with aspect-ratio presets (9:16, 1:1, 16:9,
  4:5), clip lengths, live progress, and cancel.
- The exported frame renders the saved layers, background photo, karaoke
  lyrics, and title overlay.
- Export is **experimental**: for real library tracks the audio path is known
  to be unreliable and is being rebuilt (see limitations). The success dialog
  shows the actual folder the file was saved to, and deleting an export
  deletes the file.

---

## Technical Stack & Architecture

- **Language**: Kotlin
- **UI Framework**: Jetpack Compose with Material 3
- **Audio Core**: AndroidX Media3 ExoPlayer + MediaSession
- **Video Export**: Android `MediaCodec`, `MediaMuxer`, `MediaExtractor`
- **Database**: Room (`VantaWaveDatabase`, schema v4 with migrations)
- **Image Loading**: Coil Compose
- **Architecture**: MVVM with Repository pattern and StateFlows
- **CI**: GitHub Actions runs `assembleDebug` + unit tests on every push/PR

## Known Limitations

- Preview animation is synthetic, not driven by the playing audio yet.
- No speech recognition / automatic lyrics; template + manual editing only.
- Video export audio for real (compressed) library tracks is unreliable;
  demo WAV tracks are the format-correct path. Export rebuild is planned.
- Playlists cannot yet be opened or played from the UI.
- Repeat/shuffle behaviour has known queue-sync issues.
- Permission denial has no in-app recovery flow yet.
- No recording feature (the previous fake recording entry points were removed).

## Building

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

Requires JDK 21 and the Android SDK (compile SDK 36). A local
`debug.keystore` is used for debug signing when present; otherwise the
default debug signing config applies (as in CI).
