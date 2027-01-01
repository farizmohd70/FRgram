package app.frgram.extension.instagram;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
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
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.WeakHashMap;

/**
 * Dedicated Story-only like animation:
 * - Strictly triggers on the Story viewer like button (never Feed, Reels, comments, or DMs).
 * - Never consumes touch events and never modifies IosLikeAnimation.
 * - Heart launches inside a glossy translucent bubble from the Story like button,
 *   arcs smoothly up to the middle of the screen, swells, and pops like a bubble
 *   with an expanding ripple ring and sparkling micro-droplets.
 */
public final class StoryLikeAnimation {

    private static final String PREFS_FILE = "frgram_settings";
    private static final String KEY_ENABLED = "story_like_animation_enabled";

    private static final long TRIGGER_COOLDOWN_MS = 220L;
    private static final long MAX_TAP_MS = 320L;
    private static final float MAX_TAP_MOVE_DP = 36f;

    private static volatile boolean patchInstalled;
    private static volatile boolean callbacksInstalled;
    private static volatile Boolean cachedEnabled;

    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static final WeakHashMap<Activity, TouchState> states = new WeakHashMap<>();

    private static boolean lithoResolved;
    private static Method lithoGetDescs;

    private static final class TouchState {
        float downX;
        float downY;
        long downTimeMs;
        long lastTriggerMs;
        long lastProcessedUpTime;
        WeakReference<StoryBubbleOverlayView> overlay = new WeakReference<>(null);
    }

    private StoryLikeAnimation() {}

    public static boolean isPatchInstalled() {
        return patchInstalled;
    }

