package app.frgram.extension.settings;

import android.app.Activity;
import android.os.Bundle;

/** Opened from the FRgram launcher icon. Shows one switch per FRgram patch. */
public class FrgramSettingsActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("FRgram");
        setContentView(FrgramSettings.buildContent(this));
    }
}
