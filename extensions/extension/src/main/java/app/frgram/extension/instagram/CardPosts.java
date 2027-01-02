package app.frgram.extension.instagram;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Picture;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.HandlerThread;
import android.os.Looper;
import android.os.SystemClock;
import android.util.LruCache;
import android.view.MotionEvent;
import android.view.PixelCopy;
import android.view.SurfaceView;
import android.view.TextureView;
import android.view.ViewConfiguration;
import android.view.Window;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.ImageView;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Draws each feed post as a rounded card. A post is several adjacent list rows, so the card is
 * painted behind them by the list's background and its border by the list's overlay.
 * Rows are found by resource name; if Instagram renames them nothing changes on screen.
 * Row names and the shapes a post takes follow PhotoPosts in HushGram/HushPlus (GPLv3).
 */
public final class CardPosts {

    private static final String PREFS = "frgram_settings";
    private static final String KEY = "card_posts_enabled";

    private static final int OTHER = 0, HEADER = 1, MEDIA = 2, BUTTONS = 3, TEXT = 4;
    private static final int DARK = 0xFF121212;
    private static final int THUMB = 64;
    private static final long FRAME_MS = 100;

    private static volatile boolean installed;
    /** Set when a margin changes, so the frame that still shows the old one can be held back. */
    private static boolean moved;
    private static volatile Boolean enabled;
    private static Context app;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static Handler worker;
    private static final WeakHashMap<Activity, Screen> screens = new WeakHashMap<>();
    private static final LruCache<String, Bitmap> photoCache = new LruCache<>(32);
    private static final Map<String, Integer> ids = new HashMap<>();
    private static final Map<Class<?>, Boolean> scrollers = new HashMap<>();

    private CardPosts() {}

    public static boolean isPatchInstalled() {
        return installed;
    }

