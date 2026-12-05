# afk-system

**AFK Guardian Remote** — Android agent for authorized remote monitoring of a device owned or administered by the user.

## Current implementation

- Android/Kotlin application foundation.
- Explicit Android Accessibility Service opt-in for future remote gestures.
- User-consented MediaProjection foreground service.
- Capture frames are currently acquired and immediately released locally.
- No screenshot storage, image analysis, or network/video transmission is active yet.
- GitHub Actions workflow builds a debug APK on pushes to `main`.

## Initial test device

- Samsung Galaxy A04s
- Game: MU Online
- Planned remote video profile: 480p, 5–10 FPS, no audio.
- Planned viewing mode: on demand.

## Android permissions and privacy

Screen capture requires Android's system consent dialog each time a capture session is started. Android displays a persistent foreground-service notification while capture is active. The user can stop capture from the app or Android's system controls.

Accessibility must be enabled manually by the device owner. This repository does not contain an active remote command channel yet.

Never commit tokens, passwords, private keys, or device pairing secrets.

## Build

Open **Actions → Android APK** to inspect the workflow. The debug APK is uploaded as the `afk-system-debug-apk` artifact when the workflow succeeds.

## Roadmap

1. Complete and verify local MediaProjection capture.
2. Add authenticated WebRTC video streaming on demand.
3. Add secure device pairing.
4. Add remote touch gestures through the explicitly enabled Accessibility Service.
5. Build the administrator web dashboard.
