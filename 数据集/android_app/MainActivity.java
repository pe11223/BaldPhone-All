package com.example.falldetection;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.telephony.SmsManager;
import android.util.Log;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import java.util.ArrayList;
import java.util.LinkedList;
import java.util.Queue;

/**
 * 跌倒检测主界面
 *
 * 功能:
 * 1. 实时采集加速度计和陀螺仪数据
 * 2. 滑动窗口提取特征
 * 3. TFLite 推理检测跌倒
 * 4. 跌倒报警 (震动+铃声+短信)
 */
public class MainActivity extends AppCompatActivity implements SensorEventListener {

    private static final String TAG = "FallDetection";
    private static final int SENSOR_PERMISSION_REQUEST = 100;
    private static final int SMS_PERMISSION_REQUEST = 101;
    private static final float FALL_THRESHOLD = 0.9f;  // 跌倒判断阈值
    private static final int WINDOW_SIZE = 800;  // 窗口大小 (800个采样点 ≈ 20秒@40Hz)
    private static final int FALL_CONFIRMATION_DELAY = 5000;  // 5秒内未取消则报警

    // UI 组件
    private TextView tvStatus;
    private TextView tvFallCount;
    private TextView tvSensorInfo;
    private Button btnStart;
    private Button btnStop;
    private Button btnSettings;

    // 传感器管理
    private SensorManager sensorManager;
    private Sensor accelerometer;
    private Sensor gyroscope;

    // 数据缓存
    private LinkedList<float[]> accBuffer = new LinkedList<>();
    private LinkedList<float[]> gyrBuffer = new LinkedList<>();
    private long lastTimestamp = 0;
    private int sampleCount = 0;

    // 跌倒检测器
    private FallDetector fallDetector;
    private int fallCount = 0;
    private boolean isMonitoring = false;

    // 报警确认
    private Handler alarmHandler = new Handler(Looper.getMainLooper());
    private Runnable alarmRunnable;
    private boolean isAlarmPending = false;

    // 设置
    private String emergencyPhoneNumber = "13800138000";  // 紧急联系人号码
    private boolean enableSms = true;  // 是否启用短信报警
    private boolean enableVibration = true;  // 是否启用震动

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        // 初始化 UI
        initViews();

