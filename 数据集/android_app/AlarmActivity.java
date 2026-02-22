package com.example.falldetection;

import android.content.Context;
import android.media.Ringtone;
import android.media.RingtoneManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.widget.Button;
import android.widget.TextView;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

/**
 * 报警界面
 *
 * 当检测到跌倒且用户未在5秒内取消时，显示此界面
 */
public class AlarmActivity extends AppCompatActivity {

    private Ringtone ringtone;
    private Vibrator vibrator;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_alarm);

        // 设置状态栏颜色
        getWindow().setStatusBarColor(ContextCompat.getColor(this, android.R.color.holo_red_dark));

        TextView tvAlarmMessage = findViewById(R.id.tv_alarm_message);
        Button btnStopAlarm = findViewById(R.id.btn_stop_alarm);
        Button btnCallEmergency = findViewById(R.id.btn_call_emergency);

        tvAlarmMessage.setText("⚠️ 跌倒报警已触发!\n\n系统已检测到跌倒事件并自动报警。\n\n如已安全，请点击\"停止报警\"。");

        // 开始报警
        startAlarm();

        btnStopAlarm.setOnClickListener(v -> {
            stopAlarm();
            finish();
        });

        btnCallEmergency.setOnClickListener(v -> {
            // 可以添加拨打紧急电话的功能
            stopAlarm();
            finish();
        });
    }

    /**
     * 开始报警（铃声 + 震动）
     */
    private void startAlarm() {
        // 播放铃声
        try {
            Uri alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM);
            if (alarmUri == null) {
                alarmUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE);
            }
            ringtone = RingtoneManager.getRingtone(getApplicationContext(), alarmUri);
            ringtone.play();
        } catch (Exception e) {
            e.printStackTrace();
        }

        // 持续震动
        vibrator = (Vibrator) getSystemService(Context.VIBRATOR_SERVICE);
        if (vibrator != null && vibrator.hasVibrator()) {
            long[] pattern = {0, 500, 200, 500, 200, 500};  // 震动模式
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                VibrationEffect effect = VibrationEffect.createWaveform(pattern, 2);  // 重复2次
                vibrator.vibrate(effect);
            } else {
                vibrator.vibrate(pattern, 2);
            }
        }
    }

    /**
     * 停止报警
     */
    private void stopAlarm() {
        if (ringtone != null && ringtone.isPlaying()) {
            ringtone.stop();
        }
        if (vibrator != null) {
            vibrator.cancel();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        stopAlarm();
    }
}