    public static void install(Context context) {
        patchInstalled = true;
        if (context == null) return;
        Context app = context.getApplicationContext();
        if (callbacksInstalled || !(app instanceof Application)) return;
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
                    StoryBubbleOverlayView ov = st.overlay.get();
                    if (ov != null && ov.getParent() instanceof ViewGroup) {
                        ((ViewGroup) ov.getParent()).removeView(ov);
                    }
                }
            }
        });
    }

    private static SharedPreferences prefs(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE);
    }

    public static boolean isEnabled(Context context) {
        Boolean cached = cachedEnabled;
        if (cached != null) return cached;
        if (context == null) return true;
        boolean val = prefs(context).getBoolean(KEY_ENABLED, true);
        cachedEnabled = val;
        return val;
    }

    public static void setEnabled(Context context, boolean enabled) {
        cachedEnabled = enabled;
        if (context != null) {
            prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply();
        }
    }

    private static TouchState stateOf(Activity activity) {
        TouchState st = states.get(activity);
        if (st == null) {
            st = new TouchState();
            states.put(activity, st);
        }
        return st;
    }

    private static void attach(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        try {
            Window w = activity.getWindow();
            if (w == null) return;
            Window.Callback orig = w.getCallback();
            if (orig == null || orig instanceof StoryTouchCallback) return;
            w.setCallback(new StoryTouchCallback(activity, stateOf(activity), orig));
        } catch (Throwable ignored) {}
    }

    private static void onTouchPassThrough(Activity activity, TouchState state, MotionEvent ev) {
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

        long eventTime = ev.getEventTime();
        if (eventTime != 0L && eventTime == state.lastProcessedUpTime) return;
        state.lastProcessedUpTime = eventTime;

        float d = activity.getResources().getDisplayMetrics().density;
        float moveLimit = Math.max(ViewConfiguration.get(activity).getScaledTouchSlop(), MAX_TAP_MOVE_DP * d);
        float dx = x - state.downX;
        float dy = y - state.downY;
        if (dx * dx + dy * dy > moveLimit * moveLimit) return;
        if (now - state.downTimeMs > MAX_TAP_MS) return;

        final View likeBtn = findStoryLikeButtonAt(activity, x, y);
        if (likeBtn == null) return;
        if (!isInsideStoryViewer(activity, likeBtn)) return;
        if (now - state.lastTriggerMs < TRIGGER_COOLDOWN_MS) return;
        state.lastTriggerMs = now;

        final boolean wasLiked = isButtonInLikedState(likeBtn);
        final int[] btnLoc = new int[2];
        likeBtn.getLocationOnScreen(btnLoc);
        final float startRawX = btnLoc[0] + likeBtn.getWidth() * 0.5f;
        final float startRawY = btnLoc[1] + likeBtn.getHeight() * 0.5f;

        mainHandler.postDelayed(() -> {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            if (!isEnabled(activity)) return;
            boolean nowLiked = (likeBtn.isAttachedToWindow() && likeBtn.isShown())
                    ? isButtonInLikedState(likeBtn) : !wasLiked;
            boolean isLiking = (wasLiked != nowLiked) ? nowLiked : !wasLiked;
            spawnBubbleHeart(activity, state, startRawX, startRawY, likeBtn, isLiking);
        }, 90L);
    }

    private static View findStoryLikeButtonAt(Activity activity, float rawX, float rawY) {
        try {
            View content = activity.findViewById(android.R.id.content);
            if (!(content instanceof ViewGroup)) return null;
            int[] loc = new int[2];
            float slop = 8f * activity.getResources().getDisplayMetrics().density;
            return findStoryLikeRecursive(activity, content, rawX, rawY, loc, slop, 0);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static View findStoryLikeRecursive(Activity activity, View v, float rawX, float rawY,
                                               int[] loc, float slop, int depth) {
        if (depth > 38 || v == null || v.getVisibility() != View.VISIBLE) return null;
        if (v.getWidth() <= 0 || v.getHeight() <= 0) return null;
        v.getLocationOnScreen(loc);
        if (rawX < loc[0] - slop || rawX > loc[0] + v.getWidth() + slop
                || rawY < loc[1] - slop || rawY > loc[1] + v.getHeight() + slop) {
            return null;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = g.getChildCount() - 1; i >= 0; i--) {
                View hit = findStoryLikeRecursive(activity, g.getChildAt(i), rawX, rawY, loc, slop, depth + 1);
                if (hit != null) return hit;
            }
        }
        if (isStoryLikeButtonCandidate(activity, v)) return v;
        return null;
    }

    private static boolean isStoryLikeButtonCandidate(Activity activity, View v) {
        float d = activity.getResources().getDisplayMetrics().density;
        int minPx = Math.round(16f * d);
        int maxPx = Math.round(74f * d);
        if (v.getWidth() < minPx || v.getHeight() < minPx) return false;
        if (v.getWidth() > maxPx || v.getHeight() > maxPx) return false;

        int id = v.getId();
        if (id != View.NO_ID && id > 0) {
            try {
                String name = activity.getResources().getResourceEntryName(id).toLowerCase(Locale.US);
                if (name.contains("comment") || name.contains("count") || name.contains("number")
                        || name.contains("label") || name.contains("clips")
                        || name.contains("reply") || name.contains("share") || name.contains("send")) {
                    return false;
                }
                if (name.equals("toolbar_like_button")
                        || name.equals("story_like_button")
                        || name.equals("reel_viewer_like_button")
                        || name.equals("like_button")
                        || name.contains("like_button")) {
                    return isInsideStoryViewer(activity, v);
                }
            } catch (Throwable ignored) {}
        }

        boolean isLitho = v.getClass().getName().contains("ComponentHost");
        if (matchesStoryLikeDesc(v.getContentDescription())
                && (v instanceof ImageView || v.isClickable() || isLitho)) {
            return isInsideStoryViewer(activity, v);
        }
        if (isLitho) {
            try {
                ensureLithoMethods(v.getClass());
                if (lithoGetDescs != null) {
                    Object res = lithoGetDescs.invoke(v);
                    if (res instanceof List<?>) {
                        List<?> list = (List<?>) res;
                        for (int i = 0; i < list.size(); i++) {
                            Object item = list.get(i);
                            if (item instanceof CharSequence && matchesStoryLikeDesc((CharSequence) item)) {
                                return isInsideStoryViewer(activity, v);
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }
        return false;
    }

    private static boolean matchesStoryLikeDesc(CharSequence desc) {
        if (desc == null || desc.length() == 0 || desc.length() > 48) return false;
        String low = desc.toString().trim().toLowerCase(Locale.US);
        if (low.contains("comment") || low.contains("count") || low.contains("number")
                || low.startsWith("liked by") || low.equals("likes")
                || low.contains("reply") || low.contains("share") || low.contains("send")) {
            return false;
        }
        return low.equals("like") || low.equals("unlike") || low.equals("liked")
                || low.equals("like button") || low.equals("like story")
                || low.equals("unlike story") || low.equals("liked story")
                || low.contains("remove like")
                || low.startsWith("like,") || low.startsWith("like ")
                || low.startsWith("liked,") || low.startsWith("liked ")
                || low.startsWith("liked:")
                || low.startsWith("unlike,") || low.startsWith("unlike ");
    }

    /**
     * Strictly verifies the view belongs to the Story viewer (reel_viewer / story)
     * and NOT to Feed, Reels (clips), Comments, DMs, or bottom sheets.
     */
    private static boolean isInsideStoryViewer(Activity activity, View v) {
        if (v == null) return false;
        boolean sawStory = false;
        View cur = v;
        for (int up = 0; up < 34 && cur != null; up++) {
            int id = cur.getId();
            if (id == android.R.id.content) break;
            if (id != View.NO_ID && id > 0) {
                try {
                    String name = activity.getResources().getResourceEntryName(id).toLowerCase(Locale.US);
                    if (name.contains("comment") || name.contains("bottom_sheet")
                            || name.contains("direct_") || name.contains("inbox")
                            || name.contains("thread") || name.contains("dialog")
                            || name.contains("clips_")) {
                        return false;
                    }
                    if (name.contains("reel_viewer") || name.contains("story_viewer")
                            || name.contains("reel_item_toolbar") || name.contains("story_reply")
                            || name.contains("toolbar_like_button") || name.contains("story_like_button")) {
                        sawStory = true;
                    }
                } catch (Throwable ignored) {}
            }
            String cn = cur.getClass().getName();
            if (cn.contains("Comment") || cn.contains("Direct")
                    || cn.contains("BottomSheet") || cn.contains("Dialog")
                    || cn.contains("ClipsViewer")) {
                return false;
            }
            if (cn.contains("ReelViewer") || cn.contains("StoryViewer") || cn.contains("IgStory")) {
                sawStory = true;
            }
            android.view.ViewParent p = cur.getParent();
            cur = (p instanceof View) ? (View) p : null;
        }
        return sawStory;
    }

    private static boolean isButtonInLikedState(View v) {
        if (v == null) return false;
        try {
            if (v.isSelected() || v.isActivated()) return true;
            CharSequence cd = v.getContentDescription();
            if (cd != null && isLikedDesc(cd)) return true;
            if (v instanceof ImageView) {
                ImageView iv = (ImageView) v;
                Drawable dr = iv.getDrawable();
                if (dr != null && dr.getColorFilter() != null) {
                    return true;
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    View ch = g.getChildAt(i);
                    if (ch != null && ch.getVisibility() == View.VISIBLE) {
                        if (ch.isSelected() || ch.isActivated()) return true;
                        CharSequence ccd = ch.getContentDescription();
                        if (ccd != null && isLikedDesc(ccd)) return true;
                    }
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static boolean isLikedDesc(CharSequence desc) {
        String low = desc.toString().trim().toLowerCase(Locale.US);
        return low.equals("liked") || low.equals("unlike") || low.equals("unlike story")
                || low.equals("liked story") || low.contains("remove like")
                || low.startsWith("liked ") || low.startsWith("liked,") || low.startsWith("liked:")
                || low.startsWith("unlike ") || low.startsWith("unlike,");
    }

    private static void ensureLithoMethods(Class<?> cls) {
        if (lithoResolved) return;
        lithoResolved = true;
        try {
            for (Method m : cls.getMethods()) {
                if (m.getParameterTypes().length == 0 && "getContentDescriptions".equals(m.getName())) {
                    lithoGetDescs = m;
                    break;
                }
            }
        } catch (Throwable ignored) {}
    }

    private static int[] resolveColors(Activity activity) {
        int accent = 0;
        try {
            accent = IosLikeAnimation.resolveHushGramAccentColor(activity);
        } catch (Throwable ignored) {}
        if (accent != 0 && isChromatic(accent)) {
            int light = blendColors(accent, 0xFFFFFFFF, 0.28f);
            int deep = blendColors(accent, 0xFF000000, 0.16f);
            return new int[]{light, accent, deep};
        }
        return new int[]{0xFFFF6B6B, 0xFFFF2E63, 0xFFD62976};
    }

    private static boolean isChromatic(int color) {
        float[] hsv = new float[3];
        Color.colorToHSV(color, hsv);
        return hsv[1] >= 0.22f && hsv[2] >= 0.25f;
    }

    private static int blendColors(int c1, int c2, float ratio) {
        float inv = 1f - ratio;
        int r = Math.round(Color.red(c1) * inv + Color.red(c2) * ratio);
        int g = Math.round(Color.green(c1) * inv + Color.green(c2) * ratio);
        int b = Math.round(Color.blue(c1) * inv + Color.blue(c2) * ratio);
        return Color.argb(255, r, g, b);
    }

    private static void spawnBubbleHeart(Activity activity, TouchState state,
                                         float startRawX, float startRawY, View likeBtn,
                                         boolean isLiking) {
        try {
            View rawDecor = activity.getWindow().getDecorView();
            if (!(rawDecor instanceof ViewGroup)) return;
            ViewGroup decor = (ViewGroup) rawDecor;

            StoryBubbleOverlayView ov = state.overlay.get();
            if (ov == null || ov.getParent() != decor) {
                ov = new StoryBubbleOverlayView(activity);
                decor.addView(ov, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT));
                state.overlay = new WeakReference<>(ov);
            }
            ov.bringToFront();

            int[] ovLoc = new int[2];
            ov.getLocationOnScreen(ovLoc);
            float sx = startRawX - ovLoc[0];
            float sy = startRawY - ovLoc[1];
            if (likeBtn != null) {
                try {
                    likeBtn.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                } catch (Throwable ignored) {}
            }
            ov.spawn(sx, sy, resolveColors(activity), !isLiking);
        } catch (Throwable ignored) {}
    }

    private static final class StoryBubbleOverlayView extends View {

        private static final int DROPLET_COUNT = 10;

        private static final class BubbleBurst {
            final float startX;
            final float startY;
            final float endY;
            final int[] colors;
            final boolean unlike;
            final float[] dropAngles = new float[DROPLET_COUNT];
            final float[] dropSpeeds = new float[DROPLET_COUNT];
            final float[] dropRadii = new float[DROPLET_COUNT];
            float progress;

            BubbleBurst(float startX, float startY, float endY, int[] colors, boolean unlike, float d) {
                this.startX = startX;
                this.startY = startY;
                this.endY = endY;
                this.colors = colors;
                this.unlike = unlike;
                for (int i = 0; i < DROPLET_COUNT; i++) {
                    float baseAngle = (float) ((Math.PI * 2.0 * i) / DROPLET_COUNT);
                    float jitter = ((i % 2 == 0) ? 0.14f : -0.14f);
                    dropAngles[i] = baseAngle + jitter;
                    dropSpeeds[i] = (46f + (i % 3) * 16f) * d;
                    dropRadii[i] = (3.2f + (i % 3) * 1.25f) * d;
                }
            }
        }

        private final float d;
        private final float heartSize;
        private final Paint heartPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fxPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path heartPath = new Path();
        private final Path leftHalfPath = new Path();
        private final Path rightHalfPath = new Path();
        private final List<BubbleBurst> active = new ArrayList<>(3);
        private final DecelerateInterpolator decel = new DecelerateInterpolator(1.7f);
        private final OvershootInterpolator pop = new OvershootInterpolator(2.2f);

        StoryBubbleOverlayView(Context context) {
            super(context);
            this.d = context.getResources().getDisplayMetrics().density;
            this.heartSize = 68f * d;
            setClickable(false);
            setFocusable(false);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);

            heartPaint.setStyle(Paint.Style.FILL);
            ringPaint.setStyle(Paint.Style.STROKE);
            fxPaint.setStyle(Paint.Style.FILL);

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

            // Left half with crisp jagged center crack seam
            leftHalfPath.reset();
            leftHalfPath.moveTo(0f, s * 0.84f);
            leftHalfPath.cubicTo(-s * 1.16f, s * 0.16f, -s * 1.18f, -s * 0.78f, -s * 0.52f, -s * 0.82f);
            leftHalfPath.cubicTo(-s * 0.22f, -s * 0.84f, -s * 0.04f, -s * 0.62f, 0f, -s * 0.44f);
            leftHalfPath.lineTo(-s * 0.11f, -s * 0.16f);
            leftHalfPath.lineTo(s * 0.09f, s * 0.08f);
            leftHalfPath.lineTo(-s * 0.10f, s * 0.38f);
            leftHalfPath.lineTo(s * 0.06f, s * 0.62f);
            leftHalfPath.close();

            // Right half matching the exact jagged crack seam
            rightHalfPath.reset();
            rightHalfPath.moveTo(0f, -s * 0.44f);
            rightHalfPath.cubicTo(s * 0.04f, -s * 0.62f, s * 0.22f, -s * 0.84f, s * 0.52f, -s * 0.82f);
            rightHalfPath.cubicTo(s * 1.18f, -s * 0.78f, s * 1.16f, s * 0.16f, 0f, s * 0.84f);
            rightHalfPath.lineTo(s * 0.06f, s * 0.62f);
            rightHalfPath.lineTo(-s * 0.10f, s * 0.38f);
            rightHalfPath.lineTo(s * 0.09f, s * 0.08f);
            rightHalfPath.lineTo(-s * 0.11f, -s * 0.16f);
            rightHalfPath.close();
        }

        void spawn(float startX, float startY, int[] colors, boolean unlike) {
            while (active.size() >= 3) {
                active.remove(0);
            }
            float vh = getHeight() > 0 ? getHeight() : getResources().getDisplayMetrics().heightPixels;
            float endY = vh * 0.50f;
            final BubbleBurst b = new BubbleBurst(startX, startY, endY, colors, unlike, d);
            active.add(b);

            ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(unlike ? 1220L : 1150L);
            anim.addUpdateListener(a -> {
                b.progress = (float) a.getAnimatedValue();
                invalidate();
            });
            anim.addListener(new AnimatorListenerAdapter() {
                @Override
                public void onAnimationEnd(Animator animation) {
                    active.remove(b);
                    invalidate();
                }
            });
            anim.start();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (active.isEmpty()) return;
            for (int i = 0; i < active.size(); i++) {
                BubbleBurst b = active.get(i);
                if (b.unlike) {
                    drawUnlikeReformAndSplit(canvas, b);
                } else {
                    drawBurst(canvas, b);
                }
            }
        }

        private void drawUnlikeReformAndSplit(Canvas canvas, BubbleBurst b) {
            float t = b.progress;
            int accent = b.colors[1];
            float cx = b.startX;
            float cy = b.endY;
            float baseR = heartSize * 0.48f;

            heartPaint.setShader(new LinearGradient(
                    -heartSize * 0.45f, -heartSize * 0.5f,
                    heartSize * 0.45f, heartSize * 0.5f,
                    b.colors,
                    new float[]{0f, 0.52f, 1f},
                    Shader.TileMode.CLAMP));

            if (t < 0.36f) {
                // Phase 1: reverse burst -> droplets & rings pull inward while the heart reforms.
                float p = t / 0.36f;
                float rev = 1f - decel.getInterpolation(p);

                // Contracting ripple ring
                float ringAlpha = Math.min(1f, p * 2.2f) * (0.25f + 0.75f * rev);
                ringPaint.setStrokeWidth(Math.max(0.8f * d, (3.0f * d) * (1f - rev * 0.65f)));
                ringPaint.setColor((accent & 0x00FFFFFF) | (Math.round(ringAlpha * 225f) << 24));
                canvas.drawCircle(cx, cy, baseR * (0.92f + 1.08f * rev), ringPaint);

                // Inner white contracting echo ring
                ringPaint.setStrokeWidth(Math.max(0.6f * d, (1.8f * d) * (1f - rev * 0.5f)));
                ringPaint.setColor(0x00FFFFFF | (Math.round(ringAlpha * 180f) << 24));
                canvas.drawCircle(cx, cy, baseR * (0.85f + 0.72f * rev), ringPaint);

                // Droplets converge back into the heart center
                float dropAlpha = Math.min(1f, p * 2.8f) * (1f - (float) Math.pow(p, 2.2));
                for (int k = 0; k < DROPLET_COUNT; k++) {
                    float dist = baseR * 0.68f + b.dropSpeeds[k] * rev;
                    float dx = (float) Math.cos(b.dropAngles[k]) * dist;
                    float dy = (float) Math.sin(b.dropAngles[k]) * dist;
                    float dr = b.dropRadii[k] * (0.45f + 0.55f * p);
                    int a = Math.round(dropAlpha * 240f);
                    fxPaint.setColor((k % 2 == 0)
                            ? ((accent & 0x00FFFFFF) | (a << 24))
                            : (0x00FFFFFF | (a << 24)));
                    canvas.drawCircle(cx + dx, cy + dy, dr, fxPaint);
                }

                // Heart reforms out of the burst
                float heartScale = 1.56f - 0.34f * decel.getInterpolation(p);
                float heartAlpha = Math.min(1f, p * 1.45f);
                heartPaint.setShadowLayer(10f * d * p, 0f, 4f * d, 0x3F000000);
                int saved = canvas.save();
                canvas.translate(cx, cy);
                canvas.scale(heartScale, heartScale);
                heartPaint.setAlpha(Math.round(heartAlpha * 255f));
                canvas.drawPath(heartPath, heartPaint);
                canvas.restoreToCount(saved);
            } else {
                // Phase 2 & 3: crack open along jagged seam, split into 2 pieces, rotate & fall gently.
                float sp = (t - 0.36f) / 0.64f;
                float sepL;
                float sepR;
                float dropL;
                float dropR;
                float rotL;
                float rotR;
                float scale;
                float alpha;

                if (sp < 0.20f) {
                    float cp = sp / 0.20f;
                    scale = 1.22f - 0.04f * cp;
                    sepL = 4.5f * d * cp;
                    sepR = 4.5f * d * cp;
                    dropL = 3f * d * cp;
                    dropR = 1.5f * d * cp;
                    rotL = -6f * cp;
                    rotR = 6f * cp;
                    alpha = 1f;
                } else {
                    float fp = (sp - 0.20f) / 0.80f;
                    float fallDist = Math.max(b.startY - cy, 180f * d);
                    float gravL = fp * fp * (0.90f + 0.10f * fp);
                    float gravR = fp * fp * (1.04f + 0.12f * fp);
                    scale = 1.18f - 0.32f * fp;
                    sepL = 4.5f * d + 46f * d * (float) Math.pow(fp, 0.75);
                    sepR = 4.5f * d + 34f * d * (float) Math.pow(fp, 0.78);
                    dropL = 3f * d + fallDist * gravL;
                    dropR = 1.5f * d + fallDist * gravR;
                    rotL = -6f - 48f * fp;
                    rotR = 6f + 54f * fp;
                    alpha = fp < 0.55f ? 1f : Math.max(0f, 1f - ((fp - 0.55f) / 0.45f));
                }

                heartPaint.setShadowLayer(10f * d, 0f, 4f * d, 0x3F000000);
                heartPaint.setAlpha(Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f));

                int sL = canvas.save();
                canvas.translate(cx - sepL, cy + dropL);
                canvas.rotate(rotL);
                canvas.scale(scale, scale);
                canvas.drawPath(leftHalfPath, heartPaint);
                canvas.restoreToCount(sL);

                int sR = canvas.save();
                canvas.translate(cx + sepR, cy + dropR);
                canvas.rotate(rotR);
                canvas.scale(scale, scale);
                canvas.drawPath(rightHalfPath, heartPaint);
                canvas.restoreToCount(sR);
            }
        }

        private void drawBurst(Canvas canvas, BubbleBurst b) {
            float t = b.progress;
            int accent = b.colors[1];
            float cx = b.startX;

            heartPaint.setShader(new LinearGradient(
                    -heartSize * 0.45f, -heartSize * 0.5f,
                    heartSize * 0.45f, heartSize * 0.5f,
                    b.colors,
                    new float[]{0f, 0.52f, 1f},
                    Shader.TileMode.CLAMP));

            if (t < 0.68f) {
                // Phase 1: fly straight vertically at the button's X position,
                // starting small and growing slowly until reaching vertical center.
                float p = t / 0.68f;
                float moveP = p * (1.22f - 0.22f * p); // gentle smooth climb
                float cy = b.startY + (b.endY - b.startY) * Math.min(1f, moveP);
                float scale = 0.28f + 0.94f * p;
                float alpha = Math.min(1f, p * 5.0f);

                heartPaint.setShadowLayer(10f * d * Math.min(1f, p * 1.4f), 0f, 4f * d, 0x3F000000);
                int saved = canvas.save();
                canvas.translate(cx, cy);
                canvas.scale(scale, scale);
                heartPaint.setAlpha(Math.round(alpha * 255f));
                canvas.drawPath(heartPath, heartPaint);
                canvas.restoreToCount(saved);
            } else {
                // Phase 2: the heart itself pops at vertical center with ripple rings & droplets.
                float p = (t - 0.68f) / 0.32f;
                float ep = decel.getInterpolation(p);
                float cy = b.endY;
                float baseR = heartSize * 0.48f;

                // Crisp expanding pop ring
                float ringAlpha = Math.max(0f, 1f - p);
                ringPaint.setStrokeWidth(Math.max(0.8f * d, (3.2f * d) * (1f - ep)));
                ringPaint.setColor((accent & 0x00FFFFFF) | (Math.round(ringAlpha * 230f) << 24));
                canvas.drawCircle(cx, cy, baseR * (0.95f + 1.05f * ep), ringPaint);

                // Subtle white inner echo ring
                float innerAlpha = Math.max(0f, 1f - p * 1.3f);
                if (innerAlpha > 0.01f) {
                    ringPaint.setStrokeWidth(Math.max(0.6f * d, (2.0f * d) * (1f - ep)));
                    ringPaint.setColor(0x00FFFFFF | (Math.round(innerAlpha * 210f) << 24));
                    canvas.drawCircle(cx, cy, baseR * (0.85f + 0.72f * ep), ringPaint);
                }

                // Radial popping burst droplets
                float dropAlpha = Math.max(0f, 1f - (float) Math.pow(p, 1.35));
                for (int k = 0; k < DROPLET_COUNT; k++) {
                    float dist = baseR * 0.68f + b.dropSpeeds[k] * ep;
                    float dx = (float) Math.cos(b.dropAngles[k]) * dist;
                    float dy = (float) Math.sin(b.dropAngles[k]) * dist;
                    float dr = b.dropRadii[k] * (1f - 0.55f * ep);
                    int a = Math.round(dropAlpha * 240f);
                    fxPaint.setColor((k % 2 == 0)
                            ? ((accent & 0x00FFFFFF) | (a << 24))
                            : (0x00FFFFFF | (a << 24)));
                    canvas.drawCircle(cx + dx, cy + dy, dr, fxPaint);
                }

                // Heart itself snaps bigger then bursts & fades away
                float heartScale = p < 0.28f
                        ? (1.22f + 0.34f * pop.getInterpolation(p / 0.28f))
                        : (1.56f + 0.26f * ((p - 0.28f) / 0.72f));
                float heartAlpha = p < 0.20f ? 1f : Math.max(0f, 1f - ((p - 0.20f) / 0.80f));
                heartPaint.clearShadowLayer();
                int saved = canvas.save();
                canvas.translate(cx, cy);
                canvas.scale(heartScale, heartScale);
                heartPaint.setAlpha(Math.round(heartAlpha * 255f));
                canvas.drawPath(heartPath, heartPaint);
                canvas.restoreToCount(saved);
            }
        }
    }

    private static final class StoryTouchCallback implements Window.Callback {
        private final Activity activity;
        private final TouchState state;
        private final Window.Callback orig;

        StoryTouchCallback(Activity activity, TouchState state, Window.Callback orig) {
            this.activity = activity;
            this.state = state;
            this.orig = orig;
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            if (event != null) {
                try {
                    onTouchPassThrough(activity, state, event);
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
