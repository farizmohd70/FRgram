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
    description = "Styles the Watch again button as a centered themed pill with subtle post blur, keeps Watch again replaying inside the feed instead of opening Reels, and adds frosted background blur with bright readable text to Not interested and Don't suggest feedback screens.",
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

        // Ensure HushGram's WatchAgain always replays directly inside the feed instead of
        // navigating to the Reels viewer when Watch again is tapped.
        val watchAgain = mutableClassDefByOrNull(HUSHGRAM_WATCH_AGAIN_CLASS)
        if (watchAgain != null) {
            watchAgain.methods
                .firstOrNull {
                    it.name == "replayHere" &&
                        it.parameterTypes.isEmpty() &&
                        it.returnType == "Z" &&
                        it.implementation != null
                }
                ?.addInstructions(
                    0,
                    """
                        const/4 v0, 0x1
                        return v0
                    """.trimIndent()
                )
            watchAgain.methods
                .firstOrNull {
                    it.name == "inFeed" &&
                        it.parameterTypes.size == 1 &&
                        it.parameterTypes[0].toString() == "I" &&
                        it.returnType == "Z" &&
                        it.implementation != null
                }
                ?.addInstructions(
                    0,
                    """
                        const/4 v0, 0x0
                        return v0
                    """.trimIndent()
                )
        }
    }
}
