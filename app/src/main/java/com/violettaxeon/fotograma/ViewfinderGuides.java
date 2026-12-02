package com.violettaxeon.fotograma;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.view.Surface;
import android.view.View;

final class ViewfinderGuides extends View implements SensorEventListener {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final SensorManager sensors;
    private final Sensor gravity;
    private float filteredX, filteredY;
    private boolean hasSample;
    private int grid;
    private boolean level;
    private float roll = Float.NaN;
    private float aspect;
    private float focusX, focusY;
    private boolean focusVisible;
    private boolean focusConfirmed;
    private int focusRequest;
    private final Runnable hideFocus = this::hideFocusMarker;

    ViewfinderGuides(Context context) {
        super(context);
        sensors = context.getSystemService(SensorManager.class);
        Sensor preferred = sensors == null ? null : sensors.getDefaultSensor(Sensor.TYPE_GRAVITY);
        gravity = preferred != null || sensors == null ? preferred
                : sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void configure(int grid, boolean level) {
        this.grid = grid;
        this.level = level;
        invalidate();
    }

    void setAspect(float aspect) {
        this.aspect = aspect;
        invalidate();
    }

    void resume() {
        if (gravity != null) sensors.registerListener(this, gravity, SensorManager.SENSOR_DELAY_UI);
    }

    void pause() {
        if (sensors != null) sensors.unregisterListener(this);
        roll = Float.NaN;
        hasSample = false;
        hideFocusMarker();
    }

    boolean containsPreviewPoint(float x, float y) {
        float width = getWidth();
        float height = getHeight();
        if (aspect > 0f) {
            width = Math.min(width, height * aspect);
            height = width / aspect;
        }
        return Math.abs(x - getWidth() / 2f) <= width / 2
                && Math.abs(y - getHeight() / 2f) <= height / 2;
    }

    int showFocus(float x, float y) {
        removeCallbacks(hideFocus);
        focusX = x;
        focusY = y;
        focusVisible = true;
        focusConfirmed = false;
        postDelayed(hideFocus, 2200);
        invalidate();
        return ++focusRequest;
    }

    void finishFocus(int request, boolean confirmed) {
        if (!focusVisible || request != focusRequest) return;
        focusConfirmed = confirmed;
        invalidate();
        if (confirmed) {
            removeCallbacks(hideFocus);
            postDelayed(hideFocus, 1050);
        }
    }

    void hideFocusMarker() {
        removeCallbacks(hideFocus);
        focusVisible = false;
        focusRequest++;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        float w = getWidth(), h = getHeight();
        if (aspect > 0f) {
            w = Math.min(w, h * aspect);
            h = w / aspect;
        }
        float x = (getWidth() - w) / 2, y = (getHeight() - h) / 2;
        paint.setStrokeWidth(CaptureUi.dp(getContext(), 1));
        paint.setColor(0x66f3ffff);
        if (grid != 0) {
            int columns = grid == 3 ? 4 : 3;
            int rows = grid == 1 ? 3 : 4;
            for (int i = 1; i < columns; i++) {
                float line = x + w * i / columns;
                canvas.drawLine(line, y, line, y + h, paint);
            }
            for (int i = 1; i < rows; i++) {
                float line = y + h * i / rows;
                canvas.drawLine(x, line, x + w, line, paint);
            }
        }
        if (level && Float.isFinite(roll)) {
            paint.setColor(Math.abs(roll) < 2f ? CaptureUi.accent(getContext()) : 0xfff6f2ed);
            paint.setStrokeWidth(CaptureUi.dp(getContext(), 2));
            canvas.save();
            canvas.translate(getWidth() / 2f, getHeight() / 2f);
            canvas.rotate(roll);
            canvas.drawLine(-w * 0.13f, 0, w * 0.13f, 0, paint);
            canvas.restore();
        }
        if (focusVisible) {
            int radius = CaptureUi.dp(getContext(), 28);
            int stroke = CaptureUi.dp(getContext(), 2);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(stroke + CaptureUi.dp(getContext(), 2));
            paint.setColor(0xb0202020);
            canvas.drawRoundRect(focusX - radius, focusY - radius, focusX + radius, focusY + radius,
                    CaptureUi.dp(getContext(), 8), CaptureUi.dp(getContext(), 8), paint);
            paint.setStrokeWidth(stroke);
            paint.setColor(focusConfirmed ? CaptureUi.accent(getContext()) : 0xfffafafa);
            canvas.drawRoundRect(focusX - radius, focusY - radius, focusX + radius, focusY + radius,
                    CaptureUi.dp(getContext(), 8), CaptureUi.dp(getContext(), 8), paint);
            paint.setStyle(Paint.Style.FILL);
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (!level || getDisplay() == null) return;
        float x = event.values[0], y = event.values[1];
        if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            filteredX = hasSample ? 0.85f * filteredX + 0.15f * x : x;
            filteredY = hasSample ? 0.85f * filteredY + 0.15f * y : y;
            hasSample = true;
            x = filteredX;
            y = filteredY;
        }
        if (Math.hypot(x, y) < 3f) {
            roll = Float.NaN;
        } else {
            int rotation = getDisplay().getRotation();
            double angle = Math.toDegrees(Math.atan2(x, y)) - switch (rotation) {
                case Surface.ROTATION_90 -> 90;
                case Surface.ROTATION_180 -> 180;
                case Surface.ROTATION_270 -> 270;
                default -> 0;
            };
            roll = (float) Math.IEEEremainder(angle, 180);
        }
        invalidate();
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {}
}
