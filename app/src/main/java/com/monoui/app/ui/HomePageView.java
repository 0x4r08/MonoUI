package com.monoui.app.ui;

import android.app.AlarmManager;
import android.appwidget.AppWidgetHostView;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.text.TextUtils;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextClock;
import android.widget.TextView;

import com.monoui.app.core.AppCatalogFilter;
import com.monoui.app.core.HomeLayoutMath;
import com.monoui.app.core.IconGrayscaleRenderer;
import com.monoui.app.core.IconRenderMath;
import com.monoui.app.core.LauncherConfigModels;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Smart Launcher 6 style Home page: thin large TextClock, date, optional alarm
 * line from AlarmManager (zero polling), optional header widget slot, preset slot
 * grid from {@link HomeLayoutMath}, search pill, edit mode, and empty-space
 * gestures. Draws frameless transparent icons through the shared renderer.
 */
public final class HomePageView extends ViewGroup {

    public interface Callbacks {
        void onLaunchComponent(String componentKey);

        void onOpenFolder(LauncherConfigModels.FolderData folder, String slotAppLabel);

        void onEditSlot(int slotId);

        void onAddHeaderWidget();

        void onHeaderWidgetLongPress();

        void onPopupWidget(int appWidgetId);

        void onOpenSearch();

        void onOpenAppsPage();

        void onOpenWidgetsPage();

        void onOpenStudio();

        void onRequestSwipeAction(String action);

        void onEditModeChanged(boolean editModeIn);
    }

    private static final int SLOT_COUNT = 17;
    private static final int TINT_WHITE = IconGrayscaleRenderer.TINT_WHITE;
    private static final int TINT_BLACK = IconGrayscaleRenderer.TINT_BLACK;
    private static final float CLOCK_TEXT_SP = 64f;
    private static final float DATE_TEXT_SP = 14f;
    private static final float ALARM_TEXT_SP = 12f;
    private static final float HEADER_MARGIN_TOP_DP = 8f;
    private static final float HEADER_WIDGET_MAX_WIDTH_DP = 220f;
    private static final float HEADER_WIDGET_MAX_HEIGHT_DP = 160f;
    private static final float SEARCH_PILL_HEIGHT_DP = 48f;
    private static final float SEARCH_PILL_MAX_WIDTH_DP = 300f;
    private static final float SEARCH_PILL_BOTTOM_DP = 12f;
    private static final float SEARCH_PILL_MARGIN_H_DP = 16f;
    private static final float STUDIO_PILL_MARGIN_DP = 8f;
    private static final float SLOT_GLYPH_SP = 24f;
    private static final float SLOT_TEXT_SP = 12f;
    private static final float EMPTY_PLUS_SP = 22f;
    private static final float SWIPE_DISTANCE_DP = 48f;
    private static final float SWIPE_VELOCITY_DP = 100f;

    private final Callbacks callbacks;
    private final TextClock clock;
    private final TextView dateLine;
    private final TextView alarmLine;
    private final TextView headerPill;
    private final TextView studioPill;
    private final TextView searchPill;
    private final HeaderWidgetHost headerHost;
    private final SlotCell[] slotCells = new SlotCell[SLOT_COUNT];
    private final Map<Integer, LauncherConfigModels.HomeSlot> slotsById = new HashMap<>();
    private final Map<String, LauncherConfigModels.FolderData> folderById = new HashMap<>();
    private final int[] slotLeft = new int[SLOT_COUNT];
    private final int[] slotTop = new int[SLOT_COUNT];
    private final int[] slotWidth = new int[SLOT_COUNT];
    private final int[] slotHeight = new int[SLOT_COUNT];
    private final boolean[] slotUsed = new boolean[SLOT_COUNT];
    private final GestureDetector emptyGestureDetector;
    private final ScaleGestureDetector scaleGestureDetector;

    private Map<String, AppCatalogFilter.AppRecord> appByKey = new HashMap<>();
    private Set<String> installedKeys = new HashSet<>();
    private Set<String> hiddenKeys = new HashSet<>();
    private HomeLayoutMath.HomeLayoutPreset preset = HomeLayoutMath.HomeLayoutPreset.LEFT_RAIL;
    private IconGrayscaleRenderer renderer;
    private IconRenderMath.IconVisualStyle iconStyle = IconRenderMath.IconVisualStyle.FRAMELESS_AUTO;
    private int iconPx;
    private int tintColor = TINT_WHITE;
    private boolean showAlarmLine = true;
    private boolean editMode;
    private boolean emptyGestureActive;
    private boolean pinchHandled;
    private boolean emptyLongPressConsumed;
    private View headerWidgetView;
    private long bindToken;
    private int clockLeft;
    private int clockTop;
    private int dateLeft;
    private int dateTop;
    private int alarmLeft;
    private int alarmTop;
    private int headerLeft;
    private int headerTop;
    private int headerPillLeft;
    private int headerPillTop;
    private int studioLeft;
    private int studioTop;
    private int searchLeft;
    private int searchTop;
    private int searchMeasuredWidth;
    private int searchMeasuredHeight;
    private boolean headerWidgetVisible;
    private boolean headerPillVisible;

    public HomePageView(Context context) {
        this(context, null);
    }

