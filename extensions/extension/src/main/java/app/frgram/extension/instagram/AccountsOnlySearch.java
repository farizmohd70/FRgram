package app.frgram.extension.instagram;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Transforms Instagram account super-keyword rows in Search into direct account-style rows:
 * moves the linked account avatar from the right to the left (replacing the magnifying glass),
 * hides the right-side avatar container, and redirects tapping the row to open the profile
 * directly via Instagram's own avatar click listener. Plain keyword rows are left untouched.
 */
public final class AccountsOnlySearch {

    private static final String PREFS_FILE = "frgram_row_fix";
    private static final String KEY_ENABLED = "accounts_only_search";

    private static volatile boolean patchInstalled;
    private static volatile Context appContext;

    private static final Map<View, RecycledState> transformedRows =
            Collections.synchronizedMap(new WeakHashMap<>());

    private static final class RecycledState {
        final View avatarFrame;
        final ViewGroup origParent;
        final int origIndex;
        final ViewGroup.LayoutParams origParams;
        final View leftIcon;
        final int origLeftIconVisibility;
        final View leftBadge;
        final int origLeftBadgeVisibility;

        RecycledState(View avatarFrame, ViewGroup origParent, int origIndex,
                      ViewGroup.LayoutParams origParams, View leftIcon, int origLeftIconVisibility,
                      View leftBadge, int origLeftBadgeVisibility) {
            this.avatarFrame = avatarFrame;
            this.origParent = origParent;
            this.origIndex = origIndex;
            this.origParams = origParams;
            this.leftIcon = leftIcon;
            this.origLeftIconVisibility = origLeftIconVisibility;
            this.leftBadge = leftBadge;
            this.origLeftBadgeVisibility = origLeftBadgeVisibility;
        }
    }

    private AccountsOnlySearch() {}

    public static void install(Context context) {
        patchInstalled = true;
        if (context != null && appContext == null) {
            appContext = context.getApplicationContext();
        }
    }

    public static boolean isPatchInstalled() {
        return patchInstalled;
    }

    public static boolean isEnabled(Context context) {
        try {
            Context ctx = context != null ? context : appContext;
            if (ctx == null) return true;
            return ctx.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .getBoolean(KEY_ENABLED, true);
        } catch (Throwable ignored) {
            return true;
        }
    }

