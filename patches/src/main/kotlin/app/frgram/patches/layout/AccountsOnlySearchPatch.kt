package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.removeInstructions
import app.morphe.patcher.fingerprint
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference

private const val ACCOUNTS_ONLY_CLASS = "Lapp/frgram/extension/instagram/AccountsOnlySearch;"
private const val KEYWORD_CAST_MSG = "null cannot be cast to non-null type com.instagram.search.common.recyclerview.model.KeywordSearchModel"
private const val SEARCH_ITEM_CAST_MSG = "null cannot be cast to non-null type com.instagram.search.common.recyclerview.model.SearchItemModel"
private const val HOLDER_CAST_MSG = "null cannot be cast to non-null type com.instagram.search.common.ui.KeywordRowViewBinder.Holder"
private const val CIRCULAR_IMAGE_VIEW = "Lcom/instagram/common/ui/widget/imageview/CircularImageView;"
private const val SIMPLE_IMAGE_VIEW = "Lcom/instagram/common/ui/base/IgSimpleImageView;"
private const val FRAME_LAYOUT = "Landroid/widget/FrameLayout;"
private const val ANDROID_VIEW = "Landroid/view/View;"

private val typeaheadStateHandlerFingerprint = fingerprint {
    strings(KEYWORD_CAST_MSG, SEARCH_ITEM_CAST_MSG)
}

private val keywordBindHolderFingerprint = fingerprint {
    strings(HOLDER_CAST_MSG)
}

