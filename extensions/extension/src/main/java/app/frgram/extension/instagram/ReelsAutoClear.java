package app.frgram.extension.instagram;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Resources;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.Window;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.lang.ref.WeakReference;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Consumer;

/**
 * Port of HushPlus "Reels clear themselves" with configurable delay:
 * Fades out the Reels button column first after the chosen delay, then the rest of the overlay
 * (author, caption, top bar, tab bar, comment composer) 2.5s later, keeping the progress bar
 * visible so playback remains readable.
 *
 * A plain tap on a faded reel brings the controls back smoothly without accidentally pausing the
 * reel or pressing a hidden button. A quick second tap still replays both taps as a double-tap
 * like. Swipes, holds for 2x, and pinches continue to work normally.
 */
public final class ReelsAutoClear {
    private static final String PREFS_NAME = "frgram_prefs";
    private static final String KEY_ENABLED = "reels_auto_clear_enabled";
    private static final String KEY_DELAY_INDEX = "reels_auto_clear_delay_index";

    public static final String[] DELAY_LABELS = {
            "1s", "2s", "3s", "5s", "7s", "10s", "15s"
    };
    private static final long[] DELAY_MILLIS = {
            1_000L, 2_000L, 3_000L, 5_000L, 7_000L, 10_000L, 15_000L
    };
    private static final int DEFAULT_DELAY_INDEX = 2; // 3s
    private static final long REST_GAP_MS = 2_500L;
    private static final long FADE_OUT_MS = 550L;
    private static final long FADE_IN_MS = 180L;
    private static final long LOOK_MS = 250L;
    private static final long KEEP_MS = 1_000L;
    private static final int MAX_VIEWS = 4000;
    private static final float FILL_SHARE = 0.70f;

    private static final String VIEWER_ID = "clips_viewer_container";
    private static final String STORY_ID = "reel_viewer_root";
    private static final String COLUMN_ID = "clips_ufi_component";
    private static final String MEDIA_ID = "clips_media_component";
    private static final String REEL_PAGER_ID = "clips_viewer_view_pager";

    private static final String[] FADED_FIRST = {"clips_ufi_component"};
    private static final String[] FADED_IDS = {
            "clips_item_overlay_component", "clips_ufi_component", "clips_media_info_component",
            "clips_viewer_media_info_container", "clips_viewer_media_info", "clips_viewer_action_bar",
            "tab_bar", "comment_composer_inner_layout"
    };
    private static final String[] WAKING_IDS = {
            "clips_ufi_component", "clips_media_info_component", "clips_viewer_media_info_container",
            "clips_viewer_media_info", "clips_viewer_action_bar", "tab_bar", "scrubber",
            "clips_expanded_touch_view", "comment_composer_inner_layout"
    };

    private static final HashMap<String, Integer> IDS = new HashMap<>();
    private static volatile boolean patchInstalled;
    private static volatile boolean registered;
    private static volatile Context appContext;

    private static final Map<Window, Boolean> WRAPPED = new WeakHashMap<>();
    private static final Map<View, float[]> DIMMED = new WeakHashMap<>();
    private static final Map<View, Long> LEAVING = new WeakHashMap<>();
    private static final Map<View, float[]> RETURNING = new WeakHashMap<>();
    private static final Map<View, Long> RETURNING_AT = new WeakHashMap<>();

    private static final Runnable TICK = ReelsAutoClear::tick;
    private static final Runnable STEP = ReelsAutoClear::step;
    private static final Focus FOCUS = new Focus();
    private static final Layout LAYOUT = new Layout();
    private static final Draw DRAW = new Draw();

    private static Handler handler;
    private static WeakReference<Activity> front = new WeakReference<>(null);
    private static WeakReference<View> observed = new WeakReference<>(null);
    private static boolean layoutWatched;
    private static long touchedAt;
    private static boolean fingerDown;
    private static boolean onReels;
    private static boolean dimming;
    private static boolean rest;
    private static boolean stepping;
    private static long tickAt = -1L;

    private ReelsAutoClear() {}

    public static void install(Context context) {
        if (context == null) return;
        patchInstalled = true;
        Context app = context.getApplicationContext();
        if (app != null) appContext = app;
        if (registered) return;
        if (app instanceof Application) {
            registered = true;
            ((Application) app).registerActivityLifecycleCallbacks(new Lifecycle());
        }
    }

