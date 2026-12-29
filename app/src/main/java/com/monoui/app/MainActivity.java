package com.monoui.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.MediaStore;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.LinearLayout.LayoutParams;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.monoui.app.core.ApiCapabilities;
import com.monoui.app.core.GrayscaleEngine;
import com.monoui.app.core.IconCommandParser;
import com.monoui.app.core.IconThemeEngine;
import com.monoui.app.core.OemProfile;
import com.monoui.app.core.PresetStore;
import com.monoui.app.core.ThemeEngine;
import com.monoui.app.core.ThemeJsonMerger;
import com.monoui.app.core.ThemeStyle;
import com.monoui.app.core.WallpaperEngine;
import com.monoui.app.core.WallpaperMath;
import com.monoui.app.grant.ShizukuGranter;
import com.monoui.app.ui.IconThemeSectionView;
import com.monoui.app.ui.OnboardingView;
import com.monoui.app.ui.PreviewCard;
import com.monoui.app.ui.UiFactory;
import com.monoui.app.ui.WallpaperSectionView;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Single-Activity programmatic AMOLED UI for MonoUI v1.2.0: adaptive API 31-37
 * theme controls, B&W Wallpaper Studio, B&W Icons controller and One-Tap Setup.
 */
public class MainActivity extends Activity {

    private static final String STATE_HEX = "state_hex";
    private static final String STATE_STYLE = "state_style";
    private static final String STATE_LAST_VALID_HEX = "state_last_valid_hex";
    private static final String STATE_MONO_INTENT = "state_mono_intent";
    private static final String STATE_WALLPAPER_FILTER = "state_wallpaper_filter";
    private static final String STATE_WALLPAPER_STYLE = "state_wallpaper_style";
    private static final String STATE_WALLPAPER_TARGET = "state_wallpaper_target";
    private static final String STATE_WALLPAPER_URI = "state_wallpaper_uri";
    private static final String STATE_ICON_ENABLED = "state_icon_enabled";
    private static final String STATE_ICON_STATUS = "state_icon_status";

    private static final String STATUS_MONO_ON = "MONO ON";
    private static final String STATUS_MONO_OFF = "MONO OFF";
    private static final String STATUS_NO_ACCESS = "NO ACCESS";

    private static final String PRESET_PURE_NAME = "Pure Monochrome";
    private static final String PRESET_PURE_HEX = "FFFFFF";
    private static final String PRESET_STEALTH_NAME = "Stealth Dark";
    private static final String PRESET_STEALTH_HEX = "1A1A1A";
    private static final String PRESET_SLATE_NAME = "Muted Slate";
    private static final String PRESET_SLATE_HEX = "808080";

    private static final float PAGE_PADDING_H_DP = 20f;
    private static final float PAGE_PADDING_TOP_DP = 16f;
    private static final float PAGE_PADDING_BOTTOM_DP = 28f;
    private static final float SECTION_GAP_DP = 24f;
    private static final float CARD_GAP_DP = 10f;
    private static final float PRESET_GAP_DP = 8f;
    private static final float CARD_PADDING_DP = 16f;
    private static final float PRESET_PADDING_H_DP = 14f;
    private static final float PRESET_PADDING_V_DP = 12f;
    private static final float PRESET_MIN_HEIGHT_DP = 64f;
    private static final float HEX_INPUT_RADIUS_DP = 12f;
    private static final float HEX_INPUT_STROKE_DP = 1f;
    private static final float HEX_INPUT_ERROR_STROKE_DP = 2f;
    private static final float HEX_INPUT_PADDING_H_DP = 14f;
    private static final float HEX_INPUT_PADDING_V_DP = 12f;
    private static final float CHIP_GAP_DP = 8f;
    private static final float PILL_RADIUS_DP = 20f;
    private static final float MIN_TOUCH_DP = 48f;
    private static final float DISABLED_ALPHA = 0.35f;

    private static final int RIPPLE_LIGHT = 0x33FFFFFF;

    private ScrollView mainScroll;
    private LinearLayout mainContent;
    private OnboardingView onboardingView;
    private PreviewCard previewCard;
    private WallpaperSectionView wallpaperSectionView;
    private IconThemeSectionView iconThemeSectionView;
    private TextView statusPill;
    private EditText hexInput;
    private TextView hexError;
    private Button applyButton;
    private Button setupButton;
    private Switch grayscaleSwitch;
    private ShizukuGranter shizukuGranter;
    private WallpaperEngine wallpaperEngine;
    private IconThemeEngine iconThemeEngine;
    private OemProfile.OemFamily oemFamily = OemProfile.OemFamily.GENERIC;
    private final List<TextView> styleChips = new ArrayList<>();
    private final List<ThemeStyle> styleChipValues = new ArrayList<>();

    private ThemeStyle selectedStyle = ThemeStyle.MONOCHROMATIC;
    private boolean monoIntent = true;
    private String rawHexText = PRESET_PURE_HEX;
    private String lastValidHex = PRESET_PURE_HEX;
    private boolean isSyncingUi;
    private boolean isUpdatingEditor;

    private Bitmap cachedPreviewBitmap;
    private int previewRequestId;
    private final AtomicBoolean setupInFlight = new AtomicBoolean(false);
    private final StringBuilder setupNotes = new StringBuilder();
    private int setupPending;
    private boolean setupRunning;

    @Override
    @SuppressWarnings("deprecation")
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            // Android 15+ enforces edge-to-edge for this target; older releases opt in here.
            getWindow().setDecorFitsSystemWindows(false);
        }
        oemFamily = OemProfile.detect(Build.MANUFACTURER, Build.BRAND);
        wallpaperEngine = new WallpaperEngine(this);
        iconThemeEngine = new IconThemeEngine(this);

        buildMainContent();
        onboardingView = new OnboardingView(this, new OnboardingView.Listener() {
            @Override
            public void onOpenShizuku() {
                openShizuku();
            }

            @Override
            public void onGrantViaShizuku() {
                onGrantViaShizukuClicked();
            }

            @Override
            public void onVerifyPermission() {
                onVerifyPermissionClicked();
            }
        });
        shizukuGranter = new ShizukuGranter(this, new ShizukuGranter.Callback() {
            @Override
            public void onShizukuStateChanged() {
                refreshShizukuUi();
            }

            @Override
            public void onGrantFinished(boolean success, String message) {
                Toast.makeText(MainActivity.this, message, Toast.LENGTH_SHORT).show();
                if (success) {
                    syncUiState();
                } else {
                    refreshShizukuUi();
                }
            }
        });
        shizukuGranter.init();

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(UiFactory.COLOR_BG);
        root.addView(mainScroll, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        root.addView(onboardingView, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);

        // Non-cumulative edge-to-edge padding: recompute from the inset values on every dispatch.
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

        String initialHex = PresetStore.getLastHex(this);
        ThemeStyle initialStyle = PresetStore.getLastStyle(this);
        lastValidHex = initialHex;
        setEditor(initialHex, initialStyle);
        refreshStatusPill();
        refreshWallpaperPreview();
    }

    private void buildMainContent() {
        mainScroll = new ScrollView(this);
        mainScroll.setBackgroundColor(UiFactory.COLOR_BG);
        mainScroll.setFillViewport(true);
        mainScroll.setClipToPadding(false);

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
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        mainScroll.addOnLayoutChangeListener((view, left, top, right, bottom,
                oldLeft, oldTop, oldRight, oldBottom) -> updateContentWidth());

        LinearLayout content = mainContent;
        buildHeader(content);

        addSectionLabel(content, "ONE-TAP FULL B&W SETUP", SECTION_GAP_DP);
        buildSetupCard(content);

        addSectionLabel(content, "LIVE QUICK SETTINGS PREVIEW", SECTION_GAP_DP);
        previewCard = new PreviewCard(this);
        LayoutParams previewParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        previewParams.topMargin = UiFactory.dp(this, CARD_GAP_DP);
        previewCard.setLayoutParams(previewParams);
        content.addView(previewCard);

        addSectionLabel(content, "ONE-TAP PRESETS", SECTION_GAP_DP);
        addPreset(content, PRESET_PURE_NAME, PRESET_PURE_HEX, ThemeStyle.MONOCHROMATIC, CARD_GAP_DP);
        addPreset(content, PRESET_STEALTH_NAME, PRESET_STEALTH_HEX, ThemeStyle.MONOCHROMATIC, PRESET_GAP_DP);
        addPreset(content, PRESET_SLATE_NAME, PRESET_SLATE_HEX, ThemeStyle.SPRITZ, PRESET_GAP_DP);

        addSectionLabel(content, "STYLE & COLOR", SECTION_GAP_DP);
        buildStyleAndColorCard(content);

        addSectionLabel(content, "B&W WALLPAPER STUDIO", SECTION_GAP_DP);
        buildWallpaperSection(content);

        addSectionLabel(content, "B&W ICONS", SECTION_GAP_DP);
        buildIconSection(content);

        addSectionLabel(content, "HARDWARE GRAYSCALE", SECTION_GAP_DP);
        buildGrayscaleCard(content);

        buildActionRow(content);
    }

    private void updateContentWidth() {
        if (mainScroll == null || mainContent == null) {
            return;
        }
        int available = mainScroll.getWidth();
        if (available <= 0) {
            return;
        }
        // Cap the content column at 600dp on tablets/foldables and center it.
        int targetWidth = UiFactory.cappedContentWidth(this, available);
        LayoutParams params = (LayoutParams) mainContent.getLayoutParams();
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
        headerRow.setLayoutParams(new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        LinearLayout titleColumn = new LinearLayout(this);
        titleColumn.setOrientation(LinearLayout.VERTICAL);
        titleColumn.setLayoutParams(new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        TextView title = UiFactory.text(this, "MonoUI", UiFactory.COLOR_TEXT, 32f, true);
        title.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        titleColumn.addView(title);

        TextView subtitle = UiFactory.text(
            this, "Universal B&W theme studio", UiFactory.COLOR_TEXT_SECONDARY, 13f, false);
        LayoutParams subtitleParams = new LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        subtitleParams.topMargin = UiFactory.dp(this, 2f);
        subtitle.setLayoutParams(subtitleParams);
        titleColumn.addView(subtitle);

        TextView tier = UiFactory.text(
            this, buildApiTierLabel(), UiFactory.COLOR_TEXT_SECONDARY, 11f, true);
        LayoutParams tierParams = new LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        tierParams.topMargin = UiFactory.dp(this, 4f);
        tier.setLayoutParams(tierParams);
        titleColumn.addView(tier);
        headerRow.addView(titleColumn);

        statusPill = UiFactory.text(
            this, STATUS_MONO_OFF, UiFactory.COLOR_TEXT_SECONDARY, 11f, true);
        statusPill.setAllCaps(true);
        statusPill.setLetterSpacing(0.08f);
        statusPill.setGravity(Gravity.CENTER);
        statusPill.setPadding(
            UiFactory.dp(this, 10f), UiFactory.dp(this, 6f),
            UiFactory.dp(this, 10f), UiFactory.dp(this, 6f));
        headerRow.addView(statusPill);
        content.addView(headerRow);
    }

    private static String buildApiTierLabel() {
        int sdkInt = Build.VERSION.SDK_INT;
        String release = Build.VERSION.RELEASE;
        if (release == null || release.trim().isEmpty()) {
            release = String.valueOf(sdkInt);
        }
        String tier;
        if (sdkInt <= 32) {
            tier = "Legacy Palette";
        } else if (sdkInt == 33) {
            tier = "Spritz Fallback";
        } else {
            tier = "Native Monochrome";
        }
        return "Android " + release + " \u2022 " + tier;
    }

    private TextView addSectionLabel(LinearLayout parent, String text, float topMarginDp) {
        TextView label = UiFactory.sectionLabel(this, text);
        LayoutParams params = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        params.topMargin = UiFactory.dp(this, topMarginDp);
        label.setLayoutParams(params);
        parent.addView(label);
        return label;
    }

    private void buildSetupCard(LinearLayout content) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(UiFactory.surfaceCard(this));
        card.setPadding(
            UiFactory.dp(this, CARD_PADDING_DP), UiFactory.dp(this, CARD_PADDING_DP),
            UiFactory.dp(this, CARD_PADDING_DP), UiFactory.dp(this, CARD_PADDING_DP));
        LayoutParams cardParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        cardParams.topMargin = UiFactory.dp(this, CARD_GAP_DP);
        card.setLayoutParams(cardParams);

        card.addView(UiFactory.text(
            this, "One-Tap Full B&W Setup", UiFactory.COLOR_TEXT, 15f, true));

        TextView subtitle = UiFactory.text(
            this,
            "Applies Monochrome theme, B&W wallpaper, and B&W icons where supported.",
            UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
        subtitle.setLineSpacing(0f, 1.2f);
        LayoutParams subtitleParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        subtitleParams.topMargin = UiFactory.dp(this, 4f);
        subtitle.setLayoutParams(subtitleParams);
        card.addView(subtitle);

        setupButton = UiFactory.primaryButton(this, "Run Full B&W Setup");
        LayoutParams setupParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        setupParams.topMargin = UiFactory.dp(this, 12f);
        setupButton.setLayoutParams(setupParams);
        setupButton.setOnClickListener(view -> runFullBwSetup());
        card.addView(setupButton);

        TextView note = UiFactory.text(
            this,
            "Unsupported API steps or unavailable Shizuku are skipped safely.",
            UiFactory.COLOR_TEXT_SECONDARY, 11f, false);
        note.setLineSpacing(0f, 1.2f);
        LayoutParams noteParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        noteParams.topMargin = UiFactory.dp(this, 8f);
        note.setLayoutParams(noteParams);
        card.addView(note);

        content.addView(card);
    }

    private void addPreset(LinearLayout parent, String name, final String hex,
            final ThemeStyle style, float topMarginDp) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setMinimumHeight(UiFactory.dp(this, PRESET_MIN_HEIGHT_DP));
        card.setPadding(
            UiFactory.dp(this, PRESET_PADDING_H_DP), UiFactory.dp(this, PRESET_PADDING_V_DP),
            UiFactory.dp(this, PRESET_PADDING_H_DP), UiFactory.dp(this, PRESET_PADDING_V_DP));
        GradientDrawable fill = UiFactory.roundedStroke(
            this, UiFactory.COLOR_SURFACE, UiFactory.COLOR_BORDER, 1f, 14f);
        card.setBackground(new RippleDrawable(
            ColorStateList.valueOf(RIPPLE_LIGHT), fill, null));
        LayoutParams cardParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        cardParams.topMargin = UiFactory.dp(this, topMarginDp);
        card.setLayoutParams(cardParams);
        card.setClickable(true);
        card.setFocusable(true);

        TextView title = UiFactory.text(this, name, UiFactory.COLOR_TEXT, 15f, true);
        card.addView(title);

        TextView detail = UiFactory.text(
            this, hex + "  -  " + describePresetStyle(style),
            UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
        LayoutParams detailParams = new LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        detailParams.topMargin = UiFactory.dp(this, 4f);
        detail.setLayoutParams(detailParams);
        card.addView(detail);

        card.setOnClickListener(view -> applyPreset(hex, style));
        parent.addView(card);
    }

    private static String describePresetStyle(ThemeStyle style) {
        if (!ApiCapabilities.supportsThemeStyle(Build.VERSION.SDK_INT)) {
            return "Legacy accent";
        }
        return ApiCapabilities.resolveEffectiveStyle(style, Build.VERSION.SDK_INT).name();
    }

    private void buildStyleAndColorCard(LinearLayout content) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(UiFactory.surfaceCard(this));
        card.setPadding(
            UiFactory.dp(this, CARD_PADDING_DP), UiFactory.dp(this, CARD_PADDING_DP),
            UiFactory.dp(this, CARD_PADDING_DP), UiFactory.dp(this, CARD_PADDING_DP));
        LayoutParams cardParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        cardParams.topMargin = UiFactory.dp(this, CARD_GAP_DP);
        card.setLayoutParams(cardParams);

        card.addView(UiFactory.text(
            this, "Theme style", UiFactory.COLOR_TEXT_SECONDARY, 13f, true));

        List<ThemeStyle> availableStyles = ApiCapabilities.availableStyles(Build.VERSION.SDK_INT);
        if (availableStyles.isEmpty()) {
            TextView styleNote = UiFactory.text(
                this,
                "Theme style selector requires Android 13+. Android 12/12L uses the legacy "
                    + "accent palette below.",
                UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
            styleNote.setLineSpacing(0f, 1.2f);
            LayoutParams styleNoteParams = new LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            styleNoteParams.topMargin = UiFactory.dp(this, 8f);
            styleNote.setLayoutParams(styleNoteParams);
            card.addView(styleNote);
        } else {
            HorizontalScrollView chipScroll = new HorizontalScrollView(this);
            chipScroll.setHorizontalScrollBarEnabled(false);
            LayoutParams scrollParams = new LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            scrollParams.topMargin = UiFactory.dp(this, 8f);
            chipScroll.setLayoutParams(scrollParams);

            LinearLayout chipRow = new LinearLayout(this);
            chipRow.setOrientation(LinearLayout.HORIZONTAL);
            chipRow.setBaselineAligned(false);
            chipScroll.addView(chipRow, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT));

            for (final ThemeStyle style : availableStyles) {
                TextView chip = UiFactory.chip(this, style.name());
                LayoutParams chipParams = new LayoutParams(
                    LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
                chipParams.setMarginEnd(UiFactory.dp(this, CHIP_GAP_DP));
                chip.setLayoutParams(chipParams);
                chip.setOnClickListener(view -> {
                    if (selectedStyle == style
                            && !(Build.VERSION.SDK_INT == 33
                                && style == ThemeStyle.SPRITZ && monoIntent)) {
                        return;
                    }
                    selectedStyle = style;
                    monoIntent = style == ThemeStyle.MONOCHROMATIC;
                    updateChipStyles();
                    previewCard.setAccent(lastValidHex, effectivePreviewStyle());
                });
                styleChips.add(chip);
                styleChipValues.add(style);
                chipRow.addView(chip);
            }
            card.addView(chipScroll);
        }

        String compatNote = OemProfile.getThemeCompatibilityNote(
            oemFamily, Build.VERSION.SDK_INT);
        if (compatNote != null) {
            TextView compatPill = UiFactory.infoPill(this, compatNote);
            LayoutParams compatParams = new LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            compatParams.topMargin = UiFactory.dp(this, 12f);
            compatPill.setLayoutParams(compatParams);
            card.addView(compatPill);
        }

        TextView hexLabel = UiFactory.text(
            this, "Hex color", UiFactory.COLOR_TEXT_SECONDARY, 13f, true);
        LayoutParams hexLabelParams = new LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        hexLabelParams.topMargin = UiFactory.dp(this, 16f);
        hexLabel.setLayoutParams(hexLabelParams);
        card.addView(hexLabel);

        hexInput = new EditText(this);
        hexInput.setInputType(InputType.TYPE_CLASS_TEXT
            | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS
            | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        hexInput.setSingleLine(true);
        hexInput.setImeOptions(EditorInfo.IME_ACTION_DONE);
        hexInput.setFilters(new InputFilter[] { new InputFilter.LengthFilter(7) });
        hexInput.setHint("6-digit hex (FFFFFF)");
        hexInput.setHintTextColor(UiFactory.COLOR_TEXT_SECONDARY);
        hexInput.setTextColor(UiFactory.COLOR_TEXT);
        hexInput.setTextSize(TypedValue.COMPLEX_UNIT_PX, UiFactory.sp(this, 18f));
        hexInput.setTypeface(Typeface.MONOSPACE);
        hexInput.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        hexInput.setMinimumHeight(UiFactory.dp(this, MIN_TOUCH_DP));
        hexInput.setPadding(
            UiFactory.dp(this, HEX_INPUT_PADDING_H_DP), UiFactory.dp(this, HEX_INPUT_PADDING_V_DP),
            UiFactory.dp(this, HEX_INPUT_PADDING_H_DP), UiFactory.dp(this, HEX_INPUT_PADDING_V_DP));
        hexInput.setBackground(UiFactory.roundedStroke(
            this, UiFactory.COLOR_SURFACE, UiFactory.COLOR_BORDER,
            HEX_INPUT_STROKE_DP, HEX_INPUT_RADIUS_DP));
        LayoutParams hexInputParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        hexInputParams.topMargin = UiFactory.dp(this, 8f);
        hexInput.setLayoutParams(hexInputParams);
        hexInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (isUpdatingEditor) {
                    return;
                }
                rawHexText = s.toString();
                revalidateAndPreview();
            }
        });
        hexInput.setOnFocusChangeListener((view, hasFocus) -> revalidateAndPreview());
        card.addView(hexInput);

        hexError = UiFactory.text(
            this, "Enter a valid 6-digit hex color (e.g. FF00AA)",
            UiFactory.COLOR_ERROR, 12f, false);
        LayoutParams errorParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        errorParams.topMargin = UiFactory.dp(this, 8f);
        hexError.setLayoutParams(errorParams);
        hexError.setVisibility(View.GONE);
        card.addView(hexError);

        content.addView(card);
        updateChipStyles();
    }

    private void buildWallpaperSection(LinearLayout content) {
        wallpaperSectionView = new WallpaperSectionView(this,
            new WallpaperSectionView.Listener() {
                @Override
                public void onPickPhotoRequested() {
                    launchPhotoPicker();
                }

                @Override
                public void onSelectionChanged() {
                    refreshWallpaperPreview();
                }

                @Override
                public void onApplyRequested() {
                    startWallpaperApply(false);
                }
            });
        LayoutParams params = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        params.topMargin = UiFactory.dp(this, CARD_GAP_DP);
        wallpaperSectionView.setLayoutParams(params);
        content.addView(wallpaperSectionView);
    }

    private void buildIconSection(LinearLayout content) {
        iconThemeSectionView = new IconThemeSectionView(this,
            new IconThemeSectionView.Listener() {
                @Override
                public void onToggleThemedIconsRequested() {
                    toggleThemedIconsFromUi();
                }

                @Override
                public void onOpenIconStyleRequested() {
                    openIconStyleSettings();
                }
            });
        LayoutParams params = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        params.topMargin = UiFactory.dp(this, CARD_GAP_DP);
        iconThemeSectionView.setLayoutParams(params);
        content.addView(iconThemeSectionView);
    }

    private void buildGrayscaleCard(LinearLayout content) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setBaselineAligned(false);
        card.setBackground(UiFactory.surfaceCard(this));
        card.setPadding(
            UiFactory.dp(this, CARD_PADDING_DP), UiFactory.dp(this, 14f),
            UiFactory.dp(this, CARD_PADDING_DP), UiFactory.dp(this, 14f));
        card.setMinimumHeight(UiFactory.dp(this, 64f));
        LayoutParams cardParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        cardParams.topMargin = UiFactory.dp(this, CARD_GAP_DP);
        card.setLayoutParams(cardParams);

        LinearLayout textColumn = new LinearLayout(this);
        textColumn.setOrientation(LinearLayout.VERTICAL);
        textColumn.setLayoutParams(new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        TextView title = UiFactory.text(
            this, "Full-Screen Grayscale", UiFactory.COLOR_TEXT, 15f, true);
        textColumn.addView(title);

        TextView subtitle = UiFactory.text(
            this,
            "Hardware daltonizer - applies to icons, photos & album art",
            UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
        subtitle.setLineSpacing(0f, 1.2f);
        LayoutParams subtitleParams = new LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        subtitleParams.topMargin = UiFactory.dp(this, 4f);
        subtitle.setLayoutParams(subtitleParams);
        textColumn.addView(subtitle);
        card.addView(textColumn);

        grayscaleSwitch = new Switch(this);
        UiFactory.tintSwitch(grayscaleSwitch, UiFactory.COLOR_TEXT);
        grayscaleSwitch.setMinimumHeight(UiFactory.dp(this, MIN_TOUCH_DP));
        grayscaleSwitch.setMinimumWidth(UiFactory.dp(this, MIN_TOUCH_DP));
        grayscaleSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isSyncingUi) {
                return;
            }
            boolean ok = GrayscaleEngine.setEnabled(MainActivity.this, isChecked);
            if (!ok) {
                handlePermissionLoss();
            } else {
                Toast.makeText(
                    MainActivity.this,
                    isChecked ? "Full-screen grayscale on" : "Full-screen grayscale off",
                    Toast.LENGTH_SHORT).show();
                refreshStatusPill();
            }
        });
        card.addView(grayscaleSwitch);
        content.addView(card);
    }

    private void buildActionRow(LinearLayout content) {
        LinearLayout actionRow = new LinearLayout(this);
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        actionRow.setBaselineAligned(false);
        LayoutParams rowParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        rowParams.topMargin = UiFactory.dp(this, 20f);
        actionRow.setLayoutParams(rowParams);

        applyButton = UiFactory.primaryButton(this, "Apply Theme");
        LayoutParams applyParams = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        applyParams.setMarginEnd(UiFactory.dp(this, 12f));
        applyButton.setLayoutParams(applyParams);
        applyButton.setOnClickListener(view -> applyCurrentSelection());
        actionRow.addView(applyButton);

        Button resetButton = UiFactory.secondaryButton(this, "Reset to Default");
        resetButton.setLayoutParams(new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        resetButton.setOnClickListener(view -> resetToDefault());
        actionRow.addView(resetButton);

        content.addView(actionRow);
    }

    private ThemeStyle normalizeSelectedStyle(ThemeStyle requested) {
        ThemeStyle safe = requested != null ? requested : ThemeStyle.MONOCHROMATIC;
        List<ThemeStyle> available = ApiCapabilities.availableStyles(Build.VERSION.SDK_INT);
        if (available.isEmpty()) {
            return safe;
        }
        if (available.contains(safe)) {
            return safe;
        }
        if (safe == ThemeStyle.MONOCHROMATIC && Build.VERSION.SDK_INT == 33) {
            return ThemeStyle.SPRITZ;
        }
        return available.get(0);
    }

    private ThemeStyle effectivePreviewStyle() {
        return ApiCapabilities.resolveEffectiveStyle(selectedStyle, Build.VERSION.SDK_INT);
    }

    private void setEditor(String rawHex, ThemeStyle style) {
        setEditor(rawHex, style, style == ThemeStyle.MONOCHROMATIC);
    }

    private void setEditor(String rawHex, ThemeStyle style, boolean monoIntentValue) {
        isUpdatingEditor = true;
        rawHexText = rawHex == null ? "" : rawHex;
        monoIntent = monoIntentValue;
        selectedStyle = normalizeSelectedStyle(style);
        updateChipStyles();
        hexInput.setText(rawHexText);
        hexInput.setSelection(hexInput.getText().length());
        isUpdatingEditor = false;
        revalidateAndPreview();
    }

    private ThemeStyle requestedStyleForApply() {
        if (monoIntent) {
            return ThemeStyle.MONOCHROMATIC;
        }
        return selectedStyle == ThemeStyle.MONOCHROMATIC
            ? ThemeStyle.SPRITZ : selectedStyle;
    }

    private void updateChipStyles() {
        for (int i = 0; i < styleChips.size(); i++) {
            UiFactory.styleChip(styleChips.get(i), styleChipValues.get(i) == selectedStyle);
        }
    }

    /**
     * Validates the current hex text, updates the inline error state and button
     * state, and refreshes the live preview. Returns true when the hex is valid.
     */
    private boolean revalidateAndPreview() {
        String normalized = null;
        try {
            normalized = ThemeJsonMerger.normalizeHex(rawHexText);
        } catch (IllegalArgumentException e) {
            normalized = null;
        }
        boolean valid = normalized != null;
        if (valid) {
            lastValidHex = normalized;
            int borderColor = hexInput.hasFocus()
                ? UiFactory.COLOR_TEXT : UiFactory.COLOR_BORDER;
            float borderWidth = hexInput.hasFocus()
                ? HEX_INPUT_ERROR_STROKE_DP : HEX_INPUT_STROKE_DP;
            hexInput.setBackground(UiFactory.roundedStroke(
                this, UiFactory.COLOR_SURFACE, borderColor,
                borderWidth, HEX_INPUT_RADIUS_DP));
            hexError.setVisibility(View.GONE);
        } else {
            hexInput.setBackground(UiFactory.roundedStroke(
                this, UiFactory.COLOR_SURFACE, UiFactory.COLOR_ERROR,
                HEX_INPUT_ERROR_STROKE_DP, HEX_INPUT_RADIUS_DP));
            hexError.setVisibility(View.VISIBLE);
        }
        applyButton.setEnabled(valid);
        applyButton.setAlpha(valid ? 1f : DISABLED_ALPHA);
        previewCard.setAccent(lastValidHex, effectivePreviewStyle());
        return valid;
    }

    private void applyPreset(String hex, ThemeStyle style) {
        setEditor(hex, style);
        applyCurrentSelection();
    }

    private void applyCurrentSelection() {
        if (!revalidateAndPreview()) {
            return;
        }
        String normalized;
        try {
            normalized = ThemeJsonMerger.normalizeHex(rawHexText);
        } catch (IllegalArgumentException e) {
            return;
        }
        ThemeStyle requestedStyle = requestedStyleForApply();
        boolean ok;
        try {
            ok = ThemeEngine.applyTheme(this, normalized, requestedStyle);
        } catch (IllegalArgumentException e) {
            Toast.makeText(this, "Invalid hex color", Toast.LENGTH_SHORT).show();
            return;
        } catch (SecurityException e) {
            handlePermissionLoss();
            return;
        }
        if (!ok) {
            handlePermissionLoss();
            return;
        }
        setEditor(normalized, requestedStyle);
        Toast.makeText(this, "Theme applied", Toast.LENGTH_SHORT).show();
        refreshStatusPill();
    }

    private void resetToDefault() {
        boolean ok;
        try {
            ok = ThemeEngine.resetToDefault(this);
        } catch (SecurityException e) {
            handlePermissionLoss();
            return;
        }
        if (!ok) {
            handlePermissionLoss();
            return;
        }
        setEditor(PresetStore.getLastHex(this), PresetStore.getLastStyle(this));
        Toast.makeText(this, "Original theme restored", Toast.LENGTH_SHORT).show();
        refreshStatusPill();
    }

    private void refreshStatusPill() {
        boolean permission = ThemeEngine.hasPermission(this);
        if (!permission) {
            statusPill.setText(STATUS_NO_ACCESS);
            statusPill.setTextColor(UiFactory.COLOR_TEXT_SECONDARY);
            statusPill.setBackground(UiFactory.roundedStroke(
                this, UiFactory.COLOR_SURFACE, UiFactory.COLOR_BORDER, 1f, PILL_RADIUS_DP));
        } else if (ThemeEngine.isMonochromeActive(this)) {
            statusPill.setText(STATUS_MONO_ON);
            statusPill.setTextColor(UiFactory.COLOR_BG);
            statusPill.setBackground(UiFactory.roundedFill(
                this, UiFactory.COLOR_TEXT, PILL_RADIUS_DP));
        } else {
            statusPill.setText(STATUS_MONO_OFF);
            statusPill.setTextColor(UiFactory.COLOR_TEXT_SECONDARY);
            statusPill.setBackground(UiFactory.roundedStroke(
                this, UiFactory.COLOR_SURFACE, UiFactory.COLOR_BORDER, 1f, PILL_RADIUS_DP));
        }
    }

    private void syncUiState() {
        boolean granted = ThemeEngine.hasPermission(this);
        if (granted) {
            onboardingView.setVisibility(View.GONE);
            mainScroll.setVisibility(View.VISIBLE);
        } else {
            mainScroll.setVisibility(View.GONE);
            onboardingView.setVisibility(View.VISIBLE);
        }
        boolean grayscaleEnabled = GrayscaleEngine.isEnabled(getContentResolver());
        isSyncingUi = true;
        grayscaleSwitch.setChecked(grayscaleEnabled);
        isSyncingUi = false;
        revalidateAndPreview();
        refreshStatusPill();
        refreshShizukuUi();
    }

    // ------------------------------------------------------------------
    // B&W Wallpaper Studio integration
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
        if (wallpaperSectionView != null) {
            wallpaperSectionView.setPickedUri(uri);
        }
        refreshWallpaperPreview();
        Toast.makeText(this, "Photo ready - choose a B&W filter and apply", Toast.LENGTH_SHORT).show();
    }

    private void startWallpaperApply(final boolean fromSetup) {
        if (wallpaperEngine == null || wallpaperSectionView == null) {
            if (fromSetup) {
                finishSetupStep("Wallpaper skipped");
            }
            return;
        }
        Uri uri = wallpaperSectionView.getPickedUri();
        WallpaperMath.BwFilterPreset filter = wallpaperSectionView.getSelectedFilter();
        WallpaperMath.ProceduralStyle style = wallpaperSectionView.getSelectedProceduralStyle();
        WallpaperMath.WallpaperTarget target = wallpaperSectionView.getSelectedTarget();
        WallpaperEngine.ApplyCallback callback = (success, message) -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            wallpaperSectionView.finishApply();
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
            if (fromSetup) {
                finishSetupStep(success ? "Wallpaper applied" : "Wallpaper skipped");
            }
        };
        if (uri != null) {
            wallpaperEngine.applyGallery(uri, filter, target, callback);
        } else {
            wallpaperEngine.applyProcedural(style, target, callback);
        }
    }

    private void refreshWallpaperPreview() {
        if (wallpaperEngine == null || wallpaperSectionView == null || previewCard == null) {
            return;
        }
        final int requestId = ++previewRequestId;
        WallpaperEngine.PreviewCallback callback = bitmap -> {
            if (isFinishing() || isDestroyed()) {
                if (bitmap != null && !bitmap.isRecycled()) {
                    bitmap.recycle();
                }
                return;
            }
            if (requestId != previewRequestId) {
                if (bitmap != null && !bitmap.isRecycled()) {
                    bitmap.recycle();
                }
                return;
            }
            replacePreviewBitmap(bitmap);
        };
        Uri pickedUri = wallpaperSectionView.getPickedUri();
        if (pickedUri != null) {
            wallpaperEngine.loadGalleryPreview(
                pickedUri, wallpaperSectionView.getSelectedFilter(), callback);
        } else {
            wallpaperEngine.loadProceduralPreview(
                wallpaperSectionView.getSelectedProceduralStyle(), callback);
        }
    }

    private void replacePreviewBitmap(Bitmap bitmap) {
        if (previewCard == null) {
            if (bitmap != null && !bitmap.isRecycled()) {
                bitmap.recycle();
            }
            return;
        }
        previewCard.setBackdropBitmap(bitmap);
        Bitmap previous = cachedPreviewBitmap;
        cachedPreviewBitmap = bitmap;
        if (previous != null && previous != bitmap && !previous.isRecycled()) {
            previous.recycle();
        }
    }

    // ------------------------------------------------------------------
    // B&W Icons controller integration
    // ------------------------------------------------------------------

    private void toggleThemedIconsFromUi() {
        if (iconThemeEngine == null || iconThemeSectionView == null) {
            return;
        }
        if (!iconThemeSectionView.tryBeginToggle()) {
            return;
        }
        final boolean requestedEnable = !iconThemeSectionView.isThemedEnabled();
        iconThemeEngine.setThemedIcons(requestedEnable, (status, message) -> {
            if (isFinishing() || isDestroyed()) {
                return;
            }
            boolean applied = status == IconCommandParser.IconToggleStatus.APPLIED;
            boolean newEnabled = applied
                ? requestedEnable : iconThemeSectionView.isThemedEnabled();
            iconThemeSectionView.finishToggle(newEnabled, message);
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
        });
    }

    private void openIconStyleSettings() {
        boolean opened = IconThemeEngine.openThemedIconSettings(this, oemFamily);
        if (!opened) {
            Toast.makeText(
                this, "Open Settings > Wallpaper & style to change icons",
                Toast.LENGTH_LONG).show();
        }
    }

    // ------------------------------------------------------------------
    // One-Tap Full B&W Setup
    // ------------------------------------------------------------------

    private void runFullBwSetup() {
        if (!setupInFlight.compareAndSet(false, true)) {
            return;
        }
        setupRunning = true;
        setupNotes.setLength(0);
        setupPending = 0;
        if (setupButton != null) {
            setupButton.setEnabled(false);
            setupButton.setAlpha(DISABLED_ALPHA);
        }

        boolean themeApplied = false;
        try {
            if (ThemeEngine.hasPermission(this)) {
                themeApplied = ThemeEngine.applyTheme(
                    this, PRESET_PURE_HEX, ThemeStyle.MONOCHROMATIC);
                if (themeApplied) {
                    setEditor(PRESET_PURE_HEX, ThemeStyle.MONOCHROMATIC);
                }
            }
        } catch (Throwable ignored) {
            themeApplied = false;
        }
        setupNotes.append(themeApplied ? "Theme set" : "Theme skipped");

        if (wallpaperSectionView != null && wallpaperEngine != null
                && wallpaperSectionView.tryBeginApply()) {
            setupPending++;
            startWallpaperApply(true);
        } else {
            setupNotes.append(" | Wallpaper skipped");
        }

        if (ApiCapabilities.supportsThemedIcons(Build.VERSION.SDK_INT)
                && iconThemeSectionView != null && iconThemeEngine != null
                && iconThemeSectionView.tryBeginToggle()) {
            setupPending++;
            iconThemeEngine.setThemedIcons(true, (status, message) -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                boolean applied = status == IconCommandParser.IconToggleStatus.APPLIED;
                boolean newEnabled = applied ? true : iconThemeSectionView.isThemedEnabled();
                iconThemeSectionView.finishToggle(newEnabled, message);
                String note;
                if (applied) {
                    note = "Icons requested";
                } else if (status == IconCommandParser.IconToggleStatus
                        .SHIZUKU_UNAVAILABLE) {
                    note = "Icons skipped (no Shizuku)";
                } else {
                    note = "Icons skipped";
                }
                finishSetupStep(note);
            });
        } else {
            setupNotes.append(ApiCapabilities.supportsThemedIcons(Build.VERSION.SDK_INT)
                ? " | Icons busy" : " | Icons unsupported");
        }

        if (setupPending == 0) {
            finishSetup();
        }
    }

    private void finishSetupStep(String note) {
        if (!setupRunning) {
            return;
        }
        setupNotes.append(" | ").append(note);
        setupPending--;
        if (setupPending <= 0) {
            finishSetup();
        }
    }

    private void finishSetup() {
        setupRunning = false;
        setupPending = 0;
        if (setupButton != null) {
            setupButton.setEnabled(true);
            setupButton.setAlpha(1f);
        }
        setupInFlight.set(false);
        Toast.makeText(
            this, "Full B&W setup: " + setupNotes, Toast.LENGTH_LONG).show();
        refreshStatusPill();
    }

    // ------------------------------------------------------------------
    // Existing Shizuku / permission / lifecycle flows
    // ------------------------------------------------------------------

    private void refreshShizukuUi() {
        if (shizukuGranter == null || onboardingView == null) {
            return;
        }
        onboardingView.updateShizukuState(
            shizukuGranter.isShizukuInstalled(),
            shizukuGranter.isShizukuRunning(),
            shizukuGranter.hasShizukuPermission());
    }

    private void onGrantViaShizukuClicked() {
        if (shizukuGranter == null) {
            return;
        }
        if (!shizukuGranter.isShizukuRunning()) {
            boolean installed = shizukuGranter.isShizukuInstalled();
            Toast.makeText(
                this,
                installed
                    ? "Open Shizuku and start the service, then return and tap Grant again"
                    : "Install Shizuku first, start it, then return and tap Grant",
                Toast.LENGTH_LONG).show();
            openShizuku();
            return;
        }
        shizukuGranter.requestGrant();
    }

    private void openShizuku() {
        Intent launch = getPackageManager()
            .getLaunchIntentForPackage(ShizukuGranter.SHIZUKU_PACKAGE);
        if (launch != null) {
            try {
                startActivity(launch);
                return;
            } catch (ActivityNotFoundException ignored) {
                // Fall through to the download page.
            }
        }
        try {
            startActivity(new Intent(
                Intent.ACTION_VIEW,
                Uri.parse("market://details?id=" + ShizukuGranter.SHIZUKU_PACKAGE)));
            return;
        } catch (ActivityNotFoundException ignored) {
            // No Play Store; fall through to the web download page.
        }
        try {
            startActivity(new Intent(
                Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")));
        } catch (ActivityNotFoundException e) {
            Toast.makeText(
                this, "Open shizuku.rikka.app/download to install Shizuku",
                Toast.LENGTH_LONG).show();
        }
    }

    private void handlePermissionLoss() {
        Toast.makeText(
            this,
            "Permission lost - re-grant WRITE_SECURE_SETTINGS via ADB",
            Toast.LENGTH_LONG).show();
        boolean grayscaleEnabled = GrayscaleEngine.isEnabled(getContentResolver());
        isSyncingUi = true;
        grayscaleSwitch.setChecked(grayscaleEnabled);
        isSyncingUi = false;
        mainScroll.setVisibility(View.GONE);
        onboardingView.setVisibility(View.VISIBLE);
        refreshStatusPill();
        refreshShizukuUi();
    }

    private void onVerifyPermissionClicked() {
        if (ThemeEngine.hasPermission(this)) {
            syncUiState();
            Toast.makeText(this, "Permission verified", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(
                this, "Permission not granted yet - run the ADB command first",
                Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        syncUiState();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        // A Quick Settings tile can bring an already-visible task back to the front;
        // re-sync so the onboarding gate reacts to a missing/revoked permission.
        syncUiState();
    }

    @Override
    protected void onDestroy() {
        if (shizukuGranter != null) {
            shizukuGranter.destroy();
        }
        if (wallpaperEngine != null) {
            wallpaperEngine.shutdown();
        }
        if (iconThemeEngine != null) {
            iconThemeEngine.shutdown();
        }
        previewRequestId++;
        if (previewCard != null) {
            previewCard.clearBackdrop();
        }
        if (cachedPreviewBitmap != null) {
            cachedPreviewBitmap.recycle();
            cachedPreviewBitmap = null;
        }
        super.onDestroy();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_HEX, rawHexText);
        outState.putString(STATE_STYLE, selectedStyle.name());
        outState.putString(STATE_LAST_VALID_HEX, lastValidHex);
        outState.putBoolean(STATE_MONO_INTENT, monoIntent);
        if (wallpaperSectionView != null) {
            outState.putString(STATE_WALLPAPER_FILTER,
                wallpaperSectionView.getSelectedFilter().name());
            outState.putString(STATE_WALLPAPER_STYLE,
                wallpaperSectionView.getSelectedProceduralStyle().name());
            outState.putString(STATE_WALLPAPER_TARGET,
                wallpaperSectionView.getSelectedTarget().name());
            Uri picked = wallpaperSectionView.getPickedUri();
            outState.putString(STATE_WALLPAPER_URI, picked != null ? picked.toString() : null);
        }
        if (iconThemeSectionView != null) {
            outState.putBoolean(STATE_ICON_ENABLED, iconThemeSectionView.isThemedEnabled());
            outState.putString(STATE_ICON_STATUS, iconThemeSectionView.getStatusMessage());
        }
    }

    @Override
    protected void onRestoreInstanceState(Bundle savedInstanceState) {
        super.onRestoreInstanceState(savedInstanceState);
        if (savedInstanceState == null) {
            return;
        }
        // Restore the last-valid preview accent before applying a possibly invalid raw edit,
        // so an unsaved invalid hex keeps the same preview color across recreation.
        String savedLastValid = savedInstanceState.getString(STATE_LAST_VALID_HEX);
        if (savedLastValid != null) {
            try {
                lastValidHex = ThemeJsonMerger.normalizeHex(savedLastValid);
            } catch (IllegalArgumentException ignored) {
                // Keep the existing safe last-valid accent when the saved value is unusable.
            }
        }
        String savedHex = savedInstanceState.getString(STATE_HEX, PRESET_PURE_HEX);
        ThemeStyle savedStyle = ThemeStyle.fromString(savedInstanceState.getString(STATE_STYLE));
        boolean savedMonoIntent = savedInstanceState.getBoolean(
            STATE_MONO_INTENT, savedStyle == ThemeStyle.MONOCHROMATIC);
        setEditor(savedHex == null ? PRESET_PURE_HEX : savedHex, savedStyle, savedMonoIntent);

        if (wallpaperSectionView != null) {
            WallpaperMath.BwFilterPreset filter = parseEnum(
                WallpaperMath.BwFilterPreset.class,
                savedInstanceState.getString(STATE_WALLPAPER_FILTER),
                WallpaperMath.BwFilterPreset.TRUE_GRAYSCALE);
            WallpaperMath.ProceduralStyle procedural = parseEnum(
                WallpaperMath.ProceduralStyle.class,
                savedInstanceState.getString(STATE_WALLPAPER_STYLE),
                WallpaperMath.ProceduralStyle.PURE_AMOLED);
            WallpaperMath.WallpaperTarget target = parseEnum(
                WallpaperMath.WallpaperTarget.class,
                savedInstanceState.getString(STATE_WALLPAPER_TARGET),
                WallpaperMath.WallpaperTarget.BOTH);
            Uri picked = null;
            String savedUri = savedInstanceState.getString(STATE_WALLPAPER_URI);
            if (savedUri != null && !savedUri.trim().isEmpty()) {
                try {
                    picked = Uri.parse(savedUri);
                } catch (Throwable ignored) {
                    picked = null;
                }
            }
            wallpaperSectionView.setState(picked, filter, procedural, target);
        }
        if (iconThemeSectionView != null) {
            boolean iconEnabled = savedInstanceState.getBoolean(STATE_ICON_ENABLED, false);
            String iconStatus = savedInstanceState.getString(STATE_ICON_STATUS, "");
            iconThemeSectionView.setState(iconEnabled, iconStatus);
        }
        refreshWallpaperPreview();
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
}
