package com.warungka.app.ui.components;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

/**
 * Transparent rounded-rect QR viewfinder overlay using EVEN_ODD Path scrim.
 * Keeps the camera preview inside the scan box 100% clear with a thin emerald border and corner ticks.
 */
public class QrFinderOverlayView extends View {

    private final Paint scrimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint cornerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path scrimPath = new Path();
    private final RectF cutoutRect = new RectF();

    public QrFinderOverlayView(@NonNull Context context) {
        this(context, null);
    }

    public QrFinderOverlayView(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public QrFinderOverlayView(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setWillNotDraw(false);
        setClickable(false);
        setFocusable(false);

        scrimPaint.setStyle(Paint.Style.FILL);
        scrimPaint.setColor(Color.parseColor("#8C000000"));

        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(dp(1.5f));
        borderPaint.setColor(Color.parseColor("#CC00A854"));

        cornerPaint.setStyle(Paint.Style.STROKE);
        cornerPaint.setStrokeWidth(dp(3.2f));
        cornerPaint.setStrokeCap(Paint.Cap.ROUND);
        cornerPaint.setColor(Color.parseColor("#00A854"));

        scrimPath.setFillType(Path.FillType.EVEN_ODD);
    }

    public RectF getCutoutRect() {
        return new RectF(cutoutRect);
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth();
        float h = getHeight();
        if (w <= 0 || h <= 0) return;

        float boxSize = Math.min(w * 0.56f, h * 0.72f);
        float left = (w - boxSize) / 2f;
        float top = (h - boxSize) / 2f;
        float right = left + boxSize;
        float bottom = top + boxSize;
        float radius = dp(16f);

        cutoutRect.set(left, top, right, bottom);

        // 1. Dark scrim around the clear rounded-rect hole (EVEN_ODD path)
        scrimPath.reset();
        scrimPath.addRect(0f, 0f, w, h, Path.Direction.CW);
        scrimPath.addRoundRect(cutoutRect, radius, radius, Path.Direction.CW);
        canvas.drawPath(scrimPath, scrimPaint);

        // 2. Thin emerald outline around the transparent cutout
        canvas.drawRoundRect(cutoutRect, radius, radius, borderPaint);

        // 3. Crisp corner brackets
        float tick = dp(20f);
        // Top-left
        canvas.drawLine(left, top + radius, left, top + radius + tick, cornerPaint);
        canvas.drawLine(left + radius, top, left + radius + tick, top, cornerPaint);
        // Top-right
        canvas.drawLine(right, top + radius, right, top + radius + tick, cornerPaint);
        canvas.drawLine(right - radius, top, right - radius - tick, top, cornerPaint);
        // Bottom-left
        canvas.drawLine(left, bottom - radius, left, bottom - radius - tick, cornerPaint);
        canvas.drawLine(left + radius, bottom, left + radius + tick, bottom, cornerPaint);
        // Bottom-right
        canvas.drawLine(right, bottom - radius, right, bottom - radius - tick, cornerPaint);
        canvas.drawLine(right - radius, bottom, right - radius - tick, bottom, cornerPaint);
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
