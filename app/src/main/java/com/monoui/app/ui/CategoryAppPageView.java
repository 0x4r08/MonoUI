package com.monoui.app.ui;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.monoui.app.core.AppCatalogFilter;
import com.monoui.app.core.AppCategorizer;
import com.monoui.app.core.IconGrayscaleRenderer;
import com.monoui.app.core.IconRenderMath;
import com.monoui.app.core.LauncherConfigModels;
import com.monoui.app.core.MonoPreferences;
import com.monoui.app.core.ShortcutPinHelper;
import com.monoui.app.core.SystemSettingsNavigator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Auto-categorized Smart Launcher 6 style app page: top search trigger, 4-column
 * frameless icon grid with ViewHolder reuse, and bottom category tabs including
 * six core categories, custom categories, All, and PIN-gated Hidden apps.
 */
public final class CategoryAppPageView extends LinearLayout {

    public interface Listener {
        void onOpenSearch();

        void onLaunchApp(AppCatalogFilter.AppRecord app);
    }

    private static final int GRID_COLUMNS = 4;
    private static final String TAB_ALL = "all";
    private static final String TAB_HIDDEN = "hidden";
    private static final float ROW_GAP_DP = 8f;
    private static final float TAB_GAP_DP = 6f;
    private static final float LABEL_TEXT_SP = 11f;
    private static final float TEXT_ONLY_SP = 13f;
    private static final float DIALOG_ROW_GAP_DP = 6f;
    private static final String[] STANDARD_IDS = {
        "communication", "internet", "games", "media", "utilities", "settings"
    };
    private static final String[] STANDARD_LABELS = {
        "Communication", "Internet", "Games", "Media", "Utilities", "Settings"
    };

    private final Listener listener;
    private final MonoPreferences prefs;
    private final GridView gridView;
    private final TextView emptyView;
    private final LinearLayout tabsRow;
    private final AppGridAdapter adapter;
    private final List<TextView> tabViews = new ArrayList<>();
    private final List<String> tabIds = new ArrayList<>();
    private final List<String> tabLabels = new ArrayList<>();

    private List<AppCatalogFilter.AppRecord> allApps = new ArrayList<>();
    private Map<String, String> overrides = new LinkedHashMap<>();
    private Set<String> hiddenKeys = new LinkedHashSet<>();
    private List<LauncherConfigModels.CustomCategoryData> customCategories = new ArrayList<>();
    private IconGrayscaleRenderer renderer;
    private IconRenderMath.IconVisualStyle iconStyle = IconRenderMath.IconVisualStyle.FRAMELESS_AUTO;
    private int iconPx;
    private int tintColor = 0xFFFFFFFF;
    private String selectedTabId = TAB_ALL;
    private boolean hiddenUnlocked;
    private Dialog activeDialog;

    public CategoryAppPageView(android.content.Context context) {
        this(context, new MonoPreferences(context), null);
    }

    public CategoryAppPageView(android.content.Context context, MonoPreferences prefs,
            Listener listener) {
        super(context);
        this.prefs = prefs;
        this.listener = listener;
        setOrientation(VERTICAL);
        setContentDescription("App Page");
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        int padH = UiFactory.dp(context, 10f);
        int padTop = UiFactory.dp(context, 10f);
        setPadding(padH, padTop, padH, UiFactory.dp(context, 6f));

        TextView searchTrigger = UiFactory.actionPill(context, "Search apps or calculate...");
        searchTrigger.setContentDescription("Search all apps");
        searchTrigger.setTextSize(
            TypedValue.COMPLEX_UNIT_PX, UiFactory.sp(context, 13f));
        searchTrigger.setLayoutParams(new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));
        searchTrigger.setOnClickListener(view -> {
            if (this.listener != null) {
                this.listener.onOpenSearch();
            }
        });
        addView(searchTrigger);

