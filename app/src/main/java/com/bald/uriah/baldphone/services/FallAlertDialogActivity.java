/*
 * Copyright 2019 Uriah Shaul Mandel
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

package com.bald.uriah.baldphone.services;

import android.content.Intent;
import android.media.AudioManager;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.view.View;
import android.view.WindowManager;
import android.widget.TextView;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.bald.uriah.baldphone.R;
import com.bald.uriah.baldphone.views.BaldLinearLayoutButton;

/**
 * Dialog activity shown when a fall is detected.
 * User has 25 seconds to confirm they are okay.
 */
public class FallAlertDialogActivity extends AppCompatActivity {
    private static final long COUNTDOWN_DURATION = 25000;
    private static final long COUNTDOWN_INTERVAL = 1000;

    private TextView countdownText;
    private TextView messageText;
    private BaldLinearLayoutButton imOkayButton;
    private CountDownTimer countDownTimer;
    private Ringtone ringtone;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // Make sure this activity shows over lock screen
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON |
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD |
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED |
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);

        setContentView(R.layout.activity_fall_alert);

        countdownText = findViewById(R.id.countdown_text);
        messageText = findViewById(R.id.message_text);
        imOkayButton = findViewById(R.id.im_okay_button);

        imOkayButton.setOnClickListener(v -> onUserConfirmedOkay());

        startAlarm();
        startCountdown();
    }

    private void startAlarm() {
        try {
            Uri notification = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            if (notification == null) {
                notification = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            }
            ringtone = RingtoneManager.getRingtone(getApplicationContext(), notification);
            if (ringtone != null) {
                ringtone.setStreamType(AudioManager.STREAM_ALARM);
                ringtone.play();
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void stopAlarm() {
        if (ringtone != null && ringtone.isPlaying()) {
            ringtone.stop();
        }
    }

    private void startCountdown() {
        countDownTimer = new CountDownTimer(COUNTDOWN_DURATION, COUNTDOWN_INTERVAL) {
            @Override
            public void onTick(long millisUntilFinished) {
                int secondsRemaining = (int) (millisUntilFinished / 1000);
                countdownText.setText(String.valueOf(secondsRemaining));

                // Update message based on time remaining
                if (secondsRemaining <= 5) {
                    messageText.setText(R.string.fall_alert_urgent);
                    countdownText.setTextColor(0xFFFF0000); // Red color
                }
            }

            @Override
            public void onFinish() {
                // Time's up - emergency response will be triggered by the service
                finish();
            }
        };
        countDownTimer.start();
    }

    private void onUserConfirmedOkay() {
        stopAlarm();
        if (countDownTimer != null) {
            countDownTimer.cancel();
        }

        // Notify service to cancel the alert
        Intent cancelIntent = FallDetectionService.getCancelIntent(this);
        startService(cancelIntent);

        finish();
    }

    @Override
    public void onBackPressed() {
        // Disable back button during fall alert
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopAlarm();
        if (countDownTimer != null) {
            countDownTimer.cancel();
        }
    }
}
