package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.patch.bytecodePatch

private const val PROFILE_COVER_CLASS = "Lapp/frgram/extension/instagram/ProfileCover;"

@Suppress("unused")
val profileCoverPatch = bytecodePatch(
    name = "Cover photo on profiles",
    description = "Adds a faded cover photo from the profile's first post behind the header, scales up the name, puts counts on one line, styles action buttons as pills, and blurs the top bar on scroll.",
    default = true
) {
    category("Profile")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate("Cover photo on profiles", "installCover", PROFILE_COVER_CLASS)
    }
}
