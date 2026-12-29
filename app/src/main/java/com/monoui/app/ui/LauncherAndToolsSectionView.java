package com.monoui.app.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import com.monoui.app.core.ApiCapabilities;
import com.monoui.app.core.IconRenderMath;
import com.monoui.app.core.OemProfile;

import java.util.ArrayList;
import java.util.List;

/**
 * Studio hub controls for the B&W Home launcher, native full-screen grayscale
 * guidance, and OEM icon style settings. All interactions are delivered through
 * the Listener implemented by MainActivity; programmatic state setters never
 * fire callbacks and guard listener recursion with isSyncingUi.
 */
public final class LauncherAndToolsSectionView extends LinearLayout {

    public interface Listener {
        void onDefaultHomeRequested();

        void onOpenBwHomeRequested();

        void onIconStyleChanged(IconRenderMath.IconVisualStyle style);

        void onHomeScrimChanged(int percent);

        void onAutoLaunchChanged(boolean enabled);

        void onOpenColorCorrectionRequested();

        void onOpenWallpaperStyleRequested();
    }

    private static final float CARD_GAP_DP = 12f;
    private static final float TITLE_GAP_DP = 4f;
    private static final float LABEL_TOP_DP = 14f;
    private static final float CHIP_TOP_DP = 8f;
    private static final float CHIP_GAP_DP = 8f;
    private static final float CONTROL_TOP_DP = 12f;
    private static final float NOTE_TOP_DP = 10f;
    private static final float ROW_MIN_HEIGHT_DP = 48f;
    private static final float SWITCH_ROW_TOP_DP = 8f;
    private static final float CHIP_TEXT_SP = 12f;
    private static final int MIN_SCRIM_PERCENT = 0;
    private static final int MAX_SCRIM_PERCENT = 85;
    private static final int DEFAULT_SCRIM_PERCENT = 45;

    private static final IconRenderMath.IconVisualStyle[] ICON_STYLE_VALUES =
        IconRenderMath.IconVisualStyle.values();

    private final Listener listener;
    private final List<TextView> styleChips = new ArrayList<>();

    private final TextView homeStatus;
    private final Button homeButton;
    private final TextView dimLabel;
    private final SeekBar dimSeekBar;
    private final Switch autoLaunchSwitch;
    private final TextView grayscaleGuidance;
    private final TextView iconStyleGuidance;

    private boolean isSyncingUi;
    private boolean defaultHome;
    private IconRenderMath.IconVisualStyle selectedIconStyle =
        IconRenderMath.IconVisualStyle.MONO_LIGHT;
    private int homeScrimPercent = DEFAULT_SCRIM_PERCENT;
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
            "Uniform grayscale icons for every app, favorites dock, and a searchable "
                + "alphabetical drawer.",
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

        homeCard.addView(makeCaption(context, "ICON STYLE", LABEL_TOP_DP));
        addStyleChipRow(context, homeCard);

        homeCard.addView(makeCaption(context, "HOME WALLPAPER DIM", LABEL_TOP_DP));
        dimLabel = UiFactory.text(
            context, buildDimLabel(homeScrimPercent),
            UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
        homeCard.addView(dimLabel);

        dimSeekBar = new SeekBar(context);
        dimSeekBar.setMax(MAX_SCRIM_PERCENT);
        dimSeekBar.setProgress(clampScrim(homeScrimPercent));
        UiFactory.tintSeekBar(dimSeekBar, UiFactory.COLOR_TEXT);
        LayoutParams seekParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        seekParams.topMargin = UiFactory.dp(context, CHIP_TOP_DP);
        dimSeekBar.setLayoutParams(seekParams);
        dimSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (isSyncingUi) {
                    return;
                }
                homeScrimPercent = clampScrim(progress);
                dimLabel.setText(buildDimLabel(homeScrimPercent));
                if (fromUser && listener != null) {
                    listener.onHomeScrimChanged(homeScrimPercent);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        homeCard.addView(dimSeekBar);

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
            context, "Opens the only matching app as you type in the drawer.",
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
            "Optional Pinned B&W Shortcuts: long-press any app in the B&W App Drawer to pin a "
                + "grayscale shortcut. OEM launchers stamp a tiny badge on pinned shortcuts "
                + "because the shortcut was requested by a third-party app rather than created "
                + "natively by the launcher.");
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
            "MonoUI uses zero AccessibilityService - this is Android's built-in hardware "
                + "grayscale path.",
            UiFactory.COLOR_TEXT_SECONDARY, 11f, false);
        noAccessibilityNote.setLineSpacing(0f, 1.2f);
        LayoutParams noAccessibilityParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        noAccessibilityParams.topMargin = UiFactory.dp(context, CHIP_TOP_DP);
        noAccessibilityNote.setLayoutParams(noAccessibilityParams);
        grayscaleCard.addView(noAccessibilityNote);
        addCard(grayscaleCard, CARD_GAP_DP);

