package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.frgram.patches.shared.HushPortUtils.classesLoadingString
import app.frgram.patches.shared.HushPortUtils.code
import app.frgram.patches.shared.HushPortUtils.enumConstantName
import app.frgram.patches.shared.HushPortUtils.freeLocalsAt
import app.frgram.patches.shared.HushPortUtils.isExtensionType
import app.frgram.patches.shared.HushPortUtils.jumpTargets
import app.frgram.patches.shared.HushPortUtils.loadsString
import app.frgram.patches.shared.HushPortUtils.localRegisterCount
import app.frgram.patches.shared.HushPortUtils.publicInstance
import app.frgram.patches.shared.HushPortUtils.publicStatic
import app.frgram.patches.shared.HushPortUtils.requireParameterIntact
import app.frgram.patches.shared.HushPortUtils.requireThisIntact
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter

private const val REFRESH_PATCH = "Ask before refresh"
private const val REFRESH_CONFIRM = "Lapp/frgram/extension/instagram/FrgramRefreshConfirm;"
private const val REFRESH_LISTENER =
    "$REFRESH_CONFIRM->listener(Landroid/view/View;Ljava/lang/Object;Landroid/view/animation/Animation\$AnimationListener;)Ljava/lang/Object;"
private const val PULL_LISTENER =
    "$REFRESH_CONFIRM->pull(Landroid/view/View;Ljava/lang/Object;)Ljava/lang/Object;"
private const val RETAP = "$REFRESH_CONFIRM->retap(Ljava/lang/Object;Ljava/lang/Object;)I"

private const val NESTED_LAYOUT = "Lcom/instagram/ui/widget/refresh/RefreshableNestedScrollingParent;"
private const val ANIMATION_LISTENER = "Landroid/view/animation/Animation\$AnimationListener;"
private const val ANIMATION = "Landroid/view/animation/Animation;"
private const val VIEW = "Landroid/view/View;"
private const val ANY = "Ljava/lang/Object;"
private const val ENUM = "Ljava/lang/Enum;"
private const val FRAGMENT = "Landroidx/fragment/app/Fragment;"
private const val CLICK_LISTENER = "Landroid/view/View\$OnClickListener;"
private const val SCROLL_TITLE = "MainFeedFragment.scrollToTopWithReason."
private const val HOME_PRESS = "HOME_PRESS"
private const val TAP_AGAIN = "frgramTapAgain"
private val RELOADING_TABS = listOf("FEED", "CLIPS", "SEARCH")

@Suppress("unused")
val glassRefreshPillPatch = bytecodePatch(
    name = REFRESH_PATCH,
    description = "Asks to confirm before pulling down or re-tapping a tab refreshes Home, Reels or Explore, displayed directly as FRgram's floating frosted pill above the nav bar (no default popup flash). Unselect HushGram's Ask before a refresh.",
    default = true
) {
    category("Layout / Feed")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate(REFRESH_PATCH, "markInstalled", REFRESH_CONFIRM)
        installAskBeforeRefresh()
    }
}

private fun refuse(why: String): Nothing = throw PatchException("$REFRESH_PATCH: $why")

private class PullEndTarget(
    val method: MutableMethod,
    val read: Int,
    val listenerType: String,
    val held: Int,
    val layout: Int,
    val self: Int,
    val layoutType: String,
)

private class PullTriggerTarget(
    val method: MutableMethod,
    val read: Int,
    val listenerType: String,
    val call: MethodReference,
    val held: Int,
    val layout: Int,
)

private class TabRetapTarget(
    val method: MutableMethod,
    val call: Int,
    val button: Int,
    val answer: Int,
    val tab: FieldReference,
    val invokeTapped: String,
)

