package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.frgram.patches.shared.HushPortUtils.argumentRegisters
import app.frgram.patches.shared.HushPortUtils.classesLoadingString
import app.frgram.patches.shared.HushPortUtils.classesTouching
import app.frgram.patches.shared.HushPortUtils.code
import app.frgram.patches.shared.HushPortUtils.fieldRef
import app.frgram.patches.shared.HushPortUtils.jumpTargets
import app.frgram.patches.shared.HushPortUtils.loadsString
import app.frgram.patches.shared.HushPortUtils.localRegisterCount
import app.frgram.patches.shared.HushPortUtils.methodRef
import app.frgram.patches.shared.HushPortUtils.rewriteStub
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference

private const val PATCH_NAME = "Reels long-press floating buttons"
private const val LONG_PRESS_BUTTONS = "Lapp/frgram/extension/instagram/FrgramLongPressButtons;"
private const val LONG_PRESS_SHOW = "$LONG_PRESS_BUTTONS->show(Ljava/lang/Object;Landroid/content/Context;)Z"
private const val SET_CONTROLLER = "$LONG_PRESS_BUTTONS->setController(Ljava/lang/Object;)V"
private const val REELS_LONG_PRESS_FIX_CLASS = "Lapp/frgram/extension/instagram/ReelsLongPressFix;"

private const val LONG_PRESS_REDESIGN = "clips_long_press_redesign"
private const val REELS_PLAYER_PAUSE = "ClipsVideoPlayerController.pauseCurrentPlayer pauseReason="
private const val TAP_PAUSE_REASON = "single_tap_paused"
private const val TAP_RESUME_REASON = "resume"

private const val ANY = "Ljava/lang/Object;"
private const val LIST = "Ljava/util/List;"
private const val CONTEXT_TYPE = "Landroid/content/Context;"
private const val STRING_TYPE = "Ljava/lang/String;"
private const val CHAR_SEQUENCE = "Ljava/lang/CharSequence;"
private const val LONG_BOX = "Ljava/lang/Long;"
private const val FUNCTION1 = "Lkotlin/jvm/functions/Function1;"
private const val CLICK_LISTENER = "Landroid/view/View\$OnClickListener;"
private const val CHECKED_LISTENER = "Landroid/widget/CompoundButton\$OnCheckedChangeListener;"
private const val ICON_DRAWABLE = "getIconDrawable"

private val LONG_PRESS_STUBS = linkedMapOf(
    "sheetConfig" to "($ANY)$ANY",
    "sheetRows" to "($ANY)$LIST",
    "sheetStamps" to "($ANY)$LIST",
    "rowIn" to "($ANY)$ANY",
    "rowKind" to "($ANY)I",
    "clickListener" to "($ANY)$CLICK_LISTENER",
    "clickLabel" to "($ANY)$STRING_TYPE",
    "clickIcon" to "($ANY)I",
    "speedTitle" to "($ANY)$CHAR_SEQUENCE",
    "speedLabels" to "($ANY)$LIST",
    "speedPicked" to "($ANY)I",
    "speedIcon" to "($ANY)I",
    "pickSpeed" to "(${ANY}I)V",
    "toggleListener" to "($ANY)$CHECKED_LISTENER",
    "toggleOn" to "($ANY)Z",
    "toggleTitle" to "($ANY)I",
    "toggleIcon" to "($ANY)I",
    "sheetClosing" to "($ANY)V",
    "sheetClosed" to "($ANY$ANY)V",
)

private val LONG_PRESS_PAUSE_STUBS = linkedMapOf(
    "reelPlaying" to "($ANY)I",
    "pauseReel" to "($ANY)V",
    "resumeReel" to "($ANY)V",
)

private val CLICK_ROW_INIT = listOf(CLICK_LISTENER, STRING_TYPE, "I", "I")
private val STATIC_CALLS = setOf(Opcode.INVOKE_STATIC, Opcode.INVOKE_STATIC_RANGE)
private val PUTS = setOf(
    Opcode.IPUT, Opcode.IPUT_OBJECT, Opcode.IPUT_BOOLEAN,
    Opcode.IPUT_WIDE, Opcode.IPUT_BYTE, Opcode.IPUT_CHAR, Opcode.IPUT_SHORT
)

