package app.frgram.extension.instagram;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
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
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Copies MyInsta's reels_long_press_fanout_menu interaction behavior onto HushGram's
 * LongPressButtons$Overlay:
 * - Fan-out entrance animation
 * - Generous radial nearest-button drag-to-highlight (48dp hit radius around disc center)
 * - Haptic feedback, scale/brightness focus on highlighted button, and subtle dim on others
 * - Hover-to-open Speed choices while dragging
 * - Deterministic release-to-select (or release-off-buttons to exit) without double-firing
 */
public final class ReelsLongPressFix {

    private static final String PREFS_FILE = "frgram_row_fix";
    private static final String KEY_ENABLED = "reels_long_press_fix";
    private static final String OVERLAY_CLASS = "app.frgram.extension.instagram.FrgramLongPressButtons$Overlay";
    private static final String TOP_LABEL_TAG = "frgram_fanout_top_label";
    private static final String[] PAUSE_MUTE_IDS = {
            "clips_pause_and_mute_component", "clips_pause_button", "clips_mute_button"
    };
    private static final long POST_DISMISS_HIDE_MS = 450L;
    private static final Rect EMPTY_CLIP = new Rect();

    private static volatile boolean installed;
    private static volatile boolean patchInstalled;

    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static final WeakHashMap<Activity, ViewTreeObserver.OnPreDrawListener> listeners =
            new WeakHashMap<>();
    private static final WeakHashMap<Activity, State> states = new WeakHashMap<>();

    private static final ColorMatrixColorFilter BRIGHT_DISC_FILTER;

    static {
        ColorMatrix cm = new ColorMatrix();
        cm.setScale(1.32f, 1.32f, 1.32f, 1f);
        BRIGHT_DISC_FILTER = new ColorMatrixColorFilter(cm);
    }

    private static final class State {
        ViewGroup lastOverlay;
        boolean fingerDown;
        boolean openedWhileFingerDown;
        boolean slid;
        float downX;
        float downY;
        float pressOriginX;
        float pressOriginY;
        float lastRawX;
        float lastRawY;
        View highlighted;
        Runnable pendingHover;
        boolean windowWrapped;
        long hideIconsUntilMs;
        final Map<View, Rect> clippedIcons = new HashMap<>();
    }

    private ReelsLongPressFix() {}

    public static boolean isPatchInstalled() {
        return patchInstalled;
    }

    private static volatile Boolean cachedEnabled;

    public static boolean isEnabled(Context context) {
        Boolean c = cachedEnabled;
        if (c != null) return c;
        try {
            if (context == null) return true;
            boolean val = context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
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
            if (context == null) return;
            context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .edit().putBoolean(KEY_ENABLED, enabled).apply();
        } catch (Throwable ignored) {}
    }

