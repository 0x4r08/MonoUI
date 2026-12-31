package com.monoui.app.ui;

import android.app.Activity;
import android.app.Dialog;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.monoui.app.core.MonoPreferences;
import com.monoui.app.core.PinCrypto;

import java.util.Locale;

/**
 * Pure AMOLED hidden-apps PIN dialogs (set, verify, change, clear). PINs are
 * validated against {@link PinCrypto}, hashed with salted iterated SHA-256, and
 * never stored, logged, or returned in plaintext. Failure lockout state persists
 * in {@link MonoPreferences}.
 */
public final class PinLockDialog {

    public interface OnPinResultListener {
        void onSuccess();

        default void onCancel() {
        }
    }

    public interface OnVerifiedListener {
        void onVerified();

        default void onCancel() {
        }
    }

    private static final int MAX_PIN_LENGTH = 8;
    private static final float CARD_PADDING_DP = 18f;
    private static final float FIELD_GAP_DP = 10f;
    private static final float BUTTON_GAP_DP = 8f;

    private PinLockDialog() {
    }

    public static Dialog showSetPinDialog(Activity activity, MonoPreferences prefs,
            OnPinResultListener listener) {
        if (prefs != null && prefs.isPinSet()) {
            // Never overwrite an existing PIN without verifying the current one first.
            return showChangePinDialog(activity, prefs, listener);
        }
        LinearLayout card = buildCard(activity, "Set Hidden Apps PIN",
            "Choose a 4-8 digit PIN");
        TextView error = buildError(activity);
        EditText first = buildPinField(activity, "PIN");
        EditText confirm = buildPinField(activity, "Confirm PIN");
        card.addView(error);
        addField(card, first, FIELD_GAP_DP);
        addField(card, confirm, FIELD_GAP_DP);
        LinearLayout buttons = buildButtonRow(activity);
        Button cancel = UiFactory.secondaryButton(activity, "Cancel");
        Button submit = UiFactory.primaryButton(activity, "Set PIN");
        addButton(buttons, cancel, true);
        addButton(buttons, submit, false);
        card.addView(buttons);

        Dialog dialog = UiFactory.createAmoledDialog(activity, card);
        dialog.setCanceledOnTouchOutside(true);
        final boolean[] cancelNotified = {false};
        installDismissCleanup(activity, dialog, cancelNotified,
            () -> {
                if (isActivityAlive(activity)) {
                    notifyCancel(listener);
                }
            }, first, confirm);
        cancel.setOnClickListener(view -> {
            if (!cancelNotified[0]) {
                cancelNotified[0] = true;
                if (isActivityAlive(activity)) {
                    notifyCancel(listener);
                }
            }
            dialog.dismiss();
        });
        submit.setOnClickListener(view -> {
            String pin = readText(first);
            String repeat = readText(confirm);
            if (!PinCrypto.isValidPin(pin)) {
                error.setText(pinLengthMessage());
                return;
            }
            if (!pin.equals(repeat)) {
                error.setText(pinMismatchMessage());
                return;
            }
            try {
                String hash = PinCrypto.hashPin(pin);
                prefs.setPinHash(hash);
                prefs.setPinFailCount(0);
                prefs.setPinLockoutUntilMs(0L);
            } catch (IllegalArgumentException e) {
                error.setText(pinLengthMessage());
                return;
            }
            cancelNotified[0] = true;
            clearFieldsAndFocus(activity, first, confirm);
            dialog.dismiss();
            notifySuccess(listener, activity);
        });
        dialog.show();
        return dialog;
    }

    public static Dialog showVerifyPinDialog(Activity activity, MonoPreferences prefs,
            OnVerifiedListener listener) {
        LinearLayout card = buildCard(activity, "Hidden Apps", "Enter your PIN to continue");
        TextView error = buildError(activity);
        EditText field = buildPinField(activity, "PIN");
        card.addView(error);
        addField(card, field, FIELD_GAP_DP);
        LinearLayout buttons = buildButtonRow(activity);
        Button cancel = UiFactory.secondaryButton(activity, "Cancel");
        Button verify = UiFactory.primaryButton(activity, "Verify");
        addButton(buttons, cancel, true);
        addButton(buttons, verify, false);
        card.addView(buttons);

        PinCrypto.LockoutState state = loadLockoutState(prefs);
        Dialog dialog = UiFactory.createAmoledDialog(activity, card);
        dialog.setCanceledOnTouchOutside(true);
        final boolean[] cancelNotified = {false};
        installDismissCleanup(activity, dialog, cancelNotified,
            () -> {
                if (isActivityAlive(activity)) {
                    notifyCancel(listener);
                }
            }, field);
        if (state.isLockedOut(System.currentTimeMillis())) {
            error.setText(lockoutMessage(state.remainingLockoutMs(System.currentTimeMillis())));
        }
        cancel.setOnClickListener(view -> {
            if (!cancelNotified[0]) {
                cancelNotified[0] = true;
                if (isActivityAlive(activity)) {
                    notifyCancel(listener);
                }
            }
            dialog.dismiss();
        });
        verify.setOnClickListener(view -> {
            long now = System.currentTimeMillis();
            if (state.isLockedOut(now)) {
                error.setText(lockoutMessage(state.remainingLockoutMs(now)));
                return;
            }
            String pin = readText(field);
            if (pin.isEmpty()) {
                error.setText(enterPinMessage());
                return;
            }
            if (PinCrypto.verifyPin(pin, prefs.getPinHash())) {
                cancelNotified[0] = true;
                state.recordSuccess();
                persistLockoutState(prefs, state);
                clearFieldsAndFocus(activity, field);
                dialog.dismiss();
                if (isActivityAlive(activity) && listener != null) {
                    listener.onVerified();
                }
                return;
            }
            state.recordFailure(now);
            persistLockoutState(prefs, state);
            error.setText(failureMessage(state, now));
            clearFields(field);
        });
        dialog.show();
        return dialog;
    }

    public static Dialog showChangePinDialog(Activity activity, MonoPreferences prefs,
            OnPinResultListener listener) {
        LinearLayout card = buildCard(activity, "Change Hidden Apps PIN",
            "Verify current PIN, then choose a new 4-8 digit PIN");
        TextView error = buildError(activity);
        EditText current = buildPinField(activity, "Current PIN");
        EditText next = buildPinField(activity, "New PIN");
        EditText confirm = buildPinField(activity, "Confirm new PIN");
        card.addView(error);
        addField(card, current, FIELD_GAP_DP);
        addField(card, next, FIELD_GAP_DP);
        addField(card, confirm, FIELD_GAP_DP);
        LinearLayout buttons = buildButtonRow(activity);
        Button cancel = UiFactory.secondaryButton(activity, "Cancel");
        Button submit = UiFactory.primaryButton(activity, "Save");
        addButton(buttons, cancel, true);
        addButton(buttons, submit, false);
        card.addView(buttons);

        PinCrypto.LockoutState state = loadLockoutState(prefs);
        Dialog dialog = UiFactory.createAmoledDialog(activity, card);
        dialog.setCanceledOnTouchOutside(true);
        final boolean[] cancelNotified = {false};
        installDismissCleanup(activity, dialog, cancelNotified,
            () -> {
                if (isActivityAlive(activity)) {
                    notifyCancel(listener);
                }
            }, current, next, confirm);
        if (state.isLockedOut(System.currentTimeMillis())) {
            error.setText(lockoutMessage(state.remainingLockoutMs(System.currentTimeMillis())));
        }
        cancel.setOnClickListener(view -> {
            if (!cancelNotified[0]) {
                cancelNotified[0] = true;
                if (isActivityAlive(activity)) {
                    notifyCancel(listener);
                }
            }
            dialog.dismiss();
        });
        submit.setOnClickListener(view -> {
            long now = System.currentTimeMillis();
            if (state.isLockedOut(now)) {
                error.setText(lockoutMessage(state.remainingLockoutMs(now)));
                return;
            }
            String currentPin = readText(current);
            String newPin = readText(next);
            String repeat = readText(confirm);
            if (currentPin.isEmpty()) {
                error.setText(enterCurrentPinMessage());
                return;
            }
            if (!PinCrypto.verifyPin(currentPin, prefs.getPinHash())) {
                state.recordFailure(now);
                persistLockoutState(prefs, state);
                error.setText(failureMessage(state, now));
                clearFields(current);
                return;
            }
            if (!PinCrypto.isValidPin(newPin)) {
                error.setText(pinLengthMessage());
                return;
            }
            if (!newPin.equals(repeat)) {
                error.setText(pinMismatchMessage());
                return;
            }
            try {
                prefs.setPinHash(PinCrypto.hashPin(newPin));
            } catch (IllegalArgumentException e) {
                error.setText(pinLengthMessage());
                return;
            }
            cancelNotified[0] = true;
            state.recordSuccess();
            persistLockoutState(prefs, state);
            clearFieldsAndFocus(activity, current, next, confirm);
            dialog.dismiss();
            notifySuccess(listener, activity);
        });
        dialog.show();
        return dialog;
    }

