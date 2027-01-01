package app.frgram.extension.instagram;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.DashPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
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
import android.widget.Switch;
import android.widget.TextView;

/**
 * Full-screen dialog with a real 9:16 Instagram Reels skeleton preview and a vertical
 * offset slider (-40dp to +40dp) to fine-tune HushGram's Reels button row position.
 */
public final class HushGramRowFixDialog {

    private HushGramRowFixDialog() {}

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
        private int offsetDp;
        private int buttonGapDp;
        private int countGapDp;
        private boolean storyMinimalReply;

        private ReelsSkeletonPreview preview;
        private Switch storyMinimalSwitch;
        private TextView offsetLabel;
        private SeekBar offsetSeek;
        private TextView buttonGapLabel;
        private SeekBar buttonGapSeek;
        private TextView countGapLabel;
        private SeekBar countGapSeek;
        private boolean updating;

        Session(Activity activity, Runnable onDismiss) {
            this.activity = activity;
            this.onDismiss = onDismiss;
            this.dialog = new Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar);
            this.offsetDp = HushGramRowFix.getVerticalOffsetDp(activity);
            this.buttonGapDp = HushGramRowFix.getButtonGapDp(activity);
            this.countGapDp = HushGramRowFix.getCountGapDp(activity);
            this.storyMinimalReply = HushGramRowFix.isStoryMinimalReply(activity);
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

            preview = new ReelsSkeletonPreview(activity);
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
            title.setText("Reels Row Position");
            title.setTextColor(0xFFFFFFFF);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            title.setTypeface(null, Typeface.BOLD);
            title.setPadding(dp(8), 0, dp(8), 0);
            bar.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            bar.addView(pillButton("Reset", 0xFF3A2226, 0xFFFF8A8A, v -> {
                offsetDp = 0;
                buttonGapDp = HushGramRowFix.DEFAULT_BUTTON_GAP_DP;
                countGapDp = 0;
                storyMinimalReply = false;
                syncUi();
            }));

