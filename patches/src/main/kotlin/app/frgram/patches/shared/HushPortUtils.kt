package app.frgram.patches.shared

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.util.proxy.mutableTypes.MutableClass
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OffsetInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.instruction.SwitchPayload
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction35c
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation

/**
 * Self-contained bytecode analysis helpers ported from HushGram for FRgram's
 * Morphe Patcher 2.6.0 patches (Ask before refresh & Reels long-press floating buttons).
 */
internal object HushPortUtils {
    const val EXTENSION_PREFIX_HG = "Lapp/hushgram/"
    const val EXTENSION_PREFIX_FR = "Lapp/frgram/"

    fun isExtensionType(type: String): Boolean =
        type.startsWith(EXTENSION_PREFIX_HG) || type.startsWith(EXTENSION_PREFIX_FR)

    fun Method.code(): List<Instruction> =
        implementation?.instructions?.toList().orEmpty()

    fun Method.localRegisterCount(): Int {
        val impl = implementation ?: return 0
        val paramRegs = parameterTypes.sumOf { if (it.toString() == "J" || it.toString() == "D") 2 else 1 }
        val receiver = if (AccessFlags.STATIC.isSet(accessFlags)) 0 else 1
        return impl.registerCount - paramRegs - receiver
    }

    fun Instruction.stringLoaded(): String? {
        if (opcode != Opcode.CONST_STRING && opcode != Opcode.CONST_STRING_JUMBO) return null
        return ((this as? ReferenceInstruction)?.reference as? StringReference)?.string
    }

    fun Instruction.methodRef(): MethodReference? =
        (this as? ReferenceInstruction)?.reference as? MethodReference

    fun Instruction.fieldRef(): FieldReference? =
        (this as? ReferenceInstruction)?.reference as? FieldReference

    fun Instruction.argumentRegisters(): List<Int> = when (this) {
        is FiveRegisterInstruction -> {
            val all = listOf(registerC, registerD, registerE, registerF, registerG)
            all.take(registerCount)
        }
        is RegisterRangeInstruction -> (startRegister until startRegister + registerCount).toList()
        else -> emptyList()
    }

    private val poolCaches =
        java.util.WeakHashMap<BytecodePatchContext, MutableMap<String, Map<Int, String>>>()

    private fun BytecodePatchContext.poolCache(): MutableMap<String, Map<Int, String>> =
        synchronized(poolCaches) { poolCaches.getOrPut(this) { HashMap() } }

    fun BytecodePatchContext.loadsString(method: Method, value: String): Boolean {
        val code = method.code()
        return loadsString(code, value)
    }

    fun BytecodePatchContext.loadsString(code: List<Instruction>, value: String): Boolean {
        if (code.isEmpty()) return false
        for (i in code.indices) {
            if (code[i].stringLoaded() == value) return true
        }
        return poolAsks(code).any { (at, number) ->
            val pool = code[at].methodRef() ?: return@any false
            pooledString(pool, number) == value
        }
    }

    fun BytecodePatchContext.classesLoadingString(value: String): List<ClassDef> {
        val matches = mutableListOf<ClassDef>()
        classDefForEach { cls ->
            if (isExtensionType(cls.type)) return@classDefForEach
            if (cls.methods.any { loadsString(it, value) }) {
                matches += cls
            }
        }
        return matches
    }

    fun BytecodePatchContext.classesTouching(targetType: String): List<ClassDef> {
        val matches = mutableListOf<ClassDef>()
        classDefForEach { cls ->
            if (isExtensionType(cls.type)) return@classDefForEach
            val hits = cls.methods.any { m ->
                val impl = m.implementation ?: return@any false
                impl.instructions.any { ins ->
                    when (val ref = (ins as? ReferenceInstruction)?.reference) {
                        is MethodReference -> ref.definingClass == targetType
                        is FieldReference -> ref.definingClass == targetType
                        else -> false
                    }
                }
            }
            if (hits) matches += cls
        }
        return matches
    }