    public static boolean isEnabled(Context context) {
        Boolean cached = enabled;
        if (cached != null) return cached;
        Context c = context != null ? context : app;
        if (c == null) return true;
        boolean value = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, true);
        enabled = value;
        return value;
    }

    public static void setEnabled(Context context, boolean value) {
        enabled = value;
        Context c = context != null ? context : app;
        if (c != null) c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, value).apply();
        for (Screen s : new ArrayList<>(screens.values())) s.refresh();
    }

    public static void install(Context context) {
        if (installed || context == null) return;
        Context c = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        if (!(c instanceof Application)) return;
        installed = true;
        app = c;
        ((Application) c).registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity a, Bundle b) {}
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityResumed(Activity a) {
                try {
                    Screen s = screens.get(a);
                    if (s == null) screens.put(a, s = new Screen(a));
                    s.start();
                } catch (Throwable ignored) {}
            }
            @Override public void onActivityPaused(Activity a) {
                Screen s = screens.get(a);
                if (s != null) s.stop();
            }
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            @Override public void onActivityDestroyed(Activity a) {
                Screen s = screens.remove(a);
                if (s != null) s.restoreAll();
            }
        });
    }

    private static int id(String name) {
        Integer cached = ids.get(name);
        if (cached == null) {
            cached = app.getResources().getIdentifier(name, "id", app.getPackageName());
            ids.put(name, cached);
        }
        return cached;
    }

    private static View find(View root, String name) {
        int id = id(name);
        return id == 0 ? null : root.findViewById(id);
    }

    private static boolean shown(View v) {
        return v != null && v.getVisibility() == View.VISIBLE && v.getHeight() > 0;
    }

    private static int classify(View row) {
        if (shown(find(row, "row_feed_profile_header"))) return HEADER;
        if (mediaIn(row) != null) return MEDIA;
        if (find(row, "row_feed_view_group_buttons") != null
                || find(row, "row_feed_view_group_social_ufi_buttons") != null
                || find(row, "row_feed_button_like") != null) return BUTTONS;
        if (isLoading(row)) return OTHER;
        return isTextOnly(row) ? TEXT : OTHER;
    }

    /** Loading / pagination spinner rows at the end of the feed belong outside any card. */
    private static boolean isLoading(View v) {
        if (v == null || v.getVisibility() != View.VISIBLE) return false;
        if (v instanceof android.widget.ProgressBar) return true;
        String cls = v.getClass().getSimpleName();
        if (cls.contains("Progress")
                || (cls.contains("Spinner") && !cls.contains("PageIndicator"))
                || cls.contains("Loading")
                || cls.contains("LoadMore")) {
            return true;
        }
        int viewId = v.getId();
        if (viewId != View.NO_ID) {
            try {
                String name = v.getResources().getResourceEntryName(viewId);
                if (name != null && (name.contains("load_more")
                        || name.contains("loading_indicator")
                        || name.contains("listview_item_loading")
                        || name.contains("spinner")
                        || name.contains("progress_bar")
                        || name.contains("pagination"))) {
                    return true;
                }
            } catch (Throwable ignored) {}
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (isLoading(g.getChildAt(i))) return true;
            }
        }
        return false;
    }

    private static View mediaIn(View row) {
        for (String name : new String[]{"carousel_media_group", "carousel_video_media_group",
                "media_group", "row_feed_photo_imageview"}) {
            View v = find(row, name);
            if (shown(v)) return v;
        }
        // Some video posts are a bare pager with no named media view.
        if (row instanceof ViewGroup && ((ViewGroup) row).getChildCount() > 0) {
            View first = ((ViewGroup) row).getChildAt(0);
            if (shown(first) && first.getClass().getSimpleName().equals("ReboundViewPager")) return first;
        }
        // A tall row with a video surface in it is the post's video, however it is named.
        if (row.getHeight() > row.getWidth() * 3 / 4 && videoSurface(row) != null) return row;
        return null;
    }

    /** Caption, likes and date rows: no big images and no nested pager or list. */
    private static boolean isTextOnly(View v) {
        float density = app.getResources().getDisplayMetrics().density;
        if (v.getVisibility() != View.VISIBLE) return true;
        if (v instanceof android.widget.ProgressBar) return false;
        if (v instanceof ImageView) return v.getHeight() <= 56 * density;
        if (v instanceof TextureView || v instanceof SurfaceView) return false;
        if (isScroller(v)) return false;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (!isTextOnly(g.getChildAt(i))) return false;
            }
        }
        return true;
    }

    /** Lists and pagers, including Instagram's renamed subclasses of them. */
    private static boolean isScroller(View v) {
        Boolean known = scrollers.get(v.getClass());
        if (known != null) return known;
        boolean found = false;
        for (Class<?> c = v.getClass(); c != null && c != ViewGroup.class && c != View.class; c = c.getSuperclass()) {
            String name = c.getName();
            if (name.contains("RecyclerView") || name.contains("ListView") || name.contains("ViewPager")) found = true;
        }
        scrollers.put(v.getClass(), found);
        return found;
    }

    /**
     * What a list row is. Finding that out walks the row's whole tree, far too much work for every frame of a
     * scroll, so it is kept until the row changes size or children, and looked at again only at rest.
     */
    private static final class Kind {
        int type;
        View media;
        View like;
        View dots;
        View header;
        int content;
        int height;
        int children;
        View first;
        long read;

        static Kind read(View row, long now) {
            Kind k = new Kind();
            k.type = classify(row);
            k.media = mediaIn(row);
            if (k.media == null) {
                k.like = find(row, "row_feed_button_like");
                k.content = contentBottom(row);
            }
            if (k.like != null) k.dots = pageDots(row);
            if (k.type == HEADER) k.header = find(row, "row_feed_profile_header");
            k.height = row.getHeight();
            k.children = row instanceof ViewGroup ? ((ViewGroup) row).getChildCount() : 0;
            k.first = k.children > 0 ? ((ViewGroup) row).getChildAt(0) : null;
            k.read = now;
            return k;
        }

        boolean stale(View row, long now, boolean idle) {
            int count = row instanceof ViewGroup ? ((ViewGroup) row).getChildCount() : 0;
            if (height != row.getHeight() || children != count) return true;
            if (count > 0 && first != ((ViewGroup) row).getChildAt(0)) return true;
            if (media != null && !shown(media)) return true;
            return idle && now - read > 500;
        }
    }

    private static boolean isCarousel(View media) {
        int id = media.getId();
        return id != View.NO_ID && (id == id("carousel_media_group") || id == id("carousel_video_media_group"));
    }

    private static View videoSurface(View v) {
        if (v.getVisibility() != View.VISIBLE) return null;
        if ((v instanceof TextureView || v instanceof SurfaceView) && v.getWidth() > 0) {
            Rect r = new Rect();
            return v.getGlobalVisibleRect(r) ? v : null;
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View found = videoSurface(g.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    /**
     * What a row looked like before it joined a card. Room is made with margins, which the list
     * always honours; padding on a row is reset or ignored by Instagram's own views.
     */
    private static final class Saved {
        final Drawable background;
        final Rect clip;
        final ViewOutlineProvider outline;
        final boolean clipToOutline;
        final int width;
        final int padLeft, padTop, padRight, padBottom;
        int[] margins;
        /** How much of the row's top margin is ours, and the margin we last left it with. */
        int added;
        int wrote;

        /**
         * The top margin belongs to others too: HushGram's page dots pill pulls a carousel's buttons up with it,
         * every frame. So ours is added to whatever is there, never written over it.
         */
        int top(View v, int add) {
            int now = margins(v)[1];
            int theirs = added != 0 && now == wrote ? now - added : now;
            added = add;
            wrote = theirs + add;
            return wrote;
        }
        /** Negative room taken back under a post's last line. */
        int trim;
        final List<View> shifted = new ArrayList<>();
        int type;

        Saved(View v) {
            background = v.getBackground();
            clip = v.getClipBounds();
            outline = v.getOutlineProvider();
            clipToOutline = v.getClipToOutline();
            width = v.getLayoutParams() != null ? v.getLayoutParams().width : ViewGroup.LayoutParams.MATCH_PARENT;
            padLeft = v.getPaddingLeft();
            padTop = v.getPaddingTop();
            padRight = v.getPaddingRight();
            padBottom = v.getPaddingBottom();
            margins = margins(v);
        }

        void restore(View v) {
            v.setBackground(background);
            v.setClipBounds(clip);
            v.setClipToOutline(clipToOutline);
            v.setOutlineProvider(outline);
            if (v.getLayoutParams() != null && v.getLayoutParams().width != width) {
                v.getLayoutParams().width = width;
            }
            if (v.getPaddingLeft() != padLeft || v.getPaddingTop() != padTop
                    || v.getPaddingRight() != padRight || v.getPaddingBottom() != padBottom) {
                v.setPadding(padLeft, padTop, padRight, padBottom);
            }
            if (margins != null) setMargins(v, margins[0], top(v, 0), margins[2], margins[3]);
            for (View part : shifted) part.setTranslationX(0);
            shifted.clear();
        }
    }

    private static int[] margins(View v) {
        if (!(v.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) return null;
        ViewGroup.MarginLayoutParams p = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
        return new int[]{p.leftMargin, p.topMargin, p.rightMargin, p.bottomMargin};
    }

    private static void setMargins(View v, int left, int top, int right, int bottom) {
        if (!(v.getLayoutParams() instanceof ViewGroup.MarginLayoutParams)) return;
        ViewGroup.MarginLayoutParams p = (ViewGroup.MarginLayoutParams) v.getLayoutParams();
        if (p.leftMargin == left && p.topMargin == top && p.rightMargin == right && p.bottomMargin == bottom) return;
        p.leftMargin = left;
        p.topMargin = top;
        p.rightMargin = right;
        p.bottomMargin = bottom;
        moved = true;
        v.requestLayout();
    }

    /**
     * Moves the header's picture and name right and its menu left, without a layout pass, so it works on
     * the header Instagram lays over tall videos too.
     */
    private static void insetHeader(View header, int gap, Saved saved) {
        View inside = header;
        while (inside instanceof ViewGroup && ((ViewGroup) inside).getChildCount() == 1
                && ((ViewGroup) ((ViewGroup) inside)).getChildAt(0) instanceof ViewGroup) {
            inside = ((ViewGroup) inside).getChildAt(0);
        }
        if (!(inside instanceof ViewGroup)) return;
        ViewGroup g = (ViewGroup) inside;
        for (int i = 0; i < g.getChildCount(); i++) {
            View part = g.getChildAt(i);
            // A full-width child is a shade or tap area; moving it would uncover an edge.
            if (part.getWidth() == 0 || part.getWidth() >= g.getWidth()) continue;
            float x = part.getLeft() < g.getWidth() / 2 ? gap : -gap;
            if (part.getTranslationX() != x) part.setTranslationX(x);
            if (!saved.shifted.contains(part)) saved.shifted.add(part);
        }
    }

    /** Bottom of the lowest view that draws something within [v]; empty spacers count for nothing. */
    private static int contentBottom(View v) {
        int bottom = 0;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View c = g.getChildAt(i);
                if (!shown(c)) continue;
                int inner = contentBottom(c);
                if (inner > 0) bottom = Math.max(bottom, c.getTop() + (int) c.getTranslationY() + inner);
            }
            if (bottom == 0) {
                // Litho draws its text itself, without child views.
                String name = v.getClass().getName();
                if (name.contains("Litho") || name.contains("ComponentHost")) bottom = v.getHeight();
            }
        } else if (v.getClass() != View.class || v.getBackground() != null) {
            bottom = v.getHeight();
        }
        return Math.min(bottom, v.getHeight());
    }

    private static View pageDots(View v) {
        if (v.getVisibility() != View.VISIBLE) return null;
        if (v.getClass().getSimpleName().contains("PageIndicator")) return v;
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                View found = pageDots(g.getChildAt(i));
                if (found != null) return found;
            }
        }
        return null;
    }

    /** Where [v] starts, measured from the top of the list row that holds it. */
    private static int topIn(View v, View row) {
        int top = 0;
        while (v != row && v.getParent() instanceof View) {
            top += v.getTop() + (int) v.getTranslationY();
            v = (View) v.getParent();
        }
        return top;
    }

    /**
     * The change to a footer's top margin that sets its buttons a fixed distance under the media. Kept apart
     * from {@link Saved}, so a row that is restyled starts at the right height again.
     */
    private static final class Lift {
        int by;
        boolean settled;
        /** The media this was measured under: a recycled row gets another. */
        View media;
    }

    /** Rounds only the top of a video that carries its post's header on it. */
    private static final class TopCorners extends ViewOutlineProvider {
        private final int side;
        private final float radius;

        TopCorners(int side, float radius) {
            this.side = side;
            this.radius = radius;
        }

        @Override public void getOutline(View view, Outline outline) {
            outline.setRoundRect(side, 0, view.getWidth() - side, view.getHeight() + Math.round(radius), radius);
            outline.setAlpha(0f);
        }
    }

    /** Blur of one post. The bitmap on screen eases toward the newest frame, so nothing jumps. */
    private static final class Blur {
        private static final Paint EASE = new Paint(Paint.FILTER_BITMAP_FLAG);
        String key;
        Bitmap bitmap;
        Bitmap target;
        Bitmap shot;
        long sampled;
        int steps;
        boolean busy;
        /** A still picture that came out the same twice needs no more copies for a while. */
        boolean settled;

        void key(String newKey) {
            key = newKey;
            sampled = 0;
            settled = false;
            Bitmap cached = photoCache.get(newKey);
            if (cached != null) aim(cached);
        }

        void aim(Bitmap next) {
            if (bitmap == null) {
                bitmap = next.copy(Bitmap.Config.ARGB_8888, true);
                target = next;
                steps = 0;
            } else if (target == null || !next.sameAs(target)) {
                target = next;
                steps = 4;
            }
        }

        /** One step of the crossfade; false when there was nothing to do. */
        boolean ease() {
            if (steps <= 0 || target == null || bitmap == null) return false;
            steps--;
            EASE.setAlpha(steps == 0 ? 255 : 110);
            new Canvas(bitmap).drawBitmap(target, null, new Rect(0, 0, bitmap.getWidth(), bitmap.getHeight()), EASE);
            return true;
        }
    }

    private static final class Card {
        final RectF bounds = new RectF();
        Blur blur;
        View media;
    }

    private static final class ListState {
        final ViewGroup list;
        final Drawable originalBackground;
        final List<Card> cards = new ArrayList<>();
        final CardDrawable fill;
        final CardDrawable border;
        String geometry = "";

        ListState(ViewGroup list) {
            this.list = list;
            originalBackground = list.getBackground();
            float d = list.getResources().getDisplayMetrics().density;
            fill = new CardDrawable(cards, 16 * d, false);
            border = new CardDrawable(cards, 16 * d, true);
            list.setBackground(fill);
            list.getOverlay().add(border);
        }

        void remove() {
            list.setBackground(originalBackground);
            list.getOverlay().remove(border);
        }
    }

    private static final class CardDrawable extends Drawable {
        private final List<Card> cards;
        private final float radius;
        private final boolean border;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        private final Path path = new Path();
        private final Rect source = new Rect();
        /** Half black, mixed in as the picture is drawn. */
        private static final ColorFilter SHADE = new PorterDuffColorFilter(0x80000000, PorterDuff.Mode.SRC_ATOP);

        CardDrawable(List<Card> cards, float radius, boolean border) {
            this.cards = cards;
            this.radius = radius;
            this.border = border;
        }

        @Override public void draw(Canvas canvas) {
            if (!border) canvas.drawColor(0xFF000000);
            for (Card card : cards) {
                RectF b = card.bounds;
                if (border) {
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setStrokeWidth(1);
                    paint.setColor(0x2EFFFFFF);
                    canvas.drawRoundRect(b.left + .5f, b.top + .5f, b.right - .5f, b.bottom - .5f, radius, radius, paint);
                    continue;
                }
                path.reset();
                path.addRoundRect(b, radius, radius, Path.Direction.CW);
                int save = canvas.save();
                canvas.clipPath(path);
                Bitmap bitmap = card.blur == null ? null : card.blur.bitmap;
                if (bitmap == null) {
                    canvas.drawColor(DARK);
                } else {
                    // Center-crop the thumbnail over the whole card, then 50% black.
                    float scale = Math.max(b.width() / bitmap.getWidth(), b.height() / bitmap.getHeight());
                    int w = Math.max(1, Math.round(b.width() / scale));
                    int h = Math.max(1, Math.round(b.height() / scale));
                    int x = (bitmap.getWidth() - w) / 2;
                    int y = (bitmap.getHeight() - h) / 2;
                    source.set(x, y, x + w, y + h);
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(0xFF000000);
                    paint.setColorFilter(SHADE);
                    canvas.drawBitmap(bitmap, source, b, paint);
                    paint.setColorFilter(null);
                }
                canvas.restoreToCount(save);
            }
        }

        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter filter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class Screen implements ViewTreeObserver.OnPreDrawListener, Runnable {
        private final Activity activity;
        private final WeakHashMap<ViewGroup, ListState> lists = new WeakHashMap<>();
        private final WeakHashMap<View, Saved> rows = new WeakHashMap<>();
        private final WeakHashMap<View, Blur> blurs = new WeakHashMap<>();
        private final WeakHashMap<View, Kind> kinds = new WeakHashMap<>();
        private final Set<View> seen = new HashSet<>();
        private boolean running;
        private boolean easing;
        private final WeakHashMap<View, Lift> lifts = new WeakHashMap<>();
        private boolean skipped;
        private long lastScroll;
        private final ViewTreeObserver.OnScrollChangedListener scrolled = () -> lastScroll = SystemClock.uptimeMillis();
        private View dragged;
        private boolean vertical;
        private float downX;
        private float downY;
        private boolean watchingTouch;
        private long nextScan;

        Screen(Activity activity) {
            this.activity = activity;
        }

        void start() {
            if (running) return;
            running = true;
            View root = activity.getWindow().getDecorView();
            root.getViewTreeObserver().addOnPreDrawListener(this);
            root.getViewTreeObserver().addOnScrollChangedListener(scrolled);
            watchTouch();
            root.invalidate();
            MAIN.postDelayed(this, FRAME_MS);
        }

        void stop() {
            running = false;
            MAIN.removeCallbacks(this);
            View root = activity.getWindow().getDecorView();
            root.getViewTreeObserver().removeOnPreDrawListener(this);
            root.getViewTreeObserver().removeOnScrollChangedListener(scrolled);
        }

        private void watchTouch() {
            if (watchingTouch) return;
            Window window = activity.getWindow();
            Window.Callback original = window.getCallback();
            if (original == null) return;
            watchingTouch = true;
            window.setCallback((Window.Callback) Proxy.newProxyInstance(Window.Callback.class.getClassLoader(),
                    new Class<?>[]{Window.Callback.class}, (proxy, method, args) -> {
                        if (method.getName().equals("dispatchTouchEvent")) {
                            try {
                                touched((MotionEvent) args[0]);
                            } catch (Throwable ignored) {}
                        }
                        try {
                            return method.invoke(original, args);
                        } catch (InvocationTargetException e) {
                            throw e.getCause();
                        }
                    }));
        }

        /**
         * A carousel can hold on to a drag that is really a scroll: the feed stops moving and the long press
         * preview opens. Once a drag on post media is clearly vertical, the feed is let take it.
         */
        private void touched(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                dragged = null;
                vertical = false;
                if (!running || !active()) return;
                downX = event.getX();
                downY = event.getY();
                Rect visible = new Rect();
                for (ListState state : lists.values()) {
                    if (!state.list.isShown()) continue;
                    for (Card card : state.cards) {
                        if (card.media != null && card.media.getGlobalVisibleRect(visible)
                                && visible.contains((int) downX, (int) downY)) {
                            dragged = card.media;
                        }
                    }
                }
                return;
            }
            if (dragged == null) return;
            if (action != MotionEvent.ACTION_MOVE || event.getPointerCount() > 1) {
                dragged = null;
                return;
            }
            if (!vertical) {
                float dx = Math.abs(event.getX() - downX);
                float dy = Math.abs(event.getY() - downY);
                int slop = ViewConfiguration.get(activity).getScaledTouchSlop();
                if (dy > slop && dy > dx) {
                    vertical = true;
                } else if (dx > slop) {
                    dragged = null;
                    return;
                } else {
                    return;
                }
            }
            ViewParent parent = dragged.getParent();
            if (parent != null) parent.requestDisallowInterceptTouchEvent(false);
            dragged.cancelLongPress();
        }

        void refresh() {
            if (!isEnabled(activity)) restoreAll();
            nextScan = 0;
            activity.getWindow().getDecorView().invalidate();
        }

        void restoreAll() {
            for (Map.Entry<View, Saved> e : new ArrayList<>(rows.entrySet())) e.getValue().restore(e.getKey());
            for (ListState state : new ArrayList<>(lists.values())) state.remove();
            rows.clear();
            lifts.clear();
            lists.clear();
            blurs.clear();
            kinds.clear();
        }

        private boolean active() {
            int night = activity.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            return isEnabled(activity) && night == Configuration.UI_MODE_NIGHT_YES;
        }

        @Override public boolean onPreDraw() {
            try {
                if (!active()) {
                    if (!lists.isEmpty()) restoreAll();
                    return true;
                }
                long now = SystemClock.uptimeMillis();
                // Looking for new lists walks the whole window: not in the middle of a scroll.
                if (now >= nextScan && (lists.isEmpty() || now - lastScroll > 200)) {
                    nextScan = now + 300;
                    scan(activity.getWindow().getDecorView());
                }
                moved = false;
                Set<View> media = new HashSet<>();
                seen.clear();
                for (ListState state : new ArrayList<>(lists.values())) {
                    if (!state.list.isAttachedToWindow()) {
                        state.remove();
                        lists.remove(state.list);
                        continue;
                    }
                    update(state);
                    for (Card card : state.cards) {
                        if (card.media != null) media.add(card.media);
                    }
                }
                // A media view that left the screen may come back showing another post.
                blurs.keySet().retainAll(media);
                // A row that left the screen is read afresh when it returns, as it may hold another post.
                kinds.keySet().retainAll(seen);
                // At rest, don't show a row at the wrong height for a frame. Never while scrolling, and never
                // two frames running: holding frames back is what made scrolling stick.
                skipped = moved && !skipped && now - lastScroll > 200;
                return !skipped;
            } catch (Throwable t) {
                return true;
            }
        }

        private void scan(View v) {
            if (!(v instanceof ViewGroup) || v.getVisibility() != View.VISIBLE) return;
            ViewGroup g = (ViewGroup) v;
            if (lists.containsKey(g)) return;
            if (isScroller(g)) {
                for (int i = 0; i < g.getChildCount(); i++) {
                    View row = g.getChildAt(i);
                    if (isPostRow(row) && !inReels(g)) {
                        lists.put(g, new ListState(g));
                        return;
                    }
                }
            }
            for (int i = 0; i < g.getChildCount(); i++) scan(g.getChildAt(i));
        }

        /**
         * True when [row] is one row of a post. A tab pager or wrapper also has a header somewhere inside
         * its child, but with another list in between; taking it would put the whole feed in one card.
         */
        private boolean isPostRow(View row) {
            View header = find(row, "row_feed_profile_header");
            if (!shown(header)) return false;
            for (View v = header; ; v = (View) v.getParent()) {
                if (isScroller(v)) return false;
                if (v == row) return true;
                if (!(v.getParent() instanceof View)) return false;
            }
        }

        private boolean inReels(View v) {
            int pager = id("clips_viewer_view_pager");
            for (Object p = v; p instanceof View; p = ((View) p).getParent()) {
                if (pager != 0 && ((View) p).getId() == pager) return true;
            }
            return false;
        }

        private void update(ListState state) {
            ViewGroup list = state.list;
            float d = list.getResources().getDisplayMetrics().density;
            int gap = Math.round(7 * d);
            List<View> children = new ArrayList<>();
            for (int i = 0; i < list.getChildCount(); i++) {
                View c = list.getChildAt(i);
                if (c.getVisibility() == View.VISIBLE && c.getHeight() > 0) children.add(c);
            }
            children.sort((a, b) -> Float.compare(a.getY(), b.getY()));

            state.cards.clear();
            Card card = null;
            View above = null;
            View aboveRow = null;
            float lowest = 0;
            long now = SystemClock.uptimeMillis();
            boolean idle = now - lastScroll > 200;
            boolean sawButtons = false;
            boolean fromHeader = false;
            for (int i = 0; i < children.size(); i++) {
                View row = children.get(i);
                Kind kind = kinds.get(row);
                if (kind == null || kind.stale(row, now, idle)) kinds.put(row, kind = Kind.read(row, now));
                seen.add(row);
                int type = kind.type;
                boolean member;
                // Media never follows the buttons within one post, so this is the next one.
                if (type == MEDIA && sawButtons) card = null;
                if (type == HEADER) {
                    card = null;
                    member = true;
                } else if (card != null) {
                    member = type != OTHER || (fromHeader && !sawButtons);
                } else {
                    // Header scrolled away, or a post without one: only clear post rows start a card.
                    member = type == MEDIA || (i == 0 && (type == BUTTONS || type == TEXT));
                }

                Saved saved = rows.get(row);
                if (!member) {
                    if (saved != null) {
                        saved.restore(row);
                        rows.remove(row);
                    }
                    card = null;
                    continue;
                }
                if (saved != null && saved.type != type) {
                    saved.restore(row);
                    saved = null;
                }
                if (saved == null) {
                    saved = new Saved(row);
                    saved.type = type;
                    rows.put(row, saved);
                }
                if (row.getBackground() != null) row.setBackground(null);

                View media = kind.media;
                boolean laidOut = !row.isLayoutRequested();
                if (media != null) {
                    above = media;
                    aboveRow = row;
                    lowest = 0;
                } else if (type == HEADER) {
                    above = null;
                    lowest = 0;
                } else {
                    int content = kind.content;
                    if (content > 0) lowest = Math.max(lowest, row.getY() + content);
                }
                if (saved.margins != null) {
                    View like = kind.like;
                    Lift lift = lifts.get(row);
                    if (media == null && shown(like)) {
                        if (lift == null) lifts.put(row, lift = new Lift());
                        // Instagram already spaces a carousel's buttons; moving them opened gaps or put them on it.
                        boolean carousel = (shown(kind.dots) && kind.dots.getWidth() > 0)
                                || (above != null && isCarousel(above));
                        if (above != null && lift.media != above) {
                            lift.media = above;
                            lift.settled = false;
                        }
                        if (carousel) {
                            lift.by = 0;
                        } else if (above != null && laidOut && (idle || !lift.settled)) {
                            // Any other post stays as Instagram laid it out, unless its buttons are on the media.
                            float mediaBottom = aboveRow.getY() + topIn(above, aboveRow) + above.getHeight();
                            float centre = row.getY() + topIn(like, row) + like.getHeight() / 2f;
                            int applied = margins(row)[1] == saved.wrote ? saved.added : 0;
                            float natural = centre - mediaBottom - applied;
                            lift.by = natural < 12 * d ? Math.min(Math.round(40 * d), Math.round(22 * d - natural)) : 0;
                        }
                        lift.settled |= above != null;
                    } else if (lift != null) {
                        lifts.remove(row);
                        lift = null;
                    }
                    View next = i + 1 < children.size() ? children.get(i + 1) : null;
                    if (media == null && type != HEADER && above != null && next != null && laidOut) {
                        // Only the post's last row gives back the room under its last line.
                        int spare = Math.round(row.getY() + row.getHeight() - lowest - 12 * d);
                        Kind after = kinds.get(next);
                        if (after == null) kinds.put(next, after = Kind.read(next, now));
                        saved.trim = lowest > 0 && after.type == HEADER
                                ? -Math.max(0, Math.min(spare, row.getHeight())) : 0;
                    }
                    // Media keeps its size, so only other rows are inset; the header is shifted instead.
                    // A post's first row also leaves the black gap above it.
                    // TEXT rows (captions/comments) get an explicit width + right inset so
                    // RecyclerView / Litho / RTL captions wrap cleanly inside the save button
                    // instead of overflowing past it or clipping off the card edge.
                    int side = media == null && type != HEADER ? gap : 0;
                    int rightExtra = 0;
                    if (media == null && type == TEXT) {
                        rightExtra = Math.round(14 * d);
                    }
                    int left = saved.margins[0] + side;
                    int right = saved.margins[2] + side + rightExtra;
                    int topMargin = saved.top(row, (type == HEADER ? gap : 0) + (lift == null ? 0 : lift.by));
                    setMargins(row, left, topMargin, right, saved.margins[3] + saved.trim);
                    if (media == null && type == TEXT && list.getWidth() > 0) {
                        ViewGroup.LayoutParams lp = row.getLayoutParams();
                        int targetWidth = Math.max(0, list.getWidth() - left - right);
                        if (lp != null && lp.width != targetWidth) {
                            lp.width = targetWidth;
                            moved = true;
                            row.requestLayout();
                        }
                        int targetPadRight = Math.max(saved.padRight, Math.round(12 * d));
                        if (row.getPaddingRight() != targetPadRight) {
                            row.setPadding(saved.padLeft, saved.padTop, targetPadRight, saved.padBottom);
                        }
                    }
                }
                if (type == HEADER) {
                    View header = kind.header;
                    if (header != null) insetHeader(header, gap, saved);
                }
                if (media == null) {
                    if (row.getClipBounds() != null) row.setClipBounds(null);
                } else if (type == HEADER) {
                    // Header on the video: round the video's top corners.
                    if (!(row.getOutlineProvider() instanceof TopCorners)) {
                        row.setOutlineProvider(new TopCorners(gap, 16 * d));
                        row.setClipToOutline(true);
                    }
                } else {
                    row.setClipBounds(new Rect(gap, 0, row.getWidth() - gap, row.getHeight()));
                }

                float top = row.getY();
                float bottom = row.getY() + row.getHeight() + saved.trim;

                if (card == null) {
                    card = new Card();
                    sawButtons = false;
                    fromHeader = type == HEADER;
                    // A post whose header is above the screen keeps its top edge off screen.
                    float start = type == HEADER || i > 0 ? top : top - 100 * d;
                    card.bounds.set(gap, start, list.getWidth() - gap, bottom);
                    state.cards.add(card);
                }
                card.bounds.bottom = Math.max(card.bounds.bottom, bottom);
                if (media != null && card.media == null) {
                    card.media = media;
                    card.blur = blurs.get(media);
                    if (card.blur == null) blurs.put(media, card.blur = new Blur());
                    CharSequence description = media.getContentDescription();
                    if (description == null) {
                        View photo = find(media, "row_feed_photo_imageview");
                        if (photo != null) description = photo.getContentDescription();
                    }
                    String key = description == null ? null : description.toString();
                    if (key != null && !key.equals(card.blur.key)) card.blur.key(key);
                }
                sawButtons |= type == BUTTONS;
            }
            // The last post continues below the screen.
            if (card != null && !children.isEmpty()
                    && children.get(children.size() - 1).getY() + children.get(children.size() - 1).getHeight() >= list.getHeight()) {
                card.bounds.bottom += 100 * d;
            }

            StringBuilder geometry = new StringBuilder();
            for (Card c : state.cards) {
                geometry.append(c.bounds.top).append(':').append(c.bounds.bottom).append(':')
                        .append(c.blur == null ? 0 : System.identityHashCode(c.blur.bitmap)).append(';');
            }
            if (!geometry.toString().equals(state.geometry)) {
                state.geometry = geometry.toString();
                state.fill.setBounds(0, 0, list.getWidth(), list.getHeight());
                state.border.setBounds(0, 0, list.getWidth(), list.getHeight());
                state.fill.invalidateSelf();
                state.border.invalidateSelf();
            }
        }

        /**
         * The playing video is sampled at about 10 fps at rest; a still picture until two copies match. While
         * the feed scrolls, only a card that has no blur at all yet is given one.
         */
        @Override public void run() {
            if (!running) return;
            MAIN.postDelayed(this, FRAME_MS);
            try {
                if (!active() || !activity.hasWindowFocus()) return;
                long now = SystemClock.uptimeMillis();
                boolean idle = now - lastScroll > 200;
                Card video = null;
                Card still = null;
                int videoArea = 0;
                Rect visible = new Rect();
                for (ListState state : lists.values()) {
                    if (!state.list.isShown()) continue;
                    for (Card card : state.cards) {
                        if (card.media == null || !card.media.isShown() || !card.media.getGlobalVisibleRect(visible)) continue;
                        Blur blur = card.blur;
                        if (blur.bitmap == null) {
                            if (still == null && now - blur.sampled >= 200) still = card;
                            continue;
                        }
                        if (!idle) continue;
                        int area = visible.width() * visible.height();
                        if (videoSurface(card.media) != null) {
                            // Paused or not started: the same picture again and again.
                            if (blur.settled && now - blur.sampled < 500) continue;
                            if (area > videoArea) {
                                video = card;
                                videoArea = area;
                            }
                            continue;
                        }
                        // A carousel may have moved to another slide, so it is looked at more often.
                        long wait = isCarousel(card.media) ? 400 : blur.settled ? 2000 : 300;
                        if (now - blur.sampled >= wait && (still == null || blur.sampled < still.blur.sampled)) still = card;
                    }
                }
                // One picture a tick at most, and one video frame: the main thread has little to do.
                if (still != null) capture(still);
                if (video != null && video != still) capture(video);
            } catch (Throwable ignored) {}
        }

        private void ease() {
            if (easing) return;
            easing = true;
            MAIN.post(new Runnable() {
                @Override public void run() {
                    boolean more = false;
                    for (ListState state : lists.values()) {
                        boolean changed = false;
                        for (Card card : state.cards) {
                            if (card.blur != null) changed |= card.blur.ease();
                        }
                        if (changed) {
                            state.fill.invalidateSelf();
                            state.list.invalidate();
                            more = true;
                        }
                    }
                    easing = more && running;
                    if (easing) MAIN.postDelayed(this, 32);
                }
            });
        }

        /**
         * Takes a tiny copy of the media itself, not of the screen: reading the window back stalls the frame
         * being drawn. A video gives its own frame; anything else is drawn again into a recording, which the
         * worker turns into pixels.
         */
        private void capture(Card card) {
            Blur blur = card.blur;
            View media = card.media;
            if (blur.busy || media.getWidth() == 0 || media.getHeight() == 0) return;
            int width = THUMB;
            int height = Math.max(1, Math.min(THUMB * 3, THUMB * media.getHeight() / media.getWidth()));
            blur.busy = true;
            blur.sampled = SystemClock.uptimeMillis();
            String key = blur.key;
            try {
                View surface = videoSurface(media);
                boolean idle = SystemClock.uptimeMillis() - lastScroll > 200;
                if (!idle) surface = null;
                if (surface instanceof TextureView && ((TextureView) surface).isAvailable()) {
                    Bitmap frame = ((TextureView) surface).getBitmap(shot(blur, width, height));
                    // Before its first frame a video shows its cover, which is drawn like a photo.
                    if (!black(frame)) {
                        worker().post(() -> finish(blur, key, frame));
                        return;
                    }
                } else if (surface instanceof SurfaceView) {
                    Bitmap frame = shot(blur, width, height);
                    PixelCopy.request((SurfaceView) surface, frame,
                            result -> finish(blur, key, result == PixelCopy.SUCCESS ? frame : null), worker());
                    return;
                }
                Picture picture = new Picture();
                Canvas canvas = picture.beginRecording(width, height);
                canvas.scale(width / (float) media.getWidth(), height / (float) media.getHeight());
                // Drawn directly, a view doesn't apply its own scroll, which is how a pager shows its slide.
                canvas.translate(-media.getScrollX(), -media.getScrollY());
                media.draw(canvas);
                picture.endRecording();
                worker().post(() -> {
                    Bitmap drawn = null;
                    try {
                        drawn = Bitmap.createBitmap(picture, width, height, Bitmap.Config.HARDWARE)
                                .copy(Bitmap.Config.ARGB_8888, false);
                    } catch (Throwable ignored) {}
                    finish(blur, key, drawn);
                });
            } catch (Throwable t) {
                blur.busy = false;
            }
        }

        private Bitmap shot(Blur blur, int width, int height) {
            if (blur.shot == null || blur.shot.getWidth() != width || blur.shot.getHeight() != height) {
                blur.shot = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
            }
            return blur.shot;
        }

        /** On the worker: blurs the copy and hands it to the card. */
        private void finish(Blur blur, String key, Bitmap copy) {
            Bitmap out = null;
            try {
                if (copy != null && !black(copy)) {
                    out = copy.copy(Bitmap.Config.ARGB_8888, true);
                    blur(out);
                }
            } catch (Throwable t) {
                out = null;
            }
            Bitmap ready = out;
            MAIN.post(() -> {
                blur.busy = false;
                if (ready == null || (key != null && !key.equals(blur.key))) return;
                boolean first = blur.bitmap == null;
                blur.settled = blur.target != null && ready.sameAs(blur.target);
                if (blur.settled) return;
                blur.aim(ready);
                if (key != null) photoCache.put(key, ready);
                if (first) {
                    for (ListState state : lists.values()) {
                        state.fill.invalidateSelf();
                        state.list.invalidate();
                    }
                }
                ease();
            });
        }
    }

    /** A video that hasn't drawn yet copies as plain black. */
    private static boolean black(Bitmap bitmap) {
        for (int y = 0; y < bitmap.getHeight(); y += 4) {
            for (int x = 0; x < bitmap.getWidth(); x += 4) {
                int c = bitmap.getPixel(x, y);
                if (((c >> 16) & 0xFF) > 8 || ((c >> 8) & 0xFF) > 8 || (c & 0xFF) > 8) return false;
            }
        }
        return true;
    }

    private static Handler worker() {
        if (worker == null) {
            HandlerThread thread = new HandlerThread("frgram-card-blur");
            thread.start();
            worker = new Handler(thread.getLooper());
        }
        return worker;
    }

    /** Two box-blur passes; radius 2 on a 64px thumbnail is roughly 15dp on screen. */
    private static void blur(Bitmap bitmap) {
        int w = bitmap.getWidth(), h = bitmap.getHeight();
        int[] in = new int[w * h];
        int[] out = new int[w * h];
        bitmap.getPixels(in, 0, w, 0, 0, w, h);
        for (int pass = 0; pass < 2; pass++) {
            box(in, out, w, h, 1, w);
            box(out, in, h, w, w, 1);
        }
        bitmap.setPixels(in, 0, w, 0, 0, w, h);
    }

    private static void box(int[] in, int[] out, int length, int lines, int step, int lineStep) {
        int radius = 2;
        for (int line = 0; line < lines; line++) {
            for (int i = 0; i < length; i++) {
                int r = 0, g = 0, b = 0;
                for (int k = -radius; k <= radius; k++) {
                    int c = in[line * lineStep + Math.max(0, Math.min(length - 1, i + k)) * step];
                    r += (c >> 16) & 0xFF;
                    g += (c >> 8) & 0xFF;
                    b += c & 0xFF;
                }
                int n = 2 * radius + 1;
                out[line * lineStep + i * step] = 0xFF000000 | (r / n << 16) | (g / n << 8) | (b / n);
            }
        }
    }
}
