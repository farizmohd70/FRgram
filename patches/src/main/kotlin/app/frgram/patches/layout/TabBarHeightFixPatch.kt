package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.bytecodePatch

private const val TAB_BAR_HEIGHT_FIX_CLASS = "Lapp/frgram/extension/instagram/TabBarHeightFix;"

@Suppress("unused")
private fun scrappedTabBarHeightFixPatch() = bytecodePatch(
    name = "Fix HushGram tab bar height",
    description = "Makes HushGram's Tab bar height setting (Slim, Compact, Standard, Tall, Extra tall) work reliably on Instagram 459.",
    default = true
) {
    category("Layout / Navigation")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate("Fix HushGram tab bar height", "install", TAB_BAR_HEIGHT_FIX_CLASS)
    }
}
