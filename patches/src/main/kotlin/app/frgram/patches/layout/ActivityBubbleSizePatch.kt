package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.patch
import app.morphe.patches.instagram.misc.extension.instagramExtensionPatch

private const val ACTIVITY_BUBBLE_SIZE_CLASS = "Lapp/frgram/extension/instagram/ActivityBubbleSize;"

@Suppress("unused")
val activityBubbleSizePatch = patch(
    name = "Activity bubble size",
    description = "Changes the size of Feed activity bubbles (like, repost, etc.) with a 4-size dropdown selector (1 bigger, 3 smaller).",
    default = true
) {
    category("Feed")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(instagramExtensionPatch, frgramSettingsPatch)

    execute {
        hookInstagramOnCreate(
            "Activity bubble size",
            "install",
            ACTIVITY_BUBBLE_SIZE_CLASS
        )
    }
}
