package app.frgram.extension.settings;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

/**
 * High-craft side-by-side "OFF" / "ON" mini-phone vector previews
 * rendered inside each expandable patch card in FRgramSettings.
 */
final class PatchPreviewView extends View {

    private static final int PHONE_BG = 0xFF0A0C12;
    private static final int PHONE_STROKE_OFF = 0xFF2C3140;
    private static final int MUTED = 0xFF8C96AD;
    private static final int DIM = 0xFF363C4C;
    private static final int SHEET_BG = 0xFF1E222E;

    private static final int ACCENT_BLUE = 0xFF38BDF8;
    private static final int ACCENT_CYAN = 0xFF22D3EE;
    private static final int ACCENT_PINK = 0xFFEC4899;
    private static final int ACCENT_AMBER = 0xFFF59E0B;
    private static final int ACCENT_GREEN = 0xFF10B981;
    private static final int ACCENT_VIOLET = 0xFF8B5CF6;
    private static final int WARN_CORAL = 0xFFF97316;

    private final String key;
    private final float d;
    private final boolean darkFrost;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint st = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tx = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final RectF arcRect = new RectF();
    private final RectF clipRect = new RectF();
    private final Path clipPath = new Path();
    private final Path iconPath = new Path();

    PatchPreviewView(Context context, String key, boolean darkFrost) {
        super(context);
        this.key = key;
        this.darkFrost = darkFrost;
        this.d = context.getResources().getDisplayMetrics().density;
        tx.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        st.setStyle(Paint.Style.STROKE);
        st.setStrokeCap(Paint.Cap.ROUND);
        st.setStrokeJoin(Paint.Join.ROUND);
    }

