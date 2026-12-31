package com.monoui.app.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextClock;
import android.widget.TextView;

import com.monoui.app.core.ColorMath;
import com.monoui.app.core.HomeLayoutMath;
import com.monoui.app.core.IconRenderMath;
import com.monoui.app.core.WallpaperMath;

import java.util.List;

/**
 * Live B&W Home preview: wallpaper backdrop + scrim behind a mini Smart Launcher
 * 6 layout (LEFT_RAIL or selected preset) with frameless transparent mock icons,
 * clock, date, live seed palette, and style pill. The caller owns the backdrop
 * bitmap and must clear this view before recycling it.
 */
public final class PreviewCard extends LinearLayout {

    private static final float CARD_RADIUS_DP = 16f;
    private static final float BORDER_STROKE_DP = 1f;
    private static final float CARD_PADDING_DP = 16f;
    private static final float HEADER_GAP_DP = 2f;
    private static final float STAGE_HEIGHT_DP = 210f;
    private static final float STAGE_TOP_DP = 8f;
    private static final float BOTTOM_ROW_TOP_DP = 10f;
    private static final float PALETTE_DOT_RADIUS_DP = 6f;
    private static final float PALETTE_DOT_GAP_DP = 5f;
    private static final float PALETTE_VIEW_WIDTH_DP = 52f;
    private static final float PALETTE_VIEW_HEIGHT_DP = 20f;
    private static final float ACCENT_PILL_PADDING_H_DP = 10f;
    private static final float ACCENT_PILL_PADDING_V_DP = 4f;
    private static final float STYLE_PILL_RADIUS_DP = 12f;
    private static final int STYLE_PILL_FILL = 0x99111111;
    private static final int STYLE_PILL_STROKE = 0xFF3A3A3A;
    private static final int DEFAULT_SCRIM = 45;
    private static final int MAX_SCRIM = 85;
    private static final int FALLBACK_DARK_BASE = 0xFF202020;
    private static final int FALLBACK_ACCENT_ALPHA = 0x80;
    private static final int FALLBACK_SECONDARY_ALPHA = 0x55;
    private static final int DEFAULT_ICON_SIZE_DP = 46;
    private static final int GLYPHS_COUNT = 15;
    private static final String[] GLYPHS = {
        "M", "C", "P", "S", "W", "G", "Y", "T", "R", "D", "B", "N", "K", "F", "U"
    };

    private final PreviewStageView stageView;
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
    private IconRenderMath.IconVisualStyle visualStyle =
        IconRenderMath.IconVisualStyle.FRAMELESS_AUTO;
    private WallpaperMath.LiveColorSeed liveSeed = WallpaperMath.LiveColorSeed.PURE_DARK;
    private int iconTint = 0xFFFFFFFF;
    private boolean explicitTint;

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

        TextClock clock = new TextClock(context);
        clock.setFormat12Hour("h:mm");
        clock.setFormat24Hour("HH:mm");
        clock.setTextColor(UiFactory.COLOR_TEXT);
        clock.setTextSize(TypedValue.COMPLEX_UNIT_PX, UiFactory.sp(context, 40f));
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

