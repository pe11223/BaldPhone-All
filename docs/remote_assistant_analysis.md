# 远程协助功能技术分析

## 一、功能流程图

```
┌─────────────────────────────────────────────────────────────────────┐
│                        远程协助完整流程                               │
└─────────────────────────────────────────────────────────────────────┘

用户点击"远程协助"
        │
        ▼
┌───────────────┐
│ RustDesk 已安装?│
└───────┬───────┘
        │
   ┌────┴────┐
   ▼         ▼
  是         否
   │         │
   │         ▼
   │    ┌─────────────┐
   │    │ 提示安装/跳转 │
   │    │ 应用商店      │
   │    └─────────────┘
   │
   ▼
┌─────────────────┐
│ 启动 RustDesk   │
└────────┬────────┘
         │
         ▼
┌─────────────────────┐
│ RustDesk Input      │
│ 无障碍服务已启用?    │
└────────┬────────────┘
         │
    ┌────┴────┐
    ▼         ▼
   是         否
    │         │
    │         ▼
    │    ┌─────────────────────────────┐
    │    │ 跳转无障碍设置 (Pixel流程)   │
    │    │                             │
    │    │ 1. 已下载应用 → RustDesk Input │
    │    │ 2. 点击启用                   │
    │    │ 3. 弹窗点"允许"              │
    │    └──────────────┬──────────────┘
    │                   │
    └───────────┬───────┘
                │
                ▼
┌─────────────────────────────┐
│ 回到 RustDesk               │
│ 点击"启动服务"               │
└──────────────┬──────────────┘
               │
               ▼
┌─────────────────────────────┐
│ 处理警告弹窗 - 点击"确认"    │
└──────────────┬──────────────┘
               │
               ▼
┌─────────────────────────────┐
│ 屏幕共享弹窗:                │
│ 1. 展开列表                  │
│ 2. 选择"共享整个屏幕"        │
│ 3. 点击"共享屏幕"            │
└──────────────┬──────────────┘
               │
               ▼
┌─────────────────────────────┐
│ 读取屏幕上的:                │
│ - RustDesk ID               │
│ - 一次性密码                 │
└──────────────┬──────────────┘
               │
               ▼
┌─────────────────────────────┐
│ 发送短信给紧急联系人:        │
│ "远程协助信息: ID=xxx, 密码=xxx" │
└─────────────────────────────┘
```

---

## 二、技术实现方案

### 方案 A: 无障碍服务自动化 (推荐)

#### 原理
使用 Android AccessibilityService 监听和操作 UI 元素

#### 优点
- 系统原生支持，稳定性好
- 可以读取屏幕文本内容
- 可以模拟点击操作

#### 缺点
- 需要用户手动授权无障碍服务
- 不同 Android 版本 UI 差异大
- 需要针对不同 ROM 适配

#### 核心代码结构

```java
public class RemoteAssistAccessibilityService extends AccessibilityService {

    // 流程状态机
    enum State {
        CHECK_RUSTDESK_INSTALLED,
        LAUNCH_RUSTDESK,
        CHECK_INPUT_CONTROL,
        GOTO_ACCESSIBILITY_SETTINGS,
        ENABLE_RUSTDESK_INPUT,
        START_SERVICE,
        HANDLE_SHARE_SCREEN,
        READ_ID_PASSWORD,
        SEND_SMS
    }

    private State currentState = State.CHECK_RUSTDESK_INSTALLED;

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // 根据当前状态处理不同事件
        switch (currentState) {
            case CHECK_INPUT_CONTROL:
                checkInputControlEnabled();
                break;
            case ENABLE_RUSTDESK_INPUT:
                enableRustDeskInput(event);
                break;
            // ... 其他状态处理
        }
    }

    // 查找并点击 UI 元素
    private void clickElementByText(String text) {
        AccessibilityNodeInfo root = getRootInActiveWindow();
        List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText(text);
        if (!nodes.isEmpty()) {
            nodes.get(0).performAction(AccessibilityNodeInfo.ACTION_CLICK);
        }
    }
}
```

---

### 方案 B: 无障碍 + Intent 混合方案

#### 原理
- 使用 Intent 直接跳转到特定设置页面
- 使用无障碍服务处理弹窗和读取信息

#### 优点
- 减少无障碍服务的复杂度
- 跳转更可靠

#### 关键 Intent

```java
// 跳转到无障碍设置
Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
startActivity(intent);

// 跳转到特定应用的无障碍服务设置 (Android 11+)
Intent intent = new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
intent.putExtra(":settings:fragment_args_key", "com.carriez.flutter_hbb/com.carriez.flutter_hbb.InputService");
startActivity(intent);

// 直接跳转到 RustDesk (如果支持)
Intent intent = getPackageManager().getLaunchIntentForPackage("com.carriez.flutter_hbb");
startActivity(intent);
```

---

## 三、Pixel 系统适配详情

