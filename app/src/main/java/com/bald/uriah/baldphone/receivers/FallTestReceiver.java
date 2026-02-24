/*
 * Copyright 2025 BaldPhone Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bald.uriah.baldphone.receivers;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.util.Log;

import com.bald.uriah.baldphone.services.FallDetectionService;

/**
 * Receiver for testing fall detection via ADB.
 *
 * Usage:
 *   adb shell am broadcast -n com.bald.uriah.baldphone/.receivers.FallTestReceiver -a ACTION
 *
 * Actions:
 *   TEST_FALL  - Trigger test fall alert
 *   TEST_ML    - Test ML model with current sensor data
 *   STATUS     - Log service status
 *   CANCEL     - Cancel fall alert
 */
public class FallTestReceiver extends BroadcastReceiver {
    private static final String TAG = "FallTestReceiver";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) return;

        String action = intent.getAction();
        Log.d(TAG, "Received action: " + action);

        if (action == null) return;

        Intent serviceIntent;
        switch (action) {
            case "TEST_FALL":
                serviceIntent = FallDetectionService.getTestFallIntent(context);
                startServiceCompat(context, serviceIntent);
                break;

            case "TEST_ML":
                serviceIntent = FallDetectionService.getTestMLIntent(context);
                startServiceCompat(context, serviceIntent);
                break;

            case "STATUS":
                serviceIntent = FallDetectionService.getStatusIntent(context);
                startServiceCompat(context, serviceIntent);
                break;

            case "CANCEL":
                serviceIntent = FallDetectionService.getCancelIntent(context);
                startServiceCompat(context, serviceIntent);
                break;

            default:
                Log.w(TAG, "Unknown action: " + action);
        }
    }

    private void startServiceCompat(Context context, Intent intent) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            context.startForegroundService(intent);
        } else {
            context.startService(intent);
        }
    }
}
