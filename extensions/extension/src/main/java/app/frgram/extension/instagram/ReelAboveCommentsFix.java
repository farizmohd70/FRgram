package app.frgram.extension.instagram;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Matrix;
import android.graphics.Outline;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewOutlineProvider;
import android.view.ViewParent;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;

/**
 * Stabilizes HushGram's "Move comments up to the reel" on landscape reels.
 *
 * Root causes fixed:
 *  1) Delaying every correction by 150ms (or 32ms) leaves a visible black gap when opening
 *     comments and whenever Instagram re-lays out after tapping the mute button or reel.
 *  2) Blocking corrections during ANY touch (fingerDown) lets mute-button / reel taps
 *     momentarily drop the sheet before snapping it back.
 *  3) MOVES_PER_TOUCH = 3 gives up when Instagram's opening spring snaps back.
 *  4) Overshooting onto the reel causes a repeating bounce loop.
 *
 * Fix:
 *  - Runs enforceFlush() synchronously inside onLaidOut() (with a re-entrancy guard) so the
 *    sheet stays locked flush immediately on open and through mute-button / reel taps.
 *  - Only pauses enforcement when the sheet itself is actually being dragged downward
 *    (distinguishing real swipe-down dismiss from scrolling comments or tapping the reel/mute).
 *  - Resets HushGram's move counter when not dragging down and uses conservative reel-floor
 *    clamping so it sits completely still once flush.
 */
public final class ReelAboveCommentsFix {

    private static final String PREFS_FILE = "frgram_settings";
    private static final String KEY_ENABLED = "reel_above_comments_fix";
    private static final String HUSH_CLASS = "app.hushgram.extension.instagram.reels.ReelAboveComments";
    private static final int FLOOR_MAX_DP = 24;
    private static final int DRAG_SLOP_DP = 14;
    private static final int MAX_SYNC_ENFORCES = 4;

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
    private static boolean userDraggedSheetDown;
    private static boolean enforcing;
    private static int syncEnforces;
    private static int touchStartTop = -1;
    private static int lastSheetTop = -1;
    private static int currentSlopPx = 36;
    private static float lastEnforcedRatio = -1f;
    private static WeakReference<Object> activeManager = new WeakReference<>(null);
    private static float observedFloor;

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
    }

    public static void install(Context context) {
        patchInstalled = true;
        isEnabled(context);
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
        userDraggedSheetDown = false;
        touchStartTop = -1;
        lastSheetTop = -1;
        lastEnforcedRatio = -1f;
        syncEnforces = 0;
    }

    /** Prepended hook for ReelAboveComments.touch(Activity, MotionEvent). */
    public static void onTouch(Activity activity, MotionEvent event) {
        try {
            if (!patchInstalled || event == null) return;
            if (activity != null) {
                currentSlopPx = Math.max(
                        ViewConfiguration.get(activity).getScaledTouchSlop(),
                        Math.round(DRAG_SLOP_DP * activity.getResources().getDisplayMetrics().density)
                );
            }
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    fingerDown = true;
                    touchStartTop = lastSheetTop;
                    syncEnforces = 0;
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    fingerDown = false;
                    syncEnforces = 0;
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
            // Distinguish a real sheet swipe-down from scrolling comments or tapping reel/mute:
            // only a real sheet drag changes the sheet's own top coordinate downward while touching.
            if (!enforcing && fingerDown && touchStartTop >= 0 && top > touchStartTop + currentSlopPx) {
                userDraggedSheetDown = true;
            } else if (!enforcing && fingerDown && touchStartTop >= 0 && top < touchStartTop - currentSlopPx) {
                // User pulled sheet back up: re-enable flush lock.
                userDraggedSheetDown = false;
                lastEnforcedRatio = -1f;
            }
        } catch (Throwable ignored) {}
    }

    /** Prepended hook for ReelAboveComments.laidOut(Object). */
    public static void onLaidOut(Object manager) {
        try {
            if (!patchInstalled || manager == null) return;
            if (!isSheetOpen(manager)) {
                resetSessionState();
                return;
            }
            if (!enabled || userDraggedSheetDown) return;

            // Keep HushGram from giving up after 3 moves when Instagram's layout bounces back.
            resetHushMoves();
            // Synchronously snap flush right on layout so opening comments or tapping the
            // mute button / reel never flashes a gap frame.
            enforceFlush(manager);
        } catch (Throwable ignored) {}
    }

    private static void enforceFlush(Object manager) {
        if (enforcing || syncEnforces >= MAX_SYNC_ENFORCES) return;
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

            float density = media.getResources().getDisplayMetrics().density;
            float ratio = overrideFit(media, layoutTop, top, room, 2f * density, false);
            if (ratio <= 0f) {
                syncEnforces = 0;
                return;
            }
            if (lastEnforcedRatio > 0f && Math.abs(ratio - lastEnforcedRatio) < 0.002f) {
                // Already requested this exact ratio; let HushGram's short settle timer confirm.
                return;
            }

            enforcing = true;
            syncEnforces++;
            lastEnforcedRatio = ratio;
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

            // If user deliberately dragged the sheet down, leave swipe-down 100% alone.
            if (enabled && userDraggedSheetDown) {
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

            // Already flush within tolerance: sit completely still (zero bounce calls).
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
