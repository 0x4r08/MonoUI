package com.monoui.app.ui;

import android.app.Activity;
import android.app.Dialog;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.View;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.monoui.app.core.AppCatalogFilter;
import com.monoui.app.core.LauncherConfigModels;
import com.monoui.app.core.MonoPreferences;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure AMOLED per-slot editor: change app, double-tap secondary app, popup
 * widget, folder create/edit/delete, clear slot, and open. Persists changes
 * through {@link MonoPreferences} and reports updates through its Listener.
 */
public final class SlotEditorDialog {

    public interface Listener {
        void onSlotUpdated(int slotId);

        void onRequestAddPopupWidget(int slotId);

        void onOpenSlot(int slotId);

        void onDeleteWidgetId(int appWidgetId);
    }

    private static final int SLOT_COUNT = 17;
    private static final float CARD_PADDING_DP = 16f;
    private static final float ROW_GAP_DP = 8f;
    private static final float BUTTON_GAP_DP = 8f;

    private final Activity activity;
    private final MonoPreferences prefs;
    private final int slotId;
    private final List<AppCatalogFilter.AppRecord> visibleApps;
    private Listener listener;
    private final Dialog mainDialog;
    private Dialog subDialog;
    private boolean dismissed;

    private SlotEditorDialog(Activity activity, MonoPreferences prefs, int slotId,
            List<AppCatalogFilter.AppRecord> visibleApps, Listener listener) {
        this.activity = activity;
        this.prefs = prefs;
        this.slotId = slotId;
        this.visibleApps = visibleApps != null ? new ArrayList<>(visibleApps) : new ArrayList<>();
        this.listener = listener;

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.addView(UiFactory.text(
            activity, "Edit slot", UiFactory.COLOR_TEXT, 17f, true));

        LauncherConfigModels.HomeSlot slot = currentSlot();
        String summary = describeSlot(slot);
        TextView info = UiFactory.text(
            activity, summary, UiFactory.COLOR_TEXT_SECONDARY, 13f, false);
        info.setLineSpacing(0f, 1.2f);
        LinearLayout.LayoutParams infoParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        infoParams.topMargin = UiFactory.dp(activity, 6f);
        info.setLayoutParams(infoParams);
        card.addView(info);

        if (slot.type == LauncherConfigModels.SlotType.APP
                || slot.type == LauncherConfigModels.SlotType.FOLDER) {
            addAction(card, "Open", () -> {
                Listener current = this.listener;
                dismiss();
                if (current != null) {
                    current.onOpenSlot(slotId);
                }
            });
        }
        addAction(card, "Change app", this::showChangeAppPicker);
        addAction(card, "Double-tap app", this::showDoubleTapAppPicker);
        addAction(card, "Popup widget", this::showPopupWidgetPicker);

        LauncherConfigModels.FolderData folder = folderForSlot(slot);
        if (slot.type == LauncherConfigModels.SlotType.FOLDER && folder != null) {
            TextView folderCaption = UiFactory.text(
                activity, "Folder: " + folder.name, UiFactory.COLOR_TEXT_SECONDARY, 12f, true);
            LinearLayout.LayoutParams capParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            capParams.topMargin = UiFactory.dp(activity, 12f);
            folderCaption.setLayoutParams(capParams);
            card.addView(folderCaption);
            addAction(card, "Edit folder apps", () -> showFolderEditor(folder));
            addAction(card, "Delete folder", () -> deleteFolder(folder));
        } else {
            addAction(card, "Create folder", this::showCreateFolderDialog);
        }
        addAction(card, "Clear slot", () -> updateSlot(new LauncherConfigModels.HomeSlot(
            slotId, LauncherConfigModels.SlotType.EMPTY, "", "", -1, "")));
        addAction(card, "Cancel", this::dismiss);

        mainDialog = UiFactory.createAmoledDialog(activity, wrapCard(card));
        mainDialog.setCanceledOnTouchOutside(true);
        mainDialog.setOnDismissListener(d -> cleanupMain());
    }

    public static SlotEditorDialog show(Activity activity, MonoPreferences prefs, int slotId,
            List<AppCatalogFilter.AppRecord> visibleApps, Listener listener) {
        SlotEditorDialog editor = new SlotEditorDialog(
            activity, prefs, slotId, visibleApps, listener);
        editor.mainDialog.show();
        return editor;
    }

    public boolean isShowing() {
        return !dismissed && mainDialog != null && mainDialog.isShowing();
    }

    public void dismiss() {
        if (subDialog != null && subDialog.isShowing()) {
            subDialog.dismiss();
        }
        subDialog = null;
        if (mainDialog != null && mainDialog.isShowing()) {
            mainDialog.dismiss();
        }
        cleanupMain();
    }

    private void cleanupMain() {
        if (subDialog != null && subDialog.isShowing()) {
            subDialog.dismiss();
        }
        subDialog = null;
        dismissed = true;
        listener = null;
    }

    private ScrollView wrapCard(LinearLayout card) {
        ScrollView scroll = new ScrollView(activity);
        scroll.setBackground(UiFactory.amoledCard(activity));
        int pad = UiFactory.dp(activity, CARD_PADDING_DP);
        scroll.setPadding(pad, pad, pad, pad);
        scroll.setFillViewport(false);
        scroll.addView(card, new ScrollView.LayoutParams(
            ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));
        return scroll;
    }

    private void addAction(LinearLayout card, String label, Runnable action) {
        Button button = UiFactory.secondaryButton(activity, label);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = UiFactory.dp(activity, ROW_GAP_DP);
        button.setLayoutParams(params);
        button.setOnClickListener(view -> action.run());
        card.addView(button);
    }

    private LauncherConfigModels.HomeSlot currentSlot() {
        for (LauncherConfigModels.HomeSlot slot : prefs.getHomeSlots()) {
            if (slot != null && slot.slotId == slotId) {
                return slot;
            }
        }
        return new LauncherConfigModels.HomeSlot(
            slotId, LauncherConfigModels.SlotType.EMPTY, "", "", -1, "");
    }

    private LauncherConfigModels.FolderData folderForSlot(LauncherConfigModels.HomeSlot slot) {
        if (slot == null || slot.folderId.isEmpty()) {
            return null;
        }
        for (LauncherConfigModels.FolderData folder : prefs.getFolders()) {
            if (folder != null && slot.folderId.equals(folder.folderId)) {
                return folder;
            }
        }
        return null;
    }

    private String describeSlot(LauncherConfigModels.HomeSlot slot) {
        if (slot.type == LauncherConfigModels.SlotType.APP) {
            AppCatalogFilter.AppRecord app = findApp(slot.primaryComponent);
            String label = app != null ? app.label : slot.primaryComponent;
            return "App: " + (label.isEmpty() ? "Unknown" : label);
        }
        if (slot.type == LauncherConfigModels.SlotType.FOLDER) {
            LauncherConfigModels.FolderData folder = folderForSlot(slot);
            return "Folder: " + (folder != null ? folder.name : "Folder");
        }
        return "Empty slot";
    }

    private AppCatalogFilter.AppRecord findApp(String componentKey) {
        if (componentKey == null || componentKey.isEmpty()) {
            return null;
        }
        for (AppCatalogFilter.AppRecord app : visibleApps) {
            if (componentKey.equals(app.componentKey)) {
                return app;
            }
        }
        return null;
    }

    private void updateSlot(LauncherConfigModels.HomeSlot updated) {
        LauncherConfigModels.HomeSlot previous = currentSlot();
        int oldWidgetId = previous.doubleTapWidgetId;
        if (oldWidgetId >= 0 && oldWidgetId != updated.doubleTapWidgetId
                && listener != null) {
            listener.onDeleteWidgetId(oldWidgetId);
        }
        persistSlot(updated);
        Listener current = listener;
        dismiss();
        if (current != null) {
            current.onSlotUpdated(slotId);
        }
    }

    private void persistSlot(LauncherConfigModels.HomeSlot updated) {
        Map<Integer, LauncherConfigModels.HomeSlot> byId = new LinkedHashMap<>();
        for (int i = 0; i < SLOT_COUNT; i++) {
            byId.put(i, new LauncherConfigModels.HomeSlot(
                i, LauncherConfigModels.SlotType.EMPTY, "", "", -1, ""));
        }
        for (LauncherConfigModels.HomeSlot slot : prefs.getHomeSlots()) {
            if (slot != null && slot.slotId >= 0 && slot.slotId < SLOT_COUNT) {
                byId.put(slot.slotId, slot);
            }
        }
        byId.put(slotId, updated);
        prefs.setHomeSlots(new ArrayList<>(byId.values()));
    }

    private void notifyFolderSlotUpdated() {
        Listener current = listener;
        dismiss();
        if (current != null) {
            current.onSlotUpdated(slotId);
        }
    }

    private void showChangeAppPicker() {
        LauncherConfigModels.HomeSlot slot = currentSlot();
        LinearLayout card = baseSubCard("Change app");
        if (visibleApps.isEmpty()) {
            addMessage(card, "No apps available");
        }
        for (AppCatalogFilter.AppRecord app : visibleApps) {
            addSubRow(card, app.label, () -> updateSlot(new LauncherConfigModels.HomeSlot(
                slotId, LauncherConfigModels.SlotType.APP, app.componentKey,
                slot.doubleTapComponent, slot.doubleTapWidgetId, "")));
        }
        showSubCard(card);
    }

    private void showDoubleTapAppPicker() {
        LauncherConfigModels.HomeSlot slot = currentSlot();
        LinearLayout card = baseSubCard("Double-tap app");
        addSubRow(card, "None", () -> updateSlot(new LauncherConfigModels.HomeSlot(
            slotId, slot.type, slot.primaryComponent, "", -1, slot.folderId)));
        for (AppCatalogFilter.AppRecord app : visibleApps) {
            addSubRow(card, app.label, () -> updateSlot(new LauncherConfigModels.HomeSlot(
                slotId, slot.type, slot.primaryComponent, app.componentKey, -1,
                slot.folderId)));
        }
        if (visibleApps.isEmpty()) {
            addMessage(card, "No apps available");
        }
        showSubCard(card);
    }

    private void showPopupWidgetPicker() {
        LauncherConfigModels.HomeSlot slot = currentSlot();
        LinearLayout card = baseSubCard("Popup widget");
        addSubRow(card, "None", () -> updateSlot(new LauncherConfigModels.HomeSlot(
            slotId, slot.type, slot.primaryComponent, slot.doubleTapComponent, -1,
            slot.folderId)));
        addSubRow(card, "Add widget...", () -> {
            Listener current = this.listener;
            dismiss();
            if (current != null) {
                current.onRequestAddPopupWidget(slotId);
            }
        });
        List<Integer> widgetIds = ownedWidgetIds();
        for (Integer widgetId : widgetIds) {
            final int id = widgetId;
            addSubRow(card, "Widget #" + id, () -> updateSlot(new LauncherConfigModels.HomeSlot(
                slotId, slot.type, slot.primaryComponent, slot.doubleTapComponent, id,
                slot.folderId)));
        }
        showSubCard(card);
    }

    private void showSubCard(LinearLayout card) {
        showSubDialog(UiFactory.createAmoledDialog(activity, wrapCard(card)));
    }

    private List<Integer> ownedWidgetIds() {
        Set<Integer> ids = new LinkedHashSet<>();
        int headerId = prefs.getHeaderWidgetId();
        if (headerId >= 0) {
            ids.add(headerId);
        }
        for (LauncherConfigModels.WidgetStackData stack : prefs.getWidgetStacks()) {
            if (stack != null) {
                ids.addAll(stack.appWidgetIds);
            }
        }
        return new ArrayList<>(ids);
    }

    private void showFolderEditor(LauncherConfigModels.FolderData folder) {
        LinearLayout card = baseSubCard("Edit folder apps");
        EditText nameField = buildTextField("Folder name", folder.name);
        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nameParams.topMargin = UiFactory.dp(activity, ROW_GAP_DP);
        nameField.setLayoutParams(nameParams);
        card.addView(nameField);

        List<CheckBox> checks = new ArrayList<>();
        Set<String> existingKeys = new LinkedHashSet<>(folder.componentKeys);
        for (AppCatalogFilter.AppRecord app : visibleApps) {
            CheckBox box = buildCheckBox(app.label, existingKeys.contains(app.componentKey));
            card.addView(box);
            checks.add(box);
        }
        if (visibleApps.isEmpty()) {
            addMessage(card, "No apps available");
        }
        LinearLayout buttons = buildButtonRow();
        Button cancel = UiFactory.secondaryButton(activity, "Cancel");
        Button save = UiFactory.primaryButton(activity, "Save");
        addRowButton(buttons, cancel, true);
        addRowButton(buttons, save, false);
        card.addView(buttons);

        Dialog dialog = UiFactory.createAmoledDialog(activity, wrapCard(card));
        dialog.setCanceledOnTouchOutside(true);
        cancel.setOnClickListener(view -> dialog.dismiss());
        save.setOnClickListener(view -> {
            CharSequence rawName = nameField.getText();
            String name = rawName != null ? rawName.toString().trim() : "";
            if (name.isEmpty()) {
                name = folder.name != null && !folder.name.trim().isEmpty()
                    ? folder.name.trim() : "Folder";
            }
            List<String> selectedKeys = new ArrayList<>();
            for (int i = 0; i < checks.size(); i++) {
                if (checks.get(i).isChecked()) {
                    selectedKeys.add(visibleApps.get(i).componentKey);
                }
            }
            saveFolder(new LauncherConfigModels.FolderData(
                folder.folderId, name, selectedKeys));
            dialog.dismiss();
            notifyFolderSlotUpdated();
        });
        showSubDialog(dialog);
    }

