package io.github.abdurazaaqmohammed.ui.main;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.widget.HorizontalScrollView;

/** Horizontal bottom-bar scroller that observes gestures before child interception. */
public class BottomBarGestureScrollView extends HorizontalScrollView {

    public interface GestureObserver {
        /** Returns true once a gesture should be handled instead of scrolling/clicking. */
        boolean onTouchEvent(MotionEvent event);
    }

    private GestureObserver gestureObserver;
    private boolean gestureClaimed;

    public BottomBarGestureScrollView(Context context) {
        super(context);
    }

    public BottomBarGestureScrollView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    public BottomBarGestureScrollView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
    }

    public void setGestureObserver(GestureObserver observer) {
        gestureObserver = observer;
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent event) {
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_DOWN) gestureClaimed = false;

        if (gestureObserver != null && gestureObserver.onTouchEvent(event)) {
            gestureClaimed = true;
        }

        boolean handled = super.dispatchTouchEvent(event);
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            gestureClaimed = false;
        }
        return handled;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        return gestureClaimed || super.onInterceptTouchEvent(event);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return gestureClaimed || super.onTouchEvent(event);
    }
}
