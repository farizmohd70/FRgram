package app.frgram.extension;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

/** Simple Material You settings screen for the FRgram features (opened from the "FRgram" launcher icon). */
@SuppressWarnings("unused")
public class FrgramSettingsActivity extends Activity {

    private boolean dark;

    @Override
    protected void onCreate(Bundle state) {
        setTheme(android.R.style.Theme_DeviceDefault_DayNight);
        super.onCreate(state);
        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        final SharedPreferences sp = getSharedPreferences(FrgramLayout.PREFS, Context.MODE_PRIVATE);

        LinearLayout list = new LinearLayout(this);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(dp(20), dp(56), dp(20), dp(32));

        TextView title = text("FRgram", 36, color(31, 0xFF1C1B1F, 0xFFE6E1E5, "system_neutral1_900", "system_neutral1_50"));
        title.setPadding(dp(8), 0, 0, dp(4));
        list.addView(title);
        TextView sub = text("Instagram layout tweaks for Reels and Stories", 15, secondary());
        sub.setPadding(dp(8), 0, dp(8), dp(24));
        list.addView(sub);

        list.addView(row(sp, FrgramLayout.KEY_SEEKBAR, "Reels seek bar",
            "Rounded bar with equal side gaps, time at the right end"));
        list.addView(row(sp, FrgramLayout.KEY_LOWER, "Reels lower layout",
            "Move icons, caption and seek bar down (8dp under the bar when the nav bar is hidden)"));
        list.addView(row(sp, FrgramLayout.KEY_ROW, "Reels action row",
            "Like, comment, share and save in a row instead of the right column"));
        list.addView(row(sp, FrgramLayout.KEY_STORY, "Story layout",
            "Header and progress bar in the top black area, seek bar and time in the bottom one"));

        TextView note = text("Turning a feature off fully applies after you restart Instagram.", 13, secondary());
        note.setPadding(dp(8), dp(16), dp(8), 0);
        list.addView(note);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(color(31, 0xFFFFFBFE, 0xFF1C1B1F, "system_neutral1_10", "system_neutral1_900"));
        scroll.setFitsSystemWindows(false);
        scroll.addView(list);
        setContentView(scroll);
    }

    private View row(final SharedPreferences sp, final String key, String name, String summary) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(dp(20), dp(16), dp(20), dp(16));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(28));
        bg.setColor(color(31, 0xFFE8DEF8, 0xFF2B2930, "system_accent2_100", "system_neutral1_800"));
        card.setBackground(bg);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.bottomMargin = dp(10);
        card.setLayoutParams(lp);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(text(name, 17, color(31, 0xFF1C1B1F, 0xFFE6E1E5, "system_neutral1_900", "system_neutral1_50")));
        TextView s = text(summary, 13, secondary());
        s.setPadding(0, dp(2), 0, 0);
        texts.addView(s);
        card.addView(texts, new LinearLayout.LayoutParams(0, -2, 1f));

        Switch sw = new Switch(this);
        sw.setChecked(sp.getBoolean(key, true));
        sw.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override public void onCheckedChanged(CompoundButton b, boolean checked) {
                sp.edit().putBoolean(key, checked).apply();
            }
        });
        card.addView(sw);
        card.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View v) { sw.toggle(); }
        });
        return card;
    }

    private TextView text(String t, float sp, int color) {
        TextView v = new TextView(this);
        v.setText(t);
        v.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        v.setTextColor(color);
        return v;
    }

    private int secondary() {
        return color(31, 0xFF49454F, 0xFFCAC4D0, "system_neutral2_700", "system_neutral2_200");
    }

    /** Dynamic (Material You) colour on Android 12+, fixed fallback colour before that. */
    private int color(int minSdk, int lightFallback, int darkFallback, String lightName, String darkName) {
        if (Build.VERSION.SDK_INT >= minSdk) {
            int id = getResources().getIdentifier(dark ? darkName : lightName, "color", "android");
            if (id != 0) return getResources().getColor(id, getTheme());
        }
        return dark ? darkFallback : lightFallback;
    }

    private int dp(float v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
}
