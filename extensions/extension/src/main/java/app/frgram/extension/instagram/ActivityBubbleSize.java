package app.frgram.extension.instagram;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.TextUtils;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Scales Feed activity bubbles (like, repost, etc.) to one of 4 user-selected sizes
 * (1 larger, 3 smaller) while keeping their bottom-left anchor intact so they stay
 * cleanly aligned with FeedSeekbarFix and never overlap other controls.
 */
public final class ActivityBubbleSize {

    private static final String PREFS_FILE = "frgram_settings";
    private static final String KEY_ENABLED = "activity_bubble_size_enabled";
    private static final String KEY_SIZE_INDEX = "activity_bubble_size_idx";

    private static final String TOGGLE_CLASS = "app.hushgram.extension.instagram.feed.FeedSeekBar$Toggle";

    /** Exactly 4 size choices: only the first is bigger; the other three are smaller. */
    public static final String[] SIZE_LABELS = {
            "Large (118%)",
            "Compact (85%)",
            "Small (72%)",
            "Mini (58%)"
    };

    public static final float[] SIZE_SCALES = {
            1.18f,
            0.85f,
            0.72f,
            0.58f
    };

    private static final int DEFAULT_SIZE_INDEX = 1; // Compact (85%)

    private static volatile boolean patchInstalled;
    private static volatile boolean callbacksInstalled;
    private static volatile Context appContext;
    private static volatile Boolean cachedEnabled;
    private static volatile Integer cachedSizeIndex;

    private static int cachedListId = -1;
    private static int cachedMediaGroupId = -1;
    private static int cachedPagerId = -1;
    private static int cachedSheetId = -1;
    private static long lastScanMs;

    private static final int[] ROOT_LOC = new int[2];
    private static final int[] TMP_LOC = new int[2];
    private static final List<View> mediaBuf = new ArrayList<>(6);
    private static final List<View> bubbleBuf = new ArrayList<>(8);
    private static final Set<View> scaledViews = Collections.newSetFromMap(new WeakHashMap<>());
    private static final WeakHashMap<Activity, ViewTreeObserver.OnPreDrawListener> watchers =
            new WeakHashMap<>();

