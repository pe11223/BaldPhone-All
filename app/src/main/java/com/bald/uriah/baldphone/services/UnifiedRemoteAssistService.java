package com.bald.uriah.baldphone.services;

import android.accessibilityservice.AccessibilityService;
import android.os.Build;
import android.text.TextUtils;
import android.util.Log;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import androidx.annotation.RequiresApi;
import java.util.List;
import com.bald.uriah.baldphone.activities.SOSActivity;
import com.bald.uriah.baldphone.databases.contacts.Contact;
import com.bald.uriah.baldphone.databases.contacts.MiniContact;
import android.telephony.SmsManager;
import android.widget.Toast;
import android.os.Handler;
import android.os.Bundle;
import android.os.Looper;
import androidx.core.content.ContextCompat;
import android.content.pm.PackageManager;
import android.Manifest;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Unified Remote Assist Accessibility Service
 *
 * This service handles RustDesk remote assistance automation for all device types:
 * - MIUI devices (Xiaomi)
 * - Standard Android devices (Pixel, etc.)
 *
 * The service automatically detects the device type and uses the appropriate handling logic.
 *
 * Logcat tag: "UnifiedRemoteAssist"
 */
public class UnifiedRemoteAssistService extends AccessibilityService {
    private static final String TAG = "UnifiedRemoteAssist";
    private static final String RUSTDESK_PKG = "com.carriez.flutter_hbb";
    private static final String RUSTDESK_PKG_ALT = "com.rustdesk.rustdesk";

    // Device type detection
    private static Boolean isMiuiDevice = null;

    /**
     * Check if the device is running MIUI
     */
    public static boolean isMiuiDevice() {
        if (isMiuiDevice != null) {
            return isMiuiDevice;
        }
        String miuiVersion = getSystemProperty("ro.miui.ui.version.name");
        isMiuiDevice = !TextUtils.isEmpty(miuiVersion);
        if (!isMiuiDevice) {
            String manufacturer = Build.MANUFACTURER.toLowerCase();
            isMiuiDevice = manufacturer.contains("xiaomi") || manufacturer.contains("redmi");
        }
        return isMiuiDevice;
    }

    private static String getSystemProperty(String key) {
        try {
            Class<?> clazz = Class.forName("android.os.SystemProperties");
            java.lang.reflect.Method method = clazz.getMethod("get", String.class);
            return (String) method.invoke(null, key);
        } catch (Exception e) {
            return "";
        }
    }
    
    private static UnifiedRemoteAssistService instance;
    private long monitoringStartTime = 0;
    private static final long MONITORING_TIMEOUT = 300 * 1000; // 5分钟，MIUI投屏启动后主线程可能长时间冻结
    
    private long stateEntryTime = 0;
    private boolean smsSent = false;
    private long lastScanTime = 0;
    private static final long SCAN_THROTTLE_MS = 5000; 

    public enum Step {
        IDLE, 
        // RustDesk steps
        RUSTDESK_OPENED, NAVIGATING_TO_SHARE_TAB, CHECKING_INPUT_CONTROL,
        LAUNCHING_SETTINGS, SETTINGS_MAIN_PAGE, SETTINGS_DOWNLOADED_APPS,
        SETTINGS_SERVICE_DETAIL, WAITING_FOR_WARNING, HANDLING_WARNING,
        RETURNING_TO_APP, STARTING_SERVICE, WAITING_FOR_INTERNAL_CONFIRM,
        WAITING_FOR_SYSTEM_PROJECTION, FINISHED,
        // WeChat steps
        WECHAT_OPENED, WECHAT_CLICK_CONTACTS, WECHAT_SEARCHING, WECHAT_CLICK_RESULT, 
        WECHAT_CHAT_OPENED, WECHAT_CLICK_PLUS, WECHAT_CLICK_VIDEO_CALL, WECHAT_CONFIRM_VIDEO
    }

    private Step currentStep = Step.IDLE;
    private long lastSystemClickTime = 0;
    private static final long SYSTEM_CLICK_THROTTLE = 2500;
    private Handler projectionHandler;
    private ScheduledExecutorService serviceCheckExecutor;
    private ScheduledFuture<?> serviceCheckTask;
    private boolean entireScreenModeSelected = false;
    private int dropdownRetryCount = 0;
    private int startButtonRetryCount = 0;
    private int confirmationRetryCount = 0;
    private static final int MAX_DROPDOWN_RETRIES = 6;
    private static final int MAX_START_RETRIES = 4;
    private static final int MAX_CONFIRMATION_RETRIES = 3;
    private int serviceCheckRetryCount = 0;
    private static final int MAX_SERVICE_CHECK_RETRIES = 15;
    private int backPressCount = 0; // 返回次数计数器
    private static final int MAX_BACK_PRESSES = 3; // 最多返回3次
    private String lastDialogContent = "";
    private long lastDialogLogTime = 0; // 上次输出对话框日志的时间
    private long lastServiceCheckScanTime = 0; // checkForServiceStarted 独立节流计时
    
    // WeChat integration
    private static String targetWeChatName = null;
    public static void setTargetWeChatName(String name) { targetWeChatName = name; }

    public static UnifiedRemoteAssistService getInstance() { return instance; } 
    
    public void setMonitoringRustDesk(boolean monitoring) {
        this.monitoringStartTime = monitoring ? System.currentTimeMillis() : 0;
        Log.i(TAG, "Monitoring RustDesk enabled: " + monitoring);
        if (monitoring) {
            transitionTo(Step.IDLE, "Starting automation...");
            this.lastLog = ""; this.capturedId = ""; this.capturedPw = ""; this.smsSent = false;
            this.lastScanTime = 0; this.lastSystemClickTime = 0; this.entireScreenModeSelected = false; this.lastServiceCheckScanTime = 0;
            this.dropdownRetryCount = 0; this.startButtonRetryCount = 0; this.confirmationRetryCount = 0;
            this.serviceCheckRetryCount = 0; this.backPressCount = 0; this.lastDialogContent = "";
            cancelServiceCheckTimer();
            if (projectionHandler != null) projectionHandler.removeCallbacksAndMessages(null);
        }
    }

    private boolean isMonitoringActive() { return monitoringStartTime > 0 && (System.currentTimeMillis() - monitoringStartTime) < MONITORING_TIMEOUT; }

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        instance = this; projectionHandler = new Handler(Looper.getMainLooper());
        // 编程式确保 FLAG_RETRIEVE_INTERACTIVE_WINDOWS，使 getWindows() 能返回所有窗口（包括被系统对话框覆盖的 RustDesk 窗口）
        try {
            android.accessibilityservice.AccessibilityServiceInfo info = getServiceInfo();
            if (info != null) {
                info.flags |= android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
                setServiceInfo(info);
                Log.i(TAG, "FLAG_RETRIEVE_INTERACTIVE_WINDOWS 已设置");
            }
        } catch (Exception e) {
            Log.w(TAG, "设置 FLAG_RETRIEVE_INTERACTIVE_WINDOWS 失败", e);
        }
        Log.i(TAG, "UnifiedRemoteAssistService connected. Device type: " + (isMiuiDevice() ? "MIUI" : "Standard Android"));
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        try {
            if (!isMonitoringActive()) return; 
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root == null) return;
            
            String eventPkg = (event.getPackageName() != null) ? event.getPackageName().toString() : "";
            String rootPkg = (root.getPackageName() != null) ? root.getPackageName().toString() : eventPkg;
            
            // OPTIMIZATION: Only scan for system dialogs if we expect them or if we are in RustDesk
            boolean isSystemPkg = rootPkg.equals("com.android.systemui") || 
                                  rootPkg.equals("com.android.packageinstaller") || 
                                  rootPkg.contains("permission") ||
                                  rootPkg.equals("com.miui.securitycenter"); // MIUI often uses this for dialogs

            boolean isRustDeskApp = isRustDesk(rootPkg) || isRustDesk(eventPkg);

            boolean shouldCheckDialogs = isRustDeskApp || (isSystemPkg && isSystemDialogExpected());

            // 在 WAITING_FOR_SYSTEM_PROJECTION 状态时，始终检测服务是否启动
            if (currentStep == Step.WAITING_FOR_SYSTEM_PROJECTION) {
                checkForServiceStarted(root);
            }

            if (shouldCheckDialogs) {
                handleSystemDialogs(root);
            }

            // Log current step for debugging (throttled)
            if (System.currentTimeMillis() % 2000 < 50) {
                 Log.d(TAG, "Current Step: " + currentStep + ", RootPkg: " + rootPkg);
            }

