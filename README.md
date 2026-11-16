# Bip Max Nav

A personal Android + Zepp OS navigation prototype for the Amazfit Bip Max. The watch presents a 432×514 heading-up map, highlighted route, live direction arrow, turn banner, ETA, remaining distance and vibration alerts.

## Current feasibility milestone

- Compiled Zepp OS watch UI with a replaceable map image and rotating position arrow
- Bluetooth map receive pipeline using Zepp `TransferFile`
- Zepp-side network download and watch-image conversion pipeline
- Motorcycle vibration thresholds at 500/200/50 m
- Cycling vibration thresholds at 200/75/20 m
- Android foreground synchronization service that continues with the phone locked
- Six-character watch/phone pairing session
- Local relay with input validation and automatic 30-minute session expiry
- Simulated Tamil Nadu route for testing without Google credentials

This is not the consumer Google Maps app. Zepp OS cannot embed the Android Maps SDK, so the final version will display Google-rendered map imagery received from the companion, with the active route and position overlaid for the watch form factor. The current milestone uses a clearly labelled demo map until Google credentials are configured.

## Run the relay

1. Run `node relay/server.js`.
2. Find the development computer's LAN IP address.
3. Use `http://LAN-IP:8787` as the relay URL in Android and Zepp settings.
4. Use the same six-character pairing code in both places.

The Android emulator default `http://10.0.2.2:8787` reaches the development computer. A physical Realme phone needs its LAN address. Windows Firewall may request permission for Node.js to receive private-network connections.

## Android companion

Open `android-companion/` in Android Studio. The project targets Android API 36 and uses a foreground location service. Start the simulated route before enabling live Google services. Place private keys in `android-companion/secrets.properties`; never commit that file.

```properties
PLACES_API_KEY=replace_later
NAVIGATION_API_KEY=replace_later
```

## Watch package

The isolated watch project lives in `watch-app/`. Run `npm run assets`, `npm test`, then `npm run build -- --target "Amazfit Bip 6"` for compiler validation. The source retains a dedicated 432-pixel Bip Max target; the extra Bip 6 target exists only because the installed Zeus device registry predates the Bip Max. Physical installation on the Bip Max is the next checkpoint.

## Security and publishing

Do not place an unrestricted Google key in the watch package or relay responses. Android keys must be restricted to the application ID and signing certificate. The future map proxy will retain Google's required attribution in every rendered map.

## Recommended next milestones

1. Destination search on the phone using Places Autocomplete instead of raw coordinates.
2. A backend proxy for key protection, quotas and abuse prevention.
3. Route deviation detection and rerouting after sustained off-route distance.
4. Vibration patterns and an always-on/background navigation strategy validated on physical Bip Max hardware.
5. Localized instructions, arrival state, pause/resume and battery tests.

## Architecture

`android-companion/` owns the foreground navigation session and publishes compact state. `relay/` validates the paired session and serves the newest state/map. `app-side/` runs inside Zepp on the phone, polls the relay, converts downloaded maps and transfers them over Bluetooth. `page/` renders the map and navigation overlay on the watch. Pure navigation rules live in `shared/` and are covered by Node tests.
