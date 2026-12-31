package com.monoui.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.Dialog;
import android.appwidget.AppWidgetHostView;
import android.appwidget.AppWidgetProviderInfo;
import android.content.ActivityNotFoundException;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Insets;
import android.os.Build;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import com.monoui.app.core.ApiCapabilities;
import com.monoui.app.core.AppCatalog;
import com.monoui.app.core.AppCatalogFilter;
import com.monoui.app.core.AppCategorizer;
import com.monoui.app.core.HomeLayoutMath;
import com.monoui.app.core.IconGrayscaleRenderer;
import com.monoui.app.core.IconRenderMath;
import com.monoui.app.core.LauncherConfigModels;
import com.monoui.app.core.MonoPreferences;
import com.monoui.app.core.WallpaperBlurHelper;
import com.monoui.app.core.WallpaperMath;
import com.monoui.app.core.WidgetHostController;
import com.monoui.app.ui.CategoryAppPageView;
import com.monoui.app.ui.FolderPopupDialog;
import com.monoui.app.ui.HomePageView;
import com.monoui.app.ui.SearchCalcOverlayView;
import com.monoui.app.ui.SlotEditorDialog;
import com.monoui.app.ui.SnapPageLayout;
import com.monoui.app.ui.UiFactory;
import com.monoui.app.ui.WidgetPageView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Smart Launcher 6 style B&W Home: scrim/blur over the live wallpaper, optional
 * Widget Page, LEFT_RAIL Home page, auto-categorized App page with PIN-hidden
 * apps, search + offline calculator overlay, AppWidgetHost widgets/stacks/popup
 * dialogs, folders, edit mode, and predictive back that never finishes Home.
 */
public class MonoHomeActivity extends Activity {

    private static final int REQ_BIND = 6101;
    private static final int REQ_CONFIGURE = 6102;
    private static final int TARGET_NONE = -1;
    private static final int TARGET_NEW_STACK = 0;
    private static final int TARGET_ADD_TO_STACK = 1;
    private static final int TARGET_HEADER = 2;
    private static final int TARGET_SLOT_POPUP = 3;
    private static final int SLOT_COUNT = 17;
    private static final String STATE_PAGE_ID = "state_page_id";
    private static final String STATE_EDIT_MODE = "state_edit_mode";

    private MonoPreferences preferences;
    private SharedPreferences.OnSharedPreferenceChangeListener preferenceListener;
    private AppCatalog appCatalog;
    private IconGrayscaleRenderer iconRenderer;
    private WidgetHostController widgetController;

    private FrameLayout root;
    private View scrimView;
    private FrameLayout insetsHost;
    private FrameLayout contentHost;
    private SnapPageLayout snapPageLayout;
    private HomePageView homePageView;
    private CategoryAppPageView appPageView;
    private WidgetPageView widgetPageView;
    private SearchCalcOverlayView searchOverlay;

    private List<AppCatalogFilter.AppRecord> allApps = new ArrayList<>();
    private final Map<String, AppCatalogFilter.AppRecord> appByKey = new HashMap<>();
    private final Set<String> installedKeys = new HashSet<>();
    private IconRenderMath.IconVisualStyle iconStyle = IconRenderMath.IconVisualStyle.FRAMELESS_AUTO;
    private int iconPx;
    private int iconTint = IconGrayscaleRenderer.TINT_WHITE;
    private boolean editMode;
    private boolean destroyed;
    private boolean alarmReceiverRegistered;
    private Consumer<Boolean> blurEnabledListener;
    private OnBackInvokedCallback backCallback;

    private AppWidgetHostView headerHostView;
    private int displayedHeaderWidgetId = -2;

    private Dialog activeDialog;
    private Dialog activePopupWidgetDialog;
    private FolderPopupDialog activeFolderDialog;
    private SlotEditorDialog activeSlotEditorDialog;

    private int pendingTarget = TARGET_NONE;
    private String pendingStackId = "";
    private int pendingSlotId = -1;
    private int pendingAllocatedWidgetId = -1;
    private int stackCounter;

