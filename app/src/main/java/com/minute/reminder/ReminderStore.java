package com.minute.reminder;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

final class ReminderStore {
    static final String LEGACY_ID = "legacy";
    private static final String PREFIX = "reminder:";
    private final SharedPreferences preferences;

    ReminderStore(Context context) {
        preferences = context.getSharedPreferences("reminder", Context.MODE_PRIVATE);
        long oldTime = preferences.getLong("time", 0);
        if (oldTime > 0) {
            String oldContent = preferences.getString("content", "");
            Reminder reminder = new Reminder(LEGACY_ID, oldTime, oldContent, false);
            preferences.edit().putString(PREFIX + LEGACY_ID, encode(reminder))
                    .remove("time").remove("content").apply();
        }
    }

    SharedPreferences preferences() {
        return preferences;
    }

    List<Reminder> list() {
        List<Reminder> reminders = new ArrayList<>();
        for (Map.Entry<String, ?> entry : preferences.getAll().entrySet()) {
            if (entry.getKey().startsWith(PREFIX) && entry.getValue() instanceof String) {
                Reminder reminder = decode(entry.getKey().substring(PREFIX.length()), (String) entry.getValue());
                if (reminder != null) {
                    reminders.add(reminder);
                }
            }
        }
        return reminders;
    }

    Reminder find(String id) {
        String value = preferences.getString(PREFIX + id, null);
        return value == null ? null : decode(id, value);
    }

    void save(Reminder reminder) {
        preferences.edit().putString(PREFIX + reminder.id, encode(reminder)).apply();
    }

    void remove(String id) {
        preferences.edit().remove(PREFIX + id).apply();
    }

    private static String encode(Reminder reminder) {
        try {
            return new JSONObject().put("time", reminder.time).put("content", reminder.content)
                    .put("finished", reminder.finished).put("vibrationSeconds", reminder.vibrationSeconds)
                    .put("countdown", reminder.countdown)
                    .toString();
        } catch (JSONException invalidRecord) {
            throw new IllegalArgumentException("Invalid reminder", invalidRecord);
        }
    }

    private static Reminder decode(String id, String value) {
        try {
            JSONObject record = new JSONObject(value);
            return new Reminder(id, record.getLong("time"), record.optString("content"),
                    record.optBoolean("finished"), record.optInt("vibrationSeconds", Reminder.DEFAULT_VIBRATION_SECONDS),
                    record.optBoolean("countdown"));
        } catch (JSONException invalidRecord) {
            Log.w("ReminderStore", "Skipping an unreadable reminder " + id, invalidRecord);
            return null;
        }
    }
}
