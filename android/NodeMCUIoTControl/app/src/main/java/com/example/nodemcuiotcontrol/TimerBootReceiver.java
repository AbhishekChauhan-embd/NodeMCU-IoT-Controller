package com.example.nodemcuiotcontrol;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

public class TimerBootReceiver extends BroadcastReceiver {

    private static final String TAG = "TimerBootReceiver";

    @Override
    public void onReceive(Context context, Intent intent) {

        if (intent == null ||
                !Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            return;
        }

        Log.d(TAG, "Phone reboot detected. Checking saved timer.");

        if (!TimerScheduler.hasActiveTimer(context)) {
            Log.d(TAG, "No active timer found.");
            return;
        }

        String command =
                TimerScheduler.getScheduledCommand(context);

        long triggerTime =
                TimerScheduler.getTriggerTime(context);

        if (!"ON".equals(command) && !"OFF".equals(command)) {
            Log.e(TAG, "Invalid saved timer command.");
            TimerScheduler.cancelTimer(context);
            return;
        }

        if (triggerTime > System.currentTimeMillis()) {

            boolean scheduled = TimerScheduler.scheduleTimer(
                    context,
                    triggerTime,
                    command
            );

            Log.d(TAG, scheduled
                    ? "Timer restored successfully."
                    : "Timer restoration failed. Check exact alarm permission.");

        } else {

            // The scheduled time passed while the phone was off.
            Log.d(TAG, "Timer expired during reboot. Executing command.");

            Intent timerIntent = new Intent(
                    context,
                    TimerReceiver.class
            );

            timerIntent.putExtra(
                    TimerScheduler.EXTRA_COMMAND,
                    command
            );

            context.sendBroadcast(timerIntent);
        }
    }
}