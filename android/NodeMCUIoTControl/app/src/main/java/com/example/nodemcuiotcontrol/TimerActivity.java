package com.example.nodemcuiotcontrol;

import android.app.AlarmManager;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioGroup;
import android.widget.Spinner;
import android.widget.TimePicker;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.work.Data;
import androidx.work.ExistingWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

import java.util.Calendar;

public class TimerActivity extends AppCompatActivity {

    private static final String IMMEDIATE_WORK_NAME =
            "builtin_led_timer_immediate_command";

    private RadioGroup radioScheduleMode;
    private RadioGroup radioDeviceState;

    private LinearLayout layoutDuration;
    private LinearLayout layoutTiming;

    private Spinner spinnerDuration;
    private EditText edtCustomDuration;

    private TimePicker timePicker;

    private Button btnStartTimer;
    private Button btnCancelTimer;

    private final String[] durations = {
            "30 seconds",
            "1 minute",
            "2 minutes",
            "5 minutes",
            "Custom"
    };

    private final int[] durationValues = {
            30, 60, 120, 300
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_timer);

        initializeViews();
        setupDurationSpinner();
        setupModeSelection();
        setupListeners();
    }

    private void initializeViews() {

        radioScheduleMode = findViewById(R.id.radioScheduleMode);
        radioDeviceState = findViewById(R.id.radioDeviceState);

        layoutDuration = findViewById(R.id.layoutDuration);
        layoutTiming = findViewById(R.id.layoutTiming);

        spinnerDuration = findViewById(R.id.spinnerDuration);
        edtCustomDuration = findViewById(R.id.edtCustomDuration);

        timePicker = findViewById(R.id.timePicker);

        btnStartTimer = findViewById(R.id.btnStartTimer);
        btnCancelTimer = findViewById(R.id.btnCancelTimer);

        timePicker.setIs24HourView(false);
    }

    private void setupDurationSpinner() {

        ArrayAdapter<String> adapter = new ArrayAdapter<>(
                this,
                android.R.layout.simple_spinner_item,
                durations
        );

        adapter.setDropDownViewResource(
                android.R.layout.simple_spinner_dropdown_item
        );

        spinnerDuration.setAdapter(adapter);

        spinnerDuration.setOnItemSelectedListener(
                new AdapterView.OnItemSelectedListener() {

                    @Override
                    public void onItemSelected(
                            AdapterView<?> parent,
                            View view,
                            int position,
                            long id) {

                        if (position == durations.length - 1) {
                            edtCustomDuration.setVisibility(View.VISIBLE);
                        } else {
                            edtCustomDuration.setVisibility(View.GONE);
                        }
                    }

                    @Override
                    public void onNothingSelected(AdapterView<?> parent) {
                    }
                }
        );
    }

    private void setupModeSelection() {

        radioScheduleMode.setOnCheckedChangeListener((group, checkedId) -> {

            if (checkedId == R.id.radioDurationMode) {

                layoutDuration.setVisibility(View.VISIBLE);
                layoutTiming.setVisibility(View.GONE);

                btnStartTimer.setText("Start Duration");

            } else if (checkedId == R.id.radioTimingMode) {

                layoutDuration.setVisibility(View.GONE);
                layoutTiming.setVisibility(View.VISIBLE);

                btnStartTimer.setText("Set Schedule");
            }
        });
    }

    private void setupListeners() {

        btnCancelTimer.setOnClickListener(v -> {

            TimerScheduler.cancelTimer(this);

            Toast.makeText(
                    this,
                    "Timer cancelled",
                    Toast.LENGTH_SHORT
            ).show();

            finish();
        });

        btnStartTimer.setOnClickListener(v -> validateSchedule());
    }

    private void validateSchedule() {

        int selectedState = radioDeviceState.getCheckedRadioButtonId();

        if (selectedState == -1) {
            Toast.makeText(
                    this,
                    "Please select device state",
                    Toast.LENGTH_SHORT
            ).show();
            return;
        }

        String deviceState =
                selectedState == R.id.radioDeviceOn ? "ON" : "OFF";

        int selectedMode = radioScheduleMode.getCheckedRadioButtonId();

        if (selectedMode == R.id.radioDurationMode) {

            validateDuration(deviceState);

        } else if (selectedMode == R.id.radioTimingMode) {

            validateTiming(deviceState);

        } else {

            Toast.makeText(
                    this,
                    "Please select timer mode",
                    Toast.LENGTH_SHORT
            ).show();
        }
    }

    private void validateDuration(String deviceState) {

        int selectedPosition = spinnerDuration.getSelectedItemPosition();

        int durationMinutes;

        if (selectedPosition == durations.length - 1) {

            String customValue =
                    edtCustomDuration.getText().toString().trim();

            if (customValue.isEmpty()) {
                edtCustomDuration.setError("Enter duration");
                return;
            }

            try {
                durationMinutes = Integer.parseInt(customValue);
            } catch (NumberFormatException e) {
                edtCustomDuration.setError("Invalid duration");
                return;
            }

            if (durationMinutes <= 0) {
                edtCustomDuration.setError(
                        "Duration must be greater than zero"
                );
                return;
            }

        } else {

            durationMinutes = durationValues[selectedPosition];
        }

        long durationMillis =
                durationMinutes * 1000L;

        long triggerTime =
                System.currentTimeMillis() + durationMillis;

        String oppositeState =
                "ON".equals(deviceState) ? "OFF" : "ON";

        if (!checkExactAlarmPermission()) {
            return;
        }

        // First schedule the opposite state.
        boolean scheduled = TimerScheduler.scheduleTimer(
                this,
                triggerTime,
                oppositeState
        );

        if (!scheduled) {
            Toast.makeText(
                    this,
                    "Unable to schedule timer. Check exact alarm permission.",
                    Toast.LENGTH_LONG
            ).show();
            return;
        }

        // Then execute the selected state immediately.
        enqueueImmediateCommand(deviceState);

        Toast.makeText(
                this,
                deviceState + " now. " + oppositeState
                        + " after " + durationMinutes + " seconds.",
                Toast.LENGTH_LONG
        ).show();

        finish();
    }

    private void validateTiming(String deviceState) {

        int hour = timePicker.getHour();
        int minute = timePicker.getMinute();

        Calendar calendar = Calendar.getInstance();

        calendar.set(Calendar.HOUR_OF_DAY, hour);
        calendar.set(Calendar.MINUTE, minute);
        calendar.set(Calendar.SECOND, 0);
        calendar.set(Calendar.MILLISECOND, 0);

        // If selected time has already passed, schedule for tomorrow.
        if (calendar.getTimeInMillis() <= System.currentTimeMillis()) {
            calendar.add(Calendar.DAY_OF_YEAR, 1);
        }

        long triggerTime = calendar.getTimeInMillis();

        if (!checkExactAlarmPermission()) {
            return;
        }

        boolean scheduled = TimerScheduler.scheduleTimer(
                this,
                triggerTime,
                deviceState
        );

        if (!scheduled) {
            Toast.makeText(
                    this,
                    "Unable to schedule timer. Check exact alarm permission.",
                    Toast.LENGTH_LONG
            ).show();
            return;
        }

        Toast.makeText(
                this,
                deviceState + " scheduled successfully.",
                Toast.LENGTH_LONG
        ).show();

        finish();
    }

    private boolean checkExactAlarmPermission() {

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {

            AlarmManager alarmManager =
                    (AlarmManager) getSystemService(ALARM_SERVICE);

            if (alarmManager != null &&
                    !alarmManager.canScheduleExactAlarms()) {

                Toast.makeText(
                        this,
                        "Please allow exact alarms and try again.",
                        Toast.LENGTH_LONG
                ).show();

                Intent intent = new Intent(
                        Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        Uri.parse("package:" + getPackageName())
                );

                startActivity(intent);

                return false;
            }
        }

        return true;
    }

    private void enqueueImmediateCommand(String command) {

        Data inputData = new Data.Builder()
                .putString(
                        TimerCommandWorker.KEY_COMMAND,
                        command
                )
                .build();

        OneTimeWorkRequest workRequest =
                new OneTimeWorkRequest.Builder(
                        TimerCommandWorker.class
                )
                        .setInputData(inputData)
                        .build();

        WorkManager.getInstance(this)
                .enqueueUniqueWork(
                        IMMEDIATE_WORK_NAME,
                        ExistingWorkPolicy.REPLACE,
                        workRequest
                );
    }
}