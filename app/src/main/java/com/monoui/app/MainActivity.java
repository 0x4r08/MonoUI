package com.monoui.app;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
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

import com.monoui.app.core.GrayscaleEngine;
import com.monoui.app.core.PresetStore;
import com.monoui.app.core.ThemeEngine;
import com.monoui.app.core.ThemeJsonMerger;
import com.monoui.app.core.ThemeStyle;
import com.monoui.app.grant.ShizukuGranter;
import com.monoui.app.ui.OnboardingView;
import com.monoui.app.ui.PreviewCard;
import com.monoui.app.ui.UiFactory;

import java.util.ArrayList;
import java.util.List;

/**
 * Single-Activity programmatic AMOLED UI for MonoUI.
 */
public class MainActivity extends Activity {

    private static final String STATE_HEX = "state_hex";
    private static final String STATE_STYLE = "state_style";
    private static final String STATE_LAST_VALID_HEX = "state_last_valid_hex";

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

    private static final int RIPPLE_LIGHT = 0x33FFFFFF;

    private ScrollView mainScroll;
    private OnboardingView onboardingView;
    private PreviewCard previewCard;
    private TextView statusPill;
    private EditText hexInput;
    private TextView hexError;
    private Button applyButton;
    private Switch grayscaleSwitch;
    private ShizukuGranter shizukuGranter;
    private final List<TextView> styleChips = new ArrayList<>();

    private ThemeStyle selectedStyle = ThemeStyle.MONOCHROMATIC;
    private String rawHexText = PRESET_PURE_HEX;
    private String lastValidHex = PRESET_PURE_HEX;
    private boolean isSyncingUi;
    private boolean isUpdatingEditor;

    @Override
    @SuppressWarnings("deprecation")
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            // Android 15+ enforces edge-to-edge for this target; older releases opt in here.
            getWindow().setDecorFitsSystemWindows(false);
        }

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
    }

    private void buildMainContent() {
        mainScroll = new ScrollView(this);
        mainScroll.setBackgroundColor(UiFactory.COLOR_BG);
        mainScroll.setFillViewport(true);
        mainScroll.setClipToPadding(false);

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(
            UiFactory.dp(this, PAGE_PADDING_H_DP),
            UiFactory.dp(this, PAGE_PADDING_TOP_DP),
            UiFactory.dp(this, PAGE_PADDING_H_DP),
            UiFactory.dp(this, PAGE_PADDING_BOTTOM_DP));
        mainScroll.addView(content, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));

        buildHeader(content);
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

        addSectionLabel(content, "HARDWARE GRAYSCALE", SECTION_GAP_DP);
        buildGrayscaleCard(content);

        buildActionRow(content);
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
            this, "Monochrome & Monet theme studio", UiFactory.COLOR_TEXT_SECONDARY, 13f, false);
        LayoutParams subtitleParams = new LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        subtitleParams.topMargin = UiFactory.dp(this, 2f);
        subtitle.setLayoutParams(subtitleParams);
        titleColumn.addView(subtitle);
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

    private TextView addSectionLabel(LinearLayout parent, String text, float topMarginDp) {
        TextView label = UiFactory.sectionLabel(this, text);
        LayoutParams params = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        params.topMargin = UiFactory.dp(this, topMarginDp);
        label.setLayoutParams(params);
        parent.addView(label);
        return label;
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
            this, hex + "  -  " + style.name(), UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
        LayoutParams detailParams = new LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        detailParams.topMargin = UiFactory.dp(this, 4f);
        detail.setLayoutParams(detailParams);
        card.addView(detail);

        card.setOnClickListener(view -> applyPreset(hex, style));
        parent.addView(card);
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

        for (final ThemeStyle style : ThemeStyle.values()) {
            TextView chip = UiFactory.chip(this, style.name());
            LayoutParams chipParams = new LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            chipParams.setMarginEnd(UiFactory.dp(this, CHIP_GAP_DP));
            chip.setLayoutParams(chipParams);
            chip.setOnClickListener(view -> {
                if (selectedStyle == style) {
                    return;
                }
                selectedStyle = style;
                updateChipStyles();
                previewCard.setAccent(lastValidHex, selectedStyle);
            });
            styleChips.add(chip);
            chipRow.addView(chip);
        }
        card.addView(chipScroll);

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

    private void setEditor(String rawHex, ThemeStyle style) {
        isUpdatingEditor = true;
        rawHexText = rawHex == null ? "" : rawHex;
        selectedStyle = style == null ? ThemeStyle.MONOCHROMATIC : style;
        updateChipStyles();
        hexInput.setText(rawHexText);
        hexInput.setSelection(hexInput.getText().length());
        isUpdatingEditor = false;
        revalidateAndPreview();
    }

    private void updateChipStyles() {
        ThemeStyle[] values = ThemeStyle.values();
        for (int i = 0; i < styleChips.size() && i < values.length; i++) {
            UiFactory.styleChip(styleChips.get(i), values[i] == selectedStyle);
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
        applyButton.setAlpha(valid ? 1f : 0.35f);
        previewCard.setAccent(lastValidHex, selectedStyle);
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
        boolean ok;
        try {
            ok = ThemeEngine.applyTheme(this, normalized, selectedStyle);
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
        setEditor(normalized, selectedStyle);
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
        super.onDestroy();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putString(STATE_HEX, rawHexText);
        outState.putString(STATE_STYLE, selectedStyle.name());
        outState.putString(STATE_LAST_VALID_HEX, lastValidHex);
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
        setEditor(savedHex == null ? PRESET_PURE_HEX : savedHex, savedStyle);
    }
}
