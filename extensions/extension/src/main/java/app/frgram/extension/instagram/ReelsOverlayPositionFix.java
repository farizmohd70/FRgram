package app.frgram.extension.instagram;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.Collections;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Adjusts vertical positions of Reels overlays so they do not overlap HushGram's seekbar/duration:
 * 1) Moves the Reels fullscreen exit button up above the seekbar and duration label.
 * 2) Moves the "Slide down to lock 2x speed" indicator up above the seekbar.
 */
public final class ReelsOverlayPositionFix {

    private static final String PREFS_FILE = "frgram_row_fix";
    private static final String KEY_FULLSCREEN_EXIT = "reels_fullscreen_exit_fix";
    private static final String KEY_SPEED_HINT = "reels_speed_hint_fix";

    private static final float GAP_ABOVE_SEEKBAR_DP = 12f;
    private static final float FALLBACK_EXIT_SHIFT_DP = 28f;
    private static final float FALLBACK_SPEED_SHIFT_DP = 20f;
    private static final int MAX_DEPTH = 14;

    private static volatile boolean patchFullscreenExit;
    private static volatile boolean patchSpeedHint;
    private static int cachedPagerId = -1;
    private static int cachedUfiId = -1;
    private static long lastApplyMs;
    private static volatile boolean callbacksInstalled;
    private static volatile Context appContext;

    private static final int[] WIN_LOC = new int[2];
    private static final WeakHashMap<Activity, ViewTreeObserver.OnPreDrawListener> listeners =
            new WeakHashMap<>();
    private static final Set<View> shiftedExitViews =
            Collections.newSetFromMap(new WeakHashMap<>());
    private static final Set<View> shiftedSpeedViews =
            Collections.newSetFromMap(new WeakHashMap<>());

    private ReelsOverlayPositionFix() {}

    public static void installFullscreenExit(Context context) {
        patchFullscreenExit = true;
        ensureInstalled(context);
    }

    public static void installSpeedHint(Context context) {
        patchSpeedHint = true;
        ensureInstalled(context);
    }

