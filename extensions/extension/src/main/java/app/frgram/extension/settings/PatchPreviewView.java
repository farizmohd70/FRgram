package app.frgram.extension.settings;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

/**
 * High-craft side-by-side "Off" / "On" mini-phone vector previews
 * rendered inside each expandable patch card in FRgramSettings.
 */
final class PatchPreviewView extends View {

    private static final int PHONE_BG = 0xFF0E0F13;
    private static final int PHONE_STROKE_OFF = 0xFF2E313B;
    private static final int PHONE_STROKE_ON = 0xFF4F6BFF;
    private static final int MUTED = 0xFF8C92A4;
    private static final int DIM = 0xFF3E4250;
    private static final int SHEET_BG = 0xFF22242C;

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
                return ACCENT_PINK;
            case "story_minimal_reply":
            case "story_flyout_menu":
                return ACCENT_AMBER;
            case "glass_refresh_pill":
            case "feed_seekbar_fix":
            case "activity_bubble_size":
            case "overlay_blur_fix":
                return ACCENT_GREEN;
            case "rounded_explore_search_bar":
                return ACCENT_BLUE;
            default:
                return ACCENT_VIOLET;
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int h = Math.round(216f * d);
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        int accent = accentForKey();
        float labelH = 26f * d;
        float topY = 8f * d;
        float phoneH = h - labelH - topY - 4f * d;
        float phoneW = Math.min(w * 0.37f, phoneH * 0.52f);
        float gap = Math.min(w * 0.12f, 34f * d);
        float totalW = phoneW * 2f + gap;
        float leftX = (w - totalW) / 2f;
        float rightX = leftX + phoneW + gap;
        float cr = 15f * d;

        // Subtle ambient glow behind the "On" phone
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor((accent & 0x00FFFFFF) | 0x1E000000);
        r.set(rightX - 4f * d, topY - 4f * d, rightX + phoneW + 4f * d, topY + phoneH + 4f * d);
        c.drawRoundRect(r, cr + 4f * d, cr + 4f * d, p);

        // Soft shadow behind the "Off" phone
        p.setColor(0x28000000);
        r.set(leftX - 2f * d, topY + 2f * d, leftX + phoneW + 2f * d, topY + phoneH + 5f * d);
        c.drawRoundRect(r, cr + 2f * d, cr + 2f * d, p);

        // Render left ("Off") clipped screen
        drawClippedPhoneScreen(c, leftX, topY, phoneW, phoneH, cr, false, accent);
        // Render right ("On") clipped screen
        drawClippedPhoneScreen(c, rightX, topY, phoneW, phoneH, cr, true, accent);

        // Frame borders + Dynamic Island + status bar + home bar
        drawPhoneChrome(c, leftX, topY, phoneW, phoneH, cr, false, accent);
        drawPhoneChrome(c, rightX, topY, phoneW, phoneH, cr, true, accent);

        // Transition arrow between phones
        float midX = leftX + phoneW + gap / 2f;
        float midY = topY + phoneH / 2f;
        p.setShader(null);
        p.setColor(darkFrost ? 0x22FFFFFF : 0x18000000);
        c.drawCircle(midX, midY, 10f * d, p);
        st.setStrokeWidth(1.6f * d);
        st.setColor(accent);
        iconPath.reset();
        iconPath.moveTo(midX - 3.2f * d, midY);
        iconPath.lineTo(midX + 2.8f * d, midY);
        iconPath.moveTo(midX + 0.4f * d, midY - 2.6f * d);
        iconPath.lineTo(midX + 3.2f * d, midY);
        iconPath.lineTo(midX + 0.4f * d, midY + 2.6f * d);
        c.drawPath(iconPath, st);

