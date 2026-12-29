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

import app.frgram.extension.instagram.DirectSearchAccounts;
import app.frgram.extension.instagram.ExploreSearchBarFix;
import app.frgram.extension.instagram.FeedSeekbarFix;
import app.frgram.extension.instagram.FrostedGlassMenus;
import app.frgram.extension.instagram.HushGramRowFix;
import app.frgram.extension.instagram.ProfileMenuCleanup;
import app.frgram.extension.instagram.ReelsLongPressFix;
import app.frgram.extension.instagram.ReelsOverlayPositionFix;
import app.frgram.extension.instagram.SaveCollectionsFlyout;
import app.frgram.extension.instagram.StoryFlyoutMenu;

/**
 * Full-screen, HushGram-inspired FRgram settings screen.
 */
public final class FrgramSettings {

    private static final String VERSION_TEXT = "v0.1.45  •  Instagram 459";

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
    private static final int ICON_SAVE_COLLECTIONS = 15;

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
                    "Fix HushGram Reels long-press buttons",
                    "MyInsta-style radial drag-to-highlight with haptics, hover speed choices & release-to-select",
                    "Replaces HushGram's Reels long-press menu interaction with MyInsta-style radial drag-to-highlight: press and hold, slide your finger onto a button to highlight it with haptic feedback, and release to trigger. Also prevents the center mute/pause indicator from flashing when releasing.",
                    ICON_LONG_PRESS,
                    false,
                    "0.1.28"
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
                    "Feed",
                    "Refresh Popup",
                    "glass_refresh_pill",
                    "Glass refresh pill",
                    "Restyle HushGram's Refresh this list? popup as a floating glass pill above the nav bar",
                    "Restyles HushGram's 'Refresh this list?' confirmation dialog into a frosted glass floating pill anchored directly above the navigation bar, with an icon-only tick button, close button, and a dimmed backdrop that keeps both the pill and the full navigation bar at full brightness.",
                    ICON_REFRESH,
                    false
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
                    "Search",
                    "Search Results",
                    "direct_search_accounts",
                    "Direct accounts in search",
                    "Show matching accounts at the top of search results (MyInsta style) to open profiles directly",
                    "Disables super-keyword preview rows while typing in Search and keeps only the single top keyword search row followed by direct @account results so you can open profiles directly. In Recent search history, shows direct @account entries instead of keyword rows.",
                    ICON_SEARCH_USER,
                    false,
                    "0.1.35"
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
            new Entry(
                    "Menus",
                    "Save Menu",
                    "save_collections_flyout",
                    "Save collections flyout",
                    "Long-press Save for a 4x2 Menu-themed collections flyout (drag to save or release to scroll)",
                    "Replaces the 'Save to collection' bottom sheet in Feed, Reels, and everywhere Save is available with a 4x2 grid flyout anchored near the Save button. Drag onto a collection while holding to save on release, or lift your finger to scroll and tap. Follows Menu theme without ever flashing the default sheet.",
                    ICON_SAVE_COLLECTIONS,
                    false,
                    "0.1.32"
            ),
            new Entry(
                    "Menus",
                    "Save Menu",
                    "save_pinned_collections",
                    "Pin collections (up to 3)",
                    "Pin up to 3 collections to the top-right of the Save flyout",
                    "Choose up to 3 collection names to always appear first (on the right side closest to your thumb) in the 4x2 Save collections flyout.",
                    ICON_SAVE_COLLECTIONS,
                    true,
                    "0.1.20"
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
        if ("post_flyout_menu".equals(e.key)) {
            return StoryFlyoutMenu.isPostPatchInstalled();
        }
        if ("profile_follow_flyout_menu".equals(e.key)) {
            return StoryFlyoutMenu.isFollowPatchInstalled();
        }
        if ("profile_menu_cleanup".equals(e.key)) {
            return ProfileMenuCleanup.isPatchInstalled();
        }
        if ("save_collections_flyout".equals(e.key) || "save_pinned_collections".equals(e.key)) {
            return SaveCollectionsFlyout.isPatchInstalled();
        }
        if ("glass_refresh_pill".equals(e.key)) {
            return HushGramRowFix.isRefreshPillPatchInstalled();
        }
        if ("direct_search_accounts".equals(e.key)) {
            return DirectSearchAccounts.isPatchInstalled();
        }
        if ("rounded_explore_search_bar".equals(e.key)) {
            return ExploreSearchBarFix.isPatchInstalled();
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
            this.background = dark ? 0xFF000000 : 0xFFF4F5F7;
            this.card = dark ? 0xFF141416 : 0xFFFFFFFF;
            this.title = dark ? 0xFFF5F5F5 : 0xFF0C1014;
            this.summary = dark ? 0xFF9E9EA6 : 0xFF6B7280;
            this.heading = dark ? 0xFF8E8E93 : 0xFF6E6E73;
            this.divider = dark ? 0xFF242428 : 0xFFE5E7EB;
            this.accent = 0xFF0095F6;
            this.chipBg = dark ? 0xFF1F1F24 : 0xFFE5E7EB;
            this.searchBg = dark ? 0xFF1A1A1E : 0xFFFFFFFF;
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
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(4), dp(4), dp(4), dp(14));

            ImageView badge = new ImageView(context);
            badge.setImageDrawable(new BrandBadgeDrawable());
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(dp(44), dp(44));
            blp.setMarginEnd(dp(12));
            row.addView(badge, blp);

            LinearLayout textCol = new LinearLayout(context);
            textCol.setOrientation(LinearLayout.VERTICAL);

            TextView name = new TextView(context);
            name.setText("FRgram");
            name.setTextColor(p.title);
            name.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
            name.setTypeface(null, Typeface.BOLD);
            textCol.addView(name);

            TextView ver = new TextView(context);
            ver.setText(VERSION_TEXT);
            ver.setTextColor(p.summary);
            ver.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            textCol.addView(ver);

            row.addView(textCol, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            return row;
        }

        private View buildSearchBar() {
            EditText search = new EditText(context);
            search.setHint("Search settings...");
            search.setHintTextColor(p.summary);
            search.setTextColor(p.title);
            search.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            search.setSingleLine(true);

            GradientDrawable bg = new GradientDrawable();
            bg.setColor(p.searchBg);
            bg.setCornerRadius(dp(12));
            if (!p.dark) bg.setStroke(1, p.divider);
            search.setBackground(bg);
            search.setPadding(dp(14), dp(10), dp(14), dp(10));

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(10);
            search.setLayoutParams(lp);

            search.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                    query = s == null ? "" : s.toString().trim().toLowerCase(Locale.US);
                    renderCards();
                }
                @Override public void afterTextChanged(Editable s) {}
            });
            return search;
        }

        private View buildCategoryChips() {
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(12);
            row.setLayoutParams(rlp);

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
                chip.setPadding(dp(14), dp(7), dp(14), dp(7));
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
            return row;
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
            bg.setColor(selected ? accent : p.chipBg);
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
                    cardBg.setCornerRadius(dp(16));
                    if (!p.dark) cardBg.setStroke(1, p.divider);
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
                            } else if ("save_pinned_collections".equals(e.key)) {
                                List<String> pinned = SaveCollectionsFlyout.getPinnedCollections(context);
                                actionSummary = pinned.isEmpty()
                                        ? "None pinned — Tap to pin up to 3"
                                        : "Pinned: " + String.join(", ", pinned);
                            }
                            card.addView(buildActionRowWithDetails(
                                    e,
                                    actionSummary,
                                    v -> {
                                        if ("frost_theme".equals(e.key)) {
                                            showFrostThemePicker();
                                        } else if ("save_pinned_collections".equals(e.key)) {
                                            showPinnedCollectionsPicker();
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
            bg.setColor((color & 0x00FFFFFF) | 0x20000000);
            bg.setCornerRadius(dp(10));
            box.setBackground(bg);

            ImageView iv = new ImageView(context);
            iv.setImageDrawable(new RowIconDrawable(iconKind, color));
            box.addView(iv, new LinearLayout.LayoutParams(dp(20), dp(20)));

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(36), dp(36));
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
            detailsBg.setColor(p.dark ? 0x1AFFFFFF : 0x0A000000);
            detailsBg.setCornerRadius(dp(12));
            detailsBox.setBackground(detailsBg);
            detailsBox.setPadding(dp(12), dp(10), dp(12), dp(10));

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
            if ("reels_row_enabled".equals(e.key)) {
                checked = HushGramRowFix.isReelsRowFixEnabled(context);
            } else if ("reels_long_press_fix".equals(e.key)) {
                checked = ReelsLongPressFix.isEnabled(context);
            } else if ("reels_fullscreen_exit_fix".equals(e.key)) {
                checked = ReelsOverlayPositionFix.isFullscreenExitEnabled(context);
            } else if ("reels_speed_hint_fix".equals(e.key)) {
                checked = ReelsOverlayPositionFix.isSpeedHintEnabled(context);
            } else if ("glass_refresh_pill".equals(e.key)) {
                checked = HushGramRowFix.isGlassRefreshPill(context);
            } else if ("direct_search_accounts".equals(e.key)) {
                checked = DirectSearchAccounts.isEnabled(context);
            } else if ("rounded_explore_search_bar".equals(e.key)) {
                checked = ExploreSearchBarFix.isEnabled(context);
            } else if ("story_flyout_menu".equals(e.key)) {
                checked = StoryFlyoutMenu.isEnabled(context);
            } else if ("post_flyout_menu".equals(e.key)) {
                checked = StoryFlyoutMenu.isPostEnabled(context);
            } else if ("profile_follow_flyout_menu".equals(e.key)) {
                checked = StoryFlyoutMenu.isFollowEnabled(context);
            } else if ("profile_menu_cleanup".equals(e.key)) {
                checked = ProfileMenuCleanup.isEnabled(context);
            } else if ("save_collections_flyout".equals(e.key)) {
                checked = SaveCollectionsFlyout.isEnabled(context);
            } else if ("feed_seekbar_fix".equals(e.key)) {
                checked = FeedSeekbarFix.isEnabled(context);
            } else {
                checked = HushGramRowFix.isStoryMinimalReply(context);
            }
            sw.setChecked(checked);
            styleSwitch(sw);
            sw.setOnCheckedChangeListener((button, isChecked) -> {
                markEntryRead(e, unreadDot, row, 14);
                if ("reels_row_enabled".equals(e.key)) {
                    HushGramRowFix.setReelsRowFixEnabled(context, isChecked);
                } else if ("reels_long_press_fix".equals(e.key)) {
                    ReelsLongPressFix.setEnabled(context, isChecked);
                } else if ("reels_fullscreen_exit_fix".equals(e.key)) {
                    ReelsOverlayPositionFix.setFullscreenExitEnabled(context, isChecked);
                } else if ("reels_speed_hint_fix".equals(e.key)) {
                    ReelsOverlayPositionFix.setSpeedHintEnabled(context, isChecked);
                } else if ("story_minimal_reply".equals(e.key)) {
                    HushGramRowFix.setStoryMinimalReply(context, isChecked);
                } else if ("story_flyout_menu".equals(e.key)) {
                    StoryFlyoutMenu.setEnabled(context, isChecked);
                } else if ("post_flyout_menu".equals(e.key)) {
                    StoryFlyoutMenu.setPostEnabled(context, isChecked);
                } else if ("profile_follow_flyout_menu".equals(e.key)) {
                    StoryFlyoutMenu.setFollowEnabled(context, isChecked);
                } else if ("profile_menu_cleanup".equals(e.key)) {
                    ProfileMenuCleanup.setEnabled(context, isChecked);
                } else if ("save_collections_flyout".equals(e.key)) {
                    SaveCollectionsFlyout.setEnabled(context, isChecked);
                } else if ("feed_seekbar_fix".equals(e.key)) {
                    FeedSeekbarFix.setEnabled(context, isChecked);
                } else if ("glass_refresh_pill".equals(e.key)) {
                    HushGramRowFix.setGlassRefreshPill(context, isChecked);
                } else if ("direct_search_accounts".equals(e.key)) {
                    DirectSearchAccounts.setEnabled(context, isChecked);
                } else if ("rounded_explore_search_bar".equals(e.key)) {
                    ExploreSearchBarFix.setEnabled(context, isChecked);
                }
            });
            row.addView(sw);
            container.addView(row);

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

        private void showPinnedCollectionsPicker() {
            final List<String> selected = new ArrayList<>(SaveCollectionsFlyout.getPinnedCollections(context));
            final List<String> known = new ArrayList<>(SaveCollectionsFlyout.getKnownCollections(context));
            for (String s : selected) {
                if (!known.contains(s)) known.add(s);
            }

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

            int saveAccent = categoryAccent("Menus");
            TextView heading = new TextView(context);
            heading.setText("Pin collections (up to 3)");
            heading.setTextColor(p.title);
            heading.setTextSize(TypedValue.COMPLEX_UNIT_SP, 18);
            heading.setTypeface(Typeface.DEFAULT_BOLD);
            root.addView(heading);

            TextView subHeading = new TextView(context);
            subHeading.setText("Pinned collections appear first on the right side of the Save flyout.");
            subHeading.setTextColor(p.summary);
            subHeading.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
            subHeading.setPadding(0, dp(3), 0, dp(12));
            root.addView(subHeading);

            LinearLayout addRow = new LinearLayout(context);
            addRow.setOrientation(LinearLayout.HORIZONTAL);
            addRow.setGravity(Gravity.CENTER_VERTICAL);
            final EditText input = new EditText(context);
            input.setHint("Type collection name...");
            input.setHintTextColor(p.summary);
            input.setTextColor(p.title);
            input.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f);
            input.setSingleLine(true);
            GradientDrawable inBg = new GradientDrawable();
            inBg.setColor(p.dark ? 0x18FFFFFF : 0x0A000000);
            inBg.setCornerRadius(dp(10));
            input.setBackground(inBg);
            input.setPadding(dp(12), dp(8), dp(12), dp(8));
            addRow.addView(input, new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView addBtn = new TextView(context);
            addBtn.setText("Pin");
            addBtn.setTextColor(0xFFFFFFFF);
            addBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
            addBtn.setTypeface(Typeface.DEFAULT_BOLD);
            GradientDrawable addBg = new GradientDrawable();
            addBg.setColor(saveAccent);
            addBg.setCornerRadius(dp(10));
            addBtn.setBackground(addBg);
            addBtn.setPadding(dp(14), dp(8), dp(14), dp(8));
            LinearLayout.LayoutParams abp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            abp.setMarginStart(dp(8));
            addRow.addView(addBtn, abp);
            root.addView(addRow);

            ScrollView listScroll = new ScrollView(context);
            listScroll.setVerticalScrollBarEnabled(false);
            final LinearLayout listHost = new LinearLayout(context);
            listHost.setOrientation(LinearLayout.VERTICAL);
            listHost.setPadding(0, dp(10), 0, dp(4));
            listScroll.addView(listHost);
            LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(200));
            root.addView(listScroll, slp);

            final Runnable[] refreshList = new Runnable[1];
            refreshList[0] = () -> {
                listHost.removeAllViews();
                if (known.isEmpty()) {
                    TextView empty = new TextView(context);
                    empty.setText("Long-press Save on any post once to auto-list your collections here, or type a name above.");
                    empty.setTextColor(p.summary);
                    empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                    empty.setPadding(dp(4), dp(10), dp(4), dp(10));
                    listHost.addView(empty);
                    return;
                }
                for (final String name : known) {
                    final boolean isPinned = selected.contains(name);
                    LinearLayout itemRow = new LinearLayout(context);
                    itemRow.setOrientation(LinearLayout.HORIZONTAL);
                    itemRow.setGravity(Gravity.CENTER_VERTICAL);
                    itemRow.setPadding(dp(12), dp(10), dp(12), dp(10));
                    GradientDrawable ibg = new GradientDrawable();
                    ibg.setCornerRadius(dp(12));
                    if (isPinned) {
                        ibg.setColor((saveAccent & 0x00FFFFFF) | 0x1E000000);
                        ibg.setStroke(Math.max(2, dp(2)), saveAccent);
                    } else {
                        ibg.setColor(p.dark ? 0x10FFFFFF : 0x06000000);
                        ibg.setStroke(1, p.divider);
                    }
                    itemRow.setBackground(ibg);

                    TextView tv = new TextView(context);
                    tv.setText(name);
                    tv.setTextColor(isPinned ? saveAccent : p.title);
                    tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
                    tv.setTypeface(isPinned ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
                    itemRow.addView(tv, new LinearLayout.LayoutParams(
                            0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

                    if (isPinned) {
                        TextView badge = new TextView(context);
                        badge.setText("#" + (selected.indexOf(name) + 1));
                        badge.setTextColor(saveAccent);
                        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
                        badge.setTypeface(Typeface.DEFAULT_BOLD);
                        itemRow.addView(badge);
                    }

                    itemRow.setOnClickListener(v -> {
                        if (selected.contains(name)) {
                            selected.remove(name);
                        } else if (selected.size() < SaveCollectionsFlyout.MAX_PINNED) {
                            selected.add(name);
                        } else {
                            Toast.makeText(context, "Max 3 collections can be pinned", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        refreshList[0].run();
                    });

                    LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                    ilp.bottomMargin = dp(6);
                    listHost.addView(itemRow, ilp);
                }
            };
            refreshList[0].run();

            addBtn.setOnClickListener(v -> {
                String txt = input.getText().toString().trim();
                if (txt.isEmpty()) return;
                if (!known.contains(txt)) known.add(0, txt);
                if (!selected.contains(txt)) {
                    if (selected.size() >= SaveCollectionsFlyout.MAX_PINNED) {
                        Toast.makeText(context, "Max 3 collections can be pinned", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    selected.add(txt);
                }
                input.setText("");
                refreshList[0].run();
            });

            LinearLayout footer = new LinearLayout(context);
            footer.setGravity(Gravity.END);
            footer.setPadding(0, dp(10), 0, 0);
            TextView clearBtn = new TextView(context);
            clearBtn.setText("Clear");
            clearBtn.setTextColor(p.summary);
            clearBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            clearBtn.setPadding(dp(12), dp(8), dp(12), dp(4));
            clearBtn.setOnClickListener(v -> {
                selected.clear();
                refreshList[0].run();
            });
            footer.addView(clearBtn);

            TextView saveBtn = new TextView(context);
            saveBtn.setText("Save");
            saveBtn.setTextColor(saveAccent);
            saveBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
            saveBtn.setTypeface(Typeface.DEFAULT_BOLD);
            saveBtn.setPadding(dp(14), dp(8), dp(8), dp(4));
            saveBtn.setOnClickListener(v -> {
                SaveCollectionsFlyout.setPinnedCollections(context, selected);
                dialog.dismiss();
                renderCards();
            });
            footer.addView(saveBtn);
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
        private final Paint fg = new Paint(Paint.ANTI_ALIAS_FLAG);

        BrandBadgeDrawable() {
            bg.setColor(0xFF0095F6);
            fg.setColor(0xFFFFFFFF);
            fg.setTextAlign(Paint.Align.CENTER);
            fg.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        }

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            float r = b.width() * 0.28f;
            c.drawRoundRect(b.left, b.top, b.right, b.bottom, r, r, bg);
            fg.setTextSize(b.height() * 0.44f);
            Paint.FontMetrics fm = fg.getFontMetrics();
            float y = b.exactCenterY() - (fm.ascent + fm.descent) / 2f;
            c.drawText("FR", b.exactCenterX(), y, fg);
        }

        @Override public void setAlpha(int alpha) { bg.setAlpha(alpha); fg.setAlpha(alpha); }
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
            float s = b.width() * 0.22f;
            path.reset();
            path.moveTo(cx + s, cy);
            path.lineTo(cx - s, cy);
            path.moveTo(cx - s * 0.2f, cy - s * 0.8f);
            path.lineTo(cx - s, cy);
            path.lineTo(cx - s * 0.2f, cy + s * 0.8f);
            c.drawPath(path, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    private static final class RowIconDrawable extends Drawable {
        private final int kind;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.RectF rect = new android.graphics.RectF();

        RowIconDrawable(int kind, int color) {
            this.kind = kind;
            paint.setColor(color);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        @Override
        public void draw(Canvas c) {
            Rect b = getBounds();
            if (b.isEmpty()) return;
            float s = b.width() / 24f;
            float ox = b.left;
            float oy = b.top;
            paint.setStrokeWidth(1.9f * s);
            if (kind == ICON_LOCK) {
                rect.set(ox + 5f * s, oy + 11f * s, ox + 19f * s, oy + 21f * s);
                c.drawRoundRect(rect, 2.5f * s, 2.5f * s, paint);
                rect.set(ox + 8f * s, oy + 4f * s, ox + 16f * s, oy + 15f * s);
                c.drawArc(rect, 180f, 180f, false, paint);
                c.drawLine(ox + 8f * s, oy + 9.5f * s, ox + 8f * s, oy + 11f * s, paint);
                c.drawLine(ox + 16f * s, oy + 9.5f * s, ox + 16f * s, oy + 11f * s, paint);
            } else if (kind == ICON_SLIDERS) {
                float[] ys = {6f, 12f, 18f};
                float[] ks = {9f, 16f, 11f};
                for (int i = 0; i < 3; i++) {
                    float y = oy + ys[i] * s;
                    float kx = ox + ks[i] * s;
                    c.drawLine(ox + 3f * s, y, kx - 2.5f * s, y, paint);
                    c.drawLine(kx + 2.5f * s, y, ox + 21f * s, y, paint);
                    c.drawCircle(kx, y, 2.3f * s, paint);
                }
            } else if (kind == ICON_REFRESH) {
                rect.set(ox + 4.5f * s, oy + 4.5f * s, ox + 19.5f * s, oy + 19.5f * s);
                c.drawArc(rect, 40f, 275f, false, paint);
                // Tip at -45 deg (17.30, 6.70) with crisp arrowhead wings
                c.drawLine(ox + 17.3f * s, oy + 6.7f * s, ox + 13.5f * s, oy + 6.9f * s, paint);
                c.drawLine(ox + 17.3f * s, oy + 6.7f * s, ox + 17.1f * s, oy + 2.9f * s, paint);
            } else if (kind == ICON_REELS_ROW) {
                // Horizontal row of action dots + bottom alignment bar
                for (int i = 0; i < 3; i++) {
                    c.drawCircle(ox + (6f + i * 6f) * s, oy + 9.5f * s, 1.9f * s, paint);
                }
                c.drawLine(ox + 4f * s, oy + 16.5f * s, ox + 20f * s, oy + 16.5f * s, paint);
            } else if (kind == ICON_LONG_PRESS) {
                // 4 floating buttons in an arch
                double[] deg = {-52.0, -18.0, 18.0, 52.0};
                for (double a : deg) {
                    double rad = Math.toRadians(a);
                    float cx = ox + 12f * s + (float) (Math.sin(rad) * 7.8f * s);
                    float cy = oy + 16.5f * s - (float) (Math.cos(rad) * 7.8f * s);
                    c.drawCircle(cx, cy, 1.7f * s, paint);
                }
            } else if (kind == ICON_FULLSCREEN_EXIT) {
                // 4 inward-pointing fullscreen-exit corners
                c.drawLine(ox + 5f * s, oy + 9f * s, ox + 9f * s, oy + 9f * s, paint);
                c.drawLine(ox + 9f * s, oy + 5f * s, ox + 9f * s, oy + 9f * s, paint);
                c.drawLine(ox + 15f * s, oy + 9f * s, ox + 19f * s, oy + 9f * s, paint);
                c.drawLine(ox + 15f * s, oy + 5f * s, ox + 15f * s, oy + 9f * s, paint);
                c.drawLine(ox + 5f * s, oy + 15f * s, ox + 9f * s, oy + 15f * s, paint);
                c.drawLine(ox + 9f * s, oy + 15f * s, ox + 9f * s, oy + 19f * s, paint);
                c.drawLine(ox + 15f * s, oy + 15f * s, ox + 19f * s, oy + 15f * s, paint);
                c.drawLine(ox + 15f * s, oy + 15f * s, ox + 15f * s, oy + 19f * s, paint);
            } else if (kind == ICON_SPEED_2X) {
                // Fast-forward double chevrons
                c.drawLine(ox + 4.5f * s, oy + 7.5f * s, ox + 10.5f * s, oy + 12f * s, paint);
                c.drawLine(ox + 4.5f * s, oy + 16.5f * s, ox + 10.5f * s, oy + 12f * s, paint);
                c.drawLine(ox + 12.5f * s, oy + 7.5f * s, ox + 18.5f * s, oy + 12f * s, paint);
                c.drawLine(ox + 12.5f * s, oy + 16.5f * s, ox + 18.5f * s, oy + 12f * s, paint);
            } else if (kind == ICON_STORY_MENU) {
                // Story ring + floating menu lines
                c.drawCircle(ox + 7.5f * s, oy + 8.5f * s, 3.3f * s, paint);
                rect.set(ox + 11.5f * s, oy + 10f * s, ox + 20.5f * s, oy + 20f * s);
                c.drawRoundRect(rect, 2.2f * s, 2.2f * s, paint);
                c.drawLine(ox + 14f * s, oy + 13.5f * s, ox + 18f * s, oy + 13.5f * s, paint);
                c.drawLine(ox + 14f * s, oy + 16.5f * s, ox + 18f * s, oy + 16.5f * s, paint);
            } else if (kind == ICON_SEARCH_USER) {
                // Magnifying glass + user head inside
                c.drawCircle(ox + 10.5f * s, oy + 10.5f * s, 6.2f * s, paint);
                c.drawLine(ox + 15.2f * s, oy + 15.2f * s, ox + 20f * s, oy + 20f * s, paint);
                c.drawCircle(ox + 10.5f * s, oy + 9.2f * s, 1.8f * s, paint);
                rect.set(ox + 7.3f * s, oy + 12.2f * s, ox + 13.7f * s, oy + 16.5f * s);
                c.drawArc(rect, 190f, 160f, false, paint);
            } else if (kind == ICON_THEME) {
                // Layered theme cards / contrast square
                rect.set(ox + 4f * s, oy + 4f * s, ox + 15f * s, oy + 15f * s);
                c.drawRoundRect(rect, 2.8f * s, 2.8f * s, paint);
                rect.set(ox + 9f * s, oy + 9f * s, ox + 20f * s, oy + 20f * s);
                c.drawRoundRect(rect, 2.8f * s, 2.8f * s, paint);
            } else if (kind == ICON_POST_MENU) {
                // Post frame + top-right menu flyout
                rect.set(ox + 4f * s, oy + 4.5f * s, ox + 20f * s, oy + 19.5f * s);
                c.drawRoundRect(rect, 3f * s, 3f * s, paint);
                c.drawLine(ox + 7.5f * s, oy + 9.5f * s, ox + 16.5f * s, oy + 9.5f * s, paint);
                c.drawLine(ox + 7.5f * s, oy + 13.5f * s, ox + 16.5f * s, oy + 13.5f * s, paint);
                c.drawLine(ox + 7.5f * s, oy + 17.5f * s, ox + 13.5f * s, oy + 17.5f * s, paint);
            } else if (kind == ICON_FOLLOW_MENU) {
                // Person silhouette + dropdown chevron
                c.drawCircle(ox + 9.5f * s, oy + 8.5f * s, 3.2f * s, paint);
                rect.set(ox + 4.5f * s, oy + 14f * s, ox + 14.5f * s, oy + 21f * s);
                c.drawArc(rect, 185f, 170f, false, paint);
                c.drawLine(ox + 15.5f * s, oy + 11.5f * s, ox + 18f * s, oy + 14.2f * s, paint);
                c.drawLine(ox + 18f * s, oy + 14.2f * s, ox + 20.5f * s, oy + 11.5f * s, paint);
            } else if (kind == ICON_CLEAN_MENU) {
                // Menu lines + checkmark (cleaned duplicates)
                c.drawLine(ox + 4.5f * s, oy + 7.5f * s, ox + 14.5f * s, oy + 7.5f * s, paint);
                c.drawLine(ox + 4.5f * s, oy + 12f * s, ox + 12.5f * s, oy + 12f * s, paint);
                c.drawLine(ox + 4.5f * s, oy + 16.5f * s, ox + 10.5f * s, oy + 16.5f * s, paint);
                c.drawLine(ox + 14f * s, oy + 15.5f * s, ox + 16.5f * s, oy + 18f * s, paint);
                c.drawLine(ox + 16.5f * s, oy + 18f * s, ox + 20.5f * s, oy + 13f * s, paint);
            } else if (kind == ICON_SAVE_COLLECTIONS) {
                // 4x2 collection grid icon
                for (int rIdx = 0; rIdx < 2; rIdx++) {
                    for (int cIdx = 0; cIdx < 4; cIdx++) {
                        float rx = ox + (3.5f + cIdx * 4.5f) * s;
                        float ry = oy + (6.5f + rIdx * 6.5f) * s;
                        rect.set(rx, ry, rx + 3.2f * s, ry + 4.2f * s);
                        c.drawRoundRect(rect, 0.9f * s, 0.9f * s, paint);
                    }
                }
            } else {
                rect.set(ox + 3f * s, oy + 3f * s, ox + 21f * s, oy + 21f * s);
                c.drawRoundRect(rect, 4f * s, 4f * s, paint);
                c.drawLine(ox + 8f * s, oy + 10f * s, ox + 16f * s, oy + 10f * s, paint);
                c.drawLine(ox + 8f * s, oy + 14f * s, ox + 13f * s, oy + 14f * s, paint);
            }
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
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
            float dx = b.width() * 0.2f;
            float dy = b.height() * 0.22f;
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
            float r = 9f * d;

            // Subtle backdrop dots/gradient behind frosted cards
            if (!"solid".equals(mode)) {
                fill.setColor(0xFF1F2937);
                rect.set(0, 0, w, h);
                c.drawRoundRect(rect, r, r, fill);
                fill.setColor(0xFF38BDF8);
                c.drawCircle(w * 0.25f, h * 0.3f, 7f * d, fill);
                fill.setColor(0xFFA855F7);
                c.drawCircle(w * 0.78f, h * 0.75f, 8f * d, fill);
            }

            if ("auto".equals(mode)) {
                // Split preview: dark frosted left, light frosted right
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
            int divColor;
            if (solid) {
                bg = dark ? (amoled ? 0xFF000000 : 0xFF181B20) : 0xFFFFFFFF;
                rim = dark ? 0x33FFFFFF : 0x22000000;
            } else {
                bg = dark ? 0xCC1E222A : 0xDDF4F7FC;
                rim = dark ? 0x55FFFFFF : 0x33000000;
            }
            rowColor = dark ? 0xFFE2E8F0 : 0xFF1E293B;
            divColor = dark ? 0x24FFFFFF : 0x1A000000;

            fill.setColor(bg);
            rect.set(d, d, w - d, h - d);
            c.drawRoundRect(rect, r, r, fill);

            stroke.setStrokeWidth(Math.max(1f, d));
            stroke.setColor(rim);
            c.drawRoundRect(rect, r, r, stroke);

            // Mini flyout rows + divider
            float padX = 8f * d;
            fill.setColor(rowColor);
            rect.set(padX, h * 0.27f, w - padX * 1.2f, h * 0.36f);
            c.drawRoundRect(rect, 1.5f * d, 1.5f * d, fill);

            fill.setColor(divColor);
            c.drawRect(padX, h * 0.50f, w - padX, h * 0.50f + Math.max(1f, 0.8f * d), fill);

            fill.setColor(rowColor);
            rect.set(padX, h * 0.64f, w - padX * 1.6f, h * 0.73f);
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
                c.drawCircle(cx, cy, r * 0.52f, paint);
            }
        }
    }
}
