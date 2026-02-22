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

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.content.pm.ServiceInfo;
import android.os.Build;
import android.os.CountDownTimer;
import android.os.IBinder;
import android.telephony.SmsManager;
import android.util.Log;

import androidx.annotation.Nullable;
import androidx.core.app.NotificationCompat;

import com.bald.uriah.baldphone.R;
import com.bald.uriah.baldphone.activities.SOSActivity;
import com.bald.uriah.baldphone.databases.contacts.MiniContact;
import com.bald.uriah.baldphone.utils.AMapLocationHelper;
import com.bald.uriah.baldphone.utils.FallFeatureExtractor;
import com.bald.uriah.baldphone.utils.MLFallDetector;
import com.bald.uriah.baldphone.utils.SmsHelper;

import java.util.List;
import java.util.concurrent.ConcurrentLinkedQueue;

/**
 * Service that detects falls using ML model and triggers emergency response.
 * Uses:
 * - TensorFlow Lite ML model for accurate fall detection
 * - AMap (Gaode Maps) for location services optimized for Chinese environment
 * - Accelerometer and Gyroscope sensors for motion data collection
 */
public class FallDetectionService extends Service implements SensorEventListener {
    private static final String TAG = "FallDetectionService";
    private static final String CHANNEL_ID = "fall_detection_channel";
    private static final int NOTIFICATION_ID = 1001;

    // ML Model parameters
    private static final int SAMPLE_RATE_HZ = 40;  // 40Hz sampling rate
    private static final int WINDOW_SIZE_SECONDS = 20;  // 20 second window
    private static final int TOTAL_SAMPLES = SAMPLE_RATE_HZ * WINDOW_SIZE_SECONDS;  // 800 samples

    // Simple threshold detection (fallback)
    private static final float SIMPLE_FALL_THRESHOLD = 25.0f;
    private static final long FALL_DETECTION_WINDOW = 1000; // ms

    // Countdown
    private static final long COUNTDOWN_DURATION = 25000; // 25 seconds
    private static final long COUNTDOWN_INTERVAL = 1000; // 1 second

    // Test mode - set to true for testing without actual calls
    private static final boolean TEST_MODE = true;

    private SensorManager sensorManager;
    private Sensor accelerometer;
    private Sensor gyroscope;
    private AMapLocationHelper locationHelper;
    private MLFallDetector mlFallDetector;

    // Sensor data buffers (using ConcurrentLinkedQueue for thread safety)
    private ConcurrentLinkedQueue<float[]> accBuffer = new ConcurrentLinkedQueue<>();
    private ConcurrentLinkedQueue<float[]> gyrBuffer = new ConcurrentLinkedQueue<>();
    private long lastSampleTime = 0;
    private static final long SAMPLE_INTERVAL_MS = 1000 / SAMPLE_RATE_HZ; // ~25ms

    // Location data
    private double currentLatitude = 0;
    private double currentLongitude = 0;
    private String currentAddress = "";

    private CountDownTimer countDownTimer;
    private boolean isFallDetected = false;
    private long lastFallTime = 0;

