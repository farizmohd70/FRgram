# FRgram patches (Morphe)

Instagram **459.0.0.47.68** only. First version: not compiled or run on a device yet.

| Patch | What it does |
|---|---|
| Move Reels author row to top | Makes the Reels author row (picture, username, Follow) absolutely positioned at the top of its parent |

Known gaps: the row is pinned left and stretched edge to edge, not centered; the offset (`TOP_DP` in
`ReelsLayout.java`) needs tuning on a device. Every step is wrapped in try/catch, so a wrong guess
leaves Reels unchanged instead of crashing.

Build: see https://github.com/MorpheApp/morphe-documentation (needs a GitHub token with `read:packages`).
