package app.frgram.extension.settings;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Places a "FRgram settings" row at the top of Instagram's Settings and activity screen.
 */
@SuppressWarnings("unused")
public final class FrgramSettingsRow {

    private static final String SCREEN_ID = "screen_id";
    private static final String MAIN_SETTINGS_SCREEN = "MAIN_SETTINGS_SCREEN";
    private static final String TAG = "frgram_settings_row";

    private FrgramSettingsRow() {}

    /**
     * Wraps [screen] in a vertical column with the FRgram settings row at the top when [arguments]
     * belong to the main Settings and activity screen. Never throws.
     */
    public static View withSettingsRow(Bundle arguments, View screen) {
        if (screen == null || screen.getParent() != null) return screen;
        try {
            if (!isMainScreen(arguments)) return screen;
            Context context = screen.getContext();
            Colors colors = Colors.of(context);

            LinearLayout column = new LinearLayout(context);
            column.setOrientation(LinearLayout.VERTICAL);
            column.setBackgroundColor(colors.background);

            column.addView(buildRow(context, colors), new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            View divider = new View(context);
            divider.setBackgroundColor(colors.divider);
            column.addView(divider, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));

            column.addView(screen, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));
            return column;
        } catch (Throwable ignored) {
            return screen;
        }
    }

    @SuppressWarnings("deprecation")
    private static boolean isMainScreen(Bundle arguments) {
        if (arguments == null) return false;
        Object screen = arguments.getSerializable(SCREEN_ID);
        return screen instanceof Enum && MAIN_SETTINGS_SCREEN.equals(((Enum<?>) screen).name());
    }

    private static View buildRow(Context context, Colors colors) {
        LinearLayout row = new LinearLayout(context);
        row.setTag(TAG);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(context, 56));
        row.setPaddingRelative(dp(context, 16), dp(context, 8), dp(context, 16), dp(context, 8));
        row.setBackground(new RippleDrawable(
                ColorStateList.valueOf((colors.summary & 0x00FFFFFF) | 0x40000000),
                null,
                new ColorDrawable(0xFFFFFFFF)));
        row.setClickable(true);
        row.setFocusable(true);

        ImageView icon = new ImageView(context);
        int iconSize = dp(context, 24);
        icon.setImageDrawable(new SlidersIcon(colors.title, dp(context, 2)));
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(iconSize, iconSize);
        iconParams.setMarginEnd(dp(context, 16));
        row.addView(icon, iconParams);

        TextView title = new TextView(context);
        title.setText("FRgram settings");
        title.setTextColor(colors.title);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        row.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageView chevron = new ImageView(context);
        chevron.setImageDrawable(new ChevronDrawable(colors.summary, dp(context, 2)));
        chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(chevron, new LinearLayout.LayoutParams(dp(context, 16), dp(context, 24)));

        row.setOnClickListener(v -> {
            Activity activity = activityOf(v.getContext());
            if (activity != null) {
                FrgramSettings.showDialog(activity);
            }
        });
        return row;
    }

    private static Activity activityOf(Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) return (Activity) context;
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }

    private static int dp(Context context, int value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics()));
    }

    private static final class Colors {
        final int background;
        final int title;
        final int summary;
        final int divider;

        private Colors(int background, int title, int summary, int divider) {
            this.background = background;
            this.title = title;
            this.summary = summary;
            this.divider = divider;
        }

        static Colors of(Context context) {
            int night = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            boolean dark = night == Configuration.UI_MODE_NIGHT_YES;
            return new Colors(
                    themeColor(context, android.R.attr.colorBackground, dark ? 0xFF000000 : 0xFFFFFFFF),
                    themeColor(context, android.R.attr.textColorPrimary, dark ? 0xFFF5F5F5 : 0xFF0C1014),
                    themeColor(context, android.R.attr.textColorSecondary, dark ? 0xFFA8A8A8 : 0xFF737373),
                    dark ? 0xFF262626 : 0xFFDBDBDB);
        }

        private static int themeColor(Context context, int attr, int fallback) {
            TypedArray a = context.obtainStyledAttributes(new int[]{attr});
            try {
                return a.getColor(0, fallback);
            } finally {
                a.recycle();
            }
        }
    }

    /** Simple 2-line sliders icon drawn in code so no APK drawable resources are required. */
    private static final class SlidersIcon extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        SlidersIcon(int color, float stroke) {
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(stroke);
            paint.setStrokeCap(Paint.Cap.ROUND);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            float w = b.width();
            float h = b.height();
            float y1 = b.top + h * 0.32f;
            float y2 = b.top + h * 0.68f;
            float left = b.left + w * 0.12f;
            float right = b.right - w * 0.12f;
            float r = w * 0.11f;
            float k1 = b.left + w * 0.65f;
            float k2 = b.left + w * 0.35f;

            canvas.drawLine(left, y1, k1 - r, y1, paint);
            canvas.drawLine(k1 + r, y1, right, y1, paint);
            canvas.drawCircle(k1, y1, r, paint);

            canvas.drawLine(left, y2, k2 - r, y2, paint);
            canvas.drawLine(k2 + r, y2, right, y2, paint);
            canvas.drawCircle(k2, y2, r, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class ChevronDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        ChevronDrawable(int color, float stroke) {
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(stroke);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            float dx = b.width() * 0.18f;
            float dy = b.height() * 0.22f;
            path.reset();
            path.moveTo(cx - dx, cy - dy);
            path.lineTo(cx + dx, cy);
            path.lineTo(cx - dx, cy + dy);
            canvas.drawPath(path, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
