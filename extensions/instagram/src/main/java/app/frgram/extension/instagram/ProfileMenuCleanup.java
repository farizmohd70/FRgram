package app.frgram.extension.instagram;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * When HushGram's "Profile extras button" is turned on, hides the duplicate
 * HushGram profile extra rows from Instagram's default 3-dots profile menu.
 */
public final class ProfileMenuCleanup {

    private static final String PREFS_FILE = "frgram_row_fix";
    private static final String KEY_ENABLED = "profile_menu_cleanup";
    private static final String HUSHGRAM_SETTINGS =
            "app.hushgram.extension.instagram.settings.Settings";

    private static final Set<String> EXTRA_LABELS = new HashSet<>(Arrays.asList(
            "save profile picture",
            "view profile picture",
            "save profile",
            "copy username",
            "copy full name",
            "copy bio",
            "select text"
    ));

    private static volatile boolean patchInstalled;
    private static volatile boolean callbacksInstalled;
    private static volatile Context appContext;

    private static boolean hushSettingsResolved;
    private static Object profileExtrasSettingObj;
    private static Method settingGetMethod;
    private static Method wmgGetInstanceMethod;
    private static Field wmgViewsField;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final WeakHashMap<Activity, ViewTreeObserver.OnGlobalLayoutListener> watchers =
            new WeakHashMap<>();
    private static final WeakHashMap<Activity, ViewTreeObserver.OnWindowFocusChangeListener> focusWatchers =
            new WeakHashMap<>();
    private static final WeakHashMap<Activity, Boolean> wrappedWindows =
            new WeakHashMap<>();
    private static final WeakHashMap<View, Boolean> attachedPopups =
            new WeakHashMap<>();
    private static final WeakHashMap<View, Boolean> confirmedProfileMenus =
            new WeakHashMap<>();

    private ProfileMenuCleanup() {}

    public static void install(Context context) {
        patchInstalled = true;
        if (context == null) return;
        Context app = context.getApplicationContext();
        if (app != null) appContext = app;
        if (context instanceof Activity) {
            attachWatcher((Activity) context);
        }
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
            }

