package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.bytecodePatch

private const val REELS_AUTO_CLEAR_CLASS = "Lapp/frgram/extension/instagram/ReelsAutoClear;"

@Suppress("unused")
val reelsAutoClearPatch = bytecodePatch(
    name = "Reels clear themselves",
    description = "Fades out Reels buttons and overlay after a chosen delay (1s to 15s) so you can watch uninterrupted. Tap to bring controls back.",
    default = true
) {
    category("Reels")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate("Reels clear themselves", "install", REELS_AUTO_CLEAR_CLASS)
    }
}
