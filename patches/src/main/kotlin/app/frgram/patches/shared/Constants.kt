package app.frgram.patches.shared

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.mutableClassDefByOrNull
import app.morphe.patches.shared.compat.AppCompatibilities
import com.android.tools.smali.dexlib2.Opcode

object Constants {
    private const val INSTAGRAM_APPLICATION = "Lcom/instagram/app/InstagramAppShell;"
    private const val FIX_CLASS = "Lapp/frgram/extension/instagram/HushGramRowFix;"

    val COMPATIBILITY_INSTAGRAM = AppCompatibilities.instagram().single()

    internal fun hookInstagramOnCreate(
        patchName: String,
        methodName: String,
        targetClass: String = FIX_CLASS
    ) {
        val onCreate = generateSequence(INSTAGRAM_APPLICATION) { current ->
            classDefByOrNull(current)?.superclass
        }.mapNotNull { mutableClassDefByOrNull(it) }
            .firstNotNullOfOrNull { cls ->
                cls.methods.singleOrNull {
                    it.name == "onCreate" && it.returnType == "V" && it.parameterTypes.isEmpty() && it.implementation != null
                }
            } ?: throw PatchException("$patchName: could not find $INSTAGRAM_APPLICATION->onCreate()V")

        val returns = onCreate.implementation!!.instructions.withIndex()
            .filter { it.value.opcode == Opcode.RETURN_VOID }
            .map { it.index }
        if (returns.isEmpty()) {
            throw PatchException("$patchName: $INSTAGRAM_APPLICATION->onCreate never returns")
        }
        returns.asReversed().forEach { index ->
            onCreate.addInstructions(
                index,
                "invoke-static/range { p0 .. p0 }, $targetClass->$methodName(Landroid/content/Context;)V"
            )
        }
    }
}
