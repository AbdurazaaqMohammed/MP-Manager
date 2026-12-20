package io.github.ratul.topactivity.manager;

import android.annotation.SuppressLint;
import android.util.Pair;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowManager;

import io.github.ratul.topactivity.extensions.GenericExtensions;

public class DragTouchManager implements View.OnTouchListener {

    private final WindowManager windowManager;
    private final WindowManager.LayoutParams params;
    private int xInitCord;
    private int yInitCord;
    private int xInitMargin;
    private int yInitMargin;
    private int touchSlop = -1;
    private boolean moved;

    public DragTouchManager(WindowManager windowManager, WindowManager.LayoutParams params) {
        this.windowManager = windowManager;
        this.params = params;
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouch(View view, MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                if (touchSlop < 0) {
                    touchSlop = ViewConfiguration.get(view.getContext()).getScaledTouchSlop();
                }
                xInitCord = Math.round(event.getRawX());
                yInitCord = Math.round(event.getRawY());
                xInitMargin = params.x;
                yInitMargin = params.y;
                moved = false;
                return true;

            case MotionEvent.ACTION_MOVE:
                int dx = Math.round(event.getRawX()) - xInitCord;
                int dy = Math.round(event.getRawY()) - yInitCord;
                if (!moved && (Math.abs(dx) > touchSlop || Math.abs(dy) > touchSlop)) {
                    moved = true;
                }
                if (moved) {
                    Pair<Integer, Integer> screen = GenericExtensions.getScreenSize(windowManager);
                    int width = view.getWidth() > 0 ? view.getWidth() : params.width;
                    int height = view.getHeight() > 0 ? view.getHeight() : 0;
                    OverlayWindowGeometry.Position position = OverlayWindowGeometry.drag(
                            xInitMargin, yInitMargin, dx, dy, width, height,
                            screen.first, screen.second);
                    if (position.x != params.x || position.y != params.y) {
                        params.x = position.x;
                        params.y = position.y;
                        try {
                            windowManager.updateViewLayout(view, params);
                        } catch (RuntimeException ignored) {
                        }
                    }
                }
                return true;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                moved = false;
                return true;

            default:
                return false;
        }
    }
}