    private int accentForKey() {
        switch (key) {
            case "reels_row_enabled":
            case "reels_long_press_fix":
            case "reels_fullscreen_exit_fix":
            case "reels_speed_hint_fix":
            case "ios_like_animation":
            case "story_like_animation":
            case "comment_like_animation":
                return ACCENT_PINK;
            case "story_minimal_reply":
            case "story_flyout_menu":
                return ACCENT_AMBER;
            case "ask_before_refresh":
            case "glass_refresh_pill":
            case "tab_bar_height":
                return ACCENT_CYAN;
            case "card_posts":
            case "feed_seekbar_fix":
            case "activity_bubble_size":
            case "overlay_blur_fix":
                return ACCENT_GREEN;
            case "rounded_explore_search_bar":
            case "reel_above_comments_fix":
                return ACCENT_BLUE;
            case "profile_cover":
            case "floating_profile_tabs":
            case "reels_auto_clear":
                return ACCENT_VIOLET;
            default:
                return ACCENT_VIOLET;
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int h = Math.round(224f * d);
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        int accent = accentForKey();
        float labelH = 28f * d;
        float topY = 10f * d;
        float phoneH = h - labelH - topY - 4f * d;
        float phoneW = Math.min(w * 0.375f, phoneH * 0.515f);
        float gap = Math.min(w * 0.115f, 32f * d);
        float totalW = phoneW * 2f + gap;
        float leftX = (w - totalW) / 2f;
        float rightX = leftX + phoneW + gap;
        float cr = 16.5f * d;

        // Ambient radial aura behind the "ON" phone
        p.setStyle(Paint.Style.FILL);
        p.setShader(new RadialGradient(
                rightX + phoneW * 0.5f,
                topY + phoneH * 0.48f,
                phoneH * 0.62f,
                new int[]{(accent & 0x00FFFFFF) | 0x3A000000, 0x00000000},
                new float[]{0f, 1f},
                Shader.TileMode.CLAMP));
        c.drawCircle(rightX + phoneW * 0.5f, topY + phoneH * 0.48f, phoneH * 0.62f, p);
        p.setShader(null);

        // Soft drop shadow behind both phones
        p.setColor(0x36000000);
        r.set(leftX - 1.5f * d, topY + 3f * d, leftX + phoneW + 1.5f * d, topY + phoneH + 5.5f * d);
        c.drawRoundRect(r, cr + 1.5f * d, cr + 1.5f * d, p);
        r.set(rightX - 1.5f * d, topY + 3f * d, rightX + phoneW + 1.5f * d, topY + phoneH + 5.5f * d);
        c.drawRoundRect(r, cr + 1.5f * d, cr + 1.5f * d, p);

        // Clipped screen contents
        drawClippedPhoneScreen(c, leftX, topY, phoneW, phoneH, cr, false, accent);
        drawClippedPhoneScreen(c, rightX, topY, phoneW, phoneH, cr, true, accent);

        // Phone hardware chrome (specular sheen, bezel, Dynamic Island, status bar, home bar)
        drawPhoneChrome(c, leftX, topY, phoneW, phoneH, cr, false, accent);
        drawPhoneChrome(c, rightX, topY, phoneW, phoneH, cr, true, accent);

        // Center transition badge
        float midX = leftX + phoneW + gap / 2f;
        float midY = topY + phoneH * 0.5f;
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(darkFrost ? 0xD91A1F2C : 0xEBFFFFFF);
        c.drawCircle(midX, midY, 10.5f * d, p);
        st.setStrokeWidth(1.0f * d);
        st.setColor((accent & 0x00FFFFFF) | 0x80000000);
        c.drawCircle(midX, midY, 10.5f * d, st);
        st.setStrokeWidth(1.65f * d);
        st.setColor(accent);
        iconPath.reset();
        iconPath.moveTo(midX - 3.4f * d, midY);
        iconPath.lineTo(midX + 2.8f * d, midY);
        iconPath.moveTo(midX + 0.3f * d, midY - 2.7f * d);
        iconPath.lineTo(midX + 3.2f * d, midY);
        iconPath.lineTo(midX + 0.3f * d, midY + 2.7f * d);
        c.drawPath(iconPath, st);

        // Bottom pill badges
        boolean splitTheme = "frost_theme".equals(key);
        float badgeY = topY + phoneH + 9.5f * d;
        drawBadgePill(c, leftX + phoneW / 2f, badgeY, splitTheme ? "FROSTED" : "OFF",
                false, splitTheme ? ACCENT_BLUE : accent);
        drawBadgePill(c, rightX + phoneW / 2f, badgeY, splitTheme ? "SOLID" : "ON",
                true, splitTheme ? ACCENT_VIOLET : accent);
    }

    private void drawBadgePill(Canvas c, float cx, float topY, String label, boolean active, int accent) {
        tx.setTextSize(9.2f * d);
        tx.setTextAlign(Paint.Align.CENTER);
        float tw = tx.measureText(label);
        float dotSpace = 8.5f * d;
        float pw = Math.max(42f * d, tw + dotSpace + 18f * d);
        float ph = 18f * d;

        r.set(cx - pw / 2f, topY, cx + pw / 2f, topY + ph);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        if (active) {
            p.setShader(new LinearGradient(r.left, r.top, r.right, r.bottom,
                    (accent & 0x00FFFFFF) | 0x38000000,
                    (accent & 0x00FFFFFF) | 0x1E000000,
                    Shader.TileMode.CLAMP));
        } else {
            p.setColor(darkFrost ? 0x18FFFFFF : 0x10000000);
        }
        c.drawRoundRect(r, ph / 2f, ph / 2f, p);
        p.setShader(null);

        st.setStrokeWidth(0.9f * d);
        st.setColor(active ? ((accent & 0x00FFFFFF) | 0xB3000000) : (darkFrost ? 0x2AFFFFFF : 0x22000000));
        c.drawRoundRect(r, ph / 2f, ph / 2f, st);

        // Status indicator dot
        float dotX = cx - (tw + dotSpace) / 2f + 2f * d;
        p.setColor(active ? accent : (darkFrost ? 0x66FFFFFF : 0x55000000));
        c.drawCircle(dotX, r.centerY(), 2.3f * d, p);

        Paint.FontMetrics fm = tx.getFontMetrics();
        float baseline = r.centerY() - (fm.ascent + fm.descent) / 2f;
        tx.setColor(active ? (darkFrost ? 0xFFFFFFFF : accent) : (darkFrost ? 0xFFA5AEBF : 0xFF64748B));
        c.drawText(label, cx + dotSpace * 0.42f, baseline, tx);
        tx.setTextAlign(Paint.Align.LEFT);
    }

    private void drawClippedPhoneScreen(Canvas c, float x, float y, float w, float h,
                                        float cr, boolean on, int accent) {
        int saved = c.save();
        clipRect.set(x, y, x + w, y + h);
        clipPath.reset();
        clipPath.addRoundRect(clipRect, cr, cr, Path.Direction.CW);
        c.clipPath(clipPath);

        p.setStyle(Paint.Style.FILL);
        p.setShader(null);
        p.setColor(PHONE_BG);
        c.drawRect(clipRect, p);

        drawScreen(c, x, y, w, h, on, accent);

        c.restoreToCount(saved);
    }

    private void drawPhoneChrome(Canvas c, float x, float y, float w, float h,
                                 float cr, boolean on, int accent) {
        p.setShader(null);
        // Subtle inner top sheen
        r.set(x + 1f * d, y + 1f * d, x + w - 1f * d, y + 28f * d);
        p.setShader(new LinearGradient(x, y, x, y + 28f * d, 0x1AFFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawRoundRect(r, cr - 1f * d, cr - 1f * d, p);
        p.setShader(null);

        // Phone outer bezel
        st.setStrokeWidth(on ? 1.8f * d : 1.25f * d);
        st.setColor(on ? ((accent & 0x00FFFFFF) | 0xC4000000) : PHONE_STROKE_OFF);
        r.set(x, y, x + w, y + h);
        c.drawRoundRect(r, cr, cr, st);

        // Subtle inner hairline frame
        st.setStrokeWidth(0.55f * d);
        st.setColor(on ? 0x33FFFFFF : 0x18FFFFFF);
        r.set(x + 1.4f * d, y + 1.4f * d, x + w - 1.4f * d, y + h - 1.4f * d);
        c.drawRoundRect(r, cr - 1.2f * d, cr - 1.2f * d, st);

        // Dynamic Island pill + tiny lens glint
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF000000);
        float iw = w * 0.28f;
        float ih = 5.4f * d;
        float ix = x + (w - iw) / 2f;
        float iy = y + 5.2f * d;
        r.set(ix, iy, ix + iw, iy + ih);
        c.drawRoundRect(r, ih / 2f, ih / 2f, p);
        p.setColor(0xFF1F2937);
        c.drawCircle(ix + iw - 3.6f * d, iy + ih * 0.5f, 1.3f * d, p);
        p.setColor(0x8838BDF8);
        c.drawCircle(ix + iw - 3.9f * d, iy + ih * 0.5f - 0.3f * d, 0.45f * d, p);

        // Tiny status bar time & battery
        p.setColor(0xA6FFFFFF);
        r.set(x + 9.5f * d, y + 6.9f * d, x + 19f * d, y + 8.7f * d);
        c.drawRoundRect(r, 0.9f * d, 0.9f * d, p);
        r.set(x + w - 16.5f * d, y + 6.6f * d, x + w - 9f * d, y + 9.1f * d);
        c.drawRoundRect(r, 1.1f * d, 1.1f * d, p);
        p.setColor(0xFF34D399);
        r.set(x + w - 15.6f * d, y + 7.2f * d, x + w - 10.6f * d, y + 8.5f * d);
        c.drawRoundRect(r, 0.6f * d, 0.6f * d, p);

        // Gesture home bar
        p.setColor(0x66FFFFFF);
        r.set(x + w * 0.34f, y + h - 5.2f * d, x + w * 0.66f, y + h - 3.5f * d);
        c.drawRoundRect(r, 0.85f * d, 0.85f * d, p);
    }

    private void drawMediaBackdrop(Canvas c, float x, float y, float w, float h, int c1, int c2, int c3) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(x, y, x + w, y + h,
                new int[]{c1, c2, c3}, new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(x, y, x + w, y + h, p);
        p.setShader(null);

        // Dual soft bokeh light orbs
        p.setShader(new RadialGradient(x + w * 0.78f, y + h * 0.25f, w * 0.42f,
                new int[]{0x26FFFFFF, 0x00FFFFFF}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(x + w * 0.78f, y + h * 0.25f, w * 0.42f, p);
        p.setShader(new RadialGradient(x + w * 0.22f, y + h * 0.56f, w * 0.44f,
                new int[]{0x18FFFFFF, 0x00FFFFFF}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
        c.drawCircle(x + w * 0.22f, y + h * 0.56f, w * 0.44f, p);
        p.setShader(null);

        // Bottom readability vignette
        p.setShader(new LinearGradient(x, y + h * 0.52f, x, y + h, 0x00000000, 0xBA000000, Shader.TileMode.CLAMP));
        c.drawRect(x, y + h * 0.52f, x + w, y + h, p);
        p.setShader(null);
    }

    private void drawMiniNavBar(Canvas c, float x, float y, float w, float h, int activeIdx, int accent) {
        float ny = y + h - 20.5f * d;
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xE60B0D14);
        c.drawRect(x, ny, x + w, y + h, p);

        p.setColor(0x28FFFFFF);
        c.drawRect(x, ny, x + w, ny + 0.65f * d, p);

        float cy = ny + 7.4f * d;
        for (int i = 0; i < 5; i++) {
            float cx = x + w * (0.13f + i * 0.185f);
            boolean act = i == activeIdx;
            if (act) {
                p.setColor((accent & 0x00FFFFFF) | 0x26000000);
                c.drawCircle(cx, cy, 4.8f * d, p);
            }
            p.setColor(act ? accent : 0x8094A3B8);
            st.setColor(act ? accent : 0x8094A3B8);
            st.setStrokeWidth(1.1f * d);
            if (i == 0) {
                iconPath.reset();
                iconPath.moveTo(cx - 2.6f * d, cy + 2.2f * d);
                iconPath.lineTo(cx - 2.6f * d, cy - 0.2f * d);
                iconPath.lineTo(cx, cy - 2.6f * d);
                iconPath.lineTo(cx + 2.6f * d, cy - 0.2f * d);
                iconPath.lineTo(cx + 2.6f * d, cy + 2.2f * d);
                iconPath.close();
                c.drawPath(iconPath, act ? p : st);
            } else if (i == 1) {
                c.drawCircle(cx - 0.4f * d, cy - 0.4f * d, 2f * d, st);
                c.drawLine(cx + 1.1f * d, cy + 1.1f * d, cx + 2.6f * d, cy + 2.6f * d, st);
            } else if (i == 2) {
                r.set(cx - 2.4f * d, cy - 2.3f * d, cx + 2.4f * d, cy + 2.3f * d);
                c.drawRoundRect(r, 1f * d, 1f * d, st);
                iconPath.reset();
                iconPath.moveTo(cx - 0.7f * d, cy - 1.1f * d);
                iconPath.lineTo(cx + 1.2f * d, cy);
                iconPath.lineTo(cx - 0.7f * d, cy + 1.1f * d);
                iconPath.close();
                c.drawPath(iconPath, p);
            } else if (i == 3) {
                iconPath.reset();
                iconPath.moveTo(cx - 2.4f * d, cy + 0.4f * d);
                iconPath.lineTo(cx + 2.4f * d, cy - 2f * d);
                iconPath.lineTo(cx + 0.4f * d, cy + 2.4f * d);
                iconPath.lineTo(cx - 0.3f * d, cy + 0.4f * d);
                iconPath.close();
                c.drawPath(iconPath, st);
            } else {
                c.drawCircle(cx, cy, 2.5f * d, act ? p : st);
            }
        }
    }

    private void drawGlassPanel(Canvas c, float left, float top, float pw, float ph, float cr, boolean frosted) {
        r.set(left, top, left + pw, top + ph);
        p.setStyle(Paint.Style.FILL);
        if (frosted) {
            p.setShader(new LinearGradient(left, top, left, top + ph,
                    0xD9333E52, 0xCC1B2230, Shader.TileMode.CLAMP));
        } else {
            p.setShader(null);
            p.setColor(0xF50B0D12);
        }
        c.drawRoundRect(r, cr, cr, p);
        p.setShader(null);

        // Top highlight sheen on glass
        if (frosted) {
            r.set(left + 1.5f * d, top + 0.8f * d, left + pw - 1.5f * d, top + Math.min(ph * 0.42f, 12f * d));
            p.setShader(new LinearGradient(left, top, left, r.bottom,
                    0x28FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
            c.drawRoundRect(r, cr - 1f * d, cr - 1f * d, p);
            p.setShader(null);
        }

        // Specular rim stroke
        r.set(left, top, left + pw, top + ph);
        st.setStrokeWidth(frosted ? 1.05f * d : 0.95f * d);
        st.setColor(frosted ? 0x70FFFFFF : 0xFF333947);
        c.drawRoundRect(r, cr, cr, st);
    }

    private void drawHeartPath(float cx, float cy, float s) {
        iconPath.reset();
        iconPath.moveTo(cx, cy + s * 0.84f);
        iconPath.cubicTo(cx - s * 1.16f, cy + s * 0.16f, cx - s * 1.18f, cy - s * 0.78f, cx - s * 0.52f, cy - s * 0.82f);
        iconPath.cubicTo(cx - s * 0.22f, cy - s * 0.84f, cx - s * 0.04f, cy - s * 0.62f, cx, cy - s * 0.44f);
        iconPath.cubicTo(cx + s * 0.04f, cy - s * 0.62f, cx + s * 0.22f, cy - s * 0.84f, cx + s * 0.52f, cy - s * 0.82f);
        iconPath.cubicTo(cx + s * 1.18f, cy - s * 0.78f, cx + s * 1.16f, cy + s * 0.16f, cx, cy + s * 0.84f);
        iconPath.close();
    }

    private void drawScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        switch (key) {
            case "reels_row_enabled":
                drawReelsRowScreen(c, x, y, w, h, on, accent);
                break;
            case "reels_long_press_fix":
                drawLongPressScreen(c, x, y, w, h, on, accent);
                break;
            case "reels_fullscreen_exit_fix":
                drawFullscreenExitScreen(c, x, y, w, h, on, accent);
                break;
            case "reels_speed_hint_fix":
                drawSpeedHintScreen(c, x, y, w, h, on, accent);
                break;
            case "story_minimal_reply":
                drawStoryReplyScreen(c, x, y, w, h, on, accent);
                break;
            case "story_flyout_menu":
                drawStoryFlyoutScreen(c, x, y, w, h, on, accent);
                break;
            case "story_like_animation":
                drawStoryLikeAnimationScreen(c, x, y, w, h, on, accent);
                break;
            case "comment_like_animation":
                drawCommentLikeAnimationScreen(c, x, y, w, h, on, accent);
                break;
            case "post_flyout_menu":
                drawPostFlyoutScreen(c, x, y, w, h, on, accent);
                break;
            case "profile_follow_flyout_menu":
                drawProfileFollowScreen(c, x, y, w, h, on, accent);
                break;
            case "profile_menu_cleanup":
                drawProfileCleanupScreen(c, x, y, w, h, on, accent);
                break;
            case "ask_before_refresh":
            case "glass_refresh_pill":
                drawRefreshPillScreen(c, x, y, w, h, on, accent);
                break;
            case "feed_seekbar_fix":
                drawFeedSeekbarFixScreen(c, x, y, w, h, on, accent);
                break;
            case "activity_bubble_size":
                drawActivityBubbleSizeScreen(c, x, y, w, h, on, accent);
                break;
            case "ios_like_animation":
                drawIosLikeAnimationScreen(c, x, y, w, h, on, accent);
                break;
            case "overlay_blur_fix":
                drawOverlayBlurScreen(c, x, y, w, h, on, accent);
                break;
            case "rounded_explore_search_bar":
                drawExploreSearchBarScreen(c, x, y, w, h, on, accent);
                break;
            case "card_posts":
                drawCardPostsScreen(c, x, y, w, h, on, accent);
                break;
            case "reel_above_comments_fix":
                drawReelAboveCommentsScreen(c, x, y, w, h, on, accent);
                break;
            case "tab_bar_height":
                drawTabBarHeightScreen(c, x, y, w, h, on, accent);
                break;
            case "profile_cover":
                drawProfileCoverScreen(c, x, y, w, h, on, accent);
                break;
            case "floating_profile_tabs":
                drawFloatingProfileTabsScreen(c, x, y, w, h, on, accent);
                break;
            case "reels_auto_clear":
                drawReelsAutoClearScreen(c, x, y, w, h, on, accent);
                break;
            case "frost_theme":
                drawFrostThemeScreen(c, x, y, w, h, on);
                break;
            default:
                drawMediaBackdrop(c, x, y, w, h, 0xFF1F2433, 0xFF141722, 0xFF0E0F13);
                break;
        }
    }

    private void drawReelsRowScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF421A46, 0xFF1E1B3E, 0xFF0E1018);
        drawMiniNavBar(c, x, y, w, h, 2, accent);
        float bottom = y + h - 22.5f * d;

        // Right-side Reels action column
        for (int i = 0; i < 3; i++) {
            float cy = bottom - 70f * d + i * 14f * d;
            p.setColor(0x28000000);
            c.drawCircle(x + w - 10.5f * d, cy, 4.4f * d, p);
            p.setColor(0xDDFFFFFF);
            c.drawCircle(x + w - 10.5f * d, cy, 2.2f * d, p);
        }

        // Author avatar with IG ring + username
        float authorY = bottom - 13.5f * d;
        p.setColor(accent);
        c.drawCircle(x + 11.5f * d, authorY, 5.1f * d, p);
        p.setColor(0xFFF1F5F9);
        c.drawCircle(x + 11.5f * d, authorY, 3.7f * d, p);
        r.set(x + 19.5f * d, authorY - 2f * d, x + 41f * d, authorY + 1.5f * d);
        c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);

        // Seekbar track + played fill
        p.setColor(0x44FFFFFF);
        r.set(x + 6f * d, bottom - 3.2f * d, x + w - 6f * d, bottom - 1.2f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);
        p.setColor(0xFFFFFFFF);
        r.set(x + 6f * d, bottom - 3.2f * d, x + w * 0.56f, bottom - 1.2f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);

        if (on) {
            st.setStrokeWidth(0.75f * d);
            st.setColor((accent & 0x00FFFFFF) | 0x66000000);
            c.drawLine(x + 19f * d, authorY, x + w - 5f * d, authorY, st);
        }

        // Row buttons: OFF floats too high; ON sits flush on author midline + 3-dot menu
        float rowY = on ? authorY : (bottom - 31.5f * d);
        for (int i = 0; i < 4; i++) {
            float cx = x + w - 41f * d + i * 9f * d;
            p.setColor(on ? 0xE61B2333 : 0x55FFFFFF);
            c.drawCircle(cx, rowY, 3.4f * d, p);
            st.setStrokeWidth(0.7f * d);
            st.setColor(on ? 0x55FFFFFF : 0x33FFFFFF);
            c.drawCircle(cx, rowY, 3.4f * d, st);
            p.setColor(on ? accent : 0xCCFFFFFF);
            c.drawCircle(cx, rowY, 1.6f * d, p);
        }
        if (on) {
            float mx = x + w - 6.5f * d;
            p.setColor(0xFFFFFFFF);
            c.drawCircle(mx, rowY - 2.6f * d, 0.95f * d, p);
            c.drawCircle(mx, rowY, 0.95f * d, p);
            c.drawCircle(mx, rowY + 2.6f * d, 0.95f * d, p);
        }
    }

    private void drawLongPressScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF321A48, 0xFF171E34, 0xFF0B0E16);
        p.setColor(0x66000000);
        c.drawRect(x, y, x + w, y + h, p);
        drawMiniNavBar(c, x, y, w, h, 2, accent);

        float centerX = x + w * 0.5f;
        float archCenterY = y + h * 0.57f;
        float radius = 26.5f * d;

        if (!on) {
            // Harsh center pause flash on drag
            p.setColor(0x4DFFFFFF);
            c.drawCircle(centerX, archCenterY + 10f * d, 9f * d, p);
            p.setColor(0xFFFFFFFF);
            c.drawRect(centerX - 2.8f * d, archCenterY + 6.2f * d, centerX - 0.9f * d, archCenterY + 13.8f * d, p);
            c.drawRect(centerX + 0.9f * d, archCenterY + 6.2f * d, centerX + 2.8f * d, archCenterY + 13.8f * d, p);
        }

        double[] anglesDeg = {-52.0, -17.0, 17.0, 52.0};
        float topY = archCenterY;
        for (int i = 0; i < 4; i++) {
            double rad = Math.toRadians(anglesDeg[i]);
            float cx = centerX + (float) (Math.sin(rad) * radius);
            float cy = archCenterY - (float) (Math.cos(rad) * radius);
            if (cy < topY) topY = cy;
            boolean hi = on && i == 1;
            float radDisc = hi ? 8f * d : 5.9f * d;

            if (hi) {
                p.setColor((accent & 0x00FFFFFF) | 0x4A000000);
                c.drawCircle(cx, cy, radDisc + 3.6f * d, p);
            }
            p.setColor(hi ? accent : 0xCC242C3D);
            c.drawCircle(cx, cy, radDisc, p);
            st.setStrokeWidth(0.95f * d);
            st.setColor(hi ? 0xFFFFFFFF : 0x60FFFFFF);
            c.drawCircle(cx, cy, radDisc, st);

            p.setColor(0xFFFFFFFF);
            c.drawCircle(cx, cy, hi ? 2.6f * d : 1.7f * d, p);

            if (!on) {
                p.setColor(0xAAFFFFFF);
                r.set(cx - 5.5f * d, cy + 8f * d, cx + 5.5f * d, cy + 10.2f * d);
                c.drawRoundRect(r, 1f * d, 1f * d, p);
            }
        }

        if (on) {
            // Sleek centered frosted label pill above arc
            drawGlassPanel(c, centerX - 23f * d, topY - 23f * d, 46f * d, 12f * d, 6f * d, true);
            p.setColor(0xFFFFFFFF);
            r.set(centerX - 14f * d, topY - 18.2f * d, centerX + 14f * d, topY - 15.8f * d);
            c.drawRoundRect(r, 1.2f * d, 1.2f * d, p);

            // Finger drag ripple ring
            st.setStrokeWidth(1.2f * d);
            st.setColor(0x99FFFFFF);
            c.drawCircle(centerX - 7f * d, archCenterY + 6f * d, 4.6f * d, st);
            p.setColor((accent & 0x00FFFFFF) | 0x33000000);
            c.drawCircle(centerX - 7f * d, archCenterY + 6f * d, 2.5f * d, p);
        }
    }

    private void drawFullscreenExitScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF1D3052, 0xFF131B2E, 0xFF0A0D14);
        float seekY = y + h - 16.5f * d;

