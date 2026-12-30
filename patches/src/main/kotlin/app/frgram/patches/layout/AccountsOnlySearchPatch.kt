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
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference

private const val ACCOUNTS_ONLY_CLASS = "Lapp/frgram/extension/instagram/AccountsOnlySearch;"
private const val RECENT_SEARCH_DATA_SOURCE_CLASS = "Lcom/instagram/search/typeahead/data/RecentSearchDataSource;"
private const val KEYWORD_MODEL_CLASS = "Lcom/instagram/model/keyword/Keyword;"
private const val KEYWORD_CAST_MSG = "null cannot be cast to non-null type com.instagram.search.common.recyclerview.model.KeywordSearchModel"
private const val SEARCH_ITEM_CAST_MSG = "null cannot be cast to non-null type com.instagram.search.common.recyclerview.model.SearchItemModel"
private const val SUPER_KEYWORD_PARAM = "enable_account_super_keywords"

private val typeaheadStateHandlerFingerprint = fingerprint {
    strings(KEYWORD_CAST_MSG, SEARCH_ITEM_CAST_MSG)
}

private val superKeywordGraphqlFingerprint = fingerprint {
    strings(SUPER_KEYWORD_PARAM, "TypeaheadSearchQuery")
}

private val superKeywordRestFingerprint = fingerprint {
    strings(SUPER_KEYWORD_PARAM, "fbsearch/keyword_typeahead/")
}

private val recentSkwCacheFingerprint = fingerprint {
    strings("RecentSearchSkwMappingCache")
}

