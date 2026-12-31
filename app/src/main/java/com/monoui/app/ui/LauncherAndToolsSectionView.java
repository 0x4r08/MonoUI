package com.monoui.app.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Build;
import android.view.Gravity;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.Switch;
import android.widget.TextView;

import com.monoui.app.core.ApiCapabilities;
import com.monoui.app.core.OemProfile;

/**
 * Studio controls for the B&W Home launcher, native full-screen grayscale
 * guidance, and OEM icon style guidance. Icon style, shape, pack, size, blur,
 * scrim, layout, and gestures live in their dedicated Studio sections.
 */
public final class LauncherAndToolsSectionView extends LinearLayout {

    public interface Listener {
        void onDefaultHomeRequested();

        void onOpenBwHomeRequested();

        void onAutoLaunchChanged(boolean enabled);

        void onOpenColorCorrectionRequested();

        void onOpenWallpaperStyleRequested();
    }

    private static final float CARD_GAP_DP = 12f;
    private static final float TITLE_GAP_DP = 4f;
    private static final float CHIP_TOP_DP = 8f;
    private static final float CONTROL_TOP_DP = 12f;
    private static final float NOTE_TOP_DP = 10f;
    private static final float ROW_MIN_HEIGHT_DP = 48f;
    private static final float SWITCH_ROW_TOP_DP = 8f;

    private final Listener listener;
    private final TextView homeStatus;
    private final Button homeButton;
    private final Switch autoLaunchSwitch;
    private final TextView grayscaleGuidance;
    private final TextView iconStyleGuidance;
    private final TextView iconStyleSubtitle;

    private boolean isSyncingUi;
    private boolean defaultHome;
    private boolean autoLaunchEnabled;
    private OemProfile.OemFamily oemFamily = OemProfile.OemFamily.GENERIC;

    public LauncherAndToolsSectionView(Context context) {
        this(context, null, OemProfile.OemFamily.GENERIC);
    }

    public LauncherAndToolsSectionView(Context context, Listener listener) {
        this(context, listener, OemProfile.OemFamily.GENERIC);
    }

    public LauncherAndToolsSectionView(Context context, Listener listener,
            OemProfile.OemFamily family) {
        super(context);
        this.listener = listener;
        this.oemFamily = family != null ? family : OemProfile.OemFamily.GENERIC;
        setOrientation(VERTICAL);

        // Card 1: B&W Home launcher.
        LinearLayout homeCard = UiFactory.card(context);
        homeCard.addView(UiFactory.text(
            context, "B&W Home Launcher", UiFactory.COLOR_TEXT, 15f, true));

        TextView homeSubtitle = UiFactory.text(
            context,
            "3-tier frameless transparent icons, snap pages, auto-categorized app page, "
                + "folders, widgets, and offline search + calculator.",
            UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
        homeSubtitle.setLineSpacing(0f, 1.2f);
        LayoutParams homeSubtitleParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        homeSubtitleParams.topMargin = UiFactory.dp(context, TITLE_GAP_DP);
        homeSubtitle.setLayoutParams(homeSubtitleParams);
        homeCard.addView(homeSubtitle);

        homeStatus = UiFactory.text(
            context, "MonoUI is not your default Home yet",
            UiFactory.COLOR_TEXT_SECONDARY, 12f, true);
        LayoutParams statusParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        statusParams.topMargin = UiFactory.dp(context, CHIP_TOP_DP);
        homeStatus.setLayoutParams(statusParams);
        homeCard.addView(homeStatus);

        homeButton = UiFactory.primaryButton(context, "Set as Default Home");
        LayoutParams homeButtonParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        homeButtonParams.topMargin = UiFactory.dp(context, CONTROL_TOP_DP);
        homeButton.setLayoutParams(homeButtonParams);
        homeButton.setOnClickListener(view -> {
            if (listener == null) {
                return;
            }
            if (defaultHome) {
                listener.onOpenBwHomeRequested();
            } else {
                listener.onDefaultHomeRequested();
            }
        });
        homeCard.addView(homeButton);

        LinearLayout autoRow = new LinearLayout(context);
        autoRow.setOrientation(HORIZONTAL);
        autoRow.setGravity(Gravity.CENTER_VERTICAL);
        autoRow.setBaselineAligned(false);
        autoRow.setMinimumHeight(UiFactory.dp(context, ROW_MIN_HEIGHT_DP));
        LayoutParams autoRowParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        autoRowParams.topMargin = UiFactory.dp(context, SWITCH_ROW_TOP_DP);
        autoRow.setLayoutParams(autoRowParams);

        LinearLayout autoTextColumn = new LinearLayout(context);
        autoTextColumn.setOrientation(VERTICAL);
        autoTextColumn.setLayoutParams(new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        TextView autoTitle = UiFactory.text(
            context, "Auto-launch single search match", UiFactory.COLOR_TEXT, 14f, false);
        autoTextColumn.addView(autoTitle);

        TextView autoHint = UiFactory.text(
            context, "Opens the only matching app as you type in Search/Calculator.",
            UiFactory.COLOR_TEXT_SECONDARY, 11f, false);
        autoHint.setLineSpacing(0f, 1.2f);
        autoTextColumn.addView(autoHint);
        autoRow.addView(autoTextColumn);

        autoLaunchSwitch = new Switch(context);
        UiFactory.tintSwitch(autoLaunchSwitch, UiFactory.COLOR_TEXT);
        autoLaunchSwitch.setChecked(autoLaunchEnabled);
        autoLaunchSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isSyncingUi) {
                return;
            }
            autoLaunchEnabled = isChecked;
            if (listener != null) {
                listener.onAutoLaunchChanged(isChecked);
            }
        });
        autoRow.addView(autoLaunchSwitch);
        homeCard.addView(autoRow);

