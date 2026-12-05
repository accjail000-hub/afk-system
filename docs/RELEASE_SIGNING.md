# Release signing setup

The public repository must never contain the release keystore or its passwords.

## Create one permanent upload/release key

Run locally on a trusted computer with JDK 17 or newer:

```bash
keytool -genkeypair -v -keystore afk-system-release.jks -keyalg RSA -keysize 4096 -validity 10000 -alias afk-system
```

Keep the keystore and both passwords in a secure offline backup. Do not regenerate this key for each version. Losing it can prevent direct updates for APK distribution. For Google Play, enroll in Play App Signing and keep the upload key backed up.

## Add GitHub Actions secrets

In repository **Settings → Secrets and variables → Actions → New repository secret**, create:

- `AFK_KEYSTORE_BASE64`: Base64 encoding of the complete JKS file.
- `AFK_KEYSTORE_PASSWORD`: keystore password.
- `AFK_KEY_ALIAS`: `afk-system` (or the alias you chose).
- `AFK_KEY_PASSWORD`: key password.

Linux/macOS base64:
```bash
base64 -w 0 afk-system-release.jks
```

macOS alternative:
```bash
base64 < afk-system-release.jks | tr -d '\\n'
```

PowerShell:
```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("afk-system-release.jks"))
```

Paste the resulting Base64 string directly into the GitHub secret value. Never commit it, send it in chat, or put it in a workflow file.

After all four secrets exist, the workflow produces a signed APK and an Android App Bundle (AAB). Until then, it only produces the debug APK.
