package app.frgram.extension.instagram;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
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
 * Full-screen preview dialog to adjust the Glass refresh pill's width offset and height
 * with a live preview of the pill sitting right above the real floating nav bar.
 */
public final class GlassRefreshPillDialog {

    private GlassRefreshPillDialog() {}

    public static void show(Activity activity) {
        show(activity, null);
    }

    public static void show(Activity activity, Runnable onDismiss) {
        if (activity == null || activity.isFinishing()) return;
        new Session(activity, onDismiss).show();
    }

    private static final class Session {
        private final Activity activity;
        private final Dialog dialog;
        private final Runnable onDismiss;
        private int iconThickness = HushGramRowFix.DEFAULT_REFRESH_THICKNESS;
        private int cancelOffsetDp = HushGramRowFix.DEFAULT_REFRESH_CANCEL_OFFSET_DP;
        private int textGapDp = 2;
        private final int realNavWidthPx;
        private final int realNavHeightPx;
        private final int realScreenWidthPx;

        private PillNavPreview preview;
        private TextView thicknessLabel;
        private SeekBar thicknessSeek;
        private TextView cancelOffsetLabel;
        private SeekBar cancelOffsetSeek;
        private TextView textGapLabel;
        private SeekBar textGapSeek;
        private boolean updating;

        Session(Activity activity, Runnable onDismiss) {
            this.activity = activity;
            this.onDismiss = onDismiss;
            this.dialog = new Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar);

            float density = activity.getResources().getDisplayMetrics().density;
            int decorW = activity.getWindow().getDecorView().getWidth();
            this.realScreenWidthPx = decorW > 0 ? decorW : activity.getResources().getDisplayMetrics().widthPixels;
            this.realNavWidthPx = HushGramRowFix.computeNavBarPillWidthPx(activity, density);
            this.realNavHeightPx = HushGramRowFix.computeNavBarHeightPx(activity, density);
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

            FrameLayout middleHost = new FrameLayout(activity);
            middleHost.setPadding(dp(12), dp(8), dp(12), dp(8));

            preview = new PillNavPreview(activity, realScreenWidthPx, realNavWidthPx, realNavHeightPx);
            FrameLayout.LayoutParams plp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            plp.gravity = Gravity.CENTER;
            middleHost.addView(preview, plp);

