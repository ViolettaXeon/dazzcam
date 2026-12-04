package com.violettaxeon.fotograma;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.MotionEvent;
import android.view.View;

final class PhotoCropView extends View {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final RectF image = new RectF(), crop = new RectF(), start = new RectF();
    private final RectF selected = new RectF(.08f, .08f, .92f, .92f);
    private Bitmap photo;
    private float downX, downY;
    private int edgeX, edgeY;
    private boolean dragging;

    PhotoCropView(Context context) {
        super(context);
        setBackgroundColor(Color.BLACK);
        setContentDescription("Área de recorte. Arrastra las esquinas o mueve el marco.");
    }

    void setPhoto(Bitmap photo) {
        this.photo = photo;
        fitImage();
        invalidate();
    }

    boolean hasPhoto() {
        return photo != null;
    }

    RectF selection() {
        return new RectF(selected);
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        fitImage();
    }

    private void fitImage() {
        if (photo == null) return;
        float scale = Math.min(getWidth() / (float) photo.getWidth(), getHeight() / (float) photo.getHeight());
        float width = photo.getWidth() * scale, height = photo.getHeight() * scale;
        image.set((getWidth() - width) / 2, (getHeight() - height) / 2,
                (getWidth() + width) / 2, (getHeight() + height) / 2);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (photo == null || image.isEmpty()) return;
        paint.setColor(Color.WHITE);
        canvas.drawBitmap(photo, null, image, paint);
        crop.set(image.left + selected.left * image.width(), image.top + selected.top * image.height(),
                image.left + selected.right * image.width(), image.top + selected.bottom * image.height());
        paint.setColor(0x99000000);
        canvas.drawRect(image.left, image.top, image.right, crop.top, paint);
        canvas.drawRect(image.left, crop.bottom, image.right, image.bottom, paint);
        canvas.drawRect(image.left, crop.top, crop.left, crop.bottom, paint);
        canvas.drawRect(crop.right, crop.top, image.right, crop.bottom, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(CaptureUi.dp(getContext(), 2));
        paint.setColor(Color.WHITE);
        canvas.drawRect(crop, paint);
        paint.setStyle(Paint.Style.FILL);
        float radius = CaptureUi.dp(getContext(), 5);
        canvas.drawCircle(crop.left, crop.top, radius, paint);
        canvas.drawCircle(crop.right, crop.top, radius, paint);
        canvas.drawCircle(crop.left, crop.bottom, radius, paint);
        canvas.drawCircle(crop.right, crop.bottom, radius, paint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (photo == null || image.isEmpty()) return false;
        float x = (event.getX() - image.left) / image.width();
        float y = (event.getY() - image.top) / image.height();
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN -> {
                float reach = CaptureUi.dp(getContext(), 24);
                if (event.getX() < crop.left - reach || event.getX() > crop.right + reach
                        || event.getY() < crop.top - reach || event.getY() > crop.bottom + reach) return false;
                edgeX = edge(event.getX(), crop.left, crop.right, reach);
                edgeY = edge(event.getY(), crop.top, crop.bottom, reach);
                start.set(selected);
                downX = x;
                downY = y;
                dragging = true;
                return true;
            }
            case MotionEvent.ACTION_MOVE -> {
                if (!dragging) return false;
                float dx = x - downX, dy = y - downY;
                if (edgeX == 0 && edgeY == 0) {
                    selected.set(start);
                    selected.offset(clamp(dx, -start.left, 1 - start.right),
                            clamp(dy, -start.top, 1 - start.bottom));
                } else {
                    if (edgeX < 0) selected.left = clamp(start.left + dx, 0, start.right - .08f);
                    if (edgeX > 0) selected.right = clamp(start.right + dx, start.left + .08f, 1);
                    if (edgeY < 0) selected.top = clamp(start.top + dy, 0, start.bottom - .08f);
                    if (edgeY > 0) selected.bottom = clamp(start.bottom + dy, start.top + .08f, 1);
                }
                invalidate();
                return true;
            }
            case MotionEvent.ACTION_CANCEL -> {
                if (dragging) {
                    selected.set(start);
                    invalidate();
                }
                dragging = false;
                return true;
            }
            case MotionEvent.ACTION_UP -> {
                dragging = false;
                performClick();
                return true;
            }
            default -> { return dragging; }
        }
    }

    @Override public boolean performClick() {
        super.performClick();
        return true;
    }

    private static int edge(float coordinate, float lower, float upper, float reach) {
        float fromLower = Math.abs(coordinate - lower), fromUpper = Math.abs(coordinate - upper);
        return Math.min(fromLower, fromUpper) > reach ? 0 : fromLower <= fromUpper ? -1 : 1;
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }
}
