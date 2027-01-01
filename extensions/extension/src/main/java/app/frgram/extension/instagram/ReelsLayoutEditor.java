package app.frgram.extension.instagram;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import app.frgram.extension.instagram.ReelsLayoutPrefs.ButtonConfig;
import app.frgram.extension.instagram.ReelsLayoutPrefs.ButtonId;

/**
 * Full-screen PUBG / PicsArt-style Reels layout editor with:
 * - Centered 9:16 Instagram-accurate live preview
 * - Undo history, Presets, Magnetic Snap, and 1px/5px/10px Nudge D-pad
 * - Scrollable element selector chips (to select hidden/overlapping items easily)
 * - Compact tabbed bottom inspector (Style vs Move)
 */
public final class ReelsLayoutEditor {

    private ReelsLayoutEditor() {}

    public static void show(Activity activity) {
        show(activity, null);
    }

    public static void show(Activity activity, Runnable onDismiss) {
        if (activity == null || activity.isFinishing()) return;
        new EditorSession(activity, onDismiss).show();
    }

    private static final class GuideLine {
        final boolean vertical;
        final float pos;
        final int color;

        GuideLine(boolean vertical, float pos, int color) {
            this.vertical = vertical;
            this.pos = pos;
            this.color = color;
        }
    }

    private static final class EditorSession {
        private final Activity activity;
        private final Dialog dialog;
        private final Runnable onDismiss;
        private final Map<ButtonId, ButtonConfig> working = new EnumMap<>(ButtonId.class);
        private final Map<ButtonId, FrameLayout> widgets = new EnumMap<>(ButtonId.class);
        private final Map<ButtonId, TextView> chipMap = new EnumMap<>(ButtonId.class);
        private final Deque<Map<ButtonId, ButtonConfig>> undoStack = new ArrayDeque<>();
        private final List<GuideLine> activeGuides = new ArrayList<>();

        private ButtonId selected = ButtonId.LIKE;
        private boolean layoutEnabled;
        private boolean snapEnabled;
        private int countGapDp;
        private int nudgeStepPx = 1;
        private boolean moveTabActive = false;

        private FrameLayout canvas;
        private TextView selectedLabel;
        private TextView scaleValueLabel;
        private TextView alphaValueLabel;
        private TextView gapValueLabel;
        private SeekBar scaleSeek;
        private SeekBar alphaSeek;
        private SeekBar gapSeek;
        private final Map<ButtonId, TextView> previewCounts = new EnumMap<>(ButtonId.class);
        private Button visibilityBtn;
        private Button layoutToggleBtn;
        private Button snapBtn;
        private Button undoBtn;
        private Button stepBtn;
        private TextView offBanner;
        private TextView styleTabBtn;
        private TextView moveTabBtn;
        private LinearLayout stylePanel;
        private LinearLayout movePanel;
        private boolean updatingInspector;
        private final Handler repeatHandler = new Handler(Looper.getMainLooper());
        private Runnable repeatTask;

        EditorSession(Activity activity, Runnable onDismiss) {
            this.activity = activity;
            this.onDismiss = onDismiss;
            this.dialog = new Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar);
            this.layoutEnabled = ReelsLayoutPrefs.isEnabled();
            this.snapEnabled = ReelsLayoutPrefs.isSnapEnabled(activity);
            this.countGapDp = ReelsLayoutPrefs.getCountGapDp(activity);
            for (ButtonId id : ButtonId.values()) {
                working.put(id, ReelsLayoutPrefs.get(activity, id));
            }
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
            middleHost.setPadding(dp(10), dp(6), dp(10), dp(6));

            canvas = buildPreviewCanvas();
            FrameLayout.LayoutParams canvasLp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
            canvasLp.gravity = Gravity.CENTER;
            middleHost.addView(canvas, canvasLp);

            offBanner = new TextView(activity);
            offBanner.setText("Reels UI OFF — HushGram settings will apply");
            offBanner.setTextColor(0xFFFFB4B4);
            offBanner.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            offBanner.setTypeface(null, Typeface.BOLD);
            offBanner.setGravity(Gravity.CENTER);
            GradientDrawable obg = new GradientDrawable();
            obg.setColor(0xCC3A1B1F);
            obg.setCornerRadius(dp(12));
            obg.setStroke(dp(1), 0x88FF6B6B);
            offBanner.setBackground(obg);
            offBanner.setPadding(dp(12), dp(6), dp(12), dp(6));
            FrameLayout.LayoutParams oblp = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            oblp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            oblp.topMargin = dp(10);
            middleHost.addView(offBanner, oblp);
            updateLayoutToggleUi();

