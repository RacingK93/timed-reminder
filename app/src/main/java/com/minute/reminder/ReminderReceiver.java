package com.minute.reminder;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.util.Log;

import java.util.List;
import java.util.Collections;

public class ReminderReceiver extends BroadcastReceiver {
    private static final int REQUEST_CODE = 41;
    private static final int WATCH_NOTIFICATION_ID = 1001;
    private static final String WATCH_CHANNEL_ID = "reminder_watch_sync";
    private static final String ACTION_SHOW = "com.minute.reminder.SHOW";
    static final String ACTION_STOP_VIBRATION = "com.minute.reminder.STOP_VIBRATION";

    @Override
    public void onReceive(Context context, Intent intent) {
        String action = intent.getAction();
        if (ACTION_STOP_VIBRATION.equals(action)) {
            Uri data = intent.getData();
            ReminderVibrationService.stopForReminder(context, data == null ? null : data.getLastPathSegment());
            return;
        }
        Log.i("TimedReminder", "onReceive action=" + action + " data=" + intent.getData());
        if (Intent.ACTION_LOCKED_BOOT_COMPLETED.equals(action)) {
            // The reminder and its content are stored in credential-encrypted preferences.
            return;
        }
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                || AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED.equals(action)) {
            restore(context, new ReminderStore(context));
            return;
        }
        if (!ACTION_SHOW.equals(action)) {
            return;
        }
        Uri data = intent.getData();
        List<String> parts = data == null ? Collections.emptyList() : data.getPathSegments();
        if (data != null && parts.size() != 2) {
            return;
        }
        ReminderStore store = new ReminderStore(context);
        Reminder reminder = store.find(data == null ? ReminderStore.LEGACY_ID : parts.get(0));
        Log.i("TimedReminder", "resolved reminder=" + (reminder == null ? "null" : reminder.id + "/" + reminder.time));
        if (reminder == null || reminder.finished) {
            return;
        }
        boolean matchesTime = data == null
                ? reminder.time == intent.getLongExtra("time", 0)
                : Long.toString(reminder.time).equals(parts.get(1));
        if (!matchesTime) {
            return;
        }
        if (reminder.time > System.currentTimeMillis()) {
            schedule(context, reminder);
            return;
        }

        notify(context, reminder);
        store.save(new Reminder(reminder.id, reminder.time, reminder.content, true, reminder.vibrationSeconds,
                reminder.countdown));
    }

    private static void notify(Context context, Reminder reminder) {
        postWatchNotification(context, reminder);
        ReminderVibrationService.startForReminder(context, reminder);
        if (!ReminderOverlayService.showIfAllowed(context, reminder)) {
            Log.w("TimedReminder", "Floating reminder could not be shown because overlay permission is unavailable");
        }
    }

    private static void postWatchNotification(Context context, Reminder reminder) {
        NotificationManager notifications = context.getSystemService(NotificationManager.class);
        if (!notifications.areNotificationsEnabled()) {
            Log.w("TimedReminder", "Notification permission is disabled, watch synchronization is unavailable");
            return;
        }
        if (notifications.getNotificationChannel(WATCH_CHANNEL_ID) == null) {
            NotificationChannel channel = new NotificationChannel(WATCH_CHANNEL_ID,
                    context.getString(R.string.watch_notification_channel), NotificationManager.IMPORTANCE_LOW);
            channel.setDescription(context.getString(R.string.watch_notification_channel_description));
            channel.setSound(null, null);
            channel.enableVibration(false);
            channel.setShowBadge(false);
            notifications.createNotificationChannel(channel);
        }
        String text = reminder.content.isEmpty()
                ? context.getString(R.string.notification_public_text) : reminder.content;
        Notification notification = new Notification.Builder(context, WATCH_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.default_title))
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setCategory(Notification.CATEGORY_ALARM)
                .setContentIntent(openApp(context))
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setLocalOnly(false)
                .build();
        notifications.notify(reminder.id, WATCH_NOTIFICATION_ID, notification);
    }

    static void restore(Context context, ReminderStore store) {
        if (!canSchedule(context)) {
            return;
        }
        long now = System.currentTimeMillis();
        for (Reminder reminder : store.list()) {
            if (!reminder.finished && reminder.time > now) {
                schedule(context, reminder);
            }
        }
    }

    static boolean canSchedule(Context context) {
        return Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager.class).canScheduleExactAlarms();
    }

    static boolean schedule(Context context, Reminder reminder) {
        if (!canSchedule(context)) {
            return false;
        }
        PendingIntent pending = PendingIntent.getBroadcast(context, REQUEST_CODE, reminderIntent(context, reminder),
                PendingIntent.FLAG_IMMUTABLE);
        try {
            AlarmManager.AlarmClockInfo alarm = new AlarmManager.AlarmClockInfo(reminder.time, openApp(context));
            context.getSystemService(AlarmManager.class).setAlarmClock(alarm, pending);
        } catch (SecurityException permissionRevoked) {
            return false;
        }
        if (ReminderStore.LEGACY_ID.equals(reminder.id)) {
            cancelAlarm(context, new Intent(context, ReminderReceiver.class).setAction(ACTION_SHOW));
        }
        return true;
    }

    static void cancel(Context context, Reminder reminder) {
        cancelAlarm(context, reminderIntent(context, reminder));
        if (ReminderStore.LEGACY_ID.equals(reminder.id)) {
            cancelAlarm(context, new Intent(context, ReminderReceiver.class).setAction(ACTION_SHOW));
        }
    }

    static void dismissNotification(Context context, String id) {
        ReminderVibrationService.stopForReminder(context, id);
        context.getSystemService(NotificationManager.class).cancel(id, WATCH_NOTIFICATION_ID);
    }

    private static void cancelAlarm(Context context, Intent intent) {
        PendingIntent pending = PendingIntent.getBroadcast(context, REQUEST_CODE, intent,
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
        if (pending != null) {
            context.getSystemService(AlarmManager.class).cancel(pending);
        }
    }

    private static Intent reminderIntent(Context context, Reminder reminder) {
        Uri data = new Uri.Builder().scheme("reminder").authority(context.getPackageName())
                .appendPath(reminder.id).appendPath(Long.toString(reminder.time)).build();
        return new Intent(context, ReminderReceiver.class).setAction(ACTION_SHOW).setData(data);
    }

    private static PendingIntent openApp(Context context) {
        Intent intent = new Intent(context, MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return PendingIntent.getActivity(context, 42, intent, PendingIntent.FLAG_IMMUTABLE);
    }
}