            bar.addView(pillButton("Save", 0xFF0095F6, 0xFFFFFFFF, v -> {
                HushGramRowFix.setVerticalOffsetDp(activity, offsetDp);
                HushGramRowFix.setButtonGapDp(activity, buttonGapDp);
                HushGramRowFix.setCountGapDp(activity, countGapDp);
                HushGramRowFix.setStoryMinimalReply(activity, storyMinimalReply);
                dialog.dismiss();
            }));
            return bar;
        }

        private View buildSliderPanel() {
            LinearLayout panel = new LinearLayout(activity);
            panel.setOrientation(LinearLayout.VERTICAL);
            panel.setBackgroundColor(0xFF131319);
            panel.setPadding(dp(16), dp(10), dp(16), dp(12));

            LinearLayout storyRow = new LinearLayout(activity);
            storyRow.setOrientation(LinearLayout.HORIZONTAL);
            storyRow.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams strlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            strlp.bottomMargin = dp(10);
            storyRow.setLayoutParams(strlp);

            LinearLayout storyText = new LinearLayout(activity);
            storyText.setOrientation(LinearLayout.VERTICAL);

            TextView storyTitle = new TextView(activity);
            storyTitle.setText("Minimal Story reply bar");
            storyTitle.setTextColor(0xFFFFFFFF);
            storyTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            storyTitle.setTypeface(null, Typeface.BOLD);
            storyText.addView(storyTitle);

            TextView storySum = new TextView(activity);
            storySum.setText("Remove outline, add message icon & 1.3x muted text on Stories");
            storySum.setTextColor(0xFF9E9EA6);
            storySum.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
            storyText.addView(storySum);

            storyRow.addView(storyText, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            storyMinimalSwitch = new Switch(activity);
            storyMinimalSwitch.setOnCheckedChangeListener((btn, isChecked) -> {
                if (updating) return;
                storyMinimalReply = isChecked;
            });
            storyRow.addView(storyMinimalSwitch);
            storyRow.setOnClickListener(v -> storyMinimalSwitch.toggle());
            panel.addView(storyRow);

            offsetLabel = addSliderRow(panel, "Vertical Offset",
                    HushGramRowFix.MIN_OFFSET_DP, HushGramRowFix.MAX_OFFSET_DP,
                    val -> { offsetDp = val; syncUi(); },
                    () -> { offsetDp = Math.max(HushGramRowFix.MIN_OFFSET_DP, offsetDp - 1); syncUi(); },
                    () -> { offsetDp = Math.min(HushGramRowFix.MAX_OFFSET_DP, offsetDp + 1); syncUi(); },
                    seek -> offsetSeek = seek, false);

            buttonGapLabel = addSliderRow(panel, "Button Gap",
                    HushGramRowFix.MIN_BUTTON_GAP_DP, HushGramRowFix.MAX_BUTTON_GAP_DP,
                    val -> { buttonGapDp = val; syncUi(); },
                    () -> { buttonGapDp = Math.max(HushGramRowFix.MIN_BUTTON_GAP_DP, buttonGapDp - 1); syncUi(); },
                    () -> { buttonGapDp = Math.min(HushGramRowFix.MAX_BUTTON_GAP_DP, buttonGapDp + 1); syncUi(); },
                    seek -> buttonGapSeek = seek, true);

            countGapLabel = addSliderRow(panel, "Count Gap",
                    HushGramRowFix.MIN_COUNT_GAP_DP, HushGramRowFix.MAX_COUNT_GAP_DP,
                    val -> { countGapDp = val; syncUi(); },
                    () -> { countGapDp = Math.max(HushGramRowFix.MIN_COUNT_GAP_DP, countGapDp - 1); syncUi(); },
                    () -> { countGapDp = Math.min(HushGramRowFix.MAX_COUNT_GAP_DP, countGapDp + 1); syncUi(); },
                    seek -> countGapSeek = seek, true);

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
                hlp.topMargin = dp(8);
                header.setLayoutParams(hlp);
            }

            TextView label = new TextView(activity);
            label.setText(title);
            label.setTextColor(0xFFFFFFFF);
            label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            label.setTypeface(null, Typeface.BOLD);
            header.addView(label, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView valLabel = new TextView(activity);
            valLabel.setTextColor(0xFF7DD3FC);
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
            if (storyMinimalSwitch != null) {
                storyMinimalSwitch.setChecked(storyMinimalReply);
            }
            if (offsetSeek != null) {
                offsetSeek.setProgress(offsetDp - HushGramRowFix.MIN_OFFSET_DP);
            }
            if (offsetLabel != null) {
                String dir = offsetDp == 0 ? " (Username line)" : (offsetDp > 0 ? " (Lower)" : " (Higher)");
                String sign = offsetDp > 0 ? "+" : "";
                offsetLabel.setText(sign + offsetDp + " dp" + dir);
            }
            if (buttonGapSeek != null) {
                buttonGapSeek.setProgress(buttonGapDp - HushGramRowFix.MIN_BUTTON_GAP_DP);
            }
            if (buttonGapLabel != null) {
                buttonGapLabel.setText((buttonGapDp > 0 ? "+" : "") + buttonGapDp + " dp");
            }
            if (countGapSeek != null) {
                countGapSeek.setProgress(countGapDp - HushGramRowFix.MIN_COUNT_GAP_DP);
            }
            if (countGapLabel != null) {
                countGapLabel.setText((countGapDp > 0 ? "+" : "") + countGapDp + " dp");
            }
            if (preview != null) {
                preview.setParams(offsetDp, buttonGapDp, countGapDp);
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
     * Real 9:16 Instagram Reels skeleton canvas showing the top bar, center media skeleton,
     * story-ring PFP, @username + Follow, under-name lines, bottom nav bar, and the live
     * HushGram button row reacting to the vertical offset slider.
     */
    private static final class ReelsSkeletonPreview extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint guidePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Path path = new Path();
        private int offsetDp;
        private int buttonGapDp = HushGramRowFix.DEFAULT_BUTTON_GAP_DP;
        private int countGapDp;

        ReelsSkeletonPreview(Context context) {
            super(context);
            strokePaint.setStyle(Paint.Style.STROKE);
            guidePaint.setStyle(Paint.Style.STROKE);
            guidePaint.setColor(0x6638BDF8);
            guidePaint.setPathEffect(new DashPathEffect(new float[]{8f, 6f}, 0f));
        }

        void setParams(int offsetDp, int buttonGapDp, int countGapDp) {
            this.offsetDp = offsetDp;
            this.buttonGapDp = buttonGapDp;
            this.countGapDp = countGapDp;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas c) {
            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            float unit = w / 360f;
            float r = 16f * unit;

            // Background card
            paint.setShader(new LinearGradient(0f, 0f, 0f, h, 0xFF141824, 0xFF0A0C12, Shader.TileMode.CLAMP));
            rect.set(0f, 0f, w, h);
            c.drawRoundRect(rect, r, r, paint);
            paint.setShader(null);

            strokePaint.setColor(0x33FFFFFF);
            strokePaint.setStrokeWidth(1.2f * unit);
            c.drawRoundRect(rect, r, r, strokePaint);

            // Top bar skeleton: +, Reels, Friends + avatars
            float topY = 26f * unit;
            paint.setColor(0xAAFFFFFF);
            paint.setStrokeWidth(2.2f * unit);
            c.drawLine(18f * unit, topY, 30f * unit, topY, paint);
            c.drawLine(24f * unit, topY - 6f * unit, 24f * unit, topY + 6f * unit, paint);

            textPaint.setColor(0xFFE5E7EB);
            textPaint.setTextSize(13f * unit);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            textPaint.setTextAlign(Paint.Align.LEFT);
            c.drawText("Reels", 118f * unit, topY + 4.5f * unit, textPaint);

            textPaint.setColor(0x99E5E7EB);
            c.drawText("Friends", 174f * unit, topY + 4.5f * unit, textPaint);
            for (int i = 0; i < 3; i++) {
                paint.setColor(i == 0 ? 0xFF475569 : (i == 1 ? 0xFF64748B : 0xFF334155));
                c.drawCircle((234f + i * 10f) * unit, topY, 7f * unit, paint);
            }

            // Center video play / mute skeleton
            paint.setColor(0x22FFFFFF);
            c.drawCircle(w / 2f, h * 0.43f, 22f * unit, paint);
            c.drawCircle(w / 2f, h * 0.43f - 32f * unit, 11f * unit, paint);
            paint.setColor(0x99FFFFFF);
            path.reset();
            path.moveTo(w / 2f - 5f * unit, h * 0.43f - 8f * unit);
            path.lineTo(w / 2f + 9f * unit, h * 0.43f);
            path.lineTo(w / 2f - 5f * unit, h * 0.43f + 8f * unit);
            path.close();
            c.drawPath(path, paint);

            // Bottom navbar skeleton
            float navH = 44f * unit;
            float navTop = h - navH;
            paint.setColor(0xFF06070A);
            c.drawRect(0f, navTop, w, h, paint);
            strokePaint.setColor(0x22FFFFFF);
            strokePaint.setStrokeWidth(1f * unit);
            c.drawLine(0f, navTop, w, navTop, strokePaint);
            for (int i = 0; i < 5; i++) {
                float cx = w * (0.1f + i * 0.2f);
                float cy = navTop + navH * 0.48f;
                if (i == 1) {
                    paint.setColor(0x26FFFFFF);
                    rect.set(cx - 18f * unit, cy - 11f * unit, cx + 18f * unit, cy + 11f * unit);
                    c.drawRoundRect(rect, 11f * unit, 11f * unit, paint);
                }
                paint.setColor(i == 1 ? 0xFFFFFFFF : 0x66FFFFFF);
                c.drawCircle(cx, cy, 6.5f * unit, paint);
            }

            // Author block + under-name lines
            float pfpR = 14f * unit;
            float pfpCx = 26f * unit;
            float nameRowCenterY = navTop - 86f * unit;

            // Story ring + PFP
            strokePaint.setShader(new LinearGradient(pfpCx - pfpR, nameRowCenterY + pfpR,
                    pfpCx + pfpR, nameRowCenterY - pfpR, 0xFFF58529, 0xFFDD2A7B, Shader.TileMode.CLAMP));
            strokePaint.setStrokeWidth(2f * unit);
            c.drawCircle(pfpCx, nameRowCenterY, pfpR, strokePaint);
            strokePaint.setShader(null);
            paint.setColor(0xFF334155);
            c.drawCircle(pfpCx, nameRowCenterY, pfpR - 3f * unit, paint);

            // @username skeleton + Follow pill
            float nameLeft = 48f * unit;
            textPaint.setColor(0xFFFFFFFF);
            textPaint.setTextSize(11.5f * unit);
            textPaint.setTypeface(Typeface.DEFAULT_BOLD);
            c.drawText("@username", nameLeft, nameRowCenterY + 4f * unit, textPaint);

            float followLeft = 118f * unit;
            rect.set(followLeft, nameRowCenterY - 9f * unit, followLeft + 42f * unit, nameRowCenterY + 9f * unit);
            strokePaint.setColor(0xAAFFFFFF);
            strokePaint.setStrokeWidth(1f * unit);
            c.drawRoundRect(rect, 6f * unit, 6f * unit, strokePaint);
            textPaint.setTextSize(9.5f * unit);
            textPaint.setTextAlign(Paint.Align.CENTER);
            c.drawText("Follow", rect.centerX(), nameRowCenterY + 3.2f * unit, textPaint);
            textPaint.setTextAlign(Paint.Align.LEFT);

            // Under-name lines (audio, followed by, caption)
            paint.setColor(0x33FFFFFF);
            rect.set(nameLeft, nameRowCenterY + 18f * unit, nameLeft + 130f * unit, nameRowCenterY + 26f * unit);
            c.drawRoundRect(rect, 4f * unit, 4f * unit, paint);
            paint.setColor(0x26FFFFFF);
            rect.set(nameLeft, nameRowCenterY + 33f * unit, nameLeft + 160f * unit, nameRowCenterY + 41f * unit);
            c.drawRoundRect(rect, 4f * unit, 4f * unit, paint);
            paint.setColor(0x40FFFFFF);
            rect.set(16f * unit, nameRowCenterY + 50f * unit, w - 24f * unit, nameRowCenterY + 59f * unit);
            c.drawRoundRect(rect, 4f * unit, 4f * unit, paint);

            // Username center baseline guide (0dp)
            guidePaint.setStrokeWidth(1f * unit);
            c.drawLine(followLeft + 46f * unit, nameRowCenterY, w - 8f * unit, nameRowCenterY, guidePaint);

            // Live HushGram row buttons shifted by offsetDp, buttonGapDp, countGapDp
            float previewOffsetPx = offsetDp * unit;
            float rowCenterY = nameRowCenterY + previewOffsetPx;
            rowCenterY = Math.max(46f * unit, Math.min(navTop - 16f * unit, rowCenterY));

            String[] counts = {"212K", "680", "42", "5.4K", "25K", ""};
            float btnW = 22f * unit;
            float gap = buttonGapDp * unit;
            float countGap = countGapDp * unit;
            float totalW = counts.length * btnW + (counts.length - 1) * gap;
            float rightEdge = w - 12f * unit;
            float minLeft = followLeft + 46f * unit;
            float fit = 1f;
            if (rightEdge - totalW < minLeft && totalW > 0f) {
                fit = Math.max(0.42f, (rightEdge - minLeft) / totalW);
            }
            float effBtnW = btnW * fit;
            float effGap = gap * fit;
            float effCountGap = countGap * fit;
            float startX = rightEdge - totalW * fit;

            float pillHalfH = Math.max(12f * unit, (14f * unit + Math.max(0f, effCountGap) * 0.5f));
            paint.setColor(0x2638BDF8);
            rect.set(startX - 4f * unit, rowCenterY - pillHalfH,
                    w - 8f * unit, rowCenterY + pillHalfH + 1f * unit);
            c.drawRoundRect(rect, 8f * unit, 8f * unit, paint);

            for (int i = 0; i < counts.length; i++) {
                float cx = startX + i * (effBtnW + effGap) + effBtnW / 2f;
                float iconCy = counts[i].isEmpty()
                        ? rowCenterY
                        : rowCenterY - (4f * unit + effCountGap * 0.5f);
                paint.setColor(i == 0 ? 0xFFF43F5E : 0xFFFFFFFF);
                c.drawCircle(cx, iconCy, 5.5f * unit * fit, paint);
                if (!counts[i].isEmpty()) {
                    textPaint.setColor(0xFFE5E7EB);
                    textPaint.setTextSize(Math.max(5.5f * unit, 7f * unit * fit));
                    textPaint.setTypeface(Typeface.DEFAULT_BOLD);
                    textPaint.setTextAlign(Paint.Align.CENTER);
                    c.drawText(counts[i], cx, iconCy + 13f * unit * fit + effCountGap, textPaint);
                }
            }
            textPaint.setTextAlign(Paint.Align.LEFT);
        }
    }
}