            middleHost.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
                int availW = (r - l) - dp(20);
                int availH = (b - t) - dp(12);
                if (availW <= 0 || availH <= 0) return;
                int targetW = Math.min(availW, Math.round(availH * 9f / 16f));
                int targetH = Math.min(availH, Math.round(targetW * 16f / 9f));
                ViewGroup.LayoutParams lp = canvas.getLayoutParams();
                if (lp.width != targetW || lp.height != targetH) {
                    lp.width = targetW;
                    lp.height = targetH;
                    canvas.setLayoutParams(lp);
                    canvas.post(this::layoutAllWidgets);
                }
            });

            root.addView(middleHost, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            root.addView(buildElementChipStrip(), new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            root.addView(buildInspectorBar(), new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            if (onDismiss != null) {
                dialog.setOnDismissListener(d -> onDismiss.run());
            }
            dialog.setContentView(root);
            dialog.show();
            canvas.post(this::layoutAllWidgets);
            refreshInspector();
        }

        private void pushUndo() {
            Map<ButtonId, ButtonConfig> snap = new EnumMap<>(ButtonId.class);
            for (ButtonId id : ButtonId.values()) {
                ButtonConfig c = working.get(id);
                if (c != null) {
                    snap.put(id, new ButtonConfig(c.xPct, c.yPct, c.scale, c.alpha, c.visible, c.customized));
                }
            }
            if (undoStack.size() >= 25) undoStack.removeLast();
            undoStack.push(snap);
            updateUndoButton();
        }

        private void performUndo() {
            if (undoStack.isEmpty()) return;
            Map<ButtonId, ButtonConfig> prev = undoStack.pop();
            working.clear();
            working.putAll(prev);
            updateUndoButton();
            layoutAllWidgets();
            refreshInspector();
        }

        private void updateUndoButton() {
            if (undoBtn == null) return;
            boolean canUndo = !undoStack.isEmpty();
            undoBtn.setEnabled(canUndo);
            undoBtn.setAlpha(canUndo ? 1f : 0.4f);
        }

        private View buildTopBar() {
            LinearLayout bar = new LinearLayout(activity);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            bar.setBackgroundColor(0xFF131319);
            int p = dp(8);
            bar.setPadding(p, p, p, p);

            HorizontalScrollView hsv = new HorizontalScrollView(activity);
            hsv.setHorizontalScrollBarEnabled(false);
            LinearLayout leftRow = new LinearLayout(activity);
            leftRow.setOrientation(LinearLayout.HORIZONTAL);
            leftRow.setGravity(Gravity.CENTER_VERTICAL);

            leftRow.addView(pillButton("✕", 0xFF262630, 0xFFFFFFFF, v -> dialog.dismiss()));
            undoBtn = pillButton("↶ Undo", 0xFF262630, 0xFFFFFFFF, v -> performUndo());
            leftRow.addView(undoBtn);
            updateUndoButton();

            layoutToggleBtn = pillButton(layoutToggleLabel(),
                    layoutEnabled ? 0xFF14532D : 0xFF3A2226,
                    layoutEnabled ? 0xFF6EE7B7 : 0xFFFF8A8A,
                    v -> {
                        layoutEnabled = !layoutEnabled;
                        updateLayoutToggleUi();
                    });
            leftRow.addView(layoutToggleBtn);

            snapBtn = pillButton(snapLabel(), snapEnabled ? 0xFF164E63 : 0xFF262630, 0xFFFFFFFF, v -> {
                snapEnabled = !snapEnabled;
                ReelsLayoutPrefs.setSnapEnabled(activity, snapEnabled);
                snapBtn.setText(snapLabel());
                stylePill(snapBtn, snapEnabled ? 0xFF164E63 : 0xFF262630);
            });
            leftRow.addView(snapBtn);

            leftRow.addView(pillButton("Presets", 0xFF262630, 0xFFFFFFFF, v -> showPresets()));
            leftRow.addView(pillButton("Copy", 0xFF262630, 0xFFFFFFFF, v -> copyParams()));
            leftRow.addView(pillButton("Paste", 0xFF262630, 0xFFFFFFFF, v -> pasteParams()));
            leftRow.addView(pillButton("Reset", 0xFF3A2226, 0xFFFF8A8A, v -> {
                pushUndo();
                countGapDp = 0;
                for (ButtonId id : ButtonId.values()) {
                    working.put(id, ReelsLayoutPrefs.defaultConfig(id));
                }
                layoutAllWidgets();
                refreshInspector();
            }));

            hsv.addView(leftRow);
            bar.addView(hsv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            bar.addView(pillButton("Save", 0xFF0095F6, 0xFFFFFFFF, v -> {
                ReelsLayoutPrefs.setCountGapDp(activity, countGapDp);
                for (ButtonId id : ButtonId.values()) {
                    ReelsLayoutPrefs.save(activity, id, working.get(id));
                }
                ReelsLayoutPrefs.setEnabled(activity, layoutEnabled);
                dialog.dismiss();
            }));
            return bar;
        }

        private String layoutToggleLabel() {
            return layoutEnabled ? "UI: ON" : "UI: OFF";
        }

        private void updateLayoutToggleUi() {
            if (layoutToggleBtn != null) {
                layoutToggleBtn.setText(layoutToggleLabel());
                layoutToggleBtn.setTextColor(layoutEnabled ? 0xFF6EE7B7 : 0xFFFF8A8A);
                stylePill(layoutToggleBtn, layoutEnabled ? 0xFF14532D : 0xFF3A2226);
            }
            if (canvas != null) {
                canvas.setAlpha(layoutEnabled ? 1f : 0.45f);
            }
            if (offBanner != null) {
                offBanner.setVisibility(layoutEnabled ? View.GONE : View.VISIBLE);
            }
        }

        private String snapLabel() {
            return snapEnabled ? "Snap: ON" : "Snap: OFF";
        }

        private Button pillButton(String text, int bgColor, int fgColor, View.OnClickListener click) {
            Button btn = new Button(activity);
            btn.setText(text);
            btn.setAllCaps(false);
            btn.setTextColor(fgColor);
            btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            btn.setTypeface(null, Typeface.BOLD);
            stylePill(btn, bgColor);
            int hp = dp(9);
            int vp = dp(6);
            btn.setPadding(hp, vp, hp, vp);
            btn.setMinHeight(0);
            btn.setMinimumHeight(0);
            btn.setMinWidth(0);
            btn.setMinimumWidth(0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(dp(5));
            btn.setLayoutParams(lp);
            btn.setOnClickListener(click);
            return btn;
        }

        private void stylePill(View v, int bgColor) {
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(bgColor);
            bg.setCornerRadius(dp(14));
            v.setBackground(bg);
        }

        private View buildElementChipStrip() {
            HorizontalScrollView hsv = new HorizontalScrollView(activity);
            hsv.setHorizontalScrollBarEnabled(false);
            hsv.setBackgroundColor(0xFF0E0E13);
            hsv.setPadding(dp(8), dp(6), dp(8), dp(4));

            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);

            for (final ButtonId id : ButtonId.values()) {
                TextView chip = new TextView(activity);
                chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                chip.setTypeface(null, Typeface.BOLD);
                chip.setPadding(dp(10), dp(5), dp(10), dp(5));
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clp.setMarginEnd(dp(6));
                chip.setLayoutParams(clp);
                chip.setOnClickListener(v -> {
                    selected = id;
                    layoutAllWidgets();
                    refreshInspector();
                });
                chipMap.put(id, chip);
                row.addView(chip);
            }
            hsv.addView(row);
            return hsv;
        }

        private void refreshChips() {
            for (ButtonId id : ButtonId.values()) {
                TextView chip = chipMap.get(id);
                ButtonConfig cfg = working.get(id);
                if (chip == null || cfg == null) continue;
                chip.setText(cfg.visible ? id.label : (id.label + " (off)"));
                GradientDrawable bg = new GradientDrawable();
                bg.setCornerRadius(dp(14));
                if (id == selected) {
                    bg.setColor(0xFF0095F6);
                    chip.setTextColor(0xFFFFFFFF);
                } else if (!cfg.visible) {
                    bg.setColor(0xFF281A1D);
                    bg.setStroke(1, 0x66FF5555);
                    chip.setTextColor(0xFFFF9A9A);
                } else {
                    bg.setColor(0xFF1E1E26);
                    chip.setTextColor(0xFFD0D0DC);
                }
                chip.setBackground(bg);
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        private FrameLayout buildPreviewCanvas() {
            FrameLayout area = new FrameLayout(activity) {
                private final Paint gridPaint = new Paint();
                private final Paint guidePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                private final Paint videoBoxPaint = new Paint();
                private final Paint playPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
                private final Path playTriangle = new Path();

                {
                    setWillNotDraw(false);
                    gridPaint.setColor(0x14FFFFFF);
                    gridPaint.setStrokeWidth(1f);
                    guidePaint.setStrokeWidth(dp(1));
                    videoBoxPaint.setColor(0xFF1A1E28);
                    playPaint.setColor(0x55FFFFFF);
                }

                @Override
                protected void dispatchDraw(Canvas c) {
                    int w = getWidth();
                    int h = getHeight();

                    float vidTop = h * 0.25f;
                    float vidBot = h * 0.65f;
                    c.drawRect(0, vidTop, w, vidBot, videoBoxPaint);
                    float cx = w / 2f;
                    float cy = (vidTop + vidBot) / 2f;
                    float r = dp(18);
                    c.drawCircle(cx, cy, r, playPaint);
                    playTriangle.reset();
                    playTriangle.moveTo(cx - r * 0.25f, cy - r * 0.35f);
                    playTriangle.lineTo(cx + r * 0.40f, cy);
                    playTriangle.lineTo(cx - r * 0.25f, cy + r * 0.35f);
                    playTriangle.close();
                    playPaint.setColor(0xCCFFFFFF);
                    c.drawPath(playTriangle, playPaint);
                    playPaint.setColor(0x55FFFFFF);

                    for (int i = 1; i < 6; i++) {
                        float x = w * (i / 6f);
                        c.drawLine(x, 0, x, h, gridPaint);
                    }
                    for (int i = 1; i < 10; i++) {
                        float y = h * (i / 10f);
                        c.drawLine(0, y, w, y, gridPaint);
                    }
                    super.dispatchDraw(c);
                    for (GuideLine g : activeGuides) {
                        guidePaint.setColor(g.color);
                        if (g.vertical) {
                            c.drawLine(g.pos, 0, g.pos, h, guidePaint);
                        } else {
                            c.drawLine(0, g.pos, w, g.pos, guidePaint);
                        }
                    }
                }
            };
            area.setClipChildren(false);
            area.setClipToPadding(false);

            GradientDrawable frameBg = new GradientDrawable();
            frameBg.setColor(0xFF0B0D12);
            frameBg.setCornerRadius(dp(14));
            frameBg.setStroke(dp(1), 0xFF2E3240);
            area.setBackground(frameBg);

            for (ButtonId id : ButtonId.values()) {
                FrameLayout w = createDraggableWidget(id);
                widgets.put(id, w);
                area.addView(w, new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            }
            return area;
        }

        @SuppressLint("ClickableViewAccessibility")
        private FrameLayout createDraggableWidget(final ButtonId id) {
            final FrameLayout container = new FrameLayout(activity);
            container.setPadding(dp(4), dp(3), dp(4), dp(3));
            container.addView(buildElementPreview(id));

            container.setOnTouchListener(new View.OnTouchListener() {
                private float downRawX, downRawY;
                private float startX, startY;
                private boolean pushedUndo;

                @Override
                public boolean onTouch(View v, MotionEvent e) {
                    ButtonConfig cfg = working.get(id);
                    int cw = canvas.getWidth();
                    int ch = canvas.getHeight();
                    if (cw <= 0 || ch <= 0 || cfg == null) return false;

                    switch (e.getActionMasked()) {
                        case MotionEvent.ACTION_DOWN:
                            selected = id;
                            pushedUndo = false;
                            downRawX = e.getRawX();
                            downRawY = e.getRawY();
                            startX = v.getX();
                            startY = v.getY();
                            layoutAllWidgets();
                            refreshInspector();
                            return true;
                        case MotionEvent.ACTION_MOVE:
                            if (!pushedUndo && (Math.abs(e.getRawX() - downRawX) > 3f
                                    || Math.abs(e.getRawY() - downRawY) > 3f)) {
                                pushUndo();
                                pushedUndo = true;
                            }
                            float rawLeft = startX + (e.getRawX() - downRawX);
                            float rawTop = startY + (e.getRawY() - downRawY);
                            float vw = v.getWidth();
                            float vh = v.getHeight();

                            float left = rawLeft;
                            float cx = rawLeft + vw / 2f;
                            float cy = rawTop + vh / 2f;

                            activeGuides.clear();
                            if (snapEnabled) {
                                float[] snapped = applyPicsArtSnap(id, cx, cy, vw, vh, cw, ch);
                                cx = snapped[0];
                                cy = snapped[1];
                                left = cx - vw / 2f;
                            }

                            cfg.xPct = clamp((id.isLeftAnchored() ? left : cx) / cw, 0.0f, 1.0f);
                            cfg.yPct = clamp(cy / ch, 0.0f, 1.0f);
                            cfg.customized = true;
                            positionWidget(id, v, cfg);
                            canvas.invalidate();
                            refreshInspectorLabel();
                            return true;
                        case MotionEvent.ACTION_UP:
                        case MotionEvent.ACTION_CANCEL:
                            activeGuides.clear();
                            canvas.invalidate();
                            return true;
                    }
                    return false;
                }
            });
            return container;
        }

        private float[] applyPicsArtSnap(ButtonId movingId, float cx, float cy, float vw, float vh, int cw, int ch) {
            float thresh = dp(7);
            float gap = dp(6);
            boolean snappedX = false;
            boolean snappedY = false;

            float midX = cw / 2f;
            float midY = ch / 2f;
            if (Math.abs(cx - midX) <= thresh) {
                cx = midX;
                snappedX = true;
                activeGuides.add(new GuideLine(true, midX, 0xFF00E5FF));
            }
            if (Math.abs(cy - midY) <= thresh) {
                cy = midY;
                snappedY = true;
                activeGuides.add(new GuideLine(false, midY, 0xFF00E5FF));
            }

            for (ButtonId otherId : ButtonId.values()) {
                if (otherId == movingId) continue;
                ButtonConfig oc = working.get(otherId);
                View ow = widgets.get(otherId);
                if (oc == null || ow == null || !oc.visible || ow.getWidth() <= 0) continue;

                float ocx = ocIdLeft(otherId, oc, ow, cw);
                float ocy = ch * oc.yPct;
                float oLeft = ocx - ow.getWidth() / 2f;
                float oRight = ocx + ow.getWidth() / 2f;
                float oTop = ocy - ow.getHeight() / 2f;
                float oBottom = ocy + ow.getHeight() / 2f;

                if (!snappedX) {
                    if (Math.abs(cx - ocx) <= thresh) {
                        cx = ocx;
                        snappedX = true;
                        activeGuides.add(new GuideLine(true, ocx, 0xFFFF4081));
                    } else if (Math.abs((cx - vw / 2f) - oLeft) <= thresh) {
                        cx = oLeft + vw / 2f;
                        snappedX = true;
                        activeGuides.add(new GuideLine(true, oLeft, 0xFFFF4081));
                    } else if (Math.abs((cx + vw / 2f) - oRight) <= thresh) {
                        cx = oRight - vw / 2f;
                        snappedX = true;
                        activeGuides.add(new GuideLine(true, oRight, 0xFFFF4081));
                    } else if (Math.abs((cx - vw / 2f) - (oRight + gap)) <= thresh) {
                        cx = oRight + gap + vw / 2f;
                        snappedX = true;
                        activeGuides.add(new GuideLine(true, oRight + gap / 2f, 0xFF69F0AE));
                    } else if (Math.abs((cx + vw / 2f) - (oLeft - gap)) <= thresh) {
                        cx = oLeft - gap - vw / 2f;
                        snappedX = true;
                        activeGuides.add(new GuideLine(true, oLeft - gap / 2f, 0xFF69F0AE));
                    }
                }

                if (!snappedY) {
                    if (Math.abs(cy - ocy) <= thresh) {
                        cy = ocy;
                        snappedY = true;
                        activeGuides.add(new GuideLine(false, ocy, 0xFFFF4081));
                    } else if (Math.abs((cy - vh / 2f) - oTop) <= thresh) {
                        cy = oTop + vh / 2f;
                        snappedY = true;
                        activeGuides.add(new GuideLine(false, oTop, 0xFFFF4081));
                    } else if (Math.abs((cy + vh / 2f) - oBottom) <= thresh) {
                        cy = oBottom - vh / 2f;
                        snappedY = true;
                        activeGuides.add(new GuideLine(false, oBottom, 0xFFFF4081));
                    } else if (Math.abs((cy - vh / 2f) - (oBottom + gap)) <= thresh) {
                        cy = oBottom + gap + vh / 2f;
                        snappedY = true;
                        activeGuides.add(new GuideLine(false, oBottom + gap / 2f, 0xFF69F0AE));
                    } else if (Math.abs((cy + vh / 2f) - (oTop - gap)) <= thresh) {
                        cy = oTop - gap - vh / 2f;
                        snappedY = true;
                        activeGuides.add(new GuideLine(false, oTop - gap / 2f, 0xFF69F0AE));
                    }
                }
            }
            return new float[]{cx, cy};
        }

        private View buildElementPreview(ButtonId id) {
            switch (id) {
                case CREATE: {
                    ImageView icon = new ImageView(activity);
                    icon.setImageDrawable(new ButtonIconDrawable(id, dp(2)));
                    icon.setLayoutParams(new FrameLayout.LayoutParams(dp(20), dp(20)));
                    return icon;
                }
                case REELS_HEADING: {
                    TextView tv = new TextView(activity);
                    tv.setText("Reels ⌄");
                    tv.setTextColor(0xFFFFFFFF);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                    tv.setTypeface(null, Typeface.BOLD);
                    return tv;
                }
                case FRIENDS: {
                    LinearLayout row = new LinearLayout(activity);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    TextView tv = new TextView(activity);
                    tv.setText("Friends ");
                    tv.setTextColor(0xCCFFFFFF);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                    tv.setTypeface(null, Typeface.BOLD);
                    row.addView(tv);
                    View dots = new View(activity);
                    dots.setBackground(new FriendDotsDrawable());
                    row.addView(dots, new LinearLayout.LayoutParams(dp(26), dp(14)));
                    return row;
                }
                case PFP: {
                    View circle = new View(activity);
                    circle.setBackground(new StoryRingAvatarDrawable(dp(2)));
                    circle.setLayoutParams(new FrameLayout.LayoutParams(dp(28), dp(28)));
                    return circle;
                }
                case AUTHOR_NAME: {
                    TextView tv = new TextView(activity);
                    tv.setText("dexterliso");
                    tv.setTextColor(0xFFFFFFFF);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                    tv.setTypeface(null, Typeface.BOLD);
                    return tv;
                }
                case FOLLOW: {
                    TextView tv = new TextView(activity);
                    tv.setText("Follow");
                    tv.setTextColor(0xFFFFFFFF);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
                    tv.setTypeface(null, Typeface.BOLD);
                    GradientDrawable gd = new GradientDrawable();
                    gd.setCornerRadius(dp(6));
                    gd.setStroke(dp(1), 0xFFFFFFFF);
                    tv.setBackground(gd);
                    tv.setPadding(dp(8), dp(3), dp(8), dp(3));
                    return tv;
                }
                case NAME_LINE: {
                    TextView tv = new TextView(activity);
                    tv.setText("♪ Original audio");
                    tv.setTextColor(0xDDFFFFFF);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
                    return tv;
                }
                case FOLLOWED_BY: {
                    LinearLayout row = new LinearLayout(activity);
                    row.setOrientation(LinearLayout.HORIZONTAL);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    View dots = new View(activity);
                    dots.setBackground(new FriendDotsDrawable());
                    row.addView(dots, new LinearLayout.LayoutParams(dp(20), dp(11)));
                    TextView tv = new TextView(activity);
                    tv.setText(" Followed by alex & 3 others");
                    tv.setTextColor(0xCCFFFFFF);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
                    row.addView(tv);
                    return row;
                }
                case CAPTION: {
                    TextView tv = new TextView(activity);
                    tv.setText("#reels caption text...");
                    tv.setTextColor(0xEEFFFFFF);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10);
                    return tv;
                }
                case ACTIVITY_BUBBLES: {
                    LinearLayout pill = new LinearLayout(activity);
                    pill.setOrientation(LinearLayout.HORIZONTAL);
                    pill.setGravity(Gravity.CENTER_VERTICAL);
                    GradientDrawable gd = new GradientDrawable();
                    gd.setCornerRadius(dp(12));
                    gd.setColor(0xAA1F222A);
                    pill.setBackground(gd);
                    pill.setPadding(dp(6), dp(3), dp(8), dp(3));

                    View dots = new View(activity);
                    dots.setBackground(new FriendDotsDrawable());
                    pill.addView(dots, new LinearLayout.LayoutParams(dp(22), dp(12)));

                    TextView tv = new TextView(activity);
                    tv.setText(" Liked by friend ♥");
                    tv.setTextColor(0xFFFFFFFF);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
                    pill.addView(tv);
                    return pill;
                }
                case SEARCH_PILL: {
                    TextView tv = new TextView(activity);
                    tv.setText("🔍  search suggestion");
                    tv.setTextColor(0xEEFFFFFF);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
                    GradientDrawable gd = new GradientDrawable();
                    gd.setCornerRadius(dp(12));
                    gd.setColor(0xAA22252E);
                    tv.setBackground(gd);
                    tv.setPadding(dp(8), dp(4), dp(8), dp(4));
                    return tv;
                }
                case REPLY_BAR: {
                    TextView tv = new TextView(activity);
                    tv.setText("Add a comment...");
                    tv.setTextColor(0xAAFFFFFF);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
                    GradientDrawable gd = new GradientDrawable();
                    gd.setCornerRadius(dp(14));
                    gd.setStroke(1, 0x66FFFFFF);
                    gd.setColor(0x55000000);
                    tv.setBackground(gd);
                    tv.setPadding(dp(10), dp(4), dp(24), dp(4));
                    return tv;
                }
                case SPONSORED_LABEL: {
                    TextView tv = new TextView(activity);
                    tv.setText("Sponsored");
                    tv.setTextColor(0xCCFFFFFF);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
                    return tv;
                }
                default: {
                    LinearLayout inner = new LinearLayout(activity);
                    inner.setOrientation(LinearLayout.VERTICAL);
                    inner.setGravity(Gravity.CENTER_HORIZONTAL);
                    ImageView icon = new ImageView(activity);
                    icon.setImageDrawable(new ButtonIconDrawable(id, dp(2)));
                    int iconSize = dp(20);
                    inner.addView(icon, new LinearLayout.LayoutParams(iconSize, iconSize));
                    String count = mockCount(id);
                    if (count != null) {
                        TextView label = new TextView(activity);
                        label.setText(count);
                        label.setTextColor(0xFFFFFFFF);
                        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9);
                        label.setGravity(Gravity.CENTER);
                        LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(
                                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                        llp.topMargin = dp(Math.max(0, countGapDp));
                        previewCounts.put(id, label);
                        inner.addView(label, llp);
                    }
                    return inner;
                }
            }
        }

        private static String mockCount(ButtonId id) {
            switch (id) {
                case LIKE: return "212K";
                case COMMENT: return "680";
                case REPOST: return "14K";
                case SHARE: return "364K";
                case SAVE: return "25K";
                default: return null;
            }
        }

        private View buildInspectorBar() {
            LinearLayout panel = new LinearLayout(activity);
            panel.setOrientation(LinearLayout.VERTICAL);
            panel.setBackgroundColor(0xFF131319);
            int p = dp(10);
            panel.setPadding(p, dp(8), p, p);

            // Header row: selected item info + quick Hide/Show & Reset Item
            LinearLayout headerRow = new LinearLayout(activity);
            headerRow.setOrientation(LinearLayout.HORIZONTAL);
            headerRow.setGravity(Gravity.CENTER_VERTICAL);

            selectedLabel = new TextView(activity);
            selectedLabel.setTextColor(0xFFFFFFFF);
            selectedLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            selectedLabel.setTypeface(null, Typeface.BOLD);
            headerRow.addView(selectedLabel, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            headerRow.addView(pillButton("Reset Item", 0xFF262630, 0xFFFFFFFF, v -> {
                pushUndo();
                working.put(selected, ReelsLayoutPrefs.defaultConfig(selected));
                layoutAllWidgets();
                refreshInspector();
            }));

            visibilityBtn = pillButton("Hide", 0xFF262630, 0xFFFFFFFF, v -> {
                ButtonConfig cfg = working.get(selected);
                if (cfg != null) {
                    pushUndo();
                    cfg.visible = !cfg.visible;
                    cfg.customized = true;
                    layoutAllWidgets();
                    refreshInspector();
                }
            });
            headerRow.addView(visibilityBtn);
            panel.addView(headerRow);

            // Segmented tabs: Style | Move
            LinearLayout tabRow = new LinearLayout(activity);
            tabRow.setOrientation(LinearLayout.HORIZONTAL);
            tabRow.setPadding(0, dp(6), 0, dp(6));

            styleTabBtn = tabButton("Style (Size & Opacity)", v -> {
                moveTabActive = false;
                refreshInspectorTabs();
            });
            moveTabBtn = tabButton("Move (Arrows & Align)", v -> {
                moveTabActive = true;
                refreshInspectorTabs();
            });
            tabRow.addView(styleTabBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            View tabGap = new View(activity);
            tabRow.addView(tabGap, new LinearLayout.LayoutParams(dp(6), 1));
            tabRow.addView(moveTabBtn, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            panel.addView(tabRow);

            // Style panel
            stylePanel = new LinearLayout(activity);
            stylePanel.setOrientation(LinearLayout.VERTICAL);

            scaleValueLabel = new TextView(activity);
            scaleSeek = addSliderRow(stylePanel, "Size", scaleValueLabel, 130, progress -> {
                if (updatingInspector) return;
                ButtonConfig cfg = working.get(selected);
                if (cfg != null) {
                    cfg.scale = 0.5f + (progress / 100f);
                    cfg.customized = true;
                    scaleValueLabel.setText(Math.round(cfg.scale * 100) + "%");
                    layoutAllWidgets();
                }
            });

            alphaValueLabel = new TextView(activity);
            alphaSeek = addSliderRow(stylePanel, "Opacity", alphaValueLabel, 80, progress -> {
                if (updatingInspector) return;
                ButtonConfig cfg = working.get(selected);
                if (cfg != null) {
                    cfg.alpha = 0.2f + (progress / 100f);
                    cfg.customized = true;
                    alphaValueLabel.setText(Math.round(cfg.alpha * 100) + "%");
                    layoutAllWidgets();
                }
            });

            gapValueLabel = new TextView(activity);
            gapSeek = addSliderRow(stylePanel, "Count Gap", gapValueLabel, 30, progress -> {
                if (updatingInspector) return;
                countGapDp = progress - 10;
                gapValueLabel.setText((countGapDp > 0 ? "+" : "") + countGapDp + "dp");
                applyCountGapPreview();
                layoutAllWidgets();
            });
            panel.addView(stylePanel);

            // Move panel
            movePanel = buildMovePanel();
            panel.addView(movePanel);
            refreshInspectorTabs();

            return panel;
        }

        private TextView tabButton(String title, View.OnClickListener click) {
            TextView tv = new TextView(activity);
            tv.setText(title);
            tv.setGravity(Gravity.CENTER);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            tv.setTypeface(null, Typeface.BOLD);
            tv.setPadding(dp(8), dp(6), dp(8), dp(6));
            tv.setOnClickListener(click);
            return tv;
        }

        private void refreshInspectorTabs() {
            stylePanel.setVisibility(moveTabActive ? View.GONE : View.VISIBLE);
            movePanel.setVisibility(moveTabActive ? View.VISIBLE : View.GONE);
            styleTabBtn.setTextColor(moveTabActive ? 0xFF9E9EA6 : 0xFFFFFFFF);
            stylePill(styleTabBtn, moveTabActive ? 0xFF1D1D25 : 0xFF2B2B38);
            moveTabBtn.setTextColor(moveTabActive ? 0xFFFFFFFF : 0xFF9E9EA6);
            stylePill(moveTabBtn, moveTabActive ? 0xFF2B2B38 : 0xFF1D1D25);
        }

        private LinearLayout buildMovePanel() {
            LinearLayout box = new LinearLayout(activity);
            box.setOrientation(LinearLayout.VERTICAL);

            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(4), 0, dp(2));

            stepBtn = pillButton("Step: 1px", 0xFF1D3547, 0xFF7DD3FC, v -> {
                nudgeStepPx = nudgeStepPx == 1 ? 5 : (nudgeStepPx == 5 ? 10 : 1);
                stepBtn.setText("Step: " + nudgeStepPx + "px");
            });
            row.addView(stepBtn);

            row.addView(pillButton("Center H", 0xFF262630, 0xFFFFFFFF, v -> {
                ButtonConfig cfg = working.get(selected);
                View w = widgets.get(selected);
                int cw = canvas.getWidth();
                if (cfg != null && w != null && cw > 0) {
                    pushUndo();
                    cfg.xPct = selected.isLeftAnchored()
                            ? clamp(0.5f - (w.getWidth() / (2f * cw)), 0.0f, 1.0f)
                            : 0.5f;
                    cfg.customized = true;
                    layoutAllWidgets();
                    refreshInspectorLabel();
                }
            }));

            View spacer = new View(activity);
            row.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));

            row.addView(arrowButton("◀", -1, 0));
            row.addView(arrowButton("▲", 0, -1));
            row.addView(arrowButton("▼", 0, 1));
            row.addView(arrowButton("▶", 1, 0));
            box.addView(row);
            return box;
        }

        @SuppressLint("ClickableViewAccessibility")
        private Button arrowButton(String symbol, final int dirX, final int dirY) {
            Button btn = new Button(activity);
            btn.setText(symbol);
            btn.setTextColor(0xFFFFFFFF);
            btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            stylePill(btn, 0xFF262630);
            btn.setPadding(dp(11), dp(6), dp(11), dp(6));
            btn.setMinHeight(0);
            btn.setMinimumHeight(0);
            btn.setMinWidth(0);
            btn.setMinimumWidth(0);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginStart(dp(5));
            btn.setLayoutParams(lp);

            btn.setOnTouchListener((v, e) -> {
                switch (e.getActionMasked()) {
                    case MotionEvent.ACTION_DOWN:
                        pushUndo();
                        nudgeSelected(dirX * nudgeStepPx, dirY * nudgeStepPx);
                        stopRepeat();
                        final long startedAt = System.currentTimeMillis();
                        repeatTask = new Runnable() {
                            @Override
                            public void run() {
                                long held = System.currentTimeMillis() - startedAt;
                                int mult = held > 900 ? 6 : 3;
                                nudgeSelected(dirX * nudgeStepPx * mult, dirY * nudgeStepPx * mult);
                                repeatHandler.postDelayed(this, 35);
                            }
                        };
                        repeatHandler.postDelayed(repeatTask, 260);
                        return true;
                    case MotionEvent.ACTION_UP:
                    case MotionEvent.ACTION_CANCEL:
                        stopRepeat();
                        return true;
                }
                return false;
            });
            return btn;
        }

        private void stopRepeat() {
            if (repeatTask != null) {
                repeatHandler.removeCallbacks(repeatTask);
                repeatTask = null;
            }
        }

        private void nudgeSelected(int dxPx, int dyPx) {
            int cw = canvas.getWidth();
            int ch = canvas.getHeight();
            ButtonConfig cfg = working.get(selected);
            View w = widgets.get(selected);
            if (cw <= 0 || ch <= 0 || cfg == null || w == null) return;

            cfg.xPct = clamp(cfg.xPct + (dxPx / (float) cw), 0.0f, 1.0f);
            cfg.yPct = clamp(cfg.yPct + (dyPx / (float) ch), 0.0f, 1.0f);
            cfg.customized = true;
            positionWidget(selected, w, cfg);
            refreshInspectorLabel();
        }

        private interface OnSeek {
            void onProgress(int progress);
        }

        private SeekBar addSliderRow(LinearLayout parent, String label, TextView valOut, int max, final OnSeek onSeek) {
            LinearLayout row = new LinearLayout(activity);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(3), 0, dp(2));

            TextView tv = new TextView(activity);
            tv.setText(label);
            tv.setTextColor(0xFFB0B0C0);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            row.addView(tv, new LinearLayout.LayoutParams(dp(54), ViewGroup.LayoutParams.WRAP_CONTENT));

            SeekBar sb = new SeekBar(activity);
            sb.setMax(max);
            sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                private boolean pushed;
                @Override public void onProgressChanged(SeekBar s, int progress, boolean fromUser) {
                    if (fromUser) onSeek.onProgress(progress);
                }
                @Override public void onStartTrackingTouch(SeekBar s) {
                    if (!pushed) {
                        pushUndo();
                        pushed = true;
                    }
                }
                @Override public void onStopTrackingTouch(SeekBar s) {
                    pushed = false;
                }
            });
            row.addView(sb, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            valOut.setTextColor(0xFFFFFFFF);
            valOut.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            valOut.setGravity(Gravity.END);
            row.addView(valOut, new LinearLayout.LayoutParams(dp(42), ViewGroup.LayoutParams.WRAP_CONTENT));

            parent.addView(row);
            return sb;
        }

        private void layoutAllWidgets() {
            for (ButtonId id : ButtonId.values()) {
                FrameLayout w = widgets.get(id);
                ButtonConfig cfg = working.get(id);
                if (w != null && cfg != null) {
                    positionWidget(id, w, cfg);
                }
            }
            refreshChips();
        }

        private void positionWidget(ButtonId id, View w, ButtonConfig cfg) {
            int cw = canvas.getWidth();
            int ch = canvas.getHeight();
            if (cw <= 0 || ch <= 0) return;

            w.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
            int ww = w.getMeasuredWidth();
            int wh = w.getMeasuredHeight();
            if (id.isLeftAnchored()) {
                w.setPivotX(0f);
                w.setX(cw * cfg.xPct);
            } else {
                w.setPivotX(ww / 2f);
                w.setX(cw * cfg.xPct - ww / 2f);
            }
            w.setY(ch * cfg.yPct - wh / 2f);
            w.setScaleX(cfg.scale);
            w.setScaleY(cfg.scale);
            w.setAlpha(cfg.visible ? cfg.alpha : 0.25f);

            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(8));
            if (id == selected) {
                bg.setColor(0x400095F6);
                bg.setStroke(dp(2), 0xFF0095F6);
            } else {
                bg.setColor(cfg.visible ? 0x33000000 : 0x33FF4444);
                bg.setStroke(dp(1), cfg.visible ? 0x44FFFFFF : 0x99FF5555);
            }
            w.setBackground(bg);
        }

        private void applyCountGapPreview() {
            for (TextView tv : previewCounts.values()) {
                ViewGroup.LayoutParams lp = tv.getLayoutParams();
                if (lp instanceof LinearLayout.LayoutParams) {
                    ((LinearLayout.LayoutParams) lp).topMargin = dp(countGapDp);
                    tv.setLayoutParams(lp);
                }
            }
        }

        private void refreshInspector() {
            updatingInspector = true;
            ButtonConfig cfg = working.get(selected);
            if (cfg != null) {
                refreshInspectorLabel();
                scaleSeek.setProgress(Math.round((cfg.scale - 0.5f) * 100f));
                alphaSeek.setProgress(Math.round((cfg.alpha - 0.2f) * 100f));
                scaleValueLabel.setText(Math.round(cfg.scale * 100) + "%");
                alphaValueLabel.setText(Math.round(cfg.alpha * 100) + "%");
                visibilityBtn.setText(cfg.visible ? "Hide" : "Show");
                stylePill(visibilityBtn, cfg.visible ? 0xFF262630 : 0xFF1B3B2B);
            }
            if (gapSeek != null && gapValueLabel != null) {
                gapSeek.setProgress(countGapDp + 10);
                gapValueLabel.setText((countGapDp > 0 ? "+" : "") + countGapDp + "dp");
            }
            refreshChips();
            updatingInspector = false;
        }

        private void refreshInspectorLabel() {
            ButtonConfig cfg = working.get(selected);
            if (cfg == null) return;
            String state = cfg.visible ? "" : " (Hidden)";
            selectedLabel.setText(selected.label + state + "  •  "
                    + Math.round(cfg.xPct * 100) + "%, " + Math.round(cfg.yPct * 100) + "%");
        }

        private void copyParams() {
            String json = ReelsLayoutPrefs.exportJson(working, countGapDp, layoutEnabled);
            boolean ok = ReelsLayoutPrefs.copyToClipboard(activity, "FRgram Reels UI params", json);
            Toast.makeText(activity,
                    ok ? "Copied Reels UI params" : "Failed to copy params",
                    Toast.LENGTH_SHORT).show();
        }

        private void pasteParams() {
            String clip = ReelsLayoutPrefs.readFromClipboard(activity);
            if (tryImportIntoWorking(clip)) {
                Toast.makeText(activity, "Imported Reels UI params from clipboard", Toast.LENGTH_SHORT).show();
                return;
            }
            final EditText input = new EditText(activity);
            input.setHint("Paste FRgram Reels JSON here...");
            input.setTextColor(0xFFFFFFFF);
            input.setHintTextColor(0xFF888894);
            input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            input.setMinLines(4);
            input.setMaxLines(8);
            if (clip != null) input.setText(clip);
            new AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("Paste Reels UI params")
                    .setView(input)
                    .setPositiveButton("Import", (d, w) -> {
                        String raw = input.getText() != null ? input.getText().toString() : "";
                        if (tryImportIntoWorking(raw)) {
                            Toast.makeText(activity, "Imported Reels UI params", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(activity, "Invalid Reels UI params JSON", Toast.LENGTH_SHORT).show();
                        }
                    })
                    .setNegativeButton("Cancel", null)
                    .show();
        }

        private boolean tryImportIntoWorking(String raw) {
            Map<ButtonId, ButtonConfig> imported = new EnumMap<>(ButtonId.class);
            int[] gap = new int[]{countGapDp};
            boolean[] enabled = new boolean[]{layoutEnabled};
            if (!ReelsLayoutPrefs.importJson(raw, imported, gap, enabled)) return false;
            pushUndo();
            working.clear();
            working.putAll(imported);
            countGapDp = gap[0];
            layoutEnabled = enabled[0];
            updateLayoutToggleUi();
            layoutAllWidgets();
            refreshInspector();
            return true;
        }

        private void showPresets() {
            String[] names = {"Default", "Bottom Row", "Left Handed", "Clean Minimal"};
            new AlertDialog.Builder(activity, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                    .setTitle("Reels layout presets")
                    .setItems(names, (d, which) -> applyPreset(which))
                    .show();
        }

        private void applyPreset(int preset) {
            pushUndo();
            for (ButtonId id : ButtonId.values()) {
                working.put(id, ReelsLayoutPrefs.defaultConfig(id));
            }
            if (preset == 1) {
                ButtonId[] order = {ButtonId.LIKE, ButtonId.COMMENT, ButtonId.REPOST,
                        ButtonId.SHARE, ButtonId.SAVE, ButtonId.MORE, ButtonId.AUDIO};
                for (int i = 0; i < order.length; i++) {
                    ButtonConfig c = working.get(order[i]);
                    c.xPct = 0.10f + i * 0.133f;
                    c.yPct = 0.92f;
                    c.scale = 0.85f;
                    c.customized = true;
                }
            } else if (preset == 2) {
                for (ButtonId id : ButtonId.values()) {
                    if (id.group == ReelsLayoutPrefs.Group.ACTIONS) {
                        ButtonConfig c = working.get(id);
                        c.xPct = 0.10f;
                        c.customized = true;
                    }
                }
            } else if (preset == 3) {
                ButtonId[] hide = {ButtonId.FRIENDS, ButtonId.CREATE, ButtonId.NAME_LINE, ButtonId.FOLLOWED_BY, ButtonId.CAPTION,
                        ButtonId.ACTIVITY_BUBBLES, ButtonId.SEARCH_PILL, ButtonId.REPLY_BAR, ButtonId.SPONSORED_LABEL,
                        ButtonId.REPOST, ButtonId.SHARE, ButtonId.SAVE, ButtonId.MORE, ButtonId.AUDIO};
                for (ButtonId id : hide) {
                    ButtonConfig c = working.get(id);
                    c.visible = false;
                    c.customized = true;
                }
            }
            layoutAllWidgets();
            refreshInspector();
        }

        private static float ocIdLeft(ButtonId id, ButtonConfig oc, View ow, int cw) {
            return id.isLeftAnchored() ? (cw * oc.xPct + ow.getWidth() / 2f) : (cw * oc.xPct);
        }

        private static float clamp(float v, float min, float max) {
            return Math.max(min, Math.min(max, v));
        }

        private int dp(int value) {
            return Math.round(TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, value, activity.getResources().getDisplayMetrics()));
        }
    }

    private static final class StoryRingAvatarDrawable extends Drawable {
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float stroke;

        StoryRingAvatarDrawable(float stroke) {
            this.stroke = stroke;
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(stroke);
            fill.setColor(0xFF3A4152);
        }

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            ring.setShader(new LinearGradient(b.left, b.bottom, b.right, b.top,
                    0xFFF58529, 0xFFDD2A7B, Shader.TileMode.CLAMP));
            float r = Math.min(b.width(), b.height()) / 2f;
            c.drawCircle(b.exactCenterX(), b.exactCenterY(), r - stroke, fill);
            c.drawCircle(b.exactCenterX(), b.exactCenterY(), r - stroke / 2f, ring);
        }

        @Override public void setAlpha(int alpha) { ring.setAlpha(alpha); fill.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { ring.setColorFilter(cf); fill.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class FriendDotsDrawable extends Drawable {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);

        FriendDotsDrawable() {
            fill.setColor(0xFF8A92A6);
            stroke.setColor(0xFF0B0D12);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(2f);
        }

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            float r = b.height() * 0.42f;
            float cy = b.exactCenterY();
            for (int i = 0; i < 3; i++) {
                float cx = b.left + r + i * (r * 1.15f);
                c.drawCircle(cx, cy, r, fill);
                c.drawCircle(cx, cy, r, stroke);
            }
        }

        @Override public void setAlpha(int alpha) { fill.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { fill.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class ButtonIconDrawable extends Drawable {
        private final ButtonId id;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        ButtonIconDrawable(ButtonId id, float stroke) {
            this.id = id;
            paint.setColor(0xFFFFFFFF);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(stroke);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            float w = b.width();
            float h = b.height();
            float l = b.left;
            float t = b.top;
            path.reset();

            switch (id) {
                case CREATE:
                    c.drawLine(l + w * 0.5f, t + h * 0.18f, l + w * 0.5f, t + h * 0.82f, paint);
                    c.drawLine(l + w * 0.18f, t + h * 0.5f, l + w * 0.82f, t + h * 0.5f, paint);
                    break;
                case LIKE:
                    path.moveTo(l + w * 0.5f, t + h * 0.85f);
                    path.cubicTo(l + w * 0.15f, t + h * 0.62f, l + w * 0.1f, t + h * 0.35f, l + w * 0.28f, t + h * 0.22f);
                    path.cubicTo(l + w * 0.42f, t + h * 0.13f, l + w * 0.5f, t + h * 0.28f, l + w * 0.5f, t + h * 0.32f);
                    path.cubicTo(l + w * 0.5f, t + h * 0.28f, l + w * 0.58f, t + h * 0.13f, l + w * 0.72f, t + h * 0.22f);
                    path.cubicTo(l + w * 0.9f, t + h * 0.35f, l + w * 0.85f, t + h * 0.62f, l + w * 0.5f, t + h * 0.85f);
                    c.drawPath(path, paint);
                    break;
                case COMMENT:
                    c.drawCircle(l + w * 0.5f, t + h * 0.48f, w * 0.34f, paint);
                    break;
                case REPOST:
                    path.moveTo(l + w * 0.22f, t + h * 0.36f);
                    path.lineTo(l + w * 0.78f, t + h * 0.36f);
                    path.lineTo(l + w * 0.62f, t + h * 0.20f);
                    path.moveTo(l + w * 0.78f, t + h * 0.64f);
                    path.lineTo(l + w * 0.22f, t + h * 0.64f);
                    path.lineTo(l + w * 0.38f, t + h * 0.80f);
                    c.drawPath(path, paint);
                    break;
                case SHARE:
                    path.moveTo(l + w * 0.15f, t + h * 0.45f);
                    path.lineTo(l + w * 0.85f, t + h * 0.18f);
                    path.lineTo(l + w * 0.58f, t + h * 0.85f);
                    path.lineTo(l + w * 0.44f, t + h * 0.56f);
                    path.close();
                    c.drawPath(path, paint);
                    break;
                case SAVE:
                    path.moveTo(l + w * 0.25f, t + h * 0.18f);
                    path.lineTo(l + w * 0.75f, t + h * 0.18f);
                    path.lineTo(l + w * 0.75f, t + h * 0.85f);
                    path.lineTo(l + w * 0.5f, t + h * 0.66f);
                    path.lineTo(l + w * 0.25f, t + h * 0.85f);
                    path.close();
                    c.drawPath(path, paint);
                    break;
                case MORE:
                    paint.setStyle(Paint.Style.FILL);
                    c.drawCircle(l + w * 0.5f, t + h * 0.25f, w * 0.08f, paint);
                    c.drawCircle(l + w * 0.5f, t + h * 0.50f, w * 0.08f, paint);
                    c.drawCircle(l + w * 0.5f, t + h * 0.75f, w * 0.08f, paint);
                    paint.setStyle(Paint.Style.STROKE);
                    break;
                case AUDIO:
                    c.drawRect(l + w * 0.22f, t + h * 0.22f, l + w * 0.78f, t + h * 0.78f, paint);
                    c.drawCircle(l + w * 0.5f, t + h * 0.5f, w * 0.12f, paint);
                    break;
                default:
                    break;
            }
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
