package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.bytecodePatch

private const val OVERLAY_BLUR_FIX_CLASS = "Lapp/frgram/extension/instagram/OverlayBlurFix;"

@Suppress("unused")
val overlayBlurFixPatch = bytecodePatch(
    name = "Watch again & feedback blur",
    description = "Styles the Watch again button as a centered themed pill with subtle post blur, and adds frosted background blur with bright readable text to Not interested and Don't suggest feedback screens.",
    default = true
) {
    category("Feed")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate(
            "Watch again & feedback blur",
            "install",
            OVERLAY_BLUR_FIX_CLASS
        )
    }
}
