package app.frgram.extension.instagram;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * Floating profile tabs pill under the profile top bar when Instagram's own tab row
 * scrolls away. Follows FRgram's Menu theme (Frosted Dark / Light / Auto, or Solid
 * Instagram / AMOLED) live via {@link FrostedGlassMenus}.
 */
@SuppressLint("ViewConstructor")
final class ProfileTabsPill extends View {

    static final int TALL_DP = 46;
    static final int SIDE_DP = 16;
    static final int WIDEST_DP = 440;
    static final int GAP_DP = 4;
    static final long MOVE_MS = 220L;
    private static final String ICON = "profile_tab_icon_view";

    private final boolean night;
    private final float density;
    private final ProfileBackdrop frost = new ProfileBackdrop("frgram-profile-tabs-glass");
    private final Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint marker = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF shape = new RectF();
    private final RectF line = new RectF();
    private WeakReference<ViewGroup> tabs;
    private boolean shown;
    private float at = -1f;
    private float from;
    private int to = -1;
    private long movedAt;
    private int pressed = -1;

    private boolean lastRimDark;
    private boolean lastRimSolid;
    private int lastRimWidth;

    ProfileTabsPill(Context context, ViewGroup tabs, boolean night) {
        super(context);
        this.night = night;
        this.tabs = new WeakReference<>(tabs);
        density = context.getResources().getDisplayMetrics().density;
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(Math.max(1f, density * 0.9f));
        setAlpha(0f);
        setVisibility(INVISIBLE);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
    }

    static int wide(int page, float density) {
        return Math.round(Math.min(page - 2 * SIDE_DP * density, WIDEST_DP * density));
    }

    void follow(ViewGroup tabs) {
        if (this.tabs.get() != tabs) this.tabs = new WeakReference<>(tabs);
    }

    void place(float top, float share) {
        if (getTranslationY() != top) setTranslationY(top);
        shown = share > 0.5f;
        if (getAlpha() != share) setAlpha(share);
        int visible = share > 0f ? VISIBLE : INVISIBLE;
        if (getVisibility() != visible) setVisibility(visible);
        if (visible == VISIBLE && getWidth() > 0) {
            if (!FrostedGlassMenus.isSolidTheme(getContext())) {
                frost.record(this, SystemClock.uptimeMillis());
            }
            invalidate();
        }
    }

    private List<View> each() {
        List<View> each = new ArrayList<>();
        ViewGroup tabsGroup = this.tabs.get();
        View strip = tabsGroup == null || tabsGroup.getChildCount() == 0 ? null : tabsGroup.getChildAt(0);
        for (int i = 0; strip instanceof ViewGroup && i < ((ViewGroup) strip).getChildCount(); i++) {
            View tab = ((ViewGroup) strip).getChildAt(i);
            if (tab.getVisibility() == VISIBLE) each.add(tab);
        }
        return each;
    }

