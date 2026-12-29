package app.frgram.patches.layout

import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.Opcode

private const val INSTAGRAM_APPLICATION = "Lcom/instagram/app/InstagramAppShell;"
private const val OVERLAY_CLASS = "Lapp/frgram/extension/instagram/ReelsButtonOverlay;"

@Suppress("unused")
private fun scrappedReelsButtonLayoutPatch() = bytecodePatch(
    name = "Reels button layout editor",
    description = "Allows moving, resizing, hiding, and customizing Reels action buttons in a PUBG-style live preview editor.",
    default = true
) {
    category("Layout / Reels")
    compatibleWith(COMPATIBILITY_INSTAGRAM)

    extendWith("extensions/extension.mpe")

    execute {
        val onCreate = findApplicationOnCreate()
        val returns = onCreate.implementation!!.instructions.withIndex()
            .filter { it.value.opcode == Opcode.RETURN_VOID }
            .map { it.index }
        if (returns.isEmpty()) {
            throw PatchException("Reels button layout editor: $INSTAGRAM_APPLICATION->onCreate never returns")
        }
        returns.asReversed().forEach { index ->
            onCreate.addInstructions(
                index,
                "invoke-static/range { p0 .. p0 }, $OVERLAY_CLASS->install(Landroid/content/Context;)V"
            )
        }
    }
}

private fun BytecodePatchContext.findApplicationOnCreate() = generateSequence(INSTAGRAM_APPLICATION) { current ->
    classDefByOrNull(current)?.superclass
}.mapNotNull { mutableClassDefByOrNull(it) }
    .firstNotNullOfOrNull { cls ->
        cls.methods.singleOrNull {
            it.name == "onCreate" && it.returnType == "V" && it.parameterTypes.isEmpty() && it.implementation != null
        }
    } ?: throw PatchException("Reels button layout editor: could not find $INSTAGRAM_APPLICATION->onCreate()V")
