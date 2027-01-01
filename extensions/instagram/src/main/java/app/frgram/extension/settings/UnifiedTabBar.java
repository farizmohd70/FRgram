package app.frgram.extension.settings;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Shared segmented pill tab bar ("FRgram | Hushgram") placed at the top of both
 * {@link FrgramSettings} and HushGram's SettingsDialog so the unified settings
 * experience behaves like one single two-tab screen.
 */
public final class UnifiedTabBar {

    public static final int TAB_FRGRAM = 0;
    public static final int TAB_HUSHGRAM = 1;

    private UnifiedTabBar() {}

    public static View create(Context context, int activeTab, boolean dark, int accentColor,
                              Runnable onSelectFrgram, Runnable onSelectHushgram) {
        LinearLayout outer = new LinearLayout(context);
        outer.setOrientation(LinearLayout.VERTICAL);
        int padH = dp(context, 14);
        int padTop = dp(context, 6);
        int padBottom = dp(context, 8);
        outer.setPadding(padH, padTop, padH, padBottom);

        LinearLayout track = new LinearLayout(context);
        track.setOrientation(LinearLayout.HORIZONTAL);
        track.setGravity(Gravity.CENTER_VERTICAL);
        int trackPad = dp(context, 3);
        track.setPadding(trackPad, trackPad, trackPad, trackPad);

        GradientDrawable trackBg = new GradientDrawable();
        trackBg.setColor(dark ? 0xFF161820 : 0xFFECEFF4);
        trackBg.setCornerRadius(dp(context, 14));
        trackBg.setStroke(Math.max(1, dp(context, 1)), dark ? 0xFF282D3A : 0xFFD8DEE8);
        track.setBackground(trackBg);

        TextView frTab = buildTab(context, "FRgram", activeTab == TAB_FRGRAM, dark, accentColor);
        TextView hgTab = buildTab(context, "Hushgram", activeTab == TAB_HUSHGRAM, dark, accentColor);

        frTab.setOnClickListener(v -> {
            if (activeTab != TAB_FRGRAM && onSelectFrgram != null) onSelectFrgram.run();
        });
        hgTab.setOnClickListener(v -> {
            if (activeTab != TAB_HUSHGRAM && onSelectHushgram != null) onSelectHushgram.run();
        });

        LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        track.addView(frTab, tlp);
        LinearLayout.LayoutParams tlp2 = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        track.addView(hgTab, tlp2);

        outer.addView(track, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return outer;
    }

    private static TextView buildTab(Context context, String label, boolean selected,
                                     boolean dark, int accentColor) {
        TextView tv = new TextView(context);
        tv.setText(label);
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
        tv.setTypeface(Typeface.create("sans-serif", selected ? Typeface.BOLD : Typeface.NORMAL));
        int vPad = dp(context, 8);
        tv.setPadding(dp(context, 12), vPad, dp(context, 12), vPad);

        if (selected) {
            int accent = accentColor != 0 ? (accentColor | 0xFF000000) : 0xFF5B8CFF;
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(dark ? blend(accent, 0xFF202430, 0.72f) : 0xFFFFFFFF);
            bg.setCornerRadius(dp(context, 11));
            bg.setStroke(Math.max(1, dp(context, 1)),
                    dark ? ((accent & 0x00FFFFFF) | 0x66000000) : 0x1A000000);
            tv.setBackground(bg);
            tv.setTextColor(dark ? 0xFFFFFFFF : accent);
            tv.setSelected(true);
        } else {
            tv.setBackground(null);
            tv.setTextColor(dark ? 0xFF9AA3B5 : 0xFF5E687A);
            tv.setSelected(false);
        }
        return tv;
    }

    private static int blend(int c1, int c2, float ratio) {
        float inv = 1f - ratio;
        int r = Math.round(Color.red(c1) * inv + Color.red(c2) * ratio);
        int g = Math.round(Color.green(c1) * inv + Color.green(c2) * ratio);
        int b = Math.round(Color.blue(c1) * inv + Color.blue(c2) * ratio);
        return Color.rgb(r, g, b);
    }

    private static int dp(Context context, float value) {
        return Math.round(TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics()));
    }
}
