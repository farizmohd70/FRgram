package app.frgram.extension.instagram;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Scales Feed activity bubbles (like, repost, etc.) to one of 4 user-selected sizes
 * (1 larger, 3 smaller), applies HushGram's live accent color consistently across
 * bubble badges/icons (with background-only accent + contrasting inner symbol for repost
 * and layered badges), and strictly excludes feed author names, headers, captions, and UFI controls.
 */
public final class ActivityBubbleSize {

    private static final String PREFS_FILE = "frgram_settings";
    private static final String KEY_ENABLED = "activity_bubble_size_enabled";
    private static final String KEY_SIZE_INDEX = "activity_bubble_size_idx";

    private static final String TOGGLE_CLASS = "app.hushgram.extension.instagram.feed.FeedSeekBar$Toggle";
    private static final String MAIN_FEED_RV_CLASS = "MainFeedRecyclerView";

    /** Exactly 4 size choices: only the first is bigger; the other three are smaller. */
    public static final String[] SIZE_LABELS = {
            "Large (118%)",
            "Compact (85%)",
            "Small (72%)",
            "Mini (58%)"
    };

    public static final float[] SIZE_SCALES = {
            1.18f,
            0.85f,
            0.72f,
            0.58f
    };

    private static final int DEFAULT_SIZE_INDEX = 1; // Compact (85%)

    private static volatile boolean patchInstalled;
    private static volatile boolean callbacksInstalled;
    private static volatile Context appContext;
    private static volatile Boolean cachedEnabled;
    private static volatile Integer cachedSizeIndex;

    private static int cachedMediaGroupId = -1;
    private static int cachedVideoContainerId = -1;
    private static int cachedPhotoId = -1;
    private static int cachedPagerId = -1;
    private static int cachedSheetId = -1;
    private static long lastScanMs;

    private static boolean lithoResolved;
    private static Method lithoGetDrawables;
    private static Method lithoGetContentDescriptions;

    private static final int[] ROOT_LOC = new int[2];
    private static final int[] TMP_LOC = new int[2];
    private static final Rect VIS_RECT = new Rect();
    private static final List<ViewGroup> feedRootsBuf = new ArrayList<>(4);
    private static final List<ViewGroup> postMediaBuf = new ArrayList<>(6);
    private static final List<View> bubbleBuf = new ArrayList<>(10);
    private static final Set<View> scaledViews = Collections.newSetFromMap(new WeakHashMap<>());
    private static final WeakHashMap<ImageView, Integer> appliedImgAccents = new WeakHashMap<>();
    private static final WeakHashMap<Drawable, Integer> appliedDrAccents = new WeakHashMap<>();
    private static final WeakHashMap<View, Integer> appliedBgAccents = new WeakHashMap<>();
    private static final WeakHashMap<View, Drawable> origBgs = new WeakHashMap<>();
    private static final WeakHashMap<ImageView, ColorFilter> origImgFilters = new WeakHashMap<>();
    private static final WeakHashMap<Drawable, ColorFilter> origDrFilters = new WeakHashMap<>();
    private static final WeakHashMap<Activity, ViewTreeObserver.OnPreDrawListener> watchers =
            new WeakHashMap<>();

    private ActivityBubbleSize() {}

    public static boolean isPatchInstalled() {
        return patchInstalled;
    }

