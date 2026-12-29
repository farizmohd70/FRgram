package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.bytecodePatch

@Suppress("unused")
private fun scrappedStabilizeReelsSeekbarPatch() = bytecodePatch(
    name = "Stabilize Reels seekbar",
    description = "Prevents HushGram's Reels seekbar from jumping while scrolling vertically.",
    default = true
) {
    category("Layout / Reels")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate("Stabilize Reels seekbar", "installSeekbarStabilizer")
    }
}
