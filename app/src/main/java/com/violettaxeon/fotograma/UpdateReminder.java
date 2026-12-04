package com.violettaxeon.fotograma;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.job.JobInfo;
import android.app.job.JobParameters;
import android.app.job.JobScheduler;
import android.app.job.JobService;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;

import java.util.concurrent.TimeUnit;

public final class UpdateReminder extends JobService {
    private static final int JOB = 2005;
    private static final String NOTIFICATIONS = "fotograma_updates";
    private Thread worker;

    static boolean permitted(Context context) {
        return Build.VERSION.SDK_INT < 33
                || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED;
    }

    static boolean setEnabled(Context context, boolean enabled) {
        var scheduler = context.getSystemService(JobScheduler.class);
        if (enabled && permitted(context)) {
            var job = new JobInfo.Builder(JOB, new ComponentName(context, UpdateReminder.class))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(TimeUnit.HOURS.toMillis(12)).setPersisted(true).build();
            enabled = scheduler.schedule(job) == JobScheduler.RESULT_SUCCESS;
        } else {
            scheduler.cancel(JOB);
            enabled = false;
        }
        UpdateFeed.preferences(context).edit().putBoolean("notifications", enabled).apply();
        return enabled;
    }

    @Override public boolean onStartJob(JobParameters params) {
        var channel = UpdateFeed.channel(this);
        worker = new Thread(() -> {
            UpdateFeed.Release release = null;
            boolean retry = false;
            try {
                release = UpdateFeed.latest(channel);
            } catch (Exception error) {
                retry = true;
                Log.w("Fotograma", "Update check failed", error);
            }
            var result = release;
            boolean shouldRetry = retry;
            Thread current = Thread.currentThread();
            getMainExecutor().execute(() -> {
                if (worker != current) return;
                worker = null;
                try {
                    if (result != null && UpdateFeed.channel(this) == channel) notifyUpdate(channel, result);
                } finally {
                    jobFinished(params, shouldRetry);
                }
            });
        }, "Fotograma update reminder");
        worker.start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters params) {
        if (worker != null) worker.interrupt();
        worker = null;
        return true;
    }

    private void notifyUpdate(UpdateFeed.Channel channel, UpdateFeed.Release release) {
        var prefs = UpdateFeed.preferences(this);
        String key = "notified_" + channel.id;
        if (!permitted(this) || !prefs.getBoolean("notifications", false)
                || release.code() <= UpdateFeed.installed(this).getLongVersionCode()
                || release.code() <= prefs.getLong(key, 0)) return;
        var manager = getSystemService(NotificationManager.class);
        if (!manager.areNotificationsEnabled()) return;
        manager.createNotificationChannel(new NotificationChannel(NOTIFICATIONS,
                "Actualizaciones de Fotograma", NotificationManager.IMPORTANCE_DEFAULT));
        var intent = new Intent(this, UpdatesActivity.class);
        var pending = PendingIntent.getActivity(this, JOB, intent, PendingIntent.FLAG_IMMUTABLE);
        manager.notify(JOB, new Notification.Builder(this, NOTIFICATIONS)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("Fotograma " + release.version() + " disponible")
                .setContentText(channel.id).setContentIntent(pending).setAutoCancel(true).build());
        prefs.edit().putLong(key, release.code()).apply();
    }
}