    private void saveFolder(LauncherConfigModels.FolderData updated) {
        List<LauncherConfigModels.FolderData> folders = new ArrayList<>();
        boolean replaced = false;
        for (LauncherConfigModels.FolderData existing : prefs.getFolders()) {
            if (existing == null) {
                continue;
            }
            if (existing.folderId.equals(updated.folderId)) {
                folders.add(updated);
                replaced = true;
            } else {
                folders.add(existing);
            }
        }
        if (!replaced) {
            folders.add(updated);
        }
        prefs.setFolders(folders);
    }

    private void deleteFolder(LauncherConfigModels.FolderData folder) {
        List<LauncherConfigModels.FolderData> folders = new ArrayList<>();
        for (LauncherConfigModels.FolderData existing : prefs.getFolders()) {
            if (existing != null && !existing.folderId.equals(folder.folderId)) {
                folders.add(existing);
            }
        }
        prefs.setFolders(folders);
        updateSlot(new LauncherConfigModels.HomeSlot(
            slotId, LauncherConfigModels.SlotType.EMPTY, "", "", -1, ""));
    }

    private void showCreateFolderDialog() {
        LauncherConfigModels.HomeSlot slot = currentSlot();
        LinearLayout card = baseSubCard("Create folder");
        EditText nameField = buildTextField("Folder name", "Folder");
        LinearLayout.LayoutParams nameParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nameParams.topMargin = UiFactory.dp(activity, ROW_GAP_DP);
        nameField.setLayoutParams(nameParams);
        card.addView(nameField);
        TextView error = UiFactory.text(activity, "", UiFactory.COLOR_ERROR, 12f, true);
        LinearLayout.LayoutParams errorParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        errorParams.topMargin = UiFactory.dp(activity, 6f);
        error.setLayoutParams(errorParams);
        card.addView(error);

        LinearLayout buttons = buildButtonRow();
        Button cancel = UiFactory.secondaryButton(activity, "Cancel");
        Button create = UiFactory.primaryButton(activity, "Create folder");
        addRowButton(buttons, cancel, true);
        addRowButton(buttons, create, false);
        card.addView(buttons);

        Dialog dialog = UiFactory.createAmoledDialog(activity, wrapCard(card));
        dialog.setCanceledOnTouchOutside(true);
        cancel.setOnClickListener(view -> dialog.dismiss());
        create.setOnClickListener(view -> {
            CharSequence rawName = nameField.getText();
            String name = rawName != null ? rawName.toString().trim() : "";
            if (name.isEmpty()) {
                error.setText(enterFolderNameMessage());
                return;
            }
            String folderId = generateFolderId();
            List<String> keys = new ArrayList<>();
            if (slot.type == LauncherConfigModels.SlotType.APP
                    && !slot.primaryComponent.isEmpty()) {
                keys.add(slot.primaryComponent);
            }
            saveFolder(new LauncherConfigModels.FolderData(folderId, name, keys));
            dialog.dismiss();
            updateSlot(new LauncherConfigModels.HomeSlot(
                slotId, LauncherConfigModels.SlotType.FOLDER, "",
                slot.doubleTapComponent, slot.doubleTapWidgetId, folderId));
        });
        showSubDialog(dialog);
    }

