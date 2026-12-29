package app.frgram.extension.instagram;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

/**
 * Dialog to adjust HushGram's tab_bar height (36–84 dp, default 52 dp) with live preview.
 */
public final class TabBarHeightDialog {

    private TabBarHeightDialog() {}

    public static void show(Activity activity, Runnable onDismiss) {
        if (activity == null || activity.isFinishing()) return;
        new Session(activity, onDismiss).show();
    }

    private static final class Session {
        private final Activity activity;
        private final Dialog dialog;
        private final Runnable onDismiss;
        private int heightDp = 52;
        private Preview preview;
        private TextView heightLabel;
        private SeekBar heightSeek;
        private boolean updating;

        Session(Activity activity, Runnable onDismiss) {
            this.activity = activity;
            this.onDismiss = onDismiss;
            this.dialog = new Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar);
        }

        void show() {
            Window w = dialog.getWindow();
            if (w != null) {
                w.setStatusBarColor(0xFF09090C);
                w.setNavigationBarColor(0xFF09090C);
            }

            LinearLayout root = new LinearLayout(activity);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackgroundColor(0xFF09090C);
            root.setFitsSystemWindows(true);
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                if (Build.VERSION.SDK_INT >= 30) {
                    android.graphics.Insets sys = insets.getInsets(
                            WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                    v.setPadding(sys.left, sys.top, sys.right, sys.bottom);
                    return WindowInsets.CONSUMED;
                } else {
                    v.setPadding(
                            insets.getSystemWindowInsetLeft(),
                            insets.getSystemWindowInsetTop(),
                            insets.getSystemWindowInsetRight(),
                            insets.getSystemWindowInsetBottom()
                    );
                    return insets.consumeSystemWindowInsets();
                }
            });

