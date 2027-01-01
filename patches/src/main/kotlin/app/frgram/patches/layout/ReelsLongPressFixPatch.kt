package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.bytecodePatch

private const val REELS_LONG_PRESS_FIX_CLASS = "Lapp/frgram/extension/instagram/ReelsLongPressFix;"

@Suppress("unused")
val reelsLongPressFixPatch = bytecodePatch(
    name = "Fix HushGram Reels long-press buttons",
    description = "Copies MyInsta's fan-out menu interaction onto HushGram's floating Reels long-press buttons: smooth entrance, radial drag-to-highlight with haptics, hover-to-open speed choices, and release-to-select.",
    default = true
) {
    category("Layout / Reels")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate("Fix HushGram Reels long-press buttons", "install", REELS_LONG_PRESS_FIX_CLASS)
    }
}
