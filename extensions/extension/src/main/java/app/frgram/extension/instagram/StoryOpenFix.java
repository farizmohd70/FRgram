package app.frgram.extension.instagram;

import android.app.Activity;
import android.view.View;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.WeakHashMap;

/**
 * Forces HushGram's FullScreenBars$Session to evaluate immediately on frame 0
 * whenever reel_viewer_root appears or disappears, avoiding a 100ms-delayed
 * inset relayout mid-way through the Story open animation.
 */
public final class StoryOpenFix {

    private static final WeakHashMap<Object, Boolean> lastReelShown = new WeakHashMap<>();
    private static volatile int cachedReelRootId = -1;
    private static volatile boolean fieldsResolved = false;
    private static Field fActivity;
    private static Field fQueued;
    private static Field fLastCheck;

    private StoryOpenFix() {}

    public static void onSessionPreDraw(Object session) {
        if (session == null) return;
        try {
            resolveFields(session.getClass());
            if (fActivity == null || fQueued == null || fLastCheck == null) return;
            Object refObj = fActivity.get(session);
            if (!(refObj instanceof WeakReference)) return;
            Object actObj = ((WeakReference<?>) refObj).get();
            if (!(actObj instanceof Activity)) return;
            Activity activity = (Activity) actObj;
            if (activity.isFinishing() || activity.isDestroyed()) return;

            if (cachedReelRootId < 0) {
                cachedReelRootId = activity.getResources().getIdentifier(
                        "reel_viewer_root", "id", activity.getPackageName());
            }
            if (cachedReelRootId == 0) return;

            View reelRoot = activity.findViewById(cachedReelRootId);
            boolean shown = reelRoot != null && reelRoot.isShown();
            Boolean prev = lastReelShown.get(session);
            if (prev == null || prev != shown) {
                lastReelShown.put(session, shown);
                // Clear throttle so FullScreenBars$Session.onPreDraw() evaluates on this exact frame.
                fQueued.setBoolean(session, false);
                fLastCheck.setLong(session, 0L);
            }
        } catch (Throwable ignored) {}
    }

    private static void resolveFields(Class<?> cls) {
        if (fieldsResolved) return;
        fieldsResolved = true;
        try {
            fActivity = cls.getDeclaredField("activity");
            fActivity.setAccessible(true);
            fQueued = cls.getDeclaredField("queued");
            fQueued.setAccessible(true);
            fLastCheck = cls.getDeclaredField("lastCheck");
            fLastCheck.setAccessible(true);
        } catch (Throwable ignored) {}
    }
}