@Suppress("unused")
val reelsLongPressFixPatch = bytecodePatch(
    name = PATCH_NAME,
    description = "Standalone FRgram port of HushGram's floating Reels long-press buttons with MyInsta-style fan-out entrance, radial drag-to-highlight with haptics, hover-to-open speed choices, stay-paused-until-lift, and release-to-select. Unselect HushGram's Control taps and volume on Reels if you only want these.",
    default = true
) {
    category("Layout / Reels")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate(PATCH_NAME, "install", REELS_LONG_PRESS_FIX_CLASS)
        val site = findLongPressButtons()
        val pause = if (site != null) findLongPressPause() else null
        site?.let { applyLongPressButtons(it) }
        pause?.let { applyLongPressPause(it) }
    }
}

private class LongPressMissing(why: String) : RuntimeException(why)
private fun missing(why: String): Nothing = throw LongPressMissing(why)

private class ClickRow(val type: String, val listener: FieldReference, val label: FieldReference, val icon: FieldReference)
private class SpeedRow(
    val type: String,
    val title: FieldReference,
    val labels: FieldReference,
    val picked: FieldReference,
    val icon: FieldReference,
    val pick: FieldReference,
)
private class ToggleRow(
    val type: String,
    val listener: FieldReference,
    val on: FieldReference,
    val title: FieldReference,
    val icon: FieldReference,
)
private class LongPressSite(
    val presenter: Method,
    val presenterType: String,
    val config: String,
    val configField: FieldReference,
    val rows: FieldReference,
    val stamps: FieldReference,
    val wrapper: FieldReference,
    val close: FieldReference,
    val closing: MethodReference,
    val closed: MethodReference,
    val click: ClickRow,
    val speed: SpeedRow,
    val toggle: ToggleRow,
)
private class LongPressPause(
    val controller: String,
    val pause: Method,
    val resume: Method,
    val current: Method,
    val isPlaying: Method,
)

private fun BytecodePatchContext.findLongPressButtons(): LongPressSite? = try {
    longPressSite()
} catch (_: LongPressMissing) {
    null
}

private fun BytecodePatchContext.longPressSite(): LongPressSite {
    val builders = classesLoadingString(LONG_PRESS_REDESIGN).flatMap { holder ->
        holder.methods.filter { method ->
            method.returnType.startsWith("L") && method.implementation != null &&
                method.code().any { it.opcode == Opcode.NEW_INSTANCE && it.lpType() == method.returnType } &&
                loadsString(method, LONG_PRESS_REDESIGN)
        }
    }
    val builder = builders.singleOrNull()
        ?: missing("expected one builder loading \"$LONG_PRESS_REDESIGN\", found ${builders.size}")
    val config = builder.returnType
    val configDef = publicClass(config)

    val adds = configDef.methods.filter {
        !AccessFlags.STATIC.isSet(it.accessFlags) && it.returnType == "V" &&
            it.parameterTypes.map(Any::toString) == listOf(ANY) && it.implementation != null
    }
    val add = adds.singleOrNull() ?: missing("expected $config to take rows via one (Object)V")
    val addCode = add.code()
    val rowLists = addCode.filter { it.opcode == Opcode.IGET_OBJECT }.mapNotNull { it.fieldRef() }
        .filter { it.definingClass == config && it.type == LIST }.distinctBy { it.name }
    val rows = rowLists.singleOrNull() ?: missing("expected one list in $config->${add.name}")
    val made = addCode.filter { it.opcode == Opcode.NEW_INSTANCE }.mapNotNull { it.lpType() }.distinct()
    val wrapperType = made.singleOrNull() ?: missing("expected one wrapper class in $config->${add.name}")
    val wraps = addCode.filter { it.opcode == Opcode.IPUT_OBJECT }.mapNotNull { it.fieldRef() }
        .filter { it.definingClass == wrapperType && it.type == ANY }.distinctBy { it.name }
    val wrapper = wraps.singleOrNull() ?: missing("expected one row field in $wrapperType")
    publicField(wrapper)

    val otherLists = configDef.fields.filter {
        it.type == LIST && it.name != rows.name && !AccessFlags.STATIC.isSet(it.accessFlags)
    }
    val stamps = otherLists.singleOrNull() ?: missing("expected one stamps list in $config")

    val closes = configDef.fields.filter { !AccessFlags.STATIC.isSet(it.accessFlags) }.mapNotNull { field ->
        val type = classDefByOrNull(field.type)?.takeIf { AccessFlags.INTERFACE.isSet(it.accessFlags) }
            ?: return@mapNotNull null
        val closing = type.methods.filter {
            AccessFlags.ABSTRACT.isSet(it.accessFlags) && it.returnType == "V" && it.parameterTypes.isEmpty()
        }
        val closed = type.methods.filter {
            val params = it.parameterTypes.map(Any::toString)
            AccessFlags.ABSTRACT.isSet(it.accessFlags) && it.returnType == "V" && params.size == 2 &&
                params[0].startsWith("L") && params[1] == LONG_BOX
        }
        if (closing.size == 1 && closed.size == 1) Triple(field, closing.single(), closed.single()) else null
    }
    val (close, closing, closed) = closes.singleOrNull() ?: missing("expected one close calls field in $config")
    publicClass(close.type)

    val presenters = classesTouching(config).distinctBy { it.type }.filter { candidate ->
        candidate.type != config && candidate.methods.any {
            it.name == "<init>" && it.parameterTypes.map(Any::toString) == listOf(config)
        }
    }
    val presenterDef = presenters.singleOrNull() ?: missing("expected one presenter for $config")
    publicClass(presenterDef.type)
    val shows = presenterDef.methods.filter {
        !AccessFlags.STATIC.isSet(it.accessFlags) && it.returnType == "V" &&
            it.parameterTypes.map(Any::toString) == listOf(CONTEXT_TYPE) && it.implementation != null
    }
    val presenter = shows.singleOrNull() ?: missing("expected one show(Context) in ${presenterDef.type}")
    val held = presenterDef.fields.filter { it.type == config && !AccessFlags.STATIC.isSet(it.accessFlags) }
    val configField = held.singleOrNull() ?: missing("expected one $config field in ${presenterDef.type}")
    publicField(configField)
    if (presenter.localRegisterCount() < 1) missing("show(Context) has no local register")
    if (0 in presenter.jumpTargets()) missing("jump targets start of show(Context)")

    val stubs = (classDefByOrNull(LONG_PRESS_BUTTONS)?.methods?.toList() ?: emptyList())
        .filter { AccessFlags.STATIC.isSet(it.accessFlags) }
        .map { it.name + it.parameterTypes.joinToString("", "(", ")") + it.returnType }.toSet()
    val absent = LONG_PRESS_STUBS.map { (name, sig) -> name + sig }.filter { it !in stubs }
    if (absent.isNotEmpty()) missing("missing stubs: $absent")

    val code = builder.code()
    val where = "${builder.definingClass}->${builder.name}"
    return LongPressSite(
        presenter, presenterDef.type, config, configField, rows, stamps, wrapper, close, closing, closed,
        clickRow(code, where), speedRow(code, where), toggleRow(code, where),
    )
}

private fun BytecodePatchContext.findLongPressPause(): LongPressPause? = try {
    longPressPause()
} catch (_: LongPressMissing) {
    null
}

private fun BytecodePatchContext.longPressPause(): LongPressPause {
    val pauses = classesLoadingString(REELS_PLAYER_PAUSE).sortedBy { it.type }.flatMap { it.methods }
        .filter { loadsString(it, REELS_PLAYER_PAUSE) }
    val pause = pauses.singleOrNull() ?: missing("expected one pauseCurrentPlayer")
    val controller = pause.definingClass
    val controllerDef = publicClass(controller)
    val calls = controllerDef.methods.filter {
        !AccessFlags.STATIC.isSet(it.accessFlags) && AccessFlags.PUBLIC.isSet(it.accessFlags)
    }
    if (calls.none {
            it.name == pause.name && it.returnType == "V" &&
                it.parameterTypes.map(Any::toString) == listOf(STRING_TYPE, "Z", "Z")
        }
    ) missing("pause signature mismatch")
    val resume = calls.singleOrNull {
        it.returnType == "V" && it.parameterTypes.map(Any::toString) == listOf(STRING_TYPE, "J", "Z", "Z", "Z")
    } ?: missing("expected one resumeCurrentPlayer")
    fun instagrams(type: String) =
        type.startsWith("L") && !type.startsWith("Ljava/") && !type.startsWith("Landroid/") && !type.startsWith("Lkotlin/")
    val isPlaying = calls.singleOrNull { method ->
        val params = method.parameterTypes.map(Any::toString)
        method.returnType == "Z" && params.size == 1 && instagrams(params[0]) &&
            calls.count { it.parameterTypes.isEmpty() && it.returnType == params[0] } == 1
    } ?: missing("expected one isPlaying")
    val player = isPlaying.parameterTypes.single().toString()
    val current = calls.single { it.parameterTypes.isEmpty() && it.returnType == player }

    val stubs = (classDefByOrNull(LONG_PRESS_BUTTONS)?.methods?.toList() ?: emptyList())
        .filter { AccessFlags.STATIC.isSet(it.accessFlags) }
        .map { it.name + it.parameterTypes.joinToString("", "(", ")") + it.returnType }.toSet()
    val absent = LONG_PRESS_PAUSE_STUBS.map { (name, sig) -> name + sig }.filter { it !in stubs }
    if (absent.isNotEmpty()) missing("missing pause stubs: $absent")
    return LongPressPause(controller, pause, resume, current, isPlaying)
}

