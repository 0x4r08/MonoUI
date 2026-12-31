package com.monoui.app.ui;

import android.appwidget.AppWidgetHostView;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Bundle;
import android.util.SizeF;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.monoui.app.core.HomeLayoutMath;
import com.monoui.app.core.LauncherConfigModels;
import com.monoui.app.core.WidgetHostController;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Dedicated Widgets page: scrollable vertical list of AMOLED Widget Stack cards
 * hosting AppWidgetHostViews plus "+ Add Widget" / "+ Stack" actions, dot
 * indicators, Next/chevron cycle, horizontal swipe cycling, add-to-stack, and
 * remove. Host views are always freshly created on main and detached on refresh.
 */
public final class WidgetPageView extends FrameLayout {

    public interface Listener {
        void onAddWidget(String stackId);

        void onAddStack();

        void onCycleStack(String stackId, int newIndex);

        void onRemoveWidget(String stackId, int appWidgetId);

        void onRemoveStack(String stackId);
    }

    private static final float PAGE_PADDING_DP = 12f;
    private static final float CARD_PADDING_DP = 12f;
    private static final float CARD_RADIUS_DP = 16f;
    private static final float CARD_GAP_DP = 12f;
    private static final float ROW_GAP_DP = 8f;
    private static final float BUTTON_GAP_DP = 8f;
    private static final float MIN_STACK_HEIGHT_DP = 120f;
    private static final float MAX_STACK_HEIGHT_DP = 320f;
    private static final float DEFAULT_STACK_HEIGHT_DP = 160f;
    private static final float SWIPE_VELOCITY_DP = 100f;

    private final Listener listener;
    private final LinearLayout stackContainer;
    private final TextView emptyView;
    private final List<FrameLayout> hostFrames = new ArrayList<>();
    private List<LauncherConfigModels.WidgetStackData> stacks = new ArrayList<>();
    private WidgetHostController controller;
    private boolean released;

    public WidgetPageView(Context context) {
        this(context, null);
    }

    public WidgetPageView(Context context, Listener listener) {
        super(context);
        this.listener = listener;
        setContentDescription("Widgets Page");
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_YES);

