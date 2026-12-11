package com.n.clock;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.text.format.DateFormat;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

public final class AlarmScheduler {

    public static final String EXTRA_TYPE = "type";
    public static final String EXTRA_TIME_TEXT = "time_text";
    public static final String EXTRA_TITLE = "title";
    public static final String EXTRA_SNOOZE = "snooze";
    public static final String EXTRA_ALARM_INDEX = "alarm_index";
    public static final String TYPE_ALARM = "alarm";
    public static final String TYPE_TIMER = "timer";

    private static final String PREFS = "clock_prefs";
    private static final String KEY_MIGRATED = "alarms_migrated";
    private static final String KEY_COUNT = "alarm_count";
    private static final String KEY_HAS_ALARM = "has_alarm";
    private static final String KEY_ALARM_HOUR = "alarm_hour";
    private static final String KEY_ALARM_MINUTE = "alarm_minute";
    private static final String KEY_ALARM_ENABLED = "alarm_enabled";

    private static final String KEY_TIMER_END_WALL = "timer_end_wall";
    private static final String KEY_TIMER_DURATION = "timer_duration";
    private static final String KEY_TIMER_PAUSED_REMAINING = "timer_paused_remaining";
    private static final String KEY_TIMER_SOUND = "timer_sound";
    private static final String KEY_USE_24H = "use_24h";

    private static final int REQ_TIMER = 1002;
    private static final int REQ_ALARM_BASE = 1000;
    private static final int REQ_SNOOZE_BASE = 5000;

    private AlarmScheduler() {
    }

    public static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String key(int index, String suffix) {
        return "alarm_" + index + "_" + suffix;
    }

    private static void ensureMigrated(Context ctx) {
        SharedPreferences p = prefs(ctx);
        if (p.getBoolean(KEY_MIGRATED, false)) return;
        SharedPreferences.Editor e = p.edit();
        if (p.getBoolean(KEY_HAS_ALARM, false)) {
            e.putInt(KEY_COUNT, 1)
                    .putInt(key(0, "hour"), p.getInt(KEY_ALARM_HOUR, 7))
                    .putInt(key(0, "minute"), p.getInt(KEY_ALARM_MINUTE, 0))
                    .putBoolean(key(0, "enabled"), p.getBoolean(KEY_ALARM_ENABLED, false));
        } else {
            e.putInt(KEY_COUNT, 0);
        }
        e.putBoolean(KEY_MIGRATED, true).commit();
    }

    public static int getAlarmCount(Context ctx) {
        ensureMigrated(ctx);
        return prefs(ctx).getInt(KEY_COUNT, 0);
    }

    public static int getAlarmHour(Context ctx, int index) {
        return prefs(ctx).getInt(key(index, "hour"), 7);
    }

    public static int getAlarmMinute(Context ctx, int index) {
        return prefs(ctx).getInt(key(index, "minute"), 0);
    }

    public static boolean isAlarmEnabled(Context ctx, int index) {
        return prefs(ctx).getBoolean(key(index, "enabled"), false);
    }

    public static int addAlarm(Context ctx, int hour, int minute) {
        ensureMigrated(ctx);
        int index = getAlarmCount(ctx);
        prefs(ctx).edit()
                .putInt(KEY_COUNT, index + 1)
                .putInt(key(index, "hour"), hour)
                .putInt(key(index, "minute"), minute)
                .putBoolean(key(index, "enabled"), true)
                .commit();
        return index;
    }

    public static void updateAlarmTime(Context ctx, int index, int hour, int minute) {
        prefs(ctx).edit()
                .putInt(key(index, "hour"), hour)
                .putInt(key(index, "minute"), minute)
                .commit();
    }

    public static void setAlarmEnabled(Context ctx, int index, boolean enabled) {
        if (index < 0 || index >= getAlarmCount(ctx)) return;
        prefs(ctx).edit().putBoolean(key(index, "enabled"), enabled).commit();
    }

    public static void deleteAlarm(Context ctx, int index) {
        int count = getAlarmCount(ctx);
        if (index < 0 || index >= count) return;
        // Deleting an alarm also deletes its pending snooze (if any).
        cancelSnoozeIndex(ctx, index);
        SharedPreferences.Editor e = prefs(ctx).edit();
        for (int i = index; i < count - 1; i++) {
            e.putInt(key(i, "hour"), getAlarmHour(ctx, i + 1))
                    .putInt(key(i, "minute"), getAlarmMinute(ctx, i + 1))
                    .putBoolean(key(i, "enabled"), isAlarmEnabled(ctx, i + 1));
        }
        e.remove(key(count - 1, "hour"))
                .remove(key(count - 1, "minute"))
                .remove(key(count - 1, "enabled"))
                .putInt(KEY_COUNT, count - 1);
        e.commit();
    }

