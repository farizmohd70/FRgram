package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.patch
import app.morphe.patches.instagram.misc.extension.instagramExtensionPatch
import app.morphe.patches.instagram.reels.tapvolume.reelTapAndVolumePatch

private const val REELS_LONG_PRESS_FIX_CLASS = "Lapp/frgram/extension/instagram/ReelsLongPressFix;"

@Suppress("unused")
val reelsLongPressFixPatch = patch(
    name = "Fix HushGram Reels long-press buttons",
    description = "Merged with HushGram's Floating buttons on a long press: pauses the reel while floating buttons are open and adds smooth fan-out entrance, radial drag-to-highlight with haptics, hover-to-open speed choices, and release-to-select. Configured in FRgram settings.",
    default = true
) {
    category("Layout / Reels")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(instagramExtensionPatch, frgramSettingsPatch, reelTapAndVolumePatch)

    execute {
        hookInstagramOnCreate("Fix HushGram Reels long-press buttons", "install", REELS_LONG_PRESS_FIX_CLASS)
    }
}
