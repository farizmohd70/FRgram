package app.frgram.extension.instagram;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Enhances two post/Reel overlays cleanly without affecting scrolling or other features:
 * 1) HushGram's "Watch again" feed overlay:
 *    - Bigger medium-weight text with a crisp replay icon
 *    - Rounded pill button background following FRgram's menu theme (frosted dark/light or solid)
 *    - Dead-center alignment over the video frame
 *    - Slight blur on the underlying post media (cleared immediately when hidden/replayed)
 * 2) Instagram's "Not interested" & "Don't suggest posts from this account" feedback screens:
 *    - Restores dimmed text & icons to crisp, high-contrast alpha and colors
 *    - Styles the "Undo" button with a clean rounded pill matching FRgram's menu theme
 *    - Adds a smooth frosted blur & translucent scrim over the video behind the overlay
 *    - Restores all original view properties when undone, hidden, or recycled
 */
public final class OverlayBlurFix {

    private static final String PREFS_FILE = "frgram_row_fix";
    private static final String KEY_ENABLED = "overlay_blur_fix";

    private static final long SCAN_INTERVAL_MS = 80L;
    private static final int MAX_DEPTH = 36;
    private static final float WATCH_BLUR_DP = 5f;
    private static final float TOMBSTONE_BLUR_DP = 22f;

    private static final String[] TOMBSTONE_PHRASES = {
            "thanks for your feedback",
            "we'll suggest fewer posts",
            "we\u2019ll suggest fewer posts",
            "fewer posts like this",
            "won't suggest posts from",
            "won\u2019t suggest posts from",
            "don't suggest posts from",
            "don\u2019t suggest posts from",
            "suggest fewer posts from",
            "you won't see posts from",
            "you won\u2019t see posts from",
            "we'll show fewer posts",
            "we\u2019ll show fewer posts",
            "manage content preferences",
            "this post made me uncomfortable"
    };

    private static final String[] PRIMARY_PHRASES = {
            "thanks for your feedback",
            "we'll suggest fewer",
            "we\u2019ll suggest fewer",
            "fewer posts like this",
            "won't suggest posts",
            "won\u2019t suggest posts",
            "don't suggest posts",
            "don\u2019t suggest posts",
            "suggest fewer posts",
            "you won't see posts",
            "you won\u2019t see posts",
            "we'll show fewer",
            "we\u2019ll show fewer"
    };

    private static volatile boolean patchInstalled;
    private static volatile boolean callbacksInstalled;
    private static volatile Context appContext;
    private static volatile Boolean cachedEnabled;

    private static long lastScanMs;
    private static int cachedSheetId = -1;
    private static int cachedPagerId = -1;
    private static boolean lithoMethodsResolved;
    private static java.lang.reflect.Method lithoGetTextContentText;
    private static java.lang.reflect.Method lithoGetTextContent;
    private static java.lang.reflect.Method lithoGetContentDescriptions;
    private static java.lang.reflect.Method lithoGetDrawables;

    private static final int[] LOC_A = new int[2];
    private static final int[] LOC_B = new int[2];

    private static final WeakHashMap<Activity, ViewTreeObserver.OnPreDrawListener> watchers =
            new WeakHashMap<>();
    private static final WeakHashMap<View, WatchState> watchStates = new WeakHashMap<>();
    private static final WeakHashMap<View, TombstoneState> tombstoneStates = new WeakHashMap<>();
    private static final List<WeakReference<View>> activeWatch = new ArrayList<>(4);
    private static final List<WeakReference<View>> activeTombstones = new ArrayList<>(4);

    private OverlayBlurFix() {}

    public static void install(Context context) {
        patchInstalled = true;
        ensureInstalled(context);
    }

    public static boolean isPatchInstalled() {
        return patchInstalled;
    }