@Suppress("unused")
val accountsOnlySearchPatch = bytecodePatch(
    name = "Accounts only in search",
    description = "Turns account super-keyword rows into direct account-style rows (avatar on left, tap opens profile directly) while keeping plain keywords untouched.",
    default = true
) {
    category("Search")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate("Accounts only in search", "install", ACCOUNTS_ONLY_CLASS)

        // 1. Discover KeywordSearchModel and SearchItemModel.state.isSuperKeyword (LX/0SUu.A0K:Z).
        val handlerInsns = typeaheadStateHandlerFingerprint.method.implementation?.instructions?.toList()
            ?: throw PatchException("Accounts only in search: typeahead handler has no instructions")

        var keywordModelType: String? = null
        for (i in handlerInsns.indices) {
            val str = ((handlerInsns[i] as? ReferenceInstruction)?.reference as? StringReference)?.string
            if (str == KEYWORD_CAST_MSG) {
                for (j in i + 1 until minOf(handlerInsns.size, i + 8)) {
                    if (handlerInsns[j].opcode == Opcode.CHECK_CAST) {
                        keywordModelType = ((handlerInsns[j] as ReferenceInstruction).reference as TypeReference).type
                        break
                    }
                }
                break
            }
        }
        val kwType = keywordModelType
            ?: throw PatchException("Accounts only in search: KeywordSearchModel type not found")

        var isSuperKeywordField: FieldReference? = null
        outer@ for (i in handlerInsns.indices) {
            if (handlerInsns[i].opcode == Opcode.INSTANCE_OF &&
                ((handlerInsns[i] as ReferenceInstruction).reference as TypeReference).type == kwType
            ) {
                for (j in i + 1 until minOf(handlerInsns.size - 1, i + 8)) {
                    if (handlerInsns[j].opcode == Opcode.IGET_OBJECT &&
                        handlerInsns[j + 1].opcode == Opcode.IGET_BOOLEAN
                    ) {
                        val stField = (handlerInsns[j] as ReferenceInstruction).reference as FieldReference
                        val skwField = (handlerInsns[j + 1] as ReferenceInstruction).reference as FieldReference
                        if (stField.type == skwField.definingClass) {
                            isSuperKeywordField = skwField
                            break@outer
                        }
                    }
                }
            }
        }
        val skwField = isSuperKeywordField
            ?: throw PatchException("Accounts only in search: isSuperKeyword field not found")

        // 2. Discover KeywordRowViewBinder.Holder (LX/0T1d) and binder method (LX/0T0s.A02).
        val bindInsns = keywordBindHolderFingerprint.method.implementation?.instructions?.toList()
            ?: throw PatchException("Accounts only in search: keyword bind caller has no instructions")

        var holderType: String? = null
        for (i in bindInsns.indices) {
            val str = ((bindInsns[i] as? ReferenceInstruction)?.reference as? StringReference)?.string
            if (str == HOLDER_CAST_MSG) {
                for (j in i + 1 until minOf(bindInsns.size, i + 8)) {
                    if (bindInsns[j].opcode == Opcode.CHECK_CAST) {
                        holderType = ((bindInsns[j] as ReferenceInstruction).reference as TypeReference).type
                        break
                    }
                }
                break
            }
        }
        val hType = holderType
            ?: throw PatchException("Accounts only in search: KeywordRowViewBinder.Holder type not found")

        val binderRef = bindInsns.firstOrNull { insn ->
            (insn.opcode == Opcode.INVOKE_STATIC_RANGE || insn.opcode == Opcode.INVOKE_STATIC) && run {
                val ref = (insn as ReferenceInstruction).reference as MethodReference
                ref.returnType == "V" &&
                    ref.parameterTypes.contains(hType) &&
                    ref.parameterTypes.contains(skwField.definingClass) &&
                    ref.parameterTypes.contains("Landroid/content/Context;")
            }
        }?.let { (it as ReferenceInstruction).reference as MethodReference }
            ?: throw PatchException("Accounts only in search: KeywordRowViewBinder bind method not found")

        val holderClass = classDefBy(hType)
        val rowField = holderClass.fields.firstOrNull { it.type == ANDROID_VIEW }
            ?: throw PatchException("Accounts only in search: Holder row View field not found")
        val avatarFrameField = holderClass.fields.firstOrNull { it.type == FRAME_LAYOUT }
            ?: throw PatchException("Accounts only in search: Holder avatar FrameLayout field not found")
        val leftBadgeField = holderClass.fields.firstOrNull { it.type == SIMPLE_IMAGE_VIEW }

        // A02() returns the right-side CircularImageView avatar; the other CircularImageView is the left magnifying glass.
        val rightAvatarFieldName = holderClass.methods
            .firstOrNull { it.returnType == CIRCULAR_IMAGE_VIEW && it.parameterTypes.isEmpty() }
            ?.implementation?.instructions
            ?.firstOrNull { it.opcode == Opcode.IGET_OBJECT }
            ?.let { ((it as ReferenceInstruction).reference as FieldReference).name }

        val leftIconField = holderClass.fields.firstOrNull {
            it.type == CIRCULAR_IMAGE_VIEW && it.name != rightAvatarFieldName
        } ?: holderClass.fields.firstOrNull { it.type == CIRCULAR_IMAGE_VIEW }
            ?: throw PatchException("Accounts only in search: Holder left icon field not found")

        // 3. Populate register-safe stubs on AccountsOnlySearch.
        val extClass = mutableClassDefBy(ACCOUNTS_ONLY_CLASS)
        fun replaceBody(name: String, smali: String) {
            val m = extClass.methods.single { it.name == name }
            val count = m.implementation?.instructions?.size ?: 0
            if (count > 0) {
                m.removeInstructions(0, count)
            }
            m.addInstructions(0, smali.trimIndent())
        }

        replaceBody(
            "isSuperKeywordState",
            """
                check-cast p0, ${skwField.definingClass}
                iget-boolean v0, p0, ${skwField.definingClass}->${skwField.name}:Z
                return v0
            """
        )
        replaceBody(
            "getRowView",
            """
                check-cast p0, $hType
                iget-object v0, p0, $hType->${rowField.name}:$ANDROID_VIEW
                return-object v0
            """
        )
        replaceBody(
            "getLeftIconView",
            """
                check-cast p0, $hType
                iget-object v0, p0, $hType->${leftIconField.name}:$CIRCULAR_IMAGE_VIEW
                return-object v0
            """
        )
        replaceBody(
            "getAvatarFrameView",
            """
                check-cast p0, $hType
                iget-object v0, p0, $hType->${avatarFrameField.name}:$FRAME_LAYOUT
                return-object v0
            """
        )
        if (leftBadgeField != null) {
            replaceBody(
                "getLeftBadgeView",
                """
                    check-cast p0, $hType
                    iget-object v0, p0, $hType->${leftBadgeField.name}:$SIMPLE_IMAGE_VIEW
                    return-object v0
                """
            )
        }

        // 4. Hook every return-void of KeywordRowViewBinder.bind (LX/0T0s.A02) so super-keyword
        //    rows are transformed right after Instagram finishes binding avatar, text, and click listeners.
        val binderClass = mutableClassDefBy(binderRef.definingClass)
        val binderMethod = binderClass.methods.firstOrNull { m ->
            m.name == binderRef.name &&
                m.parameterTypes == binderRef.parameterTypes &&
                m.returnType == binderRef.returnType
        } ?: throw PatchException("Accounts only in search: binder method impl not found")

        val holderParamIdx = binderMethod.parameterTypes.indexOf(hType)
        val stateParamIdx = binderMethod.parameterTypes.indexOf(skwField.definingClass)
        if (holderParamIdx < 0 || stateParamIdx < 0) {
            throw PatchException("Accounts only in search: binder parameter indices not found")
        }

        val binderInsns = binderMethod.implementation?.instructions?.toList()
            ?: throw PatchException("Accounts only in search: binder method has no instructions")
        val returnIndices = binderInsns.indices.filter { binderInsns[it].opcode == Opcode.RETURN_VOID }
        for (retIdx in returnIndices.reversed()) {
            binderMethod.addInstructions(
                retIdx,
                """
                    invoke-static {}, $ACCOUNTS_ONLY_CLASS->endBind()V
                """.trimIndent()
            )
        }
        // Save holder & state at index 0 because LX/0T0s.A02 overwrites p4 and p7 before return-void.
        binderMethod.addInstructions(
            0,
            """
                move-object/from16 v0, p$holderParamIdx
                move-object/from16 v1, p$stateParamIdx
                invoke-static {v0, v1}, $ACCOUNTS_ONLY_CLASS->beginBind(Ljava/lang/Object;Ljava/lang/Object;)V
            """.trimIndent()
        )
    }
}
