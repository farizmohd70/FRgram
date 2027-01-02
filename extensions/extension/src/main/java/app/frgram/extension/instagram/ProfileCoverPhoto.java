package app.frgram.extension.instagram;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.ComposeShader;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Picture;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.ImageView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Draws a profile's cover photo behind its header, from the top of the screen down past
 * the action buttons, fading smoothly into the page background.
 */
final class ProfileCoverPhoto extends Drawable {

    interface BitmapCallback {
        void onBitmap(Bitmap bitmap);
    }

    static final long FADE_MS = 350L;

    private final int base;
    private final Paint now = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint before = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.DITHER_FLAG);
    private final Paint shade = new Paint(Paint.DITHER_FLAG);
    private final RectF place = new RectF();
    private Bitmap bitmap;
    private Bitmap last;
    private float above;
    private float end;
    private long shownAt;

    ProfileCoverPhoto(boolean night) {
        base = night ? 0x000000 : 0xFFFFFF;
    }

    void place(float above, float end) {
        if (this.above == above && this.end == end) return;
        this.above = above;
        this.end = end;
        make();
        invalidateSelf();
    }

    void show(Bitmap photo) {
        last = bitmap;
        bitmap = photo;
        shownAt = SystemClock.uptimeMillis();
        make();
        invalidateSelf();
    }

    @Override protected void onBoundsChange(Rect bounds) {
        make();
    }

    private void make() {
        Rect bounds = getBounds();
        place.set(bounds.left, bounds.top - above, bounds.right, bounds.top + end);
        if (place.width() <= 0 || place.height() <= 0) return;
        now.setShader(bitmap == null ? null : fading(bitmap));
        before.setShader(last == null ? null : fading(last));
        shade.setShader(new LinearGradient(0, place.top, 0, place.bottom,
                new int[]{0x80000000 | base, 0x26000000 | base, 0x1a000000 | base,
                        0x80000000 | base, 0x8c000000 | base, base},
                new float[]{0f, 0.2f, 0.36f, 0.6f, 0.85f, 1f}, Shader.TileMode.CLAMP));
    }

    private Shader fading(Bitmap photo) {
        BitmapShader picture = new BitmapShader(photo, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            picture.setFilterMode(BitmapShader.FILTER_MODE_LINEAR);
        }
        Matrix fill = new Matrix();
        fill.setValues(fill(photo.getWidth(), photo.getHeight(), place));
        picture.setLocalMatrix(fill);
        LinearGradient gone = new LinearGradient(0, place.top, 0, place.bottom,
                new int[]{0xff000000, 0xff000000, 0x8c000000, 0},
                new float[]{0f, 0.52f, 0.82f, 1f}, Shader.TileMode.CLAMP);
        return new ComposeShader(picture, gone, PorterDuff.Mode.DST_IN);
    }

    static float[] fill(int wide, int tall, RectF place) {
        float scale = Math.max(place.width() / wide, place.height() / tall);
        return new float[]{
                scale, 0, place.centerX() - wide * scale / 2f,
                0, scale, place.centerY() - tall * scale / 2f,
                0, 0, 1
        };
    }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final ExecutorService WORKER =
            Executors.newSingleThreadExecutor(work -> new Thread(work, "frgram-profile-cover"));

    static void copy(ImageView from, int wide, int tall, BitmapCallback then) {
        Drawable shown = from.getDrawable();
        Picture picture = new Picture();
        int safeTall = Math.max(1, tall);
        Canvas canvas = picture.beginRecording(wide, safeTall);
        canvas.scale(wide / (float) from.getWidth(), safeTall / (float) from.getHeight());
        if (shown != null) {
            canvas.translate(from.getPaddingLeft(), from.getPaddingTop());
            canvas.concat(from.getImageMatrix());
            shown.draw(canvas);
        }
        picture.endRecording();
        WORKER.execute(() -> {
            Bitmap made = null;
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    made = Bitmap.createBitmap(picture, wide, safeTall, Bitmap.Config.HARDWARE)
                            .copy(Bitmap.Config.ARGB_8888, false);
                } else {
                    Bitmap sw = Bitmap.createBitmap(wide, safeTall, Bitmap.Config.ARGB_8888);
                    new Canvas(sw).drawPicture(picture);
                    made = sw;
                }
            } catch (Throwable ignored) {}
            Bitmap ready = made;
            MAIN.post(() -> then.onBitmap(ready));
        });
    }

    static boolean flat(int[] pixels) {
        if (pixels.length == 0) return true;
        int r0 = (pixels[0] >> 16) & 255;
        int g0 = (pixels[0] >> 8) & 255;
        int b0 = pixels[0] & 255;
        int a0 = pixels[0] >>> 24;
        for (int pixel : pixels) {
            if (Math.abs(((pixel >> 16) & 255) - r0) > 6
                    || Math.abs(((pixel >> 8) & 255) - g0) > 6
                    || Math.abs((pixel & 255) - b0) > 6
                    || Math.abs((pixel >>> 24) - a0) > 6) {
                return false;
            }
        }
        return true;
    }

    @Override public void draw(Canvas canvas) {
        if (bitmap == null || place.width() <= 0) return;
        float shows = Math.min(1f, (SystemClock.uptimeMillis() - shownAt) / (float) FADE_MS);
        if (shows < 1f && last != null) canvas.drawRect(place, before);
        now.setAlpha(Math.round(255 * shows));
        canvas.drawRect(place, now);
        canvas.drawRect(place, shade);
        if (shows < 1f) {
            invalidateSelf();
        } else {
            last = null;
        }
    }

    @Override public void setAlpha(int alpha) {}
    @Override public void setColorFilter(ColorFilter filter) {}
    @Override public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
