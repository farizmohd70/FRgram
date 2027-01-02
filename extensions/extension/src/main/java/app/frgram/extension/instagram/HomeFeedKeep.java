package app.frgram.extension.instagram;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.ListView;

import java.lang.reflect.Method;
import java.util.WeakHashMap;

/**
 * Keeps the Home feed's scroll position and prevents the Story row from snapping
 * under the blurred top bar when returning to Home from another tab or section.
 */
public final class HomeFeedKeep {

    private static final String PREFS_FILE = "frgram_row_fix";
    private static final String KEY_ENABLED = "home_keep_position";
    private static final long RETURN_GUARD_MS = 950L;

    private static volatile boolean installed;
    private static volatile boolean patchInstalled;

    private static final WeakHashMap<Activity, ViewTreeObserver.OnPreDrawListener> listeners =
            new WeakHashMap<>();
    private static final WeakHashMap<Activity, HomeState> states = new WeakHashMap<>();

    private static final class HomeState {
        boolean wasShowing;
        int savedOffset = -1;
        long restoreUntilMs;
    }

    private HomeFeedKeep() {}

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
                    a.getWindow().getDecorView().post(() -> attach(a));
                } catch (Throwable ignored) {}
            }
            @Override public void onActivityPaused(Activity a) { detach(a); }
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            @Override public void onActivityDestroyed(Activity a) {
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

    private static void tick(Activity activity) {
        try {
            if (!isEnabled(activity)) return;
            HomeState state = states.get(activity);
            if (state == null) {
                state = new HomeState();
                states.put(activity, state);
            }
            // It reads the place once the scroll has stopped.
            if (FeedScroll.busy(activity) && state.wasShowing
                    && SystemClock.uptimeMillis() > state.restoreUntilMs) return;

            boolean homeShowing = isHomeTabShowing(activity);
            ViewGroup list = homeShowing ? findHomeList(activity) : null;
            if (!homeShowing || list == null) {
                state.wasShowing = false;
                return;
            }

            long now = SystemClock.uptimeMillis();
            if (!state.wasShowing) {
                state.wasShowing = true;
                if (state.savedOffset >= 0) {
                    state.restoreUntilMs = now + RETURN_GUARD_MS;
                }
            }

            int scrollState = getScrollState(list);
            if (scrollState != 0) {
                // User is actively dragging or flinging: yield immediately and update saved offset.
                state.restoreUntilMs = 0L;
                int cur = getVerticalOffset(list);
                if (cur >= 0) state.savedOffset = cur;
                return;
            }

            int curOffset = getVerticalOffset(list);
            if (curOffset < 0) return;

            if (now <= state.restoreUntilMs && state.savedOffset >= 0) {
                if (Math.abs(curOffset - state.savedOffset) > 2) {
                    scrollBy(list, state.savedOffset - curOffset);
                    curOffset = getVerticalOffset(list);
                }
            } else {
                state.savedOffset = curOffset;
            }

            if (curOffset <= 2) {
                ensureStoriesBelowTopBar(activity, list, curOffset);
            }
        } catch (Throwable ignored) {}
    }

    private static void ensureStoriesBelowTopBar(Activity activity, ViewGroup list, int curOffset) {
        View topBar = findTopBar(activity);
        if (topBar == null || !topBar.isShown() || topBar.getHeight() <= 0) return;

        int[] barLoc = new int[2];
        topBar.getLocationInWindow(barLoc);
        int barBottom = barLoc[1] + topBar.getHeight();

        int[] listLoc = new int[2];
        list.getLocationInWindow(listLoc);
        int neededTopPad = barBottom - listLoc[1];
        if (neededTopPad > 0 && list.getPaddingTop() < neededTopPad - 2) {
            list.setClipToPadding(false);
            list.setPadding(list.getPaddingLeft(), neededTopPad,
                    list.getPaddingRight(), list.getPaddingBottom());
        }

        if (list.getChildCount() > 0 && curOffset > 0) {
            View first = list.getChildAt(0);
            int[] firstLoc = new int[2];
            first.getLocationInWindow(firstLoc);
            if (firstLoc[1] < barBottom - 2) {
                scrollBy(list, -curOffset);
            }
        }
    }

    private static boolean isHomeTabShowing(Activity activity) {
        int tabBarId = resId(activity, "tab_bar");
        View tabBar = tabBarId != 0 ? activity.findViewById(tabBarId) : null;
        if (tabBar == null || !tabBar.isShown()) return false;
        int feedTabId = resId(activity, "feed_tab");
        View feedTab = feedTabId != 0 ? tabBar.findViewById(feedTabId) : null;
        return feedTab == null || feedTab.isSelected();
    }

    private static View findTopBar(Activity activity) {
        int id = resId(activity, "action_bar_container");
        View bar = id != 0 ? activity.findViewById(id) : null;
        if (bar != null && bar.isShown()) return bar;
        id = resId(activity, "action_bar");
        bar = id != 0 ? activity.findViewById(id) : null;
        return bar != null && bar.isShown() ? bar : null;
    }

    private static ViewGroup findHomeList(Activity activity) {
        View decor = activity.getWindow().getDecorView();
        int minW = Math.round(decor.getWidth() * 0.85f);
        int minH = Math.round(decor.getHeight() * 0.45f);
        if (minW <= 0 || minH <= 0) return null;

        String[] known = {"recycler_view", "feed_recycler_view"};
        for (String name : known) {
            int id = resId(activity, name);
            if (id == 0) continue;
            View v = activity.findViewById(id);
            if (v instanceof ViewGroup && v.isShown() && isVerticalList((ViewGroup) v)
                    && v.getWidth() >= minW && v.getHeight() >= minH) {
                return (ViewGroup) v;
            }
        }
        return findFirstVerticalList(decor, minW, minH, 0);
    }

    private static ViewGroup findFirstVerticalList(View v, int minW, int minH, int depth) {
        if (depth > 14 || !v.isShown() || v.getWidth() < minW || v.getHeight() < minH) return null;
        if (v instanceof ViewGroup && isVerticalList((ViewGroup) v)) {
            return (ViewGroup) v;
        }
        if (!(v instanceof ViewGroup)) return null;
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) {
            ViewGroup found = findFirstVerticalList(g.getChildAt(i), minW, minH, depth + 1);
            if (found != null) return found;
        }
        return null;
    }

    private static boolean isVerticalList(ViewGroup g) {
        if (g instanceof ListView) return true;
        String name = g.getClass().getName();
        if (!name.contains("RecyclerView")) return false;
        try {
            g.getClass().getMethod("computeVerticalScrollOffset");
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static int getScrollState(ViewGroup list) {
        if (list instanceof ListView) return 0;
        try {
            Method m = list.getClass().getMethod("getScrollState");
            Object res = m.invoke(list);
            if (res instanceof Integer) return (Integer) res;
        } catch (Throwable ignored) {}
        return 0;
    }

    private static int getVerticalOffset(ViewGroup list) {
        if (list instanceof ListView) {
            ListView lv = (ListView) list;
            if (lv.getChildCount() == 0) return 0;
            return lv.getFirstVisiblePosition() == 0
                    ? Math.max(0, lv.getPaddingTop() - lv.getChildAt(0).getTop())
                    : 10000 + lv.getFirstVisiblePosition();
        }
        try {
            Method m = list.getClass().getMethod("computeVerticalScrollOffset");
            Object res = m.invoke(list);
            if (res instanceof Integer) return (Integer) res;
        } catch (Throwable ignored) {}
        return -1;
    }

    private static void scrollBy(ViewGroup list, int dy) {
        if (dy == 0) return;
        if (list instanceof ListView) {
            ((ListView) list).scrollListBy(dy);
            return;
        }
        list.scrollBy(0, dy);
    }

    private static int resId(Context ctx, String name) {
        return ctx.getResources().getIdentifier(name, "id", ctx.getPackageName());
    }
}
