# Tubeora

An ad-free, open-source Android YouTube client built with Kotlin, Jetpack Compose, Media3 (ExoPlayer), Room, WorkManager, and NewPipeExtractor — optimized specifically for **Realme Narzo 20 (`RMX2193`, MediaTek Helio G85, 4 GB RAM, 720×1600 HD+)**.

## Features
- **100% Ad-Free Playback**: Zero pre-roll, mid-roll, banner, or tracking requests, plus built-in **SponsorBlock** auto-skip for embedded sponsor reads, intros, and self-promotion segments.
- **Download & Watch Offline**:
  - Save videos (`1080p`, `720p`, `480p`, `360p` MP4) or **Audio-Only (`M4A`)** directly to your device.
  - Lossless on-device MP4/WebM remuxing via Android `MediaExtractor` + `MediaMuxer` (zero re-encoding).
  - HTTP `Range` pause/resume support with foreground service notification for background reliability.
  - Works seamlessly with Airplane Mode / zero network: local cached thumbnails, playback speed, seek/chapters, and watch-position resume.
  - Export offline files to `Movies/Tubeora` or `Music/Tubeora` via `MediaStore`.
- **Realme Narzo 20 Hardware Optimizations (`DeviceOptimizer`)**:
  - Inspects `MediaCodecList` hardware decoders (`OMX.MTK.VIDEO.DECODER.AVC`, `VP9`, `HEVC`) and automatically filters out software-only AV1 (`av01`) streams that stutter and drain battery on Helio G85.
  - Caps default streaming resolution at `720p` (matching the 720×1600 HD+ panel and hardware `1920×1088@30` macroblock limit).
  - Uses `SurfaceView` instead of `TextureView` to avoid GPU texture copy overhead on Mali-G52.
  - Tuned Media3 `DefaultLoadControl` (`24 MB` buffer cap) and Coil image cache (`14%` heap, hardware bitmaps, `64 MB` disk cache) for 4 GB RAM stability.
- **Local Privacy**: Subscriptions, watch history, search history, and downloaded media are stored strictly on-device in Room SQLite with no Google sign-in required.
- **Background Play & Picture-in-Picture**: `PlaybackService` (`MediaSessionService`) keeps audio running cleanly in the background with lockscreen controls, plus Android PiP support.

## Building & Testing
```bash
# Run deterministic unit tests
./gradlew testDebugUnitTest

# Build debug / release APKs
./gradlew assembleDebug
./gradlew assembleRelease

# Run instrumented tests on a connected Android device
./gradlew connectedDebugAndroidTest
```

## License
Licensed under the **GNU General Public License v3.0 or later** (`GPL-3.0-or-later`). See [LICENSE](LICENSE).
