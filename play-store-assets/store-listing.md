# Play Console — store listing text

## Category

**Personalization** — the correct category for launcher/home-screen apps (where Nova
Launcher, Lawnchair, Niagara, etc. are all listed).

## Short description (max 80 characters)

> Your phone, on switch: a minimal home screen that changes with your day.

(72 chars)

## Full description (max 4000 characters — this draft is 3,621, for 0.2.13)

```
Your phone isn't used the same way all day, so why should your home screen be?

Facet Launcher is a fast, minimal home screen built around facets: separate setups for work, home and focus that you switch in one tap, or let your phone switch for you.

FACETS: YOUR PHONE, ON SWITCH
Make facets like Work, Personal and Focus: three free, up to ten with Pro. Swipe left on the home screen to preview them live, then tap to switch.
- Each facet has its own favorites, dock, clock style, calendar, app list layout and landscape setting
- Every facet is also an app shortcut ("Switch to Work"), so automation apps like Tasker can switch it too

IT SWITCHES FOR YOU
Arrive at the office and your Work facet is waiting.
- Free: two rules, by schedule or location
- Pro: unlimited rules, plus Wi-Fi, Bluetooth, headphones and battery
Pick a facet yourself and your choice always wins.

A HOME SCREEN THAT GETS OUT OF THE WAY
- Just a clock, the date and the apps you actually use
- Up to 20 Favorites, Recents or Most Used apps, as one column, two columns or a grid, with icons, text or both
- A dock of up to five apps for each facet, with folders on the dock and in favorites
- Choose what swiping left, right, up and down does
- Double-tap to lock (optional)
- Notification badges and a media player row
- Built for landscape, foldables and tablets

CLOCKS WITH CHARACTER
- Dozens of clock styles, including analog and flip cards, each with its own font, color and date format
- Move and resize your clock right on the home screen
- Weather beside your alarm and battery, with a 24-hour forecast and the days ahead one tap away
- Upcoming calendar events under the clock
- Add steps, screen time, unlocks and water

WIDGETS MADE FOR FACET
- Notes, with checklists you tick off on the home screen
- Countdown to the dates that matter
- Weather, Agenda and Now Playing
- Steps, Screen time, Unlocks and Water, or all four in Pulse
- Any Android widget too, resized in place

Put them on the home screen, or in the Widget Hub, one swipe away. Pro adds widget stacks of up to five pages.

AN APP DRAWER THAT KEEPS UP
- A letter list, a grid, pages, or smart groups that sort your apps for you
- Fast search across apps, contacts and system settings, with call, message or email from the results
- Separate tabs for Work Profile and Private Space apps
- App Vault and hidden apps keep things out of sight

WALLPAPERS
- Daily photos from Bing and Windows Spotlight
- Set a wallpaper through Facet, and text and icons turn light or dark to suit it
- Pro can set a new wallpaper every day

MAKE IT YOURS
- Light, dark or system theme, with an accent from your wallpaper or your pick
- Your choice of font, weight and icon shape, plus a monochrome icon style
- Icon packs made for Nova, ADW, Apex and more
- Back up your setup to a file and restore it on another device

FACET PRO
Facet Launcher is free. An optional Pro upgrade adds more facets, every automation trigger, widget stacks and the daily wallpaper.

PRIVATE BY DESIGN
No ads, no analytics, no Facet account. Your apps, notes and settings stay on your device. The internet is used for:
- Weather, only when you turn it on or add its widget: your location or chosen city is sent to get the forecast
- Daily photos, only when you open that screen or turn on the daily wallpaper

ACCESSIBILITY SERVICE
Used only if you turn on double-tap to lock, and only to lock the screen. It doesn't read what is on your screen.

Other permissions are asked for only when you turn on the feature that needs them.

Android 11 or later. English, German, Spanish, French, Dutch and Portuguese.
```

Verify before publishing: the Data safety form and privacy policy match the "Private by design" section (weather, daily
photos). Unsplash is left out of the description until Unsplash approves the app; keep the accessibility paragraph while double-tap to lock ships; declare in-app
purchases in Play Console. The description has no contact line: set the support email in the listing's contact details.

## Screenshots (8 phone screenshots, 1080x1920)

`screenshots/01`–`08`, in upload order: facets, widgets, layouts, home, automation, clock styles, drawer, search. Built
from emulator captures in `raw/` (status bar cropped off) by `python3 build_screenshots.py` — edit the `SLIDES` list for
copy changes, replace a `raw/*.png` to refresh a screen. Captured for 0.2.13 with sample facets, events, contacts and
rules on the `Medium_Phone_API_36.1` emulator.
