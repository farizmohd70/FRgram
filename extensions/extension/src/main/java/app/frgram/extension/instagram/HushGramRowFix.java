package app.frgram.extension.instagram;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Application;
import android.app.Dialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.CornerPathEffect;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RecordingCanvas;
import android.graphics.RectF;
import android.graphics.Region;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Lowers HushGram's ReelButtonRow stand-in buttons so they sit on the same line
 * as the author's username instead of floating too high above the author block.
 */
public final class HushGramRowFix {

    private static final String PAGER_ID = "clips_viewer_view_pager";
    private static final String COLUMN_ID = "clips_ufi_component";
    private static final String AUTHOR_ID = "clips_author_info_component";
    private static final String NAME_ID = "clips_author_username";
    private static final String PHOTO_ID = "clips_author_profile_pic";
    private static final String HUSHGRAM_ROW_BUTTON =
            "app.hushgram.extension.instagram.reels.ReelButtonRow$Button";

    private static final int MAX_VIEWERS = 4;
    private static final int MAX_PAGES = 12;
    private static final int MAX_DEPTH = 6;
    private static final float MIN_FIT_SCALE = 0.42f;
    private static final String PREFS_FILE = "frgram_row_fix";
    private static final String KEY_OFFSET_DP = "vertical_offset_dp";
    private static final String KEY_BUTTON_GAP_DP = "button_gap_dp";
    private static final String KEY_COUNT_GAP_DP = "count_gap_dp";
    private static final String KEY_REELS_ROW_ENABLED = "reels_row_enabled";
    private static final String KEY_ROUNDED_SAVE_ICON = "reels_rounded_save";
    private static final String KEY_SEEKBAR_ENABLED = "seekbar_stabilizer_enabled";
    private static final String KEY_STORY_MINIMAL_REPLY = "story_minimal_reply";
    private static final String KEY_GLASS_REFRESH_PILL = "glass_refresh_pill";
    public static final int DEFAULT_REFRESH_WIDTH_DP = 0;
    public static final int DEFAULT_REFRESH_HEIGHT_DP = 45;
    public static final int DEFAULT_REFRESH_ICON_DP = 28;
    public static final int DEFAULT_REFRESH_BTN_OFFSET_DP = 4;
    public static final int DEFAULT_REFRESH_THICKNESS = 30;
    public static final int DEFAULT_REFRESH_CANCEL_OFFSET_DP = 5;
    private static final String HUSHGRAM_REFRESH_CONFIRM =
            "app.hushgram.extension.instagram.feed.RefreshConfirm";
    private static final String STORY_BOX_ID = "message_composer_container";
    private static final String STORY_OLD_BOX_ID = "reel_viewer_message_composer_container";
    public static final int MIN_OFFSET_DP = -40;
    public static final int MAX_OFFSET_DP = 40;
    public static final int DEFAULT_BUTTON_GAP_DP = 4;
    public static final int MIN_BUTTON_GAP_DP = -6;
    public static final int MAX_BUTTON_GAP_DP = 20;
    public static final int MIN_COUNT_GAP_DP = -10;
    public static final int MAX_COUNT_GAP_DP = 20;

    private static final WeakHashMap<Activity, ViewTreeObserver.OnPreDrawListener> listeners =
            new WeakHashMap<>();
    private static final WeakHashMap<View, Drawable> savedBackgrounds = new WeakHashMap<>();
    private static final WeakHashMap<TextView, SavedTextState> savedTexts = new WeakHashMap<>();
    private static final WeakHashMap<Dialog, Boolean> styledRefreshDialogs = new WeakHashMap<>();
    private static final WeakHashMap<View, Float> settledSeekTy = new WeakHashMap<>();
    private static final int[] WIN_LOC = new int[2];
    private static Float lastKnownSeekTy;
    private static volatile boolean installed;
    private static volatile boolean patchReelsRow;
    private static volatile boolean patchSeekbar;
    private static volatile boolean patchStoryReply;
    private static volatile boolean patchRefreshPill;
    private static boolean refreshConfirmResolved;
    private static Field refreshOpenField;
    private static Field refreshRetapField;

    private HushGramRowFix() {}

    public static int getVerticalOffsetDp(Context context) {
        return 12;
    }

    public static void setVerticalOffsetDp(Context context, int offsetDp) {
        try {
            if (context == null) return;
            int clamped = Math.max(MIN_OFFSET_DP, Math.min(MAX_OFFSET_DP, offsetDp));
            context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .edit()
                    .putInt(KEY_OFFSET_DP, clamped)
                    .apply();
        } catch (Throwable ignored) {}
    }

