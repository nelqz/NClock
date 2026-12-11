package com.n.clock;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;

public class WheelPickerView extends View {

    public interface Formatter {
        String format(int value);
    }

    public interface OnValueChangedListener {
        void onValueChanged(WheelPickerView picker, int value);
    }

    private static final int CENTER_COLOR = Color.WHITE;
    private static final int SIDE_COLOR = Color.parseColor("#3A3A3C");

    private final Paint centerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sidePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private int minValue = 0;
    private int maxValue = 59;
    private int value = 0;
    private Formatter formatter;
    private OnValueChangedListener listener;

    private float centerX;
    private float centerY;
    private float itemHeight;
    private float scrollOffset = 0f;
    private float centerTextSize;
    private float sideTextSize;

    private float startY;
    private float lastY;
    private boolean dragging = false;
    private VelocityTracker velocityTracker;
    private ValueAnimator snapAnimator;

    public WheelPickerView(Context context) {
        super(context);
        init();
    }

    public WheelPickerView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        centerPaint.setColor(CENTER_COLOR);
        centerPaint.setTextAlign(Paint.Align.CENTER);
        centerPaint.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        sidePaint.setColor(SIDE_COLOR);
        sidePaint.setTextAlign(Paint.Align.CENTER);
        sidePaint.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        formatter = v -> String.format("%02d", v);
    }

    public void setRange(int min, int max) {
        minValue = min;
        maxValue = max;
        value = Math.max(min, Math.min(max, value));
        updateContentDescription();
        invalidate();
    }

    public void setFormatter(Formatter f) {
        formatter = f != null ? f : (v -> String.format("%02d", v));
        invalidate();
    }

    public void setOnValueChangedListener(OnValueChangedListener l) {
        listener = l;
    }

    public int getValue() {
        return value;
    }

    public void setValue(int newValue) {
        value = wrap(newValue);
        scrollOffset = 0f;
        invalidate();
        updateContentDescription();
    }

    private int wrap(int v) {
        int range = maxValue - minValue + 1;
        if (range <= 0) return minValue;
        int r = (v - minValue) % range;
        if (r < 0) r += range;
        return minValue + r;
    }

    private void applyStep(int step) {
        if (step == 0) return;
        value = wrap(value + step);
        updateContentDescription();
        invalidate();
        if (listener != null) listener.onValueChanged(this, value);
    }

    private void updateContentDescription() {
        setContentDescription(formatter.format(value));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) {
            int h = (int) (52 * getResources().getDisplayMetrics().density * 3);
            setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), h);
        } else {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec);
        }
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        centerX = w / 2f;
        centerY = h / 2f;
        itemHeight = h / 3f;
        centerTextSize = itemHeight * 0.82f;
        sideTextSize = itemHeight * 0.62f;
        centerPaint.setTextSize(centerTextSize);
        sidePaint.setTextSize(sideTextSize);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (itemHeight <= 0) return;
        float centerBaseline = centerY - (centerPaint.getFontMetrics().ascent
                + centerPaint.getFontMetrics().descent) / 2f;
        float sideBaseline = centerY - (sidePaint.getFontMetrics().ascent
                + sidePaint.getFontMetrics().descent) / 2f;
        for (int delta = -2; delta <= 2; delta++) {
            boolean isCenter = delta == 0;
            float y = centerY + delta * itemHeight + scrollOffset;
            if (y < -itemHeight || y > getHeight() + itemHeight) continue;
            String text = formatter.format(wrap(value + delta));
            if (isCenter) {
                canvas.drawText(text, centerX, centerBaseline + scrollOffset, centerPaint);
            } else {
                canvas.drawText(text, centerX, sideBaseline + y - centerY, sidePaint);
            }
        }
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (!isEnabled()) return false;
        if (velocityTracker == null) velocityTracker = VelocityTracker.obtain();
        velocityTracker.addMovement(event);

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                cancelSnap();
                startY = event.getY();
                lastY = event.getY();
                dragging = false;
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                return true;

            case MotionEvent.ACTION_MOVE: {
                float stepDy = event.getY() - lastY;
                lastY = event.getY();
                if (Math.abs(event.getY() - startY) > itemHeight * 0.18f) dragging = true;
                if (dragging) {
                    scrollOffset += stepDy;
                    normalizeOffset();
                    invalidate();
                }
                return true;
            }

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL: {
                float totalDy = event.getY() - startY;
                velocityTracker.computeCurrentVelocity(1000);
                float velocityY = velocityTracker.getYVelocity();
                recycleTracker();

                if (!dragging && Math.abs(totalDy) < itemHeight * 0.18f) {
                    applyStep(event.getY() < centerY ? -1 : 1);
                    scrollOffset = 0f;
                    invalidate();
                } else {
                    snapOnRelease(velocityY);
                }
                if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                return true;
            }
        }
        return super.onTouchEvent(event);
    }

    private void normalizeOffset() {
        while (scrollOffset >= itemHeight) {
            scrollOffset -= itemHeight;
            value = wrap(value - 1);
            updateContentDescription();
            if (listener != null) listener.onValueChanged(this, value);
        }
        while (scrollOffset <= -itemHeight) {
            scrollOffset += itemHeight;
            value = wrap(value + 1);
            updateContentDescription();
            if (listener != null) listener.onValueChanged(this, value);
        }
    }

    private void snapOnRelease(float velocityY) {
        int snapStep = 0;
        if (scrollOffset > itemHeight * 0.5f) {
            snapStep = -1;
        } else if (scrollOffset < -itemHeight * 0.5f) {
            snapStep = 1;
        }
        if (velocityY < -900f) {
            snapStep += 2;
        } else if (velocityY > 900f) {
            snapStep -= 2;
        }
        if (snapStep != 0) {
            value = wrap(value + snapStep);
            updateContentDescription();
            if (listener != null) listener.onValueChanged(this, value);
        }
        // The item that ends up centred sat snapStep rows away before the
        // change, at scrollOffset + snapStep * itemHeight. Animating from
        // there keeps flings continuous instead of jumping (the old code
        // ignored the velocity steps, so the wheel teleported).
        startSnapAnimation(scrollOffset + snapStep * itemHeight);
    }

    private void startSnapAnimation(float from) {
        cancelSnap();
        if (Math.abs(from) < 1f) {
            scrollOffset = 0f;
            invalidate();
            return;
        }
        snapAnimator = ValueAnimator.ofFloat(from, 0f);
        snapAnimator.setDuration(130);
        snapAnimator.addUpdateListener(a -> {
            scrollOffset = (float) a.getAnimatedValue();
            invalidate();
        });
        snapAnimator.start();
    }

    private void cancelSnap() {
        if (snapAnimator != null) {
            snapAnimator.cancel();
            snapAnimator = null;
        }
    }

    private void recycleTracker() {
        if (velocityTracker != null) {
            velocityTracker.recycle();
            velocityTracker = null;
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        cancelSnap();
        recycleTracker();
    }
}