    public static boolean isPatchInstalled() {
        return patchInstalled;
    }

    public static boolean isEnabled(Context context) {
        if (!patchInstalled || context == null) return false;
        return prefs(context).getBoolean(KEY_ENABLED, true);
    }

    public static void setEnabled(Context context, boolean enabled) {
        if (context == null) return;
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply();
        if (!enabled) {
            undimNow();
            watchLayouts(false);
            schedule(Long.MAX_VALUE);
        } else if (front.get() != null) {
            touchedAt = SystemClock.uptimeMillis();
            passSoon();
        }
    }

    public static int getDelayIndex(Context context) {
        if (context == null) return DEFAULT_DELAY_INDEX;
        int idx = prefs(context).getInt(KEY_DELAY_INDEX, DEFAULT_DELAY_INDEX);
        if (idx < 0 || idx >= DELAY_MILLIS.length) return DEFAULT_DELAY_INDEX;
        return idx;
    }

    public static void setDelayIndex(Context context, int index) {
        if (context == null) return;
        int clamped = Math.max(0, Math.min(DELAY_MILLIS.length - 1, index));
        prefs(context).edit().putInt(KEY_DELAY_INDEX, clamped).apply();
        if (front.get() != null && isEnabled(context)) {
            touchedAt = SystemClock.uptimeMillis();
            undimNow();
            passSoon();
        }
    }

