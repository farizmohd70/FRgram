package app.frgram.extension.instagram;

import android.app.Application;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONObject;

import java.lang.reflect.Method;
import java.util.EnumMap;
import java.util.Map;

/**
 * Stores per-element position (normalized 0..1 of preview/screen), scale, alpha, visibility,
 * and customization state for the Reels layout editor.
 */
public final class ReelsLayoutPrefs {

    public static final String ENABLED_KEY = "reels_custom_button_layout";
    private static final String SNAP_KEY = "reels_editor_snap";
    private static final String COUNT_GAP_KEY = "reels_count_gap_dp";
    private static final String FILE = "frgram_reels_layout";

    public enum Group {
        TOP_BAR,
        AUTHOR,
        ACTIONS,
        EXTRAS
    }

    public enum ButtonId {
        // Top bar elements (matching real Instagram Reels header)
        CREATE("create", "Create", Group.TOP_BAR, 0.07f, 0.05f),
        REELS_HEADING("reels_heading", "Reels", Group.TOP_BAR, 0.37f, 0.05f),
        FRIENDS("friends", "Friends", Group.TOP_BAR, 0.62f, 0.05f),

        // Author elements (AUTHOR_NAME, NAME_LINE, FOLLOWED_BY, CAPTION are left-anchored)
        PFP("pfp", "PFP", Group.AUTHOR, 0.09f, 0.77f),
        AUTHOR_NAME("author_name", "@username", Group.AUTHOR, 0.16f, 0.76f),
        FOLLOW("follow", "Follow", Group.AUTHOR, 0.49f, 0.76f),
        NAME_LINE("name_line", "Audio / Info", Group.AUTHOR, 0.16f, 0.81f),
        FOLLOWED_BY("followed_by", "Followed by", Group.AUTHOR, 0.16f, 0.85f),
        CAPTION("caption", "Caption", Group.AUTHOR, 0.16f, 0.89f),

        // Floating extras (activity bubbles, search suggestions, reply bar, sponsored)
        ACTIVITY_BUBBLES("activity_bubbles", "Activity bubbles", Group.EXTRAS, 0.22f, 0.62f),
        SEARCH_PILL("search_pill", "Search pill", Group.EXTRAS, 0.28f, 0.69f),
        REPLY_BAR("reply_bar", "Reply bar", Group.EXTRAS, 0.30f, 0.94f),
        SPONSORED_LABEL("sponsored", "Sponsored", Group.EXTRAS, 0.14f, 0.72f),

        // Action buttons (right column)
        LIKE("like", "Like", Group.ACTIONS, 0.91f, 0.46f),
        COMMENT("comment", "Comment", Group.ACTIONS, 0.91f, 0.55f),
        REPOST("repost", "Repost", Group.ACTIONS, 0.91f, 0.64f),
        SHARE("share", "Share", Group.ACTIONS, 0.91f, 0.73f),
        SAVE("save", "Save", Group.ACTIONS, 0.91f, 0.81f),
        MORE("more", "More", Group.ACTIONS, 0.91f, 0.88f),
        AUDIO("audio", "Audio", Group.ACTIONS, 0.91f, 0.94f);

        public final String key;
        public final String label;
        public final Group group;
        public final float defaultX;
        public final float defaultY;

        ButtonId(String key, String label, Group group, float defaultX, float defaultY) {
            this.key = key;
            this.label = label;
            this.group = group;
            this.defaultX = defaultX;
            this.defaultY = defaultY;
        }

        public boolean isLeftAnchored() {
            return this == AUTHOR_NAME || this == NAME_LINE || this == FOLLOWED_BY || this == CAPTION;
        }
    }

    public static final class ButtonConfig {
        public float xPct;
        public float yPct;
        public float scale;
        public float alpha;
        public boolean visible;
        public boolean customized;

        public ButtonConfig(float xPct, float yPct, float scale, float alpha, boolean visible, boolean customized) {
            this.xPct = xPct;
            this.yPct = yPct;
            this.scale = scale;
            this.alpha = alpha;
            this.visible = visible;
            this.customized = customized;
        }
    }

    private ReelsLayoutPrefs() {}

    public static boolean isEnabled() {
        try {
            SharedPreferences p = prefs(null);
            return p != null && p.getBoolean(ENABLED_KEY, false);
        } catch (Throwable t) {
            return false;
        }
    }