            middleHost.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                int availW = (r - l) - dp(24);
                int availH = (b - t) - dp(16);
                if (availW <= 0 || availH <= 0) return;
                int targetW = Math.min(availW, Math.round(availH * 9f / 16f));
                int targetH = Math.min(availH, Math.round(targetW * 16f / 9f));
                ViewGroup.LayoutParams lp = preview.getLayoutParams();
                if (lp.width != targetW || lp.height != targetH) {
                    lp.width = targetW;
                    lp.height = targetH;
                    preview.setLayoutParams(lp);
                }
            });

            root.addView(middleHost, new LinearLayout.LayoutParams(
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
            title.setText("Refresh Pill Style");
            title.setTextColor(0xFFFFFFFF);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            title.setTypeface(null, Typeface.BOLD);
            title.setPadding(dp(8), 0, dp(8), 0);
            bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            bar.addView(pillButton("Reset", 0xFF3A2226, 0xFFFF8A8A, v -> {
                iconThickness = HushGramRowFix.DEFAULT_REFRESH_THICKNESS;
                cancelOffsetDp = HushGramRowFix.DEFAULT_REFRESH_CANCEL_OFFSET_DP;
                textGapDp = 2;
                syncUi();
            }));

            bar.addView(pillButton("Save", 0xFF0095F6, 0xFFFFFFFF, v -> dialog.dismiss()));
            return bar;
        }

        private View buildSliderPanel() {
            LinearLayout panel = new LinearLayout(activity);
            panel.setOrientation(LinearLayout.VERTICAL);
            panel.setBackgroundColor(0xFF131319);
            panel.setPadding(dp(16), dp(12), dp(16), dp(14));

            thicknessLabel = addSliderRow(panel, "Icon Thickness",
                    12, 45,
                    val -> { iconThickness = val; syncUi(); },
                    () -> { iconThickness = Math.max(12, iconThickness - 1); syncUi(); },
                    () -> { iconThickness = Math.min(45, iconThickness + 1); syncUi(); },
                    seek -> thicknessSeek = seek, false);

            cancelOffsetLabel = addSliderRow(panel, "Cancel Button Horizontal",
                    -48, 16,
                    val -> { cancelOffsetDp = val; syncUi(); },
                    () -> { cancelOffsetDp = Math.max(-48, cancelOffsetDp - 1); syncUi(); },
                    () -> { cancelOffsetDp = Math.min(16, cancelOffsetDp + 1); syncUi(); },
                    seek -> cancelOffsetSeek = seek, true);

            textGapLabel = addSliderRow(panel, "Refresh Icon-Text Gap",
                    -4, 16,
                    val -> { textGapDp = val; syncUi(); },
                    () -> { textGapDp = Math.max(-4, textGapDp - 1); syncUi(); },
                    () -> { textGapDp = Math.min(16, textGapDp + 1); syncUi(); },
                    seek -> textGapSeek = seek, true);

            return panel;
        }

        private interface IntConsumer { void accept(int value); }
        private interface SeekConsumer { void accept(SeekBar seek); }

        private TextView addSliderRow(LinearLayout panel, String title, int min, int max,
                                      IntConsumer onValue, Runnable onDec, Runnable onInc,
                                      SeekConsumer seekOut, boolean topGap) {
            LinearLayout header = new LinearLayout(activity);
            header.setOrientation(LinearLayout.HORIZONTAL);
            header.setGravity(Gravity.CENTER_VERTICAL);
            if (topGap) {
                LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                hlp.topMargin = dp(10);
                header.setLayoutParams(hlp);
            }

            TextView label = new TextView(activity);
            label.setText(title);
            label.setTextColor(0xFFFFFFFF);
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            label.setTypeface(null, Typeface.BOLD);
            header.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView valLabel = new TextView(activity);
            valLabel.setTextColor(0xFF5CC4D0);
            valLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            valLabel.setTypeface(null, Typeface.BOLD);
            header.addView(valLabel);

            panel.addView(header);

            LinearLayout controls = new LinearLayout(activity);
            controls.setOrientation(LinearLayout.HORIZONTAL);
            controls.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            clp.topMargin = dp(4);
            controls.setLayoutParams(clp);

            controls.addView(pillButton("-1", 0xFF262630, 0xFFFFFFFF, v -> onDec.run()));

            SeekBar seek = new SeekBar(activity);
            seek.setMax(max - min);
            seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                @Override public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                    if (updating || !fromUser) return;
                    onValue.accept(progress + min);
                }
                @Override public void onStartTrackingTouch(SeekBar seekBar) {}
                @Override public void onStopTrackingTouch(SeekBar seekBar) {}
            });
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            slp.setMarginStart(dp(6));
            slp.setMarginEnd(dp(6));
            controls.addView(seek, slp);
            seekOut.accept(seek);

            controls.addView(pillButton("+1", 0xFF262630, 0xFFFFFFFF, v -> onInc.run()));
            panel.addView(controls);
            return valLabel;
        }

        private void syncUi() {
            updating = true;
            if (thicknessSeek != null) {
                thicknessSeek.setProgress(iconThickness - 12);
            }
            if (thicknessLabel != null) {
                thicknessLabel.setText(String.format(java.util.Locale.US, "%.1f px", iconThickness / 10f));
            }
            if (cancelOffsetSeek != null) {
                cancelOffsetSeek.setProgress(cancelOffsetDp - (-48));
            }
            if (cancelOffsetLabel != null) {
                cancelOffsetLabel.setText((cancelOffsetDp > 0 ? "+" : "") + cancelOffsetDp + " dp");
            }
            if (textGapSeek != null) {
                textGapSeek.setProgress(textGapDp - (-4));
            }
            if (textGapLabel != null) {
                textGapLabel.setText(textGapDp + " dp");
            }
            if (preview != null) {
                preview.setParams(iconThickness, cancelOffsetDp, textGapDp);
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

    /**
     * Live 9:16 feed preview showing the real floating nav bar proportions and the
     * Glass refresh pill directly above it.
     */
    private static final class PillNavPreview extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final float navWidthRatio;
        private final float navHeightRatio;
        private final float density;
        private final int realScreenWidthPx;
        private int iconThickness = HushGramRowFix.DEFAULT_REFRESH_THICKNESS;
        private int cancelOffsetDp = HushGramRowFix.DEFAULT_REFRESH_CANCEL_OFFSET_DP;
        private int textGapDp = 2;

        PillNavPreview(Context context, int realScreenW, int realNavW, int realNavH) {
            super(context);
            this.density = context.getResources().getDisplayMetrics().density;
            this.realScreenWidthPx = Math.max(1, realScreenW);
            this.navWidthRatio = Math.max(0.5f, Math.min(0.98f, realNavW / (float) this.realScreenWidthPx));
            this.navHeightRatio = Math.max(24f, realNavH) / (float) this.realScreenWidthPx;
            strokePaint.setStyle(Paint.Style.STROKE);
        }

        void setParams(int iconThickness, int cancelOffsetDp, int textGapDp) {
            this.iconThickness = iconThickness;
            this.cancelOffsetDp = cancelOffsetDp;
            this.textGapDp = textGapDp;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float unit = w / 360f;
            float r = 16f * unit;

            // Feed background
            paint.setShader(new LinearGradient(0f, 0f, 0f, h, 0xFF101218, 0xFF07080B, Shader.TileMode.CLAMP));
            rect.set(0f, 0f, w, h);
            c.drawRoundRect(rect, r, r, paint);
            paint.setShader(null);

            strokePaint.setColor(0x33FFFFFF);
            strokePaint.setStrokeWidth(1.2f * unit);
            c.drawRoundRect(rect, r, r, strokePaint);

            // Feed post skeleton
            paint.setColor(0xFF1E293B);
            c.drawCircle(28f * unit, 36f * unit, 12f * unit, paint);
            rect.set(48f * unit, 30f * unit, 140f * unit, 42f * unit);
            c.drawRoundRect(rect, 5f * unit, 5f * unit, paint);

            paint.setColor(0xFF171C26);
            rect.set(12f * unit, 58f * unit, w - 12f * unit, h * 0.62f);
            c.drawRoundRect(rect, 10f * unit, 10f * unit, paint);

            // Real floating glass nav bar at bottom
            float navW = w * navWidthRatio;
            float navH = w * navHeightRatio;
            float navLeft = (w - navW) / 2f;
            float navBottom = h - 14f * unit;
            float navTop = navBottom - navH;

            paint.setColor(0xCC1E242B);
            rect.set(navLeft, navTop, navLeft + navW, navBottom);
            c.drawRoundRect(rect, navH / 2f, navH / 2f, paint);
            strokePaint.setColor(0x2EFFFFFF);
            strokePaint.setStrokeWidth(1f * unit);
            c.drawRoundRect(rect, navH / 2f, navH / 2f, strokePaint);

            for (int i = 0; i < 5; i++) {
                float cx = navLeft + navW * (0.12f + i * 0.19f);
                float cy = (navTop + navBottom) / 2f;
                if (i == 0) {
                    paint.setColor(0x26FFFFFF);
                    rect.set(cx - 20f * unit, cy - 11f * unit, cx + 20f * unit, cy + 11f * unit);
                    c.drawRoundRect(rect, 11f * unit, 11f * unit, paint);
                }
                paint.setColor(i == 0 ? 0xFF38BDF8 : 0x88FFFFFF);
                c.drawCircle(cx, cy, 6.5f * unit, paint);
            }

            // Glass refresh pill right above the nav bar (locked to 45dp height, 28dp icon, +4dp right shift)
            float pillW = Math.max(w * 0.55f, Math.min(w - 8f * unit, navW));
            float pillH = (HushGramRowFix.DEFAULT_REFRESH_HEIGHT_DP * density / realScreenWidthPx) * w;
            float pillLeft = (w - pillW) / 2f;
            float pillBottom = navTop - 10f * unit;
            float pillTop = pillBottom - pillH;
            float pillRadius = Math.min(24f * unit, pillH / 2f);

            paint.setShader(new LinearGradient(0f, pillTop, 0f, pillBottom,
                    0xB8242C35, 0xBF151B22, Shader.TileMode.CLAMP));
            rect.set(pillLeft, pillTop, pillLeft + pillW, pillBottom);
            c.drawRoundRect(rect, pillRadius, pillRadius, paint);
            paint.setShader(null);
            strokePaint.setColor(0x40FFFFFF);
            c.drawRoundRect(rect, pillRadius, pillRadius, strokePaint);

            float iconScale = HushGramRowFix.DEFAULT_REFRESH_ICON_DP / 20f;
            float pillCy = (pillTop + pillBottom) / 2f;
            textPaint.setStyle(Paint.Style.FILL);
            textPaint.setColor(0xFFF1F5F9);
            textPaint.setTextSize(11.5f * unit);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setTextAlign(Paint.Align.LEFT);
            c.drawText("Refresh this list?", pillLeft + 14f * unit, pillCy + 4f * unit, textPaint);

            float btnH = Math.min(pillH - 6f * unit, Math.max(24f * unit, 26f * iconScale * unit));
            float gapDeltaPx = ((textGapDp - 6) * density / realScreenWidthPx) * w;
            float refW = Math.max(48f * unit, (46f + 18f * iconScale) * unit + gapDeltaPx);
            float btnShiftPx = (HushGramRowFix.DEFAULT_REFRESH_BTN_OFFSET_DP * density / realScreenWidthPx) * w;
            float refRight = Math.min(pillLeft + pillW - 2f * unit, pillLeft + pillW - 8f * unit + btnShiftPx);
            float refLeft = refRight - refW;
            paint.setColor(0x26FFFFFF);
            rect.set(refLeft, pillCy - btnH / 2f, refRight, pillCy + btnH / 2f);
            c.drawRoundRect(rect, btnH / 2f, btnH / 2f, paint);

            textPaint.setColor(0xFF5CC4D0);
            textPaint.setTextSize(10f * unit);
            textPaint.setTextAlign(Paint.Align.CENTER);
            if (iconThickness > 19) {
                textPaint.setStyle(Paint.Style.FILL_AND_STROKE);
                textPaint.setStrokeWidth((iconThickness - 19) * 0.08f * unit);
            } else {
                textPaint.setStyle(Paint.Style.FILL);
            }
            c.drawText("↻", refLeft + 13f * iconScale * unit, pillCy + 4f * iconScale * unit, textPaint);
            textPaint.setStyle(Paint.Style.FILL);
            c.drawText("Refresh", rect.centerX() + 6f * iconScale * unit + gapDeltaPx / 2f, pillCy + 3.5f * unit, textPaint);

            float cancelShiftPx = (cancelOffsetDp * density / realScreenWidthPx) * w;
            float closeCx = refLeft - 6f * unit - btnH / 2f + cancelShiftPx;
            c.drawCircle(closeCx, pillCy, btnH / 2f, paint);
            strokePaint.setColor(0xFF5CC4D0);
            strokePaint.setStrokeCap(Paint.Cap.ROUND);
            strokePaint.setStrokeWidth((iconThickness / 10f) * 0.7f * unit);
            float xHalf = 4.2f * iconScale * unit;
            c.drawLine(closeCx - xHalf, pillCy - xHalf, closeCx + xHalf, pillCy + xHalf, strokePaint);
            c.drawLine(closeCx + xHalf, pillCy - xHalf, closeCx - xHalf, pillCy + xHalf, strokePaint);
            strokePaint.setStrokeCap(Paint.Cap.BUTT);
            textPaint.setTextAlign(Paint.Align.LEFT);
        }
    }
}
