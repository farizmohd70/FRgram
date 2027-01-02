package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.bytecodePatch

private const val CARD_POSTS_CLASS = "Lapp/frgram/extension/instagram/CardPosts;"

@Suppress("unused")
val cardPostsPatch = bytecodePatch(
    name = "Card Posts",
    description = "Shows each feed post as a rounded card with a blurred background taken from its media.",
    default = true
) {
    category("Feed")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate("Card Posts", "install", CARD_POSTS_CLASS)
    }
}
