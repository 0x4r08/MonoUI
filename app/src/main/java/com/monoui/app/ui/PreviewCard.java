package com.monoui.app.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

import com.monoui.app.core.ColorMath;
import com.monoui.app.core.ThemeStyle;

/**
 * Live Motorola-style Quick Settings mockup: two squircle tiles, a volume slider
 * and a switch whose tints follow the preview accent in real time.
 */
public final class PreviewCard extends LinearLayout {

    private static final float TILE_RADIUS_DP = 24f;
    private static final float TILE_MIN_HEIGHT_DP = 92f;
    private static final float TILE_PADDING_DP = 14f;
    private static final float ICON_SIZE_DP = 28f;
    private static final float ICON_STROKE_DP = 2f;
    private static final float ICON_EDGE_PADDING_DP = 2f;
    private static final float TILE_GAP_DP = 12f;
    private static final float CARD_PADDING_DP = 16f;
    private static final float LABEL_GAP_DP = 8f;
    private static final float SECTION_GAP_DP = 16f;
    private static final float SLIDER_HEIGHT_DP = 48f;

    private final LinearLayout activeTile;
    private final ContrastIconView activeIcon;
    private final TextView activeLabel;
    private final SeekBar seekBar;
    private final Switch previewSwitch;
    private int currentAccent;

