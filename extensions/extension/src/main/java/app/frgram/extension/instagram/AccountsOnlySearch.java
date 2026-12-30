package app.frgram.extension.instagram;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;

import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Transforms Instagram account super-keyword rows in Search into direct account-style rows:
 * - Moves the linked account avatar from the right to the left (replacing the magnifying glass).
 * - Hooks Fme(sr, suu, action, z) natively to pass a profile action (LX/0hZn) so tapping ANY
 *   part of the row opens the account profile directly instead of the search results page.
 * - Adds a subtle "×" clear button on the right edge to dismiss individual rows.
 * - Leaves plain keyword rows untouched and restores recycled ViewHolders cleanly.
 */
public final class AccountsOnlySearch {

    private static final String PREFS_FILE = "frgram_row_fix";
    private static final String KEY_ENABLED = "accounts_only_search";
    private static final String KEY_DISMISSED = "dismissed_super_keywords";
    private static final String TAG_CLEAR_BTN = "frgram_clear_x";

    private static volatile boolean patchInstalled;
    private static volatile Context appContext;
    private static volatile Object lastAnalytics;

    // Session-only set so tapping × hides the row without permanently blacklisting the account
    // from Search or Recent history across restarts.
    private static final Set<String> sessionDismissed =
            Collections.synchronizedSet(new HashSet<>());

    private static final ThreadLocal<Object> pendingHolder = new ThreadLocal<>();
    private static final ThreadLocal<Object> pendingState = new ThreadLocal<>();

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
        final View clearButton;
        final int origRowVisibility;
        final int origRowHeight;

