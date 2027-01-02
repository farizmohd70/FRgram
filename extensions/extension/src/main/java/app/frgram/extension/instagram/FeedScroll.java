package app.frgram.extension.instagram;

import android.app.Activity;
import android.graphics.Rect;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewTreeObserver;

import java.util.WeakHashMap;

/**
 * Says whether a list is scrolling outside Reels. Many fixes search the whole window before each frame,
 * which makes a scroll stutter; they ask this first and wait, or look less often, until it has stopped.
 * With Reels on screen the answer is always no, so nothing changes there.
 */
public final class FeedScroll {

    private static final long QUIET_MS = 150;
    /** A list that never stops moving must not starve the fixes: one is let through this often. */
    private static final long LONGEST_MS = 3000;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final WeakHashMap<Activity, State> states = new WeakHashMap<>();

    private FeedScroll() {}

    private static final class State implements ViewTreeObserver.OnScrollChangedListener, Runnable {
        final java.lang.ref.WeakReference<Activity> activity;
        long last;
        long since;
        long looked;
        boolean reels;

        State(Activity activity) {
            this.activity = new java.lang.ref.WeakReference<>(activity);
        }

        @Override public void onScrollChanged() {
            long now = SystemClock.uptimeMillis();
            Activity a = this.activity.get();
            if (a == null) return;
            if (now - last > QUIET_MS) {
                since = now;
                looked = 0;
            }
            // Looked at again during a long scroll, as a swipe can bring Reels in.
            if (now - looked > 200) {
                looked = now;
                reels = reelsShown(a);
            }
            last = now;
            // One more frame once it stops, for the fixes that waited.
            MAIN.removeCallbacks(this);
            MAIN.postDelayed(this, QUIET_MS + 30);
        }

        @Override public void run() {
            Activity a = this.activity.get();
            if (a != null) a.getWindow().getDecorView().invalidate();
        }
    }

    public static boolean busy(Activity activity) {
        try {
            State state = states.get(activity);
            if (state == null) {
                state = new State(activity);
                states.put(activity, state);
                activity.getWindow().getDecorView().getViewTreeObserver().addOnScrollChangedListener(state);
                return false;
            }
            long now = SystemClock.uptimeMillis();
            if (state.reels || now - state.last > QUIET_MS) return false;
            if (now - state.since > LONGEST_MS) {
                state.since = now;
                return false;
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean reelsShown(Activity activity) {
        int id = activity.getResources().getIdentifier("clips_viewer_view_pager", "id", activity.getPackageName());
        View pager = id == 0 ? null : activity.findViewById(id);
        Rect seen = new Rect();
        return pager != null && pager.isShown() && pager.getGlobalVisibleRect(seen)
                && seen.width() > pager.getRootView().getWidth() / 2;
    }
}