    private fun poolAsks(code: List<Instruction>): List<Pair<Int, Int>> {
        var calls: MutableList<Int>? = null
        for (at in code.indices) {
            val ins = code[at]
            if (ins.opcode != Opcode.INVOKE_STATIC) continue
            val pool = ins.methodRef() ?: continue
            if (pool.returnType != "Ljava/lang/String;") continue
            val params = pool.parameterTypes
            if (params.size != 1 || params[0].toString() != "I") continue
            if (calls == null) calls = ArrayList(4)
            calls.add(at)
        }
        if (calls == null) return emptyList()

        fun number(load: Int, call: Int): Int? {
            if (load < 0 || load >= code.size) return null
            val literal = code[load] as? NarrowLiteralInstruction ?: return null
            val target = (code[call] as? Instruction35c)?.registerC ?: return null
            return literal.narrowLiteral.takeIf {
                (literal as? OneRegisterInstruction)?.registerA == target
            }
        }

        val asks = ArrayList<Pair<Int, Int>>(calls.size)
        for (at in calls) {
            number(at - 1, at)?.let { asks += at to it }
        }

        var gotos: MutableList<Int>? = null
        for (i in code.indices) {
            val op = code[i].opcode
            if (op == Opcode.GOTO || op == Opcode.GOTO_16 || op == Opcode.GOTO_32) {
                if (gotos == null) gotos = ArrayList(4)
                gotos.add(i)
            }
        }
        if (gotos == null) return asks

        val address = IntArray(code.size + 1)
        for (i in code.indices) address[i + 1] = address[i] + code[i].codeUnits
        val callAt = HashMap<Int, Int>(calls.size * 2)
        for (at in calls) callAt[address[at]] = at
        for (jump in gotos) {
            val call = callAt[address[jump] + (code[jump] as OffsetInstruction).codeOffset] ?: continue
            number(jump - 1, call)?.let { asks += call to it }
        }
        return asks
    }

    private fun BytecodePatchContext.pooledString(pool: MethodReference, number: Int): String? {
        val key = "${pool.definingClass}->${pool.name}"
        val cache = poolCache()
        val table = cache.getOrPut(key) { buildPoolTable(pool) }
        return table[number]
    }

    private fun BytecodePatchContext.buildPoolTable(pool: MethodReference): Map<Int, String> {
        val method = classDefByOrNull(pool.definingClass)?.methods?.singleOrNull {
            it.name == pool.name &&
                it.parameterTypes.size == 1 &&
                it.parameterTypes[0].toString() == "I" &&
                it.returnType == pool.returnType
        } ?: return emptyMap()
        val code = method.code()
        if (code.isEmpty()) return emptyMap()

        var hasSwitch = false
        for (i in code.indices) {
            val op = code[i].opcode
            if (op == Opcode.PACKED_SWITCH || op == Opcode.SPARSE_SWITCH) {
                hasSwitch = true
                break
            }
        }
        if (!hasSwitch) return emptyMap()

        val address = IntArray(code.size + 1)
        val indexByAddr = HashMap<Int, Int>(code.size * 2)
        for (i in code.indices) {
            indexByAddr[address[i]] = i
            address[i + 1] = address[i] + code[i].codeUnits
        }

        val map = HashMap<Int, String>()
        for (sw in code.indices) {
            val op = code[sw].opcode
            if (op != Opcode.PACKED_SWITCH && op != Opcode.SPARSE_SWITCH) continue
            val payloadIdx = indexByAddr[address[sw] + (code[sw] as OffsetInstruction).codeOffset] ?: continue
            val payload = code.getOrNull(payloadIdx) as? SwitchPayload ?: continue
            for (elem in payload.switchElements) {
                val loadIdx = indexByAddr[address[sw] + elem.offset] ?: continue
                val str = code.getOrNull(loadIdx)?.stringLoaded() ?: continue
                map[elem.key] = str
            }
        }
        return if (map.isEmpty()) emptyMap() else map
    }

