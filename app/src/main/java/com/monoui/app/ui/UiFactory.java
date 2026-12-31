package com.monoui.app.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;

/**
 * Factory for MonoUI's programmatic AMOLED UI primitives. All layout dimensions
 * are expressed in dp/sp and converted through {@link #dp(Context, float)} /
 * {@link #sp(Context, float)}; no raw pixel literals are used by callers.
 * No static Context or View references are retained.
 */
public final class UiFactory {

    public static final int COLOR_BG = 0xFF000000;
    public static final int COLOR_SURFACE = 0xFF111111;
    public static final int COLOR_BORDER = 0xFF262626;
    public static final int COLOR_TEXT = 0xFFFFFFFF;
    public static final int COLOR_TEXT_SECONDARY = 0xFFA0A0A0;
    public static final int COLOR_INACTIVE_TILE = 0xFF1C1C1E;
    public static final int COLOR_ERROR = 0xFFFF5A5F;
    public static final int COLOR_TRACK_UNCHECKED = 0xFF2E2E2E;
    public static final int COLOR_THUMB_UNCHECKED = 0xFF8A8A8A;
    public static final int COLOR_PROGRESS_BG = 0xFF333333;

    public static final float MAX_CONTENT_WIDTH_DP = 600f;
    public static final float TOUCH_TARGET_DP = 48f;

    public static final int COLOR_AMOLED_CARD = 0xFF0D0D0D;
    public static final int COLOR_AMOLED_BORDER = 0xFF2A2A2A;
    private static final float CARD_RADIUS_DP = 16f;
    private static final float CARD_STROKE_DP = 1f;
    private static final float BUTTON_RADIUS_DP = 12f;
    private static final int RIPPLE_COLOR = 0x33000000;

    private UiFactory() {
    }

    /**
     * Caps a scrollable content column at 600dp on tablets/foldables and centers it.
     */
    public static int cappedContentWidth(Context context, int availableWidthPx) {
        if (availableWidthPx <= 0) {
            return 0;
        }
        return Math.min(availableWidthPx, dp(context, MAX_CONTENT_WIDTH_DP));
    }

    public static int dp(Context context, float value) {
        return Math.round(TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, value, context.getResources().getDisplayMetrics()));
    }

    public static int sp(Context context, float value) {
        return Math.round(TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP, value, context.getResources().getDisplayMetrics()));
    }

    public static GradientDrawable surfaceCard(Context context) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(COLOR_SURFACE);
        drawable.setCornerRadius(dp(context, CARD_RADIUS_DP));
        drawable.setStroke(dp(context, CARD_STROKE_DP), COLOR_BORDER);
        return drawable;
    }

    public static GradientDrawable roundedFill(Context context, int color, float radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(context, radiusDp));
        return drawable;
    }

    public static GradientDrawable roundedStroke(Context context, int fillColor, int strokeColor,
            float strokeWidthDp, float radiusDp) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(fillColor);
        drawable.setCornerRadius(dp(context, radiusDp));
        drawable.setStroke(dp(context, strokeWidthDp), strokeColor);
        return drawable;
    }

    public static Button primaryButton(Context context, String text) {
        Button button = baseButton(context, text, COLOR_BG);
        GradientDrawable fill = roundedFill(context, COLOR_TEXT, BUTTON_RADIUS_DP);
        button.setBackground(new RippleDrawable(
            ColorStateList.valueOf(RIPPLE_COLOR), fill, null));
        return button;
    }

    public static Button secondaryButton(Context context, String text) {
        Button button = baseButton(context, text, COLOR_TEXT);
        GradientDrawable fill = roundedStroke(
            context, COLOR_SURFACE, COLOR_BORDER, CARD_STROKE_DP, BUTTON_RADIUS_DP);
        button.setBackground(new RippleDrawable(
            ColorStateList.valueOf(0x33FFFFFF), fill, null));
        return button;
    }

    private static Button baseButton(Context context, String text, int textColor) {
        Button button = new Button(context);
        button.setText(text);
        button.setTextColor(textColor);
        button.setTextSize(TypedValue.COMPLEX_UNIT_PX, sp(context, 14f));
        button.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        button.setAllCaps(false);
        button.setGravity(Gravity.CENTER);
        button.setMinimumHeight(dp(context, TOUCH_TARGET_DP));
        button.setMinimumWidth(dp(context, TOUCH_TARGET_DP));
        button.setPadding(dp(context, 12f), dp(context, 12f), dp(context, 12f), dp(context, 12f));
        button.setStateListAnimator(null);
        return button;
    }

    public static TextView sectionLabel(Context context, String text) {
        TextView label = new TextView(context);
        label.setText(text);
        label.setTextColor(COLOR_TEXT_SECONDARY);
        label.setTextSize(TypedValue.COMPLEX_UNIT_PX, sp(context, 12f));
        label.setLetterSpacing(0.08f);
        label.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        label.setAllCaps(true);
        return label;
    }

    public static TextView text(Context context, String value, int color, float sizeSp, boolean medium) {
        TextView view = new TextView(context);
        view.setText(value);
        view.setTextColor(color);
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, sp(context, sizeSp));
        if (medium) {
            view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        }
        return view;
    }

    public static TextView chip(Context context, String text) {
        TextView chip = new TextView(context);
        chip.setText(text);
        chip.setGravity(Gravity.CENTER);
        chip.setMinimumHeight(dp(context, TOUCH_TARGET_DP));
        chip.setMinimumWidth(dp(context, TOUCH_TARGET_DP));
        chip.setPadding(dp(context, 16f), dp(context, 10f), dp(context, 16f), dp(context, 10f));
        chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        chip.setTextSize(TypedValue.COMPLEX_UNIT_PX, sp(context, 13f));
        return chip;
    }

    public static void styleChip(TextView chip, boolean selected) {
        Context context = chip.getContext();
        if (selected) {
            chip.setBackground(roundedFill(context, COLOR_TEXT, BUTTON_RADIUS_DP));
            chip.setTextColor(COLOR_BG);
        } else {
            chip.setBackground(roundedStroke(
                context, COLOR_SURFACE, COLOR_BORDER, CARD_STROKE_DP, BUTTON_RADIUS_DP));
            chip.setTextColor(COLOR_TEXT_SECONDARY);
        }
    }

    /**
     * Compact subtle inline info pill used for OEM/API tier compatibility hints.
     */
    public static TextView infoPill(Context context, String text) {
        TextView pill = text(context, text, COLOR_TEXT_SECONDARY, 12f, false);
        pill.setLineSpacing(0f, 1.2f);
        pill.setPadding(
            dp(context, 12f), dp(context, 10f), dp(context, 12f), dp(context, 10f));
        pill.setBackground(roundedStroke(context, COLOR_BG, COLOR_BORDER, CARD_STROKE_DP, 10f));
        return pill;
    }

    public static void tintSwitch(Switch switchView, int accent) {
        int alphaAccent = (accent & 0x00FFFFFF) | (0x66 << 24);
        int[][] thumbStates = new int[][] {
            new int[] { -android.R.attr.state_enabled },
            new int[] { android.R.attr.state_checked },
            new int[] {}
        };
        int[] thumbColors = new int[] { COLOR_THUMB_UNCHECKED, accent, COLOR_THUMB_UNCHECKED };
        switchView.setThumbTintList(new ColorStateList(thumbStates, thumbColors));

        int[][] trackStates = new int[][] {
            new int[] { -android.R.attr.state_enabled },
            new int[] { android.R.attr.state_checked },
            new int[] {}
        };
        int[] trackColors = new int[] { COLOR_TRACK_UNCHECKED, alphaAccent, COLOR_TRACK_UNCHECKED };
        switchView.setTrackTintList(new ColorStateList(trackStates, trackColors));

        switchView.setMinimumHeight(dp(switchView.getContext(), TOUCH_TARGET_DP));
        switchView.setMinimumWidth(dp(switchView.getContext(), TOUCH_TARGET_DP));
    }

    public static void tintSeekBar(SeekBar seekBar, int accent) {
        seekBar.setProgressTintList(ColorStateList.valueOf(accent));
        seekBar.setThumbTintList(ColorStateList.valueOf(accent));
        seekBar.setProgressBackgroundTintList(ColorStateList.valueOf(COLOR_PROGRESS_BG));
        seekBar.setMinimumHeight(dp(seekBar.getContext(), TOUCH_TARGET_DP));
    }

    /**
     * Additive vertical AMOLED card container with consistent padding and border.
     */
    public static LinearLayout card(Context context) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(surfaceCard(context));
        int padding = dp(context, 16f);
        card.setPadding(padding, padding, padding, padding);
        return card;
    }

    /**
     * Additive subtle rounded action pill with a guaranteed 48dp touch target.
     */
    public static TextView actionPill(Context context, String label) {
        TextView pill = chip(context, label);
        pill.setGravity(Gravity.CENTER);
        pill.setMinimumHeight(dp(context, TOUCH_TARGET_DP));
        pill.setMinimumWidth(dp(context, TOUCH_TARGET_DP));
        pill.setPadding(dp(context, 14f), dp(context, 8f), dp(context, 14f), dp(context, 8f));
        pill.setBackground(roundedStroke(
            context, 0xCC111111, 0xFF3A3A3A, CARD_STROKE_DP, 20f));
        pill.setTextColor(COLOR_TEXT);
        pill.setClickable(true);
        pill.setFocusable(true);
        return pill;
    }

    /** AMOLED dialog card surface (#0D0D0D, 1dp #2A2A2A border, 20dp radius). */
    public static GradientDrawable amoledCard(Context context) {
        return roundedStroke(context, COLOR_AMOLED_CARD, COLOR_AMOLED_BORDER, 1f, 20f);
    }

    /** Full-width clickable list row with a guaranteed 48dp touch target. */
    public static TextView listRow(Context context, String label) {
        TextView row = text(context, label, COLOR_TEXT, 14f, false);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinHeight(dp(context, TOUCH_TARGET_DP));
        row.setMinimumHeight(dp(context, TOUCH_TARGET_DP));
        row.setPadding(
            dp(context, 12f), dp(context, 12f), dp(context, 12f), dp(context, 12f));
        row.setBackground(roundedStroke(
            context, 0xFF141414, COLOR_AMOLED_BORDER, 1f, 12f));
        row.setClickable(true);
        row.setFocusable(true);
        return row;
    }

    /**
     * Wraps dialog content in an AMOLED-safe, width-capped transparent-window shell.
     * The caller owns the returned Dialog and must dismiss it on lifecycle cleanup.
     */
    public static Dialog createAmoledDialog(Activity activity, View content) {
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        FrameLayout shell = new FrameLayout(activity);
        int pad = dp(activity, 16f);
        shell.setPadding(pad, pad, pad, pad);
        int screenWidth = activity.getResources().getDisplayMetrics().widthPixels;
        int available = Math.max(0, screenWidth - pad * 2);
        int targetWidth = Math.min(available, dp(activity, 520f));
        FrameLayout.LayoutParams contentParams = new FrameLayout.LayoutParams(
            targetWidth > 0 ? targetWidth : FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER);
        shell.addView(content, contentParams);
        dialog.setContentView(shell);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams attrs = window.getAttributes();
            attrs.width = WindowManager.LayoutParams.MATCH_PARENT;
            attrs.height = WindowManager.LayoutParams.WRAP_CONTENT;
            attrs.gravity = Gravity.CENTER;
            window.setAttributes(attrs);
        }
        return dialog;
    }
}
