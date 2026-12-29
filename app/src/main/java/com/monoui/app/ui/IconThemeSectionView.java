package com.monoui.app.ui;

import android.content.Context;
import android.os.Build;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.monoui.app.core.ApiCapabilities;
import com.monoui.app.core.IconThemeEngine;

/**
 * API- and OEM-aware B&W Icons controller card. API 31-32 explains the unsupported
 * state and points to Hardware Grayscale; API 33+ offers the Shizuku best-effort
 * toggle and the 1-tap OEM-aware Open Icon Style fallback shortcut.
 */
public final class IconThemeSectionView extends LinearLayout {

    public interface Listener {
        void onToggleThemedIconsRequested();

        void onOpenIconStyleRequested();
    }

    private static final float CARD_PADDING_DP = 16f;
    private static final float TITLE_GAP_DP = 4f;
    private static final float ROW_TOP_DP = 8f;
    private static final float BUTTON_TOP_DP = 12f;
    private static final float BUTTON_GAP_DP = 8f;
    private static final float STATUS_TOP_DP = 8f;
    private static final float DISABLED_ALPHA = 0.35f;

    private static final String LEGACY_NOTE =
        "Themed icons require Android 13+. Use Hardware Grayscale above to turn all icons B&W.";
    private static final String AUTO_NOTE =
        "Android 16+/17 auto-themes even third-party icons once enabled; mono assets give "
            + "the crispest result.";
    private static final String OPT_IN_NOTE =
        "Themed icons are opt-in; Hardware Grayscale covers remaining non-adaptive icons.";
    private static final String ENABLE_LABEL = "Enable B&W Icons";
    private static final String DISABLE_LABEL = "Disable B&W Icons";

    private final Listener listener;
    private final Button toggleButton;
    private final Button openButton;
    private final TextView statusView;
    private boolean themedEnabled;
    private String statusMessage = "";
    private boolean busy;

    public IconThemeSectionView(Context context) {
        this(context, null);
    }

    public IconThemeSectionView(Context context, Listener listener) {
        super(context);
        this.listener = listener;
        setOrientation(VERTICAL);
        setBackground(UiFactory.surfaceCard(context));
        setPadding(
            UiFactory.dp(context, CARD_PADDING_DP),
            UiFactory.dp(context, CARD_PADDING_DP),
            UiFactory.dp(context, CARD_PADDING_DP),
            UiFactory.dp(context, CARD_PADDING_DP));

        addView(UiFactory.text(context, "B&W Icons", UiFactory.COLOR_TEXT, 15f, true));

        TextView subtitle = UiFactory.text(
            context,
            "Themed icons follow your B&W material palette.",
            UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
        subtitle.setLineSpacing(0f, 1.2f);
        LayoutParams subtitleParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        subtitleParams.topMargin = UiFactory.dp(context, TITLE_GAP_DP);
        subtitle.setLayoutParams(subtitleParams);
        addView(subtitle);

        String launcherLabel = IconThemeEngine.resolveLauncherLabel(context);
        TextView launcherView = UiFactory.text(
            context, "Launcher: " + launcherLabel, UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
        launcherView.setLineSpacing(0f, 1.2f);
        LayoutParams launcherParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        launcherParams.topMargin = UiFactory.dp(context, ROW_TOP_DP);
        launcherView.setLayoutParams(launcherParams);
        addView(launcherView);

        int sdkInt = Build.VERSION.SDK_INT;
        if (!ApiCapabilities.supportsThemedIcons(sdkInt)) {
            TextView legacyNote = UiFactory.infoPill(context, LEGACY_NOTE);
            LayoutParams noteParams = new LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            noteParams.topMargin = UiFactory.dp(context, ROW_TOP_DP);
            legacyNote.setLayoutParams(noteParams);
            addView(legacyNote);
            toggleButton = null;
            openButton = null;
            statusView = null;
            return;
        }

        String noteText = ApiCapabilities.supportsAutoForcedThemedIcons(sdkInt)
            ? AUTO_NOTE : OPT_IN_NOTE;
        TextView modeNote = UiFactory.text(
            context, noteText, UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
        modeNote.setLineSpacing(0f, 1.2f);
        LayoutParams noteParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        noteParams.topMargin = UiFactory.dp(context, ROW_TOP_DP);
        modeNote.setLayoutParams(noteParams);
        addView(modeNote);

        toggleButton = UiFactory.primaryButton(context, ENABLE_LABEL);
        LayoutParams toggleParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        toggleParams.topMargin = UiFactory.dp(context, BUTTON_TOP_DP);
        toggleButton.setLayoutParams(toggleParams);
        toggleButton.setOnClickListener(view -> {
            if (listener != null) {
                listener.onToggleThemedIconsRequested();
            }
        });
        addView(toggleButton);

        openButton = UiFactory.secondaryButton(context, "Open Icon Style");
        LayoutParams openParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        openParams.topMargin = UiFactory.dp(context, BUTTON_GAP_DP);
        openButton.setLayoutParams(openParams);
        openButton.setOnClickListener(view -> {
            if (listener != null) {
                listener.onOpenIconStyleRequested();
            }
        });
        addView(openButton);

        statusView = UiFactory.text(context, "", UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
        statusView.setLineSpacing(0f, 1.2f);
        LayoutParams statusParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        statusParams.topMargin = UiFactory.dp(context, STATUS_TOP_DP);
        statusView.setLayoutParams(statusParams);
        statusView.setVisibility(GONE);
        addView(statusView);
    }

    public boolean isThemedEnabled() {
        return themedEnabled;
    }

    public String getStatusMessage() {
        return statusMessage;
    }

    /**
     * Double-tap guard for the Shizuku toggle; disables the button while in flight.
     */
    public boolean tryBeginToggle() {
        if (toggleButton == null || busy) {
            return false;
        }
        busy = true;
        toggleButton.setEnabled(false);
        toggleButton.setAlpha(DISABLED_ALPHA);
        return true;
    }

    /**
     * Re-enables the toggle and updates the requested state plus status message.
     */
    public void finishToggle(boolean enabled, String message) {
        busy = false;
        themedEnabled = enabled;
        statusMessage = message == null ? "" : message;
        updateToggleVisuals();
    }

    /**
     * Restores persisted icon UI state without firing listener callbacks.
     */
    public void setState(boolean enabled, String message) {
        busy = false;
        themedEnabled = enabled;
        statusMessage = message == null ? "" : message;
        updateToggleVisuals();
    }

    private void updateToggleVisuals() {
        if (toggleButton == null || statusView == null) {
            return;
        }
        toggleButton.setText(themedEnabled ? DISABLE_LABEL : ENABLE_LABEL);
        toggleButton.setEnabled(true);
        toggleButton.setAlpha(1f);
        if (statusMessage.trim().isEmpty()) {
            statusView.setText("");
            statusView.setVisibility(GONE);
        } else {
            statusView.setText(statusMessage);
            statusView.setVisibility(VISIBLE);
        }
    }
}
