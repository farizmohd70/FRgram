package app.frgram.extension.instagram;

import android.graphics.Canvas;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.os.Build;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

/**
 * Lightweight GPU-blurred backdrop recorder for profile overlays (Android 12+).
 * Falls back cleanly to false on older Android or if a recording fails, letting the
 * overlay draw its translucent tint instead.
 */
final class ProfileBackdrop {

    private static final float BLUR_DP = 12f;
    private static final int DOWNSAMPLE = 4;
    private static final long RECORD_EVERY_MS = 64L;
    private static final long RETRY_COOLDOWN_MS = 1500L;

    private final String name;
    private final Path clip = new Path();
    private RenderNode node;
    private boolean recorded;
    private long recordedAt;
    private long failedAt;
    private float lastX, lastY, nodePad;
    private float nodeLeft, nodeWide = 1f;
    private float areaLeft, areaTop;
    private int lastWidth, lastHeight;

    ProfileBackdrop(String name) {
        this.name = name;
    }

    void record(View overlay, long now) {
        record(overlay, null, now);
    }

    void record(View overlay, RectF area, long now) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return;
        if (failedAt != 0L && now - failedAt < RETRY_COOLDOWN_MS) return;

        ViewParent up = overlay.getParent();
        int width = area == null ? overlay.getWidth() : Math.round(area.width());
        int height = area == null ? overlay.getHeight() : Math.round(area.height());
        if (!(up instanceof ViewGroup) || width <= 0 || height <= 0) {
            recorded = false;
            return;
        }
        ViewGroup source = (ViewGroup) up;
        int index = source.indexOfChild(overlay);
        if (index <= 0) {
            recorded = false;
            return;
        }
        float x = overlay.getX() + (area == null ? 0f : area.left);
        float y = overlay.getY() + (area == null ? 0f : area.top);
        boolean same = recorded && x == lastX && y == lastY && width == lastWidth && height == lastHeight;
        if (same && now - recordedAt < RECORD_EVERY_MS) return;

        try {
            float density = overlay.getResources().getDisplayMetrics().density;
            float scale = 1f / DOWNSAMPLE;
            float pad = BLUR_DP * density;
            float left = Math.max(0f, x - pad);
            float wide = Math.min(source.getWidth(), x + width + pad) - left;
            if (wide <= 0f) {
                recorded = false;
                return;
            }
            float tall = height + 2f * pad;
            int nodeWidth = Math.max(1, (int) Math.ceil(wide * scale));
            int nodeHeight = Math.max(1, (int) Math.ceil(tall * scale));

            RenderNode backdrop = node;
            if (backdrop == null) {
                backdrop = new RenderNode(name);
                float blur = Math.max(1f, BLUR_DP * density * scale);
                ColorMatrix saturate = new ColorMatrix();
                saturate.setSaturation(1.45f);
                backdrop.setRenderEffect(RenderEffect.createChainEffect(
                        RenderEffect.createColorFilterEffect(new ColorMatrixColorFilter(saturate)),
                        RenderEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP)));
                node = backdrop;
            }
            backdrop.setPosition(0, 0, nodeWidth, nodeHeight);
            float top = y - pad;
            Canvas recording = backdrop.beginRecording(nodeWidth, nodeHeight);
            try {
                recording.scale(nodeWidth / wide, scale);
                recording.translate(-left, -top);
                recording.clipRect(left, top, left + wide, top + tall);
                for (int i = 0; i < index; i++) {
                    View sibling = source.getChildAt(i);
                    if (sibling.getVisibility() != View.VISIBLE
                            || sibling.getWidth() <= 0 || sibling.getHeight() <= 0) {
                        continue;
                    }
                    if (sibling instanceof SurfaceView || sibling instanceof TextureView) continue;
                    int save = recording.save();
                    recording.translate(sibling.getX(), sibling.getY());
                    try {
                        sibling.draw(recording);
                    } finally {
                        recording.restoreToCount(save);
                    }
                }
            } finally {
                backdrop.endRecording();
            }
            nodePad = pad;
            nodeLeft = left - x;
            nodeWide = wide / nodeWidth;
            areaLeft = area == null ? 0f : area.left;
            areaTop = area == null ? 0f : area.top;
            recorded = true;
            recordedAt = now;
            lastX = x;
            lastY = y;
            lastWidth = width;
            lastHeight = height;
            failedAt = 0L;
        } catch (Throwable ignored) {
            recorded = false;
            failedAt = now;
        }
    }

    boolean draw(Canvas canvas, RectF shape, float radius) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !recorded || node == null
                || !canvas.isHardwareAccelerated()) {
            return false;
        }
        int saved = canvas.save();
        try {
            if (radius > 0f) {
                clip.rewind();
                clip.addRoundRect(shape, radius, radius, Path.Direction.CW);
                canvas.clipPath(clip);
            } else {
                canvas.clipRect(shape);
            }
            canvas.translate(areaLeft + nodeLeft, areaTop - nodePad);
            canvas.scale(nodeWide, DOWNSAMPLE);
            canvas.drawRenderNode(node);
        } finally {
            canvas.restoreToCount(saved);
        }
        return true;
    }

    void release() {
        recorded = false;
        RenderNode held = node;
        node = null;
        if (held != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            held.discardDisplayList();
        }
    }
}