    @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        shape.set(0, 0, width, height);
        updateRimShader(width, height, night, FrostedGlassMenus.isSolidTheme(getContext()));
    }

    private void updateRimShader(int width, int height, boolean darkFrost, boolean solid) {
        if (width <= 0 || height <= 0) return;
        lastRimDark = darkFrost;
        lastRimSolid = solid;
        lastRimWidth = width;
        if (solid) {
            rim.setShader(null);
            rim.setColor(darkFrost ? 0x26ffffff : 0x1a000000);
        } else if (darkFrost) {
            rim.setShader(new LinearGradient(0, 0, Math.min(width, height * 5f), height,
                    new int[]{0x80ffffff, 0x33ffffff, 0x22ffffff, 0x55ffffff},
                    new float[]{0f, 0.3f, 0.7f, 1f}, Shader.TileMode.CLAMP));
        } else {
            rim.setShader(new LinearGradient(0, 0, Math.min(width, height * 5f), height,
                    new int[]{0xb3ffffff, 0x4dffffff, 0x33ffffff, 0x80ffffff},
                    new float[]{0f, 0.3f, 0.7f, 1f}, Shader.TileMode.CLAMP));
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        float radius = shape.height() / 2f;
        Context ctx = getContext();
        boolean solid = FrostedGlassMenus.isSolidTheme(ctx);
        boolean darkFrost = FrostedGlassMenus.resolveDarkFrost(ctx, night);

        if (darkFrost != lastRimDark || solid != lastRimSolid || getWidth() != lastRimWidth) {
            updateRimShader(getWidth(), getHeight(), darkFrost, solid);
        }

        if (solid) {
            int solidBg = FrostedGlassMenus.resolveSolidColor(ctx, darkFrost);
            boolean amoled = FrostedGlassMenus.isAmoledTheme(ctx);
            tint.setColor(solidBg);
            canvas.drawRoundRect(shape, radius, radius, tint);
            marker.setColor(darkFrost ? (amoled ? 0x33ffffff : 0x38ffffff) : 0x22000000);
        } else {
            boolean blurred = frost.draw(canvas, shape, radius);
            if (darkFrost) {
                tint.setColor(blurred ? 0x66000000 : 0xe01c1c1e);
                marker.setColor(0x40ffffff);
            } else {
                tint.setColor(blurred ? 0x66ffffff : 0xe0ffffff);
                marker.setColor(0x29787880);
            }
            canvas.drawRoundRect(shape, radius, radius, tint);
        }

        List<View> each = each();
        int slots = slots(each);
        if (!each.isEmpty()) {
            float wide = shape.width() / slots;
            int chosen = -1;
            for (int i = 0; i < each.size(); i++) {
                if (each.get(i).isSelected()) chosen = i;
            }
            if (chosen >= 0) {
                float middle = slide(chosen);
                float inset = 4f * density;
                line.set(middle * wide + inset, inset, (middle + 1) * wide - inset, shape.height() - inset);
                canvas.drawRoundRect(line, line.height() / 2f, line.height() / 2f, marker);
            }
            // Ensure crisp icon contrast if the user picked a dark frost menu on light IG or vice versa.
            boolean recolor = (darkFrost != night);
            for (int i = 0; i < each.size(); i++) {
                View icon = ProfileCover.in(each.get(i), ICON);
                if (icon == null || icon.getWidth() <= 0) continue;
                int save = canvas.save();
                canvas.translate((i + 0.5f) * wide - icon.getWidth() / 2f,
                        (shape.height() - icon.getHeight()) / 2f);
                if (recolor && icon instanceof ImageView) {
                    ImageView iv = (ImageView) icon;
                    ColorFilter prev = iv.getColorFilter();
                    boolean sel = each.get(i).isSelected();
                    int tintColor = darkFrost ? (sel ? 0xFFFFFFFF : 0xB8FFFFFF) : (sel ? 0xFF111827 : 0x99111827);
                    iv.setColorFilter(new PorterDuffColorFilter(tintColor, PorterDuff.Mode.SRC_IN));
                    iv.draw(canvas);
                    iv.setColorFilter(prev);
                } else {
                    icon.draw(canvas);
                }
                canvas.restoreToCount(save);
            }
            ViewGroup row = tabs.get();
            for (int i = each.size(); row != null && i < slots; i++) {
                float slot = row.getWidth() / (float) slots;
                int save = canvas.save();
                canvas.translate((i + 0.5f) * wide - (i + 0.5f) * slot,
                        (shape.height() - row.getHeight()) / 2f);
                float keep = Math.min(slot, wide) / 2f - 4f * density;
                canvas.clipRect((i + 0.5f) * slot - keep, row.getHeight() * 0.2f,
                        (i + 0.5f) * slot + keep, row.getHeight() * 0.8f);
                row.draw(canvas);
                canvas.restoreToCount(save);
            }
        }

        float half = rim.getStrokeWidth() / 2f;
        line.set(shape);
        line.inset(half, half);
        canvas.drawRoundRect(line, radius - half, radius - half, rim);
    }

    private float slide(int chosen) {
        long now = SystemClock.uptimeMillis();
        if (at < 0f) {
            at = from = chosen;
            to = chosen;
        }
        if (to != chosen) {
            from = at;
            to = chosen;
            movedAt = now;
        }
        float share = Math.min(1f, (now - movedAt) / (float) MOVE_MS);
        at = from + (to - from) * (1f - (1f - share) * (1f - share));
        if (share < 1f) postInvalidateOnAnimation();
        return at;
    }

    private int slots(List<View> each) {
        ViewGroup row = tabs.get();
        if (row == null || each.isEmpty() || each.get(0).getWidth() <= 0) {
            return Math.max(1, each.size());
        }
        return slots(row.getWidth(), each.get(0).getWidth(), each.size());
    }

    static int slots(int row, int tab, int count) {
        return Math.max(count, Math.min(count + 2, Math.round(row / (float) tab)));
    }

    private void tapRow(int at, int slots) {
        ViewGroup row = tabs.get();
        if (row == null) return;
        long now = SystemClock.uptimeMillis();
        float x = (at + 0.5f) * row.getWidth() / slots;
        for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
            MotionEvent event = MotionEvent.obtain(now, now + (action == MotionEvent.ACTION_UP ? 40 : 0),
                    action, x, row.getHeight() / 2f, 0);
            row.dispatchTouchEvent(event);
            event.recycle();
        }
    }

    static int tabAt(float x, float width, int count) {
        if (count <= 0 || x < 0 || x >= width) return -1;
        return (int) (x / (width / count));
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override public boolean onTouchEvent(MotionEvent event) {
        if (!shown) return false;
        List<View> each = each();
        int over = event.getY() < 0 || event.getY() > getHeight()
                ? -1 : tabAt(event.getX(), getWidth(), slots(each));
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                pressed = over;
                return over >= 0;
            case MotionEvent.ACTION_UP:
                if (over >= 0 && over == pressed) {
                    performHapticFeedback(HapticFeedbackConstants.CONTEXT_CLICK);
                    if (over < each.size()) each.get(over).performClick();
                    else tapRow(over, slots(each));
                }
                pressed = -1;
                return true;
            case MotionEvent.ACTION_CANCEL:
                pressed = -1;
                return true;
            default:
                return true;
        }
    }

    @Override protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        frost.release();
    }
}