private fun BytecodePatchContext.installAskBeforeRefresh() {
    val found = findPullEnd()
    val trigger = findPullTrigger()
    val retap = findTabRetap()

    classDefBy(REFRESH_CONFIRM).let { ext ->
        ext.publicStatic(PULL_LISTENER) ?: refuse("extension missing $PULL_LISTENER")
        ext.refreshStub() ?: refuse("extension missing refresh(Object) stub")
    }

    trigger.method.addInstructions(
        trigger.read + 1,
        """
            invoke-static { v${trigger.layout}, v${trigger.held} }, $PULL_LISTENER
            move-result-object v${trigger.held}
            check-cast v${trigger.held}, ${trigger.listenerType}
        """.trimIndent(),
    )

    found.method.addInstructions(
        found.read + 1,
        """
            invoke-static { v${found.layout}, v${found.held}, v${found.self} }, $REFRESH_LISTENER
            move-result-object v${found.held}
            check-cast v${found.held}, ${found.listenerType}
        """.trimIndent(),
    )

    val confirm = mutableClassDefBy(REFRESH_CONFIRM)
    val spinner = confirm.methods.single {
        it.name == "spinnerOff" && it.parameterTypes.map(Any::toString) == listOf(VIEW)
    }
    confirm.methods.remove(spinner)
    confirm.methods.add(
        replaced(
            spinner, 2,
            """
                instance-of v0, p0, $NESTED_LAYOUT
                if-eqz v0, :swipe
                check-cast p0, $NESTED_LAYOUT
                const/4 v0, 0x0
                invoke-virtual { p0, v0 }, $NESTED_LAYOUT->setRefreshing(Z)V
                return-void
                :swipe
                check-cast p0, ${found.layoutType}
                const/4 v0, 0x0
                invoke-virtual { p0, v0 }, ${found.layoutType}->setRefreshing(Z)V
                return-void
            """.trimIndent(),
        ),
    )

    val refresh = confirm.methods.single {
        it.name == "refresh" && it.parameterTypes.map(Any::toString) == listOf(ANY)
    }
    confirm.methods.remove(refresh)
    confirm.methods.add(
        replaced(
            refresh, 1,
            """
                check-cast p0, ${trigger.listenerType}
                invoke-interface { p0 }, ${trigger.call}
                return-void
            """.trimIndent(),
        ),
    )

    val answer = "v${retap.answer}"
    retap.method.addInstructionsWithLabels(
        retap.call,
        """
            invoke-static { v${retap.button}, v${retap.button + 1} }, $RETAP
            move-result $answer
            if-nez $answer, :tell
            return-void
        """.trimIndent(),
        ExternalLabel("tell", retap.method.getInstruction(retap.call)),
    )

    val button = mutableClassDefBy(retap.method.definingClass)
    val bridge = "${button.type}->$TAP_AGAIN($FRAGMENT)V"
    button.methods.add(
        ImmutableMethod(
            button.type, TAP_AGAIN, listOf(ImmutableMethodParameter(FRAGMENT, null, null)), "V",
            AccessFlags.PUBLIC.value or AccessFlags.FINAL.value, null, emptySet(),
            ImmutableMethodImplementation(2, emptyList(), null, null),
        ).toMutable().apply {
            addInstructions(
                0,
                """
                    ${retap.invokeTapped} { p0, p1 }, ${retap.method.definingClass}->${retap.method.name}($FRAGMENT)V
                    return-void
                """.trimIndent(),
            )
        },
    )

    val tab = confirm.methods.single {
        it.name == "tab" && it.parameterTypes.map(Any::toString) == listOf(ANY)
    }
    confirm.methods.remove(tab)
    confirm.methods.add(
        replaced(
            tab, 2,
            """
                check-cast p0, ${retap.tab.definingClass}
                iget-object v0, p0, ${retap.tab}
                return-object v0
            """.trimIndent(),
        ),
    )

    val again = confirm.methods.single {
        it.name == "again" && it.parameterTypes.map(Any::toString) == listOf(ANY, ANY)
    }
    confirm.methods.remove(again)
    confirm.methods.add(
        replaced(
            again, 2,
            """
                check-cast p0, ${button.type}
                check-cast p1, $FRAGMENT
                invoke-virtual { p0, p1 }, $bridge
                return-void
            """.trimIndent(),
        ),
    )
}

