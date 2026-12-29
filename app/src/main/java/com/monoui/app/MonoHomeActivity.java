package com.monoui.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.AbsListView;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextClock;
import android.widget.TextView;
import android.widget.Toast;

import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import com.monoui.app.core.AppCatalog;
import com.monoui.app.core.AppCatalogFilter;
import com.monoui.app.core.IconGrayscaleRenderer;
import com.monoui.app.core.IconRenderMath;
import com.monoui.app.core.MonoPreferences;
import com.monoui.app.core.ShortcutPinHelper;
import com.monoui.app.core.SystemSettingsNavigator;
import com.monoui.app.core.WallpaperMath;
import com.monoui.app.ui.UiFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * B&W Home launcher: translucent AMOLED scrim over the real wallpaper, minimalist
 * TextClock, favorites dock (icons or stacked text), swipe-up app drawer with live
 * search, favorites cap of six, optional pinned B&W shortcuts, and predictive back
 * that always consumes back without finishing the HOME activity.
 */
public class MonoHomeActivity extends Activity {

    private static final float SECTION_MARGIN_DP = 8f;
    private static final float CLOCK_TOP_DP = 64f;
    private static final float CLOCK_TEXT_SP = 64f;
    private static final float DATE_TEXT_SP = 14f;
    private static final float SEARCH_HEIGHT_DP = 56f;
    private static final float SEARCH_RADIUS_DP = 28f;
    private static final float SEARCH_MARGIN_H_DP = 16f;
    private static final float SEARCH_BOTTOM_DP = 20f;
    private static final float DRAWER_PADDING_DP = 12f;
    private static final float DRAWER_SEARCH_RADIUS_DP = 12f;
    private static final float DRAWER_LIST_TOP_DP = 10f;
    private static final float ICON_VIEW_DP = 40f;
    private static final float ICON_TARGET_DP = 40f;
    private static final float ROW_MIN_HEIGHT_DP = 56f;
    private static final float DOCK_LABEL_SP = 11f;
    private static final float DOCK_TEXT_SP = 18f;
    private static final float SWIPE_DISTANCE_DP = 56f;
    private static final float SWIPE_VELOCITY_DP = 150f;
    private static final float HEADER_PADDING_TOP_DP = 14f;
    private static final float HEADER_PADDING_BOTTOM_DP = 6f;
    private static final float HEADER_PADDING_H_DP = 6f;
    private static final float TEXT_PLACEHOLDER_RADIUS_DP = 12f;
    private static final float PLACEHOLDER_STROKE_DP = 1f;

    private static final int TYPE_HEADER = 0;
    private static final int TYPE_APP = 1;
    private static final int MAX_FAVORITES = AppCatalogFilter.MAX_FAVORITES;
    private static final int SCRIM_COLOR_MAX = 85;
    private static final int SCRIM_MIN = 0;

    private MonoPreferences preferences;
    private SharedPreferences.OnSharedPreferenceChangeListener preferenceListener;
    private AppCatalog appCatalog;
    private IconGrayscaleRenderer iconRenderer;
    private Handler mainHandler;
    private GestureDetector gestureDetector;
    private OnBackInvokedCallback backCallback;
    private boolean destroyed;

    private List<AppCatalogFilter.AppRecord> allApps = new ArrayList<>();
    private final Map<String, AppCatalogFilter.AppRecord> appByKey = new HashMap<>();
    private List<AppCatalogFilter.AppRecord> filteredApps = new ArrayList<>();
    private final List<Row> rows = new ArrayList<>();
    private List<String> favoriteKeys = new ArrayList<>();
    private boolean catalogLoaded;
    private IconRenderMath.IconVisualStyle iconStyle = IconRenderMath.IconVisualStyle.MONO_LIGHT;
    private boolean showClock = true;
    private boolean autoLaunchSingleMatch;
    private int scrimPercent = 45;
    private int iconPx;
    private float swipeDistancePx;
    private float swipeVelocityPx;

    private boolean drawerOpen;
    private boolean isUpdatingSearch;
    private boolean autoLaunchInFlight;
    private boolean isSavingFavorites;
    private String currentQuery = "";

