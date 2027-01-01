package app.frgram.patches.settings

import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.frgram.patches.shared.HushPortUtils.isExtensionType
import app.frgram.patches.shared.HushPortUtils.loadsString
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.TypeReference

private const val SETTINGS_ROW_CLASS = "Lapp/frgram/extension/settings/FrgramSettingsRow;"
private const val CREATE_VIEW_PARAMS = "Landroid/view/LayoutInflater;Landroid/view/ViewGroup;Landroid/os/Bundle;"
private const val SCREEN_ID = "screen_id"
private const val NEW_SETTINGS_SESSION = "new_settings_session"

@Suppress("unused")
val frgramSettingsPatch = bytecodePatch(
    name = "FRgram settings",
    description = "Adds a FRgram settings row at the top of Instagram's Settings and activity screen.",
    default = true
) {
    category("Settings")
    compatibleWith(COMPATIBILITY_INSTAGRAM)

    extendWith("extensions/extension.mpe")

    execute {
        addSettingsRow()
        hookInstagramOnCreate(
            "FRgram settings",
            "installHushGramMenus",
            "Lapp/frgram/extension/instagram/FrostedGlassMenus;"
        )
    }
}

private fun Method.isCreateView(): Boolean =
    name == "onCreateView" &&
        returnType == "Landroid/view/View;" &&
        implementation != null &&
        parameterTypes.joinToString("") == CREATE_VIEW_PARAMS

/**
 * Finds Instagram's Settings and activity fragment by locating the factory method(s) that
 * instantiate a fragment with `"screen_id"` and `"new_settings_session"` arguments.
 * Uses cached string-pool lookups and single-pass instruction lists for fast execution.
 */
private fun BytecodePatchContext.settingsScreenType(): String {
    val makers = mutableListOf<Method>()
    classDefForEach { classDef ->
        if (isExtensionType(classDef.type)) return@classDefForEach
        for (method in classDef.methods) {
            val impl = method.implementation ?: continue
            val code = impl.instructions.toList()
            var hasNew = false
            for (i in code.indices) {
                if (code[i].opcode == Opcode.NEW_INSTANCE) {
                    hasNew = true
                    break
                }
            }
            if (!hasNew) continue
            if (loadsString(code, NEW_SETTINGS_SESSION) && loadsString(code, SCREEN_ID)) {
                makers += method
            }
        }
    }
    if (makers.isEmpty()) {
        throw PatchException("FRgram settings: expected a settings screen factory in this Instagram build, found none")
    }

    val screens = makers.flatMap { method ->
        method.implementation!!.instructions
            .filter { it.opcode == Opcode.NEW_INSTANCE }
            .mapNotNull { ((it as? ReferenceInstruction)?.reference as? TypeReference)?.type }
    }.distinct().filter { type ->
        classDefByOrNull(type)?.methods?.any { it.isCreateView() } == true
    }

    val ownFactory = screens.filter { type ->
        makers.any { it.definingClass == type && it.returnType == type && AccessFlags.STATIC.isSet(it.accessFlags) }
    }

    return screens.singleOrNull() ?: ownFactory.singleOrNull() ?: throw PatchException(
        "FRgram settings: expected one settings screen with onCreateView, found " +
            if (screens.isEmpty()) "none" else screens.joinToString()
    )
}

/**
 * Wraps the View returned by the settings fragment's `onCreateView` with `FrgramSettingsRow.withSettingsRow`.
 */
internal fun BytecodePatchContext.addSettingsRow() {
    val screen = mutableClassDefBy(settingsScreenType())
    val createView = screen.methods.singleOrNull { it.isCreateView() }
        ?: throw PatchException("FRgram settings: ${screen.type} declares no onCreateView($CREATE_VIEW_PARAMS)")

    val instructions = createView.implementation!!.instructions.toList()
    val returns = instructions.withIndex()
        .filter { it.value.opcode == Opcode.RETURN_OBJECT }
        .map { it.index }
    if (returns.isEmpty()) {
        throw PatchException("FRgram settings: ${screen.type}->onCreateView never returns a view")
    }

    // At return-object vX, all other registers are dead. Pick a low register != vX for getArguments().
    // Note: invoke-virtual/range { p0 .. p0 } reads `this` before move-result-object writes vArg.
    val regCount = createView.implementation!!.registerCount
    val localCount = regCount - 4 // p0 (this) + 3 parameters (LayoutInflater, ViewGroup, Bundle)
    if (localCount < 2 && regCount < 2) {
        throw PatchException("FRgram settings: ${screen.type}->onCreateView has too few registers ($regCount)")
    }

    returns.asReversed().forEach { index ->
        val viewReg = createView.getInstruction<OneRegisterInstruction>(index).registerA
        if (viewReg > 15) {
            throw PatchException("FRgram settings: ${screen.type}->onCreateView returns view in v$viewReg (> v15)")
        }
        val argReg = if (viewReg == 0) 1 else 0
        createView.replaceInstruction(
            index,
            "invoke-virtual/range { p0 .. p0 }, Landroidx/fragment/app/Fragment;->getArguments()Landroid/os/Bundle;"
        )
        createView.addInstructions(
            index + 1,
            """
                move-result-object v$argReg
                invoke-static { v$argReg, v$viewReg }, $SETTINGS_ROW_CLASS->withSettingsRow(Landroid/os/Bundle;Landroid/view/View;)Landroid/view/View;
                move-result-object v$viewReg
                return-object v$viewReg
            """
        )
    }
}