private fun BytecodePatchContext.clickRow(code: List<Instruction>, where: String): ClickRow {
    val calls = code.indices.filter { at ->
        code[at].opcode in setOf(Opcode.INVOKE_DIRECT, Opcode.INVOKE_DIRECT_RANGE) &&
            code[at].methodRef()?.let { it.name == "<init>" && it.parameterTypes.map(Any::toString) == CLICK_ROW_INIT } == true
    }
    val type = calls.map { code[it].methodRef()!!.definingClass }.distinct().singleOrNull()
        ?: missing("expected one click row class in $where")
    val iconArg = calls.flatMap { at ->
        val args = code[at].argumentRegisters()
        listOf(3, 4).filter { code.fromIconDrawable(at, args[it]) }
    }.distinct().singleOrNull() ?: missing("expected one icon arg in click row")
    val classDef = publicClass(type)
    val init = classDef.methods.singleOrNull {
        it.name == "<init>" && it.parameterTypes.map(Any::toString) == CLICK_ROW_INIT && it.implementation != null
    } ?: missing("missing click row constructor")
    val initCode = init.code()
    val registers = init.implementation!!.registerCount
    val self = registers - 5
    fun stored(param: Int, op: Opcode): FieldReference {
        val reg = registers - 4 + param
        val puts = initCode.indices.filter { at ->
            val put = initCode[at]
            put.opcode == op && put is TwoRegisterInstruction && put.registerA == reg && put.registerB == self &&
                put.fieldRef()?.definingClass == type && initCode.lpWriter(at, reg) < 0
        }.map { initCode[it].fieldRef()!! }.distinctBy { it.name }
        return publicField(puts.singleOrNull() ?: missing("click row field $param"))
    }
    return ClickRow(type, stored(0, Opcode.IPUT_OBJECT), stored(1, Opcode.IPUT_OBJECT), stored(iconArg - 1, Opcode.IPUT))
}

private fun BytecodePatchContext.speedRow(code: List<Instruction>, where: String): SpeedRow {
    val type = rowClass(code, where) { fields -> FUNCTION1 in fields && LIST in fields && CHAR_SEQUENCE in fields }
    fun one(fieldType: String): FieldReference {
        val fields = code.puts(type).map { code[it].fieldRef()!! }.filter { it.type == fieldType }.distinctBy { it.name }
        return publicField(fields.singleOrNull() ?: missing("speed row $fieldType"))
    }
    val (icon, picked) = iconAndOther(code, type, where)
    return SpeedRow(type, one(CHAR_SEQUENCE), one(LIST), picked, icon, one(FUNCTION1))
}

private fun BytecodePatchContext.toggleRow(code: List<Instruction>, where: String): ToggleRow {
    if (code.none { it.lpIsPut() && it.fieldRef()?.type == CHECKED_LISTENER }) return madeToggleRow(code, where)
    val type = rowClass(code, where) { fields -> CHECKED_LISTENER in fields }
    val puts = code.puts(type).map { code[it].fieldRef()!! }
    val listener = puts.filter { it.type == CHECKED_LISTENER }.distinctBy { it.name }.singleOrNull()
        ?: missing("toggle row listener")
    val on = code.puts(type).filter { code[it].opcode == Opcode.IPUT_BOOLEAN }.map { code[it].fieldRef()!! }
        .distinctBy { it.name }.singleOrNull() ?: missing("toggle row flag")
    val (icon, title) = iconAndOther(code, type, where)
    return ToggleRow(type, publicField(listener), publicField(on), title, icon)
}

