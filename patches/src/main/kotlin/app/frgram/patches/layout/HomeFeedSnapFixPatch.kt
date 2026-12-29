package app.frgram.patches.layout

import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.Opcode

private const val STATUS_BAR_ROOM_CLASS =
    "Lapp/hushgram/extension/instagram/reels/StatusBarRoom;"
private const val GLASS_REACH_CLASS =
    "Lapp/hushgram/extension/instagram/feed/GlassReach;"
private const val HOME_FEED_SNAP_FIX_CLASS =
    "Lapp/frgram/extension/instagram/HomeFeedSnapFix;"

@Suppress("unused")
val homeFeedSnapFixPatch = bytecodePatch(
    name = "Fix Home feed snap-up",
    description = "Fixes the Home feed snapping upwards so Stories go behind the blurred top header when returning from other tabs or screens.",
    default = true
) {
    category("Layout / Feed")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    extendWith("extensions/extension.mpe")

    execute {
        val statusBarRoom = mutableClassDefByOrNull(STATUS_BAR_ROOM_CLASS) ?: return@execute
        val backToTop = statusBarRoom.methods.firstOrNull { m ->
            m.name == "backToTop" && m.parameterTypes.size == 2
        } ?: return@execute

        val insns = backToTop.implementation?.instructions ?: return@execute
        val loweredType = backToTop.parameterTypes[1]
        val ifNeIdx = insns.indexOfFirst { it.opcode == Opcode.IF_NE }
        val insertIdx = if (ifNeIdx >= 0) ifNeIdx + 1 else 0

        backToTop.addInstructionsWithLabels(
            insertIdx,
            """
                iget v0, p2, $loweredType->by:I
                invoke-static {p1, v0}, $HOME_FEED_SNAP_FIX_CLASS->ensureBackToTop(Landroid/view/View;I)Z
                move-result v0
                if-eqz v0, :cond_frgram_orig
                return-void
                :cond_frgram_orig
                nop
            """.trimIndent()
        )

        val glassReach = mutableClassDefByOrNull(GLASS_REACH_CLASS) ?: return@execute
        val padMethod = glassReach.methods.firstOrNull { m ->
            m.name == "pad" && m.parameterTypes == listOf("Landroid/view/View;", "I")
        } ?: return@execute

        val padInsns = padMethod.implementation?.instructions ?: return@execute
        val padReturns = padInsns.withIndex()
            .filter { it.value.opcode == Opcode.RETURN_VOID }
            .map { it.index }
            .sortedDescending()
        for (retIdx in padReturns) {
            padMethod.addInstructions(
                retIdx,
                """
                    invoke-static {p1, p2}, $HOME_FEED_SNAP_FIX_CLASS->afterGlassReachPad(Landroid/view/View;I)V
                """.trimIndent()
            )
        }
        padMethod.addInstructions(
            0,
            """
                invoke-static {p1, p2}, $HOME_FEED_SNAP_FIX_CLASS->beforeGlassReachPad(Landroid/view/View;I)V
            """.trimIndent()
        )
    }
}