    public static void setEnabled(Context context, boolean enabled) {
        SharedPreferences p = prefs(context);
        if (p != null) p.edit().putBoolean(ENABLED_KEY, enabled).apply();
    }

    public static boolean isSnapEnabled(Context context) {
        SharedPreferences p = prefs(context);
        return p == null || p.getBoolean(SNAP_KEY, true);
    }

    public static void setSnapEnabled(Context context, boolean snap) {
        SharedPreferences p = prefs(context);
        if (p != null) p.edit().putBoolean(SNAP_KEY, snap).apply();
    }

    public static int getCountGapDp(Context context) {
        SharedPreferences p = prefs(context);
        if (p == null) return 0;
        return Math.max(-10, Math.min(20, p.getInt(COUNT_GAP_KEY, 0)));
    }

    public static void setCountGapDp(Context context, int gapDp) {
        SharedPreferences p = prefs(context);
        if (p != null) p.edit().putInt(COUNT_GAP_KEY, Math.max(-10, Math.min(20, gapDp))).apply();
    }

    public static ButtonConfig get(Context context, ButtonId id) {
        SharedPreferences p = prefs(context);
        if (p == null) return defaultConfig(id);
        return new ButtonConfig(
                clamp(p.getFloat(id.key + "_x", id.defaultX), 0.0f, 1.0f),
                clamp(p.getFloat(id.key + "_y", id.defaultY), 0.0f, 1.0f),
                clamp(p.getFloat(id.key + "_s", 1.0f), 0.5f, 1.8f),
                clamp(p.getFloat(id.key + "_a", 1.0f), 0.2f, 1.0f),
                p.getBoolean(id.key + "_v", true),
                p.getBoolean(id.key + "_c", false)
        );
    }

    public static ButtonConfig defaultConfig(ButtonId id) {
        return new ButtonConfig(id.defaultX, id.defaultY, 1.0f, 1.0f, true, false);
    }

    public static void save(Context context, ButtonId id, ButtonConfig cfg) {
        SharedPreferences p = prefs(context);
        if (p == null) return;
        boolean changed = Math.abs(cfg.xPct - id.defaultX) > 0.005f
                || Math.abs(cfg.yPct - id.defaultY) > 0.005f
                || Math.abs(cfg.scale - 1.0f) > 0.01f
                || Math.abs(cfg.alpha - 1.0f) > 0.01f
                || !cfg.visible;
        p.edit()
                .putFloat(id.key + "_x", clamp(cfg.xPct, 0.0f, 1.0f))
                .putFloat(id.key + "_y", clamp(cfg.yPct, 0.0f, 1.0f))
                .putFloat(id.key + "_s", clamp(cfg.scale, 0.5f, 1.8f))
                .putFloat(id.key + "_a", clamp(cfg.alpha, 0.2f, 1.0f))
                .putBoolean(id.key + "_v", cfg.visible)
                .putBoolean(id.key + "_c", changed)
                .apply();
    }

    public static void resetAll(Context context) {
        SharedPreferences p = prefs(context);
        if (p == null) return;
        SharedPreferences.Editor ed = p.edit();
        for (ButtonId id : ButtonId.values()) {
            ed.putFloat(id.key + "_x", id.defaultX);
            ed.putFloat(id.key + "_y", id.defaultY);
            ed.putFloat(id.key + "_s", 1.0f);
            ed.putFloat(id.key + "_a", 1.0f);
            ed.putBoolean(id.key + "_v", true);
            ed.putBoolean(id.key + "_c", false);
        }
        ed.apply();
    }

    private static float clamp(float v, float min, float max) {
        return Math.max(min, Math.min(max, v));
    }

    private static double round4(float v) {
        return Math.round(v * 10000.0) / 10000.0;
    }

    public static String exportJson(Context context) {
        Map<ButtonId, ButtonConfig> map = new EnumMap<>(ButtonId.class);
        for (ButtonId id : ButtonId.values()) {
            map.put(id, get(context, id));
        }
        return exportJson(map, getCountGapDp(context), isEnabled());
    }