        stageView = new PreviewStageView(context);
        LayoutParams stageParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, UiFactory.dp(context, STAGE_HEIGHT_DP));
        stageParams.topMargin = UiFactory.dp(context, STAGE_TOP_DP);
        stageView.setLayoutParams(stageParams);
        addView(stageView);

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
            context, IconRenderMath.IconVisualStyle.FRAMELESS_AUTO.label,
            UiFactory.COLOR_TEXT, 11f, true);
        stylePill.setGravity(Gravity.CENTER);
        stylePill.setPadding(
            UiFactory.dp(context, ACCENT_PILL_PADDING_H_DP),
            UiFactory.dp(context, ACCENT_PILL_PADDING_V_DP),
            UiFactory.dp(context, ACCENT_PILL_PADDING_H_DP),
            UiFactory.dp(context, ACCENT_PILL_PADDING_V_DP));
        stylePill.setBackground(UiFactory.roundedStroke(
            context, STYLE_PILL_FILL, STYLE_PILL_STROKE,
            BORDER_STROKE_DP, STYLE_PILL_RADIUS_DP));
        bottomRow.addView(stylePill);
        addView(bottomRow);

        setStyle(visualStyle);
        setLiveSeed(liveSeed);
        setScrimPercent(DEFAULT_SCRIM);
    }

    public void setBackdropBitmap(Bitmap bitmap) {
        backdropBitmap = bitmap;
        cachedBitmapW = 0;
        cachedBitmapH = 0;
        cachedViewW = 0;
        cachedViewH = 0;
        invalidate();
    }

    public void clearBackdrop() {
        setBackdropBitmap(null);
    }

    public void setStyle(IconRenderMath.IconVisualStyle style) {
        visualStyle = style != null
            ? style : IconRenderMath.IconVisualStyle.FRAMELESS_AUTO;
        stageView.setStyle(visualStyle);
        if (stylePill != null) {
            stylePill.setText(visualStyle.label);
        }
        invalidate();
    }

    public void setLiveSeed(WallpaperMath.LiveColorSeed seed) {
        liveSeed = seed != null ? seed : WallpaperMath.LiveColorSeed.PURE_DARK;
        if (paletteDots != null) {
            paletteDots.setSeed(liveSeed);
        }
        stageView.setSeed(liveSeed);
        if (!explicitTint) {
            iconTint = liveSeed.darkBackground ? 0xFFFFFFFF : 0xFF000000;
            stageView.setTint(iconTint);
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

    public void setScrimPercent(int percent) {
        scrimPercent = Math.max(0, Math.min(MAX_SCRIM, percent));
        scrimPaint.setColor(Color.argb(
            WallpaperMath.clampScrimAlpha(scrimPercent), 0, 0, 0));
        invalidate();
    }

    public void setLayoutPreset(HomeLayoutMath.HomeLayoutPreset preset) {
        stageView.setPreset(preset);
    }

    public void setIconShape(IconRenderMath.IconShape shape) {
        stageView.setShape(shape);
    }

    public void setIconSizeDp(int dp) {
        stageView.setIconSizeDp(IconRenderMath.clampIconSizeDp(dp));
    }

    public void setIconScalePercent(int percent) {
        stageView.setGlyphScalePercent(IconRenderMath.clampIconScalePercent(percent));
    }

    public void setTint(int color) {
        explicitTint = true;
        iconTint = color;
        stageView.setTint(color);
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

    /** Mini home layout stage placing frameless mock glyphs per selected preset. */
    private static final class PreviewStageView extends ViewGroup {

        private static final int RAIL_COUNT = 5;
        private final MockAppIconView[] icons = new MockAppIconView[GLYPHS_COUNT];
        private final int[] childLeft = new int[GLYPHS_COUNT];
        private final int[] childTop = new int[GLYPHS_COUNT];
        private final int[] childSide = new int[GLYPHS_COUNT];
        private HomeLayoutMath.HomeLayoutPreset preset = HomeLayoutMath.HomeLayoutPreset.LEFT_RAIL;
        private IconRenderMath.IconShape shape = IconRenderMath.IconShape.FRAMELESS;
        private int iconSizeDp = DEFAULT_ICON_SIZE_DP;
        private int glyphScalePercent = 100;

        PreviewStageView(Context context) {
            super(context);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            for (int i = 0; i < GLYPHS_COUNT; i++) {
                MockAppIconView icon = new MockAppIconView(context, GLYPHS[i]);
                icons[i] = icon;
                addView(icon);
            }
        }

        void setPreset(HomeLayoutMath.HomeLayoutPreset preset) {
            this.preset = preset != null
                ? preset : HomeLayoutMath.HomeLayoutPreset.LEFT_RAIL;
            requestLayout();
            invalidate();
        }

        void setStyle(IconRenderMath.IconVisualStyle style) {
            for (MockAppIconView icon : icons) {
                icon.setStyle(style);
            }
        }

        void setSeed(WallpaperMath.LiveColorSeed seed) {
            for (MockAppIconView icon : icons) {
                icon.setSeed(seed);
            }
        }

        void setShape(IconRenderMath.IconShape shape) {
            this.shape = shape != null ? shape : IconRenderMath.IconShape.FRAMELESS;
            for (MockAppIconView icon : icons) {
                icon.setShape(this.shape);
            }
        }

        void setTint(int tint) {
            for (MockAppIconView icon : icons) {
                icon.setTint(tint);
            }
        }

        void setIconSizeDp(int dp) {
            iconSizeDp = dp;
            requestLayout();
        }

        void setGlyphScalePercent(int percent) {
            glyphScalePercent = percent;
            for (MockAppIconView icon : icons) {
                icon.setGlyphScalePercent(percent);
            }
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int width = MeasureSpec.getSize(widthMeasureSpec);
            int height = MeasureSpec.getSize(heightMeasureSpec);
            if (height <= 0) {
                height = UiFactory.dp(getContext(), STAGE_HEIGHT_DP);
            }
            setMeasuredDimension(width, height);
            computeGeometry(width, height);
            for (int i = 0; i < GLYPHS_COUNT; i++) {
                MockAppIconView icon = icons[i];
                int side = childSide[i];
                if (side <= 0) {
                    icon.setVisibility(GONE);
                    icon.measure(
                        MeasureSpec.makeMeasureSpec(0, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(0, MeasureSpec.EXACTLY));
                } else {
                    icon.setVisibility(VISIBLE);
                    icon.measure(
                        MeasureSpec.makeMeasureSpec(side, MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(side, MeasureSpec.EXACTLY));
                }
            }
        }

        private void computeGeometry(int width, int height) {
            for (int i = 0; i < GLYPHS_COUNT; i++) {
                childLeft[i] = 0;
                childTop[i] = 0;
                childSide[i] = 0;
            }
            if (width <= 0 || height <= 0) {
                return;
            }
            float baseDp = Math.max(14f, Math.min(34f, iconSizeDp * 0.55f));
            int baseSide = UiFactory.dp(getContext(), baseDp);
            if (preset == HomeLayoutMath.HomeLayoutPreset.LEFT_RAIL) {
                int railSide = Math.min(baseSide, Math.round(height * 0.11f));
                for (int r = 0; r < RAIL_COUNT; r++) {
                    float cy = height * (0.10f + r * 0.14f);
                    int cx = Math.round(width * 0.11f);
                    childLeft[r] = cx - railSide / 2;
                    childTop[r] = Math.round(cy) - railSide / 2;
                    childSide[r] = railSide;
                }
                int gridSide = Math.min(baseSide, Math.round(height * 0.115f));
                for (int g = 0; g < 10; g++) {
                    int row = g / 5;
                    int col = g % 5;
                    float cx = width * (0.10f + col * 0.20f);
                    float cy = height * (row == 0 ? 0.78f : 0.92f);
                    int index = RAIL_COUNT + g;
                    childLeft[index] = Math.round(cx) - gridSide / 2;
                    childTop[index] = Math.round(cy) - gridSide / 2;
                    childSide[index] = gridSide;
                }
                return;
            }
            float density = Math.max(0.5f, getResources().getDisplayMetrics().density);
            List<HomeLayoutMath.SlotRect> rects = HomeLayoutMath.computeSlots(
                preset, GLYPHS_COUNT, width / density, height / density);
            for (int i = 0; i < GLYPHS_COUNT && i < rects.size(); i++) {
                HomeLayoutMath.SlotRect rect = rects.get(i);
                int cx = Math.round(rect.centerX() * width);
                int cy = Math.round(rect.centerY() * height);
                int cellW = Math.round(rect.width() * width);
                int cellH = Math.round(rect.height() * height);
                int side = baseSide;
                if (preset != HomeLayoutMath.HomeLayoutPreset.FLOWER_ARCH) {
                    side = Math.min(side, Math.max(
                        UiFactory.dp(getContext(), 11f), Math.min(cellW, cellH)));
                } else {
                    side = Math.min(side, Math.max(
                        UiFactory.dp(getContext(), 12f), Math.min(cellW, cellH) + 4));
                }
                childLeft[i] = cx - side / 2;
                childTop[i] = cy - side / 2;
                childSide[i] = side;
            }
        }

        @Override
        protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            if (right - left <= 0 || bottom - top <= 0) {
                return;
            }
            for (int i = 0; i < GLYPHS_COUNT; i++) {
                if (childSide[i] <= 0) {
                    continue;
                }
                MockAppIconView icon = icons[i];
                icon.layout(
                    childLeft[i], childTop[i],
                    childLeft[i] + childSide[i], childTop[i] + childSide[i]);
            }
        }
    }

    /** Custom-drawn mock app icon: frameless glyph, optional plate, text-only. */
    private static final class MockAppIconView extends View {

        private static final float PLATE_RADIUS_FRACTION = 0.17f;
        private static final float SQUIRCLE_RADIUS_FRACTION = 0.24f;
        private static final float PLATE_INSET_FRACTION = 0.08f;
        private static final float GLYPH_SIZE_FRACTION = 0.62f;
        private static final float TEXT_UNDERLINE_HEIGHT_DP = 2.5f;
        private static final float TEXT_UNDERLINE_WIDTH_DP = 16f;
        private static final int LIGHT_PLATE = 0xFFE8E8E8;
        private static final int LIGHT_STROKE = 0xFFC9C9C9;
        private static final int LIGHT_GLYPH = 0xFF111111;
        private static final int DARK_PLATE = 0xFF141414;
        private static final int DARK_STROKE = 0xFF2E2E2E;
        private static final int DARK_GLYPH = 0xFFF0F0F0;

        private final String glyph;
        private final Paint fillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint strokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint accentPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint.FontMetrics fontMetrics = new Paint.FontMetrics();
        private final Path clipPath = new Path();
        private final RectF rectF = new RectF();
        private final float strokeWidth;
        private final float underlineHeight;
        private final float underlineWidth;
        private IconRenderMath.IconVisualStyle style =
            IconRenderMath.IconVisualStyle.FRAMELESS_AUTO;
        private IconRenderMath.IconShape shape = IconRenderMath.IconShape.FRAMELESS;
        private WallpaperMath.LiveColorSeed seed = WallpaperMath.LiveColorSeed.PURE_DARK;
        private int tint = 0xFFFFFFFF;
        private int glyphScalePercent = 100;

        MockAppIconView(Context context, String glyph) {
            super(context);
            this.glyph = glyph;
            strokeWidth = UiFactory.dp(context, 1.1f);
            underlineHeight = UiFactory.dp(context, TEXT_UNDERLINE_HEIGHT_DP);
            underlineWidth = UiFactory.dp(context, TEXT_UNDERLINE_WIDTH_DP);
            strokePaint.setStyle(Paint.Style.STROKE);
            strokePaint.setStrokeWidth(strokeWidth);
            textPaint.setTextAlign(Paint.Align.CENTER);
            textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        void setStyle(IconRenderMath.IconVisualStyle style) {
            this.style = style != null
                ? style : IconRenderMath.IconVisualStyle.FRAMELESS_AUTO;
            invalidate();
        }

        void setShape(IconRenderMath.IconShape shape) {
            this.shape = shape != null ? shape : IconRenderMath.IconShape.FRAMELESS;
            invalidate();
        }

        void setSeed(WallpaperMath.LiveColorSeed seed) {
            this.seed = seed != null ? seed : WallpaperMath.LiveColorSeed.PURE_DARK;
            invalidate();
        }

        void setTint(int color) {
            tint = color;
            invalidate();
        }

        void setGlyphScalePercent(int percent) {
            glyphScalePercent = Math.max(50, Math.min(150, percent));
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            float w = getWidth();
            float h = getHeight();
            if (w <= 0f || h <= 0f) {
                return;
            }
            float scale = glyphScalePercent / 100f;
            textPaint.setTextSize(Math.min(w, h) * GLYPH_SIZE_FRACTION * scale);
            if (style == IconRenderMath.IconVisualStyle.TEXT_ONLY) {
                textPaint.setColor(tint);
                drawGlyph(canvas, w, h);
                accentPaint.setColor(seed.darkBackground ? seed.tertiaryArgb : seed.primaryArgb);
                drawTextUnderline(canvas, w, h);
                return;
            }
            if (style == IconRenderMath.IconVisualStyle.LEGACY_BOXED) {
                boolean darkSeed = seed.darkBackground;
                int plateColor = darkSeed ? DARK_PLATE : LIGHT_PLATE;
                int plateStroke = darkSeed ? DARK_STROKE : LIGHT_STROKE;
                int glyphColor = darkSeed ? DARK_GLYPH : LIGHT_GLYPH;
                float inset = Math.min(w, h) * PLATE_INSET_FRACTION;
                applyShapePath(w, h, inset);
                canvas.save();
                canvas.clipPath(clipPath);
                fillPaint.setColor(plateColor);
                canvas.drawPath(clipPath, fillPaint);
                strokePaint.setColor(plateStroke);
                canvas.drawPath(clipPath, strokePaint);
                canvas.restore();
                textPaint.setColor(glyphColor);
                drawGlyph(canvas, w, h);
                return;
            }
            // Frameless transparent glyph (FRAMELESS_AUTO / EXTERNAL_PACK / NOIR_GLYPH).
            applyShapePath(w, h, 0f);
            canvas.save();
            if (shape != IconRenderMath.IconShape.FRAMELESS) {
                canvas.clipPath(clipPath);
            }
            textPaint.setColor(tint);
            drawGlyph(canvas, w, h);
            if (style == IconRenderMath.IconVisualStyle.NOIR_GLYPH) {
                strokePaint.setColor(tint);
                float radius = Math.min(w, h) * 0.42f;
                canvas.drawCircle(w / 2f, h / 2f, radius, strokePaint);
            } else if (style == IconRenderMath.IconVisualStyle.EXTERNAL_PACK) {
                accentPaint.setColor(tint);
                canvas.drawCircle(w / 2f, h * 0.86f, Math.max(1.2f, Math.min(w, h) * 0.04f),
                    accentPaint);
            }
            canvas.restore();
        }

        private void applyShapePath(float w, float h, float inset) {
            clipPath.reset();
            float left = inset;
            float top = inset;
            float right = w - inset;
            float bottom = h - inset;
            if (right <= left || bottom <= top) {
                return;
            }
            rectF.set(left, top, right, bottom);
            switch (shape) {
                case CIRCLE:
                    clipPath.addOval(rectF, Path.Direction.CW);
                    break;
                case SQUIRCLE:
                    addRoundRect(SQUIRCLE_RADIUS_FRACTION);
                    break;
                case ROUNDED:
                    addRoundRect(PLATE_RADIUS_FRACTION);
                    break;
                case FRAMELESS:
                default:
                    clipPath.addRect(left, top, right, bottom, Path.Direction.CW);
                    break;
            }
        }

        private void addRoundRect(float radiusFraction) {
            float radius = Math.min(rectF.width(), rectF.height()) * radiusFraction;
            clipPath.addRoundRect(rectF, radius, radius, Path.Direction.CW);
        }

        private void drawGlyph(Canvas canvas, float w, float h) {
            textPaint.getFontMetrics(fontMetrics);
            float baseline = h / 2f - (fontMetrics.ascent + fontMetrics.descent) / 2f;
            canvas.drawText(glyph, w / 2f, baseline, textPaint);
        }

        private void drawTextUnderline(Canvas canvas, float w, float h) {
            float left = (w - underlineWidth) / 2f;
            float top = h * 0.78f;
            canvas.drawRoundRect(
                left, top, left + underlineWidth, top + underlineHeight,
                underlineHeight / 2f, underlineHeight / 2f, accentPaint);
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
