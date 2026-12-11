package com.n.clock;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.View;

import java.util.Calendar;

public class AnalogClockView extends View {

    private static final int RING_COLOR = Color.parseColor("#1C1C1E");
    private static final int FACE_COLOR = Color.parseColor("#111111");
    private static final int HOUR_COLOR = Color.parseColor("#A1A1A6");
    private static final int HAND_COLOR = Color.parseColor("#FFFFFF");

    private final Paint ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint facePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint hourPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint minutePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint secondPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path handPath = new Path();
    private final Calendar nowCal = Calendar.getInstance();

    private float centerX;
    private float centerY;
    private float radius;

    public AnalogClockView(Context context) {
        super(context);
        init();
    }

    public AnalogClockView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        ringPaint.setColor(RING_COLOR);
        ringPaint.setStyle(Paint.Style.STROKE);

        facePaint.setColor(FACE_COLOR);
        facePaint.setStyle(Paint.Style.FILL);

        hourPaint.setColor(HOUR_COLOR);
        hourPaint.setStyle(Paint.Style.FILL);

        minutePaint.setColor(HAND_COLOR);
        minutePaint.setStyle(Paint.Style.FILL);

        secondPaint.setColor(Color.parseColor("#636366"));
        secondPaint.setStrokeCap(Paint.Cap.ROUND);
        secondPaint.setStyle(Paint.Style.STROKE);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        centerX = w / 2f;
        centerY = h / 2f;
        radius = Math.min(w, h) / 2f;
        if (radius <= 0) return;
        ringPaint.setStrokeWidth(radius * 0.15f);
        secondPaint.setStrokeWidth(radius * 0.010f);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (radius <= 0) return;

        canvas.drawCircle(centerX, centerY, radius * 0.895f, ringPaint);
        canvas.drawCircle(centerX, centerY, radius * 0.82f, facePaint);

        nowCal.setTimeInMillis(System.currentTimeMillis());
        Calendar now = nowCal;
        float seconds = now.get(Calendar.SECOND) + now.get(Calendar.MILLISECOND) / 1000f;
        float minutes = now.get(Calendar.MINUTE) + seconds / 60f;
        float hours = (now.get(Calendar.HOUR) % 12) + minutes / 60f;

        drawHand(canvas, hours * 30f, radius * 0.42f, radius * 0.075f, hourPaint);
        drawHand(canvas, minutes * 6f, radius * 0.62f, radius * 0.055f, minutePaint);
        drawSecondHand(canvas, seconds);

        canvas.drawCircle(centerX, centerY, radius * 0.03f, minutePaint);
    }

    private void drawHand(Canvas canvas, float degrees, float length, float width, Paint paint) {
        double rad = Math.toRadians(degrees);
        float ux = (float) Math.sin(rad);
        float uy = (float) -Math.cos(rad);
        float px = -uy;
        float py = ux;

        handPath.reset();
        handPath.moveTo(centerX - ux * length * 0.14f + px * width * 0.30f,
                centerY - uy * length * 0.14f + py * width * 0.30f);
        handPath.lineTo(centerX + ux * length * 0.18f + px * width * 0.50f,
                centerY + uy * length * 0.18f + py * width * 0.50f);
        handPath.lineTo(centerX + ux * length * 0.90f + px * width * 0.10f,
                centerY + uy * length * 0.90f + py * width * 0.10f);
        handPath.lineTo(centerX + ux * length, centerY + uy * length);
        handPath.lineTo(centerX + ux * length * 0.90f - px * width * 0.10f,
                centerY + uy * length * 0.90f - py * width * 0.10f);
        handPath.lineTo(centerX + ux * length * 0.18f - px * width * 0.50f,
                centerY + uy * length * 0.18f - py * width * 0.50f);
        handPath.lineTo(centerX - ux * length * 0.14f - px * width * 0.30f,
                centerY - uy * length * 0.14f - py * width * 0.30f);
        handPath.close();

        canvas.drawPath(handPath, paint);
    }

    private void drawSecondHand(Canvas canvas, float seconds) {
        double rad = Math.toRadians(seconds * 6f);
        float ux = (float) Math.sin(rad);
        float uy = (float) -Math.cos(rad);

        canvas.drawLine(
                centerX - ux * radius * 0.14f, centerY - uy * radius * 0.14f,
                centerX + ux * radius * 0.95f, centerY + uy * radius * 0.95f,
                secondPaint);
    }
}