    public HomePageView(Context context, Callbacks callbacks) {
        super(context);
        this.callbacks = callbacks;
        setContentDescription("Home Page");
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);
        setClickable(true);

        clock = new TextClock(context);
        clock.setFormat12Hour("h:mm");
        clock.setFormat24Hour("HH:mm");
        clock.setTextColor(tintColor);
        clock.setTextSize(TypedValue.COMPLEX_UNIT_PX, UiFactory.sp(context, CLOCK_TEXT_SP));
        clock.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        clock.setLetterSpacing(0.02f);
        clock.setGravity(Gravity.CENTER);
        clock.setSingleLine(true);
        addView(clock);

        dateLine = UiFactory.text(context, "", 0xD9FFFFFF, DATE_TEXT_SP, false);
        dateLine.setGravity(Gravity.CENTER);
        dateLine.setSingleLine(true);
        addView(dateLine);

        alarmLine = UiFactory.text(context, "", 0xCCFFFFFF, ALARM_TEXT_SP, false);
        alarmLine.setGravity(Gravity.CENTER);
        alarmLine.setSingleLine(true);
        alarmLine.setContentDescription("Next alarm");
        alarmLine.setVisibility(GONE);
        addView(alarmLine);

        headerPill = UiFactory.actionPill(context, "+ Add weather widget");
        headerPill.setContentDescription("Add header widget");
        headerPill.setVisibility(GONE);
        headerPill.setOnClickListener(view -> {
            if (this.callbacks != null) {
                this.callbacks.onAddHeaderWidget();
            }
        });
        addView(headerPill);

        headerHost = new HeaderWidgetHost(context);
        headerHost.setVisibility(GONE);
        addView(headerHost);

        studioPill = UiFactory.actionPill(context, "\u22ee");
        studioPill.setTextSize(
            TypedValue.COMPLEX_UNIT_PX, UiFactory.sp(context, 20f));
        studioPill.setContentDescription("Open MonoUI Studio");
        studioPill.setOnClickListener(view -> {
            if (this.callbacks != null) {
                this.callbacks.onOpenStudio();
            }
        });
        addView(studioPill);

        searchPill = UiFactory.actionPill(context, "Search apps...");
        searchPill.setContentDescription("Search all apps");
        searchPill.setOnClickListener(view -> {
            if (this.callbacks != null) {
                this.callbacks.onOpenSearch();
            }
        });
        addView(searchPill);

        for (int i = 0; i < SLOT_COUNT; i++) {
            SlotCell cell = new SlotCell(context, i);
            slotCells[i] = cell;
            addView(cell);
        }

        emptyGestureDetector = new GestureDetector(
            context, new GestureDetector.SimpleOnGestureListener() {
                @Override
                public boolean onDown(MotionEvent event) {
                    return true;
                }

                @Override
                public boolean onFling(MotionEvent first, MotionEvent second,
                        float velocityX, float velocityY) {
                    if (emptyLongPressConsumed || first == null || second == null) {
                        return false;
                    }
                    float dx = second.getX() - first.getX();
                    float dy = second.getY() - first.getY();
                    float distance = UiFactory.dp(getContext(), SWIPE_DISTANCE_DP);
                    float velocity = UiFactory.dp(getContext(), SWIPE_VELOCITY_DP);
                    if (Math.abs(dy) <= Math.abs(dx) || Math.abs(dy) <= distance
                            || Math.abs(velocityY) <= velocity) {
                        return false;
                    }
                    if (dy < 0f) {
                        if (HomePageView.this.callbacks != null) {
                            HomePageView.this.callbacks.onOpenAppsPage();
                        }
                        return true;
                    }
                    if (HomePageView.this.callbacks != null) {
                        HomePageView.this.callbacks.onRequestSwipeAction("swipe_down");
                    }
                    return true;
                }

                @Override
                public boolean onDoubleTap(MotionEvent event) {
                    if (emptyLongPressConsumed) {
                        return false;
                    }
                    if (HomePageView.this.callbacks != null) {
                        HomePageView.this.callbacks.onRequestSwipeAction("double_tap");
                    }
                    return true;
                }

                @Override
                public void onLongPress(MotionEvent event) {
                    if (!emptyGestureActive || pinchHandled || emptyLongPressConsumed) {
                        return;
                    }
                    if (event != null && event.getPointerCount() > 1) {
                        return;
                    }
                    emptyLongPressConsumed = true;
                    toggleEditModeFromGesture();
                }
            });
        scaleGestureDetector = new ScaleGestureDetector(
            context, new ScaleGestureDetector.SimpleOnScaleGestureListener() {
                @Override
                public boolean onScaleBegin(ScaleGestureDetector detector) {
                    if (!pinchHandled && !emptyLongPressConsumed) {
                        pinchHandled = true;
                        toggleEditModeFromGesture();
                    }
                    return true;
                }

                @Override
                public boolean onScale(ScaleGestureDetector detector) {
                    return true;
                }
            });

