package com.minute.reminder;

import android.Manifest;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.NumberPicker;
import android.widget.ScrollView;
import android.widget.TextView;

import java.text.DateFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

public class MainActivity extends android.app.Activity {
    static final String CHANNEL_ID = "reminders_v2";
    private static final int REQUEST_EXACT_ALARM = 9;
    private static final int[] VIBRATION_SECONDS = {5, 15, Reminder.DEFAULT_VIBRATION_SECONDS, Reminder.MAX_VIBRATION_SECONDS};
    private final int blue = Color.rgb(40, 73, 182);
    private final int ink = Color.rgb(31, 48, 80);
    private final int muted = Color.rgb(82, 100, 127);
    private ReminderStore store;
    private LinearLayout listContainer;
    private TextView nextReminder;
    private TextView listTitle;
    private long draftTime;
    private int draftCountdownMinutes;
    private String draftContent;
    private String draftId;
    private int draftVibrationSeconds;
    private final Handler refreshHandler = new Handler(Looper.getMainLooper());
    private final Runnable refreshRunnable = new Runnable() {
        @Override public void run() {
            refreshList();
            refreshHandler.postDelayed(this, 1000);
        }
    };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        store = new ReminderStore(this);
        ReminderReceiver.restore(this, store);
        if (state != null) {
            draftTime = state.getLong("draftTime");
            draftCountdownMinutes = state.getInt("draftCountdownMinutes");
            draftContent = state.getString("draftContent");
            draftId = state.getString("draftId");
            draftVibrationSeconds = state.getInt("draftVibrationSeconds", Reminder.DEFAULT_VIBRATION_SECONDS);
        }
        ReminderReceiver.createNotificationChannel(this);
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 8);
        }
        buildScreen();
    }

    @Override protected void onResume() {
        super.onResume();
        if (store != null) {
            ReminderReceiver.restore(this, store);
            refreshList();
            refreshHandler.removeCallbacks(refreshRunnable);
            refreshHandler.post(refreshRunnable);
        }
    }

    @Override protected void onPause() {
        refreshHandler.removeCallbacks(refreshRunnable);
        super.onPause();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putLong("draftTime", draftTime);
        state.putInt("draftCountdownMinutes", draftCountdownMinutes);
        state.putString("draftContent", draftContent);
        state.putString("draftId", draftId);
        state.putInt("draftVibrationSeconds", draftVibrationSeconds);
    }

    private TextView label(String text, float size, int color) {
        TextView v = new TextView(this);
        v.setText(text);
        v.setTextSize(size);
        v.setTextColor(color);
        return v;
    }

    private void buildScreen() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setBackgroundColor(Color.rgb(243, 246, 252));
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(dp(20), dp(18), dp(20), dp(30));
        scroll.addView(page);

        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title = label("定时提醒", 26, ink);
        title.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        top.addView(title, new LinearLayout.LayoutParams(0, dp(52), 1));
        ImageButton settings = new ImageButton(this);
        settings.setImageResource(R.drawable.ic_settings);
        settings.setBackgroundColor(Color.TRANSPARENT);
        settings.setContentDescription(getString(R.string.banner_settings));
        settings.setOnClickListener(v -> openNotificationSettings());
        top.addView(settings, new LinearLayout.LayoutParams(dp(48), dp(48)));
        page.addView(top);

        TextView intro = label("设置多个提醒，重要的事一件也不漏", 15, muted);
        LinearLayout.LayoutParams introLp = new LinearLayout.LayoutParams(-1, -2);
        introLp.bottomMargin = dp(24);
        page.addView(intro, introLp);

        LinearLayout hero = new LinearLayout(this);
        hero.setOrientation(LinearLayout.VERTICAL);
        hero.setGravity(Gravity.CENTER);
        hero.setPadding(dp(22), dp(22), dp(22), dp(22));
        hero.setBackground(round(Color.WHITE, 24));
        TextView heroTitle = label("下一条提醒", 14, muted);
        heroTitle.setGravity(Gravity.CENTER);
        hero.addView(heroTitle);
        nextReminder = label("还没有安排提醒", 24, ink);
        nextReminder.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        nextReminder.setGravity(Gravity.CENTER);
        hero.addView(nextReminder, new LinearLayout.LayoutParams(-1, dp(86)));
        page.addView(hero, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout addActions = new LinearLayout(this);
        Button scheduled = new Button(this);
        scheduled.setText(R.string.add_scheduled_reminder);
        scheduled.setTextColor(blue);
        scheduled.setBackground(round(Color.rgb(225, 232, 253), 24));
        scheduled.setOnClickListener(v -> chooseDateTime());
        LinearLayout.LayoutParams scheduledParams = new LinearLayout.LayoutParams(0, -1, 1);
        scheduledParams.setMarginEnd(dp(10));
        addActions.addView(scheduled, scheduledParams);

        Button countdown = new Button(this);
        countdown.setText(R.string.countdown_reminder);
        countdown.setTextColor(Color.WHITE);
        countdown.setBackground(round(blue, 24));
        countdown.setOnClickListener(v -> showReminderDialog(0, null, ""));
        addActions.addView(countdown, new LinearLayout.LayoutParams(0, -1, 1));
        LinearLayout.LayoutParams addParams = new LinearLayout.LayoutParams(-1, dp(56));
        addParams.topMargin = dp(16);
        page.addView(addActions, addParams);

        listTitle = label("所有提醒", 19, ink);
        listTitle.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        LinearLayout.LayoutParams titleLp = new LinearLayout.LayoutParams(-1, -2);
        titleLp.topMargin = dp(24);
        titleLp.bottomMargin = dp(10);
        page.addView(listTitle, titleLp);
        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        page.addView(listContainer);

        TextView note = label(getString(R.string.banner_settings_hint), 12, blue);
        note.setGravity(Gravity.CENTER);
        note.setMinHeight(dp(48));
        note.setOnClickListener(v -> openReminderDisplaySettings());
        LinearLayout.LayoutParams noteLp = new LinearLayout.LayoutParams(-1, -2);
        noteLp.topMargin = dp(14);
        page.addView(note, noteLp);
        setContentView(scroll);
        refreshList();
    }

    private void refreshList() {
        if (listContainer == null) return;
        List<Reminder> reminders = new ArrayList<>(store.list());
        Collections.sort(reminders, (a, b) -> {
            if (a.finished != b.finished) return a.finished ? 1 : -1;
            return Long.compare(a.time, b.time);
        });
        long now = System.currentTimeMillis();
        Reminder next = null;
        for (Reminder r : reminders) {
            if (!r.finished && r.time > now && (next == null || r.time < next.time)) next = r;
        }
        nextReminder.setText(next == null ? "还没有安排提醒" : new SimpleDateFormat("HH:mm", Locale.CHINA).format(new Date(next.time)));
        listTitle.setText(reminders.isEmpty() ? "所有提醒" : "所有提醒（" + reminders.size() + "）");
        listContainer.removeAllViews();
        if (reminders.isEmpty()) {
            TextView empty = label("还没有添加提醒", 15, muted);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, dp(20), 0, dp(20));
            listContainer.addView(empty);
            return;
        }
        for (Reminder reminder : reminders) addReminderCard(reminder);
    }

    private void addReminderCard(Reminder reminder) {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(18), dp(16), dp(18), dp(10));
        card.setBackground(round(Color.WHITE, 20));
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(-1, -2);
        cardLp.bottomMargin = dp(12);
        listContainer.addView(card, cardLp);
        String content = reminder.content.isEmpty() ? "未填写内容" : reminder.content;
        TextView contentView = label(content, 17, reminder.finished ? muted : ink);
        contentView.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        card.addView(contentView);
        String date = DateFormat.getDateInstance(DateFormat.FULL, Locale.CHINA).format(new Date(reminder.time));
        TextView dateView = label(date + "  " + new SimpleDateFormat("HH:mm", Locale.CHINA).format(new Date(reminder.time)), 16, reminder.finished ? muted : ink);
        LinearLayout.LayoutParams dateLp = new LinearLayout.LayoutParams(-1, -2);
        dateLp.topMargin = dp(6);
        card.addView(dateView, dateLp);
        TextView status = label(reminderStatus(reminder), 13, muted);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(-1, -2);
        statusLp.topMargin = dp(4);
        card.addView(status, statusLp);
        if (!reminder.finished) {
            LinearLayout actions = new LinearLayout(this);
            actions.setGravity(Gravity.END);
            Button edit = new Button(this, null, android.R.attr.borderlessButtonStyle);
            edit.setText(R.string.edit_reminder);
            edit.setTextColor(blue);
            edit.setOnClickListener(v -> editReminder(reminder));
            actions.addView(edit, new LinearLayout.LayoutParams(-2, dp(46)));
            Button cancel = new Button(this, null, android.R.attr.borderlessButtonStyle);
            cancel.setText(R.string.cancel_reminder);
            cancel.setTextColor(blue);
            cancel.setOnClickListener(v -> cancelReminder(reminder));
            actions.addView(cancel, new LinearLayout.LayoutParams(-2, dp(46)));
            card.addView(actions);
            card.setOnClickListener(v -> editReminder(reminder));
        } else {
            LinearLayout actions = new LinearLayout(this);
            actions.setGravity(Gravity.END);
            Button delete = new Button(this, null, android.R.attr.borderlessButtonStyle);
            delete.setText(R.string.delete_record);
            delete.setTextColor(blue);
            delete.setOnClickListener(v -> confirmDeleteFinishedReminder(reminder));
            actions.addView(delete, new LinearLayout.LayoutParams(-2, dp(46)));
            card.addView(actions);
        }
    }

    private void confirmDeleteFinishedReminder(Reminder reminder) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.delete_record_title)
                .setMessage(R.string.delete_record_message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete_record, (dialog, which) -> deleteFinishedReminder(reminder))
                .show();
    }

    private void deleteFinishedReminder(Reminder reminder) {
        store.remove(reminder.id);
        ReminderReceiver.dismissNotification(this, reminder.id);
        refreshList();
        toast(R.string.record_deleted);
    }

    private String remaining(long time) {
        long difference = time - System.currentTimeMillis();
        if (difference <= 0) {
            return "到时间";
        }
        long minutes = (difference + 59999) / 60000;
        return minutes < 60 ? "还有 " + minutes + " 分钟" : "还有 " + (minutes / 60) + " 小时 " + (minutes % 60) + " 分钟";
    }

    private String reminderStatus(Reminder reminder) {
        if (!reminder.countdown) {
            return reminder.finished ? "已提醒" : remaining(reminder.time);
        }
        if (reminder.finished) {
            return getString(R.string.countdown_finished);
        }
        long remainingMs = reminder.time - System.currentTimeMillis();
        if (remainingMs <= 0) {
            return getString(R.string.countdown_due);
        }
        long seconds = (remainingMs + 999) / 1000;
        String duration = String.format(Locale.CHINA, "%02d:%02d:%02d",
                seconds / 3600, seconds / 60 % 60, seconds % 60);
        return getString(R.string.countdown_remaining, duration);
    }

    private void chooseDateTime() {
        Calendar selected = Calendar.getInstance();
        chooseDate(selected, (view, year, month, day) -> {
            selected.set(year, month, day);
            TimePickerDialogCompat.show(this, selected, (hour, minute) -> {
                selected.set(Calendar.HOUR_OF_DAY, hour);
                selected.set(Calendar.MINUTE, minute);
                selected.set(Calendar.SECOND, 0);
                selected.set(Calendar.MILLISECOND, 0);
                showReminderDialog(selected.getTimeInMillis(), null, "");
            });
        });
    }

    private void chooseDate(Calendar selected, DatePickerDialog.OnDateSetListener listener) {
        new DatePickerDialog(this, listener, selected.get(Calendar.YEAR), selected.get(Calendar.MONTH), selected.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void editReminder(Reminder reminder) {
        if (!reminder.finished) showReminderDialog(reminder.time, reminder, reminder.content);
    }

    private void showReminderDialog(long time, Reminder original, String content) {
        boolean editing = original != null;
        boolean startingCountdown = time == 0;
        EditText input = new EditText(this);
        input.setHint(startingCountdown ? R.string.reminder_content_title : R.string.reminder_content_hint);
        input.setTextSize(16);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setMaxLines(3);
        input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(500)});
        input.setText(content);
        input.setSelection(input.length());
        LinearLayout form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(24), dp(8), dp(24), dp(4));
        CountdownPicker countdown = startingCountdown ? new CountdownPicker(this) : null;
        if (countdown != null) {
            form.setFocusableInTouchMode(true);
            form.addView(countdown);
            form.requestFocus();
        }
        form.addView(input, new LinearLayout.LayoutParams(-1, -2));
        Calendar selected = Calendar.getInstance();
        selected.setTimeInMillis(time);
        if (editing) addDateTimeControls(form, selected);
        Button vibration = new Button(this, null, android.R.attr.borderlessButtonStyle);
        vibration.setTextColor(blue);
        int[] duration = {editing ? original.vibrationSeconds : Reminder.DEFAULT_VIBRATION_SECONDS};
        vibration.setText(getString(R.string.vibration_duration_value, duration[0]));
        vibration.setOnClickListener(v -> chooseVibrationDuration(vibration, duration));
        form.addView(vibration);
        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        int title = startingCountdown ? R.string.countdown_reminder
                : editing ? R.string.edit_reminder : R.string.reminder_content_title;
        int saveLabel = startingCountdown ? R.string.start_countdown
                : editing ? R.string.save_changes : R.string.save_reminder;
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(title)
                .setView(scroll)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(saveLabel, null)
                .create();
        int keyboardMode = editing || startingCountdown ? WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                : WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE;
        dialog.getWindow().setSoftInputMode(keyboardMode | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            int countdownMinutes = 0;
            if (countdown != null) {
                countdownMinutes = countdown.selectedMinutes();
                if (countdownMinutes == 0) {
                    toast(R.string.countdown_pick_duration);
                    return;
                }
            } else if (selected.getTimeInMillis() <= System.currentTimeMillis()) {
                toast(R.string.future_time_required);
                return;
            }
            dialog.dismiss();
            saveReminder(selected.getTimeInMillis(), input.getText().toString().trim(), original,
                    duration[0], countdownMinutes);
        });
    }

    private void chooseVibrationDuration(Button button, int[] duration) {
        String[] options = new String[VIBRATION_SECONDS.length];
        int selected = -1;
        for (int i = 0; i < options.length; i++) {
            options[i] = getString(R.string.vibration_seconds, VIBRATION_SECONDS[i]);
            if (VIBRATION_SECONDS[i] == duration[0]) {
                selected = i;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle(R.string.vibration_duration)
                .setSingleChoiceItems(options, selected, (dialog, which) -> {
                    duration[0] = VIBRATION_SECONDS[which];
                    button.setText(getString(R.string.vibration_duration_value, duration[0]));
                    dialog.dismiss();
                })
                .setNegativeButton(R.string.cancel, null)
                .show();
    }

    private void addDateTimeControls(LinearLayout form, Calendar selected) {
        Button date = new Button(this, null, android.R.attr.borderlessButtonStyle);
        Button time = new Button(this, null, android.R.attr.borderlessButtonStyle);
        date.setTextColor(blue); time.setTextColor(blue);
        DateFormat df = new SimpleDateFormat("yyyy-MM-dd", Locale.CHINA);
        DateFormat tf = new SimpleDateFormat("HH:mm", Locale.CHINA);
        Runnable labels = () -> {
            date.setText(getString(R.string.edit_date, df.format(selected.getTime())));
            time.setText(getString(R.string.edit_time, tf.format(selected.getTime())));
        };
        labels.run();
        date.setOnClickListener(v -> chooseDate(selected, (view, year, month, day) -> {
            selected.set(year, month, day); labels.run();
        }));
        time.setOnClickListener(v -> TimePickerDialogCompat.show(this, selected, (hour, minute) -> {
            selected.set(Calendar.HOUR_OF_DAY, hour); selected.set(Calendar.MINUTE, minute); labels.run();
        }));
        LinearLayout controls = new LinearLayout(this);
        controls.addView(date, new LinearLayout.LayoutParams(0, -2, 3));
        controls.addView(time, new LinearLayout.LayoutParams(0, -2, 2));
        form.addView(controls);
    }

    private void saveReminder(long time, String content, Reminder original, int vibrationSeconds, int countdownMinutes) {
        boolean startingCountdown = countdownMinutes > 0;
        long now = System.currentTimeMillis();
        long target = startingCountdown ? now + TimeUnit.MINUTES.toMillis(countdownMinutes) : time;
        if (target <= now) {
            toast(R.string.future_time_required);
            return;
        }
        if (original != null) {
            Reminder current = store.find(original.id);
            if (current == null || current.finished) {
                toast(R.string.reminder_no_longer_pending);
                return;
            }
        }
        String id = original == null ? UUID.randomUUID().toString() : original.id;
        boolean countdown = startingCountdown || (original != null && original.countdown);
        Reminder updated = new Reminder(id, target, content, false, vibrationSeconds, countdown);
        if (!ReminderReceiver.schedule(this, updated)) {
            draftTime = time;
            draftCountdownMinutes = countdownMinutes;
            draftContent = content;
            draftId = original == null ? null : original.id;
            draftVibrationSeconds = vibrationSeconds;
            startActivityForResult(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + getPackageName())), REQUEST_EXACT_ALARM);
            toast(R.string.exact_alarm_denied);
            return;
        }
        store.save(updated);
        if (original != null && original.time != target) {
            ReminderReceiver.cancel(this, original);
        }
        refreshList();
        toast(startingCountdown ? R.string.countdown_started
                : original == null ? R.string.reminder_saved : R.string.reminder_updated);
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQUEST_EXACT_ALARM || (draftTime == 0 && draftCountdownMinutes == 0)) return;
        Reminder original = draftId == null ? null : store.find(draftId);
        boolean missingOriginal = draftId != null && original == null;
        long time = draftTime;
        int countdownMinutes = draftCountdownMinutes;
        String content = draftContent;
        draftTime = 0;
        draftCountdownMinutes = 0;
        draftContent = null;
        draftId = null;
        if (!ReminderReceiver.canSchedule(this)) {
            toast(R.string.exact_alarm_denied);
        } else if (missingOriginal) {
            toast(R.string.reminder_no_longer_pending);
        } else {
            saveReminder(time, content, original, draftVibrationSeconds, countdownMinutes);
        }
    }

    private void cancelReminder(Reminder reminder) {
        ReminderReceiver.cancel(this, reminder);
        store.remove(reminder.id);
        ReminderReceiver.dismissNotification(this, reminder.id);
        refreshList();
        toast(R.string.reminder_cancelled);
    }

    private void openNotificationSettings() {
        openReminderDisplaySettings();
    }

    private void openReminderDisplaySettings() {
        if (Build.VERSION.SDK_INT >= 23 && !Settings.canDrawOverlays(this)) {
            startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + getPackageName())));
            toast(R.string.floating_permission_hint);
            return;
        }
        boolean enabled = getSystemService(NotificationManager.class).areNotificationsEnabled();
        Intent settings = new Intent(enabled ? Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS
                : Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
        if (enabled) {
            settings.putExtra(Settings.EXTRA_CHANNEL_ID, CHANNEL_ID);
        }
        startActivity(settings);
    }

    private android.graphics.drawable.GradientDrawable round(int color, int radius) { android.graphics.drawable.GradientDrawable d = new android.graphics.drawable.GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d; }
    private int dp(int value) { return (int) (value * getResources().getDisplayMetrics().density + .5f); }
    private void toast(String value) { android.widget.Toast.makeText(this, value, android.widget.Toast.LENGTH_SHORT).show(); }
    private void toast(int resId) { toast(getString(resId)); }

    private final class CountdownPicker extends LinearLayout {
        private final NumberPicker hours;
        private final NumberPicker minutes;
        private final TextView preview;
        private final DateFormat previewFormat = new SimpleDateFormat("M月d日 HH:mm", Locale.CHINA);
        private final Runnable refreshPreview = new Runnable() {
            @Override public void run() {
                updatePreview();
                postDelayed(this, 1000);
            }
        };

        CountdownPicker(Context context) {
            super(context);
            setOrientation(VERTICAL);

            LinearLayout wheels = new LinearLayout(context);
            wheels.setGravity(Gravity.CENTER);
            hours = TimePickerDialogCompat.picker(context, 0, 99, 0);
            hours.setWrapSelectorWheel(false);
            minutes = TimePickerDialogCompat.picker(context, 0, 59, 5);
            addWheel(wheels, hours, R.string.countdown_hours);
            addWheel(wheels, minutes, R.string.countdown_minutes);
            addView(wheels);

            preview = label("", 14, blue);
            preview.setGravity(Gravity.CENTER);
            preview.setPadding(dp(8), dp(8), dp(8), dp(8));
            preview.setBackground(round(Color.rgb(237, 242, 255), 12));
            LayoutParams previewParams = new LayoutParams(-1, -2);
            previewParams.setMargins(0, dp(6), 0, dp(14));
            addView(preview, previewParams);
            hours.setOnValueChangedListener((picker, oldValue, newValue) -> updatePreview());
            minutes.setOnValueChangedListener((picker, oldValue, newValue) -> updatePreview());
            updatePreview();
        }

        private void addWheel(LinearLayout row, NumberPicker picker, int labelId) {
            LinearLayout column = new LinearLayout(getContext());
            column.setOrientation(VERTICAL);
            column.setGravity(Gravity.CENTER_HORIZONTAL);
            TextView unit = label(getString(labelId), 14, muted);
            unit.setGravity(Gravity.CENTER);
            picker.setContentDescription(getString(labelId));
            picker.setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
            column.addView(unit);
            column.addView(picker, new LayoutParams(-1, dp(108)));
            LayoutParams columnParams = new LayoutParams(0, -2, 1);
            columnParams.setMargins(dp(8), 0, dp(8), 0);
            row.addView(column, columnParams);
        }

        private void updatePreview() {
            int delay = selectedMinutes();
            if (delay == 0) {
                preview.setText(R.string.countdown_pick_duration);
                return;
            }
            Date expected = new Date(System.currentTimeMillis() + TimeUnit.MINUTES.toMillis(delay));
            preview.setText(getString(R.string.countdown_expected_time, previewFormat.format(expected)));
        }

        int selectedMinutes() {
            return hours.getValue() * 60 + minutes.getValue();
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            post(refreshPreview);
        }

        @Override protected void onDetachedFromWindow() {
            removeCallbacks(refreshPreview);
            super.onDetachedFromWindow();
        }
    }

    static class TimePickerDialogCompat {
        static void show(Context c, Calendar selected, Callback callback) {
            LinearLayout content = new LinearLayout(c); content.setGravity(Gravity.CENTER); content.setPadding(dp(c, 20), dp(c, 4), dp(c, 20), dp(c, 4));
            NumberPicker hours = picker(c, 0, 23, selected.get(Calendar.HOUR_OF_DAY)); NumberPicker minutes = picker(c, 0, 59, selected.get(Calendar.MINUTE));
            TextView separator = new TextView(c); separator.setText(":"); separator.setTextSize(28); separator.setTextColor(Color.rgb(31, 48, 80)); separator.setGravity(Gravity.CENTER);
            content.addView(hours, new LinearLayout.LayoutParams(dp(c, 88), dp(c, 150))); content.addView(separator, new LinearLayout.LayoutParams(dp(c, 28), dp(c, 150))); content.addView(minutes, new LinearLayout.LayoutParams(dp(c, 88), dp(c, 150)));
            new AlertDialog.Builder(c).setTitle("选择时间").setView(content).setNegativeButton(R.string.cancel, null).setPositiveButton(R.string.confirm, (dialog, which) -> callback.onTime(hours.getValue(), minutes.getValue())).show();
        }
        private static NumberPicker picker(Context c, int min, int max, int value) { NumberPicker picker = new NumberPicker(c); picker.setMinValue(min); picker.setMaxValue(max); picker.setValue(value); picker.setFormatter(number -> String.format(Locale.CHINA, "%02d", number)); return picker; }
        private static int dp(Context c, int value) { return (int) (value * c.getResources().getDisplayMetrics().density + .5f); }
        interface Callback { void onTime(int hour, int minute); }
    }
}
