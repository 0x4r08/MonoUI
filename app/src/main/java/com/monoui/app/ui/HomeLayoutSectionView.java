package com.monoui.app.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.graphics.Typeface;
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
import android.widget.Toast;

import com.monoui.app.core.HomeLayoutMath;
import com.monoui.app.core.MonoPreferences;

import java.util.ArrayList;
import java.util.List;

/**
 * Studio Home Layout & Gestures controls: layout presets, Widget Page / Alarm
 * Line / Ultra Immersive switches, wallpaper blur and scrim sliders, gesture
 * actions, and Hidden Apps PIN set/change/clear. Persists immediately through
 * {@link MonoPreferences}; callers release() in Activity.onDestroy().
 */
public final class HomeLayoutSectionView extends LinearLayout {

    public interface Listener {
        void onLayoutConfigChanged();
    }

    private interface BoolAction {
        void run(boolean checked);
    }

    private static final float CARD_PADDING_DP = 16f;
    private static final float CAPTION_TOP_DP = 12f;
    private static final float CONTROL_GAP_DP = 8f;
    private static final float CHIP_GAP_DP = 6f;
    private static final float ROW_MIN_HEIGHT_DP = 48f;
    private static final int MAX_BLUR_PX = 32;
    private static final int MAX_SCRIM_PERCENT = 85;
    private static final String[] ACTION_IDS = {
        "search", "apps", "widgets", "studio", "none"
    };
    private static final String[] ACTION_LABELS = {
        "Search", "Apps", "Widgets", "Studio", "None"
    };

    private final MonoPreferences prefs;
    private final List<TextView> presetChips = new ArrayList<>();
    private final List<TextView> swipeChips = new ArrayList<>();
    private final List<TextView> doubleTapChips = new ArrayList<>();
    private final TextView blurLabel;
    private final TextView scrimLabel;
    private final SeekBar blurSeekBar;
    private final SeekBar scrimSeekBar;
    private final TextView pinStatus;
    private final Button setPinButton;
    private final Button changePinButton;
    private final Button clearPinButton;

    private Listener listener;
    private Dialog activeDialog;
    private boolean syncing;
    private boolean released;

    public HomeLayoutSectionView(Context context) {
        this(context, new MonoPreferences(context), null);
    }

