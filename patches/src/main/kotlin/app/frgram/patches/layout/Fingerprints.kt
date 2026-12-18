package app.frgram.patches.layout

import app.morphe.patcher.Fingerprint

/**
 * TODO: Reels author row (profile picture, username, Follow). In 459.0.0.47.68 it is a Jetpack
 * Compose function, obfuscated as LX/0KQk.A0o(Composer). Match on the stable string
 * "clips_author_info_username_component" and the id 0x7f0b0b4b, never on the obfuscated name.
 */
object ReelsAuthorRowFingerprint : Fingerprint(
    // definingClass, returnType, parameters and filters go here.
)
