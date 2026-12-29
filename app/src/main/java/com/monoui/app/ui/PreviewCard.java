package com.monoui.app.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.format.DateFormat;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

import com.monoui.app.core.ColorMath;
import com.monoui.app.core.IconRenderMath;
import com.monoui.app.core.WallpaperMath;

/**
 * Live B&W Home preview: wallpaper backdrop (async engine preview or deterministic
 * seed fallback), minimalist clock, four mock app icons reflecting the active
 * IconVisualStyle, and live LiveColorSeed palette accents. The caller owns the
 * backdrop bitmap and must clear the view before recycling it.
 */
public final class PreviewCard extends LinearLayout {

    private static final float CARD_RADIUS_DP = 16f;
    private static final float BORDER_STROKE_DP = 1f;
    private static final float CARD_PADDING_DP = 16f;
    private static final float HEADER_GAP_DP = 4f;
    private static final float ICON_ROW_TOP_DP = 18f;
    private static final float ICON_SIZE_DP = 46f;
    private static final float ICON_GAP_DP = 12f;
    private static final float BOTTOM_ROW_TOP_DP = 16f;
    private static final float PALETTE_DOT_RADIUS_DP = 6f;
    private static final float PALETTE_DOT_GAP_DP = 5f;
    private static final float PALETTE_VIEW_WIDTH_DP = 52f;
    private static final float PALETTE_VIEW_HEIGHT_DP = 20f;
    private static final float ACCENT_PILL_PADDING_H_DP = 10f;
    private static final float ACCENT_PILL_PADDING_V_DP = 4f;
    private static final int DEFAULT_SCRIM = 45;
    private static final int MAX_SCRIM = 85;
    private static final int FALLBACK_DARK_BASE = 0xFF202020;
    private static final int FALLBACK_ACCENT_ALPHA = 0x80;
    private static final int FALLBACK_SECONDARY_ALPHA = 0x55;
    private static final int STYLE_PILL_FILL = 0x99111111;
    private static final int STYLE_PILL_STROKE = 0xFF3A3A3A;
    private static final float STYLE_PILL_RADIUS_DP = 12f;

    private final LinearLayout iconRow;
    private final MockAppIconView[] mockIcons = new MockAppIconView[4];
    private final PaletteDotsView paletteDots;
    private final TextView seedLabel;
    private final TextView stylePill;
    private final TextView accentPill;
    private final GradientDrawable borderDrawable;

    private final Paint backdropPaint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Paint scrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fallbackFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fallbackAccentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fallbackSecondaryPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Rect srcRect = new Rect();
    private final Rect dstRect = new Rect();

    private Bitmap backdropBitmap;
    private int cachedBitmapW;
    private int cachedBitmapH;
    private int cachedViewW;
    private int cachedViewH;
    private int scrimPercent = DEFAULT_SCRIM;
    private IconRenderMath.IconVisualStyle visualStyle = IconRenderMath.IconVisualStyle.MONO_LIGHT;
    private WallpaperMath.LiveColorSeed liveSeed = WallpaperMath.LiveColorSeed.PURE_DARK;

    public PreviewCard(Context context) {
        super(context);
        setOrientation(VERTICAL);
        setWillNotDraw(false);
        setBackground(UiFactory.surfaceCard(context));
        setClipToOutline(true);
        int pad = UiFactory.dp(context, CARD_PADDING_DP);
        setPadding(pad, pad, pad, pad);
        borderDrawable = UiFactory.roundedStroke(
            context, 0x00000000, UiFactory.COLOR_BORDER, BORDER_STROKE_DP, CARD_RADIUS_DP);

        // Minimalist clock and date header; TextClock follows the system 12/24h setting.
        TextClock clock = new TextClock(context);
        clock.setFormat12Hour("h:mm");
        clock.setFormat24Hour("HH:mm");
        clock.setTextColor(UiFactory.COLOR_TEXT);
        clock.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,
            UiFactory.sp(context, 44f));
        clock.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        clock.setLetterSpacing(0.02f);
        addView(clock);

