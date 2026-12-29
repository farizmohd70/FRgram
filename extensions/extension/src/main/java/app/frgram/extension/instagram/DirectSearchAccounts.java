package app.frgram.extension.instagram;

import android.content.Context;

import java.util.ArrayList;
import java.util.List;

/**
 * Reorders Instagram's Search typeahead list so direct account / entity results (SearchItemModel)
 * appear at the top above KeywordSearchModel suggestions, matching MyInsta's search behavior
 * where tapping a result opens the account directly instead of opening the search results page.
 */
public final class DirectSearchAccounts {

    private static final String PREFS_FILE = "frgram_row_fix";
    private static final String KEY_ENABLED = "direct_search_accounts";

    private static volatile boolean patchInstalled;
    private static volatile Context appContext;

    private DirectSearchAccounts() {}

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

    /** Filled in by DirectSearchAccountsPatch: true when item is KeywordSearchModel. */
    public static boolean isKeywordModel(Object item) {
        return false;
    }

    /** Filled in by DirectSearchAccountsPatch: true when item is SearchItemModel. */
    public static boolean isSearchItemModel(Object item) {
        return false;
    }

    @SuppressWarnings("unused")
    public static Boolean superKeywordFlag(Boolean stock) {
        return isEnabled(appContext) ? Boolean.FALSE : stock;
    }

    @SuppressWarnings("unused")
    public static boolean shouldBypassRecentAccountSuperKeyword() {
        return isEnabled(appContext);
    }

    @SuppressWarnings("unused")
    public static List<?> reorder(Object query, List<?> items) {
        try {
            if (!isEnabled(appContext) || items == null || items.isEmpty()) {
                return items;
            }
            boolean isEmptyQuery = query == null || query.toString() == null || query.toString().trim().isEmpty();
            Object firstKeyword = null;
            List<Object> accounts = new ArrayList<>(items.size());
            for (int i = 0; i < items.size(); i++) {
                Object item = items.get(i);
                if (item == null) continue;
                if (isKeywordModel(item)) {
                    if (firstKeyword == null) {
                        firstKeyword = item;
                    }
                } else if (isSearchItemModel(item)) {
                    accounts.add(item);
                }
            }
            if (accounts.isEmpty()) {
                return items;
            }
            List<Object> merged = new ArrayList<>(accounts.size() + 1);
            if (!isEmptyQuery && firstKeyword != null) {
                merged.add(firstKeyword);
            }
            merged.addAll(accounts);
            return merged;
        } catch (Throwable ignored) {
            return items;
        }
    }
}
