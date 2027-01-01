package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.patch
import app.morphe.patches.instagram.misc.extension.instagramExtensionPatch

private const val REELS_OVERLAY_FIX_CLASS = "Lapp/frgram/extension/instagram/ReelsOverlayPositionFix;"

@Suppress("unused")
val reelsFullscreenExitPatch = patch(
    name = "Move Reels fullscreen exit button",
    description = "Moves the Reels fullscreen exit button up so it sits cleanly above HushGram's seekbar and duration label instead of behind them.",
    default = true
) {
    category("Reels")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(instagramExtensionPatch, frgramSettingsPatch)

    execute {
        hookInstagramOnCreate(
            "Move Reels fullscreen exit button",
            "installFullscreenExit",
            REELS_OVERLAY_FIX_CLASS
        )
    }
}
