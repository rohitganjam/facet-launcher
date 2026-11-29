# Facet Launcher 0.2.8

## New Features
- Layouts: six starting points for a facet's home screen (Classic, Focus, Centered, Grid, Glance and Blank slate), offered during setup, when adding a facet and in facet settings. A layout hides parts rather than removing what's in them, and you're asked before adding to a hidden part.
- Notification settings are now per facet: badges, badge style, notifications in the app menu and the media player.
- Facet automation can switch facets by location, when you're near or away from a saved spot. It uses your approximate location, is free, and shares the two-rule limit with schedules.

## Fixes
- The Now playing widget shows the playing track even where the media row is off, and offers to allow notification access when it is missing.
- Positioning a wallpaper photo no longer forces about 10% of extra zoom, so you can zoom all the way out.
- An empty dock no longer leaves a gap on the home screen.

## Improvements
- Hub widgets resize from their corners (all four in portrait, bottom-right in landscape), changing width and height in one drag.
- Hub widgets and the clock have new resize handles: arcs on a rounded outline, with an inner line on the corner being pulled.
- Setup drops the intro page, adds a layout step and shows your progress as a bar.
- The Dock and Favorites rows have a "+ Add" button, in facet settings and during setup.
- The onboarding, new facet and change layout screens now say you can always change things later.
- Widget pickers open straight away and load their widgets afterwards.
- Importing a backup and loading the Hub are smoother.
- The Weather widget shows hour times in full, and dates on day rows when there's room.

## Internal
- Database 53 -> 56 (automation location fields, per-facet show switches and notification settings), backup fields additive.
- Widget providers are read off the main thread in the pickers, backup import and Hub state.
- Location trigger strings translated; permission disclosures updated.