        // Seekbar + thumb
        p.setColor(0x44FFFFFF);
        r.set(x + 7f * d, seekY, x + w - 7f * d, seekY + 2.4f * d);
        c.drawRoundRect(r, 1.2f * d, 1.2f * d, p);
        p.setColor(0xFFFFFFFF);
        r.set(x + 7f * d, seekY, x + w * 0.56f, seekY + 2.4f * d);
        c.drawRoundRect(r, 1.2f * d, 1.2f * d, p);
        c.drawCircle(x + w * 0.56f, seekY + 1.2f * d, 3.1f * d, p);

        // Duration label bar
        p.setColor(0xCCFFFFFF);
        r.set(x + w - 31f * d, seekY - 7f * d, x + w - 7f * d, seekY - 3.6f * d);
        c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);

        // Exit circle: OFF collides with seekbar; ON sits cleanly above
        float bx = x + w - 15f * d;
        float by = on ? (seekY - 21f * d) : (seekY - 2f * d);
        p.setColor(on ? accent : WARN_CORAL);
        c.drawCircle(bx, by, 7.2f * d, p);
        st.setStrokeWidth(1.3f * d);
        st.setColor(0xFFFFFFFF);
        c.drawLine(bx - 2.6f * d, by - 2.6f * d, bx - 0.8f * d, by - 0.8f * d, st);
        c.drawLine(bx + 2.6f * d, by + 2.6f * d, bx + 0.8f * d, by + 0.8f * d, st);

        if (!on) {
            st.setStrokeWidth(1.1f * d);
            st.setColor(0xBBFF4D4F);
            c.drawCircle(bx, by, 9.8f * d, st);
        }
    }

    private void drawSpeedHintScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF33214F, 0xFF171A30, 0xFF0A0D14);
        float seekY = y + h - 16.5f * d;

        p.setColor(0x44FFFFFF);
        r.set(x + 7f * d, seekY, x + w - 7f * d, seekY + 2.4f * d);
        c.drawRoundRect(r, 1.2f * d, 1.2f * d, p);
        p.setColor(0xFFFFFFFF);
        r.set(x + 7f * d, seekY, x + w * 0.44f, seekY + 2.4f * d);
        c.drawRoundRect(r, 1.2f * d, 1.2f * d, p);
        c.drawCircle(x + w * 0.44f, seekY + 1.2f * d, 3.1f * d, p);

        p.setColor(0xCCFFFFFF);
        r.set(x + w - 27f * d, seekY - 7f * d, x + w - 7f * d, seekY - 3.6f * d);
        c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);

        float pw = w * 0.62f;
        float ph = 12f * d;
        float px = x + (w - pw) / 2f;
        float py = on ? (seekY - 25f * d) : (seekY - 5.5f * d);
        drawGlassPanel(c, px, py, pw, ph, ph / 2f, true);
        p.setColor(on ? accent : WARN_CORAL);
        c.drawCircle(px + 6.5f * d, py + ph / 2f, 2.3f * d, p);
        p.setColor(0xFFFFFFFF);
        r.set(px + 12f * d, py + ph / 2f - 1.4f * d, px + pw - 7f * d, py + ph / 2f + 1.4f * d);
        c.drawRoundRect(r, 1.2f * d, 1.2f * d, p);
    }

    private void drawStoryReplyScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF8C3B2B, 0xFF532350, 0xFF181426);

        // Segmented story progress bars
        p.setColor(0x55FFFFFF);
        r.set(x + 6f * d, y + 14.5f * d, x + w * 0.48f, y + 16.3f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);
        r.set(x + w * 0.51f, y + 14.5f * d, x + w - 6f * d, y + 16.3f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);
        p.setColor(0xFFFFFFFF);
        r.set(x + 6f * d, y + 14.5f * d, x + w * 0.34f, y + 16.3f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);

        // Header avatar + name
        p.setColor(0xF0FFFFFF);
        c.drawCircle(x + 12f * d, y + 25.5f * d, 4.3f * d, p);
        r.set(x + 19.5f * d, y + 23.9f * d, x + 44f * d, y + 27.1f * d);
        c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);

        float by = y + h - 19.5f * d;
        if (!on) {
            st.setStrokeWidth(1.2f * d);
            st.setColor(0xAAFFFFFF);
            r.set(x + 6f * d, by - 7.2f * d, x + w - 28f * d, by + 7.2f * d);
            c.drawRoundRect(r, 7.2f * d, 7.2f * d, st);
            p.setColor(0xAAFFFFFF);
            r.set(x + 12f * d, by - 1.5f * d, x + 36f * d, by + 1.5f * d);
            c.drawRoundRect(r, 1f * d, 1f * d, p);
        } else {
            st.setStrokeWidth(1.3f * d);
            st.setColor(0xFFFFFFFF);
            r.set(x + 7f * d, by - 5.2f * d, x + 17.4f * d, by + 5.2f * d);
            c.drawRoundRect(r, 2.8f * d, 2.8f * d, st);
            p.setColor(0xAAFFFFFF);
            r.set(x + 21.5f * d, by - 2.1f * d, x + 52f * d, by + 2.1f * d);
            c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);
        }

        // Heart + Share glyphs
        drawHeartPath(x + w - 20f * d, by, 3.2f * d);
        p.setColor(accent);
        c.drawPath(iconPath, p);
        st.setStrokeWidth(1.2f * d);
        st.setColor(0xFFFFFFFF);
        c.drawCircle(x + w - 10f * d, by, 2.9f * d, st);
    }

    private void drawStoryFlyoutScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF76324A, 0xFF33204C, 0xFF141524);
        // Header
        p.setColor(0xF0FFFFFF);
        c.drawCircle(x + 11f * d, y + 20.5f * d, 4.1f * d, p);
        r.set(x + 18f * d, y + 19f * d, x + 40f * d, y + 22f * d);
        c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);
        p.setColor(on ? accent : 0xCCFFFFFF);
        c.drawCircle(x + w - 10f * d, y + 20.5f * d, 2.5f * d, p);

        if (!on) {
            drawBottomSheetSkeleton(c, x, y, w, h, 4);
        } else {
            p.setColor(0x3D000000);
            c.drawRect(x, y, x + w, y + h, p);
            drawFlyoutSkeleton(c, x + w - 55f * d, y + 28f * d, 48f * d, 57f * d, 4, accent);
        }
    }

    private void drawPostFlyoutScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF161923, 0xFF11131B, 0xFF0B0D12);
        drawMiniNavBar(c, x, y, w, h, 0, accent);

        // Post header
        p.setColor(0xF0FFFFFF);
        c.drawCircle(x + 11.5f * d, y + 21f * d, 4f * d, p);
        r.set(x + 18.5f * d, y + 19.5f * d, x + 43f * d, y + 22.5f * d);
        c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);
        p.setColor(on ? accent : 0xCCFFFFFF);
        c.drawCircle(x + w - 10f * d, y + 21f * d, 2.4f * d, p);

        // Vibrant mini photo card
        p.setShader(new LinearGradient(x + 5f * d, y + 29f * d, x + w - 5f * d, y + 90f * d,
                new int[]{0xFF4F46E5, 0xFF9333EA, 0xFFEC4899},
                new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        r.set(x + 5f * d, y + 29f * d, x + w - 5f * d, y + 90f * d);
        c.drawRoundRect(r, 6f * d, 6f * d, p);
        p.setShader(null);

        // Action row
        p.setColor(0xCCFFFFFF);
        c.drawCircle(x + 11f * d, y + 98f * d, 2.3f * d, p);
        c.drawCircle(x + 19f * d, y + 98f * d, 2.3f * d, p);
        c.drawCircle(x + 27f * d, y + 98f * d, 2.3f * d, p);
        c.drawCircle(x + w - 11f * d, y + 98f * d, 2.3f * d, p);

        if (!on) {
            drawBottomSheetSkeleton(c, x, y, w, h, 4);
        } else {
            drawFlyoutSkeleton(c, x + w - 55f * d, y + 27f * d, 48f * d, 57f * d, 4, accent);
        }
    }

    private void drawProfileFollowScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF151722, 0xFF10121A, 0xFF0B0D12);
        drawMiniNavBar(c, x, y, w, h, 4, accent);

        // Avatar with gradient story ring
        p.setShader(new LinearGradient(x + 7f * d, y + 18f * d, x + 25f * d, y + 36f * d,
                0xFFF59E0B, accent, Shader.TileMode.CLAMP));
        c.drawCircle(x + 16f * d, y + 27f * d, 9.6f * d, p);
        p.setShader(null);
        p.setColor(0xFFD5DAE4);
        c.drawCircle(x + 16f * d, y + 27f * d, 7.6f * d, p);

        // Stats bars
        for (int i = 0; i < 3; i++) {
            float sx = x + 31f * d + i * 16.5f * d;
            p.setColor(0xF0FFFFFF);
            r.set(sx, y + 22.5f * d, sx + 11f * d, y + 25.5f * d);
            c.drawRoundRect(r, 1.2f * d, 1.2f * d, p);
            p.setColor(MUTED);
            r.set(sx, y + 28f * d, sx + 12f * d, y + 30.2f * d);
            c.drawRoundRect(r, 1f * d, 1f * d, p);
        }

        // Following + Message buttons
        float btnL = x + 7f * d;
        float btnW = (w - 18f * d) * 0.5f;
        p.setColor(on ? ((accent & 0x00FFFFFF) | 0x48000000) : DIM);
        r.set(btnL, y + 41f * d, btnL + btnW, y + 52f * d);
        c.drawRoundRect(r, 4.5f * d, 4.5f * d, p);
        p.setColor(DIM);
        r.set(btnL + btnW + 4f * d, y + 41f * d, x + w - 7f * d, y + 52f * d);
        c.drawRoundRect(r, 4.5f * d, 4.5f * d, p);

        if (!on) {
            drawBottomSheetSkeleton(c, x, y, w, h, 4);
        } else {
            drawFlyoutSkeleton(c, btnL, y + 56f * d, btnW + 9f * d, 52f * d, 4, accent);
        }
    }

    private void drawProfileCleanupScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF151722, 0xFF10121A, 0xFF0B0D12);
        drawMiniNavBar(c, x, y, w, h, 4, accent);

        p.setColor(accent);
        c.drawCircle(x + w - 20f * d, y + 18.5f * d, 2.5f * d, p);
        p.setColor(0xF0FFFFFF);
        c.drawCircle(x + w - 11f * d, y + 18.5f * d, 2.5f * d, p);

        float ml = x + w - 57f * d;
        float mw = 50f * d;
        float mh = on ? 46f * d : 88f * d;
        drawFlyoutSkeleton(c, ml, y + 25.5f * d, mw, mh, 3, accent);

        if (!on) {
            p.setColor(WARN_CORAL);
            for (int i = 0; i < 3; i++) {
                float ry = y + 66f * d + i * 12f * d;
                r.set(ml + 7f * d, ry, ml + mw - 10f * d, ry + 4f * d);
                c.drawRoundRect(r, 2f * d, 2f * d, p);
            }
        }
    }

    private void drawRefreshPillScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF122634, 0xFF111A26, 0xFF0B0E14);
        // Feed post preview card behind
        p.setShader(new LinearGradient(x + 7f * d, y + 22f * d, x + w - 7f * d, y + 92f * d,
                0x2A38BDF8, 0x18FFFFFF, Shader.TileMode.CLAMP));
        r.set(x + 7f * d, y + 22f * d, x + w - 7f * d, y + 92f * d);
        c.drawRoundRect(r, 7f * d, 7f * d, p);
        p.setShader(null);
        drawMiniNavBar(c, x, y, w, h, 0, accent);

        if (!on) {
            // Heavy dimmed overlay + centered stock AlertDialog
            p.setColor(0x70000000);
            c.drawRect(x, y, x + w, y + h, p);
            r.set(x + 11f * d, y + h * 0.35f, x + w - 11f * d, y + h * 0.58f);
            p.setColor(SHEET_BG);
            c.drawRoundRect(r, 10f * d, 10f * d, p);
            st.setStrokeWidth(0.8f * d);
            st.setColor(0x28FFFFFF);
            c.drawRoundRect(r, 10f * d, 10f * d, st);
            p.setColor(0xE0FFFFFF);
            r.set(x + 18f * d, y + h * 0.40f, x + w - 22f * d, y + h * 0.435f);
            c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);
            p.setColor(MUTED);
            r.set(x + 18f * d, y + h * 0.46f, x + w - 30f * d, y + h * 0.485f);
            c.drawRoundRect(r, 1.2f * d, 1.2f * d, p);
            p.setColor(WARN_CORAL);
            r.set(x + w - 35f * d, y + h * 0.51f, x + w - 17f * d, y + h * 0.555f);
            c.drawRoundRect(r, 3.5f * d, 3.5f * d, p);
        } else {
            // Full navbar-width floating frosted glass pill right above the nav bar
            float py = y + h - 41.5f * d;
            float ph = 17.5f * d;
            drawGlassPanel(c, x + 5f * d, py, w - 10f * d, ph, ph / 2f, true);

            // "Refresh?" bar label
            p.setColor(0xF1F5F9 | 0xFF000000);
            r.set(x + 11.5f * d, py + ph / 2f - 1.7f * d, x + w - 41f * d, py + ph / 2f + 1.7f * d);
            c.drawRoundRect(r, 1.7f * d, 1.7f * d, p);

            // Dismiss X circle
            float closeX = x + w - 31.5f * d;
            float midY = py + ph / 2f;
            p.setColor(0x30FFFFFF);
            c.drawCircle(closeX, midY, 4.7f * d, p);
            st.setStrokeWidth(1.05f * d);
            st.setColor(0xE6FFFFFF);
            c.drawLine(closeX - 1.7f * d, midY - 1.7f * d, closeX + 1.7f * d, midY + 1.7f * d, st);
            c.drawLine(closeX + 1.7f * d, midY - 1.7f * d, closeX - 1.7f * d, midY + 1.7f * d, st);

            // Cyan confirm pill with checkmark
            p.setColor(accent);
            r.set(x + w - 24.5f * d, py + 3.2f * d, x + w - 8.5f * d, py + ph - 3.2f * d);
            c.drawRoundRect(r, 5.5f * d, 5.5f * d, p);
            st.setStrokeWidth(1.25f * d);
            st.setColor(0xFF082F49);
            iconPath.reset();
            iconPath.moveTo(x + w - 19.6f * d, midY + 0.1f * d);
            iconPath.lineTo(x + w - 17.1f * d, midY + 2.3f * d);
            iconPath.lineTo(x + w - 13.0f * d, midY - 2.2f * d);
            c.drawPath(iconPath, st);
        }
    }

    private void drawFeedSeekbarFixScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF1A322A, 0xFF131E2A, 0xFF0B0E14);
        drawMiniNavBar(c, x, y, w, h, 0, accent);
        float bottom = y + h - 23.5f * d;

        p.setColor(0x44FFFFFF);
        r.set(x + 6f * d, bottom - 3.4f * d, x + w - 6f * d, bottom - 1.2f * d);
        c.drawRoundRect(r, 1.1f * d, 1.1f * d, p);
        p.setColor(0xFFFFFFFF);
        r.set(x + 6f * d, bottom - 3.4f * d, x + w * 0.58f, bottom - 1.2f * d);
        c.drawRoundRect(r, 1.1f * d, 1.1f * d, p);

        // Tag (left) + Mute (right)
        p.setColor(0xCC242938);
        c.drawCircle(x + 13f * d, bottom - 13f * d, 5f * d, p);
        c.drawCircle(x + w - 13f * d, bottom - 13f * d, 5f * d, p);
        p.setColor(0xFFFFFFFF);
        c.drawCircle(x + 13f * d, bottom - 13f * d, 1.6f * d, p);
        c.drawCircle(x + w - 13f * d, bottom - 13f * d, 1.6f * d, p);

        if (!on) {
            p.setColor(0xBB8B5CF6);
            c.drawCircle(x + 16f * d, bottom - 15f * d, 7.2f * d, p);
            p.setColor(WARN_CORAL);
            c.drawCircle(x + 30f * d, bottom - 13f * d, 6.2f * d, p);
        } else {
            p.setColor(accent);
            c.drawCircle(x + 26f * d, bottom - 13f * d, 5f * d, p);
            p.setColor(0xFFFFFFFF);
            c.drawCircle(x + 26f * d, bottom - 13f * d, 1.7f * d, p);

            p.setColor(ACCENT_VIOLET);
            c.drawCircle(x + 13f * d, bottom - 28.5f * d, 6.8f * d, p);
            st.setStrokeWidth(1.1f * d);
            st.setColor(0xFFFFFFFF);
            c.drawCircle(x + 13f * d, bottom - 28.5f * d, 6.8f * d, st);
        }
    }

    private void drawExploreSearchBarScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF101522, 0xFF0E121B, 0xFF0A0C12);
        drawMiniNavBar(c, x, y, w, h, 1, accent);

        float sy = y + 17.5f * d;
        float sh = on ? 15.5f * d : 10.5f * d;
        float sr = on ? (sh / 2f) : 3f * d;
        float barRight = x + w - 21f * d;

        r.set(x + 6f * d, sy, barRight, sy + sh);
        p.setColor(on ? 0xFF222938 : 0xFF1D212C);
        c.drawRoundRect(r, sr, sr, p);
        if (on) {
            st.setStrokeWidth(0.95f * d);
            st.setColor((accent & 0x00FFFFFF) | 0x70000000);
            c.drawRoundRect(r, sr, sr, st);
        }
        float midY = sy + sh / 2f;
        st.setStrokeWidth(1.1f * d);
        st.setColor(on ? accent : MUTED);
        c.drawCircle(x + 13f * d, midY - 0.5f * d, 2.2f * d, st);
        c.drawLine(x + 14.7f * d, midY + 1.2f * d, x + 16.4f * d, midY + 2.9f * d, st);
        p.setColor(on ? 0xD9FFFFFF : MUTED);
        r.set(x + 20f * d, midY - 1.4f * d, x + 46f * d, midY + 1.4f * d);
        c.drawRoundRect(r, 1.2f * d, 1.2f * d, p);

        float bx = x + w - 12f * d;
        if (!on) {
            p.setColor(0x44F97316);
            c.drawCircle(bx, midY, 5.5f * d, p);
            st.setStrokeWidth(0.9f * d);
            st.setColor(WARN_CORAL);
            c.drawCircle(bx, midY, 5.5f * d, st);
        }
        p.setColor(0xF0FFFFFF);
        r.set(bx - 2.3f * d, midY - 3f * d, bx + 2.3f * d, midY + 3f * d);
        c.drawRoundRect(r, 0.8f * d, 0.8f * d, p);

        int[] tiles = {0xFF3B82F6, 0xFFEC4899, 0xFF8B5CF6, 0xFF10B981, 0xFFF59E0B, 0xFF6366F1,
                0xFF06B6D4, 0xFFF43F5E, 0xFF14B8A6};
        float gy = sy + sh + 7f * d;
        float gap = 2.2f * d;
        float tw = (w - 12f * d - gap * 2f) / 3f;
        float th = 26f * d;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                float txPos = x + 6f * d + col * (tw + gap);
                float tyPos = gy + row * (th + gap);
                int tc = tiles[(row * 3 + col) % tiles.length];
                p.setShader(new LinearGradient(txPos, tyPos, txPos + tw, tyPos + th,
                        (tc & 0x00FFFFFF) | 0x7A000000,
                        (tc & 0x00FFFFFF) | 0x3D000000,
                        Shader.TileMode.CLAMP));
                r.set(txPos, tyPos, txPos + tw, tyPos + th);
                c.drawRoundRect(r, 3f * d, 3f * d, p);
                p.setShader(null);
            }
        }
    }

    private void drawFrostThemeScreen(Canvas c, float x, float y, float w, float h, boolean solid) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF4C2878, 0xFF1E3F6B, 0xFF0D1119);
        drawMiniNavBar(c, x, y, w, h, 0, solid ? ACCENT_VIOLET : ACCENT_BLUE);

        float ml = x + 8.5f * d;
        float mw = w - 17f * d;
        float mt = y + 32f * d;
        float mh = 74f * d;
        drawGlassPanel(c, ml, mt, mw, mh, 11f * d, !solid);

        for (int i = 0; i < 4; i++) {
            float ry = mt + 13.5f * d + i * 14.5f * d;
            p.setColor(solid ? ACCENT_VIOLET : ACCENT_BLUE);
            c.drawCircle(ml + 10f * d, ry + 2f * d, 2.4f * d, p);
            p.setColor(0xFFF1F5F9);
            r.set(ml + 16f * d, ry, ml + mw - 11f * d, ry + 3.8f * d);
            c.drawRoundRect(r, 1.8f * d, 1.8f * d, p);
            if (i < 3) {
                p.setColor(0x1CFFFFFF);
                c.drawRect(ml + 16f * d, ry + 9f * d, ml + mw - 8f * d, ry + 9.6f * d, p);
            }
        }
    }

    private void drawBottomSheetSkeleton(Canvas c, float x, float y, float w, float h, int rows) {
        float sy = y + h * 0.44f;
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(SHEET_BG);
        r.set(x, sy, x + w, y + h);
        c.drawRoundRect(r, 13f * d, 13f * d, p);

        p.setColor(0x66FFFFFF);
        r.set(x + w * 0.37f, sy + 5f * d, x + w * 0.63f, sy + 7f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);

        for (int i = 0; i < rows; i++) {
            float ry = sy + 15f * d + i * 14f * d;
            if (ry + 5f * d > y + h - 10f * d) break;
            p.setColor(MUTED);
            c.drawCircle(x + 12f * d, ry + 2.2f * d, 2.6f * d, p);
            r.set(x + 19f * d, ry + 0.4f * d, x + w - 14f * d, ry + 4f * d);
            c.drawRoundRect(r, 2f * d, 2f * d, p);
        }
    }

    private void drawFlyoutSkeleton(Canvas c, float fl, float ft, float fw, float fh, int rows, int accent) {
        drawGlassPanel(c, fl, ft, fw, fh, 9f * d, true);
        for (int i = 0; i < rows; i++) {
            float ry = ft + 8.5f * d + i * 12f * d;
            if (ry + 4f * d > ft + fh - 4f * d) break;
            p.setColor(i == 0 ? accent : 0x88FFFFFF);
            c.drawCircle(fl + 7f * d, ry + 1.8f * d, 1.8f * d, p);
            p.setColor(0xFFF1F5F9);
            r.set(fl + 12f * d, ry, fl + fw - 7f * d, ry + 3.4f * d);
            c.drawRoundRect(r, 1.6f * d, 1.6f * d, p);
            if (i + 1 < rows && ry + 8.5f * d < ft + fh - 4f * d) {
                p.setColor(0x1FFFFFFF);
                c.drawRect(fl + 5f * d, ry + 7f * d, fl + fw - 5f * d, ry + 7.7f * d, p);
            }
        }
    }

    private void drawActivityBubbleSizeScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF1D313F, 0xFF162432, 0xFF0C1016);
        drawMiniNavBar(c, x, y, w, h, 0, accent);
        float bottom = y + h - 24f * d;

        p.setColor(0x33FFFFFF);
        r.set(x + 7f * d, bottom - 3.5f * d, x + w - 7f * d, bottom - 1.5f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);

        p.setColor(0xAA242A36);
        c.drawCircle(x + 12.5f * d, bottom - 12f * d, 4.4f * d, p);
        c.drawCircle(x + w - 12.5f * d, bottom - 12f * d, 4.4f * d, p);

        float br = on ? 6.4f * d : 10.6f * d;
        float bx = x + 9f * d + br;
        float by = bottom - 22f * d - br;

        p.setColor(on ? accent : ACCENT_VIOLET);
        c.drawCircle(bx, by, br, p);
        p.setColor(0xFFE5E7EB);
        c.drawCircle(bx, by, br * 0.72f, p);

        float badgeR = br * 0.40f;
        p.setColor(ACCENT_PINK);
        c.drawCircle(bx + br * 0.68f, by + br * 0.64f, badgeR, p);
        st.setStrokeWidth(0.95f * d);
        st.setColor(0xFF0E1118);
        c.drawCircle(bx + br * 0.68f, by + br * 0.64f, badgeR, st);

        if (on) {
            drawGlassPanel(c, x + w - 34f * d, by - 6f * d, 27f * d, 12f * d, 6f * d, true);
            p.setColor(accent);
            r.set(x + w - 28f * d, by - 1.5f * d, x + w - 13f * d, by + 1.5f * d);
            c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);
        }
    }

    private void drawIosLikeAnimationScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF341834, 0xFF1A152B, 0xFF0B0E14);
        drawMiniNavBar(c, x, y, w, h, 0, accent);

        p.setShader(new LinearGradient(x + 6f * d, y + 26f * d, x + w - 6f * d, y + h - 34f * d,
                0xFF2C2040, 0xFF171C2E, Shader.TileMode.CLAMP));
        r.set(x + 6f * d, y + 26f * d, x + w - 6f * d, y + h - 34f * d);
        c.drawRoundRect(r, 8.5f * d, 8.5f * d, p);
        p.setShader(null);

        float cx = on ? (x + w * 0.54f) : (x + w * 0.50f);
        float cy = on ? (y + h * 0.42f) : (y + h * 0.48f);
        float s = (on ? 17.5f : 13.5f) * d;

        if (on) {
            p.setShader(new RadialGradient(cx, cy, s * 1.85f,
                    new int[]{0x4DFF2E63, 0x00FF2E63}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));
            c.drawCircle(cx, cy, s * 1.85f, p);
            p.setShader(null);

            // Subtle upward motion trail & sparkles
            st.setStrokeWidth(1.1f * d);
            st.setColor(0x66FF5E5B);
            c.drawLine(cx - 5f * d, cy + s * 1.1f, cx - 5f * d, cy + s * 1.55f, st);
            c.drawLine(cx + 4.5f * d, cy + s * 1.0f, cx + 4.5f * d, cy + s * 1.42f, st);
            p.setColor(0xCCFFFFFF);
            c.drawCircle(cx - s * 1.05f, cy - s * 0.72f, 1.3f * d, p);
            p.setColor(0xCCFDE047);
            c.drawCircle(cx + s * 1.08f, cy - s * 0.38f, 1.1f * d, p);
        }

        int saved = c.save();
        c.translate(cx, cy);
        if (on) c.rotate(-12f);

        drawHeartPath(0f, 0f, s);
        p.setStyle(Paint.Style.FILL);
        if (on) {
            p.setShader(new LinearGradient(-s * 0.6f, -s * 0.7f, s * 0.6f, s * 0.7f,
                    new int[]{0xFFFF755E, 0xFFFF2E63, 0xFFD62976},
                    new float[]{0f, 0.50f, 1f}, Shader.TileMode.CLAMP));
        } else {
            p.setShader(null);
            p.setColor(0xDDFFFFFF);
        }
        c.drawPath(iconPath, p);
        p.setShader(null);

        if (on) {
            // Glossy top-left lobe specular glint
            p.setColor(0x4DFFFFFF);
            c.drawCircle(-s * 0.44f, -s * 0.34f, s * 0.16f, p);
        }
        c.restoreToCount(saved);
    }

    private void drawOverlayBlurScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF1D312B, 0xFF141E24, 0xFF0C0F14);
        drawMiniNavBar(c, x, y, w, h, 0, accent);

        float top = y + 26f * d;
        float bottom = y + h - 34f * d;
        p.setShader(new LinearGradient(x + 6f * d, top, x + w - 6f * d, bottom,
                on ? 0xFF2B3A35 : 0xFF264C32, on ? 0xFF1A2429 : 0xFF162B21, Shader.TileMode.CLAMP));
        r.set(x + 6f * d, top, x + w - 6f * d, bottom);
        c.drawRoundRect(r, 8.5f * d, 8.5f * d, p);
        p.setShader(null);

        if (on) {
            p.setColor(0x5A10151C);
            c.drawRoundRect(r, 8.5f * d, 8.5f * d, p);
        }

        float cx = x + w * 0.5f;
        float cy = (top + bottom) * 0.5f;

        if (on) {
            float pw = 58f * d;
            float ph = 20.5f * d;
            drawGlassPanel(c, cx - pw * 0.5f, cy - ph * 0.5f, pw, ph, ph * 0.5f, true);

            // Replay arc + play glyph
            float iconCx = cx - pw * 0.28f;
            st.setStrokeWidth(1.2f * d);
            st.setColor(0xFFFFFFFF);
            arcRect.set(iconCx - 3.6f * d, cy - 3.6f * d, iconCx + 3.6f * d, cy + 3.6f * d);
            c.drawArc(arcRect, -55f, 275f, false, st);
            iconPath.reset();
            iconPath.moveTo(iconCx - 0.9f * d, cy - 1.5f * d);
            iconPath.lineTo(iconCx + 1.5f * d, cy);
            iconPath.lineTo(iconCx - 0.9f * d, cy + 1.5f * d);
            iconPath.close();
            p.setColor(0xFFFFFFFF);
            c.drawPath(iconPath, p);

            tx.setColor(0xFFFFFFFF);
            tx.setTextSize(6.2f * d);
            tx.setTextAlign(Paint.Align.CENTER);
            c.drawText("Watch again", cx + 6f * d, cy + 2.2f * d, tx);
            tx.setTextAlign(Paint.Align.LEFT);
        } else {
            tx.setColor(0xBBFFFFFF);
            tx.setTextSize(5.2f * d);
            tx.setTextAlign(Paint.Align.CENTER);
            c.drawText("Watch again", cx, cy + 2f * d, tx);
            tx.setTextAlign(Paint.Align.LEFT);
        }
    }

    private void drawStoryLikeAnimationScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF7D3456, 0xFF3E2252, 0xFF141524);

        // Segmented story progress bars
        p.setColor(0x55FFFFFF);
        r.set(x + 6f * d, y + 14.5f * d, x + w * 0.48f, y + 16.3f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);
        r.set(x + w * 0.51f, y + 14.5f * d, x + w - 6f * d, y + 16.3f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);
        p.setColor(0xFFFFFFFF);
        r.set(x + 6f * d, y + 14.5f * d, x + w * 0.36f, y + 16.3f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);

        // Story header avatar + name
        p.setColor(0xF0FFFFFF);
        c.drawCircle(x + 12f * d, y + 25f * d, 4f * d, p);
        r.set(x + 19f * d, y + 23.6f * d, x + 43f * d, y + 26.4f * d);
        c.drawRoundRect(r, 1.4f * d, 1.4f * d, p);

        // Bottom reply bar & Story like button
        float by = y + h - 19f * d;
        st.setStrokeWidth(1.1f * d);
        st.setColor(0x80FFFFFF);
        r.set(x + 6f * d, by - 6.2f * d, x + w - 26f * d, by + 6.2f * d);
        c.drawRoundRect(r, 6.2f * d, 6.2f * d, st);
        float btnX = x + w - 16f * d;
        drawHeartPath(btnX, by, 3.6f * d);
        p.setColor(on ? accent : 0xCCFFFFFF);
        c.drawPath(iconPath, p);

        if (on) {
            // Straight vertical climbing hearts growing slowly from button X position
            float[] gy = {by - 18f * d, by - 36f * d, by - 55f * d};
            float[] gs = {2.9f * d, 4.3f * d, 6.0f * d};
            int[] ga = {0x66, 0x99, 0xCC};
            for (int i = 0; i < 3; i++) {
                drawHeartPath(btnX, gy[i], gs[i]);
                p.setColor((accent & 0x00FFFFFF) | (ga[i] << 24));
                c.drawPath(iconPath, p);
            }

            // Pop burst right at vertical center in button's X column (no bubble shell)
            float cy = y + h * 0.44f;
            st.setStrokeWidth(1.0f * d);
            st.setColor((accent & 0x00FFFFFF) | 0xAA000000);
            c.drawCircle(btnX, cy, 13.5f * d, st);
            st.setStrokeWidth(0.8f * d);
            st.setColor(0x88FFFFFF);
            c.drawCircle(btnX, cy, 10.2f * d, st);

            // Sparkling burst droplets
            p.setColor(0xEEFFFFFF);
            c.drawCircle(btnX - 11.5f * d, cy - 10f * d, 1.3f * d, p);
            c.drawCircle(btnX + 10.5f * d, cy + 9f * d, 1.3f * d, p);
            p.setColor(accent);
            c.drawCircle(btnX + 11.5f * d, cy - 11f * d, 1.5f * d, p);
            c.drawCircle(btnX - 10.5f * d, cy + 10f * d, 1.2f * d, p);

            // Popping gradient heart itself
            drawHeartPath(btnX, cy, 8.6f * d);
            p.setShader(new LinearGradient(btnX - 7f * d, cy - 7f * d, btnX + 7f * d, cy + 7f * d,
                    new int[]{0xFFFF755E, 0xFFFF2E63, 0xFFD62976},
                    new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
            c.drawPath(iconPath, p);
            p.setShader(null);
        }
    }

    private void drawCommentLikeAnimationScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF181C2A, 0xFF121521, 0xFF0A0C12);

        // Mini comments sheet
        float sy = y + h * 0.28f;
        p.setColor(SHEET_BG);
        r.set(x, sy, x + w, y + h);
        c.drawRoundRect(r, 12f * d, 12f * d, p);
        p.setColor(0x66FFFFFF);
        r.set(x + w * 0.37f, sy + 5f * d, x + w * 0.63f, sy + 7f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);

        // 3 comment rows with avatars, lines, and tiny hearts on the right
        float[] rows = {sy + 26f * d, sy + 56f * d, sy + 86f * d};
        float heartX = x + w - 13f * d;
        for (int i = 0; i < rows.length; i++) {
            float ry = rows[i];
            p.setColor(i == 1 ? accent : 0xFF64748B);
            c.drawCircle(x + 12f * d, ry, 5.2f * d, p);
            p.setColor(0xDDFFFFFF);
            r.set(x + 21f * d, ry - 4f * d, x + 46f * d, ry - 1.2f * d);
            c.drawRoundRect(r, 1.4f * d, 1.4f * d, p);
            p.setColor(MUTED);
            r.set(x + 21f * d, ry + 1.5f * d, x + w - 24f * d, ry + 4.3f * d);
            c.drawRoundRect(r, 1.4f * d, 1.4f * d, p);

            drawHeartPath(heartX, ry, 2.8f * d);
            p.setColor(on && i == 1 ? accent : 0x88FFFFFF);
            c.drawPath(iconPath, p);
        }

        if (on) {
            // Short vertical climb from the middle comment's like button + tiny hollow burst
            float by = rows[1];
            drawHeartPath(heartX, by - 10f * d, 2.8f * d);
            p.setColor((accent & 0x00FFFFFF) | 0x88000000);
            c.drawPath(iconPath, p);
            drawHeartPath(heartX, by - 21f * d, 3.8f * d);
            p.setColor((accent & 0x00FFFFFF) | 0xCC000000);
            c.drawPath(iconPath, p);

            // Hollow liquid burst at short distance above the button
            float popY = by - 34f * d;
            drawHeartPath(heartX, popY, 5.2f * d);
            p.setColor(accent);
            c.drawPath(iconPath, p);
            p.setColor(SHEET_BG);
            c.drawCircle(heartX + 0.8f * d, popY - 0.3f * d, 2.6f * d, p);
        }
    }

    private void drawCardPostsScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        p.setColor(0xFF000000);
        c.drawRect(x, y, x + w, y + h, p);

        if (!on) {
            // Flat edge-to-edge post with no card border or blur
            float hy = y + 18f * d;
            p.setColor(0xFF64748B);
            c.drawCircle(x + 12f * d, hy, 5.5f * d, p);
            p.setColor(0xCCFFFFFF);
            r.set(x + 22f * d, hy - 2.6f * d, x + 56f * d, hy + 2.6f * d);
            c.drawRoundRect(r, 2.6f * d, 2.6f * d, p);
            drawMediaBackdrop(c, x, y + 30f * d, w, h * 0.50f, 0xFF1E3A5F, 0xFF172554, 0xFF0F172A);
            p.setColor(0x99FFFFFF);
            c.drawCircle(x + 12f * d, y + 30f * d + h * 0.50f + 12f * d, 3.8f * d, p);
            c.drawCircle(x + 26f * d, y + 30f * d + h * 0.50f + 12f * d, 3.8f * d, p);
            r.set(x + 8f * d, y + 30f * d + h * 0.50f + 22f * d, x + w - 8f * d, y + 30f * d + h * 0.50f + 26f * d);
            c.drawRoundRect(r, 2f * d, 2f * d, p);
            return;
        }

        // Inset rounded card with blurred media-matched background + hairline border
        float pad = 5.5f * d;
        float topCard = y + 8f * d;
        float cardH = h - 36f * d;
        r.set(x + pad, topCard, x + w - pad, topCard + cardH);
        p.setShader(new LinearGradient(x, topCard, x, topCard + cardH,
                new int[]{0xFF172A3E, 0xFF102033, 0xFF183149}, null, Shader.TileMode.CLAMP));
        c.drawRoundRect(r, 10f * d, 10f * d, p);
        p.setShader(null);

        // Header inside card
        float hy = topCard + 12f * d;
        p.setColor(accent);
        c.drawCircle(x + pad + 10f * d, hy, 4.8f * d, p);
        p.setColor(0xEEFFFFFF);
        r.set(x + pad + 19f * d, hy - 2.3f * d, x + pad + 52f * d, hy + 2.3f * d);
        c.drawRoundRect(r, 2.3f * d, 2.3f * d, p);

        // Rounded media inside card
        float mediaTop = topCard + 23f * d;
        float mediaH = cardH - 54f * d;
        clipRect.set(x + pad + 2f * d, mediaTop, x + w - pad - 2f * d, mediaTop + mediaH);
        clipPath.reset();
        clipPath.addRoundRect(clipRect, 6f * d, 6f * d, Path.Direction.CW);
        int save = c.save();
        c.clipPath(clipPath);
        drawMediaBackdrop(c, clipRect.left, clipRect.top, clipRect.width(), clipRect.height(),
                0xFF2563EB, 0xFF1E3A8A, 0xFF0F172A);
        c.restoreToCount(save);

        // Footer actions & wrapped caption inside card (strictly inside save icon)
        float fy = mediaTop + mediaH + 10f * d;
        p.setColor(0xDDFFFFFF);
        c.drawCircle(x + pad + 10f * d, fy, 3.2f * d, p);
        c.drawCircle(x + pad + 21f * d, fy, 3.2f * d, p);
        c.drawCircle(x + pad + 32f * d, fy, 3.2f * d, p);
        r.set(x + w - pad - 14f * d, fy - 3.6f * d, x + w - pad - 7.5f * d, fy + 3.6f * d);
        st.setColor(accent);
        st.setStrokeWidth(1.3f * d);
        c.drawRoundRect(r, 1.2f * d, 1.2f * d, st);
        p.setColor(0xBBFFFFFF);
        r.set(x + pad + 7f * d, fy + 8f * d, x + w - pad - 12f * d, fy + 11.2f * d);
        c.drawRoundRect(r, 1.6f * d, 1.6f * d, p);
        r.set(x + pad + 7f * d, fy + 14f * d, x + w * 0.56f, fy + 17.2f * d);
        c.drawRoundRect(r, 1.6f * d, 1.6f * d, p);

        // Hairline card border
        r.set(x + pad, topCard, x + w - pad, topCard + cardH);
        st.setColor(0x40FFFFFF);
        st.setStrokeWidth(1f * d);
        c.drawRoundRect(r, 10f * d, 10f * d, st);

        // External loading dot area outside card
        p.setColor(0x66FFFFFF);
        c.drawCircle(x + w * 0.5f, topCard + cardH + 14f * d, 5.5f * d, p);
        p.setColor(0xFF000000);
        c.drawCircle(x + w * 0.5f, topCard + cardH + 14f * d, 3.6f * d, p);
    }

    private void drawReelAboveCommentsScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        p.setColor(0xFF000000);
        c.drawRect(x, y, x + w, y + h, p);

        float reelH = h * 0.30f;
        float reelY = on ? y + 8f * d : y + 26f * d;
        drawMediaBackdrop(c, x + 2f * d, reelY, w - 4f * d, reelH, 0xFF1D4ED8, 0xFF312E81, 0xFF0F172A);

        // Mute button tucked on reel bottom-right corner
        p.setColor(0x99000000);
        c.drawCircle(x + w - 12f * d, reelY + reelH - 10f * d, 5.5f * d, p);
        p.setColor(0xEEFFFFFF);
        c.drawCircle(x + w - 12f * d, reelY + reelH - 10f * d, 2.2f * d, p);

        // Comment sheet: flush directly under reel when ON; noticeable black gap when OFF
        float sheetY = on ? reelY + reelH + 1f * d : reelY + reelH + 20f * d;
        if (!on) {
            // Subtle coral highlight showing the unwanted black gap
            r.set(x + 2f * d, reelY + reelH + 2f * d, x + w - 2f * d, sheetY - 2f * d);
            p.setColor(0x28F97316);
            c.drawRoundRect(r, 3f * d, 3f * d, p);
            st.setColor(WARN_CORAL);
            st.setStrokeWidth(1.1f * d);
            c.drawLine(x + w * 0.5f, reelY + reelH + 4f * d, x + w * 0.5f, sheetY - 4f * d, st);
        }

        p.setColor(SHEET_BG);
        r.set(x, sheetY, x + w, y + h);
        c.drawRoundRect(r, 12f * d, 12f * d, p);
        p.setColor(on ? accent : 0x66FFFFFF);
        r.set(x + w * 0.36f, sheetY + 5f * d, x + w * 0.64f, sheetY + 7.2f * d);
        c.drawRoundRect(r, 1.1f * d, 1.1f * d, p);

        for (int i = 0; i < 3; i++) {
            float ry = sheetY + 24f * d + i * 24f * d;
            if (ry > y + h - 8f * d) break;
            p.setColor(i == 0 ? accent : 0xFF64748B);
            c.drawCircle(x + 12f * d, ry, 5f * d, p);
            p.setColor(0xDDFFFFFF);
            r.set(x + 21f * d, ry - 3.5f * d, x + 52f * d, ry - 0.8f * d);
            c.drawRoundRect(r, 1.3f * d, 1.3f * d, p);
            p.setColor(MUTED);
            r.set(x + 21f * d, ry + 1.8f * d, x + w - 12f * d, ry + 4.4f * d);
            c.drawRoundRect(r, 1.3f * d, 1.3f * d, p);
        }
    }

    private void drawTabBarHeightScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF0E3A4A, 0xFF0F172A, 0xFF0A0C12);

        float barH = on ? 28f * d : 16f * d;
        float barY = y + h - barH - 9f * d;
        float side = 6f * d;

        r.set(x + side, barY, x + w - side, barY + barH);
        p.setColor(on ? 0x6622D3EE : 0x55FFFFFF);
        c.drawRoundRect(r, barH * 0.5f, barH * 0.5f, p);
        st.setColor(on ? accent : 0x44FFFFFF);
        st.setStrokeWidth(1.2f * d);
        c.drawRoundRect(r, barH * 0.5f, barH * 0.5f, st);

        float iconY = barY + barH * 0.5f;
        for (int i = 0; i < 5; i++) {
            float ix = x + side + ((w - 2 * side) * (i + 0.5f) / 5f);
            p.setColor(i == 0 ? (on ? 0xFFFFFFFF : 0xCCFFFFFF) : 0x88FFFFFF);
            c.drawCircle(ix, iconY, (on ? 3.8f : 2.8f) * d, p);
        }

        // Height arrow indicator above the bar
        float ax = x + w * 0.5f;
        float ayTop = barY - 26f * d;
        float ayBot = barY - 5f * d;
        st.setColor(on ? accent : MUTED);
        st.setStrokeWidth(1.4f * d);
        c.drawLine(ax, ayTop, ax, ayBot, st);
        c.drawLine(ax - 3.5f * d, ayTop + 3.5f * d, ax, ayTop, st);
        c.drawLine(ax + 3.5f * d, ayTop + 3.5f * d, ax, ayTop, st);
        c.drawLine(ax - 3.5f * d, ayBot - 3.5f * d, ax, ayBot, st);
        c.drawLine(ax + 3.5f * d, ayBot - 3.5f * d, ax, ayBot, st);

        tx.setColor(on ? accent : MUTED);
        tx.setTextAlign(Paint.Align.CENTER);
        tx.setTextSize(7.5f * d);
        c.drawText(on ? "EXTRA TALL" : "STANDARD", ax, ayTop - 6f * d, tx);
        tx.setTextAlign(Paint.Align.LEFT);
    }

    private void drawProfileCoverScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        p.setColor(0xFF0B0D12);
        c.drawRect(x, y, x + w, y + h, p);

        float coverH = h * 0.56f;
        if (on) {
            // Soft faded cover photo behind the profile header
            p.setShader(new LinearGradient(x, y, x, y + coverH,
                    new int[]{0xFF3B4D80, 0xFF283459, 0x80151B2E, 0x000B0D12},
                    new float[]{0f, 0.45f, 0.80f, 1f}, Shader.TileMode.CLAMP));
            c.drawRect(x, y, x + w, y + coverH, p);
            p.setShader(null);
            // Subtle starlight / nebula bokeh matching cover feel
            p.setColor(0x44A5B4FC);
            c.drawCircle(x + w * 0.25f, y + coverH * 0.28f, 18f * d, p);
            p.setColor(0x33F9A8D4);
            c.drawCircle(x + w * 0.72f, y + coverH * 0.22f, 22f * d, p);
        }

        // Top bar username
        p.setColor(0xEEFFFFFF);
        r.set(x + 12f * d, y + 10f * d, x + 46f * d, y + 14.5f * d);
        c.drawRoundRect(r, 2.2f * d, 2.2f * d, p);

        // Avatar
        float avY = on ? y + 48f * d : y + 36f * d;
        p.setColor(accent);
        c.drawCircle(x + 18f * d, avY, 12f * d, p);
        p.setColor(0xFF1E293B);
        c.drawCircle(x + 18f * d, avY, 10.2f * d, p);
        p.setColor(0xCCFFFFFF);
        c.drawCircle(x + 18f * d, avY - 2f * d, 3.2f * d, p);

        // Name & 1-line counts
        p.setColor(0xFFFFFFFF);
        r.set(x + 36f * d, avY - (on ? 8f : 5f) * d, x + (on ? 78f : 64f) * d, avY - (on ? 1.5f : 1f) * d);
        c.drawRoundRect(r, 2.5f * d, 2.5f * d, p);
        p.setColor(0xBBFFFFFF);
        r.set(x + 36f * d, avY + 3f * d, x + w - 14f * d, avY + 6f * d);
        c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);

        // Action buttons: rounded pills when ON, boxy when OFF
        float btnY = avY + 21f * d;
        float btnR = on ? 8f * d : 3f * d;
        float halfW = (w - 22f * d) / 2f;
        r.set(x + 8f * d, btnY, x + 8f * d + halfW, btnY + 14f * d);
        p.setColor(on ? 0xFFFFFFFF : 0x33FFFFFF);
        c.drawRoundRect(r, btnR, btnR, p);
        r.set(x + 14f * d + halfW, btnY, x + w - 8f * d, btnY + 14f * d);
        p.setColor(on ? 0x44FFFFFF : 0x22FFFFFF);
        c.drawRoundRect(r, btnR, btnR, p);

        // Grid below header
        float gy = btnY + 24f * d;
        float cw = (w - 4f * d) / 3f;
        for (int row = 0; row < 2; row++) {
            for (int col = 0; col < 3; col++) {
                float gx = x + col * (cw + 2f * d);
                float gTop = gy + row * (cw + 2f * d);
                if (gTop > y + h) break;
                p.setColor((row + col) % 2 == 0 ? 0xFF1E293B : 0xFF283548);
                c.drawRect(gx, gTop, gx + cw, gTop + cw, p);
            }
        }
    }

    private void drawFloatingProfileTabsScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        p.setColor(0xFF0B0D12);
        c.drawRect(x, y, x + w, y + h, p);

        // Scrolled photo grid behind top bar & floating pill
        float cw = (w - 4f * d) / 3f;
        for (int row = 0; row < 5; row++) {
            for (int col = 0; col < 3; col++) {
                float gx = x + col * (cw + 2f * d);
                float gTop = y + row * (cw + 2f * d);
                if (gTop > y + h) break;
                int shade = ((row * 3 + col) % 3 == 0) ? 0xFF293A5C : ((row + col) % 2 == 0 ? 0xFF1F2A3E : 0xFF332D4F);
                p.setColor(shade);
                c.drawRect(gx, gTop, gx + cw, gTop + cw, p);
            }
        }

        // Top bar backdrop
        p.setColor(on ? 0xAA0F172A : 0xFF0B0D12);
        c.drawRect(x, y, x + w, y + 24f * d, p);
        p.setColor(0xEEFFFFFF);
        r.set(x + 12f * d, y + 10f * d, x + 44f * d, y + 14.5f * d);
        c.drawRoundRect(r, 2.2f * d, 2.2f * d, p);

        if (!on) {
            // Flat docked full-width tab strip
            float ty = y + 24f * d;
            p.setColor(0xFF111319);
            c.drawRect(x, ty, x + w, ty + 20f * d, p);
            for (int i = 0; i < 4; i++) {
                float ix = x + (w * (i + 0.5f) / 4f);
                p.setColor(i == 0 ? 0xFFFFFFFF : 0x77FFFFFF);
                c.drawCircle(ix, ty + 10f * d, 3.2f * d, p);
            }
            p.setColor(0xFFFFFFFF);
            c.drawRect(x, ty + 18.5f * d, x + w / 4f, ty + 20f * d, p);
            return;
        }

        // Floating frosted glass pill following FRgram Menu theme
        float px = x + 7f * d;
        float py = y + 28f * d;
        float pw = w - 14f * d;
        float ph = 24f * d;
        r.set(px, py, px + pw, py + ph);
        p.setColor(0x88181B24);
        c.drawRoundRect(r, ph * 0.5f, ph * 0.5f, p);
        st.setColor(0x66FFFFFF);
        st.setStrokeWidth(1.1f * d);
        c.drawRoundRect(r, ph * 0.5f, ph * 0.5f, st);

        // Selected tab sliding capsule
        float sw = pw / 4f;
        r.set(px + 2.5f * d, py + 2.5f * d, px + sw - 2.5f * d, py + ph - 2.5f * d);
        p.setColor(0x44FFFFFF);
        c.drawRoundRect(r, (ph - 5f * d) * 0.5f, (ph - 5f * d) * 0.5f, p);

        for (int i = 0; i < 4; i++) {
            float ix = px + (i + 0.5f) * sw;
            p.setColor(i == 0 ? accent : 0xBBFFFFFF);
            c.drawCircle(ix, py + ph * 0.5f, 3.3f * d, p);
        }
    }

    private void drawReelsAutoClearScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF1F2A44, 0xFF141826, 0xFF0A0C12);
        // Subtle video frame subject
        p.setColor(0x28FFFFFF);
        c.drawCircle(x + w * 0.45f, y + h * 0.44f, 18f * d, p);
        p.setColor(0x38FFFFFF);
        c.drawCircle(x + w * 0.52f, y + h * 0.40f, 9f * d, p);

        if (!on) {
            // OFF: full clutter of buttons, caption, top bar & progress bar
            p.setColor(0xBBFFFFFF);
            for (int i = 0; i < 4; i++) {
                float by = y + h * (0.42f + i * 0.11f);
                c.drawCircle(x + w - 12f * d, by, 3.6f * d, p);
            }
            p.setColor(0xCCFFFFFF);
            r.set(x + 8f * d, y + h - 28f * d, x + w * 0.62f, y + h - 22f * d);
            c.drawRoundRect(r, 3f * d, 3f * d, p);
            p.setColor(0x99FFFFFF);
            r.set(x + 8f * d, y + h - 19f * d, x + w * 0.46f, y + h - 14f * d);
            c.drawRoundRect(r, 2.5f * d, 2.5f * d, p);
            p.setColor(0x55FFFFFF);
            c.drawRect(x + 6f * d, y + h - 8f * d, x + w - 6f * d, y + h - 5.5f * d, p);
            p.setColor(0xFFFFFFFF);
            c.drawRect(x + 6f * d, y + h - 8f * d, x + w * 0.55f, y + h - 5.5f * d, p);
            return;
        }

        // ON: faded clean reel with only progress line and subtle delay badge
        p.setColor(0x22FFFFFF);
        for (int i = 0; i < 4; i++) {
            float by = y + h * (0.42f + i * 0.11f);
            c.drawCircle(x + w - 12f * d, by, 3.6f * d, p);
        }
        p.setColor(0x55FFFFFF);
        c.drawRect(x + 6f * d, y + h - 8f * d, x + w - 6f * d, y + h - 5.5f * d, p);
        p.setColor(accent);
        c.drawRect(x + 6f * d, y + h - 8f * d, x + w * 0.60f, y + h - 5.5f * d, p);

        // Small frosted delay chip at top
        r.set(x + 7f * d, y + 8f * d, x + 46f * d, y + 22f * d);
        p.setColor(0x88161923);
        c.drawRoundRect(r, 7f * d, 7f * d, p);
        st.setColor(0x55FFFFFF);
        st.setStrokeWidth(0.9f * d);
        c.drawRoundRect(r, 7f * d, 7f * d, st);
        p.setColor(0xFFFFFFFF);
        c.drawCircle(x + 14.5f * d, y + 15f * d, 2.2f * d, p);
        r.set(x + 20f * d, y + 13.4f * d, x + 40f * d, y + 16.6f * d);
        c.drawRoundRect(r, 1.6f * d, 1.6f * d, p);
    }
}
