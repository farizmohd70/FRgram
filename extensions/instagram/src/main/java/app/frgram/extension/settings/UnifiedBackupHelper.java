package app.frgram.extension.settings;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Fragment;
import android.app.FragmentManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import app.hushgram.extension.instagram.settings.ConfigurationBackup;

/**
 * Unified backup/restore helper for FRgram SharedPreferences (frgram_settings,
 * frgram_row_fix, frgram_prefs) and combined FRgram + HushGram JSON backups.
 */
@SuppressWarnings("deprecation")
public final class UnifiedBackupHelper {

    public static final String JSON_PROJECT_FRGRAM = "FRgram";
    public static final String JSON_KEY_FRGRAM = "frgram";

    private static final String[] PREF_FILES = {
            "frgram_settings",
            "frgram_row_fix",
            "frgram_prefs"
    };

    private static final String PICKER_TAG = "frgram_backup_picker";
    private static final int REQ_EXPORT = 0x465201;
    private static final int REQ_IMPORT = 0x465202;

    private static ConfigurationBackup.Scope pendingExportScope = ConfigurationBackup.Scope.COMPLETE;

    private UnifiedBackupHelper() {}

    /** Serializes all FRgram SharedPreferences stores into a typed JSON object. */
    public static JSONObject exportFrgram(Context context) throws JSONException {
        JSONObject out = new JSONObject();
        if (context == null) return out;
        for (String file : PREF_FILES) {
            SharedPreferences prefs = context.getSharedPreferences(file, Context.MODE_PRIVATE);
            Map<String, ?> all = prefs.getAll();
            JSONObject fileObj = new JSONObject();
            for (Map.Entry<String, ?> entry : all.entrySet()) {
                String key = entry.getKey();
                Object val = entry.getValue();
                if (key == null || val == null) continue;
                // Skip transient "unread badge seen" markers.
                if (key.startsWith("seen_patch_")) continue;
                JSONObject typed = encodeValue(val);
                if (typed != null) {
                    fileObj.put(key, typed);
                }
            }
            out.put(file, fileObj);
        }
        return out;
    }

    /** Result counts from restoring FRgram SharedPreferences. */
    public static final class ImportCounts {
        public final int applied;
        public final int skipped;

        public ImportCounts(int applied, int skipped) {
            this.applied = applied;
            this.skipped = skipped;
        }
    }

