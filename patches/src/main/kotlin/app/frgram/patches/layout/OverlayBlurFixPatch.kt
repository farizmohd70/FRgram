package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.mutableClassDefByOrNull
import app.morphe.patcher.patch.patch
import app.morphe.patches.instagram.feed.watchagain.watchAgainInFeedPatch
import app.morphe.patches.instagram.misc.extension.instagramExtensionPatch

private const val OVERLAY_BLUR_FIX_CLASS = "Lapp/frgram/extension/instagram/OverlayBlurFix;"
private const val HUSHGRAM_WATCH_AGAIN_CLASS = "Lapp/hushgram/extension/instagram/feed/WatchAgain;"

@Suppress("unused")
val overlayBlurFixPatch = patch(
    name = "Watch again & feedback blur",
    description = "Styles the Watch again button as a centered themed pill with subtle post blur, keeps Watch again replaying inside the feed instead of opening Reels, and adds frosted background blur with bright readable text to Not interested and Don't suggest feedback screens.",
    default = true
) {
    category("Feed")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(instagramExtensionPatch, frgramSettingsPatch, watchAgainInFeedPatch)

    execute {
        hookInstagramOnCreate(
            "Watch again & feedback blur",
            "install",
            OVERLAY_BLUR_FIX_CLASS
        )

        // Ensure HushGram's WatchAgain always replays directly inside the feed instead of
        // navigating to the Reels viewer when Watch again is tapped.
        // Bytecode check of classes39.dex confirmed:
        //   wanted()Z                         -> true when "Watch again in the feed" is enabled
        //   replayHere([BooleanSupplier])Z    -> returns wanted()
        //   inFeed(I[, BooleanSupplier])Z     -> returns true when p0 != 0 OR wanted() is true
        val watchAgain = mutableClassDefByOrNull(HUSHGRAM_WATCH_AGAIN_CLASS)
        if (watchAgain != null) {
            val forceTrue = """
                const/4 v0, 0x1
                return v0
            """.trimIndent()
            watchAgain.methods
                .filter {
                    it.returnType == "Z" &&
                        it.implementation != null &&
                        (it.name == "wanted" || it.name == "replayHere" || it.name == "inFeed")
                }
                .forEach { method ->
                    method.addInstructions(0, forceTrue)
                }
        }
    }
}
