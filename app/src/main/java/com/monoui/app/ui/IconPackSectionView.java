package com.monoui.app.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import com.monoui.app.core.AppCatalog;
import com.monoui.app.core.AppCatalogFilter;
import com.monoui.app.core.ExternalIconPackLoader;
import com.monoui.app.core.IconGrayscaleRenderer;
import com.monoui.app.core.IconRenderMath;
import com.monoui.app.core.MonoPreferences;
import com.monoui.app.core.SystemSettingsNavigator;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

/**
 * Studio Icon Packs section: background discovery of installed icon packs,
 * live 4-icon comparison (selected pack vs built-in frameless), force-B&W
 * toggle, style/shape/size/scale controls, and the Icon Pack Studio export guide.
 * Dependencies are released via {@link #release()} from Activity.onDestroy().
 */
public final class IconPackSectionView extends LinearLayout {

    public interface Listener {
        void onIconConfigChanged();
    }

    private static final IconRenderMath.IconVisualStyle[] STYLE_VALUES = {
        IconRenderMath.IconVisualStyle.FRAMELESS_AUTO,
        IconRenderMath.IconVisualStyle.EXTERNAL_PACK,
        IconRenderMath.IconVisualStyle.NOIR_GLYPH,
        IconRenderMath.IconVisualStyle.LEGACY_BOXED,
        IconRenderMath.IconVisualStyle.TEXT_ONLY
    };
    private static final float CARD_PADDING_DP = 16f;
    private static final float TITLE_GAP_DP = 4f;
    private static final float CAPTION_TOP_DP = 10f;
    private static final float CHIP_GAP_DP = 6f;
    private static final float PREVIEW_ICON_DP = 44f;
    private static final float PREVIEW_GAP_DP = 8f;
    private static final float PREVIEW_PADDING_DP = 10f;
    private static final float ROW_MIN_HEIGHT_DP = 48f;
    private static final float PACK_ROW_PADDING_DP = 10f;
    private static final float ROW_GAP_DP = 6f;
    private static final float SLIDER_GAP_DP = 4f;
    private static final float SECTION_GAP_DP = 12f;
    private static final int PREVIEW_APP_COUNT = 4;
    private static final String IPS_STEPS =
        "Open Icon Pack Studio \u2192 Library \u2192 select Everywhere Transparently "
            + "\u2192 menu \u2192 Export as APK \u2192 return here to pick the exported pack.";

    private final MonoPreferences prefs;
    private final Handler mainHandler;
    private final ExecutorService discoveryExecutor;
    private final ExternalIconPackLoader discoveryLoader;
    private final AppCatalog catalog;
    private final IconGrayscaleRenderer selectedRenderer;
    private final IconGrayscaleRenderer framelessRenderer;
    private final ImageView[] selectedPreview = new ImageView[PREVIEW_APP_COUNT];
    private final ImageView[] framelessPreview = new ImageView[PREVIEW_APP_COUNT];
    private final AppCatalogFilter.AppRecord[] previewApps =
        new AppCatalogFilter.AppRecord[PREVIEW_APP_COUNT];
    private final TextView selectedCaption;
    private final TextView framelessCaption;
    private final TextView noticeView;
    private final LinearLayout compareSurface;
    private final LinearLayout packListContainer;
    private final List<TextView> styleChips = new ArrayList<>();
    private final List<TextView> shapeChips = new ArrayList<>();
    private final TextView iconSizeLabel;
    private final TextView glyphScaleLabel;
    private final SeekBar sizeSeekBar;
    private final SeekBar scaleSeekBar;
    private Switch forceMonoSwitch;
    private final TextView ipTip;
    private final Button ipsButton;

    private Listener listener;
    private List<ExternalIconPackLoader.IconPackInfo> discoveredPacks = new ArrayList<>();
    private boolean discoveryDone;
    private boolean released;
    private boolean syncing;
    private long bindToken;
    private int previewIconPx;

    public IconPackSectionView(Context context) {
        this(context, new MonoPreferences(context), null);
    }

