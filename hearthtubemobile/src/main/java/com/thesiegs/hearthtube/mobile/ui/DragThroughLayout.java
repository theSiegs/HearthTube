package com.thesiegs.hearthtube.mobile.ui;

import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.LinearLayout;

import androidx.annotation.Nullable;

/**
 * A bar or header that floats over a list: its taps stay its own (buttons, pills), but a drag up or down that starts
 * on it scrolls the list under it, as a drag on YouTube's channel banner scrolls the page. A sideways drag on a strip
 * of pills stays the strip's (it keeps the touch for itself).
 */
public class DragThroughLayout extends LinearLayout {
    private final int mSlop;
    @Nullable
    private View mTarget;
    private float mDownX;
    private float mDownY;
    private long mDownTime;
    private boolean mForwarding;

    public DragThroughLayout(Context context) {
        super(context);
        mSlop = ViewConfiguration.get(context).getScaledTouchSlop();
    }

    /** The list a drag goes to */
    public void setTarget(@Nullable View target) {
        mTarget = target;
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        return track(event);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (mForwarding) {
            forward(event, event.getActionMasked());
            if (event.getActionMasked() == MotionEvent.ACTION_UP || event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                mForwarding = false;
            }
            return true;
        }

        // A touch on the bar's own background: keep following it, a drag may come
        track(event);
        return mTarget != null;
    }

    /** Watches a touch; true once it is a drag up or down (from then on it goes to the list) */
    private boolean track(MotionEvent event) {
        if (mTarget == null) {
            return false;
        }

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                mDownX = event.getRawX();
                mDownY = event.getRawY();
                mDownTime = event.getDownTime();
                mForwarding = false;
                break;
            case MotionEvent.ACTION_MOVE:
                float dx = Math.abs(event.getRawX() - mDownX);
                float dy = Math.abs(event.getRawY() - mDownY);

                if (!mForwarding && isVerticalDrag(dx, dy, mSlop)) {
                    mForwarding = true;
                    // The list sees the whole drag: where the finger went down, then where it is
                    forwardAt(MotionEvent.ACTION_DOWN, mDownX, mDownY, event.getEventTime());
                    forward(event, MotionEvent.ACTION_MOVE);
                    return true;
                }
                break;
            default:
                break;
        }

        return mForwarding;
    }

    /** Past the touch slop, and more up or down than sideways */
    static boolean isVerticalDrag(float dx, float dy, int slop) {
        return dy > slop && dy > dx;
    }

    private void forward(MotionEvent event, int action) {
        forwardAt(action, event.getRawX(), event.getRawY(), event.getEventTime());
    }

    private void forwardAt(int action, float rawX, float rawY, long time) {
        int[] at = new int[2];
        mTarget.getLocationOnScreen(at);
        MotionEvent copy = MotionEvent.obtain(mDownTime, time, action, rawX - at[0], rawY - at[1], 0);
        mTarget.dispatchTouchEvent(copy);
        copy.recycle();
    }
}
