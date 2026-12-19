package com.example.nodemcuiotcontrol;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

public class TimerCommandWorker extends Worker {

    private static final String TAG = "TimerCommandWorker";

    public static final String KEY_COMMAND = "timer_command";

    private static final long CONNECTION_WAIT_SECONDS = 25;

    public TimerCommandWorker(
            @NonNull Context context,
            @NonNull WorkerParameters workerParams) {

        super(context, workerParams);
    }

    @NonNull
    @Override
    public Result doWork() {

        String command = getInputData().getString(KEY_COMMAND);

        if (!"ON".equals(command) && !"OFF".equals(command)) {

            Log.e(TAG, "Invalid timer command");

            return Result.failure();
        }

        Context context = getApplicationContext();

        // Retrieve saved MQTT password.
        String password = MqttCredentialStorage.getPassword(context);

        if (password == null || password.isEmpty()) {

            Log.e(TAG, "Saved MQTT password unavailable");

            return Result.failure();
        }

        // Access existing application-scoped MQTT manager.
        NodeMCUIoTApplication application =
                (NodeMCUIoTApplication) context;

        MqttManager mqttManager = application.getMqttManager();

        if (mqttManager == null) {

            Log.e(TAG, "MQTT manager unavailable");

            return Result.retry();
        }

        // Wait if MQTT connection is already in progress.
        long connectionDeadline = System.currentTimeMillis()
                + TimeUnit.SECONDS.toMillis(CONNECTION_WAIT_SECONDS);

        while (mqttManager.isConnectionInProgress()
                && System.currentTimeMillis() < connectionDeadline) {

            if (isStopped()) {
                return Result.retry();
            }

            try {
                Thread.sleep(250);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return Result.retry();
            }
        }

        if (isStopped()) {
            return Result.retry();
        }

        // If manually disconnected, do not override the user's choice.
        if (mqttManager.isManuallyDisconnected()) {

            Log.e(TAG, "MQTT was manually disconnected");

            return Result.failure();
        }

// Connect if necessary and publish the timer command.
        CountDownLatch completionLatch = new CountDownLatch(1);

        AtomicBoolean publishSuccessful = new AtomicBoolean(false);
        AtomicBoolean publishFailed = new AtomicBoolean(false);

        mqttManager.connectAndPublishLedCommand(
                command,
                password,
                new MqttManager.TimerPublishCallback() {

                    @Override
                    public void onSuccess() {
                        publishSuccessful.set(true);
                        completionLatch.countDown();
                    }

                    @Override
                    public void onFailure(String error) {
                        Log.e(TAG, "Timer MQTT operation failed: " + error);
                        publishFailed.set(true);
                        completionLatch.countDown();
                    }
                }
        );

        try {

            boolean completed = completionLatch.await(
                    45,
                    TimeUnit.SECONDS
            );

            if (!completed) {
                Log.e(TAG, "Timer MQTT operation timed out");
                return Result.retry();
            }

        } catch (InterruptedException e) {

            Thread.currentThread().interrupt();
            return Result.retry();
        }

        if (publishSuccessful.get()) {
            Log.d(TAG, "Timer command completed: " + command);
            return Result.success();
        }

        return publishFailed.get() ? Result.retry() : Result.retry();
    }
}