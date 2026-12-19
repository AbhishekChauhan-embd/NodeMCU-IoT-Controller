package com.example.nodemcuiotcontrol;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.util.Log;

import androidx.work.WorkManager;

public class TimerScheduler {

    private static final String TAG = "TimerScheduler";

    public static final String EXTRA_COMMAND = "timer_command";

    public static final String TIMER_WORK_NAME =
            "builtin_led_timer_command";

    private static final String PREF_NAME = "timer_preferences";
    private static final String KEY_COMMAND = "scheduled_command";
    private static final String KEY_TRIGGER_TIME = "trigger_time";

    private static final int TIMER_REQUEST_CODE = 1001;

    private static PendingIntent getTimerPendingIntent(
            Context context,
            String command) {

        Intent intent = new Intent(context, TimerReceiver.class);

        if (command != null) {
            intent.putExtra(EXTRA_COMMAND, command);
        }

        return PendingIntent.getBroadcast(
                context,
                TIMER_REQUEST_CODE,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT |
                        PendingIntent.FLAG_IMMUTABLE
        );
    }

    public static boolean scheduleTimer(
            Context context,
            long triggerAtMillis,
            String command) {

        if (!"ON".equals(command) && !"OFF".equals(command)) {
            Log.e(TAG, "Invalid timer command");
            return false;
        }

        AlarmManager alarmManager =
                (AlarmManager) context.getSystemService(
                        Context.ALARM_SERVICE
                );

        if (alarmManager == null) {
            Log.e(TAG, "AlarmManager unavailable");
            return false;
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            if (!alarmManager.canScheduleExactAlarms()) {
                Log.e(TAG, "Exact alarm permission not granted");
                return false;
            }
        }

        if (triggerAtMillis <= System.currentTimeMillis()) {
            Log.e(TAG, "Trigger time must be in the future");
            return false;
        }

        PendingIntent pendingIntent =
                getTimerPendingIntent(context, command);

        try {

            alarmManager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    triggerAtMillis,
                    pendingIntent
            );

            // Save timer information.
            SharedPreferences preferences =
                    context.getSharedPreferences(
                            PREF_NAME,
                            Context.MODE_PRIVATE
                    );

            preferences.edit()
                    .putString(KEY_COMMAND, command)
                    .putLong(KEY_TRIGGER_TIME, triggerAtMillis)
                    .apply();

            // Cancel any older timer command still being processed.
            WorkManager.getInstance(context)
                    .cancelUniqueWork(TIMER_WORK_NAME);

            Log.d(TAG, "Timer scheduled: " + command);

            return true;

        } catch (SecurityException e) {

            Log.e(TAG, "Unable to schedule exact alarm", e);
            return false;
        }
    }

    public static void cancelTimer(Context context) {

        AlarmManager alarmManager =
                (AlarmManager) context.getSystemService(
                        Context.ALARM_SERVICE
                );

        PendingIntent pendingIntent =
                getTimerPendingIntent(context, null);

        if (alarmManager != null) {
            alarmManager.cancel(pendingIntent);
        }

        pendingIntent.cancel();

        // Cancel any pending or running timer command.
        WorkManager.getInstance(context)
                .cancelUniqueWork(TIMER_WORK_NAME);

        // Clear saved timer information.
        SharedPreferences preferences =
                context.getSharedPreferences(
                        PREF_NAME,
                        Context.MODE_PRIVATE
                );

        preferences.edit().clear().apply();

        Log.d(TAG, "Timer cancelled");
    }

    public static boolean hasActiveTimer(Context context) {

        SharedPreferences preferences =
                context.getSharedPreferences(
                        PREF_NAME,
                        Context.MODE_PRIVATE
                );

        return preferences.contains(KEY_COMMAND);
    }

    public static String getScheduledCommand(Context context) {

        SharedPreferences preferences =
                context.getSharedPreferences(
                        PREF_NAME,
                        Context.MODE_PRIVATE
                );

        return preferences.getString(KEY_COMMAND, null);
    }

    public static long getTriggerTime(Context context) {

        SharedPreferences preferences =
                context.getSharedPreferences(
                        PREF_NAME,
                        Context.MODE_PRIVATE
                );

        return preferences.getLong(KEY_TRIGGER_TIME, 0);
    }

    public static void clearSavedTimer(Context context) {

        SharedPreferences preferences =
                context.getSharedPreferences(
                        PREF_NAME,
                        Context.MODE_PRIVATE
                );

        preferences.edit().clear().apply();

        Log.d(TAG, "Saved timer information cleared");
    }
}