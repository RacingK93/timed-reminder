package com.minute.reminder;

final class Reminder {
    static final int DEFAULT_VIBRATION_SECONDS = 30;
    static final int MAX_VIBRATION_SECONDS = 60;
    final String id;
    final long time;
    final String content;
    final boolean finished;
    final int vibrationSeconds;
    final boolean countdown;

    Reminder(String id, long time, String content, boolean finished) {
        this(id, time, content, finished, DEFAULT_VIBRATION_SECONDS);
    }

    Reminder(String id, long time, String content, boolean finished, int vibrationSeconds) {
        this(id, time, content, finished, vibrationSeconds, false);
    }

    Reminder(String id, long time, String content, boolean finished, int vibrationSeconds, boolean countdown) {
        this.id = id;
        this.time = time;
        this.content = content;
        this.finished = finished;
        this.vibrationSeconds = Math.max(1, Math.min(MAX_VIBRATION_SECONDS, vibrationSeconds));
        this.countdown = countdown;
    }
}
