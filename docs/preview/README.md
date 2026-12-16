# GoatLauncher look reference (clear glass)

Screenshots from the Android TV emulator (1920×1080). The build is GoatLauncher `main` at 909c4a8, after 0.14.1, which is not released yet. It shows the new clear glass: the app menu, Settings and the panels have no blur. Instead each has a see-through veil that follows the brightness behind it, a thin edge and a soft shadow. Settings keeps its light white glass.

Favourites row: GoatTV, RealJF, YouTube, Google Play Store, Eclipse (the same apps as the README shots). The demo "Continue watching" entry is on GoatTV. Wallpapers are free videos: *Northern lights* (NASA SVS, public domain) and *Morning fog on a lake* (Alabama Extension, CC0).

Settings for every shot unless listed: `layout=android`, `continue_style=spotlight` (Spotlight + next), `focus_effect=border`, `focus_animation=shine`, `focus_color=#FFFFFF`, `card_corners=rounded`, `icon_background=graphite`, `text_size=normal`, `clock_style=small`, `clock_24h=true`, `show_weather=true`, `show_night_button=true`, `show_network_button=true`, `wallpaper_dim=0`, `wallpaper_blur=false`. Glass has no setting: it is the same for everyone.

| File | What | Wallpaper |
|---|---|---|
| home.jpg | home, focus on the first favourite | `{"type":"video","value":"aurora"}` (Northern lights) |
| app-menu.jpg | app menu (hold OK on a favourite) | Northern lights |
| settings.jpg | Settings, Appearance selected | Northern lights |
| settings-wallpaper.jpg | Settings → Wallpaper | Northern lights |
| home-bright.jpg | home | `{"type":"video","value":"fog"}` (Morning fog on a lake) |
| app-menu-bright.jpg | app menu | Morning fog on a lake |
| settings-wallpaper-bright.jpg | Settings → Wallpaper | Morning fog on a lake |
| up-next.jpg | home with the Up next box (GoatTV entry with 4 more items), released 0.15.0 | Northern lights, covered by the entry's picture |
| up-next-bright.jpg | the same with a bright snow picture behind the box | Morning fog on a lake, covered by the entry's picture |

In Spotlight the focused entry's picture fills the whole screen, so the wallpaper does not show behind the Up next box. The bright shot uses a bright demo picture (snow) instead, to show the box on a bright background. The demo pictures come from picsum.photos.

On the Apps tab and in Settings, the wallpaper gets a 60% black veil. The app menu's veil is 80% `#0A0D16`. The Settings pane is 14% white, with up to 20% black underneath on bright wallpapers.
