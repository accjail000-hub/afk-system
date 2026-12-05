# Google Play release and Data safety preparation

This is an internal checklist, not a completed Play Console declaration.

## Version 0.3.0 — initial capture-only test build

- The app requests screen-capture consent through Android MediaProjection.
- The capture service acquires frames and immediately releases them.
- This build does not store screenshots, transmit video, or send device telemetry to a server.
- The AccessibilityService has been removed from this build because remote gestures are not implemented yet.
- Internet and network-state permissions are not declared in this build.
- The app does not contain analytics, advertising SDKs, or account registration.

## Future remote-control release

Before adding AccessibilityService back:
- Implement authenticated device pairing and the remote-control feature first.
- Use Accessibility only for narrow, user-directed touch gestures on the paired device.
- Never use it to bypass Android security/privacy controls or initiate autonomous actions.
- Add a prominent, separate in-app disclosure immediately before requesting consent, with affirmative opt-in.
- Document the API use in the Play listing and complete the Accessibility declaration with an accurate demo video.
- Update the privacy policy and Data safety declarations to describe actual screen data flows, recipients, retention, and deletion.
- Verify the use case against current Play policy before submission.

## Before any Play release

- Publish the privacy policy at a stable, publicly accessible HTTPS URL.
- Complete the Play Console Data safety form based on the exact release build and every SDK/library included.
- Test on the Samsung Galaxy A04s and supported Android versions, including revoking capture permission and stopping the foreground service.
- Enroll in Play App Signing and upload the signed AAB using the Play Console internal testing track.
- Complete store listing, app access instructions, content rating, target audience, and policy declarations.

Do not claim Play Protect certification or Play approval until Google has actually reviewed the app. A valid signature does not guarantee that Play Protect will never warn about an APK.