    fun Method.jumpTargets(): Set<Int> {
        val code = code()
        if (code.isEmpty()) return emptySet()
        val address = IntArray(code.size + 1)
        code.forEachIndexed { i, ins -> address[i + 1] = address[i] + ins.codeUnits }
        val indexByAddr = HashMap<Int, Int>(code.size)
        for (i in code.indices) indexByAddr[address[i]] = i
        val targets = mutableSetOf<Int>()
        for (i in code.indices) {
            val ins = code[i]
            if (ins is OffsetInstruction &&
                ins.opcode != Opcode.PACKED_SWITCH &&
                ins.opcode != Opcode.SPARSE_SWITCH &&
                ins.opcode != Opcode.FILL_ARRAY_DATA
            ) {
                indexByAddr[address[i] + ins.codeOffset]?.let { targets += it }
            }
            if (ins.opcode == Opcode.PACKED_SWITCH || ins.opcode == Opcode.SPARSE_SWITCH) {
                val payload = code.getOrNull(indexByAddr[address[i] + (ins as OffsetInstruction).codeOffset] ?: -1) as? SwitchPayload
                payload?.switchElements?.forEach { elem ->
                    indexByAddr[address[i] + elem.offset]?.let { targets += it }
                }
            }
        }
        return targets
    }

    fun Method.requireThisIntact(what: String, readAt: Collection<Int>) {
        if (AccessFlags.STATIC.isSet(accessFlags)) {
            throw PatchException("$what: $definingClass->$name is static")
        }
        val thisReg = localRegisterCount()
        requireEntryValueAt(what, "this (v$thisReg)", setOf(thisReg), readAt)
    }

    fun Method.requireParameterIntact(what: String, parameterIndex: Int, readAt: Collection<Int>) {
        val base = localRegisterCount() + if (AccessFlags.STATIC.isSet(accessFlags)) 0 else 1
        val reg = base + (0 until parameterIndex).sumOf {
            val t = parameterTypes[it].toString()
            if (t == "J" || t == "D") 2 else 1
        }
        val t = parameterTypes[parameterIndex].toString()
        val regs = if (t == "J" || t == "D") setOf(reg, reg + 1) else setOf(reg)
        requireEntryValueAt(what, "p$parameterIndex (v$reg)", regs, readAt)
    }

    private fun Method.requireEntryValueAt(
        what: String,
        label: String,
        registers: Set<Int>,
        readAt: Collection<Int>,
    ) {
        val code = code()
        if (code.isEmpty() || readAt.isEmpty()) return
        val address = IntArray(code.size + 1)
        code.forEachIndexed { i, ins -> address[i + 1] = address[i] + ins.codeUnits }
        val indexByAddr = HashMap<Int, Int>(code.size)
        for (i in code.indices) indexByAddr[address[i]] = i

        val preds = Array(code.size) { mutableListOf<Int>() }
        for (i in code.indices) {
            val ins = code[i]
            val op = ins.opcode
            val isUncondJump = op == Opcode.GOTO || op == Opcode.GOTO_16 || op == Opcode.GOTO_32
            val isTerm = op == Opcode.RETURN_VOID || op == Opcode.RETURN || op == Opcode.RETURN_WIDE ||
                op == Opcode.RETURN_OBJECT || op == Opcode.THROW
            if (!isUncondJump && !isTerm && i + 1 < code.size) {
                preds[i + 1] += i
            }
            if (ins is OffsetInstruction &&
                op != Opcode.PACKED_SWITCH &&
                op != Opcode.SPARSE_SWITCH &&
                op != Opcode.FILL_ARRAY_DATA
            ) {
                indexByAddr[address[i] + ins.codeOffset]?.let { target ->
                    if (target in preds.indices) preds[target] += i
                }
            }
            if (op == Opcode.PACKED_SWITCH || op == Opcode.SPARSE_SWITCH) {
                val payload = code.getOrNull(indexByAddr[address[i] + (ins as OffsetInstruction).codeOffset] ?: -1) as? SwitchPayload
                payload?.switchElements?.forEach { elem ->
                    indexByAddr[address[i] + elem.offset]?.let { target ->
                        if (target in preds.indices) preds[target] += i
                    }
                }
            }
        }

        // Backward walk from readAt to find every instruction that can run before readAt.
        val canReach = BooleanArray(code.size)
        val queue = ArrayDeque<Int>()
        for (target in readAt) {
            if (target in preds.indices) {
                for (p in preds[target]) {
                    if (!canReach[p]) {
                        canReach[p] = true
                        queue += p
                    }
                }
            }
        }
        while (queue.isNotEmpty()) {
            val cur = queue.removeFirst()
            for (p in preds[cur]) {
                if (!canReach[p]) {
                    canReach[p] = true
                    queue += p
                }
            }
        }

        for (i in code.indices) {
            if (!canReach[i]) continue
            if (registers.any { writesRegister(code[i], it) }) {
                throw PatchException("$what: $definingClass->$name overwrites $label at $i")
            }
        }
    }

