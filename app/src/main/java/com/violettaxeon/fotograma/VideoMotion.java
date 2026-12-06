package com.violettaxeon.fotograma;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.SystemClock;

import java.util.ArrayList;
import java.util.List;

/** Collects roll corrections on the recording timeline, excluding pauses. */
final class VideoMotion implements SensorEventListener {
    private static final long SAMPLE_INTERVAL_NS = 20_000_000L;
    private static final float MAX_CORRECTION = (float) Math.toRadians(2.5);

    private final SensorManager sensors;
    private final Sensor gyro;
    private final Sensor vertical;
    private final float direction;
    private final ArrayList<Sample> samples = new ArrayList<>();
    private long wallStart;
    private long videoStart;
    private long lastGyro;
    private long lastSample;
    private float roll;
    private float reference;
    private boolean anchored;

    record Sample(long timeUs, float radians) {}

    private VideoMotion(Context context, boolean front) {
        sensors = context.getSystemService(SensorManager.class);
        gyro = sensors == null ? null : sensors.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        Sensor gravity = sensors == null ? null : sensors.getDefaultSensor(Sensor.TYPE_GRAVITY);
        vertical = gravity != null || sensors == null ? gravity
                : sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        // VideoCapture uses unmirrored output, including from the front camera.
        direction = front ? -1f : 1f;
    }

    static boolean supported(Context context) {
        return new VideoMotion(context, false).hasSensors();
    }

    static VideoMotion start(Context context, boolean front) {
        var motion = new VideoMotion(context, front);
        if (motion.hasSensors()
                && motion.sensors.registerListener(motion, motion.gyro, SensorManager.SENSOR_DELAY_GAME)
                && motion.sensors.registerListener(motion, motion.vertical, SensorManager.SENSOR_DELAY_GAME)) {
            return motion;
        }
        motion.close();
        return null;
    }

    private boolean hasSensors() {
        return gyro != null && vertical != null;
    }

    void resume(long elapsedVideoNanos) {
        wallStart = SystemClock.elapsedRealtimeNanos();
        videoStart = elapsedVideoNanos;
        lastSample = 0;
        if (!samples.isEmpty()) {
            append(new Sample(videoStart / 1000, 0f));
        }
    }

    void pause(long elapsedVideoNanos) {
        if (wallStart == 0) return;
        wallStart = 0;
        long endUs = elapsedVideoNanos / 1000;
        while (!samples.isEmpty() && samples.get(samples.size() - 1).timeUs() > endUs) {
            samples.remove(samples.size() - 1);
        }
    }

    List<Sample> finish(long elapsedVideoNanos) {
        pause(elapsedVideoNanos);
        close();
        return List.copyOf(samples);
    }

    void close() {
        if (sensors != null) sensors.unregisterListener(this);
    }

    @Override public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() != Sensor.TYPE_GYROSCOPE) {
            updateVertical(event.values, event.sensor.getType() == Sensor.TYPE_ACCELEROMETER);
            return;
        }

        long timestamp = event.timestamp;
        float dt = (timestamp - lastGyro) * 1e-9f;
        lastGyro = timestamp;
        if (!anchored || dt <= 0f || dt > .2f) return;

        roll += event.values[2] * dt;
        // Follow deliberate slow turns and remove brief lateral shake.
        reference += (roll - reference) * (1f - (float) Math.exp(-dt / .35f));
        if (wallStart == 0 || timestamp < wallStart || timestamp - lastSample < SAMPLE_INTERVAL_NS) return;
        lastSample = timestamp;
        float correction = Math.max(-MAX_CORRECTION, Math.min(MAX_CORRECTION, roll - reference));
        append(new Sample((videoStart + timestamp - wallStart) / 1000, direction * correction));
    }

    private void append(Sample sample) {
        if (!samples.isEmpty() && samples.get(samples.size() - 1).timeUs() >= sample.timeUs()) {
            samples.set(samples.size() - 1, sample);
        } else {
            samples.add(sample);
        }
    }

    private void updateVertical(float[] values, boolean accelerometer) {
        float x = values[0], y = values[1], z = values[2];
        if (Math.hypot(x, y) < 3f) return;
        if (accelerometer && Math.abs(Math.sqrt(x * x + y * y + z * z) - SensorManager.GRAVITY_EARTH) > 1.5f) return;
        float measured = (float) Math.atan2(x, y);
        if (anchored) {
            float error = (float) Math.IEEEremainder(measured - roll, 2 * Math.PI);
            float adjustment = error * (accelerometer ? .015f : .03f);
            roll += adjustment;
        } else {
            roll = reference = measured;
            anchored = true;
        }
    }

    @Override public void onAccuracyChanged(Sensor sensor, int accuracy) {}
}
