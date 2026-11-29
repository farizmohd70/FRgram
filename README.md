# FRgram patches (Morphe)

Instagram **456.0.0.53.78** only. One patch, "FRgram", with four features you switch on and off in a
Material You settings screen (a separate **FRgram** icon in your launcher):

| Patch | What it does |
|---|---|
| Reels seek bar | Rounded bar, equal side gaps, time at the bar's right end |
| Reels lower layout | Icons, caption, seek bar and time move down; 8dp under the seek bar when the tab bar is hidden |
| Reels action row | Like / comment / share / save move from the right column into a row |
| Story layout | Header + progress bar into the top black area; seek bar + time into the bottom black area |

## How it works
Instagram's Reels/Story layouts are packed in `assets/layouts.bin.spo` (not in `res/layout`), so a
patch starts `FrgramLayout` from `InstagramAppShell.onCreate()`. It watches each activity and
adjusts the live views, found by resource id name (`scrubber`, `ufi_stack`, `reel_viewer_header_container`, ...).
Every step is wrapped in try/catch, so a wrong guess does nothing instead of crashing the app.

## Status
Not compiled and not run on a device yet. Layout ids and class names were checked against the APK;
the geometry (offsets, constraints) still needs on-device tuning. The Story message box is not moved yet.

Build: see https://github.com/MorpheApp/morphe-documentation (needs a GitHub token with `read:packages`).
