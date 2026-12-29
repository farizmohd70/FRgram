package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.bytecodePatch

private const val HOME_FEED_KEEP_CLASS = "Lapp/frgram/extension/instagram/HomeFeedKeep;"

@Suppress("unused")
private fun scrappedKeepHomeFeedPatch() = bytecodePatch(
    name = "Keep Home feed position",
    description = "Prevents the Home feed from snapping up and hiding Stories under the blurred top bar when returning from other sections.",
    default = true
) {
    category("Feed")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate("Keep Home feed position", "install", HOME_FEED_KEEP_CLASS)
    }
}
