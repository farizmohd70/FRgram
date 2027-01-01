package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.mutableClassDefByOrNull
import app.morphe.patcher.patch.patch
import app.morphe.patches.instagram.misc.extension.instagramExtensionPatch

private const val IOS_LIKE_ANIMATION_CLASS = "Lapp/frgram/extension/instagram/IosLikeAnimation;"
private const val LIKE_ACTION_VIEW_CLASS = "Lcom/instagram/ui/mediaactions/LikeActionView;"

@Suppress("unused")
val iosLikeAnimationPatch = patch(
    name = "iOS like animation",
    description = "Completely removes Instagram's default center heart animation and replaces it with an authentic iOS-style gradient spring heart, rapid-tap combo growth, fly-to-top exit, and crisp haptic tick.",
    default = true
) {
    category("Feed")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(instagramExtensionPatch, frgramSettingsPatch)

    execute {
        hookInstagramOnCreate(
            "iOS like animation",
            "install",
            IOS_LIKE_ANIMATION_CLASS
        )

        // Permanently disable Instagram's & HushGram's default center heart animation
        // directly in LikeActionView bytecode so zero frames can ever be drawn.
        val likeActionView = mutableClassDefByOrNull(LIKE_ACTION_VIEW_CLASS)
        if (likeActionView != null) {
            listOf("F6I", "F6J", "F69", "onAnimationStart", "setUpCustomLikesAnimation").forEach { name ->
                likeActionView.methods
                    .firstOrNull { it.name == name && it.returnType == "V" && it.implementation != null }
                    ?.addInstructions(0, "return-void")
            }
            likeActionView.methods
                .firstOrNull {
                    it.name == "onMeasure" &&
                        it.returnType == "V" &&
                        it.parameterTypes.size == 2 &&
                        it.implementation != null
                }
                ?.addInstructions(
                    0,
                    """
                        const/4 v0, 0x0
                        invoke-virtual { p0, v0, v0 }, Landroid/view/View;->setMeasuredDimension(II)V
                        return-void
                    """.trimIndent()
                )
        }
    }
}
