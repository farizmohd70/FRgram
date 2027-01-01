package app.frgram.extension.instagram;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.AbsSeekBar;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.WeakHashMap;

/**
 * Fixes HushGram's Feed seekbar toggle button position and size, and styles the
 * Feed Tag button, Mute/Unmute button, Seekbar toggle, Seekbar track, and Reels
 * Play/Pause & Mute/Unmute buttons to match the active FRgram menu theme.
 */
public final class FeedSeekbarFix {

    private static final String PREFS_FILE = "frgram_row_fix";
    private static final String KEY_ENABLED = "feed_seekbar_fix";
    private static final String TOGGLE_CLASS = "app.hushgram.extension.instagram.feed.FeedSeekBar$Toggle";

    private static volatile boolean callbacksInstalled;
    private static volatile Context appContext;
    private static volatile Boolean cachedEnabled;
    private static int cachedPagerId = -1;
    private static int cachedSheetId = -1;
    private static long lastScanMs;
    private static boolean toggleBarShownResolved;
    private static Method toggleBarShownMethod;
    private static final int[] ROOT_LOC = new int[2];
    private static final List<WeakReference<View>> activeToggles = new ArrayList<>(4);
    private static final List<View> togglesBuf = new ArrayList<>(4);
    private static final List<View> tagBuf = new ArrayList<>(2);
    private static final List<View> muteBuf = new ArrayList<>(2);
    private static final List<View> bubbleBuf = new ArrayList<>(6);
    private static final List<View> extraThemedBuf = new ArrayList<>(8);
    private static final WeakHashMap<View, Boolean> adjustedRows = new WeakHashMap<>();
    private static final WeakHashMap<View, String> themedViews = new WeakHashMap<>();
    private static final WeakHashMap<Activity, ViewTreeObserver.OnPreDrawListener> watchers =
            new WeakHashMap<>();

    private FeedSeekbarFix() {}

    public static void ensureInstalled(Context context) {
        if (context == null) return;
        appContext = context.getApplicationContext();
        if (callbacksInstalled) return;
        Context app = appContext;
        if (!(app instanceof Application)) return;
        callbacksInstalled = true;
        ((Application) app).registerActivityLifecycleCallbacks(
                new Application.ActivityLifecycleCallbacks() {
                    @Override public void onActivityCreated(Activity a, Bundle b) { attach(a); }
                    @Override public void onActivityStarted(Activity a) { attach(a); }
                    @Override public void onActivityResumed(Activity a) { attach(a); }
                    @Override public void onActivityPaused(Activity a) {}
                    @Override public void onActivityStopped(Activity a) {}
                    @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
                    @Override public void onActivityDestroyed(Activity a) { detach(a); }
                });
        if (context instanceof Activity) {
            attach((Activity) context);
        }
    }

