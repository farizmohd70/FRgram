package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.bytecodePatch

private const val CUSTOM_LOADING_SPINNER_CLASS = "Lapp/frgram/extension/instagram/CustomLoadingSpinner;"

@Suppress("unused")
val customLoadingSpinnerPatch = bytecodePatch(
    name = "Custom loading spinner",
    description = "Replaces Instagram's loading spinners with the 5-ring concentric dot ripple animation following HushGram's live accent colour.",
    default = true
) {
    category("Appearance")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate("Custom loading spinner", "install", CUSTOM_LOADING_SPINNER_CLASS)
    }
}