### 无障碍设置页面流程

```
Settings → Accessibility → Installed apps → RustDesk Input → Toggle ON → Allow
```

### UI 元素定位

| 步骤 | 操作 | UI 元素 | 备选定位方式 |
|------|------|---------|-------------|
| 1 | 进入无障碍设置 | - | Intent 跳转 |
| 2 | 找到已下载应用 | "Installed apps" / "已下载的应用" | listview 位置 |
| 3 | 点击 RustDesk Input | "RustDesk Input" | 包名匹配 |
| 4 | 点击启用开关 | "Use RustDesk Input" / "使用 RustDesk Input" | Switch 控件 |
| 5 | 允许弹窗 | "Allow" / "允许" | 系统弹窗按钮 |

### 代码示例

```java
// Pixel 系统启用 RustDesk Input
private void enableRustDeskInputPixel() {
    AccessibilityNodeInfo root = getRootInActiveWindow();
    if (root == null) return;

    // 查找 "RustDesk Input" 文本
    List<AccessibilityNodeInfo> nodes = root.findAccessibilityNodeInfosByText("RustDesk Input");

    if (!nodes.isEmpty()) {
        // 找到父级可点击元素
        AccessibilityNodeInfo clickable = findClickableParent(nodes.get(0));
        if (clickable != null) {
            clickable.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            currentState = State.CLICK_ENABLE_TOGGLE;
        }
    }
}

// 处理启用开关
private void clickEnableToggle() {
    AccessibilityNodeInfo root = getRootInActiveWindow();

    // 查找 Switch 控件
    List<AccessibilityNodeInfo> switches = root.findAccessibilityNodeInfosByViewType("android.widget.Switch");

    for (AccessibilityNodeInfo node : switches) {
        if (node.getText() != null &&
            node.getText().toString().contains("RustDesk")) {
            node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
            break;
        }
    }
}

// 处理权限弹窗
private void handlePermissionDialog() {
    AccessibilityNodeInfo root = getRootInActiveWindow();

    // 查找 "Allow" 按钮
    List<AccessibilityNodeInfo> buttons = root.findAccessibilityNodeInfosByText("Allow");
    if (buttons.isEmpty()) {
        buttons = root.findAccessibilityNodeInfosByText("允许");
    }

    if (!buttons.isEmpty()) {
        buttons.get(0).performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }
}
```

---

## 四、屏幕共享流程适配

### Android 14+ MediaProjection 弹窗

```
┌────────────────────────────────────────┐
│  Share your screen?                    │
│                                        │
│  [App name] wants to record your       │
│  screen.                               │
│                                        │
│  ○ Share a single screen               │
│  ▼ (展开后显示更多选项)                 │
│                                        │
│            [下一步/共享屏幕]            │
└────────────────────────────────────────┘
```

### 处理步骤

```java
private void handleMediaProjectionDialog() {
    AccessibilityNodeInfo root = getRootInActiveWindow();

    // 1. 展开选项列表
    List<AccessibilityNodeInfo> expandBtn = root.findAccessibilityNodeInfosByText("Share a single screen");
    if (!expandBtn.isEmpty()) {
        expandBtn.get(0).performAction(AccessibilityNodeInfo.ACTION_CLICK);
        waitFor(500);
    }

    // 2. 选择 "共享整个屏幕"
    List<AccessibilityNodeInfo> fullScreen = root.findAccessibilityNodeInfosByText("Share entire screen");
    if (fullScreen.isEmpty()) {
        fullScreen = root.findAccessibilityNodeInfosByText("共享整个屏幕");
    }
    if (!fullScreen.isEmpty()) {
        fullScreen.get(0).performAction(AccessibilityNodeInfo.ACTION_CLICK);
        waitFor(300);
    }

    // 3. 点击确认按钮
    List<AccessibilityNodeInfo> shareBtn = root.findAccessibilityNodeInfosByText("Share screen");
    if (shareBtn.isEmpty()) {
        shareBtn = root.findAccessibilityNodeInfosByText("共享屏幕");
    }
    if (!shareBtn.isEmpty()) {
        shareBtn.get(0).performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }
}
```

---

## 五、获取 RustDesk ID 和密码

### 方案 1: 无障碍服务读取文本

```java
private void readRustDeskCredentials() {
    AccessibilityNodeInfo root = getRootInActiveWindow();

    // RustDesk ID 通常是一个 9 位数字
    // 密码是一个 4-6 位数字

    // 查找包含 ID 的元素
    List<AccessibilityNodeInfo> idNodes = root.findAccessibilityNodeInfosByViewId("com.carriez.flutter_hbb:id/tv_id");
    // 或者通过文本模式匹配
    // Pattern: 9位数字

    // 查找包含密码的元素
    List<AccessibilityNodeInfo> pwdNodes = root.findAccessibilityNodeInfosByViewId("com.carriez.flutter_hbb:id/tv_password");

    String id = extractText(idNodes);
    String password = extractText(pwdNodes);

    // 发送短信
    sendEmergencySMS(id, password);
}
```

