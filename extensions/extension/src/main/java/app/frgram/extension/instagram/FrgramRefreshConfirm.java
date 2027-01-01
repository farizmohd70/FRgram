package app.frgram.extension.instagram;

import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.animation.Animation;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Standalone FRgram port of HushGram's Ask before a refresh hook.
 * Shows FRgram's floating frosted pill directly — never creates or flashes a default AlertDialog.
 */
public final class FrgramRefreshConfirm {

    private static final String PREFS_FILE = "frgram_row_fix";
    private static final String KEY_ASK_BEFORE_REFRESH = "ask_before_refresh";

    private static volatile boolean patchInstalled;
    private static volatile Context appContext;
    private static volatile Boolean cachedEnabled;
    private static boolean replaying;
    private static boolean tappingAgain;

    private static final Map<View, WeakReference<Dialog>> OPEN = new WeakHashMap<>();
    private static WeakReference<Dialog> retapQuestion;
    private static WeakReference<Activity> currentActivityRef;
    private static volatile boolean lifecycleRegistered;

    private FrgramRefreshConfirm() {}

    public static void markInstalled(Context context) {
        patchInstalled = true;
        if (context != null) {
            Context app = context.getApplicationContext();
            appContext = app != null ? app : context;
            if (!lifecycleRegistered && appContext instanceof Application) {
                lifecycleRegistered = true;
                ((Application) appContext).registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
                    @Override public void onActivityCreated(Activity a, android.os.Bundle b) {}
                    @Override public void onActivityStarted(Activity a) { currentActivityRef = new WeakReference<>(a); }
                    @Override public void onActivityResumed(Activity a) { currentActivityRef = new WeakReference<>(a); }
                    @Override public void onActivityPaused(Activity a) {}
                    @Override public void onActivityStopped(Activity a) {}
                    @Override public void onActivitySaveInstanceState(Activity a, android.os.Bundle b) {}
                    @Override public void onActivityDestroyed(Activity a) {
                        Activity cur = currentActivityRef == null ? null : currentActivityRef.get();
                        if (cur == a) currentActivityRef = null;
                    }
                });
            }
        }
    }

    public static boolean isPatchInstalled() {
        return patchInstalled;
    }

    public static boolean isEnabled(Context context) {
        Boolean c = cachedEnabled;
        if (c != null) return c;
        Context ctx = context != null ? context : appContext;
        if (ctx == null) ctx = currentApp();
        if (ctx == null) return true;
        try {
            boolean val = ctx.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .getBoolean(KEY_ASK_BEFORE_REFRESH, true);
            cachedEnabled = val;
            return val;
        } catch (Throwable t) {
            return true;
        }
    }

    public static void setEnabled(Context context, boolean enabled) {
        cachedEnabled = enabled;
        Context ctx = context != null ? context : appContext;
        if (ctx == null) ctx = currentApp();
        if (ctx == null) return;
        try {
            SharedPreferences prefs = ctx.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE);
            prefs.edit().putBoolean(KEY_ASK_BEFORE_REFRESH, enabled).apply();
        } catch (Throwable ignored) {}
    }

    /** Hook for RefreshableNestedScrollingParent. */
    public static Object pull(View layout, Object listener) {
        return ask(layout, listener, () -> refreshNow(listener));
    }

    /** Hook for SwipeRefreshLayout end-of-pull AnimationListener. */
    public static Object listener(View layout, Object listener, Animation.AnimationListener end) {
        return ask(layout, listener, () -> endAgain(end));
    }

    private static Object ask(View layout, Object listener, Runnable onConfirm) {
        try {
            if (listener == null || replaying || layout == null || !isEnabled(layout.getContext())) {
                return listener;
            }
            if (isShowing(open(layout))) return null;
            Activity activity = resolveActivity(layout.getContext());
            if (activity == null || activity.isFinishing() || activity.isDestroyed()) {
                return listener;
            }
            Dialog pill = HushGramRowFix.showRefreshPillDialog(
                    activity,
                    "Refresh this list?",
                    onConfirm,
                    () -> stopSpinner(layout),
                    gone -> forget(layout, gone)
            );
            if (pill == null) return listener;
            OPEN.put(layout, new WeakReference<>(pill));
            return null;
        } catch (Throwable ignored) {
            return listener;
        }
    }

    /** Hook for bottom tab button re-tap on Home, Reels, or Explore. */
    public static int retap(Object button, Object fragment) {
        return tappingAgain || !askedFirst(button, fragment) ? 1 : 0;
    }

    private static boolean askedFirst(Object button, Object fragment) {
        try {
            if (!isEnabled(appContext) || !reloads(tab(button))) return false;
            if (isShowing(retapOpen())) return true;
            Activity activity = resolveActivityFromFragment(fragment);
            if (activity == null) activity = currentActivity();
            if (activity == null || activity.isFinishing() || activity.isDestroyed()) return false;
            Dialog pill = HushGramRowFix.showRefreshPillDialog(
                    activity,
                    "Refresh this list?",
                    () -> tapAgain(button, fragment),
                    null,
                    FrgramRefreshConfirm::forgetRetap
            );
            if (pill == null) return false;
            retapQuestion = new WeakReference<>(pill);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isShowing(Dialog d) {
        return d != null && d.isShowing();
    }

    private static boolean reloads(Object tab) {
        if (!(tab instanceof Enum)) return false;
        switch (((Enum<?>) tab).name()) {
            case "FEED":
            case "FEED_SWITCHER":
            case "CLIPS":
            case "SEARCH":
                return true;
            default:
                return false;
        }
    }

    private static void tapAgain(Object button, Object fragment) {
        tappingAgain = true;
        try {
            again(button, fragment);
        } catch (Throwable ignored) {
        } finally {
            tappingAgain = false;
        }
    }

    private static Dialog retapOpen() {
        return retapQuestion == null ? null : retapQuestion.get();
    }

    private static void forgetRetap(Dialog gone) {
        Dialog open = retapOpen();
        if (open == null || open == gone) retapQuestion = null;
    }

    private static void refreshNow(Object listener) {
        try {
            refresh(listener);
        } catch (Throwable ignored) {}
    }

    private static void endAgain(Animation.AnimationListener end) {
        if (end == null) return;
        replaying = true;
        try {
            end.onAnimationEnd(null);
        } catch (Throwable ignored) {
        } finally {
            replaying = false;
        }
    }

    private static Dialog open(View layout) {
        WeakReference<Dialog> held = OPEN.get(layout);
        return held == null ? null : held.get();
    }

    private static void forget(View layout, Dialog gone) {
        Dialog open = open(layout);
        if (open == null || open == gone) OPEN.remove(layout);
    }

    private static void stopSpinner(View layout) {
        try {
            spinnerOff(layout);
        } catch (Throwable ignored) {}
    }

    private static Activity resolveActivity(Context ctx) {
        int depth = 0;
        while (ctx instanceof ContextWrapper && depth < 12) {
            if (ctx instanceof Activity) return (Activity) ctx;
            ctx = ((ContextWrapper) ctx).getBaseContext();
            depth++;
        }
        return currentActivity();
    }

    private static Activity currentActivity() {
        return currentActivityRef == null ? null : currentActivityRef.get();
    }

    private static Activity resolveActivityFromFragment(Object fragment) {
        if (fragment == null) return null;
        try {
            Method m = fragment.getClass().getMethod("getActivity");
            Object res = m.invoke(fragment);
            if (res instanceof Activity) return (Activity) res;
        } catch (Throwable ignored) {}
        return null;
    }

    private static Context currentApp() {
        try {
            Method m = Class.forName("android.app.ActivityThread").getMethod("currentApplication");
            return (Application) m.invoke(null);
        } catch (Throwable ignored) {
            return null;
        }
    }

    // --- Stubs replaced with direct calls by AskBeforeRefreshPatch ---

    static void spinnerOff(View layout) throws ReflectiveOperationException {
        layout.getClass().getMethod("setRefreshing", boolean.class).invoke(layout, false);
    }

    static void refresh(Object listener) throws ReflectiveOperationException {
        for (Class<?> type : listener.getClass().getInterfaces()) {
            Method[] methods = type.getMethods();
            if (methods.length == 1 && methods[0].getParameterCount() == 0) {
                methods[0].invoke(listener);
                return;
            }
        }
        throw new NoSuchMethodException(listener.getClass().getName() + " has no refresh method");
    }

    static Object tab(Object button) throws ReflectiveOperationException {
        for (Field field : button.getClass().getDeclaredFields()) {
            if (field.getType().isEnum()) {
                field.setAccessible(true);
                return field.get(button);
            }
        }
        throw new NoSuchFieldException(button.getClass().getName() + " has no tab");
    }

    static void again(Object button, Object fragment) throws ReflectiveOperationException {
        for (Method method : button.getClass().getDeclaredMethods()) {
            Class<?>[] takes = method.getParameterTypes();
            if (!Modifier.isStatic(method.getModifiers()) && method.getReturnType() == void.class && takes.length == 1 &&
                    takes[0].isInstance(fragment)) {
                method.setAccessible(true);
                method.invoke(button, fragment);
                return;
            }
        }
        throw new NoSuchMethodException(button.getClass().getName() + " has no handler to run again");
    }
}
