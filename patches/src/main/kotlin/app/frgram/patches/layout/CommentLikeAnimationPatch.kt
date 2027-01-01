package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.bytecodePatch

private const val COMMENT_LIKE_ANIMATION_CLASS = "Lapp/frgram/extension/instagram/CommentLikeAnimation;"

@Suppress("unused")
val commentLikeAnimationPatch = bytecodePatch(
    name = "Comment like animation",
    description = "Liking a comment flies a small heart straight to the top of the comment sheet and pops it with a hollow liquid burst. Unliking reverses the burst at the top, splits into 2 halves, and falls to the bottom of the screen. Comments only.",
    default = true
) {
    category("Layout / Comments")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate(
            "Comment like animation",
            "install",
            COMMENT_LIKE_ANIMATION_CLASS
        )
    }
}
