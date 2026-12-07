# Bip Max Nav

A personal Android + Zepp OS navigation app for the Amazfit Bip Max. The watch shows a Google-rendered road map, highlighted route, live heading arrow, next maneuver, turn distance, ETA, remaining distance, speed, and vibration alerts.

## What is implemented

- Google Places Autocomplete destination search on Android
- Live Google map, route line, moving location arrow, recenter control, and next direction on Android
- Precise fused GPS updates from a foreground location service while the phone is locked
- Separate Google Routes modes for motorcycles (`TWO_WHEELER`) and bicycles (`BICYCLE`)
- Automatic route and watch map refresh every 30 seconds while live navigation is active
- Google Static Maps rendering centered on the rider with the active route highlighted
- Six-character phone/watch pairing session with 30-minute inactivity expiry
- Motorcycle vibration thresholds at 500/200/50 m
- Cycling vibration thresholds at 200/75/20 m
- Zepp phone-side image conversion and Bluetooth transfer to the Bip Max
- Watch waits for a live phone session and returns home after navigation is stopped on Android
- Google attribution and the required beta-route safety warning

The consumer Google Maps Android app cannot run inside Zepp OS. This project displays an official Google Static Maps image and Google Routes guidance through a companion phone app and a small HTTPS relay.

## Architecture

1. The Android companion uses Google Places to choose a destination and sends precise live GPS data to the relay.
2. The relay keeps the Google web-service keys private, computes the Google route, and exposes compact watch state plus a proxied Google Static Map.
3. The Zepp app-side service polls the relay, converts each map for the watch, and transfers it over Bluetooth.
4. The Bip Max renders the route map and rotates its local arrow from the phone's GPS bearing.

## 1. Google Cloud setup

Create a billing-enabled Google Cloud project, then enable:

- Places API (New)
- Maps SDK for Android
- Routes API
- Maps Static API

Create restricted API keys:

1. **Android key**: application restriction = Android apps; API restrictions = Places API (New) and Maps SDK for Android. Add package `com.amazfitnav.companion` and the SHA-1 of the certificate used to sign the app. You can extend the existing Places key to allow Maps SDK for Android, or create a second Android-restricted key for the map.
2. **Relay Routes key**: application restriction appropriate for your hosting environment; API restriction = Routes API only.
3. **Relay Static Maps key**: application restriction appropriate for your hosting environment; API restriction = Maps Static API only.

Never add either relay key to Android, Zepp settings, or Git.

## 2. Deploy the relay

`relay/` contains a production Dockerfile and listens on the `PORT` environment variable. Deploy it to an HTTPS service such as Cloud Run. Configure these server-side environment variables or secrets:

```text
GOOGLE_ROUTES_API_KEY=...
GOOGLE_MAPS_STATIC_API_KEY=...
RELAY_ACCESS_TOKEN=...
```

Generate `RELAY_ACCESS_TOKEN` as a random value of at least 32 characters. It prevents strangers from using your public relay and consuming your Maps quota. Keep it private, and set Google Cloud budget alerts and API quotas as an additional safeguard.

For a quick local check in PowerShell:

```powershell
$env:GOOGLE_ROUTES_API_KEY = "your-routes-key"
$env:GOOGLE_MAPS_STATIC_API_KEY = "your-static-maps-key"
$env:RELAY_ACCESS_TOKEN = "your-long-random-relay-token"
node relay/server.js
```

Open `http://localhost:8787/health`. A ready relay reports all three configuration flags as `true`. For real rides, use the public HTTPS Cloud Run URL rather than a laptop LAN address.

## 3. Configure and install Android

The Google map key must be present when the Android APK is built. Open the ignored local file `android-companion/secrets.properties` and replace its placeholders with your Android-restricted key. If one key allows both Places API (New) and Maps SDK for Android, use it for both lines:

```properties
PLACES_API_KEY=your-android-places-key
MAPS_API_KEY=your-android-maps-key
```

The existing Google Places key field in the phone app can still be used at runtime. The map key must be supplied in `secrets.properties` before building; a build with `DEFAULT_API_KEY` will show directions but no Google map tiles. For the current debug signing certificate, the package is `com.amazfitnav.companion` and SHA-1 is `5C:50:24:D0:8F:B1:35:C8:70:32:A2:DD:F5:A8:88:71:32:0A:C8:F8`. If you use a different signing certificate, add its SHA-1 to the key restriction instead.

Open `android-companion/` in Android Studio, let Gradle sync, connect the Realme P3 Ultra by USB, and run the `app` configuration. Grant **precise location** and notification permission. The service is user-started while the activity is visible, so it can continue navigation after the screen is locked without requesting all-the-time background location.

The phone map follows your GPS position while navigation runs. Dragging the map pauses follow mode; tap **Recenter** to resume. The phone reads the route and directions from the same relay session used by the watch, so no relay redeployment is needed for this update.

On the Realme phone, also set **Settings → Apps → Bip Max Nav → Battery usage → Allow background activity / Unrestricted**. Realme's battery manager can otherwise stop the foreground navigation service.

## 4. Configure the watch

Build/install the Bip Max Zepp package as during hardware testing. In Zepp app settings for Bip Max Nav:

- Relay URL: the public HTTPS relay URL, with no trailing slash
- Pairing code: the same six-character code shown by the Android app
- Relay access token: the same long `RELAY_ACCESS_TOKEN` configured on the relay and entered in Android
- Travel mode: this setting only controls simulation fallback; the live route mode comes from Android

Keep the Zepp app allowed to run in the background and exempt it from Realme battery optimization so map transfers continue with the phone locked.

## 5. Start a ride

1. Open Bip Max Nav on Android.
2. Search and select the destination.
3. Select Motorcycle or Cycling.
4. Enter the relay URL and access token, then confirm the pairing code.
5. Tap **Start navigation** while the app is visible.
6. Open Bip Max Nav on the watch and wait for `ONLINE` and the first map transfer.
7. Lock the phone and verify that the Android navigation notification remains visible.

The watch no longer starts a simulated route when any relay setting is blank. Enter the same relay URL, pairing code, and access token in Zepp settings before opening the watch app. Tapping **Stop** on Android ends the relay session and returns the watch to its home screen on the next sync (normally within three seconds).

Motorcycle and bicycle routes are beta and may omit restrictions or suitable paths. Obey road signs and local law; do not interact with the watch while the vehicle is moving.

## Development checks

```powershell
npm test
npm --prefix relay test
npm run build
```

The Android project requires Android Studio with SDK 36; use Android Studio's bundled JDK. The source targets Java 17 bytecode. Private credentials, Android build outputs, and Zepp build outputs are ignored by Git.
