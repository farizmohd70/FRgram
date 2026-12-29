package app.frgram.patches.layout

// Disabled/removed from bundle per user request (kept on disk without deleting).
/*
import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.bytecodePatch

private const val FROSTED_MENUS_CLASS = "Lapp/frgram/extension/instagram/FrostedGlassMenus;"

@Suppress("unused")
val frostedFlyoutMenusPatch = bytecodePatch(
    name = "Frosted flyout menus",
    description = "Restyles all Instagram and HushGram flyout menus with a frosted glass blur matching the floating navigation bar.",
    default = true
) {
    category("Menus")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate("Frosted flyout menus", "installFlyouts", FROSTED_MENUS_CLASS)
    }
}
*/