            @Override public void onActivityCreated(Activity a, Bundle b) {}
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle out) {}
            @Override public void onActivityDestroyed(Activity a) { detachWatcher(a); }
        });
    }

    public static boolean isPatchInstalled() {
        return patchInstalled;
    }

    private static volatile Boolean cachedEnabled;
    private static long lastCheckMenuMs;

    public static boolean isEnabled(Context context) {
        Boolean cached = cachedEnabled;
        if (cached != null) return cached;
        try {
            Context ctx = context != null ? context : appContext;
            if (ctx == null) return true;
            boolean val = ctx.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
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
            Context ctx = context != null ? context : appContext;
            if (ctx == null) return;
            ctx.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .edit().putBoolean(KEY_ENABLED, enabled).apply();
        } catch (Throwable ignored) {}
    }

    private static boolean isHushGramProfileExtrasOn() {
        try {
            if (!hushSettingsResolved) {
                Class<?> cls;
                try {
                    cls = Class.forName(HUSHGRAM_SETTINGS);
                } catch (Throwable t) {
                    Context ctx = appContext;
                    if (ctx == null) return false;
                    cls = Class.forName(HUSHGRAM_SETTINGS, true, ctx.getClassLoader());
                }
                Field f = cls.getDeclaredField("PROFILE_EXTRAS_BUTTON");
                f.setAccessible(true);
                profileExtrasSettingObj = f.get(null);
                if (profileExtrasSettingObj != null) {
                    settingGetMethod = profileExtrasSettingObj.getClass().getMethod("get");
                    hushSettingsResolved = true;
                }
            }
            if (profileExtrasSettingObj != null && settingGetMethod != null) {
                Object val = settingGetMethod.invoke(profileExtrasSettingObj);
                return val instanceof Boolean && (Boolean) val;
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static void scheduleChecks(final Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        checkProfileMenu(activity);
        Runnable check = () -> checkProfileMenu(activity);
        MAIN.post(check);
        MAIN.postDelayed(check, 40L);
        MAIN.postDelayed(check, 120L);
        MAIN.postDelayed(check, 250L);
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
                        String name = method.getName();
                        if ("dispatchTouchEvent".equals(name) && args != null && args.length == 1
                                && args[0] instanceof MotionEvent) {
                            MotionEvent ev = (MotionEvent) args[0];
                            if (ev.getActionMasked() == MotionEvent.ACTION_UP) {
                                scheduleChecks(activity);
                            }
                        } else if ("onWindowFocusChanged".equals(name)) {
                            scheduleChecks(activity);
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
        try {
            final View decor = activity.getWindow().getDecorView();
            if (!watchers.containsKey(activity)) {
                ViewTreeObserver.OnGlobalLayoutListener listener = () -> checkProfileMenu(activity);
                decor.getViewTreeObserver().addOnGlobalLayoutListener(listener);
                watchers.put(activity, listener);
            }
            if (!focusWatchers.containsKey(activity)) {
                ViewTreeObserver.OnWindowFocusChangeListener focusListener =
                        hasFocus -> scheduleChecks(activity);
                decor.getViewTreeObserver().addOnWindowFocusChangeListener(focusListener);
                focusWatchers.put(activity, focusListener);
            }
        } catch (Throwable ignored) {}
    }

    private static void detachWatcher(Activity activity) {
        if (activity == null) return;
        ViewTreeObserver.OnGlobalLayoutListener listener = watchers.remove(activity);
        ViewTreeObserver.OnWindowFocusChangeListener focusListener = focusWatchers.remove(activity);
        try {
            ViewTreeObserver vto = activity.getWindow().getDecorView().getViewTreeObserver();
            if (listener != null) vto.removeOnGlobalLayoutListener(listener);
            if (focusListener != null) vto.removeOnWindowFocusChangeListener(focusListener);
        } catch (Throwable ignored) {}
    }

    private static void attachPopupObservers(final View root) {
        if (root == null || attachedPopups.containsKey(root)) return;
        attachedPopups.put(root, Boolean.TRUE);
        try {
            final ViewTreeObserver vto = root.getViewTreeObserver();
            vto.addOnGlobalLayoutListener(() -> cleanIfDefaultProfileMenu(root));
            vto.addOnPreDrawListener(() -> {
                cleanIfDefaultProfileMenu(root);
                return true;
            });
            vto.addOnScrollChangedListener(() -> cleanIfDefaultProfileMenu(root));
        } catch (Throwable ignored) {}
    }

    private static void checkProfileMenu(Activity activity) {
        if (!patchInstalled || !isEnabled(activity) || activity == null
                || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        long now = android.os.SystemClock.uptimeMillis();
        if (now - lastCheckMenuMs < 150L) return;
        lastCheckMenuMs = now;
        if (!isHushGramProfileExtrasOn()) return;

        // Check PopupWindow windows (Instagram's default 3-dots profile menu)
        List<View> roots = getGlobalWindowViews();
        for (int i = 0; i < roots.size(); i++) {
            View root = roots.get(i);
            if (root == null || !root.isShown()) continue;
            if (!root.getClass().getName().contains("PopupDecorView")) continue;
            attachPopupObservers(root);
            cleanIfDefaultProfileMenu(root);
        }

        // Also check bottom sheet holder if profile menu opens as a sheet on some variants
        int holderId = activity.getResources().getIdentifier(
                "layout_container_bottom_sheet", "id", activity.getPackageName());
        if (holderId != 0) {
            View holder = activity.findViewById(holderId);
            if (holder instanceof ViewGroup && holder.getVisibility() == View.VISIBLE
                    && ((ViewGroup) holder).getChildCount() > 0) {
                View sheetRoot = ((ViewGroup) holder).getChildAt(0);
                attachPopupObservers(sheetRoot);
                cleanIfDefaultProfileMenu(sheetRoot);
            }
        }
    }

    private static void cleanIfDefaultProfileMenu(View root) {
        if (root == null || !root.isShown()) return;
        List<TextView> tvs = new ArrayList<>();
        collectVisibleTextViews(root, tvs, 0);
        boolean isDefaultProfileMenu = confirmedProfileMenus.containsKey(root);
        List<TextView> extraTvs = new ArrayList<>();

        for (TextView tv : tvs) {
            CharSequence cs = tv.getText();
            if (cs == null) continue;
            String s = cs.toString().trim().toLowerCase(Locale.US);
            if (s.equals("share this profile") || s.equals("qr code")
                    || s.equals("copy profile url") || s.equals("see shared activity")
                    || s.equals("about this account") || s.equals("hide your story")) {
                isDefaultProfileMenu = true;
            } else if (EXTRA_LABELS.contains(s)) {
                extraTvs.add(tv);
            }
        }
        if (!isDefaultProfileMenu) return;
        confirmedProfileMenus.put(root, Boolean.TRUE);
        if (extraTvs.isEmpty()) return;

        for (TextView tv : extraTvs) {
            View row = findRowContainer(tv, root);
            if (row != null && row.getVisibility() != View.GONE) {
                row.setVisibility(View.GONE);
                row.setMinimumHeight(0);
                row.setPadding(0, 0, 0, 0);
                ViewGroup.LayoutParams lp = row.getLayoutParams();
                if (lp != null && lp.height != 0) {
                    lp.height = 0;
                    row.setLayoutParams(lp);
                }
            }
        }
    }

    private static View findRowContainer(TextView tv, View root) {
        View cur = tv;
        View best = tv;
        while (cur != null && cur != root) {
            if (cur.isClickable() && cur.getHeight() > 0
                    && cur.getHeight() < root.getHeight() * 0.25f) {
                best = cur;
            }
            if (!(cur.getParent() instanceof View)) break;
            View p = (View) cur.getParent();
            String pName = p.getClass().getName();
            if (pName.contains("RecyclerView") || p instanceof android.widget.ListView
                    || (p instanceof android.widget.LinearLayout
                    && ((android.widget.LinearLayout) p).getOrientation() == android.widget.LinearLayout.VERTICAL
                    && ((android.widget.LinearLayout) p).getChildCount() >= 4)) {
                return cur;
            }
            cur = p;
        }
        return best;
    }

    private static void collectVisibleTextViews(View v, List<TextView> out, int depth) {
        if (depth > 14 || v == null || v.getVisibility() != View.VISIBLE) return;
        if (v instanceof TextView) {
            out.add((TextView) v);
        } else if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectVisibleTextViews(g.getChildAt(i), out, depth + 1);
            }
        }
    }

    @SuppressWarnings("unchecked")
    private static List<View> getGlobalWindowViews() {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                Class<?> wi = Class.forName("android.view.inspector.WindowInspector");
                Object res = wi.getMethod("getGlobalWindowViews").invoke(null);
                if (res instanceof List<?>) {
                    return (List<View>) res;
                }
            } catch (Throwable ignored) {}
        }
        try {
            if (wmgGetInstanceMethod == null) {
                Class<?> wmg = Class.forName("android.view.WindowManagerGlobal");
                wmgGetInstanceMethod = wmg.getMethod("getInstance");
                wmgViewsField = wmg.getDeclaredField("mViews");
                wmgViewsField.setAccessible(true);
            }
            Object inst = wmgGetInstanceMethod.invoke(null);
            Object views = wmgViewsField.get(inst);
            if (views instanceof List<?>) {
                return (List<View>) views;
            }
        } catch (Throwable ignored) {}
        return Collections.emptyList();
    }
}
