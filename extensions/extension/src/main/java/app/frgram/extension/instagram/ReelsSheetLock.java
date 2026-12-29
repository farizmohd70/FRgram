package app.frgram.extension.instagram;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.content.res.Resources;
import android.os.Bundle;
import android.view.ActionMode;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.SearchEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.widget.EditText;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.WeakHashMap;

/**
 * Keeps Reels Share, Save, and More bottom sheets scrolling content-only (like Comments)
 * without altering HushGram's sheet height, and leaves Comments and Likes &amp; Plays sheets untouched.
 */
public final class ReelsSheetLock {

    private static final String PREFS_FILE = "frgram_row_fix";
    private static final String KEY_ENABLED = "reels_sheet_lock";
    private static final String PAGER_ID = "clips_viewer_view_pager";
    private static final String HOLDER_ID = "layout_container_bottom_sheet";
    private static final String SHEET_ID = "bottom_sheet_container_view";
    private static final String HANDLE_ID = "bottom_sheet_drag_handle";

    private static volatile boolean installed;
    private static volatile boolean patchInstalled;

    private static final WeakHashMap<Activity, SheetState> states = new WeakHashMap<>();
    private static final int[] LOC = new int[2];

    private static final class SheetState {
        float downY;
        boolean grabbedHandle;
        boolean windowWrapped;
        final List<View> disabledNested = new ArrayList<>();
    }

    private ReelsSheetLock() {}

    public static boolean isPatchInstalled() {
        return patchInstalled;
    }

    public static boolean isEnabled(Context context) {
        try {
            if (context == null) return true;
            return context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .getBoolean(KEY_ENABLED, true);
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static void setEnabled(Context context, boolean enabled) {
        try {
            if (context == null) return;
            context.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .edit().putBoolean(KEY_ENABLED, enabled).apply();
        } catch (Throwable ignored) {}
    }

    public static void install(Context context) {
        patchInstalled = true;
        if (installed || !(context instanceof Application)) return;
        installed = true;
        ((Application) context).registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityCreated(Activity a, Bundle b) {}
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityResumed(Activity a) {
                try {
                    a.getWindow().getDecorView().post(() -> wrapWindowCallback(a));
                } catch (Throwable ignored) {}
            }
            @Override public void onActivityPaused(Activity a) {}
            @Override public void onActivityStopped(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, Bundle b) {}
            @Override public void onActivityDestroyed(Activity a) {
                states.remove(a);
            }
        });
    }

    private static void wrapWindowCallback(final Activity activity) {
        if (activity.isFinishing() || activity.isDestroyed()) return;
        SheetState state = stateOf(activity);
        if (state.windowWrapped) return;
        Window w = activity.getWindow();
        if (w == null || w.getCallback() == null) return;
        final Window.Callback orig = w.getCallback();
        if (orig instanceof TouchSpyCallback) {
            state.windowWrapped = true;
            return;
        }
        w.setCallback(new TouchSpyCallback(activity, orig));
        state.windowWrapped = true;
    }

    private static SheetState stateOf(Activity activity) {
        SheetState s = states.get(activity);
        if (s == null) {
            s = new SheetState();
            states.put(activity, s);
        }
        return s;
    }