    public static Dialog showClearPinDialog(Activity activity, MonoPreferences prefs,
            OnPinResultListener listener) {
        LinearLayout card = buildCard(activity, "Clear Hidden Apps PIN",
            "Verify your current PIN to remove it");
        TextView error = buildError(activity);
        EditText field = buildPinField(activity, "Current PIN");
        card.addView(error);
        addField(card, field, FIELD_GAP_DP);
        LinearLayout buttons = buildButtonRow(activity);
        Button cancel = UiFactory.secondaryButton(activity, "Cancel");
        Button clear = UiFactory.primaryButton(activity, "Clear PIN");
        addButton(buttons, cancel, true);
        addButton(buttons, clear, false);
        card.addView(buttons);

        PinCrypto.LockoutState state = loadLockoutState(prefs);
        Dialog dialog = UiFactory.createAmoledDialog(activity, card);
        dialog.setCanceledOnTouchOutside(true);
        final boolean[] cancelNotified = {false};
        installDismissCleanup(activity, dialog, cancelNotified,
            () -> {
                if (isActivityAlive(activity)) {
                    notifyCancel(listener);
                }
            }, field);
        if (state.isLockedOut(System.currentTimeMillis())) {
            error.setText(lockoutMessage(state.remainingLockoutMs(System.currentTimeMillis())));
        }
        cancel.setOnClickListener(view -> {
            if (!cancelNotified[0]) {
                cancelNotified[0] = true;
                if (isActivityAlive(activity)) {
                    notifyCancel(listener);
                }
            }
            dialog.dismiss();
        });
        clear.setOnClickListener(view -> {
            long now = System.currentTimeMillis();
            if (state.isLockedOut(now)) {
                error.setText(lockoutMessage(state.remainingLockoutMs(now)));
                return;
            }
            String pin = readText(field);
            if (pin.isEmpty()) {
                error.setText(enterPinMessage());
                return;
            }
            if (!PinCrypto.verifyPin(pin, prefs.getPinHash())) {
                state.recordFailure(now);
                persistLockoutState(prefs, state);
                error.setText(failureMessage(state, now));
                clearFields(field);
                return;
            }
            cancelNotified[0] = true;
            state.recordSuccess();
            prefs.setPinHash("");
            persistLockoutState(prefs, state);
            clearFieldsAndFocus(activity, field);
            dialog.dismiss();
            notifySuccess(listener, activity);
        });
        dialog.show();
        return dialog;
    }

    private static LinearLayout buildCard(Activity activity, String title, String subtitle) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(UiFactory.amoledCard(activity));
        int pad = UiFactory.dp(activity, CARD_PADDING_DP);
        card.setPadding(pad, pad, pad, pad);
        TextView titleView = UiFactory.text(activity, title, UiFactory.COLOR_TEXT, 17f, true);
        card.addView(titleView);
        TextView subtitleView = UiFactory.text(
            activity, subtitle, UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
        subtitleView.setLineSpacing(0f, 1.2f);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        subParams.topMargin = UiFactory.dp(activity, 4f);
        subtitleView.setLayoutParams(subParams);
        card.addView(subtitleView);
        return card;
    }

    private static TextView buildError(Activity activity) {
        TextView error = UiFactory.text(activity, "", UiFactory.COLOR_ERROR, 12f, true);
        error.setLineSpacing(0f, 1.2f);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = UiFactory.dp(activity, 8f);
        error.setLayoutParams(params);
        return error;
    }