        RecycledState(View avatarFrame, ViewGroup origParent, int origIndex,
                      ViewGroup.LayoutParams origParams, View leftIcon, int origLeftIconVisibility,
                      View leftBadge, int origLeftBadgeVisibility, View clearButton,
                      int origRowVisibility, int origRowHeight) {
            this.avatarFrame = avatarFrame;
            this.origParent = origParent;
            this.origIndex = origIndex;
            this.origParams = origParams;
            this.leftIcon = leftIcon;
            this.origLeftIconVisibility = origLeftIconVisibility;
            this.leftBadge = leftBadge;
            this.origLeftBadgeVisibility = origLeftBadgeVisibility;
            this.clearButton = clearButton;
            this.origRowVisibility = origRowVisibility;
            this.origRowHeight = origRowHeight;
        }
    }

    private AccountsOnlySearch() {}

    public static void install(Context context) {
        patchInstalled = true;
        if (context != null && appContext == null) {
            appContext = context.getApplicationContext();
        }
        // Clear any legacy permanently-persisted dismissed_super_keywords from v0.1.62-v0.1.64
        // so previously hidden accounts immediately reappear in Search and Recent.
        try {
            Context ctx = appContext != null ? appContext : context;
            if (ctx != null) {
                SharedPreferences prefs = ctx.getSharedPreferences(PREFS_FILE, Context.MODE_PRIVATE);
                if (prefs.contains(KEY_DISMISSED)) {
                    prefs.edit().remove(KEY_DISMISSED).apply();
                }
            }
        } catch (Throwable ignored) {}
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
            if (!enabled) {
                sessionDismissed.clear();
            }
        } catch (Throwable ignored) {}
    }

    private static boolean isDismissed(String key) {
        return key != null && !key.isEmpty() && sessionDismissed.contains(key);
    }

    private static void dismissKey(String key) {
        if (key == null || key.isEmpty()) return;
        sessionDismissed.add(key);
    }

    private static String rowKey(View row) {
        StringBuilder sb = new StringBuilder();
        collectText(row, sb);
        return sb.toString().trim().toLowerCase();
    }

    private static void collectText(View v, StringBuilder sb) {
        if (v == null || TAG_CLEAR_BTN.equals(v.getTag())) return;
        if (v instanceof TextView) {
            CharSequence cs = ((TextView) v).getText();
            if (cs != null && cs.length() > 0) {
                if (sb.length() > 0) sb.append('|');
                sb.append(cs);
            }
        } else if (v instanceof ViewGroup) {
            ViewGroup vg = (ViewGroup) v;
            for (int i = 0; i < vg.getChildCount(); i++) {
                collectText(vg.getChildAt(i), sb);
            }
        }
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

    /** Filled in by AccountsOnlySearchPatch: reads sr.A01 (Keyword). */
    public static Object getKeywordFromSearchResult(Object sr) {
        return null;
    }

    /** Filled in by AccountsOnlySearchPatch: reads kw.A02 (user GraphQL tree LX/02ha). */
    public static Object getUserTreeFromKeyword(Object kw) {
        return null;
    }

    /** Filled in by AccountsOnlySearchPatch: returns new LX/0R87(userTree). */
    public static Object wrapUserTree(Object userTree) {
        return null;
    }

    /** Filled in by AccountsOnlySearchPatch: returns new LX/0hZn(user, analytics). */
    public static Object createProfileAction(Object user, Object analytics) {
        return null;
    }

    /**
     * Called at the start of LX/0SYU.Fme and LX/0ZL7.Fme. When a row tap (action == null)
     * hits a super-keyword row that carries a linked account tree, converts the action to
     * LX/0hZn so Instagram's own native navigation opens the account profile directly.
     */
    @SuppressWarnings("unused")
    public static Object overrideFmeAction(Object sr, Object action, Object analytics) {
        try {
            if (!isEnabled(appContext) || action != null || sr == null) {
                return action;
            }
            Object mod = analytics != null ? analytics : lastAnalytics;
            if (mod == null) {
                android.util.Log.d("FRgramSearch", "overrideFmeAction: analytics is null");
                return action;
            }
            Object kw = getKeywordFromSearchResult(sr);
            if (kw == null) {
                android.util.Log.d("FRgramSearch", "overrideFmeAction: kw is null");
                return action;
            }
            Object userTree = getUserTreeFromKeyword(kw);
            if (userTree == null) {
                return action; // Plain keyword
            }
            Object user = wrapUserTree(userTree);
            if (user == null) {
                android.util.Log.d("FRgramSearch", "overrideFmeAction: user wrapper is null");
                return action;
            }
            Object profileAction = createProfileAction(user, mod);
            if (profileAction != null) {
                android.util.Log.d("FRgramSearch", "overrideFmeAction: redirected to profile!");
                return profileAction;
            }
            return action;
        } catch (Throwable t) {
            android.util.Log.d("FRgramSearch", "overrideFmeAction error: " + t);
            return action;
        }
    }

    @SuppressWarnings("unused")
    public static void beginBind(Object holder, Object suuState) {
        pendingHolder.set(holder);
        pendingState.set(suuState);
    }

    @SuppressWarnings("unused")
    public static void beginBind(Object holder, Object suuState, Object analytics) {
        pendingHolder.set(holder);
        pendingState.set(suuState);
        if (analytics != null) {
            lastAnalytics = analytics;
        }
    }

    @SuppressWarnings("unused")
    public static void endBind() {
        Object holder = pendingHolder.get();
        Object suuState = pendingState.get();
        pendingHolder.remove();
        pendingState.remove();
        transformSuperKeywordRow(holder, suuState);
    }

    private static int dp(Context ctx, int value) {
        return (int) TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP, value, ctx.getResources().getDisplayMetrics());
    }

    private static TextView createOrGetClearButton(View row, ViewGroup container, ViewGroup.LayoutParams origAvatarParams) {
        View existing = row.findViewWithTag(TAG_CLEAR_BTN);
        if (existing instanceof TextView) {
            existing.setVisibility(View.VISIBLE);
            return (TextView) existing;
        }
        Context ctx = row.getContext();
        TextView btn = new TextView(ctx);
        btn.setTag(TAG_CLEAR_BTN);
        btn.setText("×");
        btn.setTextColor(Color.parseColor("#8E8E8E"));
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f);
        btn.setGravity(Gravity.CENTER);
        btn.setIncludeFontPadding(false);
        btn.setClickable(true);
        btn.setFocusable(true);
        btn.setContentDescription("Remove");

        int size = dp(ctx, 40);
        int endMargin = dp(ctx, 8);
        ViewGroup.LayoutParams lp;
        if (container instanceof LinearLayout) {
            LinearLayout.LayoutParams llp = new LinearLayout.LayoutParams(size, size);
            llp.gravity = Gravity.CENTER_VERTICAL;
            llp.setMarginEnd(endMargin);
            lp = llp;
        } else if (container instanceof FrameLayout) {
            FrameLayout.LayoutParams flp = new FrameLayout.LayoutParams(size, size, Gravity.END | Gravity.CENTER_VERTICAL);
            flp.setMarginEnd(endMargin);
            lp = flp;
        } else if (container instanceof RelativeLayout) {
            RelativeLayout.LayoutParams rlp = new RelativeLayout.LayoutParams(size, size);
            rlp.addRule(RelativeLayout.ALIGN_PARENT_END);
            rlp.addRule(RelativeLayout.CENTER_VERTICAL);
            rlp.setMarginEnd(endMargin);
            lp = rlp;
        } else if (origAvatarParams != null) {
            ViewGroup.MarginLayoutParams mlp;
            if (origAvatarParams instanceof ViewGroup.MarginLayoutParams) {
                mlp = new ViewGroup.MarginLayoutParams((ViewGroup.MarginLayoutParams) origAvatarParams);
                mlp.width = size;
                mlp.height = size;
            } else {
                mlp = new ViewGroup.MarginLayoutParams(size, size);
            }
            lp = mlp;
        } else {
            lp = new ViewGroup.LayoutParams(size, size);
        }

        container.addView(btn, lp);
        btn.bringToFront();
        return btn;
    }

    private static void restoreRow(View row) {
        if (row == null) return;
        RecycledState state = transformedRows.remove(row);
        try {
            // Always un-collapse recycled rows even if they were never added to transformedRows.
            int targetVis = state != null ? state.origRowVisibility : View.VISIBLE;
            int targetHeight = (state != null && state.origRowHeight != 0)
                    ? state.origRowHeight : ViewGroup.LayoutParams.WRAP_CONTENT;
            if (row.getVisibility() != targetVis && (state != null || row.getVisibility() == View.GONE)) {
                row.setVisibility(targetVis);
            }
            ViewGroup.LayoutParams rowLp = row.getLayoutParams();
            if (rowLp != null && rowLp.height == 0) {
                rowLp.height = targetHeight;
                row.setLayoutParams(rowLp);
            }
            if (state == null) {
                View leftover = row.findViewWithTag(TAG_CLEAR_BTN);
                if (leftover != null) leftover.setVisibility(View.GONE);
                return;
            }
            if (state.clearButton != null) {
                state.clearButton.setVisibility(View.GONE);
            }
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

    private static void collapseRow(View row) {
        if (row == null) return;
        row.setVisibility(View.GONE);
        ViewGroup.LayoutParams lp = row.getLayoutParams();
        if (lp != null && lp.height != 0) {
            lp.height = 0;
            row.setLayoutParams(lp);
        }
    }

    @SuppressWarnings("unused")
    public static void transformSuperKeywordRow(Object holder, Object suuState) {
        try {
            if (holder == null) return;
            View row = getRowView(holder);
            if (row == null) return;

            final View avatarFrame = getAvatarFrameView(holder);
            final View leftIcon = getLeftIconView(holder);
            final View leftBadge = getLeftBadgeView(holder);

            boolean hasAccountAvatar = avatarFrame != null
                    && avatarFrame.getVisibility() == View.VISIBLE
                    && avatarFrame.hasOnClickListeners();

            if (!isEnabled(appContext) || !hasAccountAvatar) {
                restoreRow(row);
                return;
            }

            // Capture original row metrics once before modifying (never record 0 as original height).
            RecycledState existingState = transformedRows.get(row);
            int origRowVis = existingState != null ? existingState.origRowVisibility : View.VISIBLE;
            int rawHeight = row.getLayoutParams() != null ? row.getLayoutParams().height : ViewGroup.LayoutParams.WRAP_CONTENT;
            int origRowHeight = (existingState != null && existingState.origRowHeight != 0)
                    ? existingState.origRowHeight
                    : (rawHeight != 0 ? rawHeight : ViewGroup.LayoutParams.WRAP_CONTENT);

            // Check if the user dismissed this row with the × button during this session.
            String key = rowKey(row);
            if (isDismissed(key)) {
                collapseRow(row);
                return;
            } else {
                row.setVisibility(View.VISIBLE);
                ViewGroup.LayoutParams rlp = row.getLayoutParams();
                if (rlp != null && rlp.height == 0) {
                    rlp.height = origRowHeight;
                    row.setLayoutParams(rlp);
                }
            }

            // Move the right-side avatar FrameLayout into the left icon slot if not already moved.
            if (leftIcon != null && leftIcon.getParent() instanceof ViewGroup && existingState == null) {
                ViewGroup leftParent = (ViewGroup) leftIcon.getParent();
                if (avatarFrame.getParent() instanceof ViewGroup) {
                    ViewGroup origParent = (ViewGroup) avatarFrame.getParent();
                    int origIndex = origParent.indexOfChild(avatarFrame);
                    ViewGroup.LayoutParams origParams = avatarFrame.getLayoutParams();
                    int origLeftVis = leftIcon.getVisibility();
                    int origBadgeVis = leftBadge != null ? leftBadge.getVisibility() : View.GONE;

                    int leftIndex = leftParent.indexOfChild(leftIcon);
                    ViewGroup.LayoutParams leftParams = leftIcon.getLayoutParams();
                    boolean isLinear = leftParent instanceof LinearLayout;

                    origParent.removeView(avatarFrame);
                    if (origParent == leftParent && origIndex < leftIndex) {
                        leftIndex = Math.max(0, leftIndex - 1);
                    }
                    int insertAt = Math.min(Math.max(0, isLinear ? leftIndex : leftIndex + 1), leftParent.getChildCount());
                    if (leftParams != null) {
                        leftParent.addView(avatarFrame, insertAt, leftParams);
                    } else {
                        leftParent.addView(avatarFrame, insertAt);
                    }
                    avatarFrame.setVisibility(View.VISIBLE);
                    leftIcon.setVisibility(isLinear ? View.GONE : View.INVISIBLE);
                    if (leftBadge != null) {
                        leftBadge.setVisibility(View.GONE);
                    }

                    // Add a subtle × button on the right where the avatar used to sit.
                    TextView clearBtn = createOrGetClearButton(row, origParent, origParams);
                    clearBtn.setOnClickListener(v -> {
                        dismissKey(rowKey(row));
                        collapseRow(row);
                    });

                    transformedRows.put(row, new RecycledState(
                            avatarFrame, origParent, origIndex, origParams,
                            leftIcon, origLeftVis, leftBadge, origBadgeVis,
                            clearBtn, origRowVis, origRowHeight
                    ));
                }
            } else if (existingState != null && existingState.clearButton != null) {
                existingState.clearButton.setVisibility(View.VISIBLE);
                existingState.clearButton.setOnClickListener(v -> {
                    dismissKey(rowKey(row));
                    collapseRow(row);
                });
            }
        } catch (Throwable ignored) {}
    }
}
