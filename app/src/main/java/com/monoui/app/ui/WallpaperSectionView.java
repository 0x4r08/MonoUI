package com.monoui.app.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.monoui.app.core.WallpaperMath;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Programmatic AMOLED B&W Wallpaper Studio card: gallery photo picker, four filter
 * presets, four zero-asset procedural swatches, wallpaper target chips, and a
 * double-tap-guarded Apply button. State is owned by the view and exposed for
 * Activity persistence; all bitmap work is delegated to WallpaperEngine.
 */
public final class WallpaperSectionView extends LinearLayout {

    public interface Listener {
        void onPickPhotoRequested();

        void onSelectionChanged();

        void onApplyRequested();
    }

    public static final int REQUEST_PICK_PHOTO = 5201;

    private static final float CARD_PADDING_DP = 16f;
    private static final float TITLE_GAP_DP = 4f;
    private static final float LABEL_TOP_DP = 14f;
    private static final float CHIP_TOP_DP = 8f;
    private static final float CHIP_GAP_DP = 8f;
    private static final float ROW_TOP_DP = 10f;
    private static final float BUTTON_TOP_DP = 16f;
    private static final float PILL_RADIUS_DP = 20f;
    private static final float PILL_PADDING_H_DP = 16f;
    private static final float PILL_PADDING_V_DP = 10f;
    private static final float DISABLED_ALPHA = 0.35f;
    private static final float NOTE_TOP_DP = 10f;

    private static final String[] FILTER_LABELS = {
        "True Grayscale", "Noir", "OLED Dimmed", "Soft Matte"
    };
    private static final WallpaperMath.BwFilterPreset[] FILTER_VALUES = {
        WallpaperMath.BwFilterPreset.TRUE_GRAYSCALE,
        WallpaperMath.BwFilterPreset.NOIR_HIGH_CONTRAST,
        WallpaperMath.BwFilterPreset.OLED_DIMMED,
        WallpaperMath.BwFilterPreset.SOFT_MATTE
    };
    private static final String[] PROCEDURAL_LABELS = {
        "Pure AMOLED", "Minimal Grid", "Mono Noise", "Vignette Slate"
    };
    private static final WallpaperMath.ProceduralStyle[] PROCEDURAL_VALUES = {
        WallpaperMath.ProceduralStyle.PURE_AMOLED,
        WallpaperMath.ProceduralStyle.MINIMAL_GRID,
        WallpaperMath.ProceduralStyle.MONO_NOISE,
        WallpaperMath.ProceduralStyle.VIGNETTE_SLATE
    };
    private static final String[] TARGET_LABELS = {"Both", "Home", "Lock"};
    private static final WallpaperMath.WallpaperTarget[] TARGET_VALUES = {
        WallpaperMath.WallpaperTarget.BOTH,
        WallpaperMath.WallpaperTarget.HOME,
        WallpaperMath.WallpaperTarget.LOCK
    };

    private final Listener listener;
    private final AtomicBoolean applyInFlight = new AtomicBoolean(false);
    private final List<TextView> filterChips = new ArrayList<>();
    private final List<TextView> proceduralChips = new ArrayList<>();
    private final List<TextView> targetChips = new ArrayList<>();
    private final TextView photoStatus;
    private final TextView clearPhotoButton;
    private final Button applyButton;

    private Uri pickedUri;
    private WallpaperMath.BwFilterPreset selectedFilter = WallpaperMath.BwFilterPreset.TRUE_GRAYSCALE;
    private WallpaperMath.ProceduralStyle selectedProcedural =
        WallpaperMath.ProceduralStyle.PURE_AMOLED;
    private WallpaperMath.WallpaperTarget selectedTarget = WallpaperMath.WallpaperTarget.BOTH;

    public WallpaperSectionView(Context context) {
        this(context, null);
    }

