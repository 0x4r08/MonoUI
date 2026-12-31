package com.monoui.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.monoui.app.core.ApiCapabilities;
import com.monoui.app.core.HomeLayoutMath;
import com.monoui.app.core.IconGrayscaleRenderer;
import com.monoui.app.core.IconRenderMath;
import com.monoui.app.core.MonoPreferences;
import com.monoui.app.core.OemProfile;
import com.monoui.app.core.SystemSettingsNavigator;
import com.monoui.app.core.WallpaperEngine;
import com.monoui.app.core.WallpaperMath;
import com.monoui.app.ui.HomeLayoutSectionView;
import com.monoui.app.ui.IconPackSectionView;
import com.monoui.app.ui.LauncherAndToolsSectionView;
import com.monoui.app.ui.PreviewCard;
import com.monoui.app.ui.UiFactory;
import com.monoui.app.ui.WallpaperSectionView;
import com.monoui.app.wallpaper.MonoLiveWallpaperService;

import java.util.Objects;

/**
 * MonoUI Studio Hub: AMOLED 600dp-capped scrollable surface with the live B&W
 * Home preview, launcher/tools controls, and the static/live B&W wallpaper studio.
 * All state persists through MonoPreferences and savedInstanceState; bitmap work
 * stays off the main thread via WallpaperEngine.
 */
public class MainActivity extends Activity {

    private static final String STATE_WALLPAPER_FILTER = "state_wallpaper_filter";
    private static final String STATE_WALLPAPER_STYLE = "state_wallpaper_style";
    private static final String STATE_WALLPAPER_TARGET = "state_wallpaper_target";
    private static final String STATE_WALLPAPER_URI = "state_wallpaper_uri";
    private static final String STATE_WALLPAPER_MODE = "state_wallpaper_mode";
    private static final String STATE_ICON_STYLE = "state_icon_style";
    private static final String STATE_HOME_SCRIM = "state_home_scrim";
    private static final String STATE_LIVE_SEED = "state_live_seed";
    private static final String STATE_AUTO_LAUNCH = "state_auto_launch";
    private static final String STATE_ICON_SHAPE = "state_icon_shape";
    private static final String STATE_ICON_SIZE_DP = "state_icon_size_dp";
    private static final String STATE_ICON_SCALE_PERCENT = "state_icon_scale_percent";
    private static final String STATE_LAYOUT_PRESET = "state_layout_preset";

    private static final String STATUS_HOME_ACTIVE = "B&W Home Active";
    private static final String STATUS_STUDIO_MODE = "Studio Mode";

    private static final float PAGE_PADDING_H_DP = 20f;
    private static final float PAGE_PADDING_TOP_DP = 16f;
    private static final float PAGE_PADDING_BOTTOM_DP = 28f;
    private static final float SECTION_GAP_DP = 24f;
    private static final float CARD_GAP_DP = 10f;
    private static final float PILL_RADIUS_DP = 20f;
    private static final float PILL_PADDING_H_DP = 10f;
    private static final float PILL_PADDING_V_DP = 6f;
    private static final float TITLE_GAP_DP = 2f;
    private static final float CARD_STROKE_DP = 1f;
    private static final int MIN_SCRIM_PERCENT = 0;
    private static final int MAX_SCRIM_PERCENT = 85;
    private static final int DEFAULT_SCRIM_PERCENT = 45;

    private MonoPreferences preferences;
    private WallpaperEngine wallpaperEngine;
    private PreviewCard previewCard;
    private IconPackSectionView iconPackSectionView;
    private HomeLayoutSectionView homeLayoutSectionView;
    private LauncherAndToolsSectionView launcherAndToolsSectionView;
    private WallpaperSectionView wallpaperSectionView;
    private TextView statusBadge;
    private ScrollView mainScroll;
    private LinearLayout mainContent;

    private Uri pickedUri;
    private WallpaperMath.BwFilterPreset selectedFilter = WallpaperMath.BwFilterPreset.TRUE_GRAYSCALE;
    private WallpaperMath.ProceduralStyle selectedProcedural =
        WallpaperMath.ProceduralStyle.PURE_AMOLED;
    private WallpaperMath.WallpaperTarget selectedTarget = WallpaperMath.WallpaperTarget.BOTH;
    private WallpaperMath.LiveColorSeed selectedLiveSeed = WallpaperMath.LiveColorSeed.PURE_DARK;
    private MonoPreferences.WallpaperMode selectedMode = MonoPreferences.WallpaperMode.PROCEDURAL;
    private IconRenderMath.IconVisualStyle selectedIconStyle =
        IconRenderMath.IconVisualStyle.FRAMELESS_AUTO;
    private IconRenderMath.IconShape selectedIconShape = IconRenderMath.IconShape.FRAMELESS;
    private int selectedIconSizeDp = 46;
    private int selectedIconScalePercent = 100;
    private HomeLayoutMath.HomeLayoutPreset selectedLayoutPreset =
        HomeLayoutMath.HomeLayoutPreset.LEFT_RAIL;
    private int homeScrimPercent = DEFAULT_SCRIM_PERCENT;
    private boolean autoLaunchSingleMatch;
    private boolean isSyncingUi;
    private OemProfile.OemFamily oemFamily = OemProfile.OemFamily.GENERIC;

