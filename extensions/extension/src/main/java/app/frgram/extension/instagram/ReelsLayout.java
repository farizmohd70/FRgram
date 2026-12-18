package app.frgram.extension.instagram;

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
 *   X.05Ug   position properties: A0A = POSITION_TOP, A09 = POSITION_START, A05 = POSITION_END
 *   X.07lP   static A06(X.00bC) sets position type ABSOLUTE
 */
@SuppressWarnings("unused")
public class ReelsLayout {

    /** Distance from the top of the row's parent, in dp. Tune on device. */
    private static final double TOP_DP = 56.0;

    private static boolean failed;
    private static boolean ready;
    private static Constructor<?> chainCtor;
    private static Constructor<?> positionCtor;
    private static Method absolute;
    private static Object positionTop;
    private static Object positionStart;
    private static Object positionEnd;

    public static Object adjustAuthorRow(Object modifier) {
        if (failed || modifier == null) return modifier;
        try {
            init();
            Object result = absolute.invoke(null, modifier);
            result = position(result, positionTop, TOP_DP);
            result = position(result, positionStart, 0.0);
            result = position(result, positionEnd, 0.0);
            return result;
        } catch (Throwable t) {
            failed = true;
            return modifier;
        }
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

        positionTop = propertyEnum.getDeclaredField("A0A").get(null);
        positionStart = propertyEnum.getDeclaredField("A09").get(null);
        positionEnd = propertyEnum.getDeclaredField("A05").get(null);
        ready = true;
    }
}