    private static EditText buildPinField(Activity activity, String hint) {
        EditText field = new EditText(activity);
        field.setHint(hint);
        field.setHintTextColor(UiFactory.COLOR_TEXT_SECONDARY);
        field.setTextColor(UiFactory.COLOR_TEXT);
        field.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, UiFactory.sp(activity, 16f));
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_NUMBER
            | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        field.setFilters(new InputFilter[] {new InputFilter.LengthFilter(MAX_PIN_LENGTH)});
        field.setImeOptions(EditorInfo.IME_ACTION_DONE);
        field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        field.setMinHeight(UiFactory.dp(activity, UiFactory.TOUCH_TARGET_DP));
        field.setMinimumHeight(UiFactory.dp(activity, UiFactory.TOUCH_TARGET_DP));
        field.setPadding(
            UiFactory.dp(activity, 12f), UiFactory.dp(activity, 12f),
            UiFactory.dp(activity, 12f), UiFactory.dp(activity, 12f));
        field.setBackground(UiFactory.roundedStroke(
            activity, 0xFF141414, UiFactory.COLOR_AMOLED_BORDER, 1f, 12f));
        field.setGravity(Gravity.CENTER_VERTICAL);
        return field;
    }

    private static void addField(LinearLayout card, EditText field, float topMarginDp) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = UiFactory.dp(card.getContext(), topMarginDp);
        field.setLayoutParams(params);
        card.addView(field);
    }

    private static LinearLayout buildButtonRow(Activity activity) {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBaselineAligned(false);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = UiFactory.dp(activity, 14f);
        row.setLayoutParams(params);
        return row;
    }

    private static void addButton(LinearLayout row, Button button, boolean leading) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        if (leading) {
            params.setMarginEnd(UiFactory.dp(row.getContext(), BUTTON_GAP_DP));
        }
        button.setLayoutParams(params);
        row.addView(button);
    }

    private static PinCrypto.LockoutState loadLockoutState(MonoPreferences prefs) {
        PinCrypto.LockoutState state = new PinCrypto.LockoutState();
        state.failures = prefs.getPinFailCount();
        state.lockoutUntilMs = prefs.getPinLockoutUntilMs();
        return state;
    }

    private static void persistLockoutState(MonoPreferences prefs, PinCrypto.LockoutState state) {
        prefs.setPinFailCount(state.failures);
        prefs.setPinLockoutUntilMs(state.lockoutUntilMs);
    }

    private static String pinLengthMessage() {
        return "PIN must be 4-8 digits";
    }

    private static String pinMismatchMessage() {
        return "PINs do not match";
    }

    private static String enterPinMessage() {
        return "Enter PIN";
    }

    private static String enterCurrentPinMessage() {
        return "Enter current PIN";
    }

    private static String failureMessage(PinCrypto.LockoutState state, long now) {
        if (state.isLockedOut(now)) {
            return "Wrong PIN\n" + lockoutMessage(state.remainingLockoutMs(now));
        }
        return "Wrong PIN";
    }

    private static String lockoutMessage(long remainingMs) {
        long seconds = Math.max(1L, (remainingMs + 999L) / 1000L);
        return String.format(
            Locale.ROOT, "Too many attempts. Try again in %ds.", seconds);
    }

    private static String readText(EditText field) {
        CharSequence value = field.getText();
        return value != null ? value.toString().trim() : "";
    }

    private static void clearFields(EditText... fields) {
        if (fields == null) {
            return;
        }
        for (EditText field : fields) {
            if (field != null) {
                field.setText("");
            }
        }
    }

    private static void clearFieldsAndFocus(Activity activity, EditText... fields) {
        InputMethodManager imm = activity != null
            ? activity.getSystemService(InputMethodManager.class) : null;
        View tokenView = activity != null ? activity.getCurrentFocus() : null;
        if (tokenView == null && fields != null) {
            for (EditText field : fields) {
                if (field != null) {
                    tokenView = field;
                    break;
                }
            }
        }
        if (fields != null) {
            for (EditText field : fields) {
                if (field != null) {
                    field.setText("");
                    field.clearFocus();
                }
            }
        }
        if (imm != null && tokenView != null && tokenView.getWindowToken() != null) {
            try {
                imm.hideSoftInputFromWindow(tokenView.getWindowToken(), 0);
            } catch (RuntimeException ignored) {
                // Window already detached; fields are still cleared.
            }
        }
    }

    private static void installDismissCleanup(Activity activity, Dialog dialog,
            boolean[] cancelNotified, Runnable cancelAction, EditText... fields) {
        dialog.setOnDismissListener(d -> {
            clearFieldsAndFocus(activity, fields);
            if (!cancelNotified[0]) {
                cancelNotified[0] = true;
                if (cancelAction != null) {
                    cancelAction.run();
                }
            }
        });
    }

    private static boolean isActivityAlive(Activity activity) {
        return activity != null && !activity.isFinishing() && !activity.isDestroyed();
    }

    private static void notifySuccess(OnPinResultListener listener, Activity activity) {
        if (listener != null && isActivityAlive(activity)) {
            listener.onSuccess();
        }
    }

    private static void notifyCancel(OnPinResultListener listener) {
        if (listener != null) {
            listener.onCancel();
        }
    }

    private static void notifyCancel(OnVerifiedListener listener) {
        if (listener != null) {
            listener.onCancel();
        }
    }
}
