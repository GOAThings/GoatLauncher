# GoatLauncher look reference

Screenshots of GoatLauncher 0.17.2 in the Android TV emulator (1920×1080, so 1 dp is 2 px here). Settings and the panels are clear glass: no blur, a see-through veil that follows the brightness behind it, a thin edge and a soft shadow.

New in 0.17.2: `dock_apps` (4, 5 or 6, default 5) is the number of favourites in the dock or row; its width stays the same, so the apps get larger or smaller. `continue_style=column` (apps on the side) is gone and reads as `row`.

New in 0.17.1: the Settings list is regrouped, and with this week's movies as the wallpaper every layout shows the movie (its logo above the favourites). The dock of the Apple TV theme has the same favourites as the other layouts (310 px wide with five).

New in 0.17.0:

- Round corners are the default and shape the whole home screen, not only the apps: apps and Continue watching cards 16 dp, the panel on the right 24 dp (its pictures 8 dp), the channel logo 12 dp, and the tab bar, the tabs and the buttons are capsules. Settings keeps its own corners (12, 8 and 4 dp).
- `card_corners` is now `round` (default), `soft` (the smaller corners of before) or `square`. A saved `rounded`, the default until 0.16.0, reads as `round`.
- The app menu and every other pop-up are one black shape that grows out of what was pressed, with a white pill on the chosen row. Nothing gets darker behind them.

Favourites row: GoatTV, RealJF, YouTube, Google Play Store, Eclipse (the same apps as the README shots). What is in Continue watching is sample content. Wallpapers are free videos: *Northern lights* (NASA SVS, public domain) and *Golden clouds* (BLM Oregon & Washington, public domain).

Settings for every shot unless listed: `layout=android`, `continue_style=spotlight` (Spotlight + next), `focus_effect=border`, `focus_animation=shine`, `focus_color=#FFFFFF`, `card_corners=round`, `icon_background=graphite`, `text_size=normal`, `clock_style=small`, `clock_24h=true`, `show_greeting=false`, `show_app_name=false`, `show_weather=true`, `show_night_button=true`, `show_network_button=true`, `wallpaper_dim=0`, `wallpaper_blur=false`. Glass has no setting: it is the same for everyone.

| File | What | Wallpaper |
|---|---|---|
| home.jpg | home, focus on GoatTV, with its last channels | `{"type":"video","value":"aurora"}` (Northern lights) |
| up-next.jpg | home, focus on YouTube, with what's next | the title's own picture |
| app-menu.jpg | app menu (hold OK on a favourite) | Northern lights |
| settings.jpg | Settings, Appearance selected | Northern lights |
| settings-wallpaper.jpg | Settings → Wallpaper | Northern lights |
| home-bright.jpg | home, focus on GoatTV, with its last channels | `{"type":"video","value":"clouds"}` (Golden clouds) |
| up-next-bright.jpg | home, focus on RealJF, with what's next | the title's own picture |
| app-menu-bright.jpg | app menu | Golden clouds |
| settings-bright.jpg | Settings, Appearance selected | Golden clouds |
| settings-wallpaper-bright.jpg | Settings → Wallpaper | Golden clouds |

On the Apps tab and in Settings, the wallpaper gets a 60% black veil. The Settings pane is 14% white (up to 18% on dark wallpapers), with up to 20% black underneath on bright ones.