        // Pill badges below phones
        boolean splitTheme = "frost_theme".equals(key);
        float badgeY = topY + phoneH + 9f * d;
        drawBadgePill(c, leftX + phoneW / 2f, badgeY, splitTheme ? "FROSTED" : "OFF",
                false, splitTheme ? ACCENT_BLUE : accent);
        drawBadgePill(c, rightX + phoneW / 2f, badgeY, splitTheme ? "SOLID" : "ON",
                true, splitTheme ? ACCENT_VIOLET : accent);
    }

    private void drawBadgePill(Canvas c, float cx, float topY, String label, boolean active, int accent) {
        tx.setTextSize(9.5f * d);
        tx.setTextAlign(Paint.Align.CENTER);
        float tw = tx.measureText(label);
        float pw = Math.max(36f * d, tw + 16f * d);
        float ph = 17f * d;

        r.set(cx - pw / 2f, topY, cx + pw / 2f, topY + ph);
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(active ? ((accent & 0x00FFFFFF) | 0x2E000000) : (darkFrost ? 0x1AFFFFFF : 0x12000000));
        c.drawRoundRect(r, ph / 2f, ph / 2f, p);

        st.setStrokeWidth(0.9f * d);
        st.setColor(active ? ((accent & 0x00FFFFFF) | 0x99000000) : (darkFrost ? 0x28FFFFFF : 0x22000000));
        c.drawRoundRect(r, ph / 2f, ph / 2f, st);

        Paint.FontMetrics fm = tx.getFontMetrics();
        float baseline = r.centerY() - (fm.ascent + fm.descent) / 2f;
        tx.setColor(active ? (darkFrost ? 0xFFFFFFFF : accent) : (darkFrost ? 0xFFA1A1AA : 0xFF6B7280));
        c.drawText(label, cx, baseline, tx);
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
        // Subtle inner top gloss
        r.set(x + 1f * d, y + 1f * d, x + w - 1f * d, y + 26f * d);
        p.setShader(new LinearGradient(x, y, x, y + 26f * d, 0x16FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        c.drawRoundRect(r, cr - 1f * d, cr - 1f * d, p);
        p.setShader(null);

        // Phone bezel stroke
        st.setStrokeWidth(on ? 1.7f * d : 1.3f * d);
        st.setColor(on ? ((accent & 0x00FFFFFF) | 0xAA000000) : PHONE_STROKE_OFF);
        r.set(x, y, x + w, y + h);
        c.drawRoundRect(r, cr, cr, st);

        // Dynamic Island pill
        p.setColor(0xFF000000);
        float iw = w * 0.28f;
        float ih = 5.2f * d;
        r.set(x + (w - iw) / 2f, y + 5.2f * d, x + (w + iw) / 2f, y + 5.2f * d + ih);
        c.drawRoundRect(r, ih / 2f, ih / 2f, p);

        // Tiny status bar time & battery
        p.setColor(0x99FFFFFF);
        r.set(x + 9f * d, y + 6.6f * d, x + 19f * d, y + 8.6f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);
        r.set(x + w - 17f * d, y + 6.4f * d, x + w - 9f * d, y + 9f * d);
        c.drawRoundRect(r, 1.2f * d, 1.2f * d, p);

        // Gesture home bar
        p.setColor(0x55FFFFFF);
        r.set(x + w * 0.34f, y + h - 5.2f * d, x + w * 0.66f, y + h - 3.6f * d);
        c.drawRoundRect(r, 0.8f * d, 0.8f * d, p);
    }

    private void drawMediaBackdrop(Canvas c, float x, float y, float w, float h, int c1, int c2, int c3) {
        p.setStyle(Paint.Style.FILL);
        p.setShader(new LinearGradient(x, y, x + w, y + h,
                new int[]{c1, c2, c3}, new float[]{0f, 0.55f, 1f}, Shader.TileMode.CLAMP));
        c.drawRect(x, y, x + w, y + h, p);
        p.setShader(null);

        // Subtle bokeh highlights
        p.setColor(0x16FFFFFF);
        c.drawCircle(x + w * 0.72f, y + h * 0.28f, w * 0.26f, p);
        p.setColor(0x10FFFFFF);
        c.drawCircle(x + w * 0.25f, y + h * 0.52f, w * 0.32f, p);

        // Bottom readability vignette
        p.setShader(new LinearGradient(x, y + h * 0.55f, x, y + h, 0x00000000, 0xAA000000, Shader.TileMode.CLAMP));
        c.drawRect(x, y + h * 0.55f, x + w, y + h, p);
        p.setShader(null);
    }

    private void drawMiniNavBar(Canvas c, float x, float y, float w, float h, int activeIdx, int accent) {
        float ny = y + h - 20f * d;
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xE80A0B0E);
        c.drawRect(x, ny, x + w, y + h, p);

        p.setColor(0x22FFFFFF);
        c.drawRect(x, ny, x + w, ny + 0.7f * d, p);

        float cy = ny + 7.2f * d;
        for (int i = 0; i < 5; i++) {
            float cx = x + w * (0.13f + i * 0.185f);
            boolean act = i == activeIdx;
            p.setColor(act ? accent : 0x889CA3AF);
            st.setColor(act ? accent : 0x889CA3AF);
            st.setStrokeWidth(1.1f * d);
            if (i == 0) {
                // Home glyph
                iconPath.reset();
                iconPath.moveTo(cx - 2.6f * d, cy + 2.2f * d);
                iconPath.lineTo(cx - 2.6f * d, cy - 0.2f * d);
                iconPath.lineTo(cx, cy - 2.6f * d);
                iconPath.lineTo(cx + 2.6f * d, cy - 0.2f * d);
                iconPath.lineTo(cx + 2.6f * d, cy + 2.2f * d);
                iconPath.close();
                c.drawPath(iconPath, act ? p : st);
            } else if (i == 1) {
                // Search glyph
                c.drawCircle(cx - 0.4f * d, cy - 0.4f * d, 2f * d, st);
                c.drawLine(cx + 1.1f * d, cy + 1.1f * d, cx + 2.7f * d, cy + 2.7f * d, st);
            } else if (i == 2) {
                // Reels rounded box + play triangle
                r.set(cx - 2.4f * d, cy - 2.3f * d, cx + 2.4f * d, cy + 2.3f * d);
                c.drawRoundRect(r, 1f * d, 1f * d, st);
                iconPath.reset();
                iconPath.moveTo(cx - 0.7f * d, cy - 1.1f * d);
                iconPath.lineTo(cx + 1.2f * d, cy);
                iconPath.lineTo(cx - 0.7f * d, cy + 1.1f * d);
                iconPath.close();
                c.drawPath(iconPath, p);
            } else if (i == 3) {
                // Send/DM glyph
                iconPath.reset();
                iconPath.moveTo(cx - 2.4f * d, cy + 0.4f * d);
                iconPath.lineTo(cx + 2.4f * d, cy - 2f * d);
                iconPath.lineTo(cx + 0.4f * d, cy + 2.4f * d);
                iconPath.lineTo(cx - 0.3f * d, cy + 0.4f * d);
                iconPath.close();
                c.drawPath(iconPath, st);
            } else {
                // Profile avatar dot
                c.drawCircle(cx, cy, 2.5f * d, act ? p : st);
            }
        }
    }

    private void drawGlassPanel(Canvas c, float left, float top, float pw, float ph, float cr, boolean frosted) {
        r.set(left, top, left + pw, top + ph);
        p.setStyle(Paint.Style.FILL);
        if (frosted) {
            p.setShader(new LinearGradient(left, top, left, top + ph,
                    0xD62B3444, 0xCC1C222D, Shader.TileMode.CLAMP));
        } else {
            p.setShader(null);
            p.setColor(0xF50B0B0E);
        }
        c.drawRoundRect(r, cr, cr, p);
        p.setShader(null);

        // Specular rim stroke
        st.setStrokeWidth(frosted ? 1.1f * d : 1f * d);
        st.setColor(frosted ? 0x66FFFFFF : 0xFF333640);
        c.drawRoundRect(r, cr, cr, st);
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
            case "post_flyout_menu":
                drawPostFlyoutScreen(c, x, y, w, h, on, accent);
                break;
            case "profile_follow_flyout_menu":
                drawProfileFollowScreen(c, x, y, w, h, on, accent);
                break;
            case "profile_menu_cleanup":
                drawProfileCleanupScreen(c, x, y, w, h, on, accent);
                break;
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
            case "frost_theme":
                drawFrostThemeScreen(c, x, y, w, h, on);
                break;
            default:
                drawMediaBackdrop(c, x, y, w, h, 0xFF1F2433, 0xFF141722, 0xFF0E0F13);
                break;
        }
    }

    private void drawReelsRowScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF341838, 0xFF1A1935, 0xFF0F1018);
        drawMiniNavBar(c, x, y, w, h, 2, accent);
        float bottom = y + h - 22f * d;

        // Right-side Reels icons column above
        for (int i = 0; i < 3; i++) {
            float cy = bottom - 68f * d + i * 13.5f * d;
            p.setColor(0xBBFFFFFF);
            c.drawCircle(x + w - 10f * d, cy, 2.7f * d, p);
        }

        // Author avatar with IG ring + @username
        float authorY = bottom - 13f * d;
        p.setColor(accent);
        c.drawCircle(x + 11.5f * d, authorY, 4.8f * d, p);
        p.setColor(0xFFE2E8F0);
        c.drawCircle(x + 11.5f * d, authorY, 3.6f * d, p);
        r.set(x + 19f * d, authorY - 2f * d, x + 41f * d, authorY + 1.5f * d);
        c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);

        // Seekbar track + progress
        p.setColor(0x44FFFFFF);
        r.set(x + 6f * d, bottom - 3.2f * d, x + w - 6f * d, bottom - 1.2f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);
        p.setColor(0xFFFFFFFF);
        r.set(x + 6f * d, bottom - 3.2f * d, x + w * 0.56f, bottom - 1.2f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);

        // Subtle horizontal alignment guide when ON
        if (on) {
            st.setStrokeWidth(0.7f * d);
            st.setColor((accent & 0x00FFFFFF) | 0x66000000);
            c.drawLine(x + 19f * d, authorY, x + w - 5f * d, authorY, st);
        }

        // Button row: Off floats too high with missing 3-dots; On aligns cleanly on author midline
        float rowY = on ? authorY : (bottom - 31f * d);
        for (int i = 0; i < 4; i++) {
            float cx = x + w - 41f * d + i * 9f * d;
            p.setColor(on ? 0xDD1A222E : 0x66FFFFFF);
            c.drawCircle(cx, rowY, 3.3f * d, p);
            p.setColor(on ? accent : 0xCCFFFFFF);
            c.drawCircle(cx, rowY, 1.7f * d, p);
        }
        if (on) {
            // Visible three-dot menu icon
            float mx = x + w - 6.5f * d;
            p.setColor(0xFFFFFFFF);
            c.drawCircle(mx, rowY - 2.6f * d, 1f * d, p);
            c.drawCircle(mx, rowY, 1f * d, p);
            c.drawCircle(mx, rowY + 2.6f * d, 1f * d, p);
        }
    }

    private void drawLongPressScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF28193A, 0xFF15192B, 0xFF0C0E14);
        // Subtle scrim
        p.setColor(0x55000000);
        c.drawRect(x, y, x + w, y + h, p);
        drawMiniNavBar(c, x, y, w, h, 2, accent);

        float centerX = x + w * 0.5f;
        float archCenterY = y + h * 0.56f;
        float radius = 26f * d;

        if (!on) {
            // Harsh center mute/pause flash on release
            p.setColor(0x55FFFFFF);
            c.drawCircle(centerX, archCenterY + 10f * d, 8.5f * d, p);
            p.setColor(0xFFFFFFFF);
            c.drawRect(centerX - 2.6f * d, archCenterY + 6.5f * d, centerX - 0.8f * d, archCenterY + 13.5f * d, p);
            c.drawRect(centerX + 0.8f * d, archCenterY + 6.5f * d, centerX + 2.6f * d, archCenterY + 13.5f * d, p);
        }

        double[] anglesDeg = {-52.0, -17.0, 17.0, 52.0};
        float topY = archCenterY;
        for (int i = 0; i < 4; i++) {
            double rad = Math.toRadians(anglesDeg[i]);
            float cx = centerX + (float) (Math.sin(rad) * radius);
            float cy = archCenterY - (float) (Math.cos(rad) * radius);
            if (cy < topY) topY = cy;
            boolean hi = on && i == 1;
            float radDisc = hi ? 7.8f * d : 5.8f * d;

            if (hi) {
                p.setColor((accent & 0x00FFFFFF) | 0x44000000);
                c.drawCircle(cx, cy, radDisc + 3f * d, p);
            }
            p.setColor(hi ? accent : 0xD0252C38);
            c.drawCircle(cx, cy, radDisc, p);
            st.setStrokeWidth(0.9f * d);
            st.setColor(hi ? 0xFFFFFFFF : 0x55FFFFFF);
            c.drawCircle(cx, cy, radDisc, st);

            // Inner dot/icon glyph
            p.setColor(0xFFFFFFFF);
            c.drawCircle(cx, cy, hi ? 2.6f * d : 1.8f * d, p);

            if (!on) {
                // Cluttered per-button labels under each disc
                p.setColor(0xAAFFFFFF);
                r.set(cx - 5.5f * d, cy + 8f * d, cx + 5.5f * d, cy + 10.2f * d);
                c.drawRoundRect(r, 1f * d, 1f * d, p);
            }
        }

        if (on) {
            // Single sleek frosted label pill centered above the arch
            drawGlassPanel(c, centerX - 22f * d, topY - 22f * d, 44f * d, 11.5f * d, 5.75f * d, true);
            p.setColor(0xFFFFFFFF);
            r.set(centerX - 14f * d, topY - 17.5f * d, centerX + 14f * d, topY - 15f * d);
            c.drawRoundRect(r, 1.2f * d, 1.2f * d, p);

            // Finger drag indicator circle
            st.setStrokeWidth(1.2f * d);
            st.setColor(0x88FFFFFF);
            c.drawCircle(centerX - 8f * d, archCenterY + 6f * d, 4.5f * d, st);
        }
    }

    private void drawFullscreenExitScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF1F2B44, 0xFF121828, 0xFF0A0C12);
        float seekY = y + h - 16f * d;

        // Seekbar + white progress + thumb
        p.setColor(0x44FFFFFF);
        r.set(x + 7f * d, seekY, x + w - 7f * d, seekY + 2.4f * d);
        c.drawRoundRect(r, 1.2f * d, 1.2f * d, p);
        p.setColor(0xFFFFFFFF);
        r.set(x + 7f * d, seekY, x + w * 0.56f, seekY + 2.4f * d);
        c.drawRoundRect(r, 1.2f * d, 1.2f * d, p);
        c.drawCircle(x + w * 0.56f, seekY + 1.2f * d, 3f * d, p);

        // Duration label bar (0:02 / 0:19)
        p.setColor(0xCCFFFFFF);
        r.set(x + w - 31f * d, seekY - 7f * d, x + w - 7f * d, seekY - 3.6f * d);
        c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);

        // Exit button: Off collides with seekbar/duration; On sits cleanly above
        float bx = x + w - 15f * d;
        float by = on ? (seekY - 20f * d) : (seekY - 2f * d);
        p.setColor(on ? accent : WARN_CORAL);
        c.drawCircle(bx, by, 7f * d, p);
        st.setStrokeWidth(1.3f * d);
        st.setColor(0xFFFFFFFF);
        // Tiny compress arrows inside circle
        c.drawLine(bx - 2.6f * d, by - 2.6f * d, bx - 0.8f * d, by - 0.8f * d, st);
        c.drawLine(bx + 2.6f * d, by + 2.6f * d, bx + 0.8f * d, by + 0.8f * d, st);

        if (!on) {
            // Overlap warning ring
            st.setStrokeWidth(1f * d);
            st.setColor(0xAAFF4D4F);
            c.drawCircle(bx, by, 9.5f * d, st);
        }
    }

    private void drawSpeedHintScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF2B2242, 0xFF17182B, 0xFF0A0C12);
        float seekY = y + h - 16f * d;

        // Seekbar + progress + thumb
        p.setColor(0x44FFFFFF);
        r.set(x + 7f * d, seekY, x + w - 7f * d, seekY + 2.4f * d);
        c.drawRoundRect(r, 1.2f * d, 1.2f * d, p);
        p.setColor(0xFFFFFFFF);
        r.set(x + 7f * d, seekY, x + w * 0.44f, seekY + 2.4f * d);
        c.drawRoundRect(r, 1.2f * d, 1.2f * d, p);
        c.drawCircle(x + w * 0.44f, seekY + 1.2f * d, 3f * d, p);

        // Duration bar
        p.setColor(0xCCFFFFFF);
        r.set(x + w - 27f * d, seekY - 7f * d, x + w - 7f * d, seekY - 3.6f * d);
        c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);

        // 2x speed hint pill
        float pw = w * 0.62f;
        float ph = 11.5f * d;
        float px = x + (w - pw) / 2f;
        float py = on ? (seekY - 24f * d) : (seekY - 5.5f * d);
        drawGlassPanel(c, px, py, pw, ph, ph / 2f, true);
        p.setColor(on ? accent : WARN_CORAL);
        c.drawCircle(px + 6.5f * d, py + ph / 2f, 2.3f * d, p);
        p.setColor(0xFFFFFFFF);
        r.set(px + 12f * d, py + ph / 2f - 1.4f * d, px + pw - 7f * d, py + ph / 2f + 1.4f * d);
        c.drawRoundRect(r, 1.2f * d, 1.2f * d, p);
    }

    private void drawStoryReplyScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        // Warm sunset Story backdrop
        drawMediaBackdrop(c, x, y, w, h, 0xFF7C3A28, 0xFF4C224A, 0xFF1A1626);

        // Segmented story progress bars
        p.setColor(0x55FFFFFF);
        r.set(x + 6f * d, y + 14.5f * d, x + w * 0.48f, y + 16.3f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);
        r.set(x + w * 0.51f, y + 14.5f * d, x + w - 6f * d, y + 16.3f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);
        p.setColor(0xFFFFFFFF);
        r.set(x + 6f * d, y + 14.5f * d, x + w * 0.34f, y + 16.3f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);

        // Story header avatar + name
        p.setColor(0xEEFFFFFF);
        c.drawCircle(x + 12f * d, y + 25f * d, 4.2f * d, p);
        r.set(x + 19f * d, y + 23.4f * d, x + 43f * d, y + 26.6f * d);
        c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);

        float by = y + h - 19f * d;
        if (!on) {
            // Clunky outlined pill box
            st.setStrokeWidth(1.2f * d);
            st.setColor(0xAAFFFFFF);
            r.set(x + 6f * d, by - 7f * d, x + w - 28f * d, by + 7f * d);
            c.drawRoundRect(r, 7f * d, 7f * d, st);
            p.setColor(0xAAFFFFFF);
            r.set(x + 12f * d, by - 1.5f * d, x + 36f * d, by + 1.5f * d);
            c.drawRoundRect(r, 1f * d, 1f * d, p);
        } else {
            // Minimal square message bubble icon + larger muted text
            st.setStrokeWidth(1.3f * d);
            st.setColor(0xFFFFFFFF);
            r.set(x + 7f * d, by - 5.2f * d, x + 17.4f * d, by + 5.2f * d);
            c.drawRoundRect(r, 2.8f * d, 2.8f * d, st);
            p.setColor(0x99FFFFFF);
            r.set(x + 21.5f * d, by - 2.2f * d, x + 52f * d, by + 2.2f * d);
            c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);
        }

        // Heart + Share icons on midline
        p.setColor(accent);
        c.drawCircle(x + w - 20f * d, by, 3.2f * d, p);
        st.setStrokeWidth(1.2f * d);
        st.setColor(0xFFFFFFFF);
        c.drawCircle(x + w - 10f * d, by, 3f * d, st);
    }

    private void drawStoryFlyoutScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF6B3242, 0xFF332145, 0xFF141522);
        // Header
        p.setColor(0xEEFFFFFF);
        c.drawCircle(x + 11f * d, y + 20f * d, 4f * d, p);
        r.set(x + 18f * d, y + 18.5f * d, x + 40f * d, y + 21.5f * d);
        c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);
        p.setColor(on ? accent : 0xCCFFFFFF);
        c.drawCircle(x + w - 10f * d, y + 20f * d, 2.4f * d, p);

        if (!on) {
            drawBottomSheetSkeleton(c, x, y, w, h, 4);
        } else {
            drawFlyoutSkeleton(c, x + w - 54f * d, y + 27f * d, 47f * d, 56f * d, 4, accent);
        }
    }

    private void drawPostFlyoutScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF15171E, 0xFF111218, 0xFF0C0D12);
        drawMiniNavBar(c, x, y, w, h, 0, accent);

        // Post header
        p.setColor(0xEEFFFFFF);
        c.drawCircle(x + 11.5f * d, y + 21f * d, 4f * d, p);
        r.set(x + 18.5f * d, y + 19.5f * d, x + 43f * d, y + 22.5f * d);
        c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);
        p.setColor(on ? accent : 0xCCFFFFFF);
        c.drawCircle(x + w - 10f * d, y + 21f * d, 2.4f * d, p);

        // Colorful mini photo card
        p.setShader(new LinearGradient(x + 5f * d, y + 29f * d, x + w - 5f * d, y + 88f * d,
                0xFF4F46E5, 0xFFEC4899, Shader.TileMode.CLAMP));
        r.set(x + 5f * d, y + 29f * d, x + w - 5f * d, y + 88f * d);
        c.drawRoundRect(r, 5f * d, 5f * d, p);
        p.setShader(null);

        // Action row below photo
        p.setColor(0xBBFFFFFF);
        c.drawCircle(x + 11f * d, y + 96f * d, 2.3f * d, p);
        c.drawCircle(x + 19f * d, y + 96f * d, 2.3f * d, p);
        c.drawCircle(x + 27f * d, y + 96f * d, 2.3f * d, p);
        c.drawCircle(x + w - 11f * d, y + 96f * d, 2.3f * d, p);

        if (!on) {
            drawBottomSheetSkeleton(c, x, y, w, h, 4);
        } else {
            drawFlyoutSkeleton(c, x + w - 54f * d, y + 27f * d, 47f * d, 56f * d, 4, accent);
        }
    }

    private void drawProfileFollowScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF14151C, 0xFF101118, 0xFF0C0D12);
        drawMiniNavBar(c, x, y, w, h, 4, accent);

        // Avatar with gradient ring
        p.setColor(accent);
        c.drawCircle(x + 16f * d, y + 27f * d, 9.5f * d, p);
        p.setColor(0xFFD1D5DB);
        c.drawCircle(x + 16f * d, y + 27f * d, 7.6f * d, p);

        // Stats bars
        for (int i = 0; i < 3; i++) {
            float sx = x + 31f * d + i * 16.5f * d;
            p.setColor(0xEEFFFFFF);
            r.set(sx, y + 22.5f * d, sx + 11f * d, y + 25.5f * d);
            c.drawRoundRect(r, 1.2f * d, 1.2f * d, p);
            p.setColor(MUTED);
            r.set(sx, y + 28f * d, sx + 12f * d, y + 30.2f * d);
            c.drawRoundRect(r, 1f * d, 1f * d, p);
        }

        // Following + Message buttons
        float btnL = x + 7f * d;
        float btnW = (w - 18f * d) * 0.5f;
        p.setColor(on ? ((accent & 0x00FFFFFF) | 0x44000000) : DIM);
        r.set(btnL, y + 41f * d, btnL + btnW, y + 52f * d);
        c.drawRoundRect(r, 4f * d, 4f * d, p);
        p.setColor(DIM);
        r.set(btnL + btnW + 4f * d, y + 41f * d, x + w - 7f * d, y + 52f * d);
        c.drawRoundRect(r, 4f * d, 4f * d, p);

        if (!on) {
            drawBottomSheetSkeleton(c, x, y, w, h, 4);
        } else {
            drawFlyoutSkeleton(c, btnL, y + 55f * d, btnW + 8f * d, 52f * d, 4, accent);
        }
    }

    private void drawProfileCleanupScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF14151C, 0xFF101118, 0xFF0C0D12);
        drawMiniNavBar(c, x, y, w, h, 4, accent);

        // Header dots
        p.setColor(accent);
        c.drawCircle(x + w - 20f * d, y + 18f * d, 2.5f * d, p);
        p.setColor(0xEEFFFFFF);
        c.drawCircle(x + w - 11f * d, y + 18f * d, 2.5f * d, p);

        float ml = x + w - 56f * d;
        float mw = 49f * d;
        float mh = on ? 46f * d : 88f * d;
        drawFlyoutSkeleton(c, ml, y + 25f * d, mw, mh, 3, accent);

        if (!on) {
            // Extra duplicate rows highlighted at bottom in coral
            p.setColor(WARN_CORAL);
            for (int i = 0; i < 3; i++) {
                float ry = y + 66f * d + i * 12f * d;
                r.set(ml + 7f * d, ry, ml + mw - 10f * d, ry + 4f * d);
                c.drawRoundRect(r, 2f * d, 2f * d, p);
            }
        }
    }

    private void drawRefreshPillScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF142228, 0xFF121822, 0xFF0C0E14);
        // Mini post card behind
        p.setColor(0x18FFFFFF);
        r.set(x + 7f * d, y + 22f * d, x + w - 7f * d, y + 84f * d);
        c.drawRoundRect(r, 6f * d, 6f * d, p);
        drawMiniNavBar(c, x, y, w, h, 0, accent);

        if (!on) {
            // Dimmed overlay + clunky centered popup
            p.setColor(0x66000000);
            c.drawRect(x, y, x + w, y + h, p);
            r.set(x + 11f * d, y + h * 0.36f, x + w - 11f * d, y + h * 0.57f);
            p.setColor(SHEET_BG);
            c.drawRoundRect(r, 9f * d, 9f * d, p);
            p.setColor(0xDDFFFFFF);
            r.set(x + 18f * d, y + h * 0.41f, x + w - 22f * d, y + h * 0.44f);
            c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);
            p.setColor(WARN_CORAL);
            r.set(x + w - 35f * d, y + h * 0.49f, x + w - 17f * d, y + h * 0.54f);
            c.drawRoundRect(r, 3f * d, 3f * d, p);
        } else {
            // Sleek floating frosted glass pill right above nav bar
            float py = y + h - 41f * d;
            float ph = 16.5f * d;
            drawGlassPanel(c, x + 6f * d, py, w - 12f * d, ph, ph / 2f, true);
            p.setColor(0xFFF1F5F9);
            r.set(x + 12f * d, py + ph / 2f - 1.8f * d, x + w - 42f * d, py + ph / 2f + 1.8f * d);
            c.drawRoundRect(r, 1.8f * d, 1.8f * d, p);

            // Close circle button
            p.setColor(0x33FFFFFF);
            c.drawCircle(x + w - 32f * d, py + ph / 2f, 4.4f * d, p);

            // Checkmark pill button
            p.setColor(accent);
            r.set(x + w - 25f * d, py + 3.2f * d, x + w - 9.5f * d, py + ph - 3.2f * d);
            c.drawRoundRect(r, 5f * d, 5f * d, p);
            st.setStrokeWidth(1.2f * d);
            st.setColor(0xFFFFFFFF);
            iconPath.reset();
            iconPath.moveTo(x + w - 20f * d, py + ph / 2f);
            iconPath.lineTo(x + w - 17.5f * d, py + ph / 2f + 2.2f * d);
            iconPath.lineTo(x + w - 13.5f * d, py + ph / 2f - 2.2f * d);
            c.drawPath(iconPath, st);
        }
    }

    private void drawFeedSeekbarFixScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF1D2E28, 0xFF141D28, 0xFF0C0E14);
        drawMiniNavBar(c, x, y, w, h, 0, accent);
        float bottom = y + h - 23f * d;

        // Seekbar track + played fill
        p.setColor(0x44FFFFFF);
        r.set(x + 6f * d, bottom - 3.4f * d, x + w - 6f * d, bottom - 1.2f * d);
        c.drawRoundRect(r, 1.1f * d, 1.1f * d, p);
        p.setColor(0xFFFFFFFF);
        r.set(x + 6f * d, bottom - 3.4f * d, x + w * 0.58f, bottom - 1.2f * d);
        c.drawRoundRect(r, 1.1f * d, 1.1f * d, p);

        // Tag (left) + Mute (right) buttons
        p.setColor(0xCC242832);
        c.drawCircle(x + 13f * d, bottom - 13f * d, 5f * d, p);
        c.drawCircle(x + w - 13f * d, bottom - 13f * d, 5f * d, p);
        p.setColor(0xFFFFFFFF);
        c.drawCircle(x + 13f * d, bottom - 13f * d, 1.6f * d, p);
        c.drawCircle(x + w - 13f * d, bottom - 13f * d, 1.6f * d, p);

        if (!on) {
            // Overlapping bubble + oversized misaligned seekbar toggle
            p.setColor(0xBB8B5CF6);
            c.drawCircle(x + 16f * d, bottom - 15f * d, 7.2f * d, p);
            p.setColor(WARN_CORAL);
            c.drawCircle(x + 30f * d, bottom - 13f * d, 6.2f * d, p);
        } else {
            // Matched size seekbar toggle beside tag + bubble lifted cleanly above
            p.setColor(accent);
            c.drawCircle(x + 26f * d, bottom - 13f * d, 5f * d, p);
            p.setColor(0xFFFFFFFF);
            c.drawCircle(x + 26f * d, bottom - 13f * d, 1.7f * d, p);

            p.setColor(ACCENT_VIOLET);
            c.drawCircle(x + 13f * d, bottom - 28f * d, 6.8f * d, p);
            st.setStrokeWidth(1.1f * d);
            st.setColor(0xFFFFFFFF);
            c.drawCircle(x + 13f * d, bottom - 28f * d, 6.8f * d, st);
        }
    }

    private void drawExploreSearchBarScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF10131C, 0xFF0E1118, 0xFF0A0C12);
        drawMiniNavBar(c, x, y, w, h, 1, accent);

        // Search bar at top
        float sy = y + 17f * d;
        float sh = on ? 15f * d : 10.5f * d;
        float sr = on ? (sh / 2f) : 3f * d;
        float barRight = x + w - 21f * d;

        r.set(x + 6f * d, sy, barRight, sy + sh);
        p.setColor(on ? 0xFF232734 : 0xFF1E212B);
        c.drawRoundRect(r, sr, sr, p);
        if (on) {
            st.setStrokeWidth(0.9f * d);
            st.setColor((accent & 0x00FFFFFF) | 0x66000000);
            c.drawRoundRect(r, sr, sr, st);
        }
        // Magnifying glass + placeholder text
        float midY = sy + sh / 2f;
        st.setStrokeWidth(1.1f * d);
        st.setColor(on ? accent : MUTED);
        c.drawCircle(x + 13f * d, midY - 0.5f * d, 2.2f * d, st);
        c.drawLine(x + 14.7f * d, midY + 1.2f * d, x + 16.4f * d, midY + 2.9f * d, st);
        p.setColor(on ? 0xCCFFFFFF : MUTED);
        r.set(x + 20f * d, midY - 1.4f * d, x + 46f * d, midY + 1.4f * d);
        c.drawRoundRect(r, 1.2f * d, 1.2f * d, p);

        // Right bookmark/save icon: stray pill outline when Off, clean when On
        float bx = x + w - 12f * d;
        if (!on) {
            p.setColor(0x44F97316);
            c.drawCircle(bx, midY, 5.5f * d, p);
            st.setStrokeWidth(0.9f * d);
            st.setColor(WARN_CORAL);
            c.drawCircle(bx, midY, 5.5f * d, st);
        }
        p.setColor(0xEEFFFFFF);
        r.set(bx - 2.3f * d, midY - 3f * d, bx + 2.3f * d, midY + 3f * d);
        c.drawRoundRect(r, 0.8f * d, 0.8f * d, p);

        // 3-column Explore photo grid
        int[] tiles = {0xFF3B82F6, 0xFFEC4899, 0xFF8B5CF6, 0xFF10B981, 0xFFF59E0B, 0xFF6366F1,
                0xFF06B6D4, 0xFFF43F5E, 0xFF14B8A6};
        float gy = sy + sh + 7f * d;
        float gap = 2f * d;
        float tw = (w - 12f * d - gap * 2f) / 3f;
        float th = 26f * d;
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 3; col++) {
                float tx = x + 6f * d + col * (tw + gap);
                float ty = gy + row * (th + gap);
                p.setColor((tiles[(row * 3 + col) % tiles.length] & 0x00FFFFFF) | 0x55000000);
                r.set(tx, ty, tx + tw, ty + th);
                c.drawRoundRect(r, 2.5f * d, 2.5f * d, p);
            }
        }
    }

    private void drawFrostThemeScreen(Canvas c, float x, float y, float w, float h, boolean solid) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF3B245C, 0xFF1E3A5F, 0xFF0E1118);
        drawMiniNavBar(c, x, y, w, h, 0, solid ? ACCENT_VIOLET : ACCENT_BLUE);

        float ml = x + 9f * d;
        float mw = w - 18f * d;
        float mt = y + 32f * d;
        float mh = 72f * d;
        drawGlassPanel(c, ml, mt, mw, mh, 10f * d, !solid);

        for (int i = 0; i < 4; i++) {
            float ry = mt + 13f * d + i * 14f * d;
            p.setColor(solid ? ACCENT_VIOLET : ACCENT_BLUE);
            c.drawCircle(ml + 10f * d, ry + 2f * d, 2.4f * d, p);
            p.setColor(0xF1F5F9 | 0xFF000000);
            r.set(ml + 16f * d, ry, ml + mw - 12f * d, ry + 3.8f * d);
            c.drawRoundRect(r, 1.8f * d, 1.8f * d, p);
        }
    }

    private void drawBottomSheetSkeleton(Canvas c, float x, float y, float w, float h, int rows) {
        float sy = y + h * 0.44f;
        p.setShader(null);
        p.setStyle(Paint.Style.FILL);
        p.setColor(SHEET_BG);
        r.set(x, sy, x + w, y + h);
        c.drawRoundRect(r, 12f * d, 12f * d, p);

        // Handle bar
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
        drawGlassPanel(c, fl, ft, fw, fh, 8f * d, true);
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
                c.drawRect(fl + 5f * d, ry + 7f * d, fl + fw - 5f * d, ry + 7.8f * d, p);
            }
        }
    }

    private void drawActivityBubbleSizeScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF1F2D3A, 0xFF17222E, 0xFF0C1016);
        drawMiniNavBar(c, x, y, w, h, 0, accent);
        float bottom = y + h - 24f * d;

        // Subtle post action bar hint
        p.setColor(0x33FFFFFF);
        r.set(x + 7f * d, bottom - 3.5f * d, x + w - 7f * d, bottom - 1.5f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);

        // Tag & mute corner circles
        p.setColor(0xAA242A34);
        c.drawCircle(x + 12.5f * d, bottom - 12f * d, 4.4f * d, p);
        c.drawCircle(x + w - 12.5f * d, bottom - 12f * d, 4.4f * d, p);

        // Activity bubble (avatar + tiny heart/repost badge) anchored bottom-left above tag button
        float br = on ? 6.6f * d : 10.2f * d;
        float bx = x + 9f * d + br;
        float by = bottom - 22f * d - br;

        // Bubble ring & avatar
        p.setColor(on ? accent : ACCENT_VIOLET);
        c.drawCircle(bx, by, br, p);
        p.setColor(0xFFE5E7EB);
        c.drawCircle(bx, by, br * 0.72f, p);

        // Heart/repost badge corner dot
        float badgeR = br * 0.40f;
        p.setColor(ACCENT_PINK);
        c.drawCircle(bx + br * 0.68f, by + br * 0.64f, badgeR, p);
        st.setStrokeWidth(0.9f * d);
        st.setColor(0xFF0E1118);
        c.drawCircle(bx + br * 0.68f, by + br * 0.64f, badgeR, st);

        // Subtle scale indicator pill on ON screen
        if (on) {
            drawGlassPanel(c, x + w - 34f * d, by - 6f * d, 27f * d, 11f * d, 5.5f * d, true);
            p.setColor(accent);
            r.set(x + w - 28f * d, by - 1.5f * d, x + w - 13f * d, by + 1.5f * d);
            c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);
        }
    }

    private void drawIosLikeAnimationScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF2B182E, 0xFF1A1526, 0xFF0C0E14);
        drawMiniNavBar(c, x, y, w, h, 0, accent);

        // Post photo frame
        p.setShader(new LinearGradient(x + 6f * d, y + 26f * d, x + w - 6f * d, y + h - 34f * d,
                0xFF282038, 0xFF191D2C, Shader.TileMode.CLAMP));
        r.set(x + 6f * d, y + 26f * d, x + w - 6f * d, y + h - 34f * d);
        c.drawRoundRect(r, 8f * d, 8f * d, p);
        p.setShader(null);

        float cx = on ? (x + w * 0.56f) : (x + w * 0.50f);
        float cy = on ? (y + h * 0.42f) : (y + h * 0.48f);
        float s = (on ? 17f : 14f) * d;

        if (on) {
            // Soft pink halo + subtle upward motion trail
            p.setColor(0x28FF2E63);
            c.drawCircle(cx, cy, s * 1.45f, p);
            st.setStrokeWidth(1.1f * d);
            st.setColor(0x55FF5E5B);
            c.drawLine(cx - 5f * d, cy + s * 1.15f, cx - 5f * d, cy + s * 1.55f, st);
            c.drawLine(cx + 4f * d, cy + s * 1.05f, cx + 4f * d, cy + s * 1.40f, st);
        }

        int saved = c.save();
        c.translate(cx, cy);
        if (on) c.rotate(-12f);

        iconPath.reset();
        iconPath.moveTo(0f, s * 0.84f);
        iconPath.cubicTo(-s * 1.16f, s * 0.16f, -s * 1.18f, -s * 0.78f, -s * 0.52f, -s * 0.82f);
        iconPath.cubicTo(-s * 0.22f, -s * 0.84f, -s * 0.04f, -s * 0.62f, 0f, -s * 0.44f);
        iconPath.cubicTo(s * 0.04f, -s * 0.62f, s * 0.22f, -s * 0.84f, s * 0.52f, -s * 0.82f);
        iconPath.cubicTo(s * 1.18f, -s * 0.78f, s * 1.16f, s * 0.16f, 0f, s * 0.84f);
        iconPath.close();

        p.setStyle(Paint.Style.FILL);
        if (on) {
            p.setShader(new LinearGradient(-s * 0.5f, -s * 0.5f, s * 0.5f, s * 0.5f,
                    new int[]{0xFFFF5E5B, 0xFFFF2E63, 0xFFD62976},
                    new float[]{0f, 0.52f, 1f}, Shader.TileMode.CLAMP));
        } else {
            p.setShader(null);
            p.setColor(0xDDFFFFFF);
        }
        c.drawPath(iconPath, p);
        p.setShader(null);
        c.restoreToCount(saved);
    }

    private void drawOverlayBlurScreen(Canvas c, float x, float y, float w, float h, boolean on, int accent) {
        drawMediaBackdrop(c, x, y, w, h, 0xFF1D2C26, 0xFF151C22, 0xFF0C0F13);
        drawMiniNavBar(c, x, y, w, h, 0, accent);

        // Post media frame
        float top = y + 26f * d;
        float bottom = y + h - 34f * d;
        p.setShader(new LinearGradient(x + 6f * d, top, x + w - 6f * d, bottom,
                on ? 0xFF283430 : 0xFF24432C, on ? 0xFF1A2226 : 0xFF16281F, Shader.TileMode.CLAMP));
        r.set(x + 6f * d, top, x + w - 6f * d, bottom);
        c.drawRoundRect(r, 8f * d, 8f * d, p);
        p.setShader(null);

        if (on) {
            // Soft frosted scrim overlay
            p.setColor(0x5510141A);
            c.drawRoundRect(r, 8f * d, 8f * d, p);
        }

        float cx = x + w * 0.5f;
        float cy = (top + bottom) * 0.5f;

        if (on) {
            // Dead-centered rounded glass pill button
            float pw = 56f * d;
            float ph = 20f * d;
            r.set(cx - pw * 0.5f, cy - ph * 0.5f, cx + pw * 0.5f, cy + ph * 0.5f);
            p.setColor(0xC21D232B);
            c.drawRoundRect(r, ph * 0.5f, ph * 0.5f, p);
            st.setStrokeWidth(0.9f * d);
            st.setColor(0x66FFFFFF);
            c.drawRoundRect(r, ph * 0.5f, ph * 0.5f, st);

            // Replay dot + label bar
            st.setStrokeWidth(1.2f * d);
            st.setColor(0xFFFFFFFF);
            RectF arc = new RectF(cx - pw * 0.34f, cy - 3.6f * d, cx - pw * 0.21f, cy + 3.6f * d);
            c.drawArc(arc, -50f, 270f, false, st);
            tx.setColor(0xFFFFFFFF);
            tx.setTextSize(6.2f * d);
            tx.setTextAlign(Paint.Align.CENTER);
            c.drawText("Watch again", cx + 5f * d, cy + 2.2f * d, tx);
            tx.setTextAlign(Paint.Align.LEFT);
        } else {
            // Unstyled tiny plain text
            tx.setColor(0xBBFFFFFF);
            tx.setTextSize(5.2f * d);
            tx.setTextAlign(Paint.Align.CENTER);
            c.drawText("Watch again", cx, cy + 2f * d, tx);
            tx.setTextAlign(Paint.Align.LEFT);
        }
    }
}
