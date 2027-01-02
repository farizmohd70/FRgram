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
 * Why HushGram's stock implementation bounces ("there but not there"):
 *  1) MOVES_PER_TOUCH = 3 gives up after 3 adjustments when Instagram's sheet spring snaps back.
 *  2) When the sheet slightly overshoots onto the reel (gap < -slack), pushing it down makes
 *     Instagram re-center the reel lower, triggering a repeating bounce loop.
 *  3) SETTLE_MS = 150ms delays every correction long enough to visibly flash the black gap.
 *
 * Fix:
 *  - Tracks whether the user actually dragged the sheet itself downward (not scrolling comments).
 *    While the sheet is being swiped down or after a deliberate drag-down, stays out of the way
 *    so swipe-down dismiss behaves 100% normally.
 *  - Otherwise keeps the sheet locked flush under landscape reels with conservative reel-floor
 *    clamping so it neither bounces back down nor overshoots onto the reel.
 *  - Resets HushGram's move counter when needed so Instagram's opening spring can't leave a gap.
 */
public final class ReelAboveCommentsFix {

    private static final String PREFS_FILE = "frgram_settings";
    private static final String KEY_ENABLED = "reel_above_comments_fix";
    private static final String HUSH_CLASS = "app.hushgram.extension.instagram.reels.ReelAboveComments";
    private static final int FLOOR_MAX_DP = 24;
    private static final int DRAG_SLOP_DP = 14;

    private static volatile boolean patchInstalled;
    private static volatile boolean enabled = true;
    private static volatile boolean prefsLoaded;

    private static boolean hushResolved;
    private static Field movesField;
    private static Field reelFloorField;
    private static Method sheetOpenMethod;

    private static boolean fingerDown;
    private static boolean userDraggedSheetDown;
    private static int touchStartTop = -1;
    private static int lastSheetTop = -1;
    private static int currentSlopPx = 36;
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
            sheetOpenMethod = cls.getDeclaredMethod("sheetOpen", Object.class);
            sheetOpenMethod.setAccessible(true);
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
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    fingerDown = false;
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
                userDraggedSheetDown = false;
                touchStartTop = top;
            }
            lastSheetTop = top;
            // Distinguish a real sheet swipe-down from scrolling back up inside the comments list:
            // scrolling comments never changes the sheet's own top coordinate.
            if (fingerDown && touchStartTop >= 0 && top > touchStartTop + currentSlopPx) {
                userDraggedSheetDown = true;
            }
        } catch (Throwable ignored) {}
    }

    /** Prepended hook for ReelAboveComments.laidOut(Object). */
    public static void onLaidOut(Object manager) {
        try {
            if (!patchInstalled || manager == null) return;
            if (!isSheetOpen(manager)) {
                userDraggedSheetDown = false;
                touchStartTop = -1;
                lastSheetTop = -1;
                return;
            }
            if (enabled && !userDraggedSheetDown && !fingerDown) {
                // Keep HushGram from giving up after 3 moves when Instagram's spring bounces back.
                resetHushMoves();
            }
        } catch (Throwable ignored) {}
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
                // Fallback to HushGram's exact original behavior when toggle is off.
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

            // Already flush within tolerance: sit completely still (no bounce calls).
            float tightSlack = Math.max(slack, 2.5f * density);
            if (gap >= -tightSlack && gap <= tightSlack) {
                if (reel.top >= 0f && reel.top <= floorMax) {
                    observedFloor = Math.max(observedFloor, reel.top);
                    writeHushFloor(observedFloor);
                }
                return 0f;
            }

            // Only step back down if the sheet genuinely overlaps the reel video pixels.
            if (gap < -tightSlack) {
                float newFloor = reel.top;
                if (newFloor >= 0f && newFloor <= floorMax) {
                    writeHushFloor(Math.max(floor, newFloor));
                }
                float shownH = room - top + gap;
                return shownH > 0f ? shownH / room : 0f;
            }

            if (gap > top) return 0f;

            // Clamp upward delta cleanly against the observed top floor so it doesn't overshoot.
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