    @Override
    public void onCreate() {
        super.onCreate();
        createNotificationChannel();
        // Android 14+ requires foreground service type
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, createNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH);
        } else {
            startForeground(NOTIFICATION_ID, createNotification());
        }

        // Initialize sensors
        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        if (sensorManager != null) {
            accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
            gyroscope = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE);
        }

        // Initialize ML fall detector
        mlFallDetector = new MLFallDetector(this);
        if (mlFallDetector.isInitialized()) {
            Log.d(TAG, "ML Fall Detector initialized successfully");
        } else {
            Log.w(TAG, "ML Fall Detector initialization failed, using simple threshold only");
        }

        // Initialize AMap location helper
        initLocationHelper();

        // Register sensor listeners
        registerSensorListeners();

        Log.d(TAG, "Fall detection service started with ML model");
    }

    private void registerSensorListeners() {
        if (sensorManager != null) {
            if (accelerometer != null) {
                sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_GAME);
                Log.d(TAG, "Accelerometer registered");
            }
            if (gyroscope != null) {
                sensorManager.registerListener(this, gyroscope, SensorManager.SENSOR_DELAY_GAME);
                Log.d(TAG, "Gyroscope registered");
            } else {
                Log.w(TAG, "No gyroscope available, using accelerometer only");
            }
        }
    }

    private void initLocationHelper() {
        locationHelper = new AMapLocationHelper(this);
        locationHelper.setLocationCallback(new AMapLocationHelper.LocationCallback() {
            @Override
            public void onLocationReceived(double latitude, double longitude, String address) {
                currentLatitude = latitude;
                currentLongitude = longitude;
                currentAddress = address;
                Log.d(TAG, "Location updated: " + address);
            }

            @Override
            public void onLocationFailed(int errorCode, String errorMessage) {
                Log.e(TAG, "Location failed: " + errorCode + " - " + errorMessage);
            }
        });
        locationHelper.startLocation();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            String action = intent.getAction();
            if ("CANCEL_FALL".equals(action)) {
                cancelFallAlert();
            } else if ("TEST_FALL".equals(action)) {
                // 测试模式: 模拟跌倒检测
                Log.d(TAG, "=== TEST MODE: Simulating fall detection ===");
                testFallDetection();
            } else if ("TEST_ML".equals(action)) {
                // 测试ML模型
                Log.d(TAG, "=== TEST MODE: Testing ML model ===");
                testMLModel();
            } else if ("STATUS".equals(action)) {
                // 输出状态信息
                logStatus();
            }
        }
        return START_STICKY;
    }

    /**
     * 测试跌倒检测 - 直接触发警报
     */
    private void testFallDetection() {
        Log.d(TAG, ">>> 触发测试跌倒警报 <<<");
        onPotentialFall();
    }

    /**
     * 测试ML模型 - 使用当前缓冲区数据
     */
    private void testMLModel() {
        if (!mlFallDetector.isInitialized()) {
            Log.e(TAG, "ML模型未初始化!");
            return;
        }

        Log.d(TAG, String.format("缓冲区状态: ACC=%d, GYR=%d", accBuffer.size(), gyrBuffer.size()));

        if (accBuffer.size() < 100) {
            Log.w(TAG, "数据不足,请等待几秒后再试");
            return;
        }

        // 使用当前数据进行分析
        analyzeWithMLModel();
    }

    /**
     * 输出当前状态
     */
    private void logStatus() {
        Log.d(TAG, "=== 跌倒检测服务状态 ===");
        Log.d(TAG, String.format("ML模型初始化: %s", mlFallDetector.isInitialized() ? "成功" : "失败"));
        Log.d(TAG, String.format("加速度计: %s", accelerometer != null ? "可用" : "不可用"));
        Log.d(TAG, String.format("陀螺仪: %s", gyroscope != null ? "可用" : "不可用"));
        Log.d(TAG, String.format("ACC缓冲区: %d/%d", accBuffer.size(), TOTAL_SAMPLES));
        Log.d(TAG, String.format("GYR缓冲区: %d/%d", gyrBuffer.size(), TOTAL_SAMPLES));
        Log.d(TAG, String.format("位置: %.6f, %.6f (%s)", currentLatitude, currentLongitude, currentAddress));
        Log.d(TAG, String.format("跌倒检测状态: %s", isFallDetected ? "已触发" : "监控中"));
        Log.d(TAG, "========================");
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        long currentTime = System.currentTimeMillis();

        // Rate limiting
        if (currentTime - lastSampleTime < SAMPLE_INTERVAL_MS) {
            return;
        }
        lastSampleTime = currentTime;

        if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            // Store accelerometer data
            float[] accValues = new float[]{event.values[0], event.values[1], event.values[2]};
            accBuffer.add(accValues);

            // Simple threshold check (quick detection)
            float magnitude = (float) Math.sqrt(
                    accValues[0] * accValues[0] +
                    accValues[1] * accValues[1] +
                    accValues[2] * accValues[2]);

            if (magnitude > SIMPLE_FALL_THRESHOLD) {
                if (currentTime - lastFallTime > FALL_DETECTION_WINDOW) {
                    lastFallTime = currentTime;
                    // Trigger ML analysis
                    analyzeWithMLModel();
                }
            }

        } else if (event.sensor.getType() == Sensor.TYPE_GYROSCOPE) {
            // Store gyroscope data
            float[] gyrValues = new float[]{event.values[0], event.values[1], event.values[2]};
            gyrBuffer.add(gyrValues);
        }

        // Keep buffer size limited
        while (accBuffer.size() > TOTAL_SAMPLES) {
            accBuffer.poll();
        }
        while (gyrBuffer.size() > TOTAL_SAMPLES) {
            gyrBuffer.poll();
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // Not used
    }

    /**
     * Analyze collected sensor data with ML model
     */
    private void analyzeWithMLModel() {
        if (!mlFallDetector.isInitialized()) {
            Log.w(TAG, "ML model not available, skipping analysis");
            return;
        }

        if (accBuffer.size() < TOTAL_SAMPLES / 2) {
            Log.d(TAG, "Not enough data for ML analysis: " + accBuffer.size() + " samples");
            return;
        }

        try {
            // Convert buffer to array
            float[][] accData = bufferToArray(accBuffer, TOTAL_SAMPLES);
            float[][] gyrData = bufferToArray(gyrBuffer, TOTAL_SAMPLES);

            // Run ML prediction
            MLFallDetector.FallPredictionResult result = mlFallDetector.predictFall(accData, gyrData);

            if (result.isFall) {
                Log.d(TAG, String.format("ML Model detected fall with %.1f%% confidence",
                        result.confidence * 100));
                onPotentialFall();
            } else {
                Log.d(TAG, String.format("ML Model: no fall (%.1f%% fall probability)",
                        result.confidence * 100));
            }
        } catch (Exception e) {
            Log.e(TAG, "Error during ML analysis: " + e.getMessage());
        }
    }

    /**
     * Convert buffer to fixed-size 2D array
     */
    private float[][] bufferToArray(ConcurrentLinkedQueue<float[]> buffer, int targetSize) {
        float[][] array = new float[targetSize][3];
        float[] lastValue = new float[]{0, 0, 0};

        int i = 0;
        for (float[] value : buffer) {
            if (i < targetSize) {
                array[i] = value.clone();
                lastValue = value;
                i++;
            }
        }

        // Fill remaining with last value if buffer is smaller than target
        while (i < targetSize) {
            array[i] = lastValue.clone();
            i++;
        }

        return array;
    }

    private void onPotentialFall() {
        if (isFallDetected) {
            return; // Already handling a fall
        }

        Log.d(TAG, "Potential fall detected!");
        isFallDetected = true;

        // Request immediate location update
        if (locationHelper != null) {
            locationHelper.requestSingleLocation();
        }

        // Show fall alert dialog
        showFallAlertDialog();

        // Start countdown timer
        startCountdown();
    }

    private void showFallAlertDialog() {
        Intent dialogIntent = new Intent(this, FallAlertDialogActivity.class);
        dialogIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        dialogIntent.addFlags(Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS);
        startActivity(dialogIntent);
    }

    private void startCountdown() {
        countDownTimer = new CountDownTimer(COUNTDOWN_DURATION, COUNTDOWN_INTERVAL) {
            @Override
            public void onTick(long millisUntilFinished) {
                Log.d(TAG, "Countdown: " + millisUntilFinished / 1000 + " seconds remaining");
            }

            @Override
            public void onFinish() {
                Log.d(TAG, "Countdown finished - triggering emergency response");
                triggerEmergencyResponse();
            }
        };
        countDownTimer.start();
    }

    public void cancelFallAlert() {
        if (countDownTimer != null) {
            countDownTimer.cancel();
            countDownTimer = null;
        }
        isFallDetected = false;
        Log.d(TAG, "Fall alert cancelled by user");
    }

    private void triggerEmergencyResponse() {
        // Send SMS to emergency contacts
        sendEmergencySMS();

        // In non-test mode, call emergency services
        if (!TEST_MODE) {
            callEmergencyServices();
        }

        isFallDetected = false;
    }

    private void sendEmergencySMS() {
        String locationInfo = getLocationString();
        String message = getString(R.string.fall_emergency_message, locationInfo);

        Log.i(TAG, ">>> 发送跌倒紧急短信");
        Log.i(TAG, ">>> 位置: " + locationInfo);

        SmsHelper.SmsResult result = SmsHelper.sendToEmergencyContacts(this, message);

        Log.i(TAG, ">>> 短信发送完成: 成功=" + result.successCount + ", 失败=" + result.failCount);
    }

    private String getLocationString() {
        if (currentLatitude != 0 && currentLongitude != 0) {
            if (currentAddress != null && !currentAddress.isEmpty()) {
                return String.format("%s (%.6f, %.6f)", currentAddress, currentLatitude, currentLongitude);
            }
            return String.format("经度: %.6f, 纬度: %.6f", currentLongitude, currentLatitude);
        }
        return getString(R.string.location_unknown);
    }

    private void callEmergencyServices() {
        Intent intent = new Intent(Intent.ACTION_CALL);
        intent.setData(android.net.Uri.parse("tel:120"));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(intent);
        } catch (Exception e) {
            Log.e(TAG, "Failed to call emergency services", e);
        }
    }

    @Nullable
    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
        }
        if (locationHelper != null) {
            locationHelper.destroy();
        }
        if (mlFallDetector != null) {
            mlFallDetector.close();
        }
        if (countDownTimer != null) {
            countDownTimer.cancel();
        }
        Log.d(TAG, "Fall detection service stopped");
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.fall_detection),
                    NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription(getString(R.string.fall_detection_notification_desc));
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    private Notification createNotification() {
        Intent intent = new Intent(this, FallDetectionService.class);
        PendingIntent pendingIntent = PendingIntent.getService(this, 0, intent,
                PendingIntent.FLAG_IMMUTABLE);

        return new NotificationCompat.Builder(this, CHANNEL_ID)
                .setContentTitle(getString(R.string.fall_detection_active))
                .setContentText(getString(R.string.fall_detection_monitoring))
                .setSmallIcon(R.drawable.emergency)
                .setContentIntent(pendingIntent)
                .setOngoing(true)
                .build();
    }

    public static Intent getStartIntent(Context context) {
        return new Intent(context, FallDetectionService.class);
    }

    public static Intent getCancelIntent(Context context) {
        Intent intent = new Intent(context, FallDetectionService.class);
        intent.setAction("CANCEL_FALL");
        return intent;
    }

    public static Intent getTestFallIntent(Context context) {
        Intent intent = new Intent(context, FallDetectionService.class);
        intent.setAction("TEST_FALL");
        return intent;
    }

    public static Intent getTestMLIntent(Context context) {
        Intent intent = new Intent(context, FallDetectionService.class);
        intent.setAction("TEST_ML");
        return intent;
    }

    public static Intent getStatusIntent(Context context) {
        Intent intent = new Intent(context, FallDetectionService.class);
        intent.setAction("STATUS");
        return intent;
    }
}
