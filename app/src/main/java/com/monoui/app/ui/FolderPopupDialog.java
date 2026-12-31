package com.monoui.app.ui;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.monoui.app.core.AppCatalogFilter;
import com.monoui.app.core.IconGrayscaleRenderer;
import com.monoui.app.core.IconRenderMath;
import com.monoui.app.core.LauncherConfigModels;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Clean AMOLED popup folder grid with frameless transparent app icons, labels,
 * launch-on-tap, and confirm-to-remove. All IconViews and callback references are
 * cleared on dismiss; callers should call {@link #dismiss()} in onDestroy().
 */
public final class FolderPopupDialog {

    public interface Listener {
        void onLaunchApp(String componentKey);

        void onRemoveFromFolder(String folderId, String componentKey);
    }

    private static final int GRID_COLUMNS = 3;
    private static final float CARD_PADDING_DP = 16f;
    private static final float CELL_PADDING_DP = 4f;
    private static final float ICON_VIEW_DP = 42f;
    private static final float LABEL_TEXT_SP = 11f;

    private final Activity activity;
    private final Dialog dialog;
    private final GridView gridView;
    private final FolderAdapter adapter;
    private final String folderId;
    private Listener listener;
    private Dialog confirmDialog;
    private boolean dismissed;

    private FolderPopupDialog(Activity activity, IconGrayscaleRenderer renderer,
            IconRenderMath.IconVisualStyle style, int iconPx, LauncherConfigModels.FolderData folder,
            Map<String, AppCatalogFilter.AppRecord> appByKey, Listener listener) {
        this.activity = activity;
        this.listener = listener;
        this.folderId = folder != null ? folder.folderId : "";
        List<AppCatalogFilter.AppRecord> items = new ArrayList<>();
        if (folder != null && appByKey != null) {
            for (String key : folder.componentKeys) {
                AppCatalogFilter.AppRecord app = appByKey.get(key);
                if (app != null) {
                    items.add(app);
                }
            }
        }
        adapter = new FolderAdapter(activity, renderer, style, iconPx, items);

        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(UiFactory.amoledCard(activity));
        int pad = UiFactory.dp(activity, CARD_PADDING_DP);
        card.setPadding(pad, pad, pad, pad);

        String titleText = folder != null && !folder.name.trim().isEmpty()
            ? folder.name : "Folder";
        TextView title = UiFactory.text(activity, titleText, UiFactory.COLOR_TEXT, 17f, true);
        title.setGravity(Gravity.CENTER_HORIZONTAL);
        card.addView(title);

        FrameLayout gridHost = new FrameLayout(activity);
        LinearLayout.LayoutParams gridHostParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        gridHostParams.topMargin = UiFactory.dp(activity, 12f);
        gridHost.setLayoutParams(gridHostParams);
        gridHost.setMinimumHeight(UiFactory.dp(activity, 110f));

        gridView = new GridView(activity);
        gridView.setNumColumns(GRID_COLUMNS);
        gridView.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        gridView.setHorizontalSpacing(UiFactory.dp(activity, 6f));
        gridView.setVerticalSpacing(UiFactory.dp(activity, 6f));
        gridView.setSelector(new ColorDrawable(Color.TRANSPARENT));
        gridView.setBackgroundColor(Color.TRANSPARENT);
        gridView.setAdapter(adapter);

        TextView emptyView = UiFactory.text(
            activity, "Folder is empty", UiFactory.COLOR_TEXT_SECONDARY, 13f, false);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setLayoutParams(new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        gridHost.addView(gridView, new FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));
        gridHost.addView(emptyView);
        gridView.setEmptyView(emptyView);
        card.addView(gridHost);

        Button close = UiFactory.secondaryButton(activity, "Close");
        LinearLayout.LayoutParams closeParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        closeParams.topMargin = UiFactory.dp(activity, 12f);
        close.setLayoutParams(closeParams);
        close.setOnClickListener(view -> dismiss());
        card.addView(close);

        gridView.setOnItemClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= adapter.getCount()) {
                return;
            }
            String key = adapter.getItem(position).componentKey;
            Listener current = listener;
            dismiss();
            if (current != null) {
                current.onLaunchApp(key);
            }
        });
        gridView.setOnItemLongClickListener((parent, view, position, id) -> {
            if (position < 0 || position >= adapter.getCount()) {
                return true;
            }
            showRemoveConfirm(adapter.getItem(position));
            return true;
        });

        dialog = UiFactory.createAmoledDialog(activity, card);
        dialog.setCanceledOnTouchOutside(true);
        dialog.setOnDismissListener(d -> cleanup());
    }

    public static FolderPopupDialog show(Activity activity, IconGrayscaleRenderer renderer,
            IconRenderMath.IconVisualStyle style, int iconPx, LauncherConfigModels.FolderData folder,
            Map<String, AppCatalogFilter.AppRecord> appByKey, Listener listener) {
        FolderPopupDialog popup = new FolderPopupDialog(
            activity, renderer, style, iconPx, folder, appByKey, listener);
        popup.dialog.show();
        return popup;
    }

    public boolean isShowing() {
        return !dismissed && dialog != null && dialog.isShowing();
    }

    public void dismiss() {
        if (confirmDialog != null && confirmDialog.isShowing()) {
            confirmDialog.dismiss();
        }
        confirmDialog = null;
        if (dialog != null && dialog.isShowing()) {
            dialog.dismiss();
        }
        cleanup();
    }

    private void showRemoveConfirm(AppCatalogFilter.AppRecord app) {
        if (dismissed || app == null) {
            return;
        }
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(UiFactory.amoledCard(activity));
        int pad = UiFactory.dp(activity, CARD_PADDING_DP);
        card.setPadding(pad, pad, pad, pad);
        TextView title = UiFactory.text(
            activity, "Remove from folder?", UiFactory.COLOR_TEXT, 16f, true);
        card.addView(title);
        TextView subtitle = UiFactory.text(
            activity, app.label, UiFactory.COLOR_TEXT_SECONDARY, 13f, false);
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        subParams.topMargin = UiFactory.dp(activity, 6f);
        subtitle.setLayoutParams(subParams);
        card.addView(subtitle);

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBaselineAligned(false);
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rowParams.topMargin = UiFactory.dp(activity, 14f);
        row.setLayoutParams(rowParams);
        Button cancel = UiFactory.secondaryButton(activity, "Cancel");
        Button remove = UiFactory.primaryButton(activity, "Remove");
        LinearLayout.LayoutParams cancelParams = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        cancelParams.setMarginEnd(UiFactory.dp(activity, 8f));
        cancel.setLayoutParams(cancelParams);
        remove.setLayoutParams(new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        row.addView(cancel);
        row.addView(remove);
        card.addView(row);

        Dialog confirm = UiFactory.createAmoledDialog(activity, card);
        confirm.setCanceledOnTouchOutside(true);
        confirm.setOnDismissListener(d -> {
            if (confirmDialog == d) {
                confirmDialog = null;
            }
        });
        cancel.setOnClickListener(view -> confirm.dismiss());
        remove.setOnClickListener(view -> {
            String key = app.componentKey;
            String targetFolder = folderId;
            Listener current = listener;
            confirm.dismiss();
            dismiss();
            if (current != null) {
                current.onRemoveFromFolder(targetFolder, key);
            }
        });
        confirmDialog = confirm;
        confirm.show();
    }

    private void cleanup() {
        if (dismissed) {
            return;
        }
        dismissed = true;
        listener = null;
        if (adapter != null) {
            adapter.clearBindings();
        }
        if (gridView != null) {
            gridView.setAdapter(null);
        }
        if (confirmDialog != null && confirmDialog.isShowing()) {
            confirmDialog.dismiss();
        }
        confirmDialog = null;
    }

    private static final class FolderAdapter extends BaseAdapter {

        private final Activity activity;
        private final IconGrayscaleRenderer renderer;
        private final IconRenderMath.IconVisualStyle style;
        private final int iconPx;
        private final int iconViewPx;
        private final List<AppCatalogFilter.AppRecord> items;
        private final List<ImageView> boundViews = new ArrayList<>();

        FolderAdapter(Activity activity, IconGrayscaleRenderer renderer,
                IconRenderMath.IconVisualStyle style, int iconPx,
                List<AppCatalogFilter.AppRecord> items) {
            this.activity = activity;
            this.renderer = renderer;
            this.style = style != null ? style : IconRenderMath.IconVisualStyle.FRAMELESS_AUTO;
            this.iconPx = iconPx;
            int desired = UiFactory.dp(activity, ICON_VIEW_DP);
            this.iconViewPx = iconPx > 0 ? Math.min(desired, iconPx) : desired;
            this.items = items;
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
                LinearLayout cell = new LinearLayout(activity);
                cell.setOrientation(LinearLayout.VERTICAL);
                cell.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.CENTER_VERTICAL);
                int cellPad = UiFactory.dp(activity, CELL_PADDING_DP);
                cell.setPadding(cellPad, cellPad, cellPad, cellPad);
                cell.setMinimumHeight(UiFactory.dp(activity, UiFactory.TOUCH_TARGET_DP));
                ImageView icon = new ImageView(activity);
                icon.setBackgroundColor(Color.TRANSPARENT);
                icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
                icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
                cell.addView(icon, new LinearLayout.LayoutParams(iconViewPx, iconViewPx));
                TextView label = UiFactory.text(
                    activity, "", UiFactory.COLOR_TEXT, LABEL_TEXT_SP, false);
                label.setMaxLines(1);
                label.setEllipsize(TextUtils.TruncateAt.END);
                label.setGravity(Gravity.CENTER_HORIZONTAL);
                LinearLayout.LayoutParams labelParams = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT);
                labelParams.topMargin = UiFactory.dp(activity, 4f);
                label.setLayoutParams(labelParams);
                cell.addView(label);
                cell.setTag(new ViewHolder(icon, label));
                convertView = cell;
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
            Bitmap cached = renderer.getCachedIcon(item, style, iconPx);
            if (cached != null && !cached.isRecycled()) {
                icon.setImageBitmap(cached);
                return;
            }
            icon.setImageDrawable(null);
            renderer.loadIcon(item, style, iconPx, bitmap -> {
                if (bitmap != null
                        && expectedTag.equals(icon.getTag())) {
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
