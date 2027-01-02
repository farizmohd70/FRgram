package app.frgram.extension.settings;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import app.frgram.extension.instagram.ActivityBubbleSize;
import app.frgram.extension.instagram.CommentLikeAnimation;
import app.frgram.extension.instagram.CardPosts;
import app.frgram.extension.instagram.ExploreSearchBarFix;
import app.frgram.extension.instagram.FeedSeekbarFix;
import app.frgram.extension.instagram.FrgramRefreshConfirm;
import app.frgram.extension.instagram.FrostedGlassMenus;
import app.frgram.extension.instagram.HushGramRowFix;
import app.frgram.extension.instagram.IosLikeAnimation;
import app.frgram.extension.instagram.OverlayBlurFix;
import app.frgram.extension.instagram.ProfileCover;
import app.frgram.extension.instagram.ProfileMenuCleanup;
import app.frgram.extension.instagram.ReelAboveCommentsFix;
import app.frgram.extension.instagram.ReelsAutoClear;
import app.frgram.extension.instagram.ReelsLongPressFix;
import app.frgram.extension.instagram.ReelsOverlayPositionFix;
import app.frgram.extension.instagram.StoryFlyoutMenu;
import app.frgram.extension.instagram.StoryLikeAnimation;
import app.frgram.extension.instagram.TabBarHeightFix;

/**
 * Full-screen, HushGram-inspired FRgram settings screen.
 */
public final class FrgramSettings {

    private static final String VERSION_TEXT = "v0.1.129  •  Instagram 460";

    private static final int ICON_LOCK = 1;
    private static final int ICON_SLIDERS = 2;
    private static final int ICON_STORY_MSG = 3;
    private static final int ICON_REFRESH = 4;
    private static final int ICON_REELS_ROW = 5;
    private static final int ICON_LONG_PRESS = 6;
    private static final int ICON_FULLSCREEN_EXIT = 7;
    private static final int ICON_SPEED_2X = 8;
    private static final int ICON_STORY_MENU = 9;
    private static final int ICON_SEARCH_USER = 10;
    private static final int ICON_THEME = 11;
    private static final int ICON_POST_MENU = 12;
    private static final int ICON_FOLLOW_MENU = 13;
    private static final int ICON_CLEAN_MENU = 14;
    private static final int ICON_BUBBLES = 15;
    private static final int ICON_HEART = 16;
    private static final int ICON_BLUR_REPLAY = 17;
    private static final int ICON_CARD_POSTS = 18;
    private static final int ICON_COMMENTS_REEL = 19;
    private static final int ICON_TAB_BAR_HEIGHT = 20;
    private static final int ICON_PROFILE_COVER = 21;
    private static final int ICON_PROFILE_TABS = 22;
    private static final int ICON_REELS_CLEAR = 23;

    private static final class Entry {
        final String category;
        final String subCategory;
        final String key;
        final String title;
        final String summary;
        final String details;
        final int iconKind;
        final boolean isAction;
        final String updatedIn;

        Entry(String category, String subCategory, String key, String title, String summary,
              String details, int iconKind, boolean isAction) {
            this(category, subCategory, key, title, summary, details, iconKind, isAction, null);
        }

        Entry(String category, String subCategory, String key, String title, String summary,
              String details, int iconKind, boolean isAction, String updatedIn) {
            this.category = category;
            this.subCategory = subCategory;
            this.key = key;
            this.title = title;
            this.summary = summary;
            this.details = details;
            this.iconKind = iconKind;
            this.isAction = isAction;
            this.updatedIn = updatedIn;
        }
    }

    private static final Entry[] ENTRIES = {
            new Entry(
                    "Feed",
                    "Card Posts",
                    "card_posts",
                    "Card Posts",
                    "Show each post as a rounded card with a blurred background from its media",
                    "Puts every full post (Home, profile, Explore, saved and linked posts) in a rounded card. The header and footer use a blurred copy of the post's photo or video. Reels are not changed. Applies in dark mode.",
                    ICON_CARD_POSTS,
                    false,
                    "0.1.97"
            ),
            new Entry(
                    "Reels",
                    "Row Buttons",
                    "reels_row_enabled",
                    "Reels row fix",
                    "Align HushGram's Reels button row with @username (+12dp offset) & keep menu button visible",
                    "Moves HushGram's horizontal Reels action button row down to align with the @username line (+12dp vertical offset) so it sits cleanly at the bottom without floating too high. Also keeps the three-dot menu button permanently visible instead of fading out.",
                    ICON_REELS_ROW,
                    false
            ),
            new Entry(
                    "Reels",
                    "Long Press",
                    "reels_long_press_fix",
                    "Reels long-press floating buttons",
                    "Standalone floating buttons with MyInsta-style radial drag, haptics, speed choices & stay-paused drag",
                    "Built-in FRgram port of HushGram's floating Reels long-press buttons with MyInsta-style fan-out entrance, radial drag-to-highlight with haptics, hover-to-open speed choices, stay-paused-until-lift, and release-to-select. Works even with HushGram's long-press patch unselected.",
                    ICON_LONG_PRESS,
                    false,
                    "0.1.99"
            ),
            new Entry(
                    "Reels",
                    "Fullscreen Exit",
                    "reels_fullscreen_exit_fix",
                    "Move Reels fullscreen exit button",
                    "Raise the fullscreen exit button above HushGram's seekbar & duration",
                    "Moves the Reels fullscreen exit button up so it sits cleanly above HushGram's seekbar and duration label instead of sitting behind them.",
                    ICON_FULLSCREEN_EXIT,
                    false
            ),
            new Entry(
                    "Reels",
                    "2x Speed Hint",
                    "reels_speed_hint_fix",
                    "Move Reels 2x speed hint",
                    "Raise \"Slide down to lock 2x speed\" above the seekbar",
                    "Moves the \"Slide down to lock 2x speed\" pill up so it does not overlap with HushGram's Reels seekbar.",
                    ICON_SPEED_2X,
                    false
            ),
            new Entry(
                    "Reels",
                    "Auto Clear",
                    "reels_auto_clear",
                    "Reels clear themselves",
                    "Fade out Reels buttons and overlay after a chosen delay so you can watch uninterrupted",
                    "Fades out the Reels button column first after your selected delay (1s to 15s), then the rest of the overlay 2.5s later while keeping the progress bar visible. A single tap brings the controls back without pausing; double-tap still likes.",
                    ICON_REELS_CLEAR,
                    false,
                    "0.1.129"
            ),
            new Entry(
                    "Stories",
                    "Reply Bar",
                    "story_minimal_reply",
                    "Minimal Story reply bar",
                    "Remove outline, add message icon & 1.3x muted text on Stories",
                    "Removes the rounded outline border and background from the Story 'Send message' bar, adds a square message icon matching the Like and Share icons, enlarges the prompt text by ~30% at 60% opacity, and centers it on the same midline.",
                    ICON_STORY_MSG,
                    false
            ),
            new Entry(
                    "Stories",
                    "Menu",
                    "story_flyout_menu",
                    "Story flyout menu",
                    "Show 'About this story' menu as a slim frosted glass flyout anchored to the menu button",
                    "Replaces the 'About this story' bottom sheet in Stories with a slim floating flyout menu anchored directly below the top-right menu button, featuring a frosted glass blur matching the navigation bar.",
                    ICON_STORY_MENU,
                    false,
                    "0.1.14"
            ),
            new Entry(
                    "Stories",
                    "Likes",
                    "story_like_animation",
                    "Story like animation",
                    "Heart flies up from the Story like button and pops like a bubble in the center",
                    "When you like a Story, a gradient heart launches inside a glossy translucent bubble from the like button, arcs up to the middle of the screen with trailing mini-bubbles, and pops with expanding ripple rings and sparkling droplets. Stories only.",
                    ICON_HEART,
                    false,
                    "0.1.105"
            ),
            new Entry(
                    "Comments",
                    "Likes",
                    "comment_like_animation",
                    "Comment like animation",
                    "Small heart flies ~1 inch up and bursts; reverses & splits near button",
                    "Liking a comment sends a small heart straight up ~1 inch from the button and pops it with the same hollow liquid burst as Stories. Unliking reverses the burst, cracks into 2 tiny halves, and drops them gently only near the button. Comments only.",
                    ICON_HEART,
                    false,
                    "0.1.109"
            ),
            new Entry(
                    "Comments",
                    "Landscape Reels",
                    "reel_above_comments_fix",
                    "Move comments up to the reel",
                    "Keep comments flush under landscape reels with instant pre-draw lock & smart swipe recovery",
                    "Built-in FRgram port & override of HushGram's 'Move comments up to the reel': locks alignment before pixels draw on open and mute/reel taps, snaps back after slight pull-downs, and dismisses normally on full swipe-down.",
                    ICON_COMMENTS_REEL,
                    false,
                    "0.1.123"
            ),
            new Entry(
                    "Feed",
                    "Refresh Popup",
                    "ask_before_refresh",
                    "Ask before refresh",
                    "Confirm pull-to-refresh or tab re-tap with a floating frosted pill above the nav bar",
                    "Built-in FRgram port of HushGram's Ask before a refresh. Shows FRgram's floating frosted pill above the bottom nav bar directly with zero default popup flash. Unselect Ask before a refresh in HushGram.",
                    ICON_REFRESH,
                    false,
                    "0.1.99"
            ),
            new Entry(
                    "Feed",
                    "Seekbar Button",
                    "feed_seekbar_fix",
                    "Fix Feed seekbar button",
                    "Lock Feed seekbar button to bottom-left (beside tag button), match its size & lift activity bubbles",
                    "Matches HushGram's Feed seekbar toggle button to the tag/mute button size, keeps it at the bottom-left corner (or right beside the tag button when present), moves it upward when the seekbar is toggled on, and lifts activity/repost bubbles above the tag + seekbar buttons so they never overlap.",
                    ICON_SLIDERS,
                    false,
                    "0.1.31"
            ),
            new Entry(
                    "Feed",
                    "Activity Bubbles",
                    "activity_bubble_size",
                    "Activity bubble size",
                    "Resize like, repost & activity bubbles with a 4-size dropdown (1 bigger, 3 smaller)",
                    "Scales Feed activity bubbles (like, repost, and social context avatars) anchored cleanly at the bottom-left corner so they never drift or collide with FeedSeekbarFix. Choose from Large (118%), Compact (85%), Small (72%), or Mini (58%).",
                    ICON_BUBBLES,
                    false,
                    "0.1.72"
            ),
            new Entry(
                    "Feed",
                    "Animations",
                    "ios_like_animation",
                    "iOS like animation",
                    "Tilted gradient spring heart on double-tap & snappy bounce on like button",
                    "Brings an authentic iPhone-style Instagram like animation: double-tapping a post or Reel pops a tilted coral-to-pink-to-magenta gradient heart at your exact tap spot with spring overshoot, brief hold, soft float-up fade-out, and crisp haptic tick. Tapping the Like button also gets a snappy spring bounce.",
                    ICON_HEART,
                    false,
                    "0.1.77"
            ),
            new Entry(
                    "Feed",
                    "Overlays",
                    "overlay_blur_fix",
                    "Watch again & feedback blur",
                    "Themed centered Watch again pill button + blurred Not interested & Don't suggest screens",
                    "Restyles HushGram's 'Watch again' feed button as a larger, dead-centered rounded pill following your FRgram menu theme with a replay icon and slight blur on the post behind it. Also brightens dimmed text and icons on Instagram's 'Not interested' and 'Don't suggest posts from this account' feedback screens with a smooth frosted blur background.",
                    ICON_BLUR_REPLAY,
                    false,
                    "0.1.80"
            ),
            new Entry(
                    "Search",
                    "Search Bar",
                    "rounded_explore_search_bar",
                    "Rounded Explore search bar",
                    "Make the Search page bar taller and pill-rounded, and clear the stray pill behind the save icon",
                    "Increases the Search (Explore) page top search bar height to match the search typing bar, gives it full pill-rounded corners, and removes the stray pill/border background behind the right-side save icon.",
                    ICON_SEARCH_USER,
                    false,
                    "0.1.35"
            ),
            new Entry(
                    "Navigation",
                    "Tab Bar",
                    "tab_bar_height",
                    "Tab bar height",
                    "Override HushGram's tab bar height picker (Slim, Compact, Standard, Tall, Extra tall)",
                    "Built-in FRgram port & fix for HushGram's Tab bar height setting on Instagram 460. Removes HushGram's 72dp/80dp caps, handles WRAP_CONTENT tab bars, and overrides HushGram's picker so Tall and Extra tall visibly resize the bottom nav bar.",
                    ICON_TAB_BAR_HEIGHT,
                    false,
                    "0.1.117"
            ),
            new Entry(
                    "Profile",
                    "Header",
                    "profile_cover",
                    "Cover photo on profiles",
                    "Faded cover photo behind profile header with larger name, 1-line counts & pill buttons",
                    "Ported from HushPlus: displays the profile's first post photo (or blurred avatar while loading) behind the header fading smoothly into the page, scales up the name, puts counts on one line, styles action buttons as pills, and blurs the top bar on scroll.",
                    ICON_PROFILE_COVER,
                    false,
                    "0.1.129"
            ),
            new Entry(
                    "Profile",
                    "Tabs",
                    "floating_profile_tabs",
                    "Floating profile tabs",
                    "Glass pill tab bar on scroll following your FRgram Menu theme",
                    "Ported from HushPlus: turns scrolled profile tabs into a sleek floating pill under the top bar with a sliding selected-tab capsule and haptic feedback. Follows your FRgram Menu theme (Frosted Dark / Light / Auto, or Solid Instagram / AMOLED) with automatic icon contrast.",
                    ICON_PROFILE_TABS,
                    false,
                    "0.1.129"
            ),
            new Entry(
                    "Menus",
                    "Appearance",
                    "frost_theme",
                    "Menu theme",
                    "Choose Frosted (Dark/Light/Auto) or Solid (Instagram/AMOLED theme)",
                    "Controls the frosted glass tint, blur, text/icon contrast, or solid Instagram/AMOLED surface for:\n\n"
                            + "Instagram (FRgram):\n"
                            + "• Feed: Refresh confirmation pill\n"
                            + "• Stories: Story top-right menu flyout\n"
                            + "• Posts: Feed post options menu flyout\n"
                            + "• Profile: Following button menu flyout\n"
                            + "• Reels: Long-press floating discs & speed choice pills\n\n"
                            + "HushGram:\n"
                            + "• Feed & Posts: Download menu, Text grab/copy, Post info, Carousel pages, Video quality & Collection lock menus\n"
                            + "• Stories: Story download menu, Story mentions & Story speed dialogs\n"
                            + "• Reels: Long-press floating buttons & speed pills\n"
                            + "• Profile: Profile extras menu, Saved profiles, Profile history, Sent requests, Follow list filter & Friendship flags dialogs\n"
                            + "• Home & DMs: Home menu, Chat header/pager menus, Seen choice, Call confirm, Chat preview/select/groups & Viewing history\n"
                            + "• Settings & Popups: HushGram Settings pickers, Pin lock, Help sheet, Custom icon & confirmation dialogs",
                    ICON_THEME,
                    true
            ),
            new Entry(
                    "Menus",
                    "Post Menu",
                    "post_flyout_menu",
                    "Post flyout menu",
                    "Show Feed post options as a slim frosted glass flyout anchored to the post menu button",
                    "Replaces the Feed post options bottom sheet (Download, Playback speed, Report, etc.) with a slim frosted-glass flyout menu anchored below the post's top-right menu button.",
                    ICON_POST_MENU,
                    false,
                    "0.1.14"
            ),
            new Entry(
                    "Menus",
                    "Profile Menu",
                    "profile_follow_flyout_menu",
                    "Profile Following flyout",
                    "Show Profile 'Following' sheet as a slim frosted glass flyout anchored to the Following button",
                    "Replaces the Profile 'Following' bottom sheet (Close friends, Favorites, Mute, Restrict, Unfollow) with a slim frosted-glass flyout menu anchored directly below the Following button.",
                    ICON_FOLLOW_MENU,
                    false,
                    "0.1.14"
            ),
            new Entry(
                    "Menus",
                    "Profile Menu",
                    "profile_menu_cleanup",
                    "Clean profile menu",
                    "Hide duplicate HushGram extras from default profile menu when Profile extras button is on",
                    "When HushGram's Profile extras header button is enabled, automatically hides the duplicate HushGram rows (Save profile picture, View profile picture, Save profile, Copy username, Copy full name, Copy bio, Select text) from Instagram's default 3-dots profile menu.",
                    ICON_CLEAN_MENU,
                    false
            ),
    };

