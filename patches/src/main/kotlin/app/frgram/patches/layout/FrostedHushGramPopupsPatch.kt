package app.frgram.patches.layout

// Disabled/removed from bundle per user request (kept on disk without deleting).
/*
import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.patch
import app.morphe.patches.instagram.misc.extension.instagramExtensionPatch

private const val FROSTED_MENUS_CLASS = "Lapp/frgram/extension/instagram/FrostedGlassMenus;"

@Suppress("unused")
val frostedHushGramPopupsPatch = patch(
    name = "Frosted HushGram popups",
    description = "Restyles HushGram's popup dialogs with a frosted glass blur matching the floating navigation bar.",
    default = true
) {
    category("Menus")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(instagramExtensionPatch, frgramSettingsPatch)

    execute {
        hookInstagramOnCreate("Frosted HushGram popups", "installPopups", FROSTED_MENUS_CLASS)
    }
}
*/
