/*
 * Adapted from HushGram's "Watch again in the feed" patch (GPLv3)
 * https://github.com/SysAdminDoc/HushGram
 */
package app.frgram.patches.layout

import app.frgram.patches.shared.HushPortUtils.classesLoadingString
import app.frgram.patches.shared.HushPortUtils.code
import app.frgram.patches.shared.HushPortUtils.fieldRef
import app.frgram.patches.shared.HushPortUtils.freeLocalsAt
import app.frgram.patches.shared.HushPortUtils.loadsString
import app.frgram.patches.shared.HushPortUtils.localRegisterCount
import app.frgram.patches.shared.HushPortUtils.methodRef
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction

private const val CONTINUE_WATCHING = "continue_watching"
private const val CLICK_SETTER = "(Landroid/view/View\$OnClickListener;Landroid/view/View;)V"
private val MOVES = setOf(Opcode.MOVE_OBJECT, Opcode.MOVE_OBJECT_FROM16, Opcode.MOVE_OBJECT_16)

private fun refuse(why: String): Nothing = throw PatchException("Watch again in the feed: $why")

/**
 * Makes "Watch again" on a finished reel in the feed replay it in place. Instagram has that listener
 * already, behind a server flag of the end card's controller: the flag is forced on, and the listener
 * is also handed to the button where the card would pick another one (Saved, profile lists).
 * Does nothing when HushGram's own patch has hooked the controller.
 */
internal fun BytecodePatchContext.replayWatchAgainHere() {
    val controllers = classesLoadingString(CONTINUE_WATCHING).filter { owner ->
        owner.methods.any { loadsString(it, CONTINUE_WATCHING) } && owner.methods.any { it.isController() }
    }
    val controller = controllers.singleOrNull() ?: refuse("expected one end card controller, found ${controllers.size}")
    val hushGram = controller.methods.any { method ->
        method.code().any { it.methodRef()?.definingClass?.endsWith("/WatchAgain;") == true }
    }
    if (hushGram) return

    val sites = controller.methods.flatMap { method ->
        val code = method.code()
        code.indices.mapNotNull { at -> listenerRegister(code, at)?.let { Triple(method, at, it) } }
    }
    val (bind, at, listener) = sites.singleOrNull() ?: refuse("expected one Watch again listener, found ${sites.size}")
    val code = bind.code()
    val copy = (0 until at).singleOrNull {
        code[it].opcode in MOVES && (code[it] as OneRegisterInstruction).registerA == listener
    } ?: refuse("no single in-place listener copy")
    if (code.getOrNull(copy - 1)?.opcode != Opcode.IF_EQZ) refuse("no flag test over the copy")
    val read = code.getOrNull(copy - 2)?.takeIf { it.opcode == Opcode.IGET_BOOLEAN } ?: refuse("no flag read over the copy")
    val flag = read.fieldRef() ?: refuse("the flag read has no field")
    if (flag.definingClass != controller.type) refuse("the flag is not the controller's")

    val source = (code[copy] as TwoRegisterInstruction).registerB
    val made = (copy - 1 downTo 0).firstOrNull {
        code[it].opcode == Opcode.INVOKE_DIRECT && code[it].methodRef()?.name == "<init>" &&
            (code[it] as FiveRegisterInstruction).registerC == source
    } ?: refuse("nothing builds the in-place listener")
    val init = code[made].methodRef()!!
    if (init.parameterTypes.map(Any::toString) != listOf("Ljava/lang/Object;", "I")) refuse("unknown listener constructor $init")
    val call = code[made] as FiveRegisterInstruction
    val number = (made - 1 downTo 0).firstNotNullOfOrNull {
        val ins = code[it]
        (ins as? NarrowLiteralInstruction)?.takeIf { (ins as? OneRegisterInstruction)?.registerA == call.registerE }
    } ?: refuse("the listener's number isn't a constant")

    val setter = if (code[at + 1].opcode == Opcode.IF_EQZ) at + 2 else at + 1
    val self = bind.implementation!!.registerCount - 1
    val view = (code[setter] as FiveRegisterInstruction).registerD
    if (bind.parameterTypes.isNotEmpty() || listener > 15 || self > 15) refuse("the card setup has an unknown shape")
    val free = bind.freeLocalsAt("Watch again in the feed", setter, 1).single()

    val mutable = mutableClassDefBy(controller.type)
    mutable.methods.single {
        it.name == bind.name && it.parameterTypes.isEmpty() && it.returnType == bind.returnType
    }.addInstructions(
        setter,
        """
            new-instance v$listener, ${init.definingClass}
            const v$free, ${number.narrowLiteral}
            invoke-direct { v$listener, v$self, v$free }, $init
        """,
    )

    var forced = 0
    mutable.methods.filter { it.name == "<init>" }.forEach { constructor ->
        val body = constructor.code()
        val stores = body.indices.filter {
            body[it].opcode == Opcode.IPUT_BOOLEAN && body[it].fieldRef()?.toString() == flag.toString()
        }
        stores.reversed().forEach { store ->
            val value = (body[store] as TwoRegisterInstruction).registerA
            constructor.addInstructions(store, "const/16 v$value, 0x1")
            forced++
        }
    }
    if (forced == 0) refuse("no constructor stores the flag")
}

private fun Method.isController() =
    name == "<init>" && parameterTypes.firstOrNull()?.toString() == "Landroid/content/Context;" &&
        parameterTypes.count { it.toString() == "Z" } >= 3

/** The listener register when [at] reads a TextView off the card and hands it to a static click setter. */
private fun listenerRegister(code: List<Instruction>, at: Int): Int? {
    val read = code[at].takeIf { it.opcode == Opcode.IGET_OBJECT } ?: return null
    if (read.fieldRef()?.type != "Landroid/widget/TextView;") return null
    val view = (read as TwoRegisterInstruction).registerA
    var next = at + 1
    if (code.getOrNull(next)?.opcode == Opcode.IF_EQZ) next++
    val call = code.getOrNull(next)?.takeIf { it.opcode == Opcode.INVOKE_STATIC } ?: return null
    val method = call.methodRef() ?: return null
    val shape = "(${method.parameterTypes.joinToString("")})${method.returnType}"
    if (shape != CLICK_SETTER || (call as FiveRegisterInstruction).registerCount != 2 || call.registerD != view) return null
    return call.registerC
}
