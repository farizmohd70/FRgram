package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.bytecodePatch

private const val IOS_LIKE_ANIMATION_CLASS = "Lapp/frgram/extension/instagram/IosLikeAnimation;"

@Suppress("unused")
val iosLikeAnimationPatch = bytecodePatch(
    name = "iOS like animation",
    description = "Replaces double-tap and like button animations with an authentic iOS-style gradient spring heart, gentle tilt, float-up fade-out, and crisp haptic tick.",
    default = true
) {
    category("Feed")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate(
            "iOS like animation",
            "install",
            IOS_LIKE_ANIMATION_CLASS
        )
    }
}