    public static void setEnabled(Context context, boolean enabled) {
        try {
            Context ctx = context != null ? context : appContext;
            if (ctx == null) return;
            ctx.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE)
                    .edit().putBoolean(KEY_ENABLED, enabled).apply();
        } catch (Throwable ignored) {}
    }

    /** Filled in by AccountsOnlySearchPatch: reads state.isSuperKeyword (LX/0SUu.A0K). */
    public static boolean isSuperKeywordState(Object state) {
        return false;
    }

    /** Filled in by AccountsOnlySearchPatch: reads holder.A00 (row root View). */
    public static View getRowView(Object holder) {
        return null;
    }

    /** Filled in by AccountsOnlySearchPatch: reads holder.A0B (left CircularImageView). */
    public static View getLeftIconView(Object holder) {
        return null;
    }

    /** Filled in by AccountsOnlySearchPatch: reads holder.A04 (right avatar FrameLayout). */
    public static View getAvatarFrameView(Object holder) {
        return null;
    }

    /** Filled in by AccountsOnlySearchPatch: reads holder.A05 (optional left sparkle badge). */
    public static View getLeftBadgeView(Object holder) {
        return null;
    }

    private static void restoreRow(View row) {
        if (row == null) return;
        RecycledState state = transformedRows.remove(row);
        if (state == null) return;
        try {
            View avatar = state.avatarFrame;
            if (avatar.getParent() instanceof ViewGroup) {
                ((ViewGroup) avatar.getParent()).removeView(avatar);
            }
            if (state.origParent != null && avatar.getParent() == null) {
                int insertAt = Math.min(Math.max(0, state.origIndex), state.origParent.getChildCount());
                if (state.origParams != null) {
                    state.origParent.addView(avatar, insertAt, state.origParams);
                } else {
                    state.origParent.addView(avatar, insertAt);
                }
            }
            if (state.leftIcon != null) {
                state.leftIcon.setVisibility(state.origLeftIconVisibility);
            }
            if (state.leftBadge != null) {
                state.leftBadge.setVisibility(state.origLeftBadgeVisibility);
            }
        } catch (Throwable ignored) {}
    }

    private static final ThreadLocal<Object> pendingHolder = new ThreadLocal<>();
    private static final ThreadLocal<Object> pendingState = new ThreadLocal<>();

    @SuppressWarnings("unused")
    public static void beginBind(Object holder, Object suuState) {
        pendingHolder.set(holder);
        pendingState.set(suuState);
    }

    @SuppressWarnings("unused")
    public static void endBind() {
        Object holder = pendingHolder.get();
        Object suuState = pendingState.get();
        pendingHolder.remove();
        pendingState.remove();
        transformSuperKeywordRow(holder, suuState);
    }

    @SuppressWarnings("unused")
    public static void transformSuperKeywordRow(Object holder, Object suuState) {
        try {
            if (holder == null) return;
            View row = getRowView(holder);
            if (row == null) return;

            if (!isEnabled(appContext) || suuState == null || !isSuperKeywordState(suuState)) {
                restoreRow(row);
                return;
            }

            final View avatarFrame = getAvatarFrameView(holder);
            final View leftIcon = getLeftIconView(holder);
            final View leftBadge = getLeftBadgeView(holder);

            if (avatarFrame == null || !avatarFrame.hasOnClickListeners()) {
                restoreRow(row);
                return;
            }

            // Redirect tapping anywhere on the row to Instagram's native avatar click listener
            // so it opens the linked account's profile directly.
            row.setOnClickListener(v -> avatarFrame.performClick());

            // Move the right-side avatar FrameLayout into the left icon slot if not already moved.
            if (leftIcon != null && leftIcon.getParent() instanceof ViewGroup && !transformedRows.containsKey(row)) {
                ViewGroup leftParent = (ViewGroup) leftIcon.getParent();
                if (avatarFrame.getParent() instanceof ViewGroup) {
                    ViewGroup origParent = (ViewGroup) avatarFrame.getParent();
                    int origIndex = origParent.indexOfChild(avatarFrame);
                    ViewGroup.LayoutParams origParams = avatarFrame.getLayoutParams();
                    int origLeftVis = leftIcon.getVisibility();
                    int origBadgeVis = leftBadge != null ? leftBadge.getVisibility() : View.GONE;

                    // Move when sharing the same parent or into a LinearLayout/FrameLayout slot.
                    boolean canMove = (origParent == leftParent)
                            || (leftParent instanceof android.widget.LinearLayout)
                            || (leftParent instanceof android.widget.FrameLayout);
                    if (canMove) {
                        int leftIndex = leftParent.indexOfChild(leftIcon);
                        ViewGroup.LayoutParams leftParams = leftIcon.getLayoutParams();

                        origParent.removeView(avatarFrame);
                        if (origParent == leftParent && origIndex < leftIndex) {
                            leftIndex = Math.max(0, leftIndex - 1);
                        }
                        int insertAt = Math.min(Math.max(0, leftIndex), leftParent.getChildCount());
                        if (leftParams != null) {
                            leftParent.addView(avatarFrame, insertAt, leftParams);
                        } else {
                            leftParent.addView(avatarFrame, insertAt);
                        }
                        avatarFrame.setVisibility(View.VISIBLE);
                        leftIcon.setVisibility(View.GONE);
                        if (leftBadge != null) {
                            leftBadge.setVisibility(View.GONE);
                        }
                        transformedRows.put(row, new RecycledState(
                                avatarFrame, origParent, origIndex, origParams,
                                leftIcon, origLeftVis, leftBadge, origBadgeVis
                        ));
                    }
                }
            }
        } catch (Throwable ignored) {}
    }
}
