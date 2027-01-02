package app.frgram.extension.instagram;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowInsets;
import android.widget.LinearLayout;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.WeakHashMap;

/**
 * Ported & fixed Tab Bar Height override for HushGram's GlassTabBar on Instagram 460.
 *
 * Why HushGram's stock picker fails on Instagram 460:
 *  1) HushGram skips height changes when tab_bar LayoutParams.height <= 0 (WRAP_CONTENT).
 *  2) HushGram caps Tall at 72dp and Extra tall at 80dp, which Instagram 460's taller bar
 *     (including nav-bar & top padding) already exceeds.
 *  3) HushGram caches the picked GlassHeight in its Glass instance constructor.
 *
 * Fix:
 *  - Provides FRgram's own 5-preset height picker (Slim, Compact, Standard, Tall, Extra tall)
 *    that overrides HushGram's GLASS_TAB_BAR_HEIGHT setting.
 *  - At patch time (when GlassTabBar is already present), hooks GlassTabBar.barHeightPx and
 *    GlassTabBar.pillInsetPx directly to remove the broken caps.
 *  - At runtime (regardless of patch order), enforces the exact target height & vertical
 *    centering on tab_bar in a post-resume OnPreDrawListener and mirrors the choice into
 *    HushGram's Settings.GLASS_TAB_BAR_HEIGHT so both stay in sync.
 */
public final class TabBarHeightFix {

    private static final String PREFS_FILE = "frgram_settings";
    private static final String KEY_MODE = "tab_bar_height_mode";
    private static final String TAB_BAR_ID = "tab_bar";
    private static final String HUSHGRAM_SETTINGS_CLASS =
            "app.hushgram.extension.instagram.settings.Settings";

    public static final int MODE_SLIM = 0;
    public static final int MODE_COMPACT = 1;
    public static final int MODE_STANDARD = 2;
    public static final int MODE_TALL = 3;
    public static final int MODE_EXTRA_TALL = 4;

    public static final String[] MODE_LABELS = {
            "Slim",
            "Compact",
            "Standard",
            "Tall",
            "Extra tall"
    };

    private static final String[] HUSH_ENUM_NAMES = {
            "SLIM",
            "COMPACT",
            "STANDARD",
            "TALL",
            "EXTRA_TALL"
    };

    // Match HushGram's inset constants for Slim / Compact, and remove the broken 72/80dp caps for Tall / Extra tall.
    private static final int MIN_SLIM_PILL_DP = 34;
    private static final int SLIM_INSET_DP = 8;
    private static final int MIN_COMPACT_PILL_DP = 40;
    private static final int COMPACT_INSET_DP = 4;
    private static final int TALL_EXTRA_DP = 10;
    private static final int EXTRA_TALL_DP = 20;

    private static volatile boolean installed;
    private static volatile boolean patchInstalled;
    private static volatile boolean hushGlassHooked;
    private static volatile Integer cachedMode;
    private static volatile Context appContext;

    private static boolean hushResolved;
    private static Object hushSettingObj;
    private static Method hushGetMethod;
    private static Method hushSaveMethod;
    private static Class<?> hushEnumClass;

    private static final WeakHashMap<Activity, ViewTreeObserver.OnPreDrawListener> listeners =
            new WeakHashMap<>();
    private static final WeakHashMap<View, BarState> barStates = new WeakHashMap<>();
    private static WeakReference<Activity> currentActivity = new WeakReference<>(null);

    private static final class BarState {
        int baseHeightPx;
        int lastAppliedHeightPx = -1;
        int lastAppliedMode = -1;
    }

    private TabBarHeightFix() {}

