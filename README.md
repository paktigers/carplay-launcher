<p align="center">
  <img src="docs/assets/banner.png" alt="Light Launcher" width="100%">
</p>

<h1 align="center">Light Launcher</h1>

<p align="center">
  A featherweight, CarPlay-inspired home screen for Android head units.<br>
  Map dashboard · Music and directions · Swipe pages · Built-in updates · Free and open source
</p>

<p align="center">
  <a href="../../releases/latest"><b>Download the latest APK</b></a> ·
  <a href="../../actions">Build status</a> ·
  <a href="docs/index.html">Landing page source</a>
</p>

---

## What it looks like

<p align="center"><img src="docs/assets/dashboard.png" alt="Dashboard mockup" width="100%"></p>

Swipe from right to left to move through the pages:

1. **Clock and calendar** (the home page, with the Hijri date).
2. **Dashboard:** the map in its own box on the wallpaper. On the right: a **navigation box** (next turn, distance in metres, street and ETA, plus the Assistant button), the **music box** and an updates widget.
3. **Widgets:** Android widgets (weather, agenda, ...) in frosted boxes. Tap **Add widget**.
4. **Apps:** 8 big icons per page (2 rows of 4, centred); the rest follow on the next pages.

<p align="center"><img src="docs/assets/navigation.png" alt="Live navigation on the dashboard" width="100%"></p>
<p align="center"><img src="docs/assets/gmaps-nav.png" alt="Google Maps app navigating, route preview and turns on the dashboard" width="100%"></p>
<p align="center"><img src="docs/assets/map-panel.png" alt="Map panel" width="100%"></p>
<p align="center">
  <img src="docs/assets/clock.png" alt="Clock and calendar" width="49%">
  <img src="docs/assets/widgets.png" alt="Widgets" width="49%">
</p>
<p align="center">
  <img src="docs/assets/apps.png" alt="App page 1" width="49%">
  <img src="docs/assets/apps-2.png" alt="App page 2" width="49%">
</p>

> The images are UI mockups that show the intended design. Real screenshots from a head unit may differ slightly.

## Features

- **Left rail** (or right, top, bottom) with clock, pinned apps, an apps button and settings. Long-press an app to pin it; long-press a dock icon and **drag** it to reorder, or drop it on *Drop here to remove*.
- **Live map:** a native map in its own box (OpenStreetMap tiles, no web page, no WebView) with your live GPS position, zoom buttons, light/dark style and your route.
- **Live navigation on the dashboard:** type a destination in the map panel and tap **Start**. The launcher finds the place, builds the route, draws it on the map, follows your GPS and shows the next turn, distance in metres, remaining distance and ETA in the navigation box. It speaks the turns, reroutes if you leave the route, and has an **End** button. No other app needs to open.
- **Navigation box (Google Maps app):** if you navigate with the Google Maps app instead, the next turn, distance in metres, street and ETA appear in the top-right box, next to the Assistant button.
- **Now playing:** shows what Spotify or any other music app is playing, with previous, play/pause and next buttons.
- **Map panel:** tap the layers button on the map to type a destination. **Start** begins live turn-by-turn on the dashboard; **Maps app** hands the trip to Google Maps. You can also switch the map between dark and light.
- **Speed bubble:** current speed in km/h from the head unit's GPS.
- **Swipe pages:** clock and calendar, dashboard, widgets, then your apps (8 large centred icons per page).
- **Widgets:** host any Android widget installed on the head unit on its own page.
- **Wallpaper:** 6 built-in wallpapers, or choose your own picture.
- **Dock your way:** long-press an app on the apps pages to pin it (up to 5). Long-press a dock icon and drag to reorder; drag it to the top *Drop here to remove* box to take it off.
- **Launcher settings:** dock position, app icon size (large by default), dock icon size, text size, 4 themes, 12/24-hour clock.
- **In-app updates:** the Updates card checks GitHub Releases, downloads the APK and installs it over the old one.
- **Permanent signing key:** every release uses the same key, so you never have to uninstall to update.

<p align="center"><img src="docs/assets/features.png" alt="Features" width="100%"></p>

## Launcher settings

Tap the gear in the dock.

<p align="center"><img src="docs/assets/settings.png" alt="Settings" width="100%"></p>

The dock can sit anywhere. Example with the dock at the bottom:

<p align="center"><img src="docs/assets/dock-bottom.png" alt="Dock at the bottom" width="100%"></p>

## Specifications

<p align="center"><img src="docs/assets/specs.png" alt="Specifications" width="100%"></p>

| | |
|---|---|
| Platform | Android 5.0+ (API 21+) |
| Screen | Landscape, tuned for 1280 x 720 |
| Language | Java, no third-party libraries |
| Map | Native map view with OpenStreetMap tiles (internet needed for new tiles; no WebView) |
| Music and directions | Optional *Notification access* (reads the Google Maps navigation notification and active media sessions; nothing leaves the device) |
| Location | Used for the speed bubble and for centring the map |
| Permissions | Internet, location, install packages, notification access (optional) |
| Updates | GitHub Releases (in-app check, download and install) |

