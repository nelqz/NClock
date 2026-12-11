package com.n.clock;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

public class AlarmReceiver extends BroadcastReceiver {

    public static final String ACTION_ALARM = "com.n.clock.action.ALARM";
    public static final String ACTION_TIMER = "com.n.clock.action.TIMER";
    public static final String ACTION_STOP = "com.n.clock.action.STOP";
    public static final int NOTIFICATION_ID = 1001;

    private static final String CHANNEL_ID = "clock_alerts";

    @Override
    public void onReceive(Context ctx, Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();

        if (ACTION_STOP.equals(action)) {
            RingingPlayer.stop();
            NotificationManager nmStop = notificationManager(ctx);
            if (nmStop != null) nmStop.cancel(NOTIFICATION_ID);
            return;
        }
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)) {
            AlarmScheduler.rescheduleAll(ctx);
            return;
        }

        boolean isTimer = AlarmScheduler.TYPE_TIMER.equals(
                intent.getStringExtra(AlarmScheduler.EXTRA_TYPE))
                || ACTION_TIMER.equals(action);

        if (isTimer) {
            AlarmScheduler.clearTimer(ctx);
        } else if (!intent.getBooleanExtra(AlarmScheduler.EXTRA_SNOOZE, false)) {
            int index = intent.getIntExtra(AlarmScheduler.EXTRA_ALARM_INDEX, 0);
            AlarmScheduler.setAlarmEnabled(ctx, index, false);
        }

        if (!isTimer || AlarmScheduler.isTimerSoundEnabled(ctx)) {
            RingingPlayer.start(ctx);
        }

        String title = intent.getStringExtra(AlarmScheduler.EXTRA_TITLE);
        if (title == null) {
            title = ctx.getString(isTimer ? R.string.timer_time_up : R.string.alarm_ringing);
        }
        String timeText = intent.getStringExtra(AlarmScheduler.EXTRA_TIME_TEXT);
        if (timeText == null) {
            String pattern = isTimer ? "HH:mm:ss" : "h:mm a";
            timeText = new SimpleDateFormat(pattern, Locale.getDefault())
                    .format(Calendar.getInstance().getTime());
        }

        Intent activityIntent = new Intent(ctx, AlarmActivity.class);
        activityIntent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        activityIntent.putExtra(AlarmScheduler.EXTRA_TYPE,
                isTimer ? AlarmScheduler.TYPE_TIMER : AlarmScheduler.TYPE_ALARM);
        activityIntent.putExtra(AlarmScheduler.EXTRA_TITLE, title);
        activityIntent.putExtra(AlarmScheduler.EXTRA_TIME_TEXT, timeText);
        activityIntent.putExtra(AlarmScheduler.EXTRA_ALARM_INDEX,
                intent.getIntExtra(AlarmScheduler.EXTRA_ALARM_INDEX, 0));
        PendingIntent openPi = PendingIntent.getActivity(ctx, isTimer ? 1002 : 1001,
                activityIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        NotificationManager nm = notificationManager(ctx);
        if (nm == null) {
            try {
                ctx.startActivity(activityIntent);
            } catch (Exception ignored) {
            }
            return;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, ctx.getString(R.string.channel_name),
                    NotificationManager.IMPORTANCE_HIGH);
            channel.setDescription(ctx.getString(R.string.channel_description));
            channel.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            channel.setSound(null, null);
            nm.createNotificationChannel(channel);
        }

        Intent stopIntent = new Intent(ctx, AlarmReceiver.class);
        stopIntent.setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getBroadcast(ctx, 2001, stopIntent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification.Builder builder = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(ctx, CHANNEL_ID)
                : new Notification.Builder(ctx);
        builder.setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle(title)
                .setContentText(timeText)
                .setCategory(Notification.CATEGORY_ALARM)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setPriority(Notification.PRIORITY_HIGH)
                .setOngoing(true)
                .setAutoCancel(true)
                .setContentIntent(openPi)
                .setFullScreenIntent(openPi, true)
                .addAction(new Notification.Action.Builder(
                        android.R.drawable.ic_menu_close_clear_cancel,
                        ctx.getString(R.string.stop), stopPi).build());
        try {
            nm.notify(NOTIFICATION_ID, builder.build());
        } catch (Exception ignored) {
        }

        try {
            ctx.startActivity(activityIntent);
        } catch (Exception ignored) {
        }
    }

    private NotificationManager notificationManager(Context ctx) {
        return (NotificationManager) ctx.getSystemService(Context.NOTIFICATION_SERVICE);
    }
}
