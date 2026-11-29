package app.frgram.patches.shared

import app.morphe.patcher.Fingerprint

object AppShellOnCreateFingerprint : Fingerprint(
    definingClass = "Lcom/instagram/app/InstagramAppShell;",
    name = "onCreate",
    returnType = "V",
    parameters = listOf()
)