    private static void onWindowTouch(Activity activity, MotionEvent ev) {
        if (!isEnabled(activity) || !isReelsShowing(activity)) return;
        SheetState state = stateOf(activity);
        View sheet = findShownSheet(activity);
        if (sheet == null) {
            state.grabbedHandle = false;
            restoreNested(state);
            return;
        }

        View holder = findHolder(activity);
        View scope = holder != null ? holder : sheet;

        // Do not touch Comments or Likes & Plays sheets.
        if (isCommentOrLikesSheet(activity, scope, sheet)) {
            state.grabbedHandle = false;
            restoreNested(state);
            return;
        }

        int action = ev.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            state.downY = ev.getRawY();
            state.grabbedHandle = isTouchOnHandle(activity, holder, sheet, ev.getRawX(), ev.getRawY());
            if (!state.grabbedHandle) {
                disableNested(scope, state);
            } else {
                restoreNested(state);
            }
        } else if (action == MotionEvent.ACTION_MOVE) {
            if (!state.grabbedHandle) {
                boolean swipingUp = ev.getRawY() < state.downY - 6f;
                if (swipingUp) {
                    disableNested(scope, state);
                } else if (ev.getRawY() > state.downY + 12f) {
                    // Allow swiping down at top of list to dismiss the sheet.
                    restoreNested(state);
                }
            }
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            restoreNested(state);
            state.grabbedHandle = false;
        }
    }

    private static boolean isCommentOrLikesSheet(Activity activity, View scope, View sheet) {
        sheet.getLocationOnScreen(LOC);
        float sheetTopY = LOC[1];
        float headerMaxY = sheetTopY + 120f * activity.getResources().getDisplayMetrics().density;
        return matchesCommentOrLikes(scope, activity.getResources(), headerMaxY, 0);
    }

    private static boolean matchesCommentOrLikes(View v, Resources res, float headerMaxY, int depth) {
        if (v == null || depth > 14 || !v.isShown()) return false;
        int id = v.getId();
        if (id != View.NO_ID) {
            try {
                String entry = res.getResourceEntryName(id);
                if (entry != null) {
                    String lower = entry.toLowerCase(Locale.ROOT);
                    if (lower.contains("comment") || lower.contains("liker") || lower.contains("likes_and_plays")) {
                        return true;
                    }
                }
            } catch (Throwable ignored) {}
        }
        if (v instanceof EditText) {
            CharSequence hint = ((EditText) v).getHint();
            if (hint != null && hint.toString().toLowerCase(Locale.ROOT).contains("comment")) {
                return true;
            }
        } else if (v instanceof TextView) {
            CharSequence txt = ((TextView) v).getText();
            if (txt != null && txt.length() > 0 && txt.length() <= 32) {
                v.getLocationOnScreen(LOC);
                if (LOC[1] <= headerMaxY) {
                    String lower = txt.toString().trim().toLowerCase(Locale.ROOT);
                    if (lower.equals("comments") || lower.equals("likes")
                            || lower.equals("likes and plays") || lower.equals("likes & plays")
                            || lower.equals("views and likes") || lower.equals("plays")) {
                        return true;
                    }
                }
            }
        }
        if (v instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) v;
            for (int i = 0; i < g.getChildCount(); i++) {
                if (matchesCommentOrLikes(g.getChildAt(i), res, headerMaxY, depth + 1)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static void disableNested(View root, SheetState state) {
        if (root == null) return;
        try {
            if (root.isNestedScrollingEnabled()) {
                root.setNestedScrollingEnabled(false);
                state.disabledNested.add(root);
            }
        } catch (Throwable ignored) {}
        if (root instanceof ViewGroup) {
            ViewGroup g = (ViewGroup) root;
            for (int i = 0; i < g.getChildCount(); i++) {
                disableNested(g.getChildAt(i), state);
            }
        }
    }

    private static void restoreNested(SheetState state) {
        if (state.disabledNested.isEmpty()) return;
        for (int i = 0; i < state.disabledNested.size(); i++) {
            View v = state.disabledNested.get(i);
            try {
                v.setNestedScrollingEnabled(true);
            } catch (Throwable ignored) {}
        }
        state.disabledNested.clear();
    }

    private static boolean isTouchOnHandle(Activity activity, View holder, View sheet, float rawX, float rawY) {
        int handleId = resId(activity, HANDLE_ID);
        View handle = handleId != 0 && holder != null ? holder.findViewById(handleId) : null;
        if (handle == null && handleId != 0) {
            handle = sheet.findViewById(handleId);
        }
        float density = activity.getResources().getDisplayMetrics().density;
        float slop = 16f * density;
        if (handle != null && handle.isShown() && handle.getWidth() > 0 && handle.getHeight() > 0) {
            handle.getLocationOnScreen(LOC);
            return rawX >= LOC[0] - slop && rawX <= LOC[0] + handle.getWidth() + slop
                    && rawY >= LOC[1] - slop && rawY <= LOC[1] + handle.getHeight() + slop;
        }
        sheet.getLocationOnScreen(LOC);
        float handleBand = 48f * density;
        return rawX >= LOC[0] && rawX <= LOC[0] + sheet.getWidth()
                && rawY >= LOC[1] - handleBand && rawY <= LOC[1] + handleBand;
    }

    private static boolean isReelsShowing(Activity activity) {
        int pagerId = resId(activity, PAGER_ID);
        View pager = pagerId != 0 ? activity.findViewById(pagerId) : null;
        return pager != null && pager.isShown();
    }

    private static View findHolder(Activity activity) {
        int holderId = resId(activity, HOLDER_ID);
        return holderId != 0 ? activity.findViewById(holderId) : null;
    }

    private static View findShownSheet(Activity activity) {
        View holder = findHolder(activity);
        if (holder instanceof ViewGroup && holder.isShown() && ((ViewGroup) holder).getChildCount() > 0) {
            int sheetId = resId(activity, SHEET_ID);
            View sheet = sheetId != 0 ? holder.findViewById(sheetId) : null;
            if (sheet != null && sheet.isShown() && sheet.getHeight() > 0) {
                return sheet;
            }
            View first = ((ViewGroup) holder).getChildAt(0);
            if (first != null && first.isShown() && first.getHeight() > 0) {
                return first;
            }
        }
        int sheetId = resId(activity, SHEET_ID);
        View direct = sheetId != 0 ? activity.findViewById(sheetId) : null;
        return direct != null && direct.isShown() && direct.getHeight() > 0 ? direct : null;
    }

    private static int resId(Context ctx, String name) {
        return ctx.getResources().getIdentifier(name, "id", ctx.getPackageName());
    }

    private static final class TouchSpyCallback implements Window.Callback {
        private final Activity activity;
        private final Window.Callback base;

        TouchSpyCallback(Activity activity, Window.Callback base) {
            this.activity = activity;
            this.base = base;
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            try {
                if (event != null) onWindowTouch(activity, event);
            } catch (Throwable ignored) {}
            return base.dispatchTouchEvent(event);
        }

        @Override public boolean dispatchKeyEvent(KeyEvent e) { return base.dispatchKeyEvent(e); }
        @Override public boolean dispatchKeyShortcutEvent(KeyEvent e) { return base.dispatchKeyShortcutEvent(e); }
        @Override public boolean dispatchTrackballEvent(MotionEvent e) { return base.dispatchTrackballEvent(e); }
        @Override public boolean dispatchGenericMotionEvent(MotionEvent e) { return base.dispatchGenericMotionEvent(e); }
        @Override public boolean dispatchPopulateAccessibilityEvent(AccessibilityEvent e) { return base.dispatchPopulateAccessibilityEvent(e); }
        @Override public View onCreatePanelView(int f) { return base.onCreatePanelView(f); }
        @Override public boolean onCreatePanelMenu(int f, Menu m) { return base.onCreatePanelMenu(f, m); }
        @Override public boolean onPreparePanel(int f, View v, Menu m) { return base.onPreparePanel(f, v, m); }
        @Override public boolean onMenuOpened(int f, Menu m) { return base.onMenuOpened(f, m); }
        @Override public boolean onMenuItemSelected(int f, MenuItem i) { return base.onMenuItemSelected(f, i); }
        @Override public void onWindowAttributesChanged(WindowManager.LayoutParams a) { base.onWindowAttributesChanged(a); }
        @Override public void onContentChanged() { base.onContentChanged(); }
        @Override public void onWindowFocusChanged(boolean h) { base.onWindowFocusChanged(h); }
        @Override public void onAttachedToWindow() { base.onAttachedToWindow(); }
        @Override public void onDetachedFromWindow() { base.onDetachedFromWindow(); }
        @Override public void onPanelClosed(int f, Menu m) { base.onPanelClosed(f, m); }
        @Override public boolean onSearchRequested() { return base.onSearchRequested(); }
        @Override public boolean onSearchRequested(SearchEvent e) { return base.onSearchRequested(e); }
        @Override public ActionMode onWindowStartingActionMode(ActionMode.Callback c) { return base.onWindowStartingActionMode(c); }
        @Override public ActionMode onWindowStartingActionMode(ActionMode.Callback c, int t) { return base.onWindowStartingActionMode(c, t); }
        @Override public void onActionModeStarted(ActionMode m) { base.onActionModeStarted(m); }
        @Override public void onActionModeFinished(ActionMode m) { base.onActionModeFinished(m); }
    }
}