    public static Calendar nextAlarmCalendar(Context ctx, int index) {
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, getAlarmHour(ctx, index));
        cal.set(Calendar.MINUTE, getAlarmMinute(ctx, index));
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        if (cal.getTimeInMillis() <= System.currentTimeMillis()) {
            cal.add(Calendar.DAY_OF_YEAR, 1);
        }
        return cal;
    }

    public static void scheduleAllAlarms(Context ctx) {
        int count = getAlarmCount(ctx);
        for (int i = 0; i < count + 3; i++) {
            cancelAlarmIndex(ctx, i);
        }
        for (int i = 0; i < count; i++) {
            if (!isAlarmEnabled(ctx, i)) continue;
            Calendar cal = nextAlarmCalendar(ctx, i);
            Intent intent = receiverIntent(ctx, AlarmReceiver.ACTION_ALARM, TYPE_ALARM);
            intent.putExtra(EXTRA_ALARM_INDEX, i);
            intent.putExtra(EXTRA_TIME_TEXT, formatTime(ctx, cal));
            intent.putExtra(EXTRA_TITLE, ctx.getString(R.string.alarm_ringing));
            setAlarm(ctx, cal.getTimeInMillis(), broadcast(ctx, REQ_ALARM_BASE + i, intent));
        }
    }

    private static void cancelAlarmIndex(Context ctx, int index) {
        // Deliberately do NOT cancel the snooze PendingIntent here: this is
        // called by scheduleAllAlarms() on every toggle/edit/boot/time-change,
        // and cancelling it silently dropped pending snoozes.
        AlarmManager am = alarmManager(ctx);
        Intent intent = receiverIntent(ctx, AlarmReceiver.ACTION_ALARM, TYPE_ALARM);
        cancelPending(am, existingBroadcast(ctx, REQ_ALARM_BASE + index, intent));
    }

    private static void cancelSnoozeIndex(Context ctx, int index) {
        AlarmManager am = alarmManager(ctx);
        Intent intent = receiverIntent(ctx, AlarmReceiver.ACTION_ALARM, TYPE_ALARM);
        cancelPending(am, existingBroadcast(ctx, REQ_SNOOZE_BASE + index, intent));
    }

    private static void cancelPending(AlarmManager am, PendingIntent pi) {
        if (pi == null) return;
        am.cancel(pi);
        pi.cancel();
    }

    public static void scheduleSnooze(Context ctx) {
        scheduleSnooze(ctx, 5 * 60 * 1000L, 0);
    }

    public static void scheduleSnooze(Context ctx, long delayMillis) {
        scheduleSnooze(ctx, delayMillis, 0);
    }

    public static void scheduleSnooze(Context ctx, long delayMillis, int alarmIndex) {
        Intent intent = receiverIntent(ctx, AlarmReceiver.ACTION_ALARM, TYPE_ALARM);
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(System.currentTimeMillis() + delayMillis);
        intent.putExtra(EXTRA_SNOOZE, true);
        intent.putExtra(EXTRA_ALARM_INDEX, alarmIndex);
        intent.putExtra(EXTRA_TIME_TEXT, formatTime(ctx, cal));
        intent.putExtra(EXTRA_TITLE, ctx.getString(R.string.alarm_ringing));
        setAlarm(ctx, cal.getTimeInMillis(),
                broadcast(ctx, REQ_SNOOZE_BASE + alarmIndex, intent));
    }

    public static boolean isTimerSoundEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_TIMER_SOUND, true);
    }

    public static void setTimerSoundEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean(KEY_TIMER_SOUND, enabled).commit();
    }

    public static long getTimerEndWall(Context ctx) {
        return prefs(ctx).getLong(KEY_TIMER_END_WALL, 0L);
    }

    public static long getTimerDuration(Context ctx) {
        return prefs(ctx).getLong(KEY_TIMER_DURATION, 0L);
    }

    public static long getTimerPausedRemaining(Context ctx) {
        return prefs(ctx).getLong(KEY_TIMER_PAUSED_REMAINING, 0L);
    }

    public static void scheduleTimer(Context ctx, long triggerWallMillis, long durationMillis) {
        prefs(ctx).edit()
                .putLong(KEY_TIMER_END_WALL, triggerWallMillis)
                .putLong(KEY_TIMER_DURATION, durationMillis)
                .putLong(KEY_TIMER_PAUSED_REMAINING, 0L)
                .commit();
        Intent intent = receiverIntent(ctx, AlarmReceiver.ACTION_TIMER, TYPE_TIMER);
        intent.putExtra(EXTRA_TITLE, ctx.getString(R.string.timer_time_up));
        intent.putExtra(EXTRA_TIME_TEXT, ctx.getString(R.string.timer_finished));
        setAlarm(ctx, triggerWallMillis, broadcast(ctx, REQ_TIMER, intent));
    }

    public static void cancelTimer(Context ctx) {
        cancelPending(alarmManager(ctx), existingBroadcast(ctx, REQ_TIMER,
                receiverIntent(ctx, AlarmReceiver.ACTION_TIMER, TYPE_TIMER)));
        clearTimer(ctx);
    }

    public static void pauseTimer(Context ctx, long remainingMillis, long durationMillis) {
        cancelPending(alarmManager(ctx), existingBroadcast(ctx, REQ_TIMER,
                receiverIntent(ctx, AlarmReceiver.ACTION_TIMER, TYPE_TIMER)));
        prefs(ctx).edit()
                .putLong(KEY_TIMER_END_WALL, 0L)
                .putLong(KEY_TIMER_DURATION, durationMillis)
                .putLong(KEY_TIMER_PAUSED_REMAINING, Math.max(0L, remainingMillis))
                .commit();
    }

    public static void clearTimer(Context ctx) {
        prefs(ctx).edit()
                .putLong(KEY_TIMER_END_WALL, 0L)
                .putLong(KEY_TIMER_DURATION, 0L)
                .putLong(KEY_TIMER_PAUSED_REMAINING, 0L)
                .commit();
    }

    public static void rescheduleAll(Context ctx) {
        scheduleAllAlarms(ctx);
        long end = getTimerEndWall(ctx);
        if (end > System.currentTimeMillis()) {
            long duration = prefs(ctx).getLong(KEY_TIMER_DURATION, end - System.currentTimeMillis());
            scheduleTimer(ctx, end, duration);
        } else if (end > 0 && getTimerPausedRemaining(ctx) <= 0) {
            long duration = getTimerDuration(ctx);
            scheduleTimer(ctx, System.currentTimeMillis(), duration);
        }
    }

    private static AlarmManager alarmManager(Context ctx) {
        return (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
    }

    private static Intent receiverIntent(Context ctx, String action, String type) {
        Intent intent = new Intent(ctx, AlarmReceiver.class);
        intent.setAction(action);
        intent.putExtra(EXTRA_TYPE, type);
        return intent;
    }

    private static PendingIntent broadcast(Context ctx, int requestCode, Intent intent) {
        return PendingIntent.getBroadcast(ctx, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static PendingIntent existingBroadcast(Context ctx, int requestCode, Intent intent) {
        return PendingIntent.getBroadcast(ctx, requestCode, intent,
                PendingIntent.FLAG_NO_CREATE | PendingIntent.FLAG_IMMUTABLE);
    }

    public static boolean use24Hour(Context ctx) {
        SharedPreferences p = prefs(ctx);
        return p.contains(KEY_USE_24H)
                ? p.getBoolean(KEY_USE_24H, false)
                : DateFormat.is24HourFormat(ctx);
    }

    public static void setUse24Hour(Context ctx, boolean use24Hour) {
        prefs(ctx).edit().putBoolean(KEY_USE_24H, use24Hour).commit();
    }

    private static void setAlarm(Context ctx, long triggerMillis, PendingIntent pi) {
        AlarmManager am = alarmManager(ctx);
        boolean exactAllowed = Build.VERSION.SDK_INT < Build.VERSION_CODES.S
                || am.canScheduleExactAlarms();
        if (!exactAllowed) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi);
            return;
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi);
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, triggerMillis, pi);
            }
        } catch (SecurityException e) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, pi);
        }
    }

    public static String formatTime(Context ctx, Calendar cal) {
        String pattern = use24Hour(ctx) ? "HH:mm" : "h:mm a";
        return new SimpleDateFormat(pattern, Locale.getDefault()).format(cal.getTime());
    }
}