    private ActivityBubbleSize() {}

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
            @Override public void onActivityCreated(Activity a, Bundle b) { attach(a); }
            @Override public void onActivityStarted(Activity a) { attach(a); }
            @Override public void onActivityResumed(Activity a) { attach(a); }
            @Override public void onActivityPaused(Activity a) {}
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            @Override public void onActivityDestroyed(Activity a) { detach(a); }
        });
        if (context instanceof Activity) {
            attach((Activity) context);
        }
    }

    public static boolean isEnabled(Context context) {
        Boolean cached = cachedEnabled;
        if (cached != null) return cached;
        Context c = context != null ? context : appContext;
        if (c == null) return true;
        boolean val = c.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, true);
        cachedEnabled = val;
        return val;
    }

    public static void setEnabled(Context context, boolean enabled) {
        cachedEnabled = enabled;
        Context c = context != null ? context : appContext;
        if (c != null) {
            c.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_ENABLED, enabled)
                    .apply();
        }
        if (!enabled) {
            restoreAll();
        }
    }

    public static int getSizeIndex(Context context) {
        Integer cached = cachedSizeIndex;
        if (cached != null) return clampIndex(cached);
        Context c = context != null ? context : appContext;
        if (c == null) return DEFAULT_SIZE_INDEX;
        SharedPreferences prefs = c.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE);
        int idx = clampIndex(prefs.getInt(KEY_SIZE_INDEX, DEFAULT_SIZE_INDEX));
        cachedSizeIndex = idx;
        return idx;
    }

    public static void setSizeIndex(Context context, int index) {
        int clamped = clampIndex(index);
        cachedSizeIndex = clamped;
        Context c = context != null ? context : appContext;
        if (c != null) {
            c.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .edit()
                    .putInt(KEY_SIZE_INDEX, clamped)
                    .apply();
        }
        // Trigger an immediate rescan on the next frame.
        lastScanMs = 0L;
    }

    public static float getScale(Context context) {
        return SIZE_SCALES[getSizeIndex(context)];
    }

    private static int clampIndex(int idx) {
        if (idx < 0) return 0;
        if (idx >= SIZE_SCALES.length) return SIZE_SCALES.length - 1;
        return idx;
    }

    private static void restoreAll() {
        for (View v : scaledViews) {
            if (v != null) {
                v.setScaleX(1f);
                v.setScaleY(1f);
            }
        }
        scaledViews.clear();
    }

    private static void attach(final Activity activity) {
        if (activity == null || activity.isFinishing() || watchers.containsKey(activity)) return;
        try {
            View decor = activity.getWindow().getDecorView();
            ViewTreeObserver.OnPreDrawListener listener = () -> {
                tick(activity);
                return true;
            };
            decor.getViewTreeObserver().addOnPreDrawListener(listener);
            watchers.put(activity, listener);
        } catch (Throwable ignored) {}
    }

    private static void detach(Activity activity) {
        if (activity == null) return;
        ViewTreeObserver.OnPreDrawListener l = watchers.remove(activity);
        if (l == null) return;
        try {
            View decor = activity.getWindow().getDecorView();
            if (decor.getViewTreeObserver().isAlive()) {
                decor.getViewTreeObserver().removeOnPreDrawListener(l);
            }
        } catch (Throwable ignored) {}
    }

    private static void ensureIds(Activity activity) {
        if (cachedListId < 0) {
            cachedListId = activity.getResources().getIdentifier("list", "id", activity.getPackageName());
        }
        if (cachedMediaGroupId < 0) {
            cachedMediaGroupId = activity.getResources().getIdentifier("media_group", "id", activity.getPackageName());
        }
        if (cachedPagerId < 0) {
            cachedPagerId = activity.getResources().getIdentifier("clips_viewer_view_pager", "id", activity.getPackageName());
        }
        if (cachedSheetId < 0) {
            cachedSheetId = activity.getResources().getIdentifier("layout_container_bottom_sheet", "id", activity.getPackageName());
        }
    }

    private static void tick(Activity activity) {
        try {
            if (!patchInstalled || activity == null || activity.isFinishing() || activity.isDestroyed()) {
                return;
            }
            if (!isEnabled(activity)) {
                if (!scaledViews.isEmpty()) restoreAll();
                return;
            }
            long now = SystemClock.uptimeMillis();
            if (now - lastScanMs < 180L) return;
            lastScanMs = now;

            ensureIds(activity);
            if (cachedMediaGroupId == 0) return;

            // Only scan while the Feed list is actually visible on screen (skips Reels, Stories, DMs, Profile).
            View feedList = cachedListId != 0 ? activity.findViewById(cachedListId) : null;
            if (!(feedList instanceof ViewGroup) || !feedList.isShown()) return;
            if (cachedPagerId > 0) {
                View pager = activity.findViewById(cachedPagerId);
                if (pager != null && pager.isShown()) return;
            }

            float scale = getScale(activity);
            float d = activity.getResources().getDisplayMetrics().density;

            mediaBuf.clear();
            findMediaGroups((ViewGroup) feedList, mediaBuf, 0);
            for (int i = 0; i < mediaBuf.size(); i++) {
                View mv = mediaBuf.get(i);
                if (mv instanceof ViewGroup) {
                    applyToMediaGroup(activity, (ViewGroup) mv, scale, d);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void findMediaGroups(View v, List<View> out, int depth) {
        if (depth > 14 || v == null || v.getVisibility() != View.VISIBLE) return;
        int id = v.getId();
        if (id != View.NO_ID && (id == cachedPagerId || id == cachedSheetId)) return;
        if (id == cachedMediaGroupId && v.getWidth() > 0 && v.getHeight() > 0) {
            out.add(v);
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                findMediaGroups(g.getChildAt(i), out, depth + 1);
            }
        }
    }

    private static void applyToMediaGroup(Activity activity, ViewGroup mediaGroup, float scale, float d) {
        int rw = mediaGroup.getWidth();
        int rh = mediaGroup.getHeight();
        if (rw <= 0 || rh <= 0) return;

        mediaGroup.getLocationInWindow(ROOT_LOC);
        bubbleBuf.clear();
        collectBubbles(activity, mediaGroup, rw, rh, d, bubbleBuf, 0);

        for (int i = 0; i < bubbleBuf.size(); i++) {
            View b = bubbleBuf.get(i);
            float targetPivotX = 0f;
            float targetPivotY = b.getHeight();
            if (Math.abs(b.getPivotX() - targetPivotX) > 0.5f) b.setPivotX(targetPivotX);
            if (Math.abs(b.getPivotY() - targetPivotY) > 0.5f) b.setPivotY(targetPivotY);
            if (Math.abs(b.getScaleX() - scale) > 0.005f || Math.abs(b.getScaleY() - scale) > 0.005f) {
                b.setScaleX(scale);
                b.setScaleY(scale);
            }
            scaledViews.add(b);
        }
    }

    private static void collectBubbles(Activity activity, View v, int rw, int rh, float d,
                                       List<View> out, int depth) {
        if (depth > 10 || v == null || v.getVisibility() != View.VISIBLE || v.getAlpha() <= 0.01f) {
            return;
        }
        if (v instanceof TextureView || v instanceof SurfaceView) return;
        if (isExcludedControl(activity, v)) return;

        if (depth > 0) {
            int vw = v.getWidth();
            int vh = v.getHeight();
            int minPx = Math.round(24f * d);
            int maxH = Math.round(120f * d);
            if (vw >= minPx && vh >= minPx && vw <= rw * 0.65f && vh <= maxH) {
                if (!containsExcludedControl(activity, v)) {
                    v.getLocationInWindow(TMP_LOC);
                    int left = TMP_LOC[0] - ROOT_LOC[0];
                    int top = TMP_LOC[1] - ROOT_LOC[1];
                    int baseBottom = top + vh - Math.round(v.getTranslationY());
                    if (left < rw * 0.55f && left + vw < rw * 0.80f && baseBottom > rh * 0.50f) {
                        if (!(v instanceof ViewGroup) || hasDrawableContent(v)) {
                            out.add(v);
                            return;
                        }
                    }
                }
            }
        }

        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                collectBubbles(activity, g.getChildAt(i), rw, rh, d, out, depth + 1);
            }
        }
    }

    private static boolean containsExcludedControl(Activity activity, View root) {
        if (root == null) return false;
        if (isExcludedControl(activity, root)) return true;
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (containsExcludedControl(activity, g.getChildAt(i))) return true;
            }
        }
        return false;
    }

    private static boolean isExcludedControl(Activity activity, View v) {
        String cn = v.getClass().getName();
        if (TOGGLE_CLASS.equals(cn) || cn.contains("SeekBar")) return true;

        int id = v.getId();
        if (id != View.NO_ID && id > 0) {
            try {
                String name = activity.getResources().getResourceEntryName(id).toLowerCase(Locale.US);
                if ("indicator_background_view".equals(name)
                        || name.contains("tag_indicator")
                        || name.contains("people_tag")
                        || "slideout_iconview_icon".equals(name)
                        || name.contains("mute")
                        || name.contains("sound_button")) {
                    return true;
                }
            } catch (Throwable ignored) {}
        }

        CharSequence desc = v.getContentDescription();
        if (desc != null) {
            String low = desc.toString().toLowerCase(Locale.US);
            if (low.contains("tag") || low.contains("people") || low.contains("person")
                    || low.contains("mute") || low.contains("unmute")
                    || low.contains("sound") || low.contains("audio")) {
                return true;
            }
        }
        return false;
    }

    private static boolean hasDrawableContent(View v) {
        if (v.getBackground() != null) return true;
        if (v instanceof ImageView) return ((ImageView) v).getDrawable() != null;
        if (v instanceof TextView) return !TextUtils.isEmpty(((TextView) v).getText());
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c.getVisibility() == View.VISIBLE && hasDrawableContent(c)) return true;
            }
        }
        return false;
    }
}
