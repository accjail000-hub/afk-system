# afk-system

**AFK System / AFK Guardian Remote** — Android app for user-authorized remote monitoring of a device owned or administered by the user.

## Version 0.2.0 foundation

- Android/Kotlin agent targeting Android 16 (API 36), with minSdk 26.
- User-triggered MediaProjection foreground service.
- Screen capture is currently local-only: frames are immediately released.
- No screen frames are stored, analyzed, or sent to a server in this version.
- Optional Accessibility Service requires a separate user decision in Android Settings; this build does not receive remote commands.
- GitHub Actions builds a debug APK on every push.
- A signed release APK and AAB are built only after the private signing secrets are configured.

## Initial test device

- Samsung Galaxy A04s
- Game: MU Online
- Planned remote video: 480p, 5–10 FPS, no audio, on demand.

## Privacy and permissions

The app explains the optional Accessibility permission before opening Android Settings. Screen capture always requires the Android system consent dialog and shows a foreground notification while active. Read `docs/privacy-policy.html` for the privacy policy draft describing the current build.

## Release signing

Follow [docs/RELEASE_SIGNING.md](docs/RELEASE_SIGNING.md). Never commit the JKS keystore or passwords. The workflow expects these repository Actions secrets:

- `AFK_KEYSTORE_BASE64`
- `AFK_KEYSTORE_PASSWORD`
- `AFK_KEY_ALIAS`
- `AFK_KEY_PASSWORD`

Until those secrets are added by the repository owner, only the debug APK is produced.

## Google Play

See [docs/GOOGLE_PLAY_DATA_SAFETY.md](docs/GOOGLE_PLAY_DATA_SAFETY.md). The privacy policy HTML must be published at a stable public HTTPS URL (for example by enabling GitHub Pages for the `/docs` folder) before entering that URL in Play Console. The Data safety form and Accessibility API declaration must be completed accurately for the final release.

## Build

Open **Actions → Android APK and Play bundle**. The debug APK is uploaded as `afk-system-debug-apk`. If signing secrets exist, the workflow also uploads `afk-system-signed-release` containing a signed APK and AAB.

## Roadmap

1. Verify local screen capture on the Samsung Galaxy A04s.
2. Add authenticated WebRTC video streaming on demand.
3. Add secure device pairing.
4. Implement remote gestures through the explicitly enabled Accessibility Service.
5. Build the administrator dashboard.


## Release signing

Repository Actions secrets have been configured by the owner. The Android workflow will attempt to produce signed APK and AAB artifacts when all signing values are valid.
