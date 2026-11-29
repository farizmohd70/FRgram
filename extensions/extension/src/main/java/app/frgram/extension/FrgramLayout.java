package app.frgram.extension;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.drawable.ClipDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * FRgram runtime layout tweaks for Instagram 456.0.0.53.78.
 * Instagram builds Reels/Stories from layouts packed in assets/layouts.bin.spo, so the tweaks are
 * applied to the live view tree, found by resource id name. Everything is wrapped in try/catch.
 */
@SuppressWarnings({"unused", "ConstantConditions"})
public final class FrgramLayout {
    private static final String TAG = "FRgram";

    public static final String PREFS = "frgram";
    public static final String KEY_SEEKBAR = "reels_seekbar";
    public static final String KEY_LOWER = "reels_lower";
    public static final String KEY_ROW = "reels_action_row";
    public static final String KEY_STORY = "story_layout";

    private static Context appContext;

    private static boolean on(String key) {
        try {
            return appContext == null || appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(key, true);
        } catch (Throwable t) {
            return true;
        }
    }

    private static boolean reelsSeekBar() { return on(KEY_SEEKBAR); }
    private static boolean reelsLower() { return on(KEY_LOWER); }
    private static boolean reelsActionRow() { return on(KEY_ROW); }
    private static boolean storyLayout() { return on(KEY_STORY); }

    private static final String[] NAMES = {
        "scrubber", "clips_attached_scrubber_container", "timestamps_container", "progress_time",
        "total_duration_time", "ufi_stack", "ufi_stack_container", "profile_picture", "media_header",
        "clips_viewer_media_info_container", "tab_bar", "reel_viewer_header_container",
        "reel_viewer_media_layout", "reel_viewer_content_layout", "story_viewer_scrubber_root",
    };

    private static final WeakHashMap<View, Boolean> attached = new WeakHashMap<>();
    private static final WeakHashMap<View, Drawable> barDrawables = new WeakHashMap<>();
    private static final WeakHashMap<View, Boolean> rowDone = new WeakHashMap<>();
    private static boolean pending;

    public static void install(Application app) {
        appContext = app;
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityResumed(Activity a) { attach(a); }
            @Override public void onActivityCreated(Activity a, Bundle b) { }
            @Override public void onActivityStarted(Activity a) { }
            @Override public void onActivityPaused(Activity a) { }
            @Override public void onActivityStopped(Activity a) { }
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) { }
            @Override public void onActivityDestroyed(Activity a) { }
        });
    }

    private static void attach(final Activity a) {
        try {
            final View root = a.getWindow().getDecorView();
            if (attached.put(root, true) != null) return;
            root.getViewTreeObserver().addOnGlobalLayoutListener(() -> schedule(a, root));
        } catch (Throwable t) {
            Log.w(TAG, "attach failed", t);
        }
    }

    private static void schedule(final Activity a, final View root) {
        if (pending) return;
        pending = true;
        root.postDelayed(() -> {
            pending = false;
            try {
                apply(a, root);
            } catch (Throwable t) {
                Log.w(TAG, "apply failed", t);
            }
        }, 80);
    }

    private static final class Ctx {
        final Resources res; final String pkg; final View root; final float dp;
        final Map<Integer, String> names = new HashMap<>();
        final Map<String, List<View>> views = new HashMap<>();
        Ctx(Activity a, View root) {
            this.res = a.getResources(); this.pkg = a.getPackageName(); this.root = root;
            this.dp = res.getDisplayMetrics().density;
            for (String n : NAMES) {
                int id = res.getIdentifier(n, "id", pkg);
                if (id != 0) names.put(id, n);
            }
        }
        List<View> get(String n) {
            List<View> l = views.get(n);
            return l == null ? new ArrayList<View>() : l;
        }
        View first(String n) { List<View> l = get(n); return l.isEmpty() ? null : l.get(0); }
        int id(String n) { return res.getIdentifier(n, "id", pkg); }
        int px(float dips) { return Math.round(dips * dp); }
    }

    private static void apply(Activity a, View root) {
        Ctx c = new Ctx(a, root);
        collect(root, c);
        if (reelsActionRow()) guard(() -> actionRow(c));
        if (reelsSeekBar()) guard(() -> seekBar(c));
        if (reelsLower()) guard(() -> lowerReels(c));
        if (storyLayout()) guard(() -> story(c));
    }

    private static void guard(Runnable r) {
        try { r.run(); } catch (Throwable t) { Log.w(TAG, "feature failed", t); }
    }

    private static void collect(View v, Ctx c) {
        if (v.getVisibility() == View.GONE) return;
        String n = c.names.get(v.getId());
        if (n != null && v.getGlobalVisibleRect(new Rect())) {
            List<View> l = c.views.get(n);
            if (l == null) { l = new ArrayList<>(); c.views.put(n, l); }
            l.add(v);
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) collect(g.getChildAt(i), c);
        }
    }

    private static int[] loc(View v) { int[] p = new int[2]; v.getLocationOnScreen(p); return p; }

    private static void noClip(View v, View root) {
        for (View p = v; p instanceof ViewGroup && p != root; p = (View) p.getParent()) {
            ((ViewGroup) p).setClipChildren(false);
            ((ViewGroup) p).setClipToPadding(false);
            if (!(p.getParent() instanceof View)) break;
        }
    }

    // ---- 1: Reels seek bar: rounded, equal side gaps, time at the bar's right end ----
    private static void seekBar(Ctx c) {
        for (View v : c.get("scrubber")) {
            if (!(v instanceof SeekBar) || !(v.getParent() instanceof FrameLayout)) continue;
            SeekBar bar = (SeekBar) v;
            FrameLayout box = (FrameLayout) bar.getParent();
            View avatar = c.first("profile_picture");
            View stack = c.first("ufi_stack");
            int[] b = loc(box);
            int left = avatar != null ? loc(avatar)[0] : b[0] + c.px(16);
            int right = stack != null ? loc(stack)[0] + stack.getWidth() : b[0] + box.getWidth() - c.px(16);
            int gapL = Math.max(0, left - b[0]);
            int gapR = Math.max(0, b[0] + box.getWidth() - right);

            ViewGroup.MarginLayoutParams lp = (ViewGroup.MarginLayoutParams) bar.getLayoutParams();
            if (lp.leftMargin != gapL || lp.rightMargin != gapR) {
                lp.leftMargin = gapL; lp.rightMargin = gapR;
                bar.setLayoutParams(lp);
            }
            View times = c.first("timestamps_container");
            if (times != null && (times.getPaddingLeft() != gapL || times.getPaddingRight() != gapR)) {
                times.setPadding(gapL, times.getPaddingTop(), gapR, times.getPaddingBottom());
            }
            View total = c.first("total_duration_time");
            View prog = c.first("progress_time");
            if (total instanceof TextView) ((TextView) total).setGravity(Gravity.END);
            else if (prog instanceof TextView) ((TextView) prog).setGravity(Gravity.END);

            if (barDrawables.get(bar) == null || bar.getProgressDrawable() != barDrawables.get(bar)) {
                int h = c.px(3);
                GradientDrawable track = new GradientDrawable();
                track.setColor(0x66FFFFFF); track.setCornerRadius(h); track.setSize(-1, h);
                GradientDrawable fill = new GradientDrawable();
                fill.setColor(Color.WHITE); fill.setCornerRadius(h); fill.setSize(-1, h);
                LayerDrawable ld = new LayerDrawable(new Drawable[]{track, new ClipDrawable(fill, Gravity.START, ClipDrawable.HORIZONTAL)});
                ld.setId(0, android.R.id.background);
                ld.setId(1, android.R.id.progress);
                bar.setProgressDrawable(ld);
                barDrawables.put(bar, ld);
            }
        }
    }

    // ---- 2: Reels block moved down, leaving 8dp under the seek bar when the tab bar is hidden ----
    private static void lowerReels(Ctx c) {
        View box = c.first("clips_attached_scrubber_container");
        View info = c.first("clips_viewer_media_info_container");
        if (box == null) return;
        View tab = c.first("tab_bar");
        boolean tabShown = tab != null && tab.isShown() && tab.getHeight() > 0;
        float shift = 0;
        if (!tabShown) {
            int screenBottom = c.root.getHeight();
            float restBottom = loc(box)[1] + box.getHeight() - box.getTranslationY();
            shift = Math.max(0, screenBottom - c.px(8) - restBottom);
        }
        noClip(box, c.root);
        box.setTranslationY(shift);
        if (info != null) { noClip(info, c.root); info.setTranslationY(shift); }
    }

    // ---- 3: Story header + progress bar into the top black area, seek bar + time into the bottom one ----
    private static void story(Ctx c) {
        View media = c.first("reel_viewer_media_layout");
        View content = c.first("reel_viewer_content_layout");
        if (media == null || content == null) return;
        int[] m = loc(media);
        View header = c.first("reel_viewer_header_container");
        if (header != null) {
            Rect top = new Rect();
            c.root.getWindowVisibleDisplayFrame(top);
            float restTop = loc(header)[1] - header.getTranslationY();
            float room = Math.max(0, restTop - top.top);
            noClip(header, c.root);
            header.setTranslationY(-Math.min(header.getHeight(), room));
        }
        View scrub = c.first("story_viewer_scrubber_root");
        if (scrub != null) {
            int bottomGap = Math.max(0, (loc(content)[1] + content.getHeight()) - (m[1] + media.getHeight()));
            noClip(scrub, c.root);
            scrub.setTranslationY(Math.min(scrub.getHeight(), bottomGap));
        }
    }

    // ---- 4: Reels like/comment/share/save from the right column into a row ----
    private static void actionRow(Ctx c) {
        for (View v : c.get("ufi_stack")) {
            if (!(v instanceof LinearLayout) || rowDone.containsKey(v)) continue;
            LinearLayout stack = (LinearLayout) v;
            String[][] groups = {
                {"like_button", "like_count"}, {"comment_button", "comment_count"},
                {"repost_button", "repost_count"}, {"direct_share_button"}, {"save_button"}, {"more_button"},
            };
            List<LinearLayout> cells = new ArrayList<>();
            for (String[] g : groups) {
                LinearLayout cell = new LinearLayout(stack.getContext());
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER_HORIZONTAL);
                for (String n : g) {
                    View child = stack.findViewById(c.id(n));
                    if (child == null) continue;
                    stack.removeView(child);
                    cell.addView(child);
                }
                if (cell.getChildCount() > 0) cells.add(cell);
            }
            stack.setOrientation(LinearLayout.HORIZONTAL);
            for (LinearLayout cell : cells) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
                lp.setMarginStart(c.px(6));
                stack.addView(cell, lp);
            }
            rowDone.put(v, true);

            // Put the row on the profile row line and let the caption use the full width.
            View box = (View) stack.getParent();
            ViewGroup info = (ViewGroup) box.getParent();
            int boxId = box.getId();
            for (int i = 0; i < info.getChildCount(); i++) {
                View ch = info.getChildAt(i);
                if (ch == box || ch.getId() == c.id("media_header")) continue;
                ViewGroup.LayoutParams lp = ch.getLayoutParams();
                if (getInt(lp, "endToStart") == boxId) {
                    setInt(lp, "endToStart", -1); setInt(lp, "rightToLeft", -1);
                    setInt(lp, "endToEnd", 0); setInt(lp, "rightToRight", 0);
                    ch.setLayoutParams(lp);
                }
            }
            ViewGroup.LayoutParams blp = box.getLayoutParams();
            setInt(blp, "topToTop", c.id("media_header"));
            setInt(blp, "bottomToBottom", -1); setInt(blp, "bottomToTop", -1);
            box.setLayoutParams(blp);
        }
    }

    private static int getInt(Object o, String f) {
        try { return o.getClass().getField(f).getInt(o); } catch (Throwable t) { return -2; }
    }

    private static void setInt(Object o, String f, int v) {
        try { o.getClass().getField(f).setInt(o, v); } catch (Throwable ignored) { }
    }
}
