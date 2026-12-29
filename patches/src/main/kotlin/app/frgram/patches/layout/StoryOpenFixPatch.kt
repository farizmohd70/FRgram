package app.frgram.patches.layout

import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference

private const val FULL_SCREEN_BARS_CLASS =
    "Lapp/hushgram/extension/instagram/reels/FullScreenBars;"
private const val FULL_SCREEN_BARS_SESSION_CLASS =
    "Lapp/hushgram/extension/instagram/reels/FullScreenBars\$Session;"
private const val STORY_OPEN_FIX_CLASS =
    "Lapp/frgram/extension/instagram/StoryOpenFix;"

@Suppress("unused")
val storyOpenFixPatch = bytecodePatch(
    name = "Fix Story open layout glitch",
    description = "Prevents HushGram's FullScreenBars from switching insets mid-animation when opening Stories.",
    default = true
) {
    category("Layout / Navigation")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    extendWith("extensions/extension.mpe")

    execute {
        val fullScreenBars = mutableClassDefByOrNull(FULL_SCREEN_BARS_CLASS) ?: return@execute
        val screenOf = fullScreenBars.methods.firstOrNull { m ->
            m.name == "screenOf" && m.parameterTypes.size == 1
        }
        val insns = screenOf?.implementation?.instructions
        if (insns != null) {
            for (i in 0 until insns.size - 1) {
                val cur = insns[i]
                val strRef = (cur as? ReferenceInstruction)?.reference as? StringReference
                if (strRef?.string == "reel_viewer_root") {
                    val next = insns[i + 1]
                    if (next is NarrowLiteralInstruction && next is OneRegisterInstruction &&
                        next.narrowLiteral == 0x3f4ccccd
                    ) {
                        val reg = next.registerA
                        screenOf.replaceInstruction(i + 1, "const v$reg, 0x3d4ccccd")
                        break
                    }
                }
            }
        }

        val sessionClass = mutableClassDefByOrNull(FULL_SCREEN_BARS_SESSION_CLASS) ?: return@execute
        val onPreDraw = sessionClass.methods.firstOrNull { m ->
            m.name == "onPreDraw" && m.parameterTypes.isEmpty()
        } ?: return@execute

        onPreDraw.addInstructions(
            0,
            """
                invoke-static {p0}, $STORY_OPEN_FIX_CLASS->onSessionPreDraw(Ljava/lang/Object;)V
            """.trimIndent()
        )
    }
}