private fun BytecodePatchContext.findPullEnd(): PullEndTarget {
    val layouts = mutableListOf<FieldReference>()
    classDefForEach { cls ->
        if (isExtensionType(cls.type)) return@classDefForEach
        cls.listenerField()?.let { layouts += it }
    }
    val listener = layouts.singleOrNull()
        ?: refuse("expected one pull-down refresh layout, found ${layouts.size}")
    val layoutClass = classDefBy(listener.definingClass)
    if (!AccessFlags.PUBLIC.isSet(layoutClass.accessFlags) ||
        layoutClass.publicInstance("setRefreshing", listOf("Z"), "V") == null
    ) {
        refuse("${layoutClass.type}'s setRefreshing(boolean) isn't public")
    }

    val sites = mutableListOf<Pair<Method, Int>>()
    classDefForEach { cls ->
        if (isExtensionType(cls.type) || ANIMATION_LISTENER !in cls.interfaces) return@classDefForEach
        val end = cls.methods.singleOrNull {
            it.name == "onAnimationEnd" && it.returnType == "V" &&
                it.parameterTypes.map(Any::toString) == listOf(ANIMATION) &&
                !AccessFlags.STATIC.isSet(it.accessFlags)
        } ?: return@classDefForEach
        val code = end.code()
        code.indices.filter { code[it].reads(listener) }.forEach { sites += end to it }
    }
    val (end, read) = sites.singleOrNull()
        ?: refuse("expected one end-of-pull animation reading ${listener.definingClass}->${listener.name}, found ${sites.size}")
    val code = end.code()
    val load = code[read] as TwoRegisterInstruction
    val held = load.registerA
    if (held == load.registerB) refuse("end-of-pull animation overwrites layout register")
    val test = code.getOrNull(read + 1)
    if (test?.opcode != Opcode.IF_EQZ || (test as OneRegisterInstruction).registerA != held) {
        refuse("end-of-pull animation doesn't check listener after reading")
    }
    val calls = code.getOrNull(read + 2)
    val called = (calls as? ReferenceInstruction)?.reference as? MethodReference
    if (calls?.opcode != Opcode.INVOKE_INTERFACE || called?.definingClass != listener.type ||
        called.returnType != "V" || called.parameterTypes.isNotEmpty() ||
        (calls as? FiveRegisterInstruction)?.registerC != held
    ) {
        refuse("end-of-pull animation doesn't call listener after checking")
    }
    val self = end.localRegisterCount()
    if (listOf(held, load.registerB, self).any { it > 15 }) {
        refuse("end-of-pull animation register out of range")
    }
    if (read + 1 in end.jumpTargets()) refuse("jump lands on end-of-pull listener check")
    end.requireThisIntact(REFRESH_PATCH, listOf(read + 1))

    val ext = classDefByOrNull(REFRESH_CONFIRM) ?: refuse("extension missing $REFRESH_CONFIRM")
    ext.publicStatic(REFRESH_LISTENER) ?: refuse("extension missing $REFRESH_LISTENER")
    ext.spinnerStub() ?: refuse("extension missing spinnerOff stub")
    val method = mutableClassDefBy(end.definingClass).methods.single {
        it.name == end.name && it.parameterTypes.map(Any::toString) == listOf(ANIMATION)
    }
    return PullEndTarget(method, read, listener.type, held, load.registerB, self, layoutClass.type)
}

private fun BytecodePatchContext.findPullTrigger(): PullTriggerTarget {
    val layoutClass = classDefByOrNull(NESTED_LAYOUT) ?: refuse("$NESTED_LAYOUT not found")
    if (!AccessFlags.PUBLIC.isSet(layoutClass.accessFlags) ||
        layoutClass.publicInstance("setRefreshing", listOf("Z"), "V") == null
    ) {
        refuse("$NESTED_LAYOUT setRefreshing(boolean) isn't public")
    }
    val listener = layoutClass.storedListener("setListener")
        ?: refuse("$NESTED_LAYOUT has no setListener")
    val sites = layoutClass.methods.flatMap { method ->
        val code = method.code()
        code.indices.filter { code[it].reads(listener) && code.calledAt(it) != null }.map { method to it }
    }
    val (trigger, read) = sites.singleOrNull()
        ?: refuse("expected one listener call in $NESTED_LAYOUT, found ${sites.size}")
    val code = trigger.code()
    val load = code[read] as TwoRegisterInstruction
    val held = load.registerA
    if (held == load.registerB) refuse("$NESTED_LAYOUT overwrites layout register")
    if (read + 1 in trigger.jumpTargets()) refuse("jump lands on $NESTED_LAYOUT listener check")
    val call = code.calledAt(read)!!
    val method = mutableClassDefBy(NESTED_LAYOUT).methods.single {
        it.name == trigger.name && it.parameterTypes.map(Any::toString) == trigger.parameterTypes.map(Any::toString)
    }
    return PullTriggerTarget(method, read, listener.type, call, held, load.registerB)
}