    /**
     * Restores FRgram SharedPreferences from a JSON object created by {@link #exportFrgram}.
     * Unknown files or malformed entries are skipped gracefully without throwing or touching
     * unrelated HushGram preferences.
     */
    public static ImportCounts importFrgram(Context context, JSONObject frgramObj) {
        if (context == null || frgramObj == null) return new ImportCounts(0, 0);
        int applied = 0;
        int skipped = 0;
        Set<String> allowedFiles = new HashSet<>();
        for (String f : PREF_FILES) allowedFiles.add(f);

        Iterator<String> fileKeys = frgramObj.keys();
        while (fileKeys.hasNext()) {
            String file = fileKeys.next();
            if (!allowedFiles.contains(file)) {
                skipped++;
                continue;
            }
            JSONObject fileObj = frgramObj.optJSONObject(file);
            if (fileObj == null) {
                skipped++;
                continue;
            }
            SharedPreferences.Editor editor = context.getSharedPreferences(file, Context.MODE_PRIVATE).edit();
            Iterator<String> keys = fileObj.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                if (key == null || key.isEmpty() || key.length() > 128) {
                    skipped++;
                    continue;
                }
                JSONObject entry = fileObj.optJSONObject(key);
                if (entry == null || !entry.has("type") || !entry.has("value")) {
                    skipped++;
                    continue;
                }
                String type = entry.optString("type", "");
                try {
                    switch (type) {
                        case "boolean":
                            Object bv = entry.get("value");
                            if (bv instanceof Boolean) {
                                editor.putBoolean(key, (Boolean) bv);
                                applied++;
                            } else {
                                skipped++;
                            }
                            break;
                        case "int":
                            Object iv = entry.get("value");
                            if (iv instanceof Number) {
                                editor.putInt(key, ((Number) iv).intValue());
                                applied++;
                            } else {
                                skipped++;
                            }
                            break;
                        case "long":
                            Object lv = entry.get("value");
                            if (lv instanceof Number) {
                                editor.putLong(key, ((Number) lv).longValue());
                                applied++;
                            } else {
                                skipped++;
                            }
                            break;
                        case "float":
                            Object fv = entry.get("value");
                            if (fv instanceof Number) {
                                double d = ((Number) fv).doubleValue();
                                if (Double.isNaN(d) || Double.isInfinite(d)) {
                                    skipped++;
                                } else {
                                    editor.putFloat(key, (float) d);
                                    applied++;
                                }
                            } else {
                                skipped++;
                            }
                            break;
                        case "string":
                            Object sv = entry.get("value");
                            if (sv instanceof String) {
                                editor.putString(key, (String) sv);
                                applied++;
                            } else {
                                skipped++;
                            }
                            break;
                        case "string_set":
                            JSONArray arr = entry.optJSONArray("value");
                            if (arr != null) {
                                Set<String> set = new HashSet<>();
                                boolean ok = true;
                                for (int i = 0; i < arr.length(); i++) {
                                    Object item = arr.get(i);
                                    if (item instanceof String) set.add((String) item);
                                    else { ok = false; break; }
                                }
                                if (ok) {
                                    editor.putStringSet(key, set);
                                    applied++;
                                } else {
                                    skipped++;
                                }
                            } else {
                                skipped++;
                            }
                            break;
                        default:
                            skipped++;
                            break;
                    }
                } catch (JSONException e) {
                    skipped++;
                }
            }
            editor.apply();
        }
        return new ImportCounts(applied, skipped);
    }

    private static JSONObject encodeValue(Object val) throws JSONException {
        JSONObject obj = new JSONObject();
        if (val instanceof Boolean) {
            obj.put("type", "boolean").put("value", val);
            return obj;
        }
        if (val instanceof Integer) {
            obj.put("type", "int").put("value", val);
            return obj;
        }
        if (val instanceof Long) {
            obj.put("type", "long").put("value", val);
            return obj;
        }
        if (val instanceof Float) {
            float f = (Float) val;
            if (Float.isNaN(f) || Float.isInfinite(f)) return null;
            obj.put("type", "float").put("value", (double) f);
            return obj;
        }
        if (val instanceof String) {
            obj.put("type", "string").put("value", val);
            return obj;
        }
        if (val instanceof Set) {
            JSONArray arr = new JSONArray();
            for (Object item : (Set<?>) val) {
                if (item instanceof String) arr.put(item);
            }
            obj.put("type", "string_set").put("value", arr);
            return obj;
        }
        return null;
    }

    public static String suggestedFileName(ConfigurationBackup.Scope scope) {
        String stamp = new SimpleDateFormat("yyyy-MM-dd_HH-mm-ss", Locale.US).format(new Date());
        switch (scope) {
            case FRGRAM_ONLY:
                return "FRgram-settings-" + stamp + ".json";
            case HUSHGRAM_ONLY:
                return "HushGram-settings-" + stamp + ".json";
            case COMPLETE:
            default:
                return "FRgram-HushGram-complete-" + stamp + ".json";
        }
    }

    /** Shows the 3-way Export scope chooser dialog from the FRgram tab. */
    public static void showExportDialog(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        String[] labels = {
                "Complete (FRgram + HushGram)",
                "FRgram only",
                "HushGram only"
        };
        new AlertDialog.Builder(activity)
                .setTitle("Export settings")
                .setItems(labels, (d, which) -> {
                    ConfigurationBackup.Scope scope =
                            which == 1 ? ConfigurationBackup.Scope.FRGRAM_ONLY
                                    : which == 2 ? ConfigurationBackup.Scope.HUSHGRAM_ONLY
                                    : ConfigurationBackup.Scope.COMPLETE;
                    launchPicker(activity, false, scope);
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    /** Launches the document picker to import a FRgram, HushGram, or Complete backup. */
    public static void showImportPicker(Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        launchPicker(activity, true, ConfigurationBackup.Scope.COMPLETE);
    }

    private static void launchPicker(Activity activity, boolean importMode,
                                     ConfigurationBackup.Scope scope) {
        pendingExportScope = scope;
        FragmentManager fm = activity.getFragmentManager();
        if (fm == null || fm.isStateSaved()) {
            Toast.makeText(activity, "Try again after returning to the screen.", Toast.LENGTH_SHORT).show();
            return;
        }
        Fragment existing = fm.findFragmentByTag(PICKER_TAG);
        BackupPickerFragment picker;
        if (existing instanceof BackupPickerFragment) {
            picker = (BackupPickerFragment) existing;
        } else {
            picker = new BackupPickerFragment();
            fm.beginTransaction().add(picker, PICKER_TAG).commitAllowingStateLoss();
            fm.executePendingTransactions();
        }
        picker.start(importMode, scope);
    }

    /** Headless fragment attached to the Activity to receive SAF create/open results. */
    public static final class BackupPickerFragment extends Fragment {
        void start(boolean importMode, ConfigurationBackup.Scope scope) {
            try {
                if (importMode) {
                    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("*/*");
                    intent.putExtra(Intent.EXTRA_MIME_TYPES,
                            new String[]{"application/json", "text/plain"});
                    startActivityForResult(intent, REQ_IMPORT);
                } else {
                    Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    intent.addCategory(Intent.CATEGORY_OPENABLE);
                    intent.setType("application/json");
                    intent.putExtra(Intent.EXTRA_TITLE, suggestedFileName(scope));
                    startActivityForResult(intent, REQ_EXPORT);
                }
            } catch (Throwable t) {
                Activity a = getActivity();
                if (a != null) {
                    Toast.makeText(a, "No file picker available.", Toast.LENGTH_SHORT).show();
                }
            }
        }

        @Override
        public void onActivityResult(int requestCode, int resultCode, Intent data) {
            Activity activity = getActivity();
            if (activity == null || resultCode != Activity.RESULT_OK || data == null || data.getData() == null) {
                return;
            }
            Uri uri = data.getData();
            if (requestCode == REQ_EXPORT) {
                try {
                    byte[] payload = ConfigurationBackup.export(pendingExportScope);
                    try (OutputStream os = activity.getContentResolver().openOutputStream(uri, "wt")) {
                        if (os == null) throw new IllegalStateException("No output stream");
                        os.write(payload);
                        os.flush();
                    }
                    String what = pendingExportScope == ConfigurationBackup.Scope.FRGRAM_ONLY
                            ? "FRgram settings exported"
                            : pendingExportScope == ConfigurationBackup.Scope.HUSHGRAM_ONLY
                            ? "HushGram settings exported"
                            : "Complete FRgram + HushGram backup exported";
                    Toast.makeText(activity, what + " (" + payload.length + " bytes)", Toast.LENGTH_LONG).show();
                } catch (Throwable t) {
                    Toast.makeText(activity, "Export failed: " + t.getMessage(), Toast.LENGTH_LONG).show();
                }
            } else if (requestCode == REQ_IMPORT) {
                try {
                    byte[] bytes;
                    try (InputStream is = activity.getContentResolver().openInputStream(uri)) {
                        if (is == null) throw new IllegalStateException("No input stream");
                        bytes = ConfigurationBackup.read(is);
                    }
                    ConfigurationBackup.Result result = ConfigurationBackup.restore(bytes);
                    StringBuilder msg = new StringBuilder("Imported ");
                    msg.append(result.applied).append(" setting(s)");
                    if (result.skipped > 0) {
                        msg.append(", skipped ").append(result.skipped);
                    }
                    if (result.restart) {
                        msg.append(". Restart Instagram to apply all changes.");
                    }
                    Toast.makeText(activity, msg.toString(), Toast.LENGTH_LONG).show();
                } catch (Throwable t) {
                    Toast.makeText(activity, "Import failed: " + t.getMessage(), Toast.LENGTH_LONG).show();
                }
            }
        }
    }

    /** Convenience helper to build a formatted FRgram-only backup byte array. */
    public static byte[] buildFrgramOnlyJson(Context context) throws JSONException {
        JSONObject root = new JSONObject();
        root.put("project", JSON_PROJECT_FRGRAM);
        root.put("schema", 1);
        root.put(JSON_KEY_FRGRAM, exportFrgram(context));
        return root.toString(2).getBytes(StandardCharsets.UTF_8);
    }
}
