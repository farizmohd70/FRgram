package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patches.instagram.misc.extension.instagramExtensionPatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val EXPLORE_ACTION_BAR_CLASS = "Lcom/instagram/discovery/actionbar/ExploreActionBar;"
private const val EXPLORE_SEARCH_BAR_FIX_CLASS = "Lapp/frgram/extension/instagram/ExploreSearchBarFix;"

@Suppress("unused")
val exploreSearchBarPatch = patch(
    name = "Rounded Explore search bar",
    description = "Makes the Search page top search bar taller and pill-rounded like the search typing bar, and removes the stray background behind the right-side save icon.",
    default = true
) {
    category("Search")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(instagramExtensionPatch, frgramSettingsPatch)

    execute {
        hookInstagramOnCreate(
            "Rounded Explore search bar",
            "markPatchInstalled",
            EXPLORE_SEARCH_BAR_FIX_CLASS
        )

        val actionBarClass = mutableClassDefBy(EXPLORE_ACTION_BAR_CLASS)

        val applyStyleMethod = actionBarClass.methods.firstOrNull { m ->
            m.parameterTypes.isEmpty() &&
                m.returnType == "V" &&
                m.implementation?.instructions?.any { insn ->
                    val ref = (insn as? ReferenceInstruction)?.reference as? MethodReference
                    ref?.definingClass == "Landroid/view/View;" && ref.name == "setBackground"
                } == true
        } ?: throw PatchException("Rounded Explore search bar: ExploreActionBar style method not found")

        val setupHintsMethod = actionBarClass.methods.firstOrNull { m ->
            m.name == "setUpForSearchWithAnimatedHints" &&
                m.returnType == "V" &&
                m.parameterTypes.size == 2
        } ?: throw PatchException("Rounded Explore search bar: setUpForSearchWithAnimatedHints not found")

        for (targetMethod in listOf(applyStyleMethod, setupHintsMethod)) {
            val insns = targetMethod.implementation?.instructions
                ?: throw PatchException("Rounded Explore search bar: ${targetMethod.name} has no implementation")
            val returnIndices = insns.withIndex()
                .filter { it.value.opcode == Opcode.RETURN_VOID }
                .map { it.index }
                .sortedDescending()
            for (idx in returnIndices) {
                targetMethod.addInstructions(
                    idx,
                    """
                        invoke-static {p0}, $EXPLORE_SEARCH_BAR_FIX_CLASS->apply(Ljava/lang/Object;)V
                    """.trimIndent()
                )
            }
        }
    }
}
