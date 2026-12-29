package com.monoui.app.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.os.Build;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.monoui.app.core.OemProfile;

/**
 * On-device permission onboarding. The primary flow grants WRITE_SECURE_SETTINGS
 * through Shizuku with ordinary on-screen permission prompts; a manual ADB command
 * remains available in a collapsed advanced fallback.
 */
public final class OnboardingView extends ScrollView {

    public static final String ADB_COMMAND =
        "adb shell pm grant com.monoui.app android.permission.WRITE_SECURE_SETTINGS";

    private static final String STATUS_CHECKING = "Checking Shizuku status...";
    private static final String STATUS_NOT_INSTALLED = "Shizuku is not installed.";
    private static final String STATUS_NOT_RUNNING =
        "Shizuku is installed, but the service is not running.";
    private static final String STATUS_RUNNING =
        "Shizuku is running. Tap Grant via Shizuku below.";
    private static final String STATUS_READY =
        "Shizuku is running and MonoUI is authorized.";

    private static final String BUTTON_INSTALL = "Install Shizuku";
    private static final String BUTTON_OPEN = "Open Shizuku";
    private static final String BUTTON_ADVANCED_SHOW = "Advanced: ADB fallback";
    private static final String BUTTON_ADVANCED_HIDE = "Hide advanced ADB fallback";

    public interface Listener {
        void onOpenShizuku();

        void onGrantViaShizuku();

        void onVerifyPermission();
    }

    private static final float PAGE_PADDING_DP = 20f;
    private static final float PAGE_TOP_DP = 24f;
    private static final float PAGE_BOTTOM_DP = 24f;
    private static final float CARD_PADDING_DP = 16f;
    private static final float GAP_TIGHT_DP = 4f;
    private static final float GAP_SMALL_DP = 8f;
    private static final float GAP_MEDIUM_DP = 12f;
    private static final float GAP_LARGE_DP = 16f;
    private static final float GAP_SECTION_DP = 20f;

    private final TextView shizukuStatus;
    private final Button shizukuSetupButton;
    private final LinearLayout adbPanel;
    private final Button advancedToggle;
    private final LinearLayout contentColumn;

    public OnboardingView(Context context) {
        this(context, null);
    }