@Suppress("unused")
val accountsOnlySearchPatch = bytecodePatch(
    name = "Accounts only in search",
    description = "Removes account super-keyword rows from Search while keeping plain keyword suggestions and direct account results.",
    default = true
) {
    category("Search")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate("Accounts only in search", "install", ACCOUNTS_ONLY_CLASS)

        val insns = typeaheadStateHandlerFingerprint.method.implementation?.instructions?.toList()
            ?: throw PatchException("Accounts only in search: typeahead handler has no instructions")

        var keywordModelType: String? = null
        var searchItemModelType: String? = null
        var stateClassType: String? = null
        var searchItemStateField: FieldReference? = null
        var isSuperKeywordField: FieldReference? = null

        for (i in insns.indices) {
            val str = ((insns[i] as? ReferenceInstruction)?.reference as? StringReference)?.string
            if (str == KEYWORD_CAST_MSG && keywordModelType == null) {
                for (j in i + 1 until minOf(insns.size, i + 8)) {
                    if (insns[j].opcode == Opcode.CHECK_CAST) {
                        keywordModelType = ((insns[j] as ReferenceInstruction).reference as TypeReference).type
                        break
                    }
                }
            } else if (str == SEARCH_ITEM_CAST_MSG && searchItemModelType == null) {
                for (j in i + 1 until minOf(insns.size, i + 8)) {
                    if (insns[j].opcode == Opcode.CHECK_CAST) {
                        searchItemModelType = ((insns[j] as ReferenceInstruction).reference as TypeReference).type
                        break
                    }
                }
            } else if (insns[i].opcode == Opcode.CHECK_CAST && stateClassType == null) {
                val next = insns.getOrNull(i + 1)
                if (next?.opcode == Opcode.IGET_OBJECT) {
                    val field = (next as ReferenceInstruction).reference as FieldReference
                    if (field.type == "Ljava/util/List;") {
                        val cand = ((insns[i] as ReferenceInstruction).reference as TypeReference).type
                        val candDef = classDefByOrNull(cand)
                        val hasStateCtor = candDef?.methods?.any { m ->
                            m.name == "<init>" && m.parameterTypes.size >= 2 && m.parameterTypes[1] == "Ljava/util/List;"
                        } == true
                        if (hasStateCtor) {
                            stateClassType = cand
                        }
                    }
                }
            }
        }

        val kwType = keywordModelType ?: throw PatchException("Accounts only in search: KeywordSearchModel type not found")
        val itemType = searchItemModelType ?: throw PatchException("Accounts only in search: SearchItemModel type not found")
        val stateType = stateClassType ?: throw PatchException("Accounts only in search: Typeahead state class not found")

        // Find the isSuperKeyword boolean chain: instance-of kwType -> [if-eqz] -> check-cast kwType -> iget-object state -> iget-boolean isSkw
        outer@ for (i in insns.indices) {
            if (insns[i].opcode == Opcode.INSTANCE_OF &&
                ((insns[i] as ReferenceInstruction).reference as TypeReference).type == kwType
            ) {
                for (j in i + 1 until minOf(insns.size - 1, i + 8)) {
                    if (insns[j].opcode == Opcode.IGET_OBJECT &&
                        insns[j + 1].opcode == Opcode.IGET_BOOLEAN
                    ) {
                        val stField = (insns[j] as ReferenceInstruction).reference as FieldReference
                        val skwField = (insns[j + 1] as ReferenceInstruction).reference as FieldReference
                        if (stField.type == skwField.definingClass) {
                            searchItemStateField = stField
                            isSuperKeywordField = skwField
                            break@outer
                        }
                    }
                }
            }
        }

        val stateField = searchItemStateField
            ?: throw PatchException("Accounts only in search: SearchItemModel state field not found")
        val skwField = isSuperKeywordField
            ?: throw PatchException("Accounts only in search: isSuperKeyword field not found")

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
            "isKeywordModel",
            """
                instance-of v0, p0, $kwType
                return v0
            """
        )
        replaceBody(
            "isSearchItemModel",
            """
                instance-of v0, p0, $itemType
                return v0
            """
        )
        replaceBody(
            "getSearchItemState",
            """
                check-cast p0, ${stateField.definingClass}
                iget-object v0, p0, ${stateField.definingClass}->${stateField.name}:${stateField.type}
                return-object v0
            """
        )
        replaceBody(
            "isSuperKeywordState",
            """
                check-cast p0, ${skwField.definingClass}
                iget-boolean v0, p0, ${skwField.definingClass}->${skwField.name}:Z
                return v0
            """
        )

        // 1. Filter only super-keyword rows out of the typeahead UI state list (keeps plain keywords & accounts).
        val stateClass = mutableClassDefBy(stateType)
        val ctor = stateClass.methods.firstOrNull { m ->
            m.name == "<init>" && m.parameterTypes.size >= 2 && m.parameterTypes[1] == "Ljava/util/List;"
        } ?: throw PatchException("Accounts only in search: $stateType constructor not found")

        val ctorInsns = ctor.implementation?.instructions?.toList()
            ?: throw PatchException("Accounts only in search: $stateType.<init> has no implementation")
        val listPutIdx = ctorInsns.indexOfFirst { insn ->
            insn.opcode == Opcode.IPUT_OBJECT &&
                ((insn as ReferenceInstruction).reference as FieldReference).type == "Ljava/util/List;"
        }
        if (listPutIdx < 0) throw PatchException("Accounts only in search: List field write not found in $stateType.<init>")
        val listReg = (ctorInsns[listPutIdx] as TwoRegisterInstruction).registerA

        ctor.addInstructions(
            listPutIdx,
            """
                invoke-static {v$listReg}, $ACCOUNTS_ONLY_CLASS->filterSuperKeywords(Ljava/util/List;)Ljava/util/List;
                move-result-object v$listReg
            """.trimIndent()
        )

        // 2. Disable the master account_super_keywords feature flag (LX/0W14;->A01(UserSession;)Z)
        //    found as the first static (UserSession;)Z call inside TypeaheadSearchQuery builder.
        val graphqlInsns = superKeywordGraphqlFingerprint.method.implementation?.instructions?.toList()
        val skwFlagRef = graphqlInsns?.firstOrNull { insn ->
            insn.opcode == Opcode.INVOKE_STATIC && run {
                val ref = (insn as ReferenceInstruction).reference as MethodReference
                ref.parameterTypes.size == 1 &&
                    ref.parameterTypes[0] == "Lcom/instagram/common/session/UserSession;" &&
                    ref.returnType == "Z"
            }
        }?.let { (it as ReferenceInstruction).reference as MethodReference }

        if (skwFlagRef != null) {
            val flagClass = mutableClassDefBy(skwFlagRef.definingClass)
            val flagMethod = flagClass.methods.firstOrNull { m ->
                m.name == skwFlagRef.name &&
                    m.parameterTypes == skwFlagRef.parameterTypes &&
                    m.returnType == skwFlagRef.returnType
            }
            flagMethod?.addInstructions(
                0,
                """
                    invoke-static {}, $ACCOUNTS_ONLY_CLASS->shouldBypassRecentSuperKeywords()Z
                    move-result v0
                    if-eqz v0, :cond_frgram_skw_flag
                    const/4 v0, 0x0
                    return v0
                    :cond_frgram_skw_flag
                    nop
                """.trimIndent()
            )
        }

        // 3. Disable enable_account_super_keywords in both GraphQL and REST typeahead requests.
        listOf(superKeywordGraphqlFingerprint.method, superKeywordRestFingerprint.method).forEach { m ->
            val mInsns = m.implementation?.instructions?.toList() ?: return@forEach
            val strIdx = mInsns.indexOfFirst { insn ->
                ((insn as? ReferenceInstruction)?.reference as? StringReference)?.string == SUPER_KEYWORD_PARAM
            }
            if (strIdx >= 0 && strIdx + 1 < mInsns.size) {
                val invokeInsn = mInsns[strIdx + 1] as? FiveRegisterInstruction
                    ?: throw PatchException("Accounts only in search: expected 5-reg invoke after $SUPER_KEYWORD_PARAM in ${m.definingClass}->${m.name}")
                val boolReg = invokeInsn.registerE
                m.addInstructions(
                    strIdx + 1,
                    """
                        invoke-static {v$boolReg}, $ACCOUNTS_ONLY_CLASS->disableSuperKeywords(Ljava/lang/Boolean;)Ljava/lang/Boolean;
                        move-result-object v$boolReg
                    """.trimIndent()
                )
            }
        }

        // 3. Prevent RecentSearchDataSource from converting recent accounts into super-keyword entries.
        val recentDs = mutableClassDefBy(RECENT_SEARCH_DATA_SOURCE_CLASS)
        val convertMethod = recentDs.methods.firstOrNull { m ->
            m.parameterTypes.size == 2 &&
                m.returnType == m.parameterTypes[1] &&
                m.implementation?.instructions?.any { insn ->
                    ((insn as? ReferenceInstruction)?.reference as? TypeReference)?.type == KEYWORD_MODEL_CLASS
                } == true
        } ?: throw PatchException("Accounts only in search: RecentSearchDataSource converter not found")

        val mapHolderType = convertMethod.parameterTypes[0]
        convertMethod.addInstructions(
            0,
            """
                invoke-static {}, $ACCOUNTS_ONLY_CLASS->shouldBypassRecentSuperKeywords()Z
                move-result v0
                if-eqz v0, :cond_frgram_keep_recent
                return-object p2
                :cond_frgram_keep_recent
                nop
            """.trimIndent()
        )

        val checkMethod = recentDs.methods.firstOrNull { m ->
            m.parameterTypes.size == 2 &&
                m.parameterTypes[0] == mapHolderType &&
                m.parameterTypes[1] == "Ljava/util/List;" &&
                m.returnType == "Z"
        }
        checkMethod?.addInstructions(
            0,
            """
                invoke-static {}, $ACCOUNTS_ONLY_CLASS->shouldBypassRecentSuperKeywords()Z
                move-result v0
                if-eqz v0, :cond_frgram_keep_check
                const/4 v0, 0x0
                return v0
                :cond_frgram_keep_check
                nop
            """.trimIndent()
        )

        // 4. Neutralize RecentSearchSkwMappingCache so cached mappings cannot recreate super-keyword rows.
        val skwCacheClass = recentSkwCacheFingerprint.classDef
        val clearSkwMethod = skwCacheClass.methods.firstOrNull { m ->
            m.parameterTypes.isEmpty() &&
                m.returnType == "V" &&
                m.implementation?.instructions?.any { insn ->
                    ((insn as? ReferenceInstruction)?.reference as? StringReference)?.string == "recent_skw_mappings"
                } == true
        }
        val saveSkwMethod = skwCacheClass.methods.firstOrNull { m ->
            m.parameterTypes.size == 1 &&
                m.parameterTypes[0] == "Ljava/util/List;" &&
                m.returnType == "V"
        }
        val initSkwMethod = skwCacheClass.methods.firstOrNull { m ->
            m.name == "<init>" &&
                m.parameterTypes.size == 1 &&
                m.parameterTypes[0] == "Lcom/instagram/common/session/UserSession;" &&
                m.returnType == "V"
        }
        if (clearSkwMethod != null) {
            saveSkwMethod?.addInstructions(
                0,
                """
                    invoke-static {}, $ACCOUNTS_ONLY_CLASS->shouldBypassRecentSuperKeywords()Z
                    move-result v0
                    if-eqz v0, :cond_frgram_save_skw
                    invoke-virtual {p0}, ${skwCacheClass.type}->${clearSkwMethod.name}()V
                    return-void
                    :cond_frgram_save_skw
                    nop
                """.trimIndent()
            )
            initSkwMethod?.let { initM ->
                val insns = initM.implementation?.instructions
                val insertIdx = if (insns != null && insns.size > 4) 4 else 0
                initM.addInstructions(
                    insertIdx,
                    """
                        invoke-static {}, $ACCOUNTS_ONLY_CLASS->shouldBypassRecentSuperKeywords()Z
                        move-result v0
                        if-eqz v0, :cond_frgram_init_skw
                        invoke-virtual {p0}, ${skwCacheClass.type}->${clearSkwMethod.name}()V
                        return-void
                        :cond_frgram_init_skw
                        nop
                    """.trimIndent()
                )
            }
        }
    }
}
