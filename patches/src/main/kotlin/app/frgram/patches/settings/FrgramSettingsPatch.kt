package app.frgram.patches.settings

import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.patches.instagram.misc.extension.instagramExtensionPatch
import app.morphe.patches.instagram.misc.settings.settingsPatch
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OffsetInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.SwitchPayload
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction35c
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference

private const val SETTINGS_ROW_CLASS = "Lapp/frgram/extension/settings/FrgramSettingsRow;"
private const val CREATE_VIEW_PARAMS = "Landroid/view/LayoutInflater;Landroid/view/ViewGroup;Landroid/os/Bundle;"
private const val SCREEN_ID = "screen_id"
private const val NEW_SETTINGS_SESSION = "new_settings_session"

@Suppress("unused")
val frgramSettingsPatch = patch(
    name = "FRgram settings",
    description = "Adds the unified FRgram | Hushgram settings screen to Instagram's Settings and activity screen, including FRgram patches, all HushGram patches, and combined Import/Export.",
    default = true
) {
    category("Settings")
    dependsOn(instagramExtensionPatch, settingsPatch)
    compatibleWith(COMPATIBILITY_INSTAGRAM)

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
 */
private fun settingsScreenType(): String {
    val makers = mutableListOf<Method>()
    classDefForEach { classDef ->
        if (classDef.type.startsWith("Lapp/frgram/") || classDef.type.startsWith("Lapp/hushgram/")) return@classDefForEach
        for (method in classDef.methods) {
            val code = method.implementation?.instructions?.toList() ?: continue
            if (code.none { it.opcode == Opcode.NEW_INSTANCE }) continue
            if (loadsString(method, NEW_SETTINGS_SESSION) && loadsString(method, SCREEN_ID)) {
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
            .mapNotNull { ((it as? ReferenceInstruction)?.reference as? com.android.tools.smali.dexlib2.iface.reference.TypeReference)?.type }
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
internal fun addSettingsRow() {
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

private fun loadsString(method: Method, value: String): Boolean {
    val code = method.implementation?.instructions?.toList() ?: return false
    for (ins in code) {
        if ((ins.opcode == Opcode.CONST_STRING || ins.opcode == Opcode.CONST_STRING_JUMBO) &&
            ((ins as ReferenceInstruction).reference as? StringReference)?.string == value
        ) {
            return true
        }
    }
    return poolAsks(code).any { (at, number) ->
        val pool = (code[at] as ReferenceInstruction).reference as MethodReference
        pooledString(pool, number) == value
    }
}

private fun poolAsks(code: List<com.android.tools.smali.dexlib2.iface.instruction.Instruction>): List<Pair<Int, Int>> {
    val calls = code.indices.filter { at ->
        val pool = (code[at] as? ReferenceInstruction)?.reference as? MethodReference
        code[at].opcode == Opcode.INVOKE_STATIC &&
            pool != null &&
            pool.returnType == "Ljava/lang/String;" &&
            pool.parameterTypes.map(Any::toString) == listOf("I")
    }
    if (calls.isEmpty()) return emptyList()

    fun number(load: Int, call: Int): Int? {
        val literal = code.getOrNull(load) as? NarrowLiteralInstruction ?: return null
        return literal.narrowLiteral.takeIf {
            (literal as OneRegisterInstruction).registerA == (code[call] as Instruction35c).registerC
        }
    }

    val asks = calls.mapNotNullTo(mutableListOf()) { at -> number(at - 1, at)?.let { at to it } }
    val gotos = code.indices.filter {
        code[it].opcode == Opcode.GOTO || code[it].opcode == Opcode.GOTO_16 || code[it].opcode == Opcode.GOTO_32
    }
    if (gotos.isEmpty()) return asks

    val address = IntArray(code.size + 1)
    code.forEachIndexed { i, ins -> address[i + 1] = address[i] + ins.codeUnits }
    val callAt = calls.associateBy { address[it] }
    for (jump in gotos) {
        val call = callAt[address[jump] + (code[jump] as OffsetInstruction).codeOffset] ?: continue
        number(jump - 1, call)?.let { asks += call to it }
    }
    return asks
}

private fun pooledString(pool: MethodReference, number: Int): String? {
    val method = classDefByOrNull(pool.definingClass)?.methods?.singleOrNull {
        it.name == pool.name && it.parameterTypes.map(Any::toString) == listOf("I") && it.returnType == pool.returnType
    } ?: return null
    val code = method.implementation?.instructions?.toList() ?: return null
    val address = IntArray(code.size + 1)
    code.forEachIndexed { i, ins -> address[i + 1] = address[i] + ins.codeUnits }
    code.indices.filter { code[it].opcode == Opcode.PACKED_SWITCH || code[it].opcode == Opcode.SPARSE_SWITCH }.forEach { sw ->
        val payload = code.getOrNull(address.indexOf(address[sw] + (code[sw] as OffsetInstruction).codeOffset)) as? SwitchPayload
            ?: return@forEach
        val case = payload.switchElements.firstOrNull { it.key == number } ?: return@forEach
        val load = code.getOrNull(address.indexOf(address[sw] + case.offset)) ?: return@forEach
        if (load.opcode == Opcode.CONST_STRING || load.opcode == Opcode.CONST_STRING_JUMBO) {
            return ((load as ReferenceInstruction).reference as StringReference).string
        }
    }
    return null
}
