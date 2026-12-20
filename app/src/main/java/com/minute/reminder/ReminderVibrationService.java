package com.minute.reminder;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.os.VibratorManager;
import android.util.Log;

public final class ReminderVibrationService extends Service {
    private static final String CHANNEL_ID = "reminder_vibration_control";
    private static final String EXTRA_SECONDS = "vibrationSeconds";
    private static final String EXTRA_REMINDER_ID = "reminderId";
    private static final int NOTIFICATION_ID = 1002;
    private static final long PULSE_MS = 500;
    private static final long PAUSE_MS = 500;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable finishVibration = () -> stopSelf();
    private Vibrator vibrator;
    private static String activeReminderId;

    static PendingIntent startForReminder(Context context, NotificationChannel alertChannel, Reminder reminder) {
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        Vibrator motor = getVibrator(context);
        if (!notifications.areNotificationsEnabled()
                || alertChannel == null || alertChannel.getImportance() < NotificationManager.IMPORTANCE_DEFAULT
                || !alertChannel.shouldVibrate() || motor == null || !motor.hasVibrator()) {
            return null;
        }

        try {
            context.startForegroundService(new Intent(context, ReminderVibrationService.class)
                    .putExtra(EXTRA_SECONDS, reminder.vibrationSeconds)
                    .putExtra(EXTRA_REMINDER_ID, reminder.id));
            return stopAction(context, reminder.id);
        } catch (IllegalStateException | SecurityException unavailable) {
            Log.w("TimedReminder", "Could not start the vibration service", unavailable);
            return null;
        }
    }

    private static PendingIntent stopAction(Context context, String reminderId) {
        Uri data = new Uri.Builder().scheme("reminder").authority(context.getPackageName())
                .appendPath(reminderId).build();
        Intent stop = new Intent(context, ReminderReceiver.class)
                .setAction(ReminderReceiver.ACTION_STOP_VIBRATION).setData(data);
        return PendingIntent.getBroadcast(context, 0, stop, PendingIntent.FLAG_IMMUTABLE);
    }

    static void stopForReminder(Context context, String reminderId) {
        if (reminderId != null && reminderId.equals(activeReminderId)) {
            context.stopService(new Intent(context, ReminderVibrationService.class));
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        vibrator = getVibrator(this);
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                getString(R.string.vibration_service_channel), NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String reminderId = intent == null ? null : intent.getStringExtra(EXTRA_REMINDER_ID);
        Notification.Builder notification = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(getString(R.string.vibration_active))
                .setOngoing(true);
        if (reminderId != null) {
            notification.addAction(new Notification.Action.Builder(null, getString(R.string.stop_vibration),
                    stopAction(this, reminderId)).build());
        }
        startForeground(NOTIFICATION_ID, notification.build());

        int seconds = intent == null ? 0 : intent.getIntExtra(EXTRA_SECONDS, 0);
        if (reminderId == null || seconds <= 0 || vibrator == null || !vibrator.hasVibrator()) {
            stopSelf(startId);
            return START_NOT_STICKY;
        }
        activeReminderId = reminderId;
        int cycles = Math.min(Reminder.MAX_VIBRATION_SECONDS, seconds);
        long[] timings = new long[cycles * 2 + 1];
        for (int i = 1; i < timings.length; i += 2) {
            timings[i] = PULSE_MS;
            timings[i + 1] = PAUSE_MS;
        }
        AudioAttributes alarm = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build();
        vibrator.vibrate(VibrationEffect.createWaveform(timings, -1), alarm);
        handler.removeCallbacks(finishVibration);
        handler.postDelayed(finishVibration, cycles * (PULSE_MS + PAUSE_MS));
        return START_NOT_STICKY;
    }

    @Override
    public void onDestroy() {
        handler.removeCallbacks(finishVibration);
        activeReminderId = null;
        if (vibrator != null) {
            vibrator.cancel();
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    private static Vibrator getVibrator(Context context) {
        if (Build.VERSION.SDK_INT >= 31) {
            VibratorManager manager = context.getSystemService(VibratorManager.class);
            return manager == null ? null : manager.getDefaultVibrator();
        }
        return context.getSystemService(Vibrator.class);
    }
}
