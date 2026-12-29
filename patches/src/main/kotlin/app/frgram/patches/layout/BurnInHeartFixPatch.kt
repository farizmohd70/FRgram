package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.bytecodePatch

private const val BURN_IN_HEART_FIX_CLASS = "Lapp/frgram/extension/instagram/BurnInHeartFix;"

@Suppress("unused")
private fun scrappedBurnInHeartFixPatch() = bytecodePatch(
    name = "Fix Burn-in guard like heart",
    description = "Keeps the Reels double-tap like heart animation at full brightness while HushGram's Burn-in guard dims the surrounding controls.",
    default = true
) {
    category("Layout / Reels")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate("Fix Burn-in guard like heart", "install", BURN_IN_HEART_FIX_CLASS)
    }
}