    public static int getButtonGapDp(Context context) {
        try {
            if (context == null) return DEFAULT_BUTTON_GAP_DP;
            SharedPreferences p = context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE);
            return Math.max(MIN_BUTTON_GAP_DP, Math.min(MAX_BUTTON_GAP_DP,
                    p.getInt(KEY_BUTTON_GAP_DP, DEFAULT_BUTTON_GAP_DP)));
        } catch (Throwable ignored) {
            return DEFAULT_BUTTON_GAP_DP;
        }
    }

    public static void setButtonGapDp(Context context, int gapDp) {
        try {
            if (context == null) return;
            int clamped = Math.max(MIN_BUTTON_GAP_DP, Math.min(MAX_BUTTON_GAP_DP, gapDp));
            context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .edit()
                    .putInt(KEY_BUTTON_GAP_DP, clamped)
                    .apply();
        } catch (Throwable ignored) {}
    }

    public static int getCountGapDp(Context context) {
        try {
            if (context == null) return 0;
            SharedPreferences p = context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE);
            return Math.max(MIN_COUNT_GAP_DP, Math.min(MAX_COUNT_GAP_DP, p.getInt(KEY_COUNT_GAP_DP, 0)));
        } catch (Throwable ignored) {
            return 0;
        }
    }

    public static void setCountGapDp(Context context, int gapDp) {
        try {
            if (context == null) return;
            int clamped = Math.max(MIN_COUNT_GAP_DP, Math.min(MAX_COUNT_GAP_DP, gapDp));
            context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .edit()
                    .putInt(KEY_COUNT_GAP_DP, clamped)
                    .apply();
        } catch (Throwable ignored) {}
    }

    public static boolean isReelsRowPatchInstalled() { return patchReelsRow; }
    public static boolean isSeekbarPatchInstalled() { return patchSeekbar; }
    public static boolean isStoryReplyPatchInstalled() { return patchStoryReply; }
    public static boolean isRefreshPillPatchInstalled() { return patchRefreshPill; }

    private static final java.util.concurrent.ConcurrentHashMap<String, Boolean> prefCache =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.HashMap<String, Integer> resIdCache = new java.util.HashMap<>();
    private static long lastRefreshDialogMs;
    private static long lastFlyoutAlignMs;

    private static boolean getCachedBool(Context context, String key, boolean def) {
        Boolean cached = prefCache.get(key);
        if (cached != null) return cached;
        try {
            if (context == null) return def;
            boolean val = context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .getBoolean(key, def);
            prefCache.put(key, val);
            return val;
        } catch (Throwable ignored) {
            return def;
        }
    }

    private static void setCachedBool(Context context, String key, boolean enabled) {
        prefCache.put(key, enabled);
        try {
            if (context == null) return;
            context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .edit().putBoolean(key, enabled).apply();
        } catch (Throwable ignored) {}
    }

    public static boolean isReelsRowFixEnabled(Context context) {
        return getCachedBool(context, KEY_REELS_ROW_ENABLED, true);
    }

    public static void setReelsRowFixEnabled(Context context, boolean enabled) {
        setCachedBool(context, KEY_REELS_ROW_ENABLED, enabled);
    }

    public static boolean isSeekbarStabilizerEnabled(Context context) {
        return getCachedBool(context, KEY_SEEKBAR_ENABLED, true);
    }

    public static void setSeekbarStabilizerEnabled(Context context, boolean enabled) {
        setCachedBool(context, KEY_SEEKBAR_ENABLED, enabled);
    }

    public static boolean isStoryMinimalReply(Context context) {
        return getCachedBool(context, KEY_STORY_MINIMAL_REPLY, true);
    }

    public static void setStoryMinimalReply(Context context, boolean enabled) {
        setCachedBool(context, KEY_STORY_MINIMAL_REPLY, enabled);
    }

    public static boolean isGlassRefreshPill(Context context) {
        return getCachedBool(context, KEY_GLASS_REFRESH_PILL, true);
    }

    public static void setGlassRefreshPill(Context context, boolean enabled) {
        setCachedBool(context, KEY_GLASS_REFRESH_PILL, enabled);
    }

    public static boolean isRoundedSaveIconEnabled(Context context) {
        return getCachedBool(context, KEY_ROUNDED_SAVE_ICON, true);
    }

    public static void setRoundedSaveIconEnabled(Context context, boolean enabled) {
        setCachedBool(context, KEY_ROUNDED_SAVE_ICON, enabled);
    }

    public static void install(Context context) {
        patchReelsRow = true;
        patchSeekbar = true;
        patchStoryReply = true;
        patchRefreshPill = true;
        ensureInstalled(context);
    }

    public static void installReelsRowFix(Context context) {
        patchReelsRow = true;
        ensureInstalled(context);
    }

    public static void installSeekbarStabilizer(Context context) {
        patchSeekbar = true;
        ensureInstalled(context);
    }

    public static void installStoryReplyUi(Context context) {
        patchStoryReply = true;
        ensureInstalled(context);
    }

    public static void installGlassRefreshPill(Context context) {
        patchRefreshPill = true;
        ensureInstalled(context);
    }

    private static void ensureInstalled(Context context) {
        FeedSeekbarFix.ensureInstalled(context);
        if (installed || !(context instanceof Application)) return;
        installed = true;
        ((Application) context).registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity a, Bundle b) {}
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityResumed(Activity a) {
                try {
                    // Post so our OnPreDrawListener is appended after HushGram's ViewWatcher listener.
                    View decor = a.getWindow().getDecorView();
                    decor.post(() -> attach(a));
                } catch (Throwable ignored) {}
            }
            @Override public void onActivityPaused(Activity a) { detach(a); }
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            @Override public void onActivityDestroyed(Activity a) { detach(a); }
        });
    }

    private static void attach(final Activity activity) {
        try {
            if (activity.isFinishing() || activity.isDestroyed()) return;
            detach(activity);
            final View decor = activity.getWindow().getDecorView();
            ViewTreeObserver.OnPreDrawListener listener = () -> {
                tick(activity);
                if (!patchStoryReply) return true;
                // Hold back a frame that would show Instagram's own bar, but never more than two in a row.
                storyRestyles = applyStoryReplyUi(activity) ? storyRestyles + 1 : 0;
                return storyRestyles == 0 || storyRestyles > 2;
            };
            decor.getViewTreeObserver().addOnPreDrawListener(listener);
            listeners.put(activity, listener);
            if (patchStoryReply) {
                storyLayoutChanged = true;
                decor.getViewTreeObserver().addOnGlobalLayoutListener(STORY_LAYOUT);
            }
        } catch (Throwable ignored) {}
    }

    private static void detach(Activity activity) {
        try {
            ViewTreeObserver.OnPreDrawListener listener = listeners.remove(activity);
            if (listener != null) {
                View decor = activity.getWindow().getDecorView();
                if (decor.getViewTreeObserver().isAlive()) {
                    decor.getViewTreeObserver().removeOnPreDrawListener(listener);
                    decor.getViewTreeObserver().removeOnGlobalLayoutListener(STORY_LAYOUT);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void tick(Activity activity) {
        try {
            boolean runSeekbar = patchSeekbar && isSeekbarStabilizerEnabled(activity);
            boolean runReelsRow = patchReelsRow && isReelsRowFixEnabled(activity);

            if ((runSeekbar || runReelsRow) && !FeedScroll.busy(activity)) {
                int pagerId = resId(activity, PAGER_ID);
                int columnId = resId(activity, COLUMN_ID);
                int authorId = resId(activity, AUTHOR_ID);
                if (pagerId != 0 && authorId != 0) {
                    int nameId = resId(activity, NAME_ID);
                    int photoId = resId(activity, PHOTO_ID);

                    View directPager = activity.findViewById(pagerId);
                    if (directPager instanceof ViewGroup && directPager.isShown()) {
                        directPager.getLocationInWindow(WIN_LOC);
                        int pagerTopInWindow = WIN_LOC[1];
                        ViewGroup pages = pagesOf((ViewGroup) directPager);
                        int count = Math.min(pages.getChildCount(), MAX_PAGES);
                        for (int i = 0; i < count; i++) {
                            View child = pages.getChildAt(i);
                            if (child instanceof FrameLayout) {
                                FrameLayout page = (FrameLayout) child;
                                if (runSeekbar) stabilizeSeekBar(page, pagerTopInWindow);
                                if (runReelsRow) fixPage(page, columnId, authorId, nameId, photoId);
                            }
                        }
                        if (runReelsRow) {
                            long nowMs = android.os.SystemClock.uptimeMillis();
                            if (nowMs - lastFlyoutAlignMs >= 100L) {
                                lastFlyoutAlignMs = nowMs;
                                alignShareLongPressFlyout(activity, (ViewGroup) directPager);
                            }
                        }
                    }
                }
            }

            if (patchRefreshPill) {
                long nowMs = android.os.SystemClock.uptimeMillis();
                if (nowMs - lastRefreshDialogMs >= 150L) {
                    lastRefreshDialogMs = nowMs;
                    styleRefreshDialogs(activity);
                }
            }
        } catch (Throwable ignored) {}
    }

    private static void alignShareLongPressFlyout(Activity activity, ViewGroup pager) {
        try {
            List<View> roots = getWindowViews();
            if (roots.size() <= 1) return;
            boolean hasPopup = false;
            for (int i = 0; i < roots.size(); i++) {
                View r = roots.get(i);
                if (r != null && r.isShown() && r.getClass().getName().contains("PopupDecorView")) {
                    hasPopup = true;
                    break;
                }
            }
            if (!hasPopup) return;

            View shareBtn = findHorizontalShareButton(pager, 0);
            if (shareBtn == null || !shareBtn.isShown()) return;
            float d = activity.getResources().getDisplayMetrics().density;
            int[] loc = new int[2];
            shareBtn.getLocationInWindow(loc);
            int shareLeft = loc[0];
            int shareTop = loc[1];
            int shareCenterX = shareLeft + shareBtn.getWidth() / 2;
            int screenW = activity.getWindow().getDecorView().getWidth();
            int targetBottom = shareTop - Math.round(10f * d);

            // 1. Reposition PopupDecorView if Instagram shows quick-send Share as a PopupWindow.
            WindowManager wm = (WindowManager) activity.getSystemService(Context.WINDOW_SERVICE);
            for (int i = 0; i < roots.size(); i++) {
                View root = roots.get(i);
                if (root == null || !root.isShown() || root.getWidth() <= 0 || root.getHeight() <= 0) continue;
                if (!root.getClass().getName().contains("PopupDecorView")) continue;
                int pw = root.getWidth();
                int ph = root.getHeight();
                if (ph < 40f * d || ph > 150f * d || pw < 120f * d) continue;
                root.getLocationInWindow(loc);
                int popBottom = loc[1] + ph;
                int gapAbove = shareTop - popBottom;
                if (gapAbove > 14f * d && gapAbove < 280f * d && wm != null
                        && root.getLayoutParams() instanceof WindowManager.LayoutParams) {
                    WindowManager.LayoutParams lp = (WindowManager.LayoutParams) root.getLayoutParams();
                    int newY = Math.max(Math.round(48f * d), targetBottom - ph);
                    int newX = Math.max(Math.round(8f * d),
                            Math.min(screenW - pw - Math.round(8f * d), shareCenterX - pw / 2));
                    if (Math.abs(lp.y - newY) > 2 || Math.abs(lp.x - newX) > 2) {
                        lp.gravity = Gravity.TOP | Gravity.START;
                        lp.x = newX;
                        lp.y = newY;
                        wm.updateViewLayout(root, lp);
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private static View findHorizontalShareButton(View v, int depth) {
        if (depth > 12 || v == null || v.getVisibility() != View.VISIBLE) return null;
        if (HUSHGRAM_ROW_BUTTON.equals(v.getClass().getName()) && v.getWidth() > 0 && v.getHeight() > 0) {
            CharSequence cd = v.getContentDescription();
            if (cd != null) {
                String s = cd.toString().toLowerCase(java.util.Locale.US);
                if (s.contains("share") || s.contains("send")) return v;
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View found = findHorizontalShareButton(g.getChildAt(i), depth + 1);
                if (found != null) return found;
            }
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static List<View> getWindowViews() {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                Class<?> wi = Class.forName("android.view.inspector.WindowInspector");
                Object res = wi.getMethod("getGlobalWindowViews").invoke(null);
                if (res instanceof List<?>) return (List<View>) res;
            } catch (Throwable ignored) {}
        }
        try {
            Class<?> wmg = Class.forName("android.view.WindowManagerGlobal");
            Object inst = wmg.getMethod("getInstance").invoke(null);
            Field f = wmg.getDeclaredField("mViews");
            f.setAccessible(true);
            Object res = f.get(inst);
            if (res instanceof List<?>) return (List<View>) res;
        } catch (Throwable ignored) {}
        return java.util.Collections.emptyList();
    }

    public interface DialogListener {
        void onDismiss(Dialog dialog);
    }

    /**
     * Builds and shows FRgram's floating frosted refresh pill directly — never creates
     * or flashes a default AlertDialog.
     */
    public static Dialog showRefreshPillDialog(final Activity activity, final String titleText,
                                               final Runnable onConfirm, final Runnable onCancel,
                                               final DialogListener onDismiss) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return null;
        try {
            final Dialog dialog = new Dialog(activity, android.R.style.Theme_Translucent_NoTitleBar);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            dialog.setCancelable(true);
            dialog.setCanceledOnTouchOutside(true);

            final boolean[] confirmed = new boolean[]{false};
            dialog.setOnCancelListener(d -> {
                if (!confirmed[0] && onCancel != null) {
                    onCancel.run();
                }
            });
            dialog.setOnDismissListener(d -> {
                if (onDismiss != null) onDismiss.onDismiss(dialog);
            });

            Window w = dialog.getWindow();
            if (w == null) return null;

            float density = activity.getResources().getDisplayMetrics().density;
            w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);
            w.setWindowAnimations(0);

            int decorW = activity.getWindow().getDecorView().getWidth();
            int baseWidthPx = computeNavBarPillWidthPx(activity, density);
            int widthPx = baseWidthPx + Math.round(DEFAULT_REFRESH_WIDTH_DP * density);
            widthPx = Math.max(Math.round(200f * density), Math.min(decorW - Math.round(8f * density), widthPx));
            int heightPx = Math.round(DEFAULT_REFRESH_HEIGHT_DP * density);
            int topY = computeRefreshPillTopY(activity, heightPx, density);
            float cornerRadius = Math.min(24f * density, heightPx / 2f);

            w.setBackgroundDrawable(new ColorDrawable(0));
            View dDecor = w.getDecorView();
            if (dDecor != null) {
                dDecor.setPadding(0, 0, 0, 0);
            }

            LinearLayout pill = new LinearLayout(activity);
            pill.setOrientation(LinearLayout.HORIZONTAL);
            pill.setGravity(Gravity.CENTER_VERTICAL);
            pill.setClipToOutline(true);
            final boolean darkFrost = FrostedGlassMenus.resolveDarkFrost(activity, true);
            final FrostedPillDrawable frostedBg = new FrostedPillDrawable(
                    activity, pill, density, widthPx, heightPx, topY, cornerRadius, darkFrost);
            pill.setBackground(frostedBg);
            int iconThickness = DEFAULT_REFRESH_THICKNESS;
            int refIconSize = Math.round((DEFAULT_REFRESH_ICON_DP - 2f) * density);
            int closeIconSize = Math.round((DEFAULT_REFRESH_ICON_DP - 2f) * density);
            int btnPad = Math.round(4f * density);
            int btnH = Math.min(heightPx - Math.round(8f * density),
                    Math.max(Math.round(32f * density), refIconSize + btnPad * 2));
            int symPad = Math.max(Math.round(4f * density), (heightPx - btnH) / 2);
            pill.setPadding(Math.round(18f * density), 0, symPad, 0);

            TextView title = new TextView(activity);
            title.setText(titleText != null && !titleText.isEmpty() ? titleText : "Refresh this list?");
            title.setTextColor(darkFrost ? 0xFFF1F5F9 : 0xFF111827);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18.5f);
            title.setTypeface(null, Typeface.BOLD);
            title.setSingleLine(true);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            title.setPadding(0, 0, Math.round(10f * density), 0);
            pill.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            int accent = darkFrost ? 0xFF5CC4D0 : 0xFF0891B2;
            int btnBgColor = darkFrost ? 0x26FFFFFF : 0x1A000000;

            FrameLayout closeBtn = new FrameLayout(activity);
            GradientDrawable closeBg = new GradientDrawable();
            closeBg.setColor(btnBgColor);
            closeBg.setShape(GradientDrawable.OVAL);
            closeBtn.setBackground(closeBg);
            ImageView closeIv = new ImageView(activity);
            closeIv.setImageDrawable(new RefreshIconDrawable(false, accent, iconThickness));
            FrameLayout.LayoutParams cilp = new FrameLayout.LayoutParams(closeIconSize, closeIconSize);
            cilp.gravity = Gravity.CENTER;
            closeBtn.addView(closeIv, cilp);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(btnH, btnH);
            clp.setMarginEnd(Math.round(8f * density));
            closeBtn.setOnClickListener(v -> {
                if (!confirmed[0] && onCancel != null) {
                    onCancel.run();
                }
                dialog.dismiss();
            });
            pill.addView(closeBtn, clp);

            int refBtnW = Math.round(56f * density);
            FrameLayout refreshBtn = new FrameLayout(activity);
            GradientDrawable refBg = new GradientDrawable();
            refBg.setColor(btnBgColor);
            refBg.setShape(GradientDrawable.RECTANGLE);
            refBg.setCornerRadius(btnH / 2f);
            refreshBtn.setBackground(refBg);

            ImageView refIv = new ImageView(activity);
            refIv.setImageDrawable(new RefreshIconDrawable(true, accent, iconThickness));
            FrameLayout.LayoutParams rilp = new FrameLayout.LayoutParams(refIconSize, refIconSize);
            rilp.gravity = Gravity.CENTER;
            refreshBtn.addView(refIv, rilp);

            refreshBtn.setOnClickListener(v -> {
                confirmed[0] = true;
                dialog.dismiss();
                if (onConfirm != null) onConfirm.run();
            });
            pill.addView(refreshBtn, new LinearLayout.LayoutParams(refBtnW, btnH));

            dialog.setContentView(pill, new ViewGroup.LayoutParams(widthPx, heightPx));

            WindowManager.LayoutParams lp = w.getAttributes();
            lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            lp.y = topY;
            lp.width = widthPx;
            lp.height = heightPx;
            lp.dimAmount = 0f;
            w.setAttributes(lp);
            w.setLayout(widthPx, heightPx);

            attachBackdropTint(activity, w, pill, frostedBg, heightPx, density);
            dialog.show();

            // Re-apply exact window bounds after show() so Android's Dialog layout pass
            // never shrinks the pill to WRAP_CONTENT or shifts its gap above the navbar.
            WindowManager.LayoutParams lpAfter = w.getAttributes();
            lpAfter.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            lpAfter.y = topY;
            lpAfter.width = widthPx;
            lpAfter.height = heightPx;
            lpAfter.dimAmount = 0f;
            w.setAttributes(lpAfter);
            w.setLayout(widthPx, heightPx);
            if (dDecor != null) {
                dDecor.setPadding(0, 0, 0, 0);
            }
            return dialog;
        } catch (Throwable ignored) {
            return null;
        }
    }

    @SuppressWarnings("unchecked")
    private static void styleRefreshDialogs(Activity activity) {
        // Replaced by standalone FrgramRefreshConfirm -> showRefreshPillDialog (zero AlertDialog flash).
    }

    private static void resolveRefreshConfirm() {
        if (refreshConfirmResolved) return;
        refreshConfirmResolved = true;
        try {
            Class<?> cls = Class.forName(HUSHGRAM_REFRESH_CONFIRM);
            refreshOpenField = cls.getDeclaredField("OPEN");
            refreshOpenField.setAccessible(true);
            refreshRetapField = cls.getDeclaredField("retapQuestion");
            refreshRetapField.setAccessible(true);
        } catch (Throwable ignored) {}
    }

    private static void applyGlassRefreshPill(Activity activity, Dialog dialog) {
        try {
            Window w = dialog.getWindow();
            if (w == null) return;

            final Button posBtn = dialog instanceof AlertDialog
                    ? ((AlertDialog) dialog).getButton(DialogInterface.BUTTON_POSITIVE)
                    : null;
            if (posBtn == null) return;

            CharSequence titleSeq = findDialogTitle(w.getDecorView());
            String titleText = titleSeq != null && titleSeq.length() > 0
                    ? titleSeq.toString() : "Refresh this list?";
            CharSequence yesSeq = posBtn.getText();
            String yesText = yesSeq != null && yesSeq.length() > 0
                    ? yesSeq.toString() : "Refresh";

            float density = activity.getResources().getDisplayMetrics().density;
            int dp1 = Math.max(1, Math.round(density));

            w.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN);

            int decorW = activity.getWindow().getDecorView().getWidth();
            int baseWidthPx = computeNavBarPillWidthPx(activity, density);
            int widthPx = baseWidthPx + Math.round(DEFAULT_REFRESH_WIDTH_DP * density);
            widthPx = Math.max(Math.round(200f * density), Math.min(decorW - Math.round(8f * density), widthPx));
            int heightPx = Math.round(DEFAULT_REFRESH_HEIGHT_DP * density);
            int topY = computeRefreshPillTopY(activity, heightPx, density);
            float cornerRadius = Math.min(24f * density, heightPx / 2f);

            w.setBackgroundDrawable(new ColorDrawable(0));

            WindowManager.LayoutParams lp = w.getAttributes();
            lp.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
            lp.y = topY;
            lp.width = widthPx;
            lp.height = heightPx;
            lp.dimAmount = 0f;
            w.setAttributes(lp);

            LinearLayout pill = new LinearLayout(activity);
            pill.setOrientation(LinearLayout.HORIZONTAL);
            pill.setGravity(Gravity.CENTER_VERTICAL);
            pill.setClipToOutline(true);
            final boolean darkFrost = FrostedGlassMenus.resolveDarkFrost(activity, true);
            final FrostedPillDrawable frostedBg = new FrostedPillDrawable(
                    activity, pill, density, widthPx, heightPx, topY, cornerRadius, darkFrost);
            pill.setBackground(frostedBg);
            int iconThickness = DEFAULT_REFRESH_THICKNESS;
            int refIconSize = Math.round((DEFAULT_REFRESH_ICON_DP - 2f) * density);
            int closeIconSize = Math.round((DEFAULT_REFRESH_ICON_DP - 2f) * density);
            int btnPad = Math.round(4f * density);
            int btnH = Math.min(heightPx - Math.round(8f * density),
                    Math.max(Math.round(32f * density), refIconSize + btnPad * 2));
            int symPad = Math.max(Math.round(4f * density), (heightPx - btnH) / 2);
            pill.setPadding(Math.round(18f * density), 0, symPad, 0);

            TextView title = new TextView(activity);
            title.setText(titleText);
            title.setTextColor(darkFrost ? 0xFFF1F5F9 : 0xFF111827);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18.5f);
            title.setTypeface(null, Typeface.BOLD);
            title.setSingleLine(true);
            title.setEllipsize(android.text.TextUtils.TruncateAt.END);
            title.setPadding(0, 0, Math.round(10f * density), 0);
            pill.addView(title, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            int accent = darkFrost ? 0xFF5CC4D0 : 0xFF0891B2;
            int btnBgColor = darkFrost ? 0x26FFFFFF : 0x1A000000;

            // Circular X (Cancel) button
            FrameLayout closeBtn = new FrameLayout(activity);
            GradientDrawable closeBg = new GradientDrawable();
            closeBg.setColor(btnBgColor);
            closeBg.setShape(GradientDrawable.OVAL);
            closeBtn.setBackground(closeBg);
            ImageView closeIv = new ImageView(activity);
            closeIv.setImageDrawable(new RefreshIconDrawable(false, accent, iconThickness));
            FrameLayout.LayoutParams cilp = new FrameLayout.LayoutParams(closeIconSize, closeIconSize);
            cilp.gravity = Gravity.CENTER;
            closeBtn.addView(closeIv, cilp);
            LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(btnH, btnH);
            clp.setMarginEnd(Math.round(8f * density));
            closeBtn.setOnClickListener(v -> dialog.dismiss());
            pill.addView(closeBtn, clp);

            // Wider 56dp capsule icon-only Refresh button
            int refBtnW = Math.round(56f * density);
            FrameLayout refreshBtn = new FrameLayout(activity);
            GradientDrawable refBg = new GradientDrawable();
            refBg.setColor(btnBgColor);
            refBg.setShape(GradientDrawable.RECTANGLE);
            refBg.setCornerRadius(btnH / 2f);
            refreshBtn.setBackground(refBg);

            ImageView refIv = new ImageView(activity);
            refIv.setImageDrawable(new RefreshIconDrawable(true, accent, iconThickness));
            FrameLayout.LayoutParams rilp = new FrameLayout.LayoutParams(refIconSize, refIconSize);
            rilp.gravity = Gravity.CENTER;
            refreshBtn.addView(refIv, rilp);

            refreshBtn.setOnClickListener(v -> posBtn.performClick());
            pill.addView(refreshBtn, new LinearLayout.LayoutParams(refBtnW, btnH));

            attachBackdropTint(activity, w, pill, frostedBg, heightPx, density);
            w.setContentView(pill, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } catch (Throwable ignored) {}
    }

    private static void attachBackdropTint(final Activity activity, final Window dialogWindow,
                                           final View pill, final FrostedPillDrawable frostedBg,
                                           final int pillHeightPx, final float density) {
        try {
            View decorView = activity.getWindow().getDecorView();
            if (!(decorView instanceof ViewGroup)) return;
            final ViewGroup decor = (ViewGroup) decorView;
            final RefreshBackdropTintView tintView = new RefreshBackdropTintView(activity, density);
            tintView.setAlpha(0f);
            decor.addView(tintView, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            tintView.animate().alpha(1f).setDuration(140L).start();

            final int[] lastTrackedY = new int[]{dialogWindow.getAttributes().y};
            final ViewTreeObserver.OnPreDrawListener navTracker = () -> {
                try {
                    if (!pill.isAttachedToWindow()) return true;
                    int newY = computeRefreshPillTopY(activity, pillHeightPx, density);
                    if (Math.abs(newY - lastTrackedY[0]) > 1) {
                        lastTrackedY[0] = newY;
                        WindowManager.LayoutParams lp = dialogWindow.getAttributes();
                        lp.y = newY;
                        dialogWindow.setAttributes(lp);
                        frostedBg.setTopOnScreen(newY);
                        tintView.invalidate();
                    }
                } catch (Throwable ignored) {}
                return true;
            };
            decor.getViewTreeObserver().addOnPreDrawListener(navTracker);

            pill.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(View v) {
                    frostedBg.startLive();
                    tintView.startLive();
                }

                @Override
                public void onViewDetachedFromWindow(View v) {
                    frostedBg.stopLive();
                    tintView.stopLive();
                    try {
                        decor.getViewTreeObserver().removeOnPreDrawListener(navTracker);
                    } catch (Throwable ignored) {}
                    try {
                        tintView.animate().cancel();
                        decor.removeView(tintView);
                    } catch (Throwable ignored) {}
                }
            });
        } catch (Throwable ignored) {}
    }

    /**
     * Tints the entire activity window behind the Glass refresh pill while punching out
     * the floating nav bar pill so both the refresh pill and nav bar stay full bright.
     */
    private static final class RefreshBackdropTintView extends View {
        private final Activity activity;
        private final float density;
        private final Path navCutout = new Path();
        private final RectF navRect = new RectF();
        private final int[] selfLoc = new int[2];
        private final int[] tabLoc = new int[2];
        private final Handler handler = new Handler(Looper.getMainLooper());
        private Object bgBlurNode;
        private boolean isRecording;
        private boolean liveRunning;
        private boolean dirty = true;

        private final Runnable tick = new Runnable() {
            @Override
            public void run() {
                if (!liveRunning || !isAttachedToWindow() || !isShown()) {
                    liveRunning = false;
                    return;
                }
                dirty = true;
                invalidate();
                handler.postDelayed(this, 45L);
            }
        };

        RefreshBackdropTintView(Activity activity, float density) {
            super(activity);
            this.activity = activity;
            this.density = density;
            setClickable(false);
            setFocusable(false);
        }

        void startLive() {
            dirty = true;
            if (!liveRunning) {
                liveRunning = true;
                handler.removeCallbacks(tick);
                handler.postDelayed(tick, 45L);
            }
            invalidate();
        }

        void stopLive() {
            liveRunning = false;
            handler.removeCallbacks(tick);
            dirty = true;
        }

        private boolean drawBlurredBackdrop(Canvas canvas) {
            if (Build.VERSION.SDK_INT < 31 || !canvas.isHardwareAccelerated() || isRecording) return false;
            if (activity.isFinishing() || activity.isDestroyed()) return false;
            try {
                View decor = activity.getWindow().getDecorView();
                if (!(decor instanceof ViewGroup)) return false;
                ViewGroup vg = (ViewGroup) decor;
                if (vg.getChildCount() == 0) return false;
                View contentRoot = vg.getChildAt(0);
                if (contentRoot == null || contentRoot == this || !contentRoot.isAttachedToWindow()) return false;

                int w = getWidth();
                int h = getHeight();
                if (w <= 0 || h <= 0) return false;

                RenderNode node = (RenderNode) bgBlurNode;
                if (node == null || !node.hasDisplayList() || dirty) {
                    if (node == null) {
                        node = new RenderNode("frgram-bg-blur");
                        bgBlurNode = node;
                    }
                    node.setPosition(0, 0, w, h);
                    float blurPx = Math.max(1f, 6f * density);
                    node.setRenderEffect(RenderEffect.createBlurEffect(
                            blurPx, blurPx, Shader.TileMode.CLAMP));
                    isRecording = true;
                    RecordingCanvas rc = node.beginRecording(w, h);
                    try {
                        contentRoot.draw(rc);
                    } finally {
                        node.endRecording();
                        isRecording = false;
                    }
                    dirty = false;
                }
                canvas.drawRenderNode(node);
                return true;
            } catch (Throwable ignored) {
                isRecording = false;
                return false;
            }
        }

        private boolean resolveNavCutoutPath(View tabBar, float dx, float dy, int w) {
            navCutout.reset();
            try {
                Drawable bg = tabBar.getBackground();
                if (bg != null && bg.getClass().getName().contains("GlassTabBar")) {
                    ensurePillDrawableFields(bg.getClass());
                    if (pillShapesField != null) {
                        Object sObj = pillShapesField.get(bg);
                        if (sObj instanceof Path && !((Path) sObj).isEmpty()) {
                            navCutout.set((Path) sObj);
                            navCutout.offset(dx, dy);
                            return true;
                        }
                    }
                    if (pillRectField != null) {
                        Object rObj = pillRectField.get(bg);
                        if (rObj instanceof RectF) {
                            RectF r = (RectF) rObj;
                            if (r.width() > 0f && r.height() > 0f) {
                                navRect.set(r);
                                navRect.offset(dx, dy);
                                float radius = Math.min(28f * density, navRect.height() / 2f);
                                navCutout.addRoundRect(navRect, radius, radius, Path.Direction.CW);
                                return true;
                            }
                        }
                    }
                }
            } catch (Throwable ignored) {}

            // Fallback: GlassTabBar adds INNER_DP (7dp) inside the pill on left/right padding
            float innerPad = 7f * density;
            float padL = Math.max(0f, tabBar.getPaddingLeft() - innerPad);
            float padR = Math.max(0f, tabBar.getPaddingRight() - innerPad);
            float left = dx + padL;
            float top = dy + tabBar.getPaddingTop();
            float right = dx + tabBar.getWidth() - padR;
            float bottom = dy + tabBar.getHeight() - tabBar.getPaddingBottom();

            if (w > 0 && (right - left) >= w - 2f * density) {
                int pillW = computeNavBarPillWidthPx(activity, density);
                float inset = Math.max(0f, (w - pillW) / 2f);
                left = inset;
                right = w - inset;
            }
            if (right > left && bottom > top) {
                float radius = Math.min(28f * density, (bottom - top) / 2f);
                navRect.set(left, top, right, bottom);
                navCutout.addRoundRect(navRect, radius, radius, Path.Direction.CW);
                return true;
            }
            return false;
        }

        @Override
        @SuppressWarnings("deprecation")
        protected void onDraw(Canvas canvas) {
            canvas.save();
            try {
                int tabId = resId(activity, "tab_bar");
                View tabBar = tabId != 0 ? activity.findViewById(tabId) : null;
                View decor = activity.getWindow().getDecorView();
                if (isTabBarVisible(tabBar, decor, density)) {
                    getLocationInWindow(selfLoc);
                    tabBar.getLocationInWindow(tabLoc);
                    float dx = tabLoc[0] - selfLoc[0];
                    float dy = tabLoc[1] - selfLoc[1];
                    if (resolveNavCutoutPath(tabBar, dx, dy, getWidth())) {
                        if (Build.VERSION.SDK_INT >= 26) {
                            canvas.clipOutPath(navCutout);
                        } else {
                            canvas.clipPath(navCutout, Region.Op.DIFFERENCE);
                        }
                    }
                }
            } catch (Throwable ignored) {}
            drawBlurredBackdrop(canvas);
            canvas.drawColor(0x82000000);
            canvas.restore();
        }
    }

    /**
     * Draws a frosted glass pill background matching HushGram's floating GlassTabBar:
     * GPU-blurred activity content behind the pill + saturation boost + frosted tint + top sheen + hairline rim.
     */
    private static final class FrostedPillDrawable extends Drawable {
        private final Activity activity;
        private final View targetView;
        private final float density;
        private final int pillWidth;
        private final int pillHeight;
        private int pillTopOnScreen;
        private final float cornerRadius;
        private final boolean dark;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Path clipPath = new Path();
        private final Handler handler = new Handler(Looper.getMainLooper());
        private Object blurNode;
        private boolean isRecording;
        private boolean liveRunning;
        private boolean dirty = true;
        private int recordedTop = Integer.MIN_VALUE;

        private final Runnable tick = new Runnable() {
            @Override
            public void run() {
                if (!liveRunning || targetView == null || !targetView.isAttachedToWindow() || !targetView.isShown()) {
                    liveRunning = false;
                    return;
                }
                dirty = true;
                targetView.invalidate();
                handler.postDelayed(this, 45L);
            }
        };

        FrostedPillDrawable(Activity activity, View targetView, float density, int pillWidth, int pillHeight,
                            int pillTopOnScreen, float cornerRadius, boolean dark) {
            this.activity = activity;
            this.targetView = targetView;
            this.density = density;
            this.pillWidth = pillWidth;
            this.pillHeight = pillHeight;
            this.pillTopOnScreen = pillTopOnScreen;
            this.cornerRadius = cornerRadius;
            this.dark = dark;
            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStrokeWidth(Math.max(1f, density));
            rimPaint.setColor(dark ? 0x42FFFFFF : 0x2E000000);
        }

        void startLive() {
            dirty = true;
            if (!liveRunning) {
                liveRunning = true;
                handler.removeCallbacks(tick);
                handler.postDelayed(tick, 45L);
            }
            if (targetView != null) targetView.invalidate();
        }

        void stopLive() {
            liveRunning = false;
            handler.removeCallbacks(tick);
            dirty = true;
        }

        void setTopOnScreen(int topY) {
            if (this.pillTopOnScreen != topY) {
                this.pillTopOnScreen = topY;
                this.dirty = true;
                invalidateSelf();
            }
        }

        private boolean drawFrostedBackdrop(Canvas canvas, int w, int h) {
            if (FrostedGlassMenus.isSolidTheme(activity)) return false;
            if (Build.VERSION.SDK_INT < 31 || !canvas.isHardwareAccelerated() || isRecording) return false;
            if (activity.isFinishing() || activity.isDestroyed()) return false;
            try {
                View decor = activity.getWindow().getDecorView();
                if (!(decor instanceof ViewGroup)) return false;
                ViewGroup vg = (ViewGroup) decor;
                if (vg.getChildCount() == 0) return false;
                View contentRoot = vg.getChildAt(0);
                if (contentRoot == null || !contentRoot.isAttachedToWindow() || contentRoot.getWidth() <= 0) {
                    return false;
                }

                int pad = Math.round(24f * density);
                int nw = w + pad * 2;
                int nh = h + pad * 2;

                RenderNode node = (RenderNode) blurNode;
                if (node == null || !node.hasDisplayList() || recordedTop != pillTopOnScreen || dirty) {
                    if (node == null) {
                        node = new RenderNode("frgram-pill-frost");
                        node.setClipToOutline(true);
                        blurNode = node;
                    }
                    float blurPx = Math.max(2f, 20f * density);
                    ColorMatrix cm = new ColorMatrix();
                    cm.setSaturation(1.25f);
                    node.setRenderEffect(RenderEffect.createChainEffect(
                            RenderEffect.createColorFilterEffect(new ColorMatrixColorFilter(cm)),
                            RenderEffect.createBlurEffect(blurPx, blurPx, Shader.TileMode.CLAMP)));
                    node.setPosition(0, 0, nw, nh);
                    Outline outline = new Outline();
                    outline.setRoundRect(pad, pad, pad + w, pad + h, cornerRadius);
                    node.setOutline(outline);

                    int[] rootLoc = new int[2];
                    contentRoot.getLocationOnScreen(rootLoc);
                    float pillLeftOnScreen = rootLoc[0] + (contentRoot.getWidth() - w) / 2f;
                    float dx = pad - (pillLeftOnScreen - rootLoc[0]);
                    float dy = pad - (pillTopOnScreen - rootLoc[1]);

                    isRecording = true;
                    RecordingCanvas rc = node.beginRecording(nw, nh);
                    try {
                        rc.translate(dx, dy);
                        contentRoot.draw(rc);
                    } finally {
                        node.endRecording();
                        isRecording = false;
                    }
                    dirty = false;
                    recordedTop = pillTopOnScreen;
                }
                int saved = canvas.save();
                clipPath.reset();
                clipPath.addRoundRect(rect, cornerRadius, cornerRadius, Path.Direction.CW);
                canvas.clipPath(clipPath);
                canvas.translate(-pad, -pad);
                canvas.drawRenderNode(node);
                canvas.restoreToCount(saved);
                return true;
            } catch (Throwable ignored) {
                isRecording = false;
                return false;
            }
        }

        @Override
        public void draw(Canvas canvas) {
            int w = getBounds().width();
            int h = getBounds().height();
            if (w <= 0 || h <= 0) return;

            rect.set(0f, 0f, w, h);
            boolean solid = FrostedGlassMenus.isSolidTheme(activity);
            boolean blurred = !solid && drawFrostedBackdrop(canvas, w, h);

            if (solid) {
                fillPaint.setColor(FrostedGlassMenus.resolveSolidColor(activity, dark));
            } else {
                fillPaint.setColor(dark
                        ? (blurred ? 0x9C1F262E : 0xEB181D24)
                        : (blurred ? 0xB8F4F6FA : 0xF0FFFFFF));
            }
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, fillPaint);

            if (!solid) {
                sheenPaint.setShader(new LinearGradient(
                        0f, 0f, 0f, h,
                        dark ? 0x2AFFFFFF : 0x45FFFFFF,
                        dark ? 0x05FFFFFF : 0x08FFFFFF,
                        Shader.TileMode.CLAMP));
                canvas.drawRoundRect(rect, cornerRadius, cornerRadius, sheenPaint);
            }

            float half = rimPaint.getStrokeWidth() / 2f;
            rect.inset(half, half);
            canvas.drawRoundRect(rect, Math.max(0f, cornerRadius - half),
                    Math.max(0f, cornerRadius - half), rimPaint);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter colorFilter) {}
        @Override @SuppressWarnings("deprecation") public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static volatile boolean pillDrawableFieldsResolved;
    private static Field pillShapesField;
    private static Field pillRectField;

    private static void ensurePillDrawableFields(Class<?> cls) {
        if (pillDrawableFieldsResolved) return;
        pillDrawableFieldsResolved = true;
        try {
            pillShapesField = cls.getDeclaredField("shapes");
            pillShapesField.setAccessible(true);
        } catch (Throwable ignored) {}
        try {
            pillRectField = cls.getDeclaredField("rect");
            pillRectField.setAccessible(true);
        } catch (Throwable ignored) {}
    }

    public static int computeNavBarPillWidthPx(Activity activity, float density) {
        int decorW = activity != null ? activity.getWindow().getDecorView().getWidth() : 0;
        try {
            int tabId = resId(activity, "tab_bar");
            View tabBar = tabId != 0 ? activity.findViewById(tabId) : null;
            if (tabBar != null && tabBar.getWidth() > 0) {
                Drawable bg = tabBar.getBackground();
                if (bg != null && bg.getClass().getName().contains("GlassTabBar")) {
                    ensurePillDrawableFields(bg.getClass());
                    if (pillRectField != null) {
                        Object rObj = pillRectField.get(bg);
                        if (rObj instanceof RectF) {
                            int rw = Math.round(((RectF) rObj).width());
                            if (rw > 0 && rw < decorW) {
                                return rw;
                            }
                        }
                    }
                }
                int innerPx = Math.round(7f * density);
                int padL = Math.max(0, tabBar.getPaddingLeft() - innerPx);
                int padR = Math.max(0, tabBar.getPaddingRight() - innerPx);
                int innerW = tabBar.getWidth() - padL - padR;
                if (innerW > 0 && innerW < decorW) {
                    return innerW;
                }
                if (tabBar.getWidth() < decorW) {
                    return tabBar.getWidth();
                }
            }
        } catch (Throwable ignored) {}
        return Math.max(Math.round(240f * density), decorW - Math.round(32f * density));
    }

    public static int computeNavBarHeightPx(Activity activity, float density) {
        try {
            int tabId = resId(activity, "tab_bar");
            View tabBar = tabId != 0 ? activity.findViewById(tabId) : null;
            if (tabBar != null && tabBar.getHeight() > 0) {
                int innerH = tabBar.getHeight() - tabBar.getPaddingTop() - tabBar.getPaddingBottom();
                if (innerH > Math.round(24f * density)) return innerH;
            }
        } catch (Throwable ignored) {}
        return Math.round(52f * density);
    }

    private static boolean isTabBarVisible(View tabBar, View decor, float density) {
        if (tabBar == null || !tabBar.isShown() || tabBar.getHeight() <= 0 || tabBar.getAlpha() <= 0.05f) {
            return false;
        }
        if (tabBar.getTranslationY() >= tabBar.getHeight() * 0.45f) {
            return false;
        }
        if (decor != null && decor.getHeight() > 0) {
            int[] tabLoc = new int[2];
            int[] decorLoc = new int[2];
            tabBar.getLocationOnScreen(tabLoc);
            decor.getLocationOnScreen(decorLoc);
            int winBottom = decorLoc[1] + decor.getHeight();
            int pillTop = tabLoc[1] + tabBar.getPaddingTop();
            if (pillTop >= winBottom - Math.round(18f * density)) {
                return false;
            }
        }
        return true;
    }

    @SuppressWarnings("deprecation")
    private static int getSystemNavInsetBottom(View decor, float density) {
        try {
            WindowInsets insets = decor.getRootWindowInsets();
            if (insets != null) {
                if (Build.VERSION.SDK_INT >= 30) {
                    return insets.getInsets(WindowInsets.Type.navigationBars()).bottom;
                }
                return insets.getSystemWindowInsetBottom();
            }
        } catch (Throwable ignored) {}
        return Math.round(16f * density);
    }

    private static int computeRefreshPillTopY(Activity activity, int heightPx, float density) {
        try {
            View decor = activity.getWindow().getDecorView();
            int tabId = resId(activity, "tab_bar");
            View tabBar = tabId != 0 ? activity.findViewById(tabId) : null;
            if (isTabBarVisible(tabBar, decor, density)) {
                int[] tabLoc = new int[2];
                tabBar.getLocationOnScreen(tabLoc);
                int pillTopOnScreen = tabLoc[1] + tabBar.getPaddingTop();
                if (pillTopOnScreen > heightPx) {
                    return pillTopOnScreen - heightPx - Math.round(10f * density);
                }
            }
            int[] decorLoc = new int[2];
            decor.getLocationOnScreen(decorLoc);
            int winBottom = decorLoc[1] + decor.getHeight();
            if (winBottom > heightPx) {
                int navInset = getSystemNavInsetBottom(decor, density);
                return winBottom - navInset - Math.round(12f * density) - heightPx;
            }
        } catch (Throwable ignored) {}
        return Math.round(400f * density);
    }

    private static CharSequence findDialogTitle(View v) {
        if (v instanceof TextView && v.getVisibility() == View.VISIBLE && !(v instanceof Button)) {
            CharSequence t = ((TextView) v).getText();
            if (t != null && t.length() > 0) return t;
        }
        if (!(v instanceof ViewGroup)) return null;
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) {
            CharSequence found = findDialogTitle(g.getChildAt(i));
            if (found != null) return found;
        }
        return null;
    }

    private static final class RefreshIconDrawable extends Drawable {
        private final boolean isRefresh;
        private final float thicknessTenths;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path tickPath = new Path();

        RefreshIconDrawable(boolean isRefresh, int color, int thicknessTenths) {
            this.isRefresh = isRefresh;
            this.thicknessTenths = thicknessTenths;
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        public void draw(Canvas c) {
            android.graphics.Rect b = getBounds();
            if (b.isEmpty()) return;
            float s = b.width() / 24f;
            float ox = b.left;
            float oy = b.top;
            paint.setStrokeWidth((thicknessTenths / 10f) * s);
            if (!isRefresh) {
                c.drawLine(ox + 6.5f * s, oy + 6.5f * s, ox + 17.5f * s, oy + 17.5f * s, paint);
                c.drawLine(ox + 17.5f * s, oy + 6.5f * s, ox + 6.5f * s, oy + 17.5f * s, paint);
            } else {
                tickPath.reset();
                tickPath.moveTo(ox + 5.5f * s, oy + 12.5f * s);
                tickPath.lineTo(ox + 10.0f * s, oy + 17.0f * s);
                tickPath.lineTo(ox + 18.5f * s, oy + 7.5f * s);
                c.drawPath(tickPath, paint);
            }
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override @SuppressWarnings("deprecation") public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class SavedTextState {
        final float textSizePx;
        final ColorStateList textColors;
        final Drawable[] drawables;
        final int drawablePadding;
        final int gravity;

        SavedTextState(TextView tv) {
            this.textSizePx = tv.getTextSize();
            this.textColors = tv.getTextColors();
            this.drawables = tv.getCompoundDrawablesRelative();
            this.drawablePadding = tv.getCompoundDrawablePadding();
            this.gravity = tv.getGravity();
        }
    }

    /** Every reply bar in the window: the story pager keeps one per neighbouring story. */
    private static final List<java.lang.ref.WeakReference<View>> storyBoxes = new ArrayList<>();
    private static boolean storyLayoutChanged = true;
    private static int storyRestyles;
    private static final ViewTreeObserver.OnGlobalLayoutListener STORY_LAYOUT = () -> storyLayoutChanged = true;

    private static void findStoryBoxes(View v, int boxId, int oldBoxId) {
        int id = v.getId();
        if (id != View.NO_ID && (id == boxId || id == oldBoxId)) {
            storyBoxes.add(new java.lang.ref.WeakReference<>(v));
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) findStoryBoxes(g.getChildAt(i), boxId, oldBoxId);
        }
    }

    /** Says whether anything had to be restyled. */
    private static boolean applyStoryReplyUi(Activity activity) {
        boolean enabled = isStoryMinimalReply(activity);

        if (storyLayoutChanged) {
            storyLayoutChanged = false;
            storyBoxes.clear();
            int boxId = resId(activity, STORY_BOX_ID);
            int oldBoxId = resId(activity, STORY_OLD_BOX_ID);
            if (boxId != 0 || oldBoxId != 0) {
                findStoryBoxes(activity.getWindow().getDecorView(), boxId, oldBoxId);
            }
        }

        boolean changed = false;
        for (java.lang.ref.WeakReference<View> reference : storyBoxes) {
            View box = reference.get();
            if (box == null) continue;
            if (!enabled || hasFocusedEditText(box)) {
                restoreStoryBox(box);
                continue;
            }
            changed |= stripBackgrounds(box);
            TextView msgText = findStoryMessageText(box);
            if (msgText == null) continue;
            if (!savedTexts.containsKey(msgText)) {
                savedTexts.put(msgText, new SavedTextState(msgText));
            }
            SavedTextState orig = savedTexts.get(msgText);
            float targetSize = orig.textSizePx * 1.3f;
            if (Math.abs(msgText.getTextSize() - targetSize) > 0.5f) {
                msgText.setTextSize(TypedValue.COMPLEX_UNIT_PX, targetSize);
                changed = true;
            }
            if (msgText.getCurrentTextColor() != 0x99FFFFFF) {
                msgText.setTextColor(0x99FFFFFF);
                changed = true;
            }
            if ((msgText.getGravity() & Gravity.VERTICAL_GRAVITY_MASK) != Gravity.CENTER_VERTICAL) {
                msgText.setGravity(Gravity.CENTER_VERTICAL);
            }

            Drawable[] cur = msgText.getCompoundDrawablesRelative();
            if (!(cur[0] instanceof StoryMessageIconDrawable)) {
                int iconPx = Math.round(TypedValue.applyDimension(
                        TypedValue.COMPLEX_UNIT_DIP, 22, activity.getResources().getDisplayMetrics()));
                StoryMessageIconDrawable icon = new StoryMessageIconDrawable(iconPx);
                msgText.setCompoundDrawablesRelative(icon, null, null, null);
                msgText.setCompoundDrawablePadding(Math.round(TypedValue.applyDimension(
                        TypedValue.COMPLEX_UNIT_DIP, 10, activity.getResources().getDisplayMetrics())));
                changed = true;
            }
        }
        return changed;
    }

    private static boolean hasFocusedEditText(View v) {
        if (v instanceof EditText && v.hasFocus()) return true;
        if (!(v instanceof ViewGroup)) return false;
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) {
            if (hasFocusedEditText(g.getChildAt(i))) return true;
        }
        return false;
    }

    private static boolean stripBackgrounds(View v) {
        boolean changed = v.getBackground() != null;
        if (v.getBackground() != null && !savedBackgrounds.containsKey(v)) {
            savedBackgrounds.put(v, v.getBackground());
        }
        if (v.getBackground() != null) {
            v.setBackground(null);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                changed |= stripBackgrounds(g.getChildAt(i));
            }
        }
        return changed;
    }

    private static void restoreStoryBox(View v) {
        Drawable bg = savedBackgrounds.remove(v);
        if (bg != null) {
            v.setBackground(bg);
        }
        if (v instanceof TextView) {
            SavedTextState orig = savedTexts.remove(v);
            if (orig != null) {
                TextView tv = (TextView) v;
                tv.setTextSize(TypedValue.COMPLEX_UNIT_PX, orig.textSizePx);
                tv.setTextColor(orig.textColors);
                tv.setCompoundDrawablesRelative(
                        orig.drawables[0], orig.drawables[1], orig.drawables[2], orig.drawables[3]);
                tv.setCompoundDrawablePadding(orig.drawablePadding);
                tv.setGravity(orig.gravity);
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                restoreStoryBox(g.getChildAt(i));
            }
        }
    }

    private static TextView findStoryMessageText(View v) {
        if (v instanceof TextView && v.getVisibility() == View.VISIBLE) {
            CharSequence text = ((TextView) v).getText();
            CharSequence hint = ((TextView) v).getHint();
            if ((text != null && text.length() > 0) || (hint != null && hint.length() > 0)) {
                return (TextView) v;
            }
        }
        if (!(v instanceof ViewGroup)) return null;
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) {
            TextView found = findStoryMessageText(g.getChildAt(i));
            if (found != null) return found;
        }
        return null;
    }

    /**
     * Exact 24x24 viewBox SVG message icon:
     * rect(3,3,18,18, rx=4), line(8,10,16,10), line(8,14,13,14), strokeWidth=1.8, round cap/join.
     */
    private static final class StoryMessageIconDrawable extends Drawable {
        private final int size;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF box = new RectF();

        StoryMessageIconDrawable(int size) {
            this.size = size;
            setBounds(0, 0, size, size);
            paint.setStyle(Paint.Style.STROKE);
            paint.setColor(0xFFFFFFFF);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        public int getIntrinsicWidth() { return size; }

        @Override
        public int getIntrinsicHeight() { return size; }

        @Override
        public void draw(Canvas canvas) {
            float s = getBounds().width() / 24f;
            float ox = getBounds().left;
            float oy = getBounds().top;
            paint.setStrokeWidth(1.8f * s);
            box.set(ox + 3f * s, oy + 3f * s, ox + 21f * s, oy + 21f * s);
            canvas.drawRoundRect(box, 4f * s, 4f * s, paint);
            canvas.drawLine(ox + 8f * s, oy + 10f * s, ox + 16f * s, oy + 10f * s, paint);
            canvas.drawLine(ox + 8f * s, oy + 14f * s, ox + 13f * s, oy + 14f * s, paint);
        }

        @Override
        public void setAlpha(int alpha) { paint.setAlpha(alpha); }

        @Override
        public void setColorFilter(ColorFilter colorFilter) { paint.setColorFilter(colorFilter); }

        @Override
        @SuppressWarnings("deprecation")
        public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static void stabilizeSeekBar(FrameLayout page, int pagerTopInWindow) {
        SeekBar bar = findSeekBar(page, 0);
        if (bar == null || !bar.isShown() || bar.getHeight() <= 0 || !(bar.getParent() instanceof View)) return;

        int windowHeight = bar.getRootView().getHeight();
        if (windowHeight <= 0) return;

        View holder = (View) bar.getParent();
        if (holder.getParent() instanceof View) {
            View row = (View) holder.getParent();
            int h = row.getHeight();
            if (h > 0 && h * 4 <= windowHeight) holder = row;
        }

        page.getLocationInWindow(WIN_LOC);
        boolean settled = Math.abs(WIN_LOC[1] - pagerTopInWindow) <= 2;
        if (settled) {
            float ty = holder.getTranslationY();
            settledSeekTy.put(holder, ty);
            lastKnownSeekTy = ty;
        } else {
            Float saved = settledSeekTy.get(holder);
            if (saved == null) saved = lastKnownSeekTy;
            if (saved != null && Math.abs(holder.getTranslationY() - saved) > 0.5f) {
                holder.setTranslationY(saved);
            }
        }
    }

    private static SeekBar findSeekBar(View view, int depth) {
        if (depth > 14 || view.getVisibility() != View.VISIBLE) return null;
        if (view instanceof SeekBar) return (SeekBar) view;
        if (!(view instanceof ViewGroup)) return null;
        ViewGroup g = (ViewGroup) view;
        for (int i = 0; i < g.getChildCount(); i++) {
            SeekBar found = findSeekBar(g.getChildAt(i), depth + 1);
            if (found != null) return found;
        }
        return null;
    }

    private static void fixPage(FrameLayout page, int columnId, int authorId, int nameId, int photoId) {
        View column = columnId != 0 ? page.findViewById(columnId) : null;
        float colAlpha = column != null ? columnAlpha(column, page) : 1f;
        boolean columnRestored = column != null && colAlpha > 0.05f && restoreMoreInColumn(column, column);
        if (columnRestored) {
            column.requestLayout();
        }

        List<View> rowButtons = new ArrayList<>();
        for (int i = 0; i < page.getChildCount(); i++) {
            View child = page.getChildAt(i);
            if (child.getWidth() > 0 && child.getHeight() > 0
                    && child.getVisibility() != View.GONE
                    && HUSHGRAM_ROW_BUTTON.equals(child.getClass().getName())) {
                if (colAlpha > 0.05f && (child.getVisibility() != View.VISIBLE
                        || child.getAlpha() < colAlpha - 0.05f || columnRestored)) {
                    child.setVisibility(View.VISIBLE);
                    child.setAlpha(colAlpha);
                    child.invalidate();
                }
                if (child.getVisibility() == View.VISIBLE) {
                    rowButtons.add(child);
                }
            }
        }
        if (rowButtons.isEmpty()) return;

        View author = page.findViewById(authorId);
        if (author == null) return;

        float[] nameBounds = resolveNameRow(page, author, nameId, photoId);
        if (nameBounds == null) return;

        float nameTop = nameBounds[1];
        float nameRight = nameBounds[2];
        float nameBottom = nameBounds[3];
        float nameCenterY = (nameTop + nameBottom) / 2f;

        // Include any visible sibling on the username's horizontal band (e.g. Follow button).
        nameRight = extendRightOnLine(author, page, nameTop, nameBottom, nameRight, 0);
        if (author.getParent() instanceof ViewGroup) {
            ViewGroup parent = (ViewGroup) author.getParent();
            for (int i = 0; i < parent.getChildCount(); i++) {
                View sib = parent.getChildAt(i);
                if (sib == author || sib.getVisibility() != View.VISIBLE || sib.getWidth() <= 0
                        || HUSHGRAM_ROW_BUTTON.equals(sib.getClass().getName())) continue;
                float[] at = placeIn(sib, page);
                if (at != null && at[0] >= nameRight - 1f && at[1] < nameBottom && at[1] + sib.getHeight() > nameTop) {
                    nameRight = Math.max(nameRight, at[0] + sib.getWidth());
                }
            }
        }

        // Group buttons into vertical slots (icon + count(s) below it) sorted left-to-right.
        rowButtons.sort((a, b) -> {
            float ax = a.getLeft() + a.getTranslationX() + a.getWidth() * a.getScaleX() / 2f;
            float bx = b.getLeft() + b.getTranslationX() + b.getWidth() * b.getScaleX() / 2f;
            int cmp = Float.compare(ax, bx);
            if (cmp != 0) return cmp;
            float ay = a.getTop() + a.getTranslationY();
            float by = b.getTop() + b.getTranslationY();
            return Float.compare(ay, by);
        });

        List<List<View>> slots = new ArrayList<>();
        float maxRight = -Float.MAX_VALUE;
        for (View b : rowButtons) {
            float bx = b.getLeft() + b.getTranslationX();
            float bw = b.getWidth() * b.getScaleX();
            float cx = bx + bw / 2f;
            if (bx + bw > maxRight) maxRight = bx + bw;

            if (!slots.isEmpty()) {
                List<View> prevSlot = slots.get(slots.size() - 1);
                View first = prevSlot.get(0);
                float fx = first.getLeft() + first.getTranslationX();
                float fw = first.getWidth() * first.getScaleX();
                float fcx = fx + fw / 2f;
                if (Math.abs(cx - fcx) <= Math.max(bw, fw) * 0.55f) {
                    prevSlot.add(b);
                    continue;
                }
            }
            List<View> slot = new ArrayList<>();
            slot.add(b);
            slots.add(slot);
        }

        for (List<View> slot : slots) {
            slot.sort((a, b) -> Float.compare(
                    a.getTop() + a.getTranslationY(),
                    b.getTop() + b.getTranslationY()));
        }

        float density = page.getResources().getDisplayMetrics().density;
        float buttonGap = getButtonGapDp(page.getContext()) * density;
        float countGap = getCountGapDp(page.getContext()) * density;

        int numSlots = slots.size();
        float[] slotW = new float[numSlots];
        float[] slotH = new float[numSlots];
        float totalW = buttonGap * Math.max(0, numSlots - 1);
        float maxRowH = 0f;
        for (int s = 0; s < numSlots; s++) {
            List<View> slot = slots.get(s);
            float w = 0f;
            float h = 0f;
            for (int j = 0; j < slot.size(); j++) {
                View b = slot.get(j);
                float bw = b.getWidth() * b.getScaleX();
                float bh = b.getHeight() * b.getScaleY();
                w = Math.max(w, bw);
                if (j > 0) h += countGap;
                h += bh;
            }
            slotW[s] = w;
            slotH[s] = Math.max(1f, h);
            totalW += w;
            maxRowH = Math.max(maxRowH, slotH[s]);
        }
        if (totalW <= 0f || maxRowH <= 0f) return;

        float minX = maxRight - totalW;
        float nameGap = 4f * density;
        float fit = 1f;
        if (minX < nameRight + nameGap) {
            float availW = maxRight - (nameRight + nameGap);
            if (availW > 24f * density) {
                fit = Math.max(MIN_FIT_SCALE, Math.min(1f, availW / totalW));
            }
        }

        float newRowH = maxRowH * fit;
        float offsetPx = getVerticalOffsetDp(page.getContext()) * density;
        float targetTop = nameCenterY - newRowH / 2f;

        // Prevent automatic placement from overlapping the seekbar/duration, then apply user's offset.
        SeekBar seekBar = findSeekBar(page, 0);
        if (seekBar != null && seekBar.isShown()) {
            float[] barAt = placeIn(seekBar, page);
            if (barAt != null) {
                float maxBottom = barAt[1] - 20f * density;
                if (targetTop + newRowH > maxBottom) {
                    targetTop = maxBottom - newRowH;
                }
            }
        }
        targetTop += offsetPx;

        if (page.getHeight() > 0) {
            targetTop = Math.max(0f, Math.min(targetTop, page.getHeight() - newRowH));
        }

        float curX = maxRight - totalW * fit;
        for (int s = 0; s < numSlots; s++) {
            List<View> slot = slots.get(s);
            float sw = slotW[s] * fit;
            float curY = targetTop;
            for (int j = 0; j < slot.size(); j++) {
                View b = slot.get(j);
                float bw = b.getWidth() * b.getScaleX() * fit;
                float bh = b.getHeight() * b.getScaleY() * fit;
                if (j > 0) curY += countGap * fit;
                float newX = curX + (sw - bw) / 2f;

                b.setPivotX(0f);
                b.setPivotY(0f);
                if (fit != 1f) {
                    b.setScaleX(Math.max(MIN_FIT_SCALE, b.getScaleX() * fit));
                    b.setScaleY(Math.max(MIN_FIT_SCALE, b.getScaleY() * fit));
                }
                float tx = newX - b.getLeft();
                float ty = curY - b.getTop();
                if (Math.abs(b.getTranslationX() - tx) > 0.5f) b.setTranslationX(tx);
                if (Math.abs(b.getTranslationY() - ty) > 0.5f) b.setTranslationY(ty);
                curY += bh;
            }
            curX += sw + buttonGap * fit;
        }
    }

    private static float columnAlpha(View column, View page) {
        float alpha = 1f;
        View at = column;
        while (at != page) {
            if (at != column && at.getVisibility() != View.VISIBLE) return 0f;
            alpha *= at.getAlpha();
            ViewParent parent = at.getParent();
            if (!(parent instanceof View)) return 0f;
            at = (View) parent;
        }
        return alpha;
    }

    /**
     * Keep Instagram's UFI More/Options button (and any faded UFI button/wrapper inside the
     * hidden HushGram column) visible at full alpha so HushGram's ReelButtonRow does not drop
     * or hide the option menu button during Reels UI fade/idle cycles.
     */
    private static boolean restoreMoreInColumn(View view, View column) {
        boolean restored = false;
        if (view != column) {
            int vis = view.getVisibility();
            if (vis == View.GONE) return false;
            boolean isMore = isMoreButton(view);
            boolean faded = view.getAlpha() < 0.99f;
            if (vis == View.INVISIBLE && (isMore || faded)) {
                view.setVisibility(View.VISIBLE);
                restored = true;
            }
            if (faded && (isMore || view.isClickable() || vis == View.VISIBLE)) {
                view.setAlpha(1f);
                restored = true;
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) view;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (restoreMoreInColumn(g.getChildAt(i), column)) {
                    restored = true;
                }
            }
        }
        return restored;
    }

    private static boolean isMoreButton(View view) {
        CharSequence desc = view.getContentDescription();
        if (desc == null) return false;
        String lower = desc.toString().toLowerCase(java.util.Locale.ROOT);
        return lower.contains("more") || lower.contains("option") || lower.contains("menu");
    }

    private static float[] resolveNameRow(FrameLayout page, View author, int nameId, int photoId) {
        View name = shownView(author, nameId);
        float[] at = name != null ? placeIn(name, page) : null;
        if (at == null) {
            float[] block = placeIn(author, page);
            if (block == null) return null;
            return new float[]{block[0], block[1], block[0] + author.getWidth(), block[1] + author.getHeight()};
        }
        float[] row = new float[]{at[0], at[1], at[0] + name.getWidth(), at[1] + name.getHeight()};
        View photo = shownView(author, photoId);
        float[] pic = photo != null ? placeIn(photo, page) : null;
        if (pic != null && pic[1] < row[3] && pic[1] + photo.getHeight() > row[1]) {
            row[0] = Math.min(row[0], pic[0]);
            row[1] = Math.min(row[1], pic[1]);
            row[3] = Math.max(row[3], pic[1] + photo.getHeight());
        }
        return row;
    }

    private static View shownView(View root, int id) {
        if (id == 0) return null;
        View v = root.findViewById(id);
        if (v == null || v == root || v.getWidth() <= 0 || v.getHeight() <= 0) return null;
        for (View cur = v; cur != root; cur = (View) cur.getParent()) {
            if (cur.getVisibility() != View.VISIBLE || !(cur.getParent() instanceof View)) return null;
        }
        return v;
    }

    private static float extendRightOnLine(View view, FrameLayout page, float top, float bottom,
                                           float right, int depth) {
        if (!(view instanceof ViewGroup) || depth >= MAX_DEPTH) return right;
        ViewGroup group = (ViewGroup) view;
        for (int i = 0; i < group.getChildCount(); i++) {
            View next = group.getChildAt(i);
            if (next.getVisibility() != View.VISIBLE || next.getWidth() <= 0
                    || HUSHGRAM_ROW_BUTTON.equals(next.getClass().getName())) continue;
            float[] at = placeIn(next, page);
            if (at == null) continue;
            if (at[0] >= right - 1f && at[1] < bottom && at[1] + next.getHeight() > top) {
                right = Math.max(right, at[0] + next.getWidth());
            } else {
                right = extendRightOnLine(next, page, top, bottom, right, depth + 1);
            }
        }
        return right;
    }

    private static int resId(Context ctx, String name) {
        if (ctx == null) return 0;
        Integer cached = resIdCache.get(name);
        if (cached != null) return cached;
        int id = ctx.getResources().getIdentifier(name, "id", ctx.getPackageName());
        if (id != 0) resIdCache.put(name, id);
        return id;
    }

    private static void findShownWithId(View root, int id, List<View> out) {
        if (out.size() >= MAX_VIEWERS || root.getVisibility() != View.VISIBLE) return;
        if (root.getId() == id) {
            out.add(root);
            return;
        }
        if (!(root instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) root;
        for (int i = 0; i < g.getChildCount(); i++) {
            findShownWithId(g.getChildAt(i), id, out);
        }
    }

    private static ViewGroup pagesOf(ViewGroup pager) {
        if (pager.getChildCount() == 1 && pager.getChildAt(0) instanceof ViewGroup) {
            return (ViewGroup) pager.getChildAt(0);
        }
        return pager;
    }

    private static float[] placeIn(View view, View page) {
        float x = 0f;
        float y = 0f;
        View at = view;
        while (at != page) {
            x += at.getLeft() + at.getTranslationX();
            y += at.getTop() + at.getTranslationY();
            ViewParent parent = at.getParent();
            if (!(parent instanceof View)) return null;
            at = (View) parent;
            if (at != page) {
                x -= at.getScrollX();
                y -= at.getScrollY();
            }
        }
        return new float[]{x, y};
    }

    private static volatile boolean rowButtonOrigFieldResolved;
    private static Field rowButtonOrigField;
    private static final WeakHashMap<ImageView, Drawable> origSaveDrawables = new WeakHashMap<>();

    private static void applyRoundedSaveIcon(Context ctx, List<View> rowButtons) {
        try {
            boolean enabled = isRoundedSaveIconEnabled(ctx);
            float density = ctx.getResources().getDisplayMetrics().density;
            for (int i = 0; i < rowButtons.size(); i++) {
                View rowBtn = rowButtons.get(i);
                if (!rowButtonOrigFieldResolved) {
                    rowButtonOrigFieldResolved = true;
                    try {
                        rowButtonOrigField = rowBtn.getClass().getDeclaredField("original");
                        rowButtonOrigField.setAccessible(true);
                    } catch (Throwable ignored) {}
                }
                if (rowButtonOrigField == null) return;
                Object origObj = rowButtonOrigField.get(rowBtn);
                if (!(origObj instanceof View)) continue;
                View orig = (View) origObj;
                if (orig instanceof TextView) continue;

                boolean isSave = false;
                CharSequence cd = rowBtn.getContentDescription();
                if (cd != null && cd.toString().toLowerCase().contains("save")) {
                    isSave = true;
                } else if (orig.getId() != View.NO_ID) {
                    try {
                        String name = orig.getResources().getResourceEntryName(orig.getId());
                        if (name != null && name.contains("save")) {
                            isSave = true;
                        }
                    } catch (Throwable ignored) {}
                }
                if (!isSave) continue;

                ImageView iv = findSaveImageView(orig);
                if (iv == null) continue;
                Drawable cur = iv.getDrawable();

                if (!enabled) {
                    if (cur instanceof RoundedBookmarkDrawable) {
                        Drawable origD = origSaveDrawables.remove(iv);
                        if (origD != null) {
                            iv.setImageDrawable(origD);
                            rowBtn.invalidate();
                        }
                    }
                    return;
                }

                if (!(cur instanceof RoundedBookmarkDrawable) && cur != null && !origSaveDrawables.containsKey(iv)) {
                    origSaveDrawables.put(iv, cur);
                }

                boolean saved = orig.isSelected() || iv.isSelected();
                if (!saved && cd != null) {
                    String s = cd.toString().toLowerCase();
                    if (s.contains("remove") || s.contains("saved") || s.contains("unsave")) {
                        saved = true;
                    }
                }
                if (!(cur instanceof RoundedBookmarkDrawable)
                        || ((RoundedBookmarkDrawable) cur).saved != saved) {
                    int targetPx = measureSiblingIconSizePx(rowButtons, rowBtn, density);
                    iv.setImageDrawable(new RoundedBookmarkDrawable(targetPx, targetPx, saved));
                    rowBtn.invalidate();
                }
                return;
            }
        } catch (Throwable ignored) {}
    }

    private static int measureSiblingIconSizePx(List<View> rowButtons, View saveRowBtn, float density) {
        int fallback = Math.round(24f * density);
        int minPx = Math.round(18f * density);
        int maxPx = Math.round(26f * density);
        try {
            for (int i = 0; i < rowButtons.size(); i++) {
                View b = rowButtons.get(i);
                if (b == saveRowBtn) continue;
                Object origObj = rowButtonOrigField.get(b);
                if (!(origObj instanceof View) || origObj instanceof TextView) continue;
                ImageView sibIv = findSaveImageView((View) origObj);
                if (sibIv == null) continue;
                Drawable d = sibIv.getDrawable();
                if (d == null) continue;
                int dw = d.getBounds().width() > 0 ? d.getBounds().width() : d.getIntrinsicWidth();
                if (dw >= minPx && dw <= maxPx) {
                    return dw;
                }
            }
        } catch (Throwable ignored) {}
        return fallback;
    }

    private static ImageView findSaveImageView(View v) {
        if (v instanceof ImageView) return (ImageView) v;
        if (!(v instanceof ViewGroup)) return null;
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) {
            ImageView found = findSaveImageView(g.getChildAt(i));
            if (found != null) return found;
        }
        return null;
    }

    /**
     * Modern rounded bookmark icon for HushGram's Reels row Save button.
     */
    private static final class RoundedBookmarkDrawable extends Drawable {
        private final int width;
        private final int height;
        final boolean saved;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private float lastW = -1f;
        private float lastH = -1f;

        RoundedBookmarkDrawable(int width, int height, boolean saved) {
            this.width = width;
            this.height = height;
            this.saved = saved;
            setBounds(0, 0, width, height);
            paint.setColor(0xFFFFFFFF);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        public int getIntrinsicWidth() { return width; }

        @Override
        public int getIntrinsicHeight() { return height; }

        @Override
        public void draw(Canvas canvas) {
            int bw = getBounds().width();
            int bh = getBounds().height();
            if (bw <= 0 || bh <= 0) return;
            int iconPx = Math.min(Math.min(bw, bh), Math.min(width, height));
            float ox = getBounds().left + (bw - iconPx) / 2f;
            float oy = getBounds().top + (bh - iconPx) / 2f;
            float s = iconPx / 24f;

            if (lastW != bw || lastH != bh) {
                lastW = bw;
                lastH = bh;
                path.reset();
                path.moveTo(ox + 5.2f * s, oy + 3.5f * s);
                path.lineTo(ox + 18.8f * s, oy + 3.5f * s);
                path.lineTo(ox + 18.8f * s, oy + 20.5f * s);
                path.lineTo(ox + 12f * s, oy + 16.0f * s);
                path.lineTo(ox + 5.2f * s, oy + 20.5f * s);
                path.close();
                paint.setPathEffect(new CornerPathEffect(2.4f * s));
            }

            if (saved) {
                paint.setStyle(Paint.Style.FILL_AND_STROKE);
                paint.setStrokeWidth(1.5f * s);
            } else {
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(2.0f * s);
            }
            canvas.drawPath(path, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter colorFilter) { paint.setColorFilter(colorFilter); }
        @Override @SuppressWarnings("deprecation") public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
