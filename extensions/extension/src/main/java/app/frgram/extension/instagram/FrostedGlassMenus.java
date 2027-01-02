package app.frgram.extension.instagram;

import android.app.Activity;
import android.app.Application;
import android.app.Dialog;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.RecordingCanvas;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.RenderEffect;
import android.graphics.RenderNode;
import android.graphics.Shader;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.RoundRectShape;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.Window;
import android.widget.AdapterView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Applies a live frosted glass blur background (RenderNode + RenderEffect, matching HushGram's
 * floating nav bar and FRgram's Story flyout menu) to:
 * 1) Instagram & HushGram flyout menus (PopupWindow / GlassMenu.OPEN)
 * 2) HushGram popup dialogs & bottom sheets (ScreenColors / GlassMenu.dialogPane / BottomSheets)
 */
public final class FrostedGlassMenus {

    private static final String PREFS_FILE = "frgram_row_fix";
    private static final String KEY_FROSTED_FLYOUTS = "frosted_flyout_menus";
    private static final String KEY_FROSTED_POPUPS = "frosted_hushgram_popups";
    private static final String KEY_FROST_THEME = "frost_theme";
    private static final String HUSHGRAM_GLASS_MENU =
            "app.hushgram.extension.instagram.misc.GlassMenu";
    private static final String HUSHGRAM_LONG_PRESS_OVERLAY =
            "app.hushgram.extension.instagram.reels.LongPressButtons$Overlay";
    private static final String FRGRAM_LONG_PRESS_OVERLAY =
            "app.frgram.extension.instagram.FrgramLongPressButtons$Overlay";
    private static final String DIVIDER_TAG = "frgram_flyout_divider";

    private static volatile boolean patchFlyouts;
    private static volatile boolean patchPopups;
    private static volatile boolean patchHushGramMenus;
    private static volatile boolean callbacksInstalled;
    private static volatile Context appContext;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Set<String> HUSHGRAM_FLYOUT_LABELS = new HashSet<>(Arrays.asList(
            "download", "download cover", "download all", "download photo", "download video",
            "download as video", "download as photo", "save profile picture", "view profile picture",
            "save profile", "copy caption", "copy bio", "copy username", "copy full name",
            "copy text", "playback speed", "open in another player", "custom icon",
            "saved profiles", "viewing history", "online history", "seen choice",
            "select text", "mark as seen", "sent requests"
    ));

    private static boolean glassMenuResolved;
    private static Field glassMenuOpenField;
    private static boolean hushAmoledResolved;
    private static Object glassTintSettingObj;
    private static Object blackLookSettingObj;
    private static Method hushGetMethod;
    private static Method wmgGetInstanceMethod;
    private static Field wmgViewsField;

    private static final WeakHashMap<Activity, ViewTreeObserver.OnGlobalLayoutListener> watchers =
            new WeakHashMap<>();
    private static final WeakHashMap<Activity, ViewTreeObserver.OnWindowFocusChangeListener> focusWatchers =
            new WeakHashMap<>();

    private FrostedGlassMenus() {}

    public static void installHushGramMenus(Context context) {
        patchHushGramMenus = true;
        FeedSeekbarFix.ensureInstalled(context);
        ensureInstalled(context);
    }

    public static void installFlyouts(Context context) {
        patchFlyouts = true;
        ensureInstalled(context);
    }

    public static void installPopups(Context context) {
        patchPopups = true;
        ensureInstalled(context);
    }

    private static void ensureInstalled(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext();
        if (app != null) appContext = app;
        if (callbacksInstalled) return;
        if (!(app instanceof Application)) return;
        callbacksInstalled = true;

        ((Application) app).registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityResumed(Activity activity) {
                attachWatcher(activity);
            }

            @Override
            public void onActivityPaused(Activity activity) {
                detachWatcher(activity);
            }

            @Override public void onActivityCreated(Activity a, Bundle b) {}
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle out) {}
            @Override public void onActivityDestroyed(Activity a) { detachWatcher(a); }
        });
    }

    public static boolean isFlyoutsPatchInstalled() { return patchFlyouts; }
    public static boolean isPopupsPatchInstalled() { return patchPopups; }

    public static boolean isFlyoutsEnabled(Context context) {
        try {
            Context ctx = context != null ? context : appContext;
            if (ctx == null) return true;
            return ctx.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .getBoolean(KEY_FROSTED_FLYOUTS, true);
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static void setFlyoutsEnabled(Context context, boolean enabled) {
        try {
            Context ctx = context != null ? context : appContext;
            if (ctx == null) return;
            ctx.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .edit().putBoolean(KEY_FROSTED_FLYOUTS, enabled).apply();
        } catch (Throwable ignored) {}
    }

    public static boolean isPopupsEnabled(Context context) {
        try {
            Context ctx = context != null ? context : appContext;
            if (ctx == null) return true;
            return ctx.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .getBoolean(KEY_FROSTED_POPUPS, true);
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static void setPopupsEnabled(Context context, boolean enabled) {
        try {
            Context ctx = context != null ? context : appContext;
            if (ctx == null) return;
            ctx.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .edit().putBoolean(KEY_FROSTED_POPUPS, enabled).apply();
        } catch (Throwable ignored) {}
    }

    public static String getFrostTheme(Context context) {
        try {
            Context ctx = context != null ? context : appContext;
            if (ctx == null) return "dark";
            String v = ctx.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .getString(KEY_FROST_THEME, "dark");
            if ("light".equals(v) || "auto".equals(v) || "solid".equals(v)) return v;
            return "dark";
        } catch (Throwable ignored) {
            return "dark";
        }
    }

    public static void setFrostTheme(Context context, String theme) {
        try {
            Context ctx = context != null ? context : appContext;
            if (ctx == null) return;
            String v = ("light".equals(theme) || "auto".equals(theme) || "solid".equals(theme)) ? theme : "dark";
            ctx.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .edit().putString(KEY_FROST_THEME, v).apply();
        } catch (Throwable ignored) {}
    }

    public static boolean isSolidTheme(Context context) {
        return "solid".equals(getFrostTheme(context));
    }

    public static boolean isAmoledTheme(Context context) {
        try {
            if (!hushAmoledResolved) {
                hushAmoledResolved = true;
                Class<?> cls = Class.forName("app.hushgram.extension.instagram.settings.Settings");
                try {
                    Field f1 = cls.getDeclaredField("GLASS_TAB_BAR_TINT");
                    f1.setAccessible(true);
                    glassTintSettingObj = f1.get(null);
                    if (glassTintSettingObj != null) {
                        hushGetMethod = glassTintSettingObj.getClass().getMethod("get");
                    }
                } catch (Throwable ignored) {}
                try {
                    Field f2 = cls.getDeclaredField("SETTINGS_BLACK_LOOK");
                    f2.setAccessible(true);
                    blackLookSettingObj = f2.get(null);
                    if (blackLookSettingObj != null && hushGetMethod == null) {
                        hushGetMethod = blackLookSettingObj.getClass().getMethod("get");
                    }
                } catch (Throwable ignored) {}
            }
            if (glassTintSettingObj != null) {
                Object v = glassTintSettingObj.getClass().getMethod("get").invoke(glassTintSettingObj);
                if (v != null && "AMOLED".equalsIgnoreCase(v.toString())) {
                    return true;
                }
            }
            if (blackLookSettingObj != null) {
                Object v = blackLookSettingObj.getClass().getMethod("get").invoke(blackLookSettingObj);
                if (v instanceof Boolean && (Boolean) v) {
                    return true;
                }
            }
            if (context instanceof Activity) {
                Window w = ((Activity) context).getWindow();
                if (w != null && isInstagramDarkTheme(context)) {
                    Drawable bg = w.getDecorView().getBackground();
                    if (bg instanceof ColorDrawable && ((ColorDrawable) bg).getColor() == Color.BLACK) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    public static int resolveSolidColor(Context context, boolean dark) {
        if (!dark) return 0xFFFFFFFF;
        return isAmoledTheme(context) ? 0xFF000000 : 0xFF181B20;
    }

    public static boolean isInstagramDarkTheme(Context context) {
        try {
            Context ctx = context != null ? context : appContext;
            if (ctx == null) return true;
            int night = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            return night != Configuration.UI_MODE_NIGHT_NO;
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static boolean resolveDarkFrost(Context context, boolean surfaceIsDark) {
        String theme = getFrostTheme(context);
        if ("light".equals(theme)) return false;
        if ("dark".equals(theme)) return true;
        if ("solid".equals(theme)) return isInstagramDarkTheme(context);
        return surfaceIsDark;
    }

    private static void attachWatcher(final Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        try {
            final View decor = activity.getWindow().getDecorView();
            if (!watchers.containsKey(activity)) {
                ViewTreeObserver.OnGlobalLayoutListener listener = () -> scanWindows(activity);
                decor.getViewTreeObserver().addOnGlobalLayoutListener(listener);
                watchers.put(activity, listener);
            }
            if (!focusWatchers.containsKey(activity)) {
                ViewTreeObserver.OnWindowFocusChangeListener focusListener = hasFocus -> {
                    scanWindows(activity);
                    MAIN.post(() -> scanWindows(activity));
                    MAIN.postDelayed(() -> scanWindows(activity), 60L);
                };
                decor.getViewTreeObserver().addOnWindowFocusChangeListener(focusListener);
                focusWatchers.put(activity, focusListener);
            }
        } catch (Throwable ignored) {}
    }

    private static void detachWatcher(Activity activity) {
        if (activity == null) return;
        ViewTreeObserver.OnGlobalLayoutListener listener = watchers.remove(activity);
        ViewTreeObserver.OnWindowFocusChangeListener focusListener = focusWatchers.remove(activity);
        try {
            ViewTreeObserver vto = activity.getWindow().getDecorView().getViewTreeObserver();
            if (listener != null) vto.removeOnGlobalLayoutListener(listener);
            if (focusListener != null) vto.removeOnWindowFocusChangeListener(focusListener);
        } catch (Throwable ignored) {}
    }

    private static boolean isInReelsSection(Activity activity) {
        try {
            View decor = activity.getWindow().getDecorView();
            int screenW = decor.getWidth();
            int screenH = decor.getHeight();
            if (screenW <= 0 || screenH <= 0) return false;
            String pkg = activity.getPackageName();
            int sheetHolderId = activity.getResources().getIdentifier("layout_container_bottom_sheet", "id", pkg);
            String[] ids = {"clips_viewer_view_pager", "clips_swipe_refresh_container", "clips_author_info_component"};
            for (String name : ids) {
                int id = activity.getResources().getIdentifier(name, "id", pkg);
                if (id != 0) {
                    View v = activity.findViewById(id);
                    if (isViewOnScreenAndUncovered(v, screenW, screenH, sheetHolderId)) {
                        return true;
                    }
                }
            }
        } catch (Throwable ignored) {}
        return false;
    }

    private static boolean isViewOnScreenAndUncovered(View v, int screenW, int screenH, int sheetHolderId) {
        if (v == null || !v.isShown() || v.getWidth() <= 0 || v.getHeight() <= 0) return false;
        Rect r = new Rect();
        if (!v.getGlobalVisibleRect(r)) return false;
        if (r.width() < screenW * 0.25f || r.height() < screenH * 0.15f) return false;

        View cur = v;
        while (cur.getParent() instanceof ViewGroup) {
            ViewGroup parent = (ViewGroup) cur.getParent();
            if (cur.getAlpha() <= 0.05f || cur.getVisibility() != View.VISIBLE) return false;
            int idx = parent.indexOfChild(cur);
            for (int i = idx + 1; i < parent.getChildCount(); i++) {
                View sib = parent.getChildAt(i);
                if (sib == null || sib.getVisibility() != View.VISIBLE || sib.getAlpha() <= 0.05f) continue;
                if (sheetHolderId != 0 && sib.getId() == sheetHolderId) continue;
                if (sib.getWidth() >= screenW * 0.6f && sib.getHeight() >= screenH * 0.6f) {
                    Rect sr = new Rect();
                    if (sib.getGlobalVisibleRect(sr) && sr.width() >= screenW * 0.6f && sr.height() >= screenH * 0.6f) {
                        return false;
                    }
                }
            }
            cur = parent;
        }
        return true;
    }

    private static String currentThemeTag(Context context, boolean dark) {
        return (dark ? "D" : "L") + ":" + (isSolidTheme(context) ? "S" : "F") + ":" + (isAmoledTheme(context) ? "A" : "N");
    }

    private static boolean needsRestyle(View target, String themeTag) {
        Drawable bg = target.getBackground();
        if (!(bg instanceof FrostedSurfaceDrawable)) return true;
        return !themeTag.equals(((FrostedSurfaceDrawable) bg).themeTag);
    }

    private static boolean rescanQueued;

    private static void scanWindows(Activity activity) {
        if (activity == null || activity.isFinishing() || activity.isDestroyed()) return;
        boolean doFlyouts = patchFlyouts && isFlyoutsEnabled(activity);
        boolean doPopups = patchPopups && isPopupsEnabled(activity);
        boolean doHush = patchHushGramMenus;
        if (!doFlyouts && !doPopups && !doHush) return;

        View activityDecor = activity.getWindow().getDecorView();
        if (doHush && activityDecor instanceof ViewGroup) {
            ViewGroup dg = (ViewGroup) activityDecor;
            for (int i = dg.getChildCount() - 1; i >= 0; i--) {
                View child = dg.getChildAt(i);
                String childName = child.getClass().getName();
                if (child instanceof ViewGroup && child.isShown()
                        && (HUSHGRAM_LONG_PRESS_OVERLAY.equals(childName)
                        || FRGRAM_LONG_PRESS_OVERLAY.equals(childName))) {
                    applyThemeToLongPressOverlay(activity, (ViewGroup) child);
                }
            }
        }

        if (FeedScroll.busy(activity)) {
            // Not dropped: a popup's own list can count as scrolling while it opens.
            if (!rescanQueued) {
                rescanQueued = true;
                MAIN.postDelayed(() -> {
                    rescanQueued = false;
                    scanWindows(activity);
                }, 200L);
            }
            return;
        }
        if (isInReelsSection(activity)) return;

        float density = activity.getResources().getDisplayMetrics().density;

        if (doFlyouts || doHush) {
            styleHushGramFlyouts(activity, density);
        }

        List<View> roots = getGlobalWindowViews();
        if (roots.isEmpty()) return;

        int screenW = activityDecor.getWidth();
        int screenH = activityDecor.getHeight();
        for (int i = 0; i < roots.size(); i++) {
            View root = roots.get(i);
            if (root == null || root == activityDecor) continue;
            if (!root.isShown() || root.getWidth() <= 0 || root.getHeight() <= 0) continue;
            if (isFrgramOwnedRoot(root)) continue;

            String clsName = root.getClass().getName();
            if (clsName.contains("PopupDecorView")) {
                boolean match = doFlyouts
                        ? looksLikeFlyoutPopup(root, screenW, screenH, density)
                        : (doHush && looksLikeHushGramFlyoutPopup(root, screenW, screenH, density));
                if (match) {
                    applyFrostToPopupRoot(activity, root, density);
                }
                continue;
            }

            if ((doPopups || doHush) && clsName.contains("DecorView")) {
                if (looksLikeHushGramPopupDialog(activity, root, screenW, screenH, density)) {
                    applyFrostToDialogRoot(activity, root, density);
                }
            }
        }
    }

    private static void styleHushGramFlyouts(Activity activity, float density) {
        try {
            if (!glassMenuResolved) {
                glassMenuResolved = true;
                Class<?> cls = Class.forName(HUSHGRAM_GLASS_MENU);
                glassMenuOpenField = cls.getDeclaredField("OPEN");
                glassMenuOpenField.setAccessible(true);
            }
            if (glassMenuOpenField == null) return;
            Object mapObj = glassMenuOpenField.get(null);
            if (!(mapObj instanceof Map<?, ?>)) return;
            for (Object val : ((Map<?, ?>) mapObj).values()) {
                if (!(val instanceof Dialog)) continue;
                Dialog d = (Dialog) val;
                if (!d.isShowing()) continue;
                Window w = d.getWindow();
                if (w == null) continue;
                View decor = w.getDecorView();
                if (decor == null) continue;
                boolean dark = resolveDarkFrost(activity, isDarkBackground(decor.getBackground(), true));
                String tag = currentThemeTag(activity, dark);
                if (needsRestyle(decor, tag)) {
                    clearWindowBlur(w);
                    applyFrostToView(activity, decor, null, 18f * density, false, dark, density, tag);
                    adaptTextContrast(decor, dark, 0);
                }
                compactAndDivideFlyoutRows(decor, dark, density);
            }
        } catch (Throwable ignored) {}
    }

    private static void compactAndDivideFlyoutRows(View root, boolean dark, float density) {
        try {
            int color = dark ? 0x1AFFFFFF : 0x14000000;
            addRowDividersRecursive(root, color, Math.round(14f * density), density, 0);
        } catch (Throwable ignored) {}
    }

    private static void addRowDividersToLinearLayout(View root, boolean dark, float density) {
        compactAndDivideFlyoutRows(root, dark, density);
    }

    private static void addRowDividersRecursive(View v, int color, int marginPx, float density, int depth) {
        if (depth > 8 || !(v instanceof ViewGroup) || v.getVisibility() != View.VISIBLE) return;
        if (v instanceof ListView) {
            ListView lv = (ListView) v;
            lv.setDivider(new ColorDrawable(color));
            lv.setDividerHeight(1);
            return;
        }
        if (v instanceof LinearLayout && ((LinearLayout) v).getOrientation() == LinearLayout.VERTICAL) {
            LinearLayout ll = (LinearLayout) v;
            int rowCount = 0;
            for (int i = 0; i < ll.getChildCount(); i++) {
                View c = ll.getChildAt(i);
                if (c.getVisibility() == View.VISIBLE && !DIVIDER_TAG.equals(c.getTag())) {
                    rowCount++;
                }
            }
            if (rowCount >= 2) {
                int padH = Math.round(14f * density);
                int padV = Math.round(9.5f * density);
                for (int i = 0; i < ll.getChildCount(); i++) {
                    View c = ll.getChildAt(i);
                    if (c.getVisibility() == View.VISIBLE && !DIVIDER_TAG.equals(c.getTag())) {
                        c.setMinimumHeight(0);
                        if (c instanceof ViewGroup) {
                            c.setPadding(padH, padV, padH, padV);
                            compactRowText((ViewGroup) c, density);
                        }
                    }
                }
                for (int i = ll.getChildCount() - 1; i > 0; i--) {
                    View cur = ll.getChildAt(i);
                    View prev = ll.getChildAt(i - 1);
                    if (DIVIDER_TAG.equals(cur.getTag()) || DIVIDER_TAG.equals(prev.getTag())) continue;
                    if (cur.getVisibility() != View.VISIBLE || prev.getVisibility() != View.VISIBLE) continue;
                    View div = new View(ll.getContext());
                    div.setTag(DIVIDER_TAG);
                    div.setBackgroundColor(color);
                    LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, 1);
                    dlp.setMargins(marginPx, 0, marginPx, 0);
                    ll.addView(div, i, dlp);
                }
                return;
            }
        }
        ViewGroup g = (ViewGroup) v;
        for (int i = 0; i < g.getChildCount(); i++) {
            addRowDividersRecursive(g.getChildAt(i), color, marginPx, density, depth + 1);
        }
    }

    private static void compactRowText(ViewGroup row, float density) {
        for (int i = 0; i < row.getChildCount(); i++) {
            View c = row.getChildAt(i);
            if (c instanceof TextView) {
                TextView tv = (TextView) c;
                if (tv.getTextSize() > 14.2f * density) {
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
                }
            }
        }
    }

    private static boolean isFrgramOwnedRoot(View root) {
        String bgName = root.getBackground() != null ? root.getBackground().getClass().getName() : "";
        if (bgName.startsWith("app.frgram.extension.")) return true;
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c.getBackground() != null
                        && c.getBackground().getClass().getName().startsWith("app.frgram.extension.")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean looksLikeFlyoutPopup(View root, int screenW, int screenH, float density) {
        int w = root.getWidth();
        int h = root.getHeight();
        if (w < Math.round(96f * density) || h < Math.round(52f * density)) return false;
        if (screenW > 0 && w >= screenW * 0.94f && screenH > 0 && h >= screenH * 0.90f) return false;
        return hasInteractiveMenuContent(root, 0);
    }

    private static boolean looksLikeHushGramFlyoutPopup(View root, int screenW, int screenH, float density) {
        if (!looksLikeFlyoutPopup(root, screenW, screenH, density)) return false;
        return hasHushGramMenuLabel(root, 0);
    }

    private static boolean hasHushGramMenuLabel(View v, int depth) {
        if (depth > 8 || v == null || v.getVisibility() != View.VISIBLE) return false;
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null && HUSHGRAM_FLYOUT_LABELS.contains(cs.toString().trim().toLowerCase(Locale.US))) {
                return true;
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (hasHushGramMenuLabel(g.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    private static boolean hasInteractiveMenuContent(View v, int depth) {
        if (depth > 6 || v == null || v.getVisibility() != View.VISIBLE) return false;
        if (v instanceof AdapterView) return true;
        if (v.getClass().getName().contains("RecyclerView")) return true;
        if (depth > 0 && v.isClickable()) return true;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (hasInteractiveMenuContent(g.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    private static boolean looksLikeHushGramPopupDialog(Activity activity, View root,
                                                       int screenW, int screenH, float density) {
        if (screenW > 0 && root.getWidth() >= screenW * 0.96f
                && screenH > 0 && root.getHeight() >= screenH * 0.92f) {
            return false;
        }
        Drawable bg = root.getBackground();
        if (bg instanceof GradientDrawable) {
            float cr = getGradientCornerRadius((GradientDrawable) bg);
            if (Math.abs(cr - 18f * density) <= 3f * density
                    || Math.abs(cr - 12f * density) <= 2f * density) {
                return true;
            }
        }
        int titleId = activity.getResources().getIdentifier("alertTitle", "id", "android");
        View title = titleId != 0 ? root.findViewById(titleId) : null;
        if (title instanceof TextView && ((TextView) title).getPaint().getShader() != null) {
            return true;
        }
        return hasCustomDialogShapeCard(root, 0);
    }

    private static boolean hasCustomDialogShapeCard(View v, int depth) {
        if (depth > 4 || v == null || v.getVisibility() != View.VISIBLE) return false;
        if (v instanceof LinearLayout && v.getBackground() instanceof ShapeDrawable) {
            ShapeDrawable sd = (ShapeDrawable) v.getBackground();
            if (sd.getShape() instanceof RoundRectShape) return true;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (hasCustomDialogShapeCard(g.getChildAt(i), depth + 1)) return true;
            }
        }
        return false;
    }

    private static float getGradientCornerRadius(GradientDrawable gd) {
        if (Build.VERSION.SDK_INT >= 24) {
            try { return gd.getCornerRadius(); } catch (Throwable ignored) {}
        }
        return -1f;
    }

    private static void applyFrostToPopupRoot(Activity activity, View root, float density) {
        View card = findInnermostMenuCard(root, root.getWidth(), root.getHeight(), 0);
        if (card == null) card = root;

        boolean dark = resolveDarkFrost(activity, isDarkBackground(card.getBackground(), true));
        String tag = currentThemeTag(activity, dark);
        if (!needsRestyle(card, tag)) return;

        float radius = 18f * density;
        if (card.getBackground() instanceof GradientDrawable) {
            float cr = getGradientCornerRadius((GradientDrawable) card.getBackground());
            if (cr >= 8f * density && cr <= 28f * density) {
                radius = cr;
            }
        }

        // Clear opaque wrappers above & below card (e.g. PopupBackgroundView / RecyclerView / ScrollView)
        clearOpaqueAncestorChain(root, card);
        clearOpaqueListContainers(card);
        applyFrostToView(activity, card, null, radius, false, dark, density, tag);
        compactAndDivideFlyoutRows(card, dark, density);
        adaptTextContrast(card, dark, 0);
    }

    private static View findInnermostMenuCard(View v, int rootW, int rootH, int depth) {
        if (depth > 6 || v == null || v.getVisibility() != View.VISIBLE) return null;
        View best = null;
        if (hasOpaqueOrRoundedBg(v) && v.getWidth() >= rootW * 0.7f && v.getHeight() >= rootH * 0.7f) {
            best = v;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c.getWidth() >= rootW * 0.7f && c.getHeight() >= rootH * 0.7f) {
                    View deeper = findInnermostMenuCard(c, rootW, rootH, depth + 1);
                    if (deeper != null) best = deeper;
                }
            }
        }
        return best;
    }

    private static boolean hasOpaqueOrRoundedBg(View v) {
        Drawable bg = v.getBackground();
        if (bg == null) return false;
        if (bg instanceof ColorDrawable && ((ColorDrawable) bg).getColor() == 0) return false;
        return true;
    }

    private static void clearOpaqueAncestorChain(View root, View target) {
        View cur = root;
        while (cur != null && cur != target) {
            cur.setBackground(new ColorDrawable(0));
            cur.setElevation(0f);
            if (!(cur instanceof ViewGroup)) break;
            ViewGroup g = (ViewGroup) cur;
            View next = null;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (c == target || isAncestorOf(c, target)) {
                    next = c;
                    break;
                }
            }
            cur = next;
        }
    }

    private static boolean isAncestorOf(View parent, View target) {
        View cur = target;
        while (cur != null) {
            if (cur == parent) return true;
            if (!(cur.getParent() instanceof View)) break;
            cur = (View) cur.getParent();
        }
        return false;
    }

    private static void clearOpaqueListContainers(View card) {
        if (!(card instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) card;
        for (int i = 0; i < g.getChildCount(); i++) {
            View c = g.getChildAt(i);
            String name = c.getClass().getName();
            if (c instanceof ScrollView || c instanceof ListView || name.contains("RecyclerView")) {
                if (hasOpaqueOrRoundedBg(c)) {
                    c.setBackground(new ColorDrawable(0));
                }
            } else if (c instanceof ViewGroup && !c.isClickable()
                    && c.getWidth() >= card.getWidth() * 0.85f
                    && c.getHeight() >= card.getHeight() * 0.85f) {
                if (hasOpaqueOrRoundedBg(c)) {
                    c.setBackground(new ColorDrawable(0));
                }
                clearOpaqueListContainers(c);
            }
        }
    }

    private static void setListViewDividerOnly(View v, boolean dark) {
        if (v instanceof ListView) {
            ListView lv = (ListView) v;
            lv.setDivider(new ColorDrawable(dark ? 0x1AFFFFFF : 0x14000000));
            lv.setDividerHeight(1);
            return;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                setListViewDividerOnly(g.getChildAt(i), dark);
            }
        }
    }

    private static void applyFrostToDialogRoot(Activity activity, View decor, float density) {
        View shapeCard = findCustomDialogShapeCard(decor, 0);
        View target = shapeCard != null ? shapeCard : decor;
        boolean dark = resolveDarkFrost(activity, isDarkBackground(target.getBackground(), true));
        String tag = currentThemeTag(activity, dark);
        if (!needsRestyle(target, tag)) return;
        float radius = shapeCard != null ? 24f * density : 18f * density;
        if (shapeCard != null) {
            clearOpaqueAncestorChain(decor, shapeCard);
        }
        applyFrostToView(activity, target, null, radius, false, dark, density, tag);
        adaptTextContrast(target, dark, 0);
    }

    public static void applyThemeToLongPressOverlay(Activity activity, ViewGroup overlay) {
        if (activity == null || overlay == null || !overlay.isShown()) return;
        try {
            float density = activity.getResources().getDisplayMetrics().density;
            boolean dark = resolveDarkFrost(activity, true);
            String tag = currentThemeTag(activity, dark);
            int iconColor = dark ? 0xFFFFFFFF : 0xFF111827;

            for (int i = 0; i < overlay.getChildCount(); i++) {
                View child = overlay.getChildAt(i);
                if (!(child instanceof LinearLayout) || child.getVisibility() != View.VISIBLE) continue;
                LinearLayout ll = (LinearLayout) child;
                if (ll.getOrientation() == LinearLayout.VERTICAL && ll.getChildCount() >= 1) {
                    View first = ll.getChildAt(0);
                    if (first instanceof ImageView && !ll.isSelected()) {
                        ImageView disc = (ImageView) first;
                        if (needsRestyle(disc, tag)) {
                            float radius = disc.getWidth() > 0 ? disc.getWidth() * 0.5f : 26f * density;
                            applyFrostToView(activity, disc, null, radius, false, dark, density, tag);
                            Drawable d = disc.getDrawable();
                            if (d != null) {
                                d = d.mutate();
                                d.setColorFilter(new PorterDuffColorFilter(iconColor, PorterDuff.Mode.SRC_IN));
                                disc.setImageDrawable(d);
                            }
                        }
                    }
                } else if (ll.getOrientation() == LinearLayout.HORIZONTAL) {
                    for (int j = 0; j < ll.getChildCount(); j++) {
                        View pv = ll.getChildAt(j);
                        if (pv instanceof TextView && !pv.isSelected()) {
                            TextView pill = (TextView) pv;
                            if (needsRestyle(pill, tag)) {
                                applyFrostToView(activity, pill, null, 16f * density, false, dark, density, tag);
                                pill.setTextColor(iconColor);
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private static View findCustomDialogShapeCard(View v, int depth) {
        if (depth > 4 || v == null || v.getVisibility() != View.VISIBLE) return null;
        if (v instanceof LinearLayout && v.getBackground() instanceof ShapeDrawable) {
            ShapeDrawable sd = (ShapeDrawable) v.getBackground();
            if (sd.getShape() instanceof RoundRectShape) return v;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View found = findCustomDialogShapeCard(g.getChildAt(i), depth + 1);
                if (found != null) return found;
            }
        }
        return null;
    }

    private static void adaptTextContrast(View v, boolean dark, int depth) {
        if (depth > 10 || v == null) return;
        if (v instanceof TextView) {
            TextView tv = (TextView) v;
            if (tv.getPaint().getShader() == null) {
                int c = tv.getCurrentTextColor();
                double lum = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0;
                // Only flip neutral grayscale/white/black text so accent/red/blue buttons keep their hue
                int max = Math.max(Color.red(c), Math.max(Color.green(c), Color.blue(c)));
                int min = Math.min(Color.red(c), Math.min(Color.green(c), Color.blue(c)));
                if (max - min <= 32) {
                    if (!dark && lum > 0.58) {
                        tv.setTextColor(lum > 0.85 ? 0xFF111827 : 0xFF4B5563);
                    } else if (dark && lum < 0.42) {
                        tv.setTextColor(lum < 0.2 ? 0xFFF8FAFC : 0xFFCBD5E1);
                    }
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                adaptTextContrast(g.getChildAt(i), dark, depth + 1);
            }
        }
    }

    private static void applyFrostToView(Activity activity, View target, View excludeDuringRecord,
                                         final float cornerRadius, final boolean topOnly,
                                         boolean dark, float density, String themeTag) {
        target.setElevation(0f);
        target.setClipToOutline(true);
        target.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                int h = topOnly ? view.getHeight() + Math.round(cornerRadius) : view.getHeight();
                outline.setRoundRect(0, 0, view.getWidth(), h, cornerRadius);
            }
        });
        final FrostedSurfaceDrawable drawable = new FrostedSurfaceDrawable(
                activity, target, excludeDuringRecord, density, cornerRadius, topOnly, dark, themeTag);
        target.setBackground(drawable);
        target.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View v) { drawable.startLive(); }
            @Override public void onViewDetachedFromWindow(View v) { drawable.stopLive(); }
        });
        if (target.isAttachedToWindow()) {
            drawable.startLive();
        }
    }

    private static void clearWindowBlur(Window w) {
        if (w == null) return;
        w.setBackgroundDrawable(new ColorDrawable(0));
        if (Build.VERSION.SDK_INT >= 31) {
            try {
                Method m = Window.class.getMethod("setBackgroundBlurRadius", int.class);
                m.invoke(w, 0);
            } catch (Throwable ignored) {}
        }
    }

    private static boolean isDarkBackground(Drawable bg, boolean defaultDark) {
        try {
            if (bg instanceof ColorDrawable) {
                int c = ((ColorDrawable) bg).getColor();
                return Color.alpha(c) < 20 ? defaultDark : isColorDark(c);
            }
            if (bg instanceof GradientDrawable && Build.VERSION.SDK_INT >= 24) {
                if (((GradientDrawable) bg).getColor() != null) {
                    int c = ((GradientDrawable) bg).getColor().getDefaultColor();
                    return isColorDark(c);
                }
            }
        } catch (Throwable ignored) {}
        return defaultDark;
    }

    private static boolean isColorDark(int c) {
        double lum = (0.299 * Color.red(c) + 0.587 * Color.green(c) + 0.114 * Color.blue(c)) / 255.0;
        return lum < 0.5;
    }

    @SuppressWarnings("unchecked")
    private static List<View> getGlobalWindowViews() {
        if (Build.VERSION.SDK_INT >= 29) {
            try {
                Class<?> wi = Class.forName("android.view.inspector.WindowInspector");
                Object res = wi.getMethod("getGlobalWindowViews").invoke(null);
                if (res instanceof List<?>) {
                    return (List<View>) res;
                }
            } catch (Throwable ignored) {}
        }
        try {
            if (wmgGetInstanceMethod == null) {
                Class<?> wmg = Class.forName("android.view.WindowManagerGlobal");
                wmgGetInstanceMethod = wmg.getMethod("getInstance");
                wmgViewsField = wmg.getDeclaredField("mViews");
                wmgViewsField.setAccessible(true);
            }
            Object inst = wmgGetInstanceMethod.invoke(null);
            Object views = wmgViewsField.get(inst);
            if (views instanceof List<?>) {
                return (List<View>) views;
            }
        } catch (Throwable ignored) {}
        return Collections.emptyList();
    }

    /**
     * Live frosted glass surface for floating windows & bottom sheets (with exclusion to prevent recursion).
     */
    private static final class FrostedSurfaceDrawable extends Drawable {
        private final Activity activity;
        private final View targetView;
        private final View excludeDuringRecord;
        private final float density;
        private final float cornerRadius;
        private final boolean topOnly;
        private final boolean dark;
        final String themeTag;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final Path clipPath = new Path();
        private final float[] radii = new float[8];
        private final int[] targetLoc = new int[2];
        private final int[] rootLoc = new int[2];
        private final Handler handler = new Handler(Looper.getMainLooper());
        private Object blurNode;
        private boolean isRecording;
        private boolean liveRunning;
        private boolean dirty = true;

        private final Runnable tick = new Runnable() {
            @Override
            public void run() {
                if (!liveRunning || !targetView.isAttachedToWindow() || !targetView.isShown()) {
                    liveRunning = false;
                    return;
                }
                dirty = true;
                targetView.invalidate();
                handler.postDelayed(this, 45L);
            }
        };

        FrostedSurfaceDrawable(Activity activity, View targetView, View excludeDuringRecord,
                               float density, float cornerRadius, boolean topOnly, boolean dark, String themeTag) {
            this.activity = activity;
            this.targetView = targetView;
            this.excludeDuringRecord = excludeDuringRecord;
            this.density = density;
            this.cornerRadius = cornerRadius;
            this.topOnly = topOnly;
            this.dark = dark;
            this.themeTag = themeTag;
            radii[0] = cornerRadius; radii[1] = cornerRadius;
            radii[2] = cornerRadius; radii[3] = cornerRadius;
            float btm = topOnly ? 0f : cornerRadius;
            radii[4] = btm; radii[5] = btm;
            radii[6] = btm; radii[7] = btm;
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
            targetView.invalidate();
        }

        void stopLive() {
            liveRunning = false;
            handler.removeCallbacks(tick);
            dirty = true;
        }

        private static boolean isDescendant(View root, View target) {
            if (root == null || target == null || root == target) return false;
            for (android.view.ViewParent p = target.getParent(); p instanceof View; p = p.getParent()) {
                if (p == root) return true;
            }
            return false;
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
                if (node == null || !node.hasDisplayList() || dirty) {
                    if (node == null) {
                        node = new RenderNode("frgram-surface-frost");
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
                    outline.setRoundRect(pad, pad, pad + w,
                            topOnly ? pad + h + Math.round(cornerRadius) : pad + h, cornerRadius);
                    node.setOutline(outline);

                    targetView.getLocationOnScreen(targetLoc);
                    contentRoot.getLocationOnScreen(rootLoc);
                    float dx = pad - (targetLoc[0] - rootLoc[0]);
                    float dy = pad - (targetLoc[1] - rootLoc[1]);

                    isRecording = true;
                    boolean canExclude = excludeDuringRecord != null
                            && isDescendant(contentRoot, excludeDuringRecord);
                    int origVis = canExclude ? excludeDuringRecord.getVisibility() : View.VISIBLE;
                    if (canExclude) {
                        excludeDuringRecord.setVisibility(View.INVISIBLE);
                    }
                    RecordingCanvas rc = node.beginRecording(nw, nh);
                    try {
                        rc.translate(dx, dy);
                        contentRoot.draw(rc);
                    } finally {
                        node.endRecording();
                        if (canExclude) {
                            excludeDuringRecord.setVisibility(origVis);
                        }
                        isRecording = false;
                    }
                    dirty = false;
                }
                int saved = canvas.save();
                clipPath.reset();
                clipPath.addRoundRect(rect, radii, Path.Direction.CW);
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
            } else if (dark) {
                fillPaint.setColor(blurred ? 0xA81D232B : 0xEB181D24);
            } else {
                fillPaint.setColor(blurred ? 0xB8F4F6FA : 0xF0FFFFFF);
            }
            clipPath.reset();
            clipPath.addRoundRect(rect, radii, Path.Direction.CW);
            canvas.drawPath(clipPath, fillPaint);

            if (!solid) {
                sheenPaint.setShader(new LinearGradient(
                        0f, 0f, 0f, h,
                        dark ? 0x26FFFFFF : 0x45FFFFFF,
                        dark ? 0x05FFFFFF : 0x08FFFFFF,
                        Shader.TileMode.CLAMP));
                canvas.drawPath(clipPath, sheenPaint);
            }

            float half = rimPaint.getStrokeWidth() / 2f;
            rect.inset(half, half);
            clipPath.reset();
            clipPath.addRoundRect(rect, radii, Path.Direction.CW);
            canvas.drawPath(clipPath, rimPaint);
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter colorFilter) {}
        @Override @SuppressWarnings("deprecation") public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
