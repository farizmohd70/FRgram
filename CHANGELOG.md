# Changelog

All notable changes to FRgram patches are documented in this file.

## [0.1.141] - 2027-01-02

### Fixed
- **Fix Feed seekbar button**: Fixed the seekbar toggle not showing on videos inside carousel posts by allowing `mediaRoot()` to step past horizontal carousel pagers to locate the outer mute/tag buttons, disabling clipping on the video frame, and bringing the toggle above carousel overlays/subtitles with a small Z lift.

## [0.1.140] - 2027-01-02

### Changed
- **Cover photo on profiles**: Only **Follow** / **Follow back** buttons use the solid white pill style. **Following**, **Requested**, **Message**, and other action buttons now use the semi-transparent pill style.

## [0.1.139] - 2027-01-02

### Fixed
- **Cover photo on profiles (header)**: Fixed the back button circle being clipped on the left by unclipping ancestor containers up to `topBar` and insetting the rim stroke cleanly.
- **Cover photo on profiles (header)**: Anchored the 3rd button's dropdown menu strictly to the **left** of the vertical button column (top-aligned with the tapped button) so it never covers any button below it.
- **Cover photo on profiles (header)**: Added `@` prefix before the moved user ID/username under the display name.
- **Cover photo on profiles (header)**: Upgraded all circular header buttons (back, 3-dot menu, and vertical action column) to render live Android 12+ GPU blur (`ProfileBackdrop`) with exact `ProfileTabsPill` / **FRgram Menu theme** tints and `LinearGradient` rim shaders, plus live icon contrast updates.
- **Cover photo on profiles (header)**: Set matching left and right screen-edge side gaps to exactly `6dp`.

## [0.1.138] - 2027-01-02

### Changed
- **Cover photo on profiles (header)**: Shifted the user ID/username slightly to the right (`+4dp`) under the display name while leaving the display name untouched.

## [0.1.137] - 2027-01-02

### Fixed
- **Cover photo on profiles (header)**: Anchored the 3rd button's dropdown menu (e.g. *Save profile picture*, *View profile picture*, *Copy username*) directly to its floating column position instead of the hidden top-bar slot.
- **Cover photo on profiles (header)**: Added matching `10dp` side breathing room on both the left back chevron and right 3-dot menu button (with the vertical column staying center-aligned).
- **Cover photo on profiles (header)**: Fixed top clipping on the lifted PFP and story ring by disabling clipping on all ancestor containers up to `appBar`.

## [0.1.136] - 2027-01-02

### Changed
- **Cover photo on profiles (header)**: Added matching `36dp` frosted rounded circular backgrounds (following your FRgram Menu theme) to all buttons in the floating vertical right-side column with centered `20dp` icons and even `8dp` spacing.
- **Cover photo on profiles (header)**: Lifted the PFP + story ring `12dp` upward so it no longer touches the bio text below it, and vertically center-aligned the display name, user ID/verified tick, and counts stack with the lifted PFP + story ring.

## [0.1.135] - 2027-01-02

### Fixed
- **Cover photo on profiles (header)**: Fixed large gaps between vertical right-side action buttons caused by Instagram's padded `ImageView` touch targets. Mirrored icons now use clean `22dp` `FIT_CENTER` bounds with zero padding and true even `12dp` spacing anchored `12dp` below the 3-dot menu circle.
- **Cover photo on profiles (header)**: Made the back chevron arrowhead slightly thicker (`6.2` stroke) and sized it (`9×16dp` inside exact `36dp` frosted circle) to match the 3-dot menu button.

## [0.1.134] - 2027-01-02

### Changed
- **Cover photo on profiles (header)**: Replaced the back arrow with a chevron-only arrowhead (`M20 4 L4 24 L20 44`, no tail) inside a frosted rounded pill background following your FRgram Menu theme.
- **Cover photo on profiles (header)**: Styled the 3-dot overflow menu button to match posts/reels menu buttons inside a frosted rounded pill background, keeping it in place.
- **Cover photo on profiles (header)**: Moved the other right-side action buttons into a floating vertical column directly beneath the 3-dot menu, center-aligned with even `12dp` spacing. Preserves original icons, sizes, and click actions, skips hidden buttons with no gaps, floats over the cover photo without pushing content down, and fades/hides together with the header on scroll.

## [0.1.133] - 2027-01-02

### Fixed
- **Cover photo on profiles**: Fixed the moved header ID/username not appearing under the display name when Instagram's header row isn't a vertical `LinearLayout`. It now attaches cleanly on the profile root overlay directly beneath the lifted display name and scrolls/fades smoothly with it.
- **Cover photo on profiles**: Also moves the verified tick badge from the top bar right beside the username under the display name, fading both back into the top bar on scroll.

## [0.1.132] - 2027-01-02

### Removed
- **Reels clear themselves**: Removed the `Reels clear themselves` patch, extension, settings toggle, delay selector, icon, and preview.

## [0.1.131] - 2027-01-02

### Changed
- **Cover photo on profiles**: Restored pill-styled profile action buttons (reverted the default Instagram button style change from `0.1.130`). Kept the header ID/username moved under the display name.

## [0.1.130] - 2027-01-02

### Changed
- **Cover photo on profiles**: Moved the top header ID/username from beside the back arrow to right under the display name (small `13sp`, subtly dimmed for clear readability). It smoothly fades back into the top bar as you scroll down.
- **Cover photo on profiles**: Restored profile action buttons to Instagram's default style instead of custom pills.

## [0.1.129] - 2027-01-02

### Added
- **Cover photo on profiles** (ported from HushPlus): Dresses profile headers with the account's first grid photo (or blurred avatar until loaded), scales up the display name, puts counts on one line, styles action buttons as pills, and blurs the scrolled top bar. Toggle in FRgram Settings under **Profile**.
- **Floating profile tabs** (ported from HushPlus): Floats scrolled profile tabs as a pill under the top bar with a sliding selected-tab capsule and haptic feedback, styled dynamically by your **FRgram Menu theme** (Frosted Dark / Light / Auto, or Solid Instagram / AMOLED) with automatic icon contrast. Toggle in FRgram Settings under **Profile**.
- **Reels clear themselves** (ported from HushPlus): Fades out Reels buttons first after a configurable delay (`1s`, `2s`, `3s`, `5s`, `7s`, `10s`, or `15s`) and then the rest of the overlay 2.5s later while keeping the progress bar visible. Tap to bring controls back without pausing; double-tap still likes. Toggle and **Clear after** selector in FRgram Settings under **Reels**.
- Added dedicated icons and side-by-side OFF/ON previews for all three in FRgram Settings.

## [0.1.128] - 2027-01-02

### Removed
- **Custom loading spinner**: Removed the `Custom loading spinner` patch, extension, settings toggle, icon, and animated preview.

## [0.1.127] - 2027-01-02