        FrameLayout listHost = new FrameLayout(context);
        LayoutParams listParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, 0, 1f);
        listParams.topMargin = UiFactory.dp(context, ROW_GAP_DP);
        listHost.setLayoutParams(listParams);

        gridView = new GridView(context);
        gridView.setNumColumns(GRID_COLUMNS);
        gridView.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        gridView.setVerticalSpacing(UiFactory.dp(context, 6f));
        gridView.setHorizontalSpacing(UiFactory.dp(context, 4f));
        gridView.setSelector(new ColorDrawable(Color.TRANSPARENT));
        gridView.setBackgroundColor(Color.TRANSPARENT);
        gridView.setVerticalScrollBarEnabled(false);
        gridView.setClipToPadding(false);
        adapter = new AppGridAdapter(context, tintColor);
        gridView.setAdapter(adapter);

        emptyView = UiFactory.text(
            context, "No apps in this category", UiFactory.COLOR_TEXT_SECONDARY, 14f, false);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setLayoutParams(new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        listHost.addView(gridView, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        listHost.addView(emptyView);
        gridView.setEmptyView(emptyView);
        addView(listHost);

        gridView.setOnItemClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= adapter.getCount()) {
                return;
            }
            if (listener != null) {
                listener.onLaunchApp(adapter.getItem(position));
            }
        });
        gridView.setOnItemLongClickListener((parent, view, position, id) -> {
            if (position >= 0 && position < adapter.getCount()) {
                showAppActionDialog(adapter.getItem(position));
            }
            return true;
        });

        HorizontalScrollView tabScroll = new HorizontalScrollView(context);
        tabScroll.setHorizontalScrollBarEnabled(false);
        LayoutParams tabScrollParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        tabScrollParams.topMargin = UiFactory.dp(context, ROW_GAP_DP);
        tabScroll.setLayoutParams(tabScrollParams);
        tabsRow = new LinearLayout(context);
        tabsRow.setOrientation(HORIZONTAL);
        tabsRow.setBaselineAligned(false);
        tabScroll.addView(tabsRow, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        addView(tabScroll);

        rebuildTabs();
        refresh();
    }

    public void setCatalog(List<AppCatalogFilter.AppRecord> apps) {
        allApps = apps != null ? new ArrayList<>(apps) : new ArrayList<>();
        refresh();
    }

    public void setCategoryState(Map<String, String> categoryOverrides,
            Set<String> hidden, List<LauncherConfigModels.CustomCategoryData> custom) {
        overrides = categoryOverrides != null
            ? new LinkedHashMap<>(categoryOverrides) : new LinkedHashMap<>();
        hiddenKeys = hidden != null ? new LinkedHashSet<>(hidden) : new LinkedHashSet<>();
        customCategories = custom != null ? new ArrayList<>(custom) : new ArrayList<>();
        if (TAB_HIDDEN.equals(selectedTabId) && !hiddenUnlocked) {
            selectedTabId = TAB_ALL;
        }
        rebuildTabs();
        refresh();
    }

    public void setRenderer(IconGrayscaleRenderer renderer,
            IconRenderMath.IconVisualStyle style, int iconPx) {
        this.renderer = renderer;
        iconStyle = style != null ? style : IconRenderMath.IconVisualStyle.FRAMELESS_AUTO;
        this.iconPx = iconPx;
        adapter.configure(renderer, iconStyle, iconPx);
        requestLayout();
        adapter.notifyDataSetChanged();
    }

    public void setTint(int color) {
        tintColor = color;
        adapter.setTint(color);
        adapter.notifyDataSetChanged();
    }

    public void reloadIcons() {
        adapter.invalidateBindToken();
        adapter.notifyDataSetChanged();
    }

    public void refresh() {
        List<AppCatalogFilter.AppRecord> display;
        if (TAB_ALL.equals(selectedTabId)) {
            display = AppCatalogFilter.sortAlphabetically(
                AppCategorizer.visibleApps(allApps, hiddenKeys));
        } else if (TAB_HIDDEN.equals(selectedTabId)) {
            if (hiddenUnlocked) {
                display = AppCatalogFilter.sortAlphabetically(
                    AppCategorizer.hiddenApps(allApps, hiddenKeys));
            } else {
                display = new ArrayList<>();
            }
        } else {
            Map<String, List<AppCatalogFilter.AppRecord>> grouped =
                AppCategorizer.groupByCategory(allApps, overrides, hiddenKeys, customCategories);
            List<AppCatalogFilter.AppRecord> bucket = grouped.get(selectedTabId);
            display = bucket != null ? bucket : new ArrayList<>();
        }
        adapter.setItems(display);
        updateTabStyles();
    }

    public boolean dismissActiveDialog() {
        boolean wasShowing = false;
        if (activeDialog != null) {
            wasShowing = activeDialog.isShowing();
            if (wasShowing) {
                activeDialog.dismiss();
            }
            activeDialog = null;
        }
        return wasShowing;
    }

    /** Re-locks PIN-hidden apps when leaving the App page or backgrounding Home. */
    public void lockHiddenTab() {
        hiddenUnlocked = false;
        selectedTabId = TAB_ALL;
        dismissActiveDialog();
        rebuildTabs();
        refresh();
    }

    public void clearBindings() {
        dismissActiveDialog();
        activeDialog = null;
        adapter.clearBindings();
    }

    private void rebuildTabs() {
        tabIds.clear();
        tabLabels.clear();
        tabViews.clear();
        tabsRow.removeAllViews();
        addTabSpec(TAB_ALL, "All");
        for (int i = 0; i < STANDARD_IDS.length; i++) {
            addTabSpec(STANDARD_IDS[i], STANDARD_LABELS[i]);
        }
        for (LauncherConfigModels.CustomCategoryData custom : customCategories) {
            if (custom == null) {
                continue;
            }
            String id = custom.id != null ? custom.id.trim() : "";
            if (id.isEmpty()) {
                continue;
            }
            String name = custom.name != null && !custom.name.trim().isEmpty()
                ? custom.name.trim() : id;
            if (!tabIds.contains(id)) {
                addTabSpec(id, name);
            }
        }
        addTabSpec(TAB_HIDDEN, "Hidden");
        boolean stillValid = tabIds.contains(selectedTabId);
        if (!stillValid) {
            selectedTabId = TAB_ALL;
        }
        updateTabStyles();
    }

    private void addTabSpec(String id, String label) {
        final String tabId = id;
        final String tabLabel = label;
        TextView chip = UiFactory.chip(getContext(), label);
        chip.setContentDescription("Category tab " + label);
        chip.setTextSize(TypedValue.COMPLEX_UNIT_PX, UiFactory.sp(getContext(), 12f));
        LayoutParams params = new LayoutParams(
            LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
        if (tabsRow.getChildCount() > 0) {
            params.setMarginStart(UiFactory.dp(getContext(), TAB_GAP_DP));
        }
        chip.setLayoutParams(params);
        chip.setOnClickListener(view -> onTabClicked(tabId));
        tabsRow.addView(chip);
        tabViews.add(chip);
        tabIds.add(id);
        tabLabels.add(label);
    }

    private void updateTabStyles() {
        for (int i = 0; i < tabViews.size(); i++) {
            UiFactory.styleChip(tabViews.get(i), tabIds.get(i).equals(selectedTabId));
        }
    }

    private void onTabClicked(String tabId) {
        if (TAB_HIDDEN.equals(tabId)) {
            requestHiddenTabAccess();
            return;
        }
        hiddenUnlocked = false;
        if (!tabId.equals(selectedTabId)) {
            selectedTabId = tabId;
            refresh();
        } else {
            updateTabStyles();
        }
    }

    private void requestHiddenTabAccess() {
        Activity activity = getActivity();
        if (activity == null || prefs == null) {
            return;
        }
        if (!prefs.isPinSet()) {
            dismissActiveDialog();
            Dialog dialog = PinLockDialog.showSetPinDialog(
                activity, prefs, new PinLockDialog.OnPinResultListener() {
                    @Override
                    public void onSuccess() {
                        hiddenUnlocked = true;
                        selectedTabId = TAB_HIDDEN;
                        refresh();
                    }
                });
            trackDialog(dialog);
            return;
        }
        if (hiddenUnlocked) {
            selectedTabId = TAB_HIDDEN;
            refresh();
            return;
        }
        dismissActiveDialog();
        Dialog dialog = PinLockDialog.showVerifyPinDialog(
            activity, prefs, new PinLockDialog.OnVerifiedListener() {
                @Override
                public void onVerified() {
                    hiddenUnlocked = true;
                    selectedTabId = TAB_HIDDEN;
                    refresh();
                }
            });
        trackDialog(dialog);
    }

    private void trackDialog(Dialog dialog) {
        dismissActiveDialog();
        activeDialog = dialog;
    }

    private Activity getActivity() {
        return getContext() instanceof Activity ? (Activity) getContext() : null;
    }

    private void showAppActionDialog(AppCatalogFilter.AppRecord app) {
        if (app == null) {
            return;
        }
        Activity activity = getActivity();
        if (activity == null) {
            return;
        }
        dismissActiveDialog();
        boolean hidden = AppCategorizer.isHiddenComponent(app.componentKey, hiddenKeys);
        LinearLayout card = UiFactory.card(getContext());
        card.setBackground(UiFactory.amoledCard(getContext()));
        TextView title = UiFactory.text(
            getContext(), app.label, UiFactory.COLOR_TEXT, 16f, true);
        title.setMaxLines(1);
        title.setEllipsize(TextUtils.TruncateAt.END);
        card.addView(title);

        addDialogRow(card, "Open", () -> {
            if (listener != null) {
                listener.onLaunchApp(app);
            }
        });
        addDialogRow(card, "Add to Home", () -> addAppToHome(app));
        addDialogRow(card, "Move to Category", () -> showCategoryPicker(app));
        addDialogRow(card, "Create Custom Category",
            () -> showCreateCustomCategoryDialog(app));
        addDialogRow(card, hidden ? "Unhide app" : "Hide app", () -> {
            if (hidden) {
                unhideApp(app);
            } else {
                requestHideApp(app);
            }
        });
        addDialogRow(card, "Create B&W Shortcut", () -> createShortcut(app));
        addDialogRow(card, "App Info", () -> openAppInfo(app));

        Dialog dialog = UiFactory.createAmoledDialog(activity, card);
        dialog.setCanceledOnTouchOutside(true);
        trackDialog(dialog);
        dialog.show();
    }

    private void addDialogRow(LinearLayout card, String label, Runnable action) {
        TextView row = UiFactory.listRow(getContext(), label);
        LayoutParams params = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        params.topMargin = UiFactory.dp(getContext(), DIALOG_ROW_GAP_DP);
        row.setLayoutParams(params);
        row.setOnClickListener(view -> {
            dismissActiveDialog();
            action.run();
        });
        card.addView(row);
    }

    private void addAppToHome(AppCatalogFilter.AppRecord app) {
        if (prefs == null) {
            return;
        }
        Map<Integer, LauncherConfigModels.HomeSlot> byId = new LinkedHashMap<>();
        for (int i = 0; i < 17; i++) {
            byId.put(i, new LauncherConfigModels.HomeSlot(
                i, LauncherConfigModels.SlotType.EMPTY, "", "", -1, ""));
        }
        for (LauncherConfigModels.HomeSlot slot : prefs.getHomeSlots()) {
            if (slot != null && slot.slotId >= 0 && slot.slotId < 17) {
                byId.put(slot.slotId, slot);
            }
        }
        int target = -1;
        for (int i = 0; i < 17; i++) {
            if (byId.get(i).type == LauncherConfigModels.SlotType.EMPTY) {
                target = i;
                break;
            }
        }
        if (target < 0) {
            Toast.makeText(getContext(), "No empty Home slots", Toast.LENGTH_SHORT).show();
            return;
        }
        LauncherConfigModels.HomeSlot old = byId.get(target);
        byId.put(target, new LauncherConfigModels.HomeSlot(
            target, LauncherConfigModels.SlotType.APP, app.componentKey,
            old.doubleTapComponent, old.doubleTapWidgetId, ""));
        List<LauncherConfigModels.HomeSlot> updated = new ArrayList<>(byId.values());
        prefs.setHomeSlots(updated);
        Toast.makeText(getContext(), "Added to Home", Toast.LENGTH_SHORT).show();
    }

    private void showCategoryPicker(AppCatalogFilter.AppRecord app) {
        Activity activity = getActivity();
        if (activity == null) {
            return;
        }
        dismissActiveDialog();
        LinearLayout card = UiFactory.card(getContext());
        card.setBackground(UiFactory.amoledCard(getContext()));
        card.addView(UiFactory.text(
            getContext(), "Move to Category", UiFactory.COLOR_TEXT, 16f, true));
        for (int i = 0; i < STANDARD_IDS.length; i++) {
            final String id = STANDARD_IDS[i];
            final String label = STANDARD_LABELS[i];
            addDialogRow(card, label, () -> moveToCategory(app, id, label));
        }
        for (LauncherConfigModels.CustomCategoryData custom : prefs.getCustomCategories()) {
            if (custom == null || custom.id == null || custom.id.trim().isEmpty()) {
                continue;
            }
            final String id = custom.id.trim();
            final String label = custom.name != null && !custom.name.trim().isEmpty()
                ? custom.name.trim() : id;
            addDialogRow(card, label, () -> moveToCategory(app, id, label));
        }
        Dialog dialog = UiFactory.createAmoledDialog(activity, card);
        dialog.setCanceledOnTouchOutside(true);
        trackDialog(dialog);
        dialog.show();
    }

    private void moveToCategory(AppCatalogFilter.AppRecord app, String categoryId, String label) {
        if (prefs == null) {
            return;
        }
        Map<String, String> updated = new LinkedHashMap<>(prefs.getCategoryOverrides());
        updated.put(app.componentKey, categoryId);
        prefs.setCategoryOverrides(updated);
        reloadStateFromPrefs();
        Toast.makeText(getContext(), movedMessage(label), Toast.LENGTH_SHORT).show();
    }

    private static String movedMessage(String label) {
        return "Moved to " + label;
    }

    private void showCreateCustomCategoryDialog(AppCatalogFilter.AppRecord app) {
        Activity activity = getActivity();
        if (activity == null) {
            return;
        }
        dismissActiveDialog();
        LinearLayout card = UiFactory.card(getContext());
        card.setBackground(UiFactory.amoledCard(getContext()));
        card.addView(UiFactory.text(
            getContext(), "Create Custom Category", UiFactory.COLOR_TEXT, 16f, true));
        EditText input = buildTextField(getContext(), "Category name");
        LayoutParams fieldParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        fieldParams.topMargin = UiFactory.dp(getContext(), 10f);
        input.setLayoutParams(fieldParams);
        card.addView(input);
        TextView error = UiFactory.text(
            getContext(), "", UiFactory.COLOR_ERROR, 12f, true);
        LayoutParams errorParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        errorParams.topMargin = UiFactory.dp(getContext(), 6f);
        error.setLayoutParams(errorParams);
        card.addView(error);

        LinearLayout buttons = new LinearLayout(getContext());
        buttons.setOrientation(HORIZONTAL);
        buttons.setBaselineAligned(false);
        LayoutParams buttonsParams = new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
        buttonsParams.topMargin = UiFactory.dp(getContext(), 12f);
        buttons.setLayoutParams(buttonsParams);
        Button cancel = UiFactory.secondaryButton(getContext(), "Cancel");
        Button create = UiFactory.primaryButton(getContext(), "Create");
        LayoutParams cancelParams = new LayoutParams(
            0, LayoutParams.WRAP_CONTENT, 1f);
        cancelParams.setMarginEnd(UiFactory.dp(getContext(), 8f));
        cancel.setLayoutParams(cancelParams);
        create.setLayoutParams(new LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f));
        buttons.addView(cancel);
        buttons.addView(create);
        card.addView(buttons);

        Dialog dialog = UiFactory.createAmoledDialog(activity, card);
        dialog.setCanceledOnTouchOutside(true);
        trackDialog(dialog);
        cancel.setOnClickListener(view -> dialog.dismiss());
        create.setOnClickListener(view -> {
            CharSequence raw = input.getText();
            String name = raw != null ? raw.toString().trim() : "";
            if (name.isEmpty()) {
                error.setText(enterCategoryNameMessage());
                return;
            }
            LauncherConfigModels.CustomCategoryData created =
                AppCategorizer.createCustomCategory(name);
            List<LauncherConfigModels.CustomCategoryData> categories =
                new ArrayList<>(prefs.getCustomCategories());
            boolean exists = false;
            for (LauncherConfigModels.CustomCategoryData existing : categories) {
                if (existing != null && existing.id.equals(created.id)) {
                    exists = true;
                    break;
                }
            }
            if (!exists) {
                categories.add(created);
            }
            prefs.setCustomCategories(categories);
            Map<String, String> updated = new LinkedHashMap<>(prefs.getCategoryOverrides());
            updated.put(app.componentKey, created.id);
            prefs.setCategoryOverrides(updated);
            dialog.dismiss();
            reloadStateFromPrefs();
            Toast.makeText(getContext(), "Category created", Toast.LENGTH_SHORT).show();
        });
        dialog.show();
    }

    private static String enterCategoryNameMessage() {
        return "Enter a category name";
    }

    private static EditText buildTextField(android.content.Context context, String hint) {
        EditText field = new EditText(context);
        field.setHint(hint);
        field.setHintTextColor(UiFactory.COLOR_TEXT_SECONDARY);
        field.setTextColor(UiFactory.COLOR_TEXT);
        field.setTextSize(TypedValue.COMPLEX_UNIT_PX, UiFactory.sp(context, 15f));
        field.setSingleLine(true);
        field.setInputType(InputType.TYPE_CLASS_TEXT);
        field.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        field.setMinHeight(UiFactory.dp(context, UiFactory.TOUCH_TARGET_DP));
        field.setMinimumHeight(UiFactory.dp(context, UiFactory.TOUCH_TARGET_DP));
        field.setPadding(
            UiFactory.dp(context, 12f), UiFactory.dp(context, 10f),
            UiFactory.dp(context, 12f), UiFactory.dp(context, 10f));
        field.setBackground(UiFactory.roundedStroke(
            context, 0xFF141414, UiFactory.COLOR_AMOLED_BORDER, 1f, 12f));
        return field;
    }

    private void requestHideApp(AppCatalogFilter.AppRecord app) {
        if (prefs == null) {
            return;
        }
        if (prefs.isPinSet()) {
            hideApp(app);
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
                    hideApp(app);
                }
            });
        trackDialog(dialog);
    }

    private static Set<String> hiddenSetWithAdded(Set<String> existing, String componentKey) {
        Set<String> updated = new LinkedHashSet<>();
        if (existing != null) {
            for (String key : existing) {
                if (key == null || key.trim().isEmpty()) {
                    continue;
                }
                if (AppCategorizer.isHiddenComponent(componentKey, Collections.singleton(key))) {
                    continue;
                }
                updated.add(key.trim());
            }
        }
        String canonical = AppCategorizer.canonicalizeComponentKey(componentKey);
        if (canonical == null || canonical.trim().isEmpty()) {
            canonical = componentKey != null ? componentKey.trim() : "";
        }
        if (!canonical.isEmpty()) {
            updated.add(canonical.trim());
        }
        return updated;
    }

    private static Set<String> hiddenSetWithoutEquivalent(Set<String> existing,
            String componentKey) {
        Set<String> updated = new LinkedHashSet<>();
        if (existing != null) {
            for (String key : existing) {
                if (key == null || key.trim().isEmpty()) {
                    continue;
                }
                if (AppCategorizer.isHiddenComponent(componentKey, Collections.singleton(key))) {
                    continue;
                }
                updated.add(key.trim());
            }
        }
        return updated;
    }

    private void hideApp(AppCatalogFilter.AppRecord app) {
        if (prefs == null) {
            return;
        }
        prefs.setHiddenKeys(hiddenSetWithAdded(prefs.getHiddenKeys(), app.componentKey));
        reloadStateFromPrefs();
        Toast.makeText(getContext(), "App hidden", Toast.LENGTH_SHORT).show();
    }

    private void unhideApp(AppCatalogFilter.AppRecord app) {
        if (prefs == null) {
            return;
        }
        prefs.setHiddenKeys(hiddenSetWithoutEquivalent(prefs.getHiddenKeys(), app.componentKey));
        reloadStateFromPrefs();
        Toast.makeText(getContext(), "App unhidden", Toast.LENGTH_SHORT).show();
    }

    private void createShortcut(AppCatalogFilter.AppRecord app) {
        if (prefs == null) {
            return;
        }
        android.content.Context appContext = getContext().getApplicationContext();
        final android.content.Context toastContext =
            appContext != null ? appContext : getContext();
        ShortcutPinHelper.pinBlackAndWhiteShortcutAsync(
            getContext(), app, prefs.getIconStyle(), result -> {
                String message = result != null && result.message != null
                    ? result.message : "Could not pin shortcut";
                Toast.makeText(toastContext, message, Toast.LENGTH_SHORT).show();
            });
    }

    private void openAppInfo(AppCatalogFilter.AppRecord app) {
        boolean opened = SystemSettingsNavigator.openAppInfo(getContext(), app.packageName);
        if (!opened) {
            Toast.makeText(getContext(), "Could not open App Info", Toast.LENGTH_SHORT).show();
        }
    }

    private void reloadStateFromPrefs() {
        if (prefs == null) {
            return;
        }
        overrides = new LinkedHashMap<>(prefs.getCategoryOverrides());
        hiddenKeys = new LinkedHashSet<>(prefs.getHiddenKeys());
        customCategories = new ArrayList<>(prefs.getCustomCategories());
        rebuildTabs();
        refresh();
    }

    private final class AppGridAdapter extends BaseAdapter {

        private final android.content.Context context;
        private final List<ImageView> boundViews = new ArrayList<>();
        private List<AppCatalogFilter.AppRecord> items = new ArrayList<>();
        private long bindToken;
        private int labelColor = 0xFFFFFFFF;

        AppGridAdapter(android.content.Context context, int tintColor) {
            this.context = context;
            this.labelColor = tintColor;
        }

        void configure(IconGrayscaleRenderer renderer,
                IconRenderMath.IconVisualStyle style, int iconPx) {
            CategoryAppPageView.this.renderer = renderer;
            CategoryAppPageView.this.iconStyle = style != null
                ? style : IconRenderMath.IconVisualStyle.FRAMELESS_AUTO;
            CategoryAppPageView.this.iconPx = iconPx;
            bindToken++;
        }

        void setTint(int color) {
            labelColor = color;
        }

        void invalidateBindToken() {
            bindToken++;
        }

        void setItems(List<AppCatalogFilter.AppRecord> next) {
            items = next != null ? next : new ArrayList<>();
            notifyDataSetChanged();
        }

        @Override
        public int getCount() {
            return items.size();
        }

        @Override
        public AppCatalogFilter.AppRecord getItem(int position) {
            return items.get(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            ViewHolder holder;
            if (convertView == null) {
                LinearLayout cell = new LinearLayout(context);
                cell.setOrientation(VERTICAL);
                cell.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
                int pad = UiFactory.dp(context, 4f);
                cell.setPadding(pad, pad, pad, pad);
                cell.setMinimumHeight(UiFactory.dp(context, UiFactory.TOUCH_TARGET_DP));
                cell.setMinimumWidth(UiFactory.dp(context, UiFactory.TOUCH_TARGET_DP));
                ImageView icon = new ImageView(context);
                icon.setBackgroundColor(Color.TRANSPARENT);
                icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
                icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                cell.addView(icon);
                TextView label = UiFactory.text(context, "", labelColor, LABEL_TEXT_SP, false);
                label.setGravity(Gravity.CENTER_HORIZONTAL);
                label.setEllipsize(TextUtils.TruncateAt.END);
                LayoutParams labelParams = new LayoutParams(
                    LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT);
                labelParams.topMargin = UiFactory.dp(context, 4f);
                label.setLayoutParams(labelParams);
                cell.addView(label);
                holder = new ViewHolder(icon, label);
                cell.setTag(holder);
                convertView = cell;
            }
            holder = (ViewHolder) convertView.getTag();
            AppCatalogFilter.AppRecord item = items.get(position);
            holder.label.setText(item.label);
            holder.label.setTextColor(labelColor);
            boolean textOnly = iconStyle == IconRenderMath.IconVisualStyle.TEXT_ONLY;
            holder.label.setTextSize(TypedValue.COMPLEX_UNIT_PX, UiFactory.sp(
                context, textOnly ? TEXT_ONLY_SP : LABEL_TEXT_SP));
            holder.label.setMaxLines(textOnly ? 2 : 1);
            convertView.setContentDescription(item.label);
            int desired = iconPx > 0 ? iconPx : UiFactory.dp(context, 44f);
            ViewGroup.LayoutParams currentParams = holder.icon.getLayoutParams();
            if (currentParams == null || currentParams.width != desired
                    || currentParams.height != desired) {
                holder.icon.setLayoutParams(new LinearLayout.LayoutParams(desired, desired));
            }
            if (textOnly) {
                holder.icon.setVisibility(GONE);
                holder.icon.setTag(null);
                holder.icon.setImageDrawable(null);
            } else {
                holder.icon.setVisibility(VISIBLE);
                bindIcon(holder.icon, item);
            }
            return convertView;
        }

        private void bindIcon(ImageView icon, AppCatalogFilter.AppRecord item) {
            String tag = bindToken + "|" + item.componentKey + "|" + iconStyle.name()
                + "|" + iconPx;
            icon.setTag(tag);
            if (!boundViews.contains(icon)) {
                boundViews.add(icon);
            }
            if (renderer == null) {
                icon.setImageDrawable(null);
                return;
            }
            Bitmap cached = renderer.getCachedIcon(item, iconStyle, iconPx);
            if (cached != null && !cached.isRecycled()) {
                icon.setImageBitmap(cached);
                return;
            }
            icon.setImageDrawable(null);
            renderer.loadIcon(item, iconStyle, iconPx, bitmap -> {
                if (bitmap != null && tag.equals(icon.getTag())) {
                    icon.setImageBitmap(bitmap);
                }
            });
        }

        void clearBindings() {
            for (ImageView view : boundViews) {
                if (view != null) {
                    view.setImageDrawable(null);
                    view.setTag(null);
                }
            }
            boundViews.clear();
        }
    }

    private static final class ViewHolder {
        final ImageView icon;
        final TextView label;

        ViewHolder(ImageView icon, TextView label) {
            this.icon = icon;
            this.label = label;
        }
    }
}