private fun BytecodePatchContext.madeToggleRow(code: List<Instruction>, where: String): ToggleRow {
    val calls = code.indices.filter { at ->
        code[at].opcode in STATIC_CALLS && code[at].methodRef()?.let { call ->
            val params = call.parameterTypes.map(Any::toString)
            params.size > 1 && params[0] == CHECKED_LISTENER && params.drop(1).all { it == "I" } && call.returnType.startsWith("L")
        } == true
    }
    val factory = calls.map { code[it].methodRef()!! }.distinctBy { "$it" }.singleOrNull()
        ?: missing("toggle row factory in $where")
    val type = factory.returnType
    publicClass(type)
    val params = factory.parameterTypes.map(Any::toString)
    val method = classDefByOrNull(factory.definingClass)?.methods?.singleOrNull {
        it.name == factory.name && AccessFlags.STATIC.isSet(it.accessFlags) && it.returnType == type &&
            it.parameterTypes.map(Any::toString) == params && it.implementation != null
    } ?: missing("toggle factory body missing")
    val body = method.code()
    val first = method.implementation!!.registerCount - params.size
    val new = body.indices.filter { body[it].opcode == Opcode.NEW_INSTANCE }.singleOrNull()
        ?.takeIf { body[it].lpType() == type } ?: missing("toggle factory new-instance")
    val self = (body[new] as OneRegisterInstruction).registerA
    fun stored(parameter: Int): Pair<FieldReference, Opcode> {
        val reg = first + parameter
        val puts = body.indices.filter { at ->
            val put = body[at]
            put.lpIsPut() && put is TwoRegisterInstruction && put.registerA == reg && put.registerB == self &&
                put.fieldRef()?.definingClass == type && body.lpWriter(at, reg) < 0 && body.lpWriter(at, self) == new
        }.map { body[it].fieldRef()!! to body[it].opcode }.distinctBy { it.first.name }
        val put = puts.singleOrNull() ?: missing("toggle factory param $parameter")
        return publicField(put.first) to put.second
    }
    val (listener, kept) = stored(0)
    if (kept != Opcode.IPUT_OBJECT || listener.type != CHECKED_LISTENER) missing("toggle factory listener")
    val ints = (1 until params.size).map { it to stored(it) }
    val on = ints.filter { it.second.second == Opcode.IPUT_BOOLEAN }.singleOrNull()?.second?.first
        ?: missing("toggle factory flag")
    val numbers = ints.filter { it.second.second == Opcode.IPUT }
    if (numbers.size != 2) missing("toggle factory ints")
    val icon = numbers.filter { (p, _) -> calls.all { at -> code.fromIconDrawable(at, code[at].argumentRegisters()[p]) } }
        .singleOrNull() ?: missing("toggle factory icon")
    val title = numbers.single { it !== icon }
    return ToggleRow(type, listener, on, title.second.first, icon.second.first)
}

private fun BytecodePatchContext.rowClass(code: List<Instruction>, where: String, wanted: (Set<String>) -> Boolean): String {
    val owners = code.filter { it.lpIsPut() }.mapNotNull { it.fieldRef() }.groupBy { it.definingClass }
    val type = owners.filter { (_, fields) -> wanted(fields.mapTo(HashSet()) { it.type }) }.keys.singleOrNull()
        ?: missing("row class in $where")
    publicClass(type)
    return type
}

private fun BytecodePatchContext.iconAndOther(code: List<Instruction>, type: String, where: String): Pair<FieldReference, FieldReference> {
    val ints = code.puts(type).filter { code[it].opcode == Opcode.IPUT }
    val fields = ints.map { code[it].fieldRef()!! }.distinctBy { it.name }
    if (fields.size != 2) missing("expected 2 ints in $type ($where)")
    val icon = ints.filter { code.fromIconDrawable(it, (code[it] as TwoRegisterInstruction).registerA) }
        .map { code[it].fieldRef()!! }.distinctBy { it.name }.singleOrNull() ?: missing("expected 1 icon in $type")
    return publicField(icon) to publicField(fields.single { it.name != icon.name })
}

