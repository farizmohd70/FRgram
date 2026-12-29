package app.frgram.extension.settings;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.view.View;

/**
 * HushGram-style side-by-side "Off" / "On" mini-phone skeleton previews
 * inside each patch's expandable details card in FRgramSettings.
 */
final class PatchPreviewView extends View {

    private static final int ACCENT = 0xFF4C6EF5;
    private static final int CYAN = 0xFF5CC4D0;
    private static final int PHONE_BG = 0xFF1A1A1D;
    private static final int PHONE_STROKE = 0xFF34343A;
    private static final int MUTED = 0xFF7A7A84;
    private static final int DIM = 0xFF42424A;
    private static final int SHEET_BG = 0xFF28282E;

    private final String key;
    private final float d;
    private final boolean darkFrost;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint st = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint tx = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF r = new RectF();
    private final Path path = new Path();

    PatchPreviewView(Context context, String key, boolean darkFrost) {
        super(context);
        this.key = key;
        this.darkFrost = darkFrost;
        this.d = context.getResources().getDisplayMetrics().density;
        tx.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int w = MeasureSpec.getSize(widthMeasureSpec);
        int h = Math.round(196f * d);
        setMeasuredDimension(w, h);
    }

    @Override
    protected void onDraw(Canvas c) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) return;

        float labelH = 22f * d;
        float phoneH = h - labelH - 6f * d;
        float phoneW = Math.min(w * 0.36f, phoneH * 0.50f);
        float gap = Math.min(w * 0.10f, 26f * d);
        float totalW = phoneW * 2f + gap;
        float leftX = (w - totalW) / 2f;
        float rightX = leftX + phoneW + gap;
        float topY = 4f * d;

        drawPhoneShell(c, leftX, topY, phoneW, phoneH);
        drawPhoneShell(c, rightX, topY, phoneW, phoneH);

        drawScreen(c, leftX, topY, phoneW, phoneH, false);
        drawScreen(c, rightX, topY, phoneW, phoneH, true);

        tx.setColor(0xFFA1A1AA);
        tx.setTextSize(12.5f * d);
        tx.setTextAlign(Paint.Align.CENTER);
        boolean splitTheme = "frost_theme".equals(key);
        c.drawText(splitTheme ? "Frosted" : "Off", leftX + phoneW / 2f, topY + phoneH + 17f * d, tx);
        c.drawText(splitTheme ? "Solid" : "On", rightX + phoneW / 2f, topY + phoneH + 17f * d, tx);
    }

    private void drawPhoneShell(Canvas c, float x, float y, float w, float h) {
        float cr = 13f * d;
        r.set(x, y, x + w, y + h);
        p.setStyle(Paint.Style.FILL);
        p.setColor(PHONE_BG);
        c.drawRoundRect(r, cr, cr, p);

        st.setStyle(Paint.Style.STROKE);
        st.setStrokeWidth(1.6f * d);
        st.setColor(PHONE_STROKE);
        c.drawRoundRect(r, cr, cr, st);

        // Status bar pills
        p.setColor(MUTED);
        r.set(x + 9f * d, y + 6f * d, x + 17f * d, y + 8.5f * d);
        c.drawRoundRect(r, 1.2f * d, 1.2f * d, p);
        c.drawCircle(x + w - 21f * d, y + 7.2f * d, 1.2f * d, p);
        c.drawCircle(x + w - 17f * d, y + 7.2f * d, 1.2f * d, p);
        r.set(x + w - 14f * d, y + 6f * d, x + w - 8f * d, y + 8.5f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);

        // Bottom gesture bar
        p.setColor(DIM);
        r.set(x + w * 0.34f, y + h - 5.5f * d, x + w * 0.66f, y + h - 3.8f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);
    }

    private void drawMiniNavBar(Canvas c, float x, float y, float w, float h) {
        float ny = y + h - 18f * d;
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF101013);
        c.drawRect(x + 2f * d, ny, x + w - 2f * d, y + h - 7f * d, p);
        p.setColor(MUTED);
        for (int i = 0; i < 5; i++) {
            float cx = x + w * (0.14f + i * 0.18f);
            c.drawCircle(cx, ny + 5.5f * d, 2.3f * d, p);
        }
    }

    private void drawScreen(Canvas c, float x, float y, float w, float h, boolean on) {
        switch (key) {
            case "reels_row_enabled":
                drawReelsRowScreen(c, x, y, w, h, on);
                break;
            case "reels_long_press_fix":
                drawLongPressScreen(c, x, y, w, h, on);
                break;
            case "reels_fullscreen_exit_fix":
                drawFullscreenExitScreen(c, x, y, w, h, on);
                break;
            case "reels_speed_hint_fix":
                drawSpeedHintScreen(c, x, y, w, h, on);
                break;
            case "story_minimal_reply":
                drawStoryReplyScreen(c, x, y, w, h, on);
                break;
            case "story_flyout_menu":
                drawStoryFlyoutScreen(c, x, y, w, h, on);
                break;
            case "post_flyout_menu":
                drawPostFlyoutScreen(c, x, y, w, h, on);
                break;
            case "profile_follow_flyout_menu":
                drawProfileFollowScreen(c, x, y, w, h, on);
                break;
            case "profile_menu_cleanup":
                drawProfileCleanupScreen(c, x, y, w, h, on);
                break;
            case "save_collections_flyout":
                drawSaveCollectionsScreen(c, x, y, w, h, on);
                break;
            case "save_pinned_collections":
                drawPinnedCollectionsScreen(c, x, y, w, h, on);
                break;
            case "glass_refresh_pill":
                drawRefreshPillScreen(c, x, y, w, h, on);
                break;
            case "feed_seekbar_fix":
                drawFeedSeekbarFixScreen(c, x, y, w, h, on);
                break;
            case "direct_search_accounts":
                drawDirectSearchScreen(c, x, y, w, h, on);
                break;
            case "frost_theme":
                drawFrostThemeScreen(c, x, y, w, h, on);
                break;
        }
    }

    private void drawReelsRowScreen(Canvas c, float x, float y, float w, float h, boolean on) {
        drawMiniNavBar(c, x, y, w, h);
        float bottom = y + h - 22f * d;
        // Author pfp + name
        p.setStyle(Paint.Style.FILL);
        p.setColor(MUTED);
        c.drawCircle(x + 11f * d, bottom - 12f * d, 3.8f * d, p);
        r.set(x + 17f * d, bottom - 14f * d, x + 39f * d, bottom - 11f * d);
        c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);
        // Seekbar
        p.setColor(DIM);
        r.set(x + 7f * d, bottom - 3f * d, x + w - 7f * d, bottom - 1f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);

        // Row buttons: Off sits too high with missing menu dot; On aligns with name
        float rowY = on ? (bottom - 13f * d) : (bottom - 29f * d);
        for (int i = 0; i < 4; i++) {
            float cx = x + w - 38f * d + i * 8.5f * d;
            p.setColor(on ? CYAN : MUTED);
            c.drawCircle(cx, rowY, 2.5f * d, p);
            p.setColor(DIM);
            r.set(cx - 2f * d, rowY + 3.5f * d, cx + 2f * d, rowY + 5f * d);
            c.drawRoundRect(r, 0.7f * d, 0.7f * d, p);
        }
        if (on) {
            p.setColor(CYAN);
            c.drawCircle(x + w - 6f * d, rowY, 2.2f * d, p);
        }
    }

    private void drawLongPressScreen(Canvas c, float x, float y, float w, float h, boolean on) {
        drawMiniNavBar(c, x, y, w, h);
        float centerX = x + w * 0.5f;
        float archCenterY = y + h * 0.58f;
        float radius = 25f * d;

        if (!on) {
            // Center mute/pause flash on release
            p.setColor(0x55FFFFFF);
            c.drawCircle(centerX, archCenterY + 6f * d, 6.5f * d, p);
        }

        // 4 floating buttons arranged in an upward arch
        double[] anglesDeg = {-54.0, -18.0, 18.0, 54.0};
        float topY = archCenterY;
        for (int i = 0; i < 4; i++) {
            double rad = Math.toRadians(anglesDeg[i]);
            float cx = centerX + (float) (Math.sin(rad) * radius);
            float cy = archCenterY - (float) (Math.cos(rad) * radius);
            if (cy < topY) topY = cy;
            boolean hi = on && i == 1;
            p.setColor(hi ? CYAN : 0xFF32323A);
            c.drawCircle(cx, cy, hi ? 6.8f * d : 5f * d, p);
            if (!on) {
                // Per-button labels below each disc when Off
                p.setColor(MUTED);
                r.set(cx - 5f * d, cy + 7f * d, cx + 5f * d, cy + 9f * d);
                c.drawRoundRect(r, 1f * d, 1f * d, p);
            }
        }
        if (on) {
            // Single centered highlighted label on top of the arch (MyInsta-style)
            p.setColor(0xFFFFFFFF);
            r.set(centerX - 18f * d, topY - 14f * d, centerX + 18f * d, topY - 10f * d);
            c.drawRoundRect(r, 2f * d, 2f * d, p);
        }
    }

    private void drawFullscreenExitScreen(Canvas c, float x, float y, float w, float h, boolean on) {
        p.setStyle(Paint.Style.FILL);
        float seekY = y + h - 13f * d;
        // Seekbar + played portion
        p.setColor(DIM);
        r.set(x + 7f * d, seekY, x + w - 7f * d, seekY + 2f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);
        p.setColor(0xFFFFFFFF);
        r.set(x + 7f * d, seekY, x + w * 0.55f, seekY + 2f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);

        // Duration pill (0:02 / 0:19)
        p.setColor(MUTED);
        r.set(x + w - 28f * d, seekY - 6f * d, x + w - 7f * d, seekY - 3f * d);
        c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);

        // Fullscreen exit button: Off sits behind seekbar/duration; On sits cleanly above
        float btnY = on ? (seekY - 16f * d) : (seekY - 2f * d);
        p.setColor(on ? CYAN : ACCENT);
        c.drawCircle(x + w - 14f * d, btnY, 5.5f * d, p);
    }

    private void drawSpeedHintScreen(Canvas c, float x, float y, float w, float h, boolean on) {
        p.setStyle(Paint.Style.FILL);
        float seekY = y + h - 13f * d;
        // Seekbar + played portion
        p.setColor(DIM);
        r.set(x + 7f * d, seekY, x + w - 7f * d, seekY + 2f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);
        p.setColor(0xFFFFFFFF);
        r.set(x + 7f * d, seekY, x + w * 0.42f, seekY + 2f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);

        // Duration on right
        p.setColor(MUTED);
        r.set(x + w - 25f * d, seekY - 6f * d, x + w - 7f * d, seekY - 3f * d);
        c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);

        // "Slide down to lock 2x speed" hint: Off overlaps seekbar; On sits cleanly above
        float hintY = on ? (seekY - 15f * d) : (seekY - 2f * d);
        p.setColor(on ? CYAN : ACCENT);
        r.set(x + w * 0.22f, hintY, x + w * 0.78f, hintY + 4.5f * d);
        c.drawRoundRect(r, 2f * d, 2f * d, p);
    }

    private void drawStoryReplyScreen(Canvas c, float x, float y, float w, float h, boolean on) {
        // Story progress bar at top
        p.setStyle(Paint.Style.FILL);
        p.setColor(0x55FFFFFF);
        r.set(x + 7f * d, y + 14f * d, x + w - 7f * d, y + 15.8f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);
        p.setColor(0xFFFFFFFF);
        r.set(x + 7f * d, y + 14f * d, x + w * 0.45f, y + 15.8f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);

        float by = y + h - 18f * d;
        if (!on) {
            // Outline pill box
            st.setStyle(Paint.Style.STROKE);
            st.setStrokeWidth(1.1f * d);
            st.setColor(MUTED);
            r.set(x + 7f * d, by - 6f * d, x + w - 26f * d, by + 6f * d);
            c.drawRoundRect(r, 6f * d, 6f * d, st);
            p.setColor(MUTED);
            r.set(x + 12f * d, by - 1.5f * d, x + 36f * d, by + 1.5f * d);
            c.drawRoundRect(r, 1f * d, 1f * d, p);
        } else {
            // Minimal icon + larger muted text
            st.setStyle(Paint.Style.STROKE);
            st.setStrokeWidth(1.2f * d);
            st.setColor(0xFFFFFFFF);
            r.set(x + 7f * d, by - 5f * d, x + 17f * d, by + 5f * d);
            c.drawRoundRect(r, 2.5f * d, 2.5f * d, st);
            p.setColor(MUTED);
            r.set(x + 21f * d, by - 2f * d, x + 50f * d, by + 2f * d);
            c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);
        }
        // Like + Share
        p.setColor(CYAN);
        c.drawCircle(x + w - 19f * d, by, 3.2f * d, p);
        c.drawCircle(x + w - 10f * d, by, 3.2f * d, p);
    }

    private void drawStoryFlyoutScreen(Canvas c, float x, float y, float w, float h, boolean on) {
        // Story header
        p.setStyle(Paint.Style.FILL);
        p.setColor(MUTED);
        c.drawCircle(x + 12f * d, y + 20f * d, 4f * d, p);
        r.set(x + 19f * d, y + 18.5f * d, x + 42f * d, y + 21.5f * d);
        c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);
        p.setColor(on ? CYAN : MUTED);
        c.drawCircle(x + w - 11f * d, y + 20f * d, 2.5f * d, p);

        if (!on) {
            drawBottomSheetSkeleton(c, x, y, w, h, 4);
        } else {
            drawFlyoutSkeleton(c, x + w - 52f * d, y + 26f * d, 45f * d, 52f * d, 4);
        }
    }

    private void drawPostFlyoutScreen(Canvas c, float x, float y, float w, float h, boolean on) {
        drawMiniNavBar(c, x, y, w, h);
        // Post header
        p.setStyle(Paint.Style.FILL);
        p.setColor(MUTED);
        c.drawCircle(x + 12f * d, y + 22f * d, 4f * d, p);
        r.set(x + 19f * d, y + 20.5f * d, x + 44f * d, y + 23.5f * d);
        c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);
        p.setColor(on ? CYAN : MUTED);
        c.drawCircle(x + w - 11f * d, y + 22f * d, 2.5f * d, p);
        // Post image placeholder
        p.setColor(0xFF232329);
        r.set(x + 6f * d, y + 30f * d, x + w - 6f * d, y + 86f * d);
        c.drawRoundRect(r, 4f * d, 4f * d, p);

        if (!on) {
            drawBottomSheetSkeleton(c, x, y, w, h, 4);
        } else {
            drawFlyoutSkeleton(c, x + w - 52f * d, y + 28f * d, 45f * d, 52f * d, 4);
        }
    }

    private void drawProfileFollowScreen(Canvas c, float x, float y, float w, float h, boolean on) {
        drawMiniNavBar(c, x, y, w, h);
        // Profile avatar + stats + Following button
        p.setStyle(Paint.Style.FILL);
        p.setColor(MUTED);
        c.drawCircle(x + 16f * d, y + 26f * d, 8f * d, p);
        r.set(x + 30f * d, y + 22f * d, x + w - 12f * d, y + 26f * d);
        c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);

        float btnL = x + 8f * d;
        float btnW = (w - 20f * d) * 0.5f;
        p.setColor(on ? 0xFF333642 : DIM);
        r.set(btnL, y + 40f * d, btnL + btnW, y + 51f * d);
        c.drawRoundRect(r, 3f * d, 3f * d, p);
        p.setColor(DIM);
        r.set(btnL + btnW + 4f * d, y + 40f * d, x + w - 8f * d, y + 51f * d);
        c.drawRoundRect(r, 3f * d, 3f * d, p);

        if (!on) {
            drawBottomSheetSkeleton(c, x, y, w, h, 4);
        } else {
            drawFlyoutSkeleton(c, btnL, y + 54f * d, btnW, 48f * d, 4);
        }
    }

    private void drawProfileCleanupScreen(Canvas c, float x, float y, float w, float h, boolean on) {
        drawMiniNavBar(c, x, y, w, h);
        // Profile header with extra button
        p.setStyle(Paint.Style.FILL);
        p.setColor(CYAN);
        c.drawCircle(x + w - 20f * d, y + 17f * d, 2.5f * d, p);
        p.setColor(MUTED);
        c.drawCircle(x + w - 11f * d, y + 17f * d, 2.5f * d, p);

        // Overflow menu on right
        float ml = x + w - 54f * d;
        float mw = 47f * d;
        float mh = on ? 46f * d : 84f * d;
        drawFlyoutSkeleton(c, ml, y + 24f * d, mw, mh, 3);
        if (!on) {
            // Extra duplicate HushGram rows highlighted at bottom
            p.setColor(ACCENT);
            for (int i = 0; i < 3; i++) {
                float ry = y + 66f * d + i * 11f * d;
                r.set(ml + 6f * d, ry, ml + mw - 10f * d, ry + 4f * d);
                c.drawRoundRect(r, 2f * d, 2f * d, p);
            }
        }
    }

    private void drawSaveCollectionsScreen(Canvas c, float x, float y, float w, float h, boolean on) {
        drawMiniNavBar(c, x, y, w, h);
        p.setStyle(Paint.Style.FILL);
        // Save button anchor on right
        p.setColor(on ? CYAN : MUTED);
        c.drawCircle(x + w - 12f * d, y + h - 28f * d, 3f * d, p);

        if (!on) {
            drawBottomSheetSkeleton(c, x, y, w, h, 4);
        } else {
            // 4x2 collection grid flyout above Save button
            float fw = w - 18f * d;
            float fh = 38f * d;
            float fx = x + w - 10f * d - fw;
            float fy = y + h - 74f * d;
            p.setColor(0xFF28323E);
            r.set(fx, fy, fx + fw, fy + fh);
            c.drawRoundRect(r, 7f * d, 7f * d, p);
            st.setStyle(Paint.Style.STROKE);
            st.setStrokeWidth(1f * d);
            st.setColor(0x44FFFFFF);
            c.drawRoundRect(r, 7f * d, 7f * d, st);

            float tileW = (fw - 16f * d) / 4f;
            for (int row = 0; row < 2; row++) {
                for (int col = 0; col < 4; col++) {
                    float tx = fx + 5f * d + col * (tileW + 2f * d);
                    float ty = fy + 6f * d + row * 15f * d;
                    p.setColor(row == 0 && col == 2 ? CYAN : MUTED);
                    r.set(tx, ty, tx + tileW, ty + 11f * d);
                    c.drawRoundRect(r, 2.5f * d, 2.5f * d, p);
                }
            }
        }
    }

    private void drawPinnedCollectionsScreen(Canvas c, float x, float y, float w, float h, boolean on) {
        drawMiniNavBar(c, x, y, w, h);
        p.setStyle(Paint.Style.FILL);
        p.setColor(on ? CYAN : MUTED);
        c.drawCircle(x + w - 12f * d, y + h - 28f * d, 3f * d, p);

        float fw = w - 18f * d;
        float fh = 38f * d;
        float fx = x + w - 10f * d - fw;
        float fy = y + h - 74f * d;
        p.setColor(0xFF28323E);
        r.set(fx, fy, fx + fw, fy + fh);
        c.drawRoundRect(r, 7f * d, 7f * d, p);
        st.setStyle(Paint.Style.STROKE);
        st.setStrokeWidth(1f * d);
        st.setColor(0x44FFFFFF);
        c.drawRoundRect(r, 7f * d, 7f * d, st);

        float tileW = (fw - 16f * d) / 4f;
        for (int row = 0; row < 2; row++) {
            for (int col = 0; col < 4; col++) {
                float tx = fx + 5f * d + col * (tileW + 2f * d);
                float ty = fy + 6f * d + row * 15f * d;
                boolean isPinned = on && row == 1 && col >= 1;
                p.setColor(isPinned ? CYAN : MUTED);
                r.set(tx, ty, tx + tileW, ty + 11f * d);
                c.drawRoundRect(r, 2.5f * d, 2.5f * d, p);
                if (isPinned) {
                    p.setColor(0xFFF59E0B);
                    c.drawCircle(tx + tileW - 2f * d, ty + 2f * d, 1.5f * d, p);
                }
            }
        }
    }

    private void drawRefreshPillScreen(Canvas c, float x, float y, float w, float h, boolean on) {
        drawMiniNavBar(c, x, y, w, h);
        p.setStyle(Paint.Style.FILL);
        if (!on) {
            // Center popup box
            p.setColor(SHEET_BG);
            r.set(x + 12f * d, y + h * 0.40f, x + w - 12f * d, y + h * 0.56f);
            c.drawRoundRect(r, 7f * d, 7f * d, p);
            p.setColor(ACCENT);
            r.set(x + w - 34f * d, y + h * 0.47f, x + w - 17f * d, y + h * 0.53f);
            c.drawRoundRect(r, 3f * d, 3f * d, p);
        } else {
            // Floating frosted pill right above nav bar
            float py = y + h - 38f * d;
            p.setColor(0xFF28323E);
            r.set(x + 7f * d, py, x + w - 7f * d, py + 15f * d);
            c.drawRoundRect(r, 7.5f * d, 7.5f * d, p);
            st.setStyle(Paint.Style.STROKE);
            st.setStrokeWidth(1f * d);
            st.setColor(0x55FFFFFF);
            c.drawRoundRect(r, 7.5f * d, 7.5f * d, st);

            p.setColor(0xFFF1F5F9);
            r.set(x + 12f * d, py + 5.5f * d, x + w - 42f * d, py + 9.5f * d);
            c.drawRoundRect(r, 2f * d, 2f * d, p);
            p.setColor(DIM);
            c.drawCircle(x + w - 32f * d, py + 7.5f * d, 4f * d, p);
            p.setColor(CYAN);
            r.set(x + w - 25f * d, py + 3.5f * d, x + w - 10f * d, py + 11.5f * d);
            c.drawRoundRect(r, 4f * d, 4f * d, p);
        }
    }

    private void drawDirectSearchScreen(Canvas c, float x, float y, float w, float h, boolean on) {
        // Search bar
        p.setStyle(Paint.Style.FILL);
        p.setColor(SHEET_BG);
        r.set(x + 7f * d, y + 14f * d, x + w - 7f * d, y + 25f * d);
        c.drawRoundRect(r, 5.5f * d, 5.5f * d, p);

        if (!on) {
            // Keyword / super-keyword rows (magnifying glass circles + bars)
            for (int i = 0; i < 4; i++) {
                float cy = y + 36f * d + i * 16f * d;
                p.setColor(ACCENT);
                c.drawCircle(x + 14f * d, cy, 4f * d, p);
                p.setColor(MUTED);
                r.set(x + 22f * d, cy - 2f * d, x + w - 16f * d, cy + 2f * d);
                c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);
            }
        } else {
            // Single keyword row on top
            p.setColor(MUTED);
            r.set(x + 12f * d, y + 32f * d, x + w * 0.55f, y + 35.5f * d);
            c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);
            // Direct account rows with avatars below
            for (int i = 0; i < 3; i++) {
                float cy = y + 48f * d + i * 17f * d;
                p.setColor(CYAN);
                c.drawCircle(x + 15f * d, cy, 5f * d, p);
                p.setColor(0xFFF1F5F9);
                r.set(x + 24f * d, cy - 3f * d, x + w - 18f * d, cy + 0.5f * d);
                c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);
                p.setColor(DIM);
                r.set(x + 24f * d, cy + 2.5f * d, x + w - 28f * d, cy + 5f * d);
                c.drawRoundRect(r, 1f * d, 1f * d, p);
            }
        }
    }

    private void drawFrostThemeScreen(Canvas c, float x, float y, float w, float h, boolean solid) {
        drawMiniNavBar(c, x, y, w, h);
        float ml = x + 10f * d;
        float mw = w - 20f * d;
        float mt = y + 34f * d;
        float mh = 66f * d;
        r.set(ml, mt, ml + mw, mt + mh);
        p.setStyle(Paint.Style.FILL);
        p.setColor(solid ? 0xFF000000 : 0xFF26303D);
        c.drawRoundRect(r, 8f * d, 8f * d, p);
        st.setStyle(Paint.Style.STROKE);
        st.setStrokeWidth(1.2f * d);
        st.setColor(solid ? 0xFF3A3A42 : 0x55FFFFFF);
        c.drawRoundRect(r, 8f * d, 8f * d, st);

        p.setColor(0xFFF1F5F9);
        for (int i = 0; i < 3; i++) {
            float ry = mt + 14f * d + i * 16f * d;
            r.set(ml + 10f * d, ry, ml + mw - 14f * d, ry + 4f * d);
            c.drawRoundRect(r, 2f * d, 2f * d, p);
        }
    }

    private void drawBottomSheetSkeleton(Canvas c, float x, float y, float w, float h, int rows) {
        float sy = y + h * 0.44f;
        p.setStyle(Paint.Style.FILL);
        p.setColor(SHEET_BG);
        r.set(x + 2f * d, sy, x + w - 2f * d, y + h - 8f * d);
        c.drawRoundRect(r, 10f * d, 10f * d, p);
        // Handle bar
        p.setColor(MUTED);
        r.set(x + w * 0.38f, sy + 4f * d, x + w * 0.62f, sy + 6f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);
        for (int i = 0; i < rows; i++) {
            float ry = sy + 14f * d + i * 13f * d;
            if (ry + 5f * d > y + h - 12f * d) break;
            p.setColor(MUTED);
            c.drawCircle(x + 12f * d, ry + 2.5f * d, 2.5f * d, p);
            r.set(x + 19f * d, ry + 0.5f * d, x + w - 16f * d, ry + 4.5f * d);
            c.drawRoundRect(r, 2f * d, 2f * d, p);
        }
    }

    private void drawFlyoutSkeleton(Canvas c, float fl, float ft, float fw, float fh, int rows) {
        p.setStyle(Paint.Style.FILL);
        p.setColor(0xFF28323E);
        r.set(fl, ft, fl + fw, ft + fh);
        c.drawRoundRect(r, 6f * d, 6f * d, p);
        st.setStyle(Paint.Style.STROKE);
        st.setStrokeWidth(1f * d);
        st.setColor(0x55FFFFFF);
        c.drawRoundRect(r, 6f * d, 6f * d, st);

        for (int i = 0; i < rows; i++) {
            float ry = ft + 8f * d + i * 11f * d;
            if (ry + 4f * d > ft + fh - 4f * d) break;
            p.setColor(0xFFF1F5F9);
            r.set(fl + 6f * d, ry, fl + fw - 8f * d, ry + 3.5f * d);
            c.drawRoundRect(r, 1.5f * d, 1.5f * d, p);
            if (i + 1 < rows && ry + 8f * d < ft + fh - 4f * d) {
                p.setColor(0x22FFFFFF);
                c.drawRect(fl + 5f * d, ry + 6.5f * d, fl + fw - 5f * d, ry + 7.5f * d, p);
            }
        }
    }

    private void drawFeedSeekbarFixScreen(Canvas c, float x, float y, float w, float h, boolean on) {
        drawMiniNavBar(c, x, y, w, h);
        p.setStyle(Paint.Style.FILL);
        float bottom = y + h - 24f * d;
        // Seekbar line
        p.setColor(0x55FFFFFF);
        r.set(x + 8f * d, bottom - 3f * d, x + w - 8f * d, bottom - 1f * d);
        c.drawRoundRect(r, 1f * d, 1f * d, p);

        // Tag button (bottom-left) + mute button (bottom-right)
        p.setColor(MUTED);
        c.drawCircle(x + 13f * d, bottom - 12f * d, 4.5f * d, p);
        c.drawCircle(x + w - 13f * d, bottom - 12f * d, 4.5f * d, p);

        if (!on) {
            // Overlapping activity bubble + offset seekbar button
            p.setColor(0xAA8B5CF6);
            c.drawCircle(x + 15f * d, bottom - 14f * d, 6.5f * d, p);
            p.setColor(MUTED);
            c.drawCircle(x + 28f * d, bottom - 12f * d, 5.5f * d, p);
        } else {
            // Seekbar button matched in size right next to tag button, activity bubble lifted cleanly above
            p.setColor(CYAN);
            c.drawCircle(x + 25f * d, bottom - 12f * d, 4.5f * d, p);
            p.setColor(0xFF8B5CF6);
            c.drawCircle(x + 13f * d, bottom - 26f * d, 6.5f * d, p);
        }
    }
}
