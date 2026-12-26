# GoatLauncher

![GoatLauncher](docs/screenshots/logo.png)

A home screen for Android TV and Google TV.

## Screenshots

| | |
|---|---|
| ![Apple TV theme: this week's movies](docs/screenshots/apple-tv-theme.jpg) | ![Apple TV theme: a movie with Play and Trailer](docs/screenshots/apple-tv-movie.jpg) |
| ![This week's movies, Android TV style](docs/screenshots/home-android-tv-movies.jpg) | ![A movie with Play and Trailer, Android TV style](docs/screenshots/home-android-tv-movie.jpg) |
| ![Continue watching: Spotlight](docs/screenshots/home-android-tv.jpg) | ![Continue watching: Spotlight with what's next](docs/screenshots/home-android-tv-spotlight-next.jpg) |
| ![GoatTV's last channels](docs/screenshots/home-android-tv-last-channels.jpg) | ![Continue watching: all apps in one list](docs/screenshots/home-android-tv-all-apps.jpg) |
| ![Continue watching: row of cards](docs/screenshots/home-android-tv-cards.jpg) | ![Six apps in the dock](docs/screenshots/home-tvos-six-apps.jpg) |
| ![Continue watching: carousel](docs/screenshots/home-android-tv-carousel.jpg) | ![Continue watching off](docs/screenshots/home-android-tv-off.jpg) |
| ![Home, tvOS style](docs/screenshots/home-tvos-day.jpg) | ![Home, tvOS style at night](docs/screenshots/home-tvos-night.jpg) |
| ![Apps tab](docs/screenshots/apps-tab.jpg) | ![Apple TV theme: the other apps](docs/screenshots/apple-tv-apps.jpg) |
| ![Settings](docs/screenshots/settings.jpg) | ![Settings, wallpaper](docs/screenshots/settings-wallpaper.jpg) |
| ![Appearance, Android TV style](docs/screenshots/appearance-android-tv.jpg) | ![Appearance, tvOS style](docs/screenshots/appearance-tvos.jpg) |
| ![Settings, sleep timer](docs/screenshots/sleep-timer.jpg) | ![Parental control code](docs/screenshots/code.jpg) |
| ![Aurora focus effect](docs/screenshots/effect-aurora.jpg) | ![Floating ring focus effect](docs/screenshots/effect-floating-ring.jpg) |
| ![App menu](docs/screenshots/app-menu.jpg) | ![App menu on a bright wallpaper](docs/screenshots/app-menu-bright.jpg) |

These pictures show sample content. Films: Big Buck Bunny, Sintel, Tears of Steel and Cosmos Laundromat (© Blender
Foundation, CC BY 3.0/4.0, [blender.org](https://studio.blender.org/films/)) and Sita Sings the Blues (Nina Paley, CC0,
[sitasingstheblues.com](https://www.sitasingstheblues.com/)). The TV channels are made up. Videos: "Earth at night" (NASA
Johnson Space Center, public domain) and "Aerial imagery of fjords and rivers in Arctic Norway" (anotherview, CC BY 3.0).
Wallpapers, both included in the launcher: "Golden clouds" (BLM Oregon & Washington, public domain) and "Northern lights"
(NASA SVS, public domain).

## Install

Latest version: https://github.com/GOAThings/GoatLauncher/releases/latest/download/goatlauncher.apk

On the TV, open the [Downloader](https://www.aftvnews.com/downloader/) app and enter the code **2462776**.

To make it the home screen, with adb:

```bash
adb shell cmd package set-home-activity cc.slokker.goatlauncher/.MainActivity
```

Once installed, the launcher finds new versions by itself (Settings → Updates).

## Features

- Favorite apps, the time and weather, and **Continue watching** from the apps on the TV (row of cards,
  spotlight, spotlight with what's next, carousel or all apps in one list), including YouTube
  with a linked Google account.
- Two layouts: Android TV style or tvOS style, with 4, 5 or 6 apps in the dock.
- **Apple TV theme**: the home screen of an Apple TV, with a glass dock and only the clock on top.
- **This week's movies** as the wallpaper of any layout (with your own free TMDB key): press up for the details, the
  trailer and a Play button that opens the movie in the app you choose.
- Hide, rename, reorder and change the icon of any app.
- Wallpapers: built-in, your own images, a photo of the day from Wikimedia Commons or NASA, or this week's movies,
  darker at night.
- Focus effects and animations.
- Ambient mode and screensaver.
- Sleep timer, in Settings or on a button of the remote.
- Remote buttons that open the app you choose.
- Open an app when the TV turns on.
- Parental control.
- GOAT account sync.
- 21 languages.

## Build

Needs Android Studio (for the Android SDK and JDK).

```bash
./gradlew assembleDebug
```

Release builds are signed with a key that is not part of this repository.

## License

GoatLauncher is free software under the [GNU General Public License v3.0](LICENSE).

The license covers the code only. The names "GOAT" and "GoatLauncher" and their logos are not licensed: forks
must use their own name and artwork.

Third-party: [Inter](third_party/inter-OFL.txt) (SIL Open Font License 1.1).
