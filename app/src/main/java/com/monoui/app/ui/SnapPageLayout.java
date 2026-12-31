package com.monoui.app.ui;

import android.content.Context;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.HorizontalScrollView;
import android.widget.Scroller;

import com.monoui.app.core.HomeLayoutMath;

/**
 * Lightweight pure-framework horizontal snap pager (no AndroidX/ViewPager2).
 * Intercepts only clearly horizontal drags so vertical scrolling inside pages
 * stays uninterrupted, supports edge resistance, velocity flings via Scroller,
 * and maps each child page to a semantic {@link HomeLayoutMath.PageId}.
 */
public final class SnapPageLayout extends ViewGroup {

    public interface OnPageChangedListener {
        void onPageChanged(HomeLayoutMath.PageId pageId, int index);
    }

    /** Marker for descendants that own horizontal drag gestures (e.g., widget stack cards). */
    public interface HorizontalGestureTarget {
    }

    private static final int INVALID_POINTER = -1;
    private static final float EDGE_RESISTANCE = 0.35f;
    private static final int SCROLL_DURATION_MIN_MS = 150;
    private static final int SCROLL_DURATION_MAX_MS = 320;
    private static final float SCROLL_DURATION_PER_PX_MS = 0.35f;

    private final Scroller scroller;
    private final int touchSlop;
    private final int minFlingVelocity;
    private final int maxFlingVelocity;
    private VelocityTracker velocityTracker;
    private OnPageChangedListener pageChangedListener;
    private HomeLayoutMath.PageId[] pageIds;
    private int currentIndex;
    private int activePointerId = INVALID_POINTER;
    private float downX;
    private float downY;
    private float lastX;
    private boolean dragging;
    private boolean childHorizontalScroll;

    public SnapPageLayout(Context context) {
        super(context);
        setWillNotDraw(true);
        scroller = new Scroller(context);
        ViewConfiguration configuration = ViewConfiguration.get(context);
        touchSlop = configuration.getScaledTouchSlop();
        minFlingVelocity = configuration.getScaledMinimumFlingVelocity();
        maxFlingVelocity = configuration.getScaledMaximumFlingVelocity();
    }

    public void setOnPageChangedListener(OnPageChangedListener listener) {
        pageChangedListener = listener;
    }

    /** Declares one PageId per child in child order. */
    public void setPageIds(HomeLayoutMath.PageId[] ids) {
        pageIds = ids != null ? ids.clone() : null;
        int count = getChildCount();
        if (count <= 0) {
            currentIndex = 0;
            return;
        }
        int clamped = Math.max(0, Math.min(currentIndex, count - 1));
        if (clamped != currentIndex) {
            currentIndex = clamped;
            requestLayout();
        }
    }

    public int getCurrentIndex() {
        int count = getChildCount();
        if (count <= 0) {
            return 0;
        }
        return Math.max(0, Math.min(currentIndex, count - 1));
    }

    public HomeLayoutMath.PageId getCurrentPageId() {
        return pageIdAt(getCurrentIndex());
    }

    public void setCurrentPage(HomeLayoutMath.PageId pageId, boolean animate) {
        int index = indexOfPage(pageId);
        if (index >= 0) {
            setCurrentIndex(index, animate);
        }
    }

    public void setCurrentIndex(int index, boolean animate) {
        int count = getChildCount();
        if (count <= 0) {
            currentIndex = 0;
            return;
        }
        int target = Math.max(0, Math.min(index, count - 1));
        int previous = currentIndex;
        currentIndex = target;
        int targetX = getWidth() > 0 ? target * getWidth() : 0;
        if (getWidth() <= 0 || !animate) {
            abortScroll();
            scrollTo(targetX, 0);
        } else {
            int startX = getScrollX();
            int delta = targetX - startX;
            abortScroll();
            if (delta != 0) {
                int duration = Math.min(SCROLL_DURATION_MAX_MS, Math.max(
                    SCROLL_DURATION_MIN_MS,
                    Math.round(Math.abs(delta) * SCROLL_DURATION_PER_PX_MS)));
                scroller.startScroll(startX, 0, delta, 0, duration);
                postInvalidateOnAnimation();
            } else {
                scrollTo(targetX, 0);
            }
        }
        if (previous != target && pageChangedListener != null) {
            pageChangedListener.onPageChanged(pageIdAt(target), target);
        }
    }

    private int indexOfPage(HomeLayoutMath.PageId pageId) {
        if (pageId == null) {
            return -1;
        }
        int count = getChildCount();
        for (int i = 0; i < count; i++) {
            if (pageIdAt(i) == pageId) {
                return i;
            }
        }
        return -1;
    }

    private HomeLayoutMath.PageId pageIdAt(int index) {
        if (pageIds != null && index >= 0 && index < pageIds.length && pageIds[index] != null) {
            return pageIds[index];
        }
        return index == 0 ? HomeLayoutMath.PageId.HOME : HomeLayoutMath.PageId.APPS;
    }

    private void abortScroll() {
        if (!scroller.isFinished()) {
            scroller.abortAnimation();
        }
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        int width = MeasureSpec.getSize(widthMeasureSpec);
        int height = MeasureSpec.getSize(heightMeasureSpec);
        int widthMode = MeasureSpec.getMode(widthMeasureSpec);
        int heightMode = MeasureSpec.getMode(heightMeasureSpec);
        int measuredWidth = widthMode == MeasureSpec.UNSPECIFIED
            ? 0 : Math.max(0, width);
        int measuredHeight = heightMode == MeasureSpec.UNSPECIFIED
            ? 0 : Math.max(0, height);
        int exactWidthSpec = MeasureSpec.makeMeasureSpec(measuredWidth, MeasureSpec.EXACTLY);
        int exactHeightSpec = MeasureSpec.makeMeasureSpec(measuredHeight, MeasureSpec.EXACTLY);
        int count = getChildCount();
        for (int i = 0; i < count; i++) {
            getChildAt(i).measure(exactWidthSpec, exactHeightSpec);
        }
        setMeasuredDimension(measuredWidth, measuredHeight);
    }

