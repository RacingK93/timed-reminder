package com.minute.reminder;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.provider.Settings;
import android.view.Gravity;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public final class ReminderOverlayService extends Service {
    private static final String CHANNEL_ID = "floating_reminder_control";
    private static final String EXTRA_ID = "reminderId";
    private static final String EXTRA_STOP = "stopVibration";
    private static final int NOTIFICATION_ID = 1003;
    private WindowManager windowManager;
    private LinearLayout overlay;
    private String reminderId;

    static boolean showIfAllowed(Context context, Reminder reminder, PendingIntent stop) {
        if (!Settings.canDrawOverlays(context)) {
            return false;
        }
        Intent intent = new Intent(context, ReminderOverlayService.class)
                .putExtra(EXTRA_ID, reminder.id)
                .putExtra(EXTRA_STOP, stop);
        try {
            context.startForegroundService(intent);
            return true;
        } catch (IllegalStateException | SecurityException denied) {
            return false;
        }
    }

    @Override public void onCreate() {
        super.onCreate();
        windowManager = getSystemService(WindowManager.class);
        createControlChannel();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && "close".equals(intent.getAction())) {
            ReminderVibrationService.stopForReminder(this, intent.getStringExtra(EXTRA_ID));
            stopSelf();
            return START_NOT_STICKY;
        }
        reminderId = intent == null ? null : intent.getStringExtra(EXTRA_ID);
        Reminder reminder = reminderId == null ? null : new ReminderStore(this).find(reminderId);
        startForeground(NOTIFICATION_ID, controlNotification());
        removeOverlay();
        if (reminder == null) {
            stopSelf();
            return START_NOT_STICKY;
        }
        boolean visible = Settings.canDrawOverlays(this) && showOverlay(reminder.content, reminder.time);
        PendingIntent stop = Build.VERSION.SDK_INT >= 33
                ? intent.getParcelableExtra(EXTRA_STOP, PendingIntent.class)
                : intent.getParcelableExtra(EXTRA_STOP);
        ReminderReceiver.postNotification(this, reminder, stop, visible);
        if (!visible) {
            stopSelf();
        }
        return START_NOT_STICKY;
    }

    private Notification controlNotification() {
        Notification.Builder builder = new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(getString(R.string.floating_title))
                .setContentText(getString(R.string.close_floating))
                .setOngoing(true);
        if (reminderId != null) {
            Intent close = new Intent(this, ReminderOverlayService.class).setAction("close")
                    .putExtra(EXTRA_ID, reminderId);
            builder.addAction(new Notification.Action.Builder(null, getString(R.string.close_floating),
                    PendingIntent.getService(this, 1004, close, PendingIntent.FLAG_IMMUTABLE)).build());
        }
        return builder.build();
    }

    private boolean showOverlay(String content, long time) {
        int padding = dp(18);
        overlay = new LinearLayout(this);
        overlay.setOrientation(LinearLayout.VERTICAL);
        overlay.setPadding(padding, dp(14), padding, dp(10));
        overlay.setBackground(round(Color.WHITE, dp(20)));
        overlay.setElevation(dp(12));

        TextView title = text(getString(R.string.floating_title), 18, Color.rgb(31, 48, 80));
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        overlay.addView(title);

        TextView message = text(content == null || content.trim().isEmpty()
                ? getString(R.string.notification_public_text) : content, 17, Color.rgb(31, 48, 80));
        message.setPadding(0, dp(8), 0, dp(4));
        overlay.addView(message);

        TextView scheduled = text(new SimpleDateFormat("HH:mm", Locale.CHINA).format(new Date(time)), 13, Color.rgb(82, 100, 127));
        overlay.addView(scheduled);

        Button close = new Button(this, null, android.R.attr.borderlessButtonStyle);
        close.setText(R.string.close_floating);
        close.setTextColor(Color.rgb(40, 73, 182));
        close.setGravity(Gravity.RIGHT);
        close.setOnClickListener(v -> {
            ReminderVibrationService.stopForReminder(this, reminderId);
            getSystemService(NotificationManager.class).cancel(reminderId, 1001);
            stopSelf();
        });
        overlay.addView(close, new LinearLayout.LayoutParams(-1, dp(46)));

        WindowManager.LayoutParams params = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                Build.VERSION.SDK_INT >= 26
                        ? WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
                        : WindowManager.LayoutParams.TYPE_PHONE,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                        | WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                        | WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
                android.graphics.PixelFormat.TRANSLUCENT);
        params.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        params.y = dp(38);
        params.width = getResources().getDisplayMetrics().widthPixels - dp(24);
        try {
            windowManager.addView(overlay, params);
            return true;
        } catch (WindowManager.BadTokenException | SecurityException denied) {
            overlay = null;
            return false;
        }
    }

    private TextView text(String value, float size, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        return view;
    }

    private GradientDrawable round(int color, float radius) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(radius);
        return drawable;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + .5f);
    }

    private void removeOverlay() {
        if (overlay != null) {
            try {
                windowManager.removeView(overlay);
            } catch (IllegalArgumentException ignored) {
                // Already removed by the window manager.
            }
            overlay = null;
        }
    }

    private void createControlChannel() {
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                getString(R.string.floating_service_channel), NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        getSystemService(NotificationManager.class).createNotificationChannel(channel);
    }

    @Override public void onDestroy() {
        removeOverlay();
        getSystemService(NotificationManager.class).cancel(NOTIFICATION_ID);
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) {
        return null;
    }
}
