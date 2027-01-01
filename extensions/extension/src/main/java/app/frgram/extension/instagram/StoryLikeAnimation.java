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
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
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

        private static final int HOLE_POINTS = 40;
        private static final int GAP_WEDGES = 12;

        private static final class BubbleBurst {
            final float startX;
            final float startY;
            final float endY;
            final int[] colors;
            final boolean unlike;
            float progress;

            BubbleBurst(float startX, float startY, float endY, int[] colors, boolean unlike) {
                this.startX = startX;
                this.startY = startY;
                this.endY = endY;
                this.colors = colors;
                this.unlike = unlike;
            }
        }

        private final float d;
        private final float heartSize;
        private final Paint heartPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint cutPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path heartPath = new Path();
        private final Path leftHalfPath = new Path();
        private final Path rightHalfPath = new Path();
        private final Path cutPath = new Path();
        private final List<BubbleBurst> active = new ArrayList<>(3);
        private final DecelerateInterpolator decel = new DecelerateInterpolator(1.65f);

        StoryBubbleOverlayView(Context context) {
            super(context);
            this.d = context.getResources().getDisplayMetrics().density;
            this.heartSize = 70f * d;
            setClickable(false);
            setFocusable(false);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);

            heartPaint.setStyle(Paint.Style.FILL);
            cutPaint.setStyle(Paint.Style.FILL);
            cutPaint.setColor(0xFF000000);
            cutPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));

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
            final BubbleBurst b = new BubbleBurst(startX, startY, endY, colors, unlike);
            active.add(b);

            ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(unlike ? 1240L : 1140L);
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

        /**
         * Punches an organic expanding hollow cutout straight out of the heart itself
         * (no external particles or rings), creating a liquid crescent that breaks into
         * thinning rim fragments of the heart's own gradient material — matching the
         * bubble-burst motion graphic. Pass burstP from 1->0 to reform cleanly.
         */
        private void drawHollowHeart(Canvas canvas, float cx, float cy, float scale, float burstP, float alpha) {
            float s = heartSize * 0.5f;
            float pad = heartSize * Math.max(scale, 1.0f) * 1.15f;
            int layer = canvas.saveLayer(cx - pad, cy - pad, cx + pad, cy + pad, null);

            canvas.translate(cx, cy);
            canvas.scale(scale, scale);

            heartPaint.clearShadowLayer();
            heartPaint.setAlpha(Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f));
            canvas.drawPath(heartPath, heartPaint);

            // Expanding off-center organic hole (breaks right side thin first like a pin pop)
            if (burstP > 0.005f) {
                float ep = decel.getInterpolation(Math.min(1f, burstP));
                float holeR = s * (0.04f + 1.06f * ep);
                // Hole starts slightly right-of-center and drifts back to center as it opens
                float ox = s * 0.22f * (1f - ep * 0.72f);
                float oy = -s * 0.05f * (1f - ep * 0.65f);

                cutPath.reset();
                for (int i = 0; i <= HOLE_POINTS; i++) {
                    double ang = (Math.PI * 2.0 * i) / HOLE_POINTS;
                    float wave = 1f
                            + 0.09f * (float) Math.sin(ang * 3.0 + 0.6)
                            + 0.06f * (float) Math.cos(ang * 5.0 - 0.9)
                            + 0.04f * (float) Math.sin(ang * 7.0 + burstP * 2.4);
                    float rx = ox + (float) Math.cos(ang) * holeR * wave;
                    float ry = oy + (float) Math.sin(ang) * holeR * wave;
                    if (i == 0) {
                        cutPath.moveTo(rx, ry);
                    } else {
                        cutPath.lineTo(rx, ry);
                    }
                }
                cutPath.close();
                canvas.drawPath(cutPath, cutPaint);

                // Break the thinning rim apart into liquid beads strictly carved from the heart itself
                if (burstP > 0.36f) {
                    float gp = (burstP - 0.36f) / 0.64f;
                    float outerR = s * 1.45f;
                    float wedgeHalfSpan = (float) ((Math.PI / GAP_WEDGES) * Math.min(0.96f, 0.16f + 0.84f * gp));
                    for (int k = 0; k < GAP_WEDGES; k++) {
                        float base = (float) ((Math.PI * 2.0 * k) / GAP_WEDGES);
                        // Alternate slightly offset angular gaps for an organic liquid breakup
                        float jitter = (k % 3 == 0) ? 0.12f : ((k % 3 == 1) ? -0.10f : 0.04f);
                        float mid = base + jitter;
                        float span = wedgeHalfSpan * (0.72f + (k % 3) * 0.18f);
                        cutPath.reset();
                        cutPath.moveTo(0f, 0f);
                        cutPath.lineTo((float) Math.cos(mid - span) * outerR, (float) Math.sin(mid - span) * outerR);
                        cutPath.lineTo((float) Math.cos(mid) * outerR * 1.08f, (float) Math.sin(mid) * outerR * 1.08f);
                        cutPath.lineTo((float) Math.cos(mid + span) * outerR, (float) Math.sin(mid + span) * outerR);
                        cutPath.close();
                        canvas.drawPath(cutPath, cutPaint);
                    }
                }
            }

            canvas.restoreToCount(layer);
        }

        private void drawUnlikeReformAndSplit(Canvas canvas, BubbleBurst b) {
            float t = b.progress;
            float cx = b.startX;
            float cy = b.endY;

            heartPaint.setShader(new LinearGradient(
                    -heartSize * 0.45f, -heartSize * 0.5f,
                    heartSize * 0.45f, heartSize * 0.5f,
                    b.colors,
                    new float[]{0f, 0.52f, 1f},
                    Shader.TileMode.CLAMP));

            if (t < 0.36f) {
                // Phase 1: exact reverse hollow burst — thin heart fragments coalesce into liquid
                // crescent and close seamlessly back into a solid heart.
                float p = t / 0.36f;
                float burstP = 1f - p;
                float heartScale = 1.38f - 0.16f * decel.getInterpolation(p);
                float heartAlpha = Math.min(1f, 0.15f + p * 1.25f);
                drawHollowHeart(canvas, cx, cy, heartScale, burstP, heartAlpha);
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
            float cx = b.startX;

            heartPaint.setShader(new LinearGradient(
                    -heartSize * 0.45f, -heartSize * 0.5f,
                    heartSize * 0.45f, heartSize * 0.5f,
                    b.colors,
                    new float[]{0f, 0.52f, 1f},
                    Shader.TileMode.CLAMP));

            if (t < 0.64f) {
                // Phase 1: fly straight vertically at the button's X position,
                // starting small and growing slowly until reaching vertical center.
                float p = t / 0.64f;
                float moveP = p * (1.22f - 0.22f * p);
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
                // Phase 2: hollow liquid burst straight out of the heart itself (no external elements).
                float p = (t - 0.64f) / 0.36f;
                float scale = 1.22f + 0.16f * decel.getInterpolation(p);
                float alpha = p < 0.72f ? 1f : Math.max(0f, 1f - ((p - 0.72f) / 0.28f));
                drawHollowHeart(canvas, cx, b.endY, scale, p, alpha);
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