    public HomeLayoutSectionView(Context context, MonoPreferences prefs, Listener listener) {
        super(context);
        this.prefs = prefs;
        this.listener = listener;
        setOrientation(VERTICAL);
        setBackground(UiFactory.surfaceCard(context));
        int pad = UiFactory.dp(context, CARD_PADDING_DP);
        setPadding(pad, pad, pad, pad);

        addView(UiFactory.text(
            context, "Home Layout & Gestures", UiFactory.COLOR_TEXT, 15f, true));
        TextView subtitle = UiFactory.text(
            context,
            "Smart Launcher style snap pages, frameless rail, blur, and one-handed gestures.",
            UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
        subtitle.setLineSpacing(0f, 1.2f);
        LayoutParams subtitleParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        subtitleParams.topMargin = UiFactory.dp(context, 4f);
        subtitle.setLayoutParams(subtitleParams);
        addView(subtitle);

        addView(makeCaption(context, "LAYOUT PRESET"));
        addView(buildPresetChipRow(context));
        addView(buildSwitchRow(context, "Widget Page",
            "Swipe right from Home to a dedicated widget page",
            prefs.getShowWidgetPage(), checked -> {
                prefs.setShowWidgetPage(checked);
                notifyChanged();
            }));
        addView(buildSwitchRow(context, "Alarm Line",
            "Show next alarm from AlarmManager (zero polling)",
            prefs.getShowAlarmLine(), checked -> {
                prefs.setShowAlarmLine(checked);
                notifyChanged();
            }));
        addView(buildSwitchRow(context, "Ultra Immersive",
            "Hide system bars with transient swipe reveal",
            prefs.getUltraImmersive(), checked -> {
                prefs.setUltraImmersive(checked);
                notifyChanged();
            }));

        addView(makeCaption(context, "WALLPAPER BLUR"));
        blurLabel = UiFactory.text(
            context, buildBlurLabel(currentBlurPx()),
            UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
        addView(blurLabel);
        blurSeekBar = new SeekBar(context);
        blurSeekBar.setMax(MAX_BLUR_PX);
        blurSeekBar.setProgress(currentBlurPx());
        UiFactory.tintSeekBar(blurSeekBar, UiFactory.COLOR_TEXT);
        LayoutParams blurParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        blurParams.topMargin = UiFactory.dp(context, 4f);
        blurSeekBar.setLayoutParams(blurParams);
        blurSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (syncing) {
                    return;
                }
                blurLabel.setText(buildBlurLabel(progress));
                if (fromUser) {
                    int percent = Math.round(progress * 100f / (float) MAX_BLUR_PX);
                    prefs.setBlurPercent(percent);
                    notifyChanged();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        addView(blurSeekBar);

        addView(makeCaption(context, "HOME SCRIM"));
        scrimLabel = UiFactory.text(
            context, buildScrimLabel(prefs.getHomeScrimPercent()),
            UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
        addView(scrimLabel);
        scrimSeekBar = new SeekBar(context);
        scrimSeekBar.setMax(MAX_SCRIM_PERCENT);
        scrimSeekBar.setProgress(prefs.getHomeScrimPercent());
        UiFactory.tintSeekBar(scrimSeekBar, UiFactory.COLOR_TEXT);
        LayoutParams scrimParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        scrimParams.topMargin = UiFactory.dp(context, 4f);
        scrimSeekBar.setLayoutParams(scrimParams);
        scrimSeekBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                if (syncing) {
                    return;
                }
                int clamped = Math.max(0, Math.min(MAX_SCRIM_PERCENT, progress));
                scrimLabel.setText(buildScrimLabel(clamped));
                if (fromUser) {
                    prefs.setHomeScrimPercent(clamped);
                    notifyChanged();
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        addView(scrimSeekBar);

        addView(makeCaption(context, "SWIPE DOWN ACTION"));
        addView(buildActionChipRow(context, swipeChips,
            () -> prefs.getSwipeDownAction(), action -> {
                prefs.setSwipeDownAction(action);
                notifyChanged();
            }));
        addView(makeCaption(context, "DOUBLE-TAP EMPTY ACTION"));
        addView(buildActionChipRow(context, doubleTapChips,
            () -> prefs.getDoubleTapEmptyAction(), action -> {
                prefs.setDoubleTapEmptyAction(action);
                notifyChanged();
            }));

        addView(makeCaption(context, "HIDDEN APPS PIN"));
        pinStatus = UiFactory.text(
            context, buildPinStatus(false), UiFactory.COLOR_TEXT_SECONDARY, 12f, true);
        addView(pinStatus);

        setPinButton = UiFactory.primaryButton(context, "Set PIN");
        addButtonWithGap(setPinButton);
        setPinButton.setOnClickListener(view -> openSetPinDialog());

        changePinButton = UiFactory.secondaryButton(context, "Change PIN");
        addButtonWithGap(changePinButton);
        changePinButton.setOnClickListener(view -> {
            if (released) {
                return;
            }
            if (!prefs.isPinSet()) {
                Toast.makeText(getContext(), "No PIN set", Toast.LENGTH_SHORT).show();
                return;
            }
            openChangePinDialog();
        });

        clearPinButton = UiFactory.secondaryButton(context, "Clear PIN");
        addButtonWithGap(clearPinButton);
        clearPinButton.setOnClickListener(view -> {
            if (released) {
                return;
            }
            if (!prefs.isPinSet()) {
                Toast.makeText(getContext(), "No PIN set", Toast.LENGTH_SHORT).show();
                return;
            }
            Activity activity = getActivity();
            if (activity == null) {
                return;
            }
            dismissActiveDialog();
            Dialog dialog = PinLockDialog.showClearPinDialog(
                activity, prefs, new PinLockDialog.OnPinResultListener() {
                    @Override
                    public void onSuccess() {
                        refreshPinUi();
                    }
                });
            trackDialog(dialog);
        });

        updateChipSelections();
        refreshPinUi();
    }

    private void addButtonWithGap(Button button) {
        LayoutParams params = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        params.topMargin = UiFactory.dp(getContext(), CONTROL_GAP_DP);
        button.setLayoutParams(params);
        addView(button);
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

    private HorizontalScrollView buildPresetChipRow(Context context) {
        HomeLayoutMath.HomeLayoutPreset[] presets = HomeLayoutMath.HomeLayoutPreset.values();
        return buildChipRow(context, presets.length, i -> presets[i].label, presetChips, i -> {
            if (released) {
                return;
            }
            HomeLayoutMath.HomeLayoutPreset preset = presets[i];
            if (preset == prefs.getHomeLayoutPreset()) {
                return;
            }
            prefs.setHomeLayoutPreset(preset);
            updateChipSelections();
            notifyChanged();
        });
    }

    private HorizontalScrollView buildActionChipRow(Context context, List<TextView> chips,
            java.util.function.Supplier<String> currentAction,
            ActionApplied actionApplied) {
        return buildChipRow(context, ACTION_IDS.length, i -> ACTION_LABELS[i], chips, i -> {
            String action = ACTION_IDS[i];
            if (released || action.equals(currentAction.get())) {
                return;
            }
            actionApplied.apply(action);
            updateChipSelections();
        });
    }

    private interface ActionApplied {
        void apply(String action);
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
        scrollParams.topMargin = UiFactory.dp(context, CONTROL_GAP_DP);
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
        HomeLayoutMath.HomeLayoutPreset[] presets = HomeLayoutMath.HomeLayoutPreset.values();
        HomeLayoutMath.HomeLayoutPreset currentPreset = prefs.getHomeLayoutPreset();
        for (int i = 0; i < presetChips.size(); i++) {
            UiFactory.styleChip(presetChips.get(i),
                i < presets.length && presets[i] == currentPreset);
        }
        String swipeAction = prefs.getSwipeDownAction();
        for (int i = 0; i < swipeChips.size(); i++) {
            UiFactory.styleChip(swipeChips.get(i),
                i < ACTION_IDS.length && ACTION_IDS[i].equals(swipeAction));
        }
        String doubleTapAction = prefs.getDoubleTapEmptyAction();
        for (int i = 0; i < doubleTapChips.size(); i++) {
            UiFactory.styleChip(doubleTapChips.get(i),
                i < ACTION_IDS.length && ACTION_IDS[i].equals(doubleTapAction));
        }
    }

    private View buildSwitchRow(Context context, String title, String hint,
            boolean initial, BoolAction onChange) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBaselineAligned(false);
        row.setMinimumHeight(UiFactory.dp(context, ROW_MIN_HEIGHT_DP));
        LayoutParams params = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        params.topMargin = UiFactory.dp(context, CONTROL_GAP_DP);
        row.setLayoutParams(params);

        LinearLayout textColumn = new LinearLayout(context);
        textColumn.setOrientation(VERTICAL);
        textColumn.setLayoutParams(new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        textColumn.addView(UiFactory.text(context, title, UiFactory.COLOR_TEXT, 14f, false));
        TextView hintView = UiFactory.text(
            context, hint, UiFactory.COLOR_TEXT_SECONDARY, 11f, false);
        hintView.setLineSpacing(0f, 1.2f);
        textColumn.addView(hintView);
        row.addView(textColumn);

        Switch toggle = new Switch(context);
        UiFactory.tintSwitch(toggle, UiFactory.COLOR_TEXT);
        toggle.setChecked(initial);
        toggle.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (syncing || released) {
                return;
            }
            onChange.run(isChecked);
        });
        row.addView(toggle);
        return row;
    }

    private int currentBlurPx() {
        return Math.round(HomeLayoutMath.clampBlurRadius(prefs.getBlurPercent()));
    }

    private void openSetPinDialog() {
        if (released) {
            return;
        }
        if (prefs.isPinSet()) {
            openChangePinDialog();
            return;
        }
        Activity activity = getActivity();
        if (activity == null) {
            return;
        }
        dismissActiveDialog();
        Dialog dialog = PinLockDialog.showSetPinDialog(
            activity, prefs, new PinLockDialog.OnPinResultListener() {
                @Override
                public void onSuccess() {
                    refreshPinUi();
                }
            });
        trackDialog(dialog);
    }

    private void openChangePinDialog() {
        if (released) {
            return;
        }
        Activity activity = getActivity();
        if (activity == null) {
            return;
        }
        dismissActiveDialog();
        Dialog dialog = PinLockDialog.showChangePinDialog(
            activity, prefs, new PinLockDialog.OnPinResultListener() {
                @Override
                public void onSuccess() {
                    refreshPinUi();
                }
            });
        trackDialog(dialog);
    }

    private void trackDialog(Dialog dialog) {
        dismissActiveDialog();
        activeDialog = dialog;
    }

    private void dismissActiveDialog() {
        if (activeDialog != null && activeDialog.isShowing()) {
            activeDialog.dismiss();
        }
        activeDialog = null;
    }

    private void refreshPinUi() {
        if (released) {
            return;
        }
        boolean set = prefs.isPinSet();
        pinStatus.setText(buildPinStatus(set));
        setPinButton.setEnabled(!set);
        setPinButton.setAlpha(set ? 0.35f : 1f);
        changePinButton.setEnabled(set);
        clearPinButton.setEnabled(set);
        changePinButton.setAlpha(set ? 1f : 0.35f);
        clearPinButton.setAlpha(set ? 1f : 0.35f);
    }

    private Activity getActivity() {
        return getContext() instanceof Activity ? (Activity) getContext() : null;
    }

    private void notifyChanged() {
        if (!released && listener != null) {
            listener.onLayoutConfigChanged();
        }
    }

    private static String buildBlurLabel(int px) {
        int clamped = Math.max(0, Math.min(MAX_BLUR_PX, px));
        return "Blur: " + clamped + " px";
    }

    private static String buildScrimLabel(int percent) {
        return "Home scrim: " + percent + "%";
    }

    private static String buildPinStatus(boolean set) {
        return set ? "Hidden Apps PIN: Set" : "Hidden Apps PIN: Not set";
    }

    /** Re-syncs lightweight state (PIN status and selections) after returning to Studio. */
    public void refreshFromPreferences() {
        if (released || prefs == null) {
            return;
        }
        refreshPinUi();
        updateChipSelections();
    }

    /** Dismisses dialogs and detaches listener; called from Activity.onDestroy(). */
    public void release() {
        released = true;
        dismissActiveDialog();
        listener = null;
    }
}
