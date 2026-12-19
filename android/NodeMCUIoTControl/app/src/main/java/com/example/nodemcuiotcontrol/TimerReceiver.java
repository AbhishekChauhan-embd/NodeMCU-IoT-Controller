package com.example.nodemcuiotcontrol;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import androidx.work.Data;
import androidx.work.ExistingWorkPolicy;
import androidx.work.OneTimeWorkRequest;
import androidx.work.WorkManager;

public class TimerReceiver extends BroadcastReceiver {

    private static final String TAG = "TimerReceiver";

    private static final String TIMER_WORK_NAME =
            "builtin_led_timer_command";

    @Override
    public void onReceive(Context context, Intent intent) {

        Log.d(TAG, "Timer alarm received!");

        if (intent == null) {
            Log.e(TAG, "Received null intent");
            return;
        }

        String command = intent.getStringExtra(
                TimerScheduler.EXTRA_COMMAND
        );

        if (!"ON".equals(command) && !"OFF".equals(command)) {
            Log.e(TAG, "Invalid timer command: " + command);
            return;
        }

        Log.d(TAG, "Timer command: " + command);

        // The scheduled alarm has now been triggered.
        TimerScheduler.clearSavedTimer(context);

        // Pass the command to WorkManager.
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

        // Execute the timer command in the background.
        WorkManager.getInstance(context)
                .enqueueUniqueWork(
                        TIMER_WORK_NAME,
                        ExistingWorkPolicy.REPLACE,
                        workRequest
                );

        Log.d(TAG, "Timer command submitted to WorkManager");
    }
}