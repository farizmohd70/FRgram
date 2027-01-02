package app.frgram.extension.instagram;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.graphics.Canvas;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;

import app.frgram.extension.instagram.ReelsLayoutPrefs.ButtonConfig;
import app.frgram.extension.instagram.ReelsLayoutPrefs.ButtonId;

/**
 * Applies the user's custom Reels layout (positions, scale, opacity, visibility) at runtime.
 */
@SuppressWarnings("unused")
public final class ReelsButtonOverlay {

    private static final String PAGER_ID = "clips_viewer_view_pager";
    private static final String ACTION_BAR_ID = "clips_viewer_action_bar";
    private static final String TAB_BAR_ID = "tab_bar";
    private static final String ACTION_BAR_TITLE_ID = "clips_viewer_action_bar_title";
    private static final String ACTION_BAR_TITLE_CONTAINER_ID = "clips_viewer_action_bar_title_container";
    private static final String CAMERA_BTN_ID = "clips_viewer_camera_button";
    private static final String COLUMN_ID = "clips_ufi_component";
    private static final String AUTHOR_ID = "clips_author_info_component";
    private static final String PHOTO_ID = "clips_author_profile_pic";
    private static final String NAME_ID = "clips_author_username";
    private static final String CAPTION_ID = "clips_caption_component";
    private static final String BELOW_PFP_SUBTITLE_ID = "clips_viewer_below_profile_pic_subtitle_text";
    private static final String SUBTITLE_ID = "clips_viewer_subtitle_text";
    private static final String[] FOLLOW_IDS = {
            "inline_follow_button",
            "follow_button",
            "follow_button_container",
            "igds_follow_button_container",
            "follow_action_button"
    };

    private static final String[] ACTIVITY_BUBBLE_IDS = {
            "clips_follow_prompt_social_context_view",
            "clips_viewer_blend_social_context_pill",
            "clips_reactions_overlay",
            "clips_viewer_emoji_reaction_bar"
    };
    private static final String[] SEARCH_PILL_IDS = {
            "clips_viewer_high_intent_discovery_header_entrypoint_container",
            "clips_viewer_high_intent_discovery_header_entrypoint",
            "clips_viewer_pill",
            "clips_viewer_search_button",
            "clips_search_box"
    };
    private static final String[] FOLLOWED_BY_IDS = {
            "clips_follow_prompt_followed_by_others_you_know",
            "clips_follow_prompt_mutuals",
            "clips_follow_prompt_redesign_content"
    };
    private static final String[] REPLY_BAR_IDS = {
            "clips_reply_bar_pill",
            "clips_read_only_reply_bar"
    };
    private static final String SPONSORED_ID = "clips_sponsored_label";

    private static final int MAX_VIEWERS = 4;
    private static final int MAX_PAGES = 10;
    private static final int MAX_BUTTONS = 16;
    private static final int MAX_DEPTH = 7;

    private static final ButtonId[] ACTION_FALLBACK = {
            ButtonId.LIKE, ButtonId.COMMENT, ButtonId.REPOST,
            ButtonId.SHARE, ButtonId.SAVE, ButtonId.MORE, ButtonId.AUDIO
    };

    private static volatile boolean installed;
    private static java.lang.reflect.Method lithoTextContentMethod;
    private static java.lang.reflect.Method lithoTextItemsMethod;
    private static boolean lithoChecked;
    private static final WeakHashMap<Activity, ViewTreeObserver.OnPreDrawListener> listeners = new WeakHashMap<>();
    private static final WeakHashMap<FrameLayout, PageOverlay> overlays = new WeakHashMap<>();
    private static final WeakHashMap<View, Boolean> hiddenViews = new WeakHashMap<>();
    private static final WeakHashMap<Activity, TopBarOverlay> topOverlays = new WeakHashMap<>();

    private ReelsButtonOverlay() {}

    public static void install(Context context) {
        if (installed || !(context instanceof Application)) return;
        installed = true;
        ((Application) context).registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityResumed(Activity activity) { attach(activity); }
            @Override public void onActivityPaused(Activity activity) { detach(activity); }
            @Override public void onActivityCreated(Activity a, Bundle b) {}
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            @Override public void onActivityDestroyed(Activity a) { detach(a); }
        });
    }

    private static void attach(final Activity activity) {
        try {
            if (listeners.containsKey(activity)) return;
            final View decor = activity.getWindow().getDecorView();
            ViewTreeObserver.OnPreDrawListener listener = () -> {
                tick(activity);
                return true;
            };
            decor.getViewTreeObserver().addOnPreDrawListener(listener);
            listeners.put(activity, listener);
        } catch (Throwable ignored) {}
    }

    private static void detach(Activity activity) {
        try {
            ViewTreeObserver.OnPreDrawListener listener = listeners.remove(activity);
            if (listener != null) {
                View decor = activity.getWindow().getDecorView();
                if (decor.getViewTreeObserver().isAlive()) {
                    decor.getViewTreeObserver().removeOnPreDrawListener(listener);
                }
            }
            TopBarOverlay top = topOverlays.remove(activity);
            if (top != null) top.clear();
        } catch (Throwable ignored) {}
    }

    private static void tick(Activity activity) {
        try {
            if (FeedScroll.busy(activity)) return;
            if (!ReelsLayoutPrefs.isEnabled()) {
                clearAll(activity);
                return;
            }
            int pagerId = resId(activity, PAGER_ID);
            int columnId = resId(activity, COLUMN_ID);
            if (pagerId == 0 || columnId == 0) return;

            List<View> pagers = new ArrayList<>();
            findShownWithId(activity.getWindow().getDecorView(), pagerId, pagers);

            if (!pagers.isEmpty()) {
                updateTopBar(activity);
            } else {
                TopBarOverlay top = topOverlays.remove(activity);
                if (top != null) top.clear();
            }

            for (View pager : pagers) {
                if (!(pager instanceof ViewGroup)) continue;
                ViewGroup pages = pagesOf((ViewGroup) pager);
                int count = Math.min(pages.getChildCount(), MAX_PAGES);
                for (int i = 0; i < count; i++) {
                    View child = pages.getChildAt(i);
                    if (child instanceof FrameLayout) {
                        updatePage((FrameLayout) child, columnId);
                    }
                }
            }

            List<FrameLayout> stale = new ArrayList<>();
            for (Map.Entry<FrameLayout, PageOverlay> e : overlays.entrySet()) {
                FrameLayout page = e.getKey();
                if (!page.isAttachedToWindow()) {
                    stale.add(page);
                } else {
                    e.getValue().place();
                }
            }
            for (FrameLayout page : stale) {
                dropPage(page);
            }
        } catch (Throwable ignored) {}
    }

    private static int resId(Context ctx, String name) {
        return ctx.getResources().getIdentifier(name, "id", ctx.getPackageName());
    }

    private static void clearAll(Activity activity) {
        List<FrameLayout> keys = new ArrayList<>(overlays.keySet());
        for (FrameLayout page : keys) {
            dropPage(page);
        }
        TopBarOverlay top = topOverlays.remove(activity);
        if (top != null) top.clear();
    }

    private static void updateTopBar(Activity activity) {
        View content = activity.findViewById(android.R.id.content);
        if (!(content instanceof FrameLayout)) return;
        FrameLayout root = (FrameLayout) content;

        int barId = resId(activity, ACTION_BAR_ID);
        View actionBar = barId != 0 ? activity.findViewById(barId) : null;

        TopBarOverlay existing = topOverlays.get(activity);
        if (existing != null && existing.matches(actionBar)) {
            existing.place();
            return;
        }
        if (existing != null) existing.clear();
        TopBarOverlay created = new TopBarOverlay(root, actionBar);
        topOverlays.put(activity, created);
        created.place();
    }

    private static void updatePage(FrameLayout page, int columnId) {
        View column = page.findViewById(columnId);
        if (column == null || column == page || column.getVisibility() == View.GONE) {
            dropPage(page);
            return;
        }
        if (column.getVisibility() == View.INVISIBLE && !hiddenViews.containsKey(column)) {
            dropPage(page);
            return;
        }
        List<View> rawButtons = new ArrayList<>();
        collectButtons(column, rawButtons, 0);
        if (rawButtons.isEmpty()) {
            dropPage(page);
            return;
        }
        sortTopToBottom(rawButtons, column);
        List<ButtonPair> pairs = pairWithCounts(rawButtons);

        hideOriginal(column);

        PageOverlay existing = overlays.get(page);
        if (existing != null && existing.matches(column, rawButtons)) {
            return;
        }
        if (existing != null) existing.clear();
        overlays.put(page, new PageOverlay(page, column, rawButtons, pairs));
    }

    private static void dropPage(FrameLayout page) {
        PageOverlay o = overlays.remove(page);
        if (o == null) return;
        o.clear();
    }

    private static List<ButtonPair> pairWithCounts(List<View> sorted) {
        List<ButtonPair> pairs = new ArrayList<>();
        boolean[] used = new boolean[sorted.size()];
        for (int i = 0; i < sorted.size(); i++) {
            if (used[i]) continue;
            View icon = sorted.get(i);
            View count = null;
            if (i + 1 < sorted.size() && !used[i + 1]) {
                View next = sorted.get(i + 1);
                if (looksLikeCount(next, icon)) {
                    count = next;
                    used[i + 1] = true;
                }
            }
            used[i] = true;
            pairs.add(new ButtonPair(icon, count));
        }
        return pairs;
    }

    private static boolean looksLikeCount(View candidate, View icon) {
        if (candidate instanceof TextView) {
            CharSequence t = ((TextView) candidate).getText();
            if (t != null) {
                String s = t.toString().trim();
                if (!s.isEmpty() && s.length() <= 8 && Character.isDigit(s.charAt(0))) {
                    return true;
                }
            }
        }
        return candidate.getHeight() <= icon.getHeight() * 0.72f;
    }

    private static void collectButtons(View view, List<View> out, int depth) {
        if (out.size() >= MAX_BUTTONS || depth > MAX_DEPTH) return;
        if (depth > 0 && view.getVisibility() != View.VISIBLE && !hiddenViews.containsKey(view)) return;
        if (depth > 0 && (view.isClickable() || view.isLongClickable())) {
            if (view.getWidth() > 0 && view.getHeight() > 0) {
                out.add(view);
            }
            return;
        }
        if (!(view instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) view;
        for (int i = 0; i < g.getChildCount(); i++) {
            collectButtons(g.getChildAt(i), out, depth + 1);
        }
    }

    private static void sortTopToBottom(List<View> views, View ancestor) {
        final Map<View, Float> tops = new IdentityHashMap<>();
        for (View b : views) {
            tops.put(b, topIn(b, ancestor));
        }
        views.sort((a, b) -> Float.compare(tops.get(a), tops.get(b)));
    }

    private static float topIn(View view, View ancestor) {
        float y = 0f;
        View cur = view;
        while (cur != ancestor && cur.getParent() instanceof View) {
            y += cur.getTop() + cur.getTranslationY();
            cur = (View) cur.getParent();
        }
        return y;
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

    private static String viewHint(View v) {
        StringBuilder sb = new StringBuilder();
        appendSelfHint(v, sb);
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            int count = Math.min(g.getChildCount(), 6);
            for (int i = 0; i < count; i++) {
                View child = g.getChildAt(i);
                if (child instanceof TextView || child.getContentDescription() != null) {
                    sb.append(' ');
                    appendSelfHint(child, sb);
                }
            }
        }
        return sb.toString();
    }

    private static void appendSelfHint(View v, StringBuilder sb) {
        CharSequence cd = v.getContentDescription();
        if (cd != null) sb.append(cd.toString().toLowerCase(Locale.US)).append(' ');
        if (v instanceof TextView) {
            CharSequence txt = ((TextView) v).getText();
            if (txt != null) sb.append(txt.toString().toLowerCase(Locale.US)).append(' ');
        }
        appendLithoText(v, sb);
        if (v.getId() != View.NO_ID) {
            try {
                sb.append(v.getResources().getResourceEntryName(v.getId()).toLowerCase(Locale.US));
            } catch (Throwable ignored) {}
        }
    }

    private static void appendLithoText(View v, StringBuilder sb) {
        try {
            if (!lithoChecked && v.getClass().getName().contains("ComponentHost")) {
                lithoChecked = true;
                lithoTextContentMethod = v.getClass().getMethod("getTextContent");
            }
            if (lithoTextContentMethod != null && lithoTextContentMethod.getDeclaringClass().isInstance(v)) {
                Object tc = lithoTextContentMethod.invoke(v);
                if (tc != null) {
                    if (lithoTextItemsMethod == null) {
                        for (java.lang.reflect.Method m : tc.getClass().getMethods()) {
                            if (m.getParameterCount() == 0 && List.class.isAssignableFrom(m.getReturnType())) {
                                lithoTextItemsMethod = m;
                                break;
                            }
                        }
                    }
                    if (lithoTextItemsMethod != null) {
                        Object items = lithoTextItemsMethod.invoke(tc);
                        if (items instanceof List<?>) {
                            for (Object item : (List<?>) items) {
                                if (item != null) {
                                    sb.append(item.toString().toLowerCase(Locale.US)).append(' ');
                                }
                            }
                        }
                    }
                }
            }
        } catch (Throwable ignored) {}
        try {
            android.view.accessibility.AccessibilityNodeInfo info = v.createAccessibilityNodeInfo();
            if (info != null) {
                if (info.getText() != null) {
                    sb.append(info.getText().toString().toLowerCase(Locale.US)).append(' ');
                }
                if (info.getContentDescription() != null) {
                    sb.append(info.getContentDescription().toString().toLowerCase(Locale.US)).append(' ');
                }
                info.recycle();
            }
        } catch (Throwable ignored) {}
    }

    private static ButtonId identify(View button, int index) {
        String hint = viewHint(button);
        if (hint.contains("like") || hint.contains("heart")) return ButtonId.LIKE;
        if (hint.contains("comment")) return ButtonId.COMMENT;
        if (hint.contains("repost") || hint.contains("remix")) return ButtonId.REPOST;
        if (hint.contains("share") || hint.contains("send") || hint.contains("reshare")) return ButtonId.SHARE;
        if (hint.contains("save") || hint.contains("bookmark")) return ButtonId.SAVE;
        if (hint.contains("more") || hint.contains("menu") || hint.contains("option")) return ButtonId.MORE;
        if (hint.contains("audio") || hint.contains("music") || hint.contains("sound")) return ButtonId.AUDIO;
        return ACTION_FALLBACK[Math.min(index, ACTION_FALLBACK.length - 1)];
    }

    private static final class ButtonPair {
        final View icon;
        final View count;

        ButtonPair(View icon, View count) {
            this.icon = icon;
            this.count = count;
        }
    }

    private static float effectiveAlpha(View view, View stopAt) {
        if (view == null) return 0f;
        float a = 1f;
        View cur = view;
        while (cur != stopAt) {
            if (cur != view && !hiddenViews.containsKey(cur) && cur.getVisibility() != View.VISIBLE) {
                return 0f;
            }
            a *= cur.getAlpha();
            ViewParent p = cur.getParent();
            if (!(p instanceof View)) return a;
            cur = (View) p;
        }
        return a;
    }

    private static void hideOriginal(View v) {
        if (v == null) return;
        hiddenViews.put(v, Boolean.TRUE);
        if (v.getVisibility() != View.INVISIBLE) {
            v.setVisibility(View.INVISIBLE);
        }
    }

    private static void restoreOriginal(View v) {
        if (v == null) return;
        if (hiddenViews.remove(v) != null && v.getVisibility() == View.INVISIBLE) {
            v.setVisibility(View.VISIBLE);
        }
    }

    private static final class TopBarOverlay {
        final FrameLayout root;
        final View actionBar;
        final List<StandIn> standIns = new ArrayList<>();
        final List<View> hidden = new ArrayList<>();

        TopBarOverlay(FrameLayout root, View actionBar) {
            this.root = root;
            this.actionBar = actionBar;
            build();
        }

        boolean matches(View bar) {
            return this.actionBar == bar;
        }

        private void build() {
            Context ctx = root.getContext();
            View searchRoot = actionBar != null ? actionBar : root;
            int maxTopY = Math.round(root.getHeight() * 0.18f);

            int camId = resId(ctx, CAMERA_BTN_ID);
            int titleContId = resId(ctx, ACTION_BAR_TITLE_CONTAINER_ID);
            int titleId = resId(ctx, ACTION_BAR_TITLE_ID);

            View createView = camId != 0 ? searchRoot.findViewById(camId) : null;
            View reelsView = titleContId != 0 ? searchRoot.findViewById(titleContId) : null;
            if (reelsView == null && titleId != 0) reelsView = searchRoot.findViewById(titleId);
            View friendsView = null;

            List<View> candidates = new ArrayList<>();
            collectTopCandidates(searchRoot, candidates, 0, maxTopY);
            for (View v : candidates) {
                String hint = viewHint(v);
                if (createView == null && (hint.contains("create") || hint.contains("camera") || hint.contains("new reel"))) {
                    createView = v;
                } else if (reelsView == null && (hint.startsWith("reels") || hint.contains("reels"))) {
                    reelsView = v;
                } else if (friendsView == null && hint.contains("friends")) {
                    friendsView = v;
                }
            }

            bindTopElement(createView, ButtonId.CREATE);
            bindTopElement(reelsView, ButtonId.REELS_HEADING);
            bindTopElement(friendsView, ButtonId.FRIENDS);
        }

        private void collectTopCandidates(View v, List<View> out, int depth, int maxTopY) {
            if (depth > 10 || v instanceof StandIn) return;
            if (v.getVisibility() != View.VISIBLE && !hiddenViews.containsKey(v)) return;
            if (v.getId() != View.NO_ID) {
                try {
                    String name = v.getResources().getResourceEntryName(v.getId());
                    if (PAGER_ID.equals(name)) return;
                } catch (Throwable ignored) {}
            }
            if (actionBar == null && maxTopY > 0) {
                int[] loc = new int[2];
                v.getLocationOnScreen(loc);
                if (loc[1] > maxTopY) return;
            }
            if (depth > 0 && v.getWidth() > 0 && v.getHeight() > 0) {
                if (v instanceof TextView || v.isClickable() || v.getContentDescription() != null) {
                    out.add(v);
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    collectTopCandidates(g.getChildAt(i), out, depth + 1, maxTopY);
                }
            }
        }

        private void bindTopElement(View target, ButtonId id) {
            if (target == null || target.getWidth() <= 0 || target.getHeight() <= 0) return;
            ButtonConfig cfg = ReelsLayoutPrefs.get(root.getContext(), id);
            if (!cfg.customized) return;

            hideOriginal(target);
            hidden.add(target);
            if (!cfg.visible) return;

            StandIn si = new StandIn(root.getContext(), target, null, id);
            standIns.add(si);
            root.addView(si, new FrameLayout.LayoutParams(
                    Math.max(1, target.getWidth()), Math.max(1, target.getHeight())));
        }

        void place() {
            for (View v : hidden) {
                hideOriginal(v);
            }
            int rw = root.getWidth();
            int rh = root.getHeight();
            if (rw <= 0 || rh <= 0) return;
            for (StandIn si : standIns) {
                ButtonConfig cfg = ReelsLayoutPrefs.get(root.getContext(), si.buttonId);
                if (!cfg.visible) {
                    si.setVisibility(View.GONE);
                    continue;
                }
                si.setVisibility(View.VISIBLE);
                int tw = Math.max(1, si.desiredWidth());
                int th = Math.max(1, si.desiredHeight());
                si.setX(rw * cfg.xPct - tw / 2f);
                float topCutoutShift = actionBar != null ? actionBar.getTranslationY() : 0f;
                si.setY(rh * cfg.yPct - th / 2f + topCutoutShift);
                si.setScaleX(cfg.scale);
                si.setScaleY(cfg.scale);
                si.setAlpha(cfg.alpha * effectiveAlpha(si.target, root));
            }
        }

        void clear() {
            for (StandIn si : standIns) root.removeView(si);
            standIns.clear();
            for (View v : hidden) restoreOriginal(v);
            hidden.clear();
        }
    }

    private static final class PageOverlay {
        final FrameLayout page;
        final View column;
        final List<View> rawButtons;
        final List<StandIn> standIns = new ArrayList<>();
        final List<View> hidden = new ArrayList<>();
        final boolean[] bound = new boolean[ButtonId.values().length];
        private long lastScanMs;

        PageOverlay(FrameLayout page, View column, List<View> rawButtons, List<ButtonPair> pairs) {
            this.page = page;
            this.column = column;
            this.rawButtons = new ArrayList<>(rawButtons);

            for (int i = 0; i < pairs.size(); i++) {
                ButtonPair pair = pairs.get(i);
                ButtonId id = identify(pair.icon, i);
                StandIn si = new StandIn(page.getContext(), pair.icon, pair.count, id);
                standIns.add(si);
                bound[id.ordinal()] = true;
                int w = Math.max(1, si.desiredWidth());
                int h = Math.max(1, si.desiredHeight());
                page.addView(si, new FrameLayout.LayoutParams(w, h));
            }
            attachAuthorElements();
            attachExtraElements();
            place();
        }

        private void attachExtraElements() {
            Context ctx = page.getContext();
            for (String idName : ACTIVITY_BUBBLE_IDS) {
                int id = resId(ctx, idName);
                if (id != 0) bindIfCustomized(page.findViewById(id), ButtonId.ACTIVITY_BUBBLES);
            }
            for (String idName : SEARCH_PILL_IDS) {
                int id = resId(ctx, idName);
                if (id != 0) bindIfCustomized(page.findViewById(id), ButtonId.SEARCH_PILL);
            }
            for (String idName : REPLY_BAR_IDS) {
                int id = resId(ctx, idName);
                if (id != 0) bindIfCustomized(page.findViewById(id), ButtonId.REPLY_BAR);
            }
            int sponsoredId = resId(ctx, SPONSORED_ID);
            if (sponsoredId != 0) bindIfCustomized(page.findViewById(sponsoredId), ButtonId.SPONSORED_LABEL);

            for (String idName : FOLLOWED_BY_IDS) {
                int id = resId(ctx, idName);
                if (id != 0 && !bound[ButtonId.FOLLOWED_BY.ordinal()]) {
                    bindIfCustomized(page.findViewById(id), ButtonId.FOLLOWED_BY);
                }
            }

            int maxRowH = Math.round(TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, 44, ctx.getResources().getDisplayMetrics()));
            int minPillW = Math.round(TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, 48, ctx.getResources().getDisplayMetrics()));
            int authorId = resId(ctx, AUTHOR_ID);
            View authorRoot = authorId != 0 ? page.findViewById(authorId) : null;
            float authorTop = authorRoot != null ? topIn(authorRoot, page) : page.getHeight() * 0.72f;

            List<View> extras = new ArrayList<>();
            collectAuthorViews(page, extras, 0);
            // Leaf-first so we bind the exact row/pill rather than an enclosing ComponentHost
            for (int i = extras.size() - 1; i >= 0; i--) {
                View v = extras.get(i);
                if (v == column || isDescendantOf(v, column)) continue;
                String hint = viewHint(v);
                float vTop = topIn(v, page);
                if ((hint.contains("followed by") || hint.contains("mutual") || hint.contains("others you know"))
                        && v.getHeight() <= maxRowH && v.getWidth() < page.getWidth() * 0.90f) {
                    if (!bound[ButtonId.FOLLOWED_BY.ordinal()]) bindIfCustomized(v, ButtonId.FOLLOWED_BY);
                } else if (hint.contains("social_context") || hint.contains("facepile") || hint.contains("liked by")
                        || hint.contains("blend_social") || hint.contains("reaction_bar")) {
                    if (v.getHeight() <= maxRowH * 2) bindIfCustomized(v, ButtonId.ACTIVITY_BUBBLES);
                } else if (!bound[ButtonId.SEARCH_PILL.ordinal()]
                        && v.getHeight() <= maxRowH && v.getWidth() >= minPillW && v.getWidth() < page.getWidth() * 0.85f
                        && (hint.contains("high_intent_discovery") || hint.contains("search_pill")
                        || hint.contains("discovery_header") || hint.contains("search")
                        || hint.contains("related") || hint.contains("query")
                        || (v.isClickable() && vTop > page.getHeight() * 0.45f && vTop < authorTop
                        && (authorRoot == null || !isDescendantOf(v, authorRoot))))) {
                    bindIfCustomized(v, ButtonId.SEARCH_PILL);
                } else if (hint.contains("add a comment") || hint.contains("reply_bar")) {
                    bindIfCustomized(v, ButtonId.REPLY_BAR);
                } else if (hint.equals("sponsored") || hint.contains("sponsored_label")) {
                    bindIfCustomized(v, ButtonId.SPONSORED_LABEL);
                }
            }
        }

        private static boolean isDescendantOf(View child, View ancestor) {
            if (ancestor == null) return false;
            ViewParent p = child.getParent();
            while (p instanceof View) {
                if (p == ancestor) return true;
                p = p.getParent();
            }
            return false;
        }

        private void attachAuthorElements() {
            Context ctx = page.getContext();
            int authorId = resId(ctx, AUTHOR_ID);
            View authorRoot = authorId != 0 ? page.findViewById(authorId) : null;

            int photoId = resId(ctx, PHOTO_ID);
            int nameId = resId(ctx, NAME_ID);
            int captionId = resId(ctx, CAPTION_ID);
            int belowSubId = resId(ctx, BELOW_PFP_SUBTITLE_ID);
            int subId = resId(ctx, SUBTITLE_ID);

            View pfp = photoId != 0 ? page.findViewById(photoId) : null;
            View pfpContainer = avatarWithStoryRing(pfp, authorRoot != null ? authorRoot : page, ctx);
            if (!bound[ButtonId.PFP.ordinal()]) {
                if (bindIfCustomized(pfpContainer, ButtonId.PFP)) {
                    ButtonConfig pfpCfg = ReelsLayoutPrefs.get(ctx, ButtonId.PFP);
                    if (pfpCfg.customized) {
                        if (pfp != null && pfp != pfpContainer) {
                            hideOriginal(pfp);
                            hidden.add(pfp);
                        }
                        hideAvatarSiblings(pfp, pfpContainer, ctx);
                    }
                }
            }

            View nameView = nameId != 0 ? page.findViewById(nameId) : null;
            if (!bound[ButtonId.AUTHOR_NAME.ordinal()]) {
                bindIfCustomized(nameView, ButtonId.AUTHOR_NAME);
            }

            View captionView = captionId != 0 ? page.findViewById(captionId) : null;
            View nameLineView = belowSubId != 0 ? page.findViewById(belowSubId) : null;
            if (nameLineView != null && (nameLineView.getWidth() <= 0 || nameLineView.getHeight() <= 0)) {
                nameLineView = null;
            }
            if (nameLineView == null && subId != 0) {
                View sub = page.findViewById(subId);
                if (sub != null && sub.getWidth() > 0 && sub.getHeight() > 0) nameLineView = sub;
            }

            View followView = null;
            for (String fidName : FOLLOW_IDS) {
                int fid = resId(ctx, fidName);
                if (fid != 0) {
                    followView = page.findViewById(fid);
                    if (followView != null) break;
                }
            }

            if (authorRoot != null) {
                float nameTop = nameView != null ? topIn(nameView, authorRoot) : -1f;
                float nameMidY = nameView != null ? nameTop + nameView.getHeight() / 2f : -1f;
                int followTol = Math.round(TypedValue.applyDimension(
                        TypedValue.COMPLEX_UNIT_DIP, 20, ctx.getResources().getDisplayMetrics()));
                int maxLineH = Math.round(TypedValue.applyDimension(
                        TypedValue.COMPLEX_UNIT_DIP, 32, ctx.getResources().getDisplayMetrics()));
                int lineMinOffset = Math.round(TypedValue.applyDimension(
                        TypedValue.COMPLEX_UNIT_DIP, 4, ctx.getResources().getDisplayMetrics()));

                List<View> all = new ArrayList<>();
                collectAuthorViews(authorRoot, all, 0);
                sortTopToBottom(all, authorRoot);
                for (View v : all) {
                    if (v == authorRoot || v == pfp || v == pfpContainer || v == nameView || v == captionView || v == nameLineView) continue;
                    String hint = viewHint(v);
                    if (followView == null && ((hint.contains("follow") && !hint.contains("followed by"))
                            || (nameMidY >= 0 && v.isClickable() && v.getWidth() < page.getWidth() * 0.45f
                            && Math.abs((topIn(v, authorRoot) + v.getHeight() / 2f) - nameMidY) <= followTol))) {
                        followView = v;
                    } else if (captionView == null && (hint.contains("caption") || hint.contains("description"))) {
                        captionView = v;
                    } else if (nameLineView == null && (hint.contains("audio") || hint.contains("music")
                            || hint.contains("subtitle")
                            || (nameTop >= 0 && topIn(v, authorRoot) > nameTop + lineMinOffset
                            && v.getHeight() <= maxLineH && v.getWidth() < page.getWidth() * 0.85f))) {
                        nameLineView = v;
                    }
                }
            }

            if (!bound[ButtonId.FOLLOW.ordinal()]) bindIfCustomized(followView, ButtonId.FOLLOW);
            if (!bound[ButtonId.NAME_LINE.ordinal()]) bindIfCustomized(nameLineView, ButtonId.NAME_LINE);
            if (!bound[ButtonId.CAPTION.ordinal()]) bindIfCustomized(captionView, ButtonId.CAPTION);
        }

        private void hideAvatarSiblings(View pfp, View pfpContainer, Context ctx) {
            if (pfp == null || !(pfp.getParent() instanceof ViewGroup)) return;
            ViewGroup parent = (ViewGroup) pfp.getParent();
            int maxPx = Math.round(TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, 76, ctx.getResources().getDisplayMetrics()));
            float pCx = pfp.getLeft() + pfp.getWidth() / 2f;
            float pCy = pfp.getTop() + pfp.getHeight() / 2f;
            for (int i = 0; i < parent.getChildCount(); i++) {
                View sib = parent.getChildAt(i);
                if (sib == pfp || sib == pfpContainer) continue;
                if (sib.getWidth() > 0 && sib.getWidth() <= maxPx && sib.getHeight() <= maxPx) {
                    float sCx = sib.getLeft() + sib.getWidth() / 2f;
                    float sCy = sib.getTop() + sib.getHeight() / 2f;
                    if (Math.abs(sCx - pCx) <= maxPx / 2f && Math.abs(sCy - pCy) <= maxPx / 2f) {
                        hideOriginal(sib);
                        hidden.add(sib);
                    }
                }
            }
        }

        private View avatarWithStoryRing(View pfp, View limitRoot, Context ctx) {
            if (pfp == null) return null;
            int maxPx = Math.round(TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, 72, ctx.getResources().getDisplayMetrics()));
            View cur = pfp;
            while (cur.getParent() instanceof View) {
                View parent = (View) cur.getParent();
                if (parent == limitRoot || parent == page) break;
                if (parent.getWidth() > 0 && parent.getWidth() <= maxPx && parent.getHeight() <= maxPx) {
                    cur = parent;
                } else {
                    break;
                }
            }
            return cur;
        }

        private void collectAuthorViews(View v, List<View> out, int depth) {
            if (depth > 18 || v instanceof StandIn || v == column) return;
            if (v.getVisibility() != View.VISIBLE && !hiddenViews.containsKey(v)) return;
            if (depth > 0 && v.getWidth() > 0 && v.getHeight() > 0) {
                if (v instanceof TextView || v.isClickable() || v.getContentDescription() != null
                        || v.getClass().getName().contains("ComponentHost")) {
                    out.add(v);
                }
            }
            if (v instanceof ViewGroup) {
                ViewGroup g = (ViewGroup) v;
                for (int i = 0; i < g.getChildCount(); i++) {
                    collectAuthorViews(g.getChildAt(i), out, depth + 1);
                }
            }
        }

        private boolean bindIfCustomized(View target, ButtonId id) {
            if (target == null || target == page || target.getWidth() <= 0 || target.getHeight() <= 0) return false;
            if (page.getWidth() > 0 && page.getHeight() > 0
                    && target.getWidth() >= page.getWidth() * 0.92f
                    && target.getHeight() >= page.getHeight() * 0.40f) {
                return false;
            }
            if (hidden.contains(target)) return false;
            ButtonConfig cfg = ReelsLayoutPrefs.get(page.getContext(), id);
            if (!cfg.customized) {
                bound[id.ordinal()] = true;
                return false;
            }
            bound[id.ordinal()] = true;
            hideOriginal(target);
            hidden.add(target);
            if (!cfg.visible) return true;

            StandIn si = new StandIn(page.getContext(), target, null, id);
            standIns.add(si);
            page.addView(si, new FrameLayout.LayoutParams(
                    Math.max(1, target.getWidth()), Math.max(1, target.getHeight())));
            return true;
        }

        boolean matches(View col, List<View> btns) {
            if (column != col || rawButtons.size() != btns.size()) return false;
            for (int i = 0; i < rawButtons.size(); i++) {
                if (rawButtons.get(i) != btns.get(i)) return false;
            }
            return true;
        }

        void place() {
            long now = android.os.SystemClock.uptimeMillis();
            if (now - lastScanMs >= 250L) {
                lastScanMs = now;
                attachAuthorElements();
                attachExtraElements();
            }
            hideOriginal(column);
            for (View v : hidden) {
                hideOriginal(v);
            }

            int pw = page.getWidth();
            int ph = page.getHeight();
            if (pw <= 0 || ph <= 0) return;

            float colAlpha = columnAlpha();
            float navShiftY = hiddenTabBarShift(page);
            int edgePad = Math.round(TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, 10, page.getContext().getResources().getDisplayMetrics()));
            int gapPad = Math.round(TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, 6, page.getContext().getResources().getDisplayMetrics()));

            for (StandIn si : standIns) {
                ButtonConfig cfg = ReelsLayoutPrefs.get(page.getContext(), si.buttonId);
                if (!cfg.visible || colAlpha <= 0f || si.target.getVisibility() == View.GONE) {
                    si.setVisibility(View.GONE);
                    continue;
                }
                si.setVisibility(View.VISIBLE);
                int tw = Math.max(1, si.desiredWidth());
                int th = Math.max(1, si.desiredHeight());
                int iconH = Math.max(1, si.target.getHeight());
                ViewGroup.LayoutParams lp = si.getLayoutParams();
                if (lp.width != tw || lp.height != th) {
                    lp.width = tw;
                    lp.height = th;
                    si.setLayoutParams(lp);
                }

                float scale = cfg.scale;
                float shift = cfg.yPct >= 0.40f ? navShiftY : 0f;
                float yPos = Math.min(ph - th - edgePad, ph * cfg.yPct - iconH / 2f + shift);

                if (si.buttonId.isLeftAnchored()) {
                    float leftX = Math.max(edgePad, Math.min(pw - edgePad, pw * cfg.xPct));
                    float maxRight = pw - edgePad;

                    // Shrink if another visible element sits to the right on the same row
                    for (StandIn other : standIns) {
                        if (other == si) continue;
                        ButtonConfig oc = ReelsLayoutPrefs.get(page.getContext(), other.buttonId);
                        if (!oc.visible) continue;
                        int ow = Math.max(1, other.desiredWidth());
                        int oh = Math.max(1, other.desiredHeight());
                        float otherTop = ph * oc.yPct - (oh * oc.scale) / 2f;
                        float otherBot = ph * oc.yPct + (oh * oc.scale) / 2f;
                        float myTop = ph * cfg.yPct - (th * scale) / 2f;
                        float myBot = ph * cfg.yPct + (th * scale) / 2f;
                        if (myBot > otherTop && myTop < otherBot) {
                            float otherLeft = other.buttonId.isLeftAnchored()
                                    ? (pw * oc.xPct)
                                    : (pw * oc.xPct - (ow * oc.scale) / 2f);
                            if (otherLeft > leftX + gapPad) {
                                maxRight = Math.min(maxRight, otherLeft - gapPad);
                            }
                        }
                    }

                    float availW = Math.max(edgePad * 3f, maxRight - leftX);
                    if (tw * scale > availW) {
                        scale = Math.max(0.45f, availW / (float) tw);
                    }
                    si.setPivotX(0f);
                    si.setPivotY(iconH / 2f);
                    si.setX(leftX);
                } else {
                    si.setPivotX(tw / 2f);
                    si.setPivotY(iconH / 2f);
                    si.setX(pw * cfg.xPct - tw / 2f);
                }
                si.setY(yPos);
                si.setScaleX(scale);
                si.setScaleY(scale);
                float targetAlpha = isDescendantOf(si.target, column)
                        ? colAlpha
                        : effectiveAlpha(si.target, page);
                si.setAlpha(cfg.alpha * targetAlpha);
                if (isDirtyTree(si.target, 0) || (si.count != null && isDirtyTree(si.count, 0))) {
                    si.invalidate();
                }
            }
        }

        /**
         * Tracks HushGram's auto-hide tab_bar state (visibility or translationY) so bottom Reels
         * elements glide down smoothly when the navbar hides and return when it reappears.
         */
        private static float hiddenTabBarShift(FrameLayout page) {
            try {
                Context ctx = page.getContext();
                int tabId = resId(ctx, TAB_BAR_ID);
                if (tabId == 0) return 0f;
                View root = page.getRootView();
                View tabBar = root != null ? root.findViewById(tabId) : null;
                if (tabBar == null || tabBar.getHeight() <= 0) return 0f;
                if (tabBar.getVisibility() != View.VISIBLE) {
                    return tabBar.getHeight();
                }
                float ty = tabBar.getTranslationY();
                return ty > 0f ? Math.min(tabBar.getHeight(), ty) : 0f;
            } catch (Throwable ignored) {
                return 0f;
            }
        }

        private float columnAlpha() {
            return effectiveAlpha(column, page);
        }

        private boolean isDirtyTree(View v, int depth) {
            if (v.isDirty()) return true;
            if (depth >= MAX_DEPTH || !(v instanceof ViewGroup)) return false;
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (isDirtyTree(g.getChildAt(i), depth + 1)) return true;
            }
            return false;
        }

        void clear() {
            for (StandIn si : standIns) {
                page.removeView(si);
            }
            standIns.clear();
            for (View v : hidden) {
                restoreOriginal(v);
            }
            hidden.clear();
            restoreOriginal(column);
        }
    }

    @SuppressLint("ViewConstructor")
    private static final class StandIn extends View {
        final View target;
        final View count;
        final ButtonId buttonId;

        StandIn(Context context, View target, View count, ButtonId buttonId) {
            super(context);
            this.target = target;
            this.count = count;
            this.buttonId = buttonId;
            setClickable(true);
            setLongClickable(true);
        }

        int desiredWidth() {
            int w = target.getWidth();
            if (count != null) w = Math.max(w, count.getWidth());
            return w;
        }

        private int countGapPx() {
            int gapDp = ReelsLayoutPrefs.getCountGapDp(getContext());
            return Math.round(TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, gapDp, getResources().getDisplayMetrics()));
        }

        int desiredHeight() {
            int h = target.getHeight();
            if (count != null) {
                h += Math.max(0, count.getHeight() + countGapPx());
            }
            return h;
        }

        @Override
        protected void onDraw(Canvas canvas) {
            int w = getWidth();
            if (target.getWidth() > 0 && target.getHeight() > 0) {
                canvas.save();
                canvas.translate((w - target.getWidth()) / 2f, 0f);
                target.draw(canvas);
                canvas.restore();
            }
            if (count != null && count.getWidth() > 0 && count.getHeight() > 0) {
                canvas.save();
                canvas.translate((w - count.getWidth()) / 2f, Math.max(0, target.getHeight() + countGapPx()));
                count.draw(canvas);
                canvas.restore();
            }
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(MotionEvent event) {
            MotionEvent copy = MotionEvent.obtain(event);
            float sx = target.getWidth() / (float) Math.max(1, getWidth());
            float sy = target.getHeight() / (float) Math.max(1, target.getHeight());
            copy.setLocation(event.getX() * sx, Math.min(event.getY(), target.getHeight()) * sy);
            boolean handled = target.dispatchTouchEvent(copy);
            copy.recycle();
            invalidate();
            return handled || super.onTouchEvent(event);
        }
    }
}