        ScrollView scrollView = new ScrollView(context);
        scrollView.setFillViewport(true);
        scrollView.setVerticalScrollBarEnabled(false);
        addView(scrollView, new LayoutParams(
            LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        int pad = UiFactory.dp(context, PAGE_PADDING_DP);
        content.setPadding(pad, pad, pad, pad);
        scrollView.addView(content, new ScrollView.LayoutParams(
            ScrollView.LayoutParams.MATCH_PARENT, ScrollView.LayoutParams.WRAP_CONTENT));

        TextView title = UiFactory.text(context, "Widgets", UiFactory.COLOR_TEXT, 19f, true);
        content.addView(title);

        LinearLayout buttonRow = new LinearLayout(context);
        buttonRow.setOrientation(LinearLayout.HORIZONTAL);
        buttonRow.setBaselineAligned(false);
        LinearLayout.LayoutParams buttonRowParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        buttonRowParams.topMargin = UiFactory.dp(context, ROW_GAP_DP);
        buttonRow.setLayoutParams(buttonRowParams);

        Button addButton = UiFactory.primaryButton(context, "+ Add Widget");
        Button stackButton = UiFactory.secondaryButton(context, "+ Stack");
        LinearLayout.LayoutParams addParams = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        addParams.setMarginEnd(UiFactory.dp(context, BUTTON_GAP_DP));
        addButton.setLayoutParams(addParams);
        stackButton.setLayoutParams(new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        addButton.setOnClickListener(view -> {
            if (this.listener != null) {
                this.listener.onAddWidget(null);
            }
        });
        stackButton.setOnClickListener(view -> {
            if (this.listener != null) {
                this.listener.onAddStack();
            }
        });
        buttonRow.addView(addButton);
        buttonRow.addView(stackButton);
        content.addView(buttonRow);

        emptyView = UiFactory.text(
            context, "No widgets yet. Tap + Add Widget.",
            UiFactory.COLOR_TEXT_SECONDARY, 14f, false);
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setPadding(
            UiFactory.dp(context, 12f), UiFactory.dp(context, 24f),
            UiFactory.dp(context, 12f), UiFactory.dp(context, 24f));
        content.addView(emptyView, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        stackContainer = new LinearLayout(context);
        stackContainer.setOrientation(LinearLayout.VERTICAL);
        content.addView(stackContainer, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        refresh();
    }

    public void setController(WidgetHostController controller) {
        this.controller = controller;
        refresh();
    }

    public void setStacks(List<LauncherConfigModels.WidgetStackData> next) {
        stacks = next != null ? new ArrayList<>(next) : new ArrayList<>();
        refresh();
    }

    public void reloadHostViews() {
        refresh();
    }

    public void refresh() {
        if (released || stackContainer == null) {
            return;
        }
        detachHostViews();
        emptyView.setVisibility(stacks.isEmpty() ? VISIBLE : GONE);
        for (LauncherConfigModels.WidgetStackData stack : stacks) {
            if (stack == null) {
                continue;
            }
            stackContainer.addView(buildStackCard(stack));
        }
    }

    public void detachHostViews() {
        for (FrameLayout frame : hostFrames) {
            if (frame != null) {
                frame.removeAllViews();
            }
        }
        hostFrames.clear();
        if (stackContainer != null) {
            stackContainer.removeAllViews();
        }
    }

    public void clearBindings() {
        released = true;
        detachHostViews();
        stacks = new ArrayList<>();
        emptyView.setVisibility(VISIBLE);
        controller = null;
    }

    private View buildStackCard(LauncherConfigModels.WidgetStackData stack) {
        StackCardView card = new StackCardView(getContext());
        card.setOrientation(LinearLayout.VERTICAL);
        card.setContentDescription("Widget stack");
        card.setBackground(UiFactory.roundedStroke(
            getContext(), UiFactory.COLOR_AMOLED_CARD, UiFactory.COLOR_AMOLED_BORDER,
            1f, CARD_RADIUS_DP));
        int pad = UiFactory.dp(getContext(), CARD_PADDING_DP);
        card.setPadding(pad, pad, pad, pad);
        LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cardParams.bottomMargin = UiFactory.dp(getContext(), CARD_GAP_DP);
        card.setLayoutParams(cardParams);
        card.bindStack(stack);

        LinearLayout topRow = new LinearLayout(getContext());
        topRow.setOrientation(LinearLayout.HORIZONTAL);
        topRow.setGravity(Gravity.CENTER_VERTICAL);
        topRow.setBaselineAligned(false);

        int size = stack.appWidgetIds.size();
        int active = stack.activeIndex;
        TextView dots = UiFactory.text(
            getContext(), buildDots(size, active), UiFactory.COLOR_TEXT, 13f, false);
        dots.setContentDescription("Widget position");
        LinearLayout.LayoutParams dotsParams = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        dots.setLayoutParams(dotsParams);
        topRow.addView(dots);

        TextView nextPill = UiFactory.actionPill(getContext(), "Next");
        nextPill.setContentDescription("Next widget");
        nextPill.setOnClickListener(view -> cycleStack(stack, 1));
        topRow.addView(nextPill);
        card.addView(topRow);

        FrameLayout widgetFrame = new FrameLayout(getContext());
        hostFrames.add(widgetFrame);
        int heightDp = stack.heightDp > 0
            ? Math.max((int) MIN_STACK_HEIGHT_DP,
                Math.min((int) MAX_STACK_HEIGHT_DP, stack.heightDp))
            : (int) DEFAULT_STACK_HEIGHT_DP;
        int frameHeightPx = UiFactory.dp(getContext(), heightDp);
        widgetFrame.setMinimumHeight(frameHeightPx);
        LinearLayout.LayoutParams frameParams = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, frameHeightPx);
        frameParams.topMargin = UiFactory.dp(getContext(), ROW_GAP_DP);
        frameParams.bottomMargin = UiFactory.dp(getContext(), ROW_GAP_DP);
        widgetFrame.setLayoutParams(frameParams);

        AppWidgetHostView hostView = null;
        int activeId = size > 0 && active >= 0 && active < size
            ? stack.appWidgetIds.get(active) : -1;
        if (controller != null && activeId >= 0) {
            hostView = controller.createHostView(activeId);
        }
        if (hostView != null) {
            widgetFrame.addView(hostView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
            final AppWidgetHostView sizedHost = hostView;
            widgetFrame.post(() -> {
                if (released || sizedHost.getParent() != widgetFrame) {
                    return;
                }
                int w = widgetFrame.getWidth();
                int h = widgetFrame.getHeight();
                if (w <= 0 || h <= 0) {
                    return;
                }
                try {
                    sizedHost.updateAppWidgetSize(
                        new Bundle(), Collections.singletonList(new SizeF(w, h)));
                } catch (RuntimeException ignored) {
                    // Host/provider does not accept explicit size hints; fixed frame still applies.
                }
            });
        } else {
            TextView unavailable = UiFactory.text(
                getContext(), "Widget unavailable", UiFactory.COLOR_TEXT_SECONDARY, 13f, false);
            unavailable.setGravity(Gravity.CENTER);
            widgetFrame.addView(unavailable, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        }
        card.addView(widgetFrame);

        LinearLayout actionRow = new LinearLayout(getContext());
        actionRow.setOrientation(LinearLayout.HORIZONTAL);
        actionRow.setBaselineAligned(false);
        Button addToStack = UiFactory.secondaryButton(getContext(), "Add to stack");
        Button remove = UiFactory.secondaryButton(getContext(), "Remove");
        LinearLayout.LayoutParams addStackParams = new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        addStackParams.setMarginEnd(UiFactory.dp(getContext(), BUTTON_GAP_DP));
        addToStack.setLayoutParams(addStackParams);
        remove.setLayoutParams(new LinearLayout.LayoutParams(
            0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        addToStack.setOnClickListener(view -> {
            if (this.listener != null) {
                this.listener.onAddWidget(stack.stackId);
            }
        });
        remove.setOnClickListener(view -> {
            if (this.listener == null) {
                return;
            }
            if (stack.appWidgetIds.size() <= 1) {
                this.listener.onRemoveStack(stack.stackId);
            } else {
                this.listener.onRemoveWidget(stack.stackId, activeId);
            }
        });
        actionRow.addView(addToStack);
        actionRow.addView(remove);
        card.addView(actionRow);
        return card;
    }

    private void cycleStack(LauncherConfigModels.WidgetStackData stack, int delta) {
        if (listener == null || stack == null) {
            return;
        }
        int size = stack.appWidgetIds.size();
        if (size <= 1) {
            return;
        }
        int next = HomeLayoutMath.nextStackIndex(stack.activeIndex, size, delta);
        listener.onCycleStack(stack.stackId, next);
    }

    private static String buildDots(int size, int active) {
        if (size <= 0) {
            return "\u25cb";
        }
        StringBuilder builder = new StringBuilder();
        int clamped = Math.max(0, Math.min(active, size - 1));
        for (int i = 0; i < size; i++) {
            if (i > 0) {
                builder.append(' ');
            }
            builder.append(i == clamped ? '\u25cf' : '\u25cb');
        }
        return builder.toString();
    }

    private final class StackCardView extends LinearLayout
            implements SnapPageLayout.HorizontalGestureTarget {

        private final GestureDetector detector;
        private LauncherConfigModels.WidgetStackData stack;

        StackCardView(Context context) {
            super(context);
            detector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
                @Override
                public boolean onDown(MotionEvent event) {
                    return true;
                }

                @Override
                public boolean onFling(MotionEvent first, MotionEvent second,
                        float velocityX, float velocityY) {
                    if (first == null || second == null || stack == null) {
                        return false;
                    }
                    float minVelocity = UiFactory.dp(getContext(), SWIPE_VELOCITY_DP);
                    if (Math.abs(velocityX) <= Math.abs(velocityY)
                            || Math.abs(velocityX) <= minVelocity) {
                        return false;
                    }
                    cycleStack(stack, velocityX < 0f ? 1 : -1);
                    return true;
                }
            });
        }

        void bindStack(LauncherConfigModels.WidgetStackData stack) {
            this.stack = stack;
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            detector.onTouchEvent(event);
            super.dispatchTouchEvent(event);
            return true;
        }
    }
}
