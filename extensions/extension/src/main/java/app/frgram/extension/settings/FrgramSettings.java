package app.frgram.extension.settings;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Simple dialog with one switch per FRgram patch. Changes apply after Instagram restarts. */
public final class FrgramSettings {

    private static final String[][] ROWS = {
            {FrgramPrefs.REELS_AUTHOR_TOP, "Reels author row at top",
                    "Moves the profile picture, username and Follow button to the top"},
    };

    private FrgramSettings() {}

    public static void show(final Activity activity) {
        try {
            int pad = (int) (20 * activity.getResources().getDisplayMetrics().density);
            LinearLayout list = new LinearLayout(activity);
            list.setOrientation(LinearLayout.VERTICAL);
            list.setPadding(pad, pad / 2, pad, 0);

            for (final String[] row : ROWS) {
                CheckBox box = new CheckBox(activity);
                box.setText(row[1]);
                box.setChecked(FrgramPrefs.isEnabled(row[0]));
                box.setOnCheckedChangeListener((button, checked) ->
                        FrgramPrefs.setEnabled(activity, row[0], checked));
                list.addView(box);

                TextView summary = new TextView(activity);
                summary.setText(row[2]);
                summary.setPadding(pad * 2 / 3, 0, 0, pad / 2);
                list.addView(summary);
            }

            new AlertDialog.Builder(activity)
                    .setTitle("FRgram")
                    .setView(list)
                    .setMessage("Restart Instagram after changing a switch.")
                    .setPositiveButton("Done", null)
                    .show();
        } catch (Throwable ignored) {
        }
    }
}