    private static boolean isEntryAvailable(Entry e) {
        if ("reels_row_enabled".equals(e.key)) {
            return HushGramRowFix.isReelsRowPatchInstalled();
        }
        if ("reels_long_press_fix".equals(e.key)) {
            return ReelsLongPressFix.isPatchInstalled();
        }
        if ("reels_fullscreen_exit_fix".equals(e.key)) {
            return ReelsOverlayPositionFix.isFullscreenExitPatchInstalled();
        }
        if ("reels_speed_hint_fix".equals(e.key)) {
            return ReelsOverlayPositionFix.isSpeedHintPatchInstalled();
        }
        if ("story_minimal_reply".equals(e.key)) {
            return HushGramRowFix.isStoryReplyPatchInstalled();
        }
        if ("story_flyout_menu".equals(e.key)) {
            return StoryFlyoutMenu.isPatchInstalled();
        }
        if ("story_like_animation".equals(e.key)) {
            return StoryLikeAnimation.isPatchInstalled();
        }
        if ("comment_like_animation".equals(e.key)) {
            return CommentLikeAnimation.isPatchInstalled();
        }
        if ("reel_above_comments_fix".equals(e.key)) {
            return ReelAboveCommentsFix.isPatchInstalled();
        }
        if ("post_flyout_menu".equals(e.key)) {
            return StoryFlyoutMenu.isPostPatchInstalled();
        }
        if ("profile_follow_flyout_menu".equals(e.key)) {
            return StoryFlyoutMenu.isFollowPatchInstalled();
        }
        if ("profile_menu_cleanup".equals(e.key)) {
            return ProfileMenuCleanup.isPatchInstalled();
        }
        if ("ask_before_refresh".equals(e.key)) {
            return FrgramRefreshConfirm.isPatchInstalled();
        }
        if ("card_posts".equals(e.key)) {
            return CardPosts.isPatchInstalled();
        }
        if ("activity_bubble_size".equals(e.key)) {
            return ActivityBubbleSize.isPatchInstalled();
        }
        if ("ios_like_animation".equals(e.key)) {
            return IosLikeAnimation.isPatchInstalled();
        }
        if ("overlay_blur_fix".equals(e.key)) {
            return OverlayBlurFix.isPatchInstalled();
        }
        if ("rounded_explore_search_bar".equals(e.key)) {
            return ExploreSearchBarFix.isPatchInstalled();
        }
        if ("tab_bar_height".equals(e.key)) {
            return TabBarHeightFix.isPatchInstalled();
        }
        if ("profile_cover".equals(e.key)) {
            return ProfileCover.isCoverPatchInstalled();
        }
        if ("floating_profile_tabs".equals(e.key)) {
            return ProfileCover.isTabsPatchInstalled();
        }
        if ("reels_auto_clear".equals(e.key)) {
            return ReelsAutoClear.isPatchInstalled();
        }
        if ("frost_theme".equals(e.key)) {
            return true;
        }
        return true;
    }

    private FrgramSettings() {}

    public static void showDialog(final Activity activity) {
        if (activity == null || activity.isFinishing()) return;
        new SettingsScreen(activity).show();
    }

    /** Kept for compatibility if called directly. */
    public static View buildContent(final Context context) {
        return new SettingsScreen(context).buildScrollableBody("");
    }

    private static final class Palette {
        final boolean dark;
        final int background;
        final int card;
        final int title;
        final int summary;
        final int heading;
        final int divider;
        final int accent;
        final int chipBg;
        final int searchBg;

        Palette(Context context) {
            int night = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
            this.dark = night == Configuration.UI_MODE_NIGHT_YES;
            this.background = dark ? 0xFF050507 : 0xFFF2F4F8;
            this.card = dark ? 0xFF121216 : 0xFFFFFFFF;
            this.title = dark ? 0xFFF7F8FA : 0xFF0C1017;
            this.summary = dark ? 0xFF9CA3AF : 0xFF64748B;
            this.heading = dark ? 0xFF94A3B8 : 0xFF475569;
            this.divider = dark ? 0xFF23252D : 0xFFE2E6EE;
            this.accent = 0xFF3B82F6;
            this.chipBg = dark ? 0xFF1A1C23 : 0xFFE8ECF2;
            this.searchBg = dark ? 0xFF14161C : 0xFFFFFFFF;
        }
    }

    private static final class SettingsScreen {
        private final Context context;
        private final Palette p;
        private Dialog dialog;
        private LinearLayout cardsHost;
        private LinearLayout restartBar;
        private String query = "";
        private String activeCategory = "All";

        SettingsScreen(Context context) {
            this.context = context;
            this.p = new Palette(context);
        }

        void show() {
            if (!(context instanceof Activity)) return;
            Activity activity = (Activity) context;
            dialog = new Dialog(activity, android.R.style.Theme_DeviceDefault_NoActionBar);
            Window w = dialog.getWindow();
            if (w != null) {
                w.setBackgroundDrawable(new ColorDrawable(p.background));
                w.setStatusBarColor(p.background);
                w.setNavigationBarColor(p.background);
            }

            LinearLayout root = new LinearLayout(activity);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setBackgroundColor(p.background);
            root.setFitsSystemWindows(true);
            root.setOnApplyWindowInsetsListener((v, insets) -> {
                if (Build.VERSION.SDK_INT >= 30) {
                    android.graphics.Insets sys = insets.getInsets(
                            WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                    v.setPadding(sys.left, sys.top, sys.right, sys.bottom);
                    return WindowInsets.CONSUMED;
                } else {
                    v.setPadding(
                            insets.getSystemWindowInsetLeft(),
                            insets.getSystemWindowInsetTop(),
                            insets.getSystemWindowInsetRight(),
                            insets.getSystemWindowInsetBottom()
                    );
                    return insets.consumeSystemWindowInsets();
                }
            });

            root.addView(buildTopBar(), new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            View topDiv = new View(activity);
            topDiv.setBackgroundColor(p.divider);
            root.addView(topDiv, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1));

            ScrollView scroll = buildScrollableBody("");
            root.addView(scroll, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

            restartBar = buildRestartBar(activity);
            restartBar.setVisibility(View.GONE);
            root.addView(restartBar, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            dialog.setContentView(root);
            dialog.show();
        }

        private View buildTopBar() {
            LinearLayout bar = new LinearLayout(context);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            bar.setMinimumHeight(dp(56));
            bar.setPaddingRelative(dp(8), dp(8), dp(16), dp(8));

            ImageButton back = new ImageButton(context);
            back.setImageDrawable(new BackArrowDrawable(p.title, dp(2)));
            back.setBackground(new RippleDrawable(
                    ColorStateList.valueOf((p.summary & 0x00FFFFFF) | 0x33000000),
                    null, new ColorDrawable(0xFFFFFFFF)));
            back.setContentDescription("Back");
            back.setOnClickListener(v -> {
                if (dialog != null) dialog.dismiss();
            });
            bar.addView(back, new LinearLayout.LayoutParams(dp(44), dp(44)));

            TextView title = new TextView(context);
            title.setText("FRgram");
            title.setTextColor(p.title);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
            title.setTypeface(null, Typeface.BOLD);
            LinearLayout.LayoutParams tlp = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            tlp.setMarginStart(dp(6));
            bar.addView(title, tlp);

            return bar;
        }

        ScrollView buildScrollableBody(String initialQuery) {
            this.query = initialQuery == null ? "" : initialQuery;

            LinearLayout body = new LinearLayout(context);
            body.setOrientation(LinearLayout.VERTICAL);
            int side = dp(16);
            body.setPadding(side, dp(12), side, dp(24));

            body.addView(buildHeader());
            body.addView(buildSearchBar());
            body.addView(buildCategoryChips());

            cardsHost = new LinearLayout(context);
            cardsHost.setOrientation(LinearLayout.VERTICAL);
            body.addView(cardsHost, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            renderCards();

            ScrollView scroll = new ScrollView(context);
            scroll.setFillViewport(true);
            scroll.addView(body);
            return scroll;
        }

        private View buildHeader() {
            LinearLayout card = new LinearLayout(context);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(16), dp(14), dp(16), dp(14));

            GradientDrawable bg = new GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    p.dark
                            ? new int[]{0xFF1A1F2E, 0xFF14141B, 0xFF181422}
                            : new int[]{0xFFFFFFFF, 0xFFF4F6FB, 0xFFF7F2FA});
            bg.setCornerRadius(dp(20));
            bg.setStroke(Math.max(1, dp(1)), p.dark ? 0xFF282D3A : p.divider);
            card.setBackground(bg);

            LinearLayout.LayoutParams hlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hlp.bottomMargin = dp(12);
            card.setLayoutParams(hlp);

            ImageView badge = new ImageView(context);
            badge.setImageDrawable(new BrandBadgeDrawable());
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(46), dp(46));
            blp.setMarginEnd(dp(14));
            card.addView(badge, blp);

            LinearLayout textCol = new LinearLayout(context);
            textCol.setOrientation(LinearLayout.VERTICAL);

            LinearLayout titleRow = new LinearLayout(context);
            titleRow.setOrientation(LinearLayout.HORIZONTAL);
            titleRow.setGravity(Gravity.CENTER_VERTICAL);

            TextView name = new TextView(context);
            name.setText("FRgram");
            name.setTextColor(p.title);
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19);
            name.setTypeface(null, Typeface.BOLD);
            titleRow.addView(name);

            int availCount = 0;
            for (Entry e : ENTRIES) {
                if (isEntryAvailable(e)) availCount++;
            }

            TextView pill = new TextView(context);
            pill.setText(availCount + " active");
            pill.setTextColor(p.accent);
            pill.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
            pill.setTypeface(null, Typeface.BOLD);
            pill.setPadding(dp(8), dp(2), dp(8), dp(2));
            GradientDrawable pillBg = new GradientDrawable();
            pillBg.setColor((p.accent & 0x00FFFFFF) | 0x22000000);
            pillBg.setCornerRadius(dp(10));
            pillBg.setStroke(1, (p.accent & 0x00FFFFFF) | 0x55000000);
            pill.setBackground(pillBg);
            LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            plp.setMarginStart(dp(8));
            titleRow.addView(pill, plp);

            textCol.addView(titleRow);

            TextView ver = new TextView(context);
            ver.setText(VERSION_TEXT + "  •  Tap a card to preview");
            ver.setTextColor(p.summary);
            ver.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
            ver.setPadding(0, dp(3), 0, 0);
            textCol.addView(ver);

            card.addView(textCol, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            return card;
        }

        private View buildSearchBar() {
            LinearLayout wrap = new LinearLayout(context);
            wrap.setOrientation(LinearLayout.HORIZONTAL);
            wrap.setGravity(Gravity.CENTER_VERTICAL);
            wrap.setPadding(dp(14), dp(2), dp(12), dp(2));

            GradientDrawable bg = new GradientDrawable();
            bg.setColor(p.searchBg);
            bg.setCornerRadius(dp(22));
            bg.setStroke(Math.max(1, dp(1)), p.divider);
            wrap.setBackground(bg);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(12);
            wrap.setLayoutParams(lp);

            TextView icon = new TextView(context);
            icon.setText("⌕");
            icon.setTextColor(p.summary);
            icon.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
            icon.setPadding(0, 0, dp(8), dp(2));
            wrap.addView(icon);

            EditText search = new EditText(context);
            search.setHint("Search settings & previews...");
            search.setHintTextColor(p.summary);
            search.setTextColor(p.title);
            search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            search.setSingleLine(true);
            search.setBackground(null);
            search.setPadding(0, dp(10), 0, dp(10));
            wrap.addView(search, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView clearBtn = new TextView(context);
            clearBtn.setText("×");
            clearBtn.setTextColor(p.summary);
            clearBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
            clearBtn.setPadding(dp(8), dp(4), dp(4), dp(4));
            clearBtn.setVisibility(View.GONE);
            clearBtn.setOnClickListener(v -> search.setText(""));
            wrap.addView(clearBtn);

            search.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    query = s == null ? "" : s.toString().trim().toLowerCase(Locale.US);
                    clearBtn.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
                    renderCards();
                }
                @Override public void afterTextChanged(Editable s) {}
            });
            return wrap;
        }

