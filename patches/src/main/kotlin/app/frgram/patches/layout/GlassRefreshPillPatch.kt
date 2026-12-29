package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.bytecodePatch

@Suppress("unused")
val glassRefreshPillPatch = bytecodePatch(
    name = "Glass refresh pill",
    description = "Restyles HushGram's Refresh this list? popup into a floating glass pill above the bottom nav bar.",
    default = true
) {
    category("Layout / Feed")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate("Glass refresh pill", "installGlassRefreshPill")
    }
}