private fun BytecodePatchContext.findTabRetap(): TabRetapTarget {
    val homes = classesLoadingString(SCROLL_TITLE)
    val home = homes.singleOrNull() ?: refuse("expected one class loading \"$SCROLL_TITLE\", found ${homes.size}")
    val scrolls = home.methods.filter { scroll ->
        !AccessFlags.STATIC.isSet(scroll.accessFlags) && scroll.returnType == "V" &&
            scroll.parameterTypes.size == 1 && loadsString(scroll, SCROLL_TITLE)
    }
    val scroll = scrolls.singleOrNull()
        ?: refuse("expected one scroll(reason) in ${home.type}, found ${scrolls.size}")
    val reasons = classDefByOrNull(scroll.parameterTypes.single().toString())?.takeIf { it.superclass == ENUM }
        ?: refuse("${home.type} scroll doesn't take an enum")
    val handlers = home.methods.filter { it.scrollsFor(scroll, reasons) == HOME_PRESS }
    val handler = handlers.singleOrNull()
        ?: refuse("expected one ()V in ${home.type} scrolling for $HOME_PRESS, found ${handlers.size}")
    val declared = home.interfaces.mapNotNull { classDefByOrNull(it) }.filter { declaring ->
        declaring.methods.any { it.name == handler.name && it.parameterTypes.isEmpty() && it.returnType == "V" }
    }
    val retapType = declared.singleOrNull()
        ?: refuse("expected one interface declaring ${handler.name}()V, found ${declared.size}")

    val sites = mutableListOf<Pair<Method, Int>>()
    classDefForEach { cls ->
        if (isExtensionType(cls.type) || CLICK_LISTENER !in cls.interfaces) return@classDefForEach
        for (method in cls.methods) {
            if (AccessFlags.STATIC.isSet(method.accessFlags) || method.returnType != "V" ||
                method.parameterTypes.map(Any::toString) != listOf(FRAGMENT)
            ) continue
            val code = method.code()
            code.indices.filter { code[it].callsRetap(retapType.type, handler.name) }.forEach { sites += method to it }
        }
    }
    val (tapped, call) = sites.singleOrNull()
        ?: refuse("expected one tab button retap handler, found ${sites.size}")
    val button = tapped.localRegisterCount()
    if (button + 1 > 15) refuse("tab button register out of range")
    if (call in tapped.jumpTargets()) refuse("jump lands on tab button retap call")
    tapped.requireThisIntact(REFRESH_PATCH, listOf(call))
    tapped.requireParameterIntact(REFRESH_PATCH, 0, listOf(call))
    val answer = tapped.freeLocalsAt(REFRESH_PATCH, call, 1, highest = 255).single()

    val buttonClass = classDefBy(tapped.definingClass)
    val tabs = buttonClass.fields.filter { field ->
        !AccessFlags.STATIC.isSet(field.accessFlags) && classDefByOrNull(field.type)?.buildsTabs() == true
    }
    val tab = tabs.singleOrNull() ?: refuse("expected one tab field in ${buttonClass.type}, found ${tabs.size}")
    if (!AccessFlags.PUBLIC.isSet(buttonClass.accessFlags) || !AccessFlags.PUBLIC.isSet(tab.accessFlags)) {
        refuse("${buttonClass.type}->${tab.name} isn't public")
    }

    val ext = classDefByOrNull(REFRESH_CONFIRM) ?: refuse("extension missing $REFRESH_CONFIRM")
    ext.publicStatic(RETAP) ?: refuse("extension missing $RETAP")
    ext.objectStub("tab", ANY) ?: refuse("extension missing tab(Object) stub")
    ext.againStub() ?: refuse("extension missing again(Object, Object) stub")
    val method = mutableClassDefBy(tapped.definingClass).methods.single {
        it.name == tapped.name && it.parameterTypes.map(Any::toString) == listOf(FRAGMENT) && it.returnType == "V"
    }
    val invokeTapped = if (AccessFlags.PRIVATE.isSet(tapped.accessFlags)) "invoke-direct" else "invoke-virtual"
    return TabRetapTarget(method, call, button, answer, tab, invokeTapped)
}

private fun List<Instruction>.calledAt(read: Int): MethodReference? {
    val held = (this[read] as TwoRegisterInstruction).registerA
    val type = ((this[read] as ReferenceInstruction).reference as FieldReference).type
    val test = getOrNull(read + 1)
    if (test?.opcode != Opcode.IF_EQZ || (test as OneRegisterInstruction).registerA != held) return null
    val calls = getOrNull(read + 2)
    val called = (calls as? ReferenceInstruction)?.reference as? MethodReference
    if (calls?.opcode != Opcode.INVOKE_INTERFACE || called?.definingClass != type ||
        called.returnType != "V" || called.parameterTypes.isNotEmpty() ||
        (calls as FiveRegisterInstruction).registerC != held
    ) return null
    return called
}