## Install

1. Open the [latest release](../../releases/latest) and download **LightLauncher.apk**.
2. Copy it to a USB stick, plug it into the head unit and open it from the file manager. Allow *Unknown sources* if asked.
3. Press **Home**, choose **Light Launcher** and tap **Always**.
4. Allow **Location** when asked. For music and directions, open *Launcher settings > Notification access* and enable Light Launcher.

### Updating

Tap the **Updates** widget. If a newer release exists, tap **Install**.
The first time, Android may ask you to allow *Install unknown apps* for Light Launcher.
Long-press the widget to turn the automatic check (every 6 hours) on or off.

<p align="center"><img src="docs/assets/update.png" alt="Update dialog mockup" width="100%"></p>

## Install guide in Roman Urdu

1. **Releases** page se `LightLauncher.apk` download karein aur USB mein copy karein.
2. Head unit mein USB lagayein, file manager se APK install karein (Unknown sources on karein).
3. **Home** dabayein, "Light Launcher" select karein aur **Always** dabayein.
4. Location ki ijazat dein. Music aur directions ke liye Launcher settings mein **Notification access** on karein.
5. Dock ki jagah, icon aur text ka size gear (settings) se badlein. Update ke liye hare **Updates** widget par tap karein.

## What it can and cannot do

- This is a **native Android launcher** that copies the look and the page layout of a car display. It is not Apple CarPlay. Real CarPlay needs an iPhone and a CarPlay adapter.
- **The dashboard map is not Google's map and does not load a website.** It is the launcher's own map, drawn from OpenStreetMap tiles. It always shows your live GPS position. Tiles you have seen are cached, so they also show offline.
- **Google Maps app:** Android does not let one app show another app's map, and Google does not share its route with other apps. So the Google Maps map and its route line cannot be shown on the dashboard. What the launcher can do:
  - while the Google Maps app navigates, its **next turn, distance and ETA** appear in the navigation box (needs notification access);
  - if you start the trip with the **Maps app** button in the map panel, the launcher also draws an **approximate route preview** to the same place on its own map (it may differ from the route Google picks);
  - if you set directions inside the Google Maps app yourself, the map just follows your position and the navigation box shows Google's turns.
- **Built-in navigation** (the **Start** button) uses OpenStreetMap services: Nominatim for searching places and the public OSRM server for routes. They are free, need internet and are meant for light personal use. There is **no live traffic and no satellite view**, and place search and road data are usually less detailed than Google's.
- Guidance runs while the launcher is the active app. On some Android versions GPS updates slow down when another app is on screen.
- Apps open full screen like any Android app. The dock is only visible on the launcher screens.

## For the maintainer: automatic builds and releases

Everything is automated with GitHub Actions (`.github/workflows/build.yml`).
Every push to `main` builds a signed APK and publishes it as a new GitHub Release (`v1.0.<run number>`).

One-time setup:

1. **Repository secrets** (Settings > Secrets and variables > Actions > New repository secret):
   - `KEYSTORE_BASE64`: the Base64 text of your signing keystore
   - `KEYSTORE_PASSWORD`: the keystore password

   Without them the workflow still builds, but with a temporary key, and updates will not install over it.
2. **Website:** Settings > Pages > Source: *Deploy from a branch* > Branch `main`, folder `/docs`.
3. Make sure the repository is **public** (the in-app updater reads the public Releases API).

> Keep your keystore safe. If you lose it you can no longer publish updates that install over existing installs.

Generate your own key (optional):

```bash
openssl req -x509 -newkey rsa:2048 -nodes -keyout key.pem -out cert.pem -days 36500 -subj "/CN=Light Launcher"
openssl pkcs12 -export -inkey key.pem -in cert.pem -name lightlauncher -out release.p12
base64 -w0 release.p12   # paste into the KEYSTORE_BASE64 secret
```

The key alias must be `lightlauncher`.

## Build locally

Requires JDK 17, the Android SDK (platform 34) and Gradle 8.7:

```bash
gradle assembleDebug
```

## FAQ

**Does it replace the factory launcher?** It becomes the default home screen when you pick *Always*. You can switch back any time in Android settings.

**Radio and car controls?** Light Launcher only launches apps. Factory radio and CAN apps appear in the app pages like any other app.

**Voice guidance is silent.** The head unit needs a text-to-speech engine. Check *Launcher settings > Navigation > Voice guidance*.

**The map is grey.** The map downloads OpenStreetMap tiles, so it needs internet the first time you visit an area. Turn it off in *Launcher settings > Dashboard* to get a simple Maps shortcut card instead.

**Why is the repository public?** The updater asks the public GitHub Releases API for new versions.

## Disclaimer

Light Launcher is an independent project. It is not affiliated with, endorsed by or sponsored by Apple Inc., Google LLC, Spotify or Nakamichi. CarPlay is a trademark of Apple Inc. Google Maps is a trademark of Google LLC. The design is inspired by the general look of car dashboards and does not use any Apple assets.

Released under the [MIT License](LICENSE).
