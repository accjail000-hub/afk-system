# Google Play release and Data safety preparation

This file is an internal checklist, not a completed Play Console declaration.

## Current build behavior (version 0.2.0)

- The app requests screen-capture consent through Android MediaProjection.
- The capture service acquires frames and immediately releases them.
- This build does not store screenshots, transmit video, or send device telemetry to a server.
- The Accessibility Service does not retrieve window content and does not currently accept remote commands.
- The app does not currently contain analytics, advertising SDKs, or account registration.

## Before production distribution

- Publish the privacy policy at a stable, publicly accessible HTTPS URL.
- Complete the Play Console Data safety form based on the exact release build and every SDK/library included.
- Complete the Accessibility API declaration and provide a reviewer demonstration if required.
- Explain screen capture, remote-control capability, data recipients, retention, and deletion in the app and privacy policy.
- Provide a clear in-app disclosure and obtain affirmative consent before enabling Accessibility.
- Test on Android 10–16 and Samsung One UI, including revoking capture permission and stopping the foreground service.
- Enroll in Play App Signing and upload the signed AAB using the Play Console testing track.
- Complete store listing, app access instructions, content rating, target audience, and policy declarations.

Do not claim that the app is Play Protect certified or approved until Google has actually reviewed it. A valid signature does not guarantee that Play Protect will never warn about an APK.