        TextView shortcutNote = UiFactory.infoPill(
            context,
            "Optional Pinned B&W Shortcuts: long-press any app on the App Page to pin a "
                + "frameless B&W shortcut. OEM launchers stamp a tiny badge because the "
                + "shortcut was requested by a third-party app.");
        LayoutParams shortcutParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        shortcutParams.topMargin = UiFactory.dp(context, NOTE_TOP_DP);
        shortcutNote.setLayoutParams(shortcutParams);
        homeCard.addView(shortcutNote);
        addCard(homeCard, 0f);

        // Card 2: Native full-screen grayscale guidance.
        LinearLayout grayscaleCard = UiFactory.card(context);
        grayscaleCard.addView(UiFactory.text(
            context, "Native Full-Screen Grayscale", UiFactory.COLOR_TEXT, 15f, true));

        TextView grayscaleSubtitle = UiFactory.text(
            context,
            "System color correction applies to every app, icon, photo, and video.",
            UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
        grayscaleSubtitle.setLineSpacing(0f, 1.2f);
        LayoutParams grayscaleSubtitleParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        grayscaleSubtitleParams.topMargin = UiFactory.dp(context, TITLE_GAP_DP);
        grayscaleSubtitle.setLayoutParams(grayscaleSubtitleParams);
        grayscaleCard.addView(grayscaleSubtitle);

        grayscaleGuidance = UiFactory.infoPill(
            context, OemProfile.getGrayscaleGuidance(oemFamily, Build.VERSION.SDK_INT));
        LayoutParams grayscaleGuidanceParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        grayscaleGuidanceParams.topMargin = UiFactory.dp(context, NOTE_TOP_DP);
        grayscaleGuidance.setLayoutParams(grayscaleGuidanceParams);
        grayscaleCard.addView(grayscaleGuidance);

        Button colorCorrectionButton = UiFactory.secondaryButton(
            context, "Open Color Correction");
        LayoutParams colorCorrectionParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        colorCorrectionParams.topMargin = UiFactory.dp(context, CONTROL_TOP_DP);
        colorCorrectionButton.setLayoutParams(colorCorrectionParams);
        colorCorrectionButton.setOnClickListener(view -> {
            if (listener != null) {
                listener.onOpenColorCorrectionRequested();
            }
        });
        grayscaleCard.addView(colorCorrectionButton);

        TextView noAccessibilityNote = UiFactory.text(
            context,
            "MonoUI uses zero AccessibilityService and no privileged permissions - this is "
                + "Android's built-in hardware grayscale path.",
            UiFactory.COLOR_TEXT_SECONDARY, 11f, false);
        noAccessibilityNote.setLineSpacing(0f, 1.2f);
        LayoutParams noAccessibilityParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        noAccessibilityParams.topMargin = UiFactory.dp(context, CHIP_TOP_DP);
        noAccessibilityNote.setLayoutParams(noAccessibilityParams);
        grayscaleCard.addView(noAccessibilityNote);
        addCard(grayscaleCard, CARD_GAP_DP);

        // Card 3: OEM icon style guidance.
        LinearLayout iconStyleCard = UiFactory.card(context);
        iconStyleCard.addView(UiFactory.text(
            context, "Icon Style Guidance", UiFactory.COLOR_TEXT, 15f, true));

        iconStyleSubtitle = UiFactory.text(
            context, buildIconStyleSubtitle(), UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
        iconStyleSubtitle.setLineSpacing(0f, 1.2f);
        LayoutParams iconStyleSubtitleParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        iconStyleSubtitleParams.topMargin = UiFactory.dp(context, TITLE_GAP_DP);
        iconStyleSubtitle.setLayoutParams(iconStyleSubtitleParams);
        iconStyleCard.addView(iconStyleSubtitle);

        iconStyleGuidance = UiFactory.infoPill(context, buildIconStyleGuidance());
        LayoutParams iconStyleGuidanceParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        iconStyleGuidanceParams.topMargin = UiFactory.dp(context, NOTE_TOP_DP);
        iconStyleGuidance.setLayoutParams(iconStyleGuidanceParams);
        iconStyleCard.addView(iconStyleGuidance);

        Button wallpaperStyleButton = UiFactory.secondaryButton(
            context, "Open Wallpaper & Style");
        LayoutParams wallpaperStyleParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        wallpaperStyleParams.topMargin = UiFactory.dp(context, CONTROL_TOP_DP);
        wallpaperStyleButton.setLayoutParams(wallpaperStyleParams);
        wallpaperStyleButton.setOnClickListener(view -> {
            if (listener != null) {
                listener.onOpenWallpaperStyleRequested();
            }
        });
        iconStyleCard.addView(wallpaperStyleButton);
        addCard(iconStyleCard, CARD_GAP_DP);

        updateHomeUi();
    }

    public void setDefaultHome(boolean isDefault) {
        defaultHome = isDefault;
        updateHomeUi();
    }

    public void setAutoLaunchEnabled(boolean enabled) {
        autoLaunchEnabled = enabled;
        if (autoLaunchSwitch != null) {
            isSyncingUi = true;
            autoLaunchSwitch.setChecked(enabled);
            isSyncingUi = false;
        }
    }

    public void setOemFamily(OemProfile.OemFamily family) {
        oemFamily = family != null ? family : OemProfile.OemFamily.GENERIC;
        if (grayscaleGuidance != null) {
            grayscaleGuidance.setText(
                OemProfile.getGrayscaleGuidance(oemFamily, Build.VERSION.SDK_INT));
        }
        if (iconStyleGuidance != null) {
            iconStyleGuidance.setText(buildIconStyleGuidance());
        }
        if (iconStyleSubtitle != null) {
            iconStyleSubtitle.setText(buildIconStyleSubtitle());
        }
    }

    private void addCard(LinearLayout card, float topMarginDp) {
        LayoutParams params = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        if (topMarginDp > 0f) {
            params.topMargin = UiFactory.dp(getContext(), topMarginDp);
        }
        card.setLayoutParams(params);
        addView(card);
    }

    private void updateHomeUi() {
        if (homeStatus == null || homeButton == null) {
            return;
        }
        homeStatus.setText(homeStatusLabel());
        homeStatus.setTextColor(
            defaultHome ? UiFactory.COLOR_TEXT : UiFactory.COLOR_TEXT_SECONDARY);
        homeButton.setText(homeButtonLabel());
    }

    private String homeStatusLabel() {
        return defaultHome
            ? "MonoUI is your active default Home"
            : "MonoUI is not your default Home yet";
    }

    private String homeButtonLabel() {
        return defaultHome ? "Open B&W Home" : "Set as Default Home";
    }

    private static String buildIconStyleSubtitle() {
        return "MonoUI uses its 3-tier Frameless B&W icons; Android 13+ apps with "
            + "monochrome layers match natively; open Wallpaper & style for system "
            + "themed-icon opt-in.";
    }

    private static String buildIconStyleGuidance() {
        int sdkInt = Build.VERSION.SDK_INT;
        if (ApiCapabilities.supportsAutoForcedThemedIcons(sdkInt)) {
            return "Android 16 QPR2+/17 (API 36+) can auto-theme third-party icons once themed "
                + "icons are enabled. MonoUI's own 3-tier renderer stays in control on Home; "
                + "choose Icon Pack or the opt-in Soft Plate in Icon Packs for dense artwork.";
        }
        if (ApiCapabilities.supportsThemedIcons(sdkInt)) {
            return "Android 13-15 (API 33-35): system themed icons are opt-in through "
                + "Wallpaper & style; MonoUI's Tier 2 extracts native monochrome layers and "
                + "Tier 3 knocks out legacy plates.";
        }
        return "Android 12-12L (API 31-32): no system themed-icon toggle; MonoUI runs Tier 3 "
            + "foreground/legacy plate knockout plus optional Icon Pack, Noir Glyph, Soft "
            + "Plate, and Text Only styles.";
    }
}
