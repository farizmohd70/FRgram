package app.frgram.patches.layout

import app.frgram.patches.settings.frgramSettingsPatch
import app.frgram.patches.shared.Constants.COMPATIBILITY_INSTAGRAM
import app.frgram.patches.shared.Constants.hookInstagramOnCreate
import app.frgram.patches.shared.HushPortUtils.code
import app.frgram.patches.shared.HushPortUtils.localRegisterCount
import app.frgram.patches.shared.HushPortUtils.methodRef
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val IOS_LIKE_ANIMATION_CLASS = "Lapp/frgram/extension/instagram/IosLikeAnimation;"
private const val SHOULD_BLANK_CALL = "$IOS_LIKE_ANIMATION_CLASS->shouldBlankDefaultHeart()Z"
private const val LIKE_ACTION_VIEW_CLASS = "Lcom/instagram/ui/mediaactions/LikeActionView;"
private const val DRAWABLE_CLASS = "Landroid/graphics/drawable/Drawable;"
private const val CANVAS_CLASS = "Landroid/graphics/Canvas;"
private const val CONTEXT_CLASS = "Landroid/content/Context;"
private const val SET_UP_CUSTOM_LIKES = "setUpCustomLikesAnimation"

@Suppress("unused")
val iosLikeAnimationPatch = bytecodePatch(
    name = "iOS like animation",
    description = "Makes Instagram's default heart animation completely blank (transparent) and replaces it with an authentic iOS-style gradient spring heart, rapid-tap combo growth, fly-to-top exit, and crisp haptic tick.",
    default = true
) {
    category("Feed")
    compatibleWith(COMPATIBILITY_INSTAGRAM)
    dependsOn(frgramSettingsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        hookInstagramOnCreate(
            "iOS like animation",
            "install",
            IOS_LIKE_ANIMATION_CLASS
        )

        val likeActionDef = classDefByOrNull(LIKE_ACTION_VIEW_CLASS)
        val heartDrawableTypes = linkedSetOf<String>()

        if (likeActionDef != null) {
            // 1. Find Instagram's plain heart Drawable (drawn directly on Feed & Reels without LikeActionView).
            findPlainHeartDrawableType(likeActionDef)?.let { heartDrawableTypes += it }
            // 2. Find Instagram's custom / Rings Keyframes heart Drawable built by setUpCustomLikesAnimation.
            findCustomHeartDrawableTypes(likeActionDef).forEach { heartDrawableTypes += it }
        }

        // Blank draw(Canvas)V on every discovered Instagram default heart Drawable so it renders
        // as a completely blank transparent image while iOS like animation is enabled.
        for (drawableType in heartDrawableTypes) {
            blankDrawable(drawableType)
        }

        // Also keep LikeActionView bytecode disabled so zero legacy frames can ever be drawn.
        val likeActionView = mutableClassDefByOrNull(LIKE_ACTION_VIEW_CLASS)
        if (likeActionView != null) {
            listOf("F6I", "F6J", "F69", "onAnimationStart", SET_UP_CUSTOM_LIKES).forEach { name ->
                likeActionView.methods
                    .firstOrNull { it.name == name && it.returnType == "V" && it.implementation != null }
                    ?.addInstructions(0, "return-void")
            }
            likeActionView.methods
                .firstOrNull {
                    it.name == "onMeasure" &&
                        it.returnType == "V" &&
                        it.parameterTypes.size == 2 &&
                        it.implementation != null
                }
                ?.addInstructions(
                    0,
                    """
                        const/4 v0, 0x0
                        invoke-virtual { p0, v0, v0 }, Landroid/view/View;->setMeasuredDimension(II)V
                        return-void
                    """.trimIndent()
                )
        }
    }
}

/**
 * Mirrors HushGram's ChangeLikeAnimationPatch.findPlainHeart():
 * LikeActionView implements a spring listener interface declaring a no-arg ()V method whose
 * implementation calls heart.start(Context)V on a custom Drawable subclass.
 */
private fun BytecodePatchContext.findPlainHeartDrawableType(view: ClassDef): String? {
    val starts = view.interfaces.mapNotNull { classDefByOrNull(it) }.flatMap { listener ->
        listener.methods.filter { it.parameterTypes.isEmpty() && it.returnType == "V" }.mapNotNull { declared ->
            val own = view.methods.singleOrNull {
                it.name == declared.name && it.parameterTypes.isEmpty() && it.returnType == "V"
            } ?: return@mapNotNull null
            own.code().mapNotNull { ins ->
                if (ins.opcode != Opcode.INVOKE_VIRTUAL) return@mapNotNull null
                val called = (ins as? ReferenceInstruction)?.reference as? MethodReference ?: return@mapNotNull null
                if (called.returnType != "V" || called.parameterTypes.map(Any::toString) != listOf(CONTEXT_CLASS)) {
                    return@mapNotNull null
                }
                called.definingClass.takeIf { classDefByOrNull(it)?.superclass == DRAWABLE_CLASS }
            }.distinct().singleOrNull()
        }
    }
    return starts.distinct().singleOrNull()
}

/**
 * Finds the custom / Keyframes heart Drawable type(s) returned by the static factory called
 * inside LikeActionView.setUpCustomLikesAnimation.
 */
private fun BytecodePatchContext.findCustomHeartDrawableTypes(view: ClassDef): Set<String> {
    val out = linkedSetOf<String>()
    val setUp = view.methods.firstOrNull {
        it.name == SET_UP_CUSTOM_LIKES && it.implementation != null
    } ?: return out
    for (ins in setUp.code()) {
        if (ins.opcode != Opcode.INVOKE_STATIC && ins.opcode != Opcode.INVOKE_STATIC_RANGE) continue
        val called = ins.methodRef() ?: continue
        val params = called.parameterTypes.map(Any::toString)
        if (params.size == 2 && params[0] == CONTEXT_CLASS && called.returnType.startsWith("L")) {
            val retCls = classDefByOrNull(called.returnType) ?: continue
            val hasDraw = retCls.methods.any {
                it.name == "draw" && it.returnType == "V" &&
                    it.parameterTypes.map(Any::toString) == listOf(CANVAS_CLASS) &&
                    !AccessFlags.STATIC.isSet(it.accessFlags) && it.implementation != null
            }
            if (hasDraw) out += called.returnType
        }
    }
    return out
}

/**
 * Makes a heart Drawable's draw(Canvas)V render completely blank when iOS like animation is on.
 * Restores Instagram's default heart when iOS like animation is switched off (when a local register is available).
 */
private fun BytecodePatchContext.blankDrawable(drawableType: String) {
    val cls = mutableClassDefByOrNull(drawableType) ?: return
    val draw = cls.methods.firstOrNull {
        it.name == "draw" &&
            it.returnType == "V" &&
            it.parameterTypes.map(Any::toString) == listOf(CANVAS_CLASS) &&
            !AccessFlags.STATIC.isSet(it.accessFlags) &&
            it.implementation != null
    } ?: return

    if (draw.localRegisterCount() >= 1) {
        draw.addInstructionsWithLabels(
            0,
            """
                invoke-static {}, $SHOULD_BLANK_CALL
                move-result v0
                if-eqz v0, :draw_default
                return-void
            """.trimIndent(),
            ExternalLabel("draw_default", draw.getInstruction(0))
        )
    } else {
        draw.addInstructions(0, "return-void")
    }
}