        private View buildCategoryChips() {
            android.widget.HorizontalScrollView hsv = new android.widget.HorizontalScrollView(context);
            hsv.setHorizontalScrollBarEnabled(false);
            hsv.setOverScrollMode(View.OVER_SCROLL_NEVER);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            slp.bottomMargin = dp(12);
            hsv.setLayoutParams(slp);

            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(dp(2), dp(2), dp(2), dp(2));

            List<String> cats = new ArrayList<>();
            cats.add("All");
            for (Entry e : ENTRIES) {
                if (isEntryAvailable(e) && !cats.contains(e.category)) cats.add(e.category);
            }

            final List<TextView> chipViews = new ArrayList<>();
            for (final String cat : cats) {
                final TextView chip = new TextView(context);
                chip.setText(cat);
                chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                chip.setTypeface(null, Typeface.BOLD);
                chip.setPadding(dp(15), dp(7), dp(15), dp(7));
                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                clp.setMarginEnd(dp(8));
                chip.setLayoutParams(clp);
                chip.setOnClickListener(v -> {
                    activeCategory = cat;
                    for (int i = 0; i < chipViews.size(); i++) {
                        styleChip(chipViews.get(i), cats.get(i).equals(activeCategory));
                    }
                    renderCards();
                });
                styleChip(chip, cat.equals(activeCategory));
                chipViews.add(chip);
                row.addView(chip);
            }
            hsv.addView(row);
            return hsv;
        }

        private int categoryAccent(String category) {
            if ("Reels".equals(category)) return 0xFFEC4899;
            if ("Stories".equals(category)) return 0xFFF59E0B;
            if ("Feed".equals(category)) return 0xFF10B981;
            if ("Search".equals(category)) return 0xFF38BDF8;
            if ("Menus".equals(category)) return 0xFF8B5CF6;
            return p.accent;
        }