        // Card 3: OEM icon style.
        LinearLayout iconStyleCard = UiFactory.card(context);
        iconStyleCard.addView(UiFactory.text(
            context, "OEM Icon Style", UiFactory.COLOR_TEXT, 15f, true));

        TextView iconStyleSubtitle = UiFactory.text(
            context,
            "Match launcher themed icons to your monochrome wallpaper and palette.",
            UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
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

        updateStyleChipSelection();
        updateHomeUi();
    }

    public void setDefaultHome(boolean isDefault) {
        defaultHome = isDefault;
        updateHomeUi();
    }

    public void setIconStyle(IconRenderMath.IconVisualStyle style) {
        selectedIconStyle = style != null
            ? style : IconRenderMath.IconVisualStyle.MONO_LIGHT;
        updateStyleChipSelection();
    }

    public void setHomeScrimPercent(int percent) {
        homeScrimPercent = clampScrim(percent);
        if (dimSeekBar != null) {
            isSyncingUi = true;
            dimSeekBar.setProgress(homeScrimPercent);
            isSyncingUi = false;
        }
        if (dimLabel != null) {
            dimLabel.setText(buildDimLabel(homeScrimPercent));
        }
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

    private static TextView makeCaption(Context context, String label, float topMarginDp) {
        TextView caption = UiFactory.text(
            context, label, UiFactory.COLOR_TEXT_SECONDARY, 12f, true);
        caption.setLetterSpacing(0.06f);
        caption.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        LayoutParams params = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        params.topMargin = UiFactory.dp(context, topMarginDp);
        caption.setLayoutParams(params);
        return caption;
    }

    private void addStyleChipRow(Context context, LinearLayout parent) {
        HorizontalScrollView scroll = new HorizontalScrollView(context);
        scroll.setHorizontalScrollBarEnabled(false);
        LayoutParams scrollParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        scrollParams.topMargin = UiFactory.dp(context, CHIP_TOP_DP);
        scroll.setLayoutParams(scrollParams);

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(HORIZONTAL);
        row.setBaselineAligned(false);
        scroll.addView(row, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT));

        for (int i = 0; i < ICON_STYLE_VALUES.length; i++) {
            final IconRenderMath.IconVisualStyle style = ICON_STYLE_VALUES[i];
            TextView chip = UiFactory.chip(context, style.label);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_PX,
                UiFactory.sp(context, CHIP_TEXT_SP));
            LayoutParams chipParams = new LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            if (i < ICON_STYLE_VALUES.length - 1) {
                chipParams.setMarginEnd(UiFactory.dp(context, CHIP_GAP_DP));
            }
            chip.setLayoutParams(chipParams);
            chip.setOnClickListener(view -> {
                if (selectedIconStyle == style) {
                    return;
                }
                selectedIconStyle = style;
                updateStyleChipSelection();
                if (listener != null) {
                    listener.onIconStyleChanged(style);
                }
            });
            styleChips.add(chip);
            row.addView(chip);
        }
        parent.addView(scroll);
    }

    private void updateStyleChipSelection() {
        for (int i = 0; i < styleChips.size(); i++) {
            UiFactory.styleChip(
                styleChips.get(i), ICON_STYLE_VALUES[i] == selectedIconStyle);
        }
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

    private static String buildDimLabel(int percent) {
        return "Wallpaper dim: " + percent + "%";
    }

    private static String buildIconStyleGuidance() {
        int sdkInt = Build.VERSION.SDK_INT;
        if (ApiCapabilities.supportsAutoForcedThemedIcons(sdkInt)) {
            return "Android 16 QPR2+/17 (API 36+) can auto-theme third-party icons once themed "
                + "icons are enabled. Open Wallpaper & style to review the launcher's setting.";
        }
        if (ApiCapabilities.supportsThemedIcons(sdkInt)) {
            return "Android 13-15 (API 33-35): themed icons are opt-in through your launcher's "
                + "Wallpaper & style screen (Android 16 QPR2+/17 adds auto-theming).";
        }
        return "Android 12-12L (API 31-32): no system themed-icon toggle; use Light Mono, Dark "
            + "Plate, Noir Contrast, or Text Only in MonoUI's B&W Home.";
    }

    private static int clampScrim(int percent) {
        return Math.max(MIN_SCRIM_PERCENT, Math.min(MAX_SCRIM_PERCENT, percent));
    }
}
