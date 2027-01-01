package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.patch
import app.morphe.patches.instagram.misc.extension.instagramExtensionPatch

private const val PROFILE_MENU_CLEANUP_CLASS = "Lapp/frgram/extension/instagram/ProfileMenuCleanup;"

@Suppress("unused")
val profileMenuCleanupPatch = patch(
    name = "Clean profile menu",
    description = "Removes duplicate HushGram profile extras from Instagram's default profile menu when HushGram's Profile extras header button is enabled.",
    default = true
) {
    category("Menus")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(instagramExtensionPatch, frgramSettingsPatch)

    execute {
        hookInstagramOnCreate("Clean profile menu", "install", PROFILE_MENU_CLEANUP_CLASS)
    }
}
