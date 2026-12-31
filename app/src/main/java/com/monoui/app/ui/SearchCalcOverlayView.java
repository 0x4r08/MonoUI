package com.monoui.app.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import com.monoui.app.core.AppCatalogFilter;
import com.monoui.app.core.AppCategorizer;
import com.monoui.app.core.CalcEvaluator;
import com.monoui.app.core.IconGrayscaleRenderer;
import com.monoui.app.core.IconRenderMath;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Slide/fade overlay hosting instant ranked app search and the offline
 * {@link CalcEvaluator} result card. Rows render frameless transparent icons via
 * the shared off-main {@link IconGrayscaleRenderer}; bindings are tag-guarded.
 */
public final class SearchCalcOverlayView extends FrameLayout {

    public interface Listener {
        void onLaunchApp(AppCatalogFilter.AppRecord app);
    }

    private static final int OVERLAY_BACKDROP_COLOR = 0xF2000000;
    private static final float COLUMN_PADDING_DP = 16f;
    private static final float ROW_GAP_DP = 10f;
    private static final float CLOSE_GAP_DP = 8f;
    private static final float ROW_MIN_HEIGHT_DP = 56f;
    private static final float ICON_VIEW_DP = 38f;
    private static final float LABEL_TEXT_SP = 15f;
    private static final int ANIM_DURATION_MS = 160;

    private final LinearLayout column;
    private final EditText searchInput;
    private final TextView closePill;
    private final TextView calcCard;
    private final ListView listView;
    private final TextView emptyView;
    private final ResultsAdapter adapter;

    private Listener listener;
    private IconGrayscaleRenderer renderer;
    private IconRenderMath.IconVisualStyle iconStyle = IconRenderMath.IconVisualStyle.FRAMELESS_AUTO;
    private int iconPx;
    private List<AppCatalogFilter.AppRecord> allApps = new ArrayList<>();
    private Set<String> hiddenKeys;
    private CalcEvaluator.CalcResult calcResult = CalcEvaluator.CalcResult.nonExpression();
    private String currentQuery = "";
    private boolean showing;
    private boolean autoLaunchSingleMatch;
    private boolean programmaticTextUpdate;

    public SearchCalcOverlayView(Context context) {
        this(context, null);
    }

    public SearchCalcOverlayView(Context context, Listener listener) {
        super(context);
        this.listener = listener;
        setBackgroundColor(OVERLAY_BACKDROP_COLOR);
        setVisibility(GONE);
        setClickable(true);
        setAlpha(0f);

        column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        int pad = UiFactory.dp(context, COLUMN_PADDING_DP);
        column.setPadding(pad, pad, pad, pad);
        column.setClickable(false);
        FrameLayout.LayoutParams columnParams = new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT);
        columnParams.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        addView(column, columnParams);
        addOnLayoutChangeListener((view, left, top, right, bottom,
                oldLeft, oldTop, oldRight, oldBottom) -> updateColumnWidth());

        LinearLayout topRow = new LinearLayout(context);
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        topRow.setBaselineAligned(false);

