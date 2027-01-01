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
 * Dedicated Comment-only like & unlike animation:
 * - Strictly triggers on Comment like buttons (never Feed, Reels, Stories, or DMs).
 * - Never consumes touch events and never modifies IosLikeAnimation or StoryLikeAnimation.
 * - Like: 5 tiny hearts (comment-heart size) bloom upward like a flower right above the button.
 * - Unlike: a tiny heart pulls back above the button, cracks into 2 pieces, and falls only a
 *   short distance right near the like button (never down to the bottom of the screen).
 */
public final class CommentLikeAnimation {

    private static final String PREFS_FILE = "frgram_settings";
    private static final String KEY_ENABLED = "comment_like_animation_enabled";

    private static final long TRIGGER_COOLDOWN_MS = 200L;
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
        WeakReference<CommentHeartOverlayView> overlay = new WeakReference<>(null);
    }

    private CommentLikeAnimation() {}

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
                    CommentHeartOverlayView ov = st.overlay.get();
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
            if (orig == null || orig instanceof CommentTouchCallback) return;
            w.setCallback(new CommentTouchCallback(activity, stateOf(activity), orig));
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

        final View likeBtn = findCommentLikeButtonAt(activity, x, y);
        if (likeBtn == null) return;
        if (!isInsideCommentSurface(activity, likeBtn)) return;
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
            spawnCommentHearts(activity, state, startRawX, startRawY, likeBtn, isLiking);
        }, 90L);
    }

    private static View findCommentLikeButtonAt(Activity activity, float rawX, float rawY) {
        try {
            View content = activity.findViewById(android.R.id.content);
            if (!(content instanceof ViewGroup)) return null;
            int[] loc = new int[2];
            float slop = 8f * activity.getResources().getDisplayMetrics().density;
            return findCommentLikeRecursive(activity, content, rawX, rawY, loc, slop, 0);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static View findCommentLikeRecursive(Activity activity, View v, float rawX, float rawY,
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
                View hit = findCommentLikeRecursive(activity, g.getChildAt(i), rawX, rawY, loc, slop, depth + 1);
                if (hit != null) return hit;
            }
        }
        if (isCommentLikeButtonCandidate(activity, v)) return v;
        return null;
    }

    private static boolean isCommentLikeButtonCandidate(Activity activity, View v) {
        float d = activity.getResources().getDisplayMetrics().density;
        int minPx = Math.round(12f * d);
        int maxPx = Math.round(54f * d);
        if (v.getWidth() < minPx || v.getHeight() < minPx) return false;
        if (v.getWidth() > maxPx || v.getHeight() > maxPx) return false;

        int id = v.getId();
        if (id != View.NO_ID && id > 0) {
            try {
                String name = activity.getResources().getResourceEntryName(id).toLowerCase(Locale.US);
                if (name.contains("count") || name.contains("number") || name.contains("label")
                        || name.contains("reply") || name.contains("share") || name.contains("send")
                        || name.contains("composer") || name.contains("story") || name.contains("clips")) {
                    return false;
                }
                if (name.contains("comment") && name.contains("like")) {
                    return true;
                }
                if (name.equals("like_button") || name.contains("like_button")) {
                    return isInsideCommentSurface(activity, v);
                }
            } catch (Throwable ignored) {}
        }

        boolean isLitho = v.getClass().getName().contains("ComponentHost");
        if (matchesCommentLikeDesc(v.getContentDescription())
                && (v instanceof ImageView || v.isClickable() || isLitho)) {
            return isInsideCommentSurface(activity, v);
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
                            if (item instanceof CharSequence && matchesCommentLikeDesc((CharSequence) item)) {
                                return isInsideCommentSurface(activity, v);
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }
        return false;
    }

    private static boolean matchesCommentLikeDesc(CharSequence desc) {
        if (desc == null || desc.length() == 0 || desc.length() > 48) return false;
        String low = desc.toString().trim().toLowerCase(Locale.US);
        if (low.contains("count") || low.contains("number") || low.startsWith("liked by")
                || low.equals("likes") || low.contains("reply") || low.contains("share")
                || low.contains("send") || low.contains("story")) {
            return false;
        }
        return low.equals("like") || low.equals("unlike") || low.equals("liked")
                || low.equals("like comment") || low.equals("unlike comment")
                || low.equals("liked comment") || low.equals("like button")
                || low.contains("remove like")
                || low.startsWith("like,") || low.startsWith("like ")
                || low.startsWith("liked,") || low.startsWith("liked ")
                || low.startsWith("liked:")
                || low.startsWith("unlike,") || low.startsWith("unlike ");
    }

    /**
     * Strictly verifies the tapped button lives inside a Comment row/sheet
     * (encountering "comment" before any Story, Reels, or DM container).
     */
    private static boolean isInsideCommentSurface(Activity activity, View v) {
        if (v == null) return false;
        View cur = v;
        for (int up = 0; up < 34 && cur != null; up++) {
            int id = cur.getId();
            if (id == android.R.id.content) break;
            if (id != View.NO_ID && id > 0) {
                try {
                    String name = activity.getResources().getResourceEntryName(id).toLowerCase(Locale.US);
                    if (name.contains("composer")) return false;
                    if (name.contains("comment")) return true;
                    if (name.contains("reel_viewer") || name.contains("story_viewer")
                            || name.contains("story_reply") || name.contains("clips_")
                            || name.contains("direct_") || name.contains("inbox")) {
                        return false;
                    }
                } catch (Throwable ignored) {}
            }
            String cn = cur.getClass().getName();
            if (cn.contains("Comment")) return true;
            if (cn.contains("ReelViewer") || cn.contains("StoryViewer")
                    || cn.contains("ClipsViewer") || cn.contains("Direct")) {
                return false;
            }
            android.view.ViewParent p = cur.getParent();
            cur = (p instanceof View) ? (View) p : null;
        }
        return false;
    }

    private static boolean isButtonInLikedState(View v) {
        if (v == null) return false;
        try {
            if (v.isSelected() || v.isActivated()) return true;
            CharSequence cd = v.getContentDescription();
            if (cd != null && isLikedDesc(cd)) return true;
            if (v instanceof ImageView) {
                Drawable dr = ((ImageView) v).getDrawable();
                if (dr != null && dr.getColorFilter() != null) return true;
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
        return low.equals("liked") || low.equals("unlike") || low.equals("unlike comment")
                || low.equals("liked comment") || low.contains("remove like")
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

    private static void spawnCommentHearts(Activity activity, TouchState state,
                                           float startRawX, float startRawY, View likeBtn,
                                           boolean isLiking) {
        try {
            View rawDecor = activity.getWindow().getDecorView();
            if (!(rawDecor instanceof ViewGroup)) return;
            ViewGroup decor = (ViewGroup) rawDecor;

            CommentHeartOverlayView ov = state.overlay.get();
            if (ov == null || ov.getParent() != decor) {
                ov = new CommentHeartOverlayView(activity);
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

    private static final class CommentHeartOverlayView extends View {

        // 5 tiny hearts arranged symmetrically like a blooming flower above the comment like button
        private static final float[] PETAL_DX_DP = {0f, -13f, 13f, -23f, 23f};
        private static final float[] PETAL_DY_DP = {-34f, -27f, -27f, -18f, -18f};
        private static final float[] PETAL_ROT_DEG = {0f, -18f, 18f, -34f, 34f};
        private static final float[] PETAL_DELAY = {0f, 0.05f, 0.05f, 0.11f, 0.11f};
        private static final float[] PETAL_SCALE = {1.05f, 0.90f, 0.90f, 0.78f, 0.78f};

        private static final class Burst {
            final float startX;
            final float startY;
            final int[] colors;
            final boolean unlike;
            float progress;

            Burst(float startX, float startY, int[] colors, boolean unlike) {
                this.startX = startX;
                this.startY = startY;
                this.colors = colors;
                this.unlike = unlike;
            }
        }

        private final float d;
        private final float heartSize;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path heartPath = new Path();
        private final Path leftHalfPath = new Path();
        private final Path rightHalfPath = new Path();
        private final List<Burst> active = new ArrayList<>(4);
        private final DecelerateInterpolator decel = new DecelerateInterpolator(1.8f);
        private final OvershootInterpolator pop = new OvershootInterpolator(2.0f);

        CommentHeartOverlayView(Context context) {
            super(context);
            this.d = context.getResources().getDisplayMetrics().density;
            this.heartSize = 14.5f * d; // Matches the tiny comment heart size
            setClickable(false);
            setFocusable(false);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            paint.setStyle(Paint.Style.FILL);
            buildPaths(heartSize);
        }

        private void buildPaths(float size) {
            float s = size * 0.5f;
            heartPath.reset();
            heartPath.moveTo(0f, s * 0.84f);
            heartPath.cubicTo(-s * 1.16f, s * 0.16f, -s * 1.18f, -s * 0.78f, -s * 0.52f, -s * 0.82f);
            heartPath.cubicTo(-s * 0.22f, -s * 0.84f, -s * 0.04f, -s * 0.62f, 0f, -s * 0.44f);
            heartPath.cubicTo(s * 0.04f, -s * 0.62f, s * 0.22f, -s * 0.84f, s * 0.52f, -s * 0.82f);
            heartPath.cubicTo(s * 1.18f, -s * 0.78f, s * 1.16f, s * 0.16f, 0f, s * 0.84f);
            heartPath.close();

            // Left half with jagged center crack seam
            leftHalfPath.reset();
            leftHalfPath.moveTo(0f, s * 0.84f);
            leftHalfPath.cubicTo(-s * 1.16f, s * 0.16f, -s * 1.18f, -s * 0.78f, -s * 0.52f, -s * 0.82f);
            leftHalfPath.cubicTo(-s * 0.22f, -s * 0.84f, -s * 0.04f, -s * 0.62f, 0f, -s * 0.44f);
            leftHalfPath.lineTo(-s * 0.12f, -s * 0.14f);
            leftHalfPath.lineTo(s * 0.10f, s * 0.10f);
            leftHalfPath.lineTo(-s * 0.11f, s * 0.40f);
            leftHalfPath.lineTo(s * 0.06f, s * 0.62f);
            leftHalfPath.close();

            // Right half matching exact jagged seam
            rightHalfPath.reset();
            rightHalfPath.moveTo(0f, -s * 0.44f);
            rightHalfPath.cubicTo(s * 0.04f, -s * 0.62f, s * 0.22f, -s * 0.84f, s * 0.52f, -s * 0.82f);
            rightHalfPath.cubicTo(s * 1.18f, -s * 0.78f, s * 1.16f, s * 0.16f, 0f, s * 0.84f);
            rightHalfPath.lineTo(s * 0.06f, s * 0.62f);
            rightHalfPath.lineTo(-s * 0.11f, s * 0.40f);
            rightHalfPath.lineTo(s * 0.10f, s * 0.10f);
            rightHalfPath.lineTo(-s * 0.12f, -s * 0.14f);
            rightHalfPath.close();
        }

        void spawn(float startX, float startY, int[] colors, boolean unlike) {
            while (active.size() >= 4) {
                active.remove(0);
            }
            final Burst b = new Burst(startX, startY, colors, unlike);
            active.add(b);

            ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(unlike ? 780L : 760L);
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
                Burst b = active.get(i);
                paint.setShader(new LinearGradient(
                        -heartSize * 0.5f, -heartSize * 0.5f,
                        heartSize * 0.5f, heartSize * 0.5f,
                        b.colors,
                        new float[]{0f, 0.52f, 1f},
                        Shader.TileMode.CLAMP));
                if (b.unlike) {
                    drawUnlikeSplitNearButton(canvas, b);
                } else {
                    drawFlowerBurst(canvas, b);
                }
            }
        }

        private void drawFlowerBurst(Canvas canvas, Burst b) {
            float t = b.progress;
            for (int i = 0; i < PETAL_DX_DP.length; i++) {
                float delay = PETAL_DELAY[i];
                if (t < delay) continue;
                float p = Math.min(1f, (t - delay) / (1f - delay));
                float ep = decel.getInterpolation(p);

                float px = b.startX + PETAL_DX_DP[i] * d * ep;
                float py = b.startY + PETAL_DY_DP[i] * d * ep;
                float rot = PETAL_ROT_DEG[i] * ep;

                float scale;
                if (p < 0.30f) {
                    scale = Math.max(0.15f, pop.getInterpolation(p / 0.30f)) * PETAL_SCALE[i];
                } else {
                    scale = (1.0f - 0.22f * ((p - 0.30f) / 0.70f)) * PETAL_SCALE[i];
                }
                float alpha = p < 0.45f ? 1f : Math.max(0f, 1f - ((p - 0.45f) / 0.55f));

                int saved = canvas.save();
                canvas.translate(px, py);
                canvas.rotate(rot);
                canvas.scale(scale, scale);
                paint.setAlpha(Math.round(alpha * 255f));
                canvas.drawPath(heartPath, paint);
                canvas.restoreToCount(saved);
            }
        }

        private void drawUnlikeSplitNearButton(Canvas canvas, Burst b) {
            float t = b.progress;
            float cx = b.startX;
            float baseY = b.startY - 12f * d;

            if (t < 0.28f) {
                // Phase 1: tiny heart comes back right above the comment like button
                float p = t / 0.28f;
                float ep = decel.getInterpolation(p);
                float py = (b.startY - 26f * d) + 14f * d * ep;
                float scale = 0.55f + 0.58f * ep;
                float alpha = Math.min(1f, p * 2.2f);
                int saved = canvas.save();
                canvas.translate(cx, py);
                canvas.scale(scale, scale);
                paint.setAlpha(Math.round(alpha * 255f));
                canvas.drawPath(heartPath, paint);
                canvas.restoreToCount(saved);
            } else {
                // Phase 2 & 3: crack open & split into 2 tiny halves falling ONLY near the button
                float sp = (t - 0.28f) / 0.72f;
                float sepL;
                float sepR;
                float dropL;
                float dropR;
                float rotL;
                float rotR;
                float scale;
                float alpha;

                if (sp < 0.22f) {
                    float cp = sp / 0.22f;
                    scale = 1.13f - 0.05f * cp;
                    sepL = 2.4f * d * cp;
                    sepR = 2.4f * d * cp;
                    dropL = 1.5f * d * cp;
                    dropR = 1.0f * d * cp;
                    rotL = -6f * cp;
                    rotR = 6f * cp;
                    alpha = 1f;
                } else {
                    float fp = (sp - 0.22f) / 0.78f;
                    float grav = fp * fp;
                    scale = 1.08f - 0.28f * fp;
                    sepL = 2.4f * d + 10.5f * d * fp;
                    sepR = 2.4f * d + 9.0f * d * fp;
                    // Short fall (~22dp total) so it stays strictly near the comment like button
                    dropL = 1.5f * d + 22f * d * grav;
                    dropR = 1.0f * d + 19f * d * grav;
                    rotL = -6f - 32f * fp;
                    rotR = 6f + 36f * fp;
                    alpha = fp < 0.42f ? 1f : Math.max(0f, 1f - ((fp - 0.42f) / 0.58f));
                }

                paint.setAlpha(Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f));

                int sL = canvas.save();
                canvas.translate(cx - sepL, baseY + dropL);
                canvas.rotate(rotL);
                canvas.scale(scale, scale);
                canvas.drawPath(leftHalfPath, paint);
                canvas.restoreToCount(sL);

                int sR = canvas.save();
                canvas.translate(cx + sepR, baseY + dropR);
                canvas.rotate(rotR);
                canvas.scale(scale, scale);
                canvas.drawPath(rightHalfPath, paint);
                canvas.restoreToCount(sR);
            }
        }
    }

    private static final class CommentTouchCallback implements Window.Callback {
        private final Activity activity;
        private final TouchState state;
        private final Window.Callback orig;

        CommentTouchCallback(Activity activity, TouchState state, Window.Callback orig) {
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
