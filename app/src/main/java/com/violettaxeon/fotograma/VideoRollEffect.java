package com.violettaxeon.fotograma;

import android.graphics.Matrix;

import androidx.media3.common.util.Size;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.effect.MatrixTransformation;

import java.util.List;

@UnstableApi
final class VideoRollEffect implements MatrixTransformation {
    private final List<VideoMotion.Sample> samples;
    private final float peak;
    private final Matrix matrix = new Matrix();
    private final float[] values = {1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f};
    private float aspect = 1f;
    private float zoom = 1f;

    VideoRollEffect(List<VideoMotion.Sample> samples) {
        this.samples = samples;
        float max = 0f;
        for (var sample : samples) max = Math.max(max, Math.abs(sample.radians()));
        peak = max;
    }

    boolean hasCorrection() {
        return samples.size() >= 2 && peak >= Math.toRadians(.15);
    }

    @Override public boolean isNoOp(int width, int height) {
        return !hasCorrection();
    }

    @Override public Size configure(int width, int height) {
        aspect = (float) width / height;
        // Keep a constant crop large enough to cover every corrected frame.
        zoom = (float) (Math.cos(peak) + Math.sin(peak) * Math.max(aspect, 1f / aspect));
        return new Size(width, height);
    }

    @Override public Matrix getMatrix(long presentationTimeUs) {
        if (!hasCorrection()) return matrix;
        float roll = correctionAt(presentationTimeUs);
        float cos = (float) Math.cos(roll) * zoom;
        float sin = (float) Math.sin(roll) * zoom;
        values[0] = values[4] = cos;
        values[1] = -sin / aspect;
        values[3] = sin * aspect;
        matrix.setValues(values);
        return matrix;
    }

    private float correctionAt(long timeUs) {
        int left = 0, right = samples.size() - 1;
        if (timeUs <= samples.get(left).timeUs()) return samples.get(left).radians();
        if (timeUs >= samples.get(right).timeUs()) return samples.get(right).radians();
        while (right - left > 1) {
            int middle = (left + right) >>> 1;
            if (samples.get(middle).timeUs() <= timeUs) left = middle;
            else right = middle;
        }
        var before = samples.get(left);
        var after = samples.get(right);
        float ratio = (float) (timeUs - before.timeUs()) / (after.timeUs() - before.timeUs());
        return before.radians() + ratio * (after.radians() - before.radians());
    }
}
