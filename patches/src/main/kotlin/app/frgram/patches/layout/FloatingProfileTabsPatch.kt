package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.bytecodePatch

private const val PROFILE_COVER_CLASS = "Lapp/frgram/extension/instagram/ProfileCover;"

@Suppress("unused")
val floatingProfileTabsPatch = bytecodePatch(
    name = "Floating profile tabs",
    description = "Turns scrolled profile tabs into a floating glass pill following your FRgram Menu theme (Frosted Dark/Light/Auto or Solid Instagram/AMOLED).",
    default = true
) {
    category("Profile")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate("Floating profile tabs", "installTabs", PROFILE_COVER_CLASS)
    }
}
