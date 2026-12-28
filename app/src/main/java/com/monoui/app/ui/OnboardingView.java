package com.monoui.app.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * First-run permission onboarding. Explains the one-time ADB grant of
 * WRITE_SECURE_SETTINGS, offers a copyable monospace command, and asks the
 * Activity to re-verify the live permission state.
 */
public final class OnboardingView extends ScrollView {

    public static final String ADB_COMMAND =
        "adb shell pm grant com.monoui.app android.permission.WRITE_SECURE_SETTINGS";

    public interface OnVerifyPermissionListener {
        void onVerifyPermission();
    }

    private static final float PAGE_PADDING_DP = 20f;
    private static final float PAGE_TOP_DP = 24f;
    private static final float PAGE_BOTTOM_DP = 24f;
    private static final float CARD_PADDING_DP = 16f;
    private static final float GAP_TIGHT_DP = 4f;
    private static final float GAP_SMALL_DP = 10f;
    private static final float GAP_MEDIUM_DP = 12f;
    private static final float GAP_LARGE_DP = 16f;
    private static final float GAP_SECTION_DP = 24f;

    public OnboardingView(Context context) {
        this(context, null);
    }

    public OnboardingView(Context context, OnVerifyPermissionListener listener) {
        super(context);
        setBackgroundColor(UiFactory.COLOR_BG);
        setFillViewport(true);
        setClipToPadding(false);

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(
            UiFactory.dp(context, PAGE_PADDING_DP),
            UiFactory.dp(context, PAGE_TOP_DP),
            UiFactory.dp(context, PAGE_PADDING_DP),
            UiFactory.dp(context, PAGE_BOTTOM_DP));
        addView(content, new FrameLayout.LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

        TextView title = UiFactory.text(context, "MonoUI", UiFactory.COLOR_TEXT, 32f, true);
        title.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        content.addView(title);

        TextView subtitle = UiFactory.text(
            context, "System theme access", UiFactory.COLOR_TEXT, 18f, true);
        LayoutParams subtitleParams = new LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        subtitleParams.topMargin = UiFactory.dp(context, GAP_TIGHT_DP);
        subtitle.setLayoutParams(subtitleParams);
        content.addView(subtitle);

        TextView explanation = UiFactory.text(
            context,
            "MonoUI needs one secure-settings permission to paint SystemUI. Grant it once "
                + "from a computer with ADB. No root, no internet, and nothing leaves your phone.",
            UiFactory.COLOR_TEXT_SECONDARY, 14f, false);
        explanation.setLineSpacing(0f, 1.25f);
        LayoutParams explanationParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        explanationParams.topMargin = UiFactory.dp(context, GAP_MEDIUM_DP);
        explanation.setLayoutParams(explanationParams);
        content.addView(explanation);

        // Monospace, selectable ADB command card.
        LinearLayout commandCard = new LinearLayout(context);
        commandCard.setOrientation(LinearLayout.VERTICAL);
        commandCard.setBackground(UiFactory.surfaceCard(context));
        commandCard.setPadding(
            UiFactory.dp(context, CARD_PADDING_DP),
            UiFactory.dp(context, CARD_PADDING_DP),
            UiFactory.dp(context, CARD_PADDING_DP),
            UiFactory.dp(context, CARD_PADDING_DP));
        LayoutParams cardParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        cardParams.topMargin = UiFactory.dp(context, GAP_SECTION_DP);
        commandCard.setLayoutParams(cardParams);

        commandCard.addView(UiFactory.sectionLabel(context, "ADB command"));

        TextView command = new TextView(context);
        command.setText(ADB_COMMAND);
        command.setTextColor(UiFactory.COLOR_TEXT);
        command.setTextSize(TypedValue.COMPLEX_UNIT_PX, UiFactory.sp(context, 13f));
        command.setTypeface(Typeface.MONOSPACE);
        command.setTextIsSelectable(true);
        command.setHorizontallyScrolling(false);
        command.setLineSpacing(0f, 1.25f);
        LayoutParams commandParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        commandParams.topMargin = UiFactory.dp(context, GAP_SMALL_DP);
        command.setLayoutParams(commandParams);
        commandCard.addView(command);
        content.addView(commandCard);

        Button copyButton = UiFactory.primaryButton(context, "Copy Command");
        LayoutParams copyParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        copyParams.topMargin = UiFactory.dp(context, GAP_LARGE_DP);
        copyButton.setLayoutParams(copyParams);
        copyButton.setOnClickListener(view -> copyCommand());
        content.addView(copyButton);

        Button verifyButton = UiFactory.secondaryButton(context, "Verify Permission");
        LayoutParams verifyParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        verifyParams.topMargin = UiFactory.dp(context, GAP_MEDIUM_DP);
        verifyButton.setLayoutParams(verifyParams);
        verifyButton.setOnClickListener(view -> {
            if (listener != null) {
                listener.onVerifyPermission();
            }
        });
        content.addView(verifyButton);

        TextView footnote = UiFactory.text(
            context,
            "Run the command, then tap Verify Permission. MonoUI unlocks immediately.",
            UiFactory.COLOR_TEXT_SECONDARY, 13f, false);
        footnote.setLineSpacing(0f, 1.2f);
        footnote.setGravity(Gravity.START);
        LayoutParams footnoteParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        footnoteParams.topMargin = UiFactory.dp(context, GAP_LARGE_DP);
        footnote.setLayoutParams(footnoteParams);
        content.addView(footnote);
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
