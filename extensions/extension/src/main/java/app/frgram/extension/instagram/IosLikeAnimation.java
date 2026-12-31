package app.frgram.extension.instagram;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.ActionMode;
import android.view.HapticFeedbackConstants;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.SearchEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.animation.AccelerateDecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.WeakHashMap;

/**
 * Adds an authentic iOS-style Instagram like animation:
 * - Double-tapping a post or Reel pops a tilted coral-to-pink-to-magenta gradient heart
 *   with Core Animation-like spring overshoot, brief hold, soft float-up, and fade-out
 *   at the exact tap location, while gently suppressing the stock LikeActionView flash.
 * - Tapping a Like button triggers a snappy iOS spring bounce + crisp haptic tick.
 *
 * Zero OnPreDrawListener / scroll overhead — runs strictly on user tap events.
 */
public final class IosLikeAnimation {

    private static final String PREFS_FILE = "frgram_settings";
    private static final String KEY_ENABLED = "ios_like_animation_enabled";
    private static final String LIKE_ACTION_CLASS = "com.instagram.ui.mediaactions.LikeActionView";

    private static final long DOUBLE_TAP_MAX_MS = 320L;
    private static final long DOUBLE_TAP_MIN_MS = 40L;
    private static final float MAX_TAP_MOVE_DP = 18f;

    private static volatile boolean patchInstalled;
    private static volatile boolean callbacksInstalled;
    private static volatile Context appContext;
    private static volatile Boolean cachedEnabled;
    private static int tiltSign = 1;

    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static final WeakHashMap<Activity, TouchState> states = new WeakHashMap<>();

    private static final class TouchState {
        boolean windowWrapped;
        float downX;
        float downY;
        long downTimeMs;
        float lastTapX;
        float lastTapY;
        long lastTapTimeMs;
        WeakReference<HeartOverlayView> overlay = new WeakReference<>(null);
    }

    private IosLikeAnimation() {}

    public static boolean isPatchInstalled() {
        return patchInstalled;
    }

    public static void install(Context context) {
        patchInstalled = true;
        if (context == null) return;
        appContext = context.getApplicationContext();
        if (callbacksInstalled) return;
        Context app = appContext;
        if (!(app instanceof Application)) return;
        callbacksInstalled = true;
        ((Application) app).registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity a, Bundle b) {}
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityResumed(Activity a) { attach(a); }
            @Override public void onActivityPaused(Activity a) {}
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            @Override public void onActivityDestroyed(Activity a) {
                TouchState st = states.remove(a);
                if (st != null) {
                    HeartOverlayView ov = st.overlay.get();
                    if (ov != null && ov.getParent() instanceof ViewGroup) {
                        ((ViewGroup) ov.getParent()).removeView(ov);
                    }
                }
            }
        });
        if (context instanceof Activity) {
            attach((Activity) context);
        }
    }

    public static boolean isEnabled(Context context) {
        Boolean cached = cachedEnabled;
        if (cached != null) return cached;
        Context c = context != null ? context : appContext;
        if (c == null) return true;
        boolean val = c.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, true);
        cachedEnabled = val;
        return val;
    }

    public static void setEnabled(Context context, boolean enabled) {
        cachedEnabled = enabled;
        Context c = context != null ? context : appContext;
        if (c != null) {
            c.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_ENABLED, enabled)
                    .apply();
        }
    }

    private static TouchState stateOf(Activity activity) {
        TouchState s = states.get(activity);
        if (s == null) {
            s = new TouchState();
            states.put(activity, s);
        }
        return s;
    }

    private static void attach(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        try {
            TouchState state = stateOf(activity);
            Window w = activity.getWindow();
            if (w == null) return;
            Window.Callback orig = w.getCallback();
            if (orig == null || orig instanceof PassThroughCallback) return;
            w.setCallback(new PassThroughCallback(activity, state, orig));
            state.windowWrapped = true;
        } catch (Throwable ignored) {}
    }

    private static void onTouch(Activity activity, TouchState state, MotionEvent ev) {
        if (!patchInstalled || !isEnabled(activity) || activity == null
                || activity.isFinishing() || activity.isDestroyed()) {
            return;
        }
        int action = ev.getActionMasked();
        float x = ev.getRawX();
        float y = ev.getRawY();
        long now = SystemClock.uptimeMillis();

        if (action == MotionEvent.ACTION_DOWN) {
            state.downX = x;
            state.downY = y;
            state.downTimeMs = now;
            return;
        }

        if (action != MotionEvent.ACTION_UP) return;

        float d = activity.getResources().getDisplayMetrics().density;
        float moveLimit = Math.max(ViewConfiguration.get(activity).getScaledTouchSlop(), MAX_TAP_MOVE_DP * d);
        float dxDown = x - state.downX;
        float dyDown = y - state.downY;
        if (dxDown * dxDown + dyDown * dyDown > moveLimit * moveLimit) {
            return;
        }
        if (now - state.downTimeMs > 260L) {
            // Long-press, not a tap.
            return;
        }

        // Single tap on a Like button -> crisp iOS spring bounce.
        View likeBtn = findLikeButtonAt(activity, x, y);
        if (likeBtn != null) {
            bounceLikeButton(likeBtn);
            state.lastTapTimeMs = 0L;
            return;
        }

        // Check for double-tap inside the media region.
        long dt = now - state.lastTapTimeMs;
        float dxPrev = x - state.lastTapX;
        float dyPrev = y - state.lastTapY;
        float dtRadius = 56f * d;

        if (dt >= DOUBLE_TAP_MIN_MS && dt <= DOUBLE_TAP_MAX_MS
                && (dxPrev * dxPrev + dyPrev * dyPrev) <= dtRadius * dtRadius) {
            state.lastTapTimeMs = 0L;
            ViewGroup decor = activity.getWindow().getDecorView() instanceof ViewGroup
                    ? (ViewGroup) activity.getWindow().getDecorView() : null;
            if (decor == null) return;
            int w = decor.getWidth();
            int h = decor.getHeight();
            if (w <= 0 || h <= 0) return;

            // Avoid interfering with top header bar, bottom nav bar, or side double-tap-to-skip zones.
            if (y < h * 0.14f || y > h * 0.86f || x < w * 0.16f || x > w * 0.84f) {
                return;
            }
            if (!isTapOnMedia(activity, x, y)) return;

            spawnIosHeart(activity, state, x, y);
            suppressStockHeartTemporarily(decor);
        } else {
            state.lastTapX = x;
            state.lastTapY = y;
            state.lastTapTimeMs = now;
        }
    }

    private static void bounceLikeButton(final View v) {
        try {
            v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            v.animate().cancel();
            v.setScaleX(0.74f);
            v.setScaleY(0.74f);
            v.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .setDuration(260L)
                    .setInterpolator(new OvershootInterpolator(2.8f))
                    .start();
        } catch (Throwable ignored) {}
    }

    private static View findLikeButtonAt(Activity activity, float rawX, float rawY) {
        try {
            View content = activity.findViewById(android.R.id.content);
            if (!(content instanceof ViewGroup)) return null;
            int[] loc = new int[2];
            return findLikeBtnRecursive(activity, content, rawX, rawY, loc, 0);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static View findLikeBtnRecursive(Activity activity, View v, float rawX, float rawY,
                                             int[] loc, int depth) {
        if (depth > 22 || v == null || v.getVisibility() != View.VISIBLE) return null;
        if (v.getWidth() <= 0 || v.getHeight() <= 0) return null;
        v.getLocationOnScreen(loc);
        if (rawX < loc[0] || rawX > loc[0] + v.getWidth()
                || rawY < loc[1] || rawY > loc[1] + v.getHeight()) {
            return null;
        }

        if (isLikeButtonView(activity, v)) {
            return v;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = g.getChildCount() - 1; i >= 0; i--) {
                View hit = findLikeBtnRecursive(activity, g.getChildAt(i), rawX, rawY, loc, depth + 1);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private static boolean isLikeButtonView(Activity activity, View v) {
        float d = activity.getResources().getDisplayMetrics().density;
        int maxSize = Math.round(58f * d);
        if (v.getWidth() > maxSize || v.getHeight() > maxSize) return false;
        if (v.getWidth() < Math.round(16f * d) || v.getHeight() < Math.round(16f * d)) return false;

        int id = v.getId();
        if (id != View.NO_ID && id > 0) {
            try {
                String name = activity.getResources().getResourceEntryName(id).toLowerCase(Locale.US);
                if (name.equals("row_feed_button_like")
                        || name.equals("like_button")
                        || name.equals("clips_like_button")
                        || name.equals("row_comment_like_button")) {
                    return true;
                }
            } catch (Throwable ignored) {}
        }
        CharSequence desc = v.getContentDescription();
        if (desc != null && desc.length() <= 12) {
            String low = desc.toString().trim().toLowerCase(Locale.US);
            if ((low.equals("like") || low.equals("unlike"))
                    && (v instanceof ImageView || v.isClickable())) {
                return true;
            }
        }
        return false;
    }

    private static boolean isTapOnMedia(Activity activity, float rawX, float rawY) {
        try {
            View content = activity.findViewById(android.R.id.content);
            if (!(content instanceof ViewGroup)) return false;
            int[] loc = new int[2];
            float d = activity.getResources().getDisplayMetrics().density;
            int minMedia = Math.round(180f * d);
            return hasMediaAt(activity, content, rawX, rawY, loc, minMedia, 0);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean hasMediaAt(Activity activity, View v, float rawX, float rawY,
                                      int[] loc, int minMedia, int depth) {
        if (depth > 22 || v == null || v.getVisibility() != View.VISIBLE) return false;
        if (v.getWidth() <= 0 || v.getHeight() <= 0) return false;
        v.getLocationOnScreen(loc);
        if (rawX < loc[0] || rawX > loc[0] + v.getWidth()
                || rawY < loc[1] || rawY > loc[1] + v.getHeight()) {
            return false;
        }

        if (v.getWidth() >= minMedia && v.getHeight() >= minMedia) {
            int id = v.getId();
            if (id != View.NO_ID && id > 0) {
                try {
                    String name = activity.getResources().getResourceEntryName(id);
                    if ("media_group".equals(name)
                            || "video_container".equals(name)
                            || "row_feed_photo_imageview".equals(name)
                            || "clips_viewer_view_pager".equals(name)
                            || "clips_video_container".equals(name)) {
                        return true;
                    }
                } catch (Throwable ignored) {}
            }
            if (v.getClass().getName().contains("MediaFrameLayout")) {
                return true;
            }
        }

        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = g.getChildCount() - 1; i >= 0; i--) {
                if (hasMediaAt(activity, g.getChildAt(i), rawX, rawY, loc, minMedia, depth + 1)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void suppressStockHeartTemporarily(final ViewGroup decor) {
        final List<View> hidden = new ArrayList<>(2);
        findStockHearts(decor, hidden, 0);
        if (hidden.isEmpty()) return;
        for (int i = 0; i < hidden.size(); i++) {
            final View h = hidden.get(i);
            h.setAlpha(0f);
        }
        mainHandler.postDelayed(() -> {
            for (int i = 0; i < hidden.size(); i++) {
                View h = hidden.get(i);
                if (h != null) h.setAlpha(1f);
            }
        }, 760L);
    }

    private static void findStockHearts(View v, List<View> out, int depth) {
        if (depth > 24 || v == null) return;
        if (LIKE_ACTION_CLASS.equals(v.getClass().getName())) {
            out.add(v);
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                findStockHearts(g.getChildAt(i), out, depth + 1);
            }
        }
    }

    private static void spawnIosHeart(Activity activity, TouchState state, float rawX, float rawY) {
        try {
            ViewGroup content = activity.findViewById(android.R.id.content);
            if (!(content instanceof FrameLayout)) return;
            HeartOverlayView ov = state.overlay.get();
            if (ov == null || !ov.isAttachedToWindow()) {
                ov = new HeartOverlayView(activity);
                content.addView(ov, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
                state.overlay = new WeakReference<>(ov);
            }
            int[] loc = new int[2];
            ov.getLocationOnScreen(loc);
            float localX = rawX - loc[0];
            float localY = rawY - loc[1];

            ov.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
            tiltSign = -tiltSign;
            ov.spawn(localX, localY, tiltSign * 11.5f);
        } catch (Throwable ignored) {}
    }

    /**
     * Lightweight transparent overlay that draws one or more iOS-style gradient hearts
     * strictly during the 0.8s burst animation, with zero work when idle.
     */
    private static final class HeartOverlayView extends View {

        private static final class Heart {
            final float x;
            final float y;
            final float baseRot;
            float progress;
            ValueAnimator animator;

            Heart(float x, float y, float baseRot) {
                this.x = x;
                this.y = y;
                this.baseRot = baseRot;
            }
        }

        private final float d;
        private final float heartSize;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path heartPath = new Path();
        private final List<Heart> active = new ArrayList<>(4);
        private final OvershootInterpolator popInterp = new OvershootInterpolator(2.1f);
        private final AccelerateDecelerateInterpolator fadeInterp = new AccelerateDecelerateInterpolator();

        HeartOverlayView(Context context) {
            super(context);
            this.d = context.getResources().getDisplayMetrics().density;
            this.heartSize = 96f * d;
            setClickable(false);
            setFocusable(false);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            paint.setStyle(Paint.Style.FILL);
            paint.setShadowLayer(12f * d, 0f, 5f * d, 0x44000000);
            paint.setShader(new LinearGradient(
                    -heartSize * 0.45f, -heartSize * 0.5f,
                    heartSize * 0.45f, heartSize * 0.5f,
                    new int[]{0xFFFF5E5B, 0xFFFF2E63, 0xFFD62976},
                    new float[]{0f, 0.52f, 1f},
                    Shader.TileMode.CLAMP));
            buildHeartPath(heartSize);
        }

        private void buildHeartPath(float size) {
            float s = size * 0.5f;
            heartPath.reset();
            heartPath.moveTo(0f, s * 0.84f);
            heartPath.cubicTo(-s * 1.16f, s * 0.16f, -s * 1.18f, -s * 0.78f, -s * 0.52f, -s * 0.82f);
            heartPath.cubicTo(-s * 0.22f, -s * 0.84f, -s * 0.04f, -s * 0.62f, 0f, -s * 0.44f);
            heartPath.cubicTo(s * 0.04f, -s * 0.62f, s * 0.22f, -s * 0.84f, s * 0.52f, -s * 0.82f);
            heartPath.cubicTo(s * 1.18f, -s * 0.78f, s * 1.16f, s * 0.16f, 0f, s * 0.84f);
            heartPath.close();
        }

        void spawn(float x, float y, float rotationDeg) {
            final Heart h = new Heart(x, y, rotationDeg);
            active.add(h);
            ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(780L);
            anim.addUpdateListener(a -> {
                h.progress = (float) a.getAnimatedValue();
                invalidate();
            });
            anim.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    active.remove(h);
                    invalidate();
                }
            });
            h.animator = anim;
            anim.start();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (active.isEmpty()) return;
            for (int i = 0; i < active.size(); i++) {
                Heart h = active.get(i);
                float t = h.progress;
                float scale;
                float alpha;
                float dy;
                float rot = h.baseRot;

                if (t < 0.24f) {
                    // Snappy iOS spring pop-in with gentle overshoot
                    float p = t / 0.24f;
                    scale = Math.max(0.01f, popInterp.getInterpolation(p) * 1.04f);
                    alpha = Math.min(1f, p * 2.2f);
                    dy = 0f;
                    rot = h.baseRot * (0.4f + 0.6f * p);
                } else if (t < 0.58f) {
                    // Silky iOS settle/hold
                    float p = (t - 0.24f) / 0.34f;
                    scale = 1.04f - 0.06f * fadeInterp.getInterpolation(p);
                    alpha = 1f;
                    dy = -8f * d * p;
                    rot = h.baseRot * (1f - 0.2f * p);
                } else {
                    // Float-up & soft fade-out
                    float p = (t - 0.58f) / 0.42f;
                    float e = fadeInterp.getInterpolation(p);
                    scale = 0.98f + 0.40f * e;
                    alpha = 1f - e;
                    dy = -8f * d - 42f * d * e;
                    rot = h.baseRot * (0.8f + 0.35f * e);
                }

                int saved = canvas.save();
                canvas.translate(h.x, h.y + dy);
                canvas.rotate(rot);
                canvas.scale(scale, scale);
                paint.setAlpha(Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f));
                canvas.drawPath(heartPath, paint);
                canvas.restoreToCount(saved);
            }
        }
    }

    private static final class PassThroughCallback implements Window.Callback {
        private final Activity activity;
        private final TouchState state;
        private final Window.Callback orig;

        PassThroughCallback(Activity activity, TouchState state, Window.Callback orig) {
            this.activity = activity;
            this.state = state;
            this.orig = orig;
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            if (event != null) {
                try {
                    onTouch(activity, state, event);
                } catch (Throwable ignored) {}
            }
            return orig.dispatchTouchEvent(event);
        }

        @Override public boolean dispatchKeyEvent(KeyEvent e) { return orig.dispatchKeyEvent(e); }
        @Override public boolean dispatchKeyShortcutEvent(KeyEvent e) { return orig.dispatchKeyShortcutEvent(e); }
        @Override public boolean dispatchTrackballEvent(MotionEvent e) { return orig.dispatchTrackballEvent(e); }
        @Override public boolean dispatchGenericMotionEvent(MotionEvent e) { return orig.dispatchGenericMotionEvent(e); }
        @Override public boolean dispatchPopulateAccessibilityEvent(AccessibilityEvent e) { return orig.dispatchPopulateAccessibilityEvent(e); }
        @Override public View onCreatePanelView(int f) { return orig.onCreatePanelView(f); }
        @Override public boolean onCreatePanelMenu(int f, Menu m) { return orig.onCreatePanelMenu(f, m); }
        @Override public boolean onPreparePanel(int f, View v, Menu m) { return orig.onPreparePanel(f, v, m); }
        @Override public boolean onMenuOpened(int f, Menu m) { return orig.onMenuOpened(f, m); }
        @Override public boolean onMenuItemSelected(int f, MenuItem i) { return orig.onMenuItemSelected(f, i); }
        @Override public void onWindowAttributesChanged(WindowManager.LayoutParams a) { orig.onWindowAttributesChanged(a); }
        @Override public void onContentChanged() { orig.onContentChanged(); }
        @Override public void onWindowFocusChanged(boolean h) { orig.onWindowFocusChanged(h); }
        @Override public void onAttachedToWindow() { orig.onAttachedToWindow(); }
        @Override public void onDetachedFromWindow() { orig.onDetachedFromWindow(); }
        @Override public void onPanelClosed(int f, Menu m) { orig.onPanelClosed(f, m); }
        @Override public boolean onSearchRequested() { return orig.onSearchRequested(); }
        @Override public boolean onSearchRequested(SearchEvent e) { return orig.onSearchRequested(e); }
        @Override public ActionMode onWindowStartingActionMode(ActionMode.Callback c) { return orig.onWindowStartingActionMode(c); }
        @Override public ActionMode onWindowStartingActionMode(ActionMode.Callback c, int t) { return orig.onWindowStartingActionMode(c, t); }
        @Override public void onActionModeStarted(ActionMode m) { orig.onActionModeStarted(m); }
        @Override public void onActionModeFinished(ActionMode m) { orig.onActionModeFinished(m); }
    }
}
