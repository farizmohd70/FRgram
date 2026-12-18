package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch

private const val EXTENSION_CLASS = "Lapp/frgram/extension/instagram/ReelsLayout;"

@Suppress("unused")
val reelsAuthorRowToTopPatch = patch(
    name = "Move Reels author row to top",
    description = "Moves the author row (picture, username, Follow) in the Reels viewer to the top.",
    default = true
) {
    compatibleWith(COMPATIBILITY_INSTAGRAM)

    dependsOn(frgramSettingsPatch)

    extendWith("extensions/extension.mpe")

    execute {
        // The last filter is the call that finishes the row's modifier chain. The next
        // instruction is move-result-object v11, so insert after that.
        val index = ReelsAuthorRowFingerprint.instructionMatches.last().index + 2

        ReelsAuthorRowFingerprint.method.addInstructions(
            index,
            """
                invoke-static { v11 }, $EXTENSION_CLASS->adjustAuthorRow(Ljava/lang/Object;)Ljava/lang/Object;
                move-result-object v11
                check-cast v11, LX/00bC;
            """
        )
    }
}
