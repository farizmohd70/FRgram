package app.frgram.extension.instagram;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.RatingBar;
import android.widget.SeekBar;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Replaces Instagram's indeterminate loading spinners with the 5-ring concentric
 * dot ripple animation, dynamically following HushGram's live accent colour.
 *
 * Pure Canvas vector rendering (no Lottie runtime or bundled JSON bloat), zero idle
 * CPU usage when invisible, and safe restoration when toggled off in FRgram Settings.
 */
public final class CustomLoadingSpinner {

    private static final String PREFS_FILE = "frgram_settings";
    private static final String KEY_ENABLED = "custom_loading_spinner";
    private static final int DEFAULT_ACCENT = 0xFF38BDF8;
    private static final long SCAN_INTERVAL_MS = 350L;
    private static final long ACCENT_CACHE_MS = 1200L;

    private static volatile boolean patchInstalled;
    private static volatile boolean installed;
    private static volatile Boolean cachedEnabled;
    private static volatile Context appContext;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final WeakHashMap<Activity, ScreenWatcher> watchers = new WeakHashMap<>();

    private static long lastAccentFetch;
    private static int cachedAccent = DEFAULT_ACCENT;

    private CustomLoadingSpinner() {}

    public static boolean isPatchInstalled() {
        return patchInstalled;
    }

    public static boolean isEnabled(Context context) {
        Boolean cached = cachedEnabled;
        if (cached != null) return cached;
        Context c = context != null ? context : appContext;
        if (c == null) return true;
        boolean val = c.getApplicationContext()
                .getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                .getBoolean(KEY_ENABLED, true);
        cachedEnabled = val;
        return val;
    }

    public static void setEnabled(Context context, boolean value) {
        cachedEnabled = value;
        Context c = context != null ? context : appContext;
        if (c != null) {
            c.getApplicationContext()
                    .getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .edit().putBoolean(KEY_ENABLED, value).apply();
        }
        for (ScreenWatcher w : new ArrayList<>(watchers.values())) {
            if (value) {
                w.scheduleScan(0L);
            } else {
                w.restoreAll();
            }
        }
    }

    public static void install(Context context) {
        patchInstalled = true;
        if (context == null) return;
        Context c = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        appContext = c;
        if (installed || !(c instanceof Application)) return;
        installed = true;
        ((Application) c).registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity a, Bundle b) {}
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityResumed(Activity a) {
                try {
                    ScreenWatcher w = watchers.get(a);
                    if (w == null) {
                        w = new ScreenWatcher(a);
                        watchers.put(a, w);
                    }
                    w.start();
                } catch (Throwable ignored) {}
            }
            @Override public void onActivityPaused(Activity a) {
                ScreenWatcher w = watchers.get(a);
                if (w != null) w.stop();
            }
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            @Override public void onActivityDestroyed(Activity a) {
                ScreenWatcher w = watchers.remove(a);
                if (w != null) w.restoreAll();
            }
        });
    }

    static int resolveAccent(Context context) {
        long now = SystemClock.uptimeMillis();
        if (now - lastAccentFetch < ACCENT_CACHE_MS) {
            return cachedAccent;
        }
        lastAccentFetch = now;
        try {
            Activity act = null;
            Context c = context;
            while (c instanceof android.content.ContextWrapper) {
                if (c instanceof Activity) {
                    act = (Activity) c;
                    break;
                }
                c = ((android.content.ContextWrapper) c).getBaseContext();
            }
            int accent = IosLikeAnimation.resolveHushGramAccentColor(act);
            if (accent != 0 && Color.alpha(accent) > 0) {
                cachedAccent = accent | 0xFF000000;
                return cachedAccent;
            }
        } catch (Throwable ignored) {}
        return cachedAccent;
    }

    private static boolean isSpinnerImageView(ImageView iv) {
        if (iv == null) return false;
        String cls = iv.getClass().getSimpleName();
        if (cls.contains("SpinnerImageView")
                || cls.contains("LoadingSpinner")
                || cls.contains("RefreshSpinner")
                || cls.contains("CircularProgressImageView")) {
            return true;
        }
        int id = iv.getId();
        if (id != View.NO_ID) {
            try {
                String name = iv.getResources().getResourceEntryName(id);
                if (name != null && (name.contains("loading_spinner")
                        || name.contains("spinner_image")
                        || name.contains("load_more_spinner")
                        || name.contains("listview_loading")
                        || name.contains("refresh_spinner")
                        || name.contains("progress_spinner")
                        || name.equals("spinner"))) {
                    return true;
                }
            } catch (Throwable ignored) {}
        }
        return false;
    }

    private static boolean isIndeterminateProgressBar(View v) {
        if (!(v instanceof ProgressBar)) return false;
        if (v instanceof SeekBar || v instanceof RatingBar) return false;
        ProgressBar pb = (ProgressBar) v;
        return pb.isIndeterminate();
    }

    private static final class SavedView {
        final Drawable original;
        final ColorFilter filter;
        final boolean isProgressBar;
        final AccentDotsDrawable ours;

        SavedView(Drawable original, ColorFilter filter, boolean isProgressBar, AccentDotsDrawable ours) {
            this.original = original;
            this.filter = filter;
            this.isProgressBar = isProgressBar;
            this.ours = ours;
        }

        void restore(View v) {
            ours.stop();
            if (isProgressBar && v instanceof ProgressBar) {
                ((ProgressBar) v).setIndeterminateDrawable(original);
            } else if (v instanceof ImageView) {
                ImageView iv = (ImageView) v;
                iv.setImageDrawable(original);
                iv.setColorFilter(filter);
            }
        }
    }

    private static final class ScreenWatcher implements ViewTreeObserver.OnGlobalLayoutListener, Runnable {
        private final Activity activity;
        private final WeakHashMap<View, SavedView> replaced = new WeakHashMap<>();
        private boolean running;
        private boolean scanPosted;

        ScreenWatcher(Activity activity) {
            this.activity = activity;
        }

        void start() {
            if (running) return;
            running = true;
            try {
                View decor = activity.getWindow().getDecorView();
                decor.getViewTreeObserver().addOnGlobalLayoutListener(this);
            } catch (Throwable ignored) {}
            scheduleScan(60L);
        }

        void stop() {
            running = false;
            scanPosted = false;
            MAIN.removeCallbacks(this);
            try {
                View decor = activity.getWindow().getDecorView();
                if (decor.getViewTreeObserver().isAlive()) {
                    decor.getViewTreeObserver().removeOnGlobalLayoutListener(this);
                }
            } catch (Throwable ignored) {}
        }

        @Override public void onGlobalLayout() {
            if (running && isEnabled(activity)) {
                scheduleScan(80L);
            }
        }

        void scheduleScan(long delayMs) {
            if (!running || scanPosted) return;
            scanPosted = true;
            MAIN.postDelayed(this, delayMs);
        }

        @Override public void run() {
            scanPosted = false;
            if (!running || activity.isFinishing() || activity.isDestroyed()) return;
            if (!isEnabled(activity)) {
                restoreAll();
                return;
            }
            try {
                View decor = activity.getWindow().getDecorView();
                scan(decor);
            } catch (Throwable ignored) {}
            // Periodic low-frequency check for dynamically shown/recycled spinners (e.g. feed load more).
            scheduleScan(SCAN_INTERVAL_MS);
        }

        private void scan(View v) {
            if (v == null || v.getVisibility() != View.VISIBLE) return;
            if (isIndeterminateProgressBar(v)) {
                ProgressBar pb = (ProgressBar) v;
                SavedView saved = replaced.get(pb);
                if (saved == null) {
                    AccentDotsDrawable d = new AccentDotsDrawable(pb);
                    Drawable orig = pb.getIndeterminateDrawable();
                    pb.setIndeterminateDrawable(d);
                    d.start();
                    replaced.put(pb, new SavedView(orig, null, true, d));
                } else if (pb.getIndeterminateDrawable() != saved.ours) {
                    pb.setIndeterminateDrawable(saved.ours);
                    saved.ours.start();
                } else if (!saved.ours.isRunning()) {
                    saved.ours.start();
                }
                return;
            }
            if (v instanceof ImageView && isSpinnerImageView((ImageView) v)) {
                ImageView iv = (ImageView) v;
                SavedView saved = replaced.get(iv);
                if (saved == null) {
                    AccentDotsDrawable d = new AccentDotsDrawable(iv);
                    Drawable orig = iv.getDrawable();
                    ColorFilter cf = iv.getColorFilter();
                    iv.clearAnimation();
                    iv.setColorFilter(null);
                    iv.setImageDrawable(d);
                    d.start();
                    replaced.put(iv, new SavedView(orig, cf, false, d));
                } else if (iv.getDrawable() != saved.ours) {
                    iv.clearAnimation();
                    iv.setColorFilter(null);
                    iv.setImageDrawable(saved.ours);
                    saved.ours.start();
                } else {
                    iv.clearAnimation();
                    if (!saved.ours.isRunning()) saved.ours.start();
                }
                return;
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                int count = g.getChildCount();
                for (int i = 0; i < count; i++) {
                    scan(g.getChildAt(i));
                }
            }
        }

        void restoreAll() {
            List<Map.Entry<View, SavedView>> entries = new ArrayList<>(replaced.entrySet());
            for (Map.Entry<View, SavedView> e : entries) {
                try {
                    e.getValue().restore(e.getKey());
                } catch (Throwable ignored) {}
            }
            replaced.clear();
        }
    }

    /**
     * 5-ring concentric dot ripple animation modeled after loading.json:
     *  - Ring counts: 8, 16, 24, 32, 42
     *  - Opacity ramp: 50%, 60%, 70%, 90%, 100%
     *  - Staggered outward breathing wave (1500ms half-cycle, 0.087 phase step per ring)
     *  - Live HushGram accent colour with subtle harmonic hue shift
     */
    public static final class AccentDotsDrawable extends Drawable implements Animatable {

        private static final int[] DOT_COUNTS = {8, 16, 24, 32, 42};
        private static final float[] RING_RADII = {0.18f, 0.36f, 0.55f, 0.74f, 0.93f};
        private static final float[] DOT_RADII = {0.042f, 0.040f, 0.046f, 0.050f, 0.054f};
        private static final float[] RING_OPACITIES = {0.50f, 0.60f, 0.70f, 0.90f, 1.00f};
        private static final float PHASE_STEP = 0.087f;
        private static final long CYCLE_MS = 1500L;
        private static final long COLOR_CYCLE_MS = 3000L;
        private static final long FRAME_MS = 16L;

        private final WeakReference<View> hostRef;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float[] hsvA = new float[3];
        private final float[] hsvB = new float[3];
        private final float[] hsvOut = new float[3];

        private boolean running;
        private int alpha = 255;
        private final Runnable tick = new Runnable() {
            @Override public void run() {
                if (!running) return;
                View host = hostRef.get();
                if (host == null || !host.isAttachedToWindow() || !host.isShown()) {
                    running = false;
                    return;
                }
                invalidateSelf();
                host.invalidate();
                MAIN.postDelayed(this, FRAME_MS);
            }
        };

        public AccentDotsDrawable(View host) {
            this.hostRef = new WeakReference<>(host);
            paint.setStyle(Paint.Style.FILL);
        }

        @Override public void start() {
            if (running) return;
            running = true;
            MAIN.removeCallbacks(tick);
            MAIN.post(tick);
        }

        @Override public void stop() {
            running = false;
            MAIN.removeCallbacks(tick);
        }

        @Override public boolean isRunning() {
            return running;
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            int w = b.width();
            int h = b.height();
            if (w <= 0 || h <= 0) return;

            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            float maxR = Math.min(w, h) * 0.46f;

            long now = SystemClock.uptimeMillis();
            float phase = (now % CYCLE_MS) / (float) CYCLE_MS;
            float colorPhase = (now % COLOR_CYCLE_MS) / (float) COLOR_CYCLE_MS;
            // Smooth 0 -> 1 -> 0 harmonic pulse synced to HushGram's live accent colour.
            float colorMix = 0.5f - 0.5f * (float) Math.cos(colorPhase * Math.PI * 2.0);

            View host = hostRef.get();
            int baseAccent = resolveAccent(host != null ? host.getContext() : appContext);
            Color.colorToHSV(baseAccent, hsvA);
            hsvB[0] = (hsvA[0] + 38f) % 360f;
            hsvB[1] = Math.min(1f, Math.max(0.55f, hsvA[1]));
            hsvB[2] = Math.min(1f, Math.max(0.85f, hsvA[2]));

            // Shortest-arc hue interpolation.
            float dh = hsvB[0] - hsvA[0];
            if (dh > 180f) dh -= 360f;
            if (dh < -180f) dh += 360f;
            hsvOut[0] = (hsvA[0] + dh * colorMix + 360f) % 360f;
            hsvOut[1] = hsvA[1] + (hsvB[1] - hsvA[1]) * colorMix;
            hsvOut[2] = hsvA[2] + (hsvB[2] - hsvA[2]) * colorMix;
            int ringColor = Color.HSVToColor(hsvOut);

            for (int r = 0; r < DOT_COUNTS.length; r++) {
                float p = (phase - r * PHASE_STEP + 1f) % 1f;
                // Smooth breathing wave matching Lottie scale 75% -> 90% -> 75% (normalized to 0.80 -> 1.00).
                float wave;
                if (p < 0.29f) {
                    wave = smoothstep(p / 0.29f);
                } else if (p < 0.65f) {
                    wave = 1f - smoothstep((p - 0.29f) / 0.36f);
                } else {
                    wave = 0f;
                }
                float scale = 0.80f + 0.20f * wave;
                float ringR = RING_RADII[r] * maxR * scale;
                float dotR = Math.max(1f, DOT_RADII[r] * maxR * (0.88f + 0.24f * wave));
                int ringAlpha = Math.round(RING_OPACITIES[r] * alpha);
                if (ringAlpha <= 0) continue;

                paint.setColor((ringColor & 0x00FFFFFF) | (ringAlpha << 24));
                int count = DOT_COUNTS[r];
                double step = (Math.PI * 2.0) / count;
                double rot = r * 0.12 + p * 0.08;
                for (int i = 0; i < count; i++) {
                    double angle = i * step + rot;
                    float x = cx + (float) Math.cos(angle) * ringR;
                    float y = cy + (float) Math.sin(angle) * ringR;
                    canvas.drawCircle(x, y, dotR, paint);
                }
            }
        }

        private static float smoothstep(float t) {
            if (t <= 0f) return 0f;
            if (t >= 1f) return 1f;
            return t * t * (3f - 2f * t);
        }

        @Override public void setAlpha(int a) {
            this.alpha = a;
            invalidateSelf();
        }

        @Override public void setColorFilter(ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