private fun BytecodePatchContext.publicClass(type: String): ClassDef {
    val cls = classDefByOrNull(type) ?: missing("missing $type")
    if (!AccessFlags.PUBLIC.isSet(cls.accessFlags)) missing("$type not public")
    return cls
}

private fun BytecodePatchContext.publicField(field: FieldReference): FieldReference {
    val owner = publicClass(field.definingClass)
    val declared = owner.fields.singleOrNull { it.name == field.name && it.type == field.type }
        ?: missing("missing ${field.definingClass}->${field.name}")
    if (!AccessFlags.PUBLIC.isSet(declared.accessFlags)) missing("${field.definingClass}->${field.name} not public")
    return field
}

private fun BytecodePatchContext.applyLongPressButtons(site: LongPressSite) {
    val presenterMethod = lpMutable(site.presenter)
    presenterMethod.addInstructionsWithLabels(
        0,
        """
            invoke-static/range { p0 .. p1 }, $LONG_PRESS_SHOW
            move-result v0
            if-eqz v0, :sheet
            return-void
        """.trimIndent(),
        ExternalLabel("sheet", presenterMethod.getInstruction(0)),
    )

    val bridges = mutableClassDefBy(LONG_PRESS_BUTTONS)
    fun fill(name: String, locals: Int, body: String) {
        val signature = LONG_PRESS_STUBS.getValue(name)
        val stub = bridges.methods.single {
            it.name == name && AccessFlags.STATIC.isSet(it.accessFlags) &&
                it.parameterTypes.joinToString("", "(", ")") + it.returnType == signature
        }
        rewriteStub(bridges, stub, locals, body)
    }
    fun read(name: String, owner: String, field: FieldReference) {
        val (get, back) = when (field.type) {
            "I" -> "iget" to "return"
            "Z" -> "iget-boolean" to "return"
            else -> "iget-object" to "return-object"
        }
        fill(name, 0, "check-cast p0, $owner\n$get p0, p0, $field\n$back p0")
    }
    read("sheetConfig", site.presenterType, site.configField)
    read("sheetRows", site.config, site.rows)
    read("sheetStamps", site.config, site.stamps)
    fill(
        "rowIn", 1,
        """
            instance-of v0, p0, ${site.wrapper.definingClass}
            if-eqz v0, :none
            check-cast p0, ${site.wrapper.definingClass}
            iget-object p0, p0, ${site.wrapper}
            return-object p0
            :none
            const/4 p0, 0x0
            return-object p0
        """.trimIndent(),
    )
    fill(
        "rowKind", 1,
        """
            instance-of v0, p0, ${site.click.type}
            if-eqz v0, :speed
            const/4 v0, 0x1
            return v0
            :speed
            instance-of v0, p0, ${site.speed.type}
            if-eqz v0, :toggle
            const/4 v0, 0x2
            return v0
            :toggle
            instance-of v0, p0, ${site.toggle.type}
            if-eqz v0, :unknown
            const/4 v0, 0x3
            return v0
            :unknown
            const/4 v0, 0x0
            return v0
        """.trimIndent(),
    )
    read("clickListener", site.click.type, site.click.listener)
    read("clickLabel", site.click.type, site.click.label)
    read("clickIcon", site.click.type, site.click.icon)
    read("speedTitle", site.speed.type, site.speed.title)
    read("speedLabels", site.speed.type, site.speed.labels)
    read("speedPicked", site.speed.type, site.speed.picked)
    read("speedIcon", site.speed.type, site.speed.icon)
    fill(
        "pickSpeed", 2,
        """
            check-cast p0, ${site.speed.type}
            iget-object v0, p0, ${site.speed.pick}
            invoke-static { p1 }, Ljava/lang/Integer;->valueOf(I)Ljava/lang/Integer;
            move-result-object v1
            invoke-interface { v0, v1 }, $FUNCTION1->invoke($ANY)$ANY
            return-void
        """.trimIndent(),
    )
    read("toggleListener", site.toggle.type, site.toggle.listener)
    read("toggleOn", site.toggle.type, site.toggle.on)
    read("toggleTitle", site.toggle.type, site.toggle.title)
    read("toggleIcon", site.toggle.type, site.toggle.icon)
    fill(
        "sheetClosing", 0,
        """
            check-cast p0, ${site.config}
            iget-object p0, p0, ${site.close}
            if-eqz p0, :none
            invoke-interface { p0 }, ${site.closing.lpText()}
            :none
            return-void
        """.trimIndent(),
    )
    fill(
        "sheetClosed", 1,
        """
            check-cast p0, ${site.config}
            iget-object p0, p0, ${site.close}
            if-eqz p0, :none
            check-cast p1, $LONG_BOX
            const/4 v0, 0x0
            invoke-interface { p0, v0, p1 }, ${site.closed.lpText()}
            :none
            return-void
        """.trimIndent(),
    )
}

