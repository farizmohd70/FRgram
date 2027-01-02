package app.frgram.extension.instagram;

import android.graphics.BlendMode;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.SystemClock;
import android.view.View;

/**
 * Blurred top-bar background on scrolled profile pages, seamlessly carrying the
 * edge behind the bar and status clock, and melting down behind the floating tabs pill.
 */
final class ProfileTopFrost extends Drawable {

    private final View bar;
    private final int base;
    private final ProfileBackdrop frost = new ProfileBackdrop("frgram-profile-top-frost");
    private final Paint tint = new Paint(Paint.DITHER_FLAG);
    private final Paint solid = new Paint();
    private final Paint even = new Paint();
    private final RectF whole = new RectF();
    private final RectF past = new RectF();
    private int above;
    private RenderNode soft;
    private int softTall;
    private float melt;
    private float shows;
    private float moved;

    ProfileTopFrost(View bar, boolean night) {
        this.bar = bar;
        this.base = night ? 0x000000 : 0xFFFFFF;
    }

    void melt(float melt) {
        if (Math.abs(this.melt - melt) < 0.5f) return;
        this.melt = melt;
        make();
    }

    void above(int above) {
        if (this.above == above) return;
        this.above = above;
        make();
    }

    @Override protected void onBoundsChange(Rect bounds) {
        make();
    }

    private void make() {
        Rect bounds = getBounds();
        whole.set(bounds.left, bounds.top - above - moved, bounds.right,
                Math.max(bounds.top, bounds.bottom) + Math.max(0f, -moved - bounds.height()));
        tint.setShader(new LinearGradient(0, whole.top, 0, whole.bottom,
                new int[]{0x99000000 | base, 0x80000000 | base, 0x40000000 | base},
                new float[]{0f, 0.6f, 1f}, Shader.TileMode.CLAMP));
        past.set(whole.left, whole.bottom, whole.right, whole.bottom + Math.min(melt, whole.height()));
        even.setColor(0x40000000 | base);
        invalidateSelf();
    }

    void show(float share) {
        float newMoved = Math.min(0f, bar.getY() - bar.getTop());
        if (this.moved != newMoved) {
            this.moved = newMoved;
            make();
        }
        float clamped = Math.max(0f, Math.min(1f, share));
        if (clamped > 0f && whole.height() > 0) {
            frost.record(bar, under(), SystemClock.uptimeMillis());
            invalidateSelf();
        }
        if (this.shows == clamped) return;
        this.shows = clamped;
        invalidateSelf();
    }

    private RectF under() {
        return new RectF(whole.left, whole.bottom, whole.right, whole.bottom + whole.height());
    }

    void release() {
        frost.release();
        if (soft != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            soft.discardDisplayList();
        }
        soft = null;
    }

    @Override public void draw(Canvas canvas) {
        if (shows <= 0f || whole.height() <= 0) return;
        int layer = shows < 1f
                ? canvas.saveLayerAlpha(whole.left, whole.top, whole.right,
                        Math.max(whole.bottom, past.bottom), Math.round(255 * shows))
                : canvas.save();
        solid.setColor(0xff000000 | base);
        canvas.drawRect(whole, solid);
        int turned = canvas.save();
        canvas.clipRect(whole);
        canvas.scale(1f, -1f, 0f, whole.bottom);
        boolean blurred = frost.draw(canvas, under(), 0f);
        canvas.restoreToCount(turned);
        if (blurred) canvas.drawRect(whole, tint);
        if (blurred && !past.isEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            melted(canvas);
        }
        canvas.restoreToCount(layer);
    }

    private void melted(Canvas canvas) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return;
        int wide = Math.round(past.width());
        int tall = Math.round(past.height());
        if (wide <= 0 || tall <= 0) return;
        if (soft == null) soft = new RenderNode("frgram-profile-top-melt");
        soft.setPosition(0, 0, wide, tall);
        if (softTall != tall) {
            softTall = tall;
            soft.setRenderEffect(RenderEffect.createBlendModeEffect(
                    RenderEffect.createOffsetEffect(0f, 0f),
                    RenderEffect.createShaderEffect(new LinearGradient(0, 0, 0, tall,
                            new int[]{0xff000000, 0xd9000000, 0x59000000, 0},
                            new float[]{0f, 0.4f, 0.75f, 1f}, Shader.TileMode.CLAMP)),
                    BlendMode.DST_IN));
        }
        Canvas inner = soft.beginRecording(wide, tall);
        try {
            inner.translate(-past.left, -past.top);
            inner.drawRect(past, solid);
            frost.draw(inner, under(), 0f);
            inner.drawRect(past, even);
        } finally {
            soft.endRecording();
        }
        int saved = canvas.save();
        canvas.translate(past.left, past.top);
        canvas.drawRenderNode(soft);
        canvas.restoreToCount(saved);
    }

    @Override public void setAlpha(int alpha) {}
    @Override public void setColorFilter(ColorFilter filter) {}
    @Override public int getOpacity() {
        return PixelFormat.TRANSLUCENT;
    }
}