    public static boolean isEnabled(Context context) {
        Boolean cached = cachedEnabled;
        if (cached != null) return cached;
        try {
            Context c = context != null ? context : appContext;
            if (c == null) return true;
            boolean val = c.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .getBoolean(KEY_ENABLED, true);
            cachedEnabled = val;
            return val;
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static void setEnabled(Context context, boolean enabled) {
        cachedEnabled = enabled;
        try {
            Context c = context != null ? context : appContext;
            if (c == null) return;
            c.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .edit().putBoolean(KEY_ENABLED, enabled).apply();
        } catch (Throwable ignored) {}
        if (!enabled) {
            restoreAll();
        }
    }

    private static void ensureInstalled(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        if (app != null) appContext = app;
        if (callbacksInstalled) return;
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

    private static void attach(final Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        if (watchers.containsKey(activity)) return;
        try {
            final View decor = activity.getWindow().getDecorView();
            ViewTreeObserver.OnPreDrawListener listener = () -> {
                if (!activity.isFinishing() && !activity.isDestroyed()) {
                    if (isEnabled(activity)) {
                        if (tick(activity)) {
                            return false;
                        }
                    } else if (!activeWatch.isEmpty() || !activeTombstones.isEmpty()) {
                        restoreAll();
                    }
                }
                return true;
            };
            decor.getViewTreeObserver().addOnPreDrawListener(listener);
            watchers.put(activity, listener);
            redirectTaps(activity);
        } catch (Throwable ignored) {}
    }

    /**
     * A touch anywhere on a Watch again screen is handed to Instagram as a touch on the Watch again button.
     * The whole gesture moves by the same amount, so a drag still scrolls the feed.
     */
    private static void redirectTaps(Activity activity) {
        Window window = activity.getWindow();
        Window.Callback original = window.getCallback();
        if (original == null) return;
        final float[] shift = new float[2];
        final boolean[] shifting = new boolean[1];
        window.setCallback((Window.Callback) Proxy.newProxyInstance(Window.Callback.class.getClassLoader(),
                new Class<?>[]{Window.Callback.class}, (proxy, method, args) -> {
                    MotionEvent moved = null;
                    if (method.getName().equals("dispatchTouchEvent")) {
                        try {
                            MotionEvent event = (MotionEvent) args[0];
                            if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                                shifting[0] = isEnabled(activity)
                                        && watchButtonShift(activity, event.getX(), event.getY(), shift);
                            }
                            if (shifting[0]) {
                                moved = MotionEvent.obtain(event);
                                moved.offsetLocation(shift[0], shift[1]);
                                args = new Object[]{moved};
                            }
                        } catch (Throwable ignored) {}
                    }
                    try {
                        return method.invoke(original, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    } finally {
                        if (moved != null) moved.recycle();
                    }
                }));
    }

    /** Fills [shift] when a touch at this point belongs on a Watch again button instead. */
    private static boolean watchButtonShift(Activity activity, float x, float y, float[] shift) {
        for (int i = 0; i < activeWatch.size(); i++) {
            View button = activeWatch.get(i).get();
            WatchState state = button != null ? watchStates.get(button) : null;
            if (state == null || !isEffectivelyVisible(button)) continue;
            View card = state.mediaRoot.get();
            Rect area = new Rect();
            Rect target = new Rect();
            if (card == null || !card.getGlobalVisibleRect(area) || !area.contains((int) x, (int) y)
                    || !button.getGlobalVisibleRect(target) || target.contains((int) x, (int) y)) {
                continue;
            }
            // The bars over the feed, and the post's name and menu, keep their own taps.
            View hit = clickableAt(activity.getWindow().getDecorView(), (int) x, (int) y);
            if (hit != null && (!sharesBranch(card, hit) || inHeader(activity, hit))) continue;
            shift[0] = target.exactCenterX() - x;
            shift[1] = target.exactCenterY() - y;
            return true;
        }
        return false;
    }

    /** The front-most clickable view at a point of the window. */
    private static View clickableAt(View v, int x, int y) {
        Rect r = new Rect();
        if (v.getVisibility() != View.VISIBLE || !v.getGlobalVisibleRect(r) || !r.contains(x, y)) return null;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = g.getChildCount() - 1; i >= 0; i--) {
                View found = clickableAt(g.getChildAt(i), x, y);
                if (found != null) return found;
            }
        }
        return v.isClickable() ? v : null;
    }

    /** Whether one of the two holds the other. */
    private static boolean sharesBranch(View a, View b) {
        for (Object v = a; v instanceof View; v = ((View) v).getParent()) if (v == b) return true;
        for (Object v = b; v instanceof View; v = ((View) v).getParent()) if (v == a) return true;
        return false;
    }

    private static boolean inHeader(Activity activity, View v) {
        int header = activity.getResources().getIdentifier("row_feed_profile_header", "id", activity.getPackageName());
        for (Object p = v; header != 0 && p instanceof View; p = ((View) p).getParent()) {
            if (((View) p).getId() == header) return true;
        }
        return false;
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
        if (cachedSheetId < 0) {
            cachedSheetId = activity.getResources().getIdentifier(
                    "layout_container_bottom_sheet", "id", activity.getPackageName());
        }
        if (cachedPagerId < 0) {
            cachedPagerId = activity.getResources().getIdentifier(
                    "clips_viewer_view_pager", "id", activity.getPackageName());
        }
    }

    private static boolean tick(Activity activity) {
        boolean cancelDraw = false;
        try {
            // Re-enforce & clean up currently tracked overlays every frame (0 allocations).
            String themeTag = currentThemeTag(activity);
            for (int i = activeWatch.size() - 1; i >= 0; i--) {
                View v = activeWatch.get(i).get();
                WatchState st = v != null ? watchStates.get(v) : null;
                if (v == null || st == null || !isEffectivelyVisible(v) || !isWatchAgainText(v)) {
                    if (st != null) st.restore();
                    if (v != null) watchStates.remove(v);
                    activeWatch.remove(i);
                } else if (applyWatchStyle(activity, (TextView) v, st, themeTag)) {
                    cancelDraw = true;
                }
            }

            for (int i = activeTombstones.size() - 1; i >= 0; i--) {
                View overlay = activeTombstones.get(i).get();
                TombstoneState st = overlay != null ? tombstoneStates.get(overlay) : null;
                if (overlay == null || st == null || !isEffectivelyVisible(overlay)
                        || !containsTombstoneText(overlay, 0)) {
                    if (st != null) st.restore();
                    if (overlay != null) tombstoneStates.remove(overlay);
                    activeTombstones.remove(i);
                } else {
                    enforceTombstoneStyle(activity, overlay, st, themeTag);
                }
            }

            long now = SystemClock.uptimeMillis();
            if (now - lastScanMs < (FeedScroll.busy(activity) ? 500L : SCAN_INTERVAL_MS)) return cancelDraw;
            lastScanMs = now;

            ensureIds(activity);
            View content = activity.findViewById(android.R.id.content);
            if (content == null) return cancelDraw;

            if (scanTree(activity, content, themeTag, 0, false)) {
                cancelDraw = true;
            }
        } catch (Throwable ignored) {}
        return cancelDraw;
    }

    private static void restoreAll() {
        try {
            for (WatchState st : watchStates.values()) {
                if (st != null) st.restore();
            }
            watchStates.clear();
            activeWatch.clear();
        } catch (Throwable ignored) {}
        try {
            for (TombstoneState st : tombstoneStates.values()) {
                if (st != null) st.restore();
            }
            tombstoneStates.clear();
            activeTombstones.clear();
        } catch (Throwable ignored) {}
    }

    private static boolean scanTree(Activity activity, View v, String themeTag, int depth, boolean insideReels) {
        if (v == null || depth > MAX_DEPTH || v.getVisibility() != View.VISIBLE) return false;
        int id = v.getId();
        if (id != View.NO_ID && id == cachedSheetId) return false;
        if (id != View.NO_ID && id == cachedPagerId) {
            insideReels = true;
        }

        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            CharSequence cs = tv.getText();
            if (cs != null) {
                int len = cs.length();
                if (!insideReels && len >= 9 && len <= 16 && isWatchAgainText(tv)) {
                    return handleWatchAgain(activity, tv, themeTag);
                }
                if (len >= 16 && len <= 160 && matchesTombstonePhrase(cs)) {
                    handleTombstone(activity, tv, themeTag);
                    return false;
                }
            }
            return false;
        }

        // Check contentDescription on non-TextView Litho/RenderCore feedback rows
        CharSequence cd = v.getContentDescription();
        if (cd != null && cd.length() >= 14 && cd.length() <= 320 && matchesTombstonePhrase(cd)) {
            handleTombstone(activity, v, themeTag);
            return false;
        }

        // Check Litho/RenderCore ComponentHost text items (used in Instagram 460 Reels)
        if (matchesLithoText(v)) {
            handleTombstone(activity, v, themeTag);
            return false;
        }

        boolean cancelDraw = false;
        if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            int count = vg.getChildCount();
            for (int i = 0; i < count; i++) {
                View c = vg.getChildAt(i);
                if (c != null && c.getVisibility() == View.VISIBLE) {
                    if (scanTree(activity, c, themeTag, depth + 1, insideReels)) {
                        cancelDraw = true;
                    }
                }
            }
        }
        return cancelDraw;
    }

    private static void ensureLithoMethods(Class<?> cls) {
        if (lithoMethodsResolved) return;
        lithoMethodsResolved = true;
        try { lithoGetTextContentText = cls.getMethod("getTextContentText"); } catch (Throwable ignored) {}
        try { lithoGetTextContent = cls.getMethod("getTextContent"); } catch (Throwable ignored) {}
        try { lithoGetContentDescriptions = cls.getMethod("getContentDescriptions"); } catch (Throwable ignored) {}
        try { lithoGetDrawables = cls.getMethod("getDrawables"); } catch (Throwable ignored) {}
    }

    private static boolean listMatchesTombstone(Object obj) {
        if (!(obj instanceof List<?>)) return false;
        List<?> list = (List<?>) obj;
        for (int i = 0; i < list.size(); i++) {
            Object item = list.get(i);
            if (item instanceof CharSequence) {
                if (matchesTombstonePhrase((CharSequence) item)) return true;
            } else if (item != null) {
                try {
                    java.lang.reflect.Method m = item.getClass().getMethod("getTextList");
                    Object inner = m.invoke(item);
                    if (inner instanceof List<?>) {
                        List<?> il = (List<?>) inner;
                        for (int j = 0; j < il.size(); j++) {
                            Object s = il.get(j);
                            if (s instanceof CharSequence && matchesTombstonePhrase((CharSequence) s)) {
                                return true;
                            }
                        }
                    }
                } catch (Throwable ignored) {}
            }
        }
        return false;
    }

    private static boolean matchesLithoText(View v) {
        String cn = v.getClass().getName();
        if (!cn.contains("ComponentHost")) return false;
        try {
            ensureLithoMethods(v.getClass());
            if (lithoGetTextContentText != null && listMatchesTombstone(lithoGetTextContentText.invoke(v))) {
                return true;
            }
            if (lithoGetContentDescriptions != null && listMatchesTombstone(lithoGetContentDescriptions.invoke(v))) {
                return true;
            }
            if (lithoGetTextContent != null && listMatchesTombstone(lithoGetTextContent.invoke(v))) {
                return true;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static boolean isWatchAgainText(View v) {
        if (!(v instanceof TextView)) return false;
        CharSequence cs = ((TextView) v).getText();
        if (cs == null) return false;
        String s = cs.toString().trim().toLowerCase(Locale.US);
        return "watch again".equals(s);
    }

    private static boolean matchesTombstonePhrase(CharSequence cs) {
        if (cs == null) return false;
        String s = cs.toString().trim().toLowerCase(Locale.US);
        for (String phrase : TOMBSTONE_PHRASES) {
            if (s.contains(phrase)) return true;
        }
        return false;
    }

    private static boolean containsPrimaryPhrase(CharSequence cs) {
        if (cs == null) return false;
        String s = cs.toString().trim().toLowerCase(Locale.US);
        for (String phrase : PRIMARY_PHRASES) {
            if (s.contains(phrase)) return true;
        }
        return false;
    }

    private static boolean containsTombstoneText(View v, int depth) {
        if (v == null || depth > 16 || v.getVisibility() != View.VISIBLE) return false;
        if (v instanceof TextView) {
            if (matchesTombstonePhrase(((TextView) v).getText())) return true;
        } else {
            if (matchesTombstonePhrase(v.getContentDescription())) return true;
            if (matchesLithoText(v)) return true;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (containsTombstoneText(g.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    private static boolean isEffectivelyVisible(View v) {
        if (v == null || !v.isAttachedToWindow() || !v.isShown()) return false;
        return v.getWidth() > 0 && v.getHeight() > 0;
    }

    private static String currentThemeTag(Context context) {
        boolean dark = FrostedGlassMenus.resolveDarkFrost(context, true);
        boolean solid = FrostedGlassMenus.isSolidTheme(context);
        boolean amoled = FrostedGlassMenus.isAmoledTheme(context);
        return (dark ? "D" : "L") + ":" + (solid ? "S" : "F") + ":" + (amoled ? "A" : "N");
    }

    // =========================================================================
    // 1) "Watch again" feed post overlay
    // =========================================================================

    private static boolean handleWatchAgain(Activity activity, TextView tv, String themeTag) {
        if (!isEffectivelyVisible(tv)) return false;
        ViewGroup mediaRoot = findWatchMediaRoot(activity, tv);
        if (mediaRoot == null) return false;

        WatchState st = watchStates.get(tv);
        if (st == null) {
            st = new WatchState(tv, mediaRoot);
            watchStates.put(tv, st);
            activeWatch.add(new WeakReference<>(tv));
        } else {
            st.mediaRoot = new WeakReference<>(mediaRoot);
        }
        return applyWatchStyle(activity, tv, st, themeTag);
    }

    private static ViewGroup findWatchMediaRoot(Activity activity, View tv) {
        int screenW = activity.getResources().getDisplayMetrics().widthPixels;
        ViewGroup best = null;
        ViewParent p = tv.getParent();
        for (int up = 0; up < 8 && p instanceof ViewGroup; up++, p = p.getParent()) {
            ViewGroup g = (ViewGroup) p;
            String cn = g.getClass().getName();
            if (cn.contains("RecyclerView") || cn.contains("ListView")
                    || cn.contains("ScrollView") || cn.contains("ViewPager")) {
                break;
            }
            if (g.getId() == android.R.id.content) break;
            if (g.getWidth() >= screenW * 0.5f && g.getHeight() >= g.getWidth() * 0.3f) {
                best = g;
                if (hasMediaDescendant(g, tv, 0)) {
                    // Check if direct parent already tightly matches media bounds
                    String resName = safeResName(activity, g);
                    if ("media_group".equals(resName) || "video_container".equals(resName)) {
                        return g;
                    }
                }
            }
        }
        if (best != null && hasMediaDescendant(best, tv, 0)) {
            return best;
        }
        return null;
    }

    private static boolean hasMediaDescendant(View v, View exclude, int depth) {
        if (v == null || v == exclude || depth > 16) return false;
        if (isMediaView(v)) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (hasMediaDescendant(g.getChildAt(i), exclude, depth + 1)) return true;
            }
        }
        return false;
    }

    private static boolean isMediaView(View v) {
        if (v instanceof TextureView || v instanceof SurfaceView) return true;
        String cn = v.getClass().getName();
        return cn.contains("IgProgressImageView") || cn.contains("IgImageView")
                || cn.contains("SimpleZoomableViewContainer");
    }

    private static boolean applyWatchStyle(Activity activity, TextView tv, WatchState st, String themeTag) {
        float d = activity.getResources().getDisplayMetrics().density;
        boolean dark = FrostedGlassMenus.resolveDarkFrost(activity, true);
        boolean solid = FrostedGlassMenus.isSolidTheme(activity);
        boolean layoutChanged = false;

        if (!themeTag.equals(st.appliedThemeTag)) {
            st.appliedThemeTag = themeTag;
            layoutChanged = true;

            int bgFill;
            int strokeColor;
            int textColor;
            int rippleColor;

            if (solid) {
                bgFill = FrostedGlassMenus.resolveSolidColor(activity, dark);
                strokeColor = dark ? 0x38FFFFFF : 0x26000000;
                textColor = dark ? 0xFFFFFFFF : 0xFF14171A;
                rippleColor = dark ? 0x28FFFFFF : 0x1A000000;
            } else if (dark) {
                bgFill = 0xB81D232B;
                strokeColor = 0x4DFFFFFF;
                textColor = 0xFFFFFFFF;
                rippleColor = 0x33FFFFFF;
            } else {
                bgFill = 0xCCF4F6FA;
                strokeColor = 0x66FFFFFF;
                textColor = 0xFF111418;
                rippleColor = 0x22000000;
            }

            GradientDrawable shape = new GradientDrawable();
            shape.setShape(GradientDrawable.RECTANGLE);
            shape.setColor(bgFill);
            shape.setCornerRadius(999f * d);
            shape.setStroke(Math.max(1, Math.round(1f * d)), strokeColor);

            Drawable bg;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                GradientDrawable mask = new GradientDrawable();
                mask.setShape(GradientDrawable.RECTANGLE);
                mask.setColor(Color.WHITE);
                mask.setCornerRadius(999f * d);
                bg = new RippleDrawable(ColorStateList.valueOf(rippleColor), shape, mask);
            } else {
                bg = shape;
            }

            tv.setBackground(bg);
            tv.setTextColor(textColor);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f);
            tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
            tv.setIncludeFontPadding(false);
            tv.setAllCaps(false);
            tv.setSingleLine(true);
            tv.setGravity(Gravity.CENTER);
            tv.setMinimumWidth(0);
            tv.setMinimumHeight(0);
            tv.setAlpha(1f);
            tv.setClickable(true);
            tv.setFocusable(true);
            tv.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                tv.setElevation(6f * d);
                tv.setClipToOutline(false);
            }

            int padH = Math.round(22f * d);
            int padV = Math.round(11f * d);
            tv.setPadding(padH, padV, padH, padV);

            ReplayIconDrawable icon = new ReplayIconDrawable(textColor, d);
            int iconSize = Math.round(19f * d);
            icon.setBounds(0, 0, iconSize, iconSize);
            tv.setCompoundDrawablesRelative(icon, null, null, null);
            tv.setCompoundDrawablePadding(Math.round(8f * d));
        } else if (tv.getAlpha() < 0.99f) {
            tv.setAlpha(1f);
        }

        // Prevent top/bottom clipping from fixed-height LayoutParams or clipped parents
        ViewGroup.LayoutParams anyLp = tv.getLayoutParams();
        if (anyLp != null) {
            boolean lpChanged = false;
            if (anyLp.width != ViewGroup.LayoutParams.WRAP_CONTENT) {
                anyLp.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                lpChanged = true;
            }
            if (anyLp.height != ViewGroup.LayoutParams.WRAP_CONTENT) {
                anyLp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                lpChanged = true;
            }
            if (anyLp instanceof FrameLayout.LayoutParams) {
                FrameLayout.LayoutParams flp = (FrameLayout.LayoutParams) anyLp;
                if (flp.gravity != Gravity.CENTER) {
                    flp.gravity = Gravity.CENTER;
                    lpChanged = true;
                }
                if (flp.leftMargin != 0 || flp.topMargin != 0 || flp.rightMargin != 0 || flp.bottomMargin != 0) {
                    flp.setMargins(0, 0, 0, 0);
                    lpChanged = true;
                }
            }
            if (lpChanged) {
                tv.setLayoutParams(anyLp);
                tv.requestLayout();
                layoutChanged = true;
            }
        }

        ViewGroup mediaRoot = st.mediaRoot.get();
        // Unclip every parent container between tv and mediaRoot so the full pill is never cut off
        ViewParent upClip = tv.getParent();
        for (int i = 0; i < 6 && upClip instanceof ViewGroup; i++) {
            ViewGroup g = (ViewGroup) upClip;
            String cn = g.getClass().getName();
            if (cn.contains("RecyclerView") || cn.contains("ListView")
                    || cn.contains("ScrollView") || cn.contains("ViewPager")
                    || g.getId() == android.R.id.content) {
                break;
            }
            st.saveClipState(g);
            if (g.getClipChildren()) g.setClipChildren(false);
            if (g.getClipToPadding()) g.setClipToPadding(false);
            if (g != mediaRoot) {
                ViewGroup.LayoutParams glp = g.getLayoutParams();
                if (glp != null && glp.height > 0 && tv.getHeight() > 0 && glp.height < tv.getHeight() + Math.round(4f * d)) {
                    st.saveHeightState(g);
                    glp.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                    g.setLayoutParams(glp);
                    layoutChanged = true;
                }
            }
            if (g == mediaRoot) break;
            upClip = g.getParent();
        }

        if (mediaRoot != null && mediaRoot.getWidth() > 0 && mediaRoot.getHeight() > 0
                && tv.getWidth() > 0 && tv.getHeight() > 0) {
            tv.getLocationInWindow(LOC_A);
            mediaRoot.getLocationInWindow(LOC_B);
            float curCx = LOC_A[0] + tv.getWidth() * 0.5f;
            float curCy = LOC_A[1] + tv.getHeight() * 0.5f;
            float targetCx = LOC_B[0] + mediaRoot.getWidth() * 0.5f;
            float targetCy = LOC_B[1] + mediaRoot.getHeight() * 0.5f;
            float nextTx = tv.getTranslationX() + (targetCx - curCx);
            float nextTy = tv.getTranslationY() + (targetCy - curCy);
            if (Math.abs(nextTx - tv.getTranslationX()) > 0.75f) {
                tv.setTranslationX(nextTx);
                layoutChanged = true;
            }
            if (Math.abs(nextTy - tv.getTranslationY()) > 0.75f) {
                tv.setTranslationY(nextTy);
                layoutChanged = true;
            }
        }

        // Apply slight blur to underlying video/photo media only (never buttons or overlay)
        if (Build.VERSION.SDK_INT >= 31 && mediaRoot != null) {
            float blurPx = Math.max(2f, WATCH_BLUR_DP * d);
            List<View> targets = new ArrayList<>(4);
            collectBlurTargets(mediaRoot, tv, targets, 0);
            for (View target : targets) {
                if (!st.containsBlurred(target)) {
                    st.addBlurred(target);
                }
                try {
                    target.setRenderEffect(
                            RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP));
                } catch (Throwable ignored) {}
            }
        }

        if (layoutChanged && st.settleFrames < 2) {
            st.settleFrames++;
            return true;
        }
        return false;
    }

    private static void collectBlurTargets(View node, View protectView, List<View> out, int depth) {
        if (node == null || depth > 16 || node.getVisibility() != View.VISIBLE) return;
        if (node == protectView || isAncestorOf(node, protectView)) {
            if (node instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) node;
                for (int i = 0; i < g.getChildCount(); i++) {
                    collectBlurTargets(g.getChildAt(i), protectView, out, depth + 1);
                }
            }
            return;
        }
        if (node instanceof TextureView || node instanceof SurfaceView) {
            if (node.getWidth() > 0 && node.getHeight() > 0) {
                out.add(node);
            }
            return;
        }
        String cn = node.getClass().getName();
        if (cn.contains("IgProgressImageView")) {
            if (node.getWidth() > 0 && node.getHeight() > 0) {
                out.add(node);
            }
            return;
        }
        if (node instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) node;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectBlurTargets(g.getChildAt(i), protectView, out, depth + 1);
            }
        }
    }

    // =========================================================================
    // 2 & 3) "Not interested" & "Don't suggest posts from this account" screens
    // =========================================================================

    private static void handleTombstone(Activity activity, View matchedView, String themeTag) {
        if (!isEffectivelyVisible(matchedView)) return;

        int screenW = activity.getResources().getDisplayMetrics().widthPixels;
        int screenH = activity.getResources().getDisplayMetrics().heightPixels;

        // Walk up to find the tombstone overlay root (stops BEFORE container holding video media)
        ViewGroup overlayRoot = null;
        ViewGroup itemRoot = null;

        View cur = matchedView;
        ViewParent p = matchedView.getParent();
        for (int up = 0; up < 10 && p instanceof ViewGroup; up++, p = p.getParent()) {
            ViewGroup g = (ViewGroup) p;
            String cn = g.getClass().getName();
            if (cn.contains("RecyclerView") || cn.contains("ListView")
                    || cn.contains("ScrollView") || cn.contains("ViewPager")
                    || g.getId() == android.R.id.content) {
                break;
            }
            // If g contains a video TextureView/SurfaceView outside cur, then cur is the overlay root
            // and g is the item root!
            if (hasMediaDescendant(g, cur, 0)) {
                if (overlayRoot == null && cur instanceof ViewGroup) {
                    overlayRoot = (ViewGroup) cur;
                }
                itemRoot = g;
                break;
            }
            if (g.getWidth() >= screenW * 0.6f && g.getHeight() >= screenH * 0.2f) {
                overlayRoot = g;
            }
            cur = g;
        }

        if (overlayRoot == null && matchedView.getParent() instanceof ViewGroup) {
            overlayRoot = (ViewGroup) matchedView.getParent();
        }
        if (overlayRoot == null) return;

        // Also locate a broader itemRoot if we stopped before finding media
        if (itemRoot == null) {
            ViewParent upP = overlayRoot.getParent();
            for (int i = 0; i < 6 && upP instanceof ViewGroup; i++, upP = upP.getParent()) {
                ViewGroup g = (ViewGroup) upP;
                String cn = g.getClass().getName();
                if (cn.contains("RecyclerView") || cn.contains("ListView")
                        || cn.contains("ScrollView") || cn.contains("ViewPager")
                        || g.getId() == android.R.id.content) {
                    break;
                }
                if (hasMediaDescendant(g, overlayRoot, 0)) {
                    itemRoot = g;
                    break;
                }
            }
        }

        TombstoneState st = tombstoneStates.get(overlayRoot);
        if (st == null) {
            st = new TombstoneState(overlayRoot, itemRoot);
            tombstoneStates.put(overlayRoot, st);
            activeTombstones.add(new WeakReference<>(overlayRoot));
        } else if (itemRoot != null) {
            st.itemRoot = new WeakReference<>(itemRoot);
        }
        enforceTombstoneStyle(activity, overlayRoot, st, themeTag);
    }

    private static void enforceTombstoneStyle(Activity activity, View overlayRoot,
                                              TombstoneState st, String themeTag) {
        float d = activity.getResources().getDisplayMetrics().density;
        boolean dark = FrostedGlassMenus.resolveDarkFrost(activity, true);
        boolean solid = FrostedGlassMenus.isSolidTheme(activity);

        boolean themeChanged = !themeTag.equals(st.appliedThemeTag);
        st.appliedThemeTag = themeTag;

        // 1) Make overlay root & its background a crisp translucent frosted scrim
        st.saveAlpha(overlayRoot);
        if (overlayRoot.getAlpha() < 0.99f) {
            overlayRoot.setAlpha(1f);
        }
        if (themeChanged || !(overlayRoot.getBackground() instanceof ScrimMarkerDrawable)) {
            st.saveBackground(overlayRoot);
            int scrimColor;
            if (solid) {
                scrimColor = FrostedGlassMenus.resolveSolidColor(activity, dark);
            } else if (dark) {
                scrimColor = 0xAA0C1015;
            } else {
                scrimColor = 0xCCF4F6FA;
            }
            overlayRoot.setBackground(new ScrimMarkerDrawable(scrimColor));
        }

        // Also ensure no parent wrapper between overlayRoot and itemRoot dims it out
        ViewGroup itemRoot = st.itemRoot != null ? st.itemRoot.get() : null;
        ViewParent anc = overlayRoot.getParent();
        for (int i = 0; i < 4 && anc instanceof ViewGroup && anc != itemRoot; i++, anc = anc.getParent()) {
            ViewGroup ag = (ViewGroup) anc;
            String cn = ag.getClass().getName();
            if (cn.contains("RecyclerView") || cn.contains("ViewPager")) break;
            if (ag.getAlpha() < 0.99f) {
                st.saveAlpha(ag);
                ag.setAlpha(1f);
            }
        }

        // 2) Brighten all dimmed text and icons inside the tombstone overlay
        int primaryText = dark ? 0xFFFFFFFF : 0xFF111418;
        int secondaryText = dark ? 0xFFF0F3F8 : 0xFF1E242D;
        int labelText = dark ? 0xFFD5DCE6 : 0xFF47505E;
        int undoBg = solid
                ? (dark ? 0xFF282E38 : 0xFFE5E8EE)
                : (dark ? 0x33FFFFFF : 0x1F000000);
        int undoBorder = dark ? 0x66FFFFFF : 0x33000000;

        brightenDescendants(overlayRoot, st, themeChanged, d, dark,
                primaryText, secondaryText, labelText, undoBg, undoBorder, 0);

        // 3) Apply strong frosted blur to background media behind the tombstone overlay
        if (Build.VERSION.SDK_INT >= 31 && itemRoot != null) {
            float blurPx = Math.max(4f, TOMBSTONE_BLUR_DP * d);
            List<View> targets = new ArrayList<>(4);
            collectBlurTargets(itemRoot, overlayRoot, targets, 0);
            for (View target : targets) {
                if (!st.containsBlurred(target)) {
                    st.addBlurred(target);
                }
                try {
                    target.setRenderEffect(
                            RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP));
                } catch (Throwable ignored) {}
            }
        }
    }

    private static void brightenDescendants(View v, TombstoneState st, boolean themeChanged,
                                            float d, boolean dark,
                                            int primaryText, int secondaryText, int labelText,
                                            int undoBg, int undoBorder, int depth) {
        if (v == null || depth > 14 || v.getVisibility() != View.VISIBLE) return;

        if (v.getAlpha() < 0.99f) {
            st.saveAlpha(v);
            v.setAlpha(1f);
        }

        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            CharSequence cs = tv.getText();
            String s = cs != null ? cs.toString().trim().toLowerCase(Locale.US) : "";

            st.saveTextView(tv);
            if ("undo".equals(s)) {
                tv.setTextColor(primaryText);
                tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
                if (themeChanged || !(tv.getBackground() instanceof UndoPillDrawable)) {
                    st.saveBackground(tv);
                    st.savePadding(tv);
                    UndoPillDrawable pill = new UndoPillDrawable(undoBg, undoBorder, d);
                    tv.setBackground(pill);
                    int ph = Math.round(20f * d);
                    int pv = Math.round(8f * d);
                    tv.setPadding(ph, pv, ph, pv);
                }
                tv.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT);
            } else if ("more options".equals(s)) {
                tv.setTextColor(labelText);
                tv.setShadowLayer(dark ? 3f : 0f, 0f, dark ? 1f : 0f, dark ? 0x66000000 : Color.TRANSPARENT);
            } else if (containsPrimaryPhrase(cs)) {
                tv.setTextColor(primaryText);
                tv.setShadowLayer(dark ? 4f : 0f, 0f, dark ? 1f : 0f, dark ? 0x80000000 : Color.TRANSPARENT);
            } else if (!TextUtils.isEmpty(s)) {
                tv.setTextColor(secondaryText);
                tv.setShadowLayer(dark ? 3f : 0f, 0f, dark ? 1f : 0f, dark ? 0x66000000 : Color.TRANSPARENT);
            }
            return;
        }

        if (v instanceof ImageView) {
            ImageView iv = (ImageView) v;
            st.saveImageView(iv);
            iv.setImageAlpha(255);
            iv.setColorFilter(new PorterDuffColorFilter(primaryText, PorterDuff.Mode.SRC_IN));
            return;
        }

        if (v instanceof ViewGroup) {
            if (v.getClass().getName().contains("ComponentHost")) {
                brightenLithoDrawables(v, st, primaryText);
            }
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                brightenDescendants(g.getChildAt(i), st, themeChanged, d, dark,
                        primaryText, secondaryText, labelText, undoBg, undoBorder, depth + 1);
            }
        }
    }

    private static void brightenLithoDrawables(View v, TombstoneState st, int primaryText) {
        try {
            ensureLithoMethods(v.getClass());
            if (lithoGetDrawables == null) return;
            Object obj = lithoGetDrawables.invoke(v);
            if (!(obj instanceof List<?>)) return;
            List<?> drawables = (List<?>) obj;
            PorterDuffColorFilter cf = new PorterDuffColorFilter(primaryText, PorterDuff.Mode.SRC_IN);
            for (int i = 0; i < drawables.size(); i++) {
                Object item = drawables.get(i);
                if (!(item instanceof Drawable)) continue;
                Drawable dr = (Drawable) item;
                if (dr instanceof ColorDrawable || dr instanceof GradientDrawable
                        || dr instanceof android.graphics.drawable.ShapeDrawable
                        || dr instanceof ScrimMarkerDrawable || dr instanceof UndoPillDrawable) {
                    continue;
                }
                st.saveDrawable(dr);
                dr.setAlpha(255);
                dr.setColorFilter(cf);
                dr.invalidateSelf();
            }
            v.invalidate();
        } catch (Throwable ignored) {}
    }

    private static boolean isAncestorOf(View possibleAncestor, View target) {
        if (possibleAncestor == null || target == null) return false;
        for (ViewParent p = target.getParent(); p instanceof View; p = p.getParent()) {
            if (p == possibleAncestor) return true;
        }
        return false;
    }

    private static String safeResName(Activity activity, View v) {
        int id = v.getId();
        if (id == View.NO_ID) return "";
        try {
            return activity.getResources().getResourceEntryName(id);
        } catch (Throwable ignored) {
            return "";
        }
    }

    // =========================================================================
    // State holders for clean restoration
    // =========================================================================

    private static final class WatchState {
        final WeakReference<TextView> textView;
        WeakReference<ViewGroup> mediaRoot;
        final List<WeakReference<View>> blurred = new ArrayList<>(4);
        final WeakHashMap<ViewGroup, boolean[]> clipStates = new WeakHashMap<>();
        final WeakHashMap<ViewGroup, Integer> heightStates = new WeakHashMap<>();
        String appliedThemeTag;
        int settleFrames;

        final Drawable origBg;
        final ColorStateList origColors;
        final float origTextSizePx;
        final Typeface origTypeface;
        final int origPadL, origPadT, origPadR, origPadB;
        final float origElevation;
        final float origTx, origTy;
        final Drawable[] origCompounds;
        final int origCompoundPad;
        final int origGravity;
        final boolean origIncludeFontPad;
        final int origMinW, origMinH;
        final boolean origClipToOutline;

        WatchState(TextView tv, ViewGroup mediaRoot) {
            this.textView = new WeakReference<>(tv);
            this.mediaRoot = new WeakReference<>(mediaRoot);
            this.origBg = tv.getBackground();
            this.origColors = tv.getTextColors();
            this.origTextSizePx = tv.getTextSize();
            this.origTypeface = tv.getTypeface();
            this.origPadL = tv.getPaddingLeft();
            this.origPadT = tv.getPaddingTop();
            this.origPadR = tv.getPaddingRight();
            this.origPadB = tv.getPaddingBottom();
            this.origElevation = Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP ? tv.getElevation() : 0f;
            this.origTx = tv.getTranslationX();
            this.origTy = tv.getTranslationY();
            this.origCompounds = tv.getCompoundDrawablesRelative();
            this.origCompoundPad = tv.getCompoundDrawablePadding();
            this.origGravity = tv.getGravity();
            this.origIncludeFontPad = tv.getIncludeFontPadding();
            this.origMinW = tv.getMinimumWidth();
            this.origMinH = tv.getMinimumHeight();
            this.origClipToOutline = Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP && tv.getClipToOutline();
        }

        void saveClipState(ViewGroup g) {
            if (!clipStates.containsKey(g)) {
                clipStates.put(g, new boolean[]{g.getClipChildren(), g.getClipToPadding()});
            }
        }

        void saveHeightState(ViewGroup g) {
            if (!heightStates.containsKey(g)) {
                ViewGroup.LayoutParams lp = g.getLayoutParams();
                if (lp != null) {
                    heightStates.put(g, lp.height);
                }
            }
        }

        boolean containsBlurred(View v) {
            for (WeakReference<View> ref : blurred) {
                if (ref.get() == v) return true;
            }
            return false;
        }

        void addBlurred(View v) {
            blurred.add(new WeakReference<>(v));
        }

        void restore() {
            if (Build.VERSION.SDK_INT >= 31) {
                for (WeakReference<View> ref : blurred) {
                    View v = ref.get();
                    if (v != null) {
                        try { v.setRenderEffect(null); } catch (Throwable ignored) {}
                    }
                }
            }
            blurred.clear();

            for (java.util.Map.Entry<ViewGroup, boolean[]> e : clipStates.entrySet()) {
                ViewGroup g = e.getKey();
                boolean[] val = e.getValue();
                if (g != null && val != null && val.length == 2) {
                    try {
                        g.setClipChildren(val[0]);
                        g.setClipToPadding(val[1]);
                    } catch (Throwable ignored) {}
                }
            }
            clipStates.clear();

            for (java.util.Map.Entry<ViewGroup, Integer> e : heightStates.entrySet()) {
                ViewGroup g = e.getKey();
                Integer h = e.getValue();
                if (g != null && h != null) {
                    try {
                        ViewGroup.LayoutParams lp = g.getLayoutParams();
                        if (lp != null) {
                            lp.height = h;
                            g.setLayoutParams(lp);
                        }
                    } catch (Throwable ignored) {}
                }
            }
            heightStates.clear();

            TextView tv = textView.get();
            if (tv != null) {
                try {
                    tv.setBackground(origBg);
                    if (origColors != null) tv.setTextColor(origColors);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, origTextSizePx);
                    tv.setTypeface(origTypeface);
                    tv.setPadding(origPadL, origPadT, origPadR, origPadB);
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                        tv.setElevation(origElevation);
                        tv.setClipToOutline(origClipToOutline);
                    }
                    tv.setMinimumWidth(origMinW);
                    tv.setMinimumHeight(origMinH);
                    tv.setTranslationX(origTx);
                    tv.setTranslationY(origTy);
                    if (origCompounds != null && origCompounds.length == 4) {
                        tv.setCompoundDrawablesRelative(origCompounds[0], origCompounds[1], origCompounds[2], origCompounds[3]);
                    }
                    tv.setCompoundDrawablePadding(origCompoundPad);
                    tv.setGravity(origGravity);
                    tv.setIncludeFontPadding(origIncludeFontPad);
                } catch (Throwable ignored) {}
            }
        }
    }

    private static final class TombstoneState {
        final WeakReference<View> overlayRoot;
        WeakReference<ViewGroup> itemRoot;
        String appliedThemeTag;

        final List<WeakReference<View>> blurred = new ArrayList<>(4);
        final Set<View> alphaSaved = java.util.Collections.newSetFromMap(new WeakHashMap<>());
        final WeakHashMap<View, Float> origAlpha = new WeakHashMap<>();
        final WeakHashMap<View, Drawable> origBg = new WeakHashMap<>();
        final WeakHashMap<View, int[]> origPad = new WeakHashMap<>();
        final WeakHashMap<TextView, ColorStateList> origTextColors = new WeakHashMap<>();
        final WeakHashMap<TextView, Typeface> origTypefaces = new WeakHashMap<>();
        final WeakHashMap<ImageView, Integer> origImgAlpha = new WeakHashMap<>();
        final WeakHashMap<ImageView, ColorFilter> origColorFilter = new WeakHashMap<>();
        final Set<View> bgSaved = java.util.Collections.newSetFromMap(new WeakHashMap<>());
        final Set<View> padSaved = java.util.Collections.newSetFromMap(new WeakHashMap<>());
        final Set<TextView> tvSaved = java.util.Collections.newSetFromMap(new WeakHashMap<>());
        final Set<ImageView> ivSaved = java.util.Collections.newSetFromMap(new WeakHashMap<>());
        final Set<Drawable> drSaved = java.util.Collections.newSetFromMap(new WeakHashMap<>());
        final WeakHashMap<Drawable, Integer> origDrAlpha = new WeakHashMap<>();
        final WeakHashMap<Drawable, ColorFilter> origDrFilter = new WeakHashMap<>();

        TombstoneState(View overlayRoot, ViewGroup itemRoot) {
            this.overlayRoot = new WeakReference<>(overlayRoot);
            this.itemRoot = itemRoot != null ? new WeakReference<>(itemRoot) : null;
        }

        boolean containsBlurred(View v) {
            for (WeakReference<View> ref : blurred) {
                if (ref.get() == v) return true;
            }
            return false;
        }

        void addBlurred(View v) {
            blurred.add(new WeakReference<>(v));
        }

        void saveAlpha(View v) {
            if (alphaSaved.add(v)) {
                origAlpha.put(v, v.getAlpha());
            }
        }

        void saveBackground(View v) {
            if (bgSaved.add(v)) {
                origBg.put(v, v.getBackground());
            }
        }

        void savePadding(View v) {
            if (padSaved.add(v)) {
                origPad.put(v, new int[]{v.getPaddingLeft(), v.getPaddingTop(), v.getPaddingRight(), v.getPaddingBottom()});
            }
        }

        void saveTextView(TextView tv) {
            if (tvSaved.add(tv)) {
                origTextColors.put(tv, tv.getTextColors());
                origTypefaces.put(tv, tv.getTypeface());
            }
        }

        void saveImageView(ImageView iv) {
            if (ivSaved.add(iv)) {
                origImgAlpha.put(iv, iv.getImageAlpha());
                origColorFilter.put(iv, iv.getColorFilter());
            }
        }

        void saveDrawable(Drawable dr) {
            if (drSaved.add(dr)) {
                try { origDrAlpha.put(dr, dr.getAlpha()); } catch (Throwable ignored) {}
                try { origDrFilter.put(dr, dr.getColorFilter()); } catch (Throwable ignored) {}
            }
        }

        void restore() {
            if (Build.VERSION.SDK_INT >= 31) {
                for (WeakReference<View> ref : blurred) {
                    View v = ref.get();
                    if (v != null) {
                        try { v.setRenderEffect(null); } catch (Throwable ignored) {}
                    }
                }
            }
            blurred.clear();

            for (View v : alphaSaved) {
                Float a = origAlpha.get(v);
                if (a != null) {
                    try { v.setAlpha(a); } catch (Throwable ignored) {}
                }
            }
            for (View v : bgSaved) {
                try { v.setBackground(origBg.get(v)); } catch (Throwable ignored) {}
            }
            for (View v : padSaved) {
                int[] p = origPad.get(v);
                if (p != null) {
                    try { v.setPadding(p[0], p[1], p[2], p[3]); } catch (Throwable ignored) {}
                }
            }
            for (TextView tv : tvSaved) {
                try {
                    ColorStateList c = origTextColors.get(tv);
                    if (c != null) tv.setTextColor(c);
                    tv.setTypeface(origTypefaces.get(tv));
                    tv.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT);
                } catch (Throwable ignored) {}
            }
            for (ImageView iv : ivSaved) {
                try {
                    Integer ia = origImgAlpha.get(iv);
                    if (ia != null) iv.setImageAlpha(ia);
                    iv.setColorFilter(origColorFilter.get(iv));
                } catch (Throwable ignored) {}
            }
            for (Drawable dr : drSaved) {
                try {
                    Integer a = origDrAlpha.get(dr);
                    if (a != null) dr.setAlpha(a);
                    dr.setColorFilter(origDrFilter.get(dr));
                    dr.invalidateSelf();
                } catch (Throwable ignored) {}
            }
        }
    }

    // =========================================================================
    // Drawables
    // =========================================================================

    private static final class ScrimMarkerDrawable extends ColorDrawable {
        ScrimMarkerDrawable(int color) {
            super(color);
        }
    }

    private static final class UndoPillDrawable extends GradientDrawable {
        UndoPillDrawable(int fill, int stroke, float d) {
            setShape(RECTANGLE);
            setColor(fill);
            setCornerRadius(999f * d);
            setStroke(Math.max(1, Math.round(1f * d)), stroke);
        }
    }

    private static final class ReplayIconDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path playPath = new Path();
        private final RectF arcRect = new RectF(3f, 4f, 21f, 22f);

        ReplayIconDrawable(int color, float d) {
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(2f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);

            playPath.moveTo(13.888f, 10.935f);
            playPath.cubicTo(14.963f, 11.812f, 15.500f, 12.250f, 15.500f, 13.000f);
            playPath.cubicTo(15.500f, 13.750f, 14.963f, 14.188f, 13.888f, 15.065f);
            playPath.cubicTo(13.591f, 15.307f, 13.297f, 15.535f, 13.026f, 15.725f);
            playPath.cubicTo(12.789f, 15.892f, 12.520f, 16.064f, 12.242f, 16.233f);
            playPath.cubicTo(11.169f, 16.885f, 10.633f, 17.211f, 10.152f, 16.850f);
            playPath.cubicTo(9.672f, 16.490f, 9.628f, 15.734f, 9.540f, 14.222f);
            playPath.cubicTo(9.516f, 13.795f, 9.500f, 13.376f, 9.500f, 13.000f);
            playPath.cubicTo(9.500f, 12.624f, 9.516f, 12.205f, 9.540f, 11.778f);
            playPath.cubicTo(9.628f, 10.266f, 9.672f, 9.511f, 10.152f, 9.150f);
            playPath.cubicTo(10.633f, 8.789f, 11.170f, 9.115f, 12.242f, 9.767f);
            playPath.cubicTo(12.520f, 9.936f, 12.789f, 10.108f, 13.026f, 10.275f);
            playPath.cubicTo(13.296f, 10.465f, 13.591f, 10.693f, 13.888f, 10.935f);
            playPath.close();
        }

        @Override
        public void draw(Canvas canvas) {
            int w = getBounds().width();
            int h = getBounds().height();
            if (w <= 0 || h <= 0) return;

            int saved = canvas.save();
            canvas.scale(w / 24f, h / 24f);
            // Play icon & circle are centered at y=13 in the 24x24 viewBox; shift up by 1
            // so the play icon center aligns dead-on with the text midline (y=12).
            canvas.translate(0f, -1f);
            // M10 2h4
            canvas.drawLine(10f, 2f, 14f, 2f, paint);
            // Rounded play triangle
            canvas.drawPath(playPath, paint);
            // M7.5 5.204A9 9 0 1 1 4.204 8.5 (center 12,13 radius 9)
            canvas.drawArc(arcRect, -120f, 330f, false, paint);
            canvas.restoreToCount(saved);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter colorFilter) { paint.setColorFilter(colorFilter); }
        @Override @SuppressWarnings("deprecation") public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
