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

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Ensures Instagram's double-tap like heart animation (LikeActionView) stays at full brightness
 * while HushGram's Burn-in guard dims the Reels controls (when "Dim the like animation too" is off),
 * regardless of whether HushGram's "Change the like animation" patch is active.
 */
public final class BurnInHeartFix {

    private static final String PREFS_FILE = "frgram_row_fix";
    private static final String KEY_ENABLED = "burnin_heart_fix";
    private static final String PAGER_ID = "clips_viewer_view_pager";
    private static final String LIKE_VIEW_CLASS = "com.instagram.ui.mediaactions.LikeActionView";
    private static final String HUSHGRAM_BURN_IN_CLASS =
            "app.hushgram.extension.instagram.reels.BurnInGuard";
    private static final float DIM_LEVEL = 0.25f;

    private static volatile boolean installed;
    private static volatile boolean patchInstalled;

    private static boolean dimHeartResolved;
    private static Method dimHeartMethod;
    private static Method liftHeartMethod;

    private static final WeakHashMap<Activity, ViewTreeObserver.OnPreDrawListener> listeners =
            new WeakHashMap<>();
    private static final WeakHashMap<Activity, State> states = new WeakHashMap<>();

    private static final class State {
        final Map<View, Float> liftedAncestors = new HashMap<>();
        final Map<View, Float> dimmedSiblings = new HashMap<>();
    }

    private BurnInHeartFix() {}

    public static boolean isPatchInstalled() {
        return patchInstalled;
    }