        refreshDateLine();
        refreshAlarmLine();
        applyTintColors();
        reloadIcons();
    }

    /**
     * Hidden apps stay persisted in home slots/folders but are suppressed from
     * Home rendering, folder counts, and direct component launches until unhidden.
     */
    public void setHiddenKeys(Set<String> hidden) {
        Set<String> copy = new HashSet<>();
        if (hidden != null) {
            for (String key : hidden) {
                if (key != null && !key.trim().isEmpty()) {
                    copy.add(key.trim());
                }
            }
        }
        hiddenKeys = copy;
    }

    public void setData(List<LauncherConfigModels.HomeSlot> slots,
            List<LauncherConfigModels.FolderData> folders,
            Map<String, AppCatalogFilter.AppRecord> appsByKey,
            Set<String> installed) {
        slotsById.clear();
        for (int i = 0; i < SLOT_COUNT; i++) {
            slotsById.put(i, new LauncherConfigModels.HomeSlot(
                i, LauncherConfigModels.SlotType.EMPTY, "", "", -1, ""));
        }
        if (slots != null) {
            for (LauncherConfigModels.HomeSlot slot : slots) {
                if (slot != null && slot.slotId >= 0 && slot.slotId < SLOT_COUNT) {
                    slotsById.put(slot.slotId, slot);
                }
            }
        }
        folderById.clear();
        if (folders != null) {
            for (LauncherConfigModels.FolderData folder : folders) {
                if (folder != null && !folder.folderId.isEmpty()) {
                    folderById.put(folder.folderId, folder);
                }
            }
        }
        appByKey = appsByKey != null ? new HashMap<>(appsByKey) : new HashMap<>();
        installedKeys = installed != null ? new HashSet<>(installed) : new HashSet<>();
        bindAllSlots();
        refreshDateLine();
    }

    public void setLayoutPreset(HomeLayoutMath.HomeLayoutPreset next) {
        preset = next != null ? next : HomeLayoutMath.HomeLayoutPreset.LEFT_RAIL;
        requestLayout();
        invalidate();
    }

    public void setRenderer(IconGrayscaleRenderer renderer, IconRenderMath.IconVisualStyle style,
            int iconPx) {
        this.renderer = renderer;
        iconStyle = style != null ? style : IconRenderMath.IconVisualStyle.FRAMELESS_AUTO;
        this.iconPx = iconPx;
        reloadIcons();
        requestLayout();
    }

    public void setTint(int color) {
        tintColor = color;
        applyTintColors();
        bindAllSlots();
        invalidate();
    }

    public void setShowAlarmLine(boolean show) {
        showAlarmLine = show;
        refreshAlarmLine();
    }

    public void setHeaderWidgetView(AppWidgetHostView hostView) {
        setHeaderWidgetView((View) hostView);
    }

    public void setHeaderWidgetView(View view) {
        headerHost.resetDetector();
        if (headerWidgetView != null) {
            headerWidgetView.setOnLongClickListener(null);
            headerHost.removeView(headerWidgetView);
        }
        headerWidgetView = view;
        headerHost.removeAllViews();
        if (view != null) {
            if (view.getParent() instanceof ViewGroup) {
                ((ViewGroup) view.getParent()).removeView(view);
            }
            headerHost.addView(view, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT));
            headerHost.setVisibility(VISIBLE);
        } else {
            headerHost.setVisibility(GONE);
        }
        updateHeaderPlaceholder();
        requestLayout();
    }

    public boolean isEditMode() {
        return editMode;
    }

    public void setEditMode(boolean enabled) {
        if (editMode == enabled) {
            return;
        }
        editMode = enabled;
        bindAllSlots();
        updateHeaderPlaceholder();
        requestLayout();
    }

    public void exitEditMode() {
        setEditMode(false);
    }

    private void toggleEditModeFromGesture() {
        editMode = !editMode;
        bindAllSlots();
        updateHeaderPlaceholder();
        requestLayout();
        if (callbacks != null) {
            callbacks.onEditModeChanged(editMode);
        }
    }

    private void updateHeaderPlaceholder() {
        boolean show = editMode && headerWidgetView == null;
        headerPill.setVisibility(show ? VISIBLE : GONE);
    }

    public void refreshAlarmLine() {
        String time = readNextAlarmTime();
        boolean visible = showAlarmLine && time != null && !time.isEmpty();
        if (visible) {
            alarmLine.setText(formatAlarmLine(time));
            alarmLine.setVisibility(VISIBLE);
        } else {
            alarmLine.setText("");
            alarmLine.setVisibility(GONE);
        }
        requestLayout();
    }

    public void refreshDateLine() {
        dateLine.setText(DateFormat.format("EEE, d MMM", System.currentTimeMillis()).toString());
    }

    private String readNextAlarmTime() {
        AlarmManager manager = getContext().getSystemService(AlarmManager.class);
        if (manager == null) {
            return null;
        }
        AlarmManager.AlarmClockInfo info;
        try {
            info = manager.getNextAlarmClock();
        } catch (RuntimeException e) {
            return null;
        }
        if (info == null) {
            return null;
        }
        long trigger = info.getTriggerTime();
        if (trigger <= 0L) {
            return null;
        }
        try {
            return DateFormat.getTimeFormat(getContext()).format(new Date(trigger));
        } catch (RuntimeException e) {
            return DateFormat.format("HH:mm", trigger).toString();
        }
    }

    private static String formatAlarmLine(String time) {
        return "Alarm \u2022 " + time;
    }

    private void applyTintColors() {
        boolean darkTint = tintColor == TINT_BLACK;
        clock.setTextColor(tintColor);
        dateLine.setTextColor(withAlpha(tintColor, 0xD9));
        alarmLine.setTextColor(withAlpha(tintColor, 0xCC));
        stylePill(headerPill, tintColor, darkTint);
        stylePill(studioPill, tintColor, darkTint);
        stylePill(searchPill, tintColor, darkTint);
    }

    private void stylePill(TextView pill, int color, boolean darkTint) {
        if (pill == null) {
            return;
        }
        int fill = darkTint ? 0x22FFFFFF : 0x33111111;
        int stroke = darkTint ? 0x55000000 : 0x55FFFFFF;
        pill.setTextColor(color);
        pill.setBackground(UiFactory.roundedStroke(
            getContext(), fill, stroke, 1f, 20f));
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    public void reloadIcons() {
        bindToken++;
        bindAllSlots();
    }

    public void clearBindings() {
        bindToken++;
        for (SlotCell cell : slotCells) {
            if (cell == null) {
                continue;
            }
            cell.boundTag = null;
            cell.iconView.setTag(null);
            cell.iconView.setImageDrawable(null);
        }
    }

    private void bindAllSlots() {
        for (SlotCell cell : slotCells) {
            if (cell != null) {
                bindSlot(cell);
            }
        }
    }

    private void bindSlot(SlotCell cell) {
        LauncherConfigModels.HomeSlot slot = slotsById.get(cell.slotId);
        if (slot == null) {
            slot = new LauncherConfigModels.HomeSlot(
                cell.slotId, LauncherConfigModels.SlotType.EMPTY, "", "", -1, "");
        }
        cell.boundTag = null;
        cell.iconView.setTag(null);
        cell.iconView.setImageDrawable(null);
        cell.iconView.setVisibility(GONE);
        cell.textView.setVisibility(GONE);
        cell.textView.setText("");
        cell.textView.setTextColor(tintColor);
        cell.textView.setMaxLines(1);
        cell.setContentDescription("Empty slot");

        if (slot.type == LauncherConfigModels.SlotType.APP) {
            AppCatalogFilter.AppRecord app = resolveSlotApp(slot.primaryComponent);
            if (app != null) {
                cell.setContentDescription(app.label);
                if (iconStyle == IconRenderMath.IconVisualStyle.TEXT_ONLY) {
                    cell.textView.setVisibility(VISIBLE);
                    cell.textView.setText(app.label);
                    cell.textView.setTextSize(
                        TypedValue.COMPLEX_UNIT_PX, UiFactory.sp(getContext(), SLOT_TEXT_SP));
                    cell.textView.setEllipsize(TextUtils.TruncateAt.END);
                    cell.textView.setMaxLines(2);
                } else {
                    cell.iconView.setVisibility(VISIBLE);
                    loadSlotIcon(cell, app);
                }
                return;
            }
        } else if (slot.type == LauncherConfigModels.SlotType.FOLDER) {
            LauncherConfigModels.FolderData folder = folderById.get(slot.folderId);
            LauncherConfigModels.FolderData visibleFolder = filterFolder(folder);
            if (visibleFolder != null && !visibleFolder.componentKeys.isEmpty()) {
                String name = visibleFolder.name != null && !visibleFolder.name.trim().isEmpty()
                    ? visibleFolder.name : "Folder";
                cell.setContentDescription("Folder " + name);
                cell.textView.setVisibility(VISIBLE);
                if (iconStyle == IconRenderMath.IconVisualStyle.TEXT_ONLY) {
                    cell.textView.setText(name);
                    cell.textView.setTextSize(
                        TypedValue.COMPLEX_UNIT_PX, UiFactory.sp(getContext(), SLOT_TEXT_SP));
                } else {
                    cell.textView.setText("\u25a6");
                    cell.textView.setTextSize(
                        TypedValue.COMPLEX_UNIT_PX, UiFactory.sp(getContext(), SLOT_GLYPH_SP));
                }
                return;
            }
        }
        if (editMode) {
            cell.textView.setVisibility(VISIBLE);
            cell.textView.setText("+");
            cell.textView.setTextSize(
                TypedValue.COMPLEX_UNIT_PX, UiFactory.sp(getContext(), EMPTY_PLUS_SP));
        }
    }

    private boolean isHiddenComponent(String componentKey) {
        if (componentKey == null) {
            return false;
        }
        String key = componentKey.trim();
        if (key.isEmpty()) {
            return false;
        }
        if (hiddenKeys.contains(key)) {
            return true;
        }
        int slash = key.indexOf('/');
        if (slash > 0 && slash < key.length() - 1) {
            String pkg = key.substring(0, slash);
            String cls = key.substring(slash + 1);
            if (cls.startsWith(".")) {
                return hiddenKeys.contains(pkg + "/" + pkg + cls);
            }
        }
        return false;
    }

    private LauncherConfigModels.FolderData filterFolder(
            LauncherConfigModels.FolderData folder) {
        if (folder == null) {
            return null;
        }
        List<String> visible = new ArrayList<>();
        for (String key : folder.componentKeys) {
            if (key != null && !key.trim().isEmpty() && !isHiddenComponent(key)) {
                visible.add(key);
            }
        }
        return new LauncherConfigModels.FolderData(folder.folderId, folder.name, visible);
    }

    private AppCatalogFilter.AppRecord resolveSlotApp(String componentKey) {
        if (componentKey == null || componentKey.isEmpty()) {
            return null;
        }
        if (isHiddenComponent(componentKey)) {
            return null;
        }
        AppCatalogFilter.AppRecord direct = appByKey.get(componentKey);
        if (direct != null) {
            return isHiddenComponent(direct.componentKey) ? null : direct;
        }
        int slash = componentKey.indexOf('/');
        if (slash <= 0 || slash >= componentKey.length() - 1) {
            return null;
        }
        String pkg = componentKey.substring(0, slash);
        if (!installedKeys.contains(pkg)) {
            return null;
        }
        String cls = componentKey.substring(slash + 1);
        if (cls.startsWith(".")) {
            cls = pkg + cls;
        }
        if (pkg.isEmpty() || cls.isEmpty()) {
            return null;
        }
        AppCatalogFilter.AppRecord fallback = new AppCatalogFilter.AppRecord(pkg, cls, cls);
        return isHiddenComponent(fallback.componentKey) ? null : fallback;
    }

    private void loadSlotIcon(SlotCell cell, AppCatalogFilter.AppRecord app) {
        if (renderer == null) {
            return;
        }
        final String tag = bindToken + "|" + cell.slotId + "|" + app.componentKey
            + "|" + iconStyle.name() + "|" + iconPx;
        cell.boundTag = tag;
        cell.iconView.setTag(tag);
        Bitmap cached = renderer.getCachedIcon(app, iconStyle, iconPx);
        if (cached != null && !cached.isRecycled()) {
            cell.iconView.setImageBitmap(cached);
            return;
        }
        cell.iconView.setImageDrawable(null);
        final ImageView target = cell.iconView;
        renderer.loadIcon(app, iconStyle, iconPx, bitmap -> {
            if (bitmap != null && tag.equals(target.getTag())) {
                target.setImageBitmap(bitmap);
            }
        });
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = MeasureSpec.getSize(heightMeasureSpec);
        setMeasuredDimension(width, height);
        if (width <= 0 || height <= 0) {
            return;
        }
        float widthDp = width / (float) getResources().getDisplayMetrics().density;
        float heightDp = height / (float) getResources().getDisplayMetrics().density;
        List<HomeLayoutMath.SlotRect> rects = HomeLayoutMath.computeSlots(
            preset, SLOT_COUNT, widthDp, heightDp);
        int minTouch = UiFactory.dp(getContext(), UiFactory.TOUCH_TARGET_DP);
        int usedCount = rects.size();
        for (int i = 0; i < SLOT_COUNT; i++) {
            SlotCell cell = slotCells[i];
            if (i >= usedCount) {
                slotUsed[i] = false;
                cell.setVisibility(GONE);
                cell.measure(
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(0, MeasureSpec.EXACTLY));
                continue;
            }
            HomeLayoutMath.SlotRect rect = rects.get(i);
            float left = rect.left * width;
            float right = rect.right * width;
            float top = rect.top * height;
            float bottom = rect.bottom * height;
            if (right - left < minTouch) {
                float cx = (left + right) * 0.5f;
                left = cx - minTouch * 0.5f;
                right = cx + minTouch * 0.5f;
                if (left < 0f) {
                    left = 0f;
                    right = Math.min(width, minTouch);
                }
                if (right > width) {
                    right = width;
                    left = Math.max(0f, width - minTouch);
                }
            }
            if (bottom - top < minTouch) {
                float cy = (top + bottom) * 0.5f;
                top = cy - minTouch * 0.5f;
                bottom = cy + minTouch * 0.5f;
                if (top < 0f) {
                    top = 0f;
                    bottom = Math.min(height, minTouch);
                }
                if (bottom > height) {
                    bottom = height;
                    top = Math.max(0f, height - minTouch);
                }
            }
            int l = Math.round(left);
            int t = Math.round(top);
            int w = Math.max(minTouch, Math.round(right) - l);
            int h = Math.max(minTouch, Math.round(bottom) - t);
            if (l + w > width) {
                l = Math.max(0, width - w);
            }
            if (t + h > height) {
                t = Math.max(0, height - h);
            }
            slotLeft[i] = l;
            slotTop[i] = t;
            slotWidth[i] = w;
            slotHeight[i] = h;
            slotUsed[i] = true;
            cell.setVisibility(VISIBLE);
            cell.measure(
                MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY));
        }
        measureOverlayChildren(width, height);
    }

    private void measureOverlayChildren(int width, int height) {
        int atMostWidth = MeasureSpec.makeMeasureSpec(width, MeasureSpec.AT_MOST);
        int atMostHeight = MeasureSpec.makeMeasureSpec(height, MeasureSpec.AT_MOST);
        headerWidgetVisible = headerWidgetView != null;
        headerPillVisible = editMode && !headerWidgetVisible;
        int headerBottom = 0;
        if (headerWidgetVisible) {
            int maxW = Math.min(
                Math.max(0, width - UiFactory.dp(getContext(), 32f)),
                UiFactory.dp(getContext(), HEADER_WIDGET_MAX_WIDTH_DP));
            int maxH = Math.min(height, UiFactory.dp(getContext(), HEADER_WIDGET_MAX_HEIGHT_DP));
            headerHost.measure(
                MeasureSpec.makeMeasureSpec(maxW, MeasureSpec.AT_MOST),
                MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST));
            int measuredW = headerHost.getMeasuredWidth();
            int measuredH = headerHost.getMeasuredHeight();
            headerLeft = Math.max(0, (width - measuredW) / 2);
            headerTop = UiFactory.dp(getContext(), HEADER_MARGIN_TOP_DP);
            headerBottom = headerTop + measuredH + UiFactory.dp(getContext(), 4f);
        } else if (headerPillVisible) {
            headerPill.measure(atMostWidth, atMostHeight);
            int measuredW = headerPill.getMeasuredWidth();
            headerPillLeft = Math.max(0, (width - measuredW) / 2);
            headerPillTop = UiFactory.dp(getContext(), HEADER_MARGIN_TOP_DP);
            headerBottom = headerPillTop + headerPill.getMeasuredHeight()
                + UiFactory.dp(getContext(), 4f);
        }

        int maxClockWidth = Math.max(0, width - UiFactory.dp(getContext(), 24f));
        clock.measure(
            MeasureSpec.makeMeasureSpec(maxClockWidth, MeasureSpec.AT_MOST), atMostHeight);
        int clockW = clock.getMeasuredWidth();
        int clockH = clock.getMeasuredHeight();
        if (headerBottom > 0) {
            clockTop = headerBottom;
        } else {
            clockTop = Math.max(
                UiFactory.dp(getContext(), 40f), Math.round(height * 0.07f));
        }
        clockLeft = Math.max(0, (width - clockW) / 2);

        int maxLineWidth = Math.max(0, width - UiFactory.dp(getContext(), 32f));
        dateLine.measure(
            MeasureSpec.makeMeasureSpec(maxLineWidth, MeasureSpec.AT_MOST),
            MeasureSpec.makeMeasureSpec(height, MeasureSpec.AT_MOST));
        dateTop = clockTop + clockH + UiFactory.dp(getContext(), 2f);
        dateLeft = Math.max(0, (width - dateLine.getMeasuredWidth()) / 2);

        int alarmTopCandidate = dateTop + dateLine.getMeasuredHeight()
            + UiFactory.dp(getContext(), 6f);
        alarmLeft = 0;
        alarmTop = alarmTopCandidate;
        if (alarmLine.getVisibility() == VISIBLE) {
            alarmLine.measure(
                MeasureSpec.makeMeasureSpec(maxLineWidth, MeasureSpec.AT_MOST),
                MeasureSpec.makeMeasureSpec(height, MeasureSpec.AT_MOST));
            alarmLeft = Math.max(0, (width - alarmLine.getMeasuredWidth()) / 2);
        }

        studioPill.measure(atMostWidth, atMostHeight);
        studioTop = UiFactory.dp(getContext(), STUDIO_PILL_MARGIN_DP);
        studioLeft = Math.max(0, width - studioPill.getMeasuredWidth()
            - UiFactory.dp(getContext(), STUDIO_PILL_MARGIN_DP));

        int desiredSearchW = Math.min(
            Math.max(0, width - UiFactory.dp(getContext(), SEARCH_PILL_MARGIN_H_DP * 2f)),
            UiFactory.dp(getContext(), SEARCH_PILL_MAX_WIDTH_DP));
        int searchHeight = UiFactory.dp(getContext(), SEARCH_PILL_HEIGHT_DP);
        searchPill.measure(
            MeasureSpec.makeMeasureSpec(desiredSearchW, MeasureSpec.EXACTLY),
            MeasureSpec.makeMeasureSpec(searchHeight, MeasureSpec.AT_MOST));
        searchMeasuredWidth = desiredSearchW;
        searchMeasuredHeight = Math.max(searchHeight, searchPill.getMeasuredHeight());
        searchLeft = Math.max(0, (width - searchMeasuredWidth) / 2);
        searchTop = Math.max(0, height - UiFactory.dp(getContext(), SEARCH_PILL_BOTTOM_DP)
            - searchMeasuredHeight);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int width = right - left;
        int height = bottom - top;
        if (width <= 0 || height <= 0) {
            return;
        }
        if (headerWidgetVisible) {
            headerHost.layout(
                headerLeft, headerTop,
                headerLeft + headerHost.getMeasuredWidth(),
                headerTop + headerHost.getMeasuredHeight());
        }
        if (headerPillVisible) {
            headerPill.layout(
                headerPillLeft, headerPillTop,
                headerPillLeft + headerPill.getMeasuredWidth(),
                headerPillTop + headerPill.getMeasuredHeight());
        }
        clock.layout(
            clockLeft, clockTop, clockLeft + clock.getMeasuredWidth(),
            clockTop + clock.getMeasuredHeight());
        dateLine.layout(
            dateLeft, dateTop, dateLeft + dateLine.getMeasuredWidth(),
            dateTop + dateLine.getMeasuredHeight());
        if (alarmLine.getVisibility() == VISIBLE) {
            alarmLine.layout(
                alarmLeft, alarmTop, alarmLeft + alarmLine.getMeasuredWidth(),
                alarmTop + alarmLine.getMeasuredHeight());
        }
        studioPill.layout(
            studioLeft, studioTop, studioLeft + studioPill.getMeasuredWidth(),
            studioTop + studioPill.getMeasuredHeight());
        searchPill.layout(
            searchLeft, searchTop, searchLeft + searchMeasuredWidth,
            searchTop + searchMeasuredHeight);
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (!slotUsed[i]) {
                continue;
            }
            slotCells[i].layout(
                slotLeft[i], slotTop[i],
                slotLeft[i] + slotWidth[i], slotTop[i] + slotHeight[i]);
        }
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            emptyGestureActive = !isTouchOnInteractiveChild(event.getX(), event.getY());
            pinchHandled = false;
            emptyLongPressConsumed = false;
        }
        if (emptyGestureActive) {
            scaleGestureDetector.onTouchEvent(event);
            emptyGestureDetector.onTouchEvent(event);
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                emptyGestureActive = false;
            }
        }
        return super.dispatchTouchEvent(event);
    }

    private boolean isTouchOnInteractiveChild(float x, float y) {
        if (contains(searchPill, x, y) || contains(studioPill, x, y)) {
            return true;
        }
        if (headerPillVisible && contains(headerPill, x, y)) {
            return true;
        }
        if (headerWidgetVisible && contains(headerHost, x, y)) {
            return true;
        }
        for (int i = 0; i < SLOT_COUNT; i++) {
            if (slotUsed[i] && contains(slotCells[i], x, y)) {
                return true;
            }
        }
        return false;
    }

    private static boolean contains(View view, float x, float y) {
        if (view == null || view.getVisibility() != VISIBLE) {
            return false;
        }
        return x >= view.getLeft() && x <= view.getRight()
            && y >= view.getTop() && y <= view.getBottom();
    }

    private final class HeaderWidgetHost extends FrameLayout {

        private final GestureDetector detector;
        private MotionEvent downEvent;
        private boolean longPressFired;

        HeaderWidgetHost(Context context) {
            super(context);
            detector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
                @Override
                public boolean onDown(MotionEvent event) {
                    return true;
                }

                @Override
                public void onLongPress(MotionEvent event) {
                    if (headerWidgetView == null || callbacks == null) {
                        return;
                    }
                    longPressFired = true;
                    MotionEvent cancel = null;
                    if (downEvent != null) {
                        cancel = MotionEvent.obtain(
                            downEvent.getDownTime(), SystemClock.uptimeMillis(),
                            MotionEvent.ACTION_CANCEL, downEvent.getX(), downEvent.getY(), 0);
                    }
                    if (cancel != null) {
                        try {
                            HeaderWidgetHost.super.dispatchTouchEvent(cancel);
                        } catch (RuntimeException ignored) {
                            // Widget child already released its gesture target.
                        } finally {
                            cancel.recycle();
                        }
                    }
                    callbacks.onHeaderWidgetLongPress();
                }
            });
        }

        void resetDetector() {
            longPressFired = false;
            if (downEvent != null) {
                downEvent.recycle();
                downEvent = null;
            }
            MotionEvent cancel = MotionEvent.obtain(
                0L, SystemClock.uptimeMillis(), MotionEvent.ACTION_CANCEL, 0f, 0f, 0);
            try {
                detector.onTouchEvent(cancel);
            } finally {
                cancel.recycle();
            }
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                recycleDown();
                longPressFired = false;
                downEvent = MotionEvent.obtain(event);
                detector.onTouchEvent(event);
                return super.dispatchTouchEvent(event);
            }
            if (longPressFired) {
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    detector.onTouchEvent(event);
                    longPressFired = false;
                    recycleDown();
                }
                return true;
            }
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                detector.onTouchEvent(event);
                recycleDown();
                return super.dispatchTouchEvent(event);
            }
            detector.onTouchEvent(event);
            return super.dispatchTouchEvent(event);
        }

        private void recycleDown() {
            if (downEvent != null) {
                downEvent.recycle();
                downEvent = null;
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            resetDetector();
            super.onDetachedFromWindow();
        }
    }

    private final class SlotCell extends FrameLayout {

        final int slotId;
        final ImageView iconView;
        final TextView textView;
        final GestureDetector detector;
        String boundTag;
        Runnable pendingClick;
        boolean longPressFired;
        boolean doubleTapFired;
        boolean moved;
        float downX;
        float downY;
        int touchSlop;

        SlotCell(Context context, int id) {
            super(context);
            slotId = id;
            setClickable(true);
            setFocusable(true);
            setMinimumHeight(UiFactory.dp(context, UiFactory.TOUCH_TARGET_DP));
            setMinimumWidth(UiFactory.dp(context, UiFactory.TOUCH_TARGET_DP));
            touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
            iconView = new ImageView(context);
            iconView.setBackgroundColor(Color.TRANSPARENT);
            iconView.setScaleType(ImageView.ScaleType.FIT_CENTER);
            iconView.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(iconView);
            textView = new TextView(context);
            textView.setGravity(Gravity.CENTER);
            textView.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            addView(textView);
            detector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
                @Override
                public boolean onDown(MotionEvent event) {
                    return true;
                }

                @Override
                public boolean onDoubleTap(MotionEvent event) {
                    doubleTapFired = true;
                    cancelPendingClick();
                    handleSlotDoubleTap(slotId);
                    return true;
                }

                @Override
                public void onLongPress(MotionEvent event) {
                    longPressFired = true;
                    cancelPendingClick();
                    if (callbacks != null) {
                        callbacks.onEditSlot(slotId);
                    }
                }
            });
        }

        @Override
        public boolean onTouchEvent(MotionEvent event) {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                cancelPendingClick();
                longPressFired = false;
                doubleTapFired = false;
                moved = false;
                downX = event.getX();
                downY = event.getY();
            } else if (action == MotionEvent.ACTION_MOVE) {
                float dx = event.getX() - downX;
                float dy = event.getY() - downY;
                if (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop) {
                    moved = true;
                    cancelPendingClick();
                }
            }
            detector.onTouchEvent(event);
            if (action == MotionEvent.ACTION_UP) {
                if (!moved && !longPressFired && !doubleTapFired) {
                    pendingClick = () -> {
                        pendingClick = null;
                        performClick();
                    };
                    postDelayed(pendingClick, ViewConfiguration.getDoubleTapTimeout());
                } else {
                    cancelPendingClick();
                }
            } else if (action == MotionEvent.ACTION_CANCEL) {
                cancelPendingClick();
            }
            return true;
        }

        @Override
        public boolean performClick() {
            super.performClick();
            handleSlotPrimaryClick(slotId);
            return true;
        }

        void cancelPendingClick() {
            if (pendingClick != null) {
                removeCallbacks(pendingClick);
                pendingClick = null;
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            cancelPendingClick();
            super.onDetachedFromWindow();
        }

        @Override
        protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int w = MeasureSpec.getSize(widthMeasureSpec);
            int h = MeasureSpec.getSize(heightMeasureSpec);
            setMeasuredDimension(w, h);
            int pad = UiFactory.dp(getContext(), 3f);
            int available = Math.max(0, Math.min(w, h) - pad * 2);
            if (iconView.getVisibility() != GONE) {
                int side = iconPx > 0 ? Math.min(iconPx, available) : available;
                side = Math.max(0, side);
                iconView.measure(
                    MeasureSpec.makeMeasureSpec(side, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(side, MeasureSpec.EXACTLY));
            }
            if (textView.getVisibility() != GONE) {
                textView.measure(
                    MeasureSpec.makeMeasureSpec(Math.max(0, w - pad * 2), MeasureSpec.AT_MOST),
                    MeasureSpec.makeMeasureSpec(Math.max(0, h - pad * 2), MeasureSpec.AT_MOST));
            }
        }

        @Override
        protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            int w = right - left;
            int h = bottom - top;
            if (iconView.getVisibility() != GONE) {
                int cw = iconView.getMeasuredWidth();
                int ch = iconView.getMeasuredHeight();
                iconView.layout((w - cw) / 2, (h - ch) / 2, (w + cw) / 2, (h + ch) / 2);
            }
            if (textView.getVisibility() != GONE) {
                int tw = textView.getMeasuredWidth();
                int th = textView.getMeasuredHeight();
                textView.layout((w - tw) / 2, (h - th) / 2, (w + tw) / 2, (h + th) / 2);
            }
        }
    }

    private void handleSlotPrimaryClick(int slotId) {
        if (callbacks == null) {
            return;
        }
        if (editMode) {
            callbacks.onEditSlot(slotId);
            return;
        }
        LauncherConfigModels.HomeSlot slot = slotsById.get(slotId);
        if (slot == null) {
            return;
        }
        if (slot.type == LauncherConfigModels.SlotType.APP) {
            // Activity enforces hidden-key isolation and shows the "App is hidden" notice.
            callbacks.onLaunchComponent(slot.primaryComponent);
        } else if (slot.type == LauncherConfigModels.SlotType.FOLDER) {
            LauncherConfigModels.FolderData folder = filterFolder(folderById.get(slot.folderId));
            if (folder != null && !folder.componentKeys.isEmpty()) {
                callbacks.onOpenFolder(folder, folder.name);
            }
        }
    }

    private void handleSlotDoubleTap(int slotId) {
        if (callbacks == null || editMode) {
            return;
        }
        LauncherConfigModels.HomeSlot slot = slotsById.get(slotId);
        if (slot == null) {
            return;
        }
        if (slot.type == LauncherConfigModels.SlotType.APP
                && isHiddenComponent(slot.primaryComponent)) {
            // Route hidden taps through Activity so isolation holds and a notice appears.
            callbacks.onLaunchComponent(slot.primaryComponent);
            return;
        }
        if (slot.type == LauncherConfigModels.SlotType.FOLDER) {
            LauncherConfigModels.FolderData folder = filterFolder(folderById.get(slot.folderId));
            if (folder == null || folder.componentKeys.isEmpty()) {
                return;
            }
        }
        if (slot.doubleTapWidgetId >= 0) {
            callbacks.onPopupWidget(slot.doubleTapWidgetId);
        } else if (!slot.doubleTapComponent.isEmpty()) {
            // Hidden secondary components are refused with the same Activity notice.
            callbacks.onLaunchComponent(slot.doubleTapComponent);
        }
    }
}
