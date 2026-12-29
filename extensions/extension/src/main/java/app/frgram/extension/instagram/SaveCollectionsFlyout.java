package app.frgram.extension.instagram;

import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.TextureView;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Replaces Instagram's "Save to" / Collections bottom sheet (in Feed, Reels, and everywhere
 * Save is available) with a 4-column x 2-row Menu-themed flyout anchored near the Save button.
 *
 * Features:
 * - Consumes touch events behind the flyout while dragging so Feed/Reels never scroll/swipe.
 * - Prevents HushGram/Instagram from shrinking Reels while the Collections flyout is open.
 * - Orders collections right-to-left (most recent on the right, closest to the finger).
 * - Supports pinning up to 3 collections to the top from FRgram Settings.
 * - Shows a compact bottom-center downward arrowtip to expand/collapse when there are 8+ collections.
 */
public final class SaveCollectionsFlyout {

    private static final String PREFS_FILE = "frgram_row_fix";
    private static final String KEY_ENABLED = "save_collections_flyout";
    private static final String KEY_PINNED = "save_pinned_collections";
    private static final String KEY_KNOWN = "save_known_collections";
    private static final String SEP = "\n";
    public static final int MAX_PINNED = 3;

    private static volatile boolean patchInstalled;
    private static volatile boolean callbacksInstalled;
    private static volatile Context appContext;
    private static int cachedHolderId = -1;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final WeakHashMap<Activity, ViewTreeObserver.OnPreDrawListener> preDrawWatchers =
            new WeakHashMap<>();
    private static final WeakHashMap<Activity, Boolean> wrappedWindows =
            new WeakHashMap<>();
    private static final WeakHashMap<View, Boolean> handledSheets =
            new WeakHashMap<>();

    private static volatile boolean fingerDown;
    private static volatile boolean draggedSinceFlyoutOpen;
    private static volatile boolean sentCancelToOrig;
    private static WeakReference<Window.Callback> lastOrigCallback = new WeakReference<>(null);
    private static MotionEvent lastDownEvent;
    private static volatile float lastTapX = -1f;
    private static volatile float lastTapY = -1f;
    private static volatile float dragStartX = -1f;
    private static volatile float dragStartY = -1f;
    private static volatile float lastMoveX = -1f;
    private static volatile float lastMoveY = -1f;
    private static volatile long lastTapTimeMs;

    private static WeakReference<Dialog> activeFlyout = new WeakReference<>(null);
    private static WeakReference<View> activeSheet = new WeakReference<>(null);
    private static WeakReference<View> suppressedSheet = new WeakReference<>(null);
    private static WeakReference<View> activeHolder = new WeakReference<>(null);
    private static WeakReference<TextView> activeHeader = new WeakReference<>(null);
    private static WeakReference<LinearLayout> activeGridRows = new WeakReference<>(null);
    private static WeakReference<ScrollView> activeScroll = new WeakReference<>(null);
    private static final List<TileHolder> activeTiles = new ArrayList<>();
    private static TileHolder highlightedTile;
    private static boolean tileActionTriggered;
    private static boolean replacingFlyout;

    private static final Rect EMPTY_CLIP = new Rect();
    private static final WeakHashMap<View, Rect> clippedMuteViews = new WeakHashMap<>();
    private static WeakReference<View> hiddenDimmerRef = new WeakReference<>(null);
    private static final class ViewSnap {
        final WeakReference<View> viewRef;
        final int padBottom;
        final float transX;
        final float transY;
        final float scaleX;
        final float scaleY;
        final int bottomMargin;
        final int lpHeight;

        ViewSnap(View v) {
            this.viewRef = new WeakReference<>(v);
            this.padBottom = v.getPaddingBottom();
            this.transX = v.getTranslationX();
            this.transY = v.getTranslationY();
            this.scaleX = v.getScaleX();
            this.scaleY = v.getScaleY();
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            this.lpHeight = lp != null ? lp.height : -999;
            this.bottomMargin = (lp instanceof ViewGroup.MarginLayoutParams)
                    ? ((ViewGroup.MarginLayoutParams) lp).bottomMargin : 0;
        }
    }
    private static final List<ViewSnap> pagerAncestors = new ArrayList<>();
    private static final List<ViewSnap> pagerVideoSnaps = new ArrayList<>();
    private static WeakReference<View> savedTabBarRef = new WeakReference<>(null);
    private static float savedTabBarTransY;
    private static int savedTabBarVis = -1;
    private static boolean hasPagerSnapshot;

    private static boolean hushAboveResolved;
    private static Object hushAboveSettingObj;
    private static Method hushGetMethod;
    private static Method hushSetMethod;
    private static Boolean savedHushAboveState;

    private static final class CollectionItem {
        final String title;
        final View sourceRow;
        final ImageView sourceImage;

        CollectionItem(String title, View sourceRow, ImageView sourceImage) {
            this.title = title;
            this.sourceRow = sourceRow;
            this.sourceImage = sourceImage;
        }
    }

    private static final class TileHolder {
        final LinearLayout tileView;
        final ImageView thumbView;
        final GradientDrawable thumbBg;
        final CollectionItem item;

        TileHolder(LinearLayout tileView, ImageView thumbView, GradientDrawable thumbBg, CollectionItem item) {
            this.tileView = tileView;
            this.thumbView = thumbView;
            this.thumbBg = thumbBg;
            this.item = item;
        }
    }

    private SaveCollectionsFlyout() {}