    public PreviewCard(Context context) {
        super(context);
        setOrientation(VERTICAL);
        setBackground(UiFactory.surfaceCard(context));
        setPadding(
            UiFactory.dp(context, CARD_PADDING_DP),
            UiFactory.dp(context, CARD_PADDING_DP),
            UiFactory.dp(context, CARD_PADDING_DP),
            UiFactory.dp(context, CARD_PADDING_DP));

        currentAccent = ColorMath.computePreviewAccent("FFFFFF", ThemeStyle.MONOCHROMATIC);

        // Row of two squircle tiles.
        LinearLayout tileRow = new LinearLayout(context);
        tileRow.setOrientation(HORIZONTAL);
        tileRow.setBaselineAligned(false);
        tileRow.setLayoutParams(new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        activeTile = new LinearLayout(context);
        activeTile.setOrientation(VERTICAL);
        activeTile.setGravity(Gravity.CENTER);
        activeTile.setMinimumHeight(UiFactory.dp(context, TILE_MIN_HEIGHT_DP));
        activeTile.setPadding(
            UiFactory.dp(context, TILE_PADDING_DP),
            UiFactory.dp(context, TILE_PADDING_DP),
            UiFactory.dp(context, TILE_PADDING_DP),
            UiFactory.dp(context, TILE_PADDING_DP));
        activeTile.setBackground(UiFactory.roundedFill(context, currentAccent, TILE_RADIUS_DP));
        LayoutParams activeParams = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        activeParams.setMarginEnd(UiFactory.dp(context, TILE_GAP_DP));
        activeTile.setLayoutParams(activeParams);

        activeIcon = new ContrastIconView(context);
        activeIcon.setLayoutParams(new LayoutParams(
            UiFactory.dp(context, ICON_SIZE_DP), UiFactory.dp(context, ICON_SIZE_DP)));
        activeTile.addView(activeIcon);

        activeLabel = UiFactory.text(context, "Wi-Fi", UiFactory.COLOR_TEXT, 13f, true);
        LayoutParams activeLabelParams = new LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        activeLabelParams.topMargin = UiFactory.dp(context, LABEL_GAP_DP);
        activeLabel.setLayoutParams(activeLabelParams);
        activeTile.addView(activeLabel);

        LinearLayout inactiveTile = new LinearLayout(context);
        inactiveTile.setOrientation(VERTICAL);
        inactiveTile.setGravity(Gravity.CENTER);
        inactiveTile.setMinimumHeight(UiFactory.dp(context, TILE_MIN_HEIGHT_DP));
        inactiveTile.setPadding(
            UiFactory.dp(context, TILE_PADDING_DP),
            UiFactory.dp(context, TILE_PADDING_DP),
            UiFactory.dp(context, TILE_PADDING_DP),
            UiFactory.dp(context, TILE_PADDING_DP));
        inactiveTile.setBackground(UiFactory.roundedFill(
            context, UiFactory.COLOR_INACTIVE_TILE, TILE_RADIUS_DP));
        inactiveTile.setLayoutParams(new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));

        ContrastIconView inactiveIcon = new ContrastIconView(context);
        inactiveIcon.setIconColor(UiFactory.COLOR_TEXT_SECONDARY);
        inactiveIcon.setLayoutParams(new LayoutParams(
            UiFactory.dp(context, ICON_SIZE_DP), UiFactory.dp(context, ICON_SIZE_DP)));
        inactiveTile.addView(inactiveIcon);

        TextView inactiveLabel = UiFactory.text(
            context, "Bluetooth", UiFactory.COLOR_TEXT_SECONDARY, 13f, true);
        LayoutParams inactiveLabelParams = new LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        inactiveLabelParams.topMargin = UiFactory.dp(context, LABEL_GAP_DP);
        inactiveLabel.setLayoutParams(inactiveLabelParams);
        inactiveTile.addView(inactiveLabel);

        tileRow.addView(activeTile);
        tileRow.addView(inactiveTile);
        addView(tileRow);

        // Live volume slider.
        TextView volumeLabel = UiFactory.text(
            context, "Volume", UiFactory.COLOR_TEXT_SECONDARY, 13f, true);
        LayoutParams volumeLabelParams = new LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        volumeLabelParams.topMargin = UiFactory.dp(context, SECTION_GAP_DP);
        volumeLabel.setLayoutParams(volumeLabelParams);
        addView(volumeLabel);

        seekBar = new SeekBar(context);
        seekBar.setMax(100);
        seekBar.setProgress(65);
        seekBar.setLayoutParams(new LayoutParams(
            LayoutParams.MATCH_PARENT, UiFactory.dp(context, SLIDER_HEIGHT_DP)));
        UiFactory.tintSeekBar(seekBar, currentAccent);
        seekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                UiFactory.tintSeekBar(bar, currentAccent);
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
            }
        });
        addView(seekBar);

        // Live switch row.
        LinearLayout switchRow = new LinearLayout(context);
        switchRow.setOrientation(HORIZONTAL);
        switchRow.setGravity(Gravity.CENTER_VERTICAL);
        switchRow.setBaselineAligned(false);
        switchRow.setMinimumHeight(UiFactory.dp(context, SLIDER_HEIGHT_DP));
        LayoutParams switchRowParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        switchRowParams.topMargin = UiFactory.dp(context, LABEL_GAP_DP);
        switchRow.setLayoutParams(switchRowParams);

        TextView switchLabel = UiFactory.text(context, "Dark theme", UiFactory.COLOR_TEXT, 14f, false);
        switchLabel.setLayoutParams(new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        switchRow.addView(switchLabel);

        previewSwitch = new Switch(context);
        UiFactory.tintSwitch(previewSwitch, currentAccent);
        previewSwitch.setChecked(true);
        previewSwitch.setOnCheckedChangeListener((buttonView, isChecked) ->
            UiFactory.tintSwitch(previewSwitch, currentAccent));
        switchRow.addView(previewSwitch);
        addView(switchRow);

        applyAccent(currentAccent);
    }

    /**
     * Recomputes the preview accent from the current hex and style and refreshes
     * tile contrast, slider tint and switch tint immediately. Invalid interim hex
     * falls back to the default monochrome palette instead of throwing.
     */
    public void setAccent(String hex, ThemeStyle style) {
        int accent;
        try {
            accent = ColorMath.computePreviewAccent(hex, style);
        } catch (IllegalArgumentException e) {
            accent = ColorMath.computePreviewAccent("FFFFFF", ThemeStyle.MONOCHROMATIC);
        }
        currentAccent = accent;
        applyAccent(accent);
    }

    private void applyAccent(int accent) {
        int contrastColor = ColorMath.isLightColor(accent) ? UiFactory.COLOR_BG : UiFactory.COLOR_TEXT;
        activeTile.setBackground(UiFactory.roundedFill(getContext(), accent, TILE_RADIUS_DP));
        activeIcon.setIconColor(contrastColor);
        activeLabel.setTextColor(contrastColor);
        UiFactory.tintSeekBar(seekBar, accent);
        UiFactory.tintSwitch(previewSwitch, accent);
    }

    /**
     * Draws a contrast ring with its left half filled. Paints and dp metrics are
     * allocated once in the constructor, so onDraw performs no allocations.
     */
    private static final class ContrastIconView extends View {

        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float strokeWidth;
        private final float edgePadding;

        ContrastIconView(Context context) {
            super(context);
            strokeWidth = UiFactory.dp(context, ICON_STROKE_DP);
            edgePadding = UiFactory.dp(context, ICON_EDGE_PADDING_DP);
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeWidth(strokeWidth);
            ringPaint.setColor(UiFactory.COLOR_TEXT);
            fillPaint.setStyle(Paint.Style.FILL);
            fillPaint.setColor(UiFactory.COLOR_TEXT);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void setIconColor(int color) {
            ringPaint.setColor(color);
            fillPaint.setColor(color);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float cx = getWidth() / 2f;
            float cy = getHeight() / 2f;
            float outerRadius = Math.min(cx, cy) - edgePadding;
            float innerRadius = outerRadius - strokeWidth;
            canvas.drawCircle(cx, cy, outerRadius - strokeWidth / 2f, ringPaint);
            canvas.drawArc(
                cx - innerRadius,
                cy - innerRadius,
                cx + innerRadius,
                cy + innerRadius,
                90f,
                180f,
                true,
                fillPaint);
        }
    }
}