private fun BytecodePatchContext.applyLongPressPause(site: LongPressPause) {
    // Capture the live Reels controller independently of HushGram.
    lpMutable(site.current).addInstructions(
        0,
        "invoke-static/range { p0 .. p0 }, $SET_CONTROLLER",
    )

    val bridges = mutableClassDefBy(LONG_PRESS_BUTTONS)
    fun fill(name: String, locals: Int, body: String) {
        val signature = LONG_PRESS_PAUSE_STUBS.getValue(name)
        val stub = bridges.methods.single {
            it.name == name && AccessFlags.STATIC.isSet(it.accessFlags) &&
                it.parameterTypes.joinToString("", "(", ")") + it.returnType == signature
        }
        rewriteStub(bridges, stub, locals, body)
    }
    fill(
        "reelPlaying", 1,
        """
            check-cast p0, ${site.controller}
            invoke-virtual { p0 }, ${site.current.lpText()}
            move-result-object v0
            if-eqz v0, :none
            invoke-virtual { p0, v0 }, ${site.isPlaying.lpText()}
            move-result v0
            return v0
            :none
            const/4 v0, -0x1
            return v0
        """.trimIndent(),
    )
    fill(
        "pauseReel", 2,
        """
            check-cast p0, ${site.controller}
            const-string v0, "$TAP_PAUSE_REASON"
            const/4 v1, 0x1
            invoke-virtual { p0, v0, v1, v1 }, ${site.pause.lpText()}
            return-void
        """.trimIndent(),
    )
    fill(
        "resumeReel", 7,
        """
            move-object v0, p0
            check-cast v0, ${site.controller}
            const-string v1, "$TAP_RESUME_REASON"
            const-wide/16 v2, 0x0
            const/4 v4, 0x1
            const/4 v5, 0x0
            const/4 v6, 0x0
            invoke-virtual/range { v0 .. v6 }, ${site.resume.lpText()}
            return-void
        """.trimIndent(),
    )
}

private fun BytecodePatchContext.lpMutable(method: Method): MutableMethod =
    mutableClassDefBy(method.definingClass).methods.single {
        it.name == method.name &&
            it.parameterTypes.map(Any::toString) == method.parameterTypes.map(Any::toString) &&
            it.returnType == method.returnType
    }

private fun MethodReference.lpText(): String = "$definingClass->$name(${parameterTypes.joinToString("")})$returnType"
private fun Instruction.lpType(): String? = ((this as? ReferenceInstruction)?.reference as? TypeReference)?.type
private fun Instruction.lpIsPut(): Boolean = opcode in PUTS
private fun List<Instruction>.puts(type: String): List<Int> =
    indices.filter { this[it].lpIsPut() && this[it].fieldRef()?.definingClass == type }

private fun List<Instruction>.lpWriter(at: Int, register: Int): Int {
    for (index in at - 1 downTo 0) {
        val instruction = this[index]
        if (instruction.opcode.setsRegister() && instruction is OneRegisterInstruction && instruction.registerA == register) {
            return index
        }
    }
    return -1
}

private fun List<Instruction>.fromIconDrawable(at: Int, register: Int): Boolean {
    val writer = lpWriter(at, register)
    if (writer < 1 || this[writer].opcode != Opcode.MOVE_RESULT) return false
    val call = this[writer - 1].methodRef() ?: return false
    return call.name == ICON_DRAWABLE && call.returnType == "I" && call.parameterTypes.isEmpty()
}
