package app.frgram.patches.layout

import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.morphe.patcher.patch.patch

@Suppress("unused")
val reelsAuthorRowToTopPatch = patch(
    name = "Move Reels author row to top",
    description = "Moves the author row (picture, username, Follow) in the Reels viewer to the top center.",
    default = true
) {
    compatibleWith(COMPATIBILITY_INSTAGRAM)

    extendWith("extensions/extension.mpe")

    execute {
        // TODO: hook ReelsAuthorRowFingerprint and offset the row's Modifier to the top center.
    }
}
