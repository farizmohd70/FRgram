package app.frgram.extension.instagram;

import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RecordingCanvas;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.PathInterpolator;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.WeakHashMap;

/**
 * Replaces Instagram bottom-sheet menus with slim frosted-glass flyout menus anchored
 * to their trigger button:
 * - Story "About this story" sheet -> Story top-right menu button
 * - Feed Post options sheet -> Post top-right menu button
 * - Profile "Following" sheet -> Profile "Following" button
 */
public final class StoryFlyoutMenu {

    private static final String PREFS_FILE = "frgram_row_fix";
    private static final String KEY_STORY_ENABLED = "story_flyout_menu";
    private static final String KEY_POST_ENABLED = "post_flyout_menu";
    private static final String KEY_FOLLOW_ENABLED = "profile_follow_flyout_menu";

    private static final int KIND_STORY = 1;
    private static final int KIND_POST = 2;
    private static final int KIND_FOLLOW = 3;

    private static volatile boolean patchStory;
    private static volatile boolean patchPost;
    private static volatile boolean patchFollow;
    private static volatile boolean callbacksInstalled;
    private static volatile Context appContext;

    private static final WeakHashMap<Activity, ViewTreeObserver.OnGlobalLayoutListener> watchers =
            new WeakHashMap<>();
    private static final WeakHashMap<Activity, Boolean> wrappedWindows =
            new WeakHashMap<>();
    private static final WeakHashMap<View, Boolean> handledSheets = new WeakHashMap<>();
    private static WeakReference<Dialog> activeFlyout = new WeakReference<>(null);
    private static WeakReference<View> activeStoryDim = new WeakReference<>(null);
    private static volatile float lastTapX = -1f;
    private static volatile float lastTapY = -1f;
    private static volatile long lastTapTimeMs;

    private StoryFlyoutMenu() {}

    public static void install(Context context) {
        patchStory = true;
        ensureInstalled(context);
    }

    public static void installPost(Context context) {
        patchPost = true;
        ensureInstalled(context);
    }

    public static void installFollow(Context context) {
        patchFollow = true;
        ensureInstalled(context);
    }