    private fun writesRegister(ins: Instruction, reg: Int): Boolean {
        val op = ins.opcode
        // check-cast verifies the type in place without replacing the parameter value.
        if (op == Opcode.CHECK_CAST) return false
        if (!op.setsRegister() && !op.setsWideRegister()) return false
        if (ins !is OneRegisterInstruction) return false
        return ins.registerA == reg || (op.setsWideRegister() && ins.registerA + 1 == reg)
    }

    /**
     * Picks [count] local registers that are safe to clobber at [at] (never read before being written
     * on any subsequent instruction inside the simple forward window or fallback to lowest locals).
     */
    fun Method.freeLocalsAt(what: String, at: Int, count: Int, highest: Int = 15): List<Int> {
        val locals = localRegisterCount()
        val limit = minOf(locals - 1, highest)
        if (locals < count) {
            throw PatchException("$what: $definingClass->$name has only $locals local registers, needs $count")
        }
        val code = code()
        val live = mutableSetOf<Int>()
        for (i in at until code.size) {
            val ins = code[i]
            // Collect registers read at or after [at]
            readRegisters(ins).forEach { if (it in 0..limit) live += it }
        }
        val free = (0..limit).filter { it !in live }
        if (free.size >= count) return free.take(count)

        // Simple fallback: pick locals not read in the immediate instructions [at, min(size, at+16))
        val nearLive = mutableSetOf<Int>()
        for (i in at until minOf(code.size, at + 16)) {
            readRegisters(code[i]).forEach { if (it in 0..limit) nearLive += it }
        }
        val nearFree = (0..limit).filter { it !in nearLive }
        if (nearFree.size >= count) return nearFree.take(count)

        throw PatchException("$what: could not find $count free local register(s) in $definingClass->$name at $at")
    }

    private fun readRegisters(ins: Instruction): List<Int> {
        val out = mutableListOf<Int>()
        when (ins) {
            is FiveRegisterInstruction -> out.addAll(ins.argumentRegisters())
            is RegisterRangeInstruction -> out.addAll(ins.argumentRegisters())
            is TwoRegisterInstruction -> {
                if (!ins.opcode.setsRegister() && !ins.opcode.setsWideRegister()) out += ins.registerA
                out += ins.registerB
            }
            is OneRegisterInstruction -> {
                if (!ins.opcode.setsRegister() && !ins.opcode.setsWideRegister()) out += ins.registerA
            }
        }
        return out
    }

    fun ClassDef.publicStatic(descriptor: String): Method? {
        val sig = descriptor.substringAfter("->")
        val name = sig.substringBefore("(")
        val paramsAndRet = sig.substring(name.length)
        return methods.singleOrNull {
            AccessFlags.PUBLIC.isSet(it.accessFlags) &&
                AccessFlags.STATIC.isSet(it.accessFlags) &&
                it.name == name &&
                it.parameterTypes.joinToString("", "(", ")") + it.returnType == paramsAndRet
        }
    }

    fun ClassDef.publicInstance(name: String, params: List<String>, returnType: String): Method? =
        methods.singleOrNull {
            AccessFlags.PUBLIC.isSet(it.accessFlags) &&
                !AccessFlags.STATIC.isSet(it.accessFlags) &&
                it.name == name &&
                it.parameterTypes.map(Any::toString) == params &&
                it.returnType == returnType
        }

