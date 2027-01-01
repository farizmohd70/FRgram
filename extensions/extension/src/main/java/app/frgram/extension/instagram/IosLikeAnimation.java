package app.frgram.extension.instagram;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.os.Build;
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
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Authentic iOS-style Instagram like animation:
 * - Suppresses Instagram's stock LikeActionView and HushGram's heart animation while active.
 * - Follows HushGram's live accent color (or user-selected custom single/gradient preset).
 * - Double-tap pops a tilted spring heart at the exact tap spot, holds briefly, then flies
 *   smoothly all the way up off the top of the screen and fades away like iOS Instagram.
 * - Single-tap on a Like button triggers a snappy iOS spring bounce + crisp haptic tick.
 *
 * Zero OnPreDrawListener / scroll overhead — runs strictly on user tap events.
 */
public final class IosLikeAnimation {

    private static final String PREFS_FILE = "frgram_settings";
    private static final String KEY_ENABLED = "ios_like_animation_enabled";
    private static final String KEY_COLOR_MODE = "ios_like_color_mode";
    private static final String KEY_SINGLE_PRESET = "ios_like_single_preset";
    private static final String KEY_GRADIENT_PRESET = "ios_like_gradient_preset";

    private static final String LIKE_ACTION_CLASS = "com.instagram.ui.mediaactions.LikeActionView";
    private static final String HUSHGRAM_SETTINGS_CLASS = "app.hushgram.extension.instagram.settings.Settings";

    public static final int MODE_HUSH_GRADIENT = 0;
    public static final int MODE_HUSH_SINGLE = 1;
    public static final int MODE_CUSTOM_GRADIENT = 2;
    public static final int MODE_CUSTOM_SINGLE = 3;

    public static final String[] COLOR_MODE_LABELS = {
            "HushGram (Gradient)",
            "HushGram (Single)",
            "Custom Gradient",
            "Custom Single"
    };

    public static final String[] SINGLE_COLOR_LABELS = {
            "iOS Red",
            "Hot Pink",
            "Cyan",
            "Purple",
            "Emerald",
            "Gold"
    };

    public static final int[] SINGLE_COLORS = {
            0xFFFF3040,
            0xFFFF2E63,
            0xFF22D3EE,
            0xFFA855F7,
            0xFF10B981,
            0xFFFBBF24
    };

    public static final String[] GRADIENT_LABELS = {
            "iOS Coral → Pink → Magenta",
            "Cyan → Blue",
            "Sunset (Amber → Rose)",
            "Violet → Pink",
            "Emerald → Cyan",
            "Gold → Orange"
    };

    public static final int[][] GRADIENT_COLORS = {
            {0xFFFF5E5B, 0xFFFF2E63, 0xFFD62976},
            {0xFF67E8F9, 0xFF22D3EE, 0xFF3B82F6},
            {0xFFFDE047, 0xFFFB7185, 0xFFE11D48},
            {0xFFC084FC, 0xFF8B5CF6, 0xFFEC4899},
            {0xFF34D399, 0xFF10B981, 0xFF06B6D4},
            {0xFFFEF08A, 0xFFF59E0B, 0xFFF97316}
    };

    private static final long DOUBLE_TAP_MAX_MS = 380L;
    private static final long DOUBLE_TAP_MIN_MS = 20L;
    private static final long COMBO_WINDOW_MS = 950L;
    private static final long LIKE_BTN_COOLDOWN_MS = 140L;
    private static final float MAX_TAP_MOVE_DP = 36f;
    private static final long SUPPRESS_MS = 1400L;

    private static final int KIND_LIKE_BTN = 1;
    private static final int KIND_COMBO = 2;
    private static final int KIND_BROKEN = 3;

    private static volatile boolean patchInstalled;
    private static volatile boolean callbacksInstalled;
    private static volatile Context appContext;
    private static volatile Boolean cachedEnabled;
    private static volatile Integer cachedMode;
    private static volatile Integer cachedSingleIdx;
    private static volatile Integer cachedGradIdx;
    private static int tiltSign = 1;

    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static final WeakHashMap<Activity, TouchState> states = new WeakHashMap<>();
    private static final WeakHashMap<View, SuppressedHeartState> suppressedHearts = new WeakHashMap<>();
    private static final List<WeakReference<View>> activeSuppressedList = new ArrayList<>(4);
    private static final List<View> suppressScanBuf = new ArrayList<>(4);
    private static WeakReference<Activity> suppressActivityRef = new WeakReference<>(null);
    private static android.view.ViewTreeObserver.OnPreDrawListener suppressPreDrawListener;
    private static long suppressUntilMs;
    private static Runnable restoreSuppressTask;
    private static Runnable pendingButtonTask;

    private static final class SuppressedHeartState {
        final int origVisibility;
        final float origAlpha;
        final float origScaleX;
        final float origScaleY;
        final int origImageAlpha;
        final boolean isImageView;

        SuppressedHeartState(View v) {
            this.origVisibility = v.getVisibility();
            this.origAlpha = v.getAlpha();
            this.origScaleX = v.getScaleX();
            this.origScaleY = v.getScaleY();
            if (v instanceof ImageView) {
                this.isImageView = true;
                this.origImageAlpha = ((ImageView) v).getImageAlpha();
            } else {
                this.isImageView = false;
                this.origImageAlpha = 255;
            }
        }

        void restore(View v) {
            if (v == null) return;
            try {
                boolean wasIdle = origVisibility != View.VISIBLE
                        || origAlpha <= 0.05f
                        || origScaleX <= 0.05f
                        || origScaleY <= 0.05f;
                v.setVisibility(origVisibility);
                if (wasIdle) {
                    v.setAlpha(origAlpha);
                    v.setScaleX(origScaleX);
                    v.setScaleY(origScaleY);
                    if (isImageView && v instanceof ImageView) {
                        ((ImageView) v).setImageAlpha(origImageAlpha);
                    }
                } else {
                    // Caught mid-animation: leave at hidden idle state so it never flashes back.
                    v.setAlpha(0f);
                    v.setScaleX(0f);
                    v.setScaleY(0f);
                    if (isImageView && v instanceof ImageView) {
                        ((ImageView) v).setImageAlpha(255);
                    }
                }
            } catch (Throwable ignored) {}
        }
    }

    private static boolean hushAccentResolved;
    private static Field hushAccentField;
    private static Method hushAccentGetMethod;

    private static final class TouchState {
        float downX;
        float downY;
        long downTimeMs;
        float lastTapX;
        float lastTapY;
        long lastTapTimeMs;
        long lastBurstTapTimeMs;
        long lastLikeBtnTapMs;
        long lastProcessedUpEventTime;
        int comboCount;
        boolean consumingComboGesture;
        boolean dispatchingSynthetic;
        MotionEvent heldDownEvent;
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

    private static SharedPreferences prefs(Context context) {
        Context c = context != null ? context : appContext;
        return c == null ? null : c.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE);
    }

    /** Used by injected Drawable.draw(Canvas) hooks to blank Instagram's default heart when iOS animation is active. */
    public static boolean shouldBlankDefaultHeart() {
        return patchInstalled && isEnabled(appContext);
    }

    public static boolean isEnabled(Context context) {
        Boolean cached = cachedEnabled;
        if (cached != null) return cached;
        SharedPreferences p = prefs(context);
        if (p == null) return true;
        boolean val = p.getBoolean(KEY_ENABLED, true);
        cachedEnabled = val;
        return val;
    }

    public static void setEnabled(Context context, boolean enabled) {
        cachedEnabled = enabled;
        SharedPreferences p = prefs(context);
        if (p != null) {
            p.edit().putBoolean(KEY_ENABLED, enabled).apply();
        }
        if (!enabled) {
            restoreSuppressedHearts();
        }
    }

    public static int getColorMode(Context context) {
        Integer cached = cachedMode;
        if (cached != null) return clamp(cached, COLOR_MODE_LABELS.length);
        SharedPreferences p = prefs(context);
        int val = p == null ? MODE_HUSH_GRADIENT : clamp(p.getInt(KEY_COLOR_MODE, MODE_HUSH_GRADIENT), COLOR_MODE_LABELS.length);
        cachedMode = val;
        return val;
    }

    public static void setColorMode(Context context, int mode) {
        int val = clamp(mode, COLOR_MODE_LABELS.length);
        cachedMode = val;
        SharedPreferences p = prefs(context);
        if (p != null) {
            p.edit().putInt(KEY_COLOR_MODE, val).apply();
        }
    }

    public static int getSinglePreset(Context context) {
        Integer cached = cachedSingleIdx;
        if (cached != null) return clamp(cached, SINGLE_COLORS.length);
        SharedPreferences p = prefs(context);
        int val = p == null ? 0 : clamp(p.getInt(KEY_SINGLE_PRESET, 0), SINGLE_COLORS.length);
        cachedSingleIdx = val;
        return val;
    }

    public static void setSinglePreset(Context context, int idx) {
        int val = clamp(idx, SINGLE_COLORS.length);
        cachedSingleIdx = val;
        SharedPreferences p = prefs(context);
        if (p != null) {
            p.edit().putInt(KEY_SINGLE_PRESET, val).apply();
        }
    }

    public static int getGradientPreset(Context context) {
        Integer cached = cachedGradIdx;
        if (cached != null) return clamp(cached, GRADIENT_COLORS.length);
        SharedPreferences p = prefs(context);
        int val = p == null ? 0 : clamp(p.getInt(KEY_GRADIENT_PRESET, 0), GRADIENT_COLORS.length);
        cachedGradIdx = val;
        return val;
    }