    private static long firstDelayMs() {
        Context ctx = appContext != null ? appContext : front.get();
        int idx = getDelayIndex(ctx);
        return DELAY_MILLIS[idx];
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    private static float faded(long elapsed, long length) {
        if (elapsed <= 0L) return 1f;
        if (elapsed >= length) return 0f;
        float t = (float) elapsed / length;
        return 1f - t * t * (3f - 2f * t);
    }

    private static int id(Context context, String name) {
        synchronized (IDS) {
            Integer found = IDS.get(name);
            if (found == null) {
                found = context.getResources().getIdentifier(name, "id", context.getPackageName());
                IDS.put(name, found);
            }
            return found;
        }
    }

    private static int[] ids(Context context, String[] names) {
        int[] out = new int[names.length];
        for (int i = 0; i < out.length; i++) out[i] = id(context, names[i]);
        return out;
    }

    private static void resumed(Activity activity) {
        try {
            leave();
            front = new WeakReference<>(activity);
            if (appContext == null && activity.getApplicationContext() != null) {
                appContext = activity.getApplicationContext();
            }
            Window window = activity.getWindow();
            View decor = window == null ? null : window.peekDecorView();
            if (decor == null) return;
            ViewTreeObserver observer = decor.getViewTreeObserver();
            if (!observer.isAlive()) return;
            observer.addOnWindowFocusChangeListener(FOCUS);
            observed = new WeakReference<>(decor);
            touchedAt = SystemClock.uptimeMillis();
            fingerDown = false;
            pass();
        } catch (Throwable ignored) {}
    }

    private static void paused(Activity activity) {
        try {
            if (front.get() == activity) leave();
        } catch (Throwable ignored) {}
    }

    private static void leave() {
        onReels = false;
        undimNow();
        for (Map.Entry<View, float[]> entry : RETURNING.entrySet()) {
            View v = entry.getKey();
            if (v != null) writeAlpha(v, entry.getValue()[0]);
        }
        RETURNING.clear();
        RETURNING_AT.clear();
        watchLayouts(false);
        View decor = observed.get();
        if (decor != null && decor.getViewTreeObserver().isAlive()) {
            decor.getViewTreeObserver().removeOnWindowFocusChangeListener(FOCUS);
        }
        observed = new WeakReference<>(null);
        front = new WeakReference<>(null);
        fingerDown = false;
        schedule(Long.MAX_VALUE);
    }

    private static void pass() {
        Activity activity = front.get();
        if (activity == null) return;
        try {
            boolean enabled = isEnabled(activity);
            watchLayouts(enabled);
            Window window = activity.getWindow();
            View decor = window == null ? null : window.peekDecorView();
            boolean nowReels = enabled && decor != null && isReelsShowing(decor);
            long now = SystemClock.uptimeMillis();
            if (nowReels) {
                watch(window);
                if (!onReels) touchedAt = now;
            }
            onReels = nowReels;
            long firstWait = firstDelayMs();
            long restWait = firstWait + REST_GAP_MS;
            boolean shouldDim = nowReels && !fingerDown && now - touchedAt >= firstWait;
            if (shouldDim) {
                rest = now - touchedAt >= restWait;
                dimAll(decor, rest ? FADED_IDS : FADED_FIRST);
                dimming = true;
            } else {
                undimSmooth();
            }
            long next = !nowReels || fingerDown
                    ? Long.MAX_VALUE
                    : shouldDim ? now + KEEP_MS : touchedAt + firstWait;
            if (shouldDim && !rest) next = Math.min(next, touchedAt + restWait);
            schedule(next);
        } catch (Throwable ignored) {
            undimNow();
        }
    }

    private static boolean isReelsShowing(View decor) {
        int viewerId = id(decor.getContext(), VIEWER_ID);
        if (viewerId == 0) return false;
        View viewer = decor.findViewById(viewerId);
        if (viewer == null || !fills(viewer, decor)) return false;

        int storyId = id(decor.getContext(), STORY_ID);
        if (storyId != 0) {
            View story = decor.findViewById(storyId);
            if (story != null && fills(story, decor) && !drawnOver(viewer, story)) {
                return false;
            }
        }
        return true;
    }

    private static boolean fills(View view, View decor) {
        if (!view.isShown()) return false;
        Rect seen = new Rect();
        if (!view.getGlobalVisibleRect(seen)) return false;
        long win = (long) decor.getWidth() * decor.getHeight();
        return win > 0 && (long) seen.width() * seen.height() >= win * FILL_SHARE;
    }

    private static boolean drawnOver(View top, View under) {
        Map<ViewParent, View> path = new IdentityHashMap<>();
        View child = under;
        for (ViewParent parent = under.getParent(); parent instanceof ViewGroup; parent = parent.getParent()) {
            path.put(parent, child);
            child = (View) parent;
        }
        child = top;
        for (ViewParent parent = top.getParent(); parent instanceof ViewGroup; parent = parent.getParent()) {
            View other = path.get(parent);
            if (other != null) {
                ViewGroup group = (ViewGroup) parent;
                return group.indexOfChild(child) > group.indexOfChild(other);
            }
            child = (View) parent;
        }
        return false;
    }

    private static void dimAll(View root, String[] names) {
        int[] targetIds = ids(root.getContext(), names);
        int columnId = names == FADED_IDS ? id(root.getContext(), COLUMN_ID) : 0;
        Set<View> beside = Collections.newSetFromMap(new IdentityHashMap<>());
        ArrayDeque<View> pending = new ArrayDeque<>();
        pending.add(root);
        int seen = 0;
        while (!pending.isEmpty() && seen++ < MAX_VIEWS) {
            View view = pending.poll();
            if (view.getVisibility() != View.VISIBLE || beside.contains(view)) continue;
            if (matchesId(view, targetIds)) {
                holdDim(view);
                if (columnId != 0 && view.getId() == columnId) dimBeside(view, beside);
                continue;
            }
            if (view instanceof ViewGroup) {
                ViewGroup group = (ViewGroup) view;
                for (int i = 0; i < group.getChildCount(); i++) {
                    pending.add(group.getChildAt(i));
                }
            }
        }
    }

    private static void dimBeside(View column, Set<View> beside) {
        if (!(column.getParent() instanceof ViewGroup)) return;
        ViewGroup parent = (ViewGroup) column.getParent();
        for (int i = 0; i < parent.getChildCount(); i++) {
            View view = parent.getChildAt(i);
            if (view == column || view.getId() != View.NO_ID || view.getVisibility() != View.VISIBLE
                    || holdsTheReel(view)) continue;
            if (beside.add(view)) holdDim(view);
        }
    }

    private static boolean holdsTheReel(View view) {
        int media = view instanceof ViewGroup ? id(view.getContext(), MEDIA_ID) : 0;
        return media != 0 && view.findViewById(media) != null;
    }

    private static boolean matchesId(View view, int[] targetIds) {
        int vid = view.getId();
        if (vid == View.NO_ID) return false;
        for (int target : targetIds) if (target != 0 && target == vid) return true;
        return false;
    }

    private static void holdDim(View view) {
        float alpha = view.getAlpha();
        float[] held = DIMMED.get(view);
        boolean first = held == null;
        long now = SystemClock.uptimeMillis();
        float[] back = first ? RETURNING.remove(view) : null;
        RETURNING_AT.remove(view);
        if (first) {
            if (back != null) {
                float left = back[0] <= 0f ? 1f : alpha / back[0];
                LEAVING.put(view, now - (long) ((1f - left) * FADE_OUT_MS));
                alpha = back[0];
            } else {
                LEAVING.put(view, now);
            }
        }
        Long since = LEAVING.get(view);
        float level = faded(since == null ? FADE_OUT_MS : now - since, FADE_OUT_MS);
        stepSoon(view);
        if (first) {
            held = new float[]{alpha, alpha * level};
            DIMMED.put(view, held);
        } else if (alpha != held[1]) {
            held[0] = alpha;
            held[1] = alpha * level;
        } else if (held[1] != held[0] * level) {
            held[1] = held[0] * level;
        }
        if (view.getAlpha() != held[1]) writeAlpha(view, held[1]);
    }

    private static void undimSmooth() {
        dimming = false;
        rest = false;
        if (!LEAVING.isEmpty() && front.get() != null) {
            long now = SystemClock.uptimeMillis();
            View any = null;
            for (Map.Entry<View, float[]> entry : DIMMED.entrySet()) {
                View view = entry.getKey();
                float[] held = entry.getValue();
                if (view == null || view.getAlpha() != held[1]) continue;
                RETURNING.put(view, new float[]{held[0], held[1], held[1]});
                RETURNING_AT.put(view, now);
                any = view;
            }
            DIMMED.clear();
            LEAVING.clear();
            if (any != null) stepSoon(any);
            return;
        }
        undimNow();
    }

    private static void undimNow() {
        dimming = false;
        rest = false;
        for (Map.Entry<View, float[]> entry : DIMMED.entrySet()) {
            View view = entry.getKey();
            float[] held = entry.getValue();
            if (view != null && view.getAlpha() == held[1]) writeAlpha(view, held[0]);
        }
        DIMMED.clear();
        LEAVING.clear();
    }

    private static void stepSoon(View view) {
        if (stepping) return;
        stepping = true;
        view.postOnAnimation(STEP);
    }

    private static void step() {
        stepping = false;
        try {
            long now = SystemClock.uptimeMillis();
            View more = null;
            for (Map.Entry<View, Long> entry : LEAVING.entrySet()) {
                View view = entry.getKey();
                float[] held = view == null ? null : DIMMED.get(view);
                if (held == null || held[1] == 0f) continue;
                holdDim(view);
                if (now - entry.getValue() < FADE_OUT_MS) more = view;
            }
            for (View view : RETURNING.keySet().toArray(new View[0])) {
                if (view == null) continue;
                float[] back = RETURNING.get(view);
                Long since = RETURNING_AT.get(view);
                if (back == null || since == null || view.getAlpha() != back[2]) {
                    RETURNING.remove(view);
                    RETURNING_AT.remove(view);
                    continue;
                }
                float share = 1f - faded(now - since, FADE_IN_MS);
                back[2] = share >= 1f ? back[0] : back[1] + (back[0] - back[1]) * share;
                writeAlpha(view, back[2]);
                back[2] = view.getAlpha();
                if (share >= 1f) {
                    RETURNING.remove(view);
                    RETURNING_AT.remove(view);
                } else {
                    more = view;
                }
            }
            if (more != null) stepSoon(more);
        } catch (Throwable ignored) {}
    }

    private static void writeAlpha(View view, float alpha) {
        view.setAlpha(alpha);
        if (view.getVisibility() != View.VISIBLE && view.getParent() instanceof View) {
            ((View) view.getParent()).invalidate();
        }
    }

    private static void redim() {
        if (DIMMED.isEmpty()) return;
        for (Map.Entry<View, float[]> entry : DIMMED.entrySet()) {
            View view = entry.getKey();
            if (view != null && view.getAlpha() != entry.getValue()[1]) holdDim(view);
        }
    }

    private static void touched(int action) {
        touchedAt = SystemClock.uptimeMillis();
        boolean lifted = action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL || action < 0;
        if (action == MotionEvent.ACTION_DOWN) fingerDown = true;
        else if (lifted) fingerDown = false;
        undimSmooth();
        if (lifted && (onReels || action < 0) && front.get() != null) passSoon();
    }

    private static boolean wakes(float x, float y) {
        Activity activity = front.get();
        View decor = activity == null || activity.getWindow() == null ? null : activity.getWindow().peekDecorView();
        if (decor == null) return false;
        View hit = landsOn(decor, x, y, new int[1], new int[2], new View[1]);
        int[] waking = ids(decor.getContext(), WAKING_IDS);
        int reel = id(decor.getContext(), REEL_PAGER_ID);
        for (View view = hit; view != null; view = view.getParent() instanceof View ? (View) view.getParent() : null) {
            if (DIMMED.containsKey(view)) return true;
            if (matchesId(view, waking)) return false;
            if (reel != 0 && view.getId() == reel) return true;
        }
        return hit == null;
    }

    @Nullable
    private static View landsOn(View view, float x, float y, int[] seen, int[] at, View[] topmost) {
        if (seen[0]++ >= MAX_VIEWS || view.getVisibility() != View.VISIBLE) return null;
        view.getLocationOnScreen(at);
        if (x < at[0] || y < at[1] || x >= at[0] + view.getWidth() || y >= at[1] + view.getHeight()) return null;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                View found = landsOn(group.getChildAt(i), x, y, seen, at, topmost);
                if (found != null) return found;
            }
        }
        if (topmost[0] == null) topmost[0] = view;
        return view.isClickable() || view.isLongClickable() ? view : null;
    }

    private static void schedule(long next) {
        if (next == Long.MAX_VALUE) next = -1L;
        if (next == tickAt) return;
        Handler main = handler();
        main.removeCallbacks(TICK);
        tickAt = next;
        if (next >= 0L) main.postAtTime(TICK, next);
    }

    private static void tick() {
        tickAt = -1L;
        pass();
    }

    private static void passSoon() {
        Handler main = handler();
        main.removeCallbacks(TICK);
        tickAt = SystemClock.uptimeMillis();
        main.post(TICK);
    }

    private static void watchLayouts(boolean on) {
        if (on == layoutWatched) return;
        View decor = observed.get();
        if (on && decor == null) return;
        layoutWatched = on;
        if (decor == null || !decor.getViewTreeObserver().isAlive()) return;
        ViewTreeObserver observer = decor.getViewTreeObserver();
        if (on) {
            observer.addOnGlobalLayoutListener(LAYOUT);
            observer.addOnPreDrawListener(DRAW);
        } else {
            observer.removeOnGlobalLayoutListener(LAYOUT);
            observer.removeOnPreDrawListener(DRAW);
        }
    }

    private static Handler handler() {
        Looper main = Looper.getMainLooper();
        if (handler == null || handler.getLooper() != main) handler = new Handler(main);
        return handler;
    }

    private static void watch(@Nullable Window window) {
        if (window == null || WRAPPED.containsKey(window)) return;
        Window.Callback inner = window.getCallback();
        if (inner == null) return;
        window.setCallback((Window.Callback) Proxy.newProxyInstance(
                ReelsAutoClear.class.getClassLoader(),
                new Class<?>[]{Window.Callback.class},
                new Watcher(inner)));
        WRAPPED.put(window, Boolean.TRUE);
    }

    private static final class FadeTap {
        private float slop = -1f;
        private boolean following;
        private float downX, downY;
        @Nullable private MotionEvent down;
        @Nullable private MotionEvent up;

        @Nullable
        MotionEvent follow(MotionEvent event, boolean faded, Consumer<MotionEvent> replay) {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    if (up != null && down != null && near(event)
                            && event.getEventTime() - up.getEventTime() <= ViewConfiguration.getDoubleTapTimeout()) {
                        replay.accept(down);
                        replay.accept(up);
                    }
                    forget();
                    following = faded;
                    if (!faded) return null;
                    downX = event.getX();
                    downY = event.getY();
                    down = MotionEvent.obtain(event);
                    return null;
                case MotionEvent.ACTION_POINTER_DOWN:
                    following = false;
                    return null;
                case MotionEvent.ACTION_MOVE:
                    if (following && !near(event)) following = false;
                    return null;
                case MotionEvent.ACTION_UP:
                    if (!following) return null;
                    following = false;
                    if (!near(event) || event.getEventTime() - event.getDownTime() >= ViewConfiguration.getLongPressTimeout()) {
                        return null;
                    }
                    up = MotionEvent.obtain(event);
                    MotionEvent cancelled = MotionEvent.obtain(event);
                    cancelled.setAction(MotionEvent.ACTION_CANCEL);
                    return cancelled;
                case MotionEvent.ACTION_CANCEL:
                    following = false;
                    return null;
                default:
                    return null;
            }
        }

        private boolean near(MotionEvent event) {
            if (slop < 0f) slop = 8f * Resources.getSystem().getDisplayMetrics().density;
            float reach = event.getActionMasked() == MotionEvent.ACTION_DOWN ? slop * 6f : slop;
            float dx = event.getX() - downX;
            float dy = event.getY() - downY;
            return dx * dx + dy * dy <= reach * reach;
        }

        private void forget() {
            if (down != null) down.recycle();
            if (up != null) up.recycle();
            down = null;
            up = null;
        }
    }

    private static final class Watcher implements InvocationHandler {
        final Window.Callback inner;
        private final FadeTap tap = new FadeTap();

        Watcher(Window.Callback inner) {
            this.inner = inner;
        }

        private Object passEvent(Method method, MotionEvent event) {
            try {
                return method.invoke(inner, event);
            } catch (Throwable ignored) {
                return false;
            }
        }

        @Override
        public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
            if (args != null && args.length == 1 && args[0] instanceof MotionEvent
                    && "dispatchTouchEvent".equals(method.getName())) {
                MotionEvent sent = null;
                try {
                    MotionEvent event = (MotionEvent) args[0];
                    sent = tap.follow(event,
                            dimming && onReels
                                    && (event.getActionMasked() != MotionEvent.ACTION_DOWN
                                    || wakes(event.getRawX(), event.getRawY())),
                            again -> passEvent(method, again));
                    touched(event.getActionMasked());
                } catch (Throwable ignored) {}
                if (sent != null) {
                    try {
                        return passEvent(method, sent);
                    } finally {
                        sent.recycle();
                    }
                }
            }
            try {
                return method.invoke(inner, args);
            } catch (InvocationTargetException failure) {
                throw failure.getCause() == null ? failure : failure.getCause();
            }
        }
    }

    private static final class Focus implements ViewTreeObserver.OnWindowFocusChangeListener {
        @Override
        public void onWindowFocusChanged(boolean hasFocus) {
            if (!hasFocus) return;
            try {
                touched(-1);
            } catch (Throwable ignored) {}
        }
    }

    private static final class Draw implements ViewTreeObserver.OnPreDrawListener {
        @Override
        public boolean onPreDraw() {
            try {
                redim();
            } catch (Throwable ignored) {}
            return true;
        }
    }

    private static final class Layout implements ViewTreeObserver.OnGlobalLayoutListener {
        private long lastLook = Long.MIN_VALUE / 2;

        @Override
        public void onGlobalLayout() {
            View decor = observed.get();
            if (dimming && decor != null && onReels) {
                try {
                    if (isReelsShowing(decor)) dimAll(decor, rest ? FADED_IDS : FADED_FIRST);
                } catch (Throwable ignored) {}
            }
            long now = SystemClock.uptimeMillis();
            long due = Math.max(now, lastLook + LOOK_MS);
            if (tickAt >= 0L && tickAt <= due) return;
            lastLook = due;
            schedule(due);
        }
    }

    private static final class Lifecycle implements Application.ActivityLifecycleCallbacks {
        @Override public void onActivityResumed(@NonNull Activity activity) { resumed(activity); }
        @Override public void onActivityPaused(@NonNull Activity activity) { paused(activity); }
        @Override public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle state) {}
        @Override public void onActivityStarted(@NonNull Activity activity) {}
        @Override public void onActivityStopped(@NonNull Activity activity) {}
        @Override public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle state) {}
        @Override public void onActivityDestroyed(@NonNull Activity activity) {}
    }
}
