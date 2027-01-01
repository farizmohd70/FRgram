package app.frgram.extension.instagram;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.widget.TextView;
import java.lang.reflect.Field;

/**
 * Makes the Search (Explore) page top search bar taller and pill-rounded
 * to match the search typing bar, and removes the stray background behind
 * the right-side save/action icon.
 */
public final class ExploreSearchBarFix {

    private static final String PREFS_NAME = "frgram_settings";
    private static final String KEY_ENABLED = "rounded_explore_search_bar";
    private static volatile boolean patchInstalled = false;
    private static volatile boolean glassSearchBoxesPatched = false;

    private ExploreSearchBarFix() {}

    public static void markPatchInstalled(Context context) {
        patchInstalled = true;
    }

    public static boolean isPatchInstalled() {
        return patchInstalled;
    }

    public static boolean isEnabled(Context context) {
        if (context == null) return true;
        SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        return prefs.getBoolean(KEY_ENABLED, true);
    }

    public static void setEnabled(Context context, boolean enabled) {
        if (context == null) return;
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_ENABLED, enabled)
                .apply();
    }

    public static void apply(Object barObj) {
        if (!(barObj instanceof ViewGroup)) return;
        ViewGroup bar = (ViewGroup) barObj;
        Context ctx = bar.getContext();
        if (ctx == null || !isEnabled(ctx)) return;

        try {
            redirectHushGlassSearchBox();
            Resources res = ctx.getResources();
            String pkg = ctx.getPackageName();
            float density = res.getDisplayMetrics().density;
            int targetHeight = Math.round(36f * density);

            int containerId = res.getIdentifier("explore_action_bar_container", "id", pkg);
            int hintsId = res.getIdentifier("action_bar_search_hints_text_layout", "id", pkg);
            int editId = res.getIdentifier("action_bar_search_edit_text", "id", pkg);

            // Clear ExploreActionBar's own background/foreground and any plain overlay View
            // that draws behind the right-side save icon.
            bar.setBackground(null);
            bar.setForeground(null);
            for (int i = 0; i < bar.getChildCount(); i++) {
                View child = bar.getChildAt(i);
                if (child != null && child.getClass() == View.class) {
                    child.setBackground(null);
                    child.setVisibility(View.GONE);
                }
            }

            // Ensure ExploreActionBar has enough vertical room so container isn't clamped to 79px.
            int padTop = bar.getPaddingTop();
            int padBottom = bar.getPaddingBottom();
            int maxPadBottom = Math.round(8f * density);
            if (padBottom > maxPadBottom) {
                bar.setPadding(bar.getPaddingLeft(), padTop, bar.getPaddingRight(), maxPadBottom);
            }
            ViewGroup.LayoutParams blp = bar.getLayoutParams();
            int minBarHeight = targetHeight + padTop + Math.min(padBottom, maxPadBottom);
            if (blp != null && blp.height > 0 && blp.height < minBarHeight) {
                blp.height = minBarHeight;
                bar.setLayoutParams(blp);
            }

            View container = containerId != 0 ? bar.findViewById(containerId) : null;
            if (container != null) {
                // Remove the stray pill/border background behind the search bar + save icon.
                container.setBackground(null);
                container.setForeground(null);
                container.getOverlay().clear();
                if (android.os.Build.VERSION.SDK_INT >= 31) {
                    container.setRenderEffect(null);
                }
                ViewGroup.LayoutParams clp = container.getLayoutParams();
                if (clp != null && clp.height != targetHeight) {
                    clp.height = targetHeight;
                    container.setLayoutParams(clp);
                }
            }

            View hintsLayout = hintsId != 0 ? bar.findViewById(hintsId) : null;
            if (hintsLayout != null) {
                ViewGroup.LayoutParams hlp = hintsLayout.getLayoutParams();
                if (hlp != null && hlp.height != targetHeight) {
                    hlp.height = targetHeight;
                    hintsLayout.setLayoutParams(hlp);
                }
                hintsLayout.setMinimumHeight(targetHeight);
                applyPillBackground(hintsLayout, ctx, targetHeight);
                if (hintsLayout instanceof ViewGroup) {
                    centerHintChildren((ViewGroup) hintsLayout);
                }
            }

            View editText = editId != 0 ? bar.findViewById(editId) : null;
            if (editText != null) {
                ViewGroup.LayoutParams elp = editText.getLayoutParams();
                if (elp != null && elp.height != targetHeight) {
                    elp.height = targetHeight;
                    editText.setLayoutParams(elp);
                }
                if (editText instanceof TextView) {
                    ((TextView) editText).setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private static void centerHintChildren(ViewGroup group) {
        int count = group.getChildCount();
        for (int i = 0; i < count; i++) {
            View child = group.getChildAt(i);
            if (child instanceof TextView) {
                ((TextView) child).setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
            }
        }
    }

    private static void applyPillBackground(View target, Context ctx, int targetHeight) {
        float radius = targetHeight / 2f;
        Drawable existing = target.getBackground();
        if (existing instanceof GradientDrawable) {
            GradientDrawable gd = (GradientDrawable) existing.mutate();
            gd.setCornerRadius(radius);
            target.setBackground(gd);
        } else {
            int fillColor = resolveFillColor(ctx, existing);
            GradientDrawable pill = new GradientDrawable();
            pill.setShape(GradientDrawable.RECTANGLE);
            pill.setColor(fillColor);
            pill.setCornerRadius(radius);
            target.setBackground(pill);
        }
        target.setOutlineProvider(new ViewOutlineProvider() {
            @Override
            public void getOutline(View view, Outline outline) {
                int w = view.getWidth();
                int h = view.getHeight();
                if (w > 0 && h > 0) {
                    outline.setRoundRect(0, 0, w, h, h / 2f);
                }
            }
        });
        target.setClipToOutline(true);
    }

    private static int resolveFillColor(Context ctx, Drawable existing) {
        if (existing instanceof ColorDrawable) {
            int c = ((ColorDrawable) existing).getColor();
            if (Color.alpha(c) > 0) return c;
        }
        int nightMode = ctx.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        boolean isDark = nightMode == Configuration.UI_MODE_NIGHT_YES;
        return isDark ? 0xFF262626 : 0xFFEFEFEF;
    }

    private static void redirectHushGlassSearchBox() {
        if (glassSearchBoxesPatched) return;
        glassSearchBoxesPatched = true;
        try {
            Class<?> cls = Class.forName("app.hushgram.extension.instagram.misc.GlassScreens");
            Field f = cls.getDeclaredField("SEARCH_BOXES");
            f.setAccessible(true);
            Object val = f.get(null);
            if (val instanceof String[]) {
                String[] boxes = (String[]) val;
                for (int i = 0; i < boxes.length; i++) {
                    if ("explore_action_bar_container".equals(boxes[i])) {
                        boxes[i] = "action_bar_search_hints_text_layout";
                    }
                }
            }
        } catch (Throwable ignored) {}
    }
}