    private static void ensureInstalled(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        if (app != null) appContext = app;
        if (callbacksInstalled) return;
        if (!(app instanceof Application)) return;
        callbacksInstalled = true;

        ((Application) app).registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityResumed(Activity activity) {
                attachWatcher(activity);
            }

            @Override
            public void onActivityPaused(Activity activity) {
                detachWatcher(activity);
                dismissActiveFlyout();
            }

            @Override public void onActivityCreated(Activity a, Bundle b) {}
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle out) {}
            @Override public void onActivityDestroyed(Activity a) { detachWatcher(a); }
        });
    }

    public static boolean isPatchInstalled() { return patchStory; }
    public static boolean isPostPatchInstalled() { return patchPost; }
    public static boolean isFollowPatchInstalled() { return patchFollow; }

    public static boolean isEnabled(Context context) {
        return getBoolPref(context, KEY_STORY_ENABLED, true);
    }

    public static void setEnabled(Context context, boolean enabled) {
        setBoolPref(context, KEY_STORY_ENABLED, enabled);
    }

    public static boolean isPostEnabled(Context context) {
        return getBoolPref(context, KEY_POST_ENABLED, true);
    }

    public static void setPostEnabled(Context context, boolean enabled) {
        setBoolPref(context, KEY_POST_ENABLED, enabled);
    }

    public static boolean isFollowEnabled(Context context) {
        return getBoolPref(context, KEY_FOLLOW_ENABLED, true);
    }

    public static void setFollowEnabled(Context context, boolean enabled) {
        setBoolPref(context, KEY_FOLLOW_ENABLED, enabled);
    }

    private static final java.util.concurrent.ConcurrentHashMap<String, Boolean> prefCache =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.HashMap<String, Integer> resIdCache = new java.util.HashMap<>();
    private static long lastSheetCheckMs;

    private static boolean getBoolPref(Context context, String key, boolean def) {
        Boolean cached = prefCache.get(key);
        if (cached != null) return cached;
        try {
            Context ctx = context != null ? context : appContext;
            if (ctx == null) return def;
            boolean val = ctx.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE).getBoolean(key, def);
            prefCache.put(key, val);
            return val;
        } catch (Throwable ignored) {
            return def;
        }
    }

    private static void setBoolPref(Context context, String key, boolean val) {
        prefCache.put(key, val);
        try {
            Context ctx = context != null ? context : appContext;
            if (ctx == null) return;
            ctx.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .edit().putBoolean(key, val).apply();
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
                            MotionEvent ev = (MotionEvent) args[0];
                            int action = ev.getActionMasked();
                            if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_UP) {
                                lastTapX = ev.getRawX();
                                lastTapY = ev.getRawY();
                                lastTapTimeMs = SystemClock.uptimeMillis();
                            }
                            if (action == MotionEvent.ACTION_DOWN) {
                                Dialog d = activeFlyout.get();
                                if (d != null && d.isShowing()) {
                                    dismissActiveFlyout();
                                    return true;
                                }
                            }
                        } else if ("dispatchKeyEvent".equals(method.getName()) && args != null && args.length == 1
                                && args[0] instanceof android.view.KeyEvent) {
                            android.view.KeyEvent ke = (android.view.KeyEvent) args[0];
                            if (ke.getKeyCode() == android.view.KeyEvent.KEYCODE_BACK) {
                                Dialog d = activeFlyout.get();
                                if (d != null && d.isShowing()) {
                                    if (ke.getAction() == android.view.KeyEvent.ACTION_UP) {
                                        dismissActiveFlyout();
                                    }
                                    return true;
                                }
                            }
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

    private static void attachWatcher(final Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        wrapWindowCallback(activity);
        if (watchers.containsKey(activity)) return;
        try {
            final View decor = activity.getWindow().getDecorView();
            ViewTreeObserver.OnGlobalLayoutListener listener = () -> checkBottomSheet(activity);
            decor.getViewTreeObserver().addOnGlobalLayoutListener(listener);
            watchers.put(activity, listener);
        } catch (Throwable ignored) {}
    }

    private static void detachWatcher(Activity activity) {
        if (activity == null) return;
        ViewTreeObserver.OnGlobalLayoutListener listener = watchers.remove(activity);
        if (listener == null) return;
        try {
            activity.getWindow().getDecorView().getViewTreeObserver().removeOnGlobalLayoutListener(listener);
        } catch (Throwable ignored) {}
    }

    private static void dismissActiveFlyout() {
        Dialog d = activeFlyout.get();
        if (d != null && d.isShowing()) {
            try { d.dismiss(); } catch (Throwable ignored) {}
        }
        activeFlyout.clear();
        hideStoryDim(true);
    }

    private static void showStoryDim(Activity activity) {
        try {
            if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
            View existing = activeStoryDim.get();
            if (existing != null && existing.isAttachedToWindow()) {
                existing.animate().cancel();
                existing.setAlpha(1f);
                existing.setVisibility(View.VISIBLE);
                return;
            }
            ViewGroup content = activity.findViewById(android.R.id.content);
            if (content == null) return;
            View dim = new View(activity);
            dim.setBackgroundColor(0x80000000);
            dim.setClickable(false);
            dim.setFocusable(false);
            dim.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            content.addView(dim, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            activeStoryDim = new WeakReference<>(dim);
        } catch (Throwable ignored) {}
    }

    private static void hideStoryDim(boolean animate) {
        try {
            final View dim = activeStoryDim.get();
            activeStoryDim.clear();
            if (dim == null) return;
            dim.animate().cancel();
            if (!animate || !dim.isAttachedToWindow()) {
                if (dim.getParent() instanceof ViewGroup) {
                    ((ViewGroup) dim.getParent()).removeView(dim);
                }
                return;
            }
            dim.animate().alpha(0f).setDuration(120L).withEndAction(() -> {
                try {
                    if (dim.getParent() instanceof ViewGroup) {
                        ((ViewGroup) dim.getParent()).removeView(dim);
                    }
                } catch (Throwable ignored) {}
            }).start();
        } catch (Throwable ignored) {}
    }

    private static int resId(Context ctx, String name) {
        if (ctx == null) return 0;
        Integer cached = resIdCache.get(name);
        if (cached != null) return cached;
        int id = ctx.getResources().getIdentifier(name, "id", ctx.getPackageName());
        if (id != 0) resIdCache.put(name, id);
        return id;
    }

    private static boolean isInReelsSection(Activity activity) {
        try {
            View decor = activity.getWindow().getDecorView();
            int screenW = decor.getWidth();
            int screenH = decor.getHeight();
            if (screenW <= 0 || screenH <= 0) return false;
            int sheetHolderId = resId(activity, "layout_container_bottom_sheet");
            String[] ids = {"clips_viewer_view_pager", "clips_swipe_refresh_container", "clips_author_info_component"};
            for (String name : ids) {
                int id = resId(activity, name);
                if (id != 0) {
                    View v = activity.findViewById(id);
                    if (isViewOnScreenAndUncovered(v, screenW, screenH, sheetHolderId)) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static boolean isViewOnScreenAndUncovered(View v, int screenW, int screenH, int sheetHolderId) {
        if (v == null || !v.isShown() || v.getWidth() <= 0 || v.getHeight() <= 0) return false;
        Rect r = new Rect();
        if (!v.getGlobalVisibleRect(r)) return false;
        if (r.width() < screenW * 0.25f || r.height() < screenH * 0.15f) return false;

        View cur = v;
        while (cur.getParent() instanceof ViewGroup) {
            ViewGroup parent = (ViewGroup) cur.getParent();
            if (cur.getAlpha() <= 0.05f || cur.getVisibility() != View.VISIBLE) return false;
            int idx = parent.indexOfChild(cur);
            for (int i = idx + 1; i < parent.getChildCount(); i++) {
                View sib = parent.getChildAt(i);
                if (sib == null || sib.getVisibility() != View.VISIBLE || sib.getAlpha() <= 0.05f) continue;
                if (sheetHolderId != 0 && sib.getId() == sheetHolderId) continue;
                if (sib.getWidth() >= screenW * 0.6f && sib.getHeight() >= screenH * 0.6f) {
                    Rect sr = new Rect();
                    if (sib.getGlobalVisibleRect(sr) && sr.width() >= screenW * 0.6f && sr.height() >= screenH * 0.6f) {
                        return false;
                    }
                }
            }
            cur = parent;
        }
        return true;
    }

    private static void checkBottomSheet(final Activity activity) {
        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastTapTimeMs > 600L && now - lastSheetCheckMs < 120L) return;
        lastSheetCheckMs = now;
        boolean anyEnabled = (patchStory && isEnabled(activity))
                || (patchPost && isPostEnabled(activity))
                || (patchFollow && isFollowEnabled(activity));
        if (!anyEnabled) return;
        if (isInReelsSection(activity)) return;

        try {
            int holderId = resId(activity, "layout_container_bottom_sheet");
            if (holderId == 0) return;
            final View holder = activity.findViewById(holderId);
            if (!(holder instanceof ViewGroup)) return;
            final ViewGroup holderGroup = (ViewGroup) holder;
            if (holder.getVisibility() != View.VISIBLE || holderGroup.getChildCount() == 0) return;

            final View sheetRoot = holderGroup.getChildAt(0);
            if (sheetRoot == null || handledSheets.containsKey(sheetRoot)) return;
            if (sheetRoot.getVisibility() != View.VISIBLE) return;

            handledSheets.put(sheetRoot, Boolean.TRUE);
            final float origAlpha = sheetRoot.getAlpha();
            sheetRoot.setAlpha(0f);

            sheetRoot.postDelayed(() -> {
                try {
                    if (activity.isFinishing() || !sheetRoot.isAttachedToWindow()) {
                        handledSheets.remove(sheetRoot);
                        return;
                    }
                    int kind = detectSheetKind(activity, sheetRoot);
                    if (kind == 0) {
                        sheetRoot.setAlpha(origAlpha);
                        return;
                    }
                    List<MenuRow> rows = collectMenuRows(sheetRoot);
                    if (rows.isEmpty()) {
                        handledSheets.remove(sheetRoot);
                        sheetRoot.setAlpha(origAlpha);
                        return;
                    }
                    showFlyout(activity, holderGroup, sheetRoot, kind, rows);
                } catch (Throwable ignored) {
                    handledSheets.remove(sheetRoot);
                    sheetRoot.setAlpha(origAlpha);
                }
            }, 45L);
        } catch (Throwable ignored) {}
    }

    private static int detectSheetKind(Activity activity, View root) {
        List<TextView> tvs = new ArrayList<>();
        collectTextViews(root, tvs);
        boolean hasAboutStory = false;
        boolean hasStoryAction = false;
        boolean hasUnfollow = false;
        boolean hasProfileFollowAction = false;
        boolean hasPostAction = false;

        for (TextView tv : tvs) {
            CharSequence cs = tv.getText();
            if (cs == null) continue;
            String s = cs.toString().trim().toLowerCase(Locale.US);
            if (s.equals("about this reel") || s.equals("use template in edits")
                    || s.equals("remix and sequence") || s.equals("use as reference")
                    || s.equals("download audio") || s.equals("play in fullscreen")
                    || s.equals("manage captions")) {
                return 0;
            }
            if (s.equals("about this story")) {
                hasAboutStory = true;
            } else if (s.equals("loop this story") || s.equals("add to stories priority")
                    || s.equals("download as video") || s.equals("download as photo")) {
                hasStoryAction = true;
            } else if (s.equals("unfollow")) {
                hasUnfollow = true;
            } else if (s.contains("close friends") || s.equals("add to favorites")
                    || s.equals("restrict") || s.equals("mute")) {
                hasProfileFollowAction = true;
            } else if (s.equals("download cover") || s.equals("open in another player")
                    || s.equals("hide posts from this account") || s.equals("why you're seeing this post")
                    || s.equals("not interested")) {
                hasPostAction = true;
            }
        }

        if ((hasAboutStory || hasStoryAction) && patchStory && isEnabled(activity)) {
            return KIND_STORY;
        }
        if (hasUnfollow && hasProfileFollowAction && !hasPostAction && patchFollow && isFollowEnabled(activity)) {
            return KIND_FOLLOW;
        }
        if (hasPostAction && patchPost && isPostEnabled(activity)) {
            return KIND_POST;
        }
        return 0;
    }

    private static void collectTextViews(View v, List<TextView> out) {
        if (v == null || v.getVisibility() != View.VISIBLE) return;
        if (v instanceof TextView) {
            out.add((TextView) v);
        } else if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectTextViews(g.getChildAt(i), out);
            }
        }
    }

    private static final class MenuRow {
        final String label;
        final String subLabel;
        final int textColor;
        final Drawable icon;
        final View target;

        MenuRow(String label, String subLabel, int textColor, Drawable icon, View target) {
            this.label = label;
            this.subLabel = subLabel;
            this.textColor = textColor;
            this.icon = icon;
            this.target = target;
        }
    }

    private static List<MenuRow> collectMenuRows(View sheetRoot) {
        List<MenuRow> out = new ArrayList<>();
        List<View> clickables = new ArrayList<>();
        findClickableRows(sheetRoot, clickables, 0);

        for (View rowView : clickables) {
            List<TextView> tvs = new ArrayList<>();
            collectTextViews(rowView, tvs);
            String label = null;
            String subLabel = null;
            int color = 0xFFF1F5F9;
            for (TextView tv : tvs) {
                CharSequence cs = tv.getText();
                if (cs == null) continue;
                String s = cs.toString().trim();
                if (s.isEmpty()) continue;
                if (s.equalsIgnoreCase("About this story")) {
                    label = null;
                    break;
                }
                if (label == null) {
                    label = s;
                    int tc = tv.getCurrentTextColor();
                    if (Color.red(tc) > 200 && Color.green(tc) < 120) {
                        color = 0xFFF87171;
                    }
                } else if (subLabel == null && !s.equals(label)) {
                    subLabel = s;
                }
            }
            if (label == null) continue;

            boolean dup = false;
            for (MenuRow existing : out) {
                if (existing.label.equals(label)) {
                    dup = true;
                    break;
                }
            }
            if (dup) continue;

            Drawable icon = findFirstIcon(rowView);
            out.add(new MenuRow(label, subLabel, color, icon, rowView));
        }
        return out;
    }

    private static void findClickableRows(View v, List<View> out, int depth) {
        if (v == null || v.getVisibility() != View.VISIBLE) return;
        if (depth > 0 && v.isClickable() && v.getHeight() > 0 && v.getWidth() > 0) {
            if (v.getHeight() < v.getResources().getDisplayMetrics().heightPixels * 0.45f) {
                List<TextView> tvs = new ArrayList<>();
                collectTextViews(v, tvs);
                if (!tvs.isEmpty()) {
                    out.add(v);
                    return;
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                findClickableRows(g.getChildAt(i), out, depth + 1);
            }
        }
    }

    private static Drawable findFirstIcon(View v) {
        if (v == null || v.getVisibility() != View.VISIBLE) return null;
        if (v instanceof ImageView) {
            Drawable d = ((ImageView) v).getDrawable();
            if (d != null && v.getWidth() > 0 && v.getWidth() <= v.getResources().getDisplayMetrics().density * 48f) {
                return d;
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                Drawable d = findFirstIcon(g.getChildAt(i));
                if (d != null) return d;
            }
        }
        return null;
    }

    private static View findTopRightMenuAnchor(Activity activity, float density, float maxYDp) {
        View decor = activity.getWindow().getDecorView();
        int screenW = decor.getWidth();
        if (screenW <= 0) return null;
        List<View> candidates = new ArrayList<>();
        collectRightSideClickables(decor, screenW, density, maxYDp, candidates);
        if (candidates.isEmpty()) return null;

        List<View> menuLike = new ArrayList<>();
        for (View v : candidates) {
            CharSequence cd = v.getContentDescription();
            if (cd != null) {
                String s = cd.toString().toLowerCase(Locale.US);
                if (s.contains("more") || s.contains("menu") || s.contains("option")) {
                    menuLike.add(v);
                }
            }
        }
        List<View> pool = menuLike.isEmpty() ? candidates : menuLike;
        boolean hasRecentTap = lastTapX >= 0f && lastTapY >= 0f
                && (SystemClock.uptimeMillis() - lastTapTimeMs) < 3500L;

        View best = null;
        double bestScore = Double.MAX_VALUE;
        int bestX = -1;
        int[] loc = new int[2];
        for (View v : pool) {
            v.getLocationOnScreen(loc);
            if (hasRecentTap) {
                float cx = loc[0] + v.getWidth() * 0.5f;
                float cy = loc[1] + v.getHeight() * 0.5f;
                double dist = Math.hypot(cx - lastTapX, cy - lastTapY);
                if (dist < bestScore) {
                    bestScore = dist;
                    best = v;
                }
            } else if (!menuLike.isEmpty()) {
                return v;
            } else if (loc[0] > bestX) {
                bestX = loc[0];
                best = v;
            }
        }
        return best;
    }

    private static void collectRightSideClickables(View v, int screenW, float density,
                                                   float maxYDp, List<View> out) {
        if (v == null || v.getVisibility() != View.VISIBLE) return;
        if (v.isClickable() && v.getWidth() > 0 && v.getHeight() > 0
                && v.getWidth() <= 64f * density && v.getHeight() <= 64f * density) {
            int[] loc = new int[2];
            v.getLocationOnScreen(loc);
            if (loc[0] >= screenW * 0.72f && loc[1] >= 0 && loc[1] <= maxYDp * density) {
                out.add(v);
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectRightSideClickables(g.getChildAt(i), screenW, density, maxYDp, out);
            }
        }
    }

    private static View findFollowingButtonAnchor(Activity activity) {
        View decor = activity.getWindow().getDecorView();
        float density = activity.getResources().getDisplayMetrics().density;
        List<View> matches = new ArrayList<>();
        collectViewsWithText(decor, "following", "requested", matches);

        View bestBtn = null;
        int bestY = -1;
        int[] loc = new int[2];
        for (int i = 0; i < matches.size(); i++) {
            View tv = matches.get(i);
            View cur = tv;
            View clickable = null;
            while (cur != null && cur != decor) {
                if (cur.isClickable() && cur.getWidth() >= Math.round(90f * density)
                        && cur.getWidth() <= decor.getWidth() * 0.65f
                        && cur.getHeight() <= Math.round(56f * density)) {
                    clickable = cur;
                    break;
                }
                if (!(cur.getParent() instanceof View)) break;
                cur = (View) cur.getParent();
            }
            if (clickable == null) continue;
            clickable.getLocationOnScreen(loc);
            if (loc[1] > bestY) {
                bestY = loc[1];
                bestBtn = clickable;
            }
        }
        return bestBtn;
    }

    private static void collectViewsWithText(View v, String t1, String t2, List<View> out) {
        if (v == null || v.getVisibility() != View.VISIBLE) return;
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null) {
                String s = cs.toString().trim().toLowerCase(Locale.US);
                if (s.equals(t1) || s.equals(t2)) {
                    out.add(v);
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectViewsWithText(g.getChildAt(i), t1, t2, out);
            }
        }
    }

    private static void showFlyout(final Activity activity, final ViewGroup holder,
                                   final View sheetRoot, int kind, List<MenuRow> rows) {
        dismissActiveFlyout();
        final float density = activity.getResources().getDisplayMetrics().density;
        View decor = activity.getWindow().getDecorView();
        int screenW = decor.getWidth();
        int screenH = decor.getHeight();

        // On post cards the Feed post menu lines up with the card's contents.
        final boolean post = kind == KIND_POST;
        final boolean onCard = post && CardPosts.isPatchInstalled() && CardPosts.isEnabled(activity)
                && FrostedGlassMenus.resolveDarkFrost(activity, true);
        int menuW = Math.min(Math.round(228f * density), screenW - Math.round(28f * density));
        int maxH = Math.round(screenH * 0.65f);
        int effectiveMaxH = maxH;
        float cornerRadius = 18f * density;

        int gravity = Gravity.TOP | Gravity.END;
        int xOffset = Math.round(12f * density);
        int topY = Math.round(88f * density);
        int leftX = screenW - xOffset - menuW;
        float pivotX = menuW;
        float anchorY = 0f;

        if (kind == KIND_FOLLOW) {
            View followBtn = findFollowingButtonAnchor(activity);
            if (followBtn != null) {
                int[] fLoc = new int[2];
                followBtn.getLocationOnScreen(fLoc);
                menuW = Math.max(Math.round(120f * density),
                        Math.min(screenW - Math.round(24f * density), followBtn.getWidth()));
                topY = fLoc[1] + followBtn.getHeight() + Math.round(4f * density);
                int desiredLeft = Math.max(Math.round(12f * density),
                        Math.min(screenW - menuW - Math.round(12f * density), fLoc[0]));
                gravity = Gravity.TOP | Gravity.START;
                xOffset = desiredLeft;
                leftX = desiredLeft;
                pivotX = menuW / 2f;
            }
        } else {
            float maxYDp = kind == KIND_POST ? Math.max(180f, (screenH / density) - 64f) : 140f;
            View anchor = findTopRightMenuAnchor(activity, density, maxYDp);
            if (anchor != null) {
                int[] aLoc = new int[2];
                anchor.getLocationOnScreen(aLoc);
                int anchorBottom = aLoc[1] + anchor.getHeight();
                int gap = Math.round(6f * density);
                int topSafe = Math.round(52f * density);
                int bottomSafe = screenH - Math.round(92f * density);
                int estimatedH = Math.min(maxH, Math.round((rows.size() * 44f + 16f) * density));
                int spaceBelow = bottomSafe - (anchorBottom + gap);

                int anchorRightMargin = screenW - (aLoc[0] + anchor.getWidth());
                if (anchorRightMargin >= Math.round(6f * density)
                        && anchorRightMargin <= Math.round(48f * density)) {
                    xOffset = anchorRightMargin;
                }
                // Level with the card's contents: its 7dp side margin and 7dp inside that.
                if (onCard) xOffset = Math.round(14f * density);

                if (kind == KIND_POST && spaceBelow < estimatedH) {
                    // Post is low / half-visible: open neatly to the left of the menu button
                    // within the post's available vertical space without overlapping the nav bar.
                    int leftOfBtnXOffset = (screenW - aLoc[0]) + Math.round(8f * density);
                    int maxOffset = screenW - menuW - Math.round(12f * density);
                    xOffset = Math.max(xOffset, Math.min(leftOfBtnXOffset, Math.max(xOffset, maxOffset)));
                    topY = Math.max(topSafe, Math.min(aLoc[1], bottomSafe - estimatedH));
                    effectiveMaxH = Math.max(Math.round(120f * density), Math.min(maxH, bottomSafe - topY));
                } else {
                    topY = anchorBottom + gap;
                    if (spaceBelow > Math.round(120f * density)) {
                        effectiveMaxH = Math.min(maxH, spaceBelow);
                    }
                }
                leftX = screenW - xOffset - menuW;
                if (post) {
                    // It grows out of the button, wherever it ended up beside it.
                    anchorY = aLoc[1] + anchor.getHeight() / 2f - topY;
                }
            }
        }

        // Keep flyout inside screen vertically
        int maxTopY = screenH - Math.round(140f * density);
        if (topY > maxTopY) topY = Math.max(Math.round(60f * density), maxTopY);
        final int finalMaxH = effectiveMaxH;

        final boolean[] actionTriggered = new boolean[]{false};
        final FlyoutDialog flyout = new FlyoutDialog(activity);
        activeFlyout = new WeakReference<>(flyout);

        Window w = flyout.getWindow();
        if (w != null) {
            w.requestFeature(Window.FEATURE_NO_TITLE);
            w.setBackgroundDrawable(new ColorDrawable(0));
            w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND
                    | WindowManager.LayoutParams.FLAG_TRANSLUCENT_NAVIGATION
                    | WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS
                    | WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            w.addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    | WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
                    | WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                    | WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS);

            WindowManager.LayoutParams lp = w.getAttributes();
            lp.gravity = gravity;
            lp.x = xOffset;
            lp.y = topY;
            lp.width = menuW;
            lp.height = WindowManager.LayoutParams.WRAP_CONTENT;
            lp.dimAmount = 0f;
            if (Build.VERSION.SDK_INT >= 28) {
                lp.layoutInDisplayCutoutMode =
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            }
            w.setAttributes(lp);
        }

        final boolean darkFrost = FrostedGlassMenus.resolveDarkFrost(activity, true);
        final LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setClipToOutline(true);
        final FrostedFlyoutDrawable frostedBg = new FrostedFlyoutDrawable(
                activity, card, density, leftX, topY, cornerRadius, darkFrost);
        card.setBackground(frostedBg);

        ScrollView scroll = new ScrollView(activity);
        scroll.setVerticalScrollBarEnabled(false);
        scroll.setOverScrollMode(View.OVER_SCROLL_NEVER);

        LinearLayout list = new LinearLayout(activity);
        list.setOrientation(LinearLayout.VERTICAL);
        int padV = Math.round(6f * density);
        list.setPadding(0, padV, 0, padV);

        for (int i = 0; i < rows.size(); i++) {
            final MenuRow item = rows.get(i);
            LinearLayout rowView = new LinearLayout(activity);
            rowView.setOrientation(LinearLayout.HORIZONTAL);
            rowView.setGravity(Gravity.CENTER_VERTICAL);
            rowView.setMinimumHeight(Math.round(40f * density));
            rowView.setPaddingRelative(Math.round(14f * density), Math.round(8f * density),
                    Math.round(14f * density), Math.round(8f * density));
            rowView.setBackground(new RippleDrawable(
                    ColorStateList.valueOf(darkFrost ? 0x28FFFFFF : 0x1F000000),
                    null,
                    new ColorDrawable(0xFFFFFFFF)));

            int rowTextColor = item.textColor;
            if (!darkFrost) {
                rowTextColor = (item.textColor == 0xFFF87171) ? 0xFFDC2626 : 0xFF111827;
            }

            if (item.icon != null) {
                ImageView iv = new ImageView(activity);
                Drawable copy = item.icon.getConstantState() != null
                        ? item.icon.getConstantState().newDrawable(activity.getResources()).mutate()
                        : item.icon;
                copy.setTint(rowTextColor);
                iv.setImageDrawable(copy);
                LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                        Math.round(18f * density), Math.round(18f * density));
                ilp.setMarginEnd(Math.round(10f * density));
                rowView.addView(iv, ilp);
            }

            LinearLayout textCol = new LinearLayout(activity);
            textCol.setOrientation(LinearLayout.VERTICAL);
            TextView tv = new TextView(activity);
            tv.setText(item.label);
            tv.setTextColor(rowTextColor);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            tv.setTypeface(null, Typeface.NORMAL);
            tv.setSingleLine(true);
            tv.setEllipsize(TextUtils.TruncateAt.END);
            textCol.addView(tv);

            if (item.subLabel != null && !item.subLabel.isEmpty()) {
                TextView sub = new TextView(activity);
                sub.setText(item.subLabel);
                sub.setTextColor(darkFrost ? 0x99F1F5F9 : 0x99111827);
                sub.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
                sub.setSingleLine(true);
                sub.setEllipsize(TextUtils.TruncateAt.END);
                textCol.addView(sub);
            }

            rowView.addView(textCol, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            rowView.setOnClickListener(v -> {
                actionTriggered[0] = true;
                flyout.dismiss();
                final int origKind = kind;
                holder.post(() -> {
                    try {
                        if (!item.target.performClick()) {
                            simulateTap(item.target);
                        }
                        // Keep sheet invisible so it never flashes when closing; only restore
                        // visibility if a sub-sheet (like Report or Playback speed) stays open.
                        sheetRoot.postDelayed(() -> {
                            try {
                                if (sheetRoot.isAttachedToWindow() && holder.isShown()
                                        && sheetRoot.getVisibility() != View.GONE
                                        && detectSheetKind(activity, sheetRoot) != origKind) {
                                    sheetRoot.setVisibility(View.VISIBLE);
                                    sheetRoot.setAlpha(1f);
                                }
                            } catch (Throwable ignored) {}
                        }, 220L);
                    } catch (Throwable ignored) {}
                });
            });
            list.addView(rowView);

            if (i + 1 < rows.size()) {
                View div = new View(activity);
                div.setBackgroundColor(darkFrost ? 0x1AFFFFFF : 0x14000000);
                LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, 1);
                dlp.setMarginStart(Math.round(14f * density));
                dlp.setMarginEnd(Math.round(14f * density));
                list.addView(div, dlp);
            }
        }

        scroll.addView(list, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        card.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (b - t > finalMaxH) {
                ViewGroup.LayoutParams lp = scroll.getLayoutParams();
                if (lp != null && lp.height != finalMaxH) {
                    lp.height = finalMaxH;
                    scroll.setLayoutParams(lp);
                }
            }
        });

        flyout.setCanceledOnTouchOutside(true);
        flyout.setOnDismissListener(d -> {
            hideStoryDim(true);
            if (!actionTriggered[0]) {
                dismissUnderlyingSheet(activity, holder);
            }
        });

        card.setPivotX(pivotX);
        card.setPivotY(Math.max(0f, anchorY));
        float from = 0.6f;
        card.setScaleX(from);
        card.setScaleY(from);
        card.setAlpha(0f);
        flyout.leaving = card;
        if (kind == KIND_STORY) flyout.onLeave = () -> hideStoryDim(true);
        for (int i = 0; i < list.getChildCount(); i++) {
            list.getChildAt(i).setAlpha(0f);
            list.getChildAt(i).setTranslationY(-6f * density);
        }

        flyout.setContentView(card, new ViewGroup.LayoutParams(menuW, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) {
                // Redrawing the blur records the whole screen, so it waits until the menu has opened.
                v.postDelayed(() -> {
                    if (v.isAttachedToWindow() && !flyout.closing) frostedBg.startLive();
                }, 320L);
            }
            @Override public void onViewDetachedFromWindow(View v) { frostedBg.stopLive(); }
        });
        if (kind == KIND_STORY) {
            showStoryDim(activity);
        }
        // Mark sheetRoot INVISIBLE before showing the flyout so HushGram's GlassTabBar.showsASheet()
        // returns false and keeps the see-through gesture bar active with zero flash.
        if (sheetRoot != null) {
            sheetRoot.setVisibility(View.INVISIBLE);
        }
        flyout.show();
        card.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(260L)
                .setInterpolator(new PathInterpolator(0.2f, 0f, 0f, 1f)).start();
        // The rows follow one another in, all done soon after the menu has its size.
        for (int i = 0; i < list.getChildCount(); i++) {
            list.getChildAt(i).animate().alpha(1f).translationY(0f)
                    .setStartDelay(40L + Math.min(i, 12) * 12L).setDuration(160L).start();
        }
    }

    private static void simulateTap(View target) {
        try {
            long now = SystemClock.uptimeMillis();
            float cx = target.getWidth() / 2f;
            float cy = target.getHeight() / 2f;
            MotionEvent down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, cx, cy, 0);
            MotionEvent up = MotionEvent.obtain(now, now + 10L, MotionEvent.ACTION_UP, cx, cy, 0);
            target.dispatchTouchEvent(down);
            target.dispatchTouchEvent(up);
            down.recycle();
            up.recycle();
        } catch (Throwable ignored) {}
    }

    private static void dismissUnderlyingSheet(Activity activity, ViewGroup holder) {
        try {
            int outsideId = resId(activity, "touch_outside");
            View outside = outsideId != 0 ? activity.findViewById(outsideId) : null;
            if (outside != null && outside.isClickable()) {
                outside.performClick();
                return;
            }
            if (holder.isShown()) {
                activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BACK));
                activity.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK));
            }
        } catch (Throwable ignored) {}
    }

    /** A flyout that can shrink back into its button before it goes. */
    private static final class FlyoutDialog extends Dialog {
        /** The view to animate out, or null to go at once. */
        View leaving;
        Runnable onLeave;
        boolean closing;
        private final Activity owner;

        FlyoutDialog(Activity activity) {
            super(activity, android.R.style.Theme_Translucent_NoTitleBar);
            owner = activity;
        }

        @Override public void dismiss() {
            View view = leaving;
            if (view == null || !view.isAttachedToWindow() || owner.isFinishing() || owner.isDestroyed()) {
                close();
                return;
            }
            if (closing) return;
            closing = true;
            // The Story dim leaves with the menu, not after it.
            if (onLeave != null) onLeave.run();
            Window window = getWindow();
            if (window != null) window.addFlags(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
            view.animate().cancel();
            view.animate().alpha(0f).scaleX(0.85f).scaleY(0.85f).setStartDelay(0L).setDuration(140L)
                    .setInterpolator(new PathInterpolator(0.3f, 0f, 1f, 1f)).start();
            // Timed, not tied to the animation's end: that never comes if something cancels it.
            view.postDelayed(this::close, 150L);
        }

        private void close() {
            try {
                super.dismiss();
            } catch (Throwable ignored) {}
        }
    }

    /**
     * Frosted glass background matching HushGram's floating navigation bar.
     */
    private static final class FrostedFlyoutDrawable extends Drawable {
        private final Activity activity;
        private final View targetView;
        private final float density;
        private final int flyoutLeftOnScreen;
        private final int flyoutTopOnScreen;
        private final float cornerRadius;
        private final boolean dark;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Path clipPath = new Path();
        private final Handler handler = new Handler(Looper.getMainLooper());
        private Object blurNode;
        private boolean isRecording;
        private boolean liveRunning;
        private boolean dirty = true;

        private final Runnable tick = new Runnable() {
            @Override
            public void run() {
                if (!liveRunning || targetView == null || !targetView.isAttachedToWindow() || !targetView.isShown()) {
                    liveRunning = false;
                    return;
                }
                dirty = true;
                targetView.invalidate();
                handler.postDelayed(this, 45L);
            }
        };

        FrostedFlyoutDrawable(Activity activity, View targetView, float density, int flyoutLeftOnScreen,
                              int flyoutTopOnScreen, float cornerRadius, boolean dark) {
            this.activity = activity;
            this.targetView = targetView;
            this.density = density;
            this.flyoutLeftOnScreen = flyoutLeftOnScreen;
            this.flyoutTopOnScreen = flyoutTopOnScreen;
            this.cornerRadius = cornerRadius;
            this.dark = dark;
            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStrokeWidth(Math.max(1f, density));
            rimPaint.setColor(dark ? 0x42FFFFFF : 0x2E000000);
        }

        void startLive() {
            dirty = true;
            if (!liveRunning) {
                liveRunning = true;
                handler.removeCallbacks(tick);
                handler.postDelayed(tick, 45L);
            }
            if (targetView != null) targetView.invalidate();
        }

        void stopLive() {
            liveRunning = false;
            handler.removeCallbacks(tick);
            dirty = true;
        }

        private boolean drawFrostedBackdrop(Canvas canvas, int w, int h) {
            if (FrostedGlassMenus.isSolidTheme(activity)) return false;
            if (Build.VERSION.SDK_INT < 31 || !canvas.isHardwareAccelerated() || isRecording) return false;
            if (activity.isFinishing() || activity.isDestroyed()) return false;
            try {
                View decor = activity.getWindow().getDecorView();
                if (!(decor instanceof ViewGroup)) return false;
                ViewGroup vg = (ViewGroup) decor;
                if (vg.getChildCount() == 0) return false;
                View contentRoot = vg.getChildAt(0);
                if (contentRoot == null || !contentRoot.isAttachedToWindow() || contentRoot.getWidth() <= 0) {
                    return false;
                }

                int pad = Math.round(24f * density);
                int nw = w + pad * 2;
                int nh = h + pad * 2;

                RenderNode node = (RenderNode) blurNode;
                if (node == null || !node.hasDisplayList() || dirty) {
                    if (node == null) {
                        node = new RenderNode("frgram-flyout-frost");
                        node.setClipToOutline(true);
                        blurNode = node;
                    }
                    float blurPx = Math.max(2f, 20f * density);
                    ColorMatrix cm = new ColorMatrix();
                    cm.setSaturation(1.25f);
                    node.setRenderEffect(RenderEffect.createChainEffect(
                            RenderEffect.createColorFilterEffect(new ColorMatrixColorFilter(cm)),
                            RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)));
                    node.setPosition(0, 0, nw, nh);
                    Outline outline = new Outline();
                    outline.setRoundRect(pad, pad, pad + w, pad + h, cornerRadius);
                    node.setOutline(outline);

                    int[] rootLoc = new int[2];
                    contentRoot.getLocationOnScreen(rootLoc);
                    float dx = pad - (flyoutLeftOnScreen - rootLoc[0]);
                    float dy = pad - (flyoutTopOnScreen - rootLoc[1]);

                    isRecording = true;
                    RecordingCanvas rc = node.beginRecording(nw, nh);
                    try {
                        rc.translate(dx, dy);
                        contentRoot.draw(rc);
                    } finally {
                        node.endRecording();
                        isRecording = false;
                    }
                    dirty = false;
                }
                int saved = canvas.save();
                clipPath.reset();
                clipPath.addRoundRect(rect, cornerRadius, cornerRadius, Path.Direction.CW);
                canvas.clipPath(clipPath);
                canvas.translate(-pad, -pad);
                canvas.drawRenderNode(node);
                canvas.restoreToCount(saved);
                return true;
            } catch (Throwable ignored) {
                isRecording = false;
                return false;
            }
        }

        @Override
        public void draw(Canvas canvas) {
            int w = getBounds().width();
            int h = getBounds().height();
            if (w <= 0 || h <= 0) return;

            rect.set(0f, 0f, w, h);
            boolean solid = FrostedGlassMenus.isSolidTheme(activity);
            boolean blurred = !solid && drawFrostedBackdrop(canvas, w, h);

            if (solid) {
                fillPaint.setColor(FrostedGlassMenus.resolveSolidColor(activity, dark));
            } else {
                fillPaint.setColor(dark
                        ? (blurred ? 0xA81D232B : 0xEB181D24)
                        : (blurred ? 0xB8F4F6FA : 0xF0FFFFFF));
            }
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, fillPaint);

            if (!solid) {
                sheenPaint.setShader(new LinearGradient(
                        0f, 0f, 0f, h,
                        dark ? 0x26FFFFFF : 0x45FFFFFF,
                        dark ? 0x05FFFFFF : 0x08FFFFFF,
                        Shader.TileMode.CLAMP));
                canvas.drawRoundRect(rect, cornerRadius, cornerRadius, sheenPaint);
            }

            float half = rimPaint.getStrokeWidth() / 2f;
            rect.inset(half, half);
            canvas.drawRoundRect(rect, Math.max(0f, cornerRadius - half),
                    Math.max(0f, cornerRadius - half), rimPaint);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter colorFilter) {}
        @Override @SuppressWarnings("deprecation") public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
