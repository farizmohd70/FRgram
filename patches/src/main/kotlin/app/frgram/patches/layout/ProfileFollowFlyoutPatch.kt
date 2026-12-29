package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.bytecodePatch

private const val STORY_FLYOUT_CLASS = "Lapp/frgram/extension/instagram/StoryFlyoutMenu;"

@Suppress("unused")
val profileFollowFlyoutPatch = bytecodePatch(
    name = "Profile Following flyout",
    description = "Replaces the Profile 'Following' bottom sheet with a slim frosted-glass flyout menu anchored to the Following button.",
    default = true
) {
    category("Menus")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate("Profile Following flyout", "installFollow", STORY_FLYOUT_CLASS)
    }
}