            root.addView(buildTopBar(), new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            FrameLayout middle = new FrameLayout(activity);
            middle.setPadding(dp(16), dp(16), dp(16), dp(16));
            preview = new Preview(activity);
            FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            plp.gravity = Gravity.CENTER;
            middle.addView(preview, plp);
            root.addView(middle, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            root.addView(buildSliderPanel(), new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            if (onDismiss != null) {
                dialog.setOnDismissListener(d -> onDismiss.run());
            }
            dialog.setContentView(root);
            syncUi();
            dialog.show();
        }

        private View buildTopBar() {
            LinearLayout bar = new LinearLayout(activity);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            bar.setBackgroundColor(0xFF131319);
            int p = dp(10);
            bar.setPadding(p, p, p, p);

            bar.addView(pillButton("✕", 0xFF262630, 0xFFFFFFFF, v -> dialog.dismiss()));

            TextView title = new TextView(activity);
            title.setText("Tab Bar Height");
            title.setTextColor(0xFFFFFFFF);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            title.setTypeface(null, Typeface.BOLD);
            title.setPadding(dp(8), 0, dp(8), 0);
            bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            bar.addView(pillButton("Reset", 0xFF3A2226, 0xFFFF8A8A, v -> {
                heightDp = 52;
                syncUi();
            }));

            bar.addView(pillButton("Save", 0xFF0095F6, 0xFFFFFFFF, v -> dialog.dismiss()));
            return bar;
        }

        private View buildSliderPanel() {
            LinearLayout panel = new LinearLayout(activity);
            panel.setOrientation(LinearLayout.VERTICAL);
            panel.setBackgroundColor(0xFF131319);
            panel.setPadding(dp(16), dp(12), dp(16), dp(16));

            LinearLayout header = new LinearLayout(activity);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);

            TextView label = new TextView(activity);
            label.setText("Tab Bar Height");
            label.setTextColor(0xFFFFFFFF);
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            label.setTypeface(null, Typeface.BOLD);
            header.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            heightLabel = new TextView(activity);
            heightLabel.setTextColor(0xFF5CC4D0);
            heightLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            heightLabel.setTypeface(null, Typeface.BOLD);
            header.addView(heightLabel);
            panel.addView(header);

            LinearLayout controls = new LinearLayout(activity);
            controls.setOrientation(LinearLayout.HORIZONTAL);
            controls.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.topMargin = dp(6);
            controls.setLayoutParams(clp);

            controls.addView(pillButton("-1", 0xFF262630, 0xFFFFFFFF, v -> {
                heightDp = Math.max(36, heightDp - 1);
                syncUi();
            }));

            heightSeek = new SeekBar(activity);
            heightSeek.setMax(84 - 36);
            heightSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    if (updating || !fromUser) return;
                    heightDp = progress + 36;
                    syncUi();
                }
                @Override public void onStartTrackingTouch(SeekBar seekBar) {}
                @Override public void onStopTrackingTouch(SeekBar seekBar) {}
            });
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            slp.setMarginStart(dp(6));
            slp.setMarginEnd(dp(6));
            controls.addView(heightSeek, slp);

            controls.addView(pillButton("+1", 0xFF262630, 0xFFFFFFFF, v -> {
                heightDp = Math.min(84, heightDp + 1);
                syncUi();
            }));

            panel.addView(controls);
            return panel;
        }

        private void syncUi() {
            updating = true;
            if (heightSeek != null) {
                heightSeek.setProgress(heightDp - 36);
            }
            if (heightLabel != null) {
                heightLabel.setText(heightDp + " dp");
            }
            if (preview != null) {
                preview.setHeightDp(heightDp);
            }
            updating = false;
        }

        private Button pillButton(String text, int bgColor, int fgColor, View.OnClickListener click) {
            Button btn = new Button(activity);
            btn.setText(text);
            btn.setAllCaps(false);
            btn.setTextColor(fgColor);
            btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            btn.setTypeface(null, Typeface.BOLD);
            GradientDrawable d = new GradientDrawable();
            d.setColor(bgColor);
            d.setCornerRadius(dp(14));
            btn.setBackground(d);
            btn.setPadding(dp(10), dp(6), dp(10), dp(6));
            btn.setMinWidth(0);
            btn.setMinimumWidth(0);
            btn.setMinHeight(0);
            btn.setMinimumHeight(0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(dp(4));
            btn.setLayoutParams(lp);
            btn.setOnClickListener(click);
            return btn;
        }

        private int dp(int value) {
            return Math.round(TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, value, activity.getResources().getDisplayMetrics()));
        }
    }

    private static final class Preview extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final float density;
        private int heightDp = 52;

        Preview(Activity activity) {
            super(activity);
            this.density = activity.getResources().getDisplayMetrics().density;
            stroke.setStyle(Paint.Style.STROKE);
        }

        void setHeightDp(int heightDp) {
            this.heightDp = heightDp;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            paint.setColor(0xFF141820);
            rect.set(0, 0, w, h);
            c.drawRoundRect(rect, 18f * density, 18f * density, paint);

            float barH = heightDp * density;
            float barW = Math.min(w - 32f * density, 320f * density);
            float left = (w - barW) / 2f;
            float bottom = h - 24f * density;
            float top = bottom - barH;

            paint.setColor(0xCC1E242B);
            rect.set(left, top, left + barW, bottom);
            c.drawRoundRect(rect, barH / 2f, barH / 2f, paint);

            stroke.setColor(0x38FFFFFF);
            stroke.setStrokeWidth(1.2f * density);
            c.drawRoundRect(rect, barH / 2f, barH / 2f, stroke);

            float cy = (top + bottom) / 2f;
            for (int i = 0; i < 5; i++) {
                float cx = left + barW * (0.12f + i * 0.19f);
                if (i == 0) {
                    paint.setColor(0x26FFFFFF);
                    float capW = 42f * density;
                    float capH = Math.min(barH - 10f * density, 28f * density);
                    rect.set(cx - capW / 2f, cy - capH / 2f, cx + capW / 2f, cy + capH / 2f);
                    c.drawRoundRect(rect, capH / 2f, capH / 2f, paint);
                }
                paint.setColor(i == 0 ? 0xFF38BDF8 : 0x88FFFFFF);
                c.drawCircle(cx, cy, 7f * density, paint);
            }
        }
    }
}
