package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.immutable.instruction.ImmutableInstruction21s

private const val FIX_CLASS = "Lapp/frgram/extension/instagram/ReelAboveCommentsFix;"
private const val HUSH_REEL_ABOVE_COMMENTS = "Lapp/hushgram/extension/instagram/reels/ReelAboveComments;"

@Suppress("unused")
val reelAboveCommentsFixPatch = bytecodePatch(
    name = "Fix comments under landscape reels",
    description = "Stabilizes HushGram's 'Move comments up to the reel' so landscape reels sit flush and still without bouncing back down or clipping, while keeping swipe-down dismiss normal.",
    default = true
) {
    category("Comments")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate("Fix comments under landscape reels", "install", FIX_CLASS)

        val hush = mutableClassDefByOrNull(HUSH_REEL_ABOVE_COMMENTS) ?: return@execute
        for (method in hush.methods) {
            if (!AccessFlags.STATIC.isSet(method.accessFlags)) continue
            val params = method.parameterTypes.map(Any::toString)
            when {
                method.name == "touch"
                    && method.returnType == "V"
                    && params == listOf("Landroid/app/Activity;", "Landroid/view/MotionEvent;") -> {
                    method.addInstructions(
                        0,
                        "invoke-static/range { p0 .. p1 }, $FIX_CLASS->onTouch(Landroid/app/Activity;Landroid/view/MotionEvent;)V"
                    )
                }

                method.name == "sheetMoved"
                    && method.returnType == "V"
                    && params == listOf("Ljava/lang/Object;", "I") -> {
                    method.addInstructions(
                        0,
                        "invoke-static/range { p0 .. p1 }, $FIX_CLASS->onSheetMoved(Ljava/lang/Object;I)V"
                    )
                }

                method.name == "laidOut"
                    && method.returnType == "V"
                    && params == listOf("Ljava/lang/Object;") -> {
                    method.addInstructions(
                        0,
                        "invoke-static/range { p0 .. p0 }, $FIX_CLASS->onLaidOut(Ljava/lang/Object;)V"
                    )
                }

                method.name == "fit"
                    && method.returnType == "F"
                    && params == listOf("Landroid/view/View;", "I", "I", "I", "F", "Z") -> {
                    method.addInstructions(
                        0,
                        """
                        invoke-static/range { p0 .. p5 }, $FIX_CLASS->overrideFit(Landroid/view/View;IIIFZ)F
                        move-result p1
                        return p1
                        """.trimIndent()
                    )
                }

                method.name == "settleLater" && method.returnType == "V" && params.isEmpty() -> {
                    // Tighten SETTLE_MS from 150ms -> 32ms so the sheet snaps flush immediately
                    // instead of visibly flashing a black gap on every layout pass.
                    val insns = method.implementation?.instructions?.toList() ?: continue
                    insns.forEachIndexed { idx, insn ->
                        if (insn.opcode == Opcode.CONST_WIDE_16
                            && (insn as? NarrowLiteralInstruction)?.narrowLiteral == 150
                            && insn is OneRegisterInstruction
                        ) {
                            method.replaceInstruction(
                                idx,
                                ImmutableInstruction21s(Opcode.CONST_WIDE_16, insn.registerA, 32)
                            )
                        }
                    }
                }
            }
        }
    }
}
