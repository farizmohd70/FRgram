package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch

private const val OVERLAY_BLUR_FIX_CLASS = "Lapp/frgram/extension/instagram/OverlayBlurFix;"
private const val HUSHGRAM_WATCH_AGAIN_CLASS = "Lapp/hushgram/extension/instagram/feed/WatchAgain;"

@Suppress("unused")
val overlayBlurFixPatch = bytecodePatch(
    name = "Watch again & feedback blur",
    description = "Styles the Watch again button as a centered themed pill with subtle post blur, replays the reel in the feed, instead of opening Reels, on a tap anywhere on the Watch again screen, and adds frosted background blur with bright readable text to Not interested and Don't suggest feedback screens.",
    default = true
) {
    category("Feed")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate(
            "Watch again & feedback blur",
            "install",
            OVERLAY_BLUR_FIX_CLASS
        )

    }

    // After every other patch, so HushGram's own hooks are seen whichever ran first.
    finalize {
        replayWatchAgainHere()

        // HushGram's switch for the same replay is held on while its patch is applied.
        mutableClassDefByOrNull(HUSHGRAM_WATCH_AGAIN_CLASS)?.methods
            ?.filter {
                it.returnType == "Z" && it.implementation != null &&
                    (it.name == "wanted" || it.name == "replayHere" || it.name == "inFeed")
            }
            ?.forEach {
                it.addInstructions(
                    0,
                    """
                        const/4 v0, 0x1
                        return v0
                    """.trimIndent(),
                )
            }
    }
}
