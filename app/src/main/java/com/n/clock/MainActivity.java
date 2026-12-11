package com.n.clock;

import android.Manifest;
import android.app.Activity;
import android.app.AlarmManager;
import android.app.Dialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Locale;
import java.util.TimeZone;

public class MainActivity extends Activity {

    private AnalogClockView analogClock;
    private TextView timeMain;
    private TextView secondsText;
    private TextView amPmText;
    private TextView timezoneText;
    private TextView dateText;
    private Button toggleFormatButton;

    private final Button[] tabs = new Button[4];
    private static final int[] TAB_ICONS = {
            R.drawable.ic_tab_clock, R.drawable.ic_tab_alarm,
            R.drawable.ic_tab_timer, R.drawable.ic_tab_stopwatch};
    private final View[] panels = new View[4];
    private int selectedTab = 0;

    private AnalogClockView alarmAnalogClock;
    private TextView alarmNowText;
    private TextView alarmDateText;
    private TextView alarmEmptyText;
    private LinearLayout alarmListContainer;

    private WheelPickerView timerHoursPicker;
    private WheelPickerView timerMinutesPicker;
    private WheelPickerView timerSecondsPicker;
    private boolean updatingTimerPicker = false;
    private View timerWheelContainer;
    private View timerPresetsContainer;
    private View timerRunClock;
    private TimerRingView timerRing;
    private TextView timerRemainingText;
    private ImageButton timerStartPauseButton;
    private ImageButton timerResetButton;
    private ImageButton timerSoundButton;
    private View[] timerSetupControls;

    private long timerDurationMillis = 5 * 60 * 1000L;
    private long timerRemainingMillis = timerDurationMillis;
    private long timerEndElapsed = 0L;
    private boolean timerRunning = false;
    private boolean timerRestoredFromPrefs = false;
    private Dialog alarmDialog;

    private TimerRingView swRing;
    private TextView stopwatchText;
    private ImageButton swStartPauseButton;
    private ImageButton swLapButton;
    private ImageButton swResetButton;
    private TextView lapsLabel;
    private ListView lapList;
    private final ArrayList<String> laps = new ArrayList<>();
    private ArrayAdapter<String> lapAdapter;