        private void styleChip(TextView chip, boolean selected) {
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(18));
            int accent = categoryAccent(chip.getText().toString());
            if (selected) {
                bg.setColor(accent);
            } else {
                bg.setColor(p.chipBg);
                bg.setStroke(1, p.divider);
            }
            chip.setBackground(bg);
            chip.setTextColor(selected ? 0xFFFFFFFF : p.title);
        }

        private void renderCards() {
            if (cardsHost == null) return;
            cardsHost.removeAllViews();

            Map<String, Map<String, List<Entry>>> grouped = new LinkedHashMap<>();
            for (Entry e : ENTRIES) {
                if (!isEntryAvailable(e)) continue;
                if (!"All".equals(activeCategory) && !activeCategory.equals(e.category)) continue;
                if (!query.isEmpty()) {
                    String hay = (e.category + " " + e.subCategory + " " + e.title + " " + e.summary + " " + e.details)
                            .toLowerCase(Locale.US);
                    if (!hay.contains(query)) continue;
                }
                Map<String, List<Entry>> subs = grouped.get(e.category);
                if (subs == null) {
                    subs = new LinkedHashMap<>();
                    grouped.put(e.category, subs);
                }
                List<Entry> items = subs.get(e.subCategory);
                if (items == null) {
                    items = new ArrayList<>();
                    subs.put(e.subCategory, items);
                }
                items.add(e);
            }

            if (grouped.isEmpty()) {
                TextView empty = new TextView(context);
                empty.setText("No matching settings.");
                empty.setTextColor(p.summary);
                empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                empty.setPadding(dp(4), dp(16), dp(4), dp(16));
                cardsHost.addView(empty);
                return;
            }

            for (Map.Entry<String, Map<String, List<Entry>>> cat : grouped.entrySet()) {
                int catColor = categoryAccent(cat.getKey());
                TextView catTitle = new TextView(context);
                catTitle.setText(cat.getKey().toUpperCase(Locale.US));
                catTitle.setTextColor(catColor);
                catTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
                catTitle.setTypeface(null, Typeface.BOLD);
                catTitle.setPadding(dp(4), dp(8), dp(4), dp(6));
                cardsHost.addView(catTitle);

                for (Map.Entry<String, List<Entry>> sub : cat.getValue().entrySet()) {
                    TextView subTitle = new TextView(context);
                    subTitle.setText(sub.getKey());
                    subTitle.setTextColor(catColor);
                    subTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
                    subTitle.setTypeface(null, Typeface.BOLD);
                    subTitle.setPadding(dp(4), dp(2), dp(4), dp(6));
                    cardsHost.addView(subTitle);

                    LinearLayout card = new LinearLayout(context);
                    card.setOrientation(LinearLayout.VERTICAL);
                    GradientDrawable cardBg = new GradientDrawable();
                    cardBg.setColor(p.card);
                    cardBg.setCornerRadius(dp(18));
                    cardBg.setStroke(Math.max(1, dp(1)), p.divider);
                    card.setBackground(cardBg);

                    List<Entry> items = sub.getValue();
                    for (int i = 0; i < items.size(); i++) {
                        if (i > 0) addDivider(card);
                        Entry e = items.get(i);
                        if (e.isAction) {
                            String actionSummary = e.summary;
                            if ("frost_theme".equals(e.key)) {
                                String cur = FrostedGlassMenus.getFrostTheme(context);
                                String label = "light".equals(cur) ? "Light"
                                        : ("auto".equals(cur) ? "Auto (match surface)"
                                        : ("solid".equals(cur) ? "Solid (Instagram theme)" : "Dark"));
                                actionSummary = "Current: " + label + " — Tap to change";
                            }
                            card.addView(buildActionRowWithDetails(
                                    e,
                                    actionSummary,
                                    v -> {
                                        if ("frost_theme".equals(e.key)) {
                                            showFrostThemePicker();
                                        }
                                    }
                            ));
                        } else {
                            card.addView(buildSwitchRow(e));
                        }
                    }

                    LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    clp.bottomMargin = dp(12);
                    cardsHost.addView(card, clp);
                }
            }
        }

        private View buildRowIcon(int iconKind, int color) {
            LinearLayout box = new LinearLayout(context);
            box.setGravity(Gravity.CENTER);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor((color & 0x00FFFFFF) | 0x22000000);
            bg.setCornerRadius(dp(12));
            bg.setStroke(1, (color & 0x00FFFFFF) | 0x44000000);
            box.setBackground(bg);

            ImageView iv = new ImageView(context);
            iv.setImageDrawable(new RowIconDrawable(iconKind, color));
            box.addView(iv, new LinearLayout.LayoutParams(dp(20), dp(20)));

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(38), dp(38));
            lp.setMarginEnd(dp(12));
            box.setLayoutParams(lp);
            return box;
        }

        private void addDivider(LinearLayout card) {
            View div = new View(context);
            div.setBackgroundColor(p.divider);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 1);
            dlp.setMarginStart(dp(64));
            card.addView(div, dlp);
        }

        private boolean isEntryUnread(Entry e) {
            if (e.updatedIn == null || e.updatedIn.isEmpty()) return false;
            String seen = context.getSharedPreferences("frgram_prefs", Context.MODE_PRIVATE)
                    .getString("read_feature_" + e.key, "");
            return !e.updatedIn.equals(seen);
        }

        private View buildUnreadDot(int color) {
            View dot = new View(context);
            GradientDrawable gd = new GradientDrawable();
            gd.setShape(GradientDrawable.OVAL);
            gd.setColor(color);
            dot.setBackground(gd);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(7), dp(7));
            lp.setMarginEnd(dp(8));
            dot.setLayoutParams(lp);
            return dot;
        }

        private void markEntryRead(Entry e, final View unreadDot, final LinearLayout row, int endPadDp) {
            if (e.updatedIn == null || e.updatedIn.isEmpty()) return;
            context.getSharedPreferences("frgram_prefs", Context.MODE_PRIVATE)
                    .edit()
                    .putString("read_feature_" + e.key, e.updatedIn)
                    .apply();
            if (unreadDot != null && unreadDot.getVisibility() == View.VISIBLE) {
                unreadDot.animate().alpha(0f).scaleX(0f).scaleY(0f).setDuration(160L)
                        .withEndAction(() -> {
                            unreadDot.setVisibility(View.GONE);
                            if (row != null) {
                                row.setPaddingRelative(dp(16), dp(14), dp(endPadDp), dp(14));
                            }
                        }).start();
            }
        }

        private View buildActionRowWithDetails(final Entry e, String actionSummary,
                                               final View.OnClickListener onActionClick) {
            int catColor = categoryAccent(e.category);
            final boolean unread = isEntryUnread(e);
            LinearLayout container = new LinearLayout(context);
            container.setOrientation(LinearLayout.VERTICAL);

            final LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPaddingRelative(dp(unread ? 10 : 16), dp(14), dp(16), dp(14));

            final View unreadDot = unread ? buildUnreadDot(catColor) : null;
            if (unreadDot != null) row.addView(unreadDot);

            row.addView(buildRowIcon(e.iconKind, catColor));

            LinearLayout textCol = new LinearLayout(context);
            textCol.setOrientation(LinearLayout.VERTICAL);

            TextView title = new TextView(context);
            title.setText(e.title);
            title.setTextColor(p.title);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            textCol.addView(title);

            TextView sum = new TextView(context);
            sum.setText(actionSummary);
            sum.setTextColor(p.summary);
            sum.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            sum.setPadding(0, dp(2), dp(8), 0);
            textCol.addView(sum);

            final TextView expandHint = new TextView(context);
            expandHint.setText("Details ▾");
            expandHint.setTextColor(catColor);
            expandHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            expandHint.setTypeface(Typeface.DEFAULT_BOLD);
            expandHint.setPadding(0, dp(4), dp(8), 0);
            textCol.addView(expandHint);

            row.addView(textCol, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView chevron = new TextView(context);
            chevron.setText("›");
            chevron.setTextColor(p.summary);
            chevron.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
            chevron.setPadding(dp(8), 0, 0, 0);
            row.addView(chevron);
            container.addView(row);

            final LinearLayout detailsBox = createDetailsBox(e);
            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.setMargins(dp(16), 0, dp(16), dp(14));
            container.addView(detailsBox, dlp);

            row.setOnClickListener(v -> {
                markEntryRead(e, unreadDot, row, 16);
                if (onActionClick != null) onActionClick.onClick(v);
            });
            expandHint.setOnClickListener(v -> {
                markEntryRead(e, unreadDot, row, 16);
                boolean show = detailsBox.getVisibility() != View.VISIBLE;
                detailsBox.setVisibility(show ? View.VISIBLE : View.GONE);
                expandHint.setText(show ? "Hide details ▴" : "Details ▾");
            });

            return container;
        }

        private LinearLayout createDetailsBox(Entry e) {
            LinearLayout detailsBox = new LinearLayout(context);
            detailsBox.setOrientation(LinearLayout.VERTICAL);
            detailsBox.setVisibility(View.GONE);
            GradientDrawable detailsBg = new GradientDrawable();
            detailsBg.setColor(p.dark ? 0xFF0A0B0F : 0xFFF5F7FB);
            detailsBg.setCornerRadius(dp(16));
            detailsBg.setStroke(1, p.divider);
            detailsBox.setBackground(detailsBg);
            detailsBox.setPadding(dp(12), dp(12), dp(12), dp(12));

            boolean darkFrost = FrostedGlassMenus.resolveDarkFrost(context, p.dark);
            PatchPreviewView preview = new PatchPreviewView(context, e.key, darkFrost);
            LinearLayout.LayoutParams pvp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            pvp.bottomMargin = dp(8);
            detailsBox.addView(preview, pvp);

            TextView detailsTv = new TextView(context);
            detailsTv.setText(e.details);
            detailsTv.setTextColor(p.summary);
            detailsTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            detailsTv.setLineSpacing(0f, 1.3f);
            detailsBox.addView(detailsTv);
            return detailsBox;
        }

        private View buildSwitchRow(final Entry e) {
            int catColor = categoryAccent(e.category);
            final boolean unread = isEntryUnread(e);
            LinearLayout container = new LinearLayout(context);
            container.setOrientation(LinearLayout.VERTICAL);

            final LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPaddingRelative(dp(unread ? 10 : 16), dp(14), dp(14), dp(14));

            final View unreadDot = unread ? buildUnreadDot(catColor) : null;
            if (unreadDot != null) row.addView(unreadDot);

            row.addView(buildRowIcon(e.iconKind, catColor));

            LinearLayout textCol = new LinearLayout(context);
            textCol.setOrientation(LinearLayout.VERTICAL);

            TextView title = new TextView(context);
            title.setText(e.title);
            title.setTextColor(p.title);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            textCol.addView(title);

            TextView sum = new TextView(context);
            sum.setText(e.summary);
            sum.setTextColor(p.summary);
            sum.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            sum.setPadding(0, dp(2), dp(8), 0);
            textCol.addView(sum);

            final TextView expandHint = new TextView(context);
            expandHint.setText("Details ▾");
            expandHint.setTextColor(catColor);
            expandHint.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11);
            expandHint.setTypeface(Typeface.DEFAULT_BOLD);
            expandHint.setPadding(0, dp(4), dp(8), 0);
            textCol.addView(expandHint);

            row.addView(textCol, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            final Switch sw = new Switch(context);
            boolean checked;
            if ("card_posts".equals(e.key)) {
                checked = CardPosts.isEnabled(context);
            } else if ("reels_row_enabled".equals(e.key)) {
                checked = HushGramRowFix.isReelsRowFixEnabled(context);
            } else if ("reels_long_press_fix".equals(e.key)) {
                checked = ReelsLongPressFix.isEnabled(context);
            } else if ("reels_fullscreen_exit_fix".equals(e.key)) {
                checked = ReelsOverlayPositionFix.isFullscreenExitEnabled(context);
            } else if ("reels_speed_hint_fix".equals(e.key)) {
                checked = ReelsOverlayPositionFix.isSpeedHintEnabled(context);
            } else if ("ask_before_refresh".equals(e.key)) {
                checked = FrgramRefreshConfirm.isEnabled(context);
            } else if ("rounded_explore_search_bar".equals(e.key)) {
                checked = ExploreSearchBarFix.isEnabled(context);
            } else if ("story_flyout_menu".equals(e.key)) {
                checked = StoryFlyoutMenu.isEnabled(context);
            } else if ("story_like_animation".equals(e.key)) {
                checked = StoryLikeAnimation.isEnabled(context);
            } else if ("comment_like_animation".equals(e.key)) {
                checked = CommentLikeAnimation.isEnabled(context);
            } else if ("reel_above_comments_fix".equals(e.key)) {
                checked = ReelAboveCommentsFix.isEnabled(context);
            } else if ("profile_cover".equals(e.key)) {
                checked = ProfileCover.isCoverEnabled(context);
            } else if ("floating_profile_tabs".equals(e.key)) {
                checked = ProfileCover.isTabsEnabled(context);
            } else if ("reels_auto_clear".equals(e.key)) {
                checked = ReelsAutoClear.isEnabled(context);
            } else if ("post_flyout_menu".equals(e.key)) {
                checked = StoryFlyoutMenu.isPostEnabled(context);
            } else if ("profile_follow_flyout_menu".equals(e.key)) {
                checked = StoryFlyoutMenu.isFollowEnabled(context);
            } else if ("profile_menu_cleanup".equals(e.key)) {
                checked = ProfileMenuCleanup.isEnabled(context);
            } else if ("feed_seekbar_fix".equals(e.key)) {
                checked = FeedSeekbarFix.isEnabled(context);
            } else if ("activity_bubble_size".equals(e.key)) {
                checked = ActivityBubbleSize.isEnabled(context);
            } else if ("ios_like_animation".equals(e.key)) {
                checked = IosLikeAnimation.isEnabled(context);
            } else if ("overlay_blur_fix".equals(e.key)) {
                checked = OverlayBlurFix.isEnabled(context);
            } else {
                checked = HushGramRowFix.isStoryMinimalReply(context);
            }
            sw.setChecked(checked);
            styleSwitch(sw);
            sw.setOnCheckedChangeListener((button, isChecked) -> {
                markEntryRead(e, unreadDot, row, 14);
                if ("card_posts".equals(e.key)) {
                    CardPosts.setEnabled(context, isChecked);
                } else if ("reels_row_enabled".equals(e.key)) {
                    HushGramRowFix.setReelsRowFixEnabled(context, isChecked);
                } else if ("reels_long_press_fix".equals(e.key)) {
                    ReelsLongPressFix.setEnabled(context, isChecked);
                } else if ("reels_fullscreen_exit_fix".equals(e.key)) {
                    ReelsOverlayPositionFix.setFullscreenExitEnabled(context, isChecked);
                } else if ("reels_speed_hint_fix".equals(e.key)) {
                    ReelsOverlayPositionFix.setSpeedHintEnabled(context, isChecked);
                } else if ("reels_auto_clear".equals(e.key)) {
                    ReelsAutoClear.setEnabled(context, isChecked);
                } else if ("story_minimal_reply".equals(e.key)) {
                    HushGramRowFix.setStoryMinimalReply(context, isChecked);
                } else if ("story_flyout_menu".equals(e.key)) {
                    StoryFlyoutMenu.setEnabled(context, isChecked);
                } else if ("story_like_animation".equals(e.key)) {
                    StoryLikeAnimation.setEnabled(context, isChecked);
                } else if ("comment_like_animation".equals(e.key)) {
                    CommentLikeAnimation.setEnabled(context, isChecked);
                } else if ("reel_above_comments_fix".equals(e.key)) {
                    ReelAboveCommentsFix.setEnabled(context, isChecked);
                } else if ("profile_cover".equals(e.key)) {
                    ProfileCover.setCoverEnabled(context, isChecked);
                } else if ("floating_profile_tabs".equals(e.key)) {
                    ProfileCover.setTabsEnabled(context, isChecked);
                } else if ("post_flyout_menu".equals(e.key)) {
                    StoryFlyoutMenu.setPostEnabled(context, isChecked);
                } else if ("profile_follow_flyout_menu".equals(e.key)) {
                    StoryFlyoutMenu.setFollowEnabled(context, isChecked);
                } else if ("profile_menu_cleanup".equals(e.key)) {
                    ProfileMenuCleanup.setEnabled(context, isChecked);
                } else if ("feed_seekbar_fix".equals(e.key)) {
                    FeedSeekbarFix.setEnabled(context, isChecked);
                } else if ("activity_bubble_size".equals(e.key)) {
                    ActivityBubbleSize.setEnabled(context, isChecked);
                } else if ("ios_like_animation".equals(e.key)) {
                    IosLikeAnimation.setEnabled(context, isChecked);
                } else if ("overlay_blur_fix".equals(e.key)) {
                    OverlayBlurFix.setEnabled(context, isChecked);
                } else if ("ask_before_refresh".equals(e.key)) {
                    FrgramRefreshConfirm.setEnabled(context, isChecked);
                } else if ("rounded_explore_search_bar".equals(e.key)) {
                    ExploreSearchBarFix.setEnabled(context, isChecked);
                }
            });
            if ("tab_bar_height".equals(e.key)) {
                sw.setVisibility(View.GONE);
            }
            row.addView(sw);
            container.addView(row);

            if ("tab_bar_height".equals(e.key)) {
                LinearLayout pickerRow = new LinearLayout(context);
                pickerRow.setOrientation(LinearLayout.HORIZONTAL);
                pickerRow.setGravity(Gravity.CENTER_VERTICAL);
                pickerRow.setPaddingRelative(dp(16), 0, dp(16), dp(12));

                TextView pickerLabel = new TextView(context);
                pickerLabel.setText("Bar height");
                pickerLabel.setTextColor(p.summary);
                pickerLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                pickerLabel.setTypeface(null, Typeface.BOLD);
                pickerRow.addView(pickerLabel, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                final android.widget.Spinner spinner = new android.widget.Spinner(
                        context, android.widget.Spinner.MODE_DROPDOWN);
                GradientDrawable spBg = new GradientDrawable();
                spBg.setColor(p.dark ? 0xFF1A1C24 : 0xFFEEF1F6);
                spBg.setCornerRadius(dp(10));
                spBg.setStroke(1, p.divider);
                spinner.setBackground(spBg);
                spinner.setPadding(dp(10), dp(6), dp(22), dp(6));
                if (Build.VERSION.SDK_INT >= 16) {
                    spinner.setPopupBackgroundDrawable(spBg.getConstantState() != null
                            ? spBg.getConstantState().newDrawable() : new ColorDrawable(p.card));
                }

                android.widget.ArrayAdapter<String> adapter = new android.widget.ArrayAdapter<String>(
                        context, android.R.layout.simple_spinner_item, TabBarHeightFix.MODE_LABELS) {
                    @Override
                    public View getView(int pos, View cv, ViewGroup parent) {
                        TextView tv = (TextView) super.getView(pos, cv, parent);
                        tv.setTextColor(p.title);
                        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                        tv.setTypeface(null, Typeface.BOLD);
                        return tv;
                    }

                    @Override
                    public View getDropDownView(int pos, View cv, ViewGroup parent) {
                        TextView tv = (TextView) super.getDropDownView(pos, cv, parent);
                        tv.setTextColor(p.title);
                        tv.setBackgroundColor(p.card);
                        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                        tv.setPadding(dp(14), dp(11), dp(14), dp(11));
                        return tv;
                    }
                };
                adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                spinner.setAdapter(adapter);
                spinner.setSelection(TabBarHeightFix.getMode(context), false);
                spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
                    private boolean first = true;
                    @Override
                    public void onItemSelected(android.widget.AdapterView<?> parent, View view, int pos, long id) {
                        if (first) {
                            first = false;
                            return;
                        }
                        markEntryRead(e, unreadDot, row, 14);
                        TabBarHeightFix.setMode(context, pos);
                    }
                    @Override
                    public void onNothingSelected(android.widget.AdapterView<?> parent) {}
                });

                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                pickerRow.addView(spinner, slp);
                container.addView(pickerRow);
            }

            if ("reels_auto_clear".equals(e.key)) {
                LinearLayout pickerRow = new LinearLayout(context);
                pickerRow.setOrientation(LinearLayout.HORIZONTAL);
                pickerRow.setGravity(Gravity.CENTER_VERTICAL);
                pickerRow.setPaddingRelative(dp(16), 0, dp(16), dp(12));

                TextView pickerLabel = new TextView(context);
                pickerLabel.setText("Clear after");
                pickerLabel.setTextColor(p.summary);
                pickerLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                pickerLabel.setTypeface(null, Typeface.BOLD);
                pickerRow.addView(pickerLabel, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                final android.widget.Spinner spinner = new android.widget.Spinner(
                        context, android.widget.Spinner.MODE_DROPDOWN);
                GradientDrawable spBg = new GradientDrawable();
                spBg.setColor(p.dark ? 0xFF1A1C24 : 0xFFEEF1F6);
                spBg.setCornerRadius(dp(10));
                spBg.setStroke(1, p.divider);
                spinner.setBackground(spBg);
                spinner.setPadding(dp(10), dp(6), dp(22), dp(6));
                if (Build.VERSION.SDK_INT >= 16) {
                    spinner.setPopupBackgroundDrawable(spBg.getConstantState() != null
                            ? spBg.getConstantState().newDrawable() : new ColorDrawable(p.card));
                }

                android.widget.ArrayAdapter<String> adapter = new android.widget.ArrayAdapter<String>(
                        context, android.R.layout.simple_spinner_item, ReelsAutoClear.DELAY_LABELS) {
                    @Override
                    public View getView(int pos, View cv, ViewGroup parent) {
                        TextView tv = (TextView) super.getView(pos, cv, parent);
                        tv.setTextColor(p.title);
                        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                        tv.setTypeface(null, Typeface.BOLD);
                        return tv;
                    }

                    @Override
                    public View getDropDownView(int pos, View cv, ViewGroup parent) {
                        TextView tv = (TextView) super.getDropDownView(pos, cv, parent);
                        tv.setTextColor(p.title);
                        tv.setBackgroundColor(p.card);
                        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                        tv.setPadding(dp(14), dp(11), dp(14), dp(11));
                        return tv;
                    }
                };
                adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                spinner.setAdapter(adapter);
                spinner.setSelection(ReelsAutoClear.getDelayIndex(context), false);
                spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
                    private boolean first = true;
                    @Override
                    public void onItemSelected(android.widget.AdapterView<?> parent, View view, int pos, long id) {
                        if (first) {
                            first = false;
                            return;
                        }
                        markEntryRead(e, unreadDot, row, 14);
                        ReelsAutoClear.setDelayIndex(context, pos);
                    }
                    @Override
                    public void onNothingSelected(android.widget.AdapterView<?> parent) {}
                });

                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                pickerRow.addView(spinner, slp);
                container.addView(pickerRow);
            }

            if ("activity_bubble_size".equals(e.key)) {
                LinearLayout pickerRow = new LinearLayout(context);
                pickerRow.setOrientation(LinearLayout.HORIZONTAL);
                pickerRow.setGravity(Gravity.CENTER_VERTICAL);
                pickerRow.setPaddingRelative(dp(16), 0, dp(16), dp(12));

                TextView pickerLabel = new TextView(context);
                pickerLabel.setText("Bubble size");
                pickerLabel.setTextColor(p.summary);
                pickerLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                pickerLabel.setTypeface(null, Typeface.BOLD);
                pickerRow.addView(pickerLabel, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                final android.widget.Spinner spinner = new android.widget.Spinner(
                        context, android.widget.Spinner.MODE_DROPDOWN);
                GradientDrawable spBg = new GradientDrawable();
                spBg.setColor(p.dark ? 0xFF1A1C24 : 0xFFEEF1F6);
                spBg.setCornerRadius(dp(10));
                spBg.setStroke(1, p.divider);
                spinner.setBackground(spBg);
                spinner.setPadding(dp(10), dp(6), dp(22), dp(6));
                if (Build.VERSION.SDK_INT >= 16) {
                    spinner.setPopupBackgroundDrawable(spBg.getConstantState() != null
                            ? spBg.getConstantState().newDrawable() : new ColorDrawable(p.card));
                }

                android.widget.ArrayAdapter<String> adapter = new android.widget.ArrayAdapter<String>(
                        context, android.R.layout.simple_spinner_item, ActivityBubbleSize.SIZE_LABELS) {
                    @Override
                    public View getView(int pos, View cv, ViewGroup parent) {
                        TextView tv = (TextView) super.getView(pos, cv, parent);
                        tv.setTextColor(p.title);
                        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                        tv.setTypeface(null, Typeface.BOLD);
                        return tv;
                    }

                    @Override
                    public View getDropDownView(int pos, View cv, ViewGroup parent) {
                        TextView tv = (TextView) super.getDropDownView(pos, cv, parent);
                        tv.setTextColor(p.title);
                        tv.setBackgroundColor(p.card);
                        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                        tv.setPadding(dp(14), dp(11), dp(14), dp(11));
                        return tv;
                    }
                };
                adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                spinner.setAdapter(adapter);
                final int initialIdx = ActivityBubbleSize.getSizeIndex(context);
                spinner.setSelection(initialIdx, false);
                spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
                    private boolean first = true;
                    @Override
                    public void onItemSelected(android.widget.AdapterView<?> parent, View view, int pos, long id) {
                        if (first) {
                            first = false;
                            return;
                        }
                        markEntryRead(e, unreadDot, row, 14);
                        ActivityBubbleSize.setSizeIndex(context, pos);
                    }
                    @Override
                    public void onNothingSelected(android.widget.AdapterView<?> parent) {}
                });

                LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                pickerRow.addView(spinner, slp);
                container.addView(pickerRow);
            }

            if ("ios_like_animation".equals(e.key)) {
                final LinearLayout pickersWrap = new LinearLayout(context);
                pickersWrap.setOrientation(LinearLayout.VERTICAL);

                // Row 1: Color mode selector (HushGram Gradient / Single, Custom Gradient / Single)
                LinearLayout modeRow = new LinearLayout(context);
                modeRow.setOrientation(LinearLayout.HORIZONTAL);
                modeRow.setGravity(Gravity.CENTER_VERTICAL);
                modeRow.setPaddingRelative(dp(16), 0, dp(16), dp(10));

                TextView modeLabel = new TextView(context);
                modeLabel.setText("Heart color");
                modeLabel.setTextColor(p.summary);
                modeLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                modeLabel.setTypeface(null, Typeface.BOLD);
                modeRow.addView(modeLabel, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                final android.widget.Spinner modeSpinner = new android.widget.Spinner(
                        context, android.widget.Spinner.MODE_DROPDOWN);
                GradientDrawable spBg1 = new GradientDrawable();
                spBg1.setColor(p.dark ? 0xFF1A1C24 : 0xFFEEF1F6);
                spBg1.setCornerRadius(dp(10));
                spBg1.setStroke(1, p.divider);
                modeSpinner.setBackground(spBg1);
                modeSpinner.setPadding(dp(10), dp(6), dp(22), dp(6));
                if (Build.VERSION.SDK_INT >= 16) {
                    modeSpinner.setPopupBackgroundDrawable(spBg1.getConstantState() != null
                            ? spBg1.getConstantState().newDrawable() : new ColorDrawable(p.card));
                }

                android.widget.ArrayAdapter<String> modeAdapter = new android.widget.ArrayAdapter<String>(
                        context, android.R.layout.simple_spinner_item, IosLikeAnimation.COLOR_MODE_LABELS) {
                    @Override public View getView(int pos, View cv, ViewGroup parent) {
                        TextView tv = (TextView) super.getView(pos, cv, parent);
                        tv.setTextColor(p.title);
                        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                        tv.setTypeface(null, Typeface.BOLD);
                        return tv;
                    }
                    @Override public View getDropDownView(int pos, View cv, ViewGroup parent) {
                        TextView tv = (TextView) super.getDropDownView(pos, cv, parent);
                        tv.setTextColor(p.title);
                        tv.setBackgroundColor(p.card);
                        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                        tv.setPadding(dp(14), dp(11), dp(14), dp(11));
                        return tv;
                    }
                };
                modeAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                modeSpinner.setAdapter(modeAdapter);
                modeRow.addView(modeSpinner, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                pickersWrap.addView(modeRow);

                // Row 2: Custom preset selector (visible for Custom Gradient or Custom Single)
                final LinearLayout presetRow = new LinearLayout(context);
                presetRow.setOrientation(LinearLayout.HORIZONTAL);
                presetRow.setGravity(Gravity.CENTER_VERTICAL);
                presetRow.setPaddingRelative(dp(16), 0, dp(16), dp(12));

                final TextView presetLabel = new TextView(context);
                presetLabel.setTextColor(p.summary);
                presetLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                presetLabel.setTypeface(null, Typeface.BOLD);
                presetRow.addView(presetLabel, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                final android.widget.Spinner presetSpinner = new android.widget.Spinner(
                        context, android.widget.Spinner.MODE_DROPDOWN);
                GradientDrawable spBg2 = new GradientDrawable();
                spBg2.setColor(p.dark ? 0xFF1A1C24 : 0xFFEEF1F6);
                spBg2.setCornerRadius(dp(10));
                spBg2.setStroke(1, p.divider);
                presetSpinner.setBackground(spBg2);
                presetSpinner.setPadding(dp(10), dp(6), dp(22), dp(6));
                if (Build.VERSION.SDK_INT >= 16) {
                    presetSpinner.setPopupBackgroundDrawable(spBg2.getConstantState() != null
                            ? spBg2.getConstantState().newDrawable() : new ColorDrawable(p.card));
                }
                presetRow.addView(presetSpinner, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                pickersWrap.addView(presetRow);

                final Runnable syncPresetUi = () -> {
                    int mode = IosLikeAnimation.getColorMode(context);
                    boolean isGrad = mode == IosLikeAnimation.MODE_CUSTOM_GRADIENT;
                    boolean isSingle = mode == IosLikeAnimation.MODE_CUSTOM_SINGLE;
                    if (!isGrad && !isSingle) {
                        presetRow.setVisibility(View.GONE);
                        return;
                    }
                    presetRow.setVisibility(View.VISIBLE);
                    presetLabel.setText(isGrad ? "Gradient" : "Color");
                    String[] labels = isGrad ? IosLikeAnimation.GRADIENT_LABELS : IosLikeAnimation.SINGLE_COLOR_LABELS;
                    android.widget.ArrayAdapter<String> pa = new android.widget.ArrayAdapter<String>(
                            context, android.R.layout.simple_spinner_item, labels) {
                        @Override public View getView(int pos, View cv, ViewGroup parent) {
                            TextView tv = (TextView) super.getView(pos, cv, parent);
                            tv.setTextColor(p.title);
                            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
                            tv.setTypeface(null, Typeface.BOLD);
                            return tv;
                        }
                        @Override public View getDropDownView(int pos, View cv, ViewGroup parent) {
                            TextView tv = (TextView) super.getDropDownView(pos, cv, parent);
                            tv.setTextColor(p.title);
                            tv.setBackgroundColor(p.card);
                            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
                            tv.setPadding(dp(14), dp(11), dp(14), dp(11));
                            return tv;
                        }
                    };
                    pa.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
                    presetSpinner.setAdapter(pa);
                    int sel = isGrad ? IosLikeAnimation.getGradientPreset(context) : IosLikeAnimation.getSinglePreset(context);
                    presetSpinner.setSelection(sel, false);
                    presetSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
                        private boolean first = true;
                        @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int pos, long id) {
                            if (first) { first = false; return; }
                            markEntryRead(e, unreadDot, row, 14);
                            if (isGrad) IosLikeAnimation.setGradientPreset(context, pos);
                            else IosLikeAnimation.setSinglePreset(context, pos);
                        }
                        @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
                    });
                };

                modeSpinner.setSelection(IosLikeAnimation.getColorMode(context), false);
                syncPresetUi.run();
                modeSpinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
                    private boolean first = true;
                    @Override public void onItemSelected(android.widget.AdapterView<?> parent, View view, int pos, long id) {
                        if (first) { first = false; return; }
                        markEntryRead(e, unreadDot, row, 14);
                        IosLikeAnimation.setColorMode(context, pos);
                        syncPresetUi.run();
                    }
                    @Override public void onNothingSelected(android.widget.AdapterView<?> parent) {}
                });

                container.addView(pickersWrap);
            }

            final LinearLayout detailsBox = createDetailsBox(e);

            LinearLayout.LayoutParams dlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            dlp.setMargins(dp(16), 0, dp(16), dp(14));
            container.addView(detailsBox, dlp);

            row.setOnClickListener(v -> {
                markEntryRead(e, unreadDot, row, 14);
                boolean show = detailsBox.getVisibility() != View.VISIBLE;
                detailsBox.setVisibility(show ? View.VISIBLE : View.GONE);
                expandHint.setText(show ? "Hide details ▴" : "Details ▾");
            });

            return container;
        }

        private void showFrostThemePicker() {
            final String[] values = new String[]{"dark", "light", "auto", "solid"};
            final String[] labels = new String[]{
                    "Dark (Frosted)",
                    "Light (Frosted)",
                    "Auto (Frosted)",
                    "Solid (Instagram theme)"
            };
            final String[] descs = new String[]{
                    "Live blurred dark glass surface with crisp white text",
                    "Live blurred light glass surface with dark text",
                    "Adapts frosted tint automatically to each surface",
                    "Opaque color matching Instagram's Dark, Light, or AMOLED theme"
            };
            String cur = FrostedGlassMenus.getFrostTheme(context);

            final Dialog dialog = new Dialog(context);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

            LinearLayout root = new LinearLayout(context);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setPadding(dp(18), dp(18), dp(18), dp(14));
            GradientDrawable rootBg = new GradientDrawable();
            rootBg.setColor(p.card);
            rootBg.setCornerRadius(dp(20));
            rootBg.setStroke(Math.max(1, dp(1)), p.divider);
            root.setBackground(rootBg);

            TextView heading = new TextView(context);
            heading.setText("Menu theme");
            heading.setTextColor(p.title);
            heading.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
            heading.setTypeface(Typeface.DEFAULT_BOLD);
            root.addView(heading);

            TextView subHeading = new TextView(context);
            subHeading.setText("Choose how flyout menus, popups, and pills appear");
            subHeading.setTextColor(p.summary);
            subHeading.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            subHeading.setPadding(0, dp(3), 0, dp(14));
            root.addView(subHeading);

            for (int i = 0; i < values.length; i++) {
                final String val = values[i];
                final boolean selected = val.equals(cur);

                LinearLayout optCard = new LinearLayout(context);
                optCard.setOrientation(LinearLayout.HORIZONTAL);
                optCard.setGravity(Gravity.CENTER_VERTICAL);
                optCard.setPadding(dp(12), dp(10), dp(12), dp(10));

                GradientDrawable optBg = new GradientDrawable();
                optBg.setCornerRadius(dp(14));
                if (selected) {
                    optBg.setColor((p.accent & 0x00FFFFFF) | 0x1A000000);
                    optBg.setStroke(Math.max(2, dp(2)), p.accent);
                } else {
                    optBg.setColor(p.dark ? 0x12FFFFFF : 0x08000000);
                    optBg.setStroke(1, p.divider);
                }
                optCard.setBackground(optBg);

                ThemeOptionPreviewView preview = new ThemeOptionPreviewView(context, val, p);
                LinearLayout.LayoutParams pvp = new LinearLayout.LayoutParams(dp(56), dp(46));
                pvp.setMarginEnd(dp(12));
                optCard.addView(preview, pvp);

                LinearLayout txtCol = new LinearLayout(context);
                txtCol.setOrientation(LinearLayout.VERTICAL);
                TextView optTitle = new TextView(context);
                optTitle.setText(labels[i]);
                optTitle.setTextColor(selected ? p.accent : p.title);
                optTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14.5f);
                optTitle.setTypeface(Typeface.DEFAULT_BOLD);
                txtCol.addView(optTitle);

                TextView optDesc = new TextView(context);
                optDesc.setText(descs[i]);
                optDesc.setTextColor(p.summary);
                optDesc.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
                optDesc.setPadding(0, dp(2), dp(6), 0);
                txtCol.addView(optDesc);
                optCard.addView(txtCol, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                RadioDotView radio = new RadioDotView(context, selected, p.accent, p.summary);
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(dp(20), dp(20));
                rlp.setMarginStart(dp(6));
                optCard.addView(radio, rlp);

                optCard.setOnClickListener(v -> {
                    FrostedGlassMenus.setFrostTheme(context, val);
                    dialog.dismiss();
                    renderCards();
                });

                LinearLayout.LayoutParams clp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                if (i + 1 < values.length) clp.bottomMargin = dp(8);
                root.addView(optCard, clp);
            }

            LinearLayout footer = new LinearLayout(context);
            footer.setGravity(Gravity.END);
            footer.setPadding(0, dp(10), 0, 0);
            TextView cancelBtn = new TextView(context);
            cancelBtn.setText("Cancel");
            cancelBtn.setTextColor(p.accent);
            cancelBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            cancelBtn.setTypeface(Typeface.DEFAULT_BOLD);
            cancelBtn.setPadding(dp(14), dp(8), dp(8), dp(4));
            cancelBtn.setOnClickListener(v -> dialog.dismiss());
            footer.addView(cancelBtn);
            root.addView(footer);

            dialog.setContentView(root);
            Window w = dialog.getWindow();
            if (w != null) {
                w.setBackgroundDrawable(new ColorDrawable(0));
                int screenW = context.getResources().getDisplayMetrics().widthPixels;
                w.setLayout(Math.min(dp(380), Math.round(screenW * 0.92f)),
                        ViewGroup.LayoutParams.WRAP_CONTENT);
            }
            dialog.show();
        }

        private View buildActionRow(String titleText, String summaryText, int iconKind, View.OnClickListener click) {
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPaddingRelative(dp(16), dp(14), dp(16), dp(14));
            row.setBackground(new RippleDrawable(
                    ColorStateList.valueOf((p.summary & 0x00FFFFFF) | 0x33000000),
                    null, new ColorDrawable(0xFFFFFFFF)));
            row.setOnClickListener(click);

            row.addView(buildRowIcon(iconKind, p.accent));

            LinearLayout textCol = new LinearLayout(context);
            textCol.setOrientation(LinearLayout.VERTICAL);

            TextView title = new TextView(context);
            title.setText(titleText);
            title.setTextColor(p.accent);
            title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            title.setTypeface(null, Typeface.BOLD);
            textCol.addView(title);

            TextView sum = new TextView(context);
            sum.setText(summaryText);
            sum.setTextColor(p.summary);
            sum.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            sum.setPadding(0, dp(2), dp(8), 0);
            textCol.addView(sum);

            row.addView(textCol, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            ImageView chevron = new ImageView(context);
            chevron.setImageDrawable(new ChevronDrawable(p.summary, dp(2)));
            row.addView(chevron, new LinearLayout.LayoutParams(dp(14), dp(20)));
            return row;
        }

        private LinearLayout buildRestartBar(final Activity activity) {
            LinearLayout bar = new LinearLayout(activity);
            bar.setOrientation(LinearLayout.HORIZONTAL);
            bar.setGravity(Gravity.CENTER_VERTICAL);
            bar.setBackgroundColor(p.card);
            bar.setPadding(dp(16), dp(12), dp(16), dp(12));

            TextView msg = new TextView(activity);
            msg.setText("Restart Instagram to apply changes.");
            msg.setTextColor(p.title);
            msg.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            bar.addView(msg, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView restartBtn = new TextView(activity);
            restartBtn.setText("Restart now");
            restartBtn.setTextColor(0xFFFFFFFF);
            restartBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            restartBtn.setTypeface(null, Typeface.BOLD);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(p.accent);
            bg.setCornerRadius(dp(16));
            restartBtn.setBackground(bg);
            restartBtn.setPadding(dp(14), dp(7), dp(14), dp(7));
            restartBtn.setOnClickListener(v -> restartApp(activity));
            bar.addView(restartBtn);
            return bar;
        }

        private void restartApp(Activity activity) {
            try {
                Intent launch = activity.getPackageManager()
                        .getLaunchIntentForPackage(activity.getPackageName());
                if (launch != null) {
                    launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    activity.startActivity(launch);
                }
                activity.finishAffinity();
                Runtime.getRuntime().exit(0);
            } catch (Throwable ignored) {}
        }

        private void styleSwitch(Switch sw) {
            ColorStateList track = new ColorStateList(
                    new int[][]{new int[]{android.R.attr.state_checked}, new int[]{}},
                    new int[]{p.accent, p.dark ? 0xFF3A3A3C : 0xFFD1D5DB}
            );
            ColorStateList thumb = ColorStateList.valueOf(0xFFFFFFFF);
            sw.setTrackTintList(track);
            sw.setThumbTintList(thumb);
        }

        private int dp(int value) {
            return Math.round(TypedValue.applyDimension(
                    TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics()));
        }
    }

    private static final class BrandBadgeDrawable extends Drawable {
        private final Paint bg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fg = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF rect = new android.graphics.RectF();

        BrandBadgeDrawable() {
            rim.setStyle(Paint.Style.STROKE);
            rim.setColor(0x55FFFFFF);
            fg.setColor(0xFFFFFFFF);
            fg.setTextAlign(Paint.Align.CENTER);
            fg.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        }

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            float r = b.width() * 0.28f;
            rect.set(b.left, b.top, b.right, b.bottom);

            bg.setShader(new android.graphics.LinearGradient(
                    b.left, b.top, b.right, b.bottom,
                    new int[]{0xFF6366F1, 0xFFEC4899, 0xFFF59E0B},
                    new float[]{0f, 0.56f, 1f},
                    android.graphics.Shader.TileMode.CLAMP));
            c.drawRoundRect(rect, r, r, bg);
            bg.setShader(null);

            sheen.setShader(new android.graphics.LinearGradient(
                    b.left, b.top, b.left, b.top + b.height() * 0.52f,
                    0x44FFFFFF, 0x00FFFFFF,
                    android.graphics.Shader.TileMode.CLAMP));
            c.drawRoundRect(rect, r, r, sheen);
            sheen.setShader(null);

            float sw = Math.max(1.2f, b.width() * 0.025f);
            rim.setStrokeWidth(sw);
            rect.inset(sw * 0.5f, sw * 0.5f);
            c.drawRoundRect(rect, r - sw * 0.5f, r - sw * 0.5f, rim);

            fg.setTextSize(b.height() * 0.42f);
            fg.setShadowLayer(b.width() * 0.08f, 0f, b.height() * 0.03f, 0x55000000);
            Paint.FontMetrics fm = fg.getFontMetrics();
            float y = b.exactCenterY() - (fm.ascent + fm.descent) / 2f;
            c.drawText("FR", b.exactCenterX(), y, fg);
        }

        @Override public void setAlpha(int alpha) { bg.setAlpha(alpha); sheen.setAlpha(alpha); rim.setAlpha(alpha); fg.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { bg.setColorFilter(cf); fg.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class BackArrowDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        BackArrowDrawable(int color, float stroke) {
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(stroke);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            float s = b.width() * 0.21f;
            path.reset();
            path.moveTo(cx + s * 0.9f, cy);
            path.lineTo(cx - s * 0.9f, cy);
            path.moveTo(cx - s * 0.15f, cy - s * 0.78f);
            path.lineTo(cx - s * 0.92f, cy);
            path.lineTo(cx - s * 0.15f, cy + s * 0.78f);
            c.drawPath(path, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class RowIconDrawable extends Drawable {
        private final int kind;
        private final int color;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF rect = new android.graphics.RectF();
        private final Path path = new Path();

        RowIconDrawable(int kind, int color) {
            this.kind = kind;
            this.color = color;
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            fill.setStyle(Paint.Style.FILL);
        }

        private int soft(int alpha) {
            return (color & 0x00FFFFFF) | (alpha << 24);
        }

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            float s = b.width() / 24f;
            float ox = b.left;
            float oy = b.top;
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.85f * s);
            fill.setColor(soft(0x38));

            if (kind == ICON_LOCK) {
                rect.set(ox + 5f * s, oy + 10.5f * s, ox + 19f * s, oy + 20.5f * s);
                c.drawRoundRect(rect, 3f * s, 3f * s, fill);
                c.drawRoundRect(rect, 3f * s, 3f * s, paint);
                rect.set(ox + 8f * s, oy + 4f * s, ox + 16f * s, oy + 14.5f * s);
                c.drawArc(rect, 180f, 180f, false, paint);
                c.drawLine(ox + 8f * s, oy + 9.2f * s, ox + 8f * s, oy + 10.5f * s, paint);
                c.drawLine(ox + 16f * s, oy + 9.2f * s, ox + 16f * s, oy + 10.5f * s, paint);
                fill.setColor(color);
                c.drawCircle(ox + 12f * s, oy + 15.5f * s, 1.3f * s, fill);
            } else if (kind == ICON_SLIDERS) {
                // Media seekbar track + glowing thumb + bottom toggle circle
                c.drawLine(ox + 4f * s, oy + 13.5f * s, ox + 20f * s, oy + 13.5f * s, paint);
                paint.setColor(soft(0x55));
                c.drawLine(ox + 12f * s, oy + 13.5f * s, ox + 20f * s, oy + 13.5f * s, paint);
                paint.setColor(color);
                fill.setColor(color);
                c.drawCircle(ox + 11.5f * s, oy + 13.5f * s, 2.7f * s, fill);
                // Top seekbar toggle button pill + mini handle lines
                rect.set(ox + 4f * s, oy + 4.5f * s, ox + 11f * s, oy + 9.5f * s);
                fill.setColor(soft(0x38));
                c.drawRoundRect(rect, 2.5f * s, 2.5f * s, fill);
                c.drawRoundRect(rect, 2.5f * s, 2.5f * s, paint);
                fill.setColor(color);
                c.drawCircle(ox + 17.5f * s, oy + 7f * s, 2.1f * s, fill);
                c.drawLine(ox + 6f * s, oy + 18.2f * s, ox + 18f * s, oy + 18.2f * s, paint);
            } else if (kind == ICON_BUBBLES) {
                // Layered activity bubbles: large, medium, small dot
                fill.setColor(soft(0x3A));
                c.drawCircle(ox + 8.5f * s, oy + 13.5f * s, 4.8f * s, fill);
                c.drawCircle(ox + 8.5f * s, oy + 13.5f * s, 4.8f * s, paint);
                c.drawCircle(ox + 16.5f * s, oy + 8.2f * s, 3.3f * s, fill);
                c.drawCircle(ox + 16.5f * s, oy + 8.2f * s, 3.3f * s, paint);
                fill.setColor(color);
                c.drawCircle(ox + 17.8f * s, oy + 16.8f * s, 1.9f * s, fill);
            } else if (kind == ICON_HEART) {
                // Crisp smooth heart with subtle tinted fill + sparkle dot
                path.reset();
                path.moveTo(ox + 12f * s, oy + 19.6f * s);
                path.cubicTo(ox + 12f * s, oy + 19.6f * s, ox + 4.2f * s, oy + 14.3f * s, ox + 4.2f * s, oy + 9.2f * s);
                path.cubicTo(ox + 4.2f * s, oy + 6.4f * s, ox + 6.4f * s, oy + 4.5f * s, ox + 8.8f * s, oy + 4.5f * s);
                path.cubicTo(ox + 10.4f * s, oy + 4.5f * s, ox + 11.4f * s, oy + 5.4f * s, ox + 12f * s, oy + 6.6f * s);
                path.cubicTo(ox + 12.6f * s, oy + 5.4f * s, ox + 13.6f * s, oy + 4.5f * s, ox + 15.2f * s, oy + 4.5f * s);
                path.cubicTo(ox + 17.6f * s, oy + 4.5f * s, ox + 19.8f * s, oy + 6.4f * s, ox + 19.8f * s, oy + 9.2f * s);
                path.cubicTo(ox + 19.8f * s, oy + 14.3f * s, ox + 12f * s, oy + 19.6f * s, ox + 12f * s, oy + 19.6f * s);
                path.close();
                fill.setColor(soft(0x4A));
                c.drawPath(path, fill);
                c.drawPath(path, paint);
                fill.setColor(color);
                c.drawCircle(ox + 19.6f * s, oy + 4.6f * s, 1.3f * s, fill);
            } else if (kind == ICON_BLUR_REPLAY) {
                // Rounded replay pill + circular arc + crisp centered play triangle
                rect.set(ox + 3.8f * s, oy + 4.5f * s, ox + 20.2f * s, oy + 19.5f * s);
                fill.setColor(soft(0x2E));
                c.drawRoundRect(rect, 5.5f * s, 5.5f * s, fill);
                rect.set(ox + 6.8f * s, oy + 6.8f * s, ox + 17.2f * s, oy + 17.2f * s);
                c.drawArc(rect, -60f, 290f, false, paint);
                path.reset();
                path.moveTo(ox + 10.6f * s, oy + 9.8f * s);
                path.lineTo(ox + 14.6f * s, oy + 12f * s);
                path.lineTo(ox + 10.6f * s, oy + 14.2f * s);
                path.close();
                fill.setColor(color);
                c.drawPath(path, fill);
            } else if (kind == ICON_REFRESH) {
                // Frosted pill refresh arc + crisp arrow + mini pill base
                rect.set(ox + 3.5f * s, oy + 4.2f * s, ox + 20.5f * s, oy + 19.8f * s);
                fill.setColor(soft(0x28));
                c.drawRoundRect(rect, 7.8f * s, 7.8f * s, fill);
                rect.set(ox + 7.2f * s, oy + 7.2f * s, ox + 16.8f * s, oy + 16.8f * s);
                c.drawArc(rect, 35f, 275f, false, paint);
                c.drawLine(ox + 15.6f * s, oy + 8.6f * s, ox + 12.6f * s, oy + 8.8f * s, paint);
                c.drawLine(ox + 15.6f * s, oy + 8.6f * s, ox + 15.4f * s, oy + 5.6f * s, paint);
            } else if (kind == ICON_REELS_ROW) {
                // 3 action circles + solid alignment pill bar underneath
                fill.setColor(soft(0x38));
                for (int i = 0; i < 3; i++) {
                    float cx = ox + (6f + i * 6f) * s;
                    c.drawCircle(cx, oy + 9.2f * s, 2.3f * s, fill);
                    c.drawCircle(cx, oy + 9.2f * s, 2.3f * s, paint);
                }
                rect.set(ox + 3.5f * s, oy + 15.5f * s, ox + 20.5f * s, oy + 18.8f * s);
                fill.setColor(color);
                c.drawRoundRect(rect, 1.6f * s, 1.6f * s, fill);
            } else if (kind == ICON_LONG_PRESS) {
                // Fan-out arch of 4 discs around a central touch ring
                double[] deg = {-52.0, -18.0, 18.0, 52.0};
                fill.setColor(soft(0x38));
                for (int i = 0; i < deg.length; i++) {
                    double rad = Math.toRadians(deg[i]);
                    float cx = ox + 12f * s + (float) (Math.sin(rad) * 8.1f * s);
                    float cy = oy + 15.8f * s - (float) (Math.cos(rad) * 8.1f * s);
                    c.drawCircle(cx, cy, (i == 1 ? 2.4f : 1.9f) * s, fill);
                    c.drawCircle(cx, cy, (i == 1 ? 2.4f : 1.9f) * s, paint);
                }
                fill.setColor(color);
                c.drawCircle(ox + 12f * s, oy + 16.5f * s, 2.2f * s, fill);
            } else if (kind == ICON_FULLSCREEN_EXIT) {
                // Soft inner frame + 4 crisp inward corner brackets
                rect.set(ox + 7.5f * s, oy + 7.5f * s, ox + 16.5f * s, oy + 16.5f * s);
                fill.setColor(soft(0x2B));
                c.drawRoundRect(rect, 2f * s, 2f * s, fill);
                c.drawLine(ox + 4.5f * s, oy + 9f * s, ox + 9f * s, oy + 9f * s, paint);
                c.drawLine(ox + 9f * s, oy + 4.5f * s, ox + 9f * s, oy + 9f * s, paint);
                c.drawLine(ox + 15f * s, oy + 9f * s, ox + 19.5f * s, oy + 9f * s, paint);
                c.drawLine(ox + 15f * s, oy + 4.5f * s, ox + 15f * s, oy + 9f * s, paint);
                c.drawLine(ox + 4.5f * s, oy + 15f * s, ox + 9f * s, oy + 15f * s, paint);
                c.drawLine(ox + 9f * s, oy + 15f * s, ox + 9f * s, oy + 19.5f * s, paint);
                c.drawLine(ox + 15f * s, oy + 15f * s, ox + 19.5f * s, oy + 15f * s, paint);
                c.drawLine(ox + 15f * s, oy + 15f * s, ox + 15f * s, oy + 19.5f * s, paint);
            } else if (kind == ICON_SPEED_2X) {
                // Fast-forward double triangles with tinted fill
                fill.setColor(soft(0x3D));
                path.reset();
                path.moveTo(ox + 4.2f * s, oy + 7.5f * s);
                path.lineTo(ox + 10.8f * s, oy + 12f * s);
                path.lineTo(ox + 4.2f * s, oy + 16.5f * s);
                path.close();
                c.drawPath(path, fill);
                c.drawPath(path, paint);

                path.reset();
                path.moveTo(ox + 12.2f * s, oy + 7.5f * s);
                path.lineTo(ox + 18.8f * s, oy + 12f * s);
                path.lineTo(ox + 12.2f * s, oy + 16.5f * s);
                path.close();
                c.drawPath(path, fill);
                c.drawPath(path, paint);
            } else if (kind == ICON_STORY_MSG) {
                // Minimal story message bubble + subtle reply line
                path.reset();
                rect.set(ox + 4f * s, oy + 5f * s, ox + 20f * s, oy + 16.8f * s);
                fill.setColor(soft(0x35));
                c.drawRoundRect(rect, 3.8f * s, 3.8f * s, fill);
                c.drawRoundRect(rect, 3.8f * s, 3.8f * s, paint);
                c.drawLine(ox + 8f * s, oy + 10.9f * s, ox + 16f * s, oy + 10.9f * s, paint);
                c.drawLine(ox + 8.5f * s, oy + 16.8f * s, ox + 6f * s, oy + 19.6f * s, paint);
                c.drawLine(ox + 6f * s, oy + 19.6f * s, ox + 11.2f * s, oy + 16.8f * s, paint);
            } else if (kind == ICON_STORY_MENU) {
                // Story ring + floating frosted flyout card
                fill.setColor(soft(0x2E));
                c.drawCircle(ox + 7.5f * s, oy + 8.5f * s, 3.5f * s, fill);
                c.drawCircle(ox + 7.5f * s, oy + 8.5f * s, 3.5f * s, paint);
                rect.set(ox + 11f * s, oy + 10f * s, ox + 20.5f * s, oy + 20f * s);
                fill.setColor(soft(0x3B));
                c.drawRoundRect(rect, 2.8f * s, 2.8f * s, fill);
                c.drawRoundRect(rect, 2.8f * s, 2.8f * s, paint);
                c.drawLine(ox + 13.8f * s, oy + 13.5f * s, ox + 17.8f * s, oy + 13.5f * s, paint);
                c.drawLine(ox + 13.8f * s, oy + 16.7f * s, ox + 17.8f * s, oy + 16.7f * s, paint);
            } else if (kind == ICON_SEARCH_USER) {
                // Pill-shaped search bar containing magnifying glass
                rect.set(ox + 2.8f * s, oy + 6.5f * s, ox + 21.2f * s, oy + 17.5f * s);
                fill.setColor(soft(0x30));
                c.drawRoundRect(rect, 5.5f * s, 5.5f * s, fill);
                c.drawRoundRect(rect, 5.5f * s, 5.5f * s, paint);
                c.drawCircle(ox + 9.2f * s, oy + 11.7f * s, 2.6f * s, paint);
                c.drawLine(ox + 11.1f * s, oy + 13.6f * s, ox + 13.2f * s, oy + 15.6f * s, paint);
                c.drawLine(ox + 15.5f * s, oy + 12f * s, ox + 18.2f * s, oy + 12f * s, paint);
            } else if (kind == ICON_THEME) {
                // Layered frosted glass cards with contrast tint
                rect.set(ox + 3.8f * s, oy + 3.8f * s, ox + 14.8f * s, oy + 14.8f * s);
                fill.setColor(soft(0x28));
                c.drawRoundRect(rect, 3.2f * s, 3.2f * s, fill);
                c.drawRoundRect(rect, 3.2f * s, 3.2f * s, paint);
                rect.set(ox + 9.2f * s, oy + 9.2f * s, ox + 20.2f * s, oy + 20.2f * s);
                fill.setColor(soft(0x52));
                c.drawRoundRect(rect, 3.2f * s, 3.2f * s, fill);
                c.drawRoundRect(rect, 3.2f * s, 3.2f * s, paint);
            } else if (kind == ICON_POST_MENU) {
                // Post card + anchored flyout card
                rect.set(ox + 3.8f * s, oy + 4.5f * s, ox + 20.2f * s, oy + 19.5f * s);
                fill.setColor(soft(0x2C));
                c.drawRoundRect(rect, 3.4f * s, 3.4f * s, fill);
                c.drawRoundRect(rect, 3.4f * s, 3.4f * s, paint);
                c.drawLine(ox + 7.5f * s, oy + 9.2f * s, ox + 16.5f * s, oy + 9.2f * s, paint);
                c.drawLine(ox + 7.5f * s, oy + 13f * s, ox + 16.5f * s, oy + 13f * s, paint);
                c.drawLine(ox + 7.5f * s, oy + 16.8f * s, ox + 12.8f * s, oy + 16.8f * s, paint);
            } else if (kind == ICON_FOLLOW_MENU) {
                // Person silhouette + dropdown chevron
                fill.setColor(soft(0x3B));
                c.drawCircle(ox + 9.2f * s, oy + 8.3f * s, 3.3f * s, fill);
                c.drawCircle(ox + 9.2f * s, oy + 8.3f * s, 3.3f * s, paint);
                rect.set(ox + 4.2f * s, oy + 14f * s, ox + 14.2f * s, oy + 21f * s);
                c.drawArc(rect, 185f, 170f, false, paint);
                c.drawLine(ox + 15.2f * s, oy + 11.4f * s, ox + 17.8f * s, oy + 14.2f * s, paint);
                c.drawLine(ox + 17.8f * s, oy + 14.2f * s, ox + 20.4f * s, oy + 11.4f * s, paint);
            } else if (kind == ICON_CLEAN_MENU) {
                // Menu lines + tinted circular check badge
                c.drawLine(ox + 4.2f * s, oy + 7.2f * s, ox + 15.5f * s, oy + 7.2f * s, paint);
                c.drawLine(ox + 4.2f * s, oy + 12f * s, ox + 12.5f * s, oy + 12f * s, paint);
                c.drawLine(ox + 4.2f * s, oy + 16.8f * s, ox + 10.2f * s, oy + 16.8f * s, paint);
                fill.setColor(soft(0x42));
                c.drawCircle(ox + 17.2f * s, oy + 15.8f * s, 4.1f * s, fill);
                c.drawCircle(ox + 17.2f * s, oy + 15.8f * s, 4.1f * s, paint);
                c.drawLine(ox + 15.2f * s, oy + 15.8f * s, ox + 16.6f * s, oy + 17.2f * s, paint);
                c.drawLine(ox + 16.6f * s, oy + 17.2f * s, ox + 19.2f * s, oy + 14.4f * s, paint);
            } else if (kind == ICON_CARD_POSTS) {
                // Rounded card frame with landscape photo & subtle action line
                rect.set(ox + 3.5f * s, oy + 3.2f * s, ox + 20.5f * s, oy + 20.8f * s);
                fill.setColor(soft(0x2E));
                c.drawRoundRect(rect, 4.2f * s, 4.2f * s, fill);
                c.drawRoundRect(rect, 4.2f * s, 4.2f * s, paint);
                rect.set(ox + 6.0f * s, oy + 5.8f * s, ox + 18.0f * s, oy + 14.5f * s);
                fill.setColor(soft(0x45));
                c.drawRoundRect(rect, 2.2f * s, 2.2f * s, fill);
                c.drawRoundRect(rect, 2.2f * s, 2.2f * s, paint);
                c.drawLine(ox + 6.4f * s, oy + 17.6f * s, ox + 12.6f * s, oy + 17.6f * s, paint);
                fill.setColor(paint.getColor());
                c.drawCircle(ox + 16.5f * s, oy + 17.6f * s, 1.15f * s, fill);
            } else if (kind == ICON_COMMENTS_REEL) {
                // Landscape reel box sitting flush above rounded comment sheet
                rect.set(ox + 3.5f * s, oy + 4.0f * s, ox + 20.5f * s, oy + 11.4f * s);
                fill.setColor(soft(0x45));
                c.drawRoundRect(rect, 2.2f * s, 2.2f * s, fill);
                c.drawRoundRect(rect, 2.2f * s, 2.2f * s, paint);
                rect.set(ox + 3.5f * s, oy + 11.8f * s, ox + 20.5f * s, oy + 20.4f * s);
                fill.setColor(soft(0x2A));
                c.drawRoundRect(rect, 2.6f * s, 2.6f * s, fill);
                c.drawRoundRect(rect, 2.6f * s, 2.6f * s, paint);
                c.drawLine(ox + 9.2f * s, oy + 14.2f * s, ox + 14.8f * s, oy + 14.2f * s, paint);
                c.drawLine(ox + 6.8f * s, oy + 17.3f * s, ox + 17.2f * s, oy + 17.3f * s, paint);
            } else if (kind == ICON_TAB_BAR_HEIGHT) {
                // Vertical resize arrows above a glass nav bar pill
                c.drawLine(ox + 12f * s, oy + 3.4f * s, ox + 12f * s, oy + 11.2f * s, paint);
                c.drawLine(ox + 9.6f * s, oy + 5.8f * s, ox + 12f * s, oy + 3.4f * s, paint);
                c.drawLine(ox + 14.4f * s, oy + 5.8f * s, ox + 12f * s, oy + 3.4f * s, paint);
                c.drawLine(ox + 9.6f * s, oy + 8.8f * s, ox + 12f * s, oy + 11.2f * s, paint);
                c.drawLine(ox + 14.4f * s, oy + 8.8f * s, ox + 12f * s, oy + 11.2f * s, paint);
                rect.set(ox + 3.2f * s, oy + 13.8f * s, ox + 20.8f * s, oy + 20.4f * s);
                fill.setColor(soft(0x45));
                c.drawRoundRect(rect, 3.3f * s, 3.3f * s, fill);
                c.drawRoundRect(rect, 3.3f * s, 3.3f * s, paint);
                fill.setColor(paint.getColor());
                c.drawCircle(ox + 7.4f * s, oy + 17.1f * s, 1.15f * s, fill);
                c.drawCircle(ox + 12f * s, oy + 17.1f * s, 1.15f * s, fill);
                c.drawCircle(ox + 16.6f * s, oy + 17.1f * s, 1.15f * s, fill);
            } else if (kind == ICON_PROFILE_COVER) {
                // Faded cover banner with overlapping avatar and name line
                rect.set(ox + 3f * s, oy + 4f * s, ox + 21f * s, oy + 13.5f * s);
                fill.setColor(soft(0x45));
                c.drawRoundRect(rect, 3f * s, 3f * s, fill);
                c.drawRoundRect(rect, 3f * s, 3f * s, paint);
                // Little mountain/photo arc inside cover
                path.reset();
                path.moveTo(ox + 6.5f * s, oy + 11.8f * s);
                path.lineTo(ox + 10.2f * s, oy + 7.8f * s);
                path.lineTo(ox + 13.2f * s, oy + 10.6f * s);
                path.lineTo(ox + 15.5f * s, oy + 8.6f * s);
                path.lineTo(ox + 17.8f * s, oy + 11.8f * s);
                c.drawPath(path, paint);
                // Overlapping profile avatar circle
                fill.setColor(soft(0x55));
                c.drawCircle(ox + 7.6f * s, oy + 15.8f * s, 3.2f * s, fill);
                c.drawCircle(ox + 7.6f * s, oy + 15.8f * s, 3.2f * s, paint);
                // Name & bio lines beside avatar
                c.drawLine(ox + 12.8f * s, oy + 16.2f * s, ox + 19.6f * s, oy + 16.2f * s, paint);
                c.drawLine(ox + 12.8f * s, oy + 19.0f * s, ox + 17.6f * s, oy + 19.0f * s, paint);
            } else if (kind == ICON_PROFILE_TABS) {
                // Floating frosted pill bar with active tab capsule
                rect.set(ox + 2.8f * s, oy + 8.2f * s, ox + 21.2f * s, oy + 16.2f * s);
                fill.setColor(soft(0x38));
                c.drawRoundRect(rect, 4f * s, 4f * s, fill);
                c.drawRoundRect(rect, 4f * s, 4f * s, paint);
                // Active capsule around first tab
                rect.set(ox + 4.3f * s, oy + 9.7f * s, ox + 8.5f * s, oy + 14.7f * s);
                fill.setColor(soft(0x66));
                c.drawRoundRect(rect, 2.5f * s, 2.5f * s, fill);
                // 4 tab dots inside pill
                fill.setColor(paint.getColor());
                c.drawCircle(ox + 6.4f * s, oy + 12.2f * s, 1.15f * s, fill);
                c.drawCircle(ox + 10.6f * s, oy + 12.2f * s, 1.0f * s, fill);
                c.drawCircle(ox + 14.2f * s, oy + 12.2f * s, 1.0f * s, fill);
                c.drawCircle(ox + 17.8f * s, oy + 12.2f * s, 1.0f * s, fill);
            } else if (kind == ICON_REELS_CLEAR) {
                // Reel frame with faded-out action buttons and clean progress line
                rect.set(ox + 3.8f * s, oy + 3f * s, ox + 20.2f * s, oy + 21f * s);
                fill.setColor(soft(0x30));
                c.drawRoundRect(rect, 3.2f * s, 3.2f * s, fill);
                c.drawRoundRect(rect, 3.2f * s, 3.2f * s, paint);
                // Small faded timer/eye circle at top-left
                c.drawCircle(ox + 8.4f * s, oy + 8.0f * s, 2.2f * s, paint);
                c.drawLine(ox + 8.4f * s, oy + 6.9f * s, ox + 8.4f * s, oy + 8.1f * s, paint);
                c.drawLine(ox + 8.4f * s, oy + 8.1f * s, ox + 9.4f * s, oy + 8.6f * s, paint);
                // Faint action dots on right edge
                fill.setColor(soft(0x66));
                c.drawCircle(ox + 17f * s, oy + 10.2f * s, 1.1f * s, fill);
                c.drawCircle(ox + 17f * s, oy + 13.4f * s, 1.1f * s, fill);
                c.drawCircle(ox + 17f * s, oy + 16.4f * s, 1.1f * s, fill);
                // Progress line stays solid along bottom
                c.drawLine(ox + 6f * s, oy + 18.6f * s, ox + 18f * s, oy + 18.6f * s, paint);
            } else {
                rect.set(ox + 3f * s, oy + 3f * s, ox + 21f * s, oy + 21f * s);
                c.drawRoundRect(rect, 4f * s, 4f * s, fill);
                c.drawRoundRect(rect, 4f * s, 4f * s, paint);
                c.drawLine(ox + 8f * s, oy + 10f * s, ox + 16f * s, oy + 10f * s, paint);
                c.drawLine(ox + 8f * s, oy + 14f * s, ox + 13f * s, oy + 14f * s, paint);
            }
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); fill.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); fill.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class ChevronDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        ChevronDrawable(int color, float stroke) {
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(stroke);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            float cx = b.exactCenterX();
            float cy = b.exactCenterY();
            float dx = b.width() * 0.19f;
            float dy = b.height() * 0.24f;
            path.reset();
            path.moveTo(cx - dx, cy - dy);
            path.lineTo(cx + dx, cy);
            path.lineTo(cx - dx, cy + dy);
            c.drawPath(path, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class ThemeOptionPreviewView extends View {
        private final String mode;
        private final boolean igDark;
        private final boolean amoled;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF rect = new android.graphics.RectF();

        ThemeOptionPreviewView(Context context, String mode, Palette p) {
            super(context);
            this.mode = mode;
            this.igDark = FrostedGlassMenus.isInstagramDarkTheme(context);
            this.amoled = FrostedGlassMenus.isAmoledTheme(context);
            stroke.setStyle(Paint.Style.STROKE);
        }

        @Override
        protected void onDraw(Canvas c) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;
            float d = getResources().getDisplayMetrics().density;
            float r = 10f * d;

            if (!"solid".equals(mode)) {
                fill.setShader(new android.graphics.LinearGradient(
                        0, 0, w, h, 0xFF0F172A, 0xFF1E1B4B, android.graphics.Shader.TileMode.CLAMP));
                rect.set(0, 0, w, h);
                c.drawRoundRect(rect, r, r, fill);
                fill.setShader(null);

                fill.setColor(0x9938BDF8);
                c.drawCircle(w * 0.24f, h * 0.28f, 9f * d, fill);
                fill.setColor(0x99EC4899);
                c.drawCircle(w * 0.78f, h * 0.74f, 10f * d, fill);
                fill.setColor(0x66A855F7);
                c.drawCircle(w * 0.65f, h * 0.22f, 6.5f * d, fill);
            }

            if ("auto".equals(mode)) {
                c.save();
                c.clipRect(0, 0, w * 0.5f, h);
                drawCard(c, w, h, d, r, true, false);
                c.restore();
                c.save();
                c.clipRect(w * 0.5f, 0, w, h);
                drawCard(c, w, h, d, r, false, false);
                c.restore();
            } else if ("solid".equals(mode)) {
                drawCard(c, w, h, d, r, igDark, true);
            } else {
                drawCard(c, w, h, d, r, "dark".equals(mode), false);
            }
        }

        private void drawCard(Canvas c, float w, float h, float d, float r, boolean dark, boolean solid) {
            int bg;
            int rim;
            int rowColor;
            int dotColor;
            int divColor;
            if (solid) {
                bg = dark ? (amoled ? 0xFF000000 : 0xFF181B20) : 0xFFFFFFFF;
                rim = dark ? 0x38FFFFFF : 0x24000000;
            } else {
                bg = dark ? 0xB8181E2B : 0xCCF4F7FC;
                rim = dark ? 0x60FFFFFF : 0x44000000;
            }
            rowColor = dark ? 0xFFE2E8F0 : 0xFF1E293B;
            dotColor = dark ? 0xFF38BDF8 : 0xFF0284C7;
            divColor = dark ? 0x28FFFFFF : 0x1A000000;

            fill.setColor(bg);
            rect.set(d, d, w - d, h - d);
            c.drawRoundRect(rect, r, r, fill);

            stroke.setStrokeWidth(Math.max(1f, d));
            stroke.setColor(rim);
            c.drawRoundRect(rect, r, r, stroke);

            float padX = 7.5f * d;
            float dotR = 2.0f * d;
            fill.setColor(dotColor);
            c.drawCircle(padX + dotR, h * 0.315f, dotR, fill);
            fill.setColor(rowColor);
            rect.set(padX + 6.5f * d, h * 0.27f, w - padX * 1.15f, h * 0.36f);
            c.drawRoundRect(rect, 1.5f * d, 1.5f * d, fill);

            fill.setColor(divColor);
            c.drawRect(padX, h * 0.50f, w - padX, h * 0.50f + Math.max(1f, 0.7f * d), fill);

            fill.setColor(dotColor);
            c.drawCircle(padX + dotR, h * 0.685f, dotR, fill);
            fill.setColor(rowColor);
            rect.set(padX + 6.5f * d, h * 0.64f, w - padX * 1.55f, h * 0.73f);
            c.drawRoundRect(rect, 1.5f * d, 1.5f * d, fill);
        }
    }

    private static final class RadioDotView extends View {
        private final boolean selected;
        private final int accent;
        private final int muted;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        RadioDotView(Context context, boolean selected, int accent, int muted) {
            super(context);
            this.selected = selected;
            this.accent = accent;
            this.muted = muted;
        }

        @Override
        protected void onDraw(Canvas c) {
            float cx = getWidth() * 0.5f;
            float cy = getHeight() * 0.5f;
            float d = getResources().getDisplayMetrics().density;
            float r = Math.min(cx, cy) - 2f * d;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.8f * d);
            paint.setColor(selected ? accent : muted);
            c.drawCircle(cx, cy, r, paint);
            if (selected) {
                paint.setStyle(Paint.Style.FILL);
                c.drawCircle(cx, cy, r * 0.54f, paint);
            }
        }
    }
}
