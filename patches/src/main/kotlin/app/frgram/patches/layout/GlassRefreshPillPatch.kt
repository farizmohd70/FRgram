package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.patch
import app.morphe.patches.instagram.feed.confirm.askBeforeRefreshPatch
import app.morphe.patches.instagram.misc.extension.instagramExtensionPatch

@Suppress("unused")
val glassRefreshPillPatch = patch(
    name = "Glass refresh pill",
    description = "Merged with HushGram's Ask before a refresh: asks to confirm before pull-to-refresh or tab re-tap, and restyles the prompt into a floating glass pill above the bottom nav bar. Configured in FRgram settings.",
    default = true
) {
    category("Layout / Feed")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(instagramExtensionPatch, frgramSettingsPatch, askBeforeRefreshPatch)

    execute {
        hookInstagramOnCreate("Glass refresh pill", "installGlassRefreshPill")
    }
}