### Added
- **Settings icons & previews**: Added dedicated icons and side-by-side OFF/ON previews for **Card Posts**, **Move comments up to the reel**, **Tab bar height**, and **Custom loading spinner** (live animated 5-ring concentric dot ripple following HushGram's accent colour; all other previews remain lightweight and static).

## [0.1.126] - 2027-01-02

### Added
- **Custom loading spinner**: New patch that replaces Instagram's indeterminate loading spinners (`ProgressBar` & `SpinnerImageView` / load-more / refresh spinners) with a smooth 5-ring concentric dot ripple animation modeled after your Lottie JSON and dynamically following HushGram's live accent colour. Toggle it in FRgram Settings under **Appearance**.

## [0.1.125] - 2027-01-02

### Fixed
- **Card Posts caption width & RTL overflow**: Explicitly sets `LayoutParams.width = list.getWidth() - left - right` (with `14dp` extra right margin and `>= 12dp` right padding) on `TEXT` rows so RecyclerView, Litho, and RTL captions wrap strictly inside the save button instead of overflowing past it or clipping off the card edge.

## [0.1.124] - 2027-01-02

### Fixed
- **Card Posts loading spinner outside cards**: Feed loading/pagination spinner rows (`ProgressBar`, `Spinner`, `load_more`, etc.) are now classified as `OTHER` so they sit outside on the black feed background instead of inside the bottom post card.
- **Card Posts caption wrapping**: Added matching right margin (`12dp`) to `TEXT` rows so captions/comments wrap cleanly onto the next line at or inside the save button instead of overflowing past it.

## [0.1.123] - 2027-01-02

### Changed
- **Move comments up to the reel (FRgram port & override)**: Now takes full ownership over moving comments flush under landscape reels and automatically suppresses HushGram's `underReel()` loop (you can also turn off *Move comments up to the reel* in HushGram settings). Locks alignment in a frame-level `OnPreDrawListener` before pixels render, removes the stale ratio guard that caused gap flashes on mute-button/reel taps, snaps back flush after slight accidental pull-downs, and still dismisses normally on full swipe-down.

## [0.1.122] - 2027-01-02

### Fixed
- **Comments under landscape reels on open & mute/reel tap**: `ReelAboveCommentsFix` now enforces flush alignment synchronously inside `onLaidOut()` (instead of waiting for a touch release or settle timer) with a re-entrancy guard and tightened `16ms` backup timer. Tapping the mute button or reel no longer briefly drops the sheet; real downward sheet drags still dismiss normally.

## [0.1.121] - 2027-01-02

### Added
- **Card Posts**: New patch that shows each feed post as a rounded card with a blurred background taken from its photo or video. It has its own switch in FRgram Settings, on by default.

### Changed
- **Watch again**: A tap anywhere on the Watch again screen replays the reel in the feed instead of opening Reels.
- **Flyout menus**: The post, Story and profile Following menus open and close with a smooth animation. The post menu opens from its button.

### Fixed
- **Feed scrolling**: Card Posts no longer fights HushGram's *Page dots on a pill* over carousel margins, and several background fixes now wait or slow down while the feed is scrolling.

## [0.1.119] - 2027-01-02

### Added
- **Fix comments under landscape reels**: Added a companion fix for HushGram's *Move comments up to the reel* so landscape reels stay flush and rock-still above the comments sheet without bouncing back down or clipping. Tightens the settle delay from `150ms` to `32ms`, prevents the 3-move cutoff and overshoot bounce loop, and detects real sheet swipe-downs (vs. scrolling comments) so dismissing behaves normally.

## [0.1.118] - 2027-01-02

### Fixed
- **Tab bar height showing thinner**: Stopped `TabBarHeightFix.applyNow()` from fighting HushGram's `TabBarGeometry` when `GlassTabBar` is hooked (which caused `emptyAbove` to absorb the extra height and crush the drawn glass pill). Added a direct hook on `TabBarGeometry.roomAboveTabs(II)I` so `Tall` and `Extra tall` visibly grow the glass pill itself instead of making it thinner.

## [0.1.117] - 2027-01-02

### Added
- **Tab bar height (ported & fixed)**: Re-enabled `Tab bar height` with a 5-preset dropdown picker (`Slim`, `Compact`, `Standard`, `Tall`, `Extra tall`) in FRgram Settings under **Navigation**. Overrides HushGram's `GLASS_TAB_BAR_HEIGHT` picker directly, hooks `GlassTabBar.barHeightPx` / `pillInsetPx` when present to remove the broken `72dp`/`80dp` caps, handles `WRAP_CONTENT` tab bars on Instagram 460, and enforces the target height in a post-resume pre-draw pass.

## [0.1.116] - 2027-01-01

### Changed
- **Comment heart 1s pause on PFP**: After arriving at (like) or reforming on (unlike) the corresponding comment author's PFP middle, the heart now stays solid on the PFP for **1 second** before bursting or cracking/splitting into 2 falling halves.

## [0.1.115] - 2027-01-01

### Changed
- **Comment like & unlike target author PFP**: `CommentLikeAnimation` now locks strictly to the tapped comment's own row container (`findCommentRowContainer()`) and finds that exact comment author's PFP center (`findBestPfpInRow()`). Liking glides the small heart in a gentle arc to the middle of that author's PFP and pops with the hollow liquid burst; unliking reforms from the reverse burst on that same PFP, splits into 2 halves, and falls down.

## [0.1.114] - 2027-01-01

### Fixed
- **Post & Reels double-tap animation strictly on media**: Added `isBlockedOverlayAt()` in `IosLikeAnimation.isTapOnMedia()` so double-tapping or combo-tapping on top of a visible Comments sheet, Share sheet, Story, DM, or dialog overlay no longer fires the post/Reels heart animation on the underlying media behind it.

## [0.1.113] - 2027-01-01

### Fixed
- **Comment sheet top-right corner target**: Updated `findCommentSheetTopRightRaw()` so the heart flies all the way to the **top-right corner** of the rounded comment sheet card (above the `"Comments"` title text and aligned to the right corner edge) instead of stopping at the `"Comments"` row inside the sheet. Both like burst and unlike reform/split use that corner target, and unlike split halves continue falling to the bottom of the screen.

## [0.1.112] - 2027-01-01

### Fixed
- **Comment sheet top target**: Fixed `findCommentSheetTopRawY()` previously picking the highest full-screen `bottom_sheet_container` at `y = 0` (making the heart fly to the top of the screen instead of the visible Comments sheet header). It now targets the `"Comments"` header band directly inside the rounded comment sheet card (with deepest sheet container and comment list top fallbacks).

## [0.1.111] - 2027-01-01

### Fixed
- **Comment like vs. unlike state detection**: Fixed `isButtonInLikedState()` falsely treating any non-null white/grey `ColorFilter` on dark-mode unliked comment hearts as "liked" (which caused both liking and unliking to play the unlike animation). It now checks chromatic `ColorFilter`s, selection/activation state, and Litho content descriptions with a `110ms` settle delay.

### Changed
- **Comment like & unlike travel**: Liking now flies straight vertically to the **top of the comment sheet** and pops with the hollow liquid burst. Unliking reforms from the reverse burst at the top of the comment sheet, splits into 2 halves, and **falls all the way to the bottom of the screen**.

## [0.1.110] - 2027-01-01

### Fixed
- **Comment like button detection**: Fixed comment hearts on Instagram 460 (including Reel comments) being missed by checking explicit `comment`+`like` IDs before `clips` exclusions, widening touch-target bounds to `76dp`, and supporting longer Litho/accessibility labels.

### Changed
- **Comment like & unlike animation**: Removed the bloom flower animation. Now uses the same heart-only hollow liquid burst as Stories scaled down to comment-heart size (`18dp`): liking flies straight vertically ~1 inch above the button, grows smoothly, and bursts; unliking reverses the hollow burst, cracks into 2 tiny halves, and drops them gently only near the button. Updated its preview canvas in FRgram settings.

## [0.1.109] - 2027-01-01

### Added
- **Comment like & unlike animation**: Added a dedicated Comments-only animation (`CommentLikeAnimation` / `CommentLikeAnimationPatch`). Liking a comment blooms 5 tiny hearts (comment-heart size) like a flower right above the button. Unliking pulls a tiny heart back above the button, splits it into 2 pieces, and drops them gently only near the button (never to the bottom of the screen). Includes a `Comment like animation` toggle and preview in FRgram settings.

## [0.1.108] - 2027-01-01

### Changed
- **Story like & unlike hollow burst**: Removed all external rings and particles. The pop now carves straight out of the heart itself (`saveLayer` + `DST_OUT` organic off-center hole + angular rim breakup), turning the heart into a liquid crescent that breaks into thinning fragments of its own gradient material — matching the reference burst video. Unliking reverses the hollow burst to reform the solid heart, then cracks and splits it into 2 falling pieces.

## [0.1.107] - 2027-01-01

### Added
- **Story unlike reform & split animation**: Unliking a Story now reverses the burst at the button's vertical center column — droplets and ripple rings pull back inward to reform the heart, which then cracks along a jagged center seam, splits into 2 pieces, rotates apart, and falls gently away.

## [0.1.106] - 2027-01-01

### Changed
- **Story like animation**: Removed the bubble shell and trailing mini-bubbles. The heart now rises straight vertically from the Story like button's exact X position, starts small (`0.28x`), grows slowly as it climbs, and pops itself at the vertical center with expanding ripple rings and sparkling droplets. Updated its preview canvas in FRgram settings to match.

## [0.1.105] - 2027-01-01

### Added
- **Story like animation**: Added a dedicated Story-only bubble-pop like animation (`StoryLikeAnimation` / `StoryLikeAnimationPatch`). Tapping the Story like button launches a gradient heart inside a glossy translucent bubble that curves smoothly up to the middle of the screen with trailing mini-bubbles, swells, and pops with expanding ripple rings and sparkling droplets. Strictly scoped to Stories only without touching Feed/Reels animations or any existing features. Includes a `Story like animation` toggle and preview in FRgram settings.

## [0.1.104] - 2027-01-01

### Changed
- **Redrawn settings icons & previews**: Redesigned the FRgram brand badge, navigation/chevron icons, and all 17 row icons with crisp dual-tone fills and balanced strokes, giving `Activity bubble size`, `iOS like animation`, and `Overlay blur fix` their own dedicated icons. Redrew all 16 side-by-side OFF/ON phone previews in `PatchPreviewView` with radial ON glows, richer gradients, specular glass rims, and refined hardware chrome.

### Fixed
- **Ask before refresh preview**: Fixed `PatchPreviewView` still matching the old `glass_refresh_pill` key instead of `ask_before_refresh`, restoring its live frosted refresh pill preview.

## [0.1.103] - 2027-01-01

### Fixed
- **Ask before refresh pill size & position**: Fixed `showRefreshPillDialog` using a frameless `Theme_Translucent_NoTitleBar` dialog, zeroing decor padding, passing explicit `(widthPx, heightPx)` to `setContentView`, and re-applying `WindowManager.LayoutParams` + `setLayout` after `dialog.show()` so the pill matches the full navbar width, restores its exact `45dp` height, and sits right above the navbar with a small gap.

## [0.1.102] - 2027-01-01

### Performance
- **Faster `FRgram settings` & ported hooks**: Added a `WeakHashMap`-cached string-pool table (`Map<Int, String>`) with O(1) `HashMap` address lookups inside `HushPortUtils`, eliminating repeated full re-parses and linear `address.indexOf()` scans on giant switch methods. Reused `code` lists inside `FrgramSettingsPatch` instead of allocating twice per method.

## [0.1.101] - 2027-01-01

### Fixed
- **Ask before refresh patch failure (`LX/01dG;->A00 overwrites p0`)**: Fixed `HushPortUtils.requireParameterIntact` to ignore `Opcode.CHECK_CAST` (which validates type in place without overwriting the register) and use backward CFG reachability instead of a linear `0 until stop` scan, matching HushGram's `ExtensionSupport.requireEntryValueAt`.

## [0.1.100] - 2027-01-01

### Fixed
- **Blank Instagram default like animation**: Added `draw(Canvas)V` blanking hooks on both Instagram's plain heart `Drawable` (used directly on Feed & Reels without `LikeActionView`) and custom/Keyframes heart `Drawable`s, gated by `IosLikeAnimation.shouldBlankDefaultHeart()`. Default Instagram heart renders completely blank/transparent while `iOS like animation` is on.

## [0.1.99] - 2027-01-01

### Added
- **Standalone Ask before refresh**: Ported HushGram's `Ask before a refresh` hooks (`RefreshableNestedScrollingParent`, `SwipeRefreshLayout`, and bottom tab re-tap) into FRgram (`FrgramRefreshConfirm`). Displays FRgram's floating frosted pill above the nav bar directly with **zero default `AlertDialog` flash**. Replaced the separate `Glass refresh pill` option with a single **`Ask before refresh`** switch in FRgram settings — unselect `Ask before a refresh` in HushGram.
- **Standalone Reels long-press floating buttons**: Ported HushGram's floating Reels long-press buttons and live controller pause/resume into FRgram (`FrgramLongPressButtons`) with all MyInsta-style fan-out entrance, radial drag-to-highlight, haptics, hover speed choices, stay-paused-until-lift, and release-to-select improvements — unselect HushGram's `Control taps and volume on Reels` if you only want these.

## [0.1.98] - 2027-01-01

### Reverted
- **Removed menu theme from media buttons**: Reverted FRgram menu theme styling from Feed Tag, Mute/Unmute, Seekbar toggle, Seekbar track, and Reels Play/Pause & Mute/Unmute buttons back to their original default appearance.

## [0.1.97] - 2027-01-01

### Fixed
- **FRgram menu theme on Feed Tag, Mute & Seekbar toggle**: Added a Foreground `ToggleOverlayDrawable` drawn cleanly on top of HushGram's `FeedSeekBar$Toggle.onDraw()` hardcoded dark circle (reacting live to `barShown()` with accent fill), added `ThemedPillDrawable` checks so Instagram resetting backgrounds never wipes the theme, and added a standalone pass for Feed photo/carousel Tag & Mute buttons.
- **Reels Play & Mute menu theme**: Extended the standalone pass inside `clips_viewer_view_pager` to apply the active FRgram menu theme circular pill + border + contrasting icon tint to Play/Pause and Mute/Unmute buttons in Reels.

## [0.1.96] - 2026-12-31

### Fixed
- **Activity bubbles default colors**: Removed all accent color tinting and custom background overrides from `ActivityBubbleSize.java` so activity bubble icons and repost badges keep their default Instagram appearance.
- **Reels unlike animation**: Added an offscreen `32x32` `view.draw()` rendered-pixel probe (`isViewRenderedHeartFilled()`) to detect filled/chromatic Reels hearts regardless of drawable or metadata representation (including Keyframes/Lottie/Litho), plus re-locates the live button after a `95ms` Litho settle window so unliking a Reel reliably plays the split-heart falling animation.

## [0.1.95] - 2026-12-31

### Fixed
- **Reels unlike animation**: Added `AccessibilityNodeInfo` checked/selected/description checks, taller Reels right-rail wrapper checks (`110x150dp`), Litho `getContentDescriptions()` matching in `isLikeButtonView()`, `PorterDuffColorFilter.mColor` fallback, and a definitive filled-vs-outline heart center-pixel probe so unliking a Reel reliably plays the split-heart falling animation.
- **HushGram double-tap skip priority**: Added `isInsideHushSkipZone()` querying `FeedDoubleTapSkip.wanted()` and `ReelSkip.on()`/`edge(F)` so double-taps in the left/right skip thirds pass straight through to HushGram without triggering the like heart or consuming the gesture.
- **True HushGram accent colors**: Replaced the broken `Settings.ACCENT_COLOR` boolean lookup with `AccentColor.picked()` -> `AccentHue.fill` / `CustomAccent.saved()` (plus `Settings.ACCENT_HUE` / `ACCENT_CUSTOM` fallbacks) so all bubbles, Seekbar, and hearts follow HushGram's exact selected accent.
- **Consistent activity bubbles & repost icon contrast**: Switched to per-drawable accent caching, handled `LayerDrawable` & `ComponentHost` pill-plus-glyph separation, preserved profile avatars, and kept repost/layered badges strictly background-accent with a crisp contrasting inner symbol.

## [0.1.94] - 2026-12-31

### UI, Theme & Double-Tap Improvements
- **Activity bubbles accent colors**: Activity bubble icons now follow HushGram's live accent color (reusing `IosLikeAnimation.resolveHushGramAccentColor()`) while leaving profile avatars untouched.
- **FRgram menu theme for Tag, Mute & Seekbar**: Styled the Tag button, Mute/Unmute button, and Seekbar toggle as native circular pills matching the active FRgram menu theme (dark/light, frosted/solid, AMOLED) and tinted the Seekbar progress/thumb with HushGram's live accent color.
- **Fix feed author name shrinking**: Excluded standalone `TextView`s and author/username/header/follow/caption/timestamp views from `ActivityBubbleSize` scaling and `FeedSeekbarFix` lifting.
- **Block conflicting actions during continuous double-tap**: Intercepts and cancels conflicting Instagram touch events (pause/play, mute/unmute, navigation) during active double-tap combos on Feed and Reels media, while flushing touches back seamlessly if the user starts scrolling and preserving normal single taps.

## [0.1.93] - 2026-12-31

### Fixed
- **Like & unlike button animation positioning**: Fixed button-triggered heart positioning in both Feed and Reels by scanning flattened Litho `MainFeedRecyclerView` sibling items (finding the exact media directly above the tapped Like button or overlapping Reel media) instead of falling back to screen center. Button-triggered hearts now also track their anchor post dynamically during feed scrolling. Double-tap behavior is completely unchanged.

## [0.1.92] - 2026-12-31

### Updated
- **iOS like animation size**: Matched the like heart base size to the split heart (`132.3dp` / `1.35x` scale) while preserving smooth progressive combo growth up to full screen.

## [0.1.91] - 2026-12-31

### Critical Bug Fixes
- **Watch again replay**: Fixed the inverted `WatchAgain.inFeed` bytecode hook (now returns `true`, not `false`) and patched `wanted()` plus all overloads of `replayHere()` and `inFeed()` so tapping **Watch again** replays the post directly inside the feed instead of opening Reels.
- **Watch again flash**: Reduced overlay scan interval to `80ms` and canceled the initial unstyled/off-center `onPreDraw` frame while styling/layout settles so the pill appears cleanly without flashing.
- **Reels unlike animation**: Upgraded `isLikeButtonInLikedState()` to inspect Litho `ComponentHost` descriptions/drawables, `ImageView` tint/color filters, `Drawable.getState()`, and small parent wrappers so unliking a Reel reliably triggers the split-heart falling animation instead of the normal like animation.
- **Removed bleeding animation**: Removed all bleeding droplets from the broken-heart unlike animation, keeping the clean split halves falling smoothly to the bottom of the screen.

## [0.1.90] - 2026-12-31

### Fixed & Improved
- **Watch again & feedback blur**:
  - Forces HushGram's `WatchAgain.replayHere()` to `true` and `inFeed(I)` to `false` in bytecode (`OverlayBlurFixPatch.kt`) and sets the styled pill clickable/focusable so tapping **Watch again** replays directly in the feed without opening Reels.
- **iOS like & unlike animations**:
  - Root-cause fix for duplicate heart animations: deduplicated `ACTION_UP` event timestamps, added `140ms` Like-button cooldown, canceled pending runnables before scheduling new ones, and replaced prior button/broken hearts so every single interaction spawns strictly ONE heart.
  - Strictly scoped animations to **posts and Reels only** via `isInsideBlockedSurface()` (explicitly blocking Comments, Stories, DMs, dialogs, and bottom sheets).
  - Fixed **continuous-tap heart growth** (`DOUBLE_TAP_MIN_MS = 20ms`, `DOUBLE_TAP_MAX_MS = 380ms`, `COMBO_WINDOW_MS = 950ms`, `MAX_TAP_MOVE_DP = 36dp`, wider media zone, steeper progressive curve up to full screen, and no premature combo reset inside the combo window).
  - Fixed **unlike animation across Feed & Reels** (`depth <= 36` Litho scan, `72dp` max button size, `+6dp` hit slop, rich `contentDescription` matching, recursive liked-state check + post-tap flip confirmation).
  - Enhanced **broken-heart sequence**: bigger `1.35x` split heart, jagged center crack & shudder, **12 integrated bleeding/dissolving crimson droplets** with teardrop elongation and specular sheen, and **full-screen unclipped fall all the way down to the bottom of the screen** with independent trajectories, gravity acceleration, rotation, and smooth fade-out at the bottom.

## [0.1.89] - 2026-12-31

### Fixed
- **Activity bubble size**: Fixed Feed **like, comment, share, repost, and save** action bar icons being scaled down by adding a `mediaBottom` vertical boundary guard (so only bubbles inside the post media frame are scaled) and explicitly excluding all UFI button resource IDs (`row_feed_view_group_buttons`, `button_like`, `button_comment`, `button_share`, `button_repost`, `button_save`, `ufi`, counts) and exact button labels.

## [0.1.88] - 2026-12-31

### Fixed & Updated
- **Watch again & feedback blur**: Updated the **Watch again** SVG icon stroke weight to `2` (`stroke-linejoin="round"`) and shifted the 24×24 canvas up by `1` unit so the play triangle inside the circle centers dead-on with the `"Watch again"` text midline.
- **iOS like animation**: Fixed unlike detection on Instagram 460 Like buttons (checks `isSelected()`, `isActivated()`, and `"unlike"` / `"liked"` / `"remove like"` recursively on the button and children, then verifies the post-tap state flip after `55ms`) so unliking reliably plays the broken-heart split animation.

## [0.1.87] - 2026-12-31

### Fixed
- **Watch again & feedback blur**: Fixed **Not interested** and **Don't suggest posts from this account** detection in Instagram 460 Reels by using the real `ComponentHost` methods verified in `classes3.dex` (`getTextContentText()`, `getContentDescriptions()`, `getTextContent()`, and `getDrawables()` returning `List` directly instead of calling non-existent `getTextList()`). Mounted Litho text and icon drawables are now brightened cleanly with a frosted scrim and `22dp` background blur, and restored on Undo/recycle.

## [0.1.86] - 2026-12-31

### Updated
- **Watch again & feedback blur**: Reduced **Watch again** background blur from `10dp` to `5dp`.

## [0.1.85] - 2026-12-31

### Added & Updated
- **iOS like animation**: Tapping an already-liked Feed or Reels Like button now plays a broken-heart animation at the center of the post/Reel (jagged center crack, slight shudder, split apart, opposite tilt, gravity fall, and smooth fade-out) using your active heart color or gradient. Comment likes remain unaffected.
- **Watch again & feedback blur**: Replaced the **Watch again** pill icon with the custom 24×24 stopwatch/play SVG rendered cleanly at `19dp`.

## [0.1.84] - 2026-12-31

### Added
- **iOS like animation**: Tapping an unliked Feed or Reels Like button now triggers the iOS center heart animation over the post/Reel media frame (matching the default Instagram behavior) in addition to the spring bounce. Unliking and comment like buttons skip the big center heart.

## [0.1.83] - 2026-12-31

### Fixed
- **iOS like animation**: Permanently removed Instagram's and HushGram's default center heart animation directly in `Lcom/instagram/ui/mediaactions/LikeActionView;` bytecode (`F6I`, `F6J`, `F69`, `onAnimationStart`, `setUpCustomLikesAnimation` short-circuit with `return-void`, and `onMeasure` sets measured dimension to `0×0`). Double-tap-to-like and the bottom Like button are completely unaffected.

## [0.1.82] - 2026-12-31

### Fixed
- **Watch again & feedback blur**:
  - Fixed the **Watch again** pill button top half being clipped by setting `WRAP_CONTENT` on all `LayoutParams` types, resetting `minWidth`/`minHeight`, disabling `clipToOutline`, and unclipping ancestor `ViewGroup`s up to `mediaRoot` (restoring exact original clip/height states on replay or recycle).
  - Fixed **Not interested** and **Don't suggest posts from this account** feedback screens not triggering in Reels by adding Litho `ComponentHost` text detection (`getTextContent()` → `getTextList()`), expanding `contentDescription` checks, increasing traversal depth (`MAX_DEPTH = 36`, media/blur depth `16`), and strengthening the frosted scrim (`0xBD0C1015` dark / `0xD9F4F6FA` light).

## [0.1.81] - 2026-12-31

### Fixed
- **iOS like animation**: Completely hides the default/HushGram center heart animation (`LikeActionView` / `like_heart`) during double-taps by attaching an on-demand `OnPreDrawListener` only during the active `1400ms` window (zero scroll overhead), enforcing `visibility=INVISIBLE`, `alpha=0`, `scale=0`, `imageAlpha=0`, and canceling running animators every frame before draw. Scans deeper Litho hierarchies (`depth <= 36`) from `android.R.id.content` and safely restores idle state so no heart ever flashes back.

## [0.1.80] - 2026-12-31

### New
- **Watch again & feedback blur** (`OverlayBlurFixPatch` / `OverlayBlurFix`):
  - **Watch again screen (feed posts)**: Enlarges the text (`15.5sp` medium) with a crisp replay icon, adds a rounded pill button background following the active FRgram menu theme (frosted dark/light or solid), forces dead-center alignment over the video frame, and applies a slight `RenderEffect` blur (`10dp`) to the underlying media (cleared immediately when replayed, hidden, or recycled).
  - **Not interested & Don't suggest posts from this account screens**: Restores dimmed text and icons to crisp high-contrast opacity and colors, styles the **Undo** button with a subtle themed rounded pill, and adds a smooth frosted `RenderEffect` blur (`22dp`) + translucent scrim over the video behind the feedback overlay. Cleanly restores all original view properties when undone or recycled.

## [0.1.79] - 2026-12-31

### Improved
- **iOS like animation**: Added the iOS rapid-tap growing heart combo — consecutive taps within `650ms` progressively scale each spawned heart up (`1.0x → 1.28x → 1.62x → 2.05x → ...` dynamically up to full-screen fill) with stronger haptics, alternating tilt, and smooth fly-to-top exit. Caps overlapping hearts at 6 and clears shadow layer at `>= 4.0x` scale to stay silky at 120Hz.

## [0.1.78] - 2026-12-31

### Improved
- **iOS like animation**:
  - Suppresses both Instagram's `LikeActionView` and HushGram's like/heart animations across repeated passes (`0ms`, `20ms`, `65ms`, `140ms`) and cleanly restores them when disabled.
  - Follows HushGram's active accent color automatically (via Settings reflection + live tinted-icon fallback).
  - Added dropdown selectors in FRgram settings for **Heart color mode** (`HushGram (Gradient)`, `HushGram (Single)`, `Custom Gradient`, `Custom Single`) plus **6 single colors** and **6 gradient presets**.
  - Updated animation physics so the heart pops with spring overshoot, holds briefly, then **flies smoothly up off the top of the screen** with subtle sway, tilt, shrink, and fade-out just like iOS Instagram.

## [0.1.77] - 2026-12-31

### New
- **iOS like animation** (`IosLikeAnimationPatch` / `IosLikeAnimation`):
  - Double-tapping a post or Reel spawns a tilted coral-to-pink-to-magenta gradient vector heart (`#FF5E5B → #FF2E63 → #D62976`) at the exact tap location with spring overshoot, subtle shadow, gentle alternating tilt (`±11.5°`), silky float-up fade-out, and crisp haptic tick, while temporarily suppressing the stock `LikeActionView`.
  - Single-tapping a Like button triggers a snappy spring bounce (`0.74x → 1.0x` with `OvershootInterpolator`) + haptic tick.
  - Zero `OnPreDrawListener` / scroll overhead — runs strictly on user tap events via a pass-through `Window.Callback`.
  - Added a matching mini-phone preview in `PatchPreviewView`.

## [0.1.76] - 2026-12-31

### Fixes
- **Activity bubble size**: Fixed inconsistent bubble sizes on Small/Mini where some bubbles stayed at `1.0x`:
  - Re-enforces the selected scale on already-discovered visible bubbles every frame so Instagram animations or Litho rebinds never reset individual bubbles back to default size.
  - Removed the overly broad `cnLow.contains("heart")` filter (retaining `LikeActionView` / `MediaActionsView` / `like_action` / `double_tap` / `video_states` and `scale <= 0.05` guards so the stuck white heart stays gone).
  - Restricted `contentDescription` exclusions to short exact button labels so free-form bubble text/usernames containing generic words (`tag`, `person`, `sound`) never skip a bubble.

## [0.1.75] - 2026-12-31

### Fixes
- **Activity bubble size**: Fixed the stuck white heart icon (`LikeActionView`) showing in the center of posts by skipping views hidden at `scale <= 0.05`, explicitly excluding `LikeActionView` / `MediaActionsView` / `heart` / `like_action` / `double_tap` / `video_states`, and tightening the vertical match zone to `baseBottom > 0.65 * height`.

## [0.1.74] - 2026-12-30

### Fixes
- **Activity bubble size**: Expanded list matching beyond `MainFeedRecyclerView` to include any visible vertical post `RecyclerView` / `ListView` (Profile -> Posts, Explore/Saved/Likes posts), broadened bounds to cover taller repost/note bubbles (`Add a thought...`, etc.) across bottom-left & bottom-middle, used bottom-center pivot for individual bubbles (bottom-left for wide clusters), and excluded carousel dots pills and page indicators.

## [0.1.73] - 2026-12-30

### Fixes
- **Activity bubble size**: Fixed 4 detection bugs on Instagram 460:
  - Locate the visible `MainFeedRecyclerView` by class + `getGlobalVisibleRect` instead of `activity.findViewById(R.id.list)` (which can resolve to a non-feed list).
  - Lift from `media_group` / `video_container` / `row_feed_photo_imageview` to the enclosing Litho overlay root so sibling `ComponentHost` activity bubbles are included.
  - Removed the early exit on `clips_viewer_view_pager.isShown()`, which falsely triggered on Home Feed whenever Reels was preloaded in `ViewPager2`.
  - Accept Litho `ComponentHost` bubble containers even when `getBackground()` is null.

## [0.1.72] - 2026-12-30

### New
- **Activity bubble size** (`ActivityBubbleSizePatch` / `ActivityBubbleSize`):
  - Added a new Feed patch to scale activity bubbles (like, repost, social context) cleanly around their bottom-left pivot so they stay aligned with `FeedSeekbarFix` and never overlap tag/mute/seekbar controls.
  - Added an inline dropdown selector in FRgram settings with 4 exact sizes: `Large (118%)` (bigger), `Compact (85%)`, `Small (72%)`, and `Mini (58%)` (smaller).
  - Throttled discovery scan to `180ms` while Feed is visible, cached preferences and resource IDs, and restored scale cleanly when toggled off.
  - Added a matching mini-phone preview in `PatchPreviewView`.

## [0.1.71] - 2026-12-30

### Fixes
- **Story flyout menu**: Added a lightweight non-focusable dim overlay (`0x80000000`) on `android.R.id.content` right before hiding `sheetRoot` when opening the Story flyout (fading out smoothly on dismiss), and bypassed the 120ms scroll throttle within 600ms of a tap so the Story never flashes bright while keeping HushGram's see-through gesture bar untouched.

## [0.1.70] - 2026-12-30

### Fixes
- **Flyout menus (Story / Post / Profile Following)**: Made the flyout `Dialog` non-focusable (`FLAG_NOT_FOCUSABLE | FLAG_WATCH_OUTSIDE_TOUCH`) and removed `FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS` / system bar overrides so `InstagramMainActivity` keeps focus and HushGram's see-through gesture bar never turns black on Android 15. Added Back-key and outside-tap dismissal in `wrapWindowCallback` and moved `sheetRoot.setVisibility(View.INVISIBLE)` ahead of `flyout.show()` to prevent any 1-frame flash.

## [0.1.69] - 2026-12-30

### UI & Previews
- **Revamped FRgram settings**: Upgraded `FrgramSettings` with an OLED-deep dark / crisp light palette, gradient hero banner with active count pill, pill search bar with magnifying-glass icon and clear button, horizontally scrollable bordered category chips, `18dp` bordered cards, `38dp` bordered icon badges, and sleek framed preview containers.
- **Redrawn preview images**: Rebuilt `PatchPreviewView` with rich vector mini-phone previews for all 13 entries (including the previously missing `rounded_explore_search_bar` preview), gradient backdrops, Dynamic Island chrome, mini nav bar icons, frosted-glass flyout sheen & rims, transition arrows, ambient ON-phone glow, and `OFF`/`ON` pill badges.

## [0.1.68] - 2026-12-30

### Fixes
- **Fix HushGram Reels long-press buttons**: Consumed `ACTION_MOVE` events while the floating buttons overlay is active so dragging your finger in any direction keeps the Reel paused until lift instead of letting Instagram briefly resume playback.

## [0.1.67] - 2026-12-30

### Performance
- **Smoother scrolling & lower UI-thread overhead**:
  - `FeedSeekbarFix`: Removed `|| activeToggles.isEmpty()` that forced a full 32-level DFS of the entire view tree on every frame on non-video screens (throttled discovery scan to 200ms), cached `isEnabled` in memory, and reused a static `ROOT_LOC` buffer instead of allocating `new int[2]` every frame.
  - `HushGramRowFix`: Cached `SharedPreferences` booleans and `Resources.getIdentifier()` results in memory, replaced two per-frame full-decor DFS scans in `applyStoryReplyUi` with direct `findViewById` lookups, and throttled `alignShareLongPressFlyout` (100ms), `styleRefreshDialogs` (150ms), and `applyStoryReplyUi` (200ms).
  - `StoryFlyoutMenu`: Cached preference booleans and `resId()` lookups, checked enabled flags before `isInReelsSection()`, and throttled `checkBottomSheet` (120ms) on `OnGlobalLayoutListener`.
  - `ProfileMenuCleanup`: Cached `isEnabled` and throttled `checkProfileMenu` (150ms) so scroll layout passes stop spamming `getGlobalWindowViews()` reflection.
  - `ReelsLongPressFix` & `ReelsOverlayPositionFix`: Cached preference booleans in memory and moved `ReelsOverlayPositionFix`'s throttle check (64ms) ahead of preference reads.

## [0.1.66] - 2026-12-30

### Removed
- **Accounts only in search**: Scrapped and removed the patch, its extension helper, settings entry, and preview hook completely (12 active patches remaining).

## [0.1.65] - 2026-12-30

### Fixes
- **Accounts only in search**:
  - Replaced permanently persisted `dismissed_super_keywords` (`SharedPreferences`) with a session-only in-memory set so clearing a row with `×` never permanently hides that account from Search or Recent history across restarts.
  - Clears any legacy `dismissed_super_keywords` entry automatically on startup so already-hidden accounts reappear immediately without wiping app data.
  - Prevented saving `0` as `origRowHeight` and made `restoreRow` always restore visibility and non-zero height on recycled `ViewHolder`s.

## [0.1.64] - 2026-12-30

### Fixes
- **Accounts only in search**: Fixed patch-time `NullPointerException` in `TemporaryRegisters.prepare` by skipping abstract/interface `Fme` methods (`LX/0lmx.Fme`) where `implementation == null`.

## [0.1.63] - 2026-12-30

### Fixes
- **Accounts only in search**: Also hooked delegating `Fme` wrappers (`LX/0T0r.Fme`, `LX/0kdU.Fme`) used by normal search typeahead, captured `lastAnalytics` directly from `LX/0T0s.A02` as fallback in `overrideFmeAction`, asserted `>=2` primary `Fme` handlers at patch time, and added `FRgramSearch` diagnostic logs.

## [0.1.62] - 2026-12-30

### Fixes / Features
- **Accounts only in search**:
  - Intercepted `LX/0SYU.Fme` and `LX/0ZL7.Fme` natively via `overrideFmeAction` so any tap on a super-keyword row passes `LX/0hZn(LX/0R87(keyword.A02), analytics)` and opens the linked account profile directly instead of the search results page.
  - Added a subtle `×` button on the right edge of transformed super-keyword rows to dismiss individual entries (persisted in `SharedPreferences` and cleanly restored on recycled `ViewHolder`s).

## [0.1.61] - 2026-12-30

### Fixes
- **Accounts only in search**: Recursively redirected click listeners on all clickable non-avatar descendants inside transformed super-keyword rows to `avatarFrame.performClick()` so tapping anywhere on the row opens the account profile directly instead of the search results page.

## [0.1.60] - 2026-12-30

### Fixes
- **Accounts only in search**: Detect account super-keyword rows directly via `avatarFrame` (`VISIBLE` + `hasOnClickListeners()`) instead of `LX/0SUu.A0K`, support moving `avatarFrame` into any `ViewGroup` parent using `leftIcon`'s `LayoutParams`, and use `View.INVISIBLE` in non-`LinearLayout` parents to preserve sibling constraints.

## [0.1.59] - 2026-12-30

### Fixes
- **Accounts only in search**: Fixed `p4` (`suuState`) and `p7` (`holder`) being overwritten inside `LX/0T0s.A02` before `return-void` by capturing them at index 0 via `beginBind` / `endBind` `ThreadLocal`s. Also allowed moving the avatar into `FrameLayout` left-icon parents.

## [0.1.58] - 2026-12-30

### Changes
- **Accounts only in search** (Option 2):
  - Keeps `enable_account_super_keywords` enabled so Instagram's server still sends accounts like `@cristiano` for short prefixes like `"cris"`.
  - Hooks `KeywordRowViewBinder` (`LX/0T0s.A02`) to transform super-keyword rows into account-style rows: moves the right-side avatar `FrameLayout` to the left icon slot (hiding the magnifying glass & sparkle badge), keeps plain keywords untouched (with full RecyclerView recycling restore), and redirects row taps to open the profile directly via Instagram's own avatar click listener.

## [0.1.57] - 2026-12-30

### Fixes
- **Accounts only in search**: Stopped dropping rows client-side in `filterSuperKeywords` so accounts are not lost when Instagram disables super-keywords via `LX/0W14;->A01` and `enable_account_super_keywords`.

## [0.1.56] - 2026-12-30

### Fixes
- **Accounts only in search**: Fixed `IndexOutOfBoundsException` in `replaceInstructions` when replacing the 2-instruction `getSearchItemState` / `isSuperKeywordState` stubs with 3-instruction bodies.

## [0.1.55] - 2026-12-30

### Fixes
- **Accounts only in search**: Fixed `SearchItemModel state field not found` patch-time error by scanning forward past `if-eqz` after `instance-of KeywordSearchModel` in `LX/0SSV;->A0A`.

## [0.1.54] - 2026-12-30

### Fixes / Changes
- **Accounts only in search**:
  - Keeps plain keyword suggestions and direct account results; **only removes account super-keywords**.
  - Hooks the master `account_super_keywords` feature flag (`LX/0W14;->A01(UserSession;)Z`) discovered from `TypeaheadSearchQuery`, shutting down super-keyword generation across REST, GraphQL, and recent searches.
  - Filters `LX/0T6e.<init>` using `SearchItemModel.state.isSuperKeyword` (`LX/0SUu;->A0K:Z`) instead of dropping all `KeywordSearchModel` rows.

## [0.1.53] - 2026-12-30

### ✨ Changes
- **Accounts only in search** (fresh rewrite replacing `Direct accounts in search`):
  - Completely removed `DirectSearchAccountsPatch.kt` and `DirectSearchAccounts.java`.
  - Added clean `AccountsOnlySearchPatch.kt` and `AccountsOnlySearch.java` that disable `enable_account_super_keywords`, bypass `RecentSearchDataSource` and `RecentSearchSkwMappingCache`, and strip all `KeywordSearchModel` (including super-keywords) via wrapper unwrapping so only direct accounts appear (MyInsta style).

## [0.1.52] - 2026-12-30

### 🐛 Bug Fixes
- **Direct accounts in search**:
  - Unwrapped Instagram 460's search row wrappers (`LX/0T2P` → `LX/0b8A`/`LX/0b7z` → `LX/0T0U`/`LX/0W3D`) inside `DirectSearchAccounts.reorder()` so `isSuperKeyword()`, `isKeywordModel()`, and `isSearchItemModel()` actually match every row instead of returning the list unchanged.

## [0.1.51] - 2026-12-30

### 🐛 Bug Fixes
- **Direct accounts in search**:
  - Dynamically extracted the super-keyword flag field from `typeaheadStateHandlerFingerprint` (`isSuperKeyword(Object, Object)`) to filter out all super-keyword preview rows (`🔍✨` with right-side avatar) from both live typeahead and recent searches.
  - Reordered direct account rows (`SearchItemModel`) first above plain keyword suggestions (previously kept `firstKeyword` at index 0 above accounts).

## [0.1.50] - 2026-12-30

### 🐛 Bug Fixes
- **FeedSeekbarFix**:
  - Tracked adjusted tag/mute row containers in `adjustedRows` and restored their `translationY` to `0f` when the Feed seekbar is toggled off (fixing rows staying stuck elevated after HushGram skipped its exact-match restore).

## [0.1.49] - 2026-12-30

### 🐛 Bug Fixes
- **FeedSeekbarFix**:
  - When HushGram's Feed seekbar is visible, pulls the lifted tag/mute button rows down (`findLiftedAncestor`) so the gap above the seekbar track matches the gap below the seekbar track symmetrically (`desiredRowBottom = trackTop - (rh - trackBottom)`), keeping the seekbar toggle and activity bubbles aligned cleanly with the row.

## [0.1.48] - 2026-12-30

### 🐛 Bug Fixes
- **FeedSeekbarFix**:
  - Added `circleBoundsFor(...)` to locate the exact view drawing the dark circular background of Instagram's mute/tag buttons (instead of measuring a padded inner icon).
  - Explicitly centered `pivotX`/`pivotY` and positioned the seekbar toggle via `getLocationInWindow` delta so its vertical center sits on the exact same horizontal line as the mute/tag button.
  - Raised max clamp from `28dp` to `40dp` (`18–40dp`) and increased bubble gap to `8dp` so repost/activity avatars stay cleanly above the button row.

## [0.1.47] - 2026-12-30

### 🐛 Bug Fixes
- **FeedSeekbarFix**:
  - Always installs `FeedSeekbarFix` from `FrostedGlassMenus.installHushGramMenus` so it runs whenever `FRgram settings` is enabled (not only when another `HushGramRowFix` patch is selected).
  - Measures actual visual circle bounds (`innerVisualView` minus padding) instead of outer padded touch targets and clamps max toggle size to `28dp` (default `24dp`) so it matches Instagram's tag/mute buttons.
  - Relaxes `mediaRoot` traversal (up to 8 non-scrolling wrappers of matching width, up to `+120dp` height) and raises discovery depths so `tagBtn`, `muteBtn`, `FeedSeekBar$Toggle`, and activity/repost bubbles are reliably found and lifted on Instagram `460.0.0.45.74`.

## [0.1.46] - 2026-12-30

### Changes
- Updated all active patches to target **Instagram `460.0.0.45.74`**.
- Removed `Save collections flyout`, `Fix Home feed snap-up`, and `Fix Story open layout glitch`.
- Verified `FeedSeekbarFix` against uploaded `FeedSeekbarFix-n8dlfk.java` (identical to repo copy) and Instagram `460.0.0.45.74` resources.

## [0.1.45] - 2026-12-21

### 🐛 Bug Fixes
- **Fix Home feed snap-up**:
  - Updated `HomeFeedSnapFix.ensureBackToTop` to always monitor pre-draw for `180–500ms` after `GlassReach.pad` / `StatusBarRoom.backToTop` instead of returning before `RecyclerView`'s `requestLayout()` completes, ensuring `gap_binder_group` and Stories stay below the blurred header when returning from other tabs.

## [0.1.44] - 2026-12-21

### 🐛 Bug Fixes
- **Fix Story open layout glitch**:
  - Hooked `FullScreenBars$Session.onPreDraw()` via `StoryOpenFix.onSessionPreDraw()` to clear the `100ms` evaluation throttle (`queued = false`, `lastCheck = 0`) the instant `reel_viewer_root` becomes visible or hidden, eliminating the mid-animation inset relayout stall when opening Stories.

## [0.1.43] - 2026-12-21

### 🐛 Bug Fixes
- **Story / Post / Following flyout menus**:
  - Set `sheetRoot.setVisibility(View.INVISIBLE)` when showing the flyout (and restored `View.VISIBLE` if a sub-sheet opens) so HushGram's `GlassTabBar.showsASheet()` returns `false` instead of disabling the see-through gesture bar while the flyout is open.

## [0.1.42] - 2026-12-21

### 🐛 Bug Fixes
- **Fix Home feed snap-up**:
  - Hooked HushGram's `GlassReach.pad(View, int)` (`beforeGlassReachPad` / `afterGlassReachPad`) in addition to `StatusBarRoom.backToTop`, since `GlassReach.retreat()` removes `111px` `paddingTop` on tab switch and `GlassReach.pull()`/`pad()` restores `paddingTop` on return without scrolling `MainFeedRecyclerView` back down.

## [0.1.41] - 2026-12-21

### 🐛 Bug Fixes
- **Fix Story open layout glitch**:
  - Fixed smali compilation error in `StoryOpenFixPatch` by using `const v$reg, 0x3d4ccccd` instead of `const/high16` (which requires zeroed low 16 bits).

## [0.1.40] - 2026-12-21

### 🐛 Bug Fixes
- **Fix Home feed snap-up**:
  - Hooked HushGram's `StatusBarRoom.backToTop` with `HomeFeedSnapFix.ensureBackToTop` so if `MainFeedRecyclerView` hasn't laid out its restored `paddingTop` yet when returning from another tab or screen, it waits for layout/pre-draw and scrolls back down by `-by` (`111px`), keeping the Story row below the blurred header.

## [0.1.39] - 2026-12-21

### 🐛 Bug Fixes
- **Fix Story open layout glitch**:
  - Lowered HushGram's `FullScreenBars.screenOf` `reel_viewer_root` coverage threshold from `0.8f` to `0.05f` so Stories are detected on the first frame instead of switching window insets (`111/0` → `111/35`) across 12+ views mid-zoom animation.

## [0.1.38] - 2026-12-21

### 🐛 Bug Fixes
- **Rounded Explore search bar**:
  - Redirected HushGram's `GlassScreens.SEARCH_BOXES` from `explore_action_bar_container` (which wraps both the search input and the right-side save icon) to `action_bar_search_hints_text_layout`, and cleared any `ViewOverlay` / `RenderEffect` on `explore_action_bar_container` so no glass pill or border appears behind the save icon.

## [0.1.37] - 2026-12-21

### 🐛 Bug Fixes
- **Save collections flyout**:
  - Kept `sheetRoot` suppressed and `ReelAboveSheets` paused across `activity.onBackPressed()` until `sheetRoot` is actually detached (`cleanupAfterSheetDetached`), eliminating the closing glitch in Reels.

## [0.1.36] - 2026-12-21

### 🐛 Bug Fixes
- **Story / Post / Following flyout menus**:
  - Preserved HushGram's see-through gesture bar (`FLAG_LAYOUT_NO_LIMITS`, `FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS`, transparent navigation/status bar colors, `setNavigationBarContrastEnforced(false)`, `setDecorFitsSystemWindows(false)`, and `LAYOUT_HIDE_NAVIGATION`) on the flyout `Dialog` window so opening Post, Story, or Following flyouts no longer disables the transparent gesture bar.

## [0.1.35] - 2026-12-21

### 🐛 Bug Fixes
- **Rounded Explore search bar**:
  - Cleared `ExploreActionBar`'s own background/foreground, `explore_action_bar_container` foreground, and any plain overlay `View` behind the right-side save icon, and adjusted `ExploreActionBar` bottom padding/height so the bar reaches the full `36dp` height.
- **Save collections flyout**:
  - Pre-suppressed `sheetRoot`, `background_dimmer`, mute buttons, and HushGram `ReelAboveSheets` immediately on the first `OnPreDrawListener` frame while `fingerDown` and `verdict == 0` (before sheet text inflates), eliminating the 1–3 frame jump/glitch when opening the collection flyout in Reels.

## [0.1.34] - 2026-12-21

### 🐛 Bug Fixes
- **Rounded Explore search bar**:
  - Fixed startup `NoSuchMethodError` by adding the `Context` parameter to `ExploreSearchBarFix.markPatchInstalled(Context)` required by `hookInstagramOnCreate`.

## [0.1.33] - 2026-12-21

### ✨ New Features
- **Rounded Explore search bar**:
  - Makes the Search (Explore) page top search bar taller (`36dp`) and full pill-rounded to match the search typing bar.
  - Clears `explore_action_bar_container`'s stray pill/border background behind the right-side save icon.

### 🐛 Bug Fixes
- **Direct accounts in search**:
  - Hooked `RecentSearchSkwMappingCache` (`<init>` and save) to clear/bypass `recent_skw_mappings` when enabled so `MainSearchResultsProvider` nullstate recent searches keep direct `@account` entries instead of converting them into super-keyword rows.

## [0.1.32] - 2026-12-21

### 🐛 Bug Fixes
- **Save collections flyout** (verified via live ADB inspection):
  - Hid Instagram's `watch_and_comment_audio_toggle_component` mute toggle that appears when the Save sheet opens in Reels, and restored it on dismiss.
  - Hid `background_dimmer` (`alpha = 0f`) while the flyout is open so the Reel doesn't dim, and deepened `collectVideoSnapshots` (`depth <= 12`) to include `clips_video_container` / `TextureView`.
  - Extended `scheduleThumbRefresh` up to `2400ms` comparing against `activeTiles.size()` so collections bound asynchronously after the first ~1s still load automatically into the flyout without cancelling an active drag.

## [0.1.31] - 2026-12-21

### 🐛 Bug Fixes
- **Fix Feed seekbar button**:
  - Identified exact Instagram Feed tag (`indicator_background_view`, 53x53px) and mute (`slideout_iconview_icon`, 51x51px) views via ADB UI hierarchy inspection.
  - Replaced `setLayoutParams` resizing with `scaleX`/`scaleY` matching the exact visual circle size so HushGram's `FeedSeekBar.fit()` never fights over layout params or causes frame-to-frame glitching.
  - Kept `activeToggles` updated every frame while throttling full discovery scans (`80ms`), eliminating flicker between frames.

## [0.1.30] - 2026-12-21

### ⚡ Performance Improvements
- **Lighter Feed & Reels scrolling**:
  - **`FeedSeekbarFix`**: Cached resource IDs (eliminated per-frame `getResourceEntryName` lookups), scanned from `android.R.id.content`, reused `ArrayList` buffers (zero per-frame allocations), and throttled full tree scans (`64ms`).
  - **`HushGramRowFix`**: Used direct `findViewById` for `clips_viewer_view_pager` instead of walking `decorView` every frame in Feed, and skipped `findHorizontalShareButton` tree walks in Reels unless a `PopupDecorView` is actually open.
  - **`ReelsOverlayPositionFix`**: Cached `clips_viewer_view_pager` and `clips_ufi_component` IDs and throttled overlay scans (`48ms`).
  - **`SaveCollectionsFlyout`**: Cached `layout_container_bottom_sheet` resource ID instead of calling `getIdentifier` every frame.

## [0.1.29] - 2026-12-21

### ✨ Improvements
- **Fix Feed seekbar button**:
  - Matched the seekbar toggle button's size and vertical centering to the inner visual circle (`innerVisualView`, `24–32dp`) of the tag/mute button instead of its outer padded touch container.
  - Widened activity bubble cluster scanning (`rw * 0.70f`) so wide repost/note bubbles and their heart/repost badges are always lifted together cleanly above the tag + seekbar row.

## [0.1.28] - 2026-12-21

### 🐛 Bug Fixes
- **Fix HushGram Reels long-press buttons (Menu theme)**: Fixed Reels and floating buttons flickering when using Frosted menu themes by not toggling `overlay` visibility (`INVISIBLE`/`VISIBLE`) during `FrostedSurfaceDrawable.drawFrostedBackdrop` when `overlay` is outside `contentRoot`.

## [0.1.27] - 2026-12-21

### 🐛 Bug Fixes
- **Fix Feed seekbar button**:
  - Scanned `mediaRoot` (`wraps(parent, frame)`) in window coordinates so tag buttons, mute buttons, and activity bubble containers/badges are all found accurately across nested Feed overlays.
  - Removed the false tag-button fallback so when no tag button is present (even with activity bubbles visible), the seekbar button stays anchored in the bottom-left corner and lifts the bubble above it.
  - Lifted the entire activity bubble cluster (avatar + heart/repost badge icon + note) together with one uniform offset above the tag + seekbar row.

## [0.1.26] - 2026-12-20

### ✨ New Features
- **Fix Feed seekbar button** (`FeedSeekbarFix`):
  - Matches HushGram's Feed seekbar toggle button size to the post's tag/mute button size.
  - Keeps it in the bottom-left corner when no tag button is present, or right beside the tag button when present, and moves it upward when the seekbar is toggled on.
  - Lifts Feed activity/repost bubbles cleanly above the tag + seekbar buttons (moving up with them when the seekbar is toggled) so they never overlap.
  - Added toggle, Details explanation, and preview in FRgram Settings (`Feed` → `Seekbar Button`).

## [0.1.25] - 2026-12-20

### 🐛 Bug Fixes
- **Save collections flyout**:
  - Snapshotted and locked all video container descendants inside `clips_viewer_view_pager` (`pagerVideoSnaps` — `translationX/Y`, `scaleX/Y`, `paddingBottom`, `bottomMargin`, `lp.height`) on `ACTION_DOWN` so Instagram's Save sheet cannot shift or shrink the Reel video upward.
  - Scanned `decorView` directly in `hideMuteButtons` and hid matched mute/audio indicators with both `EMPTY_CLIP` and `scale = 0` (restored on dismiss).

## [0.1.24] - 2026-12-20

### ✨ Improvements & Bug Fixes
- **Fix HushGram Reels long-press buttons**:
  - Kept tilted speed choice pills tight (`8dp` clearance) next to the Speed button at all angles by using the rotated pill bar's radial thickness (`ch/2`) and segment-distance overlap check.
  - Placed each highlighted button's label directly above its button (or above the speed choices when open), tilted to match the button's radial arch angle.
- **Save collections flyout**:
  - Added `bottomMargin` and `lpHeight` locking to `AncestorSnap` so Reels ancestors cannot shrink or shift up when the Save flyout opens.
  - Broadened mute/sound button detection (`sound`, `mute`, `audio`, `volume` up to `64dp`).

## [0.1.23] - 2026-12-20

### ✨ Improvements & Bug Fixes
- **Fix HushGram Reels long-press buttons**: Tilted the speed choice pills tangent to the arch angle (`[-90°, +90°]` upright) and updated drag hit-testing to inverse-rotate coordinates so tilted speed pills highlight accurately.
- **Save collections flyout**:
  - Snapshotted and preserved all Reels pager ancestors (up to `android.R.id.content`) and `tab_bar` state so the Reels screen never shifts up when opening the Save flyout.
  - Deepened mute/audio indicator scanning (`depth <= 22`, including HushGram's `ReelMuteButton` and Instagram audio indicators) to keep the mute button hidden while the flyout is open.

## [0.1.22] - 2026-12-20

### ✨ Improvements
- **Fix HushGram Reels long-press buttons**: Normalized the radial arch spacing (`normalizeArchLayout`) so every floating button has the exact same angular gap at all angles and screen positions, shifting the arch as a whole near edges instead of compressing individual buttons.

## [0.1.21] - 2026-12-20

### 🐛 Bug Fixes & Improvements
- **Save collections flyout**:
  - Hid the Reels mute/audio indicator while the Save flyout is open and restored it on dismiss.
  - Prevented Reels from shifting upward by snapshotting and preserving `clips_viewer_view_pager` (and parent) `paddingBottom` / `translationY` plus `FLAG_LAYOUT_NO_LIMITS` on the flyout window.
  - Updated the collection grid in-place when new collections finish loading during an active drag so dragging is never cancelled.

## [0.1.20] - 2026-12-20

### ✨ Improvements
- **FRgram settings**: Added a live preview illustration for **Pin collections (up to 3)** showing the 3 pinned collections highlighted with pin badges at the bottom-right of the 4x2 Save flyout.

## [0.1.19] - 2026-12-20

### ✨ Improvements
- **Save collections flyout**:
  - Ordered rows bottom-to-top (starting at the bottom-right closest to the Save button/thumb and continuing upward), and kept scroll anchored at the bottom so expanding reveals older collections above.
  - Increased initial collection extraction wait (`~1.2s`) and added automatic live refresh if more collections finish loading in Instagram's sheet after the flyout opens.

## [0.1.18] - 2026-12-20

### ✨ New Features & Improvements
- **Save collections flyout**:
  - Kept the Reel video & bottom bar completely steady in place by marking the hidden Save sheet `INVISIBLE` once collections are extracted so HushGram's `GlassTabBar.showsASheet()` doesn't shift or dim the Reel.
  - Centered the flyout heading (`Save to collection`) and dynamically replaced it with the hovered collection name while dragging over a tile.
- **Fix HushGram Reels long-press buttons**:
  - Replaced HushGram's 2x2 square grid fallback near edges/corners with a true radial arch layout (`enforceArchLayoutIfSquare`).

## [0.1.17] - 2026-12-20

### ✨ Improvements
- **Fix HushGram Reels long-press buttons**: Speed choice pills now follow the outward radial angle of the arch at any screen position (below when opened at the top, left/right when opened at the sides, diagonally at corners) with collision avoidance so they never overlap other buttons.

## [0.1.16] - 2026-12-20

### 🐛 Bug Fixes
- **Save collections flyout**: Immediately cancels the underlying Activity touch (`ACTION_CANCEL`) when the flyout opens so HushGram's auto-hide nav bar (`GlassScrollHide`) never sees a tap-back `ACTION_UP` at the bottom edge of Reels, eliminating the nav bar and Reels bottom section up/down glitch.

## [0.1.15] - 2026-12-20

### ✨ New Features & Improvements
- **FRgram settings**: Added an unread indicator dot on the left side of cards for new or updated features (automatically marked as read when you tap the card, open Details, or toggle the switch).

## [0.1.14] - 2026-12-20

### 🐛 Bug Fixes
- **Flyouts & sheets overlap**: Fixed `SaveCollectionsFlyout` un-hiding Story, Post, and Following bottom sheets when classifying non-collection sheets, so flyouts and underlying sheets never appear at the same time.
- **Save collections flyout**:
  - Stopped `restoreScaledViews` from overwriting `translationY` and `lp.height` on `clips_viewer_view_pager` children so the Reel video stays in its normal position above the bottom buttons.
  - Kept the hidden Save-to-Collections sheet invisible (`alpha = 0f`) during `onBackPressed()` dismissal so it never flashes after drag-and-release or tapping a collection.

## [0.1.13] - 2026-12-20

### 🐛 Bug Fixes
- **Save collections flyout**: Fixed a regression where all Reels sheets (Like/Play, Comment, Share, Save, More) and Feed Post flyout menus became invisible/broken because `layout_container_bottom_sheet` (`holder`) and `sheetRoot` were suppressed before confirming a sheet was the Save-to-Collections sheet and were not restored on non-collection sheets or dismiss.

## [0.1.12] - 2026-12-20

### ✨ New Features & Improvements
- **Save collections flyout**:
  - Blocked Feed/Reels touch & swipe interactions behind the flyout while holding/dragging on Save (`ACTION_CANCEL` + touch consumption).
  - Paused HushGram's `REEL_ABOVE_SHEETS` while the Save collections flyout is active and restored scaled/clipped/resized Reel video views so Reels never shrink behind the Save flyout.
  - Ordered collections right-to-left (most recent on the right, closest to the finger/Save button).
  - Added **Pin collections (up to 3)** in FRgram Settings (`Menus` → `Save Menu`) so pinned collections always appear first on the right.
  - Added a bottom-center downward arrowtip (`▾` / `▴`) button to expand/collapse the flyout when there are more than 8 collections.

## [0.1.11] - 2026-12-20

### ✨ Improvements
- **Fix HushGram Reels row buttons**: Repositioned Instagram's long-press Share quick-send flyout (`PopupDecorView`) so it stays right above (`10dp` gap) and centered over HushGram's horizontal Share button instead of floating at the old vertical column position.

## [0.1.10] - 2026-12-20

### 🐛 Bug Fixes
- **Save collections flyout**: Continuously suppressed `layout_container_bottom_sheet` (`alpha = 0` + off-screen `translationY`) on every `onPreDraw` frame while the flyout is active so Instagram's sheet animator can never show the sheet, and restored full-size (`scale = 1f`, `translation = 0f`) on Reels views so HushGram's `Keep the reel above other sheets` doesn't shrink the Reel when the Collections flyout opens.

## [0.1.9] - 2026-12-20

### ✨ Improvements
- **FRgram settings**: Added distinct accent colors per category (`Reels` pink, `Stories` amber, `Feed` emerald, `Search` sky blue, `Menus` violet) across category chips, headers, row icons, and `Details ▾` hints.
- **FRgram settings**: Fixed the `Glass refresh pill` icon (`ICON_REFRESH`) so its arrowhead aligns cleanly with the arc endpoint.

### 🐛 Bug Fixes
- **Fix HushGram Reels long-press buttons**: Separated label positioning (`repositionTopHighlightLabel`) from `updateTopHighlightLabel` so `onPreDraw` never cancels the label's visibility/animation or repeatedly triggers `bringToFront()` layout loops.

## [0.1.8] - 2026-12-20

### ✨ New Features
- **Save collections flyout**: Added a new patch replacing the `Save to collection` bottom sheet (in Feed, Reels, and everywhere Save is available) with a `4 × 2` Menu-themed flyout grid anchored near the Save button. Dragging onto a collection while long-pressing saves on release; releasing without dragging keeps the flyout open to scroll and tap.

## [0.1.7] - 2026-12-20

### 🐛 Bug Fixes
- **Post / Story / Profile flyouts**: Prevented Reels options sheets (`About this reel`, `Use template in Edits`, `Remix and sequence`, `Use as reference`, `Download audio`) from ever converting to flyouts, and ignored `layout_container_bottom_sheet` in Reels occlusion checks so Reels sheets stay as sheets while Feed Post, Story, and Profile Following flyouts continue to work after visiting Reels.

## [0.1.6] - 2026-12-20

### 🐛 Bug Fixes
- **Fix HushGram Reels long-press buttons**: Fixed the highlighted top label not appearing because `tv.layout(ix, iy, ix + tw, iy + th)` wasn't called after measuring inside `LongPressButtons$Overlay`, and cleared stale `withEndAction` callbacks on `ViewPropertyAnimator`.

## [0.1.5] - 2026-12-20

### ✨ Improvements
- **FRgram settings (Menu theme picker)**: Replaced the plain system alert dialog with a custom card-based picker matching FRgram Settings' theme, featuring live mini-flyout previews for each option (`Dark (Frosted)`, `Light (Frosted)`, `Auto (Frosted)`, and `Solid (Instagram theme)`).

## [0.1.4] - 2026-12-20

### ✨ Improvements
- **FRgram settings**: Added distinct custom vector icons in `RowIconDrawable` matching every patch's function (Reels row alignment, arch long-press buttons, fullscreen exit, 2x speed, story reply, story flyout, refresh pill, direct search user, menu theme layers, post menu, profile following flyout, and clean profile menu).

## [0.1.3] - 2026-12-20

### 🐛 Bug Fixes
- **FRgram settings (Menu theme)**: Added the `Details ▾` toggle to the `Menu theme` row and moved both its `PatchPreviewView` and categorized menu list inside the expandable details panel so the preview only appears when `Details ▾` is tapped.

## [0.1.2] - 2026-12-20

### 🐛 Bug Fixes
- **Story / Post / Profile flyout menus**: Fixed `isInReelsSection()` returning `true` after visiting Reels and switching back to Feed, Stories, or Profile (because Reels' `clips_viewer_view_pager` remains attached off-screen or covered in the backstack), which caused flyout menus to fall back to Instagram's default bottom sheets.
- **Menu theme (HushGram flyouts)**: Added `1px` divider lines reliably across all flyout menus (even before initial layout measurement) and compacted HushGram `GlassMenu` row padding/height (`0` minimum height, `9.5dp` vertical padding) to match FRgram's flyout spacing.

## [0.1.1] - 2026-12-20

### 🐛 Bug Fixes
- **Fix HushGram Reels long-press buttons**: Positioned the highlighted label above the speed options row (and brought it to the front in z-order) when speed choices are open, and automatically hid the speed options row when dragging onto another button.

## [0.1.0] - 2026-12-20

### 🐛 Bug Fixes
- **Post flyout menu**: Tracked the last tapped coordinates via `Window.Callback` so the flyout always anchors to the exact post menu button you tapped instead of an earlier post above it, and when space below the button is tight (e.g., half-visible post), opens cleanly to the left of the menu button within the post's available vertical space.

## [0.0.99] - 2026-12-20

### ✨ Improvements
- **Menu theme**: Expanded the `Menu theme` description in FRgram Settings with a full categorized breakdown of every Instagram (FRgram) and HushGram menu, flyout, and popup that follows the theme across Feed, Stories, Posts, Reels, Profile, Home/DMs, and Settings.

## [0.0.98] - 2026-12-20

### ✨ Improvements
- **Fix HushGram Reels long-press buttons**: Matched MyInsta's fan-out label style — hid per-button labels under each disc and added a single bold centered label above the arch that appears only for the currently highlighted button. Updated its `PatchPreviewView` skeleton to match.

## [0.0.97] - 2026-12-20

### ✨ Improvements
- **Move Reels fullscreen exit button** & **Move Reels 2x speed hint**: Dynamically measure the Reels `SeekBar` (and duration label for the fullscreen exit button) so both sit at an exact `12dp` gap above it instead of floating too high.
- **Menu theme**: Applied the selected Menu theme (Frosted Dark/Light/Auto or Solid/AMOLED) to Reels long-press floating buttons and speed choice pills.

## [0.0.96] - 2026-12-20

### ✨ Improvements
- **Menu theme**: Renamed `Frosted glass theme` to `Menu theme` and integrated all HushGram popups, dialogs (`GlassMenu.dialogPane`, `ScreenColors` `AlertDialog`s, and `CustomDialog`s), and flyout menus (`GlassMenu.OPEN` and HushGram `PopupMenu`s) into it, with live theme-change updates, contrast adaptation, and AMOLED black support.

## [0.0.95] - 2026-12-20

### ✨ New Features
- **Move Reels fullscreen exit button**: Moves the Reels fullscreen exit button up (`54dp`) so it sits cleanly above HushGram's seekbar and duration label instead of behind them.
- **Move Reels 2x speed hint**: Moves the `"Slide down to lock 2x speed"` indicator up (`44dp`) so it does not overlap with HushGram's Reels seekbar.

## [0.0.94] - 2026-12-20

### 🐛 Bug Fixes
- **Clean profile menu**: Fixed intermittent misses where duplicate HushGram profile extras still appeared in the 3-dots profile menu by wrapping `Window.Callback` (`dispatchTouchEvent` / `onWindowFocusChanged`) with staggered checks and attaching `OnGlobalLayoutListener`, `OnPreDrawListener`, and `OnScrollChangedListener` directly to each `PopupDecorView` root.

### ✨ Improvements
- **FRgram settings**: Updated the Reels long-press floating buttons preview to show 4 buttons in an arch layout.

## [0.0.93] - 2026-12-20

### ✨ Improvements
- **FRgram settings**: Redesigned `PatchPreviewView` to match HushGram's side-by-side `Off` / `On` dual mini-phone skeleton previews, showing each patch's exact before/after Instagram screen layout.

## [0.0.92] - 2026-12-20

### ✨ Improvements
- **Frosted glass theme (Solid + AMOLED)**: When `Solid (Match Instagram theme)` is selected and HushGram's AMOLED / black look (`GLASS_TAB_BAR_TINT = AMOLED`, `SETTINGS_BLACK_LOOK`, or pure black `DecorView` background) is active, flyout menus and pills now use pure AMOLED black (`#000000`).

## [0.0.91] - 2026-12-20

### ✨ New Features
- **Clean profile menu**: Added a new patch and FRgram Settings toggle (`Menus` → `Profile Menu`) that hides duplicate HushGram extra rows (`Save profile picture`, `View profile picture`, `Save profile`, `Copy username`, `Copy full name`, `Copy bio`, `Select text`) from Instagram's default 3-dots profile menu whenever HushGram's `Profile extras button` setting is enabled.

## [0.0.90] - 2026-12-20

### 🗑️ Removed
- **Rounded Save button**: Removed the `Rounded Save button` option from `Fix HushGram Reels row buttons` and FRgram Settings.

## [0.0.89] - 2026-12-20

### 🗑️ Removed
- **Frosted flyout menus**: Removed `Frosted flyout menus` from the patch bundle and FRgram Settings.

## [0.0.88] - 2026-12-20

### 🗑️ Removed
- **Frosted HushGram popups**: Removed `Frosted HushGram popups` from the patch bundle and FRgram Settings.

## [0.0.87] - 2026-12-20

### ✨ New Features
- **Frosted glass theme**: Added a `Solid (Match Instagram theme)` option in `Frosted glass theme` (`Menus` → `Appearance`) that disables blur and renders a clean solid Dark (`#181B20`) or Light (`#FFFFFF`) surface matching Instagram's current Dark/Light mode.

## [0.0.86] - 2026-12-20

### 🐛 Bug Fixes
- **Bottom sheets**: Removed frosted glass styling from all bottom sheets (`styleBottomSheets` removed from `FrostedGlassMenus`).
- **Profile Following flyout**: Fixed `findFollowingButtonAnchor` so it selects the clickable `"Following ▾"` button (width `>= 90dp`, lowest on screen) instead of the `"following"` stats label at the top-right, anchoring the flyout directly underneath the button at its exact width.
- **No sheet flash**: Kept the underlying bottom sheet invisible (`alpha = 0f`) while executing flyout actions so it never flashes on screen, only restoring visibility if a sub-sheet (like Report or Playback speed) stays open.

## [0.0.85] - 2026-12-20

### 🐛 Bug Fixes
- **Reels exclusion**: Excluded the Reels section (`clips_viewer_view_pager`, `clips_swipe_refresh_container`, `clips_author_info_component`) from `FrostedGlassMenus` and `StoryFlyoutMenu` so Reels menus, sheets, and popups remain completely untouched by frosted glass and flyout conversions.

## [0.0.84] - 2026-12-20

### ✨ New Features
- **FRgram settings**: Added custom-drawn `PatchPreviewView` mini previews (inspired by HushGram's `GlassPreviewRow`) inside each patch's expandable details card and the `Frosted glass theme` card so every patch visually illustrates what it does.

## [0.0.83] - 2026-12-20

### ✨ Improvements & Fixes
- **Frosted flyout menus**: Fixed `PopupWindow` card detection (`findInnermostMenuCard` + clearing opaque wrapper/RecyclerView backgrounds) so Instagram flyouts like Profile Notifications and Profile 3-dots overflow menus render live frosted glass blur while keeping all items functional.
- **Bottom sheets**: Upgraded `styleBottomSheets` (e.g. Account Switcher) to use live GPU frosted glass blur (`FrostedSurfaceDrawable` with `excludeDuringRecord` on `layout_container_bottom_sheet` to avoid recursion).
- **DMs**: Removed frosted glass blur from Direct message long-press menus/reaction bars as requested.

## [0.0.82] - 2026-12-20

### 🐛 Bug Fixes
- **Crash fix**: Fixed `RenderNode` recursion / crash by using non-recursive `TranslucentFrostDrawable` for views inside the activity's `DecorView` subtree (DM overlays & bottom sheets), stopping `LinearLayout` child mutation on Instagram's own menus, and replacing in-`draw()` `postInvalidateOnAnimation()` with a lifecycle-managed `Handler` tick.
- **Profile Following flyout**: Matched flyout width to the `"Following"` button container and positioned it directly beneath it.
- **Flyout actions**: Restored underlying sheet alpha before dispatching row clicks and added `MotionEvent` tap fallback so all flyout options work reliably.

## [0.0.81] - 2026-12-20

### ✨ New Features
- **Frosted glass theme**: Added a `Frosted glass theme` selector in FRgram Settings (`Menus` → `Appearance`) to choose between **Dark**, **Light**, and **Auto (match surface)** for all frosted glass blur surfaces (flyout menus, popups, bottom sheets, and Refresh pill).

## [0.0.80] - 2026-12-20

### ✨ Improvements
- **Live frosted glass blur**: Updated `FrostedGlassMenus`, `StoryFlyoutMenu`, and `HushGramRowFix` (`FrostedPillDrawable` and `RefreshBackdropTintView`) to re-record the activity's `contentRoot` `RenderNode` live (~40fps via `postInvalidateOnAnimation()`, guarded against recursion) so playing videos in Reels, Feed, and Stories animate smoothly behind all frosted glass surfaces.

## [0.0.79] - 2026-12-20

### ✨ New Features & Fixes
- **Frosted glass blur reliability**: Fixed `RenderNode` display-list caching (`!node.hasDisplayList()` + attach/detach cache invalidation) across `FrostedGlassMenus`, `StoryFlyoutMenu`, and `HushGramRowFix` so frosted blur renders reliably every time instead of only on first open.
- **Flyout row dividers**: Added `1px` hairline dividers between rows in HushGram & Instagram flyout menus (matching Story flyout menu).
- **DM long-press & bottom sheets**: Added frosted glass blur styling for Instagram Direct long-press message menus / super-react pills (`Frosted flyout menus`) and bottom sheets such as Account Switcher (`Frosted HushGram popups`).
- **Post flyout menu**: Added patch + settings toggle to turn Feed post options bottom sheets into a slim frosted-glass flyout anchored to the post menu button.
- **Profile Following flyout**: Added patch + settings toggle to turn Profile `"Following"` bottom sheets into a slim frosted-glass flyout anchored to the `"Following"` button.

## [0.0.78] - 2026-12-20

### ✨ New Features
- **Frosted flyout menus**: Added a dedicated patch and FRgram Settings toggle (`Menus` → `Flyout Menus`) to restyle all Instagram (`PopupWindow`) and HushGram (`GlassMenu`) flyout menus with a GPU-blurred frosted glass background matching the floating navigation bar and Story flyout menu.
- **Frosted HushGram popups**: Added a dedicated patch and FRgram Settings toggle (`Menus` → `HushGram Popups`) to restyle HushGram popup dialogs with the same frosted glass blur.

## [0.0.77] - 2026-12-20

### 🐛 Bug Fixes
- **Fix HushGram Reels row buttons**: Matched `RoundedBookmarkDrawable` size to the sibling Like/Comment/Share icon bounds (`measureSiblingIconSizePx`, capped at `24dp` centered inside the `ImageView` bounds) so the rounded Save icon is no longer oversized.

## [0.0.76] - 2026-12-20

### 🐛 Bug Fixes
- **Glass refresh pill**: When HushGram's auto-hide navbar hides `tab_bar` in Reels (via visibility or `translationY`), the Refresh pill now moves down above the system navigation bar and removes the bright navbar cutout from the blurred backdrop tint. Also dynamically tracks `tab_bar` while the pill is open.

## [0.0.75] - 2026-12-20

### ✨ New Features
- **Fix HushGram Reels row buttons**: Added a `Rounded Save button` option in FRgram Settings (`Reels` → `Row Buttons`) that replaces the sharp-cornered Save bookmark icon with a modern rounded bookmark (`RoundedBookmarkDrawable`) matching the Like, Comment, and Share icons.

## [0.0.74] - 2026-12-20

### ✨ Improvements
- **Glass refresh pill**: Increased left prompt text size to `18.5sp`, shifted Cancel/Refresh buttons left for symmetric `5.5dp` top/bottom/right margins, and widened the Refresh (`✓`) button into a `56dp` capsule to prevent accidental taps on Cancel.

## [0.0.73] - 2026-12-20

### ✨ New Features
- **Story flyout menu**: Added a new patch and FRgram Settings toggle (`Stories` → `Menu`) that replaces Instagram's "About this story" bottom sheet with a slim, frosted-glass floating flyout menu anchored directly below the Story top-right menu button (with `RenderNode` + `RenderEffect` blur matching the floating navigation bar).

## [0.0.72] - 2026-12-20

### 🐛 Bug Fixes
- **Direct accounts in search**: Hooked `RecentSearchDataSource` to stop Instagram from converting recent account entries into `Keyword` super-keyword entries (`ig_search_nullstate_recent_account_super_keyword`), so tapping a recent account in Recent search history opens the account profile directly instead of the search results page.

## [0.0.71] - 2026-12-20

### 🐛 Bug Fixes
- **Direct accounts in search**: Applied direct-account filtering to Recent search history as well (empty query now shows direct `@account` entries and hides keyword rows when accounts are present, while typing keeps the single top keyword row + direct accounts below).

## [0.0.70] - 2026-12-20

### ✨ Improvements
- **Glass refresh pill**:
  - Added a subtle `6dp` GPU blur (`RenderNode` + `RenderEffect`) to the dimmed backdrop tint while keeping the floating navigation bar cutout completely sharp and full bright.
  - Replaced `Window.setBackgroundBlurRadius` with `FrostedPillDrawable` (`20dp` GPU blur + `1.25x` saturation + frosted tint + top sheen + hairline rim) so the refresh pill matches the frosted glass look of HushGram's floating navigation bar.

## [0.0.69] - 2026-12-20

### ✨ Improvements
- **FRgram settings**: Added expandable detailed explanations (`Details ▾` / `Hide details ▴`) for every patch in FRgram settings, and included details in settings search.

## [0.0.68] - 2026-12-20

### 🐛 Bug Fixes
- **FRgram settings**: Removed the leftover `Keep Home feed position` entry from settings.
- **Direct accounts in search**: Preserved recent search history when the search query is empty so tapped direct accounts remain as direct accounts and tapped keywords remain as keywords in recent searches.

## [0.0.67] - 2026-12-20

### 🐛 Bug Fixes
- **Glass refresh pill**: Fixed the backdrop tint cutout around the floating navigation bar so the left and right edges of the nav bar are no longer darkened (`RefreshBackdropTintView` now reads HushGram `GlassTabBar`'s exact `shapes`/`rect` bounds and subtracts the `7dp` inner pill padding in the fallback).

## [0.0.66] - 2026-12-20

### ✨ Improvements
- **Direct accounts in search**: Updated `DirectSearchAccounts.reorder` to keep only the single top keyword search row (`🔍 <query>`) at index 0 and show only direct account results (`SearchItemModel`) below it, hiding all extra keyword suggestion rows.

## [0.0.65] - 2026-12-20

### 🐛 Bug Fixes
- **Direct accounts in search**: Disabled `enable_account_super_keywords` (`superKeywordFlag`) in both GraphQL (`TypeaheadSearchQuery`) and REST (`fbsearch/ig_typeahead/`, `fbsearch/keyword_typeahead/`) search requests so Instagram returns direct `@account` rows instead of `🔍✨` super-keyword preview rows, while keeping account results prioritized at the top.

## [0.0.64] - 2026-12-19

### ✨ New Patch
- **Direct accounts in search**: Added `DirectSearchAccounts` (`DirectSearchAccountsPatch.kt`) to place direct account / entity results (`SearchItemModel`) above keyword suggestions (`KeywordSearchModel`) in Instagram's search typeahead list, matching MyInsta's behavior so you can open profiles directly while searching instead of navigating to the search results page and switching to the Accounts tab.

## [0.0.63] - 2026-12-19

### 🧹 Cleanup
- **Fix Burn-in guard like heart**: Removed from the active patch bundle and FRgram settings (source preserved on disk).

## [0.0.62] - 2026-12-19

### 🐛 Bug Fixes & Updates
- **Fix Burn-in guard like heart**: Fixed `BurnInHeartFix` getting overwritten by HushGram's `BurnInGuard.DRAW` listener (which attaches later when dimming starts) by invoking HushGram's `BurnInGuard.lift(activeHeart)` directly and re-appending our `OnPreDrawListener` to the end of `ViewTreeObserver`.
- **Fix HushGram tab bar height**: Removed from the active patch bundle (source preserved on disk).

## [0.0.61] - 2026-12-19

### ✨ Improvements
- **Fix HushGram tab bar height**: Replaced the custom slider with direct support for HushGram's own `Settings.GLASS_TAB_BAR_HEIGHT` (`SLIM`, `COMPACT`, `STANDARD`, `TALL`, `EXTRA_TALL`), fixing `WRAP_CONTENT` / live updates on Instagram 459.
- **Glass refresh pill**: Replaced the refresh SVG icon with a checkmark (`✓`) drawn at the exact same `3.0 px` stroke thickness and round cap/join as the cancel (`✕`) icon.

## [0.0.60] - 2026-12-19

### ✨ New Patch & Updates
- **Fix HushGram tab bar height**: Added `TabBarHeightFix` (`TabBarHeightFixPatch.kt`) and `Tab Bar Height` dialog (`36–84 dp`, default `52 dp`) to enforce a consistent height on HushGram's Glass tab bar (`tab_bar`).
- **Fix HushGram Reels row buttons**: Locked `Vertical Offset` to `+12 dp` (`getVerticalOffsetDp`) and removed the `Reels Row Position` controls from FRgram settings.
- **Lock Reels sheets at half screen**: Removed from the active patch bundle (source preserved on disk).

## [0.0.59] - 2026-12-19

### 🐛 Bug Fixes
- **Fix HushGram Reels long-press buttons**: Suppressed the split-second flash of Instagram's pause and mute icons (`clips_pause_and_mute_component`, `clips_pause_button`, `clips_mute_button`) for `450ms` after releasing/dismissing the floating long-press buttons (`hidePauseMuteIcons`).

## [0.0.58] - 2026-12-19

### ✨ Improvements
- **Glass refresh pill**: Locked in `3.0 px` icon thickness and `+5 dp` cancel button horizontal offset as defaults, removed the `Refresh Pill Style` controls from settings, and made the Refresh button a circular icon-only button matching the Cancel button.

## [0.0.57] - 2026-12-19

### ✨ Improvements
- **Glass refresh pill**: Added **Refresh Icon-Text Gap** (`-4` to `16 dp`, default `6 dp`) slider to `GlassRefreshPillDialog` with live preview and persistence in `HushGramRowFix`.

## [0.0.56] - 2026-12-19

### ✨ Improvements
- **Glass refresh pill**: Locked in the requested pill defaults (`0 dp` width offset matching nav bar, `45 dp` height, `100%` text size, `28 dp` icon size, `+4 dp` horizontal button offset), removed the old size/position sliders, and added **Icon Thickness** (`1.2–4.5 px`, default `1.9 px`) and **Cancel Button Horizontal** (`-48` to `+16 dp`, default `0 dp`) sliders to `GlassRefreshPillDialog`.

## [0.0.55] - 2026-12-19

### ✨ New Patch
- **Fix Burn-in guard like heart**: Added `BurnInHeartFix` (`BurnInHeartFixPatch.kt`) so Instagram's double-tap `LikeActionView` heart animation stays at full brightness while HushGram's `BurnInGuard` dims Reels controls (when `dimHeart()` is off), lifting the dimmed ancestor to `1f` and keeping non-heart sibling controls dimmed at `0.25f` regardless of whether HushGram's `Change the like animation` patch is active.

## [0.0.54] - 2026-12-19

### ✨ Improvements
- **Glass refresh pill**: Matched the refresh (`Paint.Style.FILL`) and close `✕` (`1.9f * s`) icon stroke thickness to Instagram's floating nav bar icons, and added a **Buttons Horizontal** (`-48` to `+16 dp`) slider to `Refresh Pill Size` (`GlassRefreshPillDialog`) with live preview.

## [0.0.53] - 2026-12-19

### ✨ Improvements
- **Glass refresh pill**: Added **Text Size** (`60%–150%`, default `100%`) and **Icon Size** (`12–28 dp`, default `20 dp`) sliders to `Refresh Pill Size` (`GlassRefreshPillDialog`) with live preview scaling and persistence in `HushGramRowFix`.

## [0.0.52] - 2026-12-19

### 🐛 Bug Fixes
- **Lock Reels sheets at half screen**: Removed all height/`translationY` overrides so HushGram's sheet height is untouched, skipped Comments and Likes & Plays sheets (`isCommentOrLikesSheet`), and kept only content-scroll locking (`disableNested`/`restoreNested`) for Share, Save, and More sheets.
- **Fix HushGram Reels long-press buttons**: Dismisses the floating long-press menu (`overlay.performClick()`) when releasing in the same position without sliding onto any button.

## [0.0.51] - 2026-12-19

### 🐛 Bug Fixes
- **Lock Reels sheets at half screen**: Fixed the regression in `ReelsSheetLock` by restoring `bottom_sheet_container_view` (`findShownSheet`) as the primary Y-anchor via `getLocationInWindow` (`[20%, 85%]` of window height), disabling `isNestedScrollingEnabled()` across the entire `layout_container_bottom_sheet` hierarchy during upward swipes (covering Share, Save, and More sheets without breaking touch handling), and clamping the translated sheet ancestor so the small Reel stays visible on top across all sheets.

## [0.0.50] - 2026-12-19

### ✨ New Patch
- **Fix HushGram Reels long-press buttons**: Copies `MyInsta.apk`'s `reels_long_press_fanout_menu` interaction behavior onto HushGram's `LongPressButtons$Overlay` — smooth fan-out entrance animation, generous `48dp` radial nearest-button drag-to-highlight around disc centers, haptic ticks on option focus change, `1.24x` highlight scale with brightened disc & dimmed neighbors, `220ms` hover-to-open Speed choices while dragging, and deterministic release-to-select (or release-off-buttons to exit) without double-firing.

## [0.0.49] - 2026-12-19

### 🔄 Reworked
- **Lock Reels sheets at half screen**: Fully reworked `ReelsSheetLock` so Share, Save, and More sheets behave identically to Comments and Likes & Plays — targets the actual sliding sheet root inside `layout_container_bottom_sheet` (`findSlidingSheet`), blocks both nested scroll and parent touch interception (`requestDisallowInterceptTouchEvent`) when swiping up outside the drag handle, clamps `translationY` immediately after every touch event as well as in `OnPreDraw`, and uses stability-based settling across `[15%, 88%]` window height.

## [0.0.48] - 2026-12-19

### ✨ Improvements
- **Glass refresh pill**: Enlarged the refresh (`20dp`) and close (`18dp`) icons, unified button padding to `8dp` on all 4 sides (and matched the pill's outer button margin), and added a dimmed backdrop tint (`RefreshBackdropTintView`) that clips out the floating nav bar pill so only the refresh pill and nav bar remain at full brightness.

## [0.0.47] - 2026-12-19

### 🐛 Bug Fixes
- **Fix HushGram Reels row buttons**: Fixed the Reels option menu (`More`) button disappearing by keeping `More` and faded UFI buttons/wrappers inside `clips_ufi_component` visible at full alpha (`restoreMoreInColumn`), requesting layout when restored so `ReelButtonRow` never drops them, and clamping `fit` scaling to `MIN_FIT_SCALE`.

## [0.0.46] - 2026-12-19

### ✨ Improvements
- **Glass refresh pill**: Made both the refresh SVG icon (`Paint.Style.FILL_AND_STROKE`, `strokeWidth = 3.2f`) and close `✕` icon (`2.8f * s`) bold and thick.

## [0.0.45] - 2026-12-19

### 🐛 Bug Fixes
- **Lock Reels sheets at half screen**: Fixed `ReelsSheetLock` by tracking `sheet.getTop() + sheet.getTranslationY()` (handling sheets positioned via layout top or `translationY`), adding a direct `bottom_sheet_container_view` fallback lookup, and disabling nested scrolling (`setNestedScrollingEnabled(false)`) on inner `RecyclerView` / `AbsListView` / `ScrollView` content during upward swipes so only the list content scrolls while the sheet stays at half-screen unless the top handle is grabbed.

## [0.0.44] - 2026-12-19

### 🧹 Cleanup
- Removed **Keep Home feed position** and **Stabilize Reels seekbar** from the active patch bundle (source files preserved on disk).
- Removed the **Fixed height (no drop)** option from `HushGramRowFix`, `HushGramRowFixDialog`, and `FrgramSettings`.

## [0.0.43] - 2026-12-19

### 🐛 Bug Fixes
- **Keep Home feed position**: Fixed `findHomeList` so it always targets the actual Home `RecyclerView`/`ListView` (never the `refreshable_container` wrapper) and enforces `ensureStoriesBelowTopBar` whenever `curOffset <= 2`.
- **Stabilize Reels seekbar**: Fixed settled-page detection (`page.getLocationInWindow` vs `pagerTopInWindow` instead of `page.getTop()`, which is non-zero in `ViewPager2`/`RecyclerView`) and added `lastKnownSeekTy` fallback for incoming pages.
- **Fix HushGram Reels row buttons**: Applied the user's `Vertical Offset` slider (`offsetPx`) *after* the automatic seekbar-clearance clamp so `Reels Row Position` can freely adjust the row vertically.

## [0.0.42] - 2026-12-19

### ✨ Improvements
- **Glass refresh pill**: Replaced `RefreshIconDrawable`'s refresh arrow with the exact filled SVG path (`256x256` viewBox, `translate(161.9206, 1.4066) rotate(60) scale(2.06)`).

## [0.0.41] - 2026-12-19

### 🐛 Bug Fixes
- **Glass refresh pill**: Fixed the pill sitting too high above the floating nav bar by switching to `FLAG_LAYOUT_IN_SCREEN` + `Gravity.TOP` with `computeRefreshPillTopY` (`tab_bar` screen Y + `paddingTop` - pill height - `10 dp`), eliminating double-counted navigation bar insets and `tab_bar` padding.

## [0.0.40] - 2026-12-19

### ✨ New Features
- **Layout / Reels (`Lock Reels sheets at half screen`)**: Added a new Morphe patch ([ReelsSheetLockPatch.kt](patches/src/main/kotlin/app/frgram/patches/layout/ReelsSheetLockPatch.kt)) and **FRgram settings** toggle (**Reels → Sheets**) that keeps Reels comment, share, likes/plays, options, and save sheets at half-screen while scrolling their content, expanding only when grabbing and swiping up the top bar handle.

## [0.0.39] - 2026-12-19

### ✨ New Features
- **Feed (`Keep Home feed position`)**: Added a new Morphe patch ([KeepHomeFeedPatch.kt](patches/src/main/kotlin/app/frgram/patches/layout/KeepHomeFeedPatch.kt)) and **FRgram settings** toggle (**Feed → Home Feed**) that preserves the Home feed's vertical scroll offset when returning from other tabs/sections and prevents the Story tray from sliding under the blurred top bar (`ensureStoriesBelowTopBar`).

## [0.0.38] - 2026-12-19

### 🐛 Bug Fixes
- **Fix HushGram Reels row buttons**: Prevented action buttons and counts from overlapping the seekbar duration label (`0:04 / 0:08`) when a Reel has no song line (clamped `targetTop + newRowH` at `20 dp` above `SeekBar`, and updated `Fixed height (no drop)` to preserve `observedMaxUnderLineDp` across song+time vs time-only Reels).
- **Glass refresh pill**: Fixed the circular refresh arrow geometry in `RefreshIconDrawable` and added a frosted glass look matching the floating nav bar (`Window.setBackgroundBlurRadius` on Android 12+ with translucent gradient sheen & rim).

## [0.0.37] - 2026-12-19

### ✨ Improvements
- **Glass refresh pill**: Matched the default pill width to the floating nav bar's exact inner pill width (`computeNavBarPillWidthPx`) and added **Refresh Pill Size** (`GlassRefreshPillDialog`) under **Feed → Refresh Popup** with **Pill Width Offset** (`-80 dp` to `+80 dp`) and **Pill Height** (`40 dp` to `84 dp`) sliders and a live preview alongside the real floating nav bar proportions.

## [0.0.36] - 2026-12-19

### ✨ Improvements
- **Modularized Patches & Settings**: Split all features into separate Morphe patches and matching Instagram Settings categories/toggles:
  - **Settings**: `FRgram settings`
  - **Layout / Reels**: `Fix HushGram Reels row buttons` (`Reels row fix`, `Fixed height (no drop)`, `Reels Row Position`) and `Stabilize Reels seekbar`
  - **Layout / Stories**: `Minimal Story reply bar`
  - **Layout / Feed**: `Glass refresh pill`

## [0.0.35] - 2026-12-19

### 🐛 Bug Fixes
- **Fix HushGram Reels row buttons**: Fixed the Reels bottom section glitching and showing duplicate names/buttons by removing the `band.scrollTo` override from `stabilizeSeekBar` and instead only holding the seekbar holder's settled `translationY` while a page is actively scrolling.

## [0.0.34] - 2026-12-19

### ✨ New Features
- **Feed / Refresh Popup (`Glass refresh pill`)**: Restyles HushGram's `"Refresh this list?"` confirmation dialog into a floating translucent glass pill positioned right above the bottom navigation bar (`tab_bar`) with no background dim, a circular `✕` dismiss button, and a `↻ Refresh` pill button. Toggleable in **FRgram settings**.

## [0.0.33] - 2026-12-19

### ✨ Improvements
- **FRgram Settings**: Restored the full-screen, HushGram-style modern settings UI (`FrgramSettings`) with search, category chips (**Reels**, **Stories**), sub-categories (**Row Buttons**, **Reply Bar**), and tinted vector row icons (lock, sliders, and the custom Story message icon).

## [0.0.32] - 2026-12-19

### ✨ New Features
- **Minimal Story reply bar**: Added a **Minimal Story reply bar** toggle in the FRgram settings dialog (`HushGramRowFixDialog`) that removes the pill outline/background on Stories (`message_composer_container`), adds the custom 24x24 rounded-square message SVG icon (`22dp` matching Like & Share), enlarges `"Send message"` text by `1.3x` at `60%` opacity (`0x99FFFFFF`), and aligns it on the same vertical midline as Like & Share (restoring automatically when typing or toggled off).

## [0.0.31] - 2026-12-19

### 🐛 Bug Fixes
- **Fix HushGram Reels row buttons**: Fixed the Reels seekbar jumping while scrolling vertically by computing `ReelSeekRoom`'s lift from the seekbar's resting position inside `page` relative to `clips_viewer_view_pager` (rather than `getLocationInWindow` mid-scroll) and keeping the seekbar holder and `clips_media_info_component` band steady on every frame.

## [0.0.30] - 2026-12-19

### ✨ New Features
- **Fix HushGram Reels row buttons**: Added a **Fixed height (no drop)** switch to the **Reels Row Position** screen. When enabled, the button row stays at the under-name line height on all Reels instead of dropping down on Reels that have nothing under the username.

## [0.0.29] - 2026-12-19

### ✨ New Features
- **Fix HushGram Reels row buttons**: Added **Button Gap** (`-6 dp` to `+20 dp`, default `4 dp`) and **Count Gap** (`-10 dp` to `+20 dp`, default `0 dp`) sliders with `-1` / `+1` step buttons to the **Reels Row Position** dialog, updating both the 9:16 real skeleton preview and HushGram's live Reels button row.

## [0.0.28] - 2026-12-19

### 🐛 Bug Fixes
- **Fix HushGram Reels row buttons**: Prevented the menu (`More`) button in HushGram's `ReelButtonRow` from disappearing after a few seconds by keeping `ReelButtonRow$Button` stand-ins visible at `clips_ufi_component`'s effective alpha (`colAlpha`) whenever the column itself is not dimmed by Clear mode or Burn-in guard.

## [0.0.27] - 2026-12-19

### ✨ New Features
- **Fix HushGram Reels row buttons**: Added a **Reels Row Position** screen (accessible from the pinned **FRgram settings** row in Instagram Settings) with a real 9:16 Reels skeleton preview and a `-40 dp` to `+40 dp` vertical offset slider (`-1` / `+1` fine steps + `Reset` + `Save`) to move the button row vertically in real time.

## [0.0.26] - 2026-12-19

### ✨ New Features
- **Fix HushGram Reels row buttons**: Scrapped previous FRgram patches from the active bundle (all existing files preserved on disk) and added a focused patch that lowers HushGram's `ReelButtonRow` stand-in buttons so they align on the same line as the author's `@username` instead of sitting too high.

## [0.0.25] - 2026-12-19

### ✨ New Features
- **Layout / Reels (`Layout / Reels`)**: Added **Copy Reels UI params** and **Paste Reels UI params** (JSON export/import via clipboard or text input) in both **FRgram Settings** and the **Reels Layout Editor** top bar, including `enabled`, `countGapDp`, and every element's position, size, opacity, and visibility.

## [0.0.24] - 2026-12-19

### ✨ New Features
- **Layout / Reels (`Layout / Reels`)**: Added an **On/Off** toggle for **Reels UI elements** both in FRgram Settings and as a `UI: ON` / `UI: OFF` pill in the Reels Layout Editor top bar. Turning it off disables FRgram's custom Reels overlay live (no restart needed) so HushGram's Reels UI settings apply.

## [0.0.23] - 2026-12-19

### ✨ Improvements
- **Layout / Reels (`Layout / Reels`)**: Mirrored `effectiveAlpha(target, root)` across all `StandIn` elements (top bar, author, extras, and action buttons) so HushGram's **Burn-in guard** dims and restores every customized Reels element in sync.

## [0.0.22] - 2026-12-19

### ✨ Improvements
- **Layout / Reels (`Layout / Reels`)**: Made the Reels overlay reactive to HushGram patches: tracks `tab_bar` auto-hide (`visibility` and `translationY`) so action buttons, `@username`, `Audio / Info`, `Followed by`, and `Caption` glide down smoothly when the navbar hides, mirrors `clips_viewer_action_bar` cutout translation, and respects `View.GONE` set by other patches.

## [0.0.21] - 2026-12-19

### ✨ New Features
- **Layout / Reels (`Layout / Reels`)**: Added a global **Count Gap** slider (`-10dp` to `+20dp`) in the **Reels Layout Editor** Style tab to adjust the spacing between all Reels action icons and their counts at once.

## [0.0.20] - 2026-12-19

### 🐛 Bug Fixes
- **Layout / Reels (`Layout / Reels`)**: Fixed **Followed by** and **Search pill** hiding by dynamically resolving `TextContent`'s obfuscated `List` getter, reading `AccessibilityNodeInfo` text/contentDescription, and scanning extras leaf-first so exact rows/pills are bound.

## [0.0.19] - 2026-12-19

### 🐛 Bug Fixes
- **Layout / Reels (`Layout / Reels`)**: Fixed the `More` (`⋮`) menu button disappearing/reappearing during UFI fade animations by keeping buttons collected regardless of transient `alpha == 0`.
- **Layout / Reels (`Layout / Reels`)**: Fixed action buttons without counts dropping lower than buttons with counts by anchoring `StandIn` vertical center (`y` and `pivotY`) to the icon height rather than `icon + count` height.

## [0.0.18] - 2026-12-19

### ✨ Improvements
- **Layout / Reels (`Layout / Reels`)**: Modernized the **Reels Layout Editor** controls with an **Undo** stack, a horizontal **element selector chip strip** (easy 1-tap selection of hidden or overlapping items), a tabbed **Style** (`Size`/`Opacity` with live `%` readouts) & **Move** (`1px`/`5px`/`10px` step toggle, `Center H`, and D-pad arrows) inspector.

## [0.0.17] - 2026-12-19

### 🐛 Bug Fixes
- **Layout / Reels (`Layout / Reels`)**: Fixed **Followed by** and **Search pill** detection by raising the view-tree scan depth to `18`, reading Litho `ComponentHost.getTextContent()` text items, and detecting clickable in-stream search pills positioned above `clips_author_info_component`.

## [0.0.16] - 2026-12-19

### ✨ Improvements
- **Layout / Reels (`Layout / Reels`)**: Left-anchored author elements (`@username`, `Audio / Info`, `Followed by`, `Caption`) now clamp inside the screen edges and automatically scale down when long so they never go off-screen or overlap `Follow` or right-side action buttons.

## [0.0.15] - 2026-12-19

### 🐛 Bug Fixes
- **Layout / Reels (`Layout / Reels`)**: Left-anchored `@username`, `Audio / Info` (line under name), `Followed by`, and `Caption` in both the Layout Editor preview and runtime `StandIn` overlay so varying text lengths stay aligned identically on both screens, and sorted `clips_author_info_component` children top-to-bottom when selecting `NAME_LINE`.

## [0.0.14] - 2026-12-19

### 🔧 Changes
- Restored **FRgram settings** (`frgramSettingsPatch`, `default = true`, `category("Settings")`) in Morphe Patcher's patch list, matching HushGram's setup.

## [0.0.13] - 2026-12-19

### ✨ New Features & Fixes
- **Layout / Reels (`Layout / Reels`)**: Added **Followed by** (`clips_follow_prompt_followed_by_others_you_know`, `clips_follow_prompt_mutuals`, `clips_follow_prompt_redesign_content`) to the Reels Layout Editor and overlay.
- **Layout / Reels (`Layout / Reels`)**: Fixed **Audio / Info** (line under name) to match single-line Litho `ComponentHost`s (`<= 32dp`) below `@username`, and improved **Search pill** detection via child text hints and in-stream pill bounds.

## [0.0.12] - 2026-12-19

### 🔧 Changes
- Removed **Move Reels author row to top** (`ReelsAuthorRowToTopPatch` and `ReelsLayout.java`) — author/caption positioning is now handled directly by the Reels Layout Editor.
- Made **FRgram settings** an internal default-on dependency patch (`name = null`) so it is hidden from the Morphe Patcher patch list while still automatically applied whenever FRgram patches are installed.

## [0.0.11] - 2026-12-19

### 🐛 Bug Fixes
- **Settings & Layout Editor**: Applied `WindowInsets` (`systemBars` + `displayCutout`) padding to both `FrgramSettings` and `ReelsLayoutEditor` dialogs so content no longer goes behind the status bar or gesture navigation bar on Android 15+.

## [0.0.10] - 2026-12-19

### 🐛 Bug Fixes
- **Layout / Reels (`Layout / Reels`)**: Fixed blank Reels screen regression from `0.0.9` by removing `setAlpha(0f)` on hidden original views (which caused `StandIn` draws and matched containers to vanish), guarding against binding full-screen/large containers, and throttling deferred view scans to every `250ms`.

## [0.0.9] - 2026-12-19

### 🐛 Bug Fixes
- **Layout / Reels (`Layout / Reels`)**: Fixed `Follow`, `Story ring` (avatar siblings + container), and `Caption` (`clips_caption_component`) by re-checking deferred-layout views on every `PreDraw` tick, adding exact Follow resource IDs + geometric fallback beside `@username`, and enforcing both `View.INVISIBLE` and `alpha = 0f` on hidden views.

## [0.0.8] - 2026-12-19

### ✨ New Features
- **Layout / Reels (`Layout / Reels`)**: Added **Activity bubbles** (`clips_follow_prompt_social_context_view`, `clips_viewer_blend_social_context_pill`, `clips_reactions_overlay`, `clips_viewer_emoji_reaction_bar`), **Search pill** (`clips_viewer_high_intent_discovery_header_entrypoint`, `clips_viewer_pill`), **Reply bar** (`clips_reply_bar_pill`), and **Sponsored** (`clips_sponsored_label`) to the Reels Layout Editor and runtime overlay.

## [0.0.7] - 2026-12-19

### 🐛 Bug Fixes
- **Layout / Reels (`Layout / Reels`)**: Fixed Reels top bar (`clips_viewer_action_bar`, `clips_viewer_camera_button`, `clips_viewer_action_bar_title_container`, `Friends`), `clips_caption_component`, `Follow`, `PFP` + story ring, and `clips_viewer_below_profile_pic_subtitle_text` / `clips_viewer_subtitle_text` (line under name) being reset to visible by Litho re-binds and missing non-`TextView` `ComponentHost` nodes.

## [0.0.6] - 2026-12-19

### ✨ New Features
- **Layout / Reels (`Layout / Reels`)**: Added 1px directional arrow nudge controls (`◀`, `▲`, `▼`, `▶`) to the **Reels Layout Editor** inspector — tap for 1px precision movement, or long-press for fast continuous movement.

## [0.0.5] - 2026-12-19

### 🐛 Bug Fixes & Improvements
- **Layout / Reels (`Layout / Reels`)**: Fixed action button count labels overlapping icons by pairing each button with its count view in a single stand-in.
- **Layout / Reels (`Layout / Reels`)**: Fixed hiding/moving for the Reels top bar (`Create`, `Reels`, `Friends`), `Follow` button, `PFP` + Story ring container, and the line under the author name.
- **Layout / Reels (`Layout / Reels`)**: Added the `Repost` button to the Reels layout editor and overlay, and reworked the live preview to match Instagram's real Reels UI.

## [0.0.4] - 2026-12-19

### ✨ New Features
- **Settings (`Settings`)**: Redesigned **FRgram settings** as a full-screen, HushGram-style modern UI with a pure-black/light-adaptive theme, top back bar, `FRgram` header, live search bar, category filter chips, rounded cards with modern `Switch` toggles, and a bottom **Restart now** bar.

## [0.0.3] - 2026-12-19

### ✨ New Features
- **Layout / Reels (`Layout / Reels`)**: Upgraded the Reels layout editor with a centered 9:16 live preview canvas and outer controls, added top bar (`Reels` heading, `Friends`, `Create`) and author elements (`PFP`, `@username`, `Follow`, `Audio / Info`, `Caption`), and added PicsArt-style magnetic snapping & alignment guide lines (`Snap: ON/OFF`).

## [0.0.2] - 2026-12-19

### ✨ New Features
- **Layout / Reels (`Layout / Reels`)**: Added **Reels button layout editor** (`ReelsButtonLayoutPatch`) with a PUBG-style full-screen live preview editor in **FRgram settings** to drag, resize, adjust opacity, hide/show, and apply presets to Reels action buttons (`Like`, `Comment`, `Share`, `Save`, `More`, `Audio`).

## [0.0.1] - 2026-12-19

### ✨ New Features
- **Settings (`Settings`)**: Added **FRgram settings** row at the top of Instagram's **Settings and activity** screen (`FrgramSettingsPatch`), opening an in-app settings dialog without adding a launcher icon.
- **Layout / Reels (`Layout / Reels`)**: Added **Move Reels author row to top** (`ReelsAuthorRowToTopPatch`) for Instagram `459.0.0.47.68`, moving the Reels author row (profile picture, username, Follow) to the top.
- **Settings UI**: Grouped switches in the in-app **FRgram settings** dialog by category and sub-category (`Layout` → `Reels`) and categorized patches in Morphe Patcher.
