# GoatLauncher look reference

Screenshots of GoatLauncher 0.16.0 in the Android TV emulator (1920×1080, so 1 dp is 2 px here). The app menu, Settings and the panels are clear glass: no blur, a see-through veil that follows the brightness behind it, a thin edge and a soft shadow.

New in 0.16.0: every menu, panel and pop-up has the same corners (12 dp outside, 8 dp for rows, cards and buttons, 4 dp for small pictures), and with GoatTV the panel on the right shows its last channels.

Favourites row: GoatTV, RealJF, YouTube, Google Play Store, Eclipse (the same apps as the README shots). What is in Continue watching is sample content. Wallpapers are free videos: *Northern lights* (NASA SVS, public domain) and *Golden clouds* (BLM Oregon & Washington, public domain).

Settings for every shot unless listed: `layout=android`, `continue_style=spotlight` (Spotlight + next), `focus_effect=border`, `focus_animation=shine`, `focus_color=#FFFFFF`, `card_corners=rounded`, `icon_background=graphite`, `text_size=normal`, `clock_style=small`, `clock_24h=true`, `show_weather=true`, `show_night_button=true`, `show_network_button=true`, `wallpaper_dim=0`, `wallpaper_blur=false`. Glass has no setting: it is the same for everyone.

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

On the Apps tab and in Settings, the wallpaper gets a 60% black veil. The app menu's veil is 80% `#0A0D16`. The Settings pane is 14% white (up to 18% on dark wallpapers), with up to 20% black underneath on bright ones.
