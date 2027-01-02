package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.AccessFlags

private const val TAB_BAR_HEIGHT_FIX_CLASS = "Lapp/frgram/extension/instagram/TabBarHeightFix;"
private const val HUSHGRAM_GLASS_TAB_BAR_CLASS = "Lapp/hushgram/extension/instagram/misc/GlassTabBar;"
private const val HUSHGRAM_TAB_BAR_GEOMETRY_CLASS = "Lapp/hushgram/extension/instagram/misc/TabBarGeometry;"

@Suppress("unused")
val tabBarHeightFixPatch = bytecodePatch(
    name = "Tab bar height",
    description = "Ports and fixes HushGram's tab bar height picker (Slim, Compact, Standard, Tall, Extra tall) for Instagram 460 and overrides HushGram's picker so Tall and Extra tall actually resize the bar.",
    default = true
) {
    category("Layout / Navigation")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate("Tab bar height", "install", TAB_BAR_HEIGHT_FIX_CLASS)

        // When HushGram's GlassTabBar is already present in the APK, hook its height helpers
        // directly so its 72dp/80dp caps and cached GlassHeight can't block Tall / Extra tall.
        mutableClassDefByOrNull(HUSHGRAM_GLASS_TAB_BAR_CLASS)?.let { glassTabBar ->
            for (method in glassTabBar.methods) {
                if (!AccessFlags.STATIC.isSet(method.accessFlags) || method.returnType != "I") continue
                val params = method.parameterTypes
                if (method.name == "barHeightPx"
                    && params.size == 3
                    && params[1].toString() == "I"
                    && params[2].toString() == "F"
                ) {
                    method.addInstructions(
                        0,
                        """
                        invoke-static { p1, p2 }, $TAB_BAR_HEIGHT_FIX_CLASS->overrideBarHeightPx(IF)I
                        move-result p1
                        return p1
                        """.trimIndent()
                    )
                } else if (method.name == "pillInsetPx"
                    && params.size == 4
                    && params[1].toString() == "I"
                    && params[2].toString() == "I"
                    && params[3].toString() == "F"
                ) {
                    method.addInstructions(
                        0,
                        """
                        invoke-static { p1, p2, p3 }, $TAB_BAR_HEIGHT_FIX_CLASS->overridePillInsetPx(IIF)I
                        move-result p1
                        return p1
                        """.trimIndent()
                    )
                }
            }
        }

        // Prevent TabBarGeometry.roomAboveTabs from dumping Tall / Extra tall extra height into
        // emptyAbove (which keeps the drawn glass pill unchanged or thinner).
        mutableClassDefByOrNull(HUSHGRAM_TAB_BAR_GEOMETRY_CLASS)?.let { geometry ->
            for (method in geometry.methods) {
                if (!AccessFlags.STATIC.isSet(method.accessFlags) || method.returnType != "I") continue
                val params = method.parameterTypes
                if (method.name == "roomAboveTabs"
                    && params.size == 2
                    && params[0].toString() == "I"
                    && params[1].toString() == "I"
                ) {
                    method.addInstructions(
                        0,
                        """
                        invoke-static { p0, p1 }, $TAB_BAR_HEIGHT_FIX_CLASS->overrideRoomAboveTabs(II)I
                        move-result p0
                        return p0
                        """.trimIndent()
                    )
                }
            }
        }
    }
}