    public static String exportJson(Map<ButtonId, ButtonConfig> configs, int countGapDp, boolean enabled) {
        try {
            JSONObject root = new JSONObject();
            root.put("v", 1);
            root.put("enabled", enabled);
            root.put("countGapDp", Math.max(-10, Math.min(20, countGapDp)));
            JSONObject elems = new JSONObject();
            for (ButtonId id : ButtonId.values()) {
                ButtonConfig c = configs != null ? configs.get(id) : null;
                if (c == null) c = defaultConfig(id);
                JSONObject item = new JSONObject();
                item.put("x", round4(clamp(c.xPct, 0.0f, 1.0f)));
                item.put("y", round4(clamp(c.yPct, 0.0f, 1.0f)));
                item.put("s", round4(clamp(c.scale, 0.5f, 1.8f)));
                item.put("a", round4(clamp(c.alpha, 0.2f, 1.0f)));
                item.put("v", c.visible);
                item.put("c", c.customized);
                elems.put(id.key, item);
            }
            root.put("elements", elems);
            return root.toString(2);
        } catch (Throwable t) {
            return "{}";
        }
    }

    public static boolean importJson(String raw, Map<ButtonId, ButtonConfig> outWorking,
                                     int[] outCountGapDp, boolean[] outEnabled) {
        if (raw == null || raw.trim().isEmpty()) return false;
        try {
            JSONObject root = new JSONObject(raw.trim());
            JSONObject elems = root.optJSONObject("elements");
            if (elems == null) return false;

            if (outEnabled != null && outEnabled.length > 0 && root.has("enabled")) {
                outEnabled[0] = root.optBoolean("enabled", true);
            }
            if (outCountGapDp != null && outCountGapDp.length > 0 && root.has("countGapDp")) {
                outCountGapDp[0] = Math.max(-10, Math.min(20, root.optInt("countGapDp", 0)));
            }
            if (outWorking != null) {
                for (ButtonId id : ButtonId.values()) {
                    JSONObject item = elems.optJSONObject(id.key);
                    if (item == null) {
                        outWorking.put(id, defaultConfig(id));
                        continue;
                    }
                    float x = clamp((float) item.optDouble("x", id.defaultX), 0.0f, 1.0f);
                    float y = clamp((float) item.optDouble("y", id.defaultY), 0.0f, 1.0f);
                    float s = clamp((float) item.optDouble("s", 1.0f), 0.5f, 1.8f);
                    float a = clamp((float) item.optDouble("a", 1.0f), 0.2f, 1.0f);
                    boolean v = item.optBoolean("v", true);
                    boolean changed = Math.abs(x - id.defaultX) > 0.005f
                            || Math.abs(y - id.defaultY) > 0.005f
                            || Math.abs(s - 1.0f) > 0.01f
                            || Math.abs(a - 1.0f) > 0.01f
                            || !v;
                    boolean c = item.optBoolean("c", changed) || changed;
                    outWorking.put(id, new ButtonConfig(x, y, s, a, v, c));
                }
            }
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static boolean importJsonToPrefs(Context context, String raw) {
        Map<ButtonId, ButtonConfig> map = new EnumMap<>(ButtonId.class);
        int[] gap = new int[]{getCountGapDp(context)};
        boolean[] enabled = new boolean[]{isEnabled()};
        if (!importJson(raw, map, gap, enabled)) return false;
        setCountGapDp(context, gap[0]);
        for (ButtonId id : ButtonId.values()) {
            save(context, id, map.get(id));
        }
        setEnabled(context, enabled[0]);
        return true;
    }

    public static boolean copyToClipboard(Context context, String label, String text) {
        try {
            if (context == null || text == null) return false;
            ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null) return false;
            cm.setPrimaryClip(ClipData.newPlainText(label, text));
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    public static String readFromClipboard(Context context) {
        try {
            if (context == null) return null;
            ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip()) return null;
            ClipData clip = cm.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) return null;
            CharSequence cs = clip.getItemAt(0).coerceToText(context);
            return cs != null ? cs.toString() : null;
        } catch (Throwable t) {
            return null;
        }
    }

    private static SharedPreferences prefs(Context context) {
        try {
            Context c = context;
            if (c == null) {
                Method m = Class.forName("android.app.ActivityThread").getMethod("currentApplication");
                c = (Application) m.invoke(null);
            }
            return c == null ? null : c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
        } catch (Throwable t) {
            return null;
        }
    }
}