### 方案 2: OCR 屏幕识别 (备用)

如果无障碍服务无法读取 RustDesk 的 Flutter 渲染内容，可以使用 OCR:

```java
// 使用 ML Kit 或 TensorFlow Lite OCR
private void readWithOCR(Bitmap screenshot) {
    // 调用 OCR 识别
    // 提取 ID 和密码
}
```

---

## 六、发送短信给紧急联系人

```java
private void sendEmergencySMS(String rustDeskId, String password) {
    // 获取紧急联系人
    List<MiniContact> contacts = SOSActivity.PinHelper.getAllPinnedContacts(this);

    String message = getString(R.string.remote_assist_message,
        rustDeskId, password);
    // 内容: "远程协助信息: RustDesk ID: 123456789, 密码: 123456"

    SmsManager smsManager = SmsManager.getDefault();
    // 或 Android 12+: getSystemService(SmsManager.class)

    for (MiniContact contact : contacts) {
        String phone = getPhoneNumber(contact.lookupKey);
        if (phone != null) {
            smsManager.sendTextMessage(phone, null, message, null, null);
        }
    }
}
```

---

## 七、权限需求

| 权限 | 用途 | 必需性 |
|------|------|--------|
| SEND_SMS | 发送紧急短信 | 必需 |
| QUERY_ALL_PACKAGES | 检测 RustDesk 是否安装 | 必需 (Android 11+) |
| 无障碍服务 | UI 自动化 | 必需 |
| FOREGROUND_SERVICE | 后台运行服务 | 必需 |

### AndroidManifest.xml

```xml
<!-- 查询已安装应用 -->
<queries>
    <package android:name="com.carriez.flutter_hbb" />
</queries>

<!-- 无障碍服务声明 -->
<service
    android:name=".services.RemoteAssistAccessibilityService"
    android:exported="false"
    android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE">
    <intent-filter>
        <action android:name="android.accessibilityservice.AccessibilityService" />
    </intent-filter>
    <meta-data
        android:name="android.accessibilityservice"
        android:resource="@xml/remote_assist_accessibility_config" />
</service>
```

---

## 八、风险评估

| 风险 | 等级 | 说明 | 缓解措施 |
|------|------|------|----------|
| 无障碍服务未授权 | 🔴 高 | 用户可能不理解或不授权 | 提供详细引导，检测并提示 |
| Android 版本差异 | 🟡 中 | 不同版本 UI 不同 | 针对 Android 11-14 分别适配 |
| ROM 差异 | 🟡 中 | MIUI/Pixel/其他 | 优先适配 Pixel，逐步扩展 |
| RustDesk 更新 | 🟡 中 | UI 可能变化 | 版本检测，多定位策略 |
| OCR 识别失败 | 🟡 中 | 无法读取 ID/密码 | 手动输入备选方案 |

---

## 九、实施计划

### 第一阶段: 基础框架 (1周)
- [ ] 创建无障碍服务基础框架
- [ ] 实现状态机流程控制
- [ ] 替换主屏地图为远程协助按钮

### 第二阶段: Pixel 适配 (1-2周)
- [ ] 实现检测 RustDesk 安装
- [ ] 实现跳转无障碍设置
- [ ] 实现启用 RustDesk Input
- [ ] 实现启动服务和屏幕共享
- [ ] 实现读取 ID 和密码
- [ ] 实现发送短信

### 第三阶段: 完善和测试 (1周)
- [ ] 错误处理和异常恢复
- [ ] 用户引导界面
- [ ] 真机测试 (Pixel 设备)

### 第四阶段: MIUI 适配 (后续)
- [ ] 分析 MIUI 无障碍设置流程
- [ ] 实现 MIUI 适配代码

---

## 十、备选方案

如果自动化流程过于复杂或不稳定，可以考虑以下简化方案:

### 简化方案: 半自动

1. 点击"远程协助"→ 启动 RustDesk
2. 显示引导弹窗，指导用户手动操作
3. 用户手动完成后，点击"发送给联系人"
4. App 读取剪贴板或让用户输入 ID/密码
5. 发送短信

### 优点
- 实现简单
- 不依赖复杂的无障碍自动化
- 更稳定

### 缺点
- 需要用户手动操作
- 对老年人不够友好

---

## 十一、结论

**技术可行性**: ✅ 可行，但复杂度较高

**推荐方案**:
1. 优先实现**全自动化方案** (无障碍服务)
2. 保留**半自动方案**作为降级选项

**关键依赖**:
- 无障碍服务权限
- RustDesk 预先安装
- 短信发送权限

**建议**:
- 先在 Pixel 设备上开发测试
- 逐步适配其他 ROM
- 提供详细的用户引导