        // 初始化传感器
        sensorManager = (SensorManager) getSystemService(Context.SENSOR_SERVICE);
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        gyroscope = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE);

        // 检查传感器可用性
        if (accelerometer == null || gyroscope == null) {
            tvStatus.setText("设备缺少必要传感器!");
            btnStart.setEnabled(false);
            return;
        }

        // 加载模型
        try {
            fallDetector = new FallDetector(this);
            tvStatus.setText("就绪 - 点击开始监测");
            Log.d(TAG, "模型加载成功");
        } catch (Exception e) {
            tvStatus.setText("模型加载失败!");
            Log.e(TAG, "模型加载失败", e);
            btnStart.setEnabled(false);
        }

        // 请求权限
        requestPermissions();
    }

    private void initViews() {
        tvStatus = findViewById(R.id.tv_status);
        tvFallCount = findViewById(R.id.tv_fall_count);
        tvSensorInfo = findViewById(R.id.tv_sensor_info);
        btnStart = findViewById(R.id.btn_start);
        btnStop = findViewById(R.id.btn_stop);
        btnSettings = findViewById(R.id.btn_settings);

        btnStart.setOnClickListener(v -> startMonitoring());
        btnStop.setOnClickListener(v -> stopMonitoring());
        btnSettings.setOnClickListener(v -> showSettingsDialog());

        btnStop.setEnabled(false);
        updateFallCountDisplay();
    }

    private void requestPermissions() {
        ArrayList<String> permissions = new ArrayList<>();

        // Android 10+ 需要传感器权限
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            permissions.add(Manifest.permission.ACTIVITY_RECOGNITION);
        }

        // SMS 权限
        permissions.add(Manifest.permission.SEND_SMS);

        // 请求权限
        ActivityCompat.requestPermissions(this,
                permissions.toArray(new String[0]),
                SENSOR_PERMISSION_REQUEST);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == SENSOR_PERMISSION_REQUEST) {
            for (int i = 0; i < grantResults.length; i++) {
                if (grantResults[i] != PackageManager.PERMISSION_GRANTED) {
                    Toast.makeText(this, "权限被拒绝，部分功能不可用", Toast.LENGTH_LONG).show();
                }
            }
        }
    }

    /**
     * 开始监测
     */
    private void startMonitoring() {
        if (!isMonitoring) {
            // 注册传感器监听器
            int delay = SensorManager.SENSOR_DELAY_FASTEST;  // 最快采样率
            sensorManager.registerListener(this, accelerometer, delay);
            sensorManager.registerListener(this, gyroscope, delay);

            isMonitoring = true;
            accBuffer.clear();
            gyrBuffer.clear();
            sampleCount = 0;

            btnStart.setEnabled(false);
            btnStop.setEnabled(true);
            tvStatus.setText("监测中...");
            tvSensorInfo.setText("传感器: 已启动\n采样率: ~40Hz");

            Log.d(TAG, "开始监测");
        }
    }

    /**
     * 停止监测
     */
    private void stopMonitoring() {
        if (isMonitoring) {
            sensorManager.unregisterListener(this);
            isMonitoring = false;

            btnStart.setEnabled(true);
            btnStop.setEnabled(false);
            tvStatus.setText("已停止");
            tvSensorInfo.setText("传感器: 已停止");

            // 取消待处理的报警
            if (isAlarmPending) {
                alarmHandler.removeCallbacks(alarmRunnable);
                isAlarmPending = false;
            }

            Log.d(TAG, "停止监测");
        }
    }

    /**
     * 传感器数据回调
     */
    @Override
    public void onSensorChanged(SensorEvent event) {
        if (!isMonitoring) return;

        float[] values = event.values;
        long timestamp = event.timestamp;

        // 防止重复处理同一时间戳的数据
        if (timestamp == lastTimestamp) return;
        lastTimestamp = timestamp;

        // 保存数据到缓冲区
        if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            float[] data = {values[0], values[1], values[2]};
            accBuffer.add(data);
        } else if (event.sensor.getType() == Sensor.TYPE_GYROSCOPE) {
            float[] data = {values[0], values[1], values[2]};
            gyrBuffer.add(data);
        }

        // 当两个缓冲区都填满窗口时，进行检测
        if (accBuffer.size() >= WINDOW_SIZE && gyrBuffer.size() >= WINDOW_SIZE) {
            performFallDetection();

            // 滑动窗口：移除最旧的数据
            // 这里简单处理：清空缓冲区重新收集
            // 更好的做法是保留部分重叠数据
            accBuffer.clear();
            gyrBuffer.clear();
            sampleCount++;
        }

        // 更新传感器信息显示（每100个采样点更新一次）
        if (sampleCount % 100 == 0) {
            updateSensorInfo();
        }
    }

    /**
     * 执行跌倒检测
     */
    private void performFallDetection() {
        try {
            // 转换为数组格式
            float[][] accData = accBuffer.toArray(new float[0][0]);
            float[][] gyrData = gyrBuffer.toArray(new float[0][0]);

            // 推理
            boolean isFall = fallDetector.predictFall(accData, gyrData);

            if (isFall) {
                handleFallDetected();
            }

        } catch (Exception e) {
            Log.e(TAG, "跌倒检测失败", e);
        }
    }

    /**
     * 处理检测到跌倒
     */
    private void handleFallDetected() {
        Log.w(TAG, "检测到跌倒!");

        // 震动提醒
        if (enableVibration) {
            vibrate();
        }

        // 显示确认对话框
        showFallConfirmationDialog();

        // 设置自动报警延迟
        isAlarmPending = true;
        alarmRunnable = () -> {
            if (isAlarmPending) {
                triggerAlarm();
            }
        };
        alarmHandler.postDelayed(alarmRunnable, FALL_CONFIRMATION_DELAY);
    }

    /**
     * 显示跌倒确认对话框
     */
    private void showFallConfirmationDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("⚠️ 检测到跌倒!");
        builder.setMessage("系统检测到您可能发生跌倒。\n\n如果您没事，请点击\"误报\"取消。\n如未响应，将在5秒后自动报警。");

        builder.setPositiveButton("误报", (dialog, which) -> {
            cancelAlarm();
            Toast.makeText(this, "已取消报警", Toast.LENGTH_SHORT).show();
        });

        builder.setNegativeButton("确认跌倒", (dialog, which) -> {
            triggerAlarm();
        });

        builder.setCancelable(false);
        builder.show();
    }

    /**
     * 触发报警
     */
    private void triggerAlarm() {
        isAlarmPending = false;
        fallCount++;
        updateFallCountDisplay();

        // 播放警报声
        playAlarmSound();

        // 震动
        if (enableVibration) {
            vibratePattern();
        }

        // 发送短信
        if (enableSms && !emergencyPhoneNumber.isEmpty()) {
            sendEmergencySms();
        }

        // 显示报警界面
        showAlarmScreen();

        Log.w(TAG, "已触发报警");
    }

    /**
     * 取消报警
     */
    private void cancelAlarm() {
        isAlarmPending = false;
        if (alarmRunnable != null) {
            alarmHandler.removeCallbacks(alarmRunnable);
        }
    }

    /**
     * 播放警报声
     */
    private void playAlarmSound() {
        try {
            Uri alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            if (alarmUri == null) {
                alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION);
            }
            Ringtone ringtone = RingtoneManager.getRingtone(getApplicationContext(), alarmUri);
            ringtone.play();
        } catch (Exception e) {
            Log.e(TAG, "播放铃声失败", e);
        }
    }

    /**
     * 震动
     */
    private void vibrate() {
        Vibrator vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        if (vibrator != null && vibrator.hasVibrator()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                VibrationEffect effect = VibrationEffect.createOneShot(500, VibrationEffect.DEFAULT_AMPLITUDE);
                vibrator.vibrate(effect);
            } else {
                vibrator.vibrate(500);
            }
        }
    }

    /**
     * 震动模式（用于报警）
     */
    private void vibratePattern() {
        Vibrator vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        if (vibrator != null && vibrator.hasVibrator()) {
            long[] pattern = {0, 500, 200, 500, 200, 500, 200, 500};  // 震动-停止模式
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                VibrationEffect effect = VibrationEffect.createWaveform(pattern, -1);
                vibrator.vibrate(effect);
            } else {
                vibrator.vibrate(pattern, -1);
            }
        }
    }

    /**
     * 发送紧急短信
     */
    private void sendEmergencySms() {
        try {
            SmsManager smsManager = SmsManager.getDefault();
            String message = "【紧急求助】跌倒检测系统检测到用户可能发生跌倒，请及时联系确认!";
            smsManager.sendTextMessage(emergencyPhoneNumber, null, message, null, null);
            Toast.makeText(this, "已发送紧急短信", Toast.LENGTH_LONG).show();
            Log.d(TAG, "短信已发送至: " + emergencyPhoneNumber);
        } catch (Exception e) {
            Log.e(TAG, "短信发送失败", e);
            Toast.makeText(this, "短信发送失败: " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    /**
     * 显示报警界面
     */
    private void showAlarmScreen() {
        tvStatus.setText("⚠️ 跌倒报警!");
        Intent intent = new Intent(this, AlarmActivity.class);
        startActivity(intent);
    }

    /**
     * 显示设置对话框
     */
    private void showSettingsDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle("设置");

        // 这里可以用自定义布局，简化起见用简单对话框
        builder.setMessage("设置功能开发中...\n\n当前紧急联系人: " + emergencyPhoneNumber);
        builder.setPositiveButton("确定", null);
        builder.show();
    }

    private void updateFallCountDisplay() {
        tvFallCount.setText(String.valueOf(fallCount));
    }

    private void updateSensorInfo() {
        String info = String.format("传感器: 运行中\n采样数: %d\n缓冲区: %d / %d",
                sampleCount, accBuffer.size(), WINDOW_SIZE);
        tvSensorInfo.setText(info);
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
        // 不需要处理
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopMonitoring();
        if (fallDetector != null) {
            fallDetector.close();
        }
    }
}
