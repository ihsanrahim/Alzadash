# AlzaDash

A custom Android Auto dashboard for the Perodua Alza AV 2022 (factory player with Android Auto), plus a phone companion app.

## What's on the car screen

- **Dashboard**: clock and date, speed (car sensor when shared, otherwise GPS), trip distance, trip time, average speed, and what's playing.
- **Buttons** (right side): 🎤 voice commands, 📻 Instant Radio, ➤ Go (Google Maps, Waze, drive home, Gemini tip, reset trip), ▶ video.
- **Video** (YouTube, Netflix, Google): **only while the car is stopped.** When the car moves, or there is no GPS reading, the picture is covered and only sound continues. It comes back about 3 seconds after you stop.
- **Welcome sound** when the dashboard opens.
- **Home pages** (4.15): up to 8 pages of widgets, changed by swiping sideways, by ◀ ▶ buttons, or both.
  Widget styles: Auto (light by day, dark from 7 pm), Light, Dark, Glass, Cluster, Bold blocks, Outline.
  One text size for the whole home screen, and a background of your photo, the blurred album art, or plain.
  All set in the phone's widget editor (Dashboard → Edit widgets → Screen).
- **More widgets** (4.16): hourly forecast, alerts (MET Malaysia warnings and nearby earthquakes), Qibla compass,
  fuel prices with the weekly change (data.gov.my), exchange rates (Bank Negara), Hijri date, a Navigation button,
  YouTube, speed gauge and a mini radio. Add them from Edit widgets → + Add widget.
- **Car menu and floating button** (4.17): a see-through button in the corner you choose opens a menu of big
  buttons (Home, YouTube, Lyrics, Prayer, Custom page, Browse, TV, Radio, Parking, and optional Notes, News, Go,
  Phone screen, Voice, Settings). Order, on/off and colours are set in the phone app → Car menu.
- **Prayer, Radio and TV pages** (4.18), from the car menu. Prayer: next prayer with countdown and progress,
  Imsak to Isyak (with Dhuha), Hijri date and Qibla. Radio: a tuning dial of your stations, big controls, and ☆
  favourites shown first. TV: free channels from the public iptv-org lists by country (or your own M3U link,
  phone app → TV playlist), with logos and ☆ favourites; the picture shows only when parked, sound carries on.
- **Parking, Custom page, Shortcuts, Notes & tasks** (4.19). Parking: the spot is saved when Android Auto
  disconnects (with a "car parked" notification), plus place, level, bay, price, a reminder and walking
  directions back. Custom page: one full car page of weather, calendar, sports tables, rain radar, or nearby EV
  chargers (OpenStreetMap) that hand the route to Maps or Waze. Shortcuts: a widget of your sites with one-tap
  Netflix, Disney+, Prime Video and RTM Klik. Notes & tasks: written on the phone, ticked on the car.
- **Welcome** (4.20): Off, a chime or your own sound file, at your volume; then the travel dua (Az-Zukhruf
  43:13–14) shown on the car screen, heard only if you choose a recitation file; then an optional spoken greeting
  with the next prayer. Music pauses and resumes after. Phone app → Welcome.

The phone app opens on a greeting card, a live preview of the car screen (tap it to edit widgets), and tiles for
every car feature.

Voice commands: "play radio", "play <station name>", "stop radio", "navigate to <place>" (add "with Waze" for Waze), "go home", "open Waze", "open Maps", "video", "dashboard", "reset trip".

## On the phone

Play Store, Netflix, YouTube, Gemini, Google Maps and Waze buttons; an all-apps launcher; an APK installer; radio station manager; settings for the welcome sound, auto start on the car's Bluetooth, resuming radio, the car's Bluetooth name and your home address.

## Install

1. On your phone, open the **Releases** page of this repository, tap **AlzaDash.apk** under "latest", and open the download. Allow installing from your browser if asked.
2. Open **AlzaDash** on the phone and tap **Allow permissions** (location, microphone, Bluetooth). Tap **Show song on dash** and switch AlzaDash on.
3. Add your radio stations under **Radio stations** (paste a stream link; radio-browser.info lists them).
4. Turn on Android Auto's unknown sources: phone **Settings → Connected devices → Android Auto** (or search "Android Auto"), scroll down, tap **Version** about 10 times until it says developer mode is on. Open the **⋮ menu → Developer settings** and tick **Unknown sources**.
5. Connect to the Alza. AlzaDash appears in the Android Auto app list on the car screen. If not, in Android Auto settings open **Customise launcher** and tick it.

Each push to `main` builds a new APK automatically (Actions tab).

## Signing (so updates install over each other)

The signing key is never stored in the repo. Add four repository secrets under **Settings → Secrets and variables → Actions**:

- `SIGNING_KEYSTORE_BASE64`: the keystore file, base64-encoded
- `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS`, `SIGNING_KEY_PASSWORD`

Without them the build uses a throwaway debug key: the APK still installs, but you'll need to uninstall the old one before installing a newer build.

## Notes

- Netflix usually refuses to play in a web view, so Netflix on the car screen may not work. YouTube works.
- Gemini on the car: say "Hey Google" or hold the steering voice button. The phone's Gemini button opens the Gemini app.

## Build yourself

`./gradlew assembleRelease` with JDK 17 and the Android SDK. Output: `app/build/outputs/apk/release/app-release.apk`.

## Credits and license

- The car-screen browser's web engine (how each page is set up: Chrome identity, DRM video,
  pop-ups as tabs, crash recovery) is ported from **[AA Browser](https://github.com/kododake/AABrowser)**
  by kododake, licensed GPL-3.0. See `app/src/main/java/com/alzadash/car/aab/AABrowserWeb.kt`.
- Song-name cleaning, the length check and the SyncLRC second lyrics source come from
  **[Auto Lyrics](https://github.com/GitUpGitUp/auto-lyrics)** (from efrayim-dev/auto-lyrics), MIT License.
  See `app/src/main/java/com/alzadash/core/AutoLyrics.kt`.

Because it includes GPL-3.0 code, Autodash as a whole is released under the
**GNU General Public License v3.0 or later** (see `LICENSE`).