    public static boolean isEnabled(Context context) {
        Boolean val = cachedEnabled;
        if (val != null) return val;
        Context c = context != null ? context : appContext;
        if (c == null) return true;
        boolean enabled = c.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, true);
        cachedEnabled = enabled;
        return enabled;
    }

    public static void setEnabled(Context context, boolean enabled) {
        cachedEnabled = enabled;
        Context c = context != null ? context : appContext;
        if (c == null) return;
        c.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, enabled)
                .apply();
    }

    private static void attach(final Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        if (watchers.containsKey(activity)) return;
        try {
            View decor = activity.getWindow().getDecorView();
            ViewTreeObserver.OnPreDrawListener listener = () -> {
                if (isEnabled(activity) && !activity.isFinishing() && !activity.isDestroyed()) {
                    applyFix(activity, decor);
                }
                return true;
            };
            decor.getViewTreeObserver().addOnPreDrawListener(listener);
            watchers.put(activity, listener);
        } catch (Throwable ignored) {}
    }

    private static void detach(Activity activity) {
        if (activity == null) return;
        ViewTreeObserver.OnPreDrawListener l = watchers.remove(activity);
        if (l == null) return;
        try {
            activity.getWindow().getDecorView().getViewTreeObserver().removeOnPreDrawListener(l);
        } catch (Throwable ignored) {}
    }

    private static void ensureIds(Activity activity) {
        if (cachedPagerId < 0) {
            cachedPagerId = activity.getResources().getIdentifier(
                    "clips_viewer_view_pager", "id", activity.getPackageName());
        }
        if (cachedSheetId < 0) {
            cachedSheetId = activity.getResources().getIdentifier(
                    "layout_container_bottom_sheet", "id", activity.getPackageName());
        }
    }

    private static void applyFix(Activity activity, View root) {
        if (root == null) return;
        long now = SystemClock.uptimeMillis();
        if (now - lastScanMs >= 200L) {
            lastScanMs = now;
            ensureIds(activity);
            View content = activity.findViewById(android.R.id.content);
            View scanRoot = content != null ? content : root;
            togglesBuf.clear();
            findToggles(scanRoot, togglesBuf, 0);
            activeToggles.clear();
            for (int i = 0; i < togglesBuf.size(); i++) {
                activeToggles.add(new WeakReference<>(togglesBuf.get(i)));
            }
            themeStandaloneMediaControls(activity, scanRoot);
        }
        // Update known visible toggles every frame (<0.05ms, zero allocations) so HushGram's
        // FeedSeekBar ticker never overrides position/scale between discovery scans.
        for (int i = activeToggles.size() - 1; i >= 0; i--) {
            View toggle = activeToggles.get(i).get();
            if (toggle == null || !toggle.isAttachedToWindow() || !toggle.isShown()
                    || !(toggle.getParent() instanceof ViewGroup)) {
                activeToggles.remove(i);
                continue;
            }
            fixFeedFrame(activity, (ViewGroup) toggle.getParent(), toggle);
        }
    }

    private static void findToggles(View v, List<View> out, int depth) {
        if (depth > 32 || v == null || v.getVisibility() != View.VISIBLE) return;
        int id = v.getId();
        if (id != View.NO_ID && (id == cachedPagerId || id == cachedSheetId)) {
            return;
        }
        if (TOGGLE_CLASS.equals(v.getClass().getName()) && v.isShown()) {
            out.add(v);
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                findToggles(g.getChildAt(i), out, depth + 1);
            }
        }
    }

    private static ViewGroup mediaRoot(ViewGroup frame) {
        ViewGroup root = frame;
        int fw = frame.getWidth();
        int fh = frame.getHeight();
        float d = frame.getResources().getDisplayMetrics().density;
        int maxExtraH = Math.round(120f * d);
        for (int up = 0; up < 8; up++) {
            ViewParent p = root.getParent();
            if (!(p instanceof ViewGroup)) break;
            ViewGroup pg = (ViewGroup) p;
            String cn = pg.getClass().getName();
            if (cn.contains("RecyclerView") || cn.contains("ListView")
                    || cn.contains("ScrollView") || cn.contains("ViewPager")) {
                break;
            }
            if (pg.canScrollVertically(1) || pg.canScrollVertically(-1)) break;
            if (Math.abs(pg.getWidth() - fw) > 4) break;
            if (pg.getHeight() > fh + maxExtraH) break;
            root = pg;
        }
        return root;
    }

    private static void fixFeedFrame(Activity activity, ViewGroup frame, View toggle) {
        int fw = frame.getWidth();
        int fh = frame.getHeight();
        if (fw <= 0 || fh <= 0) return;

        ViewGroup scanRoot = mediaRoot(frame);
        int rw = scanRoot.getWidth();
        int rh = scanRoot.getHeight();
        int[] rootLoc = ROOT_LOC;
        scanRoot.getLocationInWindow(rootLoc);

        float d = frame.getResources().getDisplayMetrics().density;
        View seekBar = null;
        for (int i = 0; i < frame.getChildCount(); i++) {
            View c = frame.getChildAt(i);
            if (c == toggle || c.getVisibility() != View.VISIBLE) continue;
            String cn = c.getClass().getName();
            if (cn.contains("SeekBar") && c.getWidth() > fw * 0.4f) {
                seekBar = c;
                break;
            }
        }

        // 1. Locate tag button (bottom-left) and mute button (bottom-right) anywhere inside scanRoot.
        tagBuf.clear();
        muteBuf.clear();
        findSpecialButtons(activity, scanRoot, toggle, seekBar, rootLoc, rw, rh,
                tagBuf, muteBuf, 0);

        View tagBtn = null;
        int bestTagBottom = -1;
        for (int i = 0; i < tagBuf.size(); i++) {
            View c = tagBuf.get(i);
            int[] wb = winBounds(c, rootLoc);
            if (wb[1] + wb[3] > bestTagBottom) {
                bestTagBottom = wb[1] + wb[3];
                tagBtn = c;
            }
        }

        View muteBtn = null;
        int bestMuteBottom = -1;
        for (int i = 0; i < muteBuf.size(); i++) {
            View c = muteBuf.get(i);
            int[] wb = winBounds(c, rootLoc);
            if (wb[1] + wb[3] > bestMuteBottom) {
                bestMuteBottom = wb[1] + wb[3];
                muteBtn = c;
            }
        }

        // 2. Collect all activity/repost bubble units (including heart/repost badge icons)
        //    on the bottom-left side, excluding tagBtn, muteBtn, toggle, and seekBar.
        bubbleBuf.clear();
        List<View> bubbles = bubbleBuf;
        collectBubbleUnits(scanRoot, toggle, seekBar, tagBtn, muteBtn,
                rootLoc, rw, rh, d, bubbles, 0);

        // 3. Measure the exact dark circle drawn by tag/mute button (never a padded icon child).
        int[] tagVb = tagBtn != null ? circleBoundsFor(tagBtn, rootLoc, d) : null;
        int[] muteVb = muteBtn != null ? circleBoundsFor(muteBtn, rootLoc, d) : null;

        // 3b. When HushGram's seekbar is visible, lower the lifted tag/mute button rows so the
        //     gap between the button bottoms and the seekbar track equals the gap below the track.
        if (seekBar != null && seekBar.getVisibility() == View.VISIBLE && seekBar.getHeight() > 0) {
            int[] sb = winBounds(seekBar, rootLoc);
            int trackH = Math.round(4f * d);
            try {
                android.graphics.drawable.Drawable pd = seekBar instanceof android.widget.AbsSeekBar
                        ? ((android.widget.AbsSeekBar) seekBar).getProgressDrawable() : null;
                if (pd != null) {
                    android.graphics.Rect b = pd.getBounds();
                    if (b != null && b.height() > 0 && b.height() < sb[3]) {
                        trackH = b.height();
                    }
                }
            } catch (Throwable ignored) {}
            int trackMidY = sb[1] + sb[3] / 2;
            int trackTop = trackMidY - trackH / 2;
            int trackBottom = trackMidY + (trackH - trackH / 2);
            int gapBelow = Math.max(Math.round(4f * d), rh - trackBottom);
            int desiredRowBottom = trackTop - gapBelow;

            int curRowBottom = Integer.MIN_VALUE;
            if (tagVb != null) curRowBottom = Math.max(curRowBottom, tagVb[1] + tagVb[3]);
            if (muteVb != null) curRowBottom = Math.max(curRowBottom, muteVb[1] + muteVb[3]);

            if (curRowBottom > Integer.MIN_VALUE && desiredRowBottom > curRowBottom) {
                float shiftDown = desiredRowBottom - curRowBottom;
                boolean moved = false;
                View tagRow = findLiftedAncestor(tagBtn, scanRoot);
                View muteRow = findLiftedAncestor(muteBtn, scanRoot);
                if (tagRow != null) {
                    float nextTy = Math.min(0f, tagRow.getTranslationY() + shiftDown);
                    if (Math.abs(nextTy - tagRow.getTranslationY()) > 0.5f) {
                        adjustedRows.put(tagRow, Boolean.TRUE);
                        tagRow.setTranslationY(nextTy);
                        moved = true;
                    }
                }
                if (muteRow != null && muteRow != tagRow) {
                    float nextTy = Math.min(0f, muteRow.getTranslationY() + shiftDown);
                    if (Math.abs(nextTy - muteRow.getTranslationY()) > 0.5f) {
                        adjustedRows.put(muteRow, Boolean.TRUE);
                        muteRow.setTranslationY(nextTy);
                        moved = true;
                    }
                }
                if (moved) {
                    if (tagBtn != null) tagVb = circleBoundsFor(tagBtn, rootLoc, d);
                    if (muteBtn != null) muteVb = circleBoundsFor(muteBtn, rootLoc, d);
                }
            }
        } else if (!adjustedRows.isEmpty()) {
            // HushGram only restores a row when translationY == original - liftedBy; since we
            // lowered it while the seekbar was on, we restore it to 0f when toggled back off.
            boolean restored = false;
            List<View> toRemove = null;
            for (View row : adjustedRows.keySet()) {
                if (row == null || !row.isAttachedToWindow()) {
                    if (toRemove == null) toRemove = new ArrayList<>(4);
                    toRemove.add(row);
                    continue;
                }
                if (containsView(scanRoot, row)) {
                    if (Math.abs(row.getTranslationY()) > 0.5f) {
                        row.setTranslationY(0f);
                        restored = true;
                    }
                    if (toRemove == null) toRemove = new ArrayList<>(4);
                    toRemove.add(row);
                }
            }
            if (toRemove != null) {
                for (int i = 0; i < toRemove.size(); i++) {
                    adjustedRows.remove(toRemove.get(i));
                }
            }
            if (restored) {
                if (tagBtn != null) tagVb = circleBoundsFor(tagBtn, rootLoc, d);
                if (muteBtn != null) muteVb = circleBoundsFor(muteBtn, rootLoc, d);
            }
        }

        int targetSize = Math.round(28f * d);
        if (tagVb != null && tagVb[2] > 0 && tagVb[3] > 0) {
            targetSize = Math.min(tagVb[2], tagVb[3]);
        } else if (muteVb != null && muteVb[2] > 0 && muteVb[3] > 0) {
            targetSize = Math.min(muteVb[2], muteVb[3]);
        }
        targetSize = Math.max(Math.round(18f * d), Math.min(Math.round(40f * d), targetSize));

        int baseW = toggle.getWidth();
        int baseH = toggle.getHeight();
        if (baseW > 0 && baseH > 0) {
            float scale = (float) targetSize / (float) Math.min(baseW, baseH);
            toggle.setPivotX(baseW * 0.5f);
            toggle.setPivotY(baseH * 0.5f);
            if (Math.abs(toggle.getScaleX() - scale) > 0.005f) {
                toggle.setScaleX(scale);
            }
            if (Math.abs(toggle.getScaleY() - scale) > 0.005f) {
                toggle.setScaleY(scale);
            }
        }

        // 4. Position toggle on the exact same vertical center line as tag/mute button:
        //    - If tagBtn is present: directly to its right with a 6dp gap, same center Y.
        //    - If no tagBtn: docked bottom-left mirrored from muteBtn's edge inset, same center Y.
        int gap = Math.round(6f * d);
        int edgePad = Math.round(14f * d);
        int targetLeft;
        float targetCy;

        if (tagVb != null) {
            targetLeft = tagVb[0] + tagVb[2] + gap;
            targetCy = tagVb[1] + tagVb[3] * 0.5f;
        } else if (muteVb != null) {
            targetLeft = Math.max(edgePad, rw - (muteVb[0] + muteVb[2]));
            targetCy = muteVb[1] + muteVb[3] * 0.5f;
        } else {
            targetLeft = edgePad;
            int barH = seekBar != null ? seekBar.getHeight() : 0;
            int targetBottom = rh - (barH > 0 ? barH + Math.round(6f * d) : edgePad);
            targetCy = targetBottom - targetSize * 0.5f;
        }
        int targetTop = Math.max(0, Math.round(targetCy - targetSize * 0.5f));
        targetCy = targetTop + targetSize * 0.5f;

        // Compute exact screen-space delta via getLocationInWindow so scaling/pivots/parent
        // transforms can never push the seekbar button off the mute button's horizontal line.
        int[] toggleLoc = new int[2];
        toggle.getLocationInWindow(toggleLoc);
        float curVisualLeft = toggleLoc[0] - rootLoc[0];
        float curVisualTop = toggleLoc[1] - rootLoc[1];
        float curVisualH = baseH > 0 ? baseH * toggle.getScaleY() : targetSize;
        float curVisualCy = curVisualTop + curVisualH * 0.5f;

        float dx = targetLeft - curVisualLeft;
        float dy = targetCy - curVisualCy;
        if (Math.abs(dx) > 0.5f) {
            toggle.setTranslationX(toggle.getTranslationX() + dx);
        }
        if (Math.abs(dy) > 0.5f) {
            toggle.setTranslationY(toggle.getTranslationY() + dy);
        }

        // 5. Lift the entire activity bubble cluster (avatar + heart/repost icon + note) together
        //    above the tag + seekbar row so everything moves up uniformly when seekbar toggles on.
        if (!bubbles.isEmpty()) {
            int rowTop = targetTop;
            if (tagVb != null) {
                rowTop = Math.min(rowTop, tagVb[1]);
            }
            if (muteVb != null) {
                rowTop = Math.min(rowTop, muteVb[1]);
            }
            int clusterBaseBottom = Integer.MIN_VALUE;
            for (View bubble : bubbles) {
                int[] br = winBounds(bubble, rootLoc);
                int baseBottom = br[1] + br[3] - Math.round(bubble.getTranslationY());
                if (baseBottom > clusterBaseBottom) {
                    clusterBaseBottom = baseBottom;
                }
            }
            if (clusterBaseBottom > Integer.MIN_VALUE) {
                int bubbleGap = Math.round(8f * d);
                int desiredBottom = rowTop - bubbleGap;
                float neededTy = Math.min(0f, desiredBottom - clusterBaseBottom);
                for (View bubble : bubbles) {
                    if (Math.abs(bubble.getTranslationY() - neededTy) > 0.5f) {
                        bubble.setTranslationY(neededTy);
                    }
                }
            }
        }

        // 6. Theme Tag, Mute/Unmute, Seekbar toggle, and Seekbar with the FRgram menu theme.
        applyMenuThemeToControls(activity, tagBtn, muteBtn, toggle, seekBar, d);
    }

    private static void applyMenuThemeToControls(Activity activity, View tagBtn, View muteBtn,
                                                 View toggle, View seekBar, float d) {
        try {
            boolean dark = FrostedGlassMenus.resolveDarkFrost(activity, true);
            boolean solid = FrostedGlassMenus.isSolidTheme(activity);
            boolean amoled = FrostedGlassMenus.isAmoledTheme(activity);
            int accent = IosLikeAnimation.resolveHushGramAccentColor(activity);
            String themeTag = (dark ? "D" : "L") + ":" + (solid ? "S" : "F")
                    + ":" + (amoled ? "A" : "N") + ":" + Integer.toHexString(accent);

            int bgFill = resolveMenuBgFill(activity, dark, solid);
            int strokeColor = resolveMenuStroke(dark, solid);
            int iconColor = resolveMenuIconColor(dark, solid);

            if (tagBtn != null) {
                styleCircleControl(findCircleBackgroundView(tagBtn, d), tagBtn, bgFill, strokeColor, iconColor, themeTag, d);
            }
            if (muteBtn != null) {
                styleCircleControl(findCircleBackgroundView(muteBtn, d), muteBtn, bgFill, strokeColor, iconColor, themeTag, d);
            }
            if (toggle != null) {
                styleSeekbarToggle(toggle, bgFill, strokeColor, iconColor, accent, themeTag, d);
            }
            if (seekBar instanceof AbsSeekBar) {
                styleSeekBar((AbsSeekBar) seekBar, dark, accent, themeTag);
            }
        } catch (Throwable ignored) {}
    }

    private static int resolveMenuBgFill(Activity activity, boolean dark, boolean solid) {
        if (solid) return FrostedGlassMenus.resolveSolidColor(activity, dark);
        return dark ? 0xB81D232B : 0xD4F4F6FA;
    }

    private static int resolveMenuStroke(boolean dark, boolean solid) {
        if (solid) return dark ? 0x3DFFFFFF : 0x29000000;
        return dark ? 0x59FFFFFF : 0x80FFFFFF;
    }

    private static int resolveMenuIconColor(boolean dark, boolean solid) {
        if (solid) return dark ? 0xFFFFFFFF : 0xFF14171A;
        return dark ? 0xFFFFFFFF : 0xFF111418;
    }

    private static void themeStandaloneMediaControls(Activity activity, View scanRoot) {
        if (scanRoot == null) return;
        try {
            boolean dark = FrostedGlassMenus.resolveDarkFrost(activity, true);
            boolean solid = FrostedGlassMenus.isSolidTheme(activity);
            boolean amoled = FrostedGlassMenus.isAmoledTheme(activity);
            int accent = IosLikeAnimation.resolveHushGramAccentColor(activity);
            String themeTag = (dark ? "D" : "L") + ":" + (solid ? "S" : "F")
                    + ":" + (amoled ? "A" : "N") + ":" + Integer.toHexString(accent);

            int bgFill = resolveMenuBgFill(activity, dark, solid);
            int strokeColor = resolveMenuStroke(dark, solid);
            int iconColor = resolveMenuIconColor(dark, solid);
            float d = activity.getResources().getDisplayMetrics().density;

            extraThemedBuf.clear();
            findStandaloneMediaButtons(activity, scanRoot, d, false, extraThemedBuf, 0);
            for (int i = 0; i < extraThemedBuf.size(); i++) {
                View btn = extraThemedBuf.get(i);
                View bgTarget = findCircleBackgroundView(btn, d);
                styleCircleControl(bgTarget, btn, bgFill, strokeColor, iconColor, themeTag, d);
            }
            extraThemedBuf.clear();
        } catch (Throwable ignored) {}
    }

    private static void findStandaloneMediaButtons(Activity activity, View v, float d,
                                                   boolean insideReels, List<View> out, int depth) {
        if (depth > 34 || v == null || v.getVisibility() != View.VISIBLE) return;
        int id = v.getId();
        if (id != View.NO_ID && id == cachedSheetId) return;
        if (id != View.NO_ID && id == cachedPagerId) {
            insideReels = true;
        }
        String cn = v.getClass().getName();
        if (TOGGLE_CLASS.equals(cn)) return;

        if (depth > 0) {
            int vw = v.getWidth();
            int vh = v.getHeight();
            int minPx = Math.round(18f * d);
            int maxPx = insideReels ? Math.round(84f * d) : Math.round(52f * d);
            if (vw >= minPx && vh >= minPx && vw <= maxPx && vh <= maxPx) {
                boolean match = insideReels
                        ? isReelsPlayOrMuteButton(activity, v)
                        : (hasOwnTagIdOrDesc(activity, v) || hasOwnMuteIdOrDesc(activity, v));
                if (match) {
                    out.add(v);
                    return;
                }
            }
        }

        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                findStandaloneMediaButtons(activity, g.getChildAt(i), d, insideReels, out, depth + 1);
            }
        }
    }

    private static boolean isReelsPlayOrMuteButton(Activity activity, View v) {
        int id = v.getId();
        if (id != View.NO_ID && id > 0) {
            try {
                String name = activity.getResources().getResourceEntryName(id).toLowerCase(Locale.US);
                if (name.contains("like") || name.contains("comment") || name.contains("share")
                        || name.contains("save") || name.contains("repost") || name.contains("follow")) {
                    return false;
                }
                if (name.contains("mute")
                        || name.contains("sound_button")
                        || name.contains("audio_indicator")
                        || name.contains("volume")
                        || name.contains("slideout_iconview_icon")
                        || name.contains("play_button")
                        || name.contains("pause_button")
                        || name.contains("play_icon")
                        || name.contains("pause_icon")
                        || name.contains("clips_pause")
                        || name.contains("clips_play")
                        || name.contains("video_play_button")
                        || name.contains("playback_control")) {
                    return true;
                }
            } catch (Throwable ignored) {}
        }
        CharSequence desc = v.getContentDescription();
        if (desc != null && desc.length() > 0 && desc.length() <= 36) {
            String low = desc.toString().trim().toLowerCase(Locale.US);
            if (low.equals("mute") || low.equals("unmute")
                    || low.equals("turn sound on") || low.equals("turn sound off")
                    || low.equals("sound on") || low.equals("sound off")
                    || low.equals("audio is muted") || low.equals("audio is on")
                    || low.equals("play") || low.equals("pause")
                    || low.equals("play video") || low.equals("pause video")
                    || low.equals("play reel") || low.equals("pause reel")
                    || low.equals("resume")) {
                return true;
            }
        }
        return false;
    }

    private static View findCircleBackgroundView(View btn, float d) {
        if (btn == null) return null;
        int minPx = Math.round(16f * d);
        int maxPx = Math.round(80f * d);
        int sqTol = Math.round(8f * d);
        View cur = btn;
        for (int up = 0; up <= 2 && cur != null; up++) {
            int cw = cur.getWidth();
            int ch = cur.getHeight();
            if (cur.getVisibility() == View.VISIBLE && cw >= minPx && ch >= minPx
                    && cw <= maxPx && ch <= maxPx && Math.abs(cw - ch) <= sqTol
                    && cur.getBackground() != null) {
                return cur;
            }
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return btn;
    }

    private static void styleSeekbarToggle(View toggle, int bgFill, int strokeColor,
                                           int iconColor, int accentColor, String themeTag, float d) {
        if (toggle == null) return;
        String prev = themedViews.get(toggle);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Drawable fg = toggle.getForeground();
            if (themeTag.equals(prev) && fg instanceof ToggleOverlayDrawable) {
                return;
            }
            themedViews.put(toggle, themeTag);
            toggle.setBackground(null);
            toggle.setForeground(new ToggleOverlayDrawable(toggle, bgFill, strokeColor, iconColor, accentColor, d));
        } else {
            if (themeTag.equals(prev) && toggle.getBackground() instanceof ThemedPillDrawable) {
                return;
            }
            themedViews.put(toggle, themeTag);
            toggle.setBackground(new ThemedPillDrawable(bgFill, strokeColor, d));
        }
    }

    private static void styleCircleControl(View bgTarget, View iconRoot, int bgFill,
                                           int strokeColor, int iconColor, String themeTag, float d) {
        if (bgTarget == null) return;
        String prev = themedViews.get(bgTarget);
        if (themeTag.equals(prev) && bgTarget.getBackground() instanceof ThemedPillDrawable) {
            return;
        }
        themedViews.put(bgTarget, themeTag);
        bgTarget.setBackground(new ThemedPillDrawable(bgFill, strokeColor, d));

        PorterDuffColorFilter cf = new PorterDuffColorFilter(iconColor, PorterDuff.Mode.SRC_IN);
        tintIconTree(iconRoot, cf, 0);
    }

    private static void tintIconTree(View v, PorterDuffColorFilter cf, int depth) {
        if (v == null || depth > 3) return;
        if (v instanceof ImageView) {
            ImageView iv = (ImageView) v;
            Drawable dr = iv.getDrawable();
            if (dr != null) {
                iv.setColorFilter(cf);
            }
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                tintIconTree(g.getChildAt(i), cf, depth + 1);
            }
        }
    }

    private static void styleSeekBar(AbsSeekBar sb, boolean dark, int accentColor, String themeTag) {
        String prev = themedViews.get(sb);
        if (themeTag.equals(prev) && sb.getProgressTintList() != null
                && sb.getProgressTintList().getDefaultColor() == accentColor) {
            return;
        }
        themedViews.put(sb, themeTag);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            int trackBg = dark ? 0x59FFFFFF : 0x40000000;
            sb.setProgressTintList(ColorStateList.valueOf(accentColor));
            sb.setProgressBackgroundTintList(ColorStateList.valueOf(trackBg));
            sb.setThumbTintList(ColorStateList.valueOf(accentColor));
        }
    }

    private static final class ThemedPillDrawable extends GradientDrawable {
        ThemedPillDrawable(int fill, int stroke, float d) {
            setShape(OVAL);
            setColor(fill);
            setStroke(Math.max(1, Math.round(1f * d)), stroke);
        }
    }

    /**
     * Draws cleanly ON TOP of HushGram's FeedSeekBar$Toggle.onDraw() circle (which otherwise
     * covers setBackground()) using the active FRgram menu theme and a crisp seekbar glyph.
     */
    private static final class ToggleOverlayDrawable extends Drawable {
        private final WeakReference<View> owner;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint trackPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint knobPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int iconColor;
        private final int accentColor;
        private final float d;

        ToggleOverlayDrawable(View owner, int bgFill, int strokeColor,
                              int iconColor, int accentColor, float d) {
            this.owner = new WeakReference<>(owner);
            this.iconColor = iconColor;
            this.accentColor = accentColor;
            this.d = d;

            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(bgFill);

            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(Math.max(1f, 1f * d));
            strokePaint.setColor(strokeColor);

            trackPaint.setStyle(Paint.Style.STROKE);
            trackPaint.setStrokeCap(Paint.Cap.ROUND);
            trackPaint.setStrokeWidth(Math.max(1.5f, 1.8f * d));

            knobPaint.setStyle(Paint.Style.FILL);
        }

        private boolean isBarShown() {
            View v = owner.get();
            if (v == null) return false;
            try {
                if (!toggleBarShownResolved) {
                    toggleBarShownResolved = true;
                    toggleBarShownMethod = v.getClass().getDeclaredMethod("barShown");
                    toggleBarShownMethod.setAccessible(true);
                }
                if (toggleBarShownMethod != null) {
                    return Boolean.TRUE.equals(toggleBarShownMethod.invoke(v));
                }
            } catch (Throwable ignored) {}
            return false;
        }

        @Override
        public void draw(Canvas canvas) {
            android.graphics.Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            float radius = Math.min(b.width(), b.height()) * 0.5f;
            float strokeHalf = strokePaint.getStrokeWidth() * 0.5f;

            canvas.drawCircle(cx, cy, Math.max(0f, radius - strokeHalf), fillPaint);
            canvas.drawCircle(cx, cy, Math.max(0f, radius - strokeHalf), strokePaint);

            boolean shown = isBarShown();
            float halfW = radius * 0.52f;
            float knobX = shown ? (cx + halfW * 0.42f) : (cx - halfW * 0.25f);

            // Track background
            trackPaint.setColor(shown ? (iconColor & 0x00FFFFFF) | 0x59000000 : (iconColor & 0x00FFFFFF) | 0x99000000);
            canvas.drawLine(cx - halfW, cy, cx + halfW, cy, trackPaint);

            // Active accent fill when seekbar is toggled on
            if (shown) {
                trackPaint.setColor(accentColor);
                canvas.drawLine(cx - halfW, cy, knobX, cy, trackPaint);
            }

            // Crisp knob dot
            knobPaint.setColor(shown ? accentColor : iconColor);
            canvas.drawCircle(knobX, cy, Math.max(2f, radius * 0.16f), knobPaint);
        }

        @Override public void setAlpha(int alpha) {
            fillPaint.setAlpha(alpha);
            strokePaint.setAlpha(alpha);
            trackPaint.setAlpha(alpha);
            knobPaint.setAlpha(alpha);
        }
        @Override public void setColorFilter(ColorFilter colorFilter) {}
        @Override @SuppressWarnings("deprecation") public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static void findSpecialButtons(Activity activity, View v, View toggle, View seekBar,
                                           int[] rootLoc, int rw, int rh,
                                           List<View> tagOut, List<View> muteOut, int depth) {
        if (depth > 14 || v == null || v.getVisibility() != View.VISIBLE || v == toggle || v == seekBar) {
            return;
        }
        if (depth > 0) {
            int vw = v.getWidth();
            int vh = v.getHeight();
            if (vw > 0 && vh > 0 && vw <= rw * 0.25f && vh <= rh * 0.25f) {
                int[] wb = winBounds(v, rootLoc);
                int cx = wb[0] + vw / 2;
                if (wb[1] + vh > rh * 0.45f) {
                    if (cx < rw * 0.45f && hasOwnTagIdOrDesc(activity, v)) {
                        tagOut.add(v);
                        return;
                    }
                    if (cx > rw * 0.55f && hasOwnMuteIdOrDesc(activity, v)) {
                        muteOut.add(v);
                        return;
                    }
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                findSpecialButtons(activity, g.getChildAt(i), toggle, seekBar, rootLoc, rw, rh,
                        tagOut, muteOut, depth + 1);
            }
        }
    }

    private static void collectBubbleUnits(View v, View toggle, View seekBar,
                                           View tagBtn, View muteBtn,
                                           int[] rootLoc, int rw, int rh, float d,
                                           List<View> out, int depth) {
        if (depth > 16 || v == null || v.getVisibility() != View.VISIBLE || v.getAlpha() <= 0.01f) {
            return;
        }
        if (v == toggle || v == seekBar || v == tagBtn || v == muteBtn) return;

        if (depth > 0) {
            if (v instanceof TextView) return;
            int vw = v.getWidth();
            int vh = v.getHeight();
            if (vw > 0 && vh > 0 && vw <= rw * 0.70f && vh <= Math.round(120f * d)) {
                boolean containsSpecial = containsView(v, toggle) || containsView(v, seekBar)
                        || containsView(v, tagBtn) || containsView(v, muteBtn);
                if (!containsSpecial) {
                    int[] wb = winBounds(v, rootLoc);
                    int baseBottom = wb[1] + vh - Math.round(v.getTranslationY());
                    if (wb[0] < rw * 0.55f && wb[0] + vw < rw * 0.80f && baseBottom > rh * 0.50f) {
                        if (!(v instanceof ViewGroup) || hasDrawableContent(v)) {
                            out.add(v);
                            return;
                        }
                    }
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectBubbleUnits(g.getChildAt(i), toggle, seekBar, tagBtn, muteBtn,
                        rootLoc, rw, rh, d, out, depth + 1);
            }
        }
    }

    private static int[] circleBoundsFor(View btn, int[] rootLoc, float d) {
        if (btn == null) return null;
        int minPx = Math.round(16f * d);
        int maxPx = Math.round(44f * d);
        int sqTol = Math.round(4f * d);

        // Walk up to 2 ancestors to find the exact view that draws the circular background
        // (on Instagram, slideout_iconview_icon is often an inner icon inside a circular wrapper).
        View best = null;
        View cur = btn;
        for (int up = 0; up <= 2 && cur != null; up++) {
            int cw = cur.getWidth();
            int ch = cur.getHeight();
            if (cur.getVisibility() == View.VISIBLE && cw >= minPx && ch >= minPx
                    && cw <= maxPx && ch <= maxPx && Math.abs(cw - ch) <= sqTol
                    && cur.getBackground() != null) {
                best = cur;
                break;
            }
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        if (best != null) {
            return winBounds(best, rootLoc);
        }
        return winBounds(btn, rootLoc);
    }

    private static View findLiftedAncestor(View btn, ViewGroup root) {
        if (btn == null) return null;
        View cur = btn;
        for (int up = 0; up < 6 && cur != null && cur != root; up++) {
            if (cur.getTranslationY() < -1f) {
                return cur;
            }
            ViewParent p = cur.getParent();
            cur = p instanceof View ? (View) p : null;
        }
        return null;
    }

    private static View innerVisualView(View root) {
        if (root == null) return null;
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c.getVisibility() == View.VISIBLE && c.getWidth() > 0 && c.getHeight() > 0) {
                    View inner = innerVisualView(c);
                    if (inner != null && (inner.getBackground() != null
                            || (inner instanceof ImageView && ((ImageView) inner).getDrawable() != null))) {
                        return inner;
                    }
                }
            }
        }
        return root;
    }

    private static boolean hasDrawableContent(View v) {
        if (v.getBackground() != null) return true;
        if (v instanceof ImageView) return ((ImageView) v).getDrawable() != null;
        if (v instanceof TextView) return !TextUtils.isEmpty(((TextView) v).getText());
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c.getVisibility() == View.VISIBLE && hasDrawableContent(c)) return true;
            }
        }
        return false;
    }

    private static boolean containsView(View root, View target) {
        if (root == null || target == null) return false;
        if (root == target) return true;
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (containsView(g.getChildAt(i), target)) return true;
            }
        }
        return false;
    }

    private static int[] winBounds(View v, int[] rootLoc) {
        int[] loc = new int[2];
        v.getLocationInWindow(loc);
        return new int[]{loc[0] - rootLoc[0], loc[1] - rootLoc[1], v.getWidth(), v.getHeight()};
    }

    private static int rootOffsetX(View v, ViewGroup root) {
        int x = 0;
        ViewParent p = v.getParent();
        while (p instanceof View && p != root) {
            View pv = (View) p;
            x += pv.getLeft() + Math.round(pv.getTranslationX());
            p = pv.getParent();
        }
        return x;
    }

    private static int rootOffsetY(View v, ViewGroup root) {
        int y = 0;
        ViewParent p = v.getParent();
        while (p instanceof View && p != root) {
            View pv = (View) p;
            y += pv.getTop() + Math.round(pv.getTranslationY());
            p = pv.getParent();
        }
        return y;
    }

    private static boolean hasOwnTagIdOrDesc(Activity activity, View v) {
        int id = v.getId();
        if (id != View.NO_ID && id > 0) {
            try {
                String name = activity.getResources().getResourceEntryName(id).toLowerCase(Locale.US);
                if ("indicator_background_view".equals(name)
                        || name.contains("tag_indicator")
                        || name.contains("people_tag")) {
                    return true;
                }
            } catch (Throwable ignored) {}
        }
        CharSequence desc = v.getContentDescription();
        if (desc != null) {
            String low = desc.toString().toLowerCase(Locale.US);
            if (low.contains("tag") || low.contains("people") || low.contains("person")) return true;
        }
        return false;
    }

    private static boolean hasOwnMuteIdOrDesc(Activity activity, View v) {
        int id = v.getId();
        if (id != View.NO_ID && id > 0) {
            try {
                String name = activity.getResources().getResourceEntryName(id).toLowerCase(Locale.US);
                if ("slideout_iconview_icon".equals(name)
                        || name.contains("mute")
                        || name.contains("sound_button")) {
                    return true;
                }
            } catch (Throwable ignored) {}
        }
        CharSequence desc = v.getContentDescription();
        if (desc != null) {
            String low = desc.toString().toLowerCase(Locale.US);
            if (low.contains("mute") || low.contains("sound") || low.contains("audio")) return true;
        }
        return false;
    }
}