    public static void install(Context context) {
        patchInstalled = true;
        if (installed || !(context instanceof Application)) return;
        installed = true;
        ((Application) context).registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity a, Bundle b) {}
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityResumed(Activity a) {
                try {
                    a.getWindow().getDecorView().post(() -> attach(a));
                } catch (Throwable ignored) {}
            }
            @Override public void onActivityPaused(Activity a) {
                restoreClippedIcons(states.get(a));
                detach(a);
            }
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            @Override public void onActivityDestroyed(Activity a) {
                restoreClippedIcons(states.get(a));
                detach(a);
                State s = states.remove(a);
                if (s != null) cancelHover(s);
            }
        });
    }

    private static void attach(final Activity activity) {
        try {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            detach(activity);
            wrapWindowCallback(activity);
            final View decor = activity.getWindow().getDecorView();
            ViewTreeObserver.OnPreDrawListener listener = () -> {
                tick(activity);
                return true;
            };
            decor.getViewTreeObserver().addOnPreDrawListener(listener);
            listeners.put(activity, listener);
        } catch (Throwable ignored) {}
    }

    private static void detach(Activity activity) {
        try {
            ViewTreeObserver.OnPreDrawListener listener = listeners.remove(activity);
            if (listener != null) {
                View decor = activity.getWindow().getDecorView();
                if (decor.getViewTreeObserver().isAlive()) {
                    decor.getViewTreeObserver().removeOnPreDrawListener(listener);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void wrapWindowCallback(final Activity activity) {
        State state = stateOf(activity);
        if (state.windowWrapped) return;
        Window w = activity.getWindow();
        if (w == null || w.getCallback() == null) return;
        final Window.Callback orig = w.getCallback();
        if (orig instanceof TouchSpyCallback) {
            state.windowWrapped = true;
            return;
        }
        w.setCallback(new TouchSpyCallback(activity, orig));
        state.windowWrapped = true;
    }

    private static State stateOf(Activity activity) {
        State s = states.get(activity);
        if (s == null) {
            s = new State();
            states.put(activity, s);
        }
        return s;
    }

    private static void tick(Activity activity) {
        try {
            if (!isEnabled(activity) || FeedScroll.busy(activity)) return;
            State state = stateOf(activity);
            long now = SystemClock.uptimeMillis();
            ViewGroup overlay = findOverlay(activity);
            if (overlay == null) {
                if (state.lastOverlay != null) {
                    cancelHover(state);
                    state.lastOverlay = null;
                    state.highlighted = null;
                    state.openedWhileFingerDown = false;
                    state.slid = false;
                    state.hideIconsUntilMs = now + POST_DISMISS_HIDE_MS;
                }
                if (now < state.hideIconsUntilMs) {
                    hidePauseMuteIcons(activity, state);
                } else {
                    restoreClippedIcons(state);
                }
                return;
            }
            state.hideIconsUntilMs = now + POST_DISMISS_HIDE_MS;
            FrostedGlassMenus.applyThemeToLongPressOverlay(activity, overlay);
            hidePerButtonLabels(overlay);
            if (overlay != state.lastOverlay) {
                state.lastOverlay = overlay;
                state.highlighted = null;
                if (state.fingerDown) {
                    state.openedWhileFingerDown = true;
                    state.pressOriginX = state.lastRawX;
                    state.pressOriginY = state.lastRawY;
                }
                animateFanOutEntrance(overlay);
                updateTopHighlightLabel(overlay, null);
            } else {
                normalizeArchLayout(overlay, state);
                repositionChoicesRowByAngle(overlay, state);
                if (state.highlighted != null) {
                    repositionTopHighlightLabel(overlay, state.highlighted);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void animateFanOutEntrance(ViewGroup overlay) {
        overlay.setAlpha(0f);
        overlay.animate().alpha(1f).setDuration(140L).start();
        List<View> buttons = collectButtons(overlay);
        OvershootInterpolator interp = new OvershootInterpolator(1.1f);
        for (int i = 0; i < buttons.size(); i++) {
            View b = buttons.get(i);
            b.setScaleX(0.55f);
            b.setScaleY(0.55f);
            b.setAlpha(0f);
            b.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .alpha(1f)
                    .setDuration(180L)
                    .setStartDelay(Math.min(i, 6) * 16L)
                    .setInterpolator(interp)
                    .start();
        }
    }

    private static boolean handleTouch(Activity activity, MotionEvent ev, Window.Callback base) {
        if (!isEnabled(activity)) return base.dispatchTouchEvent(ev);
        State state = stateOf(activity);
        int action = ev.getActionMasked();

        if (action == MotionEvent.ACTION_DOWN) {
            state.fingerDown = true;
            state.downX = ev.getRawX();
            state.downY = ev.getRawY();
            state.lastRawX = state.downX;
            state.lastRawY = state.downY;
            state.slid = false;
            state.openedWhileFingerDown = false;
            cancelHover(state);
            return base.dispatchTouchEvent(ev);
        }

        ViewGroup overlay = findOverlay(activity);
        if (overlay != null && overlay != state.lastOverlay) {
            state.lastOverlay = overlay;
            if (state.fingerDown) {
                state.openedWhileFingerDown = true;
                state.pressOriginX = state.downX;
                state.pressOriginY = state.downY;
            }
        }

        if (action == MotionEvent.ACTION_MOVE) {
            state.lastRawX = ev.getRawX();
            state.lastRawY = ev.getRawY();
            if (overlay != null && state.openedWhileFingerDown) {
                float slop = ViewConfiguration.get(activity).getScaledTouchSlop();
                float dx = state.lastRawX - state.pressOriginX;
                float dy = state.lastRawY - state.pressOriginY;
                if (!state.slid && (dx * dx + dy * dy) > (slop * 0.7f) * (slop * 0.7f)) {
                    state.slid = true;
                }
                if (state.slid) {
                    float density = activity.getResources().getDisplayMetrics().density;
                    View target = findTargetButton(overlay, state.lastRawX, state.lastRawY, density);
                    setHighlighted(state, overlay, target);
                }
                // Consume drag events while the floating buttons overlay is active so Instagram
                // doesn't see touch movement exceeding slop and briefly resume the Reel.
                return true;
            }
            return base.dispatchTouchEvent(ev);
        }

        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            boolean openedThisTouch = overlay != null && state.openedWhileFingerDown;
            boolean wasSlid = openedThisTouch && state.slid;
            float rawX = ev.getRawX();
            float rawY = ev.getRawY();
            cancelHover(state);

            if (openedThisTouch && action == MotionEvent.ACTION_UP) {
                float density = activity.getResources().getDisplayMetrics().density;
                View picked = wasSlid ? findTargetButton(overlay, rawX, rawY, density) : null;
                if (wasSlid && picked == null) picked = state.highlighted;
                setHighlighted(state, overlay, null);
                resetFingerState(state);
                state.hideIconsUntilMs = SystemClock.uptimeMillis() + POST_DISMISS_HIDE_MS;
                hidePauseMuteIcons(activity, state);

                if (picked != null) {
                    picked.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                    picked.performClick();
                } else {
                    // Released in same position or off all buttons: close menu (fanout_menu_exit).
                    overlay.performClick();
                }
                long now = SystemClock.uptimeMillis();
                MotionEvent cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, rawX, rawY, 0);
                try {
                    base.dispatchTouchEvent(cancel);
                } finally {
                    cancel.recycle();
                }
                return true;
            }

            setHighlighted(state, overlay, null);
            resetFingerState(state);
            return base.dispatchTouchEvent(ev);
        }

        return base.dispatchTouchEvent(ev);
    }

    private static void resetFingerState(State state) {
        state.fingerDown = false;
        state.openedWhileFingerDown = false;
        state.slid = false;
    }

    private static void cancelHover(State state) {
        if (state.pendingHover != null) {
            mainHandler.removeCallbacks(state.pendingHover);
            state.pendingHover = null;
        }
    }

    private static void setHighlighted(final State state, final ViewGroup overlay, final View target) {
        if (target == state.highlighted) return;
        cancelHover(state);
        state.highlighted = target;

        if (target != null) {
            if (!overlay.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)) {
                overlay.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            }
            if (isSpeedButton(target) && findChoicesRow(overlay) == null) {
                state.pendingHover = () -> {
                    if (state.highlighted == target && target.isAttachedToWindow()
                            && findChoicesRow(overlay) == null) {
                        target.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
                        target.performClick();
                    }
                };
                mainHandler.postDelayed(state.pendingHover, 220L);
            }
        }

        // Auto-hide speed choices when dragging onto another button (or off the speed/choices area).
        ViewGroup openChoices = findChoicesRow(overlay);
        if (openChoices != null && (target == null || (!isSpeedButton(target) && target.getParent() != openChoices))) {
            for (View b : collectButtons(overlay)) {
                if (isSpeedButton(b)) {
                    b.performClick();
                    break;
                }
            }
        }

        boolean anySelected = target != null;
        List<View> buttons = collectButtons(overlay);
        for (View b : buttons) {
            boolean isTarget = b == target;
            float toScale = isTarget ? 1.24f : (anySelected ? 0.94f : 1f);
            float toAlpha = isTarget ? 1f : (anySelected ? 0.68f : 1f);
            b.animate().cancel();
            b.animate()
                    .scaleX(toScale)
                    .scaleY(toScale)
                    .alpha(toAlpha)
                    .setDuration(110L)
                    .start();
            applyDiscHighlight(b, isTarget);
        }

        // Also animate speed choice pills if visible.
        ViewGroup choicesRow = findChoicesRow(overlay);
        if (choicesRow != null) {
            for (int i = 0; i < choicesRow.getChildCount(); i++) {
                View pill = choicesRow.getChildAt(i);
                boolean isTarget = pill == target;
                pill.animate().cancel();
                pill.animate()
                        .scaleX(isTarget ? 1.18f : 1f)
                        .scaleY(isTarget ? 1.18f : 1f)
                        .setDuration(90L)
                        .start();
            }
        }
        updateTopHighlightLabel(overlay, target);
    }

    private static void hidePerButtonLabels(ViewGroup overlay) {
        List<View> buttons = collectButtons(overlay);
        for (View b : buttons) {
            if (!(b instanceof ViewGroup)) continue;
            ViewGroup g = (ViewGroup) b;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c instanceof TextView && c.getVisibility() != View.GONE) {
                    c.setVisibility(View.GONE);
                }
            }
        }
    }

    private static void updateTopHighlightLabel(ViewGroup overlay, View target) {
        if (overlay == null) return;
        float d = overlay.getResources().getDisplayMetrics().density;
        TextView tv = overlay.findViewWithTag(TOP_LABEL_TAG);
        if (tv == null) {
            tv = new TextView(overlay.getContext());
            tv.setTag(TOP_LABEL_TAG);
            tv.setTextColor(0xFFFFFFFF);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
            tv.setTypeface(Typeface.DEFAULT_BOLD);
            tv.setSingleLine(true);
            tv.setShadowLayer(4f * d, 0f, 1f * d, 0xAA000000);
            tv.setAlpha(0f);
            tv.setVisibility(View.INVISIBLE);
            overlay.addView(tv, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        CharSequence label = null;
        if (target != null) {
            label = target.getContentDescription();
            if ((label == null || label.length() == 0) && target instanceof TextView) {
                label = ((TextView) target).getText();
            }
        }

        if (label == null || label.length() == 0) {
            final TextView fadeOut = tv;
            fadeOut.animate().cancel();
            fadeOut.animate().withEndAction(null);
            fadeOut.animate().alpha(0f).setDuration(80L)
                    .withEndAction(() -> {
                        if (fadeOut.getAlpha() < 0.05f) {
                            fadeOut.setVisibility(View.INVISIBLE);
                        }
                    }).start();
            return;
        }

        tv.setText(label);
        if (overlay.indexOfChild(tv) != overlay.getChildCount() - 1) {
            tv.bringToFront();
        }
        tv.animate().cancel();
        tv.animate().withEndAction(null);
        tv.setVisibility(View.VISIBLE);
        tv.setAlpha(1f);
        repositionTopHighlightLabel(overlay, target);
    }

    private static void repositionTopHighlightLabel(ViewGroup overlay, View target) {
        if (overlay == null || target == null) return;
        if (overlay.getWidth() <= 0 || overlay.getHeight() <= 0) return;
        TextView tv = overlay.findViewWithTag(TOP_LABEL_TAG);
        if (tv == null || tv.getVisibility() != View.VISIBLE) return;

        List<View> buttons = collectButtons(overlay);
        if (buttons.isEmpty()) return;
        float d = overlay.getResources().getDisplayMetrics().density;
        tv.measure(View.MeasureSpec.makeMeasureSpec(overlay.getWidth(), View.MeasureSpec.AT_MOST),
                View.MeasureSpec.makeMeasureSpec(overlay.getHeight(), View.MeasureSpec.AT_MOST));
        int tw = tv.getMeasuredWidth();
        int th = tv.getMeasuredHeight();

        int[] loc = new int[2];
        overlay.getLocationOnScreen(loc);
        State st = overlay.getContext() instanceof Activity ? states.get((Activity) overlay.getContext()) : null;
        float originX;
        float originY;
        if (st != null && st.pressOriginX > 0f && st.pressOriginY > 0f) {
            originX = st.pressOriginX - loc[0];
            originY = st.pressOriginY - loc[1];
        } else {
            float sx = 0f;
            float sy = 0f;
            for (View b : buttons) {
                sx += (b.getLeft() + b.getRight()) * 0.5f;
                sy += (b.getTop() + b.getBottom()) * 0.5f;
            }
            originX = sx / buttons.size();
            originY = sy / buttons.size();
        }

        ViewGroup choicesRow = findChoicesRow(overlay);
        boolean choicesOpen = choicesRow != null && choicesRow.isShown() && choicesRow.getHeight() > 0;
        View radialBtn = target;
        if (choicesOpen && target.getParent() == choicesRow) {
            for (View b : buttons) {
                if (isSpeedButton(b)) {
                    radialBtn = b;
                    break;
                }
            }
        }

        float bx = (radialBtn.getLeft() + radialBtn.getRight()) * 0.5f;
        float by = (radialBtn.getTop() + radialBtn.getBottom()) * 0.5f;
        float vx = bx - originX;
        float vy = by - originY;
        float len = (float) Math.hypot(vx, vy);
        float ux = len > 1f ? vx / len : 0f;
        float uy = len > 1f ? vy / len : -1f;

        float anchorCx;
        float anchorCy;
        float radialClearance;
        float tilt;
        if (choicesOpen && (target.getParent() == choicesRow || isSpeedButton(target))) {
            anchorCx = (choicesRow.getLeft() + choicesRow.getRight()) * 0.5f;
            anchorCy = (choicesRow.getTop() + choicesRow.getBottom()) * 0.5f;
            radialClearance = choicesRow.getHeight() * 0.5f + th * 0.5f + 8f * d;
            tilt = choicesRow.getRotation();
        } else {
            anchorCx = bx;
            anchorCy = by;
            radialClearance = Math.max(radialBtn.getWidth(), radialBtn.getHeight()) * 0.5f + th * 0.5f + 8f * d;
            tilt = (float) Math.toDegrees(Math.atan2(uy, ux)) + 90f;
            while (tilt > 180f) tilt -= 360f;
            while (tilt < -180f) tilt += 360f;
            if (tilt > 90f) tilt -= 180f;
            else if (tilt < -90f) tilt += 180f;
            if (Math.abs(tilt) < 4f) tilt = 0f;
        }

        float lcx = anchorCx + ux * radialClearance;
        float lcy = anchorCy + uy * radialClearance;
        float margin = 12f * d;
        float x = Math.max(margin, Math.min(lcx - tw * 0.5f, Math.max(margin, overlay.getWidth() - tw - margin)));
        float y = Math.max(margin, Math.min(lcy - th * 0.5f, Math.max(margin, overlay.getHeight() - th - margin)));
        int ix = Math.round(x);
        int iy = Math.round(y);
        if (tv.getLeft() != ix || tv.getTop() != iy || tv.getWidth() != tw || tv.getHeight() != th) {
            tv.layout(ix, iy, ix + tw, iy + th);
        }
        tv.setTranslationX(0f);
        tv.setTranslationY(0f);
        tv.setPivotX(tw * 0.5f);
        tv.setPivotY(th * 0.5f);
        tv.setRotation(tilt);
    }

    private static void normalizeArchLayout(ViewGroup overlay, State state) {
        int ow = overlay.getWidth();
        int oh = overlay.getHeight();
        if (ow <= 0 || oh <= 0) return;

        List<View> buttons = collectButtons(overlay);
        int n = buttons.size();
        if (n < 2) return;

        float d = overlay.getResources().getDisplayMetrics().density;
        List<View> sortedByTop = new ArrayList<>(buttons);
        java.util.Collections.sort(sortedByTop, (a, b) -> Integer.compare(a.getTop(), b.getTop()));

        boolean isSquareGrid = false;
        if (n == 4) {
            View b0 = sortedByTop.get(0);
            View b1 = sortedByTop.get(1);
            View b2 = sortedByTop.get(2);
            View b3 = sortedByTop.get(3);
            if (Math.abs(b0.getTop() - b1.getTop()) < 10f * d
                    && Math.abs(b2.getTop() - b3.getTop()) < 10f * d
                    && (b2.getTop() - b0.getBottom()) > 10f * d) {
                isSquareGrid = true;
            }
        }

        int[] loc = new int[2];
        overlay.getLocationOnScreen(loc);
        float originX;
        float originY;
        if (state != null && state.pressOriginX > 0f && state.pressOriginY > 0f) {
            originX = state.pressOriginX - loc[0];
            originY = state.pressOriginY - loc[1];
        } else {
            float sx = 0f;
            float sy = 0f;
            for (View b : buttons) {
                sx += (b.getLeft() + b.getRight()) * 0.5f;
                sy += (b.getTop() + b.getBottom()) * 0.5f;
            }
            originX = sx / n;
            originY = sy / n;
        }

        float sideMargin = 14f * d;
        float topMargin = 40f * d;
        float bottomMargin = 40f * d;

        double centerAngle;
        List<View> ordered = new ArrayList<>(buttons);
        float radius = 92f * d;

        if (isSquareGrid) {
            float upRoom = originY - topMargin;
            float downRoom = (oh - bottomMargin) - originY;
            float leftRoom = originX - sideMargin;
            float rightRoom = (ow - sideMargin) - originX;

            if (upRoom >= 115f * d) {
                centerAngle = -Math.PI * 0.5;
                if (leftRoom < 100f * d) centerAngle += 0.42;
                else if (rightRoom < 100f * d) centerAngle -= 0.42;
            } else if (downRoom >= 115f * d) {
                centerAngle = Math.PI * 0.5;
                if (leftRoom < 100f * d) centerAngle -= 0.42;
                else if (rightRoom < 100f * d) centerAngle += 0.42;
            } else if (rightRoom >= leftRoom) {
                centerAngle = 0.0;
            } else {
                centerAngle = Math.PI;
            }
        } else {
            double sumUx = 0.0;
            double sumUy = 0.0;
            float sumR = 0f;
            for (View b : buttons) {
                float bx = (b.getLeft() + b.getRight()) * 0.5f;
                float by = (b.getTop() + b.getBottom()) * 0.5f;
                float dx = bx - originX;
                float dy = by - originY;
                float dist = (float) Math.hypot(dx, dy);
                if (dist > 1f) {
                    sumUx += dx / dist;
                    sumUy += dy / dist;
                    sumR += dist;
                }
            }
            centerAngle = (Math.hypot(sumUx, sumUy) > 0.01)
                    ? Math.atan2(sumUy, sumUx)
                    : -Math.PI * 0.5;
            if (sumR > 0f) {
                radius = Math.max(82f * d, Math.min(104f * d, sumR / n));
            }
            final double refAngle = centerAngle;
            java.util.Collections.sort(ordered, (a, b) -> {
                double aa = Math.atan2(((a.getTop() + a.getBottom()) * 0.5f) - originY,
                        ((a.getLeft() + a.getRight()) * 0.5f) - originX) - refAngle;
                double bb = Math.atan2(((b.getTop() + b.getBottom()) * 0.5f) - originY,
                        ((b.getLeft() + b.getRight()) * 0.5f) - originX) - refAngle;
                while (aa > Math.PI) aa -= 2.0 * Math.PI;
                while (aa < -Math.PI) aa += 2.0 * Math.PI;
                while (bb > Math.PI) bb -= 2.0 * Math.PI;
                while (bb < -Math.PI) bb += 2.0 * Math.PI;
                return Double.compare(aa, bb);
            });
        }

        double maxStep = Math.toRadians(38.0);
        double span = Math.min(Math.toRadians(148.0), (n - 1) * maxStep);
        double startAngle = centerAngle - span * 0.5;
        double step = n > 1 ? span / (n - 1) : 0.0;

        float[] cxs = new float[n];
        float[] cys = new float[n];
        float minLeft = Float.MAX_VALUE;
        float maxRight = -Float.MAX_VALUE;
        float minTop = Float.MAX_VALUE;
        float maxBottom = -Float.MAX_VALUE;

        for (int i = 0; i < n; i++) {
            View b = ordered.get(i);
            int bw = b.getMeasuredWidth();
            int bh = b.getMeasuredHeight();
            double angle = startAngle + i * step;
            cxs[i] = originX + (float) Math.cos(angle) * radius;
            cys[i] = originY + (float) Math.sin(angle) * radius;
            minLeft = Math.min(minLeft, cxs[i] - bw * 0.5f);
            maxRight = Math.max(maxRight, cxs[i] + bw * 0.5f);
            minTop = Math.min(minTop, cys[i] - bh * 0.5f);
            maxBottom = Math.max(maxBottom, cys[i] + bh * 0.5f);
        }

        // Shift the entire arch uniformly to stay inside screen bounds so gaps never distort.
        float shiftX = 0f;
        if (minLeft < sideMargin) shiftX = sideMargin - minLeft;
        else if (maxRight > ow - sideMargin) shiftX = (ow - sideMargin) - maxRight;

        float shiftY = 0f;
        if (minTop < topMargin) shiftY = topMargin - minTop;
        else if (maxBottom > oh - bottomMargin) shiftY = (oh - bottomMargin) - maxBottom;

        for (int i = 0; i < n; i++) {
            View b = ordered.get(i);
            int bw = b.getMeasuredWidth();
            int bh = b.getMeasuredHeight();
            if (bw <= 0 || bh <= 0) continue;

            int l = Math.round(cxs[i] + shiftX - bw * 0.5f);
            int t = Math.round(cys[i] + shiftY - bh * 0.5f);

            if (b.getLeft() != l || b.getTop() != t || b.getWidth() != bw || b.getHeight() != bh) {
                b.layout(l, t, l + bw, t + bh);
            }
        }
    }

    private static void repositionChoicesRowByAngle(ViewGroup overlay, State state) {
        ViewGroup choicesRow = findChoicesRow(overlay);
        if (choicesRow == null || !choicesRow.isShown()) return;
        int cw = choicesRow.getMeasuredWidth();
        int ch = choicesRow.getMeasuredHeight();
        int ow = overlay.getWidth();
        int oh = overlay.getHeight();
        if (cw <= 0 || ch <= 0 || ow <= 0 || oh <= 0) return;

        List<View> buttons = collectButtons(overlay);
        View speedBtn = null;
        for (View b : buttons) {
            if (isSpeedButton(b)) {
                speedBtn = b;
                break;
            }
        }
        if (speedBtn == null || speedBtn.getWidth() <= 0 || speedBtn.getHeight() <= 0) return;

        float d = overlay.getResources().getDisplayMetrics().density;
        float gap = 8f * d;
        float margin = 12f * d;
        float btnPad = 4f * d;

        float speedCx = (speedBtn.getLeft() + speedBtn.getRight()) * 0.5f;
        float speedCy = (speedBtn.getTop() + speedBtn.getBottom()) * 0.5f;
        float sw = speedBtn.getWidth();
        float sh = speedBtn.getHeight();

        // Compute outward vector from finger origin (or fallback to other buttons' centroid).
        int[] loc = new int[2];
        overlay.getLocationOnScreen(loc);
        float originX;
        float originY;
        if (state != null && state.pressOriginX > 0f && state.pressOriginY > 0f) {
            originX = state.pressOriginX - loc[0];
            originY = state.pressOriginY - loc[1];
        } else {
            float sumX = 0f;
            float sumY = 0f;
            int count = 0;
            for (View b : buttons) {
                if (b == speedBtn) continue;
                sumX += (b.getLeft() + b.getRight()) * 0.5f;
                sumY += (b.getTop() + b.getBottom()) * 0.5f;
                count++;
            }
            originX = count > 0 ? sumX / count : speedCx;
            originY = count > 0 ? sumY / count : speedCy + 40f * d;
        }

        float vx = speedCx - originX;
        float vy = speedCy - originY;
        float len = (float) Math.hypot(vx, vy);
        float ux = len > 1f ? vx / len : 0f;
        float uy = len > 1f ? vy / len : -1f;

        float dist = Math.max(sw, sh) * 0.5f + ch * 0.5f + gap;

        float idealCx = speedCx + ux * dist;
        float idealCy = speedCy + uy * dist;

        int maxLeft = Math.max(Math.round(margin), Math.round(ow - margin - cw));
        int maxTop = Math.max(Math.round(margin), Math.round(oh - margin - ch));
        int minLeft = Math.round(margin);
        int minTop = Math.round(margin);

        float[][] dirs = new float[][]{
                {ux, uy},
                {0f, uy >= 0f ? 1f : -1f},
                {ux >= 0f ? 1f : -1f, 0f},
                {-uy, ux},
                {uy, -ux},
                {ux, -uy},
                {0f, uy >= 0f ? -1f : 1f}
        };

        int bestLeft = Math.max(minLeft, Math.min(maxLeft, Math.round(idealCx - cw * 0.5f)));
        int bestTop = Math.max(minTop, Math.min(maxTop, Math.round(idealCy - ch * 0.5f)));
        float bestScore = Float.MAX_VALUE;

        for (float[] dir : dirs) {
            float dux = dir[0];
            float duy = dir[1];
            float dlen = (float) Math.hypot(dux, duy);
            if (dlen < 0.01f) continue;
            dux /= dlen;
            duy /= dlen;

            float baseDist = Math.max(sw, sh) * 0.5f + ch * 0.5f + gap;
            // Tangent direction of the rotated choicesRow
            float tAng = (float) Math.atan2(duy, dux) + (float) (Math.PI * 0.5);
            float txDir = (float) Math.cos(tAng);
            float tyDir = (float) Math.sin(tAng);
            float halfSeg = Math.max(0f, (cw - ch) * 0.5f);

            for (int step = 0; step < 3; step++) {
                float r = baseDist + step * 10f * d;
                float ccx = speedCx + dux * r;
                float ccy = speedCy + duy * r;
                int l = Math.max(minLeft, Math.min(maxLeft, Math.round(ccx - cw * 0.5f)));
                int t = Math.max(minTop, Math.min(maxTop, Math.round(ccy - ch * 0.5f)));
                float rcx = l + cw * 0.5f;
                float rcy = t + ch * 0.5f;

                float ax = rcx - txDir * halfSeg;
                float ay = rcy - tyDir * halfSeg;
                float bx2 = rcx + txDir * halfSeg;
                float by2 = rcy + tyDir * halfSeg;

                float overlapScore = 0f;
                for (View b : buttons) {
                    float bcx = (b.getLeft() + b.getRight()) * 0.5f;
                    float bcy = (b.getTop() + b.getBottom()) * 0.5f;
                    float need = Math.max(b.getWidth(), b.getHeight()) * 0.5f + ch * 0.5f + btnPad;
                    float segDx = bx2 - ax;
                    float segDy = by2 - ay;
                    float segLenSq = segDx * segDx + segDy * segDy;
                    float proj = segLenSq > 1f
                            ? Math.max(0f, Math.min(1f, ((bcx - ax) * segDx + (bcy - ay) * segDy) / segLenSq))
                            : 0f;
                    float px = ax + proj * segDx;
                    float py = ay + proj * segDy;
                    float distToBtn = (float) Math.hypot(bcx - px, bcy - py);
                    if (distToBtn < need) {
                        overlapScore += (need - distToBtn);
                    }
                }
                float distToIdeal = (float) Math.hypot(rcx - idealCx, rcy - idealCy);
                float score = overlapScore * 1000f + distToIdeal;
                if (score < bestScore) {
                    bestScore = score;
                    bestLeft = l;
                    bestTop = t;
                }
                if (overlapScore == 0f && step == 0 && dir == dirs[0]) {
                    break;
                }
            }
            if (bestScore < 1f) break;
        }

        if (choicesRow.getLeft() != bestLeft || choicesRow.getTop() != bestTop
                || choicesRow.getWidth() != cw || choicesRow.getHeight() != ch) {
            choicesRow.layout(bestLeft, bestTop, bestLeft + cw, bestTop + ch);
        }
        choicesRow.setTranslationX(0f);
        choicesRow.setTranslationY(0f);

        // Tilt speed options tangent to the arch angle while keeping text upright [-90°, +90°].
        float tilt = (float) Math.toDegrees(Math.atan2(uy, ux)) + 90f;
        while (tilt > 180f) tilt -= 360f;
        while (tilt < -180f) tilt += 360f;
        if (tilt > 90f) tilt -= 180f;
        else if (tilt < -90f) tilt += 180f;
        if (Math.abs(tilt) < 4f) tilt = 0f;
        choicesRow.setPivotX(cw * 0.5f);
        choicesRow.setPivotY(ch * 0.5f);
        choicesRow.setRotation(tilt);
    }

    private static void applyDiscHighlight(View button, boolean highlight) {
        if (!(button instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) button;
        if (g.getChildCount() > 0 && g.getChildAt(0) instanceof ImageView) {
            ImageView disc = (ImageView) g.getChildAt(0);
            if (disc.getBackground() != null) {
                disc.getBackground().setColorFilter(highlight ? BRIGHT_DISC_FILTER : null);
            }
        }
    }

    private static boolean isSpeedButton(View v) {
        CharSequence desc = v.getContentDescription();
        if (desc == null) return false;
        String lower = desc.toString().toLowerCase(java.util.Locale.ROOT);
        return lower.contains("speed");
    }

    private static View findTargetButton(ViewGroup overlay, float rawX, float rawY, float density) {
        int[] loc = new int[2];

        // 1. Check speed choice pills first if open (inverse-rotate around choicesRow center).
        ViewGroup choicesRow = findChoicesRow(overlay);
        if (choicesRow != null && choicesRow.getWidth() > 0 && choicesRow.getHeight() > 0) {
            choicesRow.getLocationOnScreen(loc);
            float rcx = loc[0] + choicesRow.getWidth() * 0.5f;
            float rcy = loc[1] + choicesRow.getHeight() * 0.5f;
            double rad = -Math.toRadians(choicesRow.getRotation());
            float dx = rawX - rcx;
            float dy = rawY - rcy;
            float lx = (float) (dx * Math.cos(rad) - dy * Math.sin(rad)) + choicesRow.getWidth() * 0.5f;
            float ly = (float) (dx * Math.sin(rad) + dy * Math.cos(rad)) + choicesRow.getHeight() * 0.5f;
            float slop = 12f * density;
            for (int i = 0; i < choicesRow.getChildCount(); i++) {
                View pill = choicesRow.getChildAt(i);
                if (!pill.isShown() || pill.getWidth() <= 0) continue;
                if (lx >= pill.getLeft() - slop && lx <= pill.getRight() + slop
                        && ly >= pill.getTop() - slop && ly <= pill.getBottom() + slop) {
                    return pill;
                }
            }
        }

        // 2. Radial nearest-button hit-test around each disc center (MyInsta fanout style).
        float maxDist = 48f * density;
        float bestDistSq = maxDist * maxDist;
        View best = null;
        for (View b : collectButtons(overlay)) {
            if (!b.isShown() || b.getWidth() <= 0 || b.getHeight() <= 0) continue;
            View anchor = b;
            if (b instanceof ViewGroup && ((ViewGroup) b).getChildCount() > 0) {
                View first = ((ViewGroup) b).getChildAt(0);
                if (first.getWidth() > 0 && first.getHeight() > 0) anchor = first;
            }
            anchor.getLocationOnScreen(loc);
            float cx = loc[0] + anchor.getWidth() * anchor.getScaleX() / 2f;
            float cy = loc[1] + anchor.getHeight() * anchor.getScaleY() / 2f;
            float dx = rawX - cx;
            float dy = rawY - cy;
            float dSq = dx * dx + dy * dy;
            if (dSq <= bestDistSq) {
                bestDistSq = dSq;
                best = b;
            }
        }
        return best;
    }

    private static List<View> collectButtons(ViewGroup overlay) {
        List<View> out = new ArrayList<>();
        for (int i = 0; i < overlay.getChildCount(); i++) {
            View child = overlay.getChildAt(i);
            if (child instanceof ViewGroup && child.isClickable() && child.isShown()) {
                out.add(child);
            }
        }
        return out;
    }

    private static ViewGroup findChoicesRow(ViewGroup overlay) {
        for (int i = 0; i < overlay.getChildCount(); i++) {
            View child = overlay.getChildAt(i);
            if (child instanceof ViewGroup && !child.isClickable() && child.isShown()) {
                return (ViewGroup) child;
            }
        }
        return null;
    }

    private static void hidePauseMuteIcons(Activity activity, State state) {
        try {
            View decor = activity.getWindow().getDecorView();
            for (String name : PAUSE_MUTE_IDS) {
                int id = activity.getResources().getIdentifier(name, "id", activity.getPackageName());
                if (id == 0) continue;
                clipAllWithId(decor, id, state);
            }
        } catch (Throwable ignored) {}
    }

    private static void clipAllWithId(View v, int targetId, State state) {
        if (v == null) return;
        if (v.getId() == targetId) {
            if (!state.clippedIcons.containsKey(v)) {
                state.clippedIcons.put(v, v.getClipBounds());
            }
            if (!EMPTY_CLIP.equals(v.getClipBounds())) {
                v.setClipBounds(EMPTY_CLIP);
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                clipAllWithId(g.getChildAt(i), targetId, state);
            }
        }
    }

    private static void restoreClippedIcons(State state) {
        if (state == null || state.clippedIcons.isEmpty()) return;
        for (Map.Entry<View, Rect> e : state.clippedIcons.entrySet()) {
            View v = e.getKey();
            if (v != null && EMPTY_CLIP.equals(v.getClipBounds())) {
                v.setClipBounds(e.getValue());
            }
        }
        state.clippedIcons.clear();
    }

    private static ViewGroup findOverlay(Activity activity) {
        try {
            View decor = activity.getWindow().getDecorView();
            if (!(decor instanceof ViewGroup)) return null;
            ViewGroup g = (ViewGroup) decor;
            for (int i = g.getChildCount() - 1; i >= 0; i--) {
                View child = g.getChildAt(i);
                if (child instanceof ViewGroup && child.isShown()
                        && OVERLAY_CLASS.equals(child.getClass().getName())) {
                    return (ViewGroup) child;
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static final class TouchSpyCallback implements Window.Callback {
        private final Activity activity;
        private final Window.Callback base;

        TouchSpyCallback(Activity activity, Window.Callback base) {
            this.activity = activity;
            this.base = base;
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            if (event == null) return base.dispatchTouchEvent(null);
            try {
                return handleTouch(activity, event, base);
            } catch (Throwable ignored) {
                return base.dispatchTouchEvent(event);
            }
        }

        @Override public boolean dispatchKeyEvent(KeyEvent e) { return base.dispatchKeyEvent(e); }
        @Override public boolean dispatchKeyShortcutEvent(KeyEvent e) { return base.dispatchKeyShortcutEvent(e); }
        @Override public boolean dispatchTrackballEvent(MotionEvent e) { return base.dispatchTrackballEvent(e); }
        @Override public boolean dispatchGenericMotionEvent(MotionEvent e) { return base.dispatchGenericMotionEvent(e); }
        @Override public boolean dispatchPopulateAccessibilityEvent(AccessibilityEvent e) { return base.dispatchPopulateAccessibilityEvent(e); }
        @Override public View onCreatePanelView(int f) { return base.onCreatePanelView(f); }
        @Override public boolean onCreatePanelMenu(int f, Menu m) { return base.onCreatePanelMenu(f, m); }
        @Override public boolean onPreparePanel(int f, View v, Menu m) { return base.onPreparePanel(f, v, m); }
        @Override public boolean onMenuOpened(int f, Menu m) { return base.onMenuOpened(f, m); }
        @Override public boolean onMenuItemSelected(int f, MenuItem i) { return base.onMenuItemSelected(f, i); }
        @Override public void onWindowAttributesChanged(WindowManager.LayoutParams a) { base.onWindowAttributesChanged(a); }
        @Override public void onContentChanged() { base.onContentChanged(); }
        @Override public void onWindowFocusChanged(boolean h) { base.onWindowFocusChanged(h); }
        @Override public void onAttachedToWindow() { base.onAttachedToWindow(); }
        @Override public void onDetachedFromWindow() { base.onDetachedFromWindow(); }
        @Override public void onPanelClosed(int f, Menu m) { base.onPanelClosed(f, m); }
        @Override public boolean onSearchRequested() { return base.onSearchRequested(); }
        @Override public boolean onSearchRequested(SearchEvent e) { return base.onSearchRequested(e); }
        @Override public ActionMode onWindowStartingActionMode(ActionMode.Callback c) { return base.onWindowStartingActionMode(c); }
        @Override public ActionMode onWindowStartingActionMode(ActionMode.Callback c, int t) { return base.onWindowStartingActionMode(c, t); }
        @Override public void onActionModeStarted(ActionMode m) { base.onActionModeStarted(m); }
        @Override public void onActionModeFinished(ActionMode m) { base.onActionModeFinished(m); }
    }
}