    public static void install(Context context) {
        patchInstalled = true;
        if (context == null) return;
        Context app = context.getApplicationContext();
        if (app != null) appContext = app;
        if (context instanceof Activity) {
            attach((Activity) context);
        }
        if (callbacksInstalled) return;
        if (!(app instanceof Application)) return;
        callbacksInstalled = true;

        ((Application) app).registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityResumed(Activity activity) { attach(activity); }
            @Override public void onActivityPaused(Activity activity) { detach(activity); dismissActiveFlyout(false); }
            @Override public void onActivityCreated(Activity a, Bundle b) {}
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle out) {}
            @Override public void onActivityDestroyed(Activity a) { detach(a); }
        });
    }

    public static boolean isPatchInstalled() {
        return patchInstalled;
    }

    public static boolean isEnabled(Context context) {
        try {
            Context ctx = context != null ? context : appContext;
            if (ctx == null) return true;
            return ctx.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .getBoolean(KEY_ENABLED, true);
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static void setEnabled(Context context, boolean enabled) {
        try {
            Context ctx = context != null ? context : appContext;
            if (ctx == null) return;
            ctx.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .edit().putBoolean(KEY_ENABLED, enabled).apply();
        } catch (Throwable ignored) {}
    }

    public static List<String> getPinnedCollections(Context context) {
        return readList(context, KEY_PINNED, MAX_PINNED);
    }

    public static void setPinnedCollections(Context context, List<String> names) {
        writeList(context, KEY_PINNED, names, MAX_PINNED);
    }

    public static List<String> getKnownCollections(Context context) {
        return readList(context, KEY_KNOWN, 50);
    }

    private static void saveKnownCollections(Context context, List<CollectionItem> items) {
        try {
            Context ctx = context != null ? context : appContext;
            if (ctx == null || items == null || items.isEmpty()) return;
            Set<String> merged = new LinkedHashSet<>();
            for (CollectionItem it : items) {
                if (it.title != null && !it.title.trim().isEmpty()) {
                    merged.add(it.title.trim());
                }
            }
            for (String prev : getKnownCollections(ctx)) {
                merged.add(prev);
            }
            writeList(ctx, KEY_KNOWN, new ArrayList<>(merged), 50);
        } catch (Throwable ignored) {}
    }

    private static List<String> readList(Context context, String key, int max) {
        List<String> out = new ArrayList<>();
        try {
            Context ctx = context != null ? context : appContext;
            if (ctx == null) return out;
            String raw = ctx.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE).getString(key, "");
            if (raw == null || raw.isEmpty()) return out;
            for (String part : raw.split(SEP)) {
                String t = part.trim();
                if (!t.isEmpty() && !out.contains(t)) {
                    out.add(t);
                    if (out.size() >= max) break;
                }
            }
        } catch (Throwable ignored) {}
        return out;
    }

    private static void writeList(Context context, String key, List<String> list, int max) {
        try {
            Context ctx = context != null ? context : appContext;
            if (ctx == null) return;
            StringBuilder sb = new StringBuilder();
            int count = 0;
            if (list != null) {
                for (String s : list) {
                    if (s == null) continue;
                    String t = s.trim();
                    if (t.isEmpty()) continue;
                    if (count > 0) sb.append(SEP);
                    sb.append(t);
                    count++;
                    if (count >= max) break;
                }
            }
            ctx.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .edit().putString(key, sb.toString()).apply();
        } catch (Throwable ignored) {}
    }

    private static void wrapWindowCallback(final Activity activity) {
        if (wrappedWindows.containsKey(activity)) return;
        try {
            Window window = activity.getWindow();
            if (window == null) return;
            final Window.Callback orig = window.getCallback();
            if (orig == null) return;
            Window.Callback proxy = (Window.Callback) Proxy.newProxyInstance(
                    Window.Callback.class.getClassLoader(),
                    new Class<?>[]{Window.Callback.class},
                    (p, method, args) -> {
                        if ("dispatchTouchEvent".equals(method.getName()) && args != null && args.length == 1
                                && args[0] instanceof MotionEvent) {
                            boolean consume = handleActivityTouch(activity, (MotionEvent) args[0], orig);
                            if (consume) return Boolean.TRUE;
                        }
                        try {
                            return method.invoke(orig, args);
                        } catch (InvocationTargetException e) {
                            throw e.getTargetException();
                        }
                    });
            window.setCallback(proxy);
            wrappedWindows.put(activity, Boolean.TRUE);
        } catch (Throwable ignored) {}
    }

    private static void sendCancelToOrig(Window.Callback orig, MotionEvent src) {
        if (sentCancelToOrig || orig == null || src == null) return;
        sentCancelToOrig = true;
        try {
            MotionEvent cancel = MotionEvent.obtain(src);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            orig.dispatchTouchEvent(cancel);
            cancel.recycle();
        } catch (Throwable ignored) {}
    }

    private static boolean handleActivityTouch(Activity activity, MotionEvent ev, Window.Callback orig) {
        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            fingerDown = true;
            draggedSinceFlyoutOpen = false;
            sentCancelToOrig = false;
            lastOrigCallback = new WeakReference<>(orig);
            if (lastDownEvent != null) {
                lastDownEvent.recycle();
            }
            lastDownEvent = MotionEvent.obtain(ev);
            lastTapX = ev.getRawX();
            lastTapY = ev.getRawY();
            dragStartX = lastTapX;
            dragStartY = lastTapY;
            lastMoveX = lastTapX;
            lastMoveY = lastTapY;
            lastTapTimeMs = SystemClock.uptimeMillis();
            snapshotReelsPager(activity);
            return false;
        }
        Dialog flyout = activeFlyout.get();
        boolean flyoutVisible = flyout != null && flyout.isShowing();
        if (action == MotionEvent.ACTION_MOVE) {
            if (fingerDown && flyoutVisible) {
                float rx = ev.getRawX();
                float ry = ev.getRawY();
                lastMoveX = rx;
                lastMoveY = ry;
                float slop = ViewConfiguration.get(activity).getScaledTouchSlop();
                if (!draggedSinceFlyoutOpen && Math.hypot(rx - dragStartX, ry - dragStartY) > slop) {
                    draggedSinceFlyoutOpen = true;
                }
                if (draggedSinceFlyoutOpen) {
                    updateTileHighlightAt(rx, ry);
                }
                // Stop Feed/Reels behind the flyout from scrolling or swiping while holding/dragging.
                sendCancelToOrig(orig, ev);
                return true;
            }
            return false;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            boolean consume = false;
            if (fingerDown && flyoutVisible) {
                if (action == MotionEvent.ACTION_UP && draggedSinceFlyoutOpen && highlightedTile != null) {
                    triggerCollectionTile(activity, highlightedTile);
                } else {
                    setHighlightedTile(null);
                }
                if (sentCancelToOrig) {
                    consume = true;
                }
            }
            fingerDown = false;
            draggedSinceFlyoutOpen = false;
            sentCancelToOrig = false;
            return consume;
        }
        return false;
    }

    private static void attach(final Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        wrapWindowCallback(activity);
        if (preDrawWatchers.containsKey(activity)) return;
        try {
            View decor = activity.getWindow().getDecorView();
            ViewTreeObserver.OnPreDrawListener listener = () -> {
                checkCollectionsSheet(activity);
                return true;
            };
            decor.getViewTreeObserver().addOnPreDrawListener(listener);
            preDrawWatchers.put(activity, listener);
        } catch (Throwable ignored) {}
    }

    private static void detach(Activity activity) {
        if (activity == null) return;
        ViewTreeObserver.OnPreDrawListener l = preDrawWatchers.remove(activity);
        if (l == null) return;
        try {
            activity.getWindow().getDecorView().getViewTreeObserver().removeOnPreDrawListener(l);
        } catch (Throwable ignored) {}
    }

    private static void checkCollectionsSheet(final Activity activity) {
        if (!patchInstalled || !isEnabled(activity) || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        try {
            if (cachedHolderId < 0) {
                cachedHolderId = activity.getResources().getIdentifier(
                        "layout_container_bottom_sheet", "id", activity.getPackageName());
            }
            int holderId = cachedHolderId;
            if (holderId == 0) return;
            View holder = activity.findViewById(holderId);
            if (!(holder instanceof ViewGroup)) return;
            ViewGroup holderGroup = (ViewGroup) holder;
            if (holder.getVisibility() != View.VISIBLE || holderGroup.getChildCount() == 0) {
                handledSheets.clear();
                return;
            }

            final View sheetRoot = holderGroup.getChildAt(0);
            if (sheetRoot == null) {
                handledSheets.clear();
                return;
            }

            Dialog curFlyout = activeFlyout.get();
            boolean flyoutShowing = curFlyout != null && curFlyout.isShowing();
            if (flyoutShowing || activeSheet.get() == sheetRoot) {
                suppressSheetAndKeepReelFullSize(activity, sheetRoot);
            } else if (savedHushAboveState != null) {
                restoreHushGramReelAboveSheets();
            }

            if (handledSheets.containsKey(sheetRoot)) return;
            if (sheetRoot.getVisibility() != View.VISIBLE) return;

            int verdict = classifyCollectionsSheet(sheetRoot);
            if (verdict < 0) {
                restoreSuppressedSheet(sheetRoot);
                handledSheets.put(sheetRoot, Boolean.TRUE);
                return;
            }
            if (verdict == 0) {
                // The sheet may still be building its content (Reels comments, for example).
                // Never hide or alter an unidentified sheet; only act on a positive match above.
                return;
            }

            handledSheets.put(sheetRoot, Boolean.TRUE);
            activeHolder = new WeakReference<>(holder);
            activeSheet = new WeakReference<>(sheetRoot);
            pauseHushGramReelAboveSheets();
            suppressSheetAndKeepReelFullSize(activity, sheetRoot);
            List<CollectionItem> items = extractCollections(sheetRoot);
            if (items.isEmpty()) {
                retryExtractAndShow(activity, holder, sheetRoot, 0);
            } else {
                showCollectionsFlyout(activity, holder, sheetRoot, items);
            }
        } catch (Throwable ignored) {}
    }

    private static void restoreSuppressedSheet(View sheetRoot) {
        if (savedHushAboveState == null && suppressedSheet.get() != sheetRoot) return;
        restoreHushGramReelAboveSheets();
        restoreMuteButtons();
        restoreBackgroundDimmer();
        if (sheetRoot != null) {
            sheetRoot.setAlpha(1f);
            sheetRoot.setTranslationY(0f);
        }
        suppressedSheet.clear();
    }

    private static void pauseHushGramReelAboveSheets() {
        try {
            if (!hushAboveResolved) {
                hushAboveResolved = true;
                Class<?> cls = Class.forName("app.hushgram.extension.instagram.settings.Settings");
                Field f = cls.getDeclaredField("REEL_ABOVE_SHEETS");
                f.setAccessible(true);
                hushAboveSettingObj = f.get(null);
                if (hushAboveSettingObj != null) {
                    hushGetMethod = hushAboveSettingObj.getClass().getMethod("get");
                    hushSetMethod = hushAboveSettingObj.getClass().getMethod("set", Object.class);
                }
            }
            if (hushAboveSettingObj != null && hushGetMethod != null && hushSetMethod != null
                    && savedHushAboveState == null) {
                Object val = hushGetMethod.invoke(hushAboveSettingObj);
                if (val instanceof Boolean && (Boolean) val) {
                    savedHushAboveState = Boolean.TRUE;
                    hushSetMethod.invoke(hushAboveSettingObj, Boolean.FALSE);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void restoreHushGramReelAboveSheets() {
        try {
            if (savedHushAboveState != null && hushAboveSettingObj != null && hushSetMethod != null) {
                hushSetMethod.invoke(hushAboveSettingObj, savedHushAboveState);
            }
        } catch (Throwable ignored) {}
        savedHushAboveState = null;
    }

    private static void snapshotReelsPager(Activity activity) {
        hasPagerSnapshot = false;
        pagerAncestors.clear();
        pagerVideoSnaps.clear();
        savedTabBarRef.clear();
        savedTabBarVis = -1;
        try {
            int pagerId = activity.getResources().getIdentifier(
                    "clips_viewer_view_pager", "id", activity.getPackageName());
            if (pagerId == 0) return;
            View pager = activity.findViewById(pagerId);
            if (pager == null || !pager.isShown()) return;

            View cur = pager;
            for (int i = 0; i < 10 && cur != null; i++) {
                pagerAncestors.add(new ViewSnap(cur));
                if (cur.getId() == android.R.id.content) break;
                cur = cur.getParent() instanceof View ? (View) cur.getParent() : null;
            }
            if (pager.getWidth() > 0) {
                collectVideoSnapshots(pager, pager.getWidth(), 0);
            }

            int tabId = activity.getResources().getIdentifier(
                    "tab_bar", "id", activity.getPackageName());
            if (tabId != 0) {
                View tabBar = activity.findViewById(tabId);
                if (tabBar != null) {
                    savedTabBarRef = new WeakReference<>(tabBar);
                    savedTabBarTransY = tabBar.getTranslationY();
                    savedTabBarVis = tabBar.getVisibility();
                }
            }
            hasPagerSnapshot = !pagerAncestors.isEmpty();
        } catch (Throwable ignored) {}
    }

    private static void collectVideoSnapshots(View v, int pagerW, int depth) {
        if (depth > 12 || v == null || v.getVisibility() != View.VISIBLE) return;
        if (depth > 0 && v.getWidth() >= pagerW * 0.45f) {
            pagerVideoSnaps.add(new ViewSnap(v));
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectVideoSnapshots(g.getChildAt(i), pagerW, depth + 1);
            }
        }
    }

    private static void applyViewSnaps(List<ViewSnap> snaps) {
        for (ViewSnap snap : snaps) {
            View v = snap.viewRef.get();
            if (v == null) continue;
            if (v.getPaddingBottom() != snap.padBottom) {
                v.setPadding(v.getPaddingLeft(), v.getPaddingTop(),
                        v.getPaddingRight(), snap.padBottom);
            }
            if (Math.abs(v.getTranslationX() - snap.transX) > 0.5f) {
                v.setTranslationX(snap.transX);
            }
            if (Math.abs(v.getTranslationY() - snap.transY) > 0.5f) {
                v.setTranslationY(snap.transY);
            }
            if (Math.abs(v.getScaleX() - snap.scaleX) > 0.01f) {
                v.setScaleX(snap.scaleX);
            }
            if (Math.abs(v.getScaleY() - snap.scaleY) > 0.01f) {
                v.setScaleY(snap.scaleY);
            }
            ViewGroup.LayoutParams lp = v.getLayoutParams();
            boolean lpChanged = false;
            if (lp != null && snap.lpHeight != -999 && lp.height != snap.lpHeight) {
                lp.height = snap.lpHeight;
                lpChanged = true;
            }
            if (lp instanceof ViewGroup.MarginLayoutParams) {
                ViewGroup.MarginLayoutParams mlp = (ViewGroup.MarginLayoutParams) lp;
                if (mlp.bottomMargin != snap.bottomMargin) {
                    mlp.bottomMargin = snap.bottomMargin;
                    lpChanged = true;
                }
            }
            if (lpChanged) {
                v.setLayoutParams(lp);
            }
        }
    }

    private static void suppressSheetAndKeepReelFullSize(Activity activity, View sheetRoot) {
        View decor = activity.getWindow().getDecorView();
        int screenW = decor.getWidth();
        int screenH = decor.getHeight();
        if (sheetRoot != null) {
            if (suppressedSheet.get() != sheetRoot) {
                suppressedSheet = new WeakReference<>(sheetRoot);
            }
            sheetRoot.setAlpha(0f);
            if (screenH > 0) {
                sheetRoot.setTranslationY(screenH * 2f);
            }
            // Once collections are extracted (activeFlyout is showing), mark sheetRoot INVISIBLE so
            // HushGram's GlassTabBar.showsASheet() returns false and doesn't shift/dim the Reel.
            Dialog curFlyout = activeFlyout.get();
            if (curFlyout != null && curFlyout.isShowing() && sheetRoot.getVisibility() == View.VISIBLE) {
                sheetRoot.setVisibility(View.INVISIBLE);
            }
        }
        if (hasPagerSnapshot) {
            applyViewSnaps(pagerAncestors);
            applyViewSnaps(pagerVideoSnaps);
            View tabBar = savedTabBarRef.get();
            if (tabBar != null && savedTabBarVis >= 0) {
                if (tabBar.getVisibility() != savedTabBarVis) {
                    tabBar.setVisibility(savedTabBarVis);
                }
                if (Math.abs(tabBar.getTranslationY() - savedTabBarTransY) > 0.5f) {
                    tabBar.setTranslationY(savedTabBarTransY);
                }
            }
        }
        int pagerId = activity.getResources().getIdentifier(
                "clips_viewer_view_pager", "id", activity.getPackageName());
        if (pagerId != 0) {
            View pager = activity.findViewById(pagerId);
            if (pager != null && pager.isShown()) {
                restoreScaledViews(pager, pager.getWidth(), 0);
            }
        }
        hideMuteButtons(activity, decor, 0, screenW, screenH);
        suppressBackgroundDimmer(activity);
    }

    private static void suppressBackgroundDimmer(Activity activity) {
        try {
            int dimId = activity.getResources().getIdentifier(
                    "background_dimmer", "id", activity.getPackageName());
            if (dimId == 0) return;
            View dimmer = activity.findViewById(dimId);
            if (dimmer != null && dimmer.getVisibility() == View.VISIBLE) {
                hiddenDimmerRef = new WeakReference<>(dimmer);
                if (dimmer.getAlpha() != 0f) {
                    dimmer.setAlpha(0f);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void restoreBackgroundDimmer() {
        View dimmer = hiddenDimmerRef.get();
        if (dimmer != null) {
            dimmer.setAlpha(1f);
        }
        hiddenDimmerRef.clear();
    }

    private static void hideMuteButtons(Activity activity, View v, int depth, int screenW, int screenH) {
        if (depth > 24 || v == null || v.getVisibility() != View.VISIBLE) return;
        boolean isMute = false;
        int id = v.getId();
        if (id != View.NO_ID && id > 0) {
            try {
                String resName = activity.getResources().getResourceEntryName(id);
                if ("layout_container_bottom_sheet".equals(resName) || "tab_bar".equals(resName)) {
                    return;
                }
                String lowName = resName.toLowerCase(Locale.US);
                if (lowName.contains("mute")
                        || lowName.contains("audio_toggle")
                        || lowName.contains("audio_indicator")
                        || lowName.contains("volume_indicator")
                        || lowName.contains("sound_indicator")
                        || "watch_and_comment_audio_toggle_component".equals(resName)
                        || "clips_audio_button".equals(resName)) {
                    isMute = true;
                }
            } catch (Throwable ignored) {}
        }
        float d = activity.getResources().getDisplayMetrics().density;
        int maxPx = Math.round(64f * d);
        if (!isMute && v.getWidth() > 0 && v.getWidth() <= maxPx && v.getHeight() > 0 && v.getHeight() <= maxPx) {
            if (v instanceof ImageView) {
                Drawable dr = ((ImageView) v).getDrawable();
                if (dr != null && dr.getClass().getName().contains("ReelMuteButton")) {
                    isMute = true;
                }
            }
            if (!isMute) {
                CharSequence desc = v.getContentDescription();
                if (desc != null) {
                    String low = desc.toString().toLowerCase(Locale.US);
                    if (low.contains("mute") || low.contains("sound")
                            || low.contains("audio") || low.contains("volume")) {
                        isMute = true;
                    }
                }
            }
        }
        if (isMute) {
            if (!clippedMuteViews.containsKey(v)) {
                clippedMuteViews.put(v, v.getClipBounds());
            }
            if (!EMPTY_CLIP.equals(v.getClipBounds())) {
                v.setClipBounds(EMPTY_CLIP);
            }
            if (v.getScaleX() != 0f) v.setScaleX(0f);
            if (v.getScaleY() != 0f) v.setScaleY(0f);
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                hideMuteButtons(activity, g.getChildAt(i), depth + 1, screenW, screenH);
            }
        }
    }

    private static void restoreMuteButtons() {
        if (clippedMuteViews.isEmpty()) return;
        for (java.util.Map.Entry<View, Rect> e : clippedMuteViews.entrySet()) {
            View v = e.getKey();
            if (v != null) {
                if (EMPTY_CLIP.equals(v.getClipBounds())) {
                    v.setClipBounds(e.getValue());
                }
                if (v.getScaleX() == 0f) v.setScaleX(1f);
                if (v.getScaleY() == 0f) v.setScaleY(1f);
            }
        }
        clippedMuteViews.clear();
    }

    private static void restoreScaledViews(View v, int pagerW, int depth) {
        if (depth > 8 || v == null || v.getVisibility() != View.VISIBLE) return;
        if (v.getWidth() >= pagerW * 0.45f) {
            if (v.getScaleX() < 0.95f || v.getScaleY() < 0.95f) {
                v.setScaleX(1f);
                v.setScaleY(1f);
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                restoreScaledViews(g.getChildAt(i), pagerW, depth + 1);
            }
        }
    }

    private static boolean containsVideoSurface(View v, int depth) {
        if (depth > 5 || v == null) return false;
        if (v instanceof TextureView || v instanceof SurfaceView) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (containsVideoSurface(g.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    private static void retryExtractAndShow(final Activity activity, final View holder,
                                            final View sheetRoot, final int attempt) {
        MAIN.postDelayed(() -> {
            if (activity.isFinishing() || !sheetRoot.isAttachedToWindow()) {
                restoreHushGramReelAboveSheets();
                activeSheet.clear();
                activeHolder.clear();
                return;
            }
            suppressSheetAndKeepReelFullSize(activity, sheetRoot);
            List<CollectionItem> items = extractCollections(sheetRoot);
            if (!items.isEmpty()) {
                showCollectionsFlyout(activity, holder, sheetRoot, items);
            } else if (attempt < 35) {
                retryExtractAndShow(activity, holder, sheetRoot, attempt + 1);
            } else {
                restoreHushGramReelAboveSheets();
                sheetRoot.setAlpha(1f);
                sheetRoot.setTranslationY(0f);
                activeSheet.clear();
                activeHolder.clear();
            }
        }, 30L);
    }

    private static int classifyCollectionsSheet(View root) {
        List<TextView> tvs = new ArrayList<>();
        collectTextViews(root, tvs, 0);
        if (tvs.isEmpty()) return 0;

        boolean hasSaveTo = false;
        boolean hasNewCollection = false;
        for (TextView tv : tvs) {
            CharSequence cs = tv.getText();
            if (cs == null) continue;
            String s = cs.toString().trim().toLowerCase(Locale.US);
            if (s.equals("about this story") || s.equals("about this reel")
                    || s.equals("unfollow") || s.equals("not interested")
                    || s.equals("why you're seeing this post") || s.equals("use template in edits")
                    || s.equals("download cover") || s.equals("report")
                    || s.equals("comments") || s.startsWith("add a comment")
                    || s.startsWith("add comment")
                    || s.equals("likes") || s.equals("views") || s.equals("plays")
                    || s.equals("views and likes") || s.equals("likes and plays")
                    || s.equals("copy link") || s.equals("add to story")
                    || s.equals("send") || s.equals("share")) {
                return -1;
            }
            if (s.startsWith("save to") || s.equals("saved")) hasSaveTo = true;
            if (s.equals("new collection") || s.equals("create collection") || s.equals("all posts")) {
                hasNewCollection = true;
            }
        }
        // Require a save-specific marker. A bare "Collections" label is not enough, since
        // unrelated sheets (comments, captions, shared posts) can contain that word too.
        return (hasSaveTo || hasNewCollection) ? 1 : 0;
    }

    private static List<CollectionItem> extractCollections(View root) {
        List<CollectionItem> out = new ArrayList<>();
        collectCollectionCandidates(root, out, 0);
        return out;
    }

    private static void collectCollectionCandidates(View v, List<CollectionItem> out, int depth) {
        if (depth > 14 || v == null) return;
        if (depth > 0 && v.getVisibility() != View.VISIBLE) return;
        if (depth == 0 && v.getVisibility() == View.GONE) return;
        if (v instanceof ViewGroup && v.isClickable() && v.getWidth() > 0 && v.getHeight() > 0) {
            List<TextView> tvs = new ArrayList<>();
            collectTextViews(v, tvs, 0);
            ImageView iv = findFirstImageView(v, 0);
            String title = null;
            for (TextView tv : tvs) {
                CharSequence cs = tv.getText();
                if (cs == null) continue;
                String t = cs.toString().trim();
                if (t.isEmpty()) continue;
                String lower = t.toLowerCase(Locale.US);
                if (lower.equals("save to") || lower.equals("collections")
                        || lower.equals("new collection") || lower.equals("done")
                        || lower.equals("cancel") || lower.equals("create collection")) {
                    continue;
                }
                title = t;
                break;
            }
            if (title != null && iv != null) {
                out.add(new CollectionItem(title, v, iv));
                return;
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectCollectionCandidates(g.getChildAt(i), out, depth + 1);
            }
        }
    }

    private static ImageView findFirstImageView(View v, int depth) {
        if (depth > 6 || v == null || v.getVisibility() != View.VISIBLE) return null;
        if (v instanceof ImageView) return (ImageView) v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                ImageView iv = findFirstImageView(g.getChildAt(i), depth + 1);
                if (iv != null) return iv;
            }
        }
        return null;
    }

    private static void collectTextViews(View v, List<TextView> out, int depth) {
        if (depth > 14 || v == null || v.getVisibility() != View.VISIBLE) return;
        if (v instanceof TextView) {
            out.add((TextView) v);
        } else if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectTextViews(g.getChildAt(i), out, depth + 1);
            }
        }
    }

    private static List<CollectionItem> applyPinnedOrder(Context context, List<CollectionItem> items) {
        List<String> pinned = getPinnedCollections(context);
        if (pinned.isEmpty()) return items;
        List<CollectionItem> ordered = new ArrayList<>();
        boolean[] used = new boolean[items.size()];
        for (String p : pinned) {
            String pLower = p.toLowerCase(Locale.US);
            for (int i = 0; i < items.size(); i++) {
                if (!used[i] && items.get(i).title.trim().toLowerCase(Locale.US).equals(pLower)) {
                    ordered.add(items.get(i));
                    used[i] = true;
                    break;
                }
            }
        }
        for (int i = 0; i < items.size(); i++) {
            if (!used[i]) ordered.add(items.get(i));
        }
        return ordered;
    }

    private static void showCollectionsFlyout(final Activity activity, final View holderView,
                                              final View sheetRoot, List<CollectionItem> rawItems) {
        replacingFlyout = true;
        dismissActiveFlyout(false);
        replacingFlyout = false;
        activeHolder = new WeakReference<>(holderView);
        activeSheet = new WeakReference<>(sheetRoot);
        suppressSheetAndKeepReelFullSize(activity, sheetRoot);
        activeTiles.clear();
        highlightedTile = null;
        tileActionTriggered = false;
        dragStartX = lastTapX;
        dragStartY = lastTapY;
        draggedSinceFlyoutOpen = false;

        saveKnownCollections(activity, rawItems);
        List<CollectionItem> items = applyPinnedOrder(activity, rawItems);

        final float d = activity.getResources().getDisplayMetrics().density;
        View decor = activity.getWindow().getDecorView();
        final int screenW = decor.getWidth();
        final int screenH = decor.getHeight();

        final int cols = 4;
        int outerPad = Math.round(10f * d);
        int colGap = Math.round(6f * d);
        int rowGap = Math.round(8f * d);
        int tileW = Math.round(60f * d);
        int thumbSize = Math.round(48f * d);
        int tileTextH = Math.round(28f * d);
        int tileH = thumbSize + Math.round(4f * d) + tileTextH;

        int menuW = Math.min(screenW - Math.round(24f * d),
                outerPad * 2 + cols * tileW + (cols - 1) * colGap);
        int rowCount = (items.size() + cols - 1) / cols;
        final int collapsedGridH = items.size() <= cols
                ? (outerPad * 2 + tileH)
                : (outerPad * 2 + 2 * tileH + rowGap);
        final int fullGridH = outerPad * 2 + rowCount * tileH + Math.max(0, rowCount - 1) * rowGap;
        final boolean hasMoreThan8 = items.size() > 8;

        final boolean darkFrost = FrostedGlassMenus.resolveDarkFrost(activity, true);
        int titleColor = darkFrost ? 0xFFF1F5F9 : 0xFF111827;
        int thumbPlaceholder = darkFrost ? 0x26FFFFFF : 0x16000000;

        int headerH = Math.round(30f * d);
        final int expandBarH = hasMoreThan8 ? Math.round(24f * d) : 0;
        final int collapsedTotalH = headerH + collapsedGridH + expandBarH;

        int marginX = Math.round(12f * d);
        final int topSafe = Math.round(52f * d);
        final int bottomSafe = screenH - Math.round(92f * d);

        float ax = lastTapX >= 0f ? lastTapX : (screenW - Math.round(32f * d));
        float ay = lastTapY >= 0f ? lastTapY : (screenH * 0.65f);

        int leftX = Math.round(ax - menuW + Math.round(20f * d));
        leftX = Math.max(marginX, Math.min(leftX, screenW - menuW - marginX));

        int topY = Math.round(ay - collapsedTotalH - Math.round(18f * d));
        if (topY < topSafe) {
            topY = Math.min(bottomSafe - collapsedTotalH, Math.round(ay + Math.round(18f * d)));
        }
        topY = Math.max(topSafe, Math.min(topY, bottomSafe - collapsedTotalH));
        final int anchorBottomY = topY + collapsedTotalH;

        final Dialog flyout = new Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar);
        activeFlyout = new WeakReference<>(flyout);

        final Window w = flyout.getWindow();
        if (w != null) {
            w.requestFeature(Window.FEATURE_NO_TITLE);
            w.setBackgroundDrawable(new ColorDrawable(0));
            w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                            | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);
            WindowManager.LayoutParams lp = w.getAttributes();
            lp.gravity = Gravity.TOP | Gravity.START;
            lp.x = leftX;
            lp.y = topY;
            lp.width = menuW;
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            lp.dimAmount = 0f;
            w.setAttributes(lp);
        }

        final LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setClipToOutline(true);
        final float radius = 18f * d;
        card.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), radius);
            }
        });
        applyCardMenuTheme(activity, card, darkFrost, radius, d);

        TextView header = new TextView(activity);
        header.setText("Save to collection");
        header.setTextColor(titleColor);
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        header.setTypeface(Typeface.DEFAULT_BOLD);
        header.setGravity(Gravity.CENTER);
        header.setSingleLine(true);
        header.setEllipsize(TextUtils.TruncateAt.END);
        header.setPadding(outerPad, Math.round(9f * d), outerPad, Math.round(4f * d));
        activeHeader = new WeakReference<>(header);
        card.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        final ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);

        LinearLayout gridRows = new LinearLayout(activity);
        gridRows.setOrientation(LinearLayout.VERTICAL);
        gridRows.setPadding(outerPad, Math.round(4f * d), outerPad, outerPad);
        activeGridRows = new WeakReference<>(gridRows);
        activeScroll = new WeakReference<>(scroll);

        populateGridRows(activity, gridRows, items, cols, colGap, rowGap, tileW, thumbSize,
                titleColor, thumbPlaceholder, darkFrost, d);

        scroll.addView(gridRows, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
        card.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                hasMoreThan8 ? collapsedGridH : ViewGroup.LayoutParams.WRAP_CONTENT));

        if (hasMoreThan8) {
            final boolean[] expanded = new boolean[]{false};
            FrameLayout expandBar = new FrameLayout(activity);
            expandBar.setBackground(new RippleDrawable(
                    ColorStateList.valueOf(darkFrost ? 0x22FFFFFF : 0x14000000), null, null));
            final ArrowTipView arrow = new ArrowTipView(activity, (titleColor & 0x00FFFFFF) | 0xB8000000);
            FrameLayout.LayoutParams alp = new FrameLayout.LayoutParams(
                    Math.round(24f * d), Math.round(14f * d), Gravity.CENTER);
            expandBar.addView(arrow, alp);
            expandBar.setOnClickListener(v -> {
                expanded[0] = !expanded[0];
                arrow.setExpanded(expanded[0]);
                int maxAvailGridH = Math.max(collapsedGridH,
                        (bottomSafe - topSafe) - headerH - expandBarH);
                int targetGridH = expanded[0]
                        ? Math.min(fullGridH, maxAvailGridH)
                        : collapsedGridH;
                ViewGroup.LayoutParams slp = scroll.getLayoutParams();
                if (slp != null) {
                    slp.height = targetGridH;
                    scroll.setLayoutParams(slp);
                }
                if (w != null) {
                    WindowManager.LayoutParams wlp = w.getAttributes();
                    int newTotalH = headerH + targetGridH + expandBarH;
                    int newTopY = Math.max(topSafe, anchorBottomY - newTotalH);
                    if (newTopY + newTotalH > bottomSafe) {
                        newTopY = Math.max(topSafe, bottomSafe - newTotalH);
                    }
                    wlp.y = newTopY;
                    w.setAttributes(wlp);
                }
                scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
            });
            card.addView(expandBar, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, expandBarH));
        }

        flyout.setContentView(card);
        flyout.setCanceledOnTouchOutside(true);
        flyout.setOnCancelListener(dlog -> dismissHiddenSheet(activity, sheetRoot));
        flyout.setOnDismissListener(dlog -> {
            if (!tileActionTriggered && !replacingFlyout) {
                dismissHiddenSheet(activity, sheetRoot);
            }
            activeTiles.clear();
            activeHeader.clear();
            highlightedTile = null;
        });

        card.setScaleX(0.92f);
        card.setScaleY(0.92f);
        card.setAlpha(0f);
        flyout.show();
        if (sheetRoot != null) {
            sheetRoot.setVisibility(View.INVISIBLE);
        }
        if (fingerDown) {
            sendCancelToOrig(lastOrigCallback.get(), lastDownEvent);
        }
        card.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(130L).start();

        scheduleThumbRefresh(activity, holderView, sheetRoot, flyout, 120L);
        scheduleThumbRefresh(activity, holderView, sheetRoot, flyout, 320L);
        scheduleThumbRefresh(activity, holderView, sheetRoot, flyout, 650L);
        scheduleThumbRefresh(activity, holderView, sheetRoot, flyout, 1100L);
        scheduleThumbRefresh(activity, holderView, sheetRoot, flyout, 1700L);
        scheduleThumbRefresh(activity, holderView, sheetRoot, flyout, 2400L);
    }

    private static final class ArrowTipView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private boolean expanded;

        ArrowTipView(Context context, int color) {
            super(context);
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        void setExpanded(boolean expanded) {
            this.expanded = expanded;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;
            float d = getResources().getDisplayMetrics().density;
            paint.setStrokeWidth(1.9f * d);
            float cx = w * 0.5f;
            float cy = h * 0.5f;
            float dx = 5.5f * d;
            float dy = 2.6f * d;
            path.reset();
            if (expanded) {
                path.moveTo(cx - dx, cy + dy);
                path.lineTo(cx, cy - dy);
                path.lineTo(cx + dx, cy + dy);
            } else {
                path.moveTo(cx - dx, cy - dy);
                path.lineTo(cx, cy + dy);
                path.lineTo(cx + dx, cy - dy);
            }
            c.drawPath(path, paint);
        }
    }

    private static void applyCardMenuTheme(Activity activity, View card, boolean dark,
                                           float radius, float d) {
        boolean solid = FrostedGlassMenus.isSolidTheme(activity);
        int bgColor;
        int rimColor;
        if (solid) {
            bgColor = FrostedGlassMenus.resolveSolidColor(activity, dark);
            rimColor = dark ? 0x33FFFFFF : 0x22000000;
        } else {
            bgColor = dark ? 0xCC1E222A : 0xE6F4F7FC;
            rimColor = dark ? 0x4DFFFFFF : 0x2E000000;
        }
        GradientDrawable gd = new GradientDrawable();
        gd.setCornerRadius(radius);
        gd.setColor(bgColor);
        gd.setStroke(Math.max(1, Math.round(d)), rimColor);
        card.setBackground(gd);
        if (!solid && Build.VERSION.SDK_INT >= 31) {
            try {
                Window w = activeFlyout.get() != null ? activeFlyout.get().getWindow() : null;
                if (w != null) {
                    w.getClass().getMethod("setBackgroundBlurRadius", int.class)
                            .invoke(w, Math.round(24f * d));
                }
            } catch (Throwable ignored) {}
        }
    }

    private static void copyThumbDrawable(ImageView src, ImageView dst) {
        if (src == null || dst == null) return;
        Drawable dr = src.getDrawable();
        if (dr == null) return;
        try {
            Drawable copy = dr.getConstantState() != null
                    ? dr.getConstantState().newDrawable(dst.getResources()).mutate()
                    : dr;
            dst.setImageDrawable(copy);
        } catch (Throwable ignored) {}
    }

    private static void populateGridRows(final Activity activity, LinearLayout gridRows,
                                         List<CollectionItem> items, int cols, int colGap, int rowGap,
                                         int tileW, int thumbSize, int titleColor, int thumbPlaceholder,
                                         boolean darkFrost, float d) {
        gridRows.removeAllViews();
        activeTiles.clear();
        highlightedTile = null;

        // Order bottom-to-top, right-to-left: most recent / pinned row sits at the bottom
        // closest to the Save button/thumb, continuing upward so expanding reveals older/top ones.
        int lastRowStart = ((items.size() - 1) / cols) * cols;
        for (int rowStart = lastRowStart; rowStart >= 0; rowStart -= cols) {
            int rowEnd = Math.min(items.size(), rowStart + cols);
            LinearLayout currentRow = new LinearLayout(activity);
            currentRow.setOrientation(LinearLayout.HORIZONTAL);
            currentRow.setGravity(Gravity.END);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            if (rowStart < lastRowStart) rlp.topMargin = rowGap;
            gridRows.addView(currentRow, rlp);

            for (int idx = rowEnd - 1; idx >= rowStart; idx--) {
                final CollectionItem item = items.get(idx);
                LinearLayout tile = new LinearLayout(activity);
                tile.setOrientation(LinearLayout.VERTICAL);
                tile.setGravity(Gravity.CENTER_HORIZONTAL);
                int rippleColor = darkFrost ? 0x26FFFFFF : 0x1A000000;
                tile.setBackground(new RippleDrawable(
                        ColorStateList.valueOf(rippleColor), null, null));

                ImageView thumb = new ImageView(activity);
                thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
                thumb.setClipToOutline(true);
                final float thumbRadius = 10f * d;
                thumb.setOutlineProvider(new ViewOutlineProvider() {
                    @Override
                    public void getOutline(View view, Outline outline) {
                        outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), thumbRadius);
                    }
                });
                GradientDrawable thumbBg = new GradientDrawable();
                thumbBg.setCornerRadius(thumbRadius);
                thumbBg.setColor(thumbPlaceholder);
                thumb.setBackground(thumbBg);
                copyThumbDrawable(item.sourceImage, thumb);
                tile.addView(thumb, new LinearLayout.LayoutParams(thumbSize, thumbSize));

                TextView label = new TextView(activity);
                label.setText(item.title);
                label.setTextColor(titleColor);
                label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
                label.setGravity(Gravity.CENTER_HORIZONTAL);
                label.setMaxLines(2);
                label.setEllipsize(TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                llp.topMargin = Math.round(4f * d);
                tile.addView(label, llp);

                final TileHolder holder = new TileHolder(tile, thumb, thumbBg, item);
                activeTiles.add(holder);
                tile.setOnClickListener(v -> triggerCollectionTile(activity, holder));

                LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                        tileW, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (idx < rowEnd - 1) tlp.setMarginStart(colGap);
                currentRow.addView(tile, tlp);
            }
        }
    }

    private static void refreshGridInPlace(final Activity activity, final Dialog flyout,
                                           List<CollectionItem> rawItems) {
        LinearLayout gridRows = activeGridRows.get();
        ScrollView scroll = activeScroll.get();
        if (gridRows == null || scroll == null || !flyout.isShowing()) return;

        saveKnownCollections(activity, rawItems);
        List<CollectionItem> items = applyPinnedOrder(activity, rawItems);
        float d = activity.getResources().getDisplayMetrics().density;
        int cols = 4;
        int colGap = Math.round(6f * d);
        int rowGap = Math.round(8f * d);
        int tileW = Math.round(60f * d);
        int thumbSize = Math.round(48f * d);
        boolean darkFrost = FrostedGlassMenus.resolveDarkFrost(activity, true);
        int titleColor = darkFrost ? 0xFFF1F5F9 : 0xFF111827;
        int thumbPlaceholder = darkFrost ? 0x26FFFFFF : 0x16000000;

        populateGridRows(activity, gridRows, items, cols, colGap, rowGap, tileW, thumbSize,
                titleColor, thumbPlaceholder, darkFrost, d);

        scroll.post(() -> {
            scroll.fullScroll(View.FOCUS_DOWN);
            if (draggedSinceFlyoutOpen && fingerDown) {
                updateTileHighlightAt(lastMoveX, lastMoveY);
            }
        });
    }

    private static void scheduleThumbRefresh(final Activity activity, final View holderView,
                                             final View sheetRoot, final Dialog flyout,
                                             long delayMs) {
        MAIN.postDelayed(() -> {
            if (!flyout.isShowing() || activeFlyout.get() != flyout) return;
            if (!tileActionTriggered && sheetRoot != null && sheetRoot.isAttachedToWindow()) {
                List<CollectionItem> latest = extractCollections(sheetRoot);
                if (latest.size() > activeTiles.size()) {
                    if (draggedSinceFlyoutOpen && fingerDown) {
                        // Update in-place so active dragging is never cancelled.
                        refreshGridInPlace(activity, flyout, latest);
                    } else {
                        showCollectionsFlyout(activity, holderView, sheetRoot, latest);
                    }
                    return;
                }
            }
            for (TileHolder th : activeTiles) {
                if (th.thumbView.getDrawable() == null) {
                    copyThumbDrawable(th.item.sourceImage, th.thumbView);
                }
            }
        }, delayMs);
    }

    private static void updateTileHighlightAt(float rawX, float rawY) {
        int[] loc = new int[2];
        TileHolder hit = null;
        for (TileHolder th : activeTiles) {
            if (!th.tileView.isShown()) continue;
            th.tileView.getLocationOnScreen(loc);
            if (rawX >= loc[0] && rawX <= loc[0] + th.tileView.getWidth()
                    && rawY >= loc[1] && rawY <= loc[1] + th.tileView.getHeight()) {
                hit = th;
                break;
            }
        }
        setHighlightedTile(hit);
    }

    private static void setHighlightedTile(TileHolder target) {
        if (target == highlightedTile) return;
        if (highlightedTile != null) {
            highlightedTile.tileView.animate().scaleX(1f).scaleY(1f).setDuration(90L).start();
            highlightedTile.thumbBg.setStroke(0, 0);
        }
        highlightedTile = target;
        TextView header = activeHeader.get();
        if (header != null) {
            if (target != null && target.item != null && !TextUtils.isEmpty(target.item.title)) {
                header.setText(target.item.title);
            } else {
                header.setText("Save to collection");
            }
        }
        if (target != null) {
            if (!target.tileView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)) {
                target.tileView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            }
            target.tileView.animate().scaleX(1.08f).scaleY(1.08f).setDuration(90L).start();
            float d = target.tileView.getResources().getDisplayMetrics().density;
            target.thumbBg.setStroke(Math.max(2, Math.round(2f * d)), 0xFF38BDF8);
        }
    }

    private static void triggerCollectionTile(final Activity activity, final TileHolder holder) {
        if (tileActionTriggered || holder == null) return;
        tileActionTriggered = true;
        holder.tileView.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        try {
            holder.item.sourceRow.performClick();
        } catch (Throwable ignored) {}
        dismissActiveFlyout(false);
        final View sheet = activeSheet.get();
        MAIN.postDelayed(() -> dismissHiddenSheet(activity, sheet), 180L);
    }

    private static void dismissHiddenSheet(Activity activity, View sheetRoot) {
        activeGridRows.clear();
        activeScroll.clear();
        if (sheetRoot != null && sheetRoot.isAttachedToWindow()) {
            // Keep sheetRoot invisible, off-screen, and ReelAboveSheets paused until
            // onBackPressed() finishes detaching sheetRoot so Reels never glitches on close.
            sheetRoot.setAlpha(0f);
            sheetRoot.setVisibility(View.INVISIBLE);
            suppressSheetAndKeepReelFullSize(activity, sheetRoot);
            try {
                if (activity != null && !activity.isFinishing()) {
                    activity.onBackPressed();
                }
            } catch (Throwable ignored) {}
            cleanupAfterSheetDetached(activity, sheetRoot, 0);
        } else {
            finalizeSheetCleanup();
        }
    }

    private static void cleanupAfterSheetDetached(final Activity activity, final View sheetRoot,
                                                  final int attempt) {
        MAIN.postDelayed(() -> {
            if (sheetRoot != null && sheetRoot.isAttachedToWindow()
                    && sheetRoot.getVisibility() != View.GONE
                    && attempt < 25) {
                if (activity != null && !activity.isFinishing()) {
                    suppressSheetAndKeepReelFullSize(activity, sheetRoot);
                }
                cleanupAfterSheetDetached(activity, sheetRoot, attempt + 1);
                return;
            }
            finalizeSheetCleanup();
        }, 30L);
    }

    private static void finalizeSheetCleanup() {
        restoreHushGramReelAboveSheets();
        restoreMuteButtons();
        restoreBackgroundDimmer();
        hasPagerSnapshot = false;
        pagerAncestors.clear();
        pagerVideoSnaps.clear();
        savedTabBarRef.clear();
        savedTabBarVis = -1;
        activeSheet.clear();
        suppressedSheet.clear();
        activeHolder.clear();
    }

    private static void dismissActiveFlyout(boolean dismissSheet) {
        Dialog d = activeFlyout.get();
        if (d != null && d.isShowing()) {
            try { d.dismiss(); } catch (Throwable ignored) {}
        }
        activeFlyout.clear();
        if (dismissSheet) {
            dismissHiddenSheet(null, activeSheet.get());
        }
    }
}
