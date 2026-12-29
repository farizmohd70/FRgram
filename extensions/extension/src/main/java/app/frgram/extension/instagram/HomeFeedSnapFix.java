package app.frgram.extension.instagram;

import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;

import java.lang.reflect.Method;
import java.util.WeakHashMap;

/**
 * Fixes HushGram's StatusBarRoom.backToTop and GlassReach.pad racing ahead of
 * MainFeedRecyclerView's layout pass when returning to the Home feed.
 */
public final class HomeFeedSnapFix {

    private static final WeakHashMap<View, Boolean> pendingGlassReachTop =
            new WeakHashMap<>();

    private HomeFeedSnapFix() {}

    public static void beforeGlassReachPad(View list, int gap) {
        if (list == null || gap <= 0) return;
        try {
            boolean atTop = isAtTop(list);
            pendingGlassReachTop.put(list, atTop);
        } catch (Throwable ignored) {}
    }

    public static void afterGlassReachPad(View list, int gap) {
        if (list == null || gap <= 0) return;
        try {
            Boolean wasAtTop = pendingGlassReachTop.remove(list);
            if (Boolean.TRUE.equals(wasAtTop)) {
                ensureBackToTop(list, gap);
            }
        } catch (Throwable ignored) {}
    }

    public static boolean ensureBackToTop(final View list, final int by) {
        if (list == null || by <= 0) return false;
        try {
            tryScrollBack(list, by);

            // Always monitor pre-draw for up to 500ms so any pending or second-pass
            // RecyclerView layout (from setPadding / tab switch) cannot leave item 0
            // snapped above paddingTop.
            final long startMs = SystemClock.uptimeMillis();
            final long deadline = startMs + 500L;
            final ViewTreeObserver.OnPreDrawListener[] preDrawRef =
                    new ViewTreeObserver.OnPreDrawListener[1];

            final Runnable cleanup = () -> {
                try {
                    if (preDrawRef[0] != null && list.getViewTreeObserver().isAlive()) {
                        list.getViewTreeObserver().removeOnPreDrawListener(preDrawRef[0]);
                        preDrawRef[0] = null;
                    }
                } catch (Throwable ignored) {}
            };

            preDrawRef[0] = () -> {
                long now = SystemClock.uptimeMillis();
                if (now > deadline || !list.isAttachedToWindow() || getScrollState(list) != 0) {
                    cleanup.run();
                    return true;
                }
                if (tryScrollBack(list, by) && now - startMs > 180L) {
                    cleanup.run();
                }
                return true;
            };

            if (list.getViewTreeObserver().isAlive()) {
                list.getViewTreeObserver().addOnPreDrawListener(preDrawRef[0]);
            }
            list.postDelayed(cleanup, 550L);
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isAtTop(View list) {
        if (!list.canScrollVertically(-1)) return true;
        if (list instanceof ViewGroup && ((ViewGroup) list).getChildCount() > 0) {
            View first = ((ViewGroup) list).getChildAt(0);
            if (first != null && first.getTop() >= list.getPaddingTop() - 2) {
                return true;
            }
        }
        return false;
    }

    private static int getScrollState(View list) {
        try {
            Method m = list.getClass().getMethod("getScrollState");
            Object res = m.invoke(list);
            if (res instanceof Integer) return (Integer) res;
        } catch (Throwable ignored) {}
        return 0;
    }

    private static boolean tryScrollBack(View list, int by) {
        if (!list.isAttachedToWindow()) return false;
        int padTop = list.getPaddingTop();
        if (padTop < by) return false;
        if (list instanceof ViewGroup && ((ViewGroup) list).getChildCount() > 0) {
            View first = ((ViewGroup) list).getChildAt(0);
            int firstTop = first.getTop();
            if (firstTop < padTop && list.canScrollVertically(-1)) {
                int delta = padTop - firstTop;
                list.scrollBy(0, -delta);
                return first.getTop() >= padTop;
            }
            return firstTop >= padTop;
        }
        if (list.canScrollVertically(-1)) {
            list.scrollBy(0, -by);
            return true;
        }
        return false;
    }
}
