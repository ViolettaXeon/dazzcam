package com.violettaxeon.fotograma;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RenderEffect;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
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
            half4 main(float2 p) {
                float2 uv = p / size;
                float2 edge = abs(uv * 2.0 - 1.0);
                float rim = smoothstep(0.66, 1.0, max(edge.x, edge.y));
                float2 bend = (uv - 0.5) * size * (0.035 + rim * 0.12);
                return scene.eval(p - bend);
            }
            """;
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final RuntimeShader refraction = new RuntimeShader(REFRACTION);
    private final Matrix mapping = new Matrix();
    private final PreviewView preview;
    private final boolean overPreview;
    private final int[] previewLocation = new int[2], location = new int[2];

    LiquidGlassBackdrop(Context context, PreviewView preview, boolean overPreview) {
        super(context);
        this.preview = preview;
        this.overPreview = overPreview;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setAlpha(0.55f);
        setRenderEffect(RenderEffect.createBlurEffect(3f, 3f, Shader.TileMode.CLAMP));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!isShown() || !canvas.isHardwareAccelerated() || getWidth() == 0 || getHeight() == 0) return;
        boolean compact = getHeight() <= CaptureUi.dp(getContext(), 64);
        int sampleEdge = compact ? 112 : 192;
        TextureView texture = preview.getPreviewStreamState().getValue() == PreviewView.StreamState.STREAMING
                ? findTexture(preview) : null;
        if (texture != null && texture.isAvailable() && texture.getWidth() > 0 && texture.getHeight() > 0) {
            int longest = Math.max(texture.getWidth(), texture.getHeight());
            Bitmap image = texture.getBitmap(Math.max(1, texture.getWidth() * sampleEdge / longest),
                    Math.max(1, texture.getHeight() * sampleEdge / longest));
            if (image != null) {
                BitmapShader input = new BitmapShader(image, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
                if (overPreview) {
                    texture.getLocationInWindow(previewLocation);
                    getLocationInWindow(location);
                    mapping.setScale(texture.getWidth() / (float) image.getWidth(),
                            texture.getHeight() / (float) image.getHeight());
                    mapping.postTranslate(previewLocation[0] - location[0], previewLocation[1] - location[1]);
                } else {
                    float scale = Math.max(getWidth() / (float) image.getWidth(),
                            getHeight() / (float) image.getHeight());
                    mapping.setScale(scale, scale);
                    mapping.postTranslate((getWidth() - image.getWidth() * scale) / 2f,
                            getHeight() - image.getHeight() * scale);
                }
                input.setLocalMatrix(mapping);
                refraction.setInputShader("scene", input);
                refraction.setFloatUniform("size", getWidth(), getHeight());
                paint.setShader(refraction);
                canvas.drawRect(0, 0, getWidth(), getHeight(), paint);
            }
        }
        postInvalidateDelayed(compact ? 500 : CameraHardware.isMotoG05() ? 350 : 180);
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