    public OnboardingView(Context context, Listener listener) {
        super(context);
        setBackgroundColor(UiFactory.COLOR_BG);
        setFillViewport(true);
        setClipToPadding(false);

        LinearLayout host = new LinearLayout(context);
        host.setOrientation(LinearLayout.VERTICAL);
        host.setGravity(Gravity.CENTER_HORIZONTAL);
        addView(host, new FrameLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        contentColumn = new LinearLayout(context);
        contentColumn.setOrientation(LinearLayout.VERTICAL);
        contentColumn.setPadding(
            UiFactory.dp(context, PAGE_PADDING_DP),
            UiFactory.dp(context, PAGE_TOP_DP),
            UiFactory.dp(context, PAGE_PADDING_DP),
            UiFactory.dp(context, PAGE_BOTTOM_DP));
        host.addView(contentColumn, new LinearLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        LinearLayout content = contentColumn;

        TextView title = UiFactory.text(context, "MonoUI", UiFactory.COLOR_TEXT, 32f, true);
        title.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        content.addView(title);

        TextView subtitle = UiFactory.text(
            context, "Enable system theme access", UiFactory.COLOR_TEXT, 18f, true);
        LayoutParams subtitleParams = new LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        subtitleParams.topMargin = UiFactory.dp(context, GAP_TIGHT_DP);
        subtitle.setLayoutParams(subtitleParams);
        content.addView(subtitle);

        TextView explanation = UiFactory.text(
            context,
            "MonoUI needs permission to write SystemUI theme settings. Grant it on-device "
                + "with Shizuku - no computer or terminal needed.",
            UiFactory.COLOR_TEXT_SECONDARY, 14f, false);
        explanation.setLineSpacing(0f, 1.25f);
        LayoutParams explanationParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        explanationParams.topMargin = UiFactory.dp(context, GAP_MEDIUM_DP);
        explanation.setLayoutParams(explanationParams);
        content.addView(explanation);

        // Step 1 card: get Shizuku installed and running.
        LinearLayout stepOneCard = new LinearLayout(context);
        stepOneCard.setOrientation(LinearLayout.VERTICAL);
        stepOneCard.setBackground(UiFactory.surfaceCard(context));
        stepOneCard.setPadding(
            UiFactory.dp(context, CARD_PADDING_DP),
            UiFactory.dp(context, CARD_PADDING_DP),
            UiFactory.dp(context, CARD_PADDING_DP),
            UiFactory.dp(context, CARD_PADDING_DP));
        LayoutParams stepOneParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        stepOneParams.topMargin = UiFactory.dp(context, GAP_SECTION_DP);
        stepOneCard.setLayoutParams(stepOneParams);
        stepOneCard.addView(UiFactory.sectionLabel(context, "STEP 1 - SHIZUKU"));

        shizukuStatus = UiFactory.text(
            context, STATUS_CHECKING, UiFactory.COLOR_TEXT, 14f, true);
        shizukuStatus.setLineSpacing(0f, 1.2f);
        LayoutParams statusParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        statusParams.topMargin = UiFactory.dp(context, GAP_SMALL_DP);
        shizukuStatus.setLayoutParams(statusParams);
        stepOneCard.addView(shizukuStatus);

        TextView shizukuHint = UiFactory.text(
            context,
            "Shizuku runs a one-time on-device service through Wireless debugging. "
                + "Install and open Shizuku, start the service, then return here.",
            UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
        shizukuHint.setLineSpacing(0f, 1.2f);
        LayoutParams hintParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        hintParams.topMargin = UiFactory.dp(context, GAP_SMALL_DP);
        shizukuHint.setLayoutParams(hintParams);
        stepOneCard.addView(shizukuHint);

        OemProfile.OemFamily oemFamily = OemProfile.detect(Build.MANUFACTURER, Build.BRAND);
        String oemTip = OemProfile.getShizukuSetupTip(oemFamily);
        if (oemTip != null) {
            TextView tipView = UiFactory.infoPill(context, oemTip);
            LayoutParams tipParams = new LayoutParams(
                LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
            tipParams.topMargin = UiFactory.dp(context, GAP_SMALL_DP);
            tipView.setLayoutParams(tipParams);
            stepOneCard.addView(tipView);
        }

        shizukuSetupButton = UiFactory.secondaryButton(context, BUTTON_INSTALL);
        LayoutParams setupParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        setupParams.topMargin = UiFactory.dp(context, GAP_MEDIUM_DP);
        shizukuSetupButton.setLayoutParams(setupParams);
        shizukuSetupButton.setOnClickListener(view -> {
            if (listener != null) {
                listener.onOpenShizuku();
            }
        });
        stepOneCard.addView(shizukuSetupButton);
        content.addView(stepOneCard);

        // Step 2 card: one-tap permission grant through Shizuku.
        LinearLayout stepTwoCard = new LinearLayout(context);
        stepTwoCard.setOrientation(LinearLayout.VERTICAL);
        stepTwoCard.setBackground(UiFactory.surfaceCard(context));
        stepTwoCard.setPadding(
            UiFactory.dp(context, CARD_PADDING_DP),
            UiFactory.dp(context, CARD_PADDING_DP),
            UiFactory.dp(context, CARD_PADDING_DP),
            UiFactory.dp(context, CARD_PADDING_DP));
        LayoutParams stepTwoParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        stepTwoParams.topMargin = UiFactory.dp(context, GAP_MEDIUM_DP);
        stepTwoCard.setLayoutParams(stepTwoParams);
        stepTwoCard.addView(UiFactory.sectionLabel(context, "STEP 2 - GRANT ACCESS"));

        Button grantButton = UiFactory.primaryButton(context, "Grant via Shizuku");
        LayoutParams grantParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        grantParams.topMargin = UiFactory.dp(context, GAP_MEDIUM_DP);
        grantButton.setLayoutParams(grantParams);
        grantButton.setOnClickListener(view -> {
            if (listener != null) {
                listener.onGrantViaShizuku();
            }
        });
        stepTwoCard.addView(grantButton);

        TextView grantHint = UiFactory.text(
            context,
            "MonoUI asks Shizuku for access and grants itself WRITE_SECURE_SETTINGS once. "
                + "Shizuku is not needed afterward.",
            UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
        grantHint.setLineSpacing(0f, 1.2f);
        LayoutParams grantHintParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        grantHintParams.topMargin = UiFactory.dp(context, GAP_SMALL_DP);
        grantHint.setLayoutParams(grantHintParams);
        stepTwoCard.addView(grantHint);
        content.addView(stepTwoCard);

        // Collapsed advanced fallback: manual ADB command for devices without Shizuku.
        advancedToggle = UiFactory.secondaryButton(context, BUTTON_ADVANCED_SHOW);
        LayoutParams toggleParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        toggleParams.topMargin = UiFactory.dp(context, GAP_SECTION_DP);
        advancedToggle.setLayoutParams(toggleParams);
        content.addView(advancedToggle);

        adbPanel = new LinearLayout(context);
        adbPanel.setOrientation(LinearLayout.VERTICAL);
        adbPanel.setVisibility(GONE);
        LayoutParams panelParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        panelParams.topMargin = UiFactory.dp(context, GAP_MEDIUM_DP);
        adbPanel.setLayoutParams(panelParams);

        LinearLayout commandCard = new LinearLayout(context);
        commandCard.setOrientation(LinearLayout.VERTICAL);
        commandCard.setBackground(UiFactory.surfaceCard(context));
        commandCard.setPadding(
            UiFactory.dp(context, CARD_PADDING_DP),
            UiFactory.dp(context, CARD_PADDING_DP),
            UiFactory.dp(context, CARD_PADDING_DP),
            UiFactory.dp(context, CARD_PADDING_DP));
        commandCard.addView(UiFactory.sectionLabel(context, "ADB COMMAND"));

        TextView adbCommandView = new TextView(context);
        adbCommandView.setText(ADB_COMMAND);
        adbCommandView.setTextColor(UiFactory.COLOR_TEXT);
        adbCommandView.setTextSize(TypedValue.COMPLEX_UNIT_PX, UiFactory.sp(context, 13f));
        adbCommandView.setTypeface(Typeface.MONOSPACE);
        adbCommandView.setTextIsSelectable(true);
        adbCommandView.setHorizontallyScrolling(false);
        adbCommandView.setLineSpacing(0f, 1.25f);
        LayoutParams commandParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        commandParams.topMargin = UiFactory.dp(context, GAP_SMALL_DP);
        adbCommandView.setLayoutParams(commandParams);
        commandCard.addView(adbCommandView);
        adbPanel.addView(commandCard);

        Button copyButton = UiFactory.primaryButton(context, "Copy Command");
        LayoutParams copyParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        copyParams.topMargin = UiFactory.dp(context, GAP_MEDIUM_DP);
        copyButton.setLayoutParams(copyParams);
        copyButton.setOnClickListener(view -> copyCommand());
        adbPanel.addView(copyButton);

        Button verifyButton = UiFactory.secondaryButton(context, "Verify Permission");
        LayoutParams verifyParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        verifyParams.topMargin = UiFactory.dp(context, GAP_SMALL_DP);
        verifyButton.setLayoutParams(verifyParams);
        verifyButton.setOnClickListener(view -> {
            if (listener != null) {
                listener.onVerifyPermission();
            }
        });
        adbPanel.addView(verifyButton);
        content.addView(adbPanel);

        TextView footnote = UiFactory.text(
            context,
            "After the grant completes, MonoUI unlocks immediately. No internet permission "
                + "and no background service are used.",
            UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
        footnote.setLineSpacing(0f, 1.2f);
        footnote.setGravity(Gravity.START);
        LayoutParams footnoteParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        footnoteParams.topMargin = UiFactory.dp(context, GAP_LARGE_DP);
        footnote.setLayoutParams(footnoteParams);
        content.addView(footnote);

        advancedToggle.setOnClickListener(view -> toggleAdvancedPanel());
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        if (w <= 0 || contentColumn == null) {
            return;
        }
        int targetWidth = Math.min(w, UiFactory.dp(getContext(), UiFactory.MAX_CONTENT_WIDTH_DP));
        LinearLayout.LayoutParams params =
            (LinearLayout.LayoutParams) contentColumn.getLayoutParams();
        if (params != null && params.width != targetWidth) {
            params.width = targetWidth;
            contentColumn.setLayoutParams(params);
        }
    }

    /**
     * Updates the on-screen Shizuku state after binder/permission changes and on resume.
     */
    public void updateShizukuState(boolean installed, boolean running, boolean authorized) {
        if (running && authorized) {
            shizukuStatus.setText(STATUS_READY);
        } else if (running) {
            shizukuStatus.setText(STATUS_RUNNING);
        } else if (installed) {
            shizukuStatus.setText(STATUS_NOT_RUNNING);
        } else {
            shizukuStatus.setText(STATUS_NOT_INSTALLED);
        }
        shizukuSetupButton.setText(running || installed ? BUTTON_OPEN : BUTTON_INSTALL);
    }

    private void toggleAdvancedPanel() {
        boolean show = adbPanel.getVisibility() != VISIBLE;
        adbPanel.setVisibility(show ? VISIBLE : GONE);
        advancedToggle.setText(show ? BUTTON_ADVANCED_HIDE : BUTTON_ADVANCED_SHOW);
    }

    private void copyCommand() {
        ClipboardManager clipboard =
            (ClipboardManager) getContext().getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("MonoUI ADB command", ADB_COMMAND));
            Toast.makeText(getContext(), "ADB command copied", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(getContext(), "Clipboard unavailable", Toast.LENGTH_SHORT).show();
        }
    }
}
