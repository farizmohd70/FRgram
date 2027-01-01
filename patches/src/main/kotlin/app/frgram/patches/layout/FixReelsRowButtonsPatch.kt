package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.patch
import app.morphe.patches.instagram.misc.extension.instagramExtensionPatch

@Suppress("unused")
val fixReelsRowButtonsPatch = patch(
    name = "Fix HushGram Reels row buttons",
    description = "Lowers HushGram's Reels button row to the username line, keeps the menu button visible, and adds Reels Row Position sliders.",
    default = true
) {
    category("Layout / Reels")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(instagramExtensionPatch, frgramSettingsPatch)

    execute {
        hookInstagramOnCreate("Fix HushGram Reels row buttons", "installReelsRowFix")
    }
}