            switch (currentStep) {
                case IDLE: case RUSTDESK_OPENED: case NAVIGATING_TO_SHARE_TAB: case CHECKING_INPUT_CONTROL:
                case STARTING_SERVICE: case WAITING_FOR_INTERNAL_CONFIRM: case WAITING_FOR_SYSTEM_PROJECTION:
                case FINISHED:
                    // RustDesk Logic
                    if (isRustDesk(rootPkg) || isRustDesk(eventPkg)) {
                        processRustDeskStates(root);
                        if (currentStep == Step.FINISHED || System.currentTimeMillis() - lastScanTime > SCAN_THROTTLE_MS) {
                            traverseAndLog(root); lastScanTime = System.currentTimeMillis();
                        }
                    } 
                    // WeChat Logic
                    else if ((rootPkg.equals("com.tencent.mm") || eventPkg.equals("com.tencent.mm")) && targetWeChatName != null) {
                        processWeChatStates(root);
                    }
                    break;
                case LAUNCHING_SETTINGS:
                    if (rootPkg.equals("com.android.settings") || rootPkg.equals("com.miui.securitycenter")) transitionTo(Step.SETTINGS_MAIN_PAGE, "当前为无障碍页面");
                    break;
                case SETTINGS_MAIN_PAGE: case SETTINGS_DOWNLOADED_APPS: case SETTINGS_SERVICE_DETAIL:
                case WAITING_FOR_WARNING: case HANDLING_WARNING:
                    if (rootPkg.equals("com.android.settings") || rootPkg.equals("com.miui.securitycenter")) processSettingsStates(root);
                    break;
                case RETURNING_TO_APP:
                    if (isRustDesk(rootPkg)) {
                        Log.i(TAG, ">>> 已回到 RustDesk");
                        transitionTo(Step.CHECKING_INPUT_CONTROL, "检查输入控制");
                        backPressCount = 0; // 重置计数器
                    } else {
                        // 检查返回次数
                        if (backPressCount >= MAX_BACK_PRESSES) {
                            // 返回次数过多，重新启动 RustDesk
                            Log.w(TAG, ">>> 返回次数过多，重新启动 RustDesk");
                            backPressCount = 0;
                            launchRustDeskApp();
                        } else {
                            Log.i(TAG, ">>> 按返回键 (" + (backPressCount + 1) + "/" + MAX_BACK_PRESSES + ")");
                            performGlobalAction(GLOBAL_ACTION_BACK);
                            backPressCount++;
                        }
                    }
                    break;
            }
        } catch (Exception e) { Log.e(TAG, "Error in onAccessibilityEvent", e); }
    }

    private boolean isSystemDialogExpected() {
        return currentStep == Step.CHECKING_INPUT_CONTROL ||
               currentStep == Step.STARTING_SERVICE ||
               currentStep == Step.WAITING_FOR_INTERNAL_CONFIRM ||
               currentStep == Step.WAITING_FOR_SYSTEM_PROJECTION ||
               currentStep == Step.HANDLING_WARNING;
    }

    private boolean isRustDesk(String pkg) { return pkg.equals(RUSTDESK_PKG) || pkg.equals(RUSTDESK_PKG_ALT); }

    private void processRustDeskStates(AccessibilityNodeInfo root) {
        if (currentStep != Step.FINISHED) {
            // 检测服务是否已启动：需要同时满足
            // 1. 有"停止服务"按钮
            // 2. 有 ID
            // 3. 有密码（不是"-"）
            boolean hasStopButton = !root.findAccessibilityNodeInfosByText("停止服务").isEmpty() ||
                                    !findNodesByTextRecursive(root, "停止服务").isEmpty() ||
                                    !root.findAccessibilityNodeInfosByText("Stop Service").isEmpty() ||
                                    !findNodesByTextRecursive(root, "Stop Service").isEmpty();

            // 检测密码是否有效（不是"-"）
            boolean hasValidPassword = false;
            List<AccessibilityNodeInfo> pwdNodes = root.findAccessibilityNodeInfosByText("一次性密码");
            if (pwdNodes.isEmpty()) pwdNodes = findNodesByTextRecursive(root, "一次性密码");
            if (pwdNodes.isEmpty()) pwdNodes = root.findAccessibilityNodeInfosByText("Password");

            // 检查密码是否已生成（不是"-"）
            if (!pwdNodes.isEmpty()) {
                // 收集屏幕内容来检查密码
                java.util.ArrayList<String> texts = new java.util.ArrayList<>();
                collectScreenContent(root, texts);
                String contentStr = texts.toString();

                // 密码不应该包含"-"或"正在接入"
                if (!contentStr.contains("正在接入") && !contentStr.contains("connecting")) {
                    // 检查是否有有效的密码格式（4-12位字母数字）
                    for (String text : texts) {
                        String clean = text.trim().replace(" ", "");
                        if (clean.length() >= 4 && clean.length() <= 12 && clean.matches("[a-zA-Z0-9]+")) {
                            hasValidPassword = true;
                            break;
                        }
                    }
                }
                for (AccessibilityNodeInfo n : pwdNodes) n.recycle();
            }

            boolean isStarted = hasStopButton && hasValidPassword;

            if (isStarted) {
                transitionTo(Step.FINISHED, "服务已启动");
                // 立即尝试捕获 ID/PW
                traverseAndLog(root);
                lastScanTime = System.currentTimeMillis();
                if (capturedId.isEmpty() || capturedPw.isEmpty()) {
                    tryCaptureIdPwFromAllWindows();
                }
                // 只有成功捕获 ID/PW 后才取消 executor
                if (!capturedId.isEmpty() && !capturedPw.isEmpty()) {
                    cancelServiceCheckTimer();
                    if (projectionHandler != null) projectionHandler.removeCallbacksAndMessages(null);
                    if (!smsSent) sendSmsToEmergencyContacts(capturedId, capturedPw);
                } else {
                    Log.w(TAG, ">>> 服务已启动但 ID/PW 未捕获，保持 executor 继续检测");
                }
                return;
            }
        }

        if (!capturedId.isEmpty() && !capturedPw.isEmpty() && currentStep != Step.FINISHED && currentStep != Step.WAITING_FOR_SYSTEM_PROJECTION) { transitionTo(Step.FINISHED, "抓取完成"); return; }
        if (currentStep == Step.IDLE) transitionTo(Step.RUSTDESK_OPENED, "打开RustDesk");
        
        if (currentStep == Step.RUSTDESK_OPENED) {
            if (!isScreenSharingTabActive(root)) {
                List<AccessibilityNodeInfo> tabNodes = findByContentDescription(root, "共享屏幕");
                for (AccessibilityNodeInfo node : tabNodes) if (performClick(node)) return; 
            } else transitionTo(Step.CHECKING_INPUT_CONTROL, "已进共享屏幕界面");
        }
        if (currentStep == Step.CHECKING_INPUT_CONTROL) {
            if (handleInternalWarning(root)) return;

            // 查找 "输入控制" Switch
            List<AccessibilityNodeInfo> inputControlNodes = findByContentDescription(root, "输入控制");
            for (AccessibilityNodeInfo node : inputControlNodes) {
                if (node.getClassName() != null && node.getClassName().toString().contains("Switch")) {
                    if (!node.isChecked()) {
                        // RustDesk Input 未启用，需要去设置页面开启
                        Log.i(TAG, ">>> RustDesk Input 未启用，跳转设置");
                        cancelServiceCheckTimer(); // 进入设置流程前取消定时器
                        transitionTo(Step.LAUNCHING_SETTINGS, "待开启无障碍");
                        launchAccessibilitySettings();
                        return;
                    } else {
                        // RustDesk Input 已启用，直接启动服务
                        Log.i(TAG, ">>> RustDesk Input 已启用，准备启动服务");
                        transitionTo(Step.STARTING_SERVICE, "输入控制已启用");
                        return;
                    }
                }
            }

            // 如果找不到输入控制开关，可能服务已经在运行或者界面不同
            // 检查是否已经有 "停止服务" 或 ID/密码
            boolean isServiceRunning = !root.findAccessibilityNodeInfosByText("停止服务").isEmpty() ||
                                       !root.findAccessibilityNodeInfosByText("Stop Service").isEmpty();
            if (isServiceRunning) {
                Log.i(TAG, ">>> 服务已在运行");
                transitionTo(Step.FINISHED, "服务已启动");
                return;
            }

            // 如果找不到输入控制，也检查启动服务按钮是否存在
            List<AccessibilityNodeInfo> startNodes = root.findAccessibilityNodeInfosByText("启动服务");
            if (!startNodes.isEmpty()) {
                Log.i(TAG, ">>> 找到启动服务按钮，直接启动");
                transitionTo(Step.STARTING_SERVICE, "准备启动服务");
                for (AccessibilityNodeInfo n : startNodes) n.recycle();
                return;
            }
        }
        if (currentStep == Step.STARTING_SERVICE) {
            // Check if confirmation dialog is already showing to avoid double clicking
            if (!root.findAccessibilityNodeInfosByText("确认").isEmpty() || !findNodesByTextRecursive(root, "确认").isEmpty() ||
                !root.findAccessibilityNodeInfosByText("Confirm").isEmpty() || !findNodesByTextRecursive(root, "Confirm").isEmpty()) {
                transitionTo(Step.WAITING_FOR_INTERNAL_CONFIRM, "检测到已存在弹窗，跳过点击");
                return;
            }

            List<AccessibilityNodeInfo> startNodes = root.findAccessibilityNodeInfosByText("启动服务");
            if (startNodes.isEmpty()) startNodes = findNodesByTextRecursive(root, "启动服务");
            if (startNodes.isEmpty()) startNodes = root.findAccessibilityNodeInfosByText("Start Service");
            if (startNodes.isEmpty()) startNodes = findNodesByTextRecursive(root, "Start Service");
            
            for (AccessibilityNodeInfo node : startNodes) if (performClick(node)) { 
                transitionTo(Step.WAITING_FOR_INTERNAL_CONFIRM, "等待内部确认"); 
                // Cleanup
                for(AccessibilityNodeInfo n : startNodes) n.recycle();
                return; 
            }
            for(AccessibilityNodeInfo n : startNodes) n.recycle();
        }
        if (currentStep == Step.WAITING_FOR_INTERNAL_CONFIRM) {
            List<AccessibilityNodeInfo> confirmNodes = root.findAccessibilityNodeInfosByText("确认");
            if (confirmNodes.isEmpty()) confirmNodes = findNodesByTextRecursive(root, "确认");
            if (confirmNodes.isEmpty()) confirmNodes = root.findAccessibilityNodeInfosByText("Confirm");
            if (confirmNodes.isEmpty()) confirmNodes = findNodesByTextRecursive(root, "Confirm");

            for (AccessibilityNodeInfo node : confirmNodes) if (performClick(node)) {
                Log.i(TAG, ">>> 点击RustDesk内部确认按钮，等待服务启动...");
                // 关键：点击确认后，RustDesk 服务会启动并显示 ID/PW
                // 但系统对话框会很快弹出并覆盖 RustDesk 窗口
                // 所以我们需要在这个短暂的时间窗口内尝试获取 ID/PW
                // 使用短延迟多次尝试，在系统对话框弹出前获取
                for (int attempt = 0; attempt < 15; attempt++) {
                    try { Thread.sleep(80); } catch (InterruptedException e) { break; }
                    // 直接从当前窗口获取，不依赖 getWindows()
                    AccessibilityNodeInfo freshRoot = getRootInActiveWindow();
                    if (freshRoot != null) {
                        String pkg = freshRoot.getPackageName() != null ? freshRoot.getPackageName().toString() : "";
                        if (isRustDesk(pkg)) {
                            java.util.ArrayList<String> texts = new java.util.ArrayList<>();
                            collectScreenContent(freshRoot, texts);
                            Log.d(TAG, ">>> [确认后] 尝试#" + (attempt+1) + " RustDesk内容: " + texts);
                            // 尝试解析 ID 和密码
                            for (int i = 0; i < texts.size(); i++) {
                                String line = texts.get(i);
                                if (capturedId.isEmpty()) {
                                    String id = extractId(line);
                                    if (!id.isEmpty()) capturedId = id;
                                }
                                if (capturedPw.isEmpty()) {
                                    String pw = extractPasswordFromText(line);
                                    if (!pw.isEmpty()) capturedPw = pw;
                                    else if (line.contains("密码") || line.contains("Password") || line.contains("一次性")) {
                                        for (int j = 1; j <= 5 && (i + j) < texts.size(); j++) {
                                            String pot = texts.get(i + j).trim();
                                            if (isValidPassword(pot) && !isUiText(pot)) {
                                                capturedPw = pot; break;
                                            }
                                        }
                                    }
                                }
                            }
                            if (!capturedId.isEmpty() && !capturedPw.isEmpty()) {
                                Log.i(TAG, ">>> 在系统对话框弹出前成功获取 ID=" + capturedId + ", PW=" + capturedPw);
                                freshRoot.recycle();
                                break;
                            }
                        }
                        freshRoot.recycle();
                    }
                }
                transitionTo(Step.WAITING_FOR_SYSTEM_PROJECTION, "等待系统权限");
                // Cleanup
                for(AccessibilityNodeInfo n : confirmNodes) n.recycle();
                return;
            }
            for(AccessibilityNodeInfo n : confirmNodes) n.recycle();

            if (System.currentTimeMillis() - stateEntryTime > 5000) {
                if (confirmationRetryCount < MAX_CONFIRMATION_RETRIES) {
                    confirmationRetryCount++;
                    transitionTo(Step.STARTING_SERVICE, "重试启动 (" + confirmationRetryCount + "/" + MAX_CONFIRMATION_RETRIES + ")");
                } else {
                    Log.e(TAG, "Confirmation retries exhausted. Staying in wait state.");
                    // Optionally transition to FINISHED or error state
                }
            }
        }
        if (currentStep == Step.WAITING_FOR_SYSTEM_PROJECTION) {
            // 关键：返回 RustDesk 后必须先切换到共享屏幕标签页，否则无法检测"停止服务"和ID/密码
            if (!isScreenSharingTabActive(root)) {
                List<AccessibilityNodeInfo> tabNodes = findByContentDescription(root, "共享屏幕");
                for (AccessibilityNodeInfo node : tabNodes) {
                    if (performClick(node)) {
                        Log.i(TAG, ">>> WAITING_FOR_SYSTEM_PROJECTION: 切换到共享屏幕标签页");
                        for (AccessibilityNodeInfo n : tabNodes) n.recycle();
                        return;
                    }
                }
                for (AccessibilityNodeInfo n : tabNodes) n.recycle();
            } else {
                // 已在共享屏幕标签页，检测服务是否已启动
                boolean hasStopButton = !root.findAccessibilityNodeInfosByText("停止服务").isEmpty() ||
                                        !root.findAccessibilityNodeInfosByText("Stop Service").isEmpty();
                if (hasStopButton) {
                    Log.i(TAG, ">>> WAITING_FOR_SYSTEM_PROJECTION: 检测到服务已启动");
                    transitionTo(Step.FINISHED, "服务已启动");
                    // 立即获取 ID/PW
                    traverseAndLog(root);
                    lastScanTime = System.currentTimeMillis();
                    if (!capturedId.isEmpty() && !capturedPw.isEmpty()) {
                        cancelServiceCheckTimer();
                        if (!smsSent) sendSmsToEmergencyContacts(capturedId, capturedPw);
                    }
                    return;
                }
            }
            if (System.currentTimeMillis() - stateEntryTime > 60000) transitionTo(Step.FINISHED, "系统权限超时");
        }
        if (currentStep == Step.FINISHED && (capturedId.isEmpty() || capturedPw.isEmpty()) && System.currentTimeMillis() - stateEntryTime > 2000) {
            // ID和密码都在共享屏幕标签页，必须先切换到该页面
            if (!isScreenSharingTabActive(root)) {
                List<AccessibilityNodeInfo> tabNodes = findByContentDescription(root, "共享屏幕");
                for (AccessibilityNodeInfo node : tabNodes) {
                    if (performClick(node)) {
                        Log.i(TAG, ">>> FINISHED: 切换到共享屏幕标签页以获取ID/密码");
                        stateEntryTime = System.currentTimeMillis();
                        for (AccessibilityNodeInfo n : tabNodes) n.recycle();
                        return;
                    }
                }
                for (AccessibilityNodeInfo n : tabNodes) n.recycle();
            }
        }
    }

    private String capturedId = ""; private String capturedPw = "";
    private void traverseAndLog(AccessibilityNodeInfo root) {
        if (root == null) return;
        
        AccessibilityNodeInfo rustRoot = null;
        List<android.view.accessibility.AccessibilityWindowInfo> windows = getWindows();
        for (android.view.accessibility.AccessibilityWindowInfo w : windows) {
            AccessibilityNodeInfo r = w.getRoot();
            if (r != null && isRustDesk(r.getPackageName() != null ? r.getPackageName().toString() : "")) {
                rustRoot = r; break;
            } else if (r != null) r.recycle();
        }
        
        if (rustRoot == null) rustRoot = AccessibilityNodeInfo.obtain(root);
        
        // STRICT CHECK: Only capture if Share Screen tab is active
        if (!isScreenSharingTabActive(rustRoot)) {
            rustRoot.recycle(); return;
        }

        java.util.ArrayList<String> texts = new java.util.ArrayList<>();
        collectScreenContent(rustRoot, texts); 
        rustRoot.recycle();

        if (currentStep == Step.FINISHED && capturedPw.isEmpty()) {
            Log.d(TAG, "DIAGNOSTIC - FINISHED (Share Tab) Texts: " + texts.toString());
        }
        analyzeScreenContent(texts);
    }
    
    private void collectScreenContent(AccessibilityNodeInfo node, java.util.List<String> list) {
        if (node == null) return;
        try {
            CharSequence text = node.getText(); CharSequence desc = node.getContentDescription();
            if (text != null && text.length() > 0) list.add(text.toString());
            if (desc != null && desc.length() > 0) list.add(desc.toString());
            for (int i = 0; i < node.getChildCount(); i++) {
                AccessibilityNodeInfo child = node.getChild(i);
                if (child != null) { collectScreenContent(child, list); child.recycle(); }
            }
        } catch (Exception e) {}
    }

    private void analyzeScreenContent(java.util.List<String> list) {
        if (currentStep == Step.FINISHED && (capturedId.isEmpty() || capturedPw.isEmpty())) {
             Log.d(TAG, "Analyzing screen for ID/PW. Content: " + list.toString());
        }

        for (int i = 0; i < list.size(); i++) {
            String line = list.get(i);
            if (capturedId.isEmpty()) { 
                String id = extractId(line); 
                if (!id.isEmpty()) { capturedId = id; Log.i(TAG, "Captured ID: " + capturedId); } 
                // Fallback: Look for "ID" label
                else if (line.contains("ID") || line.contains("你的ID")) {
                     for (int j = 1; j <= 2 && (i + j) < list.size(); j++) {
                         String pot = extractId(list.get(i + j));
                         if (!pot.isEmpty()) { capturedId = pot; Log.i(TAG, "Captured ID (via label): " + capturedId); break; }
                     }
                }
            }
            if (capturedPw.isEmpty()) {
                String extracted = extractPasswordFromText(line);
                if (!extracted.isEmpty()) {
                    capturedPw = extracted; Log.i(TAG, "Captured PW (internal): " + capturedPw);
                } else {
                    boolean isLabel = line.contains("Password") || line.contains("密码") || line.contains("One-time") || line.contains("一次性") || line.contains("OTP");
                    if (isLabel) {
                        for (int j = 1; j <= 5 && (i + j) < list.size(); j++) {
                             String pot = list.get(i + j).trim();
                             if (isValidPassword(pot) && !isUiText(pot)) { capturedPw = pot; Log.i(TAG, "Captured PW (cross-node): " + capturedPw); break; }
                        }
                    }
                }
            }
        }
        if (currentStep == Step.FINISHED && capturedPw.isEmpty()) {
            for (String s : list) {
                String clean = s.trim();
                if (isValidPassword(clean) && !isUiText(clean) && extractId(clean).isEmpty()) {
                    capturedPw = clean; Log.i(TAG, "Captured PW (candidate): " + capturedPw); break;
                }
            }
        }
        if (!capturedId.isEmpty() && !capturedPw.isEmpty() && !smsSent && currentStep == Step.FINISHED) {
            Log.i(TAG, "===== 远程控制信息已获取 ===== ID: " + capturedId + ", 密码: " + capturedPw);
            sendSmsToEmergencyContacts(capturedId, capturedPw);
        }
    }

    private String extractPasswordFromText(String text) {
        String[] labels = {"一次性密码", "密码", "Password", "One-time", "OTP"};
        for (String label : labels) {
            int idx = text.indexOf(label);
            if (idx != -1) {
                String after = text.substring(idx + label.length()).trim();
                String[] parts = after.split("[\\s\\n:]+");
                for (String p : parts) if (isValidPassword(p) && !isUiText(p)) return p;
            }
        }
        return "";
    }

    private boolean isValidPassword(String text) {
        String clean = text.replace(" ", "");
        return clean.length() >= 4 && clean.length() <= 12 && clean.matches("[a-zA-Z0-9]+");
    }

    private String extractId(String input) {
        java.util.regex.Pattern p1 = java.util.regex.Pattern.compile("\\b(\\d{1,4}\\s+)?\\d{3}\\s+\\d{3}\\s+\\d{3,4}\\b");
        java.util.regex.Matcher m1 = p1.matcher(input); if (m1.find()) return m1.group();
        java.util.regex.Pattern p2 = java.util.regex.Pattern.compile("\\b\\d{9,12}\\b");
        java.util.regex.Matcher m2 = p2.matcher(input); if (m2.find()) return m2.group();
        return "";
    }

    private void handleSystemDialogs(AccessibilityNodeInfo root) {
        if (root == null) return;

        // 只在状态不是 FINISHED 时处理系统对话框
        if (currentStep == Step.FINISHED) return;

        // 每次处理系统对话框时都尝试从后台 RustDesk 窗口预捕获 ID/PW
        // 这是关键：系统对话框显示时，RustDesk 在后台已经有 ID/PW
        if (capturedId.isEmpty() || capturedPw.isEmpty()) {
            tryCaptureIdPwFromAllWindows();
        }

        // 节流：避免过于频繁的扫描
        long now = System.currentTimeMillis();
        if (now - lastSystemClickTime < 1500) return; // 降低节流时间到1.5秒

        // 检测是否是 MIUI 警告对话框（只在需要时处理）
        boolean hasMiuiWarning = !root.findAccessibilityNodeInfosByText("可能存在的风险").isEmpty();
        if (hasMiuiWarning && currentStep != Step.HANDLING_WARNING) {
            Log.i(TAG, ">>> 检测到 MIUI 警告对话框");
            handleXiaomiWarning(root);
            lastSystemClickTime = now;
            return;
        }

        // 检测是否是屏幕共享/录制对话框
        // MIUI 可能显示: "共享一个屏幕", "共享整个屏幕", "单个应用", "共享屏幕", "立即开始"
        boolean isScreenShareDialog = !root.findAccessibilityNodeInfosByText("共享").isEmpty() ||
                                      !root.findAccessibilityNodeInfosByText("屏幕").isEmpty() ||
                                      !root.findAccessibilityNodeInfosByText("录制").isEmpty() ||
                                      !root.findAccessibilityNodeInfosByText("Share").isEmpty() ||
                                      !root.findAccessibilityNodeInfosByText("Screen").isEmpty() ||
                                      !root.findAccessibilityNodeInfosByText("立即开始").isEmpty() ||
                                      !root.findAccessibilityNodeInfosByText("允许").isEmpty();

        if (!isScreenShareDialog) {
            return;
        }

        // 收集对话框内容（用于调试）
        java.util.ArrayList<String> dialogTexts = new java.util.ArrayList<>();
        collectScreenContent(root, dialogTexts);
        String contentStr = dialogTexts.toString();

        // 节流日志输出：每5秒最多输出一次
        if (now - lastDialogLogTime > 5000) {
            Log.i(TAG, ">>> 屏幕共享对话框内容: " + contentStr);
            lastDialogLogTime = now;
        }

        // 步骤 1: 先检查是否需要选择"共享整个屏幕"
        // 如果已经选择过，跳过此步骤，避免重复点击下拉选项
        if (!entireScreenModeSelected) {
            String[] entireScreenOptions = {"共享整个屏幕", "整个屏幕", "Entire screen", "Share entire screen"};
            for (String option : entireScreenOptions) {
                List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText(option);
                if (nodes.isEmpty()) nodes = findNodesByTextRecursive(root, option);
                for (AccessibilityNodeInfo node : nodes) {
                    if (performClick(node)) {
                        Log.i(TAG, ">>> 选择: " + option);
                        entireScreenModeSelected = true;
                        lastSystemClickTime = now + 1000; // 1秒后继续（由 accessibility event 驱动）
                        for (AccessibilityNodeInfo n2 : nodes) n2.recycle();
                        return;
                    }
                }
                for (AccessibilityNodeInfo n : nodes) n.recycle();
            }
        }

        // 步骤 2: 检查是否需要点击下拉列表展开
        // MIUI 可能显示："单个应用"、"共享一个应用"、"共享一个屏幕"、"应用范围"
        // 注意：只有在没有看到"共享整个屏幕"选项时才点击展开
        boolean hasEntireScreenOption = !root.findAccessibilityNodeInfosByText("共享整个屏幕").isEmpty() ||
                                        !root.findAccessibilityNodeInfosByText("整个屏幕").isEmpty();
        if (!hasEntireScreenOption) {
            String[] dropdownTriggers = {"单个应用", "共享一个应用", "共享一个屏幕", "应用范围", "Single app", "A single app"};
            for (String trigger : dropdownTriggers) {
                List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText(trigger);
                if (nodes.isEmpty()) nodes = findNodesByTextRecursive(root, trigger);
                if (!nodes.isEmpty()) {
                    Log.d(TAG, ">>> 找到下拉触发器: " + trigger + " (" + nodes.size() + " 个节点)");
                }
                for (AccessibilityNodeInfo node : nodes) {
                    if (performClick(node)) {
                        Log.i(TAG, ">>> 展开共享选项: " + trigger);
                        lastSystemClickTime = now + 1000; // 减少到1秒
                        for (AccessibilityNodeInfo n2 : nodes) n2.recycle();
                        return;
                    }
                }
                for (AccessibilityNodeInfo n : nodes) n.recycle();
            }
        }

        // 步骤 3: 点击确认按钮前，尝试从后台 RustDesk 窗口预捕获 ID/PW
        if (capturedId.isEmpty() || capturedPw.isEmpty()) {
            tryCaptureIdPwFromAllWindows();
        }

        // 先尝试点击"共享屏幕"按钮（仅 Button 类型，避免误点击下拉选项）
        String[] shareButtons = {"共享屏幕", "Share screen"};
        for (String btn : shareButtons) {
            List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText(btn);
            if (nodes.isEmpty()) nodes = findNodesByTextRecursive(root, btn);
            for (AccessibilityNodeInfo node : nodes) {
                String cn = node.getClassName() != null ? node.getClassName().toString() : "";
                if (cn.contains("Button") && performClick(node)) {
                    Log.i(TAG, ">>> 点击共享按钮: " + btn);
                    lastSystemClickTime = now + 10000;
                    if (!capturedId.isEmpty() && !capturedPw.isEmpty()) {
                        Log.i(TAG, ">>> ID/PW 已预捕获，直接完成流程");
                        transitionTo(Step.FINISHED, "ID/PW已获取");
                        cancelServiceCheckTimer();
                        if (!smsSent) sendSmsToEmergencyContacts(capturedId, capturedPw);
                    } else {
                        // MIUI 投屏后会冻结进程，自动执行两次返回回到 BaldPhone
                        // 这样进程恢复后可以立即获取 ID/PW
                        Log.i(TAG, ">>> 执行自动返回操作（回到BaldPhone）");
                        scheduleAutoBackNavigation();
                    }
                    for (AccessibilityNodeInfo n2 : nodes) n2.recycle();
                    return;
                }
            }
            for (AccessibilityNodeInfo n : nodes) n.recycle();
        }

        // 备用：其他确认按钮
        String[] confirmButtons = {"立即开始", "下一步", "Start now", "Next", "允许", "Allow"};
        for (String btn : confirmButtons) {
            List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText(btn);
            if (nodes.isEmpty()) nodes = findNodesByTextRecursive(root, btn);
            for (AccessibilityNodeInfo node : nodes) {
                if (performClick(node)) {
                    Log.i(TAG, ">>> 点击确认: " + btn);
                    lastSystemClickTime = now + 10000;
                    if (!capturedId.isEmpty() && !capturedPw.isEmpty()) {
                        Log.i(TAG, ">>> ID/PW 已预捕获，直接完成流程");
                        transitionTo(Step.FINISHED, "ID/PW已获取");
                        cancelServiceCheckTimer();
                        if (!smsSent) sendSmsToEmergencyContacts(capturedId, capturedPw);
                    } else {
                        // MIUI 投屏后会冻结进程，自动执行两次返回回到 BaldPhone
                        Log.i(TAG, ">>> 执行自动返回操作（回到BaldPhone）");
                        scheduleAutoBackNavigation();
                    }
                    for (AccessibilityNodeInfo n2 : nodes) n2.recycle();
                    return;
                }
            }
            for (AccessibilityNodeInfo n : nodes) n.recycle();
        }
    }

    /**
     * 点击确认按钮（"立即开始"/"下一步"等）
     * 注意：避免搜索"共享屏幕"因为会误匹配下拉选项"共享整个屏幕"
     */
    private void clickShareScreenButton() {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root == null) return;

        // 优先搜索明确的按钮文字
        String[] specificButtons = {"立即开始", "下一步", "Start now", "Next", "允许", "Allow"};
        for (String btn : specificButtons) {
            List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText(btn);
            if (nodes.isEmpty()) nodes = findNodesByTextRecursive(root, btn);
            for (AccessibilityNodeInfo node : nodes) {
                if (performClick(node)) {
                    Log.i(TAG, ">>> 点击确认按钮: " + btn);
                    lastSystemClickTime = System.currentTimeMillis() + 10000;
                    tryCaptureIdPwFromAllWindows();
                    if (!capturedId.isEmpty() && !capturedPw.isEmpty()) {
                        Log.i(TAG, ">>> ID/PW 已预捕获，直接完成流程");
                        transitionTo(Step.FINISHED, "ID/PW已获取");
                        cancelServiceCheckTimer();
                        if (!smsSent) sendSmsToEmergencyContacts(capturedId, capturedPw);
                    } else {
                        scheduleServiceStartedCheck();
                    }
                    for (AccessibilityNodeInfo n2 : nodes) n2.recycle();
                    return;
                }
            }
            for (AccessibilityNodeInfo n : nodes) n.recycle();
        }

        // 备用：搜索"共享屏幕"但仅点击 Button 类型节点，避免误点击下拉选项
        String[] fallbackButtons = {"共享屏幕", "Share screen"};
        for (String btn : fallbackButtons) {
            List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText(btn);
            if (nodes.isEmpty()) nodes = findNodesByTextRecursive(root, btn);
            for (AccessibilityNodeInfo node : nodes) {
                String cn = node.getClassName() != null ? node.getClassName().toString() : "";
                if (cn.contains("Button") && performClick(node)) {
                    Log.i(TAG, ">>> 点击共享按钮(Button类型): " + btn);
                    lastSystemClickTime = System.currentTimeMillis() + 10000;
                    tryCaptureIdPwFromAllWindows();
                    if (!capturedId.isEmpty() && !capturedPw.isEmpty()) {
                        Log.i(TAG, ">>> ID/PW 已预捕获，直接完成流程");
                        transitionTo(Step.FINISHED, "ID/PW已获取");
                        cancelServiceCheckTimer();
                        if (!smsSent) sendSmsToEmergencyContacts(capturedId, capturedPw);
                    } else {
                        scheduleServiceStartedCheck();
                    }
                    for (AccessibilityNodeInfo n2 : nodes) n2.recycle();
                    return;
                }
            }
            for (AccessibilityNodeInfo n : nodes) n.recycle();
        }

        Log.w(TAG, ">>> clickShareScreenButton: 未找到确认按钮，将等待事件驱动检测");
    }

    private void scheduleEntireScreenSelection() { if (projectionHandler != null) { projectionHandler.removeCallbacksAndMessages(null); projectionHandler.postDelayed(this::attemptSelectEntireScreen, 400); } }
    private void attemptSelectEntireScreen() {
        if (!isMonitoringActive() || currentStep == Step.FINISHED) return;
        if (dropdownRetryCount >= MAX_DROPDOWN_RETRIES) return;
        dropdownRetryCount++;
        String[] texts = {"共享整个屏幕", "整个屏幕", "Entire screen"};
        for (String text : texts) {
            List<AccessibilityNodeInfo> nodes = findInAllWindows(text);
            for (AccessibilityNodeInfo node : nodes) if (performClick(node)) { 
                entireScreenModeSelected = true; lastSystemClickTime = System.currentTimeMillis(); scheduleClickStartButton(); return; 
            }
        }
        if (projectionHandler != null) projectionHandler.postDelayed(this::attemptSelectEntireScreen, 400);
    }
    private void scheduleClickStartButton() { if (projectionHandler != null) projectionHandler.postDelayed(this::attemptClickStartButton, 600); }
    private void attemptClickStartButton() {
        if (!isMonitoringActive() || currentStep == Step.FINISHED || startButtonRetryCount >= MAX_START_RETRIES) return;
        startButtonRetryCount++;
        String[] buttons = {"立即开始", "Start now", "允许", "Allow", "共享屏幕", "Share screen", "下一步", "Next"};
        for (String text : buttons) {
            List<AccessibilityNodeInfo> nodes = findInAllWindows(text);
            for (AccessibilityNodeInfo node : nodes) if (performClick(node)) { 
                lastSystemClickTime = System.currentTimeMillis() + 10000; entireScreenModeSelected = false; return; 
            }
        }
        if (projectionHandler != null) projectionHandler.postDelayed(this::attemptClickStartButton, 500);
    }

    /**
     * 自动返回导航：点击共享屏幕按钮后，自动执行两次返回操作回到 BaldPhone。
     *
     * MIUI 投屏启动后会冻结主线程，但 performGlobalAction(BACK) 是 Binder IPC，
     * 可以从任何线程调用。使用 ScheduledExecutorService 在独立线程中执行返回操作。
     */
    private void scheduleAutoBackNavigation() {
        Log.i(TAG, ">>> 安排自动返回导航");

        // 使用独立的 Executor 执行返回操作（不受主线程冻结影响）
        ScheduledExecutorService backExecutor = Executors.newSingleThreadScheduledExecutor();

        // 第一次返回：1.5秒后从投屏界面返回到 RustDesk
        backExecutor.schedule(() -> {
            try {
                Log.i(TAG, ">>> [Executor] 自动返回 #1");
                performGlobalAction(GLOBAL_ACTION_BACK);
            } catch (Exception e) {
                Log.e(TAG, "自动返回 #1 失败", e);
            }
        }, 1500, TimeUnit.MILLISECONDS);

        // 第二次返回：2秒后从 RustDesk 返回到 BaldPhone
        backExecutor.schedule(() -> {
            try {
                Log.i(TAG, ">>> [Executor] 自动返回 #2");
                performGlobalAction(GLOBAL_ACTION_BACK);
            } catch (Exception e) {
                Log.e(TAG, "自动返回 #2 失败", e);
            }
            // 关闭 executor
            backExecutor.shutdown();
        }, 2000, TimeUnit.MILLISECONDS);

        // 启动定时检测（作为备用）
        scheduleServiceStartedCheck();
    }

    /**
     * 使用 ScheduledExecutorService 定时检测服务是否启动。
     *
     * 核心问题：MIUI 投屏启动后会冻结整个进程（包括主线程和 Executor 线程），导致：
     *   1. Handler.postDelayed() / projectionHandler.post() 消息堆积在冻结的消息队列中
     *   2. 即使 Executor 线程恢复，post 到主线程的消息仍然无法处理
     *   3. 仅 launchRustDeskApp() 不足以唤醒主线程（RustDesk 已在前台时无状态变化）
     *   4. scheduleAtFixedRate 的追赶机制在 MIUI 冻结恢复后不可靠
     *
     * 解决方案：
     *   - 使用 scheduleWithFixedDelay（不追赶，每次任务完成后等固定间隔，更可预测）
     *   - 先 performGlobalAction(HOME) 强制回桌面（Binder IPC，可从任何线程调用）
     *     产生窗口状态变化事件，唤醒冻结的主线程
     *   - 再 launchRustDeskApp() 将 RustDesk 拉回前台
     */
    private void scheduleServiceStartedCheck() {
        serviceCheckRetryCount = 0;
        cancelServiceCheckTimer();
        Log.i(TAG, ">>> 安排服务启动检测 (ScheduledExecutor)");

        final int[] attempts = {0};
        serviceCheckExecutor = Executors.newSingleThreadScheduledExecutor();
        serviceCheckTask = serviceCheckExecutor.scheduleWithFixedDelay(() -> {
            try {
                // 检查超时
                if (!isMonitoringActive()) {
                    Log.i(TAG, ">>> [Executor] 监控超时，停止检测");
                    return;
                }
                // 已完成且 ID/PW 已捕获 → 停止
                if (currentStep == Step.FINISHED && !capturedId.isEmpty() && !capturedPw.isEmpty()) {
                    Log.i(TAG, ">>> [Executor] ID/PW 已捕获，停止检测");
                    return;
                }
                if (attempts[0] >= MAX_SERVICE_CHECK_RETRIES) {
                    Log.w(TAG, ">>> [Executor] 达到最大重试次数");
                    return;
                }

                attempts[0]++;
                Log.i(TAG, ">>> [Executor] 定时触发 #" + attempts[0]);

                // 唤醒策略：先回桌面再拉起 RustDesk
                // performGlobalAction 是 Binder IPC，可从任何线程调用，不受主线程冻结影响
                // 回桌面会产生窗口状态变化事件，强制唤醒冻结的主线程 MessageQueue
                if (attempts[0] >= 2) {
                    Log.i(TAG, ">>> [Executor] 唤醒: HOME -> launchRustDesk");
                    try {
                        performGlobalAction(GLOBAL_ACTION_HOME);
                    } catch (Exception e) {
                        Log.w(TAG, ">>> [Executor] performGlobalAction failed", e);
                    }
                    try { Thread.sleep(800); } catch (InterruptedException e) { return; }
                    launchRustDeskApp();
                }

                // 同时 post 到主线程（主线程被唤醒后会执行）
                Handler h = (projectionHandler != null) ? projectionHandler : new Handler(Looper.getMainLooper());
                h.post(() -> {
                    Log.i(TAG, ">>> [Executor->Main] 服务检测触发");
                    checkServiceStarted();
                });
            } catch (Exception e) {
                Log.e(TAG, "Executor callback error", e);
            }
        }, 3, 5, TimeUnit.SECONDS);

        Log.i(TAG, ">>> 定时检测已启动");
    }

    /**
     * 取消定时检测
     */
    private void cancelServiceCheckTimer() {
        if (serviceCheckTask != null) { serviceCheckTask.cancel(false); serviceCheckTask = null; }
        if (serviceCheckExecutor != null) { serviceCheckExecutor.shutdownNow(); serviceCheckExecutor = null; }
    }

    /**
     * 直接在 onAccessibilityEvent 中检测服务是否启动
     * 这个方法会在 WAITING_FOR_SYSTEM_PROJECTION 状态时被调用
     */
    private void checkForServiceStarted(AccessibilityNodeInfo root) {
        if (root == null) return;

        // 独立节流：每300ms最多检测一次
        long now = System.currentTimeMillis();
        if (now - lastServiceCheckScanTime < 300) return;
        lastServiceCheckScanTime = now;

        // 从后台 RustDesk 窗口预捕获 ID/PW
        tryCaptureIdPwFromAllWindows();
        if (!capturedId.isEmpty() && !capturedPw.isEmpty()) {
            return;
        }

        // 在所有窗口中检测"停止服务"按钮
        List<AccessibilityNodeInfo> stops = findInAllWindows("停止服务");
        if (stops.isEmpty()) stops = findInAllWindows("Stop Service");

        if (!stops.isEmpty()) {
            for (AccessibilityNodeInfo n : stops) n.recycle();
            Log.i(TAG, ">>> 检测到停止服务按钮，服务已启动");
            transitionTo(Step.FINISHED, "检测到服务已启动");
            // 立即扫描 ID/密码
            AccessibilityNodeInfo rustRoot = getRootInActiveWindow();
            if (rustRoot != null) {
                traverseAndLog(rustRoot);
                lastScanTime = now;
                rustRoot.recycle();
            }
            if (capturedId.isEmpty() || capturedPw.isEmpty()) {
                tryCaptureIdPwFromAllWindows();
            }
            if (!capturedId.isEmpty() && !capturedPw.isEmpty()) {
                cancelServiceCheckTimer();
                if (projectionHandler != null) projectionHandler.removeCallbacksAndMessages(null);
                if (!smsSent) sendSmsToEmergencyContacts(capturedId, capturedPw);
            } else {
                Log.w(TAG, ">>> 服务已启动但 ID/PW 未捕获，保持检测");
            }
            return;
        }

        // 检测 ID/密码
        List<AccessibilityNodeInfo> idNodes = findInAllWindows("一次性密码");
        if (idNodes.isEmpty()) idNodes = findInAllWindows("Password");

        if (!idNodes.isEmpty()) {
            for (AccessibilityNodeInfo n : idNodes) n.recycle();
            Log.i(TAG, ">>> 检测到 ID/密码标签");

            // 验证密码是否有效
            AccessibilityNodeInfo rustRoot = getRootInActiveWindow();
            if (rustRoot != null) {
                java.util.ArrayList<String> texts = new java.util.ArrayList<>();
                collectScreenContent(rustRoot, texts);

                // 检查是否有有效密码
                boolean hasValidPassword = false;
                for (String text : texts) {
                    String clean = text.trim().replace(" ", "");
                    if (clean.length() >= 4 && clean.length() <= 12 && clean.matches("[a-zA-Z0-9]+")) {
                        hasValidPassword = true;
                        break;
                    }
                }

                if (hasValidPassword) {
                    transitionTo(Step.FINISHED, "检测到有效密码");
                    traverseAndLog(rustRoot);
                    lastScanTime = now;
                    if (!capturedId.isEmpty() && !capturedPw.isEmpty()) {
                        cancelServiceCheckTimer();
                        if (projectionHandler != null) projectionHandler.removeCallbacksAndMessages(null);
                        if (!smsSent) sendSmsToEmergencyContacts(capturedId, capturedPw);
                    }
                }
                rustRoot.recycle();
            }
        }
    }

    /**
     * 从所有窗口（包括被系统对话框覆盖的 RustDesk 窗口）预捕获 ID 和密码。
     * 关键策略：在系统投屏对话框显示期间，RustDesk 后台窗口已经显示了 ID 和一次性密码，
     * 通过 getWindows() 可以访问到该窗口的内容，从而在对话框确认前就获取到信息。
     * 这完全绕过了 MIUI 投屏后主线程冻结的问题。
     */
    private void tryCaptureIdPwFromAllWindows() {
        if (!capturedId.isEmpty() && !capturedPw.isEmpty()) return;
        try {
            List<android.view.accessibility.AccessibilityWindowInfo> windows = getWindows();
            boolean foundRustDesk = false;
            for (android.view.accessibility.AccessibilityWindowInfo window : windows) {
                AccessibilityNodeInfo wRoot = window.getRoot();
                if (wRoot == null) continue;
                String pkg = wRoot.getPackageName() != null ? wRoot.getPackageName().toString() : "";
                if (isRustDesk(pkg)) {
                    foundRustDesk = true;
                    java.util.ArrayList<String> texts = new java.util.ArrayList<>();
                    collectScreenContent(wRoot, texts);
                    Log.d(TAG, ">>> [预捕获] RustDesk窗口内容: " + texts.size() + " 项");

                    // 解析 ID
                    for (int i = 0; i < texts.size() && capturedId.isEmpty(); i++) {
                        String line = texts.get(i);
                        String id = extractId(line);
                        if (!id.isEmpty()) {
                            capturedId = id;
                        } else if (line.contains("ID") || line.contains("你的设备")) {
                            for (int j = 1; j <= 3 && (i + j) < texts.size(); j++) {
                                String pot = extractId(texts.get(i + j));
                                if (!pot.isEmpty()) { capturedId = pot; break; }
                            }
                        }
                    }

                    // 解析密码
                    for (int i = 0; i < texts.size() && capturedPw.isEmpty(); i++) {
                        String line = texts.get(i);
                        String extracted = extractPasswordFromText(line);
                        if (!extracted.isEmpty()) {
                            capturedPw = extracted;
                        } else {
                            boolean isLabel = line.contains("密码") || line.contains("Password") || line.contains("一次性") || line.contains("OTP");
                            if (isLabel) {
                                for (int j = 1; j <= 5 && (i + j) < texts.size(); j++) {
                                    String pot = texts.get(i + j).trim();
                                    if (isValidPassword(pot) && !isUiText(pot)) {
                                        capturedPw = pot; break;
                                    }
                                }
                            }
                        }
                    }

                    if (!capturedId.isEmpty() && !capturedPw.isEmpty()) {
                        Log.i(TAG, ">>> 远程控制信息已获取: ID=" + capturedId + ", PW=" + capturedPw);
                    }
                }
                wRoot.recycle();
            }
            if (!foundRustDesk && (capturedId.isEmpty() || capturedPw.isEmpty())) {
                Log.d(TAG, ">>> [预捕获] 未找到RustDesk窗口，共 " + windows.size() + " 个窗口");
            }
        } catch (Exception e) {
            Log.e(TAG, "tryCaptureIdPwFromAllWindows error", e);
        }
    }

    private void checkServiceStarted() {
        Log.i(TAG, ">>> checkServiceStarted() 被调用, currentStep=" + currentStep +
                   ", isMonitoringActive=" + isMonitoringActive());

        if (!isMonitoringActive()) {
            Log.w(TAG, ">>> checkServiceStarted() 提前返回: 监控不活跃");
            cancelServiceCheckTimer();
            return;
        }

        // 只在 WAITING_FOR_SYSTEM_PROJECTION 或 FINISHED 状态时处理
        // 其他状态（如 HANDLING_WARNING、SETTINGS_* 等）不应该被打断
        if (currentStep != Step.WAITING_FOR_SYSTEM_PROJECTION && currentStep != Step.FINISHED) {
            Log.i(TAG, ">>> checkServiceStarted() 跳过: 当前状态不适合检测服务");
            cancelServiceCheckTimer();
            return;
        }
        // 已完成且 ID/PW 已捕获 → 停止
        if (currentStep == Step.FINISHED && !capturedId.isEmpty() && !capturedPw.isEmpty()) {
            Log.i(TAG, ">>> checkServiceStarted() ID/PW 已捕获，停止");
            cancelServiceCheckTimer();
            if (!smsSent) sendSmsToEmergencyContacts(capturedId, capturedPw);
            return;
        }
        // 已完成但 ID/PW 未捕获 → 继续尝试获取
        if (currentStep == Step.FINISHED) {
            Log.i(TAG, ">>> checkServiceStarted() 服务已启动但 ID/PW 未捕获，继续尝试");
            AccessibilityNodeInfo finishedRoot = getRootInActiveWindow();
            if (finishedRoot != null) {
                String pkg = finishedRoot.getPackageName() != null ? finishedRoot.getPackageName().toString() : "";
                if (isRustDesk(pkg)) {
                    if (!isScreenSharingTabActive(finishedRoot)) {
                        List<AccessibilityNodeInfo> tabNodes = findByContentDescription(finishedRoot, "共享屏幕");
                        for (AccessibilityNodeInfo node : tabNodes) {
                            if (performClick(node)) { Log.i(TAG, ">>> 切换到共享屏幕标签页获取 ID/PW"); break; }
                        }
                        for (AccessibilityNodeInfo n : tabNodes) n.recycle();
                    } else {
                        traverseAndLog(finishedRoot);
                        lastScanTime = System.currentTimeMillis();
                        if (!capturedId.isEmpty() && !capturedPw.isEmpty()) {
                            cancelServiceCheckTimer();
                            if (!smsSent) sendSmsToEmergencyContacts(capturedId, capturedPw);
                        }
                    }
                } else {
                    launchRustDeskApp();
                }
                finishedRoot.recycle();
            } else {
                launchRustDeskApp();
            }
            return;
        }

        serviceCheckRetryCount++;
        Log.i(TAG, ">>> 服务启动检测 (" + serviceCheckRetryCount + "/" + MAX_SERVICE_CHECK_RETRIES + ")");

        // 首先检查是否在 RustDesk 中，如果不在共享屏幕标签页，先切换
        AccessibilityNodeInfo checkRoot = getRootInActiveWindow();
        if (checkRoot != null) {
            String checkPkg = checkRoot.getPackageName() != null ? checkRoot.getPackageName().toString() : "";
            if (isRustDesk(checkPkg) && !isScreenSharingTabActive(checkRoot)) {
                List<AccessibilityNodeInfo> tabNodes = findByContentDescription(checkRoot, "共享屏幕");
                for (AccessibilityNodeInfo node : tabNodes) {
                    if (performClick(node)) {
                        Log.i(TAG, ">>> checkServiceStarted: 先切换到共享屏幕标签页");
                        for (AccessibilityNodeInfo n : tabNodes) n.recycle();
                        checkRoot.recycle();
                        return; // 等待下一次检测
                    }
                }
                for (AccessibilityNodeInfo n : tabNodes) n.recycle();
            }
            checkRoot.recycle();
        }

        // Search all windows for "停止服务" indicating service is running
        List<AccessibilityNodeInfo> stops = findInAllWindows("停止服务");
        if (stops.isEmpty()) stops = findInAllWindows("Stop Service");

        if (!stops.isEmpty()) {
            for (AccessibilityNodeInfo n : stops) n.recycle();
            Log.i(TAG, ">>> 检测到停止服务按钮，服务已启动");
            transitionTo(Step.FINISHED, "检测到服务已启动（定时检查）");
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root != null) {
                Log.i(TAG, ">>> 开始扫描 ID/密码");
                traverseAndLog(root);
                lastScanTime = System.currentTimeMillis();
                root.recycle();
            }
            if (capturedId.isEmpty() || capturedPw.isEmpty()) {
                tryCaptureIdPwFromAllWindows();
            }
            if (!capturedId.isEmpty() && !capturedPw.isEmpty()) {
                cancelServiceCheckTimer();
                if (projectionHandler != null) projectionHandler.removeCallbacksAndMessages(null);
                if (!smsSent) sendSmsToEmergencyContacts(capturedId, capturedPw);
            } else {
                Log.w(TAG, ">>> 服务已启动但 ID/PW 未捕获，保持 executor 检测");
            }
            return;
        }

        // Also check for ID/password directly (service might already be running)
        List<AccessibilityNodeInfo> idNodes = findInAllWindows("一次性密码");
        if (idNodes.isEmpty()) idNodes = findInAllWindows("Password");
        boolean hasIdPw = !idNodes.isEmpty();
        for (AccessibilityNodeInfo n : idNodes) n.recycle();

        // 收集当前窗口内容用于调试
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root != null) {
            java.util.ArrayList<String> texts = new java.util.ArrayList<>();
            collectScreenContent(root, texts);
            Log.d(TAG, ">>> 当前屏幕内容: " + texts.toString());
            root.recycle();
        }

        if (hasIdPw) {
            Log.i(TAG, ">>> 检测到 ID/密码标签");
            transitionTo(Step.FINISHED, "检测到 ID/密码（定时检查）");
            AccessibilityNodeInfo root2 = getRootInActiveWindow();
            if (root2 != null) {
                Log.i(TAG, ">>> 开始扫描 ID/密码");
                traverseAndLog(root2);
                lastScanTime = System.currentTimeMillis();
                root2.recycle();
            }
            if (!capturedId.isEmpty() && !capturedPw.isEmpty()) {
                cancelServiceCheckTimer();
                if (projectionHandler != null) projectionHandler.removeCallbacksAndMessages(null);
                if (!smsSent) sendSmsToEmergencyContacts(capturedId, capturedPw);
            }
            return;
        }

        if (serviceCheckRetryCount < MAX_SERVICE_CHECK_RETRIES) {
            // 找不到服务状态，尝试切换标签页或拉起 RustDesk
            AccessibilityNodeInfo navRoot = getRootInActiveWindow();
            if (navRoot != null) {
                String navPkg = navRoot.getPackageName() != null ? navRoot.getPackageName().toString() : "";
                if (isRustDesk(navPkg)) {
                    // RustDesk 可见但不在共享屏幕标签页，切换
                    if (!isScreenSharingTabActive(navRoot)) {
                        List<AccessibilityNodeInfo> tabNodes = findByContentDescription(navRoot, "共享屏幕");
                        for (AccessibilityNodeInfo node : tabNodes) {
                            if (performClick(node)) {
                                Log.i(TAG, ">>> checkServiceStarted: 切换到共享屏幕标签页");
                                break;
                            }
                        }
                        for (AccessibilityNodeInfo n : tabNodes) n.recycle();
                    }
                } else {
                    // RustDesk 不可见，尝试拉起前台
                    Log.i(TAG, ">>> checkServiceStarted: RustDesk 不可见(pkg=" + navPkg + "), 尝试拉起前台");
                    launchRustDeskApp();
                }
                navRoot.recycle();
            } else {
                // 没有活动窗口，拉起 RustDesk
                Log.i(TAG, ">>> checkServiceStarted: 无活动窗口, 尝试拉起 RustDesk");
                launchRustDeskApp();
            }
            // 重试由 executor 自动调度，无需手动 postDelayed
        } else {
            Log.w(TAG, ">>> 服务启动检测达到最大重试次数");
            cancelServiceCheckTimer();
        }
    }

    private List<AccessibilityNodeInfo> findInAllWindows(String text) {
        java.util.ArrayList<AccessibilityNodeInfo> results = new java.util.ArrayList<>();
        if (Build.VERSION.SDK_INT >= 21) {
            List<android.view.accessibility.AccessibilityWindowInfo> windows = getWindows();
            for (android.view.accessibility.AccessibilityWindowInfo window : windows) {
                AccessibilityNodeInfo root = window.getRoot(); if (root != null) { results.addAll(findNodesByTextRecursive(root, text)); root.recycle(); }
            }
        } else { AccessibilityNodeInfo root = getRootInActiveWindow(); if (root != null) { results.addAll(findNodesByTextRecursive(root, text)); root.recycle(); } }
        return results;
    }
    private List<AccessibilityNodeInfo> findNodesByTextRecursive(AccessibilityNodeInfo node, String text) {
        java.util.ArrayList<AccessibilityNodeInfo> res = new java.util.ArrayList<>(); if (node == null) return res;
        CharSequence nt = node.getText(); CharSequence nd = node.getContentDescription(); String target = text.toLowerCase().trim();
        if ((nt != null && nt.toString().toLowerCase().contains(target)) || (nd != null && nd.toString().toLowerCase().contains(target))) res.add(AccessibilityNodeInfo.obtain(node));
        for (int i = 0; i < node.getChildCount(); i++) { AccessibilityNodeInfo c = node.getChild(i); if (c != null) { res.addAll(findNodesByTextRecursive(c, text)); c.recycle(); } }
        return res;
    }
    private boolean findByTextRecursive(AccessibilityNodeInfo node, String text) {
        if (node == null) return false; if (node.getText() != null && node.getText().toString().contains(text)) return true;
        for (int i = 0; i < node.getChildCount(); i++) { AccessibilityNodeInfo c = node.getChild(i); if (findByTextRecursive(c, text)) { if (c != null) c.recycle(); return true; } if (c != null) c.recycle(); }
        return false;
    }
    private boolean isScreenSharingTabActive(AccessibilityNodeInfo root) { 
        if (root == null) return false;
        List<AccessibilityNodeInfo> nodes = findByContentDescription(root, "共享屏幕");
        for (AccessibilityNodeInfo n : nodes) { if (n.isSelected()) { n.recycle(); return true; } n.recycle(); } 
        if (!root.findAccessibilityNodeInfosByText("停止服务").isEmpty() || !root.findAccessibilityNodeInfosByText("启动服务").isEmpty() || !root.findAccessibilityNodeInfosByText("你的设备").isEmpty()) return true;
        return false; 
    }
    private List<AccessibilityNodeInfo> findByContentDescription(AccessibilityNodeInfo root, String text) {
        java.util.ArrayList<AccessibilityNodeInfo> res = new java.util.ArrayList<>(); if (root == null) return res;
        CharSequence desc = root.getContentDescription(); if (desc != null && desc.toString().contains(text)) res.add(AccessibilityNodeInfo.obtain(root));
        for (int i = 0; i < root.getChildCount(); i++) { AccessibilityNodeInfo c = root.getChild(i); if (c != null) { res.addAll(findByContentDescription(c, text)); c.recycle(); } }
        return res;
    }
    private boolean handleInternalWarning(AccessibilityNodeInfo root) {
        if (!root.findAccessibilityNodeInfosByText("开启录屏权限").isEmpty()) return clickByText(root, "确认") || clickByText(root, "Confirm");
        if (!root.findAccessibilityNodeInfosByText("如何获取安卓的输入权限？").isEmpty()) return clickByText(root, "打开系统设置");
        return false;
    }
    private void launchAccessibilitySettings() { try { android.content.Intent intent = new android.content.Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS); intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK); startActivity(intent); } catch (Exception e) {} }
    private void launchRustDeskApp() {
        try {
            android.content.pm.PackageManager pm = getPackageManager();
            android.content.Intent intent = pm.getLaunchIntentForPackage(RUSTDESK_PKG);
            if (intent == null) intent = pm.getLaunchIntentForPackage(RUSTDESK_PKG_ALT);
            if (intent != null) {
                intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(intent);
                Log.i(TAG, ">>> 重新启动 RustDesk");
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to launch RustDesk", e);
        }
    }
    private boolean clickByText(AccessibilityNodeInfo root, String text) { List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText(text); for (AccessibilityNodeInfo n : nodes) if (performClick(n)) { for (AccessibilityNodeInfo node : nodes) node.recycle(); return true; } for (AccessibilityNodeInfo node : nodes) node.recycle(); return false; }
    private AccessibilityNodeInfo findSwitchInHierarchy(AccessibilityNodeInfo root) {
        if (root == null) return null; if (root.getClassName() != null && root.getClassName().toString().contains("Switch")) return AccessibilityNodeInfo.obtain(root);
        for (int i = 0; i < root.getChildCount(); i++) { AccessibilityNodeInfo c = root.getChild(i); if (c != null) { AccessibilityNodeInfo res = findSwitchInHierarchy(c); c.recycle(); if (res != null) return res; } }
        return null;
    }
    private boolean performClick(AccessibilityNodeInfo node) {
        if (node == null) return false; AccessibilityNodeInfo cur = node; int d = 0;
        while (cur != null && d < 5) { if (cur.isClickable()) { boolean res = cur.performAction(AccessibilityNodeInfo.ACTION_CLICK); if (cur != node) cur.recycle(); return res; } AccessibilityNodeInfo p = cur.getParent(); if (cur != node) cur.recycle(); cur = p; d++; }
        if (cur != null && cur != node) cur.recycle(); return false;
    }
    private void processSettingsStates(AccessibilityNodeInfo root) {
        if (!root.findAccessibilityNodeInfosByText("可能存在的风险").isEmpty()) { transitionTo(Step.HANDLING_WARNING, "处理小米警告"); handleXiaomiWarning(root); return; }
        switch (currentStep) {
            case SETTINGS_MAIN_PAGE: if (clickByText(root, "已下载的应用")) transitionTo(Step.SETTINGS_DOWNLOADED_APPS, "待点击RustDesk"); break;
            case SETTINGS_DOWNLOADED_APPS: List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText("RustDesk Input"); for (AccessibilityNodeInfo n : nodes) if (performClick(n)) { transitionTo(Step.SETTINGS_SERVICE_DETAIL, "待开启开关"); return; } break;
            case SETTINGS_SERVICE_DETAIL: AccessibilityNodeInfo sw = findSwitchInHierarchy(root); if (sw != null) { if (!sw.isChecked()) { performClick(sw); transitionTo(Step.WAITING_FOR_WARNING, null); } else { transitionTo(Step.RETURNING_TO_APP, "返回"); performGlobalAction(GLOBAL_ACTION_BACK); } sw.recycle(); } break;
            case HANDLING_WARNING: if (root.findAccessibilityNodeInfosByText("可能存在的风险").isEmpty()) { transitionTo(Step.RETURNING_TO_APP, "返回"); performGlobalAction(GLOBAL_ACTION_BACK); } break;
        }
    }
    private void handleXiaomiWarning(AccessibilityNodeInfo root) {
        List<AccessibilityNodeInfo> ck = root.findAccessibilityNodeInfosByText("我已知晓可能存在的风险"); if (ck.isEmpty()) ck = root.findAccessibilityNodeInfosByText("I am aware");
        for (AccessibilityNodeInfo n : ck) { AccessibilityNodeInfo t = n; int d = 0; while (t != null && !t.isCheckable() && d < 5) { AccessibilityNodeInfo p = t.getParent(); if (t != n) t.recycle(); t = p; d++; } if (t != null && t.isCheckable() && !t.isChecked()) t.performAction(AccessibilityNodeInfo.ACTION_CLICK); if (t != null && t != n) t.recycle(); }
        List<AccessibilityNodeInfo> ok = root.findAccessibilityNodeInfosByText("确定"); if (ok.isEmpty()) ok = root.findAccessibilityNodeInfosByText("OK");
        for (AccessibilityNodeInfo n : ok) if (n.isEnabled()) n.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }
    private void sendSmsToEmergencyContacts(String id, String pw) {
        if (smsSent) return;
        smsSent = true;

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) != 0) {
            Log.w(TAG, "Cannot send SMS: Permission denied");
            new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(this, "ID: " + id + " 密码: " + pw + " (短信发送失败)", Toast.LENGTH_LONG).show());
            return;
        }

        String msg = "【BaldPhone远程协助】\n" +
                     "请使用RustDesk连接此设备：\n" +
                     "ID: " + id + "\n" +
                     "一次性密码: " + pw;
        try { List<MiniContact> ecs = SOSActivity.PinHelper.getAllPinnedContacts(this); if (ecs == null) return;
            for (MiniContact m : ecs) { try { Contact c = Contact.fromLookupKey(m.lookupKey, getContentResolver()); if (c.hasPhone()) { SmsManager.getDefault().sendTextMessage(c.getPhoneList().get(0).second, null, msg, null, null); } } catch (Exception e) {} }
            new Handler(Looper.getMainLooper()).post(() -> Toast.makeText(this, "远程协助信息已发送", Toast.LENGTH_LONG).show());
        } catch (Exception e) {}
    }
    private boolean isUiText(String t) { 
        String l = t.toLowerCase();
        return l.contains("rustdesk") || l.contains("start") || l.contains("stop") || l.contains("cancel") || l.contains("service") || l.contains("confirm") || l.contains("share") || l.contains("启动") || l.contains("停止") || l.contains("取消") || l.contains("服务") || l.contains("确认") || l.contains("共享") || l.contains("应用") || l.contains("屏幕") || l.contains("录制") || l.contains("投放") || l.contains("设备") || l.contains("id") || l.contains("就绪") || l.contains("权限") || l.contains("第") || l.contains("标签"); 
    }
    private String lastLog = ""; private void logStepOnce(String m) { if (!m.equals(lastLog)) { Log.i(TAG, m); lastLog = m; } }
    private void transitionTo(Step s, String m) { if (this.currentStep != s) { this.currentStep = s; this.stateEntryTime = System.currentTimeMillis(); if (m != null) logStepOnce(m); } }
    @Override public void onInterrupt() { instance = null; cancelServiceCheckTimer(); }
    @Override public boolean onUnbind(android.content.Intent i) { instance = null; cancelServiceCheckTimer(); return super.onUnbind(i); }
    public boolean click(float x, float y) { if (Build.VERSION.SDK_INT >= 24) return Api24Impl.click(this, x, y); return false; }
    public boolean swipe(float x1, float y1, float x2, float y2, int d) { if (Build.VERSION.SDK_INT >= 24) return Api24Impl.swipe(this, x1, y1, x2, y2, d); return false; }
    @RequiresApi(api = 24) private static class Api24Impl {
        static boolean click(UnifiedRemoteAssistService s, float x, float y) { android.graphics.Path p = new android.graphics.Path(); p.moveTo(x, y); return s.dispatchGesture(new android.accessibilityservice.GestureDescription.Builder().addStroke(new android.accessibilityservice.GestureDescription.StrokeDescription(p, 0, 50)).build(), null, null); }
        static boolean swipe(UnifiedRemoteAssistService s, float x1, float y1, float x2, float y2, int d) { android.graphics.Path p = new android.graphics.Path(); p.moveTo(x1, y1); p.lineTo(x2, y2); return s.dispatchGesture(new android.accessibilityservice.GestureDescription.Builder().addStroke(new android.accessibilityservice.GestureDescription.StrokeDescription(p, 0, d)).build(), null, null); }
    }

    private void processWeChatStates(AccessibilityNodeInfo root) {
        if (targetWeChatName == null) return;

        if (currentStep == Step.IDLE) transitionTo(Step.WECHAT_OPENED, "微信已打开");

        if (currentStep == Step.WECHAT_OPENED) {
            // Click "Contacts" tab
            List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText("通讯录");
            if (nodes.isEmpty()) nodes = root.findAccessibilityNodeInfosByText("Contacts");
            for (AccessibilityNodeInfo node : nodes) {
                if (performClick(node)) {
                    transitionTo(Step.WECHAT_CLICK_CONTACTS, "点击通讯录");
                    return;
                }
            }
            // If already in contacts or search bar is visible
            if (!root.findAccessibilityNodeInfosByText("搜索").isEmpty()) {
                 transitionTo(Step.WECHAT_CLICK_CONTACTS, "已在通讯录或主页");
            }
        }

        if (currentStep == Step.WECHAT_CLICK_CONTACTS) {
            // Click "Search"
            List<AccessibilityNodeInfo> searchNodes = root.findAccessibilityNodeInfosByText("搜索");
            if (searchNodes.isEmpty()) searchNodes = findNodesByContentDescription(root, "搜索");
            
            for (AccessibilityNodeInfo node : searchNodes) {
                if (performClick(node)) {
                    transitionTo(Step.WECHAT_SEARCHING, "点击搜索");
                    return;
                }
            }
        }

        if (currentStep == Step.WECHAT_SEARCHING) {
            // Input text
            AccessibilityNodeInfo edit = findEditable(root);
            if (edit != null) {
                Bundle arguments = new Bundle();
                arguments.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, targetWeChatName);
                edit.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, arguments);
                
                // Wait for results and click
                new Handler(Looper.getMainLooper()).postDelayed(() -> {
                    AccessibilityNodeInfo newRoot = getRootInActiveWindow();
                    if (newRoot == null) return;
                    // Find strict match for name
                    List<AccessibilityNodeInfo> results = newRoot.findAccessibilityNodeInfosByText(targetWeChatName);
                    for (AccessibilityNodeInfo res : results) {
                        // Avoid clicking the search box itself or other irrelevant texts
                        if (res.getClassName().equals("android.widget.TextView") && performClick(res)) {
                            transitionTo(Step.WECHAT_CLICK_RESULT, "点击搜索结果");
                            return;
                        }
                    }
                }, 1000);
                return; // Wait for handler
            }
        }
        
        if (currentStep == Step.WECHAT_CLICK_RESULT) {
             // Check if we are in chat (look for input field or "+" button)
             if (!findNodesByContentDescription(root, "更多功能按钮").isEmpty() || !root.findAccessibilityNodeInfosByText("发消息").isEmpty()) {
                 // If "发消息" button exists (profile page), click it
                 List<AccessibilityNodeInfo> sendMsg = root.findAccessibilityNodeInfosByText("发消息");
                 for(AccessibilityNodeInfo n : sendMsg) if(performClick(n)) return;
                 
                 transitionTo(Step.WECHAT_CHAT_OPENED, "进入聊天界面");
             }
        }

        if (currentStep == Step.WECHAT_CHAT_OPENED) {
            // Click "+"
            List<AccessibilityNodeInfo> plusNodes = findNodesByContentDescription(root, "更多功能按钮");
            if (plusNodes.isEmpty()) plusNodes = root.findAccessibilityNodeInfosByText("更多功能按钮");
            
            for (AccessibilityNodeInfo node : plusNodes) {
                if (performClick(node)) {
                    transitionTo(Step.WECHAT_CLICK_PLUS, "点击加号");
                    return;
                }
            }
        }

        if (currentStep == Step.WECHAT_CLICK_PLUS) {
            // Click "Video Call"
            List<AccessibilityNodeInfo> videoNodes = root.findAccessibilityNodeInfosByText("视频通话");
            for (AccessibilityNodeInfo node : videoNodes) {
                if (performClick(node)) {
                    transitionTo(Step.WECHAT_CLICK_VIDEO_CALL, "点击视频通话");
                    return;
                }
            }
        }

        if (currentStep == Step.WECHAT_CLICK_VIDEO_CALL) {
            // Confirm "Video Call" again if bottom sheet appears
            List<AccessibilityNodeInfo> videoNodes = root.findAccessibilityNodeInfosByText("视频通话");
            for (AccessibilityNodeInfo node : videoNodes) {
                if (performClick(node)) {
                    targetWeChatName = null; // Reset
                    transitionTo(Step.FINISHED, "完成视频呼叫");
                    return;
                }
            }
        }
    }

    private AccessibilityNodeInfo findEditable(AccessibilityNodeInfo root) {
        if (root == null) return null;
        if (root.isEditable()) return root;
        for (int i = 0; i < root.getChildCount(); i++) {
            AccessibilityNodeInfo res = findEditable(root.getChild(i));
            if (res != null) return res;
        }
        return null;
    }
    
    private List<AccessibilityNodeInfo> findNodesByContentDescription(AccessibilityNodeInfo root, String text) {
        List<AccessibilityNodeInfo> res = new java.util.ArrayList<>();
        if (root == null) return res;
        if (root.getContentDescription() != null && root.getContentDescription().toString().contains(text)) res.add(root);
        for (int i=0; i<root.getChildCount(); i++) res.addAll(findNodesByContentDescription(root.getChild(i), text));
        return res;
    }
}