    public static boolean isPatchInstalled() {
        return patchInstalled;
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE);
    }

    public static int getMode(Context context) {
        Integer cached = cachedMode;
        if (cached != null) return cached;
        Context ctx = context != null ? context : appContext;
        if (ctx != null) {
            SharedPreferences sp = prefs(ctx);
            if (sp.contains(KEY_MODE)) {
                int m = clamp(sp.getInt(KEY_MODE, MODE_STANDARD));
                cachedMode = m;
                return m;
            }
        }
        // Seed initial value from HushGram if user hasn't picked one in FRgram yet.
        int hushMode = readHushGramHeightMode();
        cachedMode = hushMode;
        return hushMode;
    }

    public static void setMode(Context context, int mode) {
        int clamped = clamp(mode);
        cachedMode = clamped;
        if (context != null) {
            appContext = context.getApplicationContext();
            prefs(context).edit().putInt(KEY_MODE, clamped).apply();
        }
        writeHushGramHeightMode(clamped);
        Activity a = currentActivity.get();
        if (a != null && !a.isFinishing() && !a.isDestroyed()) {
            try {
                a.runOnUiThread(() -> {
                    if (hushGlassHooked) {
                        requestTabBarRefresh(a);
                    } else {
                        applyNow(a);
                    }
                });
            } catch (Throwable ignored) {}
        }
    }

    public static String getModeLabel(Context context) {
        return MODE_LABELS[getMode(context)];
    }

    private static int clamp(int mode) {
        if (mode < 0) return 0;
        if (mode >= MODE_LABELS.length) return MODE_LABELS.length - 1;
        return mode;
    }

    /**
     * Direct hook target for HushGram's GlassTabBar.barHeightPx(GlassHeight, int, float)int.
     * Removes HushGram's broken 72dp / 80dp caps so Tall and Extra tall visibly increase height.
     */
    public static int overrideBarHeightPx(int originalPx, float density) {
        hushGlassHooked = true;
        if (!patchInstalled || originalPx <= 0) return originalPx;
        int mode = getMode(appContext);
        if (mode == MODE_TALL) {
            return originalPx + Math.round(TALL_EXTRA_DP * density);
        }
        if (mode == MODE_EXTRA_TALL) {
            return originalPx + Math.round(EXTRA_TALL_DP * density);
        }
        return originalPx;
    }

    /**
     * Direct hook target for HushGram's GlassTabBar.pillInsetPx(GlassHeight, int, int, float)int.
     */
    public static int overridePillInsetPx(int barHeightPx, int gapPx, float density) {
        hushGlassHooked = true;
        if (!patchInstalled) return 0;
        int mode = getMode(appContext);
        if (mode != MODE_SLIM && mode != MODE_COMPACT) return 0;
        boolean slim = mode == MODE_SLIM;
        int minDp = slim ? MIN_SLIM_PILL_DP : MIN_COMPACT_PILL_DP;
        int insetDp = slim ? SLIM_INSET_DP : COMPACT_INSET_DP;
        int room = (barHeightPx - 2 * gapPx - Math.round(minDp * density)) / 2;
        return Math.max(0, Math.min(Math.round(insetDp * density), room));
    }

    /**
     * Direct hook target for HushGram's TabBarGeometry.roomAboveTabs(int tallest, int space)int.
     * When Tall or Extra tall is selected, returns 0 so TabBarGeometry does not dump the extra
     * height into emptyAbove (which would keep the drawn glass pill unchanged or thinner).
     */
    public static int overrideRoomAboveTabs(int tallest, int space) {
        hushGlassHooked = true;
        if (patchInstalled) {
            int mode = getMode(appContext);
            if (mode == MODE_TALL || mode == MODE_EXTRA_TALL) {
                return 0;
            }
        }
        return tallest > 0 && tallest < space ? space - tallest : 0;
    }

    public static void install(Context context) {
        patchInstalled = true;
        if (context == null) return;
        appContext = context.getApplicationContext();
        // Sync FRgram's saved override into HushGram's setting on startup if present.
        if (prefs(context).contains(KEY_MODE)) {
            writeHushGramHeightMode(getMode(context));
        }
        if (installed || !(appContext instanceof Application)) return;
        installed = true;
        ((Application) appContext).registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity a, Bundle b) {}
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityResumed(Activity a) {
                currentActivity = new WeakReference<>(a);
                try {
                    // Post so our OnPreDrawListener runs after HushGram's GlassTabBar listener.
                    a.getWindow().getDecorView().post(() -> attach(a));
                } catch (Throwable ignored) {}
            }
            @Override public void onActivityPaused(Activity a) { detach(a); }
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            @Override public void onActivityDestroyed(Activity a) {
                detach(a);
                if (currentActivity.get() == a) {
                    currentActivity.clear();
                }
            }
        });
    }

    private static void attach(final Activity activity) {
        try {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            detach(activity);
            final View decor = activity.getWindow().getDecorView();
            ViewTreeObserver.OnPreDrawListener listener = () -> {
                applyNow(activity);
                return true;
            };
            decor.getViewTreeObserver().addOnPreDrawListener(listener);
            listeners.put(activity, listener);
            applyNow(activity);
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

    private static void ensureHushSetting() {
        if (hushResolved) return;
        hushResolved = true;
        try {
            Class<?> settingsCls = Class.forName(HUSHGRAM_SETTINGS_CLASS);
            Field f = settingsCls.getDeclaredField("GLASS_TAB_BAR_HEIGHT");
            f.setAccessible(true);
            hushSettingObj = f.get(null);
            if (hushSettingObj != null) {
                hushGetMethod = hushSettingObj.getClass().getMethod("get");
                Object cur = hushGetMethod.invoke(hushSettingObj);
                if (cur instanceof Enum<?>) {
                    hushEnumClass = cur.getClass();
                    for (String name : new String[]{"save", "setValue", "set"}) {
                        try {
                            hushSaveMethod = hushSettingObj.getClass().getMethod(name, hushEnumClass);
                            break;
                        } catch (NoSuchMethodException ignored) {}
                    }
                    if (hushSaveMethod == null) {
                        for (Method m : hushSettingObj.getClass().getMethods()) {
                            if (m.getParameterTypes().length == 1
                                    && m.getParameterTypes()[0].isAssignableFrom(hushEnumClass)
                                    && ("save".equals(m.getName()) || "set".equals(m.getName()))) {
                                hushSaveMethod = m;
                                break;
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private static int readHushGramHeightMode() {
        ensureHushSetting();
        if (hushSettingObj != null && hushGetMethod != null) {
            try {
                Object val = hushGetMethod.invoke(hushSettingObj);
                if (val instanceof Enum<?>) {
                    String name = ((Enum<?>) val).name();
                    for (int i = 0; i < HUSH_ENUM_NAMES.length; i++) {
                        if (HUSH_ENUM_NAMES[i].equals(name)) return i;
                    }
                }
            } catch (Throwable ignored) {}
        }
        return MODE_STANDARD;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void writeHushGramHeightMode(int mode) {
        ensureHushSetting();
        if (hushSettingObj == null || hushSaveMethod == null || hushEnumClass == null) return;
        try {
            Object enumVal = Enum.valueOf((Class<Enum>) hushEnumClass, HUSH_ENUM_NAMES[clamp(mode)]);
            hushSaveMethod.invoke(hushSettingObj, enumVal);
        } catch (Throwable ignored) {}
    }

    @SuppressWarnings("deprecation")
    private static int navInsetBottom(View v) {
        try {
            WindowInsets wi = v.getRootWindowInsets();
            if (wi == null) return 0;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                return wi.getInsets(WindowInsets.Type.navigationBars()).bottom;
            }
            return wi.getSystemWindowInsetBottom();
        } catch (Throwable ignored) {
            return 0;
        }
    }

    private static void requestTabBarRefresh(Activity activity) {
        try {
            if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
            int tabId = activity.getResources().getIdentifier(
                    TAB_BAR_ID, "id", activity.getPackageName());
            View tabBar = tabId != 0 ? activity.findViewById(tabId) : null;
            if (tabBar != null) {
                tabBar.requestLayout();
                tabBar.invalidate();
            }
        } catch (Throwable ignored) {}
    }

    private static void applyNow(Activity activity) {
        try {
            if (hushGlassHooked || !patchInstalled || activity == null || activity.isFinishing() || activity.isDestroyed()) return;
            int tabId = activity.getResources().getIdentifier(
                    TAB_BAR_ID, "id", activity.getPackageName());
            View tabBar = tabId != 0 ? activity.findViewById(tabId) : null;
            if (tabBar == null || !tabBar.isShown()) return;
            int curHeight = tabBar.getHeight();
            if (curHeight <= 0) return;

            int mode = getMode(activity);
            float density = activity.getResources().getDisplayMetrics().density;

            BarState st = barStates.get(tabBar);
            if (st == null) {
                st = new BarState();
                st.baseHeightPx = curHeight;
                barStates.put(tabBar, st);
            } else if (curHeight != st.lastAppliedHeightPx && st.lastAppliedMode == MODE_STANDARD) {
                st.baseHeightPx = curHeight;
            }

            int navBottom = navInsetBottom(tabBar);
            int padBottom = tabBar.getPaddingBottom();
            int navRoom = (navBottom > 0 && padBottom >= navBottom) ? navBottom : 0;

            int targetPx;
            switch (mode) {
                case MODE_SLIM:
                    targetPx = Math.max(Math.round(MIN_SLIM_PILL_DP * density) + navRoom,
                            st.baseHeightPx - Math.round(12f * density));
                    break;
                case MODE_COMPACT:
                    targetPx = Math.max(Math.round(MIN_COMPACT_PILL_DP * density) + navRoom,
                            st.baseHeightPx - Math.round(6f * density));
                    break;
                case MODE_TALL:
                    targetPx = st.baseHeightPx + Math.round(TALL_EXTRA_DP * density);
                    break;
                case MODE_EXTRA_TALL:
                    targetPx = st.baseHeightPx + Math.round(EXTRA_TALL_DP * density);
                    break;
                case MODE_STANDARD:
                default:
                    targetPx = st.baseHeightPx;
                    break;
            }

            boolean changed = false;
            ViewGroup.LayoutParams lp = tabBar.getLayoutParams();
            if (lp != null && lp.height != targetPx) {
                lp.height = targetPx;
                tabBar.setLayoutParams(lp);
                changed = true;
            }
            if (tabBar.getMinimumHeight() != targetPx) {
                tabBar.setMinimumHeight(targetPx);
                changed = true;
            }
            if (tabBar instanceof LinearLayout) {
                LinearLayout row = (LinearLayout) tabBar;
                int g = row.getGravity();
                if ((g & Gravity.VERTICAL_GRAVITY_MASK) != Gravity.CENTER_VERTICAL) {
                    row.setGravity((g & Gravity.RELATIVE_HORIZONTAL_GRAVITY_MASK) | Gravity.CENTER_VERTICAL);
                    changed = true;
                }
            }

            st.lastAppliedHeightPx = targetPx;
            st.lastAppliedMode = mode;

            if (changed) {
                tabBar.requestLayout();
                tabBar.invalidate();
            }
        } catch (Throwable ignored) {}
    }
}