    @Override
    protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int count = getChildCount();
        int width = right - left;
        int height = bottom - top;
        for (int i = 0; i < count; i++) {
            View child = getChildAt(i);
            int childLeft = i * width;
            child.layout(childLeft, 0, childLeft + width, height);
            child.setVisibility(VISIBLE);
        }
        if (!dragging && scroller.isFinished()) {
            scrollTo(getCurrentIndex() * width, 0);
        }
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                abortScroll();
                dragging = false;
                activePointerId = event.getPointerId(0);
                downX = event.getX(0);
                downY = event.getY(0);
                lastX = downX;
                childHorizontalScroll = isTouchInsideHorizontalScroller(this, downX, downY);
                initVelocityTracker();
                addVelocityEvent(event);
                return false;
            case MotionEvent.ACTION_POINTER_DOWN:
                return false;
            case MotionEvent.ACTION_MOVE: {
                if (childHorizontalScroll || activePointerId == INVALID_POINTER) {
                    return false;
                }
                int index = event.findPointerIndex(activePointerId);
                if (index < 0) {
                    return false;
                }
                float x = event.getX(index);
                float y = event.getY(index);
                float dx = x - downX;
                float dy = y - downY;
                if (!dragging && Math.abs(dx) > touchSlop && Math.abs(dx) > Math.abs(dy)) {
                    dragging = true;
                    lastX = x;
                    addVelocityEvent(event);
                    return true;
                }
                return dragging;
            }
            case MotionEvent.ACTION_POINTER_UP:
                onSecondaryPointerUp(event);
                return dragging;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                childHorizontalScroll = false;
                if (dragging) {
                    finishDrag(event, action == MotionEvent.ACTION_CANCEL);
                    return true;
                }
                dragging = false;
                activePointerId = INVALID_POINTER;
                recycleVelocityTracker();
                return false;
            default:
                return dragging;
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) {
            abortScroll();
            dragging = false;
            activePointerId = event.getPointerId(0);
            downX = event.getX(0);
            downY = event.getY(0);
            lastX = downX;
            initVelocityTracker();
            addVelocityEvent(event);
            if (childHorizontalScroll) {
                activePointerId = INVALID_POINTER;
                recycleVelocityTracker();
                return false;
            }
            return true;
        }
        if (action == MotionEvent.ACTION_POINTER_DOWN) {
            return true;
        }
        if (action == MotionEvent.ACTION_POINTER_UP) {
            onSecondaryPointerUp(event);
            return true;
        }
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            childHorizontalScroll = false;
            if (dragging) {
                finishDrag(event, action == MotionEvent.ACTION_CANCEL);
            } else {
                performClick();
                dragging = false;
                activePointerId = INVALID_POINTER;
                recycleVelocityTracker();
            }
            return true;
        }
        if (action == MotionEvent.ACTION_MOVE) {
            if (activePointerId == INVALID_POINTER) {
                return false;
            }
            int index = event.findPointerIndex(activePointerId);
            if (index < 0) {
                return false;
            }
            float x = event.getX(index);
            float y = event.getY(index);
            addVelocityEvent(event);
            if (!dragging) {
                float totalDx = x - downX;
                float totalDy = y - downY;
                if (Math.abs(totalDx) > touchSlop && Math.abs(totalDx) > Math.abs(totalDy)) {
                    dragging = true;
                    lastX = x;
                } else {
                    return true;
                }
            }
            float dx = x - lastX;
            lastX = x;
            int maxScroll = Math.max(0, getChildCount() - 1) * getWidth();
            int target = getScrollX() - Math.round(dx);
            if (target < 0) {
                target = Math.round(target * EDGE_RESISTANCE);
            } else if (target > maxScroll) {
                target = maxScroll + Math.round((target - maxScroll) * EDGE_RESISTANCE);
            }
            scrollTo(target, 0);
            return true;
        }
        return super.onTouchEvent(event);
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private boolean isTouchInsideHorizontalScroller(ViewGroup parent, float x, float y) {
        int scrollX = parent.getScrollX();
        int scrollY = parent.getScrollY();
        for (int i = parent.getChildCount() - 1; i >= 0; i--) {
            View child = parent.getChildAt(i);
            if (child == null || child.getVisibility() != VISIBLE) {
                continue;
            }
            float childX = x + scrollX - child.getLeft();
            float childY = y + scrollY - child.getTop();
            if (childX < 0f || childY < 0f
                    || childX > child.getWidth() || childY > child.getHeight()) {
                continue;
            }
            if (child instanceof HorizontalGestureTarget
                    || child instanceof HorizontalScrollView
                    || child.canScrollHorizontally(1)
                    || child.canScrollHorizontally(-1)) {
                return true;
            }
            if (child instanceof ViewGroup
                    && isTouchInsideHorizontalScroller((ViewGroup) child, childX, childY)) {
                return true;
            }
        }
        return false;
    }

    private void finishDrag(MotionEvent event, boolean cancelled) {
        int count = getChildCount();
        if (count <= 0) {
            dragging = false;
            activePointerId = INVALID_POINTER;
            recycleVelocityTracker();
            return;
        }
        float velocityX = 0f;
        if (!cancelled && velocityTracker != null) {
            addVelocityEvent(event);
            velocityTracker.computeCurrentVelocity(1000, maxFlingVelocity);
            if (activePointerId != INVALID_POINTER) {
                velocityX = velocityTracker.getXVelocity(activePointerId);
            }
        }
        int targetIndex;
        if (!cancelled && Math.abs(velocityX) > minFlingVelocity) {
            targetIndex = velocityX < 0f ? getCurrentIndex() + 1 : getCurrentIndex() - 1;
        } else if (getWidth() > 0) {
            targetIndex = Math.round(getScrollX() / (float) getWidth());
        } else {
            targetIndex = getCurrentIndex();
        }
        targetIndex = Math.max(0, Math.min(targetIndex, count - 1));
        dragging = false;
        activePointerId = INVALID_POINTER;
        recycleVelocityTracker();
        setCurrentIndex(targetIndex, true);
    }

    private void onSecondaryPointerUp(MotionEvent event) {
        int pointerIndex = event.getActionIndex();
        if (pointerIndex < 0 || pointerIndex >= event.getPointerCount()) {
            return;
        }
        int pointerId = event.getPointerId(pointerIndex);
        if (pointerId == activePointerId) {
            int newIndex = pointerIndex == 0 ? 1 : 0;
            if (newIndex < event.getPointerCount()) {
                activePointerId = event.getPointerId(newIndex);
                downX = event.getX(newIndex);
                downY = event.getY(newIndex);
                lastX = downX;
            }
        }
    }

    private void initVelocityTracker() {
        recycleVelocityTracker();
        velocityTracker = VelocityTracker.obtain();
    }

    private void addVelocityEvent(MotionEvent event) {
        if (velocityTracker != null) {
            velocityTracker.addMovement(event);
        }
    }

    private void recycleVelocityTracker() {
        if (velocityTracker != null) {
            velocityTracker.recycle();
            velocityTracker = null;
        }
    }

    @Override
    public void computeScroll() {
        if (scroller.computeScrollOffset()) {
            scrollTo(scroller.getCurrX(), scroller.getCurrY());
            postInvalidateOnAnimation();
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        abortScroll();
        recycleVelocityTracker();
        activePointerId = INVALID_POINTER;
        dragging = false;
        childHorizontalScroll = false;
        super.onDetachedFromWindow();
    }
}
