package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.patch
import app.morphe.patches.instagram.misc.extension.instagramExtensionPatch

@Suppress("unused")
val minimalStoryReplyPatch = patch(
    name = "Minimal Story reply bar",
    description = "Removes the Story reply box outline, adds a square message icon, and enlarges muted Send message text.",
    default = true
) {
    category("Layout / Stories")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(instagramExtensionPatch, frgramSettingsPatch)

    execute {
        hookInstagramOnCreate("Minimal Story reply bar", "installStoryReplyUi")
    }
}
