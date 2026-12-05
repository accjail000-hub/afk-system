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


## Live video experiment (0.4.0 development)

- The first live-view transport is a low-resolution MJPEG-style stream: JPEG frames are sent continuously as binary WebSocket messages over WSS.
- Initial Android target: 720 px maximum width, 5 frames/second, JPEG quality 72. These are test defaults and may be reduced if the Galaxy A04s heats up or drains battery.
- Frames are held in memory only while being forwarded to connected viewers; the live relay does not write the stream to PostgreSQL or create a recording.
- The device must first pair using a one-time code, then explicitly accept Android's MediaProjection prompt before any screen content is transmitted.
- The browser requests a short-lived, single-use viewer ticket using its administrator session; the ticket expires after 60 seconds.
- WebRTC/H.264 is not the initial transport because it would require additional ICE/TURN infrastructure for reliable connections through mobile carrier NAT. The WebSocket stream avoids a separate media relay service for this first test.
- This is a live sequence of compressed images, not an H.264 video file. The next evaluation is readability, latency, data use, heat and battery consumption on the target phone.
