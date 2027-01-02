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

private const val FIX_CLASS = "Lapp/frgram/extension/instagram/ReelAboveCommentsFix;"
private const val HUSH_REEL_ABOVE_COMMENTS = "Lapp/hushgram/extension/instagram/reels/ReelAboveComments;"

@Suppress("unused")
val reelAboveCommentsFixPatch = bytecodePatch(
    name = "Move comments up to the reel (FRgram)",
    description = "Ports and fixes HushGram's 'Move comments up to the reel' for landscape videos, overriding HushGram's loop so the sheet sits flush on open, stays still on mute/reel taps, snaps back after slight pull-downs, and dismisses normally on full swipe-down.",
    default = true
) {
    category("Comments")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate("Move comments up to the reel (FRgram)", "install", FIX_CLASS)

        val hush = mutableClassDefByOrNull(HUSH_REEL_ABOVE_COMMENTS) ?: return@execute
        for (method in hush.methods) {
            if (!AccessFlags.STATIC.isSet(method.accessFlags)) continue
            val params = method.parameterTypes.map(Any::toString)
            when {
                method.name == "underReel" && method.returnType == "Z" && params.isEmpty() -> {
                    // Disable HushGram's delayed loop when FRgram's port is active so only one
                    // controller ever moves the comments sheet.
                    method.addInstructions(
                        0,
                        """
                        invoke-static {}, $FIX_CLASS->shouldSuppressHushLoop()Z
                        move-result v0
                        if-eqz v0, :frgram_allow_hush
                        const/4 v0, 0x0
                        return v0
                        :frgram_allow_hush
                        nop
                        """.trimIndent()
                    )
                }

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
                    val insns = method.implementation?.instructions?.toList() ?: continue
                    insns.forEachIndexed { idx, insn ->
                        if (insn.opcode == Opcode.CONST_WIDE_16
                            && (insn as? NarrowLiteralInstruction)?.narrowLiteral == 150
                            && insn is OneRegisterInstruction
                        ) {
                            method.replaceInstruction(
                                idx,
                                "const-wide/16 v${insn.registerA}, 0x10"
                            )
                        }
                    }
                }
            }
        }
    }
}