        searchInput = new EditText(context);
        searchInput.setHint("Search apps or calculate...");
        searchInput.setHintTextColor(UiFactory.COLOR_TEXT_SECONDARY);
        searchInput.setTextColor(UiFactory.COLOR_TEXT);
        searchInput.setContentDescription("Search or calculate");
        searchInput.setTextSize(
            android.util.TypedValue.COMPLEX_UNIT_PX, UiFactory.sp(context, 16f));
        searchInput.setSingleLine(true);
        searchInput.setInputType(InputType.TYPE_CLASS_TEXT
            | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        searchInput.setImeOptions(EditorInfo.IME_ACTION_GO);
        searchInput.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        searchInput.setMinHeight(UiFactory.dp(context, 56f));
        searchInput.setMinimumHeight(UiFactory.dp(context, 56f));
        searchInput.setPadding(
            UiFactory.dp(context, 14f), UiFactory.dp(context, 12f),
            UiFactory.dp(context, 14f), UiFactory.dp(context, 12f));
        searchInput.setBackground(UiFactory.roundedStroke(
            context, UiFactory.COLOR_AMOLED_CARD, UiFactory.COLOR_AMOLED_BORDER, 1f, 14f));
        topRow.addView(searchInput, new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        closePill = UiFactory.actionPill(context, "Close");
        closePill.setContentDescription("Close search overlay");
        LinearLayout.LayoutParams closeParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        closeParams.setMarginStart(UiFactory.dp(context, CLOSE_GAP_DP));
        closePill.setLayoutParams(closeParams);
        closePill.setOnClickListener(view -> hide());
        topRow.addView(closePill);
        column.addView(topRow);

        calcCard = UiFactory.text(context, "", UiFactory.COLOR_TEXT, 15f, true);
        calcCard.setContentDescription("Calculator result");
        calcCard.setGravity(Gravity.CENTER_VERTICAL);
        calcCard.setVisibility(GONE);
        calcCard.setMinHeight(UiFactory.dp(context, UiFactory.TOUCH_TARGET_DP));
        calcCard.setMinimumHeight(UiFactory.dp(context, UiFactory.TOUCH_TARGET_DP));
        calcCard.setPadding(
            UiFactory.dp(context, 14f), UiFactory.dp(context, 10f),
            UiFactory.dp(context, 14f), UiFactory.dp(context, 10f));
        calcCard.setBackground(UiFactory.roundedStroke(
            context, 0xFF141414, UiFactory.COLOR_AMOLED_BORDER, 1f, 12f));
        calcCard.setLineSpacing(0f, 1.2f);
        LinearLayout.LayoutParams calcParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        calcParams.topMargin = UiFactory.dp(context, ROW_GAP_DP);
        calcCard.setLayoutParams(calcParams);
        calcCard.setOnClickListener(view -> copyCalculatorResultIfValid());
        column.addView(calcCard);

        FrameLayout listHost = new FrameLayout(context);
        LinearLayout.LayoutParams listHostParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f);
        listHostParams.topMargin = UiFactory.dp(context, ROW_GAP_DP);
        listHost.setLayoutParams(listHostParams);

        listView = new ListView(context);
        listView.setDivider(null);
        listView.setDividerHeight(0);
        listView.setBackgroundColor(Color.TRANSPARENT);
        listView.setSelector(new ColorDrawable(Color.TRANSPARENT));
        listView.setVerticalScrollBarEnabled(false);
        adapter = new ResultsAdapter(context);
        listView.setAdapter(adapter);

        emptyView = UiFactory.text(
            context, "No matching apps", UiFactory.COLOR_TEXT_SECONDARY, 14f, false);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setLayoutParams(new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        listHost.addView(listView, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        listHost.addView(emptyView);
        listView.setEmptyView(emptyView);
        column.addView(listHost);

        listView.setOnItemClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= adapter.getCount()) {
                return;
            }
            launchAndHide(adapter.getItem(position));
        });

        searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                currentQuery = s != null ? s.toString() : "";
                updateResults();
            }
        });
        searchInput.setOnEditorActionListener((view, actionId, event) -> {
            boolean imeGo = actionId == EditorInfo.IME_ACTION_GO
                || actionId == EditorInfo.IME_ACTION_DONE;
            boolean enterDown = event != null
                && event.getKeyCode() == KeyEvent.KEYCODE_ENTER
                && event.getAction() == KeyEvent.ACTION_DOWN;
            if (imeGo || enterDown) {
                if (adapter.getCount() > 0) {
                    launchAndHide(adapter.getItem(0));
                } else if (calcResult != null && calcResult.valid) {
                    copyCalculatorResultIfValid();
                }
                return true;
            }
            return false;
        });
    }

    public void setRenderer(IconGrayscaleRenderer renderer,
            IconRenderMath.IconVisualStyle style, int iconPx) {
        this.renderer = renderer;
        this.iconStyle = style != null
            ? style : IconRenderMath.IconVisualStyle.FRAMELESS_AUTO;
        this.iconPx = iconPx;
        adapter.setStyle(this.iconStyle, iconPx);
        adapter.notifyDataSetChanged();
    }

    public void setCatalog(List<AppCatalogFilter.AppRecord> apps, Set<String> hiddenKeys) {
        this.allApps = apps != null ? new ArrayList<>(apps) : new ArrayList<>();
        this.hiddenKeys = copyHiddenKeys(hiddenKeys);
        updateResults();
    }

    public void setHiddenKeys(Set<String> hiddenKeys) {
        this.hiddenKeys = copyHiddenKeys(hiddenKeys);
        updateResults();
    }

    private static Set<String> copyHiddenKeys(Set<String> hidden) {
        Set<String> copy = new LinkedHashSet<>();
        if (hidden != null) {
            for (String key : hidden) {
                if (key != null && !key.trim().isEmpty()) {
                    copy.add(key.trim());
                }
            }
        }
        return copy;
    }

    public void setAutoLaunchSingleMatch(boolean enabled) {
        autoLaunchSingleMatch = enabled;
    }

    public void show() {
        show("");
    }

    public void show(String initialQuery) {
        String safeQuery = initialQuery != null ? initialQuery : "";
        programmaticTextUpdate = true;
        if (!safeQuery.equals(searchInput.getText() != null
                ? searchInput.getText().toString() : "")) {
            searchInput.setText(safeQuery);
        }
        currentQuery = safeQuery;
        programmaticTextUpdate = false;
        showing = true;
        animate().cancel();
        setVisibility(VISIBLE);
        setAlpha(0f);
        setTranslationY(UiFactory.dp(getContext(), 12f));
        animate().alpha(1f).translationY(0f)
            .setDuration(ANIM_DURATION_MS).start();
        updateResults();
        searchInput.requestFocus();
        searchInput.post(() -> {
            if (!showing) {
                return;
            }
            InputMethodManager imm = getInputMethodManager();
            if (imm != null) {
                imm.showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT);
            }
        });
    }

    public void hide() {
        if (!showing && getVisibility() != VISIBLE) {
            return;
        }
        boolean wasShowing = showing;
        showing = false;
        hideImeAndClearFocus();
        animate().cancel();
        if (getVisibility() != VISIBLE) {
            return;
        }
        if (!wasShowing) {
            setVisibility(GONE);
            return;
        }
        setTranslationY(0f);
        animate().alpha(0f).translationY(UiFactory.dp(getContext(), 12f))
            .setDuration(ANIM_DURATION_MS)
            .withEndAction(() -> {
                if (!showing) {
                    setVisibility(GONE);
                }
            }).start();
    }

    public boolean isShowing() {
        return showing;
    }

    public void reloadIcons() {
        adapter.notifyDataSetChanged();
    }

    public void clearBindings() {
        animate().cancel();
        adapter.clearBindings();
        if (searchInput != null) {
            searchInput.clearFocus();
        }
    }

    private void updateColumnWidth() {
        int available = getWidth();
        if (available <= 0) {
            return;
        }
        int target = UiFactory.cappedContentWidth(getContext(), available);
        ViewGroup.LayoutParams params = column.getLayoutParams();
        if (params != null && params.width != target) {
            params.width = target;
            column.setLayoutParams(params);
        }
    }

    private void updateResults() {
        List<AppCatalogFilter.AppRecord> visible =
            AppCategorizer.visibleApps(allApps, hiddenKeys);
        List<AppCatalogFilter.AppRecord> matches =
            AppCatalogFilter.filterByQuery(visible, currentQuery);
        adapter.setItems(matches);
        calcResult = CalcEvaluator.evaluate(currentQuery);
        updateCalcCard();
        if (!programmaticTextUpdate && autoLaunchSingleMatch
                && currentQuery.trim().length() >= 2
                && matches.size() == 1
                && searchInput.hasFocus()
                && !(calcResult != null && calcResult.isExpression && calcResult.valid)) {
            launchAndHide(matches.get(0));
        }
    }

    private void updateCalcCard() {
        if (calcResult == null || !calcResult.isExpression) {
            calcCard.setVisibility(GONE);
            calcCard.setClickable(false);
            calcCard.setText("");
            return;
        }
        if (calcResult.valid) {
            calcCard.setVisibility(VISIBLE);
            calcCard.setText(buildValidCalcText(calcResult.formattedValue));
            calcCard.setClickable(true);
        } else if (calcResult.error != null && !calcResult.error.isEmpty()) {
            calcCard.setVisibility(VISIBLE);
            calcCard.setText(calcResult.error);
            calcCard.setClickable(false);
        } else {
            calcCard.setVisibility(GONE);
            calcCard.setClickable(false);
            calcCard.setText("");
        }
    }

    private static String buildValidCalcText(String value) {
        return "= " + value + "\nTap to copy";
    }

    private void copyCalculatorResultIfValid() {
        if (calcResult == null || !calcResult.valid) {
            return;
        }
        String value = calcResult.formattedValue;
        ClipboardManager clipboard = getContext().getSystemService(ClipboardManager.class);
        if (clipboard == null) {
            return;
        }
        try {
            clipboard.setPrimaryClip(ClipData.newPlainText("Calculator result", value));
            Toast.makeText(getContext(), copiedMessage(value), Toast.LENGTH_SHORT).show();
        } catch (RuntimeException ignored) {
            // Clipboard service unavailable; leave the result visible for manual copy.
        }
    }

    private static String copiedMessage(String value) {
        return "Copied " + value;
    }

    private void launchAndHide(AppCatalogFilter.AppRecord app) {
        if (app == null) {
            return;
        }
        Listener current = listener;
        hide();
        if (current != null) {
            current.onLaunchApp(app);
        }
    }

    private InputMethodManager getInputMethodManager() {
        return getContext().getSystemService(InputMethodManager.class);
    }

    private void hideImeAndClearFocus() {
        InputMethodManager imm = getInputMethodManager();
        if (imm != null && searchInput != null) {
            if (searchInput.getWindowToken() != null) {
                imm.hideSoftInputFromWindow(searchInput.getWindowToken(), 0);
            }
        }
        if (searchInput != null) {
            searchInput.clearFocus();
        }
    }

    private final class ResultsAdapter extends BaseAdapter {

        private final Context context;
        private final List<ImageView> boundViews = new ArrayList<>();
        private List<AppCatalogFilter.AppRecord> items = new ArrayList<>();
        private IconRenderMath.IconVisualStyle style =
            IconRenderMath.IconVisualStyle.FRAMELESS_AUTO;
        private int px;

        ResultsAdapter(Context context) {
            this.context = context;
        }

        void setItems(List<AppCatalogFilter.AppRecord> next) {
            items = next != null ? next : new ArrayList<>();
            notifyDataSetChanged();
        }

        void setStyle(IconRenderMath.IconVisualStyle style, int px) {
            this.style = style != null
                ? style : IconRenderMath.IconVisualStyle.FRAMELESS_AUTO;
            this.px = px;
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
                LinearLayout row = new LinearLayout(context);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setBaselineAligned(false);
                row.setMinimumHeight(UiFactory.dp(context, ROW_MIN_HEIGHT_DP));
                row.setPadding(
                    UiFactory.dp(context, 8f), UiFactory.dp(context, 6f),
                    UiFactory.dp(context, 8f), UiFactory.dp(context, 6f));
                ImageView icon = new ImageView(context);
                icon.setBackgroundColor(Color.TRANSPARENT);
                icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
                icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                int desired = UiFactory.dp(context, ICON_VIEW_DP);
                int viewSide = px > 0 ? Math.min(desired, px) : desired;
                row.addView(icon, new LinearLayout.LayoutParams(viewSide, viewSide));
                TextView label = UiFactory.text(
                    context, "", UiFactory.COLOR_TEXT, LABEL_TEXT_SP, false);
                label.setMaxLines(1);
                label.setEllipsize(TextUtils.TruncateAt.END);
                LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                    0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                labelParams.setMarginStart(UiFactory.dp(context, 12f));
                label.setLayoutParams(labelParams);
                row.addView(label);
                holder = new ViewHolder(icon, label);
                row.setTag(holder);
                convertView = row;
            }
            holder = (ViewHolder) convertView.getTag();
            AppCatalogFilter.AppRecord item = items.get(position);
            holder.label.setText(item.label);
            convertView.setContentDescription(item.label);
            bindIcon(holder.icon, item);
            return convertView;
        }

        private void bindIcon(ImageView icon, AppCatalogFilter.AppRecord item) {
            String expectedTag = item.componentKey;
            icon.setTag(expectedTag);
            if (!boundViews.contains(icon)) {
                boundViews.add(icon);
            }
            if (renderer == null) {
                icon.setImageDrawable(null);
                return;
            }
            Bitmap cached = renderer.getCachedIcon(item, style, px);
            if (cached != null && !cached.isRecycled()) {
                icon.setImageBitmap(cached);
                return;
            }
            icon.setImageDrawable(null);
            renderer.loadIcon(item, style, px, bitmap -> {
                if (bitmap != null && expectedTag.equals(icon.getTag())) {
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
