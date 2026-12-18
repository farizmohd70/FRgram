package app.frgram.extension.instagram;

import android.content.res.Resources;

import app.frgram.extension.settings.FrgramPrefs;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;

/**
 * Instagram 459.0.0.47.68 only.
 *
 * Instagram's layout toolkit (Litho/Yoga style) builds a view's layout from a Modifier chain
 * (X.00bC). The class names are obfuscated and Java source cannot name them, so they are looked up
 * by reflection and cached. Any failure disables the patch and returns the original chain
 * unchanged, so a wrong guess cannot crash Reels.
 *
 * Obfuscated names used:
 *   X.00bC   Modifier; constructor (X.00bC outer, X.00bD element) chains an element on
 *   X.00bD   Modifier element interface
 *   X.0GPJ   element; constructor (X.05Ug property, long dp) where dp is double bits
 *   X.05Ug   position properties: A04 = POSITION_BOTTOM, A09 = POSITION_START, A05 = POSITION_END
 *   X.07lP   static A06(X.00bC) sets position type ABSOLUTE
 */
@SuppressWarnings("unused")
public class ReelsLayout {

    /** Wanted distance from the top of the screen to the top of the row, in dp. Tune on device. */
    private static final double TOP_DP = 56.0;

    /** Height of the row, in dp. Tune on device. */
    private static final double ROW_HEIGHT_DP = 48.0;

    private static boolean failed;
    private static boolean ready;
    private static Constructor<?> chainCtor;
    private static Constructor<?> positionCtor;
    private static Method absolute;
    private static Object positionBottom;
    private static Object positionStart;
    private static Object positionEnd;

    public static Object adjustAuthorRow(Object modifier) {
        if (failed || modifier == null) return modifier;
        if (!FrgramPrefs.isEnabled(FrgramPrefs.REELS_AUTHOR_TOP)) return modifier;
        try {
            init();
            Object result = absolute.invoke(null, modifier);
            // The row's parent is the bottom info column, anchored to the bottom of the screen, so
            // measure from the bottom edge. That keeps the row in place when the caption grows.
            result = position(result, positionBottom, bottomOffsetDp());
            result = position(result, positionStart, 0.0);
            result = position(result, positionEnd, 0.0);
            return result;
        } catch (Throwable t) {
            failed = true;
            return modifier;
        }
    }

    private static double bottomOffsetDp() {
        float density = Resources.getSystem().getDisplayMetrics().density;
        double screenDp = Resources.getSystem().getDisplayMetrics().heightPixels / (double) density;
        return Math.max(0.0, screenDp - TOP_DP - ROW_HEIGHT_DP);
    }

    private static Object position(Object modifier, Object property, double dp) throws Exception {
        Object element = positionCtor.newInstance(property, Double.doubleToRawLongBits(dp));
        return chainCtor.newInstance(modifier, element);
    }

    private static void init() throws Exception {
        if (ready) return;
        Class<?> modifierClass = Class.forName("X.00bC");
        Class<?> elementInterface = Class.forName("X.00bD");
        Class<?> propertyEnum = Class.forName("X.05Ug");
        Class<?> elementClass = Class.forName("X.0GPJ");

        chainCtor = modifierClass.getDeclaredConstructor(modifierClass, elementInterface);
        chainCtor.setAccessible(true);
        positionCtor = elementClass.getDeclaredConstructor(propertyEnum, long.class);
        positionCtor.setAccessible(true);
        absolute = Class.forName("X.07lP").getDeclaredMethod("A06", modifierClass);
        absolute.setAccessible(true);

        positionBottom = propertyEnum.getDeclaredField("A04").get(null);
        positionStart = propertyEnum.getDeclaredField("A09").get(null);
        positionEnd = propertyEnum.getDeclaredField("A05").get(null);
        ready = true;
    }
}