    public IconPackSectionView(Context context, MonoPreferences prefs, Listener listener) {
        super(context);
        this.prefs = prefs;
        this.listener = listener;
        setOrientation(VERTICAL);
        mainHandler = new Handler(Looper.getMainLooper());
        float density = getResources().getDisplayMetrics().density;
        previewIconPx = IconRenderMath.computeIconPixelSize(density, PREVIEW_ICON_DP);
        selectedRenderer = new IconGrayscaleRenderer(context);
        framelessRenderer = new IconGrayscaleRenderer(context);

        LinearLayout card = UiFactory.card(context);
        card.setLayoutParams(new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        card.addView(UiFactory.text(context, "Icon Packs", UiFactory.COLOR_TEXT, 15f, true));

        compareSurface = new LinearLayout(context);
        compareSurface.setOrientation(VERTICAL);
        compareSurface.setContentDescription("Icon comparison preview");
        int comparePad = UiFactory.dp(context, PREVIEW_PADDING_DP);
        compareSurface.setPadding(comparePad, comparePad, comparePad, comparePad);
        LayoutParams compareParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        compareParams.topMargin = UiFactory.dp(context, CAPTION_TOP_DP);
        compareSurface.setLayoutParams(compareParams);

        selectedCaption = UiFactory.text(
            context, "Built-in Frameless B&W", UiFactory.COLOR_TEXT, 12f, true);
        compareSurface.addView(selectedCaption);
        compareSurface.addView(buildPreviewRow(context, selectedPreview));
        framelessCaption = UiFactory.text(
            context, "Frameless B&W", UiFactory.COLOR_TEXT, 12f, true);
        LayoutParams framelessCaptionParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        framelessCaptionParams.topMargin = UiFactory.dp(context, CAPTION_TOP_DP);
        framelessCaption.setLayoutParams(framelessCaptionParams);
        compareSurface.addView(framelessCaption);
        compareSurface.addView(buildPreviewRow(context, framelessPreview));
        card.addView(compareSurface);

        noticeView = UiFactory.text(
            context, "Selected pack not installed - using built-in Frameless B&W",
            UiFactory.COLOR_ERROR, 12f, false);
        noticeView.setLineSpacing(0f, 1.2f);
        noticeView.setVisibility(GONE);
        LayoutParams noticeParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        noticeParams.topMargin = UiFactory.dp(context, ROW_GAP_DP);
        noticeView.setLayoutParams(noticeParams);
        card.addView(noticeView);

        packListContainer = new LinearLayout(context);
        packListContainer.setOrientation(VERTICAL);
        LayoutParams packListParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        packListParams.topMargin = UiFactory.dp(context, CAPTION_TOP_DP);
        packListContainer.setLayoutParams(packListParams);
        card.addView(packListContainer);

        card.addView(makeCaption(context, "FORCE B&W"));
        card.addView(buildForceMonoRow(context));

        card.addView(makeCaption(context, "ICON STYLE"));
        card.addView(buildStyleChipRow(context));

        card.addView(makeCaption(context, "ICON SHAPE"));
        card.addView(buildShapeChipRow(context));

        card.addView(makeCaption(context, "ICON SIZE"));
        iconSizeLabel = UiFactory.text(
            context, buildIconSizeLabel(prefs.getIconSizeDp()),
            UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
        card.addView(iconSizeLabel);
        sizeSeekBar = new SeekBar(context);
        sizeSeekBar.setMax(IconRenderMath.MAX_ICON_SIZE_DP - IconRenderMath.MIN_ICON_SIZE_DP);
        sizeSeekBar.setProgress(clampProgress(
            prefs.getIconSizeDp() - IconRenderMath.MIN_ICON_SIZE_DP,
            IconRenderMath.MAX_ICON_SIZE_DP - IconRenderMath.MIN_ICON_SIZE_DP));
        UiFactory.tintSeekBar(sizeSeekBar, UiFactory.COLOR_TEXT);
        LayoutParams sizeParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        sizeParams.topMargin = UiFactory.dp(context, SLIDER_GAP_DP);
        sizeSeekBar.setLayoutParams(sizeParams);
        sizeSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (syncing) {
                    return;
                }
                int dp = IconRenderMath.MIN_ICON_SIZE_DP + progress;
                iconSizeLabel.setText(buildIconSizeLabel(dp));
                if (fromUser) {
                    prefs.setIconSizeDp(dp);
                    notifyConfigChanged();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        card.addView(sizeSeekBar);

        card.addView(makeCaption(context, "GLYPH SCALE"));
        glyphScaleLabel = UiFactory.text(
            context, buildGlyphScaleLabel(prefs.getIconScalePercent()),
            UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
        card.addView(glyphScaleLabel);
        scaleSeekBar = new SeekBar(context);
        scaleSeekBar.setMax(
            IconRenderMath.MAX_ICON_SCALE_PERCENT - IconRenderMath.MIN_ICON_SCALE_PERCENT);
        scaleSeekBar.setProgress(clampProgress(
            prefs.getIconScalePercent() - IconRenderMath.MIN_ICON_SCALE_PERCENT,
            IconRenderMath.MAX_ICON_SCALE_PERCENT - IconRenderMath.MIN_ICON_SCALE_PERCENT));
        UiFactory.tintSeekBar(scaleSeekBar, UiFactory.COLOR_TEXT);
        LayoutParams scaleParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        scaleParams.topMargin = UiFactory.dp(context, SLIDER_GAP_DP);
        scaleSeekBar.setLayoutParams(scaleParams);
        scaleSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (syncing) {
                    return;
                }
                int percent = IconRenderMath.MIN_ICON_SCALE_PERCENT + progress;
                glyphScaleLabel.setText(buildGlyphScaleLabel(percent));
                if (fromUser) {
                    prefs.setIconScalePercent(percent);
                    configureRenderers();
                    renderComparison();
                    notifyConfigChanged();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        card.addView(scaleSeekBar);
        addView(card);

        LinearLayout setupCard = UiFactory.card(context);
        LinearLayout.LayoutParams setupParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        setupParams.topMargin = UiFactory.dp(context, SECTION_GAP_DP);
        setupCard.setLayoutParams(setupParams);
        setupCard.addView(UiFactory.text(
            context, "Icon Pack Studio Setup", UiFactory.COLOR_TEXT, 15f, true));
        TextView steps = UiFactory.text(
            context, IPS_STEPS, UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
        steps.setLineSpacing(0f, 1.2f);
        LayoutParams stepsParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        stepsParams.topMargin = UiFactory.dp(context, TITLE_GAP_DP);
        steps.setLayoutParams(stepsParams);
        setupCard.addView(steps);
        TextView license = UiFactory.infoPill(
            context, "Personal-use exports only. MonoUI bundles zero icons and copies "
                + "no third-party assets.");
        LayoutParams licenseParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        licenseParams.topMargin = UiFactory.dp(context, CAPTION_TOP_DP);
        license.setLayoutParams(licenseParams);
        setupCard.addView(license);
        ipTip = UiFactory.text(
            context, "Install Icon Pack Studio on your device, export your pack as an APK, "
                + "then pick it in the pack list above.",
            UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
        ipTip.setLineSpacing(0f, 1.2f);
        ipTip.setVisibility(GONE);
        LayoutParams tipParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        tipParams.topMargin = UiFactory.dp(context, ROW_GAP_DP);
        ipTip.setLayoutParams(tipParams);
        setupCard.addView(ipTip);
        boolean ipsInstalled = ExternalIconPackLoader.isIconPackStudioInstalled(context);
        ipsButton = UiFactory.secondaryButton(
            context, ipsInstalled ? "Open Icon Pack Studio" : "How to export");
        LayoutParams ipsBtnParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        ipsBtnParams.topMargin = UiFactory.dp(context, CAPTION_TOP_DP);
        ipsButton.setLayoutParams(ipsBtnParams);
        ipsButton.setOnClickListener(view -> onIpsButtonClicked());
        setupCard.addView(ipsButton);
        addView(setupCard);

        updateChipSelections();
        configureRenderers();

        discoveryLoader = new ExternalIconPackLoader(context);
        discoveryLoader.setOnPackChangedListener(() -> {
            if (!released) {
                refreshDiscovery();
            }
        });
        discoveryExecutor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "monoui-pack-discovery");
            thread.setDaemon(true);
            return thread;
        });
        catalog = new AppCatalog(context, new AppCatalog.Listener() {
            @Override
            public void onCatalogUpdated(List<AppCatalogFilter.AppRecord> apps) {
                if (released) {
                    return;
                }
                pickPreviewApps(apps);
                renderComparison();
            }

            @Override
            public void onCatalogLoadFailed() {
                // Retain the previous preview snapshot.
            }
        });

        rebuildPackList();
        renderComparison();
        refreshDiscovery();
    }

    private LinearLayout buildPreviewRow(Context context, ImageView[] targets) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBaselineAligned(false);
        LayoutParams rowParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        rowParams.topMargin = UiFactory.dp(context, 4f);
        row.setLayoutParams(rowParams);
        int side = UiFactory.dp(context, PREVIEW_ICON_DP);
        for (int i = 0; i < PREVIEW_APP_COUNT; i++) {
            ImageView icon = new ImageView(context);
            icon.setBackgroundColor(Color.TRANSPARENT);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LayoutParams iconParams = new LayoutParams(side, side);
            if (i < PREVIEW_APP_COUNT - 1) {
                iconParams.setMarginEnd(UiFactory.dp(context, PREVIEW_GAP_DP));
            }
            icon.setLayoutParams(iconParams);
            targets[i] = icon;
            row.addView(icon);
        }
        return row;
    }

    private View buildForceMonoRow(Context context) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBaselineAligned(false);
        row.setMinimumHeight(UiFactory.dp(context, ROW_MIN_HEIGHT_DP));
        LayoutParams rowParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        rowParams.topMargin = UiFactory.dp(context, ROW_GAP_DP);
        row.setLayoutParams(rowParams);

        LinearLayout textColumn = new LinearLayout(context);
        textColumn.setOrientation(VERTICAL);
        textColumn.setLayoutParams(new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        textColumn.addView(UiFactory.text(
            context, "Force B&W on Pack", UiFactory.COLOR_TEXT, 14f, false));
        textColumn.addView(UiFactory.text(
            context, "Off by default for transparent monochrome packs",
            UiFactory.COLOR_TEXT_SECONDARY, 11f, false));
        row.addView(textColumn);

        forceMonoSwitch = new Switch(context);
        UiFactory.tintSwitch(forceMonoSwitch, UiFactory.COLOR_TEXT);
        forceMonoSwitch.setChecked(prefs.getForceMonoOnPack());
        forceMonoSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (syncing) {
                return;
            }
            prefs.setForceMonoOnPack(isChecked);
            configureRenderers();
            renderComparison();
            notifyConfigChanged();
        });
        row.addView(forceMonoSwitch);
        return row;
    }

    private TextView makeCaption(Context context, String label) {
        TextView caption = UiFactory.text(
            context, label, UiFactory.COLOR_TEXT_SECONDARY, 12f, true);
        caption.setLetterSpacing(0.06f);
        caption.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        LayoutParams params = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        params.topMargin = UiFactory.dp(context, CAPTION_TOP_DP);
        caption.setLayoutParams(params);
        return caption;
    }

    private HorizontalScrollView buildStyleChipRow(Context context) {
        return buildChipRow(context, STYLE_VALUES.length, i -> STYLE_VALUES[i].label,
            styleChips, i -> {
                IconRenderMath.IconVisualStyle style = STYLE_VALUES[i];
                if (style == prefs.getIconStyle()) {
                    return;
                }
                prefs.setIconStyle(style);
                updateChipSelections();
                notifyConfigChanged();
            });
    }

    private HorizontalScrollView buildShapeChipRow(Context context) {
        IconRenderMath.IconShape[] shapes = IconRenderMath.IconShape.values();
        return buildChipRow(context, shapes.length, i -> shapes[i].label, shapeChips, i -> {
            IconRenderMath.IconShape shape = shapes[i];
            if (shape == prefs.getIconShape()) {
                return;
            }
            prefs.setIconShape(shape);
            updateChipSelections();
            configureRenderers();
            renderComparison();
            notifyConfigChanged();
        });
    }

    private interface ChipLabels {
        String label(int index);
    }

    private interface ChipAction {
        void run(int index);
    }

    private HorizontalScrollView buildChipRow(Context context, int count, ChipLabels labels,
            List<TextView> targetList, ChipAction action) {
        HorizontalScrollView scroll = new HorizontalScrollView(context);
        scroll.setHorizontalScrollBarEnabled(false);
        LayoutParams scrollParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        scrollParams.topMargin = UiFactory.dp(context, ROW_GAP_DP);
        scroll.setLayoutParams(scrollParams);
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(HORIZONTAL);
        row.setBaselineAligned(false);
        scroll.addView(row, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        for (int i = 0; i < count; i++) {
            final int index = i;
            TextView chip = UiFactory.chip(context, labels.label(i));
            chip.setTextSize(TypedValue.COMPLEX_UNIT_PX, UiFactory.sp(context, 12f));
            LayoutParams chipParams = new LayoutParams(
                LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            if (i < count - 1) {
                chipParams.setMarginEnd(UiFactory.dp(context, CHIP_GAP_DP));
            }
            chip.setLayoutParams(chipParams);
            chip.setOnClickListener(view -> action.run(index));
            targetList.add(chip);
            row.addView(chip);
        }
        return scroll;
    }

    private void updateChipSelections() {
        IconRenderMath.IconVisualStyle currentStyle = prefs.getIconStyle();
        for (int i = 0; i < styleChips.size(); i++) {
            UiFactory.styleChip(styleChips.get(i), STYLE_VALUES[i] == currentStyle);
        }
        IconRenderMath.IconShape currentShape = prefs.getIconShape();
        IconRenderMath.IconShape[] shapes = IconRenderMath.IconShape.values();
        for (int i = 0; i < shapeChips.size(); i++) {
            UiFactory.styleChip(shapeChips.get(i), i < shapes.length && shapes[i] == currentShape);
        }
    }

    private int computeTint() {
        boolean lightSeed = prefs.getWallpaperMode() == MonoPreferences.WallpaperMode.PROCEDURAL
            && !prefs.getLiveColorSeed().darkBackground;
        return lightSeed
            ? IconGrayscaleRenderer.TINT_BLACK : IconGrayscaleRenderer.TINT_WHITE;
    }

    private void configureRenderers() {
        int tint = computeTint();
        IconRenderMath.IconShape shape = prefs.getIconShape();
        int scale = prefs.getIconScalePercent();
        selectedRenderer.configure(
            prefs.getSelectedIconPackPackage(), prefs.getForceMonoOnPack(),
            shape, scale, tint);
        framelessRenderer.configure("", false, shape, scale, tint);
    }

    private void renderComparison() {
        if (released) {
            return;
        }
        bindToken++;
        int tint = computeTint();
        boolean lightTint = tint == IconGrayscaleRenderer.TINT_BLACK;
        compareSurface.setBackground(UiFactory.roundedStroke(
            getContext(),
            lightTint ? 0xFFE5E5E5 : 0xFF111111,
            UiFactory.COLOR_AMOLED_BORDER, 1f, 14f));
        int captionColor = lightTint ? 0xFF111111 : UiFactory.COLOR_TEXT;
        selectedCaption.setTextColor(captionColor);
        framelessCaption.setTextColor(captionColor);
        String selectedPkg = prefs.getSelectedIconPackPackage();
        selectedCaption.setText(selectedPkg.isEmpty()
            ? "Built-in Frameless B&W" : "Selected Icon Pack");
        boolean missingSelected = !selectedPkg.isEmpty() && discoveryDone
            && !isPackDiscovered(selectedPkg);
        noticeView.setVisibility(missingSelected ? VISIBLE : GONE);
        for (int row = 0; row < 2; row++) {
            ImageView[] targets = row == 0 ? selectedPreview : framelessPreview;
            IconGrayscaleRenderer renderer = row == 0 ? selectedRenderer : framelessRenderer;
            IconRenderMath.IconVisualStyle style = row == 0
                ? IconRenderMath.IconVisualStyle.EXTERNAL_PACK
                : IconRenderMath.IconVisualStyle.FRAMELESS_AUTO;
            for (int i = 0; i < PREVIEW_APP_COUNT; i++) {
                ImageView view = targets[i];
                AppCatalogFilter.AppRecord app = previewApps[i];
                view.setImageDrawable(null);
                view.setTag(null);
                if (app == null) {
                    continue;
                }
                final String tag = bindToken + "|" + row + "|" + i + "|" + app.componentKey;
                view.setTag(tag);
                Bitmap cached = renderer.getCachedIcon(app, style, previewIconPx);
                if (cached != null && !cached.isRecycled()) {
                    view.setImageBitmap(cached);
                    continue;
                }
                final ImageView target = view;
                renderer.loadIcon(app, style, previewIconPx, bitmap -> {
                    if (bitmap != null && tag.equals(target.getTag())) {
                        target.setImageBitmap(bitmap);
                    }
                });
            }
        }
    }

    private void pickPreviewApps(List<AppCatalogFilter.AppRecord> apps) {
        for (int i = 0; i < previewApps.length; i++) {
            previewApps[i] = null;
        }
        if (apps == null || apps.isEmpty()) {
            return;
        }
        List<AppCatalogFilter.AppRecord> chosen = new ArrayList<>();
        chosen.add(findPreferred(apps, chosen, "settings", "com.android.settings"));
        chosen.add(findPreferred(apps, chosen, "camera", "camera"));
        chosen.add(findPreferred(apps, chosen, "messages",
            "messaging"));
        chosen.add(findPreferred(apps, chosen, "phone", "dialer"));
        List<AppCatalogFilter.AppRecord> remaining = new ArrayList<>();
        for (AppCatalogFilter.AppRecord app : apps) {
            if (app != null && !chosen.contains(app)) {
                remaining.add(app);
            }
        }
        for (int i = 0; i < PREVIEW_APP_COUNT; i++) {
            AppCatalogFilter.AppRecord pick = chosen.get(i);
            if (pick == null && !remaining.isEmpty()) {
                pick = remaining.remove(0);
            }
            previewApps[i] = pick;
        }
    }

    private static AppCatalogFilter.AppRecord findPreferred(
            List<AppCatalogFilter.AppRecord> apps, List<AppCatalogFilter.AppRecord> chosen,
            String labelKey, String packageKey) {
        for (AppCatalogFilter.AppRecord app : apps) {
            if (app == null || chosen.contains(app)) {
                continue;
            }
            String label = app.label != null ? app.label.toLowerCase(Locale.ROOT) : "";
            String pkg = app.packageName != null
                ? app.packageName.toLowerCase(Locale.ROOT) : "";
            if (label.contains(labelKey) || pkg.contains(packageKey)) {
                return app;
            }
        }
        return null;
    }

    private void rebuildPackList() {
        if (packListContainer == null) {
            return;
        }
        packListContainer.removeAllViews();
        String selectedPkg = prefs.getSelectedIconPackPackage();
        packListContainer.addView(buildPackRow("Built-in Frameless B&W",
            "No external pack", "", "".equals(selectedPkg)));
        for (ExternalIconPackLoader.IconPackInfo pack : discoveredPacks) {
            if (pack == null) {
                continue;
            }
            String subtitle = pack.versionName != null && !pack.versionName.trim().isEmpty()
                ? "v" + pack.versionName + " \u2022 " + pack.packageName : pack.packageName;
            packListContainer.addView(buildPackRow(
                pack.label, subtitle, pack.packageName,
                pack.packageName.equals(selectedPkg)));
        }
    }

    private View buildPackRow(String label, String subtitle, String pkg, boolean selected) {
        Context context = getContext();
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBaselineAligned(false);
        row.setMinimumHeight(UiFactory.dp(context, ROW_MIN_HEIGHT_DP));
        row.setClickable(true);
        row.setFocusable(true);
        int pad = UiFactory.dp(context, PACK_ROW_PADDING_DP);
        row.setPadding(pad, pad, pad, pad);
        row.setBackground(UiFactory.roundedStroke(
            context, selected ? 0xFF1C1C1C : 0xFF141414,
            selected ? UiFactory.COLOR_TEXT : UiFactory.COLOR_AMOLED_BORDER, 1f, 12f));
        LayoutParams rowParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        rowParams.topMargin = UiFactory.dp(context, ROW_GAP_DP);
        row.setLayoutParams(rowParams);
        row.setContentDescription(label);

        TextView radio = UiFactory.text(
            context, selected ? "\u25cf" : "\u25cb", UiFactory.COLOR_TEXT, 16f, true);
        radio.setContentDescription(selected ? "Selected" : "Not selected");
        radio.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        LayoutParams radioParams = new LayoutParams(
            UiFactory.dp(context, 28f), LayoutParams.WRAP_CONTENT);
        radio.setLayoutParams(radioParams);
        row.addView(radio);

        LinearLayout textColumn = new LinearLayout(context);
        textColumn.setOrientation(VERTICAL);
        textColumn.setLayoutParams(new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        TextView title = UiFactory.text(context, label, UiFactory.COLOR_TEXT, 14f, false);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        textColumn.addView(title);
        TextView sub = UiFactory.text(
            context, subtitle, UiFactory.COLOR_TEXT_SECONDARY, 11f, false);
        sub.setMaxLines(1);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        textColumn.addView(sub);
        row.addView(textColumn);

        row.setOnClickListener(view -> selectPack(pkg));
        return row;
    }

    private void selectPack(String pkg) {
        if (released) {
            return;
        }
        String normalized = pkg != null ? pkg.trim() : "";
        if (normalized.equals(prefs.getSelectedIconPackPackage())) {
            return;
        }
        prefs.setSelectedIconPackPackage(normalized);
        rebuildPackList();
        configureRenderers();
        renderComparison();
        notifyConfigChanged();
    }

    private boolean isPackDiscovered(String pkg) {
        for (ExternalIconPackLoader.IconPackInfo pack : discoveredPacks) {
            if (pack != null && pkg.equals(pack.packageName)) {
                return true;
            }
        }
        return false;
    }

    private void refreshDiscovery() {
        if (released) {
            return;
        }
        try {
            discoveryExecutor.execute(() -> {
                if (released) {
                    return;
                }
                List<ExternalIconPackLoader.IconPackInfo> found;
                try {
                    found = discoveryLoader.discoverPacks();
                } catch (RuntimeException e) {
                    found = new ArrayList<>();
                }
                final List<ExternalIconPackLoader.IconPackInfo> result = found;
                mainHandler.post(() -> {
                    if (released) {
                        return;
                    }
                    discoveredPacks = result != null ? result : new ArrayList<>();
                    discoveryDone = true;
                    rebuildPackList();
                    renderComparison();
                });
            });
        } catch (RejectedExecutionException ignored) {
            // Released concurrently; no further discovery needed.
        }
    }

    private void onIpsButtonClicked() {
        Context context = getContext();
        if (ExternalIconPackLoader.isIconPackStudioInstalled(context)) {
            boolean opened = SystemSettingsNavigator.openIconPackStudio(context);
            if (!opened) {
                Toast.makeText(
                    context, "Could not open Icon Pack Studio", Toast.LENGTH_SHORT).show();
            }
            return;
        }
        ipTip.setVisibility(ipTip.getVisibility() == VISIBLE ? GONE : VISIBLE);
    }

    private void notifyConfigChanged() {
        if (!released && listener != null) {
            listener.onIconConfigChanged();
        }
    }

    private static String buildIconSizeLabel(int dp) {
        return "Icon size: " + dp + " dp";
    }

    private static String buildGlyphScaleLabel(int percent) {
        return "Glyph scale: " + percent + "%";
    }

    private static int clampProgress(int value, int max) {
        return Math.max(0, Math.min(max, value));
    }

    /** Releases renderers, catalog, discovery executor, loader, and ImageView bindings. */
    public void release() {
        if (released) {
            return;
        }
        released = true;
        for (ImageView view : selectedPreview) {
            if (view != null) {
                view.setImageDrawable(null);
                view.setTag(null);
            }
        }
        for (ImageView view : framelessPreview) {
            if (view != null) {
                view.setImageDrawable(null);
                view.setTag(null);
            }
        }
        if (catalog != null) {
            catalog.destroy();
        }
        if (discoveryLoader != null) {
            discoveryLoader.setOnPackChangedListener(null);
            discoveryLoader.destroy();
        }
        if (discoveryExecutor != null) {
            discoveryExecutor.shutdownNow();
        }
        if (selectedRenderer != null) {
            selectedRenderer.evictCache();
            selectedRenderer.shutdown();
        }
        if (framelessRenderer != null) {
            framelessRenderer.evictCache();
            framelessRenderer.shutdown();
        }
        mainHandler.removeCallbacksAndMessages(null);
        listener = null;
    }
}
