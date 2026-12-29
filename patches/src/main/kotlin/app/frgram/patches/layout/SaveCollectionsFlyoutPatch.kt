package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.bytecodePatch

private const val SAVE_COLLECTIONS_FLYOUT_CLASS = "Lapp/frgram/extension/instagram/SaveCollectionsFlyout;"

@Suppress("unused")
val saveCollectionsFlyoutPatch = bytecodePatch(
    name = "Save collections flyout",
    description = "Replaces the Save to collection bottom sheet with a 4x2 Menu-themed flyout anchored near the Save button (Feed, Reels, and everywhere Save is available). Supports drag-to-save on long press or tap/scroll when released.",
    default = true
) {
    category("Menus")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate("Save collections flyout", "install", SAVE_COLLECTIONS_FLYOUT_CLASS)
    }
}
