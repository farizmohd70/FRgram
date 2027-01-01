package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.bytecodePatch

private const val REELS_SHEET_LOCK_CLASS = "Lapp/frgram/extension/instagram/ReelsSheetLock;"

@Suppress("unused")
private fun scrappedReelsSheetLockPatch() = bytecodePatch(
    name = "Lock Reels sheets at half screen",
    description = "Keeps Reels comment, share, likes/plays, options, and save sheets at half-screen while scrolling, expanding only when swiping up the top bar handle.",
    default = true
) {
    category("Layout / Reels")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate("Lock Reels sheets at half screen", "install", REELS_SHEET_LOCK_CLASS)
    }
}
