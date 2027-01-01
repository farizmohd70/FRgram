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
 * - Like: small heart (comment-heart size) rises straight vertically ~1 inch from the button,
 *   growing smoothly, then pops via the same hollow liquid crescent burst as StoryLikeAnimation.
 * - Unlike: reverses the hollow burst above the button to reform the small heart, then cracks
 *   and splits into 2 tiny halves that fall briefly near the button.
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
        }, 110L);
    }

    private static View findCommentLikeButtonAt(Activity activity, float rawX, float rawY) {
        try {
            View content = activity.findViewById(android.R.id.content);
            if (!(content instanceof ViewGroup)) return null;
            int[] loc = new int[2];
            float slop = 10f * activity.getResources().getDisplayMetrics().density;
            return findCommentLikeRecursive(activity, content, rawX, rawY, loc, slop, 0);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static View findCommentLikeRecursive(Activity activity, View v, float rawX, float rawY,
                                                 int[] loc, float slop, int depth) {
        if (depth > 40 || v == null || v.getVisibility() != View.VISIBLE) return null;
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
        int maxPx = Math.round(76f * d);
        if (v.getWidth() < minPx || v.getHeight() < minPx) return false;
        if (v.getWidth() > maxPx || v.getHeight() > maxPx) return false;

        int id = v.getId();
        if (id != View.NO_ID && id > 0) {
            try {
                String name = activity.getResources().getResourceEntryName(id).toLowerCase(Locale.US);
                if (name.contains("count") || name.contains("number") || name.contains("label")
                        || name.contains("reply") || name.contains("share") || name.contains("send")
                        || name.contains("composer")) {
                    return false;
                }
                // Match explicit comment like button IDs first (including Reel comments)
                if (name.contains("comment") && name.contains("like")) {
                    return true;
                }
                if (name.contains("story") || name.contains("clips")) {
                    return false;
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
        if (desc == null || desc.length() == 0 || desc.length() > 96) return false;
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
                || low.contains("like comment") || low.contains("unlike comment")
                || low.contains("liked comment")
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
        for (int up = 0; up < 36 && cur != null; up++) {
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
            if (v.getClass().getName().contains("ComponentHost")) {
                ensureLithoMethods(v.getClass());
                if (lithoGetDescs != null) {
                    Object res = lithoGetDescs.invoke(v);
                    if (res instanceof List<?>) {
                        List<?> list = (List<?>) res;
                        for (int i = 0; i < list.size(); i++) {
                            Object item = list.get(i);
                            if (item instanceof CharSequence && isLikedDesc((CharSequence) item)) {
                                return true;
                            }
                        }
                    }
                }
            }
            if (v instanceof ImageView) {
                Drawable dr = ((ImageView) v).getDrawable();
                if (dr != null && isColorFilterChromatic(dr.getColorFilter())) {
                    return true;
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    View ch = g.getChildAt(i);
                    if (ch != null && ch.getVisibility() == View.VISIBLE) {
                        if (isButtonInLikedState(ch)) return true;
                    }
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static boolean isColorFilterChromatic(android.graphics.ColorFilter cf) {
        if (cf == null) return false;
        try {
            Method getColor = cf.getClass().getMethod("getColor");
            Object val = getColor.invoke(cf);
            if (val instanceof Integer) {
                return isChromatic((Integer) val);
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static boolean isLikedDesc(CharSequence desc) {
        String low = desc.toString().trim().toLowerCase(Locale.US);
        return low.equals("liked") || low.equals("unlike") || low.contains("unlike comment")
                || low.contains("liked comment") || low.contains("remove like")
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

    private static View findCommentRowContainer(Activity activity, View likeBtn) {
        android.util.DisplayMetrics dm = activity.getResources().getDisplayMetrics();
        float d = dm.density;
        int minW = Math.round(dm.widthPixels * 0.65f);
        int minH = Math.round(34f * d);
        int maxH = Math.round(360f * d);

        View bestRow = null;
        View cur = likeBtn;
        for (int up = 0; up < 16 && cur != null; up++) {
            android.view.ViewParent parentObj = cur.getParent();
            if (!(parentObj instanceof View)) break;
            View parent = (View) parentObj;

            int id = cur.getId();
            if (id == android.R.id.content) break;

            String pClass = parent.getClass().getName();
            int pId = parent.getId();
            String pName = "";
            if (pId != View.NO_ID && pId > 0) {
                try {
                    pName = activity.getResources().getResourceEntryName(pId).toLowerCase(Locale.US);
                } catch (Throwable ignored) {}
            }

            int cw = cur.getWidth();
            int ch = cur.getHeight();
            if (cw >= minW && ch >= minH && ch <= maxH) {
                bestRow = cur;
                // Direct child of the comment RecyclerView/ListView is the exact single comment row.
                if (pClass.contains("RecyclerView") || pClass.contains("ListView")
                        || pName.contains("comment_list") || pName.contains("recycler_view")) {
                    return cur;
                }
            }

            // Never escape past the comment list or bottom sheet into other comments.
            if (pClass.contains("RecyclerView") || pClass.contains("ListView")
                    || pClass.contains("ScrollView")
                    || pName.contains("comment_list") || pName.contains("bottom_sheet")
                    || pName.contains("sheet_container")) {
                break;
            }
            cur = parent;
        }
        return bestRow;
    }

    private static final class PfpCandidate {
        float cx;
        float cy;
        float topY;
        int score;
    }

    private static void findBestPfpInRow(Activity activity, View v, View likeBtn,
                                         int rowLeft, int rowWidth, float likeLeft,
                                         float d, int[] loc, int depth, PfpCandidate best) {
        if (depth > 16 || v == null || v == likeBtn || v.getVisibility() != View.VISIBLE) return;
        int w = v.getWidth();
        int h = v.getHeight();
        if (w <= 0 || h <= 0) return;

        int minAvatar = Math.round(18f * d);
        int maxAvatar = Math.round(58f * d);
        if (w >= minAvatar && w <= maxAvatar && h >= minAvatar && h <= maxAvatar) {
            int diff = Math.abs(w - h);
            float maxDiff = Math.max(8f * d, Math.max(w, h) * 0.28f);
            if (diff <= maxDiff) {
                v.getLocationOnScreen(loc);
                float cx = loc[0] + w * 0.5f;
                float cy = loc[1] + h * 0.5f;
                if (cx < rowLeft + rowWidth * 0.42f && loc[0] + w < likeLeft) {
                    int score = 0;
                    int id = v.getId();
                    if (id != View.NO_ID && id > 0) {
                        try {
                            String name = activity.getResources().getResourceEntryName(id).toLowerCase(Locale.US);
                            if (name.contains("avatar") || name.contains("profile_pic")
                                    || name.contains("profile_image") || name.contains("pfp")
                                    || name.contains("row_comment_imageview") || name.contains("user_pic")) {
                                score += 10;
                            }
                            if (name.contains("badge") || name.contains("verified")
                                    || name.contains("like") || name.contains("heart")) {
                                score -= 20;
                            }
                        } catch (Throwable ignored) {}
                    }
                    String cn = v.getClass().getName();
                    if (cn.contains("CircularImageView") || cn.contains("Avatar")) {
                        score += 8;
                    } else if (v instanceof ImageView || cn.contains("IgImageView")) {
                        score += 5;
                    } else if (cn.contains("ComponentHost")) {
                        score += 2;
                    }
                    // Prefer clearly sized PFPs (~28–44dp) over tiny icons/badges
                    if (w >= Math.round(24f * d) && w <= Math.round(48f * d)) {
                        score += 4;
                    }
                    // Strongly prefer topmost view inside this comment row (author PFP, not attachments below)
                    float topY = loc[1];
                    boolean better = false;
                    if (score > best.score) {
                        better = true;
                    } else if (score == best.score && topY < best.topY - 2f * d) {
                        better = true;
                    }
                    if (score > 0 && better) {
                        best.score = score;
                        best.cx = cx;
                        best.cy = cy;
                        best.topY = topY;
                    }
                }
            }
        }

        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                findBestPfpInRow(activity, g.getChildAt(i), likeBtn, rowLeft, rowWidth,
                        likeLeft, d, loc, depth + 1, best);
            }
        }
    }

    private static float[] findCorrespondingCommentPfpRaw(Activity activity, View likeBtn,
                                                          float startRawX, float startRawY) {
        float d = activity.getResources().getDisplayMetrics().density;
        int[] loc = new int[2];
        likeBtn.getLocationOnScreen(loc);
        float likeLeft = loc[0];

        View row = findCommentRowContainer(activity, likeBtn);
        if (row != null) {
            row.getLocationOnScreen(loc);
            int rowLeft = loc[0];
            int rowTop = loc[1];
            int rowWidth = row.getWidth();

            PfpCandidate best = new PfpCandidate();
            best.score = 0;
            best.topY = Float.MAX_VALUE;
            findBestPfpInRow(activity, row, likeBtn, rowLeft, rowWidth, likeLeft, d, new int[2], 0, best);
            if (best.score > 0) {
                return new float[]{best.cx, best.cy};
            }

            // Geometric fallback strictly inside this exact comment row
            return new float[]{rowLeft + 29f * d, Math.min(rowTop + 26f * d, startRawY)};
        }

        // Last-resort fallback stays on the same comment's horizontal row
        return new float[]{Math.max(29f * d, startRawX * 0.12f), startRawY};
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
            float[] targetRaw = findCorrespondingCommentPfpRaw(activity, likeBtn, startRawX, startRawY);
            float burstX = targetRaw[0] - ovLoc[0];
            float burstY = targetRaw[1] - ovLoc[1];
            if (likeBtn != null) {
                try {
                    likeBtn.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                } catch (Throwable ignored) {}
            }
            ov.spawn(sx, sy, burstX, burstY, resolveColors(activity), !isLiking);
        } catch (Throwable ignored) {}
    }

    private static final class CommentHeartOverlayView extends View {

        private static final int HOLE_POINTS = 40;
        private static final int GAP_WEDGES = 12;

        private static final class Burst {
            final float startX;
            final float startY;
            final float burstX;
            final float burstY;
            final int[] colors;
            final boolean unlike;
            float progress;

            Burst(float startX, float startY, float burstX, float burstY, int[] colors, boolean unlike) {
                this.startX = startX;
                this.startY = startY;
                this.burstX = burstX;
                this.burstY = burstY;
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
        private final List<Burst> active = new ArrayList<>(4);
        private final DecelerateInterpolator decel = new DecelerateInterpolator(1.65f);

        CommentHeartOverlayView(Context context) {
            super(context);
            this.d = context.getResources().getDisplayMetrics().density;
            this.heartSize = 19f * d; // Comment-heart scale
            setClickable(false);
            setFocusable(false);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);

            heartPaint.setStyle(Paint.Style.FILL);
            cutPaint.setStyle(Paint.Style.FILL);
            cutPaint.setColor(0xFF000000);
            cutPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.DST_OUT));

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

        void spawn(float startX, float startY, float burstX, float burstY, int[] colors, boolean unlike) {
            while (active.size() >= 4) {
                active.remove(0);
            }
            final Burst b = new Burst(startX, startY, burstX, burstY, colors, unlike);
            active.add(b);

            ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(unlike ? 2320L : 2080L);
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
                heartPaint.setShader(new LinearGradient(
                        -heartSize * 0.45f, -heartSize * 0.5f,
                        heartSize * 0.45f, heartSize * 0.5f,
                        b.colors,
                        new float[]{0f, 0.52f, 1f},
                        Shader.TileMode.CLAMP));
                if (b.unlike) {
                    drawUnlikeReformAndSplit(canvas, b);
                } else {
                    drawLikeClimbAndBurst(canvas, b);
                }
            }
        }

        /**
         * Same heart-only hollow liquid burst as StoryLikeAnimation, scaled down for comments.
         */
        private void drawHollowHeart(Canvas canvas, float cx, float cy, float scale, float burstP, float alpha) {
            float s = heartSize * 0.5f;
            float pad = heartSize * Math.max(scale, 1.0f) * 1.25f;
            int layer = canvas.saveLayer(cx - pad, cy - pad, cx + pad, cy + pad, null);

            canvas.translate(cx, cy);
            canvas.scale(scale, scale);

            heartPaint.clearShadowLayer();
            heartPaint.setAlpha(Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f));
            canvas.drawPath(heartPath, heartPaint);

            if (burstP > 0.005f) {
                float ep = decel.getInterpolation(Math.min(1f, burstP));
                float holeR = s * (0.04f + 1.06f * ep);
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

                if (burstP > 0.36f) {
                    float gp = (burstP - 0.36f) / 0.64f;
                    float outerR = s * 1.45f;
                    float wedgeHalfSpan = (float) ((Math.PI / GAP_WEDGES) * Math.min(0.96f, 0.16f + 0.84f * gp));
                    for (int k = 0; k < GAP_WEDGES; k++) {
                        float base = (float) ((Math.PI * 2.0 * k) / GAP_WEDGES);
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

        private void drawLikeClimbAndBurst(Canvas canvas, Burst b) {
            float t = b.progress;

            if (t < 0.33f) {
                // Phase 1 (~690ms): fly gracefully across from the comment heart to the author's PFP middle
                float p = t / 0.33f;
                float moveP = Math.min(1f, p * (1.22f - 0.22f * p));
                float cx = b.startX + (b.burstX - b.startX) * moveP;
                float arcY = -(float) Math.sin(moveP * Math.PI) * 22f * d;
                float cy = b.startY + (b.burstY - b.startY) * moveP + arcY;
                float scale = 0.58f + 0.76f * p;
                float alpha = Math.min(1f, p * 4.5f);

                heartPaint.setShadowLayer(4f * d * Math.min(1f, p * 1.4f), 0f, 1.5f * d, 0x33000000);
                int saved = canvas.save();
                canvas.translate(cx, cy);
                canvas.scale(scale, scale);
                heartPaint.setAlpha(Math.round(alpha * 255f));
                canvas.drawPath(heartPath, heartPaint);
                canvas.restoreToCount(saved);
            } else if (t < 0.81f) {
                // Phase 2 (~1000ms): stay solid on the author's PFP middle for 1 second before bursting
                heartPaint.setShadowLayer(4f * d, 0f, 1.5f * d, 0x33000000);
                int saved = canvas.save();
                canvas.translate(b.burstX, b.burstY);
                canvas.scale(1.34f, 1.34f);
                heartPaint.setAlpha(255);
                canvas.drawPath(heartPath, heartPaint);
                canvas.restoreToCount(saved);
            } else {
                // Phase 3 (~390ms): hollow liquid burst straight out of the heart on the author's PFP middle
                float p = (t - 0.81f) / 0.19f;
                float scale = 1.34f + 0.16f * decel.getInterpolation(p);
                float alpha = p < 0.72f ? 1f : Math.max(0f, 1f - ((p - 0.72f) / 0.28f));
                drawHollowHeart(canvas, b.burstX, b.burstY, scale, p, alpha);
            }
        }

        private void drawUnlikeReformAndSplit(Canvas canvas, Burst b) {
            float t = b.progress;
            float cx = b.burstX;
            float cy = b.burstY;

            if (t < 0.16f) {
                // Phase 1 (~370ms): exact reverse hollow burst to reform the heart on the author's PFP middle
                float p = t / 0.16f;
                float burstP = 1f - p;
                float heartScale = 1.42f - 0.18f * decel.getInterpolation(p);
                float heartAlpha = Math.min(1f, 0.15f + p * 1.25f);
                drawHollowHeart(canvas, cx, cy, heartScale, burstP, heartAlpha);
            } else if (t < 0.59f) {
                // Phase 2 (~1000ms): stay solid on the author's PFP middle for 1 second before splitting
                heartPaint.setShadowLayer(4f * d, 0f, 1.5f * d, 0x33000000);
                int saved = canvas.save();
                canvas.translate(cx, cy);
                canvas.scale(1.24f, 1.24f);
                heartPaint.setAlpha(255);
                canvas.drawPath(heartPath, heartPaint);
                canvas.restoreToCount(saved);
            } else {
                // Phase 3 (~950ms): crack open & split into 2 halves, falling ALL the way to bottom of screen
                float sp = (t - 0.59f) / 0.41f;
                float viewH = Math.max(getHeight(), 640f * d);
                float fallDist = Math.max(viewH - cy + heartSize * 1.4f, viewH * 0.55f);
                float sepL;
                float sepR;
                float dropL;
                float dropR;
                float rotL;
                float rotR;
                float scale;
                float alpha;

                if (sp < 0.16f) {
                    float cp = sp / 0.16f;
                    scale = 1.24f - 0.04f * cp;
                    sepL = 2.8f * d * cp;
                    sepR = 2.8f * d * cp;
                    dropL = 2.0f * d * cp;
                    dropR = 1.2f * d * cp;
                    rotL = -6f * cp;
                    rotR = 6f * cp;
                    alpha = 1f;
                } else {
                    float fp = (sp - 0.16f) / 0.84f;
                    float gravL = fp * fp * (0.92f + 0.08f * fp);
                    float gravR = fp * fp * (1.06f + 0.10f * fp);
                    scale = 1.20f - 0.24f * fp;
                    sepL = 2.8f * d + 24f * d * (float) Math.pow(fp, 0.75);
                    sepR = 2.8f * d + 14f * d * (float) Math.pow(fp, 0.78);
                    dropL = 2.0f * d + fallDist * gravL;
                    dropR = 1.2f * d + fallDist * gravR;
                    rotL = -6f - 48f * fp;
                    rotR = 6f + 54f * fp;
                    alpha = fp < 0.68f ? 1f : Math.max(0f, 1f - ((fp - 0.68f) / 0.32f));
                }

                heartPaint.setShadowLayer(4f * d, 0f, 1.5f * d, 0x33000000);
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
