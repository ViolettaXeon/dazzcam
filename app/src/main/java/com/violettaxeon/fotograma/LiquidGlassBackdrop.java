package com.violettaxeon.fotograma;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RenderEffect;
import android.graphics.RectF;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.os.SystemClock;
import android.view.TextureView;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.RequiresApi;
import androidx.camera.view.PreviewView;

/** Distorts a low-resolution camera sample under the controls. */
@RequiresApi(33)
final class LiquidGlassBackdrop extends View {
    private static final String REFRACTION = """
            uniform shader scene;
            uniform float2 size;
            uniform float4 lens;
            half4 main(float2 p) {
                float2 uv = p / size;
                float2 edge = abs(uv * 2.0 - 1.0);
                float rim = smoothstep(0.66, 1.0, max(edge.x, edge.y));
                float2 bend = (uv - 0.5) * size * (0.035 + rim * 0.12);
                if (lens.z > 0.0 && lens.w > 0.0) {
                    float2 halfSize = lens.zw * 0.5;
                    float2 relative = p - (lens.xy + halfSize);
                    float radius = min(halfSize.x, halfSize.y);
                    float2 contour = abs(relative) - (halfSize - radius);
                    float edgeDistance = length(max(contour, float2(0.0)))
                            + min(max(contour.x, contour.y), 0.0) - radius;
                    if (edgeDistance < 0.0) {
                        float lensRim = smoothstep(-radius * 0.7, 0.0, edgeDistance);
                        bend += relative * (0.09 + 0.19 * lensRim);
                    }
                }
                return scene.eval(p - bend);
            }
            """;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RuntimeShader refraction = new RuntimeShader(REFRACTION);
    private final Matrix mapping = new Matrix();
    private final PreviewView preview;
    private final boolean overPreview;
    private final int[] previewLocation = new int[2], location = new int[2];
    private final RectF lens = new RectF();
    private BitmapShader sample;
    private long nextSample;
    private int sampleWidth, sampleHeight, previewWidth, previewHeight;

    LiquidGlassBackdrop(Context context, PreviewView preview, boolean overPreview) {
        super(context);
        this.preview = preview;
        this.overPreview = overPreview;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setAlpha(0.55f);
        setRenderEffect(RenderEffect.createBlurEffect(3f, 3f, Shader.TileMode.CLAMP));
    }

    void setLens(float left, float top, float width, float height) {
        if (lens.left == left && lens.top == top && lens.width() == width && lens.height() == height) return;
        lens.set(left, top, left + width, top + height);
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!isShown() || !canvas.isHardwareAccelerated() || getWidth() == 0 || getHeight() == 0) return;
        boolean compact = getHeight() <= CaptureUi.dp(getContext(), 64);
        int sampleEdge = compact ? 112 : 192;
        long now = SystemClock.uptimeMillis();
        if (now >= nextSample) {
            int interval = compact ? 500 : CameraHardware.isMotoG05() ? 350 : 180;
            nextSample = now + interval;
            sample = samplePreview(sampleEdge);
            postInvalidateDelayed(interval);
        }
        if (sample == null) return;
        if (overPreview) {
            getLocationInWindow(location);
            mapping.setScale(previewWidth / (float) sampleWidth, previewHeight / (float) sampleHeight);
            mapping.postTranslate(previewLocation[0] - location[0], previewLocation[1] - location[1]);
        } else {
            float scale = Math.max(getWidth() / (float) sampleWidth, getHeight() / (float) sampleHeight);
            mapping.setScale(scale, scale);
            mapping.postTranslate((getWidth() - sampleWidth * scale) / 2f, getHeight() - sampleHeight * scale);
        }
        sample.setLocalMatrix(mapping);
        refraction.setInputShader("scene", sample);
        refraction.setFloatUniform("size", getWidth(), getHeight());
        refraction.setFloatUniform("lens", lens.left, lens.top, lens.width(), lens.height());
        paint.setShader(refraction);
        canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
    }

    private BitmapShader samplePreview(int edge) {
        if (preview.getPreviewStreamState().getValue() != PreviewView.StreamState.STREAMING) return null;
        TextureView texture = findTexture(preview);
        if (texture == null || !texture.isAvailable() || texture.getWidth() <= 0 || texture.getHeight() <= 0) return null;
        int longest = Math.max(texture.getWidth(), texture.getHeight());
        Bitmap image = texture.getBitmap(Math.max(1, texture.getWidth() * edge / longest),
                Math.max(1, texture.getHeight() * edge / longest));
        if (image == null) return null;
        sampleWidth = image.getWidth();
        sampleHeight = image.getHeight();
        texture.getLocationInWindow(previewLocation);
        previewWidth = texture.getWidth();
        previewHeight = texture.getHeight();
        return new BitmapShader(image, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
    }

    private static TextureView findTexture(View node) {
        if (node instanceof TextureView texture) return texture;
        if (node instanceof ViewGroup group) {
            for (int i = 0; i < group.getChildCount(); i++) {
                TextureView texture = findTexture(group.getChildAt(i));
                if (texture != null) return texture;
            }
        }
        return null;
    }
}
