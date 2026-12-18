package app.frgram.patches.settings

import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.patch

private const val SETTINGS_ACTIVITY = "app.frgram.extension.settings.FrgramSettingsActivity"

@Suppress("unused")
val frgramSettingsPatch = patch(
    name = "FRgram settings",
    description = "Adds a FRgram icon to the launcher that opens switches for the FRgram patches.",
    default = true
) {
    compatibleWith(COMPATIBILITY_INSTAGRAM)

    extendWith("extensions/extension.mpe")

    execute {
        document("AndroidManifest.xml").use { manifest ->
            val application = manifest.getElementsByTagName("application").item(0)

            val activity = manifest.createElement("activity")
            activity.setAttribute("android:name", SETTINGS_ACTIVITY)
            activity.setAttribute("android:label", "FRgram")
            activity.setAttribute("android:exported", "true")
            activity.setAttribute("android:theme", "@android:style/Theme.DeviceDefault")

            val filter = manifest.createElement("intent-filter")
            val action = manifest.createElement("action")
            action.setAttribute("android:name", "android.intent.action.MAIN")
            val category = manifest.createElement("category")
            category.setAttribute("android:name", "android.intent.category.LAUNCHER")
            filter.appendChild(action)
            filter.appendChild(category)
            activity.appendChild(filter)

            application.appendChild(activity)
        }
    }
}
