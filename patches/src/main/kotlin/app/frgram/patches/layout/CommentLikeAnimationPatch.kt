package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.bytecodePatch

private const val COMMENT_LIKE_ANIMATION_CLASS = "Lapp/frgram/extension/instagram/CommentLikeAnimation;"

@Suppress("unused")
val commentLikeAnimationPatch = bytecodePatch(
    name = "Comment like animation",
    description = "Liking a comment blooms 5 tiny hearts like a flower above the button. Unliking brings a tiny heart back, splits it into 2 pieces, and drops them gently near the button. Comments only.",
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