    public static boolean isEnabled(Context context) {
        try {
            if (context == null) return true;
            return context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .getBoolean(KEY_ENABLED, true);
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static void setEnabled(Context context, boolean enabled) {
        try {
            if (context == null) return;
            context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .edit().putBoolean(KEY_ENABLED, enabled).apply();
        } catch (Throwable ignored) {}
    }

    public static void install(Context context) {
        patchInstalled = true;
        if (installed || !(context instanceof Application)) return;
        installed = true;
        ((Application) context).registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity a, Bundle b) {}
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityResumed(Activity a) {
                try {
                    // Post so our OnPreDrawListener runs after HushGram's BurnInGuard listener.
                    a.getWindow().getDecorView().post(() -> attach(a));
                } catch (Throwable ignored) {}
            }
            @Override public void onActivityPaused(Activity a) {
                restoreState(states.get(a));
                detach(a);
            }
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            @Override public void onActivityDestroyed(Activity a) {
                restoreState(states.get(a));
                detach(a);
                states.remove(a);
            }
        });
    }

    private static void attach(final Activity activity) {
        try {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            detach(activity);
            final View decor = activity.getWindow().getDecorView();
            ViewTreeObserver.OnPreDrawListener listener = () -> {
                tick(activity);
                return true;
            };
            decor.getViewTreeObserver().addOnPreDrawListener(listener);
            listeners.put(activity, listener);
        } catch (Throwable ignored) {}
    }

    private static void detach(Activity activity) {
        try {
            ViewTreeObserver.OnPreDrawListener listener = listeners.remove(activity);
            if (listener != null) {
                View decor = activity.getWindow().getDecorView();
                if (decor.getViewTreeObserver().isAlive()) {
                    decor.getViewTreeObserver().removeOnPreDrawListener(listener);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static State stateOf(Activity activity) {
        State s = states.get(activity);
        if (s == null) {
            s = new State();
            states.put(activity, s);
        }
        return s;
    }

    private static boolean shouldDimHeartFromHushGram() {
        if (!dimHeartResolved) {
            dimHeartResolved = true;
            try {
                Class<?> cls = Class.forName(HUSHGRAM_BURN_IN_CLASS);
                Method m = cls.getDeclaredMethod("dimHeart");
                m.setAccessible(true);
                dimHeartMethod = m;
                Method lift = cls.getDeclaredMethod("lift", View.class);
                lift.setAccessible(true);
                liftHeartMethod = lift;
            } catch (Throwable ignored) {}
        }
        if (dimHeartMethod != null) {
            try {
                Object res = dimHeartMethod.invoke(null);
                return Boolean.TRUE.equals(res);
            } catch (Throwable ignored) {}
        }
        return false;
    }

    private static void tick(Activity activity) {
        try {
            if (FeedScroll.busy(activity)) return;
            State state = stateOf(activity);
            if (!isEnabled(activity) || shouldDimHeartFromHushGram()) {
                restoreState(state);
                return;
            }

            int pagerId = activity.getResources().getIdentifier(
                    PAGER_ID, "id", activity.getPackageName());
            View pager = pagerId != 0 ? activity.findViewById(pagerId) : null;
            if (pager == null || !pager.isShown()) {
                restoreState(state);
                return;
            }

            View activeHeart = findActiveHeart(pager, 0);
            if (activeHeart == null) {
                restoreState(state);
                return;
            }

            // Tell HushGram's BurnInGuard itself to lift activeHeart's dimmed container so
            // BurnInGuard.DRAW skips re-dimming it, and ensure our listener stays after DRAW.
            if (liftHeartMethod != null) {
                try {
                    liftHeartMethod.invoke(null, activeHeart);
                } catch (Throwable ignored) {}
            }
            if (state.liftedAncestors.isEmpty()) {
                final View decor = activity.getWindow().getDecorView();
                decor.post(() -> attach(activity));
            }

            // Collect path from activeHeart up to pager so we don't dim the heart's own chain.
            Set<View> heartChain = new HashSet<>();
            View cur = activeHeart;
            while (cur != null && cur != pager) {
                heartChain.add(cur);
                ViewParent p = cur.getParent();
                cur = p instanceof View ? (View) p : null;
            }

            // Lift any dimmed ancestor (e.g. clips_item_overlay_component) to 1f while keeping
            // non-heart siblings dimmed at 0.25f.
            cur = activeHeart.getParent() instanceof View ? (View) activeHeart.getParent() : null;
            while (cur != null && cur != pager) {
                float alpha = cur.getAlpha();
                if (alpha < 0.95f || state.liftedAncestors.containsKey(cur)) {
                    if (!state.liftedAncestors.containsKey(cur)) {
                        state.liftedAncestors.put(cur, alpha);
                    }
                    if (cur instanceof ViewGroup) {
                        ViewGroup g = (ViewGroup) cur;
                        for (int i = 0; i < g.getChildCount(); i++) {
                            View child = g.getChildAt(i);
                            if (heartChain.contains(child) || child.getVisibility() != View.VISIBLE) {
                                continue;
                            }
                            if (!state.dimmedSiblings.containsKey(child) && child.getAlpha() > 0.35f) {
                                state.dimmedSiblings.put(child, child.getAlpha());
                            }
                            if (state.dimmedSiblings.containsKey(child) && child.getAlpha() > DIM_LEVEL + 0.02f) {
                                child.setAlpha(DIM_LEVEL);
                            }
                        }
                    }
                    if (cur.getAlpha() < 0.99f) {
                        cur.setAlpha(1f);
                    }
                }
                ViewParent p = cur.getParent();
                cur = p instanceof View ? (View) p : null;
            }
        } catch (Throwable ignored) {}
    }

    private static void restoreState(State state) {
        if (state == null) return;
        if (!state.dimmedSiblings.isEmpty()) {
            for (Map.Entry<View, Float> e : state.dimmedSiblings.entrySet()) {
                View v = e.getKey();
                if (v != null && Math.abs(v.getAlpha() - DIM_LEVEL) < 0.05f) {
                    v.setAlpha(e.getValue());
                }
            }
            state.dimmedSiblings.clear();
        }
        if (!state.liftedAncestors.isEmpty()) {
            for (Map.Entry<View, Float> e : state.liftedAncestors.entrySet()) {
                View v = e.getKey();
                if (v != null && v.getAlpha() > 0.95f) {
                    v.setAlpha(e.getValue());
                }
            }
            state.liftedAncestors.clear();
        }
    }

    private static View findActiveHeart(View v, int depth) {
        if (v == null || depth > 14 || !v.isShown()) return null;
        if (LIKE_VIEW_CLASS.equals(v.getClass().getName())) {
            if (v.getAlpha() > 0.05f && v.getScaleX() > 0.05f && v.getScaleY() > 0.05f
                    && v.getWidth() > 0 && v.getHeight() > 0) {
                if (!(v instanceof ImageView) || ((ImageView) v).getDrawable() != null) {
                    return v;
                }
            }
            return null;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View found = findActiveHeart(g.getChildAt(i), depth + 1);
                if (found != null) return found;
            }
        }
        return null;
    }
}
