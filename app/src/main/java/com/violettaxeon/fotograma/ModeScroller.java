package com.violettaxeon.fotograma;

import android.content.Context;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.widget.HorizontalScrollView;

import java.util.function.BooleanSupplier;

final class ModeScroller extends HorizontalScrollView {
    interface DragListener {
        void move();
        void finish(boolean commit);
    }

    private final BooleanSupplier canChange;
    private final DragListener listener;
    private final int touchSlop;
    private float downX;
    private boolean dragging;

    ModeScroller(Context context, BooleanSupplier canChange, DragListener listener) {
        super(context);
        this.canChange = canChange;
        this.listener = listener;
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        if (event.getActionMasked() == MotionEvent.ACTION_DOWN) downX = event.getX();
        boolean intercepted = super.onInterceptTouchEvent(event);
        if (intercepted && event.getActionMasked() == MotionEvent.ACTION_MOVE) beginDrag();
        return intercepted;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) downX = event.getX();
        if (action == MotionEvent.ACTION_MOVE && Math.abs(event.getX() - downX) > touchSlop) beginDrag();
        boolean handled = super.onTouchEvent(event);
        if (dragging && (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)) {
            dragging = false;
            listener.finish(action == MotionEvent.ACTION_UP && canChange.getAsBoolean());
        }
        return handled;
    }

    @Override
    public void fling(int velocityX) {
        if (!dragging) super.fling(velocityX);
    }

    @Override
    protected void onScrollChanged(int x, int y, int oldX, int oldY) {
        super.onScrollChanged(x, y, oldX, oldY);
        if (dragging) listener.move();
    }

    private void beginDrag() {
        if (!dragging && canChange.getAsBoolean()) {
            dragging = true;
            listener.move();
        }
    }
}
