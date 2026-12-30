package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.removeInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstructions
import app.morphe.patcher.fingerprint
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference

private const val DIRECT_SEARCH_CLASS = "Lapp/frgram/extension/instagram/DirectSearchAccounts;"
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
val directSearchAccountsPatch = bytecodePatch(
    name = "Direct accounts in search",
    description = "Prioritizes direct account results above keyword suggestions while searching (MyInsta style) so you can open profiles directly without going to the search results page.",
    default = true
) {
    category("Search")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate("Direct accounts in search", "install", DIRECT_SEARCH_CLASS)

        val insns = typeaheadStateHandlerFingerprint.method.implementation?.instructions?.toList()
            ?: throw PatchException("Direct accounts in search: typeahead handler has no instructions")

        var keywordModelType: String? = null
        var searchItemModelType: String? = null
        var stateClassType: String? = null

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

        val kwType = keywordModelType ?: throw PatchException("Direct accounts in search: KeywordSearchModel type not found")
        val itemType = searchItemModelType ?: throw PatchException("Direct accounts in search: SearchItemModel type not found")
        val stateType = stateClassType ?: throw PatchException("Direct accounts in search: Typeahead state class not found")

        // Dynamically find the super-keyword boolean check:
        // check-cast kwType; iget-object entryField; iget-boolean isSkwField (Z)
        var entryFieldRef: FieldReference? = null
        var isSkwFieldRef: FieldReference? = null
        for (i in 0 until insns.size - 2) {
            if (insns[i].opcode == Opcode.CHECK_CAST &&
                ((insns[i] as ReferenceInstruction).reference as? TypeReference)?.type == kwType &&
                insns[i + 1].opcode == Opcode.IGET_OBJECT &&
                insns[i + 2].opcode == Opcode.IGET_BOOLEAN
            ) {
                entryFieldRef = (insns[i + 1] as ReferenceInstruction).reference as FieldReference
                isSkwFieldRef = (insns[i + 2] as ReferenceInstruction).reference as FieldReference
                break
            }
        }

        val extClass = mutableClassDefBy(DIRECT_SEARCH_CLASS)
        extClass.methods.single { it.name == "isKeywordModel" }.replaceInstructions(
            0,
            """
                instance-of v0, p0, $kwType
                return v0
            """.trimIndent()
        )
        extClass.methods.single { it.name == "isSearchItemModel" }.replaceInstructions(
            0,
            """
                instance-of v0, p0, $itemType
                return v0
            """.trimIndent()
        )
        val skwMethod = extClass.methods.singleOrNull { it.name == "isSuperKeyword" }
        if (skwMethod != null) {
            val oldCount = skwMethod.implementation?.instructions?.size ?: 0
            if (oldCount > 0) {
                skwMethod.removeInstructions(0, oldCount)
            }
            if (entryFieldRef != null && isSkwFieldRef != null) {
                skwMethod.addInstructionsWithLabels(
                    0,
                    """
                        instance-of v1, p0, $kwType
                        if-eqz v1, :cond_not_skw
                        check-cast p0, $kwType
                        iget-object v1, p0, $entryFieldRef
                        if-eqz v1, :cond_not_skw
                        iget-boolean v1, v1, $isSkwFieldRef
                        return v1
                        :cond_not_skw
                        const/4 v1, 0x0
                        return v1
                    """.trimIndent()
                )
            } else {
                skwMethod.addInstructions(
                    0,
                    """
                        const/4 v1, 0x0
                        return v1
                    """.trimIndent()
                )
            }
        }

        val stateClass = mutableClassDefBy(stateType)
        val ctor = stateClass.methods.firstOrNull { m ->
            m.name == "<init>" && m.parameterTypes.size >= 2 && m.parameterTypes[1] == "Ljava/util/List;"
        } ?: throw PatchException("Direct accounts in search: $stateType constructor not found")

        val ctorInsns = ctor.implementation?.instructions?.toList()
            ?: throw PatchException("Direct accounts in search: $stateType.<init> has no implementation")
        val listPutIdx = ctorInsns.indexOfFirst { insn ->
            insn.opcode == Opcode.IPUT_OBJECT &&
                ((insn as ReferenceInstruction).reference as FieldReference).type == "Ljava/util/List;"
        }
        if (listPutIdx < 0) throw PatchException("Direct accounts in search: List field write not found in $stateType.<init>")
        val listReg = (ctorInsns[listPutIdx] as TwoRegisterInstruction).registerA

        ctor.addInstructions(
            listPutIdx,
            """
                invoke-static {p1, v$listReg}, $DIRECT_SEARCH_CLASS->reorder(Ljava/lang/Object;Ljava/util/List;)Ljava/util/List;
                move-result-object v$listReg
            """.trimIndent()
        )

        // Force enable_account_super_keywords = false in both GraphQL and REST typeahead requests
        // so Instagram returns direct account rows instead of 🔍✨ super-keyword preview rows.
        listOf(superKeywordGraphqlFingerprint.method, superKeywordRestFingerprint.method).forEach { m ->
            val mInsns = m.implementation?.instructions?.toList() ?: return@forEach
            val strIdx = mInsns.indexOfFirst { insn ->
                ((insn as? ReferenceInstruction)?.reference as? StringReference)?.string == SUPER_KEYWORD_PARAM
            }
            if (strIdx >= 0 && strIdx + 1 < mInsns.size) {
                val invokeInsn = mInsns[strIdx + 1] as? FiveRegisterInstruction
                    ?: throw PatchException("Direct accounts in search: expected 5-reg invoke after $SUPER_KEYWORD_PARAM in ${m.definingClass}->${m.name}")
                val boolReg = invokeInsn.registerE
                m.addInstructions(
                    strIdx + 1,
                    """
                        invoke-static {v$boolReg}, $DIRECT_SEARCH_CLASS->superKeywordFlag(Ljava/lang/Boolean;)Ljava/lang/Boolean;
                        move-result-object v$boolReg
                    """.trimIndent()
                )
            }
        }

        // Prevent RecentSearchDataSource from converting recent User/Account entries into
        // super-keyword Keyword entries (ig_search_nullstate_recent_account_super_keyword),
        // so tapping a recent account opens the profile directly instead of the search page.
        val recentDs = mutableClassDefBy(RECENT_SEARCH_DATA_SOURCE_CLASS)
        val convertMethod = recentDs.methods.firstOrNull { m ->
            m.parameterTypes.size == 2 &&
                m.returnType == m.parameterTypes[1] &&
                m.implementation?.instructions?.any { insn ->
                    ((insn as? ReferenceInstruction)?.reference as? TypeReference)?.type == KEYWORD_MODEL_CLASS
                } == true
        } ?: throw PatchException("Direct accounts in search: RecentSearchDataSource account-to-keyword converter not found")

        val mapHolderType = convertMethod.parameterTypes[0]
        convertMethod.addInstructions(
            0,
            """
                invoke-static {}, $DIRECT_SEARCH_CLASS->shouldBypassRecentAccountSuperKeyword()Z
                move-result v0
                if-eqz v0, :cond_frgram_keep
                return-object p2
                :cond_frgram_keep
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
                invoke-static {}, $DIRECT_SEARCH_CLASS->shouldBypassRecentAccountSuperKeyword()Z
                move-result v0
                if-eqz v0, :cond_frgram_keep_check
                const/4 v0, 0x0
                return v0
                :cond_frgram_keep_check
                nop
            """.trimIndent()
        )

        // Also neutralize RecentSearchSkwMappingCache so MainSearchResultsProvider
        // (nullstate recent searches) does not convert recent User entries into Keyword rows.
        val skwCacheClass = recentSkwCacheFingerprint.classDef
        val clearSkwMethod = skwCacheClass.methods.firstOrNull { m ->
            m.parameterTypes.isEmpty() &&
                m.returnType == "V" &&
                m.implementation?.instructions?.any { insn ->
                    ((insn as? ReferenceInstruction)?.reference as? StringReference)?.string ==
                        "recent_skw_mappings"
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
                    invoke-static {}, $DIRECT_SEARCH_CLASS->shouldBypassRecentAccountSuperKeyword()Z
                    move-result v0
                    if-eqz v0, :cond_frgram_save_skw
                    invoke-virtual {p0}, ${skwCacheClass.type}->${clearSkwMethod.name}()V
                    return-void
                    :cond_frgram_save_skw
                    nop
                """.trimIndent()
            )
            initSkwMethod?.let { initM ->
                // Inject right after emptyMap is assigned to A01 (index 4), before loading cached prefs.
                val insns = initM.implementation?.instructions
                val insertIdx = if (insns != null && insns.size > 4) 4 else 0
                initM.addInstructions(
                    insertIdx,
                    """
                        invoke-static {}, $DIRECT_SEARCH_CLASS->shouldBypassRecentAccountSuperKeyword()Z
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