    public static void setGradientPreset(Context context, int idx) {
        int val = clamp(idx, GRADIENT_COLORS.length);
        cachedGradIdx = val;
        SharedPreferences p = prefs(context);
        if (p != null) {
            p.edit().putInt(KEY_GRADIENT_PRESET, val).apply();
        }
    }

    private static int clamp(int idx, int len) {
        if (idx < 0) return 0;
        if (idx >= len) return len - 1;
        return idx;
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
        } catch (Throwable ignored) {}
    }

    private static void clearHeldDown(TouchState state) {
        if (state.heldDownEvent != null) {
            try { state.heldDownEvent.recycle(); } catch (Throwable ignored) {}
            state.heldDownEvent = null;
        }
        state.consumingComboGesture = false;
    }

    private static void flushHeldDown(TouchState state, Window.Callback orig) {
        MotionEvent held = state.heldDownEvent;
        state.heldDownEvent = null;
        state.consumingComboGesture = false;
        if (held != null && orig != null) {
            state.dispatchingSynthetic = true;
            try {
                orig.dispatchTouchEvent(held);
            } catch (Throwable ignored) {
            } finally {
                state.dispatchingSynthetic = false;
                try { held.recycle(); } catch (Throwable ignored) {}
            }
        }
    }

    private static void sendCancelToOrig(TouchState state, Window.Callback orig, MotionEvent source) {
        if (orig == null || source == null) return;
        MotionEvent cancel = MotionEvent.obtain(source);
        cancel.setAction(MotionEvent.ACTION_CANCEL);
        state.dispatchingSynthetic = true;
        try {
            orig.dispatchTouchEvent(cancel);
        } catch (Throwable ignored) {
        } finally {
            state.dispatchingSynthetic = false;
            try { cancel.recycle(); } catch (Throwable ignored) {}
        }
    }

    private static boolean onTouch(Activity activity, TouchState state, MotionEvent ev, Window.Callback orig) {
        if (state.dispatchingSynthetic) return false;
        if (!patchInstalled || !isEnabled(activity) || activity == null
                || activity.isFinishing() || activity.isDestroyed()) {
            clearHeldDown(state);
            return false;
        }
        int action = ev.getActionMasked();
        float x = ev.getRawX();
        float y = ev.getRawY();
        long now = SystemClock.uptimeMillis();
        float d = activity.getResources().getDisplayMetrics().density;

        if (action == MotionEvent.ACTION_CANCEL) {
            if (state.consumingComboGesture) {
                clearHeldDown(state);
                return true;
            }
            return false;
        }

        if (action == MotionEvent.ACTION_DOWN) {
            clearHeldDown(state);
            state.downX = x;
            state.downY = y;
            state.downTimeMs = now;

            // During an active continuous double-tap combo on Feed/Reels media, hold ACTION_DOWN
            // so Instagram cannot trigger pause/play, mute/unmute, or navigation on rapid taps.
            // Never intercept HushGram double-tap skip zones.
            long sinceBurst = now - state.lastBurstTapTimeMs;
            boolean inComboWindow = state.lastBurstTapTimeMs > 0L
                    && sinceBurst >= 0L
                    && sinceBurst <= COMBO_WINDOW_MS;
            if (inComboWindow && findLikeButtonAt(activity, x, y) == null
                    && isTapOnMedia(activity, x, y)
                    && !isInsideHushSkipZone(activity, x, y)) {
                ViewGroup decor = activity.getWindow().getDecorView() instanceof ViewGroup
                        ? (ViewGroup) activity.getWindow().getDecorView() : null;
                if (decor != null && decor.getWidth() > 0 && decor.getHeight() > 0) {
                    int w = decor.getWidth();
                    int h = decor.getHeight();
                    if (y >= h * 0.08f && y <= h * 0.92f && x >= w * 0.06f && x <= w * 0.94f) {
                        state.heldDownEvent = MotionEvent.obtain(ev);
                        state.consumingComboGesture = true;
                        return true;
                    }
                }
            }
            return false;
        }

        if (action == MotionEvent.ACTION_MOVE) {
            if (state.consumingComboGesture) {
                float slop = Math.max(ViewConfiguration.get(activity).getScaledTouchSlop(), 16f * d);
                float dx = x - state.downX;
                float dy = y - state.downY;
                if (dx * dx + dy * dy > slop * slop) {
                    // User started scrolling/swiping instead of tapping: hand control back seamlessly.
                    flushHeldDown(state, orig);
                    return false;
                }
                return true;
            }
            return false;
        }

        if (action != MotionEvent.ACTION_UP) return false;

        boolean wasConsumingCombo = state.consumingComboGesture;
        if (wasConsumingCombo) {
            clearHeldDown(state);
        }

        // Prevent duplicate ACTION_UP processing if Window.Callback is re-entered.
        long eventTime = ev.getEventTime();
        if (eventTime != 0L && eventTime == state.lastProcessedUpEventTime) {
            return wasConsumingCombo;
        }
        state.lastProcessedUpEventTime = eventTime;

        float moveLimit = Math.max(ViewConfiguration.get(activity).getScaledTouchSlop(), MAX_TAP_MOVE_DP * d);
        float dxDown = x - state.downX;
        float dyDown = y - state.downY;
        if (dxDown * dxDown + dyDown * dyDown > moveLimit * moveLimit) {
            return wasConsumingCombo;
        }
        if (now - state.downTimeMs > 300L) {
            return wasConsumingCombo;
        }

        // Single tap on a Like button -> bounce + play exactly ONE heart (like) or broken heart (unlike).
        // Strictly posts & Reels only (never comments, stories, DMs, sheets, etc.).
        final View likeBtn = findLikeButtonAt(activity, x, y);
        if (likeBtn != null) {
            if (isCommentLikeButton(activity, likeBtn) || isInsideBlockedSurface(activity, likeBtn)) {
                return false;
            }
            // Deduplicate rapid/overlapping taps on the same Like button.
            if (now - state.lastLikeBtnTapMs < LIKE_BTN_COOLDOWN_MS) {
                return false;
            }
            state.lastLikeBtnTapMs = now;
            state.lastTapTimeMs = 0L;
            state.comboCount = 0;
            state.lastBurstTapTimeMs = 0L;

            bounceLikeButton(likeBtn);

            final float tapX = x;
            final float tapY = y;
            final boolean wasLiked = isLikeButtonInLikedState(activity, likeBtn);
            final ViewGroup decor = activity.getWindow().getDecorView() instanceof ViewGroup
                    ? (ViewGroup) activity.getWindow().getDecorView() : null;
            if (decor != null && decor.getWidth() > 0 && decor.getHeight() > 0) {
                final View anchorMedia = findMediaViewForLikeButton(activity, likeBtn);
                final float[] fallbackCenter = computeMediaCenter(anchorMedia, likeBtn, decor);
                suppressStockAndHushHearts(activity, decor);

                // Cancel any previously queued button animation so only ONE heart ever fires.
                if (pendingButtonTask != null) {
                    mainHandler.removeCallbacks(pendingButtonTask);
                }
                pendingButtonTask = () -> {
                    pendingButtonTask = null;
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    View liveBtn = (likeBtn.isAttachedToWindow() && likeBtn.isShown())
                            ? likeBtn : findLikeButtonAt(activity, tapX, tapY);
                    View refBtn = liveBtn != null ? liveBtn : likeBtn;
                    View liveAnchor = (anchorMedia != null && anchorMedia.isAttachedToWindow()
                            && anchorMedia.getWidth() > 0 && anchorMedia.getHeight() > 0)
                            ? anchorMedia : findMediaViewForLikeButton(activity, refBtn);
                    float[] center = (liveAnchor != null && liveAnchor.isAttachedToWindow()
                            && liveAnchor.getWidth() > 0 && liveAnchor.getHeight() > 0)
                            ? computeMediaCenter(liveAnchor, refBtn, decor) : fallbackCenter;
                    boolean nowLiked = isLikeButtonInLikedState(activity, refBtn);
                    boolean isUnlike = (wasLiked != nowLiked) ? !nowLiked : wasLiked;
                    if (isUnlike) {
                        spawnBrokenHeart(activity, state, center[0], center[1], liveAnchor);
                    } else {
                        spawnIosHeart(activity, state, center[0], center[1], 0, KIND_LIKE_BTN, liveAnchor);
                    }
                };
                mainHandler.postDelayed(pendingButtonTask, 95L);
            }
            return false;
        }

        // Double-tap or rapid continuous-tap combo detection strictly on post/Reel media.
        long sinceBurst = now - state.lastBurstTapTimeMs;
        boolean inCombo = state.lastBurstTapTimeMs > 0L
                && sinceBurst >= DOUBLE_TAP_MIN_MS
                && sinceBurst <= COMBO_WINDOW_MS;
        long dt = now - state.lastTapTimeMs;
        float dxPrev = x - state.lastTapX;
        float dyPrev = y - state.lastTapY;
        float dtRadius = 80f * d;
        boolean isDoubleTap = dt >= DOUBLE_TAP_MIN_MS && dt <= DOUBLE_TAP_MAX_MS
                && (dxPrev * dxPrev + dyPrev * dyPrev) <= dtRadius * dtRadius;

        if (inCombo || isDoubleTap) {
            state.lastTapTimeMs = 0L;
            // Give HushGram double-tap skip (left/right thirds on Feed videos and Reels) priority:
            // never spawn a heart, never suppress, and never cancel/consume skip gestures.
            if (isInsideHushSkipZone(activity, x, y)) {
                state.comboCount = 0;
                state.lastBurstTapTimeMs = 0L;
                return false;
            }
            ViewGroup decor = activity.getWindow().getDecorView() instanceof ViewGroup
                    ? (ViewGroup) activity.getWindow().getDecorView() : null;
            if (decor == null) return wasConsumingCombo;
            int w = decor.getWidth();
            int h = decor.getHeight();
            if (w <= 0 || h <= 0) return wasConsumingCombo;

            if (y < h * 0.08f || y > h * 0.92f || x < w * 0.06f || x > w * 0.94f) {
                return wasConsumingCombo;
            }
            if (!isTapOnMedia(activity, x, y)) return wasConsumingCombo;

            if (inCombo) {
                state.comboCount = Math.min(state.comboCount + 1, 12);
            } else {
                state.comboCount = 0;
            }
            state.lastBurstTapTimeMs = now;
            state.lastTapX = x;
            state.lastTapY = y;

            // Cancel any queued button animation so double-tap & button never collide.
            if (pendingButtonTask != null) {
                mainHandler.removeCallbacks(pendingButtonTask);
                pendingButtonTask = null;
            }

            // Block Instagram's conflicting single-tap actions (pause/play, mute/unmute, navigation)
            // during double-tap and continuous combo tapping.
            if (!wasConsumingCombo) {
                sendCancelToOrig(state, orig, ev);
            }

            // Immediately suppress Instagram's & HushGram's heart animations before spawning ours.
            suppressStockAndHushHearts(activity, decor);
            spawnIosHeart(activity, state, x, y, state.comboCount, KIND_COMBO, null);
            return true;
        } else {
            // Only reset combo state once outside the combo window.
            if (sinceBurst > COMBO_WINDOW_MS) {
                state.comboCount = 0;
                state.lastBurstTapTimeMs = 0L;
            }
            state.lastTapX = x;
            state.lastTapY = y;
            state.lastTapTimeMs = now;
            return wasConsumingCombo;
        }
    }

    private static boolean isInsideBlockedSurface(Activity activity, View v) {
        if (v == null) return true;
        View cur = v;
        for (int up = 0; up < 32 && cur != null; up++) {
            int id = cur.getId();
            if (id == android.R.id.content) break;
            if (id != View.NO_ID && id > 0) {
                try {
                    String name = activity.getResources().getResourceEntryName(id).toLowerCase(Locale.US);
                    if (name.contains("bottom_sheet")
                            || name.contains("comment")
                            || name.contains("reel_viewer")
                            || name.contains("story")
                            || name.contains("direct_")
                            || name.contains("inbox")
                            || name.contains("thread")
                            || name.contains("composer")
                            || name.contains("dialog")) {
                        return true;
                    }
                } catch (Throwable ignored) {}
            }
            String cn = cur.getClass().getName();
            if (cn.contains("ReelViewer") || cn.contains("Story")
                    || cn.contains("Comment") || cn.contains("Direct")
                    || cn.contains("BottomSheet") || cn.contains("Dialog")) {
                return true;
            }
            android.view.ViewParent p = cur.getParent();
            cur = (p instanceof View) ? (View) p : null;
        }
        return false;
    }

    private static boolean lithoLikeMethodsResolved;
    private static Method lithoGetContentDescriptions;
    private static Method lithoGetDrawables;
    private static android.graphics.Bitmap heartProbeBitmap;
    private static Canvas heartProbeCanvas;

    private static boolean isLikeButtonInLikedState(Activity activity, View v) {
        if (v == null) return false;
        if (isLikeSubtreeLiked(v, 0)) return true;

        // On Reels, selected/contentDescription may live on a right-rail button column wrapper
        // that includes the heart icon AND its like count label (taller than 92dp).
        float d = activity != null ? activity.getResources().getDisplayMetrics().density : 2.5f;
        int maxParentW = Math.round(110f * d);
        int maxParentH = Math.round(150f * d);
        android.view.ViewParent p = v.getParent();
        for (int up = 0; up < 3 && p instanceof ViewGroup; up++, p = p.getParent()) {
            ViewGroup g = (ViewGroup) p;
            if (g.getWidth() > maxParentW || g.getHeight() > maxParentH) break;
            if (g.isSelected() || g.isActivated()) return true;
            if (isLikedDescription(g.getContentDescription())) return true;
            if (isAccessibilityLiked(g)) return true;
            if (isLithoComponentLiked(g)) return true;
        }

        // Definitive fallback: render the actual heart button into a tiny 32x32 offscreen bitmap.
        // A liked heart is solid/chromatic in its center; an unliked outline heart is hollow.
        return isViewRenderedHeartFilled(v);
    }

    private static boolean isViewRenderedHeartFilled(View v) {
        try {
            int w = v.getWidth();
            int h = v.getHeight();
            if (w <= 0 || h <= 0) return false;
            if (heartProbeBitmap == null || heartProbeBitmap.getWidth() != 32) {
                heartProbeBitmap = android.graphics.Bitmap.createBitmap(
                        32, 32, android.graphics.Bitmap.Config.ARGB_8888);
                heartProbeCanvas = new Canvas(heartProbeBitmap);
            }
            heartProbeBitmap.eraseColor(Color.TRANSPARENT);
            int saved = heartProbeCanvas.save();
            heartProbeCanvas.scale(32f / (float) w, 32f / (float) h);
            v.draw(heartProbeCanvas);
            heartProbeCanvas.restoreToCount(saved);

            // Check chromatic (red/pink/accent) center pixels first.
            int chromaticHits = 0;
            int opaqueHits = 0;
            for (int y = 13; y <= 18; y++) {
                for (int x = 13; x <= 18; x++) {
                    int px = heartProbeBitmap.getPixel(x, y);
                    int a = Color.alpha(px);
                    if (a >= 160) {
                        opaqueHits++;
                        if (isChromatic(px)) {
                            chromaticHits++;
                        }
                    }
                }
            }
            if (chromaticHits >= 12) {
                return true;
            }
            // Also handle monochrome accent filled hearts (reject solid square/circle backgrounds).
            int cornerA = Math.max(
                    Math.max(Color.alpha(heartProbeBitmap.getPixel(1, 1)),
                            Color.alpha(heartProbeBitmap.getPixel(30, 1))),
                    Math.max(Color.alpha(heartProbeBitmap.getPixel(1, 30)),
                            Color.alpha(heartProbeBitmap.getPixel(30, 30))));
            return cornerA < 40 && opaqueHits >= 28;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isLikeSubtreeLiked(View v, int depth) {
        if (v == null || depth > 6) return false;
        if (v.isSelected() || v.isActivated()) return true;
        if (isLikedDescription(v.getContentDescription())) return true;
        if (isAccessibilityLiked(v)) return true;
        if (v instanceof ImageView && isImageViewLiked((ImageView) v)) return true;
        if (isLithoComponentLiked(v)) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (isLikeSubtreeLiked(g.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    private static boolean isAccessibilityLiked(View v) {
        android.view.accessibility.AccessibilityNodeInfo info = null;
        try {
            info = v.createAccessibilityNodeInfo();
            if (info == null) return false;
            if (info.isSelected() || info.isChecked()) return true;
            if (isLikedDescription(info.getContentDescription())) return true;
        } catch (Throwable ignored) {
        } finally {
            if (info != null) {
                try { info.recycle(); } catch (Throwable ignored) {}
            }
        }
        return false;
    }

    private static boolean isLikedDescription(CharSequence desc) {
        if (desc == null || desc.length() == 0) return false;
        String low = desc.toString().trim().toLowerCase(Locale.US);
        return low.contains("unlike")
                || low.contains("remove like")
                || low.equals("liked")
                || low.startsWith("liked ")
                || low.startsWith("liked.")
                || low.startsWith("liked,")
                || low.startsWith("liked:")
                || low.contains("double tap to unlike");
    }

    private static boolean isImageViewLiked(ImageView iv) {
        try {
            ColorStateList tint = iv.getImageTintList();
            if (tint != null) {
                int c = tint.getColorForState(iv.getDrawableState(), tint.getDefaultColor());
                if (isChromatic(c)) return true;
            }
            if (isColorFilterChromatic(iv.getColorFilter())) return true;
            android.graphics.drawable.Drawable dr = iv.getDrawable();
            if (dr != null && isDrawableLiked(dr)) return true;
        } catch (Throwable ignored) {}
        return false;
    }

    private static boolean isDrawableLiked(android.graphics.drawable.Drawable dr) {
        if (dr == null) return false;
        int[] st = dr.getState();
        if (st != null) {
            for (int s : st) {
                if (s == android.R.attr.state_selected || s == android.R.attr.state_activated) {
                    return true;
                }
            }
        }
        if (isColorFilterChromatic(dr.getColorFilter())) return true;
        if (isHeartDrawableCenterFilled(dr)) return true;
        return false;
    }

    /**
     * Definitive filled-vs-outline heart test for Reels & Feed icon drawables that swap vector
     * assets without setting isSelected() or a ColorFilter: an outline heart is hollow (alpha~0)
     * at its center, while a liked filled heart is solid opaque at its center.
     */
    private static boolean isHeartDrawableCenterFilled(android.graphics.drawable.Drawable dr) {
        try {
            if (dr instanceof android.graphics.drawable.ColorDrawable
                    || dr instanceof android.graphics.drawable.GradientDrawable
                    || dr instanceof android.graphics.drawable.ShapeDrawable) {
                return false;
            }
            android.graphics.Rect origBounds = dr.copyBounds();
            int iw = origBounds.width() > 0 ? origBounds.width() : dr.getIntrinsicWidth();
            int ih = origBounds.height() > 0 ? origBounds.height() : dr.getIntrinsicHeight();
            if (iw <= 0 || ih <= 0) return false;
            // Only probe square-ish icon drawables.
            float ratio = (float) iw / (float) ih;
            if (ratio < 0.7f || ratio > 1.4f) return false;

            if (heartProbeBitmap == null) {
                heartProbeBitmap = android.graphics.Bitmap.createBitmap(
                        24, 24, android.graphics.Bitmap.Config.ARGB_8888);
                heartProbeCanvas = new Canvas(heartProbeBitmap);
            }
            heartProbeBitmap.eraseColor(Color.TRANSPARENT);
            dr.setBounds(0, 0, 24, 24);
            dr.draw(heartProbeCanvas);
            dr.setBounds(origBounds);

            int a1 = Color.alpha(heartProbeBitmap.getPixel(12, 11));
            int a2 = Color.alpha(heartProbeBitmap.getPixel(12, 12));
            int a3 = Color.alpha(heartProbeBitmap.getPixel(12, 13));
            // Reject solid full-square backgrounds/masks: check outer corners are transparent.
            int cornerA = Math.max(
                    Math.max(Color.alpha(heartProbeBitmap.getPixel(1, 1)),
                            Color.alpha(heartProbeBitmap.getPixel(22, 1))),
                    Math.max(Color.alpha(heartProbeBitmap.getPixel(1, 22)),
                            Color.alpha(heartProbeBitmap.getPixel(22, 22))));
            return cornerA < 40 && a1 >= 180 && a2 >= 180 && a3 >= 180;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isColorFilterChromatic(android.graphics.ColorFilter cf) {
        if (cf == null) return false;
        try {
            if (Build.VERSION.SDK_INT >= 29 && cf instanceof android.graphics.BlendModeColorFilter) {
                return isChromatic(((android.graphics.BlendModeColorFilter) cf).getColor());
            }
            if (cf instanceof android.graphics.PorterDuffColorFilter) {
                try {
                    Method m = cf.getClass().getMethod("getColor");
                    Object res = m.invoke(cf);
                    if (res instanceof Integer) return isChromatic((Integer) res);
                } catch (Throwable ignored) {
                    Field f = cf.getClass().getDeclaredField("mColor");
                    f.setAccessible(true);
                    Object res = f.get(cf);
                    if (res instanceof Integer) return isChromatic((Integer) res);
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static void ensureLithoLikeMethods(Class<?> cls) {
        if (lithoLikeMethodsResolved) return;
        lithoLikeMethodsResolved = true;
        try { lithoGetContentDescriptions = cls.getMethod("getContentDescriptions"); } catch (Throwable ignored) {}
        try { lithoGetDrawables = cls.getMethod("getDrawables"); } catch (Throwable ignored) {}
    }

    private static boolean isLithoComponentLiked(View v) {
        if (!v.getClass().getName().contains("ComponentHost")) return false;
        try {
            ensureLithoLikeMethods(v.getClass());
            if (lithoGetContentDescriptions != null) {
                Object obj = lithoGetContentDescriptions.invoke(v);
                if (obj instanceof List<?>) {
                    List<?> list = (List<?>) obj;
                    for (int i = 0; i < list.size(); i++) {
                        Object item = list.get(i);
                        if (item instanceof CharSequence && isLikedDescription((CharSequence) item)) {
                            return true;
                        }
                    }
                }
            }
            if (lithoGetDrawables != null) {
                Object obj = lithoGetDrawables.invoke(v);
                if (obj instanceof List<?>) {
                    List<?> drawables = (List<?>) obj;
                    for (int i = 0; i < drawables.size(); i++) {
                        Object item = drawables.get(i);
                        if (item instanceof android.graphics.drawable.Drawable
                                && isDrawableLiked((android.graphics.drawable.Drawable) item)) {
                            return true;
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static boolean isCommentLikeButton(Activity activity, View v) {
        int id = v.getId();
        if (id != View.NO_ID && id > 0) {
            try {
                String name = activity.getResources().getResourceEntryName(id).toLowerCase(Locale.US);
                return name.contains("comment") && name.contains("like");
            } catch (Throwable ignored) {}
        }
        return false;
    }

    private static View findMediaViewForLikeButton(Activity activity, View likeBtn) {
        if (activity == null || likeBtn == null) return null;
        try {
            float d = activity.getResources().getDisplayMetrics().density;
            int minW = Math.round(160f * d);
            int minH = Math.round(120f * d);
            View cur = likeBtn;
            android.view.ViewParent p = likeBtn.getParent();
            ViewGroup scrollContainer = null;
            View rowChild = null;
            for (int up = 0; up < 16 && p instanceof ViewGroup; up++, p = p.getParent()) {
                ViewGroup g = (ViewGroup) p;
                String cn = g.getClass().getName();
                if (cn.contains("RecyclerView") || cn.contains("ListView")
                        || cn.contains("ScrollView") || cn.contains("ViewPager")) {
                    scrollContainer = g;
                    rowChild = cur;
                    break;
                }
                View media = findMediaViewInside(activity, g, cur, minW, minH, 0);
                if (media != null) {
                    return media;
                }
                cur = g;
            }

            // In Instagram 460's flattened Litho feed, the media LithoView and the UFI action
            // bar LithoView (containing row_feed_button_like) are separate sibling children of
            // MainFeedRecyclerView. Find the exact overlapping Reel media OR nearest media
            // directly above the tapped Like button.
            if (scrollContainer != null) {
                View siblingMedia = findMediaViewInScrollContainer(
                        activity, scrollContainer, rowChild, likeBtn, minW, minH, d);
                if (siblingMedia != null) {
                    return siblingMedia;
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static View findMediaViewInScrollContainer(Activity activity, ViewGroup container,
                                                       View rowChild, View likeBtn,
                                                       int minW, int minH, float d) {
        int[] btnLoc = new int[2];
        likeBtn.getLocationOnScreen(btnLoc);
        int btnTop = btnLoc[1];
        int btnCy = btnLoc[1] + likeBtn.getHeight() / 2;
        int slop = Math.round(28f * d);

        int[] mediaLoc = new int[2];
        View bestOverlap = null;
        int bestOverlapDist = Integer.MAX_VALUE;
        View bestAbove = null;
        int bestAboveBottom = Integer.MIN_VALUE;

        int count = container.getChildCount();
        for (int i = 0; i < count; i++) {
            View child = container.getChildAt(i);
            if (child == null || child == rowChild || child.getVisibility() != View.VISIBLE) {
                continue;
            }
            View media = findMediaViewInside(activity, child, rowChild, minW, minH, 0);
            if (media == null) continue;
            media.getLocationOnScreen(mediaLoc);
            int top = mediaLoc[1];
            int bottom = top + media.getHeight();
            int midY = top + media.getHeight() / 2;

            // Case 1: Reel / overlay layout where the Like button overlaps the media vertically.
            if (top <= btnCy && bottom >= btnCy) {
                int dist = Math.abs(midY - btnCy);
                if (dist < bestOverlapDist) {
                    bestOverlapDist = dist;
                    bestOverlap = media;
                }
            }
            // Case 2: Feed layout where the media sits directly above its UFI Like button row.
            if (bottom <= btnTop + slop && bottom > bestAboveBottom) {
                bestAboveBottom = bottom;
                bestAbove = media;
            }
        }
        return bestAbove != null ? bestAbove : bestOverlap;
    }

    private static float[] computeMediaCenter(View media, View likeBtn, ViewGroup decor) {
        if (media != null && media.getWidth() > 0 && media.getHeight() > 0) {
            int[] loc = new int[2];
            media.getLocationOnScreen(loc);
            return new float[]{loc[0] + media.getWidth() * 0.5f, loc[1] + media.getHeight() * 0.5f};
        }
        if (likeBtn != null && decor != null) {
            int[] btnLoc = new int[2];
            likeBtn.getLocationOnScreen(btnLoc);
            float d = decor.getResources().getDisplayMetrics().density;
            float y = Math.max(decor.getHeight() * 0.12f, btnLoc[1] - 180f * d);
            return new float[]{decor.getWidth() * 0.5f, y};
        }
        return new float[]{decor.getWidth() * 0.5f, decor.getHeight() * 0.45f};
    }

    private static View findMediaViewInside(Activity activity, View v, View exclude,
                                            int minW, int minH, int depth) {
        if (v == null || v == exclude || depth > 14 || v.getVisibility() != View.VISIBLE) return null;
        if (v.getWidth() >= minW && v.getHeight() >= minH) {
            int id = v.getId();
            if (id != View.NO_ID && id > 0) {
                try {
                    String name = activity.getResources().getResourceEntryName(id);
                    if ("media_group".equals(name)
                            || "video_container".equals(name)
                            || "row_feed_photo_imageview".equals(name)
                            || "clips_video_container".equals(name)) {
                        return v;
                    }
                } catch (Throwable ignored) {}
            }
            if (v instanceof android.view.TextureView || v instanceof android.view.SurfaceView) {
                return v;
            }
            String cn = v.getClass().getName();
            if (cn.contains("MediaFrameLayout")
                    || cn.contains("SimpleZoomableViewContainer")
                    || cn.contains("IgProgressImageView")) {
                return v;
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View found = findMediaViewInside(activity, g.getChildAt(i), exclude, minW, minH, depth + 1);
                if (found != null) return found;
            }
        }
        return null;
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
            float slop = 6f * activity.getResources().getDisplayMetrics().density;
            return findLikeBtnRecursive(activity, content, rawX, rawY, loc, slop, 0);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static View findLikeBtnRecursive(Activity activity, View v, float rawX, float rawY,
                                             int[] loc, float slop, int depth) {
        if (depth > 36 || v == null || v.getVisibility() != View.VISIBLE) return null;
        if (v.getWidth() <= 0 || v.getHeight() <= 0) return null;
        v.getLocationOnScreen(loc);
        if (rawX < loc[0] - slop || rawX > loc[0] + v.getWidth() + slop
                || rawY < loc[1] - slop || rawY > loc[1] + v.getHeight() + slop) {
            return null;
        }
        if (isLikeButtonView(activity, v)) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = g.getChildCount() - 1; i >= 0; i--) {
                View hit = findLikeBtnRecursive(activity, g.getChildAt(i), rawX, rawY, loc, slop, depth + 1);
                if (hit != null) return hit;
            }
        }
        return null;
    }

    private static boolean isLikeButtonView(Activity activity, View v) {
        float d = activity.getResources().getDisplayMetrics().density;
        int maxSize = Math.round(72f * d);
        if (v.getWidth() > maxSize || v.getHeight() > maxSize) return false;
        if (v.getWidth() < Math.round(16f * d) || v.getHeight() < Math.round(16f * d)) return false;

        int id = v.getId();
        if (id != View.NO_ID && id > 0) {
            try {
                String name = activity.getResources().getResourceEntryName(id).toLowerCase(Locale.US);
                if (name.contains("comment") || name.contains("story")
                        || name.contains("count") || name.contains("number") || name.contains("label")) {
                    return false;
                }
                if (name.equals("row_feed_button_like")
                        || name.equals("like_button")
                        || name.equals("clips_like_button")
                        || name.equals("clips_ufi_like_button")
                        || name.contains("like_button")) {
                    return true;
                }
            } catch (Throwable ignored) {}
        }
        boolean isLitho = v.getClass().getName().contains("ComponentHost");
        if (matchesLikeButtonDesc(v.getContentDescription())
                && (v instanceof ImageView || v.isClickable() || isLitho)) {
            return true;
        }
        if (isLitho) {
            try {
                ensureLithoLikeMethods(v.getClass());
                if (lithoGetContentDescriptions != null) {
                    Object obj = lithoGetContentDescriptions.invoke(v);
                    if (obj instanceof List<?>) {
                        List<?> list = (List<?>) obj;
                        for (int i = 0; i < list.size(); i++) {
                            Object item = list.get(i);
                            if (item instanceof CharSequence && matchesLikeButtonDesc((CharSequence) item)) {
                                return true;
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }
        return false;
    }

    private static boolean matchesLikeButtonDesc(CharSequence desc) {
        if (desc == null || desc.length() == 0 || desc.length() > 40) return false;
        String low = desc.toString().trim().toLowerCase(Locale.US);
        if (low.contains("comment") || low.contains("story")
                || low.contains("like count") || low.contains("like number")
                || low.startsWith("liked by") || low.equals("likes")) {
            return false;
        }
        return low.equals("like") || low.equals("unlike") || low.equals("liked")
                || low.equals("like button") || low.contains("remove like")
                || low.startsWith("like,") || low.startsWith("like ")
                || low.startsWith("liked,") || low.startsWith("liked ")
                || low.startsWith("liked:")
                || low.startsWith("unlike,") || low.startsWith("unlike ");
    }

    private static boolean hushSkipResolved;
    private static Method feedSkipWantedMethod;
    private static Method reelSkipOnMethod;
    private static Method reelSkipEdgeMethod;

    private static void ensureHushSkipMethods() {
        if (hushSkipResolved) return;
        hushSkipResolved = true;
        try {
            Class<?> feedCls = Class.forName("app.hushgram.extension.instagram.feed.FeedDoubleTapSkip");
            feedSkipWantedMethod = feedCls.getDeclaredMethod("wanted");
            feedSkipWantedMethod.setAccessible(true);
        } catch (Throwable ignored) {}
        try {
            Class<?> reelCls = Class.forName("app.hushgram.extension.instagram.reels.ReelSkip");
            reelSkipOnMethod = reelCls.getDeclaredMethod("on");
            reelSkipOnMethod.setAccessible(true);
            try {
                reelSkipEdgeMethod = reelCls.getDeclaredMethod("edge", float.class);
                reelSkipEdgeMethod.setAccessible(true);
            } catch (Throwable ignored) {}
        } catch (Throwable ignored) {}
    }

    private static boolean isFeedDoubleTapSkipEnabled() {
        ensureHushSkipMethods();
        if (feedSkipWantedMethod == null) return false;
        try {
            Object res = feedSkipWantedMethod.invoke(null);
            return Boolean.TRUE.equals(res);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isReelDoubleTapSkipEnabled() {
        ensureHushSkipMethods();
        if (reelSkipOnMethod == null) return false;
        try {
            Object res = reelSkipOnMethod.invoke(null);
            return Boolean.TRUE.equals(res);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static float getReelSkipEdgeFraction() {
        ensureHushSkipMethods();
        if (reelSkipEdgeMethod != null) {
            try {
                Object res = reelSkipEdgeMethod.invoke(null, 0f);
                if (res instanceof Float) {
                    float f = (Float) res;
                    if (f > 0.05f && f < 0.49f) return f;
                }
            } catch (Throwable ignored) {}
        }
        return 1f / 3f;
    }

    private static boolean isInsideHushSkipZone(Activity activity, float rawX, float rawY) {
        try {
            boolean feedSkip = isFeedDoubleTapSkipEnabled();
            boolean reelSkip = isReelDoubleTapSkipEnabled();
            if (!feedSkip && !reelSkip) return false;

            View content = activity.findViewById(android.R.id.content);
            if (!(content instanceof ViewGroup)) return false;
            int[] loc = new int[2];
            float d = activity.getResources().getDisplayMetrics().density;
            int minMedia = Math.round(180f * d);
            View media = findMediaViewAt(activity, content, rawX, rawY, loc, minMedia, 0);
            if (media == null || media.getWidth() <= 0) return false;

            boolean isReel = isInsideReelsPager(activity, media);
            if (isReel) {
                if (!reelSkip) return false;
                float edge = getReelSkipEdgeFraction();
                media.getLocationOnScreen(loc);
                float relX = (rawX - loc[0]) / (float) media.getWidth();
                return relX <= edge || relX >= (1f - edge);
            } else {
                if (!feedSkip || !hasVideoSurface(media, 0)) return false;
                media.getLocationOnScreen(loc);
                float relX = (rawX - loc[0]) / (float) media.getWidth();
                return relX <= (1f / 3f) || relX >= (2f / 3f);
            }
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isInsideReelsPager(Activity activity, View v) {
        View cur = v;
        for (int up = 0; up < 16 && cur != null; up++) {
            int id = cur.getId();
            if (id == android.R.id.content) break;
            if (id != View.NO_ID && id > 0) {
                try {
                    String name = activity.getResources().getResourceEntryName(id);
                    if ("clips_viewer_view_pager".equals(name)
                            || "clips_video_container".equals(name)) {
                        return true;
                    }
                } catch (Throwable ignored) {}
            }
            android.view.ViewParent p = cur.getParent();
            cur = (p instanceof View) ? (View) p : null;
        }
        return false;
    }

    private static boolean hasVideoSurface(View v, int depth) {
        if (v == null || depth > 10 || v.getVisibility() != View.VISIBLE) return false;
        if (v instanceof android.view.TextureView || v instanceof android.view.SurfaceView) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (hasVideoSurface(g.getChildAt(i), depth + 1)) return true;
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
            int vh = activity.getResources().getDisplayMetrics().heightPixels;
            if (isBlockedOverlayAt(activity, content, rawX, rawY, loc, d, vh, 0)) {
                return false;
            }
            int minMedia = Math.round(180f * d);
            return findMediaViewAt(activity, content, rawX, rawY, loc, minMedia, 0) != null;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isBlockedOverlayAt(Activity activity, View v, float rawX, float rawY,
                                              int[] loc, float d, int vh, int depth) {
        if (depth > 28 || v == null || v.getVisibility() != View.VISIBLE || v.getAlpha() <= 0.05f) {
            return false;
        }
        int w = v.getWidth();
        int h = v.getHeight();
        if (w <= 0 || h <= 0) return false;
        v.getLocationOnScreen(loc);
        int left = loc[0];
        int top = loc[1];
        if (rawX < left || rawX > left + w || rawY < top || rawY > top + h) {
            return false;
        }

        // Check if this view itself is a visible blocked overlay (comment sheet, share sheet, etc.)
        if (h >= Math.round(80f * d)) {
            boolean isFullTransparentWrapper = top <= vh * 0.05f
                    && (top + h) >= vh * 0.95f
                    && v.getBackground() == null;
            boolean matchesBlocked = false;
            int id = v.getId();
            if (id != View.NO_ID && id > 0) {
                try {
                    String name = activity.getResources().getResourceEntryName(id).toLowerCase(Locale.US);
                    if (name.contains("comment_thread")
                            || name.contains("comments_sheet")
                            || name.contains("comment_list")
                            || name.contains("layout_comment")
                            || name.contains("comment_composer")
                            || name.contains("bottom_sheet")
                            || name.contains("sheet_container")
                            || name.contains("modal_sheet")
                            || name.contains("share_sheet")
                            || name.contains("action_sheet")
                            || name.contains("direct_")
                            || name.contains("inbox")
                            || name.contains("story_viewer")
                            || name.contains("story_reply")
                            || name.contains("reel_viewer")
                            || name.contains("dialog")) {
                        matchesBlocked = true;
                    }
                } catch (Throwable ignored) {}
            }
            if (!matchesBlocked) {
                String cn = v.getClass().getName();
                if (cn.contains("CommentSheet")
                        || cn.contains("CommentThread")
                        || cn.contains("CommentsList")
                        || cn.contains("BottomSheet")
                        || cn.contains("StoryViewer")
                        || cn.contains("ReelViewer")
                        || cn.contains("Direct")
                        || cn.contains("Dialog")) {
                    matchesBlocked = true;
                }
            }
            if (matchesBlocked && !isFullTransparentWrapper) {
                return true;
            }
        }

        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = g.getChildCount() - 1; i >= 0; i--) {
                if (isBlockedOverlayAt(activity, g.getChildAt(i), rawX, rawY, loc, d, vh, depth + 1)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static View findMediaViewAt(Activity activity, View v, float rawX, float rawY,
                                        int[] loc, int minMedia, int depth) {
        if (depth > 32 || v == null || v.getVisibility() != View.VISIBLE) return null;
        if (v.getWidth() <= 0 || v.getHeight() <= 0) return null;
        v.getLocationOnScreen(loc);
        if (rawX < loc[0] || rawX > loc[0] + v.getWidth()
                || rawY < loc[1] || rawY > loc[1] + v.getHeight()) {
            return null;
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
                        return isInsideBlockedSurface(activity, v) ? null : v;
                    }
                } catch (Throwable ignored) {}
            }
            if (v.getClass().getName().contains("MediaFrameLayout")) {
                return isInsideBlockedSurface(activity, v) ? null : v;
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = g.getChildCount() - 1; i >= 0; i--) {
                View found = findMediaViewAt(activity, g.getChildAt(i), rawX, rawY, loc, minMedia, depth + 1);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static void suppressStockAndHushHearts(final Activity activity, final ViewGroup decor) {
        long now = SystemClock.uptimeMillis();
        suppressUntilMs = now + SUPPRESS_MS;
        suppressActivityRef = new WeakReference<>(activity);

        applySuppressPass(decor, true);
        attachSuppressPreDraw(decor);

        // Also re-scan briefly in case Instagram/HushGram attaches the heart view a frame later.
        mainHandler.postDelayed(() -> applySuppressPass(decor, true), 16L);
        mainHandler.postDelayed(() -> applySuppressPass(decor, true), 50L);
        mainHandler.postDelayed(() -> applySuppressPass(decor, true), 110L);

        if (restoreSuppressTask != null) {
            mainHandler.removeCallbacks(restoreSuppressTask);
        }
        restoreSuppressTask = IosLikeAnimation::restoreSuppressedHearts;
        mainHandler.postDelayed(restoreSuppressTask, SUPPRESS_MS + 40L);
    }

    private static void attachSuppressPreDraw(final ViewGroup decor) {
        if (decor == null || suppressPreDrawListener != null) return;
        try {
            suppressPreDrawListener = () -> {
                long now = SystemClock.uptimeMillis();
                if (now >= suppressUntilMs || !isEnabled(decor.getContext())) {
                    detachSuppressPreDraw();
                    restoreSuppressedHearts();
                    return true;
                }
                // Enforce hiding every frame before draw so Instagram's animator never flashes a frame.
                for (int i = activeSuppressedList.size() - 1; i >= 0; i--) {
                    View h = activeSuppressedList.get(i).get();
                    if (h == null || !h.isAttachedToWindow()) {
                        activeSuppressedList.remove(i);
                        continue;
                    }
                    hideHeartView(h);
                }
                // If we haven't caught a heart yet (e.g. GestureDetector fired late), keep scanning lightly.
                if (activeSuppressedList.isEmpty()) {
                    applySuppressPass(decor, true);
                }
                return true;
            };
            decor.getViewTreeObserver().addOnPreDrawListener(suppressPreDrawListener);
        } catch (Throwable ignored) {
            suppressPreDrawListener = null;
        }
    }

    private static void detachSuppressPreDraw() {
        android.view.ViewTreeObserver.OnPreDrawListener l = suppressPreDrawListener;
        suppressPreDrawListener = null;
        if (l == null) return;
        try {
            Activity a = suppressActivityRef.get();
            if (a != null && a.getWindow() != null) {
                View decor = a.getWindow().getDecorView();
                if (decor.getViewTreeObserver().isAlive()) {
                    decor.getViewTreeObserver().removeOnPreDrawListener(l);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void applySuppressPass(ViewGroup decor, boolean scan) {
        if (decor == null || !isEnabled(decor.getContext())) return;
        if (scan) {
            View scanRoot = decor.findViewById(android.R.id.content);
            if (scanRoot == null) scanRoot = decor;
            suppressScanBuf.clear();
            findAnimatedHearts(scanRoot, suppressScanBuf, 0);
            for (int i = 0; i < suppressScanBuf.size(); i++) {
                View h = suppressScanBuf.get(i);
                if (!suppressedHearts.containsKey(h)) {
                    suppressedHearts.put(h, new SuppressedHeartState(h));
                    activeSuppressedList.add(new WeakReference<>(h));
                }
                hideHeartView(h);
            }
            suppressScanBuf.clear();
        }
    }

    private static void hideHeartView(View h) {
        try {
            h.clearAnimation();
            h.animate().cancel();
            if (h.getVisibility() != View.INVISIBLE) h.setVisibility(View.INVISIBLE);
            if (h.getAlpha() != 0f) h.setAlpha(0f);
            if (h.getScaleX() != 0f) h.setScaleX(0f);
            if (h.getScaleY() != 0f) h.setScaleY(0f);
            if (h instanceof ImageView) {
                ((ImageView) h).setImageAlpha(0);
            }
        } catch (Throwable ignored) {}
    }

    private static void restoreSuppressedHearts() {
        detachSuppressPreDraw();
        for (java.util.Map.Entry<View, SuppressedHeartState> entry : suppressedHearts.entrySet()) {
            View h = entry.getKey();
            SuppressedHeartState st = entry.getValue();
            if (h != null && st != null) {
                st.restore(h);
            }
        }
        suppressedHearts.clear();
        activeSuppressedList.clear();
    }

    private static void findAnimatedHearts(View v, List<View> out, int depth) {
        if (depth > 36 || v == null || v instanceof HeartOverlayView) return;
        String cn = v.getClass().getName();
        String cnLow = cn.toLowerCase(Locale.US);
        boolean match = LIKE_ACTION_CLASS.equals(cn)
                || cn.contains("LikeActionView")
                || cnLow.contains("likeheart")
                || (cn.startsWith("app.hushgram.") && (cnLow.contains("heart")
                    || (cnLow.contains("like") && (cnLow.contains("anim") || cnLow.contains("tap")))));
        if (!match) {
            int id = v.getId();
            if (id != View.NO_ID && id > 0) {
                try {
                    String name = v.getResources().getResourceEntryName(id).toLowerCase(Locale.US);
                    if (name.equals("like_heart")
                            || name.equals("like_animation_view")
                            || name.equals("clips_like_animation")) {
                        match = true;
                    }
                } catch (Throwable ignored) {}
            }
        }
        if (match) {
            out.add(v);
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                findAnimatedHearts(g.getChildAt(i), out, depth + 1);
            }
        }
    }

    /**
     * Resolves HushGram's active accent color via Settings reflection first, then falls back
     * to reading a tinted Like/Save icon on screen, and finally a crisp cyan-teal fallback.
     */
    private static boolean hushColorApiResolved;
    private static Method hushPickedMethod;
    private static Field hushHueFillField;
    private static Field hushHueLinkOnDarkField;
    private static Method hushCustomSavedMethod;
    private static Field hushCustomSettingField;
    private static Field hushHueSettingField;
    private static Method hushSettingGetMethod;

    private static void ensureHushColorApi() {
        if (hushColorApiResolved) return;
        hushColorApiResolved = true;
        try {
            Class<?> accentCls = Class.forName("app.hushgram.extension.instagram.misc.AccentColor");
            hushPickedMethod = accentCls.getDeclaredMethod("picked");
            hushPickedMethod.setAccessible(true);
        } catch (Throwable ignored) {}
        try {
            Class<?> hueCls = Class.forName("app.hushgram.extension.instagram.misc.AccentHue");
            try {
                hushHueFillField = hueCls.getDeclaredField("fill");
                hushHueFillField.setAccessible(true);
            } catch (Throwable ignored) {}
            try {
                hushHueLinkOnDarkField = hueCls.getDeclaredField("linkOnDark");
                hushHueLinkOnDarkField.setAccessible(true);
            } catch (Throwable ignored) {}
        } catch (Throwable ignored) {}
        try {
            Class<?> customCls = Class.forName("app.hushgram.extension.instagram.misc.CustomAccent");
            hushCustomSavedMethod = customCls.getDeclaredMethod("saved");
            hushCustomSavedMethod.setAccessible(true);
        } catch (Throwable ignored) {}
        try {
            Class<?> settingsCls = Class.forName(HUSHGRAM_SETTINGS_CLASS);
            try {
                hushCustomSettingField = settingsCls.getDeclaredField("ACCENT_CUSTOM");
                hushCustomSettingField.setAccessible(true);
            } catch (Throwable ignored) {}
            try {
                hushHueSettingField = settingsCls.getDeclaredField("ACCENT_HUE");
                hushHueSettingField.setAccessible(true);
            } catch (Throwable ignored) {}
            Object sample = hushHueSettingField != null ? hushHueSettingField.get(null)
                    : (hushCustomSettingField != null ? hushCustomSettingField.get(null) : null);
            if (sample != null) {
                hushSettingGetMethod = sample.getClass().getMethod("get");
            }
        } catch (Throwable ignored) {}
    }

    /**
     * Resolves HushGram's active accent color from its live AccentColor / CustomAccent /
     * Settings APIs first, then falls back to sampling a tinted Feed/Reels icon on screen.
     */
    public static int resolveHushGramAccentColor(Activity activity) {
        ensureHushColorApi();

        // 1) Primary source of truth: AccentColor.picked() -> AccentHue.fill / CustomAccent.saved()
        if (hushPickedMethod != null) {
            try {
                Object hue = hushPickedMethod.invoke(null);
                if (hue instanceof Enum<?>) {
                    String name = ((Enum<?>) hue).name().toUpperCase(Locale.US);
                    if ("CUSTOM".equals(name) || "WALLPAPER".equals(name)) {
                        Integer saved = readCustomSavedColor();
                        if (saved != null) return saved;
                    }
                    if (hushHueFillField != null) {
                        int c = hushHueFillField.getInt(hue);
                        if ((c & 0x00FFFFFF) != 0) return c | 0xFF000000;
                    }
                    if (hushHueLinkOnDarkField != null) {
                        int c = hushHueLinkOnDarkField.getInt(hue);
                        if ((c & 0x00FFFFFF) != 0) return c | 0xFF000000;
                    }
                    Integer parsed = parseColorObject(hue);
                    if (parsed != null) return parsed;
                }
            } catch (Throwable ignored) {}
        }

        // 2) Fallback: Settings.ACCENT_HUE / Settings.ACCENT_CUSTOM
        if (hushSettingGetMethod != null) {
            try {
                if (hushHueSettingField != null) {
                    Object setting = hushHueSettingField.get(null);
                    if (setting != null) {
                        Object val = hushSettingGetMethod.invoke(setting);
                        if (val instanceof Enum<?>) {
                            String n = ((Enum<?>) val).name().toUpperCase(Locale.US);
                            if ("CUSTOM".equals(n) || "WALLPAPER".equals(n)) {
                                Integer saved = readCustomSavedColor();
                                if (saved != null) return saved;
                            }
                            if (hushHueFillField != null && val.getClass().getName().endsWith("AccentHue")) {
                                int c = hushHueFillField.getInt(val);
                                if ((c & 0x00FFFFFF) != 0) return c | 0xFF000000;
                            }
                            Integer parsed = parseColorObject(val);
                            if (parsed != null) return parsed;
                        }
                    }
                }
            } catch (Throwable ignored) {}
            try {
                if (hushCustomSettingField != null) {
                    Object setting = hushCustomSettingField.get(null);
                    if (setting != null) {
                        Integer parsed = parseColorObject(hushSettingGetMethod.invoke(setting));
                        if (parsed != null) return parsed;
                    }
                }
            } catch (Throwable ignored) {}
        }

        // 3) Fallback: inspect tinted Feed/Reels icon directly on screen.
        int screenTint = sampleTintedIconColor(activity);
        if (screenTint != 0) return screenTint;

        return 0xFF00838F; // HushGram default TEAL fill
    }

    private static Integer readCustomSavedColor() {
        if (hushCustomSavedMethod != null) {
            try {
                Object val = hushCustomSavedMethod.invoke(null);
                if (val instanceof Integer) {
                    int c = (Integer) val;
                    if ((c & 0x00FFFFFF) != 0) return c | 0xFF000000;
                }
            } catch (Throwable ignored) {}
        }
        if (hushCustomSettingField != null && hushSettingGetMethod != null) {
            try {
                Object setting = hushCustomSettingField.get(null);
                if (setting != null) {
                    return parseColorObject(hushSettingGetMethod.invoke(setting));
                }
            } catch (Throwable ignored) {}
        }
        return null;
    }

    private static Integer parseColorObject(Object val) {
        if (val == null) return null;
        if (val instanceof Integer) {
            int c = (Integer) val;
            return (c & 0x00FFFFFF) != 0 ? (c | 0xFF000000) : null;
        }
        if (val instanceof String) {
            try {
                String s = ((String) val).trim();
                if (s.startsWith("#")) return Color.parseColor(s);
                if (s.length() == 6) return Color.parseColor("#" + s);
            } catch (Throwable ignored) {}
        }
        if (val instanceof Enum<?>) {
            String n = ((Enum<?>) val).name().toUpperCase(Locale.US);
            if (n.contains("TEAL") || n.contains("CYAN")) return 0xFF22D3EE;
            if (n.contains("BLUE")) return 0xFF3B82F6;
            if (n.contains("PURPLE") || n.contains("VIOLET")) return 0xFF8B5CF6;
            if (n.contains("PINK") || n.contains("ROSE")) return 0xFFEC4899;
            if (n.contains("RED")) return 0xFFFF3040;
            if (n.contains("ORANGE")) return 0xFFF97316;
            if (n.contains("YELLOW") || n.contains("GOLD") || n.contains("AMBER")) return 0xFFFBBF24;
            if (n.contains("GREEN") || n.contains("EMERALD")) return 0xFF10B981;
        }
        return null;
    }

    private static int sampleTintedIconColor(Activity activity) {
        if (activity == null) return 0;
        String pkg = activity.getPackageName();
        String[] ids = {"row_feed_button_like", "row_feed_button_save", "clips_like_button"};
        for (String name : ids) {
            try {
                int id = activity.getResources().getIdentifier(name, "id", pkg);
                if (id == 0) continue;
                View v = activity.findViewById(id);
                if (v instanceof ImageView) {
                    ColorStateList tint = ((ImageView) v).getImageTintList();
                    if (tint != null) {
                        int c = tint.getDefaultColor();
                        if (isChromatic(c)) return c | 0xFF000000;
                    }
                    if (Build.VERSION.SDK_INT >= 29 && ((ImageView) v).getColorFilter() != null) {
                        android.graphics.ColorFilter cf = ((ImageView) v).getColorFilter();
                        if (cf instanceof android.graphics.BlendModeColorFilter) {
                            int c = ((android.graphics.BlendModeColorFilter) cf).getColor();
                            if (isChromatic(c)) return c | 0xFF000000;
                        }
                    }
                }
            } catch (Throwable ignored) {}
        }
        return 0;
    }

    private static boolean isChromatic(int color) {
        int r = Color.red(color);
        int g = Color.green(color);
        int b = Color.blue(color);
        int max = Math.max(r, Math.max(g, b));
        int min = Math.min(r, Math.min(g, b));
        return (max - min) >= 40;
    }

    private static int[] resolveHeartColors(Activity activity) {
        int mode = getColorMode(activity);
        if (mode == MODE_CUSTOM_SINGLE) {
            int c = SINGLE_COLORS[getSinglePreset(activity)];
            return new int[]{c, c, c};
        }
        if (mode == MODE_CUSTOM_GRADIENT) {
            return GRADIENT_COLORS[getGradientPreset(activity)];
        }
        int accent = resolveHushGramAccentColor(activity);
        if (mode == MODE_HUSH_SINGLE) {
            return new int[]{accent, accent, accent};
        }
        // MODE_HUSH_GRADIENT: build a silky iOS-style highlight -> accent -> deep gradient from HushGram's accent.
        float[] hsv = new float[3];
        Color.colorToHSV(accent, hsv);
        float[] hi = hsv.clone();
        hi[1] = Math.max(0.25f, hi[1] * 0.65f);
        hi[2] = Math.min(1f, hi[2] * 1.18f);
        float[] lo = hsv.clone();
        lo[0] = (lo[0] + 18f) % 360f;
        lo[1] = Math.min(1f, lo[1] * 1.10f);
        lo[2] = Math.max(0.45f, lo[2] * 0.80f);
        return new int[]{Color.HSVToColor(hi), accent, Color.HSVToColor(lo)};
    }

    private static final float BASE_HEART_SCALE = 1.35f;

    private static void spawnIosHeart(Activity activity, TouchState state, float rawX, float rawY,
                                      int comboCount, int kind, View anchorView) {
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

            int[] colors = resolveHeartColors(activity);
            ov.performHapticFeedback(comboCount >= 4
                    ? HapticFeedbackConstants.LONG_PRESS
                    : HapticFeedbackConstants.VIRTUAL_KEY);
            tiltSign = -tiltSign;

            float[] comboCurve = {1.00f, 1.38f, 1.85f, 2.45f, 3.20f, 4.15f, 5.30f, 6.75f, 8.50f, 10.60f};
            float rawMult = comboCount < comboCurve.length
                    ? comboCurve[comboCount]
                    : (comboCurve[comboCurve.length - 1] + (comboCount - comboCurve.length + 1) * 1.8f);
            float baseMult = rawMult * BASE_HEART_SCALE;
            float maxDim = Math.max(content.getWidth(), content.getHeight());
            float fillMult = maxDim > 0f ? (maxDim / ov.heartSize) * 1.55f : 12.0f;
            float scaleMult = Math.min(baseMult, fillMult);
            float rotDeg = tiltSign * Math.min(16f, 12f + comboCount * 0.5f);

            ov.spawn(localX, localY, rotDeg, scaleMult, colors, kind, anchorView);
        } catch (Throwable ignored) {}
    }

    private static void spawnBrokenHeart(Activity activity, TouchState state, float rawX, float rawY,
                                         View anchorView) {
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

            int[] colors = resolveHeartColors(activity);
            ov.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            ov.spawn(localX, localY, 0f, BASE_HEART_SCALE, colors, KIND_BROKEN, anchorView);
        } catch (Throwable ignored) {}
    }

    /**
     * Full-screen transparent overlay (attached directly to android.R.id.content so nothing
     * clips it) drawing:
     * - Smooth iOS-style flying hearts that grow progressively on continuous taps
     * - Coordinated split broken-heart animations falling all the way down to the bottom
     *   of the screen on unlike.
     */
    private static final class HeartOverlayView extends View {

        private static final class Heart {
            float x;
            float y;
            final float baseRot;
            final float scaleMult;
            final int[] colors;
            final int kind;
            final WeakReference<View> anchorRef;
            float progress;

            Heart(float x, float y, float baseRot, float scaleMult, int[] colors, int kind, View anchor) {
                this.x = x;
                this.y = y;
                this.baseRot = baseRot;
                this.scaleMult = scaleMult;
                this.colors = colors;
                this.kind = kind;
                this.anchorRef = anchor != null ? new WeakReference<>(anchor) : null;
            }
        }

        private final float d;
        private final float heartSize;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path heartPath = new Path();
        private final Path leftHalfPath = new Path();
        private final Path rightHalfPath = new Path();
        private final List<Heart> active = new ArrayList<>(6);
        private final int[] tmpOvLoc = new int[2];
        private final int[] tmpAnchorLoc = new int[2];
        private final OvershootInterpolator popInterp = new OvershootInterpolator(2.3f);
        private final AccelerateDecelerateInterpolator easeInterp = new AccelerateDecelerateInterpolator();

        HeartOverlayView(Context context) {
            super(context);
            this.d = context.getResources().getDisplayMetrics().density;
            this.heartSize = 98f * d;
            setClickable(false);
            setFocusable(false);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            paint.setStyle(Paint.Style.FILL);
            paint.setShadowLayer(14f * d, 0f, 6f * d, 0x48000000);
            buildHeartPaths(heartSize);
        }

        private void buildHeartPaths(float size) {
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

        void spawn(float x, float y, float rotationDeg, float scaleMult, int[] colors, int kind, View anchor) {
            if (kind == KIND_LIKE_BTN || kind == KIND_BROKEN) {
                // Single interaction on a Like button -> strictly ONE heart at a time.
                for (int i = active.size() - 1; i >= 0; i--) {
                    int k = active.get(i).kind;
                    if (k == KIND_LIKE_BTN || k == KIND_BROKEN) {
                        active.remove(i);
                    }
                }
            } else {
                // Rapid combo hearts: cap at 4 so growing scale is crystal clear & silky at 120Hz.
                while (active.size() >= 4) {
                    active.remove(0);
                }
            }
            final Heart h = new Heart(x, y, rotationDeg, scaleMult, colors, kind, anchor);
            active.add(h);
            long durMs = (kind == KIND_BROKEN) ? 1480L : (scaleMult >= 3.0f ? 1240L : 1080L);
            ValueAnimator anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(durMs);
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
            anim.start();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            if (active.isEmpty()) return;
            float viewH = Math.max(getHeight(), 640f * d);
            boolean haveOvLoc = false;
            for (int i = 0; i < active.size(); i++) {
                Heart h = active.get(i);
                // Keep button-triggered hearts locked to the exact center of their post during scrolling.
                if (h.anchorRef != null) {
                    View anchor = h.anchorRef.get();
                    if (anchor != null && anchor.isAttachedToWindow()
                            && anchor.getWidth() > 0 && anchor.getHeight() > 0) {
                        if (!haveOvLoc) {
                            getLocationOnScreen(tmpOvLoc);
                            haveOvLoc = true;
                        }
                        anchor.getLocationOnScreen(tmpAnchorLoc);
                        h.x = tmpAnchorLoc[0] + anchor.getWidth() * 0.5f - tmpOvLoc[0];
                        h.y = tmpAnchorLoc[1] + anchor.getHeight() * 0.5f - tmpOvLoc[1];
                    }
                }
                float t = h.progress;

                if (h.colors[0] == h.colors[2]) {
                    paint.setShader(null);
                    paint.setColor(h.colors[1]);
                } else {
                    paint.setShader(new LinearGradient(
                            -heartSize * 0.45f, -heartSize * 0.5f,
                            heartSize * 0.45f, heartSize * 0.5f,
                            h.colors,
                            new float[]{0f, 0.52f, 1f},
                            Shader.TileMode.CLAMP));
                }

                if (h.kind == KIND_BROKEN) {
                    drawBrokenHeart(canvas, h, t, viewH);
                    continue;
                }

                float scale;
                float alpha;
                float dx = 0f;
                float dy;
                float rot = h.baseRot;

                if (t < 0.18f) {
                    // Phase 1: snappy iOS spring pop-in
                    float p = t / 0.18f;
                    scale = Math.max(0.01f, popInterp.getInterpolation(p) * 1.04f) * h.scaleMult;
                    alpha = Math.min(1f, p * 2.4f);
                    dy = 0f;
                    rot = h.baseRot * (0.35f + 0.65f * p);
                } else if (t < 0.38f) {
                    // Phase 2: brief settle/hold with gentle upward drift
                    float p = (t - 0.18f) / 0.20f;
                    scale = (1.04f - 0.05f * easeInterp.getInterpolation(p)) * h.scaleMult;
                    alpha = 1f;
                    dy = -16f * d * p;
                    rot = h.baseRot * (1f - 0.25f * p);
                } else {
                    // Phase 3: fly smoothly all the way up off the top of the screen & fade out
                    float p = (t - 0.38f) / 0.62f;
                    float accel = p * p * (1.28f - 0.28f * p);
                    float scaledSize = heartSize * h.scaleMult;
                    float targetFlyDist = h.y + Math.min(scaledSize * 0.9f, viewH * 0.95f) + heartSize * 0.6f;
                    dy = -16f * d - Math.max(viewH * 0.55f, targetFlyDist) * accel;
                    dx = (float) Math.sin(p * Math.PI) * 16f * d * (h.baseRot >= 0f ? 1f : -1f);
                    scale = (0.99f - 0.28f * easeInterp.getInterpolation(p)) * h.scaleMult;
                    alpha = p < 0.45f ? 1f : Math.max(0f, 1f - ((p - 0.45f) / 0.55f));
                    rot = h.baseRot * (0.75f - 1.35f * p);
                }

                if (h.scaleMult < 4.0f) {
                    paint.setShadowLayer(14f * d, 0f, 6f * d, 0x48000000);
                } else {
                    paint.clearShadowLayer();
                }

                int saved = canvas.save();
                canvas.translate(h.x + dx, h.y + dy);
                canvas.rotate(rot);
                canvas.scale(scale, scale);
                paint.setAlpha(Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f));
                canvas.drawPath(heartPath, paint);
                canvas.restoreToCount(saved);
            }
        }

        private void drawBrokenHeart(Canvas canvas, Heart h, float t, float viewH) {
            paint.setShadowLayer(14f * d, 0f, 6f * d, 0x48000000);

            float fallDist = Math.max(viewH - h.y + heartSize * h.scaleMult * 0.7f, viewH * 0.52f);
            float scale;
            float alpha;
            float sepL;
            float sepR;
            float dropL;
            float dropR;
            float rotL;
            float rotR;

            if (t < 0.14f) {
                // Phase 1: pop in whole with crisp spring overshoot
                float p = t / 0.14f;
                scale = Math.max(0.01f, popInterp.getInterpolation(p) * 1.05f) * h.scaleMult;
                alpha = Math.min(1f, p * 2.8f);
                sepL = 0f;
                sepR = 0f;
                dropL = 0f;
                dropR = 0f;
                rotL = 0f;
                rotR = 0f;
            } else if (t < 0.24f) {
                // Phase 2: jagged crack opens with subtle opposing shudder
                float p = (t - 0.14f) / 0.10f;
                scale = (1.05f - 0.03f * p) * h.scaleMult;
                alpha = 1f;
                sepL = 4.5f * d * p;
                sepR = 5.0f * d * p;
                dropL = 4f * d * p;
                dropR = 2f * d * p;
                rotL = -6f * p;
                rotR = 6.5f * p;
            } else {
                // Phase 3: both halves separate, rotate independently, fall ALL the way
                // down to the bottom of the screen under gravity, and fade out smoothly at the end.
                float p = (t - 0.24f) / 0.76f;
                float ease = easeInterp.getInterpolation(p);
                float gravL = p * p * (0.92f + 0.08f * p);
                float gravR = p * p * (1.06f + 0.12f * p);
                scale = (1.02f - 0.26f * ease) * h.scaleMult;
                sepL = 4.5f * d + 58f * d * (float) Math.pow(p, 0.72) + (float) Math.sin(p * Math.PI) * 10f * d;
                sepR = 5.0f * d + 74f * d * (float) Math.pow(p, 0.68) + (float) Math.sin(p * Math.PI) * 14f * d;
                dropL = 4f * d + fallDist * gravL;
                dropR = 2f * d + fallDist * gravR;
                rotL = -6f - 52f * ease;
                rotR = 6.5f + 62f * ease;
                alpha = p < 0.62f ? 1f : Math.max(0f, 1f - ((p - 0.62f) / 0.38f));
            }

            paint.setAlpha(Math.round(Math.max(0f, Math.min(1f, alpha)) * 255f));

            // Left half
            int sL = canvas.save();
            canvas.translate(h.x - sepL, h.y + dropL);
            canvas.rotate(rotL);
            canvas.scale(scale, scale);
            canvas.drawPath(leftHalfPath, paint);
            canvas.restoreToCount(sL);

            // Right half
            int sR = canvas.save();
            canvas.translate(h.x + sepR, h.y + dropR);
            canvas.rotate(rotR);
            canvas.scale(scale, scale);
            canvas.drawPath(rightHalfPath, paint);
            canvas.restoreToCount(sR);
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
                    if (onTouch(activity, state, event, orig)) {
                        return true;
                    }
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
