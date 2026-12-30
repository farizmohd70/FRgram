package app.frgram.extension.instagram;

import android.content.Context;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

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
    private static final ConcurrentHashMap<Class<?>, Field[]> objFieldsCache = new ConcurrentHashMap<>();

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

    /** Filled in by DirectSearchAccountsPatch: true when item is a super-keyword KeywordSearchModel. */
    public static boolean isSuperKeyword(Object item, Object scratch) {
        return scratch != null && item == scratch;
    }

    @SuppressWarnings("unused")
    public static Boolean superKeywordFlag(Boolean stock) {
        return isEnabled(appContext) ? Boolean.FALSE : stock;
    }

    @SuppressWarnings("unused")
    public static boolean shouldBypassRecentAccountSuperKeyword() {
        return isEnabled(appContext);
    }

    private static Field[] getObjectFields(Class<?> cls) {
        Field[] cached = objFieldsCache.get(cls);
        if (cached != null) return cached;
        List<Field> list = new ArrayList<>(2);
        try {
            for (Field f : cls.getDeclaredFields()) {
                int mod = f.getModifiers();
                if (Modifier.isStatic(mod)) continue;
                Class<?> ft = f.getType();
                if (ft.isPrimitive() || ft == String.class || ft.isEnum()) continue;
                f.setAccessible(true);
                list.add(f);
            }
        } catch (Throwable ignored) {}
        Field[] arr = list.toArray(new Field[0]);
        objFieldsCache.put(cls, arr);
        return arr;
    }

    /**
     * Unwraps Instagram 460's row wrappers (e.g. T2P -> b8A/b7z -> T0U/W3D) down to the
     * underlying KeywordSearchModel or SearchItemModel, returning item itself if already raw.
     */
    private static Object unwrapModel(Object item) {
        Object cur = item;
        for (int depth = 0; depth < 4 && cur != null; depth++) {
            if (isKeywordModel(cur) || isSearchItemModel(cur)) {
                return cur;
            }
            Field[] fields = getObjectFields(cur.getClass());
            Object next = null;
            for (int i = 0; i < fields.length; i++) {
                try {
                    Object val = fields[i].get(cur);
                    if (val == null || val == cur) continue;
                    if (isKeywordModel(val) || isSearchItemModel(val)) {
                        return val;
                    }
                    if (next == null) {
                        next = val;
                    }
                } catch (Throwable ignored) {}
            }
            if (next == null) break;
            cur = next;
        }
        return item;
    }

    @SuppressWarnings("unused")
    public static List<?> reorder(Object query, List<?> items) {
        try {
            if (!isEnabled(appContext) || items == null || items.isEmpty()) {
                return items;
            }
            boolean isEmptyQuery = query == null || query.toString() == null || query.toString().trim().isEmpty();
            Object firstPlainKeyword = null;
            List<Object> accounts = new ArrayList<>(items.size());
            boolean droppedAny = false;
            for (int i = 0; i < items.size(); i++) {
                Object item = items.get(i);
                if (item == null) continue;
                Object model = unwrapModel(item);
                if (model == null) continue;
                if (isSuperKeyword(model, null)) {
                    droppedAny = true;
                    continue;
                }
                if (isKeywordModel(model)) {
                    if (firstPlainKeyword == null) {
                        firstPlainKeyword = item;
                    }
                } else if (isSearchItemModel(model)) {
                    accounts.add(item);
                }
            }
            if (accounts.isEmpty() && !droppedAny) {
                return items;
            }
            List<Object> merged = new ArrayList<>(accounts.size() + 1);
            // Direct accounts FIRST above keyword suggestions (MyInsta style).
            merged.addAll(accounts);
            if (!isEmptyQuery && firstPlainKeyword != null) {
                merged.add(firstPlainKeyword);
            }
            return merged;
        } catch (Throwable ignored) {
            return items;
        }
    }
}