    public WallpaperSectionView(Context context, Listener listener) {
        super(context);
        this.listener = listener;
        setOrientation(VERTICAL);
        setBackground(UiFactory.surfaceCard(context));
        setPadding(
            UiFactory.dp(context, CARD_PADDING_DP),
            UiFactory.dp(context, CARD_PADDING_DP),
            UiFactory.dp(context, CARD_PADDING_DP),
            UiFactory.dp(context, CARD_PADDING_DP));

        TextView title = UiFactory.text(context, "B&W Wallpaper", UiFactory.COLOR_TEXT, 15f, true);
        addView(title);

        TextView subtitle = UiFactory.text(
            context,
            "Convert a gallery photo or use a zero-asset AMOLED design.",
            UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
        subtitle.setLineSpacing(0f, 1.2f);
        LayoutParams subtitleParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        subtitleParams.topMargin = UiFactory.dp(context, TITLE_GAP_DP);
        subtitle.setLayoutParams(subtitleParams);
        addView(subtitle);

        LinearLayout photoRow = new LinearLayout(context);
        photoRow.setOrientation(HORIZONTAL);
        photoRow.setGravity(Gravity.CENTER_VERTICAL);
        photoRow.setBaselineAligned(false);
        LayoutParams photoRowParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        photoRowParams.topMargin = UiFactory.dp(context, ROW_TOP_DP);
        photoRow.setLayoutParams(photoRowParams);

        Button pickButton = UiFactory.secondaryButton(context, "Pick Photo");
        LayoutParams pickParams = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        pickButton.setLayoutParams(pickParams);
        pickButton.setOnClickListener(view -> {
            if (listener != null) {
                listener.onPickPhotoRequested();
            }
        });
        photoRow.addView(pickButton);

        clearPhotoButton = UiFactory.chip(context, "Clear Photo");
        clearPhotoButton.setBackground(UiFactory.roundedStroke(
            context, UiFactory.COLOR_SURFACE, UiFactory.COLOR_BORDER, 1f, PILL_RADIUS_DP));
        clearPhotoButton.setTextColor(UiFactory.COLOR_TEXT_SECONDARY);
        clearPhotoButton.setPadding(
            UiFactory.dp(context, PILL_PADDING_H_DP),
            UiFactory.dp(context, PILL_PADDING_V_DP),
            UiFactory.dp(context, PILL_PADDING_H_DP),
            UiFactory.dp(context, PILL_PADDING_V_DP));
        clearPhotoButton.setClickable(true);
        clearPhotoButton.setFocusable(true);
        LayoutParams clearParams = new LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        clearParams.setMarginStart(UiFactory.dp(context, CHIP_GAP_DP));
        clearPhotoButton.setLayoutParams(clearParams);
        clearPhotoButton.setOnClickListener(view -> {
            if (pickedUri == null) {
                return;
            }
            setPickedUri(null);
            if (listener != null) {
                listener.onSelectionChanged();
            }
        });
        photoRow.addView(clearPhotoButton);
        addView(photoRow);

        photoStatus = UiFactory.text(
            context, "No photo selected - procedural mode", UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
        photoStatus.setLineSpacing(0f, 1.2f);
        LayoutParams statusParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        statusParams.topMargin = UiFactory.dp(context, CHIP_TOP_DP);
        photoStatus.setLayoutParams(statusParams);
        addView(photoStatus);

        addSectionCaption(context, "PHOTO B&W FILTER");
        addChipRow(context, FILTER_LABELS, (index) -> {
            selectedFilter = FILTER_VALUES[index];
            updateChipSelection(filterChips, index);
            if (listener != null) {
                listener.onSelectionChanged();
            }
        }, filterChips, null);

        addSectionCaption(context, "PROCEDURAL AMOLED WALLPAPER");
        addChipRow(context, PROCEDURAL_LABELS, (index) -> {
            selectedProcedural = PROCEDURAL_VALUES[index];
            updateChipSelection(proceduralChips, index);
            if (listener != null) {
                listener.onSelectionChanged();
            }
        }, proceduralChips, PROCEDURAL_VALUES);

        addSectionCaption(context, "APPLY TO");
        addChipRow(context, TARGET_LABELS, (index) -> {
            selectedTarget = TARGET_VALUES[index];
            updateChipSelection(targetChips, index);
            if (listener != null) {
                listener.onSelectionChanged();
            }
        }, targetChips, null);

        applyButton = UiFactory.primaryButton(context, "Apply B&W Wallpaper");
        LayoutParams applyParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        applyParams.topMargin = UiFactory.dp(context, BUTTON_TOP_DP);
        applyButton.setLayoutParams(applyParams);
        applyButton.setOnClickListener(view -> {
            if (!tryBeginApply()) {
                return;
            }
            if (listener != null) {
                listener.onApplyRequested();
            } else {
                finishApply();
            }
        });
        addView(applyButton);

        TextView note = UiFactory.text(
            context,
            "Uses SET_WALLPAPER only - your active MonoUI theme stays untouched.",
            UiFactory.COLOR_TEXT_SECONDARY, 11f, false);
        note.setLineSpacing(0f, 1.2f);
        LayoutParams noteParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        noteParams.topMargin = UiFactory.dp(context, NOTE_TOP_DP);
        note.setLayoutParams(noteParams);
        addView(note);

        setPickedUri(null);
        updateChipSelection(filterChips, 0);
        updateChipSelection(proceduralChips, 0);
        updateChipSelection(targetChips, 0);
    }

    public boolean tryBeginApply() {
        if (!applyInFlight.compareAndSet(false, true)) {
            return false;
        }
        setApplyBusy(true);
        return true;
    }

    public void finishApply() {
        applyInFlight.set(false);
        setApplyBusy(false);
    }

    public Uri getPickedUri() {
        return pickedUri;
    }

    public WallpaperMath.BwFilterPreset getSelectedFilter() {
        return selectedFilter;
    }

    public WallpaperMath.ProceduralStyle getSelectedProceduralStyle() {
        return selectedProcedural;
    }

    public WallpaperMath.WallpaperTarget getSelectedTarget() {
        return selectedTarget;
    }

    public void setPickedUri(Uri uri) {
        pickedUri = uri;
        photoStatus.setText(photoStatusFor(uri));
        if (uri == null) {
            clearPhotoButton.setEnabled(false);
            clearPhotoButton.setAlpha(DISABLED_ALPHA);
        } else {
            clearPhotoButton.setEnabled(true);
            clearPhotoButton.setAlpha(1f);
        }
        clearPhotoButton.setClickable(uri != null);
    }

    /**
     * Restores persisted selection state without firing listener callbacks.
     */
    public void setState(Uri uri, WallpaperMath.BwFilterPreset filter,
            WallpaperMath.ProceduralStyle procedural, WallpaperMath.WallpaperTarget target) {
        selectedFilter = filter != null ? filter : WallpaperMath.BwFilterPreset.TRUE_GRAYSCALE;
        selectedProcedural =
            procedural != null ? procedural : WallpaperMath.ProceduralStyle.PURE_AMOLED;
        selectedTarget = target != null ? target : WallpaperMath.WallpaperTarget.BOTH;
        int filterIndex = 0;
        for (int i = 0; i < FILTER_VALUES.length; i++) {
            if (FILTER_VALUES[i] == selectedFilter) {
                filterIndex = i;
                break;
            }
        }
        int proceduralIndex = 0;
        for (int i = 0; i < PROCEDURAL_VALUES.length; i++) {
            if (PROCEDURAL_VALUES[i] == selectedProcedural) {
                proceduralIndex = i;
                break;
            }
        }
        int targetIndex = 0;
        for (int i = 0; i < TARGET_VALUES.length; i++) {
            if (TARGET_VALUES[i] == selectedTarget) {
                targetIndex = i;
                break;
            }
        }
        updateChipSelection(filterChips, filterIndex);
        updateChipSelection(proceduralChips, proceduralIndex);
        updateChipSelection(targetChips, targetIndex);
        setPickedUri(uri);
    }

    private void setApplyBusy(boolean busy) {
        if (applyButton == null) {
            return;
        }
        applyButton.setEnabled(!busy);
        applyButton.setAlpha(busy ? DISABLED_ALPHA : 1f);
    }

    private void addSectionCaption(Context context, String text) {
        TextView caption = UiFactory.text(context, text, UiFactory.COLOR_TEXT_SECONDARY, 12f, true);
        caption.setLetterSpacing(0.06f);
        caption.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        LayoutParams params = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        params.topMargin = UiFactory.dp(context, LABEL_TOP_DP);
        caption.setLayoutParams(params);
        addView(caption);
    }

    private void addChipRow(Context context, String[] labels, final ChipSelectionListener selection,
            final List<TextView> targetList, WallpaperMath.ProceduralStyle[] swatchStyles) {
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

        for (int i = 0; i < labels.length; i++) {
            final int index = i;
            TextView chip = UiFactory.chip(context, labels[i]);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_PX, UiFactory.sp(context, 12f));
            if (swatchStyles != null && i < swatchStyles.length) {
                GradientDrawable swatch = createSwatchDrawable(context, swatchStyles[i]);
                chip.setCompoundDrawables(swatch, null, null, null);
                chip.setCompoundDrawablePadding(UiFactory.dp(context, 6f));
            }
            LayoutParams chipParams = new LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            if (i < labels.length - 1) {
                chipParams.setMarginEnd(UiFactory.dp(context, CHIP_GAP_DP));
            }
            chip.setLayoutParams(chipParams);
            chip.setOnClickListener(view -> selection.onSelected(index));
            targetList.add(chip);
            row.addView(chip);
        }
        addView(scroll);
    }

    private void updateChipSelection(List<TextView> chips, int selectedIndex) {
        for (int i = 0; i < chips.size(); i++) {
            UiFactory.styleChip(chips.get(i), i == selectedIndex);
        }
    }

    private static GradientDrawable createSwatchDrawable(
            Context context, WallpaperMath.ProceduralStyle style) {
        GradientDrawable swatch = new GradientDrawable();
        int size = UiFactory.dp(context, 16f);
        swatch.setBounds(0, 0, size, size);
        swatch.setCornerRadius(UiFactory.dp(context, 4f));
        int stroke = UiFactory.dp(context, 1f);
        switch (style) {
            case MINIMAL_GRID:
                swatch.setColor(0xFF1A1A1A);
                swatch.setStroke(stroke, 0xFF555555);
                break;
            case MONO_NOISE:
                swatch.setOrientation(GradientDrawable.Orientation.LEFT_RIGHT);
                swatch.setColors(new int[] {0xFF5A5A5A, 0xFF202020, 0xFF666666});
                swatch.setStroke(stroke, 0xFF666666);
                break;
            case VIGNETTE_SLATE:
                swatch.setGradientType(GradientDrawable.RADIAL_GRADIENT);
                swatch.setGradientRadius(size / 2f);
                swatch.setColors(new int[] {0xFF707070, 0xFF0A0A0A});
                swatch.setStroke(stroke, 0xFF555555);
                break;
            case PURE_AMOLED:
            default:
                swatch.setColor(0xFF000000);
                swatch.setStroke(stroke, 0xFF666666);
                break;
        }
        return swatch;
    }

    private static String photoStatusFor(Uri uri) {
        if (uri == null) {
            return "No photo selected - procedural mode";
        }
        return "Photo selected: " + shortUriName(uri);
    }

    private static String shortUriName(Uri uri) {
        String segment = null;
        try {
            segment = uri.getLastPathSegment();
        } catch (Throwable ignored) {
            segment = null;
        }
        if (segment == null || segment.trim().isEmpty()) {
            return "Gallery photo";
        }
        String trimmed = segment.trim();
        if (trimmed.length() > 28) {
            return trimmed.substring(0, 25) + "...";
        }
        return trimmed;
    }

    private interface ChipSelectionListener {
        void onSelected(int index);
    }
}
