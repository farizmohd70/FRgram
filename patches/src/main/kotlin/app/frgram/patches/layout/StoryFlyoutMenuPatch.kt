package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.patch
import app.morphe.patches.instagram.misc.extension.instagramExtensionPatch

private const val STORY_FLYOUT_CLASS = "Lapp/frgram/extension/instagram/StoryFlyoutMenu;"

@Suppress("unused")
val storyFlyoutMenuPatch = patch(
    name = "Story flyout menu",
    description = "Replaces the 'About this story' bottom sheet with a slim frosted-glass flyout menu anchored to the Story menu button.",
    default = true
) {
    category("Stories")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(instagramExtensionPatch, frgramSettingsPatch)

    execute {
        hookInstagramOnCreate("Story flyout menu", "install", STORY_FLYOUT_CLASS)
    }
}
