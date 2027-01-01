package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.bytecodePatch

private const val STORY_LIKE_ANIMATION_CLASS = "Lapp/frgram/extension/instagram/StoryLikeAnimation;"

@Suppress("unused")
val storyLikeAnimationPatch = bytecodePatch(
    name = "Story like animation",
    description = "Launches a heart inside a glossy bubble from the Story like button, flies it up to the middle of the screen, and pops it with expanding rings and sparkling droplets. Stories only.",
    default = true
) {
    category("Layout / Stories")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate(
            "Story like animation",
            "install",
            STORY_LIKE_ANIMATION_CLASS
        )
    }
}
