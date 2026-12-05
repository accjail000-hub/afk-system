# AFK System — remote monitoring v1

- Pairing codes are single-use and expire after 10 minutes.
- Device credentials are random bearer tokens; only SHA-256 hashes are stored.
- Uploads accept JPEG only, maximum 4 MiB.
- PostgreSQL retains only the latest image per device; each upload replaces the previous image.
- Dashboard and device-list endpoints require the administrator bearer token.
- Revocation disables a device token and deletes its latest image.
- Render supplies HTTPS. The dashboard does not persist the administrator token in browser storage.

## Not yet implemented
- Android does not yet upload captured frames; this is the next agent-side step.
- MediaProjection user consent remains mandatory.
- No remote click/control endpoint is included.
- Free Render services may sleep and are not suitable for guaranteed continuous availability.

## After deployment
1. Copy AFK_ADMIN_TOKEN privately from Render environment settings.
2. Open the HTTPS dashboard and enter the token.
3. Generate a one-time pairing code.
4. Enter it in the Android app after the next agent update.
5. Never expose administrator/device tokens in screenshots, chats, logs, or public commits.
