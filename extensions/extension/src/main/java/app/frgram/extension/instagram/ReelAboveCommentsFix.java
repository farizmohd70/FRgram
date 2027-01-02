package app.frgram.extension.instagram;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Rect;
import android.graphics.RectF;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewOutlineProvider;
import android.view.ViewParent;
import android.view.ViewTreeObserver;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Built-in FRgram port & fix for HushGram's "Move comments up to the reel" on landscape reels.
 *
 * Overrides HushGram's own underReel() loop so it never fights this controller, even if the user
 * leaves HushGram's toggle on or turns it off.
 *
 * Fixes:
 *  1) Eliminates open & tap gap flashes by enforcing flush alignment inside a frame-level
 *     OnPreDrawListener (and synchronously inside onLaidOut()) before pixels draw.
 *  2) Removes the stale ratio guard that skipped re-applying when Instagram reset the sheet on
 *     mute-button or reel taps.
 *  3) Handles slight downward swipes cleanly: drags under the finger feel 100% native, a full
 *     swipe-down dismisses normally, and a slight accidental pull-down snaps back flush on release
 *     instead of leaving the black gap stuck open.
 */
public final class ReelAboveCommentsFix {

    private static final String PREFS_FILE = "frgram_settings";
    private static final String KEY_ENABLED = "reel_above_comments_fix";
    private static final String HUSH_CLASS = "app.hushgram.extension.instagram.reels.ReelAboveComments";
    private static final int FLOOR_MAX_DP = 24;
    private static final int DRAG_SLOP_DP = 10;
    private static final int DISMISS_MIN_DP = 110;
    private static final float DISMISS_ROOM_FRACTION = 0.22f;
    private static final int MAX_ENFORCES_PER_FRAME = 2;

    private static volatile boolean patchInstalled;
    private static volatile boolean enabled = true;
    private static volatile boolean prefsLoaded;

    private static boolean hushResolved;
    private static Field movesField;
    private static Field reelFloorField;
    private static Field lastBottomSheetField;
    private static Field lastTopField;
    private static Method sheetOpenMethod;
    private static Method mediaViewMethod;
    private static Method sheetTopMethod;
    private static Method sheetRoomMethod;
    private static Method moveSheetMethod;

    private static boolean fingerDown;
    private static boolean activelyDraggingDown;
    private static boolean userDismissing;
    private static boolean enforcing;
    private static int frameEnforces;
    private static int touchStartTop = -1;
    private static int lastSheetTop = -1;
    private static int lastRoom;
    private static int currentSlopPx = 28;
    private static float observedFloor;

    private static WeakReference<Object> activeManager = new WeakReference<>(null);
    private static WeakReference<View> watchedRoot = new WeakReference<>(null);
    private static ViewTreeObserver.OnPreDrawListener preDrawListener;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Runnable RESET_DISMISS_IF_STILL_OPEN = () -> {
        Object mgr = activeManager.get();
        if (mgr != null && isSheetOpen(mgr) && !fingerDown && !activelyDraggingDown) {
            userDismissing = false;
            frameEnforces = 0;
            enforceFlush(mgr);
        }
    };

    private ReelAboveCommentsFix() {}

    public static boolean isPatchInstalled() {
        return patchInstalled;
    }