    private final BroadcastReceiver alarmReceiver = new BroadcastReceiver() {
        @Override
        public void onReceive(Context context, Intent intent) {
            refreshAlarmUi();
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            setDecorFitsSystemWindowsCompat();
        }
        destroyed = false;
        preferences = new MonoPreferences(this);
        widgetController = new WidgetHostController(this);
        iconRenderer = new IconGrayscaleRenderer(this);
        iconStyle = preferences.getIconStyle();
        iconPx = IconRenderMath.computeIconPixelSize(
            getResources().getDisplayMetrics().density, preferences.getIconSizeDp());
        iconTint = computeTint();

        buildUi();
        setContentView(root);
        installInsets();
        registerBackCallback();
        registerPreferenceListener();

        WindowInsetsController controller = getWindow().getInsetsController();
        if (controller != null) {
            controller.setSystemBarsAppearance(
                0,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
        }

        applyRendererConfig();
        refreshHomeData();
        refreshCategoryData();
        refreshSearchCatalog();
        refreshWidgetPage();
        refreshHeaderWidget(true);
        refreshAlarmUi();
        applyScrim();
        applyBlur();
        applyImmersiveMode();
        updateContentWidth();

        if (savedInstanceState != null) {
            editMode = savedInstanceState.getBoolean(STATE_EDIT_MODE, false);
            if (homePageView != null) {
                homePageView.setEditMode(editMode);
            }
            String savedPage = savedInstanceState.getString(STATE_PAGE_ID);
            HomeLayoutMath.PageId restored = parsePageId(savedPage);
            if (restored != null && !(restored == HomeLayoutMath.PageId.WIDGETS
                    && !preferences.getShowWidgetPage())) {
                snapPageLayout.setCurrentPage(restored, false);
            }
        }

        appCatalog = new AppCatalog(this, new AppCatalog.Listener() {
            @Override
            public void onCatalogUpdated(List<AppCatalogFilter.AppRecord> apps) {
                MonoHomeActivity.this.onCatalogUpdated(apps);
            }

            @Override
            public void onCatalogLoadFailed() {
                // Retain last snapshot and existing slots unchanged.
            }
        });
    }

    private static HomeLayoutMath.PageId parsePageId(String raw) {
        if (raw == null) {
            return null;
        }
        try {
            return HomeLayoutMath.PageId.valueOf(raw);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    @SuppressWarnings("deprecation")
    private void setDecorFitsSystemWindowsCompat() {
        getWindow().setDecorFitsSystemWindows(false);
    }

    private void buildUi() {
        root = new FrameLayout(this);

        scrimView = new View(this);
        scrimView.setBackgroundColor(Color.argb(
            WallpaperMath.clampScrimAlpha(preferences.getHomeScrimPercent()), 0, 0, 0));
        root.addView(scrimView, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        insetsHost = new FrameLayout(this);
        root.addView(insetsHost, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        insetsHost.addOnLayoutChangeListener((view, left, top, right, bottom,
                oldLeft, oldTop, oldRight, oldBottom) -> updateContentWidth());

        contentHost = new FrameLayout(this);
        FrameLayout.LayoutParams contentParams = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT,
            Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        contentHost.setLayoutParams(contentParams);
        insetsHost.addView(contentHost);

        snapPageLayout = new SnapPageLayout(this);
        contentHost.addView(snapPageLayout, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        homePageView = new HomePageView(this, new HomePageView.Callbacks() {
            @Override
            public void onLaunchComponent(String componentKey) {
                MonoHomeActivity.this.launchComponent(componentKey);
            }

            @Override
            public void onOpenFolder(LauncherConfigModels.FolderData folder, String slotAppLabel) {
                openFolder(folder, slotAppLabel);
            }

            @Override
            public void onEditSlot(int slotId) {
                openSlotEditor(slotId);
            }

            @Override
            public void onAddHeaderWidget() {
                startAddWidget(TARGET_HEADER, "", -1);
            }

            @Override
            public void onHeaderWidgetLongPress() {
                showHeaderWidgetDialog();
            }

            @Override
            public void onPopupWidget(int appWidgetId) {
                showPopupWidgetDialog(appWidgetId);
            }

            @Override
            public void onOpenSearch() {
                showSearchOverlay();
            }

            @Override
            public void onOpenAppsPage() {
                goToPage(HomeLayoutMath.PageId.APPS);
            }

            @Override
            public void onOpenWidgetsPage() {
                goToPage(HomeLayoutMath.PageId.WIDGETS);
            }

            @Override
            public void onOpenStudio() {
                openStudio();
            }

            @Override
            public void onRequestSwipeAction(String action) {
                if ("swipe_down".equals(action)) {
                    executeAction(preferences.getSwipeDownAction());
                } else if ("double_tap".equals(action)) {
                    executeAction(preferences.getDoubleTapEmptyAction());
                }
            }

            @Override
            public void onEditModeChanged(boolean editModeIn) {
                editMode = editModeIn;
            }
        });
        homePageView.setLayoutPreset(preferences.getHomeLayoutPreset());
        homePageView.setShowAlarmLine(preferences.getShowAlarmLine());
        homePageView.setTint(iconTint);
        homePageView.setRenderer(iconRenderer, iconStyle, iconPx);

        appPageView = new CategoryAppPageView(this, preferences, new CategoryAppPageView.Listener() {
            @Override
            public void onOpenSearch() {
                showSearchOverlay();
            }

            @Override
            public void onLaunchApp(AppCatalogFilter.AppRecord app) {
                launchRecord(app);
            }
        });
        appPageView.setTint(iconTint);
        appPageView.setRenderer(iconRenderer, iconStyle, iconPx);

        widgetPageView = new WidgetPageView(this, new WidgetPageView.Listener() {
            @Override
            public void onAddWidget(String stackId) {
                if (stackId == null || stackId.isEmpty()) {
                    startAddWidget(TARGET_NEW_STACK, "", -1);
                } else {
                    startAddWidget(TARGET_ADD_TO_STACK, stackId, -1);
                }
            }

            @Override
            public void onAddStack() {
                startAddWidget(TARGET_NEW_STACK, "", -1);
            }

            @Override
            public void onCycleStack(String stackId, int newIndex) {
                cycleStack(stackId, newIndex);
            }

            @Override
            public void onRemoveWidget(String stackId, int appWidgetId) {
                removeWidgetFromStack(stackId, appWidgetId);
            }

            @Override
            public void onRemoveStack(String stackId) {
                removeStack(stackId);
            }
        });
        widgetPageView.setController(widgetController);

        searchOverlay = new SearchCalcOverlayView(this, app -> launchVisibleRecord(app));
        searchOverlay.setRenderer(iconRenderer, iconStyle, iconPx);
        searchOverlay.setAutoLaunchSingleMatch(preferences.getAutoLaunchSingleMatch());

        rebuildPages(false);
        snapPageLayout.setOnPageChangedListener((pageId, index) -> {
            // Any page change re-locks PIN-hidden apps; leaving/entering App Page
            // never preserves an unlocked Hidden tab across navigation.
            if (appPageView != null) {
                appPageView.lockHiddenTab();
            }
        });
        insetsHost.addView(searchOverlay, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    }

    private void rebuildPages(boolean landOnHome) {
        if (snapPageLayout == null) {
            return;
        }
        HomeLayoutMath.PageId logical = snapPageLayout.getCurrentPageId();
        snapPageLayout.removeAllViews();
        List<HomeLayoutMath.PageId> ids = new ArrayList<>();
        boolean showWidget = preferences.getShowWidgetPage();
        if (showWidget && widgetPageView != null) {
            snapPageLayout.addView(widgetPageView, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            ids.add(HomeLayoutMath.PageId.WIDGETS);
        }
        snapPageLayout.addView(homePageView, new ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        ids.add(HomeLayoutMath.PageId.HOME);
        snapPageLayout.addView(appPageView, new ViewGroup.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        ids.add(HomeLayoutMath.PageId.APPS);
        snapPageLayout.setPageIds(ids.toArray(new HomeLayoutMath.PageId[0]));
        HomeLayoutMath.PageId target = landOnHome ? HomeLayoutMath.PageId.HOME : logical;
        if (target == HomeLayoutMath.PageId.WIDGETS && !showWidget) {
            target = HomeLayoutMath.PageId.HOME;
        }
        snapPageLayout.setCurrentPage(target, false);
    }

    private void installInsets() {
        root.setOnApplyWindowInsetsListener((view, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
            insetsHost.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            updateContentWidth();
            return windowInsets;
        });
        root.requestApplyInsets();
    }

    private void updateContentWidth() {
        if (insetsHost == null || contentHost == null) {
            return;
        }
        int available = insetsHost.getWidth()
            - insetsHost.getPaddingLeft() - insetsHost.getPaddingRight();
        if (available <= 0) {
            return;
        }
        int target = UiFactory.cappedContentWidth(this, available);
        ViewGroup.LayoutParams params = contentHost.getLayoutParams();
        if (params != null && params.width != target) {
            params.width = target;
            contentHost.setLayoutParams(params);
        }
    }

    // ------------------------------------------------------------------
    // Preferences, icons, scrim, blur, and immersive mode
    // ------------------------------------------------------------------

    private int computeTint() {
        boolean lightSeed = preferences.getWallpaperMode() == MonoPreferences.WallpaperMode.PROCEDURAL
            && !preferences.getLiveColorSeed().darkBackground;
        return lightSeed
            ? IconGrayscaleRenderer.TINT_BLACK : IconGrayscaleRenderer.TINT_WHITE;
    }

    private void applyRendererConfig() {
        if (destroyed || iconRenderer == null || preferences == null) {
            return;
        }
        iconStyle = preferences.getIconStyle();
        iconPx = IconRenderMath.computeIconPixelSize(
            getResources().getDisplayMetrics().density, preferences.getIconSizeDp());
        int tint = computeTint();
        iconTint = tint;
        iconRenderer.configure(
            preferences.getSelectedIconPackPackage(), preferences.getForceMonoOnPack(),
            preferences.getIconShape(), preferences.getIconScalePercent(), tint);
        if (homePageView != null) {
            homePageView.setTint(tint);
            homePageView.setRenderer(iconRenderer, iconStyle, iconPx);
        }
        if (appPageView != null) {
            appPageView.setTint(tint);
            appPageView.setRenderer(iconRenderer, iconStyle, iconPx);
        }
        if (searchOverlay != null) {
            searchOverlay.setRenderer(iconRenderer, iconStyle, iconPx);
            searchOverlay.setAutoLaunchSingleMatch(preferences.getAutoLaunchSingleMatch());
        }
    }

    private void registerPreferenceListener() {
        preferenceListener = (sharedPreferences, key) -> {
            if (destroyed) {
                return;
            }
            if (key == null) {
                applyRendererConfig();
                refreshHomeData();
                refreshCategoryData();
                refreshSearchCatalog();
                refreshWidgetPage();
                refreshHeaderWidget(true);
                applyScrim();
                applyBlur();
                applyImmersiveMode();
                return;
            }
            if (!preferences.isLauncherPreferenceKey(key)
                    && !MonoPreferences.KEY_WALLPAPER_MODE.equals(key)
                    && !MonoPreferences.KEY_LIVE_COLOR_SEED.equals(key)) {
                return;
            }
            handlePreferenceChange(key);
        };
        preferences.registerListener(preferenceListener);
    }

    private void handlePreferenceChange(String key) {
        if (MonoPreferences.KEY_ICON_STYLE.equals(key)
                || MonoPreferences.KEY_SELECTED_ICON_PACK_PKG.equals(key)
                || MonoPreferences.KEY_FORCE_MONO_ON_PACK.equals(key)
                || MonoPreferences.KEY_ICON_SHAPE.equals(key)
                || MonoPreferences.KEY_ICON_SCALE_PERCENT.equals(key)
                || MonoPreferences.KEY_ICON_SIZE_DP.equals(key)
                || MonoPreferences.KEY_WALLPAPER_MODE.equals(key)
                || MonoPreferences.KEY_LIVE_COLOR_SEED.equals(key)) {
            applyRendererConfig();
        } else if (MonoPreferences.KEY_HOME_LAYOUT_PRESET.equals(key)) {
            if (homePageView != null) {
                homePageView.setLayoutPreset(preferences.getHomeLayoutPreset());
            }
        } else if (MonoPreferences.KEY_SHOW_WIDGET_PAGE.equals(key)) {
            rebuildPages(false);
        } else if (MonoPreferences.KEY_SHOW_ALARM_LINE.equals(key)) {
            if (homePageView != null) {
                homePageView.setShowAlarmLine(preferences.getShowAlarmLine());
                homePageView.refreshAlarmLine();
            }
        } else if (MonoPreferences.KEY_HOME_SCRIM_PERCENT.equals(key)) {
            applyScrim();
        } else if (MonoPreferences.KEY_BLUR_PERCENT.equals(key)) {
            applyBlur();
        } else if (MonoPreferences.KEY_ULTRA_IMMERSIVE.equals(key)) {
            applyImmersiveMode();
        } else if (MonoPreferences.KEY_HOME_SLOTS.equals(key)
                || MonoPreferences.KEY_FOLDERS.equals(key)) {
            refreshHomeData();
        } else if (MonoPreferences.KEY_WIDGET_STACKS.equals(key)) {
            refreshWidgetPage();
        } else if (MonoPreferences.KEY_HEADER_WIDGET_ID.equals(key)) {
            refreshHeaderWidget(true);
        } else if (MonoPreferences.KEY_CUSTOM_CATEGORIES.equals(key)
                || MonoPreferences.KEY_HIDDEN_KEYS.equals(key)
                || MonoPreferences.KEY_CATEGORY_OVERRIDES.equals(key)) {
            if (MonoPreferences.KEY_HIDDEN_KEYS.equals(key)) {
                refreshHomeData();
            }
            refreshCategoryData();
            refreshSearchCatalog();
        } else if (MonoPreferences.KEY_AUTO_LAUNCH_SINGLE_MATCH.equals(key)) {
            if (searchOverlay != null) {
                searchOverlay.setAutoLaunchSingleMatch(
                    preferences.getAutoLaunchSingleMatch());
            }
        }
    }

    private void applyScrim() {
        if (scrimView == null || preferences == null) {
            return;
        }
        scrimView.setBackgroundColor(Color.argb(
            WallpaperMath.clampScrimAlpha(preferences.getHomeScrimPercent()), 0, 0, 0));
    }

    private void applyBlur() {
        if (destroyed || preferences == null) {
            return;
        }
        float radius = HomeLayoutMath.clampBlurRadius(preferences.getBlurPercent());
        Window window = getWindow();
        WindowManager windowManager = getWindowManager();
        if (window != null && windowManager != null) {
            WallpaperBlurHelper.applyWindowBlur(window, windowManager, radius);
        }
        if (radius > 0.5f) {
            WallpaperBlurHelper.applyViewBlur(scrimView, radius);
        } else {
            WallpaperBlurHelper.clearViewBlur(scrimView);
        }
    }

    private void applyImmersiveMode() {
        if (destroyed || preferences == null) {
            return;
        }
        WindowInsetsController controller = getWindow().getInsetsController();
        if (controller == null) {
            return;
        }
        try {
            if (preferences.getUltraImmersive()) {
                controller.setSystemBarsBehavior(
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                controller.hide(WindowInsets.Type.systemBars());
            } else {
                controller.show(WindowInsets.Type.systemBars());
            }
        } catch (RuntimeException ignored) {
            // Window/insets controller unavailable; stay non-immersive safely.
        }
    }

    // ------------------------------------------------------------------
    // Data refresh and preferences-backed views
    // ------------------------------------------------------------------

    private List<LauncherConfigModels.HomeSlot> normalizedSlots() {
        Map<Integer, LauncherConfigModels.HomeSlot> byId = new LinkedHashMap<>();
        for (int i = 0; i < SLOT_COUNT; i++) {
            byId.put(i, new LauncherConfigModels.HomeSlot(
                i, LauncherConfigModels.SlotType.EMPTY, "", "", -1, ""));
        }
        for (LauncherConfigModels.HomeSlot slot : preferences.getHomeSlots()) {
            if (slot != null && slot.slotId >= 0 && slot.slotId < SLOT_COUNT) {
                byId.put(slot.slotId, slot);
            }
        }
        return new ArrayList<>(byId.values());
    }

    private void refreshHomeData() {
        if (homePageView == null) {
            return;
        }
        homePageView.setHiddenKeys(preferences.getHiddenKeys());
        homePageView.setData(
            normalizedSlots(), preferences.getFolders(), appByKey, installedKeys);
        homePageView.setLayoutPreset(preferences.getHomeLayoutPreset());
        homePageView.setShowAlarmLine(preferences.getShowAlarmLine());
    }

    private void refreshCategoryData() {
        if (appPageView == null) {
            return;
        }
        appPageView.setCatalog(allApps);
        appPageView.setCategoryState(
            preferences.getCategoryOverrides(), preferences.getHiddenKeys(),
            preferences.getCustomCategories());
        appPageView.refresh();
    }

    private void refreshSearchCatalog() {
        if (searchOverlay == null) {
            return;
        }
        searchOverlay.setCatalog(allApps, preferences.getHiddenKeys());
    }

    private void refreshWidgetPage() {
        if (widgetPageView == null) {
            return;
        }
        widgetPageView.setStacks(preferences.getWidgetStacks());
    }

    private void refreshHeaderWidget(boolean force) {
        if (homePageView == null || preferences == null) {
            return;
        }
        int headerId = preferences.getHeaderWidgetId();
        if (!force && headerId == displayedHeaderWidgetId) {
            return;
        }
        displayedHeaderWidgetId = headerId;
        homePageView.setHeaderWidgetView((View) null);
        if (headerId < 0) {
            headerHostView = null;
            return;
        }
        AppWidgetHostView view = widgetController.createHostView(headerId);
        headerHostView = view;
        homePageView.setHeaderWidgetView((View) view);
    }

    private void refreshAlarmUi() {
        if (destroyed || homePageView == null) {
            return;
        }
        homePageView.refreshAlarmLine();
    }

    private void onCatalogUpdated(List<AppCatalogFilter.AppRecord> apps) {
        if (destroyed) {
            return;
        }
        allApps = apps != null ? new ArrayList<>(apps) : new ArrayList<>();
        appByKey.clear();
        installedKeys.clear();
        for (AppCatalogFilter.AppRecord app : allApps) {
            if (app != null) {
                appByKey.put(app.componentKey, app);
                installedKeys.add(app.packageName);
            }
        }
        cleanStaleWidgetIds();
        refreshHomeData();
        refreshCategoryData();
        refreshSearchCatalog();
        refreshWidgetPage();
        refreshHeaderWidget(true);
    }

    private void cleanStaleWidgetIds() {
        int headerId = preferences.getHeaderWidgetId();
        List<LauncherConfigModels.WidgetStackData> stacks = new ArrayList<>(
            preferences.getWidgetStacks());
        List<LauncherConfigModels.HomeSlot> slots = normalizedSlots();
        List<Integer> owned = new ArrayList<>();
        if (headerId >= 0) {
            owned.add(headerId);
        }
        for (LauncherConfigModels.WidgetStackData stack : stacks) {
            if (stack != null) {
                owned.addAll(stack.appWidgetIds);
            }
        }
        for (LauncherConfigModels.HomeSlot slot : slots) {
            if (slot.doubleTapWidgetId >= 0) {
                owned.add(slot.doubleTapWidgetId);
            }
        }
        if (owned.isEmpty()) {
            return;
        }
        Set<String> installedForWidgets = new HashSet<>(installedKeys);
        for (Integer id : owned) {
            if (id == null) {
                continue;
            }
            AppWidgetProviderInfo info = widgetController.getProviderInfo(id);
            if (info != null && info.provider != null
                    && info.provider.getPackageName() != null) {
                installedForWidgets.add(info.provider.getPackageName());
            }
        }
        List<Integer> keptList = widgetController.removeStaleWidgetIds(owned, installedForWidgets);
        Set<Integer> kept = new HashSet<>(keptList);

        int newHeaderId = headerId >= 0 && kept.contains(headerId) ? headerId : -1;
        if (newHeaderId != headerId) {
            preferences.setHeaderWidgetId(newHeaderId);
        }

        boolean stacksChanged = false;
        List<LauncherConfigModels.WidgetStackData> updatedStacks = new ArrayList<>();
        for (LauncherConfigModels.WidgetStackData stack : stacks) {
            if (stack == null) {
                continue;
            }
            List<Integer> remaining = new ArrayList<>();
            for (Integer id : stack.appWidgetIds) {
                if (id != null && kept.contains(id)) {
                    remaining.add(id);
                }
            }
            if (remaining.isEmpty()) {
                stacksChanged = true;
                continue;
            }
            if (remaining.size() != stack.appWidgetIds.size()) {
                stacksChanged = true;
                updatedStacks.add(new LauncherConfigModels.WidgetStackData(
                    stack.stackId, remaining,
                    Math.min(stack.activeIndex, remaining.size() - 1), stack.heightDp));
            } else {
                updatedStacks.add(stack);
            }
        }
        if (stacksChanged) {
            preferences.setWidgetStacks(updatedStacks);
        }

        boolean slotsChanged = false;
        List<LauncherConfigModels.HomeSlot> updatedSlots = new ArrayList<>();
        for (LauncherConfigModels.HomeSlot slot : slots) {
            if (slot.doubleTapWidgetId >= 0 && !kept.contains(slot.doubleTapWidgetId)) {
                slotsChanged = true;
                updatedSlots.add(new LauncherConfigModels.HomeSlot(
                    slot.slotId, slot.type, slot.primaryComponent,
                    slot.doubleTapComponent, -1, slot.folderId));
            } else {
                updatedSlots.add(slot);
            }
        }
        if (slotsChanged) {
            preferences.setHomeSlots(updatedSlots);
        }
    }

    // ------------------------------------------------------------------
    // Navigation, search, launch, and slot actions
    // ------------------------------------------------------------------

    private void showSearchOverlay() {
        if (searchOverlay == null || destroyed) {
            return;
        }
        searchOverlay.setCatalog(allApps, preferences.getHiddenKeys());
        searchOverlay.setAutoLaunchSingleMatch(preferences.getAutoLaunchSingleMatch());
        searchOverlay.show();
    }

    private void goToPage(HomeLayoutMath.PageId page) {
        if (destroyed || snapPageLayout == null) {
            return;
        }
        if (page == HomeLayoutMath.PageId.WIDGETS && !preferences.getShowWidgetPage()) {
            Toast.makeText(this, "Widget page is off in Studio", Toast.LENGTH_SHORT).show();
            return;
        }
        snapPageLayout.setCurrentPage(page, true);
    }

    private void executeAction(String action) {
        if (destroyed || action == null) {
            return;
        }
        if ("search".equals(action)) {
            showSearchOverlay();
        } else if ("apps".equals(action)) {
            goToPage(HomeLayoutMath.PageId.APPS);
        } else if ("widgets".equals(action)) {
            goToPage(HomeLayoutMath.PageId.WIDGETS);
        } else if ("studio".equals(action)) {
            openStudio();
        }
    }

    private void launchRecord(AppCatalogFilter.AppRecord app) {
        if (destroyed || app == null) {
            return;
        }
        boolean launched = AppCatalog.launchApp(this, app);
        if (!launched) {
            Toast.makeText(this, "App unavailable", Toast.LENGTH_SHORT).show();
        }
    }

    private boolean isHiddenComponentKey(String componentKey) {
        return AppCategorizer.isHiddenComponent(componentKey, preferences.getHiddenKeys());
    }

    private void launchVisibleRecord(AppCatalogFilter.AppRecord app) {
        if (destroyed || app == null) {
            return;
        }
        if (AppCategorizer.isHiddenComponent(app.componentKey, preferences.getHiddenKeys())) {
            Toast.makeText(this, "App is hidden", Toast.LENGTH_SHORT).show();
            return;
        }
        launchRecord(app);
    }

    private void launchComponent(String componentKey) {
        if (destroyed || componentKey == null) {
            return;
        }
        String key = componentKey.trim();
        if (key.isEmpty()) {
            return;
        }
        if (isHiddenComponentKey(key)) {
            Toast.makeText(this, "App is hidden", Toast.LENGTH_SHORT).show();
            return;
        }
        AppCatalogFilter.AppRecord record = appByKey.get(key);
        if (record == null) {
            int slash = key.indexOf('/');
            if (slash <= 0 || slash >= key.length() - 1) {
                Toast.makeText(this, "App unavailable", Toast.LENGTH_SHORT).show();
                return;
            }
            String pkg = key.substring(0, slash);
            String cls = key.substring(slash + 1);
            if (cls.startsWith(".")) {
                cls = pkg + cls;
            }
            record = new AppCatalogFilter.AppRecord(pkg, cls, cls);
        }
        launchRecord(record);
    }

    private void openStudio() {
        if (destroyed) {
            return;
        }
        Intent studio = new Intent(this, MainActivity.class);
        try {
            startActivity(studio);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, "Could not open Studio", Toast.LENGTH_SHORT).show();
        }
    }

    private LauncherConfigModels.FolderData visibleFolder(
            LauncherConfigModels.FolderData folder) {
        if (folder == null) {
            return null;
        }
        Set<String> hidden = preferences.getHiddenKeys();
        List<String> keys = new ArrayList<>();
        for (String key : folder.componentKeys) {
            if (key != null && !key.trim().isEmpty()
                    && !AppCategorizer.isHiddenComponent(key, hidden)) {
                keys.add(key);
            }
        }
        return new LauncherConfigModels.FolderData(folder.folderId, folder.name, keys);
    }

    private void openFolder(LauncherConfigModels.FolderData folder, String label) {
        if (destroyed || folder == null) {
            return;
        }
        LauncherConfigModels.FolderData filtered = visibleFolder(folder);
        if (filtered == null) {
            return;
        }
        if (filtered.componentKeys.isEmpty() && !folder.componentKeys.isEmpty()) {
            return;
        }
        if (activeFolderDialog != null) {
            activeFolderDialog.dismiss();
            activeFolderDialog = null;
        }
        activeFolderDialog = FolderPopupDialog.show(
            this, iconRenderer, iconStyle, iconPx, filtered, appByKey,
            new FolderPopupDialog.Listener() {
                @Override
                public void onLaunchApp(String componentKey) {
                    activeFolderDialog = null;
                    MonoHomeActivity.this.launchComponent(componentKey);
                }

                @Override
                public void onRemoveFromFolder(String folderId, String componentKey) {
                    activeFolderDialog = null;
                    removeFromFolder(folderId, componentKey);
                }
            });
    }

    private void removeFromFolder(String folderId, String componentKey) {
        List<LauncherConfigModels.FolderData> updated = new ArrayList<>();
        for (LauncherConfigModels.FolderData folder : preferences.getFolders()) {
            if (folder == null) {
                continue;
            }
            if (folder.folderId.equals(folderId)) {
                List<String> keys = new ArrayList<>(folder.componentKeys);
                keys.remove(componentKey);
                updated.add(new LauncherConfigModels.FolderData(
                    folder.folderId, folder.name, keys));
            } else {
                updated.add(folder);
            }
        }
        preferences.setFolders(updated);
        refreshHomeData();
        Toast.makeText(this, "Removed from folder", Toast.LENGTH_SHORT).show();
    }

    private void openSlotEditor(int slotId) {
        if (destroyed) {
            return;
        }
        if (activeSlotEditorDialog != null) {
            activeSlotEditorDialog.dismiss();
            activeSlotEditorDialog = null;
        }
        List<AppCatalogFilter.AppRecord> visibleApps = AppCatalogFilter.sortAlphabetically(
            AppCategorizer.visibleApps(allApps, preferences.getHiddenKeys()));
        activeSlotEditorDialog = SlotEditorDialog.show(
            this, preferences, slotId, visibleApps, new SlotEditorDialog.Listener() {
                @Override
                public void onSlotUpdated(int updatedSlotId) {
                    activeSlotEditorDialog = null;
                    refreshHomeData();
                }

                @Override
                public void onRequestAddPopupWidget(int targetSlotId) {
                    activeSlotEditorDialog = null;
                    startAddWidget(TARGET_SLOT_POPUP, "", targetSlotId);
                }

                @Override
                public void onOpenSlot(int targetSlotId) {
                    activeSlotEditorDialog = null;
                    openSlotById(targetSlotId);
                }

                @Override
                public void onDeleteWidgetId(int appWidgetId) {
                    deleteWidgetIfUnreferenced(appWidgetId);
                }
            });
    }

    private void openSlotById(int slotId) {
        for (LauncherConfigModels.HomeSlot slot : normalizedSlots()) {
            if (slot.slotId != slotId) {
                continue;
            }
            if (slot.type == LauncherConfigModels.SlotType.APP) {
                launchComponent(slot.primaryComponent);
            } else if (slot.type == LauncherConfigModels.SlotType.FOLDER) {
                for (LauncherConfigModels.FolderData folder : preferences.getFolders()) {
                    if (folder != null && folder.folderId.equals(slot.folderId)) {
                        openFolder(folder, folder.name);
                        return;
                    }
                }
            }
            return;
        }
    }

    // ------------------------------------------------------------------
    // Widget hosting flows
    // ------------------------------------------------------------------

    private void startAddWidget(int target, String stackId, int slotId) {
        if (destroyed) {
            return;
        }
        deletePendingAllocated();
        List<AppWidgetProviderInfo> providers = widgetController.getInstalledProviders();
        List<AppWidgetProviderInfo> usable = new ArrayList<>();
        for (AppWidgetProviderInfo provider : providers) {
            if (provider != null && provider.provider != null) {
                usable.add(provider);
            }
        }
        if (usable.isEmpty()) {
            Toast.makeText(this, "No widgets available", Toast.LENGTH_SHORT).show();
            return;
        }
        LinearLayout card = UiFactory.card(this);
        card.setBackground(UiFactory.amoledCard(this));
        card.addView(UiFactory.text(this, "Add widget", UiFactory.COLOR_TEXT, 17f, true));
        Dialog dialog = UiFactory.createAmoledDialog(this, card);
        dialog.setCanceledOnTouchOutside(true);
        for (AppWidgetProviderInfo provider : usable) {
            CharSequence loaded = null;
            try {
                loaded = provider.loadLabel(getPackageManager());
            } catch (RuntimeException ignored) {
                loaded = null;
            }
            String label = loaded != null && loaded.toString().trim().length() > 0
                ? loaded.toString().trim() : provider.provider.flattenToShortString();
            TextView row = UiFactory.listRow(this, label);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT);
            rowParams.topMargin = UiFactory.dp(this, 6f);
            row.setLayoutParams(rowParams);
            row.setOnClickListener(view -> {
                dialog.dismiss();
                beginWidgetBind(target, stackId, slotId, provider);
            });
            card.addView(row);
        }
        Button cancel = UiFactory.secondaryButton(this, "Cancel");
        LinearLayout.LayoutParams cancelParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cancelParams.topMargin = UiFactory.dp(this, 10f);
        cancel.setLayoutParams(cancelParams);
        cancel.setOnClickListener(view -> dialog.dismiss());
        card.addView(cancel);
        trackDialog(dialog);
        dialog.show();
    }

    private void beginWidgetBind(int target, String stackId, int slotId,
            AppWidgetProviderInfo provider) {
        int widgetId = widgetController.allocateWidgetId();
        if (widgetId < 0) {
            Toast.makeText(this, "Could not allocate widget", Toast.LENGTH_SHORT).show();
            return;
        }
        pendingAllocatedWidgetId = widgetId;
        pendingTarget = target;
        pendingStackId = stackId != null ? stackId : "";
        pendingSlotId = slotId;
        boolean bound = widgetController.bindAppWidgetIdIfAllowed(widgetId, provider.provider);
        if (bound) {
            proceedAfterBind(widgetId);
            return;
        }
        Intent bindIntent = widgetController.createBindIntent(widgetId, provider.provider);
        try {
            startActivityForResult(bindIntent, REQ_BIND);
        } catch (ActivityNotFoundException | SecurityException e) {
            failPendingWidget("Could not bind widget");
        }
    }

    private void deleteWidgetIfUnreferenced(int appWidgetId) {
        if (appWidgetId < 0 || widgetController == null || preferences == null) {
            return;
        }
        int owners = LauncherConfigModels.countWidgetIdOwners(
            appWidgetId, preferences.getHeaderWidgetId(),
            preferences.getWidgetStacks(), normalizedSlots());
        if (owners <= 0) {
            widgetController.deleteWidgetId(appWidgetId);
        }
    }

    private void proceedAfterBind(int widgetId) {
        if (destroyed) {
            if (pendingAllocatedWidgetId >= 0) {
                widgetController.deleteWidgetId(pendingAllocatedWidgetId);
            }
            resetPendingWidget();
            return;
        }
        if (widgetId != pendingAllocatedWidgetId) {
            return;
        }
        AppWidgetProviderInfo info = widgetController.getProviderInfo(widgetId);
        if (info != null && info.configure != null) {
            if (!widgetController.launchConfigure(this, widgetId, REQ_CONFIGURE)) {
                failPendingWidget("Widget configuration unavailable");
                return;
            }
            return;
        }
        onWidgetBindSucceeded(widgetId);
    }

    private void failPendingWidget(String message) {
        deletePendingAllocated();
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private void deletePendingAllocated() {
        if (pendingAllocatedWidgetId >= 0) {
            widgetController.deleteWidgetId(pendingAllocatedWidgetId);
        }
        resetPendingWidget();
    }

    private void resetPendingWidget() {
        pendingAllocatedWidgetId = -1;
        pendingTarget = TARGET_NONE;
        pendingStackId = "";
        pendingSlotId = -1;
    }

    private void onWidgetBindSucceeded(int widgetId) {
        if (destroyed) {
            if (pendingAllocatedWidgetId >= 0 && pendingAllocatedWidgetId == widgetId) {
                deletePendingAllocated();
            } else if (widgetId >= 0) {
                widgetController.deleteWidgetId(widgetId);
            }
            return;
        }
        int target = pendingTarget;
        String stackId = pendingStackId;
        int slotId = pendingSlotId;
        resetPendingWidget();
        if (widgetId < 0) {
            return;
        }
        switch (target) {
            case TARGET_NEW_STACK: {
                AppWidgetProviderInfo info = widgetController.getProviderInfo(widgetId);
                int heightDp = 120;
                if (info != null && info.minHeight > 60) {
                    heightDp = Math.min(info.minHeight, 320);
                }
                String newStackId = uniqueStackId();
                List<LauncherConfigModels.WidgetStackData> stacks =
                    new ArrayList<>(preferences.getWidgetStacks());
                stacks.add(new LauncherConfigModels.WidgetStackData(
                    newStackId, Collections.singletonList(widgetId), 0, heightDp));
                preferences.setWidgetStacks(stacks);
                refreshWidgetPage();
                Toast.makeText(this, "Widget added", Toast.LENGTH_SHORT).show();
                break;
            }
            case TARGET_ADD_TO_STACK: {
                List<LauncherConfigModels.WidgetStackData> stacks =
                    new ArrayList<>(preferences.getWidgetStacks());
                List<LauncherConfigModels.WidgetStackData> updated = new ArrayList<>();
                boolean matched = false;
                for (LauncherConfigModels.WidgetStackData stack : stacks) {
                    if (stack != null && stack.stackId.equals(stackId)) {
                        List<Integer> ids = new ArrayList<>(stack.appWidgetIds);
                        ids.add(widgetId);
                        updated.add(new LauncherConfigModels.WidgetStackData(
                            stack.stackId, ids, stack.activeIndex, stack.heightDp));
                        matched = true;
                    } else if (stack != null) {
                        updated.add(stack);
                    }
                }
                if (!matched) {
                    widgetController.deleteWidgetId(widgetId);
                    Toast.makeText(this, "Widget stack unavailable", Toast.LENGTH_SHORT).show();
                    return;
                }
                preferences.setWidgetStacks(updated);
                refreshWidgetPage();
                Toast.makeText(this, "Widget added to stack", Toast.LENGTH_SHORT).show();
                break;
            }
            case TARGET_HEADER: {
                int oldHeader = preferences.getHeaderWidgetId();
                preferences.setHeaderWidgetId(widgetId);
                if (oldHeader >= 0 && oldHeader != widgetId) {
                    deleteWidgetIfUnreferenced(oldHeader);
                }
                refreshHeaderWidget(true);
                Toast.makeText(this, "Header widget added", Toast.LENGTH_SHORT).show();
                break;
            }
            case TARGET_SLOT_POPUP: {
                List<LauncherConfigModels.HomeSlot> slots = normalizedSlots();
                int oldPopupId = -1;
                boolean found = false;
                for (int i = 0; i < slots.size(); i++) {
                    LauncherConfigModels.HomeSlot slot = slots.get(i);
                    if (slot.slotId == slotId) {
                        oldPopupId = slot.doubleTapWidgetId;
                        slots.set(i, new LauncherConfigModels.HomeSlot(
                            slot.slotId, slot.type, slot.primaryComponent,
                            slot.doubleTapComponent, widgetId, slot.folderId));
                        found = true;
                        break;
                    }
                }
                if (!found) {
                    widgetController.deleteWidgetId(widgetId);
                    Toast.makeText(this, "Slot unavailable", Toast.LENGTH_SHORT).show();
                    return;
                }
                preferences.setHomeSlots(slots);
                if (oldPopupId >= 0 && oldPopupId != widgetId) {
                    deleteWidgetIfUnreferenced(oldPopupId);
                }
                refreshHomeData();
                Toast.makeText(this, "Popup widget set", Toast.LENGTH_SHORT).show();
                break;
            }
            default:
                widgetController.deleteWidgetId(widgetId);
                break;
        }
    }

    private String uniqueStackId() {
        Set<String> existing = new HashSet<>();
        for (LauncherConfigModels.WidgetStackData stack : preferences.getWidgetStacks()) {
            if (stack != null) {
                existing.add(stack.stackId);
            }
        }
        long base = System.currentTimeMillis();
        String candidate = "stack_" + base;
        int suffix = stackCounter++;
        while (existing.contains(candidate)) {
            candidate = "stack_" + base + "_" + suffix;
            suffix = stackCounter++;
        }
        return candidate;
    }

    private void cycleStack(String stackId, int newIndex) {
        if (destroyed || stackId == null) {
            return;
        }
        List<LauncherConfigModels.WidgetStackData> updated = new ArrayList<>();
        boolean changed = false;
        for (LauncherConfigModels.WidgetStackData stack : preferences.getWidgetStacks()) {
            if (stack == null) {
                continue;
            }
            if (stack.stackId.equals(stackId)) {
                int clamped = Math.max(0, Math.min(newIndex, stack.appWidgetIds.size() - 1));
                updated.add(new LauncherConfigModels.WidgetStackData(
                    stack.stackId, stack.appWidgetIds, clamped, stack.heightDp));
                changed = true;
            } else {
                updated.add(stack);
            }
        }
        if (changed) {
            preferences.setWidgetStacks(updated);
            refreshWidgetPage();
        }
    }

    private void removeWidgetFromStack(String stackId, int widgetId) {
        if (destroyed || stackId == null) {
            return;
        }
        List<LauncherConfigModels.WidgetStackData> updated = new ArrayList<>();
        for (LauncherConfigModels.WidgetStackData stack : preferences.getWidgetStacks()) {
            if (stack == null) {
                continue;
            }
            if (stack.stackId.equals(stackId)) {
                List<Integer> remaining = new ArrayList<>(stack.appWidgetIds);
                remaining.remove(Integer.valueOf(widgetId));
                if (!remaining.isEmpty()) {
                    updated.add(new LauncherConfigModels.WidgetStackData(
                        stack.stackId, remaining,
                        Math.min(stack.activeIndex, remaining.size() - 1), stack.heightDp));
                }
            } else {
                updated.add(stack);
            }
        }
        preferences.setWidgetStacks(updated);
        if (widgetId >= 0) {
            deleteWidgetIfUnreferenced(widgetId);
        }
        refreshWidgetPage();
        Toast.makeText(this, "Widget removed", Toast.LENGTH_SHORT).show();
    }

    private void removeStack(String stackId) {
        if (destroyed || stackId == null) {
            return;
        }
        List<LauncherConfigModels.WidgetStackData> updated = new ArrayList<>();
        Set<Integer> removedIds = new HashSet<>();
        for (LauncherConfigModels.WidgetStackData stack : preferences.getWidgetStacks()) {
            if (stack == null) {
                continue;
            }
            if (stack.stackId.equals(stackId)) {
                for (Integer id : stack.appWidgetIds) {
                    if (id != null && id >= 0) {
                        removedIds.add(id);
                    }
                }
            } else {
                updated.add(stack);
            }
        }
        preferences.setWidgetStacks(updated);
        for (Integer id : removedIds) {
            if (id != null) {
                deleteWidgetIfUnreferenced(id);
            }
        }
        refreshWidgetPage();
        Toast.makeText(this, "Widget removed", Toast.LENGTH_SHORT).show();
    }

    private void trackDialog(Dialog dialog) {
        if (activeDialog != null && activeDialog.isShowing()) {
            activeDialog.dismiss();
        }
        activeDialog = dialog;
        if (dialog != null) {
            dialog.setOnDismissListener(d -> {
                if (activeDialog == d) {
                    activeDialog = null;
                }
            });
        }
    }

    private void showHeaderWidgetDialog() {
        if (destroyed) {
            return;
        }
        int headerId = preferences.getHeaderWidgetId();
        if (headerId < 0) {
            return;
        }
        LinearLayout card = UiFactory.card(this);
        card.setBackground(UiFactory.amoledCard(this));
        card.addView(UiFactory.text(this, "Header widget", UiFactory.COLOR_TEXT, 17f, true));
        TextView replace = UiFactory.listRow(this, "Replace widget");
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowParams.topMargin = UiFactory.dp(this, 10f);
        replace.setLayoutParams(rowParams);
        replace.setOnClickListener(view -> {
            dismissActiveDialog();
            startAddWidget(TARGET_HEADER, "", -1);
        });
        card.addView(replace);
        TextView remove = UiFactory.listRow(this, "Remove widget");
        LinearLayout.LayoutParams removeParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        removeParams.topMargin = UiFactory.dp(this, 6f);
        remove.setLayoutParams(removeParams);
        remove.setOnClickListener(view -> {
            dismissActiveDialog();
            preferences.setHeaderWidgetId(-1);
            deleteWidgetIfUnreferenced(headerId);
            refreshHeaderWidget(true);
            Toast.makeText(this, "Widget removed", Toast.LENGTH_SHORT).show();
        });
        card.addView(remove);
        Button cancel = UiFactory.secondaryButton(this, "Cancel");
        LinearLayout.LayoutParams cancelParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cancelParams.topMargin = UiFactory.dp(this, 10f);
        cancel.setLayoutParams(cancelParams);
        cancel.setOnClickListener(view -> dismissActiveDialog());
        card.addView(cancel);
        Dialog dialog = UiFactory.createAmoledDialog(this, card);
        dialog.setCanceledOnTouchOutside(true);
        trackDialog(dialog);
        dialog.show();
    }

    private void dismissActiveDialog() {
        if (activeDialog != null && activeDialog.isShowing()) {
            activeDialog.dismiss();
        }
        activeDialog = null;
    }

    private void showPopupWidgetDialog(int appWidgetId) {
        if (destroyed || appWidgetId < 0) {
            return;
        }
        if (activePopupWidgetDialog != null && activePopupWidgetDialog.isShowing()) {
            activePopupWidgetDialog.dismiss();
        }
        LinearLayout card = UiFactory.card(this);
        card.setBackground(UiFactory.amoledCard(this));
        card.addView(UiFactory.text(this, "Popup widget", UiFactory.COLOR_TEXT, 17f, true));
        FrameLayout hostContainer = new FrameLayout(this);
        LinearLayout.LayoutParams hostParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        hostParams.topMargin = UiFactory.dp(this, 10f);
        hostContainer.setLayoutParams(hostParams);
        AppWidgetHostView hostView = widgetController.createHostView(appWidgetId);
        if (hostView != null) {
            hostContainer.addView(hostView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT));
        } else {
            TextView unavailable = UiFactory.text(
                this, "Widget unavailable", UiFactory.COLOR_TEXT_SECONDARY, 13f, false);
            unavailable.setPadding(
                UiFactory.dp(this, 8f), UiFactory.dp(this, 16f),
                UiFactory.dp(this, 8f), UiFactory.dp(this, 16f));
            hostContainer.addView(unavailable, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT));
        }
        card.addView(hostContainer);
        Button close = UiFactory.secondaryButton(this, "Close");
        LinearLayout.LayoutParams closeParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        closeParams.topMargin = UiFactory.dp(this, 10f);
        close.setLayoutParams(closeParams);
        card.addView(close);
        final Dialog dialog = UiFactory.createAmoledDialog(this, card);
        dialog.setCanceledOnTouchOutside(true);
        close.setOnClickListener(view -> dialog.dismiss());
        dialog.setOnDismissListener(d -> {
            if (hostView != null && hostView.getParent() instanceof ViewGroup) {
                ((ViewGroup) hostView.getParent()).removeView(hostView);
            }
            hostContainer.removeAllViews();
            if (activePopupWidgetDialog == d) {
                activePopupWidgetDialog = null;
            }
        });
        activePopupWidgetDialog = dialog;
        dialog.show();
    }

    // ------------------------------------------------------------------
    // Activity results and lifecycle
    // ------------------------------------------------------------------

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQ_BIND) {
            if (pendingAllocatedWidgetId < 0) {
                return;
            }
            if (resultCode == RESULT_OK) {
                proceedAfterBind(pendingAllocatedWidgetId);
            } else {
                failPendingWidget("Widget not added");
            }
        } else if (requestCode == REQ_CONFIGURE) {
            if (pendingAllocatedWidgetId < 0) {
                return;
            }
            if (resultCode == RESULT_OK) {
                onWidgetBindSucceeded(pendingAllocatedWidgetId);
            } else {
                failPendingWidget("Widget not configured");
            }
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        try {
            widgetController.startListening();
        } catch (RuntimeException ignored) {
            // Host service unavailable; widgets stay unavailable safely.
        }
        registerAlarmReceiver();
        WindowManager windowManager = getWindowManager();
        if (blurEnabledListener == null && windowManager != null) {
            blurEnabledListener = WallpaperBlurHelper.addCrossWindowBlurListener(
                windowManager, () -> {
                    if (!destroyed) {
                        applyBlur();
                    }
                });
        }
        refreshHeaderWidget(true);
        refreshWidgetPage();
    }

    @Override
    protected void onResume() {
        super.onResume();
        applyImmersiveMode();
        refreshAlarmUi();
        if (homePageView != null) {
            homePageView.refreshDateLine();
        }
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && !destroyed) {
            applyImmersiveMode();
        }
    }

    @Override
    protected void onStop() {
        if (appPageView != null) {
            appPageView.lockHiddenTab();
        }
        unregisterAlarmReceiver();
        removeBlurListener();
        try {
            widgetController.stopListening();
        } catch (RuntimeException ignored) {
            // Already stopped or host unavailable.
        }
        super.onStop();
    }

    private void registerAlarmReceiver() {
        if (alarmReceiverRegistered || destroyed) {
            return;
        }
        try {
            IntentFilter filter = new IntentFilter(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(alarmReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
            } else {
                registerReceiver(alarmReceiver, filter);
            }
            alarmReceiverRegistered = true;
        } catch (RuntimeException ignored) {
            alarmReceiverRegistered = false;
        }
    }

    private void unregisterAlarmReceiver() {
        if (!alarmReceiverRegistered) {
            return;
        }
        try {
            unregisterReceiver(alarmReceiver);
        } catch (RuntimeException ignored) {
            // Already unregistered.
        }
        alarmReceiverRegistered = false;
    }

    private void removeBlurListener() {
        if (blurEnabledListener != null) {
            WallpaperBlurHelper.removeCrossWindowBlurListener(
                getWindowManager(), blurEnabledListener);
            blurEnabledListener = null;
        }
    }

    private void registerBackCallback() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ApiCapabilities.supportsPredictiveBackApi(Build.VERSION.SDK_INT)) {
            backCallback = this::handleBackPressed;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, backCallback);
        }
    }

    private void unregisterBackCallback() {
        if (backCallback != null
                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ApiCapabilities.supportsPredictiveBackApi(Build.VERSION.SDK_INT)) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCallback);
        }
        backCallback = null;
    }

    /*
     * Narrow platform-only suppression: OnBackInvokedCallback is registered when
     * ApiCapabilities.supportsPredictiveBackApi (API 33+) above, and this deprecated
     * hook exists solely for API 31-32 where OnBackInvokedDispatcher does not exist.
     * Lint's GestureBackNavigation check does not model per-API-tier platform
     * callbacks (AndroidX is forbidden here).
     */
    @Override
    @SuppressLint("GestureBackNavigation")
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        handleBackPressed();
    }

    private void handleBackPressed() {
        if (destroyed) {
            return;
        }
        if (dismissVisibleDialog()) {
            return;
        }
        if (searchOverlay != null && searchOverlay.isShowing()) {
            searchOverlay.hide();
            return;
        }
        if (homePageView != null && homePageView.isEditMode()) {
            homePageView.setEditMode(false);
            editMode = false;
            return;
        }
        if (snapPageLayout != null
                && snapPageLayout.getCurrentPageId() != HomeLayoutMath.PageId.HOME) {
            goToPage(HomeLayoutMath.PageId.HOME);
            return;
        }
        // A clean Home surface consumes back silently and never finishes HOME.
    }

    private boolean dismissVisibleDialog() {
        if (activeDialog != null && activeDialog.isShowing()) {
            activeDialog.dismiss();
            return true;
        }
        if (activeSlotEditorDialog != null && activeSlotEditorDialog.isShowing()) {
            activeSlotEditorDialog.dismiss();
            return true;
        }
        if (activeFolderDialog != null && activeFolderDialog.isShowing()) {
            activeFolderDialog.dismiss();
            return true;
        }
        if (activePopupWidgetDialog != null && activePopupWidgetDialog.isShowing()) {
            activePopupWidgetDialog.dismiss();
            return true;
        }
        return appPageView != null && appPageView.dismissActiveDialog();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        if (snapPageLayout != null && snapPageLayout.getCurrentPageId() != null) {
            outState.putString(STATE_PAGE_ID, snapPageLayout.getCurrentPageId().name());
        }
        outState.putBoolean(STATE_EDIT_MODE,
            editMode || (homePageView != null && homePageView.isEditMode()));
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        updateContentWidth();
        if (homePageView != null) {
            homePageView.requestLayout();
            if (homePageView.getParent() instanceof ViewGroup) {
                ((ViewGroup) homePageView.getParent()).requestLayout();
            }
        }
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (destroyed || !IconRenderMath.shouldEvictIconCacheOnTrim(level)) {
            return;
        }
        if (homePageView != null) {
            homePageView.clearBindings();
        }
        if (appPageView != null) {
            appPageView.clearBindings();
        }
        if (searchOverlay != null) {
            searchOverlay.clearBindings();
        }
        if (iconRenderer != null) {
            iconRenderer.evictCache();
            iconRenderer.onTrimMemory(level);
        }
        if (homePageView != null) {
            homePageView.reloadIcons();
        }
        if (appPageView != null) {
            appPageView.reloadIcons();
        }
        if (searchOverlay != null) {
            searchOverlay.reloadIcons();
        }
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        if (preferences != null && preferenceListener != null) {
            preferences.unregisterListener(preferenceListener);
        }
        preferenceListener = null;
        unregisterBackCallback();
        unregisterAlarmReceiver();
        removeBlurListener();
        if (pendingAllocatedWidgetId >= 0 && widgetController != null) {
            widgetController.deleteWidgetId(pendingAllocatedWidgetId);
        }
        resetPendingWidget();
        dismissActiveDialog();
        if (activePopupWidgetDialog != null && activePopupWidgetDialog.isShowing()) {
            activePopupWidgetDialog.dismiss();
        }
        activePopupWidgetDialog = null;
        if (activeSlotEditorDialog != null) {
            activeSlotEditorDialog.dismiss();
        }
        activeSlotEditorDialog = null;
        if (activeFolderDialog != null) {
            activeFolderDialog.dismiss();
        }
        activeFolderDialog = null;
        if (homePageView != null) {
            homePageView.clearBindings();
            homePageView.setHeaderWidgetView((View) null);
        }
        if (appPageView != null) {
            appPageView.clearBindings();
        }
        if (widgetPageView != null) {
            widgetPageView.clearBindings();
        }
        if (searchOverlay != null) {
            searchOverlay.clearBindings();
        }
        if (iconRenderer != null) {
            iconRenderer.evictCache();
            iconRenderer.shutdown();
        }
        if (widgetController != null) {
            widgetController.destroy();
        }
        if (appCatalog != null) {
            appCatalog.destroy();
        }
        super.onDestroy();
    }
}
