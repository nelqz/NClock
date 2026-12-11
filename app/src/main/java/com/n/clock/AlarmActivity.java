package com.n.clock;

import android.app.Activity;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;

public class AlarmActivity extends Activity {

    private boolean isTimer;
    private int alarmIndex = 0;
    private int stopGenerationAtStart = -1;

    private final Handler handler = new Handler(Looper.getMainLooper());
    // If the user taps Stop on the notification while this screen is open,
    // RingingPlayer.stop() runs in the receiver; notice the generation change
    // and close this screen instead of leaving it silently ringing-shaped.
    private final Runnable stopWatcher = new Runnable() {
        @Override
        public void run() {
            if (RingingPlayer.getStopGeneration() != stopGenerationAtStart) {
                finish();
                return;
            }
            handler.postDelayed(this, 400);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.alarm_ringing);

        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true);
            setTurnScreenOn(true);
        } else {
            // The manifest/code paths above need API 27; on API 21-26 use the
            // window flags or the ringing screen never appears over the lock.
            getWindow().addFlags(
                    WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                            | WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);
        }

        applyIntent(getIntent(), false);

        findViewById(R.id.stopButton).setOnClickListener(v -> dismiss(false));
        findViewById(R.id.snoozeButton).setOnClickListener(v -> dismiss(true));
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        applyIntent(intent, true);
    }

    private void applyIntent(Intent intent, boolean restartSound) {
        if (restartSound) RingingPlayer.stop();
        isTimer = intent != null && AlarmScheduler.TYPE_TIMER.equals(
                intent.getStringExtra(AlarmScheduler.EXTRA_TYPE));
        alarmIndex = intent != null
                ? intent.getIntExtra(AlarmScheduler.EXTRA_ALARM_INDEX, 0) : 0;

        TextView label = findViewById(R.id.ringingLabel);
        TextView time = findViewById(R.id.ringingTime);
        Button snoozeButton = findViewById(R.id.snoozeButton);

        String title = intent != null
                ? intent.getStringExtra(AlarmScheduler.EXTRA_TITLE) : null;
        label.setText(title != null ? title
                : getString(isTimer ? R.string.timer_time_up : R.string.alarm_ringing));

        String timeText = intent != null
                ? intent.getStringExtra(AlarmScheduler.EXTRA_TIME_TEXT) : null;
        if (timeText == null) {
            timeText = new SimpleDateFormat(isTimer ? "HH:mm:ss" : "h:mm a", Locale.getDefault())
                    .format(Calendar.getInstance().getTime());
        }
        time.setText(timeText);
        snoozeButton.setVisibility(isTimer ? View.GONE : View.VISIBLE);

        if (!isTimer || AlarmScheduler.isTimerSoundEnabled(this)) {
            RingingPlayer.start(this);
        }

        stopGenerationAtStart = RingingPlayer.getStopGeneration();
        handler.removeCallbacks(stopWatcher);
        handler.postDelayed(stopWatcher, 400);
    }

    private void dismiss(boolean snooze) {
        RingingPlayer.stop();
        NotificationManager nm =
                (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null) nm.cancel(AlarmReceiver.NOTIFICATION_ID);
        if (snooze && !isTimer) {
            AlarmScheduler.scheduleSnooze(this, 5 * 60 * 1000L, alarmIndex);
        }
        finish();
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(stopWatcher);
        super.onDestroy();
        if (isFinishing()) {
            RingingPlayer.stop();
        }
    }

    @Override
    public void onBackPressed() {
        dismiss(!isTimer);
    }
}
