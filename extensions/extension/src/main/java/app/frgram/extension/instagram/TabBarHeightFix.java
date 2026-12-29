package app.frgram.extension.instagram;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.LinearLayout;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.WeakHashMap;

/**
 * Fixes HushGram's "Tab bar height" setting (Slim, Compact, Standard, Tall, Extra tall)
 * so it applies reliably on Instagram 459 even when tab_bar uses WRAP_CONTENT or GlassTabBar
 * skips height updates.
 */
public final class TabBarHeightFix {

    private static final String PREFS_FILE = "frgram_row_fix";
    private static final String KEY_ENABLED = "tab_bar_height_fix";
    private static final String TAB_BAR_ID = "tab_bar";
    private static final String HUSHGRAM_SETTINGS_CLASS =
            "app.hushgram.extension.instagram.settings.Settings";

    private static volatile boolean installed;
    private static volatile boolean patchInstalled;

    private static boolean settingResolved;
    private static Object heightSettingObj;
    private static Method settingGetMethod;

    private static final WeakHashMap<Activity, ViewTreeObserver.OnPreDrawListener> listeners =
            new WeakHashMap<>();
    private static final WeakHashMap<View, Integer> baseHeights = new WeakHashMap<>();

    private TabBarHeightFix() {}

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
                    // Post so our OnPreDrawListener runs after HushGram's GlassTabBar listener.
                    a.getWindow().getDecorView().post(() -> attach(a));
                } catch (Throwable ignored) {}
            }
            @Override public void onActivityPaused(Activity a) { detach(a); }
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            @Override public void onActivityDestroyed(Activity a) { detach(a); }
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

    private static String readHushGramHeightMode() {
        if (!settingResolved) {
            settingResolved = true;
            try {
                Class<?> settingsCls = Class.forName(HUSHGRAM_SETTINGS_CLASS);
                Field f = settingsCls.getDeclaredField("GLASS_TAB_BAR_HEIGHT");
                f.setAccessible(true);
                heightSettingObj = f.get(null);
                if (heightSettingObj != null) {
                    settingGetMethod = heightSettingObj.getClass().getMethod("get");
                }
            } catch (Throwable ignored) {}
        }
        if (heightSettingObj != null && settingGetMethod != null) {
            try {
                Object val = settingGetMethod.invoke(heightSettingObj);
                if (val instanceof Enum<?>) {
                    return ((Enum<?>) val).name();
                }
            } catch (Throwable ignored) {}
        }
        return "STANDARD";
    }

    private static void tick(Activity activity) {
        try {
            if (!isEnabled(activity)) return;
            int tabId = activity.getResources().getIdentifier(
                    TAB_BAR_ID, "id", activity.getPackageName());
            View tabBar = tabId != 0 ? activity.findViewById(tabId) : null;
            if (tabBar == null || !tabBar.isShown() || tabBar.getHeight() <= 0) return;

            Integer basePx = baseHeights.get(tabBar);
            if (basePx == null) {
                basePx = tabBar.getHeight();
                baseHeights.put(tabBar, basePx);
            }

            float density = activity.getResources().getDisplayMetrics().density;
            String mode = readHushGramHeightMode();
            int deltaPx;
            int minPx;
            if ("SLIM".equals(mode)) {
                deltaPx = -Math.round(12f * density);
                minPx = Math.round(34f * density);
            } else if ("COMPACT".equals(mode)) {
                deltaPx = -Math.round(6f * density);
                minPx = Math.round(40f * density);
            } else if ("TALL".equals(mode)) {
                deltaPx = Math.round(10f * density);
                minPx = basePx;
            } else if ("EXTRA_TALL".equals(mode)) {
                deltaPx = Math.round(20f * density);
                minPx = basePx;
            } else {
                // STANDARD
                deltaPx = 0;
                minPx = Math.round(34f * density);
            }

            int targetPx = Math.max(minPx, basePx + deltaPx);
            ViewGroup.LayoutParams lp = tabBar.getLayoutParams();
            boolean changed = false;
            if (lp != null && lp.height != targetPx && (deltaPx != 0 || lp.height > 0)) {
                lp.height = targetPx;
                tabBar.setLayoutParams(lp);
                changed = true;
            }
            if (deltaPx != 0 && tabBar.getMinimumHeight() != targetPx) {
                tabBar.setMinimumHeight(targetPx);
                changed = true;
            }
            if (tabBar instanceof LinearLayout) {
                LinearLayout row = (LinearLayout) tabBar;
                int g = row.getGravity();
                if ((g & Gravity.VERTICAL_GRAVITY_MASK) != Gravity.CENTER_VERTICAL) {
                    row.setGravity((g & Gravity.RELATIVE_HORIZONTAL_GRAVITY_MASK) | Gravity.CENTER_VERTICAL);
                }
            }
            if (changed) {
                tabBar.requestLayout();
            }
        } catch (Throwable ignored) {}
    }
}
