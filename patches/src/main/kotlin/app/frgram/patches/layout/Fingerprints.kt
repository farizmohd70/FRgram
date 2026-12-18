package app.frgram.patches.layout

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.literal
import app.morphe.patcher.methodCall
import app.morphe.patcher.string

/**
 * Instagram 459.0.0.47.68, obfuscated as LX/0KQk.A0o(Composer).
 *
 * Builds the Reels author row (profile picture, username, Follow). Its modifier chain starts with
 * the test tag "clips_author_info_component" and the view id 0x7f0b0b49 (2131430217), then
 * A0Q (click handling), A0N, and finally Modifier.then() (LX/00bC.A00). The result of that last
 * call, stored in v11, is the finished chain for the row.
 */
object ReelsAuthorRowFingerprint : Fingerprint(
    returnType = "L",
    filters = listOf(
        string("clips_author_info_component"),
        literal(2131430217),
        methodCall(definingClass = "LX/07ni;", name = "A0Q"),
        methodCall(definingClass = "LX/07ni;", name = "A0N"),
        methodCall(definingClass = "LX/00bC;", name = "A00"),
    )
)
