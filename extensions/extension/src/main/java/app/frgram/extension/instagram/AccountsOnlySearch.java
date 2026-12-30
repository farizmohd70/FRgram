package app.frgram.extension.instagram;

import android.content.Context;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Removes Instagram account super-keyword rows from Search while keeping plain keyword
 * suggestions and direct account results intact.
 */
public final class AccountsOnlySearch {

    private static final String PREFS_FILE = "frgram_row_fix";
    private static final String KEY_ENABLED = "accounts_only_search";

    private static volatile boolean patchInstalled;
    private static volatile Context appContext;
    private static final ConcurrentHashMap<Class<?>, Field[]> objFieldsCache = new ConcurrentHashMap<>();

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

    /** Filled in by AccountsOnlySearchPatch: true when object is KeywordSearchModel. */
    public static boolean isKeywordModel(Object item) {
        return false;
    }

    /** Filled in by AccountsOnlySearchPatch: true when object is SearchItemModel. */
    public static boolean isSearchItemModel(Object item) {
        return false;
    }

    /** Filled in by AccountsOnlySearchPatch: reads SearchItemModel.state (LX/0SUu). */
    public static Object getSearchItemState(Object item) {
        return null;
    }

    /** Filled in by AccountsOnlySearchPatch: reads state.isSuperKeyword (LX/0SUu.A0K). */
    public static boolean isSuperKeywordState(Object state) {
        return false;
    }

    private static boolean isSuperKeywordModel(Object item) {
        if (!isKeywordModel(item)) return false;
        Object state = getSearchItemState(item);
        return state != null && isSuperKeywordState(state);
    }

    @SuppressWarnings("unused")
    public static Boolean disableSuperKeywords(Boolean stock) {
        return isEnabled(appContext) ? Boolean.FALSE : stock;
    }

    @SuppressWarnings("unused")
    public static boolean shouldBypassRecentSuperKeywords() {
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
     * Unwraps Instagram 460 row wrappers (e.g. T2P -> b8A/b7z -> T0U/W3D) down to the
     * underlying KeywordSearchModel or SearchItemModel.
     */
    private static Object unwrap(Object item) {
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
    public static List<?> filterSuperKeywords(List<?> items) {
        try {
            if (!isEnabled(appContext) || items == null || items.isEmpty()) {
                return items;
            }
            List<Object> kept = new ArrayList<>(items.size());
            boolean droppedAny = false;
            for (int i = 0; i < items.size(); i++) {
                Object item = items.get(i);
                if (item == null) continue;
                Object model = unwrap(item);
                if (model != null && isSuperKeywordModel(model)) {
                    droppedAny = true;
                    continue;
                }
                kept.add(item);
            }
            return droppedAny ? kept : items;
        } catch (Throwable ignored) {
            return items;
        }
    }
}