    private boolean swRunning = false;
    private long swStartElapsed = 0L;
    private long swAccumulated = 0L;
    private long swLastLapElapsed = 0L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean use24Hour;
    private int lastSecond = -1;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            // isShown() (not getVisibility()): a clock inside a GONE panel
            // still reports VISIBLE for itself.
            if (analogClock != null && analogClock.isShown()) {
                analogClock.invalidate();
            }
            if (alarmAnalogClock != null && alarmAnalogClock.isShown()) {
                alarmAnalogClock.invalidate();
            }
            Calendar now = Calendar.getInstance();
            int second = now.get(Calendar.SECOND);
            if (second != lastSecond) {
                lastSecond = second;
                updateTexts(now);
            }
            if (timerRunning && currentTimerRemaining() <= 0) {
                handleTimerFinished();
                refreshTimerUi();
            }
            if (timerRunning) refreshTimerUi();
            if (swRunning) refreshStopwatchUi();
            boolean needsFastTick = timerRunning || swRunning
                    || (analogClock != null && analogClock.isShown())
                    || (alarmAnalogClock != null && alarmAnalogClock.isShown());
            handler.postDelayed(this, needsFastTick ? 20 : 100);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.main);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
        }

        bindClockViews();
        bindTabViews();
        bindAlarmViews();
        bindTimerViews();
        bindStopwatchViews();

        use24Hour = AlarmScheduler.use24Hour(this);
        maybeRequestExactAlarmPermission();
        updateTexts(Calendar.getInstance());
        refreshToggleLabel();

        initTabs();
        initAlarm();
        initTimer();
        initStopwatch();

        if (savedInstanceState != null) restoreState(savedInstanceState);
        showTab(selectedTab);
        refreshAlarmUi();
        refreshTimerUi();
        refreshStopwatchUi();
    }

    private void maybeRequestExactAlarmPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return;
        AlarmManager am = (AlarmManager) getSystemService(ALARM_SERVICE);
        if (am == null || am.canScheduleExactAlarms()) return;
        android.content.SharedPreferences p = AlarmScheduler.prefs(this);
        if (p.getBoolean("exact_alarm_asked", false)) return;
        p.edit().putBoolean("exact_alarm_asked", true).commit();
        try {
            startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                    Uri.parse("package:" + getPackageName())));
        } catch (Exception ignored) {
        }
    }

    private void bindClockViews() {
        analogClock = findViewById(R.id.analogClock);
        timeMain = findViewById(R.id.timeMain);
        secondsText = findViewById(R.id.secondsText);
        amPmText = findViewById(R.id.amPmText);
        timezoneText = findViewById(R.id.timezoneText);
        dateText = findViewById(R.id.dateText);
        toggleFormatButton = findViewById(R.id.toggleFormatButton);
    }

    private void bindTabViews() {
        tabs[0] = findViewById(R.id.tabClock);
        tabs[1] = findViewById(R.id.tabAlarm);
        tabs[2] = findViewById(R.id.tabTimer);
        tabs[3] = findViewById(R.id.tabStopwatch);
        panels[0] = findViewById(R.id.panelClock);
        panels[1] = findViewById(R.id.panelAlarm);
        panels[2] = findViewById(R.id.panelTimer);
        panels[3] = findViewById(R.id.panelStopwatch);
    }

    private void bindAlarmViews() {
        alarmAnalogClock = findViewById(R.id.alarmAnalogClock);
        alarmNowText = findViewById(R.id.alarmNowText);
        alarmDateText = findViewById(R.id.alarmDateText);
        alarmEmptyText = findViewById(R.id.alarmEmptyText);
        alarmListContainer = findViewById(R.id.alarmListContainer);
    }

    private void bindTimerViews() {
        timerHoursPicker = findViewById(R.id.timerHoursPicker);
        timerMinutesPicker = findViewById(R.id.timerMinutesPicker);
        timerSecondsPicker = findViewById(R.id.timerSecondsPicker);
        timerWheelContainer = findViewById(R.id.timerWheelContainer);
        timerPresetsContainer = findViewById(R.id.timerPresetsContainer);
        timerRunClock = findViewById(R.id.timerRunClock);
        timerRing = findViewById(R.id.timerRing);
        timerRemainingText = findViewById(R.id.timerRemainingText);
        timerStartPauseButton = findViewById(R.id.timerStartPauseButton);
        timerResetButton = findViewById(R.id.timerResetButton);
        timerSoundButton = findViewById(R.id.timerSoundButton);
        timerSetupControls = new View[]{
                timerHoursPicker, timerMinutesPicker, timerSecondsPicker,
                findViewById(R.id.preset1),
                findViewById(R.id.preset5),
                findViewById(R.id.preset10),
                findViewById(R.id.preset20),
                findViewById(R.id.preset30),
        };
    }

    private void bindStopwatchViews() {
        swRing = findViewById(R.id.swRing);
        stopwatchText = findViewById(R.id.stopwatchText);
        swStartPauseButton = findViewById(R.id.swStartPauseButton);
        swLapButton = findViewById(R.id.swLapButton);
        swResetButton = findViewById(R.id.swResetButton);
        lapsLabel = findViewById(R.id.lapsLabel);
        lapList = findViewById(R.id.lapList);
    }

    @Override
    protected void onResume() {
        super.onResume();
        lastSecond = -1;
        updateTexts(Calendar.getInstance());
        syncTimerAfterResume();
        refreshAlarmUi();
        refreshTimerUi();
        refreshStopwatchUi();
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(ticker);
        if (alarmDialog != null && alarmDialog.isShowing()) alarmDialog.dismiss();
        alarmDialog = null;
        super.onDestroy();
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putInt("selectedTab", selectedTab);
        out.putLong("timerDuration", timerDurationMillis);
        out.putLong("timerRemaining", currentTimerRemaining());
        out.putBoolean("timerRunning", timerRunning);
        out.putBoolean("swRunning", swRunning);
        out.putLong("swElapsed", swElapsedNow());
        out.putLong("swAccumulated", swAccumulated);
        out.putLong("swLastLapElapsed", swLastLapElapsed);
        out.putStringArrayList("laps", laps);
    }

    private void restoreState(Bundle state) {
        selectedTab = state.getInt("selectedTab", 0);
        if (!timerRestoredFromPrefs) {
            timerDurationMillis = Math.max(0L,
                    state.getLong("timerDuration", timerDurationMillis));
            timerRemainingMillis = Math.max(0L,
                    state.getLong("timerRemaining", timerDurationMillis));
            if (timerDurationMillis <= 0 && timerRemainingMillis > 0) {
                timerDurationMillis = timerRemainingMillis;
            }
            timerRunning = state.getBoolean("timerRunning", false)
                    && timerRemainingMillis > 0;
            timerEndElapsed = timerRunning
                    ? SystemClock.elapsedRealtime() + timerRemainingMillis : 0L;
        }
        swRunning = state.getBoolean("swRunning", false);
        swAccumulated = Math.max(0L, state.getLong("swElapsed",
                state.getLong("swAccumulated", 0L)));
        swStartElapsed = swRunning ? SystemClock.elapsedRealtime() : 0L;
        swLastLapElapsed = Math.max(0L, state.getLong("swLastLapElapsed", 0L));
        if (swLastLapElapsed > swAccumulated && !swRunning) {
            swLastLapElapsed = swAccumulated;
        }
        ArrayList<String> savedLaps = state.getStringArrayList("laps");
        if (savedLaps != null) {
            laps.clear();
            laps.addAll(savedLaps);
            if (lapAdapter != null) lapAdapter.notifyDataSetChanged();
        }
    }

    private void initTabs() {
        for (int i = 0; i < tabs.length; i++) {
            final int index = i;
            tabs[i].setOnClickListener(v -> showTab(index));
        }
    }

    private void showTab(int index) {
        selectedTab = index;
        for (int i = 0; i < tabs.length; i++) {
            boolean selected = i == index;
            tabs[i].setSelected(selected);
            panels[i].setVisibility(selected ? View.VISIBLE : View.GONE);
            Drawable icon = getDrawable(TAB_ICONS[i]);
            if (icon != null) {
                icon = icon.mutate();
                icon.setTintList(ColorStateList.valueOf(
                        selected ? Color.WHITE : Color.parseColor("#8E8E93")));
                tabs[i].setCompoundDrawablesWithIntrinsicBounds(null, icon, null, null);
            }
        }
    }

    private void updateTexts(Calendar now) {
        Locale locale = Locale.getDefault();
        String mainPattern = use24Hour ? "HH:mm" : "h:mm";
        timeMain.setText(new SimpleDateFormat(mainPattern, locale).format(now.getTime()));
        secondsText.setText(new SimpleDateFormat(":ss", locale).format(now.getTime()));
        if (use24Hour) {
            amPmText.setVisibility(View.GONE);
        } else {
            amPmText.setVisibility(View.VISIBLE);
            amPmText.setText(new SimpleDateFormat("a", locale).format(now.getTime()));
        }
        dateText.setText(new SimpleDateFormat("EEE, MMM d", locale).format(now.getTime()));
        timezoneText.setText(TimeZone.getDefault().getDisplayName());
        String nowPattern = use24Hour ? "HH:mm:ss" : "h:mm:ss a";
        alarmNowText.setText(new SimpleDateFormat(nowPattern, locale).format(now.getTime()));
        alarmDateText.setText(new SimpleDateFormat("EEE, MMM d", locale).format(now.getTime()));
        analogClock.setContentDescription(new SimpleDateFormat(
                "h:mm:ss a", locale).format(now.getTime()));
    }

    private void refreshToggleLabel() {
        toggleFormatButton.setText(use24Hour
                ? getString(R.string.format_24h)
                : getString(R.string.format_12h));
    }

    private void initAlarm() {
        toggleFormatButton.setOnClickListener(v -> {
            use24Hour = !use24Hour;
            AlarmScheduler.setUse24Hour(this, use24Hour);
            lastSecond = -1;
            updateTexts(Calendar.getInstance());
            refreshToggleLabel();
            refreshAlarmUi();
        });

        findViewById(R.id.alarmAddButton).setOnClickListener(v -> showAlarmPicker(-1));

        findViewById(R.id.alarmTestButton).setOnClickListener(v ->
                AlarmScheduler.scheduleSnooze(this, 60 * 1000L));
    }

    private void showAlarmPicker(int index) {
        int hour;
        int minute;
        if (index >= 0) {
            hour = AlarmScheduler.getAlarmHour(this, index);
            minute = AlarmScheduler.getAlarmMinute(this, index);
        } else {
            Calendar cal = Calendar.getInstance();
            cal.add(Calendar.HOUR_OF_DAY, 1);
            hour = cal.get(Calendar.HOUR_OF_DAY);
            minute = cal.get(Calendar.MINUTE);
        }
        final boolean is24Hour = use24Hour;
        final boolean[] isPm = {hour >= 12};

        Dialog dialog = new Dialog(this);
        alarmDialog = dialog;
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_alarm_picker);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(
                    new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
        }

        WheelPickerView hourWheel = dialog.findViewById(R.id.dialogHourWheel);
        WheelPickerView minuteWheel = dialog.findViewById(R.id.dialogMinuteWheel);
        TextView preview = dialog.findViewById(R.id.dialogTimePreview);
        View amPmContainer = dialog.findViewById(R.id.dialogAmPmContainer);
        Button amButton = dialog.findViewById(R.id.dialogAmButton);
        Button pmButton = dialog.findViewById(R.id.dialogPmButton);

        hourWheel.setFormatter(v -> String.format(Locale.US, "%02d", v));
        minuteWheel.setFormatter(v -> String.format(Locale.US, "%02d", v));
        if (is24Hour) {
            hourWheel.setRange(0, 23);
            hourWheel.setValue(hour);
            amPmContainer.setVisibility(View.GONE);
        } else {
            hourWheel.setRange(1, 12);
            int h12 = hour % 12;
            if (h12 == 0) h12 = 12;
            hourWheel.setValue(h12);
        }
        minuteWheel.setRange(0, 59);
        minuteWheel.setValue(minute);

        // Localised AM/PM labels instead of the hard-coded layout text.
        {
            Calendar amCal = Calendar.getInstance();
            amCal.set(Calendar.HOUR_OF_DAY, 0);
            Calendar pmCal = Calendar.getInstance();
            pmCal.set(Calendar.HOUR_OF_DAY, 12);
            amButton.setText(new SimpleDateFormat("a", Locale.getDefault())
                    .format(amCal.getTime()));
            pmButton.setText(new SimpleDateFormat("a", Locale.getDefault())
                    .format(pmCal.getTime()));
        }

        Runnable updatePreview = () -> {
            int hv = hourWheel.getValue();
            int h24 = is24Hour ? hv : (hv % 12) + (isPm[0] ? 12 : 0);
            Calendar cal = Calendar.getInstance();
            cal.set(Calendar.HOUR_OF_DAY, h24);
            cal.set(Calendar.MINUTE, minuteWheel.getValue());
            preview.setText(AlarmScheduler.formatTime(MainActivity.this, cal));
            amButton.setSelected(!isPm[0]);
            pmButton.setSelected(isPm[0]);
        };
        hourWheel.setOnValueChangedListener((picker, value) -> updatePreview.run());
        minuteWheel.setOnValueChangedListener((picker, value) -> updatePreview.run());
        amButton.setOnClickListener(v -> {
            isPm[0] = false;
            updatePreview.run();
        });
        pmButton.setOnClickListener(v -> {
            isPm[0] = true;
            updatePreview.run();
        });
        updatePreview.run();

        dialog.findViewById(R.id.dialogCancelButton)
                .setOnClickListener(v -> dialog.dismiss());
        dialog.findViewById(R.id.dialogSaveButton).setOnClickListener(v -> {
            int hv = hourWheel.getValue();
            int h24 = is24Hour ? hv : (hv % 12) + (isPm[0] ? 12 : 0);
            int m = minuteWheel.getValue();
            if (index >= 0) {
                AlarmScheduler.updateAlarmTime(this, index, h24, m);
            } else {
                AlarmScheduler.addAlarm(this, h24, m);
            }
            AlarmScheduler.scheduleAllAlarms(this);
            refreshAlarmUi();
            dialog.dismiss();
        });

        dialog.show();
        if (dialog.getWindow() != null) {
            WindowManager.LayoutParams lp = dialog.getWindow().getAttributes();
            lp.width = (int) (getResources().getDisplayMetrics().widthPixels * 0.92);
            dialog.getWindow().setAttributes(lp);
        }
    }

    private void refreshAlarmUi() {
        if (alarmListContainer == null) return;
        alarmListContainer.removeAllViews();
        int count = AlarmScheduler.getAlarmCount(this);
        alarmEmptyText.setVisibility(count == 0 ? View.VISIBLE : View.GONE);
        float density = getResources().getDisplayMetrics().density;
        for (int i = 0; i < count; i++) {
            final int index = i;
            boolean enabled = AlarmScheduler.isAlarmEnabled(this, index);
            int timeColor = enabled ? Color.WHITE : Color.parseColor("#636366");

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            int padY = (int) (14 * density);
            row.setPadding(0, padY, 0, padY);
            row.setBackgroundResource(android.R.drawable.list_selector_background);
            row.setOnClickListener(v -> showAlarmPicker(index));
            row.setOnLongClickListener(v -> {
                AlarmScheduler.deleteAlarm(this, index);
                AlarmScheduler.scheduleAllAlarms(this);
                refreshAlarmUi();
                Toast.makeText(this, R.string.alarm_deleted, Toast.LENGTH_SHORT).show();
                return true;
            });

            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setLayoutParams(new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            LinearLayout timeRow = new LinearLayout(this);
            timeRow.setOrientation(LinearLayout.HORIZONTAL);
            timeRow.setGravity(android.view.Gravity.BOTTOM);

            Calendar cal = Calendar.getInstance();
            cal.set(Calendar.HOUR_OF_DAY, AlarmScheduler.getAlarmHour(this, index));
            cal.set(Calendar.MINUTE, AlarmScheduler.getAlarmMinute(this, index));

            TextView timeBig = new TextView(this);
            String bigPattern = use24Hour ? "HH:mm" : "h:mm";
            timeBig.setText(new SimpleDateFormat(bigPattern, Locale.getDefault())
                    .format(cal.getTime()));
            timeBig.setTextColor(timeColor);
            timeBig.setTextSize(40);
            timeBig.setTypeface(android.graphics.Typeface.create("sans-serif-light",
                    android.graphics.Typeface.NORMAL));
            timeRow.addView(timeBig);

            if (!use24Hour) {
                TextView ampm = new TextView(this);
                ampm.setText(new SimpleDateFormat("a", Locale.getDefault())
                        .format(cal.getTime()));
                ampm.setTextColor(Color.parseColor("#8E8E93"));
                ampm.setTextSize(16);
                LinearLayout.LayoutParams amp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
                amp.setMargins((int) (6 * density), 0, 0, (int) (7 * density));
                ampm.setLayoutParams(amp);
                timeRow.addView(ampm);
            }
            texts.addView(timeRow);

            TextView label = new TextView(this);
            if (enabled) {
                Calendar next = AlarmScheduler.nextAlarmCalendar(this, index);
                Calendar today = Calendar.getInstance();
                int dayDiff = (int) Math.round(
                        (startOfDay(next) - startOfDay(today)) / 86400000.0);
                if (dayDiff <= 0) {
                    label.setText(R.string.alarm_today);
                } else if (dayDiff == 1) {
                    label.setText(R.string.alarm_tomorrow);
                } else {
                    label.setText(getString(R.string.alarm_weekday,
                            new SimpleDateFormat("EEEE", Locale.getDefault())
                                    .format(next.getTime())));
                }
            } else {
                label.setText(R.string.alarm_off_label);
            }
            label.setTextColor(Color.parseColor("#8E8E93"));
            label.setTextSize(14);
            texts.addView(label);
            row.addView(texts);

            Switch toggle = new Switch(this);
            toggle.setShowText(false);
            toggle.setTrackDrawable(getDrawable(R.drawable.bg_switch_track));
            toggle.setThumbDrawable(getDrawable(R.drawable.bg_switch_thumb));
            toggle.setChecked(enabled);
            toggle.setOnCheckedChangeListener((button, isChecked) -> {
                AlarmScheduler.setAlarmEnabled(this, index, isChecked);
                AlarmScheduler.scheduleAllAlarms(this);
                refreshAlarmUi();
            });
            row.addView(toggle);

            alarmListContainer.addView(row);

            View divider = new View(this);
            divider.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 1));
            divider.setBackgroundColor(Color.parseColor("#262628"));
            alarmListContainer.addView(divider);
        }
    }

    private static long startOfDay(Calendar cal) {
        Calendar copy = (Calendar) cal.clone();
        copy.set(Calendar.HOUR_OF_DAY, 0);
        copy.set(Calendar.MINUTE, 0);
        copy.set(Calendar.SECOND, 0);
        copy.set(Calendar.MILLISECOND, 0);
        return copy.getTimeInMillis();
    }

    private void initTimer() {
        configureTimerPicker(timerHoursPicker, 23);
        configureTimerPicker(timerMinutesPicker, 59);
        configureTimerPicker(timerSecondsPicker, 59);
        WheelPickerView.OnValueChangedListener pickerListener = (picker, newVal) -> {
            if (!updatingTimerPicker && !timerRunning) onTimerPickersChanged();
        };
        timerHoursPicker.setOnValueChangedListener(pickerListener);
        timerMinutesPicker.setOnValueChangedListener(pickerListener);
        timerSecondsPicker.setOnValueChangedListener(pickerListener);

        findViewById(R.id.preset1).setOnClickListener(v -> setTimerDuration(60_000L));
        findViewById(R.id.preset5).setOnClickListener(v -> setTimerDuration(5 * 60_000L));
        findViewById(R.id.preset10).setOnClickListener(v -> setTimerDuration(10 * 60_000L));
        findViewById(R.id.preset20).setOnClickListener(v -> setTimerDuration(20 * 60_000L));
        findViewById(R.id.preset30).setOnClickListener(v -> setTimerDuration(30 * 60_000L));

        timerStartPauseButton.setOnClickListener(v -> {
            if (timerRunning) pauseTimer(); else startTimer();
        });
        timerResetButton.setOnClickListener(v -> resetTimer());
        timerSoundButton.setOnClickListener(v -> {
            AlarmScheduler.setTimerSoundEnabled(this,
                    !AlarmScheduler.isTimerSoundEnabled(this));
            refreshTimerUi();
        });

        restorePersistedTimer();
    }

    private void restorePersistedTimer() {
        long endWall = AlarmScheduler.getTimerEndWall(this);
        long duration = AlarmScheduler.getTimerDuration(this);
        long nowWall = System.currentTimeMillis();
        if (endWall > nowWall) {
            timerDurationMillis = duration > 0 ? duration : endWall - nowWall;
            timerRemainingMillis = endWall - nowWall;
            timerEndElapsed = SystemClock.elapsedRealtime() + timerRemainingMillis;
            timerRunning = true;
            timerRestoredFromPrefs = true;
        } else if (endWall > 0) {
            // Timer already expired: keep its configured duration instead of
            // falling back to the 5-minute default.
            AlarmScheduler.clearTimer(this);
            if (duration > 0) {
                timerDurationMillis = duration;
                timerRemainingMillis = duration;
            }
            timerRestoredFromPrefs = true;
        } else {
            long paused = AlarmScheduler.getTimerPausedRemaining(this);
            if (paused > 0) {
                timerDurationMillis = duration > 0 ? duration : paused;
                timerRemainingMillis = Math.min(paused, timerDurationMillis);
                timerEndElapsed = 0L;
                timerRunning = false;
                timerRestoredFromPrefs = true;
            }
        }
    }

    private void configureTimerPicker(WheelPickerView picker, int max) {
        picker.setRange(0, max);
        picker.setFormatter(v -> String.format(Locale.US, "%02d", v));
    }

    private void onTimerPickersChanged() {
        long totalSeconds = timerHoursPicker.getValue() * 3600L
                + timerMinutesPicker.getValue() * 60L
                + timerSecondsPicker.getValue();
        setTimerDuration(totalSeconds * 1000L);
    }

    private void setTimerDuration(long durationMillis) {
        if (timerRunning) return;
        timerDurationMillis = durationMillis;
        timerRemainingMillis = durationMillis;
        refreshTimerUi();
    }

    private long currentTimerRemaining() {
        if (!timerRunning) return timerRemainingMillis;
        return Math.max(0L, timerEndElapsed - SystemClock.elapsedRealtime());
    }

    private void startTimer() {
        long remaining = currentTimerRemaining();
        if (remaining <= 0) {
            remaining = timerDurationMillis;
        }
        if (remaining <= 0) return;
        timerRemainingMillis = remaining;
        timerEndElapsed = SystemClock.elapsedRealtime() + remaining;
        timerRunning = true;
        AlarmScheduler.scheduleTimer(this,
                System.currentTimeMillis() + remaining, timerDurationMillis);
        refreshTimerUi();
    }

    private void pauseTimer() {
        timerRemainingMillis = currentTimerRemaining();
        timerRunning = false;
        timerEndElapsed = 0L;
        AlarmScheduler.pauseTimer(this, timerRemainingMillis, timerDurationMillis);
        refreshTimerUi();
    }

    private void resetTimer() {
        timerRunning = false;
        timerEndElapsed = 0L;
        timerRemainingMillis = timerDurationMillis;
        AlarmScheduler.cancelTimer(this);
        refreshTimerUi();
    }

    private void handleTimerFinished() {
        timerRunning = false;
        timerEndElapsed = 0L;
        timerRemainingMillis = timerDurationMillis;
        // clearTimer() only clears prefs; it does not cancel the scheduled
        // PendingIntent, so the ringing notification still fires.
        AlarmScheduler.clearTimer(this);
    }

    private void syncTimerAfterResume() {
        if (timerRunning && currentTimerRemaining() <= 0) {
            handleTimerFinished();
        }
    }

    private void refreshTimerUi() {
        long remaining = currentTimerRemaining();
        long duration = timerDurationMillis;

        long totalSeconds = (remaining + 999) / 1000;
        int hours = (int) (totalSeconds / 3600);
        int minutes = (int) ((totalSeconds / 60) % 60);
        int seconds = (int) (totalSeconds % 60);
        updatingTimerPicker = true;
        try {
            if (timerHoursPicker.getValue() != hours) timerHoursPicker.setValue(hours);
            if (timerMinutesPicker.getValue() != minutes) timerMinutesPicker.setValue(minutes);
            if (timerSecondsPicker.getValue() != seconds) timerSecondsPicker.setValue(seconds);
        } finally {
            updatingTimerPicker = false;
        }

        boolean pausedMidway = !timerRunning && remaining > 0 && remaining < duration;

        boolean showClock = timerRunning || pausedMidway;
        timerWheelContainer.setVisibility(showClock ? View.GONE : View.VISIBLE);
        timerPresetsContainer.setVisibility(showClock ? View.GONE : View.VISIBLE);
        timerRunClock.setVisibility(showClock ? View.VISIBLE : View.GONE);
        timerRing.setProgress(duration > 0 ? remaining / (float) duration : 0f);
        timerRemainingText.setText(hours > 0
                ? String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
                : String.format(Locale.US, "%02d:%02d", minutes, seconds));

        timerStartPauseButton.setImageResource(timerRunning
                ? R.drawable.ic_pause_black : R.drawable.ic_play_black);
        timerStartPauseButton.setContentDescription(getString(timerRunning
                ? R.string.action_pause
                : pausedMidway ? R.string.action_resume : R.string.action_start));
        boolean startEnabled = timerRunning || duration > 0;
        timerStartPauseButton.setEnabled(startEnabled);
        timerStartPauseButton.setAlpha(startEnabled ? 1f : 0.4f);
        timerResetButton.setEnabled(timerRunning || remaining != duration);
        timerResetButton.setAlpha(timerResetButton.isEnabled() ? 1f : 0.4f);

        boolean soundOn = AlarmScheduler.isTimerSoundEnabled(this);
        timerSoundButton.setAlpha(soundOn ? 1f : 0.35f);
        timerSoundButton.setContentDescription(getString(
                soundOn ? R.string.timer_sound_on : R.string.timer_sound_off));

        for (View control : timerSetupControls) {
            control.setEnabled(!timerRunning);
            control.setAlpha(timerRunning ? 0.35f : 1f);
        }
    }

    private void initStopwatch() {
        lapAdapter = new ArrayAdapter<>(this, R.layout.lap_item, laps);
        lapList.setAdapter(lapAdapter);

        swStartPauseButton.setOnClickListener(v -> {
            if (swRunning) {
                swAccumulated = swElapsedNow();
                swRunning = false;
                swStartElapsed = 0L;
            } else {
                swStartElapsed = SystemClock.elapsedRealtime();
                swRunning = true;
            }
            refreshStopwatchUi();
        });

        swLapButton.setOnClickListener(v -> {
            if (!swRunning) return;
            long now = swElapsedNow();
            long delta = now - swLastLapElapsed;
            swLastLapElapsed = now;
            int lapNumber = laps.size() + 1;
            laps.add(0, getString(R.string.lap_format,
                    lapNumber, formatStopwatch(delta), formatStopwatch(now)));
            lapAdapter.notifyDataSetChanged();
            refreshStopwatchUi();
        });

        swResetButton.setOnClickListener(v -> {
            if (swRunning) return;
            swAccumulated = 0L;
            swLastLapElapsed = 0L;
            laps.clear();
            lapAdapter.notifyDataSetChanged();
            refreshStopwatchUi();
        });
    }

    private long swElapsedNow() {
        if (!swRunning) return swAccumulated;
        return swAccumulated + (SystemClock.elapsedRealtime() - swStartElapsed);
    }

    private void refreshStopwatchUi() {
        long elapsed = swElapsedNow();
        stopwatchText.setText(formatStopwatch(elapsed));
        swRing.setProgress(Math.max(0.012f, (elapsed % 60_000) / 60_000f));
        swStartPauseButton.setImageResource(swRunning
                ? R.drawable.ic_pause_black : R.drawable.ic_play_black);
        swStartPauseButton.setContentDescription(getString(swRunning
                ? R.string.action_pause
                : elapsed > 0 ? R.string.action_resume : R.string.action_start));
        swLapButton.setEnabled(swRunning);
        swLapButton.setAlpha(swRunning ? 1f : 0.4f);
        swResetButton.setEnabled(!swRunning && elapsed > 0);
        swResetButton.setAlpha(swResetButton.isEnabled() ? 1f : 0.4f);
        lapsLabel.setVisibility(laps.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private static String formatStopwatch(long millis) {
        long minutes = millis / 60_000;
        long seconds = (millis % 60_000) / 1_000;
        long centiseconds = (millis % 1_000) / 10;
        return String.format(Locale.US, "%02d:%02d.%02d", minutes, seconds, centiseconds);
    }
}