private fun Method.scrollsFor(scroll: Method, reasons: ClassDef): String? {
    if (AccessFlags.STATIC.isSet(accessFlags) || parameterTypes.isNotEmpty() || returnType != "V") return null
    val code = code()
    val calls = code.indices.filter { at ->
        val called = (code[at] as? ReferenceInstruction)?.reference as? MethodReference
        code[at].opcode == Opcode.INVOKE_VIRTUAL &&
            called?.definingClass == scroll.definingClass &&
            called.name == scroll.name &&
            called.parameterTypes.map(Any::toString) == scroll.parameterTypes.map(Any::toString)
    }
    val at = calls.singleOrNull() ?: return null
    val invoke = code[at] as FiveRegisterInstruction
    val read = code.getOrNull(at - 1)
    val field = (read as? ReferenceInstruction)?.reference as? FieldReference
    if (invoke.registerCount != 2 || invoke.registerC != localRegisterCount() ||
        read?.opcode != Opcode.SGET_OBJECT ||
        (read as OneRegisterInstruction).registerA != invoke.registerD ||
        field?.definingClass != reasons.type
    ) return null
    return enumConstantName(reasons, field)
}

private fun Instruction.callsRetap(type: String, name: String): Boolean {
    val called = (this as? ReferenceInstruction)?.reference as? MethodReference ?: return false
    return opcode == Opcode.INVOKE_INTERFACE && called.definingClass == type &&
        called.name == name && called.parameterTypes.isEmpty() && called.returnType == "V"
}

private fun ClassDef.buildsTabs(): Boolean = superclass == ENUM && RELOADING_TABS.all { name ->
    fields.any { AccessFlags.STATIC.isSet(it.accessFlags) && it.type == type && enumConstantName(this, it) == name }
}

private fun ClassDef.listenerField(): FieldReference? {
    if (methods.none { it.name == "setRefreshing" && it.returnType == "V" && it.parameterTypes.map(Any::toString) == listOf("Z") }) {
        return null
    }
    return storedListener("setOnRefreshListener")
}

private fun ClassDef.storedListener(setter: String): FieldReference? {
    val stores = methods.singleOrNull {
        it.name == setter && it.returnType == "V" && it.parameterTypes.size == 1 && !AccessFlags.STATIC.isSet(it.accessFlags)
    } ?: return null
    val code = stores.code()
    if (code.size != 2 || code[0].opcode != Opcode.IPUT_OBJECT || code[1].opcode != Opcode.RETURN_VOID) return null
    val field = (code[0] as ReferenceInstruction).reference as FieldReference
    return field.takeIf { it.definingClass == type && it.type == stores.parameterTypes.single().toString() }
}

private fun Instruction.reads(field: FieldReference): Boolean {
    if (opcode != Opcode.IGET_OBJECT) return false
    val read = (this as ReferenceInstruction).reference as FieldReference
    return read.definingClass == field.definingClass && read.name == field.name && read.type == field.type
}

private fun ClassDef.objectStub(name: String, returns: String): Method? = methods.singleOrNull {
    it.name == name && it.returnType == returns &&
        it.parameterTypes.map(Any::toString) == listOf(ANY) && AccessFlags.STATIC.isSet(it.accessFlags)
}

private fun ClassDef.againStub(): Method? = methods.singleOrNull {
    it.name == "again" && it.returnType == "V" &&
        it.parameterTypes.map(Any::toString) == listOf(ANY, ANY) && AccessFlags.STATIC.isSet(it.accessFlags)
}

private fun ClassDef.spinnerStub(): Method? = methods.singleOrNull {
    it.name == "spinnerOff" && it.returnType == "V" &&
        it.parameterTypes.map(Any::toString) == listOf(VIEW) && AccessFlags.STATIC.isSet(it.accessFlags)
}

private fun ClassDef.refreshStub(): Method? = methods.singleOrNull {
    it.name == "refresh" && it.returnType == "V" &&
        it.parameterTypes.map(Any::toString) == listOf(ANY) && AccessFlags.STATIC.isSet(it.accessFlags)
}

private fun replaced(stub: Method, registers: Int, body: String): MutableMethod =
    ImmutableMethod(
        stub.definingClass, stub.name, stub.parameters, stub.returnType, stub.accessFlags, null,
        stub.hiddenApiRestrictions, ImmutableMethodImplementation(registers, emptyList(), null, null),
    ).toMutable().apply { addInstructions(0, body) }
