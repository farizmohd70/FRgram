package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.bytecodePatch

private const val COMMENT_LIKE_ANIMATION_CLASS = "Lapp/frgram/extension/instagram/CommentLikeAnimation;"

@Suppress("unused")
val commentLikeAnimationPatch = bytecodePatch(
    name = "Comment like animation",
    description = "Small comment-sized heart rises ~1 inch above the comment like button and bursts with the same hollow liquid pop as Stories. Unliking reverses the burst, splits into 2 tiny halves, and drops them near the button. Comments only.",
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