    private Bitmap cachedPreviewBitmap;
    private int previewRequestId;
    private String lastPreviewKey = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            setDecorFitsSystemWindowsCompat();
        }
        oemFamily = OemProfile.detect(Build.MANUFACTURER, Build.BRAND);
        preferences = new MonoPreferences(this);
        wallpaperEngine = new WallpaperEngine(this);
        loadStateFromPreferences();
        if (savedInstanceState != null) {
            restoreStateFromBundle(savedInstanceState);
        }

        FrameLayout root = buildUi();
        setContentView(root);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        root.requestApplyInsets();

        WindowInsetsController controller = getWindow().getInsetsController();
        if (controller != null) {
            controller.setSystemBarsAppearance(
                0,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
        }

        applyStateToViews();
        refreshHeader();
        if (savedInstanceState != null) {
            persistStateToPreferences();
        }
        refreshWallpaperPreview();
    }

    @SuppressWarnings("deprecation")
    private void setDecorFitsSystemWindowsCompat() {
        getWindow().setDecorFitsSystemWindows(false);
    }

    private FrameLayout buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(UiFactory.COLOR_BG);

        mainScroll = new ScrollView(this);
        mainScroll.setBackgroundColor(UiFactory.COLOR_BG);
        mainScroll.setFillViewport(true);
        mainScroll.setClipToPadding(false);
        mainScroll.setLayoutParams(new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout contentHost = new LinearLayout(this);
        contentHost.setOrientation(LinearLayout.VERTICAL);
        contentHost.setGravity(Gravity.CENTER_HORIZONTAL);
        mainScroll.addView(contentHost, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));

        mainContent = new LinearLayout(this);
        mainContent.setOrientation(LinearLayout.VERTICAL);
        mainContent.setPadding(
            UiFactory.dp(this, PAGE_PADDING_H_DP),
            UiFactory.dp(this, PAGE_PADDING_TOP_DP),
            UiFactory.dp(this, PAGE_PADDING_H_DP),
            UiFactory.dp(this, PAGE_PADDING_BOTTOM_DP));
        contentHost.addView(mainContent, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        mainScroll.addOnLayoutChangeListener((view, left, top, right, bottom,
                oldLeft, oldTop, oldRight, oldBottom) -> updateContentWidth());

        buildHeader(mainContent);

        addSectionLabel(mainContent, "LIVE B&W HOME PREVIEW", SECTION_GAP_DP);
        previewCard = new PreviewCard(this);
        LinearLayout.LayoutParams previewParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        previewParams.topMargin = UiFactory.dp(this, CARD_GAP_DP);
        previewCard.setLayoutParams(previewParams);
        mainContent.addView(previewCard);

        addSectionLabel(mainContent, "ICON PACKS", SECTION_GAP_DP);
        iconPackSectionView = new IconPackSectionView(this, preferences, this::onIconConfigChanged);
        LinearLayout.LayoutParams iconPackParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        iconPackParams.topMargin = UiFactory.dp(this, CARD_GAP_DP);
        iconPackSectionView.setLayoutParams(iconPackParams);
        mainContent.addView(iconPackSectionView);

        addSectionLabel(mainContent, "HOME LAYOUT & GESTURES", SECTION_GAP_DP);
        homeLayoutSectionView = new HomeLayoutSectionView(
            this, preferences, this::onLayoutConfigChanged);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        layoutParams.topMargin = UiFactory.dp(this, CARD_GAP_DP);
        homeLayoutSectionView.setLayoutParams(layoutParams);
        mainContent.addView(homeLayoutSectionView);

        addSectionLabel(mainContent, "B&W HOME LAUNCHER & TOOLS", SECTION_GAP_DP);
        launcherAndToolsSectionView = new LauncherAndToolsSectionView(this,
            new LauncherAndToolsSectionView.Listener() {
                @Override
                public void onDefaultHomeRequested() {
                    requestDefaultHome();
                }

                @Override
                public void onOpenBwHomeRequested() {
                    openBwHome();
                }

                @Override
                public void onAutoLaunchChanged(boolean enabled) {
                    if (isSyncingUi) {
                        return;
                    }
                    autoLaunchSingleMatch = enabled;
                    persistStateToPreferences();
                }

                @Override
                public void onOpenColorCorrectionRequested() {
                    openColorCorrection();
                }

                @Override
                public void onOpenWallpaperStyleRequested() {
                    openWallpaperStyle();
                }
            }, oemFamily);
        LinearLayout.LayoutParams launcherParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        launcherParams.topMargin = UiFactory.dp(this, CARD_GAP_DP);
        launcherAndToolsSectionView.setLayoutParams(launcherParams);
        mainContent.addView(launcherAndToolsSectionView);

        addSectionLabel(mainContent, "B&W WALLPAPER STUDIO", SECTION_GAP_DP);
        wallpaperSectionView = new WallpaperSectionView(this,
            new WallpaperSectionView.Listener() {
                @Override
                public void onPickPhotoRequested() {
                    launchPhotoPicker();
                }

                @Override
                public void onSelectionChanged() {
                    handleWallpaperSelectionChanged();
                }

                @Override
                public void onApplyRequested() {
                    startWallpaperApply();
                }

                @Override
                public void onSetLiveWallpaperRequested() {
                    startLiveWallpaper();
                }
            }, oemFamily);
        LinearLayout.LayoutParams wallpaperParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        wallpaperParams.topMargin = UiFactory.dp(this, CARD_GAP_DP);
        wallpaperSectionView.setLayoutParams(wallpaperParams);
        mainContent.addView(wallpaperSectionView);

        root.addView(mainScroll);
        return root;
    }

    private void updateContentWidth() {
        if (mainScroll == null || mainContent == null) {
            return;
        }
        int available = mainScroll.getWidth();
        if (available <= 0) {
            return;
        }
        int targetWidth = UiFactory.cappedContentWidth(this, available);
        LinearLayout.LayoutParams params =
            (LinearLayout.LayoutParams) mainContent.getLayoutParams();
        if (params.width != targetWidth) {
            params.width = targetWidth;
            mainContent.setLayoutParams(params);
        }
    }

    private void buildHeader(LinearLayout content) {
        LinearLayout headerRow = new LinearLayout(this);
        headerRow.setOrientation(LinearLayout.HORIZONTAL);
        headerRow.setGravity(Gravity.CENTER_VERTICAL);
        headerRow.setBaselineAligned(false);
        headerRow.setLayoutParams(new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        LinearLayout titleColumn = new LinearLayout(this);
        titleColumn.setOrientation(LinearLayout.VERTICAL);
        titleColumn.setLayoutParams(new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView title = UiFactory.text(this, "MonoUI", UiFactory.COLOR_TEXT, 30f, true);
        title.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        titleColumn.addView(title);

        TextView tier = UiFactory.text(
            this, buildApiTierLabel(), UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
        LinearLayout.LayoutParams tierParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tierParams.topMargin = UiFactory.dp(this, TITLE_GAP_DP);
        tier.setLayoutParams(tierParams);
        titleColumn.addView(tier);
        headerRow.addView(titleColumn);

        statusBadge = UiFactory.text(
            this, STATUS_STUDIO_MODE, UiFactory.COLOR_TEXT_SECONDARY, 12f, true);
        statusBadge.setGravity(Gravity.CENTER);
        statusBadge.setPadding(
            UiFactory.dp(this, PILL_PADDING_H_DP),
            UiFactory.dp(this, PILL_PADDING_V_DP),
            UiFactory.dp(this, PILL_PADDING_H_DP),
            UiFactory.dp(this, PILL_PADDING_V_DP));
        headerRow.addView(statusBadge);
        content.addView(headerRow);
        updateStatusBadge(false);
    }

    private static String buildApiTierLabel() {
        int sdkInt = Build.VERSION.SDK_INT;
        String release = Build.VERSION.RELEASE;
        if (release == null || release.trim().isEmpty()) {
            release = String.valueOf(sdkInt);
        }
        return "Android " + release + " \u2022 API " + sdkInt;
    }

    private void addSectionLabel(LinearLayout parent, String label, float topMarginDp) {
        TextView section = UiFactory.sectionLabel(this, label);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = UiFactory.dp(this, topMarginDp);
        section.setLayoutParams(params);
        parent.addView(section);
    }

    private void refreshHeader() {
        boolean activeHome = SystemSettingsNavigator.isDefaultHome(this);
        updateStatusBadge(activeHome);
        if (launcherAndToolsSectionView != null) {
            isSyncingUi = true;
            launcherAndToolsSectionView.setDefaultHome(activeHome);
            isSyncingUi = false;
        }
    }

    private void updateStatusBadge(boolean activeHome) {
        if (statusBadge == null) {
            return;
        }
        if (activeHome) {
            statusBadge.setText(STATUS_HOME_ACTIVE);
            statusBadge.setTextColor(UiFactory.COLOR_BG);
            statusBadge.setBackground(UiFactory.roundedFill(
                this, UiFactory.COLOR_TEXT, PILL_RADIUS_DP));
        } else {
            statusBadge.setText(STATUS_STUDIO_MODE);
            statusBadge.setTextColor(UiFactory.COLOR_TEXT_SECONDARY);
            statusBadge.setBackground(UiFactory.roundedStroke(
                this, UiFactory.COLOR_SURFACE, UiFactory.COLOR_BORDER,
                CARD_STROKE_DP, PILL_RADIUS_DP));
        }
    }

    // ------------------------------------------------------------------
    // State persistence
    // ------------------------------------------------------------------

    private void loadStateFromPreferences() {
        if (preferences == null) {
            return;
        }
        selectedFilter = preferences.getWallpaperFilter();
        selectedProcedural = preferences.getWallpaperStyle();
        selectedTarget = preferences.getWallpaperTarget();
        selectedLiveSeed = preferences.getLiveColorSeed();
        selectedMode = preferences.getWallpaperMode();
        selectedIconStyle = preferences.getIconStyle();
        selectedIconShape = preferences.getIconShape();
        selectedIconSizeDp = preferences.getIconSizeDp();
        selectedIconScalePercent = preferences.getIconScalePercent();
        selectedLayoutPreset = preferences.getHomeLayoutPreset();
        homeScrimPercent = clampScrim(preferences.getHomeScrimPercent());
        autoLaunchSingleMatch = preferences.getAutoLaunchSingleMatch();
        pickedUri = parseUri(preferences.getLastPhotoUri());
    }

    private void restoreStateFromBundle(Bundle state) {
        if (state == null) {
            return;
        }
        if (state.containsKey(STATE_WALLPAPER_FILTER)) {
            selectedFilter = parseEnum(
                WallpaperMath.BwFilterPreset.class,
                state.getString(STATE_WALLPAPER_FILTER),
                selectedFilter);
        }
        if (state.containsKey(STATE_WALLPAPER_STYLE)) {
            selectedProcedural = parseEnum(
                WallpaperMath.ProceduralStyle.class,
                state.getString(STATE_WALLPAPER_STYLE),
                selectedProcedural);
        }
        if (state.containsKey(STATE_WALLPAPER_TARGET)) {
            selectedTarget = parseEnum(
                WallpaperMath.WallpaperTarget.class,
                state.getString(STATE_WALLPAPER_TARGET),
                selectedTarget);
        }
        if (state.containsKey(STATE_WALLPAPER_MODE)) {
            selectedMode = parseEnum(
                MonoPreferences.WallpaperMode.class,
                state.getString(STATE_WALLPAPER_MODE),
                selectedMode);
        }
        if (state.containsKey(STATE_LIVE_SEED)) {
            selectedLiveSeed = WallpaperMath.LiveColorSeed.fromName(
                state.getString(STATE_LIVE_SEED));
        }
        if (state.containsKey(STATE_ICON_STYLE)) {
            selectedIconStyle = IconRenderMath.IconVisualStyle.fromString(
                state.getString(STATE_ICON_STYLE));
        }
        if (state.containsKey(STATE_HOME_SCRIM)) {
            homeScrimPercent = clampScrim(
                state.getInt(STATE_HOME_SCRIM, homeScrimPercent));
        }
        if (state.containsKey(STATE_AUTO_LAUNCH)) {
            autoLaunchSingleMatch = state.getBoolean(
                STATE_AUTO_LAUNCH, autoLaunchSingleMatch);
        }
        if (state.containsKey(STATE_WALLPAPER_URI)) {
            pickedUri = parseUri(state.getString(STATE_WALLPAPER_URI));
        }
        if (state.containsKey(STATE_ICON_SHAPE)) {
            selectedIconShape = parseEnum(
                IconRenderMath.IconShape.class,
                state.getString(STATE_ICON_SHAPE),
                selectedIconShape);
        }
        if (state.containsKey(STATE_ICON_SIZE_DP)) {
            selectedIconSizeDp = IconRenderMath.clampIconSizeDp(
                state.getInt(STATE_ICON_SIZE_DP, selectedIconSizeDp));
        }
        if (state.containsKey(STATE_ICON_SCALE_PERCENT)) {
            selectedIconScalePercent = IconRenderMath.clampIconScalePercent(
                state.getInt(STATE_ICON_SCALE_PERCENT, selectedIconScalePercent));
        }
        if (state.containsKey(STATE_LAYOUT_PRESET)) {
            selectedLayoutPreset = HomeLayoutMath.HomeLayoutPreset.fromString(
                state.getString(STATE_LAYOUT_PRESET));
        }
    }

    private void applyStateToViews() {
        isSyncingUi = true;
        try {
            applyPreviewState();
            if (launcherAndToolsSectionView != null) {
                launcherAndToolsSectionView.setDefaultHome(
                    SystemSettingsNavigator.isDefaultHome(this));
                launcherAndToolsSectionView.setAutoLaunchEnabled(autoLaunchSingleMatch);
                launcherAndToolsSectionView.setOemFamily(oemFamily);
            }
            if (wallpaperSectionView != null) {
                wallpaperSectionView.setOemFamily(oemFamily);
                wallpaperSectionView.setState(
                    pickedUri, selectedFilter, selectedProcedural, selectedTarget,
                    selectedLiveSeed);
            }
        } finally {
            isSyncingUi = false;
        }
    }

    private void onIconConfigChanged() {
        if (preferences == null || isFinishing() || isDestroyed()) {
            return;
        }
        selectedIconStyle = preferences.getIconStyle();
        selectedIconShape = preferences.getIconShape();
        selectedIconSizeDp = preferences.getIconSizeDp();
        selectedIconScalePercent = preferences.getIconScalePercent();
        applyPreviewState();
    }

    private void onLayoutConfigChanged() {
        if (preferences == null || isFinishing() || isDestroyed()) {
            return;
        }
        selectedLayoutPreset = preferences.getHomeLayoutPreset();
        homeScrimPercent = clampScrim(preferences.getHomeScrimPercent());
        applyPreviewState();
    }

    private int computeLauncherTint() {
        boolean lightSeed = selectedMode == MonoPreferences.WallpaperMode.PROCEDURAL
            && !selectedLiveSeed.darkBackground;
        return lightSeed
            ? IconGrayscaleRenderer.TINT_BLACK : IconGrayscaleRenderer.TINT_WHITE;
    }

    private void applyPreviewState() {
        if (previewCard == null) {
            return;
        }
        previewCard.setStyle(selectedIconStyle);
        previewCard.setLiveSeed(selectedLiveSeed);
        previewCard.setScrimPercent(homeScrimPercent);
        previewCard.setLayoutPreset(selectedLayoutPreset);
        previewCard.setIconShape(selectedIconShape);
        previewCard.setIconSizeDp(selectedIconSizeDp);
        previewCard.setIconScalePercent(selectedIconScalePercent);
        previewCard.setTint(computeLauncherTint());
    }

    private void persistStateToPreferences() {
        if (preferences == null) {
            return;
        }
        if (preferences.getWallpaperFilter() != selectedFilter) {
            preferences.setWallpaperFilter(selectedFilter);
        }
        if (preferences.getWallpaperStyle() != selectedProcedural) {
            preferences.setWallpaperStyle(selectedProcedural);
        }
        if (preferences.getWallpaperTarget() != selectedTarget) {
            preferences.setWallpaperTarget(selectedTarget);
        }
        if (preferences.getLiveColorSeed() != selectedLiveSeed) {
            preferences.setLiveColorSeed(selectedLiveSeed);
        }
        if (preferences.getWallpaperMode() != selectedMode) {
            preferences.setWallpaperMode(selectedMode);
        }
        String uriText = pickedUri != null ? pickedUri.toString() : "";
        if (!uriText.equals(preferences.getLastPhotoUri())) {
            preferences.setLastPhotoUri(uriText);
        }
        if (preferences.getIconStyle() != selectedIconStyle) {
            preferences.setIconStyle(selectedIconStyle);
        }
        if (preferences.getIconShape() != selectedIconShape) {
            preferences.setIconShape(selectedIconShape);
        }
        if (preferences.getIconSizeDp() != selectedIconSizeDp) {
            preferences.setIconSizeDp(selectedIconSizeDp);
        }
        if (preferences.getIconScalePercent() != selectedIconScalePercent) {
            preferences.setIconScalePercent(selectedIconScalePercent);
        }
        if (preferences.getHomeLayoutPreset() != selectedLayoutPreset) {
            preferences.setHomeLayoutPreset(selectedLayoutPreset);
        }
        if (preferences.getHomeScrimPercent() != homeScrimPercent) {
            preferences.setHomeScrimPercent(homeScrimPercent);
        }
        if (preferences.getAutoLaunchSingleMatch() != autoLaunchSingleMatch) {
            preferences.setAutoLaunchSingleMatch(autoLaunchSingleMatch);
        }
    }

    private static int clampScrim(int percent) {
        return Math.max(MIN_SCRIM_PERCENT, Math.min(MAX_SCRIM_PERCENT, percent));
    }

    private static Uri parseUri(String raw) {
        if (raw == null || raw.trim().isEmpty()) {
            return null;
        }
        try {
            return Uri.parse(raw.trim());
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static <T extends Enum<T>> T parseEnum(Class<T> enumType, String raw, T fallback) {
        if (raw == null || raw.trim().isEmpty()) {
            return fallback;
        }
        try {
            return Enum.valueOf(enumType, raw.trim());
        } catch (IllegalArgumentException e) {
            return fallback;
        }
    }

    // ------------------------------------------------------------------
    // Wallpaper Studio integration
    // ------------------------------------------------------------------

    private void launchPhotoPicker() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ApiCapabilities.supportsSystemPhotoPicker(Build.VERSION.SDK_INT)) {
            Intent pick = new Intent(MediaStore.ACTION_PICK_IMAGES);
            pick.setType("image/*");
            if (pick.resolveActivity(getPackageManager()) != null) {
                try {
                    startActivityForResult(pick, WallpaperSectionView.REQUEST_PICK_PHOTO);
                    return;
                } catch (ActivityNotFoundException | SecurityException ignored) {
                    // Fall through to ACTION_OPEN_DOCUMENT.
                }
            }
        }
        Intent open = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        open.addCategory(Intent.CATEGORY_OPENABLE);
        open.setType("image/*");
        open.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
            | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        try {
            startActivityForResult(open, WallpaperSectionView.REQUEST_PICK_PHOTO);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, "No gallery picker available", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == SystemSettingsNavigator.REQUEST_ROLE_HOME) {
            refreshHeader();
            if (resultCode == RESULT_OK) {
                Toast.makeText(this, "Default Home updated", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        if (requestCode != WallpaperSectionView.REQUEST_PICK_PHOTO
                || resultCode != RESULT_OK) {
            return;
        }
        Uri uri = data != null ? data.getData() : null;
        if (uri == null) {
            Toast.makeText(this, "No photo returned", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            getContentResolver().takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException | IllegalArgumentException ignored) {
            // Photo Picker may hand out a session grant only; decoding handles expiry safely.
        }
        pickedUri = uri;
        if (wallpaperSectionView != null) {
            wallpaperSectionView.setPickedUri(uri);
            selectedFilter = wallpaperSectionView.getSelectedFilter();
            selectedProcedural = wallpaperSectionView.getSelectedProceduralStyle();
            selectedTarget = wallpaperSectionView.getSelectedTarget();
            selectedLiveSeed = wallpaperSectionView.getSelectedLiveSeed();
        }
        persistStateToPreferences();
        refreshWallpaperPreview();
        Toast.makeText(
            this, "Photo ready - choose a B&W filter and apply", Toast.LENGTH_SHORT).show();
    }

    private void handleWallpaperSelectionChanged() {
        if (wallpaperSectionView == null) {
            return;
        }
        Uri oldUri = pickedUri;
        WallpaperMath.BwFilterPreset oldFilter = selectedFilter;
        WallpaperMath.ProceduralStyle oldProcedural = selectedProcedural;
        pickedUri = wallpaperSectionView.getPickedUri();
        selectedFilter = wallpaperSectionView.getSelectedFilter();
        selectedProcedural = wallpaperSectionView.getSelectedProceduralStyle();
        selectedTarget = wallpaperSectionView.getSelectedTarget();
        selectedLiveSeed = wallpaperSectionView.getSelectedLiveSeed();
        boolean uriChanged = !Objects.equals(oldUri, pickedUri);
        boolean filterChanged = pickedUri != null && oldFilter != selectedFilter;
        boolean proceduralChanged = pickedUri == null && oldProcedural != selectedProcedural;
        boolean previewSourceChanged = uriChanged || filterChanged || proceduralChanged;
        persistStateToPreferences();
        applyPreviewState();
        if (previewSourceChanged) {
            refreshWallpaperPreview();
        }
    }

    private void startWallpaperApply() {
        if (wallpaperEngine == null || wallpaperSectionView == null) {
            if (wallpaperSectionView != null) {
                wallpaperSectionView.finishApply();
            }
            return;
        }
        Uri uri = pickedUri;
        WallpaperMath.BwFilterPreset filter = selectedFilter;
        WallpaperMath.ProceduralStyle style = selectedProcedural;
        WallpaperMath.WallpaperTarget target = selectedTarget;
        WallpaperEngine.ApplyCallback callback = (success, message) -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            if (wallpaperSectionView != null) {
                wallpaperSectionView.finishApply();
            }
            String safeMessage = message != null ? message : "Wallpaper update finished";
            Toast.makeText(this, safeMessage, Toast.LENGTH_SHORT).show();
        };
        try {
            if (uri != null) {
                wallpaperEngine.applyGallery(uri, filter, target, callback);
            } else {
                wallpaperEngine.applyProcedural(style, target, callback);
            }
        } catch (RuntimeException e) {
            wallpaperSectionView.finishApply();
            Toast.makeText(this, "Could not start wallpaper apply", Toast.LENGTH_SHORT).show();
        }
    }

    private void startLiveWallpaper() {
        if (wallpaperSectionView == null || preferences == null) {
            if (wallpaperSectionView != null) {
                wallpaperSectionView.finishLiveApply();
            }
            return;
        }
        Uri uri = pickedUri;
        selectedFilter = wallpaperSectionView.getSelectedFilter();
        selectedProcedural = wallpaperSectionView.getSelectedProceduralStyle();
        selectedTarget = wallpaperSectionView.getSelectedTarget();
        selectedLiveSeed = wallpaperSectionView.getSelectedLiveSeed();
        persistStateToPreferences();
        if (uri != null) {
            if (wallpaperEngine == null) {
                wallpaperSectionView.finishLiveApply();
                Toast.makeText(this, "Wallpaper engine unavailable", Toast.LENGTH_SHORT).show();
                return;
            }
            int[] bounds = wallpaperEngine.computeCurrentTargetBounds();
            int targetW = bounds != null && bounds.length >= 2 ? bounds[0] : 0;
            int targetH = bounds != null && bounds.length >= 2 ? bounds[1] : 0;
            final WallpaperMath.LiveColorSeed requestedSeed = selectedLiveSeed;
            final WallpaperMath.BwFilterPreset requestedFilter = selectedFilter;
            final WallpaperMath.ProceduralStyle requestedStyle = selectedProcedural;
            final WallpaperMath.WallpaperTarget requestedTarget = selectedTarget;
            wallpaperEngine.saveLiveWallpaperPhotoAsync(
                this, uri, requestedFilter, targetW, targetH, success -> {
                    if (isFinishing() || isDestroyed()) {
                        return;
                    }
                    if (wallpaperSectionView != null) {
                        wallpaperSectionView.finishLiveApply();
                    }
                    if (Boolean.TRUE.equals(success)) {
                        selectedMode = MonoPreferences.WallpaperMode.PHOTO;
                        selectedLiveSeed = requestedSeed;
                        selectedFilter = requestedFilter;
                        selectedProcedural = requestedStyle;
                        selectedTarget = requestedTarget;
                        preferences.setWallpaperMode(MonoPreferences.WallpaperMode.PHOTO);
                        preferences.setLiveWallpaperUsesPhoto(true);
                        preferences.setWallpaperFilter(selectedFilter);
                        preferences.setWallpaperStyle(selectedProcedural);
                        preferences.setWallpaperTarget(selectedTarget);
                        preferences.setLiveColorSeed(selectedLiveSeed);
                        preferences.notifyLiveWallpaperChanged();
                        persistStateToPreferences();
                        applyPreviewState();
                        boolean opened = SystemSettingsNavigator.openLiveWallpaperPicker(
                            this, new ComponentName(this, MonoLiveWallpaperService.class));
                        if (!opened) {
                            Toast.makeText(
                                this, "Could not open live wallpaper picker",
                                Toast.LENGTH_SHORT).show();
                        }
                    } else {
                        Toast.makeText(
                            this, "Could not prepare B&W live wallpaper",
                            Toast.LENGTH_SHORT).show();
                    }
                });
        } else {
            selectedMode = MonoPreferences.WallpaperMode.PROCEDURAL;
            if (wallpaperEngine != null) {
                wallpaperEngine.clearLiveWallpaperPhoto(this);
            } else {
                preferences.setWallpaperMode(MonoPreferences.WallpaperMode.PROCEDURAL);
                preferences.setLiveWallpaperUsesPhoto(false);
            }
            preferences.setWallpaperFilter(selectedFilter);
            preferences.setWallpaperStyle(selectedProcedural);
            preferences.setWallpaperTarget(selectedTarget);
            preferences.setLiveColorSeed(selectedLiveSeed);
            preferences.notifyLiveWallpaperChanged();
            persistStateToPreferences();
            applyPreviewState();
            wallpaperSectionView.finishLiveApply();
            boolean opened = SystemSettingsNavigator.openLiveWallpaperPicker(
                this, new ComponentName(this, MonoLiveWallpaperService.class));
            if (!opened) {
                Toast.makeText(
                    this, "Could not open live wallpaper picker",
                    Toast.LENGTH_SHORT).show();
            }
        }
    }

    private String buildPreviewKey() {
        String uriPart = pickedUri != null ? pickedUri.toString() : "";
        return uriPart + "|" + selectedFilter.name() + "|" + selectedProcedural.name();
    }

    private void refreshWallpaperPreview() {
        if (wallpaperEngine == null || previewCard == null) {
            return;
        }
        lastPreviewKey = buildPreviewKey();
        final int requestId = ++previewRequestId;
        WallpaperEngine.PreviewCallback callback = bitmap -> {
            if (isFinishing() || isDestroyed()) {
                recycleIfNeeded(bitmap);
                return;
            }
            if (requestId != previewRequestId) {
                recycleIfNeeded(bitmap);
                return;
            }
            replacePreviewBitmap(bitmap);
        };
        if (pickedUri != null) {
            wallpaperEngine.loadGalleryPreview(pickedUri, selectedFilter, callback);
        } else {
            wallpaperEngine.loadProceduralPreview(selectedProcedural, callback);
        }
    }

    private void replacePreviewBitmap(Bitmap bitmap) {
        if (previewCard == null) {
            recycleIfNeeded(bitmap);
            return;
        }
        Bitmap previous = cachedPreviewBitmap;
        previewCard.clearBackdrop();
        if (previous != null && previous != bitmap && !previous.isRecycled()) {
            previous.recycle();
        }
        cachedPreviewBitmap = bitmap;
        if (bitmap != null && !bitmap.isRecycled()) {
            previewCard.setBackdropBitmap(bitmap);
        }
    }

    private static void recycleIfNeeded(Bitmap bitmap) {
        if (bitmap != null && !bitmap.isRecycled()) {
            bitmap.recycle();
        }
    }

    // ------------------------------------------------------------------
    // Launcher & tools callbacks
    // ------------------------------------------------------------------

    private void requestDefaultHome() {
        Intent roleIntent = SystemSettingsNavigator.createDefaultHomeRoleIntent(this);
        if (roleIntent != null) {
            try {
                startActivityForResult(roleIntent, SystemSettingsNavigator.REQUEST_ROLE_HOME);
                return;
            } catch (ActivityNotFoundException | SecurityException ignored) {
                // Fall through to the settings fallback.
            }
        }
        boolean opened = SystemSettingsNavigator.openDefaultHomeSettings(this);
        if (!opened) {
            Toast.makeText(this, "Could not open Home settings", Toast.LENGTH_SHORT).show();
        }
    }

    private void openBwHome() {
        Intent home = new Intent(this, MonoHomeActivity.class);
        home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(home);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, "Could not open B&W Home", Toast.LENGTH_SHORT).show();
        }
    }

    private void openColorCorrection() {
        boolean opened = SystemSettingsNavigator.openColorCorrectionSettings(this);
        if (!opened) {
            Toast.makeText(
                this, "Could not open Color correction settings", Toast.LENGTH_SHORT).show();
        }
    }

    private void openWallpaperStyle() {
        boolean opened = SystemSettingsNavigator.openWallpaperAndStyle(this, oemFamily);
        if (!opened) {
            Toast.makeText(
                this, "Could not open Wallpaper & style", Toast.LENGTH_SHORT).show();
        }
    }

    // ------------------------------------------------------------------
    // Lifecycle
    // ------------------------------------------------------------------

    @Override
    protected void onResume() {
        super.onResume();
        refreshHeader();
        if (homeLayoutSectionView != null) {
            homeLayoutSectionView.refreshFromPreferences();
        }
        if (preferences != null) {
            selectedIconStyle = preferences.getIconStyle();
            selectedIconShape = preferences.getIconShape();
            selectedIconSizeDp = preferences.getIconSizeDp();
            selectedIconScalePercent = preferences.getIconScalePercent();
            selectedLayoutPreset = preferences.getHomeLayoutPreset();
            homeScrimPercent = clampScrim(preferences.getHomeScrimPercent());
            applyPreviewState();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        refreshHeader();
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        updateContentWidth();
        refreshHeader();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_WALLPAPER_FILTER, selectedFilter.name());
        outState.putString(STATE_WALLPAPER_STYLE, selectedProcedural.name());
        outState.putString(STATE_WALLPAPER_TARGET, selectedTarget.name());
        outState.putString(STATE_WALLPAPER_URI, pickedUri != null ? pickedUri.toString() : null);
        outState.putString(STATE_WALLPAPER_MODE, selectedMode.name());
        outState.putString(STATE_ICON_STYLE, selectedIconStyle.name());
        outState.putString(STATE_ICON_SHAPE, selectedIconShape.name());
        outState.putInt(STATE_ICON_SIZE_DP, selectedIconSizeDp);
        outState.putInt(STATE_ICON_SCALE_PERCENT, selectedIconScalePercent);
        outState.putString(STATE_LAYOUT_PRESET, selectedLayoutPreset.name());
        outState.putInt(STATE_HOME_SCRIM, homeScrimPercent);
        outState.putString(STATE_LIVE_SEED, selectedLiveSeed.name());
        outState.putBoolean(STATE_AUTO_LAUNCH, autoLaunchSingleMatch);
    }

    @Override
    protected void onRestoreInstanceState(Bundle savedInstanceState) {
        super.onRestoreInstanceState(savedInstanceState);
        if (savedInstanceState == null) {
            return;
        }
        restoreStateFromBundle(savedInstanceState);
        applyStateToViews();
        persistStateToPreferences();
        refreshHeader();
        String restoredKey = buildPreviewKey();
        if (!restoredKey.equals(lastPreviewKey)) {
            refreshWallpaperPreview();
        }
    }

    @Override
    protected void onDestroy() {
        previewRequestId++;
        if (iconPackSectionView != null) {
            iconPackSectionView.release();
        }
        if (homeLayoutSectionView != null) {
            homeLayoutSectionView.release();
        }
        if (previewCard != null) {
            previewCard.clearBackdrop();
        }
        if (cachedPreviewBitmap != null) {
            if (!cachedPreviewBitmap.isRecycled()) {
                cachedPreviewBitmap.recycle();
            }
            cachedPreviewBitmap = null;
        }
        if (wallpaperEngine != null) {
            wallpaperEngine.shutdown();
        }
        super.onDestroy();
    }
}
