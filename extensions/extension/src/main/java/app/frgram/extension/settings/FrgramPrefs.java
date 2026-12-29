package app.frgram.extension.settings;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;

import java.lang.reflect.Method;

/** On/off switches for the FRgram patches, stored in the app's own SharedPreferences. */
public final class FrgramPrefs {

    public static final String REELS_AUTHOR_TOP = "reels_author_top";

    private static final String FILE = "frgram_prefs";

    private FrgramPrefs() {}

    /** Every switch is on until the user turns it off. */
    public static boolean isEnabled(String key) {
        try {
            SharedPreferences prefs = prefs(null);
            return prefs == null || prefs.getBoolean(key, true);
        } catch (Throwable t) {
            return true;
        }
    }

    public static void setEnabled(Context context, String key, boolean enabled) {
        SharedPreferences prefs = prefs(context);
        if (prefs != null) prefs.edit().putBoolean(key, enabled).apply();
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