    private String generateFolderId() {
        Set<String> existing = new LinkedHashSet<>();
        for (LauncherConfigModels.FolderData folder : prefs.getFolders()) {
            if (folder != null) {
                existing.add(folder.folderId);
            }
        }
        long base = System.currentTimeMillis();
        String candidate = "folder_" + base;
        int suffix = 1;
        while (existing.contains(candidate)) {
            candidate = "folder_" + base + "_" + suffix;
            suffix++;
        }
        return candidate;
    }

    private static String enterFolderNameMessage() {
        return "Enter a folder name";
    }

    private LinearLayout baseSubCard(String title) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.addView(UiFactory.text(activity, title, UiFactory.COLOR_TEXT, 16f, true));
        return card;
    }

    private void addSubRow(LinearLayout card, String label, Runnable action) {
        TextView row = UiFactory.listRow(activity, label);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = UiFactory.dp(activity, 6f);
        row.setLayoutParams(params);
        row.setMaxLines(1);
        row.setEllipsize(TextUtils.TruncateAt.END);
        row.setOnClickListener(view -> {
            if (subDialog != null && subDialog.isShowing()) {
                subDialog.dismiss();
            }
            action.run();
        });
        card.addView(row);
    }

    private void addMessage(LinearLayout card, String message) {
        TextView msg = UiFactory.text(
            activity, message, UiFactory.COLOR_TEXT_SECONDARY, 13f, false);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = UiFactory.dp(activity, ROW_GAP_DP);
        msg.setLayoutParams(params);
        card.addView(msg);
    }

    private EditText buildTextField(String hint, String initial) {
        EditText field = new EditText(activity);
        field.setHint(hint);
        field.setHintTextColor(UiFactory.COLOR_TEXT_SECONDARY);
        field.setTextColor(UiFactory.COLOR_TEXT);
        field.setText(initial != null ? initial : "");
        field.setTextSize(TypedValue.COMPLEX_UNIT_PX, UiFactory.sp(activity, 15f));
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT);
        field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        field.setMinHeight(UiFactory.dp(activity, UiFactory.TOUCH_TARGET_DP));
        field.setMinimumHeight(UiFactory.dp(activity, UiFactory.TOUCH_TARGET_DP));
        field.setPadding(
            UiFactory.dp(activity, 12f), UiFactory.dp(activity, 10f),
            UiFactory.dp(activity, 12f), UiFactory.dp(activity, 10f));
        field.setBackground(UiFactory.roundedStroke(
            activity, 0xFF141414, UiFactory.COLOR_AMOLED_BORDER, 1f, 12f));
        return field;
    }

    private CheckBox buildCheckBox(String label, boolean checked) {
        CheckBox box = new CheckBox(activity);
        box.setText(label);
        box.setTextColor(UiFactory.COLOR_TEXT);
        box.setTextSize(TypedValue.COMPLEX_UNIT_PX, UiFactory.sp(activity, 14f));
        box.setChecked(checked);
        box.setButtonTintList(ColorStateList.valueOf(UiFactory.COLOR_TEXT));
        box.setMinimumHeight(UiFactory.dp(activity, UiFactory.TOUCH_TARGET_DP));
        box.setMinimumWidth(UiFactory.dp(activity, UiFactory.TOUCH_TARGET_DP));
        box.setPadding(
            UiFactory.dp(activity, 4f), UiFactory.dp(activity, 8f),
            UiFactory.dp(activity, 4f), UiFactory.dp(activity, 8f));
        box.setGravity(android.view.Gravity.CENTER_VERTICAL);
        return box;
    }

    private LinearLayout buildButtonRow() {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBaselineAligned(false);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = UiFactory.dp(activity, 12f);
        row.setLayoutParams(params);
        return row;
    }

    private void addRowButton(LinearLayout row, Button button, boolean leading) {
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        if (leading) {
            params.setMarginEnd(UiFactory.dp(activity, BUTTON_GAP_DP));
        }
        button.setLayoutParams(params);
        row.addView(button);
    }

    private void showSubDialog(Dialog dialog) {
        if (subDialog != null && subDialog.isShowing()) {
            subDialog.dismiss();
        }
        subDialog = dialog;
        dialog.setCanceledOnTouchOutside(true);
        dialog.setOnDismissListener(d -> {
            if (subDialog == d) {
                subDialog = null;
            }
        });
        dialog.show();
    }
}
