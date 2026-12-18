package app.frgram.extension.settings;

import android.content.Context;
import android.view.View;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Builds the list of switches, one per FRgram patch. Changes apply after Instagram restarts. */
public final class FrgramSettings {

    private static final String[][] ROWS = {
            {FrgramPrefs.REELS_AUTHOR_TOP, "Reels author row at top",
                    "Moves the profile picture, username and Follow button to the top"},
    };

    private FrgramSettings() {}

    public static View buildContent(final Context context) {
        float density = context.getResources().getDisplayMetrics().density;
        int pad = (int) (20 * density);

        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        list.setPadding(pad, pad, pad, pad);

        TextView note = new TextView(context);
        note.setText("Restart Instagram after changing a switch.");
        note.setPadding(0, 0, 0, pad);
        list.addView(note);

        for (final String[] row : ROWS) {
            CheckBox box = new CheckBox(context);
            box.setText(row[1]);
            box.setChecked(FrgramPrefs.isEnabled(row[0]));
            box.setOnCheckedChangeListener((button, checked) ->
                    FrgramPrefs.setEnabled(context, row[0], checked));
            list.addView(box);

            TextView summary = new TextView(context);
            summary.setText(row[2]);
            summary.setPadding(pad * 2 / 3, 0, 0, pad / 2);
            list.addView(summary);
        }

        ScrollView scroll = new ScrollView(context);
        scroll.addView(list);
        return scroll;
    }
}
