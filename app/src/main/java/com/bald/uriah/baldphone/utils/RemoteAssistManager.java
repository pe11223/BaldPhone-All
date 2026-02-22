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

package com.bald.uriah.baldphone.utils;

import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Settings;
import android.util.Log;

import com.bald.uriah.baldphone.activities.SOSActivity;
import com.bald.uriah.baldphone.services.UnifiedRemoteAssistService;

/**
 * Manager class for Remote Assist (RustDesk) functionality.
 * Handles the complete flow from launching to sending credentials.
 */
public class RemoteAssistManager {
    private static final String TAG = "RemoteAssistManager";

    // RustDesk package name
    public static final String RUSTDESK_PACKAGE = "com.carriez.flutter_hbb";

    private final Context context;
    private RemoteAssistCallback callback;

    public interface RemoteAssistCallback {
        void onFlowStarted();
        void onStateChanged(String state);
        void onCredentialsReady(String id, String password);
        void onSmsSent(int successCount, int failCount);
        void onError(String message);
        void onComplete();
    }

    public RemoteAssistManager(Context context) {
        this.context = context.getApplicationContext();
    }

    public void setCallback(RemoteAssistCallback callback) {
        this.callback = callback;
    }

    /**
     * Check if RustDesk is installed
     */
    public boolean isRustDeskInstalled() {
        try {
            context.getPackageManager().getPackageInfo(RUSTDESK_PACKAGE, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        }
    }

    /**
     * Open RustDesk in app store
     */
    public void openRustDeskInAppStore() {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW,
                    Uri.parse("market://details?id=" + RUSTDESK_PACKAGE));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        } catch (android.content.ActivityNotFoundException e) {
            // Fallback to browser
            Intent intent = new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/apps/details?id=" + RUSTDESK_PACKAGE));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            context.startActivity(intent);
        }
    }

    /**
     * Check if our accessibility service is enabled
     */
    public boolean isAccessibilityServiceEnabled() {
        int accessibilityEnabled = 0;
        try {
            accessibilityEnabled = Settings.Secure.getInt(
                    context.getContentResolver(),
                    Settings.Secure.ACCESSIBILITY_ENABLED);
        } catch (Settings.SettingNotFoundException e) {
            Log.e(TAG, "Error finding accessibility setting", e);
        }

        if (accessibilityEnabled == 1) {
            String settingValue = Settings.Secure.getString(
                    context.getContentResolver(),
                    Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            if (settingValue != null) {
                String serviceName = context.getPackageName() + "/" +
                        UnifiedRemoteAssistService.class.getName();
                return settingValue.contains(serviceName);
            }
        }
        return false;
    }

    /**
     * Open accessibility settings
     */
    public void openAccessibilitySettings() {
        Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
    }

    /**
     * Start the remote assist flow
     */
    public void startRemoteAssist() {
        // Check if RustDesk is installed
        if (!isRustDeskInstalled()) {
            if (callback != null) {
                callback.onError("RustDesk 未安装，请先安装 RustDesk");
            }
            return;
        }

        // Check if our accessibility service is enabled
        if (!isAccessibilityServiceEnabled()) {
            if (callback != null) {
                callback.onError("请先启用远程协助无障碍服务");
            }
            openAccessibilitySettings();
            return;
        }

        // Get the accessibility service instance
        UnifiedRemoteAssistService service = UnifiedRemoteAssistService.getInstance();
        if (service == null) {
            if (callback != null) {
                callback.onError("无障碍服务未就绪，请稍后重试");
            }
            return;
        }

        // Log device type
        Log.i(TAG, "========================================");
        Log.i(TAG, ">>> 开始远程协助流程");
        Log.i(TAG, ">>> 设备类型: " + (UnifiedRemoteAssistService.isMiuiDevice() ? "MIUI" : "Standard Android"));
        Log.i(TAG, "========================================");

        if (callback != null) {
            callback.onFlowStarted();
            callback.onStateChanged("启动中...");
        }

        // Start monitoring first
        service.setMonitoringRustDesk(true);

        // Then launch RustDesk - the service will detect it and start automation
        launchRustDesk();

        // The service will automatically:
        // 1. Detect RustDesk launch
        // 2. Navigate to share screen tab
        // 3. Enable input control if needed
        // 4. Start service
        // 5. Capture ID/password
        // 6. Send SMS to emergency contacts
        //
        // Monitoring is done via logcat: tag "UnifiedRemoteAssist"
    }

    /**
     * Launch RustDesk app
     */
    private void launchRustDesk() {
        try {
            PackageManager pm = context.getPackageManager();
            Intent intent = pm.getLaunchIntentForPackage(RUSTDESK_PACKAGE);
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                context.startActivity(intent);
                Log.i(TAG, ">>> 启动 RustDesk");
            } else {
                if (callback != null) {
                    callback.onError("无法启动 RustDesk");
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to launch RustDesk", e);
            if (callback != null) {
                callback.onError("启动 RustDesk 失败: " + e.getMessage());
            }
        }
    }

    /**
     * Send RustDesk credentials to emergency contacts via SMS
     */
    public void sendCredentialsToEmergencyContacts(String id, String password) {
        String message = context.getString(com.bald.uriah.baldphone.R.string.remote_assist_sms_message,
                id, password);

        Log.i(TAG, "========================================");
        Log.i(TAG, ">>> 发送远程协助凭证短信");
        Log.i(TAG, ">>> ID: " + id);
        Log.i(TAG, ">>> 密码: " + password);
        Log.i(TAG, "========================================");

        SmsHelper.SmsResult result = SmsHelper.sendToEmergencyContacts(context, message);

        Log.i(TAG, "========================================");
        Log.i(TAG, ">>> 短信发送结果");
        Log.i(TAG, ">>> 成功: " + result.successCount);
        Log.i(TAG, ">>> 失败: " + result.failCount);
        if (!result.failedContacts.isEmpty()) {
            Log.i(TAG, ">>> 失败联系人: " + result.failedContacts.toString());
        }
        Log.i(TAG, "========================================");

        if (callback != null) {
            callback.onSmsSent(result.successCount, result.failCount);
        }
    }

    /**
     * Get state description for UI display
     */
    public static String getStateDescription(Context context, String step) {
        return step != null ? step : "未知状态";
    }
}