    private FrameLayout root;
    private View scrimView;
    private FrameLayout insetsHost;
    private FrameLayout homeColumn;
    private FrameLayout drawerLayer;
    private LinearLayout drawerColumn;
    private LinearLayout dockContainer;
    private View clockGroup;
    private TextView dateLine;
    private EditText searchInput;
    private ListView appList;
    private TextView emptyView;
    private DrawerAdapter drawerAdapter;
    private AlertDialog activeDialog;
    private final List<ImageView> dockIconViews = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            setDecorFitsSystemWindowsCompat();
        }
        destroyed = false;
        preferences = new MonoPreferences(this);
        mainHandler = new Handler(Looper.getMainLooper());
        iconStyle = preferences.getIconStyle();
        showClock = preferences.getShowClock();
        autoLaunchSingleMatch = preferences.getAutoLaunchSingleMatch();
        scrimPercent = preferences.getHomeScrimPercent();
        favoriteKeys = preferences.getFavoriteKeys();
        iconPx = IconRenderMath.computeIconPixelSize(
            getResources().getDisplayMetrics().density, ICON_TARGET_DP);
        swipeDistancePx = UiFactory.dp(this, SWIPE_DISTANCE_DP);
        swipeVelocityPx = UiFactory.dp(this, SWIPE_VELOCITY_DP);
        iconRenderer = new IconGrayscaleRenderer(this);

        buildUi();
        setContentView(root);
        installInsets();
        buildGestureDetector();
        registerBackCallback();
        registerPreferenceListener();

        WindowInsetsController controller = getWindow().getInsetsController();
        if (controller != null) {
            controller.setSystemBarsAppearance(
                0,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS);
        }

        refreshDateLine();
        updateScrimColor();
        updateClockVisibility();
        updateColumnWidths();
        rebuildDock();
        refreshDrawerData();

        appCatalog = new AppCatalog(this, new AppCatalog.Listener() {
            @Override
            public void onCatalogUpdated(List<AppCatalogFilter.AppRecord> apps) {
                MonoHomeActivity.this.onCatalogUpdated(apps);
            }

            @Override
            public void onCatalogLoadFailed() {
                MonoHomeActivity.this.onCatalogLoadFailed();
            }
        });
    }

    @SuppressWarnings("deprecation")
    private void setDecorFitsSystemWindowsCompat() {
        getWindow().setDecorFitsSystemWindows(false);
    }

    private void buildUi() {
        root = new FrameLayout(this);

        scrimView = new View(this);
        scrimView.setBackgroundColor(Color.argb(
            WallpaperMath.clampScrimAlpha(scrimPercent), 0, 0, 0));
        root.addView(scrimView, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        insetsHost = new FrameLayout(this);
        root.addView(insetsHost, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        insetsHost.addOnLayoutChangeListener((view, left, top, right, bottom,
                oldLeft, oldTop, oldRight, oldBottom) -> updateColumnWidths());

        homeColumn = new FrameLayout(this);
        FrameLayout.LayoutParams homeParams = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
        homeParams.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        homeColumn.setLayoutParams(homeParams);

        TextView gearPill = UiFactory.actionPill(this, "\u22EE");
        gearPill.setTextSize(TypedValue.COMPLEX_UNIT_PX, UiFactory.sp(this, 20f));
        gearPill.setContentDescription("Open MonoUI Studio");
        gearPill.setOnClickListener(view -> openStudio());
        FrameLayout.LayoutParams gearParams = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        gearParams.gravity = Gravity.TOP | Gravity.END;
        int gearMargin = UiFactory.dp(this, SECTION_MARGIN_DP);
        gearParams.topMargin = gearMargin;
        gearParams.setMarginEnd(gearMargin);
        homeColumn.addView(gearPill, gearParams);

        LinearLayout clockColumn = new LinearLayout(this);
        clockColumn.setOrientation(LinearLayout.VERTICAL);
        clockColumn.setGravity(Gravity.CENTER_HORIZONTAL);

        TextClock clock = new TextClock(this);
        clock.setFormat12Hour("h:mm");
        clock.setFormat24Hour("HH:mm");
        clock.setTextColor(Color.WHITE);
        clock.setTextSize(TypedValue.COMPLEX_UNIT_PX, UiFactory.sp(this, CLOCK_TEXT_SP));
        clock.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        clock.setGravity(Gravity.CENTER);
        clockColumn.addView(clock, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        dateLine = UiFactory.text(this, "", 0xD9FFFFFF, DATE_TEXT_SP, false);
        dateLine.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams dateParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        dateParams.topMargin = UiFactory.dp(this, 2f);
        dateLine.setLayoutParams(dateParams);
        clockColumn.addView(dateLine);

        FrameLayout.LayoutParams clockParams = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        clockParams.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        clockParams.topMargin = UiFactory.dp(this, CLOCK_TOP_DP);
        clockGroup = clockColumn;
        clockGroup.setLayoutParams(clockParams);
        homeColumn.addView(clockGroup);

        dockContainer = new LinearLayout(this);
        dockContainer.setOrientation(LinearLayout.VERTICAL);
        dockContainer.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams dockParams = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        dockParams.gravity = Gravity.CENTER;
        int dockMargin = UiFactory.dp(this, DRAWER_PADDING_DP);
        dockParams.setMarginStart(dockMargin);
        dockParams.setMarginEnd(dockMargin);
        dockContainer.setLayoutParams(dockParams);
        homeColumn.addView(dockContainer);

        LinearLayout searchPill = new LinearLayout(this);
        searchPill.setOrientation(LinearLayout.HORIZONTAL);
        searchPill.setGravity(Gravity.CENTER_VERTICAL);
        searchPill.setMinimumHeight(UiFactory.dp(this, SEARCH_HEIGHT_DP));
        searchPill.setBackground(UiFactory.roundedStroke(
            this, 0xCC111111, 0xFF3A3A3A, PLACEHOLDER_STROKE_DP, SEARCH_RADIUS_DP));
        int searchPadH = UiFactory.dp(this, 20f);
        int searchPadV = UiFactory.dp(this, 8f);
        searchPill.setPadding(searchPadH, searchPadV, searchPadH, searchPadV);
        searchPill.setClickable(true);
        searchPill.setFocusable(true);
        searchPill.setContentDescription("Search all apps");
        searchPill.setOnClickListener(view -> openDrawer());

        TextView searchLabel = UiFactory.text(this, "Search apps...", 0xD9FFFFFF, 15f, false);
        searchLabel.setLayoutParams(new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        searchLabel.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        searchPill.addView(searchLabel);

        TextView chevron = UiFactory.text(this, "\u2303", Color.WHITE, 18f, true);
        chevron.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        searchPill.addView(chevron);

        FrameLayout.LayoutParams searchParams = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT);
        searchParams.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        int searchMargin = UiFactory.dp(this, SEARCH_MARGIN_H_DP);
        searchParams.setMarginStart(searchMargin);
        searchParams.setMarginEnd(searchMargin);
        searchParams.bottomMargin = UiFactory.dp(this, SEARCH_BOTTOM_DP);
        searchPill.setLayoutParams(searchParams);
        homeColumn.addView(searchPill);
        insetsHost.addView(homeColumn);

        drawerLayer = new FrameLayout(this);
        drawerLayer.setBackgroundColor(0xF2000000);
        drawerLayer.setVisibility(View.GONE);
        drawerLayer.setLayoutParams(new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        drawerColumn = new LinearLayout(this);
        drawerColumn.setOrientation(LinearLayout.VERTICAL);
        int drawerPad = UiFactory.dp(this, DRAWER_PADDING_DP);
        drawerColumn.setPadding(drawerPad, drawerPad, drawerPad, drawerPad);
        FrameLayout.LayoutParams drawerColumnParams = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
        drawerColumnParams.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        drawerColumn.setLayoutParams(drawerColumnParams);

        LinearLayout searchRow = new LinearLayout(this);
        searchRow.setOrientation(LinearLayout.HORIZONTAL);
        searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.setBaselineAligned(false);
        searchRow.setLayoutParams(new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        searchInput = new EditText(this);
        searchInput.setSingleLine(true);
        searchInput.setHint("Search apps...");
        searchInput.setHintTextColor(UiFactory.COLOR_TEXT_SECONDARY);
        searchInput.setTextColor(UiFactory.COLOR_TEXT);
        searchInput.setTextSize(TypedValue.COMPLEX_UNIT_PX, UiFactory.sp(this, 16f));
        searchInput.setInputType(InputType.TYPE_CLASS_TEXT
            | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        searchInput.setImeOptions(EditorInfo.IME_ACTION_GO);
        searchInput.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        searchInput.setMinimumHeight(UiFactory.dp(this, ROW_MIN_HEIGHT_DP));
        int inputPadH = UiFactory.dp(this, 14f);
        int inputPadV = UiFactory.dp(this, 10f);
        searchInput.setPadding(inputPadH, inputPadV, inputPadH, inputPadV);
        searchInput.setBackground(UiFactory.roundedStroke(
            this, UiFactory.COLOR_SURFACE, UiFactory.COLOR_BORDER,
            PLACEHOLDER_STROKE_DP, DRAWER_SEARCH_RADIUS_DP));
        searchInput.setLayoutParams(new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                if (isUpdatingSearch || destroyed) {
                    return;
                }
                currentQuery = s != null ? s.toString() : "";
                refreshDrawerData();
                maybeAutoLaunchSingleMatch();
            }
        });
        searchInput.setOnEditorActionListener((view, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_GO
                    || actionId == EditorInfo.IME_ACTION_DONE
                    || actionId == EditorInfo.IME_ACTION_SEARCH) {
                launchTopMatch();
                return true;
            }
            return false;
        });
        searchRow.addView(searchInput);

        TextView closePill = UiFactory.actionPill(this, "Close");
        closePill.setTextSize(TypedValue.COMPLEX_UNIT_PX, UiFactory.sp(this, 12f));
        closePill.setContentDescription("Close app drawer");
        closePill.setOnClickListener(view -> closeDrawer(true));
        LinearLayout.LayoutParams closeParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        closeParams.setMarginStart(UiFactory.dp(this, 8f));
        closePill.setLayoutParams(closeParams);
        searchRow.addView(closePill);
        drawerColumn.addView(searchRow);

        FrameLayout listHost = new FrameLayout(this);
        LinearLayout.LayoutParams listHostParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        listHostParams.topMargin = UiFactory.dp(this, DRAWER_LIST_TOP_DP);
        listHost.setLayoutParams(listHostParams);

        emptyView = UiFactory.text(
            this, "No matching apps", UiFactory.COLOR_TEXT_SECONDARY, 13f, false);
        emptyView.setGravity(Gravity.CENTER);
        listHost.addView(emptyView, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        appList = new ListView(this);
        appList.setDivider(null);
        appList.setDividerHeight(0);
        appList.setVerticalScrollBarEnabled(false);
        appList.setClipToPadding(false);
        int listPadBottom = UiFactory.dp(this, 16f);
        appList.setPadding(0, 0, 0, listPadBottom);
        appList.setLayoutParams(new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        appList.setOnItemClickListener((parent, view, position, id) -> {
            Row row = rowAt(position);
            if (row != null && row.type == TYPE_APP && row.app != null) {
                launchAppFromUi(row.app, true);
            }
        });
        appList.setOnItemLongClickListener((parent, view, position, id) -> {
            Row row = rowAt(position);
            if (row != null && row.type == TYPE_APP && row.app != null) {
                showAppActionsDialog(row.app);
                return true;
            }
            return false;
        });
        drawerAdapter = new DrawerAdapter();
        appList.setAdapter(drawerAdapter);
        appList.setEmptyView(emptyView);
        listHost.addView(appList);
        drawerColumn.addView(listHost);

        drawerLayer.addView(drawerColumn);
        insetsHost.addView(drawerLayer);
    }

    private void installInsets() {
        insetsHost.setOnApplyWindowInsetsListener((view, insets) -> {
            Insets bars = insets.getInsets(
                WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            updateColumnWidths();
            return insets;
        });
        root.requestApplyInsets();
    }

    private void updateColumnWidths() {
        if (insetsHost == null) {
            return;
        }
        int available = insetsHost.getWidth()
            - insetsHost.getPaddingLeft() - insetsHost.getPaddingRight();
        if (available <= 0) {
            return;
        }
        int targetWidth = UiFactory.cappedContentWidth(this, available);
        applyColumnWidth(homeColumn, targetWidth);
        applyColumnWidth(drawerColumn, targetWidth);
    }

    private static void applyColumnWidth(View column, int width) {
        if (column == null) {
            return;
        }
        ViewGroup.LayoutParams params = column.getLayoutParams();
        if (params != null && params.width != width) {
            params.width = width;
            column.setLayoutParams(params);
        }
    }

    private void buildGestureDetector() {
        gestureDetector = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDown(MotionEvent event) {
                return true;
            }

            @Override
            public boolean onFling(MotionEvent first, MotionEvent second,
                    float velocityX, float velocityY) {
                if (drawerOpen || first == null || second == null) {
                    return false;
                }
                float upwardDistance = first.getY() - second.getY();
                if (upwardDistance > swipeDistancePx && velocityY < -swipeVelocityPx) {
                    openDrawer();
                    return true;
                }
                return false;
            }
        });
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        if (!drawerOpen && gestureDetector != null) {
            gestureDetector.onTouchEvent(event);
        }
        return super.dispatchTouchEvent(event);
    }

    private void registerBackCallback() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            backCallback = this::handleBackPressed;
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT, backCallback);
        }
    }

    private void unregisterBackCallback() {
        if (backCallback != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(backCallback);
        }
        backCallback = null;
    }

    private void handleBackPressed() {
        if (drawerOpen) {
            closeDrawer(true);
        }
        // A clean Home surface silently consumes back and never finishes the HOME activity.
    }

    /*
     * Narrow platform-only suppression: OnBackInvokedCallback is registered for
     * API 33+ above, and this deprecated hook exists solely for API 31-32 where
     * OnBackInvokedDispatcher does not exist. Lint's GestureBackNavigation check
     * does not model per-API-tier platform callbacks (AndroidX is forbidden here).
     */
    @Override
    @SuppressLint("GestureBackNavigation")
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        // API 33+ uses OnBackInvokedCallback above; this legacy hook covers API 31-32 only.
        handleBackPressed();
    }

    private void openDrawer() {
        if (drawerOpen || destroyed) {
            return;
        }
        drawerOpen = true;
        refreshDrawerData();
        if (drawerLayer != null) {
            drawerLayer.setVisibility(View.VISIBLE);
        }
        if (homeColumn != null) {
            homeColumn.setVisibility(View.GONE);
        }
        updateColumnWidths();
    }

    private void closeDrawer(boolean clearSearch) {
        drawerOpen = false;
        if (drawerLayer != null) {
            drawerLayer.setVisibility(View.GONE);
        }
        if (homeColumn != null) {
            homeColumn.setVisibility(View.VISIBLE);
        }
        if (clearSearch) {
            clearSearch();
        }
        hideSoftKeyboard();
    }

    private void clearSearch() {
        currentQuery = "";
        if (searchInput != null && searchInput.getText().length() > 0) {
            isUpdatingSearch = true;
            searchInput.setText("");
            isUpdatingSearch = false;
        }
        refreshDrawerData();
    }

    private void hideSoftKeyboard() {
        if (searchInput == null) {
            return;
        }
        InputMethodManager manager = getSystemService(InputMethodManager.class);
        if (manager != null) {
            manager.hideSoftInputFromWindow(searchInput.getWindowToken(), 0);
        }
    }

    private void refreshDrawerData() {
        filteredApps = AppCatalogFilter.filterByQuery(allApps, currentQuery);
        rows.clear();
        String lastHeader = null;
        for (AppCatalogFilter.AppRecord app : filteredApps) {
            String header = AppCatalogFilter.bucketHeaderFor(app.label);
            if (lastHeader == null || !header.equals(lastHeader)) {
                rows.add(Row.header(header));
                lastHeader = header;
            }
            rows.add(Row.app(app));
        }
        if (drawerAdapter != null) {
            drawerAdapter.notifyDataSetChanged();
        }
    }

    private void maybeAutoLaunchSingleMatch() {
        if (!autoLaunchSingleMatch || autoLaunchInFlight || !drawerOpen) {
            return;
        }
        if (currentQuery == null || currentQuery.trim().isEmpty()) {
            return;
        }
        if (filteredApps.size() != 1) {
            return;
        }
        AppCatalogFilter.AppRecord match = filteredApps.get(0);
        autoLaunchInFlight = true;
        try {
            launchAppFromUi(match, true);
        } finally {
            autoLaunchInFlight = false;
        }
    }

    private void launchTopMatch() {
        if (filteredApps.isEmpty()) {
            Toast.makeText(this, "No matching apps", Toast.LENGTH_SHORT).show();
            return;
        }
        launchAppFromUi(filteredApps.get(0), true);
    }

    private boolean launchAppFromUi(AppCatalogFilter.AppRecord app, boolean closeDrawer) {
        boolean launched = AppCatalog.launchApp(this, app);
        if (!launched) {
            Toast.makeText(this, "Could not open app", Toast.LENGTH_SHORT).show();
            return false;
        }
        if (closeDrawer) {
            closeDrawer(true);
        }
        return true;
    }

    private Row rowAt(int position) {
        if (position < 0 || position >= rows.size()) {
            return null;
        }
        return rows.get(position);
    }

    private void onCatalogUpdated(List<AppCatalogFilter.AppRecord> apps) {
        if (destroyed) {
            return;
        }
        allApps = apps != null
            ? AppCatalogFilter.sortAlphabetically(apps)
            : new ArrayList<>();
        appByKey.clear();
        Set<String> installedKeys = new HashSet<>();
        for (AppCatalogFilter.AppRecord app : allApps) {
            appByKey.put(app.componentKey, app);
            installedKeys.add(app.componentKey);
        }
        catalogLoaded = true;
        List<String> normalized = AppCatalogFilter.normalizeFavoritesOnCatalogResult(
            favoriteKeys, installedKeys, true, MAX_FAVORITES);
        if (!normalized.equals(favoriteKeys)) {
            saveFavoriteKeys(normalized);
        } else {
            rebuildDock();
        }
        refreshDrawerData();
    }

    private void onCatalogLoadFailed() {
        if (destroyed) {
            return;
        }
        // Failed refreshes must never wipe favorites; AppCatalog retains its last snapshot.
        List<String> preserved = AppCatalogFilter.normalizeFavoritesOnCatalogResult(
            favoriteKeys, appByKey.keySet(), false, MAX_FAVORITES);
        if (!preserved.equals(favoriteKeys)) {
            saveFavoriteKeys(preserved);
        }
        if (!catalogLoaded) {
            rebuildDock();
        }
    }

    private void saveFavoriteKeys(List<String> keys) {
        favoriteKeys = keys != null ? new ArrayList<>(keys) : new ArrayList<>();
        if (preferences != null) {
            isSavingFavorites = true;
            preferences.setFavoriteKeys(favoriteKeys);
            isSavingFavorites = false;
        }
        rebuildDock();
    }

    private void rebuildDock() {
        if (dockContainer == null) {
            return;
        }
        clearDockIconBindings();
        dockContainer.removeAllViews();
        List<AppCatalogFilter.AppRecord> favoriteApps = new ArrayList<>();
        for (String key : favoriteKeys) {
            AppCatalogFilter.AppRecord app = appByKey.get(key);
            if (app != null && favoriteApps.size() < MAX_FAVORITES) {
                favoriteApps.add(app);
            }
        }
        if (favoriteApps.isEmpty()) {
            TextView hint = UiFactory.text(
                this, "Pin up to 6 favorites from the drawer",
                UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
            hint.setGravity(Gravity.CENTER);
            int pad = UiFactory.dp(this, 8f);
            hint.setPadding(pad, pad, pad, pad);
            hint.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            dockContainer.addView(hint);
            return;
        }
        if (iconStyle == IconRenderMath.IconVisualStyle.TEXT_ONLY) {
            buildTextDock(favoriteApps);
        } else {
            buildIconDock(favoriteApps);
        }
    }

    private void buildTextDock(List<AppCatalogFilter.AppRecord> favoriteApps) {
        for (AppCatalogFilter.AppRecord app : favoriteApps) {
            TextView label = UiFactory.text(
                this, app.label, UiFactory.COLOR_TEXT, DOCK_TEXT_SP, false);
            label.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
            label.setGravity(Gravity.CENTER);
            label.setMaxLines(1);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setMinHeight(UiFactory.dp(this, ROW_MIN_HEIGHT_DP));
            int padH = UiFactory.dp(this, 8f);
            int padV = UiFactory.dp(this, 4f);
            label.setPadding(padH, padV, padH, padV);
            label.setOnClickListener(view -> launchAppFromUi(app, false));
            label.setOnLongClickListener(view -> {
                showAppActionsDialog(app);
                return true;
            });
            dockContainer.addView(label, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }
    }

    private void buildIconDock(List<AppCatalogFilter.AppRecord> favoriteApps) {
        LinearLayout dockRow = new LinearLayout(this);
        dockRow.setOrientation(LinearLayout.HORIZONTAL);
        dockRow.setGravity(Gravity.CENTER);
        dockRow.setBaselineAligned(false);
        dockRow.setLayoutParams(new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        int iconSize = UiFactory.dp(this, ICON_VIEW_DP);
        for (int i = 0; i < favoriteApps.size(); i++) {
            final AppCatalogFilter.AppRecord app = favoriteApps.get(i);
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setMinimumWidth(UiFactory.dp(this, ROW_MIN_HEIGHT_DP));
            item.setMinimumHeight(UiFactory.dp(this, ROW_MIN_HEIGHT_DP));
            item.setClickable(true);
            item.setFocusable(true);
            item.setContentDescription(app.label);
            int itemPad = UiFactory.dp(this, 4f);
            item.setPadding(itemPad, itemPad, itemPad, itemPad);
            item.setOnClickListener(view -> launchAppFromUi(app, false));
            item.setOnLongClickListener(view -> {
                showAppActionsDialog(app);
                return true;
            });
            LinearLayout.LayoutParams itemParams = new LinearLayout.LayoutParams(
                0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (i < favoriteApps.size() - 1) {
                itemParams.setMarginEnd(UiFactory.dp(this, 4f));
            }
            item.setLayoutParams(itemParams);

            FrameLayout iconFrame = new FrameLayout(this);

            TextView placeholder = UiFactory.text(
                this, IconRenderMath.buildFallbackInitial(app.label),
                UiFactory.COLOR_TEXT, 15f, true);
            placeholder.setGravity(Gravity.CENTER);
            placeholder.setBackground(UiFactory.roundedStroke(
                this, UiFactory.COLOR_SURFACE, UiFactory.COLOR_BORDER,
                PLACEHOLDER_STROKE_DP, TEXT_PLACEHOLDER_RADIUS_DP));
            placeholder.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            iconFrame.addView(placeholder, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

            ImageView icon = new ImageView(this);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            iconFrame.addView(icon, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
            dockIconViews.add(icon);
            LinearLayout.LayoutParams frameParams = new LinearLayout.LayoutParams(
                iconSize, iconSize);
            frameParams.gravity = Gravity.CENTER_HORIZONTAL;
            item.addView(iconFrame, frameParams);

            TextView label = UiFactory.text(
                this, app.label, UiFactory.COLOR_TEXT, DOCK_LABEL_SP, false);
            label.setGravity(Gravity.CENTER);
            label.setMaxLines(1);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            labelParams.topMargin = UiFactory.dp(this, 4f);
            label.setLayoutParams(labelParams);
            item.addView(label);

            String bindingKey = buildIconBindingKey(app, iconStyle, iconPx);
            bindIcon(icon, placeholder, app, iconStyle, iconPx, bindingKey);
            dockRow.addView(item);
        }
        dockContainer.addView(dockRow);
    }

    private void bindIcon(ImageView iconView, TextView placeholder,
            AppCatalogFilter.AppRecord app, IconRenderMath.IconVisualStyle style, int px,
            String bindingKey) {
        if (iconView == null || app == null) {
            return;
        }
        iconView.setTag(bindingKey);
        Bitmap cached = iconRenderer != null
            ? iconRenderer.getCachedIcon(app, style, px) : null;
        if (cached != null && !cached.isRecycled()) {
            iconView.setImageBitmap(cached);
            if (placeholder != null) {
                placeholder.setVisibility(View.INVISIBLE);
            }
            return;
        }
        iconView.setImageDrawable(null);
        if (placeholder != null) {
            placeholder.setText(IconRenderMath.buildFallbackInitial(app.label));
            placeholder.setVisibility(View.VISIBLE);
        }
        if (iconRenderer == null) {
            return;
        }
        iconRenderer.loadIcon(app, style, px, bitmap -> {
            if (destroyed) {
                return;
            }
            if (bindingKey == null || !bindingKey.equals(iconView.getTag())) {
                return;
            }
            if (bitmap == null || bitmap.isRecycled()) {
                return;
            }
            iconView.setImageBitmap(bitmap);
            if (placeholder != null) {
                placeholder.setVisibility(View.INVISIBLE);
            }
        });
    }

    private static String buildIconBindingKey(AppCatalogFilter.AppRecord app,
            IconRenderMath.IconVisualStyle style, int px) {
        return app.componentKey + "|" + style.name() + "|" + px;
    }

    private void showAppActionsDialog(AppCatalogFilter.AppRecord app) {
        if (app == null || destroyed || isFinishing() || isDestroyed()) {
            return;
        }
        boolean isFavorite = favoriteKeys.contains(app.componentKey);
        List<String> labels = new ArrayList<>();
        labels.add("Open");
        labels.add(isFavorite ? "Remove from Favorites" : "Add to Favorites");
        int shortcutIndex = -1;
        if (ShortcutPinHelper.isSupported(this)) {
            shortcutIndex = labels.size();
            labels.add("Create B&W Shortcut");
        }
        final int infoIndex = labels.size();
        labels.add("App Info");
        final int shortcutIdx = shortcutIndex;

        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(app.label);
        builder.setItems(labels.toArray(new String[0]), (dialog, which) -> {
            if (which == 0) {
                launchAppFromUi(app, true);
            } else if (which == 1) {
                toggleFavoriteForApp(app);
            } else if (which == shortcutIdx) {
                pinShortcutForApp(app);
            } else if (which == infoIndex) {
                openAppInfoForApp(app);
            }
        });
        AlertDialog dialog = builder.create();
        dialog.setOnDismissListener(ignored -> {
            if (activeDialog == dialog) {
                activeDialog = null;
            }
        });
        activeDialog = dialog;
        dialog.show();
    }

    private void toggleFavoriteForApp(AppCatalogFilter.AppRecord app) {
        AppCatalogFilter.ToggleResult result = AppCatalogFilter.toggleFavorite(
            favoriteKeys, app.componentKey, MAX_FAVORITES);
        if (!result.changed) {
            if (result.full) {
                Toast.makeText(
                    this, "Favorites full (6 max) - remove one first",
                    Toast.LENGTH_SHORT).show();
            }
            return;
        }
        boolean nowFavorite = result.favorites.contains(app.componentKey);
        saveFavoriteKeys(result.favorites);
        Toast.makeText(
            this,
            nowFavorite ? "Added to favorites" : "Removed from favorites",
            Toast.LENGTH_SHORT).show();
    }

    private void pinShortcutForApp(AppCatalogFilter.AppRecord app) {
        if (!ShortcutPinHelper.isSupported(this)) {
            Toast.makeText(
                this, "Pinned shortcuts are not supported by this launcher",
                Toast.LENGTH_SHORT).show();
            return;
        }
        ShortcutPinHelper.pinBlackAndWhiteShortcutAsync(
            this, app, iconStyle, result -> {
                if (destroyed || isFinishing() || isDestroyed()) {
                    return;
                }
                String message = result != null
                    ? result.message : "Could not pin shortcut";
                Toast.makeText(MonoHomeActivity.this, message, Toast.LENGTH_SHORT).show();
            });
    }

    private void openAppInfoForApp(AppCatalogFilter.AppRecord app) {
        boolean opened = SystemSettingsNavigator.openAppInfo(this, app.packageName);
        if (!opened) {
            Toast.makeText(this, "Could not open App Info", Toast.LENGTH_SHORT).show();
        }
    }

    private void openStudio() {
        Intent studio = new Intent(this, MainActivity.class);
        try {
            startActivity(studio);
        } catch (ActivityNotFoundException | SecurityException e) {
            Toast.makeText(this, "Could not open MonoUI Studio", Toast.LENGTH_SHORT).show();
        }
    }

    private void refreshDateLine() {
        if (dateLine == null) {
            return;
        }
        dateLine.setText(DateFormat.format(
            "EEE, d MMM", System.currentTimeMillis()).toString());
    }

    private void updateScrimColor() {
        if (scrimView == null) {
            return;
        }
        int clamped = Math.max(SCRIM_MIN, Math.min(SCRIM_COLOR_MAX, scrimPercent));
        scrimView.setBackgroundColor(Color.argb(
            WallpaperMath.clampScrimAlpha(clamped), 0, 0, 0));
    }

    private void updateClockVisibility() {
        if (clockGroup != null) {
            clockGroup.setVisibility(showClock ? View.VISIBLE : View.GONE);
        }
    }

    private void registerPreferenceListener() {
        preferenceListener = (sharedPreferences, key) -> {
            if (destroyed) {
                return;
            }
            Runnable task = () -> {
                if (!destroyed && !isFinishing() && !isDestroyed()) {
                    applyPreferenceKey(key);
                }
            };
            if (Looper.myLooper() == Looper.getMainLooper()) {
                task.run();
            } else if (mainHandler != null) {
                mainHandler.post(task);
            }
        };
        preferences.registerListener(preferenceListener);
    }

    private void applyPreferenceKey(String key) {
        if (destroyed || preferences == null) {
            return;
        }
        if (key == null || MonoPreferences.KEY_HOME_SCRIM_PERCENT.equals(key)) {
            scrimPercent = preferences.getHomeScrimPercent();
            updateScrimColor();
        }
        if (key == null || MonoPreferences.KEY_SHOW_CLOCK.equals(key)) {
            showClock = preferences.getShowClock();
            updateClockVisibility();
        }
        if (key == null || MonoPreferences.KEY_AUTO_LAUNCH_SINGLE_MATCH.equals(key)) {
            autoLaunchSingleMatch = preferences.getAutoLaunchSingleMatch();
        }
        if (key == null || MonoPreferences.KEY_ICON_STYLE.equals(key)) {
            IconRenderMath.IconVisualStyle newStyle = preferences.getIconStyle();
            if (newStyle != iconStyle) {
                iconStyle = newStyle;
                clearAllIconBindings();
                rebuildDock();
                refreshDrawerData();
            }
        }
        if (key == null || MonoPreferences.KEY_FAVORITE_KEYS.equals(key)) {
            if (!isSavingFavorites) {
                List<String> loaded = preferences.getFavoriteKeys();
                if (catalogLoaded) {
                    List<String> normalized = AppCatalogFilter.normalizeFavorites(
                        loaded, appByKey.keySet(), MAX_FAVORITES);
                    if (!normalized.equals(loaded)) {
                        saveFavoriteKeys(normalized);
                    } else {
                        favoriteKeys = loaded;
                        rebuildDock();
                    }
                } else {
                    favoriteKeys = loaded;
                    rebuildDock();
                }
            }
        }
    }

    private void refreshFromPreferences() {
        if (preferences == null || destroyed) {
            return;
        }
        favoriteKeys = preferences.getFavoriteKeys();
        iconStyle = preferences.getIconStyle();
        showClock = preferences.getShowClock();
        autoLaunchSingleMatch = preferences.getAutoLaunchSingleMatch();
        scrimPercent = preferences.getHomeScrimPercent();
        updateScrimColor();
        updateClockVisibility();
        if (catalogLoaded) {
            List<String> normalized = AppCatalogFilter.normalizeFavorites(
                favoriteKeys, appByKey.keySet(), MAX_FAVORITES);
            if (!normalized.equals(favoriteKeys)) {
                favoriteKeys = normalized;
                isSavingFavorites = true;
                preferences.setFavoriteKeys(favoriteKeys);
                isSavingFavorites = false;
            }
        }
        clearAllIconBindings();
        rebuildDock();
        refreshDrawerData();
    }

    private void clearDockIconBindings() {
        for (ImageView icon : dockIconViews) {
            if (icon != null) {
                icon.setTag(null);
                icon.setImageDrawable(null);
            }
        }
        dockIconViews.clear();
    }

    private void clearVisibleDrawerIconBindings() {
        if (appList == null) {
            return;
        }
        for (int i = 0; i < appList.getChildCount(); i++) {
            View child = appList.getChildAt(i);
            Object tag = child != null ? child.getTag() : null;
            if (tag instanceof AppRowHolder) {
                AppRowHolder holder = (AppRowHolder) tag;
                if (holder.icon != null) {
                    holder.icon.setTag(null);
                    holder.icon.setImageDrawable(null);
                }
            }
        }
    }

    private void clearAllIconBindings() {
        clearDockIconBindings();
        clearVisibleDrawerIconBindings();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (destroyed) {
            return;
        }
        refreshDateLine();
        refreshFromPreferences();
        if (appCatalog != null) {
            appCatalog.refresh();
        }
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        refreshDateLine();
        updateColumnWidths();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        closeDrawer(true);
        refreshFromPreferences();
        if (appCatalog != null) {
            appCatalog.refresh();
        }
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (iconRenderer == null) {
            return;
        }
        if (!IconRenderMath.shouldEvictIconCacheOnTrim(level)) {
            iconRenderer.onTrimMemory(level);
            return;
        }
        // Always detach ImageView bindings before evicting so evicted bitmaps are
        // actually reclaimable; never recycle bitmaps attached to views.
        // RUNNING_LOW(10)/RUNNING_CRITICAL(15) while still foreground (< UI_HIDDEN=20).
        boolean foregroundPressure = level >= 10 && level < 20;
        clearAllIconBindings();
        iconRenderer.onTrimMemory(level);
        if (foregroundPressure && !destroyed && !isFinishing() && !isDestroyed()) {
            rebuildDock();
            if (drawerOpen) {
                refreshDrawerData();
            }
        }
    }

    @Override
    protected void onDestroy() {
        destroyed = true;
        if (preferences != null && preferenceListener != null) {
            preferences.unregisterListener(preferenceListener);
        }
        if (mainHandler != null) {
            mainHandler.removeCallbacksAndMessages(null);
        }
        unregisterBackCallback();
        if (activeDialog != null) {
            if (activeDialog.isShowing()) {
                activeDialog.dismiss();
            }
            activeDialog = null;
        }
        clearAllIconBindings();
        if (appList != null) {
            appList.setAdapter(null);
        }
        if (iconRenderer != null) {
            iconRenderer.evictCache();
            iconRenderer.shutdown();
        }
        if (appCatalog != null) {
            appCatalog.destroy();
        }
        super.onDestroy();
    }

    private static final class Row {
        final int type;
        final String header;
        final AppCatalogFilter.AppRecord app;

        private Row(int type, String header, AppCatalogFilter.AppRecord app) {
            this.type = type;
            this.header = header;
            this.app = app;
        }

        static Row header(String header) {
            return new Row(TYPE_HEADER, header, null);
        }

        static Row app(AppCatalogFilter.AppRecord app) {
            return new Row(TYPE_APP, null, app);
        }
    }

    private static final class HeaderHolder {
        View root;
        TextView label;
    }

    private static final class AppRowHolder {
        View root;
        ImageView icon;
        TextView placeholder;
        TextView label;
    }

    private final class DrawerAdapter extends BaseAdapter {

        @Override
        public int getCount() {
            return rows.size();
        }

        @Override
        public Object getItem(int position) {
            return rowAt(position);
        }

        @Override
        public long getItemId(int position) {
            return position;
        }

        @Override
        public int getViewTypeCount() {
            return 2;
        }

        @Override
        public int getItemViewType(int position) {
            Row row = rowAt(position);
            return row != null && row.type == TYPE_APP ? TYPE_APP : TYPE_HEADER;
        }

        @Override
        public boolean isEnabled(int position) {
            Row row = rowAt(position);
            return row != null && row.type == TYPE_APP;
        }

        @Override
        public View getView(int position, View convertView, ViewGroup parent) {
            Row row = rowAt(position);
            if (row == null) {
                TextView fallback = UiFactory.text(
                    MonoHomeActivity.this, "", UiFactory.COLOR_TEXT_SECONDARY, 12f, false);
                fallback.setLayoutParams(new AbsListView.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                return fallback;
            }
            if (row.type == TYPE_HEADER) {
                HeaderHolder holder;
                if (convertView != null && convertView.getTag() instanceof HeaderHolder) {
                    holder = (HeaderHolder) convertView.getTag();
                } else {
                    TextView header = UiFactory.text(
                        MonoHomeActivity.this, row.header,
                        UiFactory.COLOR_TEXT_SECONDARY, 12f, true);
                    header.setLetterSpacing(0.08f);
                    header.setPadding(
                        UiFactory.dp(MonoHomeActivity.this, HEADER_PADDING_H_DP),
                        UiFactory.dp(MonoHomeActivity.this, HEADER_PADDING_TOP_DP),
                        UiFactory.dp(MonoHomeActivity.this, HEADER_PADDING_H_DP),
                        UiFactory.dp(MonoHomeActivity.this, HEADER_PADDING_BOTTOM_DP));
                    header.setLayoutParams(new AbsListView.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                    holder = new HeaderHolder();
                    holder.root = header;
                    holder.label = header;
                    header.setTag(holder);
                    convertView = header;
                }
                holder.label.setText(row.header);
                return convertView;
            }

            boolean textOnly = iconStyle == IconRenderMath.IconVisualStyle.TEXT_ONLY;
            AppRowHolder holder = null;
            if (convertView != null && convertView.getTag() instanceof AppRowHolder) {
                AppRowHolder candidate = (AppRowHolder) convertView.getTag();
                if ((candidate.icon == null) == textOnly) {
                    holder = candidate;
                }
            }
            if (holder == null) {
                holder = createAppRowHolder(textOnly);
                convertView = holder.root;
            }
            AppCatalogFilter.AppRecord app = row.app;
            if (app == null) {
                return convertView;
            }
            holder.label.setText(app.label);
            if (textOnly) {
                return convertView;
            }
            String bindingKey = buildIconBindingKey(app, iconStyle, iconPx);
            bindIcon(holder.icon, holder.placeholder, app, iconStyle, iconPx, bindingKey);
            return convertView;
        }

        private AppRowHolder createAppRowHolder(boolean textOnly) {
            LinearLayout rowView = new LinearLayout(MonoHomeActivity.this);
            rowView.setOrientation(LinearLayout.HORIZONTAL);
            rowView.setGravity(Gravity.CENTER_VERTICAL);
            rowView.setBaselineAligned(false);
            rowView.setMinimumHeight(UiFactory.dp(MonoHomeActivity.this, ROW_MIN_HEIGHT_DP));
            int padH = UiFactory.dp(MonoHomeActivity.this, 12f);
            int padV = UiFactory.dp(MonoHomeActivity.this, 8f);
            rowView.setPadding(padH, padV, padH, padV);
            rowView.setLayoutParams(new AbsListView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            AppRowHolder holder = new AppRowHolder();
            holder.root = rowView;
            if (textOnly) {
                TextView label = UiFactory.text(
                    MonoHomeActivity.this, "", UiFactory.COLOR_TEXT, 16f, true);
                label.setMaxLines(1);
                label.setEllipsize(TextUtils.TruncateAt.END);
                label.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
                rowView.addView(label);
                holder.label = label;
                holder.icon = null;
                holder.placeholder = null;
                rowView.setTag(holder);
                return holder;
            }

            int iconSize = UiFactory.dp(MonoHomeActivity.this, ICON_VIEW_DP);
            FrameLayout iconFrame = new FrameLayout(MonoHomeActivity.this);
            iconFrame.setLayoutParams(new LinearLayout.LayoutParams(iconSize, iconSize));

            TextView placeholder = UiFactory.text(
                MonoHomeActivity.this, "?", UiFactory.COLOR_TEXT, 15f, true);
            placeholder.setGravity(Gravity.CENTER);
            placeholder.setBackground(UiFactory.roundedStroke(
                MonoHomeActivity.this, UiFactory.COLOR_SURFACE, UiFactory.COLOR_BORDER,
                PLACEHOLDER_STROKE_DP, TEXT_PLACEHOLDER_RADIUS_DP));
            placeholder.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            iconFrame.addView(placeholder, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

            ImageView icon = new ImageView(MonoHomeActivity.this);
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            iconFrame.addView(icon, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            rowView.addView(iconFrame);

            TextView label = UiFactory.text(
                MonoHomeActivity.this, "", UiFactory.COLOR_TEXT, 15f, false);
            label.setMaxLines(1);
            label.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            labelParams.setMarginStart(UiFactory.dp(MonoHomeActivity.this, 14f));
            label.setLayoutParams(labelParams);
            rowView.addView(label);

            holder.icon = icon;
            holder.placeholder = placeholder;
            holder.label = label;
            rowView.setTag(holder);
            return holder;
        }
    }
}