    public static boolean isEnabled(Context context) {
        if (!prefsLoaded && context != null) {
            prefsLoaded = true;
            try {
                SharedPreferences sp = context.getApplicationContext()
                        .getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE);
                enabled = sp.getBoolean(KEY_ENABLED, true);
            } catch (Throwable ignored) {}
        }
        return enabled;
    }

    public static void setEnabled(Context context, boolean value) {
        enabled = value;
        prefsLoaded = true;
        if (context != null) {
            try {
                context.getApplicationContext()
                        .getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                        .edit().putBoolean(KEY_ENABLED, value).apply();
            } catch (Throwable ignored) {}
        }
        if (!value) {
            detachPreDraw();
            resetSessionState();
        }
    }

    public static void install(Context context) {
        patchInstalled = true;
        isEnabled(context);
    }

    /**
     * Replacement hook for HushGram's ReelAboveComments.underReel()Z.
     * Returns true to disable HushGram's own delayed loop whenever FRgram's port is enabled.
     */
    public static boolean shouldSuppressHushLoop() {
        return patchInstalled && enabled;
    }

    private static void ensureHushReflection() {
        if (hushResolved) return;
        hushResolved = true;
        try {
            Class<?> cls = Class.forName(HUSH_CLASS);
            movesField = cls.getDeclaredField("moves");
            movesField.setAccessible(true);
            reelFloorField = cls.getDeclaredField("reelFloor");
            reelFloorField.setAccessible(true);
            lastBottomSheetField = cls.getDeclaredField("lastBottomSheet");
            lastBottomSheetField.setAccessible(true);
            lastTopField = cls.getDeclaredField("lastTop");
            lastTopField.setAccessible(true);
            sheetOpenMethod = cls.getDeclaredMethod("sheetOpen", Object.class);
            sheetOpenMethod.setAccessible(true);
            mediaViewMethod = cls.getDeclaredMethod("mediaView", Object.class);
            mediaViewMethod.setAccessible(true);
            sheetTopMethod = cls.getDeclaredMethod("sheetTop", Object.class);
            sheetTopMethod.setAccessible(true);
            sheetRoomMethod = cls.getDeclaredMethod("sheetRoom", Object.class);
            sheetRoomMethod.setAccessible(true);
            moveSheetMethod = cls.getDeclaredMethod("moveSheet", Object.class, float.class);
            moveSheetMethod.setAccessible(true);
        } catch (Throwable ignored) {}
    }

    private static void resetHushMoves() {
        ensureHushReflection();
        if (movesField != null) {
            try {
                movesField.setInt(null, 0);
            } catch (Throwable ignored) {}
        }
    }

    private static float readHushFloor() {
        ensureHushReflection();
        if (reelFloorField != null) {
            try {
                return reelFloorField.getFloat(null);
            } catch (Throwable ignored) {}
        }
        return observedFloor;
    }

    private static void writeHushFloor(float value) {
        observedFloor = value;
        ensureHushReflection();
        if (reelFloorField != null) {
            try {
                reelFloorField.setFloat(null, value);
            } catch (Throwable ignored) {}
        }
    }

    private static boolean isSheetOpen(Object manager) {
        if (manager == null) return false;
        ensureHushReflection();
        if (sheetOpenMethod == null) return true;
        try {
            Object res = sheetOpenMethod.invoke(null, manager);
            return res instanceof Integer && ((Integer) res) != 0;
        } catch (Throwable ignored) {
            return true;
        }
    }

    private static Object getLastBottomSheet() {
        ensureHushReflection();
        if (lastBottomSheetField == null) return null;
        try {
            Object ref = lastBottomSheetField.get(null);
            if (ref instanceof WeakReference<?>) {
                return ((WeakReference<?>) ref).get();
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static int getLastTop() {
        ensureHushReflection();
        if (lastTopField == null) return lastSheetTop;
        try {
            return lastTopField.getInt(null);
        } catch (Throwable ignored) {
            return lastSheetTop;
        }
    }

    private static void resetSessionState() {
        MAIN.removeCallbacks(RESET_DISMISS_IF_STILL_OPEN);
        activelyDraggingDown = false;
        userDismissing = false;
        touchStartTop = -1;
        lastSheetTop = -1;
        frameEnforces = 0;
    }

    private static void attachPreDraw(Object manager) {
        if (manager == null) return;
        ensureHushReflection();
        if (mediaViewMethod == null) return;
        try {
            Object mediaObj = mediaViewMethod.invoke(null, manager);
            if (!(mediaObj instanceof View)) return;
            View root = ((View) mediaObj).getRootView();
            if (root == null) return;
            View prev = watchedRoot.get();
            if (prev == root && preDrawListener != null) return;
            detachPreDraw();
            preDrawListener = () -> {
                try {
                    frameEnforces = 0;
                    Object mgr = activeManager.get();
                    if (!enabled || mgr == null || !isSheetOpen(mgr)) {
                        detachPreDraw();
                        resetSessionState();
                        return true;
                    }
                    if (!activelyDraggingDown && !userDismissing) {
                        enforceFlush(mgr);
                    }
                } catch (Throwable ignored) {}
                return true;
            };
            root.getViewTreeObserver().addOnPreDrawListener(preDrawListener);
            watchedRoot = new WeakReference<>(root);
        } catch (Throwable ignored) {}
    }

    private static void detachPreDraw() {
        try {
            View prev = watchedRoot.get();
            if (prev != null && preDrawListener != null && prev.getViewTreeObserver().isAlive()) {
                prev.getViewTreeObserver().removeOnPreDrawListener(preDrawListener);
            }
        } catch (Throwable ignored) {}
        preDrawListener = null;
        watchedRoot.clear();
    }

    /** Prepended hook for ReelAboveComments.touch(Activity, MotionEvent). */
    public static void onTouch(Activity activity, MotionEvent event) {
        try {
            if (!patchInstalled || event == null) return;
            float density = activity != null ? activity.getResources().getDisplayMetrics().density : 2.75f;
            if (activity != null) {
                currentSlopPx = Math.max(
                        ViewConfiguration.get(activity).getScaledTouchSlop(),
                        Math.round(DRAG_SLOP_DP * density)
                );
            }
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    MAIN.removeCallbacks(RESET_DISMISS_IF_STILL_OPEN);
                    fingerDown = true;
                    activelyDraggingDown = false;
                    touchStartTop = lastSheetTop;
                    frameEnforces = 0;
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    fingerDown = false;
                    int dragDown = (touchStartTop >= 0 && lastSheetTop >= 0)
                            ? (lastSheetTop - touchStartTop) : 0;
                    int dismissMin = Math.round(DISMISS_MIN_DP * density);
                    int dismissThreshold = lastRoom > 0
                            ? Math.max(dismissMin, Math.round(lastRoom * DISMISS_ROOM_FRACTION))
                            : dismissMin;
                    if (activelyDraggingDown && dragDown >= dismissThreshold) {
                        // Genuine swipe-down to close: let dismiss complete natively.
                        userDismissing = true;
                        activelyDraggingDown = false;
                        // If the sheet is somehow still open after the fling, re-arm lock.
                        MAIN.removeCallbacks(RESET_DISMISS_IF_STILL_OPEN);
                        MAIN.postDelayed(RESET_DISMISS_IF_STILL_OPEN, 350L);
                    } else if (activelyDraggingDown) {
                        // Slight downward pull only: snap right back flush instead of leaving a gap.
                        activelyDraggingDown = false;
                        userDismissing = false;
                        frameEnforces = 0;
                        Object mgr = activeManager.get();
                        if (mgr != null && enabled && isSheetOpen(mgr)) {
                            enforceFlush(mgr);
                        }
                    } else {
                        // Normal tap (e.g. mute button / reel): enforce flush immediately.
                        frameEnforces = 0;
                        Object mgr = activeManager.get();
                        if (mgr != null && enabled && !userDismissing && isSheetOpen(mgr)) {
                            enforceFlush(mgr);
                        }
                    }
                    break;
                default:
                    break;
            }
        } catch (Throwable ignored) {}
    }

    /** Prepended hook for ReelAboveComments.sheetMoved(Object, int). */
    public static void onSheetMoved(Object manager, int top) {
        try {
            if (!patchInstalled || manager == null) return;
            Object prev = activeManager.get();
            if (prev != manager) {
                activeManager = new WeakReference<>(manager);
                resetSessionState();
                touchStartTop = top;
            }
            lastSheetTop = top;
            if (!enforcing && fingerDown && touchStartTop >= 0) {
                if (top > touchStartTop + currentSlopPx) {
                    activelyDraggingDown = true;
                } else if (top <= touchStartTop + currentSlopPx / 2) {
                    activelyDraggingDown = false;
                }
            }
        } catch (Throwable ignored) {}
    }

    /** Prepended hook for ReelAboveComments.laidOut(Object). */
    public static void onLaidOut(Object manager) {
        try {
            if (!patchInstalled || manager == null) return;
            if (!isSheetOpen(manager)) {
                detachPreDraw();
                resetSessionState();
                return;
            }
            if (activeManager.get() != manager) {
                activeManager = new WeakReference<>(manager);
                resetSessionState();
            }
            if (!enabled) {
                detachPreDraw();
                return;
            }
            attachPreDraw(manager);
            if (!activelyDraggingDown && !userDismissing) {
                resetHushMoves();
                frameEnforces = 0;
                enforceFlush(manager);
            }
        } catch (Throwable ignored) {}
    }

    private static void enforceFlush(Object manager) {
        if (enforcing || frameEnforces >= MAX_ENFORCES_PER_FRAME) return;
        ensureHushReflection();
        if (mediaViewMethod == null || sheetTopMethod == null
                || sheetRoomMethod == null || moveSheetMethod == null) {
            return;
        }
        try {
            Object bottomSheet = getLastBottomSheet();
            if (bottomSheet == null) return;
            Object mediaObj = mediaViewMethod.invoke(null, manager);
            if (!(mediaObj instanceof View)) return;
            View media = (View) mediaObj;
            Object layoutTopObj = sheetTopMethod.invoke(null, manager);
            if (!(layoutTopObj instanceof Integer)) return;
            int layoutTop = (Integer) layoutTopObj;
            int top = getLastTop();
            Object roomObj = sheetRoomMethod.invoke(null, bottomSheet);
            if (!(roomObj instanceof Integer)) return;
            int room = (Integer) roomObj;
            if (room <= 0) return;
            lastRoom = room;

            float density = media.getResources().getDisplayMetrics().density;
            float ratio = overrideFit(media, layoutTop, top, room, 2f * density, false);
            if (ratio <= 0f) return;

            enforcing = true;
            frameEnforces++;
            moveSheetMethod.invoke(null, bottomSheet, ratio);
        } catch (Throwable ignored) {
        } finally {
            enforcing = false;
        }
    }

    /** Replacement hook for ReelAboveComments.fit(View, int, int, int, float, boolean)F. */
    public static float overrideFit(View media, int layoutTop, int top, int room, float slack, boolean ours) {
        try {
            if (media == null || layoutTop < 0 || top < 0 || room <= 0
                    || media.getWidth() <= 0 || media.getHeight() <= 0) {
                return 0f;
            }
            ViewParent parent = media.getParent();
            if (!(parent instanceof View) || ((View) parent).getWidth() <= 0) return 0f;

            if (enabled && (activelyDraggingDown || userDismissing)) {
                return 0f;
            }

            int width = ((View) parent).getWidth();
            RectF reel = new RectF(shown(media));
            Matrix matrix = media.getMatrix();
            if (!matrix.isIdentity()) matrix.mapRect(reel);
            reel.offset(media.getLeft(), media.getTop());

            boolean wide = reel.left <= slack && reel.right >= width - slack;
            if (!wide) return 0f;

            float density = media.getResources().getDisplayMetrics().density;
            float floorMax = FLOOR_MAX_DP * density;
            float floor = Math.max(observedFloor, readHushFloor());
            float gap = layoutTop - reel.bottom;

            if (!enabled) {
                if (gap < -slack) {
                    if (!ours) return 0f;
                    if (reel.top >= 0f && reel.top <= floorMax) writeHushFloor(reel.top);
                    float shownH = room - top + gap;
                    return shownH > 0f ? shownH / room : 0f;
                }
                if (gap <= slack || gap > top) return 0f;
                float up = Math.min(gap + Math.max(0f, reel.top - floor), top);
                return (room - top + up) / room;
            }

            // Already flush within tolerance: sit dead still.
            float tightSlack = Math.max(slack, 2.5f * density);
            float overlapSlack = Math.max(tightSlack, 4f * density);
            if (gap >= -overlapSlack && gap <= tightSlack) {
                if (reel.top >= 0f && reel.top <= floorMax) {
                    observedFloor = Math.max(observedFloor, reel.top);
                    writeHushFloor(observedFloor);
                }
                return 0f;
            }

            // Only step back down if the sheet genuinely overlaps the reel video pixels.
            if (gap < -overlapSlack) {
                float newFloor = reel.top;
                if (newFloor >= 0f && newFloor <= floorMax) {
                    writeHushFloor(Math.max(floor, newFloor));
                }
                float shownH = room - top + gap;
                return shownH > 0f ? shownH / room : 0f;
            }

            if (gap > top) return 0f;

            float extraFromTop = Math.max(0f, reel.top - floor);
            float up = Math.min(gap + extraFromTop, top);
            float target = (room - top + up) / room;
            if (target <= 0f || target > 1f) return Math.min(1f, Math.max(0f, target));
            return target;
        } catch (Throwable ignored) {
            return 0f;
        }
    }

    private static Rect shown(View media) {
        Rect all = new Rect(0, 0, media.getWidth(), media.getHeight());
        ViewOutlineProvider provider = media.getOutlineProvider();
        if (provider == null || !media.getClipToOutline()) return all;
        Outline outline = new Outline();
        provider.getOutline(media, outline);
        Rect clip = new Rect();
        return outline.getRect(clip) && clip.intersect(all) ? clip : all;
    }
}
