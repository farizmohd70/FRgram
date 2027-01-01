package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.bytecodePatch

private const val REELS_OVERLAY_FIX_CLASS = "Lapp/frgram/extension/instagram/ReelsOverlayPositionFix;"

@Suppress("unused")
val reelsSpeedHintPatch = bytecodePatch(
    name = "Move Reels 2x speed hint",
    description = "Moves the \"Slide down to lock 2x speed\" indicator up so it does not overlap the Reels seekbar.",
    default = true
) {
    category("Reels")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate(
            "Move Reels 2x speed hint",
            "installSpeedHint",
            REELS_OVERLAY_FIX_CLASS
        )
    }
}
