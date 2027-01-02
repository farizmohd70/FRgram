package app.frgram.extension.instagram;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Self-contained FRgram port of HushPlus's "Cover photo on profiles" and
 * "Floating profile tabs".
 *
 *  - Cover photo on profiles: dresses a profile's header with its first grid post photo
 *    (or blurred avatar until loaded), scales up the display name, puts counts on one line,
 *    makes action buttons sleek pills, and blurs the scrolled top bar.
 *  - Floating profile tabs: floats the profile's tab bar as a pill under the top bar
 *    once scrolled away, styled dynamically by FRgram's Menu theme ({@link FrostedGlassMenus}).
 *
 * Both can be patched and toggled independently, and every view mutation is cleanly undone
 * when turned off.
 */
public final class ProfileCover {

    private static final String PREFS = "frgram_settings";
    private static final String KEY_COVER = "profile_cover_enabled";
    private static final String KEY_TABS = "profile_tabs_pill_enabled";

    static final String APP_BAR = "tab_appbar";
    static final String HEADER = "profile_header_container";
    static final String HEADER_ROW = "row_profile_header";
    static final String AVATAR = "row_profile_header_imageview";
    static final String NAME = "profile_header_full_name_above_vanity";
    static final String BESIDE_NAME = "profile_header_pronouns_above_vanity";
    static final String COUNTS = "profile_header_metrics_full_width";
    static final String ACTIONS = "profile_header_actions_top_row";
    static final String TABS = "profile_tabs_container";
    static final String TAB_LAYOUT = "profile_tab_layout";
    static final String TOP_BAR = "profile_action_bar";
    static final String BAR_END = "right_action_bar_buttons";
    static final String PAGER = "profile_viewpager";
    static final String TILE = "image_button";

    static final int ROOM_DP = 92;
    static final int NAME_SP = 27;
    static final float COUNT_SP = 13.5f;
    static final float COUNT_LEAST_SP = 10.5f;
    static final int PAST_BUTTONS_DP = 20;
    static final int FROST_DP = 28;
    static final long SETTLED_MS = 300L;
    static final long LOOK_MS = 20_000L;
    static final int MOST_FAILURES = 5;
    static final int SMALL = 24;
    static final int LARGE = 720;
    static final int LARGEST = 1440;
    static final int MELT_DP = 20;
    static final int MELT_PILL_DP = 74;
    static final int CHIP_GAP_DP = 8;
    static final int CHIP_LEAST_DP = 16;
    static final int MOST_REPEATS = 2;

    static final String BUTTON = "com.instagram.igds.components.button.IgdsButton";

    private static volatile boolean registered;
    private static volatile boolean coverPatchInstalled;
    private static volatile boolean tabsPatchInstalled;
    private static volatile Boolean cachedCover;
    private static volatile Boolean cachedTabs;
    private static volatile Context appContext;

    private static final Map<String, Integer> ids = new HashMap<>();
    private static final Map<Activity, Watcher> watchers = new WeakHashMap<>();
    private static final Map<View, Page> pages = new WeakHashMap<>();

    private static final ViewOutlineProvider ROUND = new ViewOutlineProvider() {
        @Override public void getOutline(View view, Outline outline) {
            outline.setRoundRect(0, 0, view.getWidth(), view.getHeight(), view.getHeight() / 2f);
            outline.setAlpha(0f);
        }
    };

    private ProfileCover() {}

    public static void installCover(Context context) {
        coverPatchInstalled = true;
        ensureInstalled(context);
    }

    public static void installTabs(Context context) {
        tabsPatchInstalled = true;
        ensureInstalled(context);
    }

    private static void ensureInstalled(Context context) {
        if (context == null) return;
        Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        appContext = app;
        if (registered || !(app instanceof Application)) return;
        registered = true;
        ((Application) app).registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity a, Bundle b) {}
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityResumed(Activity a) {
                try {
                    Watcher w = watchers.get(a);
                    if (w == null) {
                        w = new Watcher(a);
                        watchers.put(a, w);
                    }
                    w.start();
                } catch (Throwable ignored) {}
            }
            @Override public void onActivityPaused(Activity a) {
                Watcher w = watchers.get(a);
                if (w != null) w.stop();
            }
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            @Override public void onActivityDestroyed(Activity a) {
                Watcher w = watchers.remove(a);
                if (w != null) w.stop();
            }
        });
    }

    public static boolean isCoverPatchInstalled() {
        return coverPatchInstalled;
    }

    public static boolean isTabsPatchInstalled() {
        return tabsPatchInstalled;
    }

    public static boolean isCoverEnabled(Context context) {
        if (!coverPatchInstalled) return false;
        Boolean cached = cachedCover;
        if (cached != null) return cached;
        Context c = context != null ? context : appContext;
        if (c == null) return true;
        boolean val = c.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_COVER, true);
        cachedCover = val;
        return val;
    }

    public static void setCoverEnabled(Context context, boolean value) {
        cachedCover = value;
        Context c = context != null ? context : appContext;
        if (c != null) {
            c.getApplicationContext()
                    .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putBoolean(KEY_COVER, value).apply();
        }
        if (!value) {
            for (Page p : new ArrayList<>(pages.values())) {
                if (p != null) p.takeOffCoverOnly();
            }
        }
    }

    public static boolean isTabsEnabled(Context context) {
        if (!tabsPatchInstalled) return false;
        Boolean cached = cachedTabs;
        if (cached != null) return cached;
        Context c = context != null ? context : appContext;
        if (c == null) return true;
        boolean val = c.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getBoolean(KEY_TABS, true);
        cachedTabs = val;
        return val;
    }

    public static void setTabsEnabled(Context context, boolean value) {
        cachedTabs = value;
        Context c = context != null ? context : appContext;
        if (c != null) {
            c.getApplicationContext()
                    .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                    .edit().putBoolean(KEY_TABS, value).apply();
        }
        if (!value) {
            for (Page p : new ArrayList<>(pages.values())) {
                if (p != null) p.dropPill();
            }
        }
    }

    private static boolean coverOn() {
        return coverPatchInstalled && isCoverEnabled(appContext);
    }

    private static boolean tabsOn() {
        return tabsPatchInstalled && isTabsEnabled(appContext);
    }

    private static final class Watcher implements ViewTreeObserver.OnPreDrawListener,
            ViewTreeObserver.OnGlobalLayoutListener {
        private final Activity activity;
        private boolean running;
        private boolean laidOut = true;
        private boolean broken;
        private int repeats;

        Watcher(Activity activity) {
            this.activity = activity;
        }

        void start() {
            if (running) return;
            running = true;
            laidOut = true;
            try {
                ViewTreeObserver vto = activity.getWindow().getDecorView().getViewTreeObserver();
                vto.addOnGlobalLayoutListener(this);
                vto.addOnPreDrawListener(this);
            } catch (Throwable ignored) {}
        }

        void stop() {
            running = false;
            try {
                ViewTreeObserver vto = activity.getWindow().getDecorView().getViewTreeObserver();
                if (vto.isAlive()) {
                    vto.removeOnGlobalLayoutListener(this);
                    vto.removeOnPreDrawListener(this);
                }
            } catch (Throwable ignored) {}
        }

        @Override public void onGlobalLayout() {
            laidOut = true;
        }

        @Override public boolean onPreDraw() {
            if (broken) return true;
            try {
                if (!coverOn() && !tabsOn()) {
                    putAllBack();
                    return true;
                }
                boolean again = false;
                if (laidOut) {
                    laidOut = false;
                    for (View bar : appBars(activity.getWindow().getDecorView())) {
                        Page page = pages.get(bar);
                        int curShape = screenShape(bar);
                        if (page != null && page.shape != curShape) {
                            page.takeOff();
                            pages.remove(bar);
                            page = null;
                        }
                        if (page == null) {
                            page = Page.of((ViewGroup) bar);
                            if (page == null) continue;
                            pages.put(bar, page);
                        }
                        again |= page.dress();
                    }
                }
                for (Page page : new ArrayList<>(pages.values())) {
                    if (page != null) page.frame();
                }
                repeats = again ? repeats + 1 : 0;
                if (again && repeats <= MOST_REPEATS) {
                    laidOut = true;
                    return false;
                }
                return true;
            } catch (Throwable ignored) {
                broken = true;
                putAllBack();
                return true;
            }
        }
    }

    private static void putAllBack() {
        if (pages.isEmpty()) return;
        for (Page page : new ArrayList<>(pages.values())) {
            if (page != null) page.takeOff();
        }
        pages.clear();
    }

    private static int screenShape(View view) {
        Configuration c = view.getResources().getConfiguration();
        return (c.orientation * 31 + c.screenWidthDp) * 31 + c.screenHeightDp;
    }

    private static boolean isNight(View view) {
        int night = view.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return night == Configuration.UI_MODE_NIGHT_YES;
    }

    private static List<View> appBars(View root) {
        List<View> found = new ArrayList<>(1);
        int wanted = id(root, APP_BAR);
        if (wanted == 0) return found;
        ArrayDeque<View> pending = new ArrayDeque<>();
        pending.add(root);
        for (int seen = 0; !pending.isEmpty() && seen < 400; seen++) {
            View view = pending.poll();
            if (!(view instanceof ViewGroup) || view.getVisibility() != View.VISIBLE) continue;
            if (view.getId() == wanted) {
                if (in(view, HEADER_ROW) != null) found.add(view);
                continue;
            }
            if (view.getParent() instanceof View && view.getWidth() > 0
                    && (view.getLeft() >= ((View) view.getParent()).getWidth() || view.getRight() <= 0)) {
                continue;
            }
            String name = view.getClass().getName();
            if (name.startsWith("com.facebook.litho.") || name.startsWith("androidx.compose.")) continue;
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) pending.add(group.getChildAt(i));
        }
        return found;
    }

    private static int id(View view, String name) {
        Integer cached = ids.get(name);
        if (cached == null) {
            Context ctx = view.getContext();
            cached = ctx.getResources().getIdentifier(name, "id", ctx.getPackageName());
            ids.put(name, cached);
        }
        return cached;
    }

    static View in(View view, String name) {
        int resId = id(view, name);
        return resId == 0 ? null : view.findViewById(resId);
    }

    static float topIn(View view, View above) {
        float top = 0f;
        for (View step = view; step != null && step != above; ) {
            top += step.getY();
            step = step.getParent() instanceof View ? (View) step.getParent() : null;
        }
        return top;
    }

    static float leftIn(View view, View above) {
        float left = 0f;
        for (View step = view; step != null && step != above; ) {
            left += step.getX();
            step = step.getParent() instanceof View ? (View) step.getParent() : null;
        }
        return left;
    }

    static float docked(float top, float bar, float tall) {
        return Math.max(0f, Math.min(1f, 1f - (top - bar) / tall));
    }

    static float fits(float size, float least, float measured, float wide) {
        return measured <= wide ? size : Math.max(least, size * wide / measured);
    }

    private static int pixelDifference(int[] a, int[] b) {
        int diff = 0;
        int len = Math.min(a.length, b.length);
        for (int i = 0; i < len; i++) {
            int p1 = a[i], p2 = b[i];
            int d = Math.abs(((p1 >> 16) & 255) - ((p2 >> 16) & 255))
                    + Math.abs(((p1 >> 8) & 255) - ((p2 >> 8) & 255))
                    + Math.abs((p1 & 255) - (p2 & 255));
            if (d > 12) diff++;
        }
        return diff;
    }

    private static void boxBlur(int[] pixels, int wide, int tall, int reach) {
        int[] line = new int[Math.max(wide, tall)];
        for (int y = 0; y < tall; y++) average(pixels, y * wide, 1, wide, reach, line);
        for (int x = 0; x < wide; x++) average(pixels, x, wide, tall, reach, line);
    }

    private static void average(int[] pixels, int start, int step, int count, int reach, int[] line) {
        for (int i = 0; i < count; i++) {
            int r = 0, g = 0, b = 0, n = 0;
            for (int k = -reach; k <= reach; k++) {
                int j = Math.max(0, Math.min(count - 1, i + k));
                int c = pixels[start + j * step];
                r += (c >> 16) & 255;
                g += (c >> 8) & 255;
                b += c & 255;
                n++;
            }
            line[i] = 0xff000000 | ((r / n) << 16) | ((g / n) << 8) | (b / n);
        }
        for (int i = 0; i < count; i++) pixels[start + i * step] = line[i];
    }

    private static final class Page {
        final ViewGroup appBar;
        final ViewGroup header;
        final View row;
        final View topBar;
        final ViewGroup root;
        final View content;
        final boolean night;
        final float density;
        final int shape;
        private final Map<Object, Runnable> undo = new LinkedHashMap<>();
        private ProfileCoverPhoto photo;
        private ProfileTopFrost frost;
        private ProfileTabsPill pill;
        private TextView titleView;
        private ImageView badgeView;
        private LinearLayout handleRow;
        private TextView handleTextView;
        private ImageView handleBadgeView;
        private float nameLiftPx;
        private View backButton;
        private View menuButton;
        private LinearLayout actionColumn;
        private String lastActionSig = "";
        private int[] last = new int[0];
        private boolean avatarUsed;
        private boolean copying;
        private boolean settled;
        private long lookFrom;
        private long lookedAt;
        private boolean sawTile;
        private int failures;
        private final Runnable lookAgain = this::lookForPhoto;

        private Page(ViewGroup appBar, ViewGroup header, View row, View topBar, ViewGroup root, View content) {
            this.appBar = appBar;
            this.header = header;
            this.row = row;
            this.topBar = topBar;
            this.root = root;
            this.content = content;
            this.night = isNight(appBar);
            this.density = appBar.getResources().getDisplayMetrics().density;
            this.shape = screenShape(appBar);
        }

        static Page of(ViewGroup appBar) {
            View header = in(appBar, HEADER);
            View row = in(appBar, HEADER_ROW);
            View child = appBar;
            for (ViewParent up = appBar.getParent(); up instanceof ViewGroup; up = up.getParent()) {
                ViewGroup group = (ViewGroup) up;
                int bar = id(group, TOP_BAR);
                for (int i = 0; i < group.getChildCount(); i++) {
                    View topBar = group.getChildAt(i);
                    if (topBar.getId() == bar && bar != 0 && group instanceof FrameLayout && header instanceof ViewGroup) {
                        return new Page(appBar, (ViewGroup) header, row, topBar, group, child);
                    }
                }
                child = group;
            }
            return null;
        }

        private float barEnd() {
            return topBar.getY() + topBar.getHeight();
        }

        boolean dress() {
            if (!topBar.isShown() || topBar.getHeight() <= 0) return false;
            boolean again = false;
            if (coverOn()) {
                again = cover();
            } else if (photo != null) {
                takeOffCoverOnly();
            }
            if (tabsOn()) again |= tabs();
            else if (pill != null) dropPill();
            return again;
        }

        private boolean cover() {
            boolean again = false;
            if (photo == null) {
                photo = new ProfileCoverPhoto(night);
                Drawable own = appBar.getBackground();
                appBar.setBackground(photo);
                undo.put(appBar, () -> appBar.setBackground(own));
                frost = new ProfileTopFrost(topBar, night);
                Drawable bar = topBar.getBackground();
                topBar.setBackground(frost);
                undo.put(topBar, () -> topBar.setBackground(bar));
                open();
            } else {
                if (appBar.getBackground() != photo) appBar.setBackground(photo);
                if (topBar.getBackground() != frost) topBar.setBackground(frost);
            }
            clear(header, 0);
            clear(topBar, 1);
            clear(content, 1);
            again |= room();
            name();
            again |= headerHandle();
            headerActions();
            again |= counts();
            alignHeaderStack();
            again |= chip();
            buttons();
            place();
            lookForPhoto();
            return again;
        }

        private void open() {
            for (ViewParent up = appBar.getParent(); up instanceof ViewGroup; up = up.getParent()) {
                ViewGroup group = (ViewGroup) up;
                boolean children = group.getClipChildren();
                boolean padding = group.getClipToPadding();
                if (!children && !padding) continue;
                group.setClipChildren(false);
                group.setClipToPadding(false);
                undo.put(group, () -> {
                    group.setClipChildren(children);
                    group.setClipToPadding(padding);
                });
            }
        }

        private void clear(View view, int skip) {
            if (view.getWidth() < root.getWidth() * 0.9f) return;
            Drawable background = view.getBackground();
            if (skip == 0 && background != null && background != photo && background != frost) {
                view.setBackground(null);
                if (!undo.containsKey(view)) undo.put(view, () -> view.setBackground(background));
            }
            if (!(view instanceof ViewGroup) || view.getId() == id(view, TABS) || view == appBar) return;
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount() && view != content; i++) {
                clear(group.getChildAt(i), Math.max(0, skip - 1));
            }
        }

        private boolean room() {
            int top = Math.round(ROOM_DP * density);
            if (header.getPaddingTop() == top) return false;
            int own = header.getPaddingTop();
            header.setPadding(header.getPaddingLeft(), top, header.getPaddingRight(), header.getPaddingBottom());
            undo.computeIfAbsent("room", made -> () ->
                    header.setPadding(header.getPaddingLeft(), own, header.getPaddingRight(), header.getPaddingBottom()));
            return true;
        }

        private View findAvatarGroup() {
            View avatar = in(row, AVATAR);
            if (avatar == null) return null;
            View group = avatar;
            float maxW = 140f * density;
            for (ViewParent p = avatar.getParent(); p instanceof View && p != row && p != header; p = p.getParent()) {
                View pv = (View) p;
                if (pv.getWidth() > maxW) break;
                group = pv;
            }
            return group;
        }

        private void liftAvatar() {
            View avatarGroup = findAvatarGroup();
            if (avatarGroup == null || !avatarGroup.isShown()) return;
            // Ensure no parent container inside header/row/appBar clips the lifted PFP or story ring
            for (ViewParent p = avatarGroup.getParent(); p instanceof ViewGroup; p = p.getParent()) {
                ViewGroup vg = (ViewGroup) p;
                if (vg.getClipChildren() || vg.getClipToPadding()) {
                    boolean ownCC = vg.getClipChildren();
                    boolean ownCP = vg.getClipToPadding();
                    undo.putIfAbsent("clip_" + System.identityHashCode(vg), () -> {
                        vg.setClipChildren(ownCC);
                        vg.setClipToPadding(ownCP);
                    });
                    vg.setClipChildren(false);
                    vg.setClipToPadding(false);
                }
                if (vg == appBar) break;
            }
            float target = -Math.round(12f * density);
            if (!undo.containsKey("avatarLift")) {
                float ownY = avatarGroup.getTranslationY();
                undo.put("avatarLift", () -> avatarGroup.setTranslationY(ownY));
            }
            if (avatarGroup.getTranslationY() != target) {
                avatarGroup.setTranslationY(target);
            }
        }

        private void alignHeaderStack() {
            View nameView = in(row, NAME);
            if (!(nameView instanceof TextView) || nameView.getVisibility() != View.VISIBLE) return;
            View avatarGroup = findAvatarGroup();
            if (avatarGroup == null || avatarGroup.getHeight() <= 0) return;

            float avatarCenterY = topIn(avatarGroup, row) + avatarGroup.getHeight() / 2f;
            float nameH = nameView.getHeight() * nameView.getScaleY();
            float gap1 = 2f * density;
            float handleH = (handleRow != null && handleRow.getHeight() > 0) ? handleRow.getHeight() : 16f * density;
            float gap2 = 4f * density;
            View countsView = in(row, COUNTS);
            float countsH = (countsView != null && countsView.getHeight() > 0) ? countsView.getHeight() : 18f * density;

            float stackH = nameH + gap1 + handleH + gap2 + countsH;
            float stackTop = avatarCenterY - stackH / 2f;

            // 1. Position display name (pivotY = height, so bottom = topIn_untranslated + height + transY)
            float nameBaseBottom = topIn(nameView, row) - nameView.getTranslationY() + nameView.getHeight();
            float desiredNameBottom = stackTop + nameH;
            float nameTransY = desiredNameBottom - nameBaseBottom;
            nameLiftPx = -nameTransY;
            if (nameView.getTranslationY() != nameTransY) {
                nameView.setTranslationY(nameTransY);
            }

            // Keep pronouns aligned with display name if present
            View beside = in(row, BESIDE_NAME);
            if (beside != null && beside.getVisibility() == View.VISIBLE && beside.getWidth() > 0
                    && beside.getTop() < nameView.getBottom() && beside.getBottom() > nameView.getTop()) {
                TextView nameTv = (TextView) nameView;
                float up = -(nameTv.getScaleY() - 1f) * nameTv.getPaint().descent() + nameTransY;
                if (beside.getTranslationY() != up) beside.setTranslationY(up);
            }

            // 2. Position counts right beneath handle
            if (countsView != null) {
                if (!undo.containsKey("countsLift")) {
                    float ownCY = countsView.getTranslationY();
                    undo.put("countsLift", () -> countsView.setTranslationY(ownCY));
                }
                float countsBaseTop = topIn(countsView, row) - countsView.getTranslationY();
                float desiredCountsTop = stackTop + nameH + gap1 + handleH + gap2;
                float countsTransY = desiredCountsTop - countsBaseTop;
                if (countsView.getTranslationY() != countsTransY) {
                    countsView.setTranslationY(countsTransY);
                }
            }
        }

        private void name() {
            View view = in(row, NAME);
            if (!(view instanceof TextView) || view.getVisibility() != View.VISIBLE) return;
            TextView name = (TextView) view;
            View beside = in(row, BESIDE_NAME);
            if (beside != null && (beside.getVisibility() != View.VISIBLE || beside.getWidth() <= 0
                    || beside.getTop() >= name.getBottom() || beside.getBottom() <= name.getTop())) {
                beside = null;
            }
            float wide = row.getWidth() - name.getLeft() - 16f * density
                    - (beside == null ? 0f : beside.getWidth() + 8f * density);
            if (wide <= 0f || name.getWidth() <= 0 || name.getTextSize() <= 0f) return;
            if (!undo.containsKey(name)) {
                Typeface face = name.getTypeface();
                float ownTransY = name.getTranslationY();
                undo.put(name, () -> {
                    name.setTypeface(face);
                    name.setScaleX(1f);
                    name.setScaleY(1f);
                    name.setTranslationY(ownTransY);
                    name.resetPivot();
                });
                name.setTypeface(Typeface.DEFAULT_BOLD);
            }
            float scaled = name.getResources().getDisplayMetrics().scaledDensity;
            float scale = Math.max(1f, Math.min(NAME_SP * scaled / name.getTextSize(), wide / name.getWidth()));
            boolean rtl = name.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
            float lift = nameLiftPx;
            if (beside != null) {
                View label = beside;
                float along = name.getWidth() * (scale - 1f) * (rtl ? -1f : 1f);
                float up = -(scale - 1f) * name.getPaint().descent() - lift;
                if (label.getTranslationX() != along) label.setTranslationX(along);
                if (label.getTranslationY() != up) label.setTranslationY(up);
                ColorStateList grey = label instanceof TextView ? ((TextView) label).getTextColors() : null;
                int ink = night ? 0xccffffff : 0xb3000000;
                if (grey != null && grey.getDefaultColor() != ink) ((TextView) label).setTextColor(ink);
                undo.putIfAbsent("beside", () -> {
                    if (grey != null && label instanceof TextView) ((TextView) label).setTextColor(grey);
                    label.setTranslationX(0f);
                    label.setTranslationY(0f);
                });
            }
            name.setPivotX(rtl ? name.getWidth() : 0f);
            name.setPivotY(name.getHeight());
            if (name.getScaleX() != scale) {
                name.setScaleX(scale);
                name.setScaleY(scale);
            }
            liftAvatar();
            alignHeaderStack();
        }

        private boolean headerHandle() {
            View nameView = in(row, NAME);
            if (!(nameView instanceof TextView) || nameView.getVisibility() != View.VISIBLE) return false;
            TextView title = findHeaderTitle(topBar);
            if (title == null || TextUtils.isEmpty(title.getText())) return false;

            boolean liftChanged = false;
            if (titleView != title) {
                Runnable prevUndo = undo.remove("titleAlpha");
                if (prevUndo != null) prevUndo.run();
                float ownAlpha = title.getAlpha();
                undo.put("titleAlpha", () -> title.setAlpha(ownAlpha));
                titleView = title;
            }

            ImageView badge = findHeaderBadge(topBar, title);
            if (badgeView != badge) {
                Runnable prevBadgeUndo = undo.remove("badgeAlpha");
                if (prevBadgeUndo != null) prevBadgeUndo.run();
                if (badge != null) {
                    float ownBadgeAlpha = badge.getAlpha();
                    undo.put("badgeAlpha", () -> badge.setAlpha(ownBadgeAlpha));
                }
                badgeView = badge;
            }

            if (handleRow == null) {
                LinearLayout hr = new LinearLayout(root.getContext());
                hr.setOrientation(LinearLayout.HORIZONTAL);
                hr.setGravity(Gravity.CENTER_VERTICAL);
                hr.setClickable(false);
                hr.setFocusable(false);

                TextView tv = new TextView(root.getContext());
                tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                tv.setTextColor(night ? 0xB8FFFFFF : 0xA6000000);
                tv.setMaxLines(1);
                tv.setEllipsize(TextUtils.TruncateAt.END);
                tv.setIncludeFontPadding(false);
                hr.addView(tv, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

                ImageView iv = new ImageView(root.getContext());
                iv.setScaleType(ImageView.ScaleType.FIT_CENTER);
                LinearLayout.LayoutParams ivLp = new LinearLayout.LayoutParams(
                        Math.round(13f * density), Math.round(13f * density));
                ivLp.setMarginStart(Math.round(3.5f * density));
                iv.setLayoutParams(ivLp);
                iv.setVisibility(View.GONE);
                hr.addView(iv);

                handleRow = hr;
                handleTextView = tv;
                handleBadgeView = iv;
            }

            CharSequence rawLabel = title.getText();
            String label = (rawLabel != null && rawLabel.length() > 0 && rawLabel.charAt(0) != '@')
                    ? "@" + rawLabel : (rawLabel == null ? "" : rawLabel.toString());
            if (!TextUtils.equals(handleTextView.getText(), label)) {
                handleTextView.setText(label);
            }
            int expectedColor = night ? 0xB8FFFFFF : 0xA6000000;
            if (handleTextView.getCurrentTextColor() != expectedColor) {
                handleTextView.setTextColor(expectedColor);
            }

            // Copy verified badge drawable either from sibling ImageView or end compound drawable
            Drawable badgeDrawable = null;
            if (badgeView != null && badgeView.getDrawable() != null) {
                badgeDrawable = badgeView.getDrawable();
                Drawable.ConstantState cs = badgeDrawable.getConstantState();
                if (cs != null) badgeDrawable = cs.newDrawable(badgeView.getResources()).mutate();
                handleBadgeView.setImageDrawable(badgeDrawable);
                handleBadgeView.setColorFilter(badgeView.getColorFilter());
                handleBadgeView.setImageTintList(badgeView.getImageTintList());
                handleBadgeView.setVisibility(View.VISIBLE);
            } else {
                Drawable[] rel = title.getCompoundDrawablesRelative();
                Drawable end = (rel != null && rel.length > 2) ? rel[2] : null;
                if (end != null) {
                    Drawable.ConstantState cs = end.getConstantState();
                    handleBadgeView.setImageDrawable(cs != null ? cs.newDrawable(title.getResources()).mutate() : end);
                    handleBadgeView.setVisibility(View.VISIBLE);
                } else {
                    handleBadgeView.setImageDrawable(null);
                    handleBadgeView.setVisibility(View.GONE);
                }
            }

            boolean added = false;
            if (handleRow.getParent() != root) {
                if (handleRow.getParent() instanceof ViewGroup) {
                    ((ViewGroup) handleRow.getParent()).removeView(handleRow);
                }
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.TOP | Gravity.START);
                // Place right under topBar z-order so scrolled topBar stays above it
                int topBarIdx = root.indexOfChild(topBar);
                if (topBarIdx >= 0) {
                    root.addView(handleRow, topBarIdx, lp);
                } else {
                    root.addView(handleRow, lp);
                }
                final LinearLayout hrRef = handleRow;
                undo.put("handle", () -> {
                    if (hrRef.getParent() instanceof ViewGroup) {
                        ((ViewGroup) hrRef.getParent()).removeView(hrRef);
                    }
                });
                added = true;
            }

            positionHandle(nameView);
            return added || liftChanged;
        }

        private void positionHandle(View nameView) {
            if (handleRow == null || nameView == null || !nameView.isShown()) return;
            float rest = topBarOver() ? topBar.getHeight() : 0f;
            float scrollShare = Math.max(0f, Math.min(1f, (rest - appBar.getTop()) / (FROST_DP * density)));

            if (titleView != null && titleView.getAlpha() != scrollShare) titleView.setAlpha(scrollShare);
            if (badgeView != null && badgeView.getAlpha() != scrollShare) badgeView.setAlpha(scrollShare);

            float hx = leftIn(nameView, root) + nameView.getPaddingStart() + Math.round(4f * density);
            float hy = topIn(nameView, root) + nameView.getHeight() + 1.5f * density;
            if (handleRow.getX() != hx) handleRow.setX(hx);
            if (handleRow.getY() != hy) handleRow.setY(hy);

            float maxW = root.getWidth() - hx - 16f * density;
            if (maxW > 0f && handleTextView != null) {
                int badgeW = (handleBadgeView != null && handleBadgeView.getVisibility() == View.VISIBLE)
                        ? Math.round(17f * density) : 0;
                int limit = Math.max(0, Math.round(maxW) - badgeW);
                if (handleTextView.getMaxWidth() != limit) handleTextView.setMaxWidth(limit);
            }

            float alpha = hy < barEnd() ? 0f : (1f - scrollShare);
            if (handleRow.getAlpha() != alpha) handleRow.setAlpha(alpha);
        }

        private TextView findHeaderTitle(View bar) {
            if (bar == null) return null;
            int endId = id(bar, BAR_END);
            String[] known = {
                    "action_bar_title",
                    "profile_action_bar_title",
                    "action_bar_textview_title",
                    "action_bar_large_title"
            };
            for (String name : known) {
                View v = in(bar, name);
                if (v instanceof TextView && v.getVisibility() == View.VISIBLE
                        && !TextUtils.isEmpty(((TextView) v).getText())) {
                    return (TextView) v;
                }
            }
            if (!(bar instanceof ViewGroup)) return null;
            ArrayDeque<View> queue = new ArrayDeque<>();
            queue.add(bar);
            while (!queue.isEmpty()) {
                View v = queue.poll();
                if (v == null || v.getVisibility() != View.VISIBLE) continue;
                if (endId != 0 && v.getId() == endId) continue;
                if (v instanceof TextView) {
                    TextView tv = (TextView) v;
                    if (!TextUtils.isEmpty(tv.getText()) && tv.getWidth() > 0 && tv.getHeight() > 0) {
                        return tv;
                    }
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) {
                        queue.add(g.getChildAt(i));
                    }
                }
            }
            return null;
        }

        private ImageView findHeaderBadge(View bar, TextView title) {
            if (bar == null || title == null || !(bar instanceof ViewGroup)) return null;
            int endId = id(bar, BAR_END);
            int[] titleLoc = new int[2];
            title.getLocationInWindow(titleLoc);
            int titleRight = titleLoc[0] + title.getWidth();
            int titleMidY = titleLoc[1] + title.getHeight() / 2;

            ImageView best = null;
            int bestDist = Integer.MAX_VALUE;
            ArrayDeque<View> queue = new ArrayDeque<>();
            queue.add(bar);
            while (!queue.isEmpty()) {
                View v = queue.poll();
                if (v == null || v.getVisibility() != View.VISIBLE) continue;
                if (endId != 0 && v.getId() == endId) continue;
                if (v instanceof ImageView) {
                    ImageView iv = (ImageView) v;
                    int w = iv.getWidth();
                    int h = iv.getHeight();
                    if (iv.getDrawable() != null && w >= 8f * density && w <= 40f * density
                            && h >= 8f * density && h <= 40f * density) {
                        int[] ivLoc = new int[2];
                        iv.getLocationInWindow(ivLoc);
                        int ivMidX = ivLoc[0] + w / 2;
                        int ivMidY = ivLoc[1] + h / 2;
                        if (ivMidX >= titleLoc[0] - 8f * density && Math.abs(ivMidY - titleMidY) <= 20f * density) {
                            int dist = Math.abs(ivLoc[0] - titleRight);
                            if (dist < bestDist) {
                                bestDist = dist;
                                best = iv;
                            }
                        }
                    }
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) {
                        queue.add(g.getChildAt(i));
                    }
                }
            }
            return best;
        }

        private void unclipTo(View child, View stopAt) {
            if (child == null) return;
            for (ViewParent p = child.getParent(); p instanceof ViewGroup; p = p.getParent()) {
                ViewGroup vg = (ViewGroup) p;
                if (vg.getClipChildren() || vg.getClipToPadding()) {
                    boolean ownCC = vg.getClipChildren();
                    boolean ownCP = vg.getClipToPadding();
                    undo.putIfAbsent("clip_" + System.identityHashCode(vg), () -> {
                        vg.setClipChildren(ownCC);
                        vg.setClipToPadding(ownCP);
                    });
                    vg.setClipChildren(false);
                    vg.setClipToPadding(false);
                }
                if (vg == stopAt) break;
            }
        }

        private void headerActions() {
            final float circleD = 36f * density;
            final float edgeGap = 6f * density;

            // 1. Back arrow: chevron-only SVG (no tail) inside live-blurred rounded bg
            View back = findBackButton(topBar);
            if (back != null && back != backButton) {
                backButton = back;
                unclipTo(back, topBar);
                ImageView backIv = findPrimaryImageView(back);
                if (backIv != null) {
                    Drawable ownDrawable = backIv.getDrawable();
                    ImageView.ScaleType ownScale = backIv.getScaleType();
                    ColorFilter ownFilter = backIv.getColorFilter();
                    ColorStateList ownTint = backIv.getImageTintList();
                    undo.put("backIcon", () -> {
                        backIv.setImageDrawable(ownDrawable);
                        backIv.setScaleType(ownScale);
                        backIv.setColorFilter(ownFilter);
                        backIv.setImageTintList(ownTint);
                    });
                    backIv.setImageTintList(null);
                    backIv.setColorFilter(null);
                    backIv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                    boolean dark = resolveDarkInkBg();
                    backIv.setImageDrawable(new ChevronBackDrawable(dark ? Color.WHITE : 0xFF111827, density));
                }
                Drawable ownBackBg = back.getBackground();
                float ownBackTx = back.getTranslationX();
                undo.put("backBg", () -> {
                    back.setBackground(ownBackBg);
                    back.setTranslationX(ownBackTx);
                });
                back.setBackground(new GlassCircleDrawable(back.getContext(), density, night, topBar, back));
            }
            if (backButton != null) {
                if (backButton.getBackground() instanceof GlassCircleDrawable) {
                    ((GlassCircleDrawable) backButton.getBackground()).syncTheme();
                }
                ImageView backIv = findPrimaryImageView(backButton);
                if (backIv != null && backIv.getDrawable() instanceof ChevronBackDrawable) {
                    ((ChevronBackDrawable) backIv.getDrawable()).setColor(resolveDarkInkBg() ? Color.WHITE : 0xFF111827);
                }
                if (root.getWidth() > 0 && backButton.getWidth() > 0) {
                    float backCircleLeft = leftIn(backButton, root) + (backButton.getWidth() - circleD) / 2f;
                    float desiredBackTx = backButton.getTranslationX() + (edgeGap - backCircleLeft);
                    if (Math.abs(backButton.getTranslationX() - desiredBackTx) > 0.5f) {
                        backButton.setTranslationX(desiredBackTx);
                    }
                }
            }

            // 2. Right action bar: keep 3-dot menu where it is (styled like post/reels menu button)
            View endContainer = in(topBar, BAR_END);
            if (!(endContainer instanceof ViewGroup)) return;
            ViewGroup barEnd = (ViewGroup) endContainer;
            View menu = findMenuButton(barEnd);
            if (menu == null) return;

            if (menu != menuButton) {
                menuButton = menu;
                unclipTo(menu, topBar);
                ImageView menuIv = findPrimaryImageView(menu);
                if (menuIv != null) {
                    Drawable ownMenuDrawable = menuIv.getDrawable();
                    ImageView.ScaleType ownMenuScale = menuIv.getScaleType();
                    ColorFilter ownMenuFilter = menuIv.getColorFilter();
                    ColorStateList ownMenuTint = menuIv.getImageTintList();
                    undo.put("menuIcon", () -> {
                        menuIv.setImageDrawable(ownMenuDrawable);
                        menuIv.setScaleType(ownMenuScale);
                        menuIv.setColorFilter(ownMenuFilter);
                        menuIv.setImageTintList(ownMenuTint);
                    });
                    menuIv.setImageTintList(null);
                    menuIv.setColorFilter(null);
                    menuIv.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                    boolean dark = resolveDarkInkBg();
                    menuIv.setImageDrawable(new DotsMenuDrawable(dark ? Color.WHITE : 0xFF111827, density));
                }
                Drawable ownMenuBg = menu.getBackground();
                float ownMenuTx = menu.getTranslationX();
                undo.put("menuBg", () -> {
                    menu.setBackground(ownMenuBg);
                    menu.setTranslationX(ownMenuTx);
                });
                menu.setBackground(new GlassCircleDrawable(menu.getContext(), density, night, topBar, menu));
            }
            if (menuButton != null) {
                if (menuButton.getBackground() instanceof GlassCircleDrawable) {
                    ((GlassCircleDrawable) menuButton.getBackground()).syncTheme();
                }
                ImageView menuIv = findPrimaryImageView(menuButton);
                if (menuIv != null && menuIv.getDrawable() instanceof DotsMenuDrawable) {
                    ((DotsMenuDrawable) menuIv.getDrawable()).setColor(resolveDarkInkBg() ? Color.WHITE : 0xFF111827);
                }
                if (root.getWidth() > 0 && menuButton.getWidth() > 0) {
                    float menuCircleRight = leftIn(menuButton, root) + (menuButton.getWidth() + circleD) / 2f;
                    float desiredMenuTx = menuButton.getTranslationX() + ((root.getWidth() - edgeGap) - menuCircleRight);
                    if (Math.abs(menuButton.getTranslationX() - desiredMenuTx) > 0.5f) {
                        menuButton.setTranslationX(desiredMenuTx);
                    }
                }
            }

            // 3. Collect other visible icon action buttons (skip 3-dot menu & text pills)
            List<View> others = new ArrayList<>();
            StringBuilder sig = new StringBuilder();
            for (int i = 0; i < barEnd.getChildCount(); i++) {
                View child = barEnd.getChildAt(i);
                if (child == menu || child.getVisibility() != View.VISIBLE) continue;
                // Skip non-icon text buttons (e.g. "Follow" pill button)
                if (child instanceof TextView && !TextUtils.isEmpty(((TextView) child).getText())) continue;
                ImageView iv = findPrimaryImageView(child);
                if (iv == null || iv.getDrawable() == null) continue;
                others.add(child);
                sig.append(System.identityHashCode(child))
                        .append(':')
                        .append(System.identityHashCode(iv.getDrawable()))
                        .append(':')
                        .append(iv.getWidth())
                        .append('x')
                        .append(iv.getHeight())
                        .append(';');
            }

            // Hide originals in place (keeps 3-dot menu anchored & avoids shifting layout)
            for (View orig : others) {
                if (!undo.containsKey(orig)) {
                    float ownAlpha = orig.getAlpha();
                    boolean ownClickable = orig.isClickable();
                    boolean ownEnabled = orig.isEnabled();
                    undo.put(orig, () -> {
                        orig.setAlpha(ownAlpha);
                        orig.setClickable(ownClickable);
                        orig.setEnabled(ownEnabled);
                    });
                }
                if (orig.getAlpha() != 0f) orig.setAlpha(0f);
                if (orig.isClickable()) orig.setClickable(false);
            }

            // Build or rebuild floating vertical column when buttons/icons/visibility change
            String newSig = sig.toString();
            if (others.isEmpty()) {
                if (actionColumn != null) {
                    actionColumn.removeAllViews();
                    actionColumn.setVisibility(View.GONE);
                }
                lastActionSig = newSig;
                return;
            }

            if (actionColumn == null) {
                LinearLayout col = new LinearLayout(root.getContext());
                col.setOrientation(LinearLayout.VERTICAL);
                col.setGravity(Gravity.CENTER_HORIZONTAL);
                col.setClipChildren(false);
                col.setClipToPadding(false);
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT,
                        Gravity.TOP | Gravity.START);
                int topBarIdx = root.indexOfChild(topBar);
                if (topBarIdx >= 0) {
                    root.addView(col, topBarIdx, lp);
                } else {
                    root.addView(col, lp);
                }
                actionColumn = col;
                final LinearLayout colRef = col;
                undo.put("actionCol", () -> {
                    if (colRef.getParent() instanceof ViewGroup) {
                        ((ViewGroup) colRef.getParent()).removeView(colRef);
                    }
                });
            }

            if (!newSig.equals(lastActionSig)) {
                lastActionSig = newSig;
                actionColumn.removeAllViews();
                int gapPx = Math.round(8f * density);
                int circleSize = Math.round(circleD);
                int iconSize = Math.round(20f * density);
                for (int i = 0; i < others.size(); i++) {
                    final View orig = others.get(i);
                    ImageView srcIv = findPrimaryImageView(orig);
                    if (srcIv == null || srcIv.getDrawable() == null) continue;

                    FrameLayout item = new FrameLayout(root.getContext());
                    item.setClickable(true);
                    item.setFocusable(true);
                    item.setBackground(new GlassCircleDrawable(root.getContext(), density, night, actionColumn, item));
                    item.setContentDescription(orig.getContentDescription() != null
                            ? orig.getContentDescription() : srcIv.getContentDescription());

                    ImageView mirror = new ImageView(root.getContext());
                    Drawable d = srcIv.getDrawable();
                    Drawable.ConstantState cs = d.getConstantState();
                    mirror.setImageDrawable(cs != null ? cs.newDrawable(srcIv.getResources()).mutate() : d);
                    mirror.setScaleType(ImageView.ScaleType.FIT_CENTER);
                    mirror.setColorFilter(srcIv.getColorFilter());
                    mirror.setImageTintList(srcIv.getImageTintList());
                    mirror.setPadding(0, 0, 0, 0);
                    FrameLayout.LayoutParams iconLp = new FrameLayout.LayoutParams(
                            iconSize, iconSize, Gravity.CENTER);
                    item.addView(mirror, iconLp);

                    item.setOnClickListener(v -> {
                        View target = findClickableTarget(orig, srcIv);
                        if (target != null) {
                            boolean wasEnabled = target.isEnabled();
                            boolean wasClickable = target.isClickable();
                            float ownTx = target.getTranslationX();
                            float ownTy = target.getTranslationY();
                            int[] itemLoc = new int[2];
                            int[] targetLoc = new int[2];
                            v.getLocationOnScreen(itemLoc);
                            target.getLocationOnScreen(targetLoc);
                            // Place anchor strictly to the LEFT of the button column, top-aligned
                            // with the tapped button, so dropdown never covers any button below it.
                            int gapLeftPx = Math.round(8f * density);
                            int anchorLeftX = itemLoc[0] - gapLeftPx - target.getWidth();
                            int anchorTopY = itemLoc[1] - target.getHeight();
                            target.setTranslationX(ownTx + (anchorLeftX - targetLoc[0]));
                            target.setTranslationY(ownTy + (anchorTopY - targetLoc[1]));
                            target.setEnabled(true);
                            target.setClickable(true);
                            target.performClick();
                            target.setClickable(wasClickable);
                            target.setEnabled(wasEnabled);
                            v.postDelayed(() -> {
                                target.setTranslationX(ownTx);
                                target.setTranslationY(ownTy);
                            }, 120L);
                        }
                    });

                    LinearLayout.LayoutParams itemLp = new LinearLayout.LayoutParams(circleSize, circleSize);
                    if (i < others.size() - 1) itemLp.bottomMargin = gapPx;
                    actionColumn.addView(item, itemLp);
                }
            } else {
                for (int i = 0; i < actionColumn.getChildCount(); i++) {
                    View child = actionColumn.getChildAt(i);
                    if (child.getBackground() instanceof GlassCircleDrawable) {
                        ((GlassCircleDrawable) child.getBackground()).syncTheme();
                    }
                }
            }

            positionActionColumn();
        }

        private void positionActionColumn() {
            if (actionColumn == null || menuButton == null || !menuButton.isShown()) return;
            float rest = topBarOver() ? topBar.getHeight() : 0f;
            float scrollShare = Math.max(0f, Math.min(1f, (rest - appBar.getTop()) / (FROST_DP * density)));

            float colAlpha = 1f - scrollShare;
            if (colAlpha <= 0.01f || actionColumn.getChildCount() == 0) {
                if (actionColumn.getVisibility() != View.GONE) actionColumn.setVisibility(View.GONE);
                return;
            }
            if (actionColumn.getVisibility() != View.VISIBLE) actionColumn.setVisibility(View.VISIBLE);
            if (actionColumn.getAlpha() != colAlpha) actionColumn.setAlpha(colAlpha);

            float menuCenterX = leftIn(menuButton, root) + menuButton.getWidth() / 2f;
            float menuCenterY = topIn(menuButton, root) + menuButton.getHeight() / 2f;
            float menuCircleD = Math.min(Math.min(menuButton.getWidth(), menuButton.getHeight()), 36f * density);
            float colW = actionColumn.getWidth();
            float targetX = menuCenterX - colW / 2f;
            float targetY = menuCenterY + menuCircleD / 2f + 8f * density;
            if (colW > 0f && actionColumn.getX() != targetX) actionColumn.setX(targetX);
            if (actionColumn.getY() != targetY) actionColumn.setY(targetY);
        }

        private boolean resolveDarkInkBg() {
            return FrostedGlassMenus.resolveDarkFrost(topBar.getContext(), night);
        }

        private View findBackButton(View bar) {
            if (bar == null) return null;
            String[] known = {
                    "action_bar_button_back",
                    "profile_action_bar_back_button",
                    "back_button"
            };
            for (String n : known) {
                View v = in(bar, n);
                if (v != null && v.getVisibility() == View.VISIBLE) return v;
            }
            if (!(bar instanceof ViewGroup)) return null;
            int endId = id(bar, BAR_END);
            int maxLeft = Math.max(bar.getWidth() / 4, Math.round(72f * density));
            View best = null;
            int bestLeft = Integer.MAX_VALUE;
            ArrayDeque<View> queue = new ArrayDeque<>();
            queue.add(bar);
            while (!queue.isEmpty()) {
                View v = queue.poll();
                if (v == null || v.getVisibility() != View.VISIBLE) continue;
                if (endId != 0 && v.getId() == endId) continue;
                if (v != bar && (v.isClickable() || v instanceof ImageView) && v.getWidth() > 0) {
                    int left = Math.round(leftIn(v, bar));
                    if (left <= maxLeft && findPrimaryImageView(v) != null && left < bestLeft) {
                        bestLeft = left;
                        best = v;
                    }
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) queue.add(g.getChildAt(i));
                }
            }
            return best;
        }

        private View findMenuButton(ViewGroup barEnd) {
            View rightmost = null;
            int maxRight = Integer.MIN_VALUE;
            for (int i = 0; i < barEnd.getChildCount(); i++) {
                View child = barEnd.getChildAt(i);
                if (child == null || child.getVisibility() != View.VISIBLE) continue;
                CharSequence desc = child.getContentDescription();
                if (desc != null) {
                    String s = desc.toString().toLowerCase();
                    if (s.contains("more") || s.contains("option") || s.contains("menu")) {
                        return child;
                    }
                }
                if (findPrimaryImageView(child) != null && child.getRight() > maxRight) {
                    maxRight = child.getRight();
                    rightmost = child;
                }
            }
            return rightmost;
        }

        private ImageView findPrimaryImageView(View rootView) {
            if (rootView instanceof ImageView) return (ImageView) rootView;
            if (!(rootView instanceof ViewGroup)) return null;
            ArrayDeque<View> queue = new ArrayDeque<>();
            queue.add(rootView);
            while (!queue.isEmpty()) {
                View v = queue.poll();
                if (v == null || v.getVisibility() != View.VISIBLE) continue;
                if (v instanceof ImageView && ((ImageView) v).getDrawable() != null) {
                    return (ImageView) v;
                }
                if (v instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) v;
                    for (int i = 0; i < g.getChildCount(); i++) queue.add(g.getChildAt(i));
                }
            }
            return null;
        }

        private View findClickableTarget(View orig, ImageView srcIv) {
            if (orig.hasOnClickListeners()) return orig;
            if (srcIv != null && srcIv.hasOnClickListeners()) return srcIv;
            return orig;
        }

        private boolean counts() {
            View view = in(row, COUNTS);
            if (!(view instanceof ViewGroup)) return false;
            ViewGroup counts = (ViewGroup) view;
            float scaled = counts.getResources().getDisplayMetrics().scaledDensity;
            float gap = 3f * density;
            float between = 11f * density;
            List<TextView[]> pairs = new ArrayList<>();
            float measured = 0f;
            for (int i = 0; i < counts.getChildCount(); i++) {
                View each = counts.getChildAt(i);
                if (!(each instanceof LinearLayout) || ((ViewGroup) each).getChildCount() != 2
                        || each.getVisibility() != View.VISIBLE) {
                    continue;
                }
                View value = ((ViewGroup) each).getChildAt(0);
                View word = ((ViewGroup) each).getChildAt(1);
                if (!(value instanceof TextView) || !(word instanceof TextView)) continue;
                pairs.add(new TextView[]{(TextView) value, (TextView) word});
                for (TextView text : new TextView[]{(TextView) value, (TextView) word}) {
                    TextPaint paint = new TextPaint(text.getPaint());
                    paint.setTextSize(COUNT_SP * scaled);
                    measured += paint.measureText(text.getText(), 0, text.length());
                }
            }
            if (pairs.isEmpty()) return false;
            float wide = row.getWidth() - counts.getLeft() - 18f * density
                    - pairs.size() * gap - (pairs.size() - 1) * between;
            float size = fits(COUNT_SP * scaled, COUNT_LEAST_SP * scaled, measured, wide);
            boolean changed = false;
            for (int i = 0; i < pairs.size(); i++) {
                TextView value = pairs.get(i)[0];
                TextView word = pairs.get(i)[1];
                LinearLayout both = (LinearLayout) value.getParent();
                if (both.getOrientation() == LinearLayout.HORIZONTAL
                        && Math.abs(value.getTextSize() - size) < 0.5f) {
                    continue;
                }
                changed = true;
                LinearLayout.LayoutParams place = both.getLayoutParams() instanceof LinearLayout.LayoutParams
                        ? (LinearLayout.LayoutParams) both.getLayoutParams() : null;
                LinearLayout.LayoutParams wordPlace = (LinearLayout.LayoutParams) word.getLayoutParams();
                LinearLayout.LayoutParams valuePlace = (LinearLayout.LayoutParams) value.getLayoutParams();
                int[] own = {both.getOrientation(), both.getGravity(), place == null ? 0 : place.width,
                        wordPlace.getMarginStart(), valuePlace.getMarginStart(), value.getPaddingLeft(),
                        word.getPaddingLeft(), both.getPaddingLeft(), both.getPaddingRight(),
                        valuePlace.width, wordPlace.width};
                float[] weights = {valuePlace.weight, wordPlace.weight};
                float weight = place == null ? 0f : place.weight;
                float valueSize = value.getTextSize();
                float wordSize = word.getTextSize();
                undo.computeIfAbsent(both, made -> () -> {
                    both.setOrientation(own[0]);
                    both.setGravity(own[1]);
                    if (place != null) {
                        place.width = own[2];
                        place.weight = weight;
                    }
                    valuePlace.width = own[9];
                    wordPlace.width = own[10];
                    valuePlace.weight = weights[0];
                    wordPlace.weight = weights[1];
                    wordPlace.setMarginStart(own[3]);
                    valuePlace.setMarginStart(own[4]);
                    both.setPadding(own[7], both.getPaddingTop(), own[8], both.getPaddingBottom());
                    value.setPadding(own[5], value.getPaddingTop(), value.getPaddingRight(), value.getPaddingBottom());
                    word.setPadding(own[6], word.getPaddingTop(), word.getPaddingRight(), word.getPaddingBottom());
                    value.setTextSize(TypedValue.COMPLEX_UNIT_PX, valueSize);
                    word.setTextSize(TypedValue.COMPLEX_UNIT_PX, wordSize);
                    both.requestLayout();
                });
                both.setOrientation(LinearLayout.HORIZONTAL);
                both.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
                if (place != null) {
                    place.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                    place.weight = 0f;
                }
                both.setPadding(0, both.getPaddingTop(), 0, both.getPaddingBottom());
                value.setPadding(0, value.getPaddingTop(), 0, value.getPaddingBottom());
                word.setPadding(0, word.getPaddingTop(), 0, word.getPaddingBottom());
                valuePlace.width = wordPlace.width = ViewGroup.LayoutParams.WRAP_CONTENT;
                valuePlace.weight = wordPlace.weight = 0f;
                valuePlace.setMarginStart(i == 0 ? 0 : Math.round(between));
                wordPlace.setMarginStart(Math.round(gap));
                value.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE);
                word.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE);
                value.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
                word.setTextSize(TypedValue.COMPLEX_UNIT_PX, size);
                both.requestLayout();
            }
            return changed;
        }

        private boolean chip() {
            View counts = in(row, COUNTS);
            if (counts == null || !(counts.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) return false;
            ViewGroup.MarginLayoutParams place = (ViewGroup.MarginLayoutParams) counts.getLayoutParams();
            Runnable back = undo.get("chip");
            boolean has = counts.getPaddingBottom() >= CHIP_LEAST_DP * density;
            if (has == (back != null)) return false;
            if (back != null) {
                undo.remove("chip");
                back.run();
                return true;
            }
            int own = place.bottomMargin;
            undo.put("chip", () -> {
                place.bottomMargin = own;
                counts.requestLayout();
            });
            place.bottomMargin = own + Math.round(CHIP_GAP_DP * density);
            counts.requestLayout();
            return true;
        }

        private void buttons() {
            View view = in(header, ACTIONS);
            if (!(view instanceof ViewGroup)) return;
            ViewGroup actions = (ViewGroup) view;
            boolean first = true;
            for (int i = 0; i < actions.getChildCount(); i++) {
                View each = actions.getChildAt(i);
                if (each.getVisibility() != View.VISIBLE || each.getWidth() <= 0) continue;
                View button = button(each);
                if (button == null) continue;
                pill(button, first && isFollowActionButton(button));
                first = false;
            }
            View ends = in(topBar, BAR_END);
            for (int i = 0; ends instanceof ViewGroup && i < ((ViewGroup) ends).getChildCount(); i++) {
                View whole = ((ViewGroup) ends).getChildAt(i);
                View button = button(whole);
                if (button instanceof TextView && !TextUtils.isEmpty(((TextView) button).getText())) {
                    pill(button, isFollowActionButton(button));
                    float over = topBar.getHeight() / 2f
                            - (topIn(button, topBar) - whole.getTranslationY() + button.getHeight() / 2f);
                    if (button.getHeight() > 0 && Math.abs(over) < 10f * density && whole.getTranslationY() != over) {
                        whole.setTranslationY(over);
                        undo.putIfAbsent("follow", () -> whole.setTranslationY(0f));
                    }
                }
            }
        }

        private boolean isFollowActionButton(View button) {
            ArrayDeque<View> pending = new ArrayDeque<>();
            pending.add(button);
            while (!pending.isEmpty()) {
                View next = pending.poll();
                if (next instanceof TextView && next.getVisibility() == View.VISIBLE) {
                    CharSequence cs = ((TextView) next).getText();
                    if (!TextUtils.isEmpty(cs)) {
                        String text = cs.toString().trim().toLowerCase();
                        return "follow".equals(text) || "follow back".equals(text);
                    }
                }
                if (next instanceof ViewGroup) {
                    ViewGroup g = (ViewGroup) next;
                    for (int i = 0; i < g.getChildCount(); i++) {
                        pending.add(g.getChildAt(i));
                    }
                }
            }
            CharSequence desc = button.getContentDescription();
            if (!TextUtils.isEmpty(desc)) {
                String d = desc.toString().trim().toLowerCase();
                return d.equals("follow") || d.startsWith("follow ");
            }
            return false;
        }

        private View button(View each) {
            if (each.getBackground() != null || each instanceof TextView || each.getClass().getName().equals(BUTTON)) {
                return each;
            }
            if (!(each instanceof ViewGroup)) return null;
            ViewGroup group = (ViewGroup) each;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (group.getChildAt(i).getVisibility() != View.VISIBLE) continue;
                View found = button(group.getChildAt(i));
                if (found != null) return found;
            }
            return null;
        }

        private void pill(View button, boolean solid) {
            int ink = solid == night ? Color.BLACK : Color.WHITE;
            if (button.getClass().getName().equals(BUTTON)) {
                Object style = own(button, solid
                        ? (night ? "ALWAYS_WHITE" : "PRIMARY")
                        : (night ? "TRANSPARENT_ON_DARK_COLOR" : "TRANSPARENT_ON_LIGHT_COLOR"));
                ViewOutlineProvider outline = button.getOutlineProvider();
                boolean cut = button.getClipToOutline();
                undo.putIfAbsent(button, () -> {
                    if (style != null) style(button, style);
                    button.setOutlineProvider(outline);
                    button.setClipToOutline(cut);
                });
                if (button.getOutlineProvider() != ROUND) button.setOutlineProvider(ROUND);
                if (!button.getClipToOutline()) button.setClipToOutline(true);
                return;
            }
            if (!(button.getBackground() instanceof Pill) || ((Pill) button.getBackground()).solid != solid) {
                Drawable own = button.getBackground();
                List<Runnable> back = new ArrayList<>();
                back.add(() -> button.setBackground(own));
                ArrayDeque<View> pending = new ArrayDeque<>();
                pending.add(button);
                while (!pending.isEmpty()) {
                    View next = pending.poll();
                    if (next instanceof TextView) {
                        ColorStateList color = ((TextView) next).getTextColors();
                        back.add(() -> ((TextView) next).setTextColor(color));
                    }
                    for (int i = 0; next instanceof ViewGroup && i < ((ViewGroup) next).getChildCount(); i++) {
                        pending.add(((ViewGroup) next).getChildAt(i));
                    }
                }
                undo.putIfAbsent(button, () -> {
                    for (Runnable each : back) each.run();
                });
                button.setBackground(new Pill(solid, night, density));
            }
            ArrayDeque<View> pending = new ArrayDeque<>();
            pending.add(button);
            while (!pending.isEmpty()) {
                View next = pending.poll();
                if (next instanceof TextView && ((TextView) next).getCurrentTextColor() != ink) {
                    ((TextView) next).setTextColor(ink);
                }
                for (int i = 0; next instanceof ViewGroup && i < ((ViewGroup) next).getChildCount(); i++) {
                    pending.add(((ViewGroup) next).getChildAt(i));
                }
            }
        }

        private void place() {
            if (photo == null) return;
            View last = in(header, ACTIONS);
            if (last == null || last.getHeight() <= 0) last = row;
            int[] at = new int[2];
            root.getLocationInWindow(at);
            float start = content.getY() + (topBarOver() ? topBar.getHeight() : 0f);
            photo.place(at[1] + start, topIn(last, appBar) + last.getHeight() + PAST_BUTTONS_DP * density);
            if (frost != null) frost.above(at[1]);
        }

        private boolean topBarOver() {
            return content.getTop() < topBar.getTop() + topBar.getHeight() / 2;
        }

        private void lookForPhoto() {
            try {
                appBar.removeCallbacks(lookAgain);
                if (photo == null || copying || settled || !appBar.isAttachedToWindow()) return;
                long now = SystemClock.uptimeMillis();
                if (now - lookedAt < SETTLED_MS - 20L) {
                    lookLater();
                    return;
                }
                lookedAt = now;
                ImageView tile = firstTile();
                if (lookFrom == 0L || (tile != null && !sawTile)) lookFrom = now;
                sawTile |= tile != null;
                if (tile == null && avatarUsed) {
                    lookLater();
                    return;
                }
                View avatar = in(row, AVATAR);
                ImageView from = tile != null ? tile : (avatar instanceof ImageView ? (ImageView) avatar : null);
                if (from == null || from.getWidth() <= 0) return;
                copying = true;
                ProfileCoverPhoto.copy(from, SMALL,
                        Math.round(SMALL * from.getHeight() / (float) from.getWidth()), small -> {
                            copying = false;
                            if (photo != null) looked(from, tile != null, small);
                        });
            } catch (Throwable ignored) {
                settled = true;
            }
        }

        private void lookLater() {
            if (SystemClock.uptimeMillis() - lookFrom < LOOK_MS) {
                appBar.postDelayed(lookAgain, SETTLED_MS);
            }
        }

        private void looked(ImageView from, boolean tile, Bitmap small) {
            if (small == null) {
                if (++failures >= MOST_FAILURES) settled = true;
                else lookLater();
                return;
            }
            int[] pixels = new int[small.getWidth() * small.getHeight()];
            small.getPixels(pixels, 0, small.getWidth(), 0, 0, small.getWidth(), small.getHeight());
            boolean loaded = !ProfileCoverPhoto.flat(pixels);
            boolean same = last.length == pixels.length && pixelDifference(last, pixels) < pixels.length;
            last = pixels;
            if (!loaded || !same) {
                lookLater();
                return;
            }
            if (!tile) {
                if (!avatarUsed) {
                    avatarUsed = true;
                    int[] soft = pixels.clone();
                    for (int i = 0; i < 3; i++) boxBlur(soft, small.getWidth(), small.getHeight(), 4);
                    photo.show(Bitmap.createBitmap(soft, small.getWidth(), small.getHeight(), Bitmap.Config.ARGB_8888));
                    appBar.invalidate();
                }
                lookLater();
                return;
            }
            settled = true;
            int wide = Math.max(LARGE, Math.min(LARGEST,
                    from.getDrawable() == null ? 0 : from.getDrawable().getIntrinsicWidth()));
            ProfileCoverPhoto.copy(from, wide,
                    Math.round(wide * from.getHeight() / (float) from.getWidth()), large -> {
                        if (photo == null || large == null) return;
                        photo.show(large);
                        appBar.invalidate();
                    });
        }

        private ImageView firstTile() {
            View pager = in(root, PAGER);
            if (!(pager instanceof ViewGroup)) return null;
            ViewGroup group = (ViewGroup) pager;
            for (int i = 0; i < group.getChildCount(); i++) {
                View list = group.getChildAt(i);
                if (list.getLeft() != 0 || !(list instanceof ViewGroup) || list.canScrollVertically(-1)) continue;
                View tile = in(list, TILE);
                return tile instanceof ImageView && tile.getWidth() > 0 ? (ImageView) tile : null;
            }
            return null;
        }

        private boolean tabs() {
            View tabs = in(appBar, TAB_LAYOUT);
            if (!(tabs instanceof ViewGroup)) return false;
            if (pill == null || pill.getParent() != root) {
                pill = new ProfileTabsPill(root.getContext(), (ViewGroup) tabs, night);
                FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                        ProfileTabsPill.wide(root.getWidth(), density),
                        Math.round(ProfileTabsPill.TALL_DP * density),
                        Gravity.TOP | Gravity.CENTER_HORIZONTAL);
                root.addView(pill, lp);
            } else {
                pill.follow((ViewGroup) tabs);
            }
            View pager = in(root, PAGER);
            if (pager == null || pager.getHeight() <= 0) return false;
            int tall = content.getHeight() - (topBarOver() ? topBar.getHeight() : 0);
            if (pager.getHeight() >= tall) return false;
            ViewGroup.LayoutParams size = pager.getLayoutParams();
            if (size.height == tall) return false;
            int own = size.height;
            undo.putIfAbsent("tall", () -> {
                size.height = own;
                pager.requestLayout();
            });
            size.height = tall;
            pager.requestLayout();
            return true;
        }

        void dropPill() {
            if (pill == null) return;
            Runnable dock = undo.remove("dock");
            if (dock != null) dock.run();
            Runnable tall = undo.remove("tall");
            if (tall != null) tall.run();
            root.removeView(pill);
            pill = null;
        }

        void frame() {
            if (!appBar.isAttachedToWindow() || !root.isShown()) return;
            float rest = topBarOver() ? topBar.getHeight() : 0f;
            float scrollShare = Math.max(0f, Math.min(1f, (rest - appBar.getTop()) / (FROST_DP * density)));
            if (frost != null) frost.show(scrollShare);
            if (titleView != null && titleView.getAlpha() != scrollShare) titleView.setAlpha(scrollShare);
            if (badgeView != null && badgeView.getAlpha() != scrollShare) badgeView.setAlpha(scrollShare);
            if (handleRow != null) positionHandle(in(row, NAME));
            if (actionColumn != null) positionActionColumn();
            if (pill != null) dock();
            else if (frost != null) frost.melt(MELT_DP * density);
        }

        private void dock() {
            View tabs = in(appBar, TABS);
            View pager = in(root, PAGER);
            if (tabs == null || pager == null || tabs.getHeight() <= 0) return;
            float bar = Math.max(barEnd(), 0f);
            float top = topIn(tabs, root);
            float d = docked(top, bar, tabs.getHeight());
            float left = Math.max(0f, Math.min(tabs.getHeight(), top + tabs.getHeight() - bar));
            float up = -d * left;
            if (frost != null) frost.melt((MELT_DP + d * (MELT_PILL_DP - MELT_DP)) * density);
            if (pager.getTranslationY() != up) {
                pager.setTranslationY(up);
                undo.putIfAbsent("dock", () -> {
                    pager.setTranslationY(0f);
                    tabs.setAlpha(1f);
                });
            }
            if (tabs.getAlpha() != 1f - d) tabs.setAlpha(1f - d);
            float middle = (tabs.getHeight() - pill.getHeight()) / 2f;
            pill.place(Math.max(bar + ProfileTabsPill.GAP_DP * density, top + middle), d);
        }

        void takeOffCoverOnly() {
            appBar.removeCallbacks(lookAgain);
            for (Map.Entry<Object, Runnable> e : new ArrayList<>(undo.entrySet())) {
                Object k = e.getKey();
                if ("dock".equals(k) || "tall".equals(k)) continue;
                e.getValue().run();
                undo.remove(k);
            }
            if (frost != null) frost.release();
            photo = null;
            frost = null;
            titleView = null;
            badgeView = null;
            handleRow = null;
            handleTextView = null;
            handleBadgeView = null;
            nameLiftPx = 0f;
            backButton = null;
            menuButton = null;
            actionColumn = null;
            lastActionSig = "";
            last = new int[0];
            settled = false;
            lookFrom = 0L;
            lookedAt = 0L;
            sawTile = false;
            failures = 0;
            avatarUsed = false;
        }

        void takeOff() {
            takeOffCoverOnly();
            dropPill();
        }
    }

    private static Object own(View button, String wanted) {
        try {
            Object style = button.getClass().getMethod("getStyle").invoke(button);
            if (!(style instanceof Enum) || ((Enum<?>) style).name().equals(wanted)) return null;
            for (Object each : ((Enum<?>) style).getDeclaringClass().getEnumConstants()) {
                if (((Enum<?>) each).name().equals(wanted)) {
                    style(button, each);
                    return style;
                }
            }
        } catch (Throwable ignored) {}
        return null;
    }

    private static void style(View button, Object style) {
        try {
            button.getClass().getMethod("setStyle", ((Enum<?>) style).getDeclaringClass()).invoke(button, style);
        } catch (Throwable ignored) {}
    }

    private static final class Pill extends GradientDrawable {
        final boolean solid;

        Pill(boolean solid, boolean night, float density) {
            this.solid = solid;
            setCornerRadius(100f * density);
            if (solid) {
                setColor(night ? Color.WHITE : 0xff0c1014);
            } else {
                setColor(night ? 0x33ffffff : 0x1f000000);
                setStroke(Math.max(1, Math.round(density * 0.7f)), night ? 0x33ffffff : 0x14000000);
            }
        }
    }

    /**
     * Simple arrow-head-only chevron back icon (no tail), matching:
     * viewBox="0 0 24 48", path d="M20 4 L4 24 L20 44", stroke-width="4", round cap/join.
     */
    private static final class ChevronBackDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final int intrinsicW;
        private final int intrinsicH;

        ChevronBackDrawable(int color, float density) {
            this.intrinsicW = Math.round(9f * density);
            this.intrinsicH = Math.round(16f * density);
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        public int getIntrinsicWidth() { return intrinsicW; }

        @Override
        public int getIntrinsicHeight() { return intrinsicH; }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            float scale = Math.min(b.width() / 24f, b.height() / 48f);
            float ox = b.exactCenterX() - 12f * scale;
            float oy = b.exactCenterY() - 24f * scale;
            paint.setStrokeWidth(6.2f * scale);
            path.reset();
            path.moveTo(ox + 20f * scale, oy + 4f * scale);
            path.lineTo(ox + 4f * scale, oy + 24f * scale);
            path.lineTo(ox + 20f * scale, oy + 44f * scale);
            canvas.drawPath(path, paint);
        }

        void setColor(int color) {
            if (paint.getColor() != color) {
                paint.setColor(color);
                invalidateSelf();
            }
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /**
     * Vertical 3-dot overflow menu icon matching post/reels menu buttons.
     */
    private static final class DotsMenuDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float density;
        private final int size;

        DotsMenuDrawable(int color, float density) {
            this.density = density;
            this.size = Math.round(20f * density);
            paint.setColor(color);
            paint.setStyle(Paint.Style.FILL);
        }

        void setColor(int color) {
            if (paint.getColor() != color) {
                paint.setColor(color);
                invalidateSelf();
            }
        }

        @Override
        public int getIntrinsicWidth() { return size; }

        @Override
        public int getIntrinsicHeight() { return size; }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            float r = 1.65f * density;
            float step = 5.4f * density;
            canvas.drawCircle(cx, cy - step, r, paint);
            canvas.drawCircle(cx, cy, r, paint);
            canvas.drawCircle(cx, cy + step, r, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /**
     * Live GPU-blurred frosted circular button background matching ProfileTabsPill & FRgram Menu theme
     * (Frosted Dark / Light / Auto, or Solid Instagram / AMOLED).
     */
    private static final class GlassCircleDrawable extends Drawable {
        private final Context context;
        private final float density;
        private final boolean night;
        private final View overlay;
        private final View host;
        private final ProfileBackdrop backdrop = new ProfileBackdrop("frgram-profile-header-btn");
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF oval = new RectF();
        private final RectF area = new RectF();
        private boolean dark;
        private boolean solid;
        private boolean rimValid;
        private float lastRimSize = -1f;
        private boolean lastRimDark;
        private boolean lastRimSolid;

        GlassCircleDrawable(Context context, float density, boolean night, View overlay, View host) {
            this.context = context;
            this.density = density;
            this.night = night;
            this.overlay = overlay;
            this.host = host;
            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStrokeWidth(Math.max(1f, 0.85f * density));
            syncTheme();
        }

        void syncTheme() {
            boolean newSolid = FrostedGlassMenus.isSolidTheme(context);
            boolean newDark = FrostedGlassMenus.resolveDarkFrost(context, night);
            if (newSolid != solid || newDark != dark) {
                solid = newSolid;
                dark = newDark;
                rimValid = false;
                invalidateSelf();
            }
        }

        private void updateRimShader(float left, float top, float right, float bottom) {
            lastRimDark = dark;
            lastRimSolid = solid;
            lastRimSize = right - left;
            rimValid = true;
            if (solid) {
                rimPaint.setShader(null);
                rimPaint.setColor(dark ? 0x26FFFFFF : 0x1A000000);
            } else if (dark) {
                rimPaint.setShader(new LinearGradient(left, top, right, bottom,
                        new int[]{0x80FFFFFF, 0x33FFFFFF, 0x22FFFFFF, 0x55FFFFFF},
                        new float[]{0f, 0.3f, 0.7f, 1f}, Shader.TileMode.CLAMP));
            } else {
                rimPaint.setShader(new LinearGradient(left, top, right, bottom,
                        new int[]{0xB3FFFFFF, 0x4DFFFFFF, 0x33FFFFFF, 0x80FFFFFF},
                        new float[]{0f, 0.3f, 0.7f, 1f}, Shader.TileMode.CLAMP));
            }
        }

        @Override
        public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            syncTheme();
            float strokeInset = rimPaint.getStrokeWidth() / 2f + 0.5f * density;
            float maxD = Math.min(b.width(), b.height()) - strokeInset * 2f;
            float d = Math.min(maxD, 36f * density - strokeInset * 2f);
            if (d <= 0f) return;
            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            oval.set(cx - d / 2f, cy - d / 2f, cx + d / 2f, cy + d / 2f);
            float rad = d / 2f;

            if (!rimValid || lastRimDark != dark || lastRimSolid != solid || Math.abs(lastRimSize - d) > 0.5f) {
                updateRimShader(oval.left, oval.top, oval.right, oval.bottom);
            }

            if (solid) {
                fillPaint.setColor(FrostedGlassMenus.resolveSolidColor(context, dark));
                canvas.drawRoundRect(oval, rad, rad, fillPaint);
                canvas.drawRoundRect(oval, rad, rad, rimPaint);
            } else {
                boolean blurred = false;
                if (overlay != null && host != null && overlay.getParent() instanceof ViewGroup) {
                    float ox = leftIn(host, overlay);
                    float oy = topIn(host, overlay);
                    area.set(ox + oval.left, oy + oval.top, ox + oval.right, oy + oval.bottom);
                    backdrop.record(overlay, area, SystemClock.uptimeMillis());
                    int saved = canvas.save();
                    canvas.translate(-ox, -oy);
                    try {
                        blurred = backdrop.draw(canvas, area, rad);
                    } finally {
                        canvas.restoreToCount(saved);
                    }
                }
                if (dark) {
                    fillPaint.setColor(blurred ? 0x66000000 : 0xE01C1C1E);
                } else {
                    fillPaint.setColor(blurred ? 0x66FFFFFF : 0xE0FFFFFF);
                }
                canvas.drawRoundRect(oval, rad, rad, fillPaint);
                canvas.drawRoundRect(oval, rad, rad, rimPaint);
            }
        }

        @Override public void setAlpha(int alpha) {
            fillPaint.setAlpha(alpha);
            rimPaint.setAlpha(alpha);
        }
        @Override public void setColorFilter(ColorFilter cf) {
            fillPaint.setColorFilter(cf);
            rimPaint.setColorFilter(cf);
        }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