    public static void install(Context context) {
        patchInstalled = true;
        if (context == null) return;
        appContext = context.getApplicationContext();
        if (callbacksInstalled) return;
        Context app = appContext;
        if (!(app instanceof Application)) return;
        callbacksInstalled = true;
        ((Application) app).registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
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
        Boolean cached = cachedEnabled;
        if (cached != null) return cached;
        Context c = context != null ? context : appContext;
        if (c == null) return true;
        boolean val = c.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, true);
        cachedEnabled = val;
        return val;
    }

    public static void setEnabled(Context context, boolean enabled) {
        cachedEnabled = enabled;
        Context c = context != null ? context : appContext;
        if (c != null) {
            c.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_ENABLED, enabled)
                    .apply();
        }
        lastScanMs = 0L;
        if (!enabled) {
            restoreAll();
        }
    }

    public static int getSizeIndex(Context context) {
        Integer cached = cachedSizeIndex;
        if (cached != null) return clampIndex(cached);
        Context c = context != null ? context : appContext;
        if (c == null) return DEFAULT_SIZE_INDEX;
        SharedPreferences prefs = c.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE);
        int idx = clampIndex(prefs.getInt(KEY_SIZE_INDEX, DEFAULT_SIZE_INDEX));
        cachedSizeIndex = idx;
        return idx;
    }

    public static void setSizeIndex(Context context, int index) {
        int clamped = clampIndex(index);
        cachedSizeIndex = clamped;
        Context c = context != null ? context : appContext;
        if (c != null) {
            c.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .edit()
                    .putInt(KEY_SIZE_INDEX, clamped)
                    .apply();
        }
        // Trigger an immediate rescan on the next frame.
        lastScanMs = 0L;
    }

    public static float getScale(Context context) {
        return SIZE_SCALES[getSizeIndex(context)];
    }

    private static int clampIndex(int idx) {
        if (idx < 0) return 0;
        if (idx >= SIZE_SCALES.length) return SIZE_SCALES.length - 1;
        return idx;
    }

    private static void restoreAll() {
        for (View v : scaledViews) {
            if (v != null) {
                v.setScaleX(1f);
                v.setScaleY(1f);
            }
        }
        scaledViews.clear();
        for (java.util.Map.Entry<ImageView, ColorFilter> e : origImgFilters.entrySet()) {
            ImageView iv = e.getKey();
            if (iv != null) {
                try { iv.setColorFilter(e.getValue()); } catch (Throwable ignored) {}
            }
        }
        origImgFilters.clear();
        for (java.util.Map.Entry<Drawable, ColorFilter> e : origDrFilters.entrySet()) {
            Drawable dr = e.getKey();
            if (dr != null) {
                try { dr.setColorFilter(e.getValue()); dr.invalidateSelf(); } catch (Throwable ignored) {}
            }
        }
        origDrFilters.clear();
        for (java.util.Map.Entry<View, Drawable> e : origBgs.entrySet()) {
            View v = e.getKey();
            if (v != null) {
                try { v.setBackground(e.getValue()); } catch (Throwable ignored) {}
            }
        }
        origBgs.clear();
        appliedImgAccents.clear();
        appliedDrAccents.clear();
        appliedBgAccents.clear();
    }

    private static void attach(final Activity activity) {
        if (activity == null || activity.isFinishing() || watchers.containsKey(activity)) return;
        try {
            View decor = activity.getWindow().getDecorView();
            ViewTreeObserver.OnPreDrawListener listener = () -> {
                tick(activity);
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
            View decor = activity.getWindow().getDecorView();
            if (decor.getViewTreeObserver().isAlive()) {
                decor.getViewTreeObserver().removeOnPreDrawListener(l);
            }
        } catch (Throwable ignored) {}
    }

    private static void ensureIds(Activity activity) {
        String pkg = activity.getPackageName();
        if (cachedMediaGroupId < 0) {
            cachedMediaGroupId = activity.getResources().getIdentifier("media_group", "id", pkg);
        }
        if (cachedVideoContainerId < 0) {
            cachedVideoContainerId = activity.getResources().getIdentifier("video_container", "id", pkg);
        }
        if (cachedPhotoId < 0) {
            cachedPhotoId = activity.getResources().getIdentifier("row_feed_photo_imageview", "id", pkg);
        }
        if (cachedPagerId < 0) {
            cachedPagerId = activity.getResources().getIdentifier("clips_viewer_view_pager", "id", pkg);
        }
        if (cachedSheetId < 0) {
            cachedSheetId = activity.getResources().getIdentifier("layout_container_bottom_sheet", "id", pkg);
        }
    }

    private static void tick(Activity activity) {
        try {
            if (!patchInstalled || activity == null || activity.isFinishing() || activity.isDestroyed()) {
                return;
            }
            if (!isEnabled(activity)) {
                if (!scaledViews.isEmpty()) restoreAll();
                return;
            }
            float scale = getScale(activity);
            // Re-enforce scale on already-discovered visible bubbles every frame (tiny O(n) loop)
            // so Instagram animations or Litho rebinds can't reset individual bubbles back to 1.0x.
            if (!scaledViews.isEmpty()) {
                for (View b : scaledViews) {
                    if (b == null || !b.isAttachedToWindow() || !b.isShown()) continue;
                    if (Math.abs(b.getScaleX() - scale) > 0.005f || Math.abs(b.getScaleY() - scale) > 0.005f) {
                        b.setScaleX(scale);
                        b.setScaleY(scale);
                    }
                }
            }
            long now = SystemClock.uptimeMillis();
            if (now - lastScanMs < 140L) return;
            lastScanMs = now;

            ensureIds(activity);
            View content = activity.findViewById(android.R.id.content);
            if (content == null || !content.isShown()) return;

            int screenW = content.getWidth();
            int screenH = content.getHeight();
            if (screenW <= 0 || screenH <= 0) return;

            // Find only actually on-screen vertical post feed lists (Home Feed, Profile -> Posts,
            // Saved -> Posts, Likes -> Posts, Explore -> Posts, etc.), ignoring off-screen
            // ViewPager2 tabs and grid RecyclerViews.
            feedRootsBuf.clear();
            findVisiblePostLists(content, screenW, screenH, feedRootsBuf, 0);
            if (feedRootsBuf.isEmpty()) return;

            float d = activity.getResources().getDisplayMetrics().density;

            for (int f = 0; f < feedRootsBuf.size(); f++) {
                ViewGroup feedRv = feedRootsBuf.get(f);
                postMediaBuf.clear();
                collectPostMediaRoots(feedRv, screenW, d, postMediaBuf);
                for (int m = 0; m < postMediaBuf.size(); m++) {
                    applyToMediaRoot(activity, postMediaBuf.get(m), scale, d);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void findVisiblePostLists(View v, int screenW, int screenH,
                                             List<ViewGroup> out, int depth) {
        if (depth > 22 || v == null || v.getVisibility() != View.VISIBLE) return;
        int id = v.getId();
        if (id != View.NO_ID && (id == cachedPagerId || id == cachedSheetId)) return;

        if (v instanceof ViewGroup) {
            String cn = v.getClass().getName();
            if (isPostListContainer(cn)) {
                if (v.getWidth() >= screenW * 0.80f && v.getHeight() >= screenH * 0.35f
                        && v.getGlobalVisibleRect(VIS_RECT)
                        && VIS_RECT.width() >= screenW * 0.50f
                        && VIS_RECT.height() >= screenH * 0.25f) {
                    out.add((ViewGroup) v);
                }
                return;
            }
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                findVisiblePostLists(g.getChildAt(i), screenW, screenH, out, depth + 1);
            }
        }
    }

    private static boolean isPostListContainer(String cn) {
        if (cn == null) return false;
        if (cn.contains(MAIN_FEED_RV_CLASS)) return true;
        if (cn.contains("ViewPager") || cn.contains("DiscoveryRecyclerView")
                || cn.contains("Horizontal")) {
            return false;
        }
        return cn.contains("RecyclerView") || cn.contains("ListView");
    }

    /**
     * Collects each visible post's enclosing overlay root (the LithoView / ComponentHost /
     * container right under MainFeedRecyclerView that contains both the media AND its sibling
     * overlay views like tag, mute, and activity bubbles).
     */
    private static void collectPostMediaRoots(ViewGroup feedRv, int screenW, float d,
                                              List<ViewGroup> out) {
        int minH = Math.round(160f * d);
        for (int i = 0; i < feedRv.getChildCount(); i++) {
            View child = feedRv.getChildAt(i);
            if (!(child instanceof ViewGroup) || child.getVisibility() != View.VISIBLE) continue;
            if (child.getWidth() < screenW * 0.8f || child.getHeight() < minH) continue;

            ViewGroup anchor = findMediaAnchor((ViewGroup) child, 0);
            if (anchor != null) {
                ViewGroup root = liftToOverlayRoot(anchor, feedRv, d);
                if (!out.contains(root)) {
                    out.add(root);
                }
            } else {
                // Fallback for Litho photo/carousel rows where media_group/video_container isn't set.
                ViewGroup cg = (ViewGroup) child;
                if (cg.getHeight() >= Math.round(cg.getWidth() * 0.45f) && !out.contains(cg)) {
                    out.add(cg);
                }
            }
        }
    }

    private static ViewGroup findMediaAnchor(View v, int depth) {
        if (depth > 10 || v == null || v.getVisibility() != View.VISIBLE) return null;
        int id = v.getId();
        if (id != View.NO_ID && (id == cachedMediaGroupId || id == cachedVideoContainerId)) {
            if (v instanceof ViewGroup && v.getWidth() > 0 && v.getHeight() > 0) {
                return (ViewGroup) v;
            }
        }
        if (id != View.NO_ID && id == cachedPhotoId && v.getParent() instanceof ViewGroup) {
            return (ViewGroup) v.getParent();
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                ViewGroup found = findMediaAnchor(g.getChildAt(i), depth + 1);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static ViewGroup liftToOverlayRoot(ViewGroup frame, ViewGroup stopAt, float d) {
        ViewGroup root = frame;
        int fw = frame.getWidth();
        int fh = frame.getHeight();
        int maxExtraH = Math.round(120f * d);
        for (int up = 0; up < 8; up++) {
            ViewParent p = root.getParent();
            if (!(p instanceof ViewGroup) || p == stopAt) break;
            ViewGroup pg = (ViewGroup) p;
            String cn = pg.getClass().getName();
            if (cn.contains("RecyclerView") || cn.contains("ListView")
                    || cn.contains("ScrollView") || cn.contains("ViewPager")) {
                break;
            }
            if (Math.abs(pg.getWidth() - fw) > 6) break;
            if (pg.getHeight() > fh + maxExtraH) break;
            root = pg;
        }
        return root;
    }

    private static void applyToMediaRoot(Activity activity, ViewGroup mediaRoot, float scale, float d) {
        int rw = mediaRoot.getWidth();
        int rh = mediaRoot.getHeight();
        if (rw <= 0 || rh <= 0) return;

        mediaRoot.getLocationInWindow(ROOT_LOC);
        int mediaBottom = ROOT_LOC[1] + rh;
        ViewGroup anchor = findMediaAnchor(mediaRoot, 0);
        if (anchor != null && anchor != mediaRoot && anchor.getHeight() > 0) {
            anchor.getLocationInWindow(TMP_LOC);
            mediaBottom = TMP_LOC[1] + anchor.getHeight();
        }
        bubbleBuf.clear();
        collectBubbles(activity, mediaRoot, rw, rh, mediaBottom, d, bubbleBuf, 0);

        int accentColor = IosLikeAnimation.resolveHushGramAccentColor(activity);
        for (int i = 0; i < bubbleBuf.size(); i++) {
            View b = bubbleBuf.get(i);
            float targetPivotX = b.getWidth() > Math.round(110f * d) ? 0f : (b.getWidth() * 0.5f);
            float targetPivotY = b.getHeight();
            if (Math.abs(b.getPivotX() - targetPivotX) > 0.5f) b.setPivotX(targetPivotX);
            if (Math.abs(b.getPivotY() - targetPivotY) > 0.5f) b.setPivotY(targetPivotY);
            if (Math.abs(b.getScaleX() - scale) > 0.005f || Math.abs(b.getScaleY() - scale) > 0.005f) {
                b.setScaleX(scale);
                b.setScaleY(scale);
            }
            scaledViews.add(b);
            applyBubbleAccent(activity, b, accentColor, d);
        }
    }

    private static int contrastingIconColor(int bgColor) {
        double lum = 0.299 * Color.red(bgColor)
                + 0.587 * Color.green(bgColor)
                + 0.114 * Color.blue(bgColor);
        return lum > 165.0 ? 0xFF14171A : 0xFFFFFFFF;
    }

    private static void ensureLithoMethods(Class<?> cls) {
        if (lithoResolved) return;
        lithoResolved = true;
        try { lithoGetDrawables = cls.getMethod("getDrawables"); } catch (Throwable ignored) {}
        try { lithoGetContentDescriptions = cls.getMethod("getContentDescriptions"); } catch (Throwable ignored) {}
    }

    private static boolean isRepostElement(Activity activity, View v) {
        if (v == null) return false;
        int id = v.getId();
        if (id != View.NO_ID && id > 0) {
            try {
                String name = activity.getResources().getResourceEntryName(id).toLowerCase(Locale.US);
                if (name.contains("repost")) return true;
            } catch (Throwable ignored) {}
        }
        CharSequence cd = v.getContentDescription();
        if (cd != null && cd.toString().toLowerCase(Locale.US).contains("repost")) {
            return true;
        }
        if (v.getClass().getName().contains("ComponentHost")) {
            try {
                ensureLithoMethods(v.getClass());
                if (lithoGetContentDescriptions != null) {
                    Object obj = lithoGetContentDescriptions.invoke(v);
                    if (obj instanceof List<?>) {
                        List<?> list = (List<?>) obj;
                        for (int i = 0; i < list.size(); i++) {
                            Object item = list.get(i);
                            if (item instanceof CharSequence
                                    && item.toString().toLowerCase(Locale.US).contains("repost")) {
                                return true;
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }
        return false;
    }

    private static boolean isAvatarView(Activity activity, View v) {
        if (v == null) return false;
        String cn = v.getClass().getName().toLowerCase(Locale.US);
        if (cn.contains("avatar") || cn.contains("circularimageview")) return true;
        int id = v.getId();
        if (id != View.NO_ID && id > 0) {
            try {
                String name = activity.getResources().getResourceEntryName(id).toLowerCase(Locale.US);
                if (name.contains("avatar") || name.contains("profile_pic") || name.contains("profile_image")) {
                    return true;
                }
            } catch (Throwable ignored) {}
        }
        CharSequence cd = v.getContentDescription();
        if (cd != null) {
            String low = cd.toString().toLowerCase(Locale.US);
            if (low.contains("profile picture") || low.contains("avatar")) return true;
        }
        return false;
    }

    private static void applyBubbleAccent(Activity activity, View bubble, int accentColor, float d) {
        int contrastColor = contrastingIconColor(accentColor);
        PorterDuffColorFilter accentCf = new PorterDuffColorFilter(accentColor, PorterDuff.Mode.SRC_IN);
        PorterDuffColorFilter contrastCf = new PorterDuffColorFilter(contrastColor, PorterDuff.Mode.SRC_IN);
        boolean bubbleIsRepost = isRepostElement(activity, bubble);
        tintBubbleIcons(activity, bubble, accentColor, contrastColor, accentCf, contrastCf,
                Math.round(36f * d), d, bubbleIsRepost, 0);
    }

    private static void tintDrawableSafe(Drawable dr, int color, PorterDuffColorFilter cf) {
        if (dr == null) return;
        Integer prev = appliedDrAccents.get(dr);
        if (prev != null && prev == color) return;
        if (!origDrFilters.containsKey(dr)) {
            origDrFilters.put(dr, dr.getColorFilter());
        }
        appliedDrAccents.put(dr, color);
        dr.setColorFilter(cf);
        dr.invalidateSelf();
    }

    private static void tintViewBackgroundAccent(View v, int accentColor, float d) {
        if (v == null) return;
        Integer prev = appliedBgAccents.get(v);
        if (prev != null && prev == accentColor) return;
        Drawable bg = v.getBackground();
        if (bg == null) return;
        if (!origBgs.containsKey(v)) {
            origBgs.put(v, bg);
        }
        appliedBgAccents.put(v, accentColor);
        GradientDrawable oval = new GradientDrawable();
        oval.setShape(GradientDrawable.OVAL);
        oval.setColor(accentColor);
        oval.setStroke(Math.max(1, Math.round(1f * d)), contrastingIconColor(accentColor) == 0xFFFFFFFF ? 0x33FFFFFF : 0x22000000);
        v.setBackground(oval);
    }

    private static void ensureViewOvalAccentBackground(View v, int accentColor, float d) {
        if (v == null) return;
        Integer prev = appliedBgAccents.get(v);
        if (prev != null && prev == accentColor) return;
        if (!origBgs.containsKey(v)) {
            origBgs.put(v, v.getBackground());
        }
        appliedBgAccents.put(v, accentColor);
        GradientDrawable oval = new GradientDrawable();
        oval.setShape(GradientDrawable.OVAL);
        oval.setColor(accentColor);
        oval.setStroke(Math.max(1, Math.round(1f * d)), contrastingIconColor(accentColor) == 0xFFFFFFFF ? 0x33FFFFFF : 0x22000000);
        v.setBackground(oval);
    }

    private static boolean handleLayerDrawable(Drawable raw, int accentColor, int contrastColor,
                                               PorterDuffColorFilter accentCf, PorterDuffColorFilter contrastCf) {
        Drawable dr = raw;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && dr instanceof DrawableWrapper) {
            Drawable wrapped = ((DrawableWrapper) dr).getDrawable();
            if (wrapped != null) dr = wrapped;
        }
        if (!(dr instanceof LayerDrawable)) return false;
        LayerDrawable ld = (LayerDrawable) dr;
        int n = ld.getNumberOfLayers();
        if (n < 2) return false;
        // Bottom layer = background circle/pill -> HushGram accent color.
        // Upper layer(s) = inner symbol (repost arrows, heart, etc.) -> readable contrasting color.
        tintDrawableSafe(ld.getDrawable(0), accentColor, accentCf);
        for (int i = 1; i < n; i++) {
            Drawable inner = ld.getDrawable(i);
            if (!isAvatarDrawable(inner)) {
                tintDrawableSafe(inner, contrastColor, contrastCf);
            }
        }
        return true;
    }

    private static void tintBubbleIcons(Activity activity, View v, int accentColor, int contrastColor,
                                        PorterDuffColorFilter accentCf, PorterDuffColorFilter contrastCf,
                                        int maxIconPx, float d, boolean inRepost, int depth) {
        if (v == null || depth > 7 || v.getVisibility() != View.VISIBLE) return;
        if (isAvatarView(activity, v)) return;
        boolean isRepost = inRepost || isRepostElement(activity, v);

        if (v instanceof ImageView) {
            ImageView iv = (ImageView) v;
            Drawable dr = iv.getDrawable();
            if (dr == null || isAvatarDrawable(dr)) return;

            int vw = iv.getWidth() > 0 ? iv.getWidth() : dr.getIntrinsicWidth();
            int vh = iv.getHeight() > 0 ? iv.getHeight() : dr.getIntrinsicHeight();
            if (vw <= 0 || vh <= 0 || vw > maxIconPx || vh > maxIconPx) return;

            // Layered drawable (circle background + inner symbol): separate colors cleanly.
            if (handleLayerDrawable(dr, accentColor, contrastColor, accentCf, contrastCf)) {
                return;
            }

            Drawable bg = iv.getBackground();
            if (bg != null) {
                // Separate background pill/circle + inner glyph: accent background, contrasting symbol.
                tintViewBackgroundAccent(iv, accentColor, d);
                if (isPureGlyphDrawable(dr)) {
                    Integer prev = appliedImgAccents.get(iv);
                    if (prev == null || prev != contrastColor) {
                        if (!origImgFilters.containsKey(iv)) origImgFilters.put(iv, iv.getColorFilter());
                        appliedImgAccents.put(iv, contrastColor);
                        iv.setColorFilter(contrastCf);
                    }
                }
                return;
            }

            if (isRepost) {
                // Never SRC_IN-tint the entire repost icon with the accent color.
                if (isPureGlyphDrawable(dr)) {
                    ensureViewOvalAccentBackground(iv, accentColor, d);
                    Integer prev = appliedImgAccents.get(iv);
                    if (prev == null || prev != contrastColor) {
                        if (!origImgFilters.containsKey(iv)) origImgFilters.put(iv, iv.getColorFilter());
                        appliedImgAccents.put(iv, contrastColor);
                        iv.setColorFilter(contrastCf);
                    }
                } else {
                    // Combined baked bitmap/badge: leave inner symbol intact, restore any old tint.
                    if (origImgFilters.containsKey(iv)) {
                        iv.setColorFilter(origImgFilters.get(iv));
                        appliedImgAccents.remove(iv);
                    }
                }
                return;
            }

            if (isPureGlyphDrawable(dr)) {
                Integer prev = appliedImgAccents.get(iv);
                if (prev == null || prev != accentColor) {
                    if (!origImgFilters.containsKey(iv)) origImgFilters.put(iv, iv.getColorFilter());
                    appliedImgAccents.put(iv, accentColor);
                    iv.setColorFilter(accentCf);
                }
            }
            return;
        }

        if (v.getClass().getName().contains("ComponentHost")) {
            try {
                ensureLithoMethods(v.getClass());
                if (lithoGetDrawables != null) {
                    Object obj = lithoGetDrawables.invoke(v);
                    if (obj instanceof List<?>) {
                        List<?> list = (List<?>) obj;
                        // Pass 1: find if this ComponentHost mounts a small circle/pill background
                        // alongside an icon glyph (very common in Instagram 460 Litho bubbles).
                        Drawable bgShape = null;
                        int bgArea = 0;
                        for (int i = 0; i < list.size(); i++) {
                            Object item = list.get(i);
                            if (!(item instanceof Drawable)) continue;
                            Drawable dr = (Drawable) item;
                            if (isPillBackgroundDrawable(dr)) {
                                int[] dim = drawableSize(dr);
                                if (dim[0] > 0 && dim[1] > 0 && dim[0] <= maxIconPx + Math.round(6f * d)
                                        && dim[1] <= maxIconPx + Math.round(6f * d)) {
                                    int area = dim[0] * dim[1];
                                    if (area > bgArea) {
                                        bgArea = area;
                                        bgShape = dr;
                                    }
                                }
                            }
                        }

                        boolean hasSeparateBg = bgShape != null;
                        if (hasSeparateBg) {
                            tintDrawableSafe(bgShape, accentColor, accentCf);
                        }

                        for (int i = 0; i < list.size(); i++) {
                            Object item = list.get(i);
                            if (!(item instanceof Drawable)) continue;
                            Drawable dr = (Drawable) item;
                            if (dr == bgShape || isAvatarDrawable(dr)) continue;

                            int[] dim = drawableSize(dr);
                            if (dim[0] <= 0 || dim[1] <= 0 || dim[0] > maxIconPx || dim[1] > maxIconPx) continue;

                            if (handleLayerDrawable(dr, accentColor, contrastColor, accentCf, contrastCf)) {
                                continue;
                            }

                            if (!isPureGlyphDrawable(dr)) {
                                // Combined baked bitmap/badge: do NOT flood with accentColor.
                                if (origDrFilters.containsKey(dr)) {
                                    dr.setColorFilter(origDrFilters.get(dr));
                                    appliedDrAccents.remove(dr);
                                    dr.invalidateSelf();
                                }
                                continue;
                            }

                            if (hasSeparateBg) {
                                // Accent background + contrasting readable inner icon symbol.
                                tintDrawableSafe(dr, contrastColor, contrastCf);
                            } else if (isRepost) {
                                ensureViewOvalAccentBackground(v, accentColor, d);
                                tintDrawableSafe(dr, contrastColor, contrastCf);
                            } else {
                                tintDrawableSafe(dr, accentColor, accentCf);
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }

        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                tintBubbleIcons(activity, g.getChildAt(i), accentColor, contrastColor,
                        accentCf, contrastCf, maxIconPx, d, isRepost, depth + 1);
            }
        }
    }

    private static int[] drawableSize(Drawable dr) {
        Rect b = dr.getBounds();
        int w = b != null && b.width() > 0 ? b.width() : dr.getIntrinsicWidth();
        int h = b != null && b.height() > 0 ? b.height() : dr.getIntrinsicHeight();
        return new int[]{w, h};
    }

    private static boolean isPillBackgroundDrawable(Drawable dr) {
        return dr instanceof GradientDrawable
                || dr instanceof ShapeDrawable
                || dr instanceof ColorDrawable;
    }

    private static boolean isAvatarDrawable(Drawable dr) {
        if (dr == null) return true;
        String cn = dr.getClass().getName();
        return cn.contains("Circular") || cn.contains("Avatar")
                || cn.contains("Profile") || cn.contains("Fresco");
    }

    private static boolean isPureGlyphDrawable(Drawable dr) {
        if (dr == null) return false;
        if (dr instanceof BitmapDrawable || isPillBackgroundDrawable(dr)) return false;
        String cn = dr.getClass().getName();
        return !cn.contains("Bitmap") && !cn.contains("Circular")
                && !cn.contains("Avatar") && !cn.contains("Profile")
                && !cn.contains("Fresco");
    }

    private static void collectBubbles(Activity activity, View v, int rw, int rh, int mediaBottom,
                                       float d, List<View> out, int depth) {
        if (depth > 14 || v == null || v.getVisibility() != View.VISIBLE || v.getAlpha() <= 0.01f) {
            return;
        }
        // Never un-hide views that Instagram keeps invisible at scale 0 (e.g. LikeActionView).
        if (!scaledViews.contains(v) && (v.getScaleX() <= 0.05f || v.getScaleY() <= 0.05f)) {
            return;
        }
        if (v instanceof TextureView || v instanceof SurfaceView) return;
        if (isExcludedControl(activity, v)) return;

        if (depth > 0) {
            // Never scale standalone author/username/caption TextViews.
            if (v instanceof TextView) {
                return;
            }
            int vw = v.getWidth();
            int vh = v.getHeight();
            int minPx = Math.round(20f * d);
            int maxH = Math.round(145f * d);
            if (vw >= minPx && vh >= minPx && vw <= rw * 0.72f && vh <= maxH) {
                if (!containsExcludedControl(activity, v)) {
                    v.getLocationInWindow(TMP_LOC);
                    float centerY = TMP_LOC[1] + vh * 0.5f;
                    // Activity bubbles always sit INSIDE the post media frame — never in the
                    // Like / Comment / Repost / Share / Save row below it.
                    if (centerY >= mediaBottom - Math.round(2f * d)) {
                        return;
                    }
                    int left = TMP_LOC[0] - ROOT_LOC[0];
                    int top = TMP_LOC[1] - ROOT_LOC[1];
                    int baseBottom = top + vh - Math.round(v.getTranslationY());
                    boolean isCenteredDots = vh <= Math.round(26f * d)
                            && Math.abs((left + vw * 0.5f) - (rw * 0.5f)) < rw * 0.16f
                            && baseBottom > rh - Math.round(42f * d);
                    if (!isCenteredDots && left >= -4 && left < rw * 0.62f
                            && left + vw < rw * 0.85f && baseBottom > rh * 0.65f) {
                        // Accept both standard Views with drawables AND Litho ComponentHosts
                        // (which mount avatar/heart/repost/note drawables directly with no background).
                        boolean isLithoHost = v.getClass().getName().contains("ComponentHost");
                        if (isLithoHost || !(v instanceof ViewGroup) || hasDrawableContent(v)) {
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
                collectBubbles(activity, g.getChildAt(i), rw, rh, mediaBottom, d, out, depth + 1);
            }
        }
    }

    private static boolean containsExcludedControl(Activity activity, View root) {
        if (root == null) return false;
        if (isExcludedControl(activity, root)) return true;
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (containsExcludedControl(activity, g.getChildAt(i))) return true;
            }
        }
        return false;
    }

    private static boolean isExcludedControl(Activity activity, View v) {
        String cn = v.getClass().getName();
        if (TOGGLE_CLASS.equals(cn) || cn.contains("SeekBar")) return true;
        String cnLow = cn.toLowerCase(Locale.US);
        if (cnLow.contains("likeactionview")
                || cnLow.contains("mediaactionsview")
                || cnLow.contains("pageindicator")
                || cnLow.contains("carouselindicator")
                || cnLow.contains("dotindicator")
                || cnLow.contains("username")
                || cnLow.contains("profileheader")
                || cnLow.contains("followbutton")) {
            return true;
        }

        int id = v.getId();
        if (id != View.NO_ID && id > 0) {
            try {
                String name = activity.getResources().getResourceEntryName(id).toLowerCase(Locale.US);
                if ("indicator_background_view".equals(name)
                        || name.contains("tag_indicator")
                        || name.contains("people_tag")
                        || "slideout_iconview_icon".equals(name)
                        || name.contains("mute")
                        || name.contains("sound_button")
                        || name.contains("countdown")
                        || name.contains("timer")
                        || name.contains("like_heart")
                        || name.contains("like_action")
                        || name.contains("double_tap")
                        || name.contains("media_actions")
                        || name.contains("video_states")
                        || name.contains("carousel_indicator")
                        || name.contains("page_indicator")
                        || name.contains("media_indicator")
                        || name.contains("carousel_index")
                        || name.contains("pagination")
                        || name.equals("row_feed_view_group_buttons")
                        || name.contains("button_like")
                        || name.contains("button_comment")
                        || name.contains("button_share")
                        || name.contains("button_repost")
                        || name.contains("button_save")
                        || name.contains("ufi")
                        || name.contains("like_count")
                        || name.contains("comment_count")
                        || name.contains("share_count")
                        || name.contains("repost_count")
                        || name.contains("feedback_action")
                        // Protect author names, feed headers, follow buttons, and captions from shrinking.
                        || name.contains("profile_name")
                        || name.contains("username")
                        || name.contains("author")
                        || name.contains("feed_header")
                        || name.contains("media_header")
                        || name.contains("row_feed_header")
                        || name.contains("follow_button")
                        || name.contains("caption")
                        || name.contains("secondary_label")
                        || name.contains("subtitle")
                        || name.contains("timestamp")) {
                    return true;
                }
            } catch (Throwable ignored) {}
        }

        CharSequence desc = v.getContentDescription();
        if (desc != null && desc.length() <= 64) {
            String low = desc.toString().trim().toLowerCase(Locale.US);
            if (low.equals("tag") || low.equals("tags") || low.equals("tagged")
                    || low.equals("view tags") || low.equals("people")
                    || low.equals("mute") || low.equals("unmute")
                    || low.equals("turn sound on") || low.equals("turn sound off")
                    || low.equals("audio is muted") || low.equals("audio is on")
                    || low.equals("like") || low.equals("unlike") || low.equals("liked")
                    || low.equals("comment") || low.equals("comments")
                    || low.equals("share") || low.equals("send")
                    || low.equals("repost") || low.equals("reposted")
                    || low.equals("save") || low.equals("saved")
                    || low.equals("unsave") || low.equals("remove from saved")
                    || low.equals("more") || low.equals("more options")
                    || low.startsWith("page ") || low.contains("carousel")
                    || low.startsWith("profile picture of")
                    || low.startsWith("follow ") || low.equals("follow")
                    || low.equals("following") || low.equals("verified")) {
                return true;
            }
        }
        return false;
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
}
