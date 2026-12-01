package com.violettaxeon.fotograma;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.os.Handler;

import androidx.camera.core.CameraEffect;
import androidx.camera.effects.Frame;
import androidx.camera.effects.OverlayEffect;

import java.util.Random;
import java.util.function.BiConsumer;

final class VideoLook implements AutoCloseable {
    final OverlayEffect effect;
    private final CaptureFilter filter;
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Random random = new Random();

    VideoLook(CaptureFilter filter, Handler handler, BiConsumer<VideoLook, Throwable> onError) {
        this.filter = filter;
        effect = new OverlayEffect(CameraEffect.PREVIEW | CameraEffect.VIDEO_CAPTURE, 0,
                handler, error -> onError.accept(this, error));
        effect.setOnDrawListener(this::draw);
    }

    private boolean draw(Frame frame) {
        Canvas canvas = frame.getOverlayCanvas();
        canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR);
        var crop = frame.getCropRect();
        int rotation = frame.getRotationDegrees();
        boolean quarterTurn = rotation % 180 != 0;
        float width = quarterTurn ? crop.height() : crop.width();
        float height = quarterTurn ? crop.width() : crop.height();
        if (width <= 0 || height <= 0) {
            return true;
        }

        int saved = canvas.save();
        canvas.translate(crop.exactCenterX(), crop.exactCenterY());
        canvas.rotate(-rotation);
        canvas.translate(-width / 2f, -height / 2f);
        canvas.clipRect(0, 0, width, height);
        switch (filter) {
            case VHS -> {
                rect(canvas, 0, 0, width, height, 0x241c3555);
                float line = Math.max(1f, height / 320f);
                for (float y = 0; y < height; y += 3f * line) {
                    rect(canvas, 0, y, width, y + line, 0x39030913);
                }
                float tracking = (frame.getTimestampNanos() % 3_000_000_000L) / 3_000_000_000f;
                rect(canvas, 0, tracking * height, width, tracking * height + 3f * line, 0x306bb2d5);
            }
            case EIGHT_MM -> {
                rect(canvas, 0, 0, width, height, 0x24a06435);
                edgeGlow(canvas, width, height, 0x980c0705);
                float rail = Math.min(width, height) * 0.047f;
                rect(canvas, 0, 0, rail, height, 0xff201711);
                for (int i = 0; i < 7; i++) {
                    float y = (i + 0.3f) * height / 7f;
                    rect(canvas, rail * 0.24f, y, rail * 0.76f, y + height * 0.043f, 0xffb29b78);
                }
                dust(canvas, width, height, frame.getTimestampNanos(), 24);
            }
            case SLIDE_P -> {
                rect(canvas, 0, 0, width, height, 0x1fc2786a);
                float matte = Math.min(width, height) * 0.048f;
                rect(canvas, 0, 0, width, matte, 0xff292420);
                rect(canvas, 0, height - matte, width, height, 0xff292420);
                rect(canvas, 0, matte, matte, height - matte, 0xff292420);
                rect(canvas, width - matte, matte, width, height - matte, 0xff292420);
            }
            case V_FUNS -> {
                rect(canvas, 0, 0, width, height, 0x1e80495a);
                paint.setColor(Color.WHITE);
                paint.setShader(new RadialGradient(width * 0.95f, height * 0.18f,
                        Math.max(width, height) * 0.65f, 0x6cff703e, 0x00ff703e,
                        Shader.TileMode.CLAMP));
                canvas.drawRect(0, 0, width, height, paint);
                paint.setShader(null);
            }
            case V_CLASSIC -> {
                rect(canvas, 0, 0, width, height, 0x225d4d35);
                edgeGlow(canvas, width, height, 0x610f1a16);
                dust(canvas, width, height, frame.getTimestampNanos(), 12);
            }
            default -> { }
        }
        canvas.restoreToCount(saved);
        return true;
    }

    private void edgeGlow(Canvas canvas, float width, float height, int edge) {
        paint.setColor(Color.WHITE);
        paint.setShader(new RadialGradient(width / 2f, height / 2f,
                Math.max(width, height) * 0.65f, Color.TRANSPARENT, edge, Shader.TileMode.CLAMP));
        canvas.drawRect(0, 0, width, height, paint);
        paint.setShader(null);
    }

    private void dust(Canvas canvas, float width, float height, long timestamp, int count) {
        random.setSeed(timestamp / 80_000_000L);
        float size = Math.max(1f, Math.min(width, height) / 350f);
        paint.setColor(0x5ceadbc8);
        for (int i = 0; i < count; i++) {
            canvas.drawCircle(random.nextFloat() * width, random.nextFloat() * height,
                    (0.45f + random.nextFloat() * 0.55f) * size, paint);
        }
    }

    private void rect(Canvas canvas, float left, float top, float right, float bottom, int color) {
        paint.setColor(color);
        canvas.drawRect(left, top, right, bottom, paint);
    }

    @Override
    public void close() {
        effect.close();
    }
}
