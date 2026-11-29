package app.frgram.patches.shared

import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.patch.document
import app.morphe.patcher.patch.patch

@Suppress("unused")
val frgramPatch = patch(
    name = "FRgram",
    description = "Reels and Story layout tweaks with a Material You settings screen (separate FRgram icon).",
    default = true
) {
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    extendWith("extensions/extension.mpe")

    execute {
        // Start the layout code with the app.
        AppShellOnCreateFingerprint.method.addInstruction(
            0,
            "invoke-static {p0}, Lapp/frgram/extension/FrgramLayout;->install(Landroid/app/Application;)V"
        )

        // Add the settings screen as its own launcher entry.
        document("AndroidManifest.xml").use { doc ->
            val application = doc.getElementsByTagName("application").item(0)
            val activity = doc.createElement("activity").apply {
                setAttribute("android:name", "app.frgram.extension.FrgramSettingsActivity")
                setAttribute("android:label", "FRgram")
                setAttribute("android:exported", "true")
                setAttribute("android:theme", "@android:style/Theme.DeviceDefault.DayNight")
            }
            val filter = doc.createElement("intent-filter")
            filter.appendChild(doc.createElement("action").apply {
                setAttribute("android:name", "android.intent.action.MAIN")
            })
            filter.appendChild(doc.createElement("category").apply {
                setAttribute("android:name", "android.intent.category.LAUNCHER")
            })
            activity.appendChild(filter)
            application.appendChild(activity)
        }
    }
}