        long now = System.currentTimeMillis();
        String dateText = DateFormat.format("EEE, d MMM", now).toString();
        TextView date = UiFactory.text(context, dateText, 0xD9FFFFFF, 12f, false);
        LayoutParams dateParams = new LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        dateParams.topMargin = UiFactory.dp(context, HEADER_GAP_DP);
        date.setLayoutParams(dateParams);
        addView(date);

        // Four monochrome mock app icons reflecting the active icon style.
        iconRow = new LinearLayout(context);
        iconRow.setOrientation(HORIZONTAL);
        iconRow.setGravity(Gravity.CENTER);
        iconRow.setBaselineAligned(false);
        LayoutParams iconRowParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        iconRowParams.topMargin = UiFactory.dp(context, ICON_ROW_TOP_DP);
        iconRow.setLayoutParams(iconRowParams);
        String[] glyphs = {"M", "C", "P", "S"};
        int iconSize = UiFactory.dp(context, ICON_SIZE_DP);
        for (int i = 0; i < glyphs.length; i++) {
            MockAppIconView icon = new MockAppIconView(context, glyphs[i]);
            LayoutParams iconParams = new LayoutParams(iconSize, iconSize);
            if (i < glyphs.length - 1) {
                iconParams.setMarginEnd(UiFactory.dp(context, ICON_GAP_DP));
            }
            icon.setLayoutParams(iconParams);
            mockIcons[i] = icon;
            iconRow.addView(icon);
        }
        addView(iconRow);

        // Live seed palette row with style pill and accent pill.
        LinearLayout bottomRow = new LinearLayout(context);
        bottomRow.setOrientation(HORIZONTAL);
        bottomRow.setGravity(Gravity.CENTER_VERTICAL);
        bottomRow.setBaselineAligned(false);
        LayoutParams bottomParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        bottomParams.topMargin = UiFactory.dp(context, BOTTOM_ROW_TOP_DP);
        bottomRow.setLayoutParams(bottomParams);

        paletteDots = new PaletteDotsView(context);
        LayoutParams paletteParams = new LayoutParams(
            UiFactory.dp(context, PALETTE_VIEW_WIDTH_DP),
            UiFactory.dp(context, PALETTE_VIEW_HEIGHT_DP));
        paletteDots.setLayoutParams(paletteParams);
        bottomRow.addView(paletteDots);

        seedLabel = UiFactory.text(
            context, WallpaperMath.LiveColorSeed.PURE_DARK.label,
            UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
        LayoutParams seedLabelParams = new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f);
        seedLabelParams.setMarginStart(UiFactory.dp(context, 8f));
        seedLabel.setLayoutParams(seedLabelParams);
        seedLabel.setMaxLines(1);
        bottomRow.addView(seedLabel);

        accentPill = UiFactory.text(context, "Focus", UiFactory.COLOR_TEXT, 11f, true);
        accentPill.setGravity(Gravity.CENTER);
        accentPill.setPadding(
            UiFactory.dp(context, ACCENT_PILL_PADDING_H_DP),
            UiFactory.dp(context, ACCENT_PILL_PADDING_V_DP),
            UiFactory.dp(context, ACCENT_PILL_PADDING_H_DP),
            UiFactory.dp(context, ACCENT_PILL_PADDING_V_DP));
        LayoutParams accentParams = new LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        accentParams.setMarginEnd(UiFactory.dp(context, 8f));
        accentPill.setLayoutParams(accentParams);
        bottomRow.addView(accentPill);

        stylePill = UiFactory.text(
            context, IconRenderMath.IconVisualStyle.MONO_LIGHT.label,
            UiFactory.COLOR_TEXT, 11f, true);
        stylePill.setGravity(Gravity.CENTER);
        stylePill.setPadding(
            UiFactory.dp(context, ACCENT_PILL_PADDING_H_DP),
            UiFactory.dp(context, ACCENT_PILL_PADDING_V_DP),
            UiFactory.dp(context, ACCENT_PILL_PADDING_H_DP),
            UiFactory.dp(context, ACCENT_PILL_PADDING_V_DP));
        stylePill.setBackground(UiFactory.roundedStroke(
            context, STYLE_PILL_FILL, STYLE_PILL_STROKE, BORDER_STROKE_DP, STYLE_PILL_RADIUS_DP));
        bottomRow.addView(stylePill);
        addView(bottomRow);

