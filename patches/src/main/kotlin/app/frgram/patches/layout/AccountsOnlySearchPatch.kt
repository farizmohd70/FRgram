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
private const val KEYWORD_CLASS = "Lcom/instagram/model/keyword/Keyword;"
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
    description = "Turns account super-keyword rows into direct account-style rows (avatar on left, tap opens profile directly, × button to clear individual rows) while keeping plain keywords untouched.",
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

        val rightAvatarFieldName = holderClass.methods
            .firstOrNull { it.returnType == CIRCULAR_IMAGE_VIEW && it.parameterTypes.isEmpty() }
            ?.implementation?.instructions
            ?.firstOrNull { it.opcode == Opcode.IGET_OBJECT }
            ?.let { ((it as ReferenceInstruction).reference as FieldReference).name }

        val leftIconField = holderClass.fields.firstOrNull {
            it.type == CIRCULAR_IMAGE_VIEW && it.name != rightAvatarFieldName
        } ?: holderClass.fields.firstOrNull { it.type == CIRCULAR_IMAGE_VIEW }
            ?: throw PatchException("Accounts only in search: Holder left icon field not found")

        // 3. Discover Fme handlers (LX/0SYU.Fme and LX/0ZL7.Fme) + profile action (LX/0hZn) + user wrapper (LX/0R87).
        val analyticsInterface = binderRef.parameterTypes[1].toString()
        val fmeTargets = mutableListOf<Pair<String, MethodReference>>()
        var profileActionType: String? = null
        var userWrapperType: String? = null
        var actionAnalyticsFieldName: String? = null
        var actionUserFieldName: String? = null
        var srType: String? = null
        var actionInterface: String? = null

        classDefForEach { cd ->
            val m = cd.methods.firstOrNull { method ->
                method.returnType == "V" &&
                    method.parameterTypes.size == 4 &&
                    method.parameterTypes[1] == skwField.definingClass &&
                    method.parameterTypes[3] == "Z" &&
                    method.name == "Fme"
            } ?: return@classDefForEach

            val mInsns = m.implementation?.instructions?.toList() ?: return@classDefForEach
            for (insn in mInsns) {
                if (insn.opcode == Opcode.INSTANCE_OF) {
                    val candType = ((insn as ReferenceInstruction).reference as TypeReference).type
                    val candDef = classDefByOrNull(candType) ?: continue
                    val candFields = candDef.instanceFields.toList()
                    if (candFields.size == 2) {
                        val aField = candFields.firstOrNull { it.type == analyticsInterface }
                        val uField = candFields.firstOrNull { it.type != analyticsInterface }
                        if (aField != null && uField != null) {
                            profileActionType = candType
                            actionAnalyticsFieldName = aField.name
                            actionUserFieldName = uField.name
                            userWrapperType = uField.type
                            srType = m.parameterTypes[0].toString()
                            actionInterface = m.parameterTypes[2].toString()
                            fmeTargets.add(cd.type to m)
                            break
                        }
                    }
                }
            }
        }

        val pActionType = profileActionType
            ?: throw PatchException("Accounts only in search: profile action class (LX/0hZn) not found")
        val uWrapperType = userWrapperType
            ?: throw PatchException("Accounts only in search: user wrapper class (LX/0R87) not found")
        val srClassType = srType
            ?: throw PatchException("Accounts only in search: search result class (LX/0SRs) not found")
        val actInterface = actionInterface
            ?: throw PatchException("Accounts only in search: action interface (LX/0kvl) not found")

        val uWrapperDef = classDefBy(uWrapperType)
        val uWrapperCtor = uWrapperDef.methods.firstOrNull { m ->
            m.name == "<init>" && m.parameterTypes.size == 1 && m.returnType == "V"
        } ?: throw PatchException("Accounts only in search: user wrapper 1-arg constructor not found")
        val userTreeType = uWrapperCtor.parameterTypes[0].toString()

        val srDef = classDefBy(srClassType)
        val kwField = srDef.instanceFields.firstOrNull { it.type == KEYWORD_CLASS }
            ?: throw PatchException("Accounts only in search: Keyword field on $srClassType not found")

        val kwDef = classDefBy(KEYWORD_CLASS)
        val userTreeField = kwDef.instanceFields.firstOrNull { it.type == userTreeType }
            ?: throw PatchException("Accounts only in search: userTree field ($userTreeType) on Keyword not found")

        // 4. Populate register-safe stubs on AccountsOnlySearch.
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
        replaceBody(
            "getKeywordFromSearchResult",
            """
                check-cast p0, $srClassType
                iget-object v0, p0, $srClassType->${kwField.name}:$KEYWORD_CLASS
                return-object v0
            """
        )
        replaceBody(
            "getUserTreeFromKeyword",
            """
                check-cast p0, $KEYWORD_CLASS
                iget-object v0, p0, $KEYWORD_CLASS->${userTreeField.name}:$userTreeType
                return-object v0
            """
        )
        replaceBody(
            "wrapUserTree",
            """
                new-instance v0, $uWrapperType
                check-cast p0, $userTreeType
                invoke-direct {v0, p0}, $uWrapperType-><init>($userTreeType)V
                return-object v0
            """
        )
        replaceBody(
            "createProfileAction",
            """
                new-instance v0, $pActionType
                invoke-direct {v0}, Ljava/lang/Object;-><init>()V
                check-cast p0, $uWrapperType
                iput-object p0, v0, $pActionType->$actionUserFieldName:$uWrapperType
                check-cast p1, $analyticsInterface
                iput-object p1, v0, $pActionType->$actionAnalyticsFieldName:$analyticsInterface
                return-object v0
            """
        )

        // 5. Hook every Fme handler (LX/0SYU.Fme, LX/0ZL7.Fme) so tapping ANY part of a
        //    super-keyword row passes LX/0hZn and opens the linked account profile directly.
        if (fmeTargets.size < 2) {
            throw PatchException(
                "Accounts only in search: expected >=2 Fme handlers, found ${fmeTargets.size}: ${fmeTargets.map { it.first }}"
            )
        }
        val hookedFmeOwners = fmeTargets.map { it.first }.toMutableSet()
        for ((ownerType, ref) in fmeTargets) {
            val ownerMut = mutableClassDefBy(ownerType)
            val methodMut = ownerMut.methods.first { m ->
                m.name == ref.name && m.parameterTypes == ref.parameterTypes && m.returnType == ref.returnType
            }
            val ownerAnalyticsField = ownerMut.instanceFields.firstOrNull { it.type == analyticsInterface }
            val getAnalytics = if (ownerAnalyticsField != null) {
                """
                    move-object/from16 v0, p0
                    iget-object v2, v0, $ownerType->${ownerAnalyticsField.name}:$analyticsInterface
                """.trimIndent()
            } else {
                """
                    move-object/from16 v2, p0
                """.trimIndent()
            }
            methodMut.addInstructions(
                0,
                """
                    $getAnalytics
                    move-object/from16 v0, p1
                    move-object/from16 v1, p3
                    invoke-static {v0, v1, v2}, $ACCOUNTS_ONLY_CLASS->overrideFmeAction(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;
                    move-result-object v0
                    check-cast v0, $actInterface
                    move-object/from16 p3, v0
                """.trimIndent()
            )
        }

        // Also hook delegating Fme wrappers (e.g. LX/0T0r.Fme used by normal search typeahead)
        // using lastAnalytics captured from KeywordRowViewBinder.bind.
        val wrapperTargets = mutableListOf<Pair<String, MethodReference>>()
        classDefForEach { cd ->
            if (cd.type in hookedFmeOwners) return@classDefForEach
            val m = cd.methods.firstOrNull { method ->
                method.implementation != null &&
                    method.returnType == "V" &&
                    method.parameterTypes.size == 4 &&
                    method.parameterTypes[0] == srClassType &&
                    method.parameterTypes[1] == skwField.definingClass &&
                    method.parameterTypes[2] == actInterface &&
                    method.parameterTypes[3] == "Z" &&
                    method.name == "Fme"
            } ?: return@classDefForEach
            wrapperTargets.add(cd.type to m)
        }
        for ((ownerType, ref) in wrapperTargets) {
            val ownerMut = mutableClassDefBy(ownerType)
            val methodMut = ownerMut.methods.firstOrNull { m ->
                m.implementation != null &&
                    m.name == ref.name && m.parameterTypes == ref.parameterTypes && m.returnType == ref.returnType
            } ?: continue
            methodMut.addInstructions(
                0,
                """
                    move-object/from16 v0, p1
                    move-object/from16 v1, p3
                    const/4 v2, 0x0
                    invoke-static {v0, v1, v2}, $ACCOUNTS_ONLY_CLASS->overrideFmeAction(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;
                    move-result-object v0
                    check-cast v0, $actInterface
                    move-object/from16 p3, v0
                """.trimIndent()
            )
        }

        // 6. Hook KeywordRowViewBinder.bind (LX/0T0s.A02) with beginBind/endBind to move the
        //    avatar left, capture analyticsModule, and add the individual × clear button.
        val binderClass = mutableClassDefBy(binderRef.definingClass)
        val binderMethod = binderClass.methods.firstOrNull { m ->
            m.name == binderRef.name &&
                m.parameterTypes == binderRef.parameterTypes &&
                m.returnType == binderRef.returnType
        } ?: throw PatchException("Accounts only in search: binder method impl not found")

        val holderParamIdx = binderMethod.parameterTypes.indexOf(hType)
        val stateParamIdx = binderMethod.parameterTypes.indexOf(skwField.definingClass)
        val analyticsParamIdx = binderMethod.parameterTypes.indexOf(analyticsInterface)
        if (holderParamIdx < 0 || stateParamIdx < 0 || analyticsParamIdx < 0) {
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
        binderMethod.addInstructions(
            0,
            """
                move-object/from16 v0, p$holderParamIdx
                move-object/from16 v1, p$stateParamIdx
                move-object/from16 v2, p$analyticsParamIdx
                invoke-static {v0, v1, v2}, $ACCOUNTS_ONLY_CLASS->beginBind(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V
            """.trimIndent()
        )
    }
}