    fun rewriteStub(bridges: MutableClass, stub: MutableMethod, locals: Int, body: String) {
        val parameters = stub.parameterTypes.sumOf { if (it.toString() == "J" || it.toString() == "D") 2 else 1 }
        bridges.methods.remove(stub)
        bridges.methods.add(
            ImmutableMethod(
                stub.definingClass, stub.name, stub.parameters, stub.returnType,
                stub.accessFlags, stub.annotations, stub.hiddenApiRestrictions,
                ImmutableMethodImplementation(locals + parameters, emptyList(), null, null),
            ).toMutable().apply { addInstructions(0, body) },
        )
    }

    fun enumConstantName(enum: ClassDef, field: FieldReference): String? {
        val code = enum.methods.singleOrNull { it.name == "<clinit>" }?.code() ?: return null
        val stores = code.indices.filter { index ->
            val stored = code[index].fieldRef()
            code[index].opcode == Opcode.SPUT_OBJECT &&
                stored?.definingClass == field.definingClass &&
                stored.name == field.name
        }
        val store = stores.singleOrNull() ?: return null
        val constant = (code[store] as OneRegisterInstruction).registerA

        factoryNameAt(enum, code, store, constant)?.let { (callAt, nameReg) ->
            val load = (callAt - 1 downTo 0).firstOrNull { idx ->
                val ins = code[idx]
                ins.opcode.setsRegister() && (ins as? OneRegisterInstruction)?.registerA == nameReg
            } ?: return null
            return code[load].stringLoaded()
        }

        val construct = (store - 1 downTo 0).firstOrNull { index ->
            val called = code[index].methodRef()
            val receiver = code[index].argumentRegisters().firstOrNull()
            called?.name == "<init>" && called.definingClass == enum.type && receiver != null &&
                (receiver == constant || copiedInto(code, index, receiver) == constant)
        } ?: return null
        if ((construct until store).any { code[it].opcode == Opcode.SPUT_OBJECT }) return null
        val args = code[construct].argumentRegisters()
        if (args.size < 2) return null
        val nameReg = args[1]
        val load = (construct - 1 downTo 0).firstOrNull { idx ->
            val ins = code[idx]
            ins.opcode.setsRegister() && (ins as? OneRegisterInstruction)?.registerA == nameReg
        } ?: return null
        return code[load].stringLoaded()
    }

    private fun copiedInto(code: List<Instruction>, at: Int, reg: Int): Int? {
        for (i in at - 1 downTo maxOf(0, at - 4)) {
            val ins = code[i]
            if (ins.opcode == Opcode.MOVE_OBJECT || ins.opcode == Opcode.MOVE_OBJECT_FROM16) {
                val two = ins as TwoRegisterInstruction
                if (two.registerA == reg) return two.registerB
            }
        }
        return null
    }

    private fun factoryNameAt(enum: ClassDef, code: List<Instruction>, store: Int, constant: Int): Pair<Int, Int>? {
        val made = code.getOrNull(store - 1)
        if (made?.opcode != Opcode.MOVE_RESULT_OBJECT || (made as OneRegisterInstruction).registerA != constant) return null
        val callAt = store - 2
        val call = code.getOrNull(callAt) ?: return null
        if (call.opcode != Opcode.INVOKE_STATIC && call.opcode != Opcode.INVOKE_STATIC_RANGE) return null
        val called = call.methodRef() ?: return null
        if (called.definingClass != enum.type || called.returnType != enum.type ||
            called.parameterTypes.firstOrNull()?.toString() != "Ljava/lang/String;"
        ) return null
        val factory = enum.methods.singleOrNull {
            it.name == called.name && it.returnType == called.returnType &&
                it.parameterTypes.map(CharSequence::toString) == called.parameterTypes.map(CharSequence::toString)
        } ?: return null
        val body = factory.code()
        if (body.size != 3 || body[0].opcode != Opcode.NEW_INSTANCE || body[2].opcode != Opcode.RETURN_OBJECT) return null
        val nameReg = call.argumentRegisters().firstOrNull() ?: return null
        return callAt to nameReg
    }
}