        setStyle(visualStyle);
        setLiveSeed(liveSeed);
        setScrimPercent(DEFAULT_SCRIM);
    }

    /**
     * Sets the wallpaper backdrop bitmap drawn behind all preview controls. The caller
     * owns and recycles the bitmap; clear it from this view before recycling.
     */
    public void setBackdropBitmap(Bitmap bitmap) {
        backdropBitmap = bitmap;
        cachedBitmapW = 0;
        cachedBitmapH = 0;
        cachedViewW = 0;
        cachedViewH = 0;
        invalidate();
    }

    /**
     * Detaches the backdrop reference so the owner can recycle it safely.
     */
    public void clearBackdrop() {
        setBackdropBitmap(null);
    }

    /** Refreshes the four mock icons and style label for the active icon style. */
    public void setStyle(IconRenderMath.IconVisualStyle style) {
        visualStyle = style != null ? style : IconRenderMath.IconVisualStyle.MONO_LIGHT;
        for (MockAppIconView icon : mockIcons) {
            if (icon != null) {
                icon.setStyle(visualStyle);
            }
        }
        if (stylePill != null) {
            stylePill.setText(visualStyle.label);
        }
        invalidate();
    }

    /** Refreshes palette accents, fallback backdrop colors and seed label. */
    public void setLiveSeed(WallpaperMath.LiveColorSeed seed) {
        liveSeed = seed != null ? seed : WallpaperMath.LiveColorSeed.PURE_DARK;
        if (paletteDots != null) {
            paletteDots.setSeed(liveSeed);
        }
        for (MockAppIconView icon : mockIcons) {
            if (icon != null) {
                icon.setSeed(liveSeed);
            }
        }
        if (seedLabel != null) {
            seedLabel.setText(buildSeedLabel(liveSeed));
        }
        if (accentPill != null) {
            int contrast = ColorMath.isLightColor(liveSeed.primaryArgb)
                ? UiFactory.COLOR_BG : UiFactory.COLOR_TEXT;
            accentPill.setTextColor(contrast);
            accentPill.setBackground(UiFactory.roundedFill(
                getContext(), liveSeed.primaryArgb, STYLE_PILL_RADIUS_DP));
        }
        int fallbackBase = liveSeed.darkBackground ? liveSeed.secondaryArgb : FALLBACK_DARK_BASE;
        int fallbackAccent = liveSeed.darkBackground
            ? liveSeed.tertiaryArgb : liveSeed.primaryArgb;
        fallbackFillPaint.setColor(fallbackBase);
        fallbackAccentPaint.setColor(withAlpha(fallbackAccent, FALLBACK_ACCENT_ALPHA));
        fallbackSecondaryPaint.setColor(
            withAlpha(liveSeed.secondaryArgb, FALLBACK_SECONDARY_ALPHA));
        invalidate();
    }

    /** Updates how dark the preview scrim is (0..85 percent) without touching wallpaper. */
    public void setScrimPercent(int percent) {
        scrimPercent = Math.max(0, Math.min(MAX_SCRIM, percent));
        scrimPaint.setColor(Color.argb(
            WallpaperMath.clampScrimAlpha(scrimPercent), 0, 0, 0));
        invalidate();
    }

    public IconRenderMath.IconVisualStyle getStyle() {
        return visualStyle;
    }

    public WallpaperMath.LiveColorSeed getLiveSeed() {
        return liveSeed;
    }

    private static String buildSeedLabel(WallpaperMath.LiveColorSeed seed) {
        return "Seed: " + seed.label;
    }

    private static int withAlpha(int argb, int alpha) {
        return (argb & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        Bitmap bitmap = backdropBitmap;
        if (bitmap != null && !bitmap.isRecycled()) {
            updateCropRect(bitmap, width, height);
            canvas.drawBitmap(bitmap, srcRect, dstRect, backdropPaint);
        } else {
            drawFallbackBackdrop(canvas, width, height);
        }
        canvas.drawRect(0f, 0f, width, height, scrimPaint);
    }

    private void drawFallbackBackdrop(Canvas canvas, int width, int height) {
        canvas.drawRect(0f, 0f, width, height, fallbackFillPaint);
        float minSide = Math.min(width, height);
        canvas.drawCircle(
            width * 0.72f,
            height * 0.30f,
            minSide * 0.46f,
            fallbackAccentPaint);
        canvas.drawRect(
            0f,
            height * 0.72f,
            width,
            height,
            fallbackSecondaryPaint);
        canvas.drawRect(
            0f,
            height * 0.64f,
            width,
            height * 0.68f,
            fallbackAccentPaint);
    }

    @Override
    protected void dispatchDraw(Canvas canvas) {
        super.dispatchDraw(canvas);
        int width = getWidth();
        int height = getHeight();
        if (width > 0 && height > 0) {
            borderDrawable.setBounds(0, 0, width, height);
            borderDrawable.draw(canvas);
        }
    }

    private void updateCropRect(Bitmap bitmap, int width, int height) {
        if (cachedBitmapW == bitmap.getWidth()
                && cachedBitmapH == bitmap.getHeight()
                && cachedViewW == width
                && cachedViewH == height) {
            return;
        }
        int[] crop = WallpaperMath.computeCenterCropRect(
            bitmap.getWidth(), bitmap.getHeight(), width, height);
        srcRect.set(crop[0], crop[1], crop[2], crop[3]);
        dstRect.set(0, 0, width, height);
        cachedBitmapW = bitmap.getWidth();
        cachedBitmapH = bitmap.getHeight();
        cachedViewW = width;
        cachedViewH = height;
    }

    /** Custom-drawn mock app icon reflecting the four IconVisualStyle modes. */
    private static final class MockAppIconView extends View {

        private static final float PLATE_RADIUS_DP = 14f;
        private static final float STROKE_DP = 1.2f;
        private static final float DOT_RADIUS_DP = 3f;
        private static final float DOT_INSET_DP = 4f;
        private static final float GLYPH_SIZE_SP = 16f;
        private static final float TEXT_UNDERLINE_HEIGHT_DP = 2.5f;
        private static final float TEXT_UNDERLINE_WIDTH_DP = 16f;
        private static final int LIGHT_PLATE = 0xFFE8E8E8;
        private static final int LIGHT_STROKE = 0xFFC9C9C9;
        private static final int LIGHT_GLYPH = 0xFF111111;
        private static final int DARK_PLATE = 0xFF141414;
        private static final int DARK_STROKE = 0xFF3A3A3A;
        private static final int DARK_GLYPH = 0xFFF0F0F0;
        private static final int NOIR_PLATE = 0xFF060606;
        private static final int NOIR_STROKE = 0xFF4A4A4A;
        private static final int NOIR_GLYPH = 0xFFFFFFFF;

        private final String glyph;
        private final float plateRadius;
        private final float strokeWidth;
        private final float dotRadius;
        private final float dotInset;
        private final float underlineHeight;
        private final float underlineWidth;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint accentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint.FontMetrics fontMetrics = new Paint.FontMetrics();
        private IconRenderMath.IconVisualStyle style = IconRenderMath.IconVisualStyle.MONO_LIGHT;
        private WallpaperMath.LiveColorSeed seed = WallpaperMath.LiveColorSeed.PURE_DARK;

        MockAppIconView(Context context, String glyph) {
            super(context);
            this.glyph = glyph;
            plateRadius = UiFactory.dp(context, PLATE_RADIUS_DP);
            strokeWidth = UiFactory.dp(context, STROKE_DP);
            dotRadius = UiFactory.dp(context, DOT_RADIUS_DP);
            dotInset = UiFactory.dp(context, DOT_INSET_DP);
            underlineHeight = UiFactory.dp(context, TEXT_UNDERLINE_HEIGHT_DP);
            underlineWidth = UiFactory.dp(context, TEXT_UNDERLINE_WIDTH_DP);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(strokeWidth);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            textPaint.setTextSize(UiFactory.sp(context, GLYPH_SIZE_SP));
            textPaint.getFontMetrics(fontMetrics);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void setStyle(IconRenderMath.IconVisualStyle style) {
            this.style = style != null
                ? style : IconRenderMath.IconVisualStyle.MONO_LIGHT;
            invalidate();
        }

        void setSeed(WallpaperMath.LiveColorSeed seed) {
            this.seed = seed != null
                ? seed : WallpaperMath.LiveColorSeed.PURE_DARK;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f || glyph == null) {
                return;
            }
            if (style == IconRenderMath.IconVisualStyle.TEXT_ONLY) {
                textPaint.setColor(UiFactory.COLOR_TEXT);
                float baseline = h * 0.46f - (fontMetrics.ascent + fontMetrics.descent) / 2f;
                canvas.drawText(glyph, w / 2f, baseline, textPaint);
                int underline = seed.darkBackground ? seed.tertiaryArgb : seed.primaryArgb;
                accentPaint.setColor(underline);
                float left = (w - underlineWidth) / 2f;
                float top = h * 0.76f;
                canvas.drawRoundRect(
                    left, top, left + underlineWidth, top + underlineHeight,
                    underlineHeight / 2f, underlineHeight / 2f, accentPaint);
                return;
            }
            int plateColor;
            int plateStroke;
            int glyphColor;
            switch (style) {
                case MONO_DARK:
                    plateColor = DARK_PLATE;
                    plateStroke = DARK_STROKE;
                    glyphColor = DARK_GLYPH;
                    break;
                case MONO_NOIR:
                    plateColor = NOIR_PLATE;
                    plateStroke = NOIR_STROKE;
                    glyphColor = NOIR_GLYPH;
                    break;
                case MONO_LIGHT:
                case TEXT_ONLY:
                default:
                    plateColor = LIGHT_PLATE;
                    plateStroke = LIGHT_STROKE;
                    glyphColor = LIGHT_GLYPH;
                    break;
            }
            fillPaint.setColor(plateColor);
            canvas.drawRoundRect(0f, 0f, w, h, plateRadius, plateRadius, fillPaint);
            strokePaint.setColor(plateStroke);
            float inset = strokeWidth / 2f;
            canvas.drawRoundRect(
                inset, inset, w - inset, h - inset, plateRadius, plateRadius, strokePaint);
            textPaint.setColor(glyphColor);
            float baseline = h / 2f - (fontMetrics.ascent + fontMetrics.descent) / 2f;
            canvas.drawText(glyph, w / 2f, baseline, textPaint);
            int accent = seed.darkBackground ? seed.tertiaryArgb : seed.secondaryArgb;
            accentPaint.setColor(accent);
            canvas.drawCircle(w - dotInset - dotRadius, dotInset + dotRadius, dotRadius, accentPaint);
        }
    }

    /** Three live seed swatches drawn without allocations in onDraw. */
    private static final class PaletteDotsView extends View {

        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final float radius;
        private final float gap;
        private WallpaperMath.LiveColorSeed seed = WallpaperMath.LiveColorSeed.PURE_DARK;

        PaletteDotsView(Context context) {
            super(context);
            radius = UiFactory.dp(context, PALETTE_DOT_RADIUS_DP);
            gap = UiFactory.dp(context, PALETTE_DOT_GAP_DP);
            ringPaint.setStyle(Paint.Style.STROKE);
            ringPaint.setStrokeWidth(UiFactory.dp(context, 1f));
            ringPaint.setColor(0x66FFFFFF);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void setSeed(WallpaperMath.LiveColorSeed seed) {
            this.seed = seed != null
                ? seed : WallpaperMath.LiveColorSeed.PURE_DARK;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float cy = getHeight() / 2f;
            if (cy <= 0f) {
                return;
            }
            float diameter = radius * 2f;
            float step = diameter + gap;
            float startX = radius;
            int[] colors = {seed.primaryArgb, seed.secondaryArgb, seed.tertiaryArgb};
            for (int i = 0; i < colors.length; i++) {
                float cx = startX + i * step;
                if (cx + radius > getWidth()) {
                    break;
                }
                fillPaint.setColor(colors[i]);
                canvas.drawCircle(cx, cy, radius, fillPaint);
                canvas.drawCircle(cx, cy, radius, ringPaint);
            }
        }
    }
}