    private static void ensureInstalled(Context context) {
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
            @Override
            public void onActivityResumed(Activity activity) {
                attach(activity);
            }

            @Override
            public void onActivityPaused(Activity activity) {
                detach(activity);
            }

            @Override public void onActivityCreated(Activity a, Bundle b) {}
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle out) {}
            @Override public void onActivityDestroyed(Activity a) { detach(a); }
        });
    }

    public static boolean isFullscreenExitPatchInstalled() {
        return patchFullscreenExit;
    }

    public static boolean isSpeedHintPatchInstalled() {
        return patchSpeedHint;
    }

    public static boolean isFullscreenExitEnabled(Context context) {
        return getBool(context, KEY_FULLSCREEN_EXIT);
    }

    public static void setFullscreenExitEnabled(Context context, boolean enabled) {
        setBool(context, KEY_FULLSCREEN_EXIT, enabled);
    }

    public static boolean isSpeedHintEnabled(Context context) {
        return getBool(context, KEY_SPEED_HINT);
    }

    public static void setSpeedHintEnabled(Context context, boolean enabled) {
        setBool(context, KEY_SPEED_HINT, enabled);
    }

    private static final java.util.concurrent.ConcurrentHashMap<String, Boolean> prefCache =
            new java.util.concurrent.ConcurrentHashMap<>();

    private static boolean getBool(Context context, String key) {
        Boolean cached = prefCache.get(key);
        if (cached != null) return cached;
        try {
            Context ctx = context != null ? context : appContext;
            if (ctx == null) return true;
            boolean val = ctx.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE).getBoolean(key, true);
            prefCache.put(key, val);
            return val;
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static void setBool(Context context, String key, boolean val) {
        prefCache.put(key, val);
        try {
            Context ctx = context != null ? context : appContext;
            if (ctx == null) return;
            ctx.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .edit().putBoolean(key, val).apply();
        } catch (Throwable ignored) {}
    }

    private static void attach(final Activity activity) {
        if (activity == null || activity.isFinishing() || listeners.containsKey(activity)) return;
        try {
            View decor = activity.getWindow().getDecorView();
            ViewTreeObserver.OnPreDrawListener listener = () -> {
                apply(activity);
                return true;
            };
            decor.getViewTreeObserver().addOnPreDrawListener(listener);
            listeners.put(activity, listener);
        } catch (Throwable ignored) {}
    }

    private static void detach(Activity activity) {
        if (activity == null) return;
        ViewTreeObserver.OnPreDrawListener listener = listeners.remove(activity);
        if (listener == null) return;
        try {
            activity.getWindow().getDecorView().getViewTreeObserver().removeOnPreDrawListener(listener);
        } catch (Throwable ignored) {}
    }

    private static void resetSet(Set<View> set) {
        if (set.isEmpty()) return;
        for (View v : set) {
            if (v != null && v.getTranslationY() != 0f) {
                v.setTranslationY(0f);
            }
        }
        set.clear();
    }

    private static void apply(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        if (FeedScroll.busy(activity)) return;

        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastApplyMs < 64L) return;
        lastApplyMs = now;

        boolean doExit = patchFullscreenExit && isFullscreenExitEnabled(activity);
        boolean doSpeed = patchSpeedHint && isSpeedHintEnabled(activity);

        if (!doExit) resetSet(shiftedExitViews);
        if (!doSpeed) resetSet(shiftedSpeedViews);
        if (!doExit && !doSpeed) return;

        if (cachedPagerId < 0) {
            cachedPagerId = activity.getResources().getIdentifier(
                    "clips_viewer_view_pager", "id", activity.getPackageName());
        }
        int pagerId = cachedPagerId;
        if (pagerId == 0) return;
        View pager = activity.findViewById(pagerId);
        if (pager == null || !pager.isShown() || pager.getWidth() <= 0 || pager.getHeight() <= 0) {
            return;
        }

        pager.getLocationInWindow(WIN_LOC);
        int containerLeft = WIN_LOC[0];
        int containerTop = WIN_LOC[1];
        int containerRight = containerLeft + pager.getWidth();
        int containerBottom = containerTop + pager.getHeight();
        float d = activity.getResources().getDisplayMetrics().density;

        View scanRoot = (pager.getParent() instanceof View) ? (View) pager.getParent() : pager;
        SeekBar seekBar = findVisibleSeekBar(pager, 0);
        int seekTop = -1;
        if (seekBar != null) {
            seekBar.getLocationInWindow(WIN_LOC);
            seekTop = WIN_LOC[1];
        }

        if (doExit) {
            if (cachedUfiId < 0) {
                cachedUfiId = activity.getResources().getIdentifier(
                        "clips_ufi_component", "id", activity.getPackageName());
            }
            int ufiId = cachedUfiId;
            boolean ufiVisible = isAnyVisibleById(pager, ufiId, 0);
            int refTop = seekTop;
            if (seekTop > 0) {
                int durationTop = findDurationLabelTop(scanRoot, seekTop, containerRight, d, 0);
                if (durationTop > 0 && durationTop < refTop) {
                    refTop = durationTop;
                }
            }
            scanFullscreenExit(scanRoot, ufiId, ufiVisible, containerRight, containerBottom, refTop, d, 0);
        }

        if (doSpeed) {
            scanSpeedHint(scanRoot, containerTop, containerBottom, pager.getHeight(), seekTop, d, 0);
        }
    }

    private static SeekBar findVisibleSeekBar(View v, int depth) {
        if (depth > MAX_DEPTH || v == null || v.getVisibility() != View.VISIBLE) return null;
        if (v instanceof SeekBar && v.getWidth() > 0 && v.getHeight() > 0) {
            return (SeekBar) v;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                SeekBar sb = findVisibleSeekBar(g.getChildAt(i), depth + 1);
                if (sb != null) return sb;
            }
        }
        return null;
    }

    private static int findDurationLabelTop(View v, int seekTop, int containerRight, float d, int depth) {
        if (depth > MAX_DEPTH || v == null || v.getVisibility() != View.VISIBLE || v.getAlpha() <= 0.05f) {
            return -1;
        }
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null) {
                String s = cs.toString().trim();
                if (s.contains(":") && s.contains("/") && s.length() <= 16) {
                    v.getLocationInWindow(WIN_LOC);
                    int top = WIN_LOC[1];
                    int right = WIN_LOC[0] + v.getWidth();
                    if (right >= containerRight - 110f * d && top >= seekTop - 36f * d && top <= seekTop + 8f * d) {
                        return top;
                    }
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                int found = findDurationLabelTop(g.getChildAt(i), seekTop, containerRight, d, depth + 1);
                if (found > 0) return found;
            }
        }
        return -1;
    }

    private static boolean isAnyVisibleById(View v, int id, int depth) {
        if (id == 0 || depth > MAX_DEPTH || v == null || v.getVisibility() != View.VISIBLE || v.getAlpha() <= 0.15f) {
            return false;
        }
        if (v.getId() == id && v.getWidth() > 0 && v.getHeight() > 0) {
            return true;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (isAnyVisibleById(g.getChildAt(i), id, depth + 1)) return true;
            }
        }
        return false;
    }

    private static boolean isInsideId(View v, int id) {
        if (id == 0 || v == null) return false;
        if (v.getId() == id) return true;
        ViewParent p = v.getParent();
        while (p instanceof View) {
            if (((View) p).getId() == id) return true;
            p = p.getParent();
        }
        return false;
    }

    private static boolean hasFullscreenExitDesc(View v) {
        CharSequence cd = v.getContentDescription();
        if (cd == null) return false;
        String s = cd.toString().toLowerCase(Locale.US);
        return (s.contains("full screen") || s.contains("fullscreen"))
                && (s.contains("exit") || s.contains("collapse") || s.contains("leave") || s.contains("close"));
    }

    private static void scanFullscreenExit(
            View v, int ufiId, boolean ufiVisible,
            int containerRight, int containerBottom, int refTop, float d, int depth) {
        if (depth > MAX_DEPTH || v == null || v.getVisibility() != View.VISIBLE || v.getAlpha() <= 0.05f) {
            return;
        }
        if (v instanceof SeekBar || v instanceof TextView) return;

        int w = v.getWidth();
        int h = v.getHeight();
        if (w >= 24f * d && w <= 68f * d && h >= 24f * d && h <= 68f * d
                && Math.abs(w - h) <= 18f * d
                && (v.isClickable() || v instanceof ImageView || hasFullscreenExitDesc(v))) {
            v.getLocationInWindow(WIN_LOC);
            float baseRight = WIN_LOC[0] + w - v.getTranslationX();
            float baseBottom = WIN_LOC[1] + h - v.getTranslationY();
            if (baseRight >= containerRight - 48f * d && baseRight <= containerRight + 4f * d
                    && baseBottom >= containerBottom - 120f * d && baseBottom <= containerBottom + 4f * d) {
                if (hasFullscreenExitDesc(v) || (!ufiVisible && !isInsideId(v, ufiId))) {
                    float targetTy = (refTop > 0)
                            ? Math.min(0f, (refTop - GAP_ABOVE_SEEKBAR_DP * d) - baseBottom)
                            : -FALLBACK_EXIT_SHIFT_DP * d;
                    if (Math.abs(v.getTranslationY() - targetTy) > 0.5f) {
                        v.setTranslationY(targetTy);
                    }
                    shiftedExitViews.add(v);
                    return;
                }
            }
        }

        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                scanFullscreenExit(g.getChildAt(i), ufiId, ufiVisible, containerRight, containerBottom, refTop, d, depth + 1);
            }
        }
    }

    private static boolean isSpeedHintMatch(View v) {
        Object tag = v.getTag();
        if ("swipe_indicator".equals(tag)) return true;

        CharSequence cd = v.getContentDescription();
        if (cd != null) {
            String s = cd.toString().toLowerCase(Locale.US);
            if (s.contains("2x speed") || s.contains("slide down to lock") || s.contains("lock 2x")) {
                return true;
            }
        }
        if (v instanceof TextView) {
            CharSequence text = ((TextView) v).getText();
            if (text != null) {
                String s = text.toString().toLowerCase(Locale.US);
                return s.contains("2x speed") || s.contains("slide down to lock") || s.contains("lock 2x");
            }
        }
        return false;
    }

    private static void scanSpeedHint(
            View v, int containerTop, int containerBottom, int pagerH, int seekTop, float d, int depth) {
        if (depth > MAX_DEPTH || v == null || v.getVisibility() != View.VISIBLE || v.getAlpha() <= 0.05f) {
            return;
        }
        if (v instanceof SeekBar) return;

        if (isSpeedHintMatch(v)) {
            View target = v;
            if (v instanceof TextView && v.getParent() instanceof ViewGroup) {
                ViewGroup p = (ViewGroup) v.getParent();
                if (p.getHeight() > 0 && p.getHeight() <= 80f * d && p.getWidth() < pagerH) {
                    target = p;
                }
            }
            target.getLocationInWindow(WIN_LOC);
            float baseTop = WIN_LOC[1] - target.getTranslationY();
            float baseBottom = baseTop + target.getHeight();
            if (baseTop >= containerBottom - pagerH * 0.35f && baseTop <= containerBottom) {
                float targetTy = (seekTop > 0)
                        ? Math.min(0f, (seekTop - GAP_ABOVE_SEEKBAR_DP * d) - baseBottom)
                        : -FALLBACK_SPEED_SHIFT_DP * d;
                if (Math.abs(target.getTranslationY() - targetTy) > 0.5f) {
                    target.setTranslationY(targetTy);
                }
                shiftedSpeedViews.add(target);
                return;
            }
        }

        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                scanSpeedHint(g.getChildAt(i), containerTop, containerBottom, pagerH, seekTop, d, depth + 1);
            }
        }
    }
}
