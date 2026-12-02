package com.violettaxeon.fotograma;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.util.Log;

import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.segmentation.Segmentation;
import com.google.mlkit.vision.segmentation.SegmentationMask;
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions;

import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

final class PortraitPhoto {
    enum Result { SKIPPED, APPLIED, NO_PERSON, UNAVAILABLE }

    private static final int INPUT_EDGE = 512;

    private PortraitPhoto() {}

    static Result blurBackground(Bitmap photo, int strength) {
        SegmentationMask mask;
        try {
            mask = segmentPerson(photo);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            return Result.UNAVAILABLE;
        } catch (ExecutionException | TimeoutException | RuntimeException error) {
            Log.w("PortraitPhoto", "Person segmentation failed", error);
            return Result.UNAVAILABLE;
        }

        int width = mask.getWidth();
        int height = mask.getHeight();
        float[] background = new float[width * height];
        int personPixels = 0;
        var confidence = mask.getBuffer();
        confidence.rewind();
        for (int i = 0; i < background.length; i++) {
            float person = confidence.getFloat();
            if (person >= 0.8f) personPixels++;
            float feather = Math.max(0f, Math.min(1f, (0.8f - person) / 0.45f));
            background[i] = feather * feather * (3f - 2f * feather);
        }
        if (personPixels < Math.max(1, background.length / 400)) return Result.NO_PERSON;

        // Work at mask resolution so the full-size photo only needs a single compositing pass.
        Bitmap small = Bitmap.createScaledBitmap(photo, width, height, true);
        int[] colors = new int[background.length];
        try {
            small.getPixels(colors, 0, width, 0, 0, width, height);
        } finally {
            if (small != photo) small.recycle();
        }
        int radius = Math.max(1, Math.round(Math.max(width, height) * (strength / 100f) / 13f));
        int[] weights = new int[background.length];
        int[] scratch = new int[weights.length];
        int[] channel = new int[weights.length];
        int[] blurredWeights = new int[weights.length];
        int[] overlayColors = new int[weights.length];
        for (int i = 0; i < weights.length; i++) {
            // Exclude the subject from the blur kernel to keep their colors from bleeding out.
            weights[i] = background[i] >= 0.97f ? 255 : 0;
        }
        System.arraycopy(weights, 0, blurredWeights, 0, weights.length);
        boxBlur(blurredWeights, scratch, width, height, radius);
        for (int shift : new int[]{16, 8, 0}) {
            for (int i = 0; i < channel.length; i++) {
                channel[i] = (colors[i] >>> shift & 255) * weights[i];
            }
            boxBlur(channel, scratch, width, height, radius);
            for (int i = 0; i < channel.length; i++) {
                if (blurredWeights[i] == 0) continue;
                int value = Math.min(255, (channel[i] + blurredWeights[i] / 2) / blurredWeights[i]);
                overlayColors[i] |= value << shift;
            }
        }
        for (int i = 0; i < overlayColors.length; i++) {
            if (blurredWeights[i] == 0) continue;
            int alpha = Math.round(255f * background[i] * Math.min(1f, strength / 16f));
            overlayColors[i] |= alpha << 24;
        }

        Bitmap overlay = Bitmap.createBitmap(overlayColors, width, height, Bitmap.Config.ARGB_8888);
        try {
            new Canvas(photo).drawBitmap(overlay, null, new Rect(0, 0, photo.getWidth(), photo.getHeight()),
                    new Paint(Paint.FILTER_BITMAP_FLAG));
        } finally {
            overlay.recycle();
        }
        return Result.APPLIED;
    }

    private static SegmentationMask segmentPerson(Bitmap photo)
            throws ExecutionException, InterruptedException, TimeoutException {
        float scale = Math.min(1f, INPUT_EDGE / (float) Math.max(photo.getWidth(), photo.getHeight()));
        Bitmap scaled = Bitmap.createScaledBitmap(photo, Math.max(1, Math.round(photo.getWidth() * scale)),
                Math.max(1, Math.round(photo.getHeight() * scale)), true);
        // Keep the inference input separate if scaling returned the original bitmap.
        Bitmap input = scaled == photo ? photo.copy(Bitmap.Config.ARGB_8888, false) : scaled;
        var options = new SelfieSegmenterOptions.Builder()
                .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
                .enableRawSizeMask().build();
        try (var segmenter = Segmentation.getClient(options)) {
            return Tasks.await(segmenter.process(InputImage.fromBitmap(input, 0)), 8, TimeUnit.SECONDS);
        }
    }

    private static void boxBlur(int[] pixels, int[] scratch, int width, int height, int radius) {
        int window = 2 * radius + 1;
        for (int y = 0; y < height; y++) {
            int row = y * width;
            int sum = 0;
            for (int x = -radius; x <= radius; x++) {
                sum += pixels[row + clamp(x, width)];
            }
            for (int x = 0; x < width; x++) {
                scratch[row + x] = (sum + radius) / window;
                sum += pixels[row + clamp(x + radius + 1, width)] - pixels[row + clamp(x - radius, width)];
            }
        }
        for (int x = 0; x < width; x++) {
            int sum = 0;
            for (int y = -radius; y <= radius; y++) {
                sum += scratch[clamp(y, height) * width + x];
            }
            for (int y = 0; y < height; y++) {
                pixels[y * width + x] = (sum + radius) / window;
                sum += scratch[clamp(y + radius + 1, height) * width + x]
                        - scratch[clamp(y - radius, height) * width + x];
            }
        }
    }

    private static int clamp(int coordinate, int limit) {
        return Math.max(0, Math.min(limit - 1, coordinate));
    }
}
