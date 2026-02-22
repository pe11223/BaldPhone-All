# BaldPhone 新增代码

## 1. Lantern 替代实现 (手电筒控制)

**文件路径**: `app/src/main/java/github/nisrulz/lantern/Lantern.java`

```java
/*
 * Replacement for com.github.nisrulz:lantern library
 * Uses Android native CameraManager API for flashlight control
 */

package github.nisrulz.lantern;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.core.app.ActivityCompat;

public class Lantern {
    private final Context context;
    private final CameraManager cameraManager;
    private String cameraId;
    private boolean torchAvailable = false;
    private boolean torchEnabled = false;

    public Lantern(@NonNull Context context) {
        this.context = context.getApplicationContext();
        this.cameraManager = (CameraManager) this.context.getSystemService(Context.CAMERA_SERVICE);
    }

    @NonNull
    public Lantern observeLifecycle(@NonNull Object lifecycleOwner) {
        // No-op for compatibility with original API
        return this;
    }

    public boolean initTorch() {
        if (cameraManager == null) {
            return false;
        }

        try {
            for (String id : cameraManager.getCameraIdList()) {
                CameraCharacteristics characteristics = cameraManager.getCameraCharacteristics(id);
                Integer facing = characteristics.get(CameraCharacteristics.LENS_FACING);
                if (facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) {
                    Boolean flashAvailable = characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                    if (flashAvailable != null && flashAvailable) {
                        cameraId = id;
                        torchAvailable = true;
                        return true;
                    }
                }
            }
        } catch (CameraAccessException e) {
            e.printStackTrace();
        }
        return false;
    }

    public void enableTorchMode(boolean enable) {
        if (!torchAvailable || cameraId == null || cameraManager == null) {
            return;
        }

        if (ActivityCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                cameraManager.setTorchMode(cameraId, enable);
                torchEnabled = enable;
            }
        } catch (CameraAccessException e) {
            e.printStackTrace();
        }
    }

    public boolean isTorchEnabled() {
        return torchEnabled;
    }

    public boolean isTorchAvailable() {
        return torchAvailable;
    }
}
```

---

## 2. HorizontalDividerItemDecoration 替代实现 (RecyclerView 分割线)

**文件路径**: `app/src/main/java/com/yqritc/recyclerviewflexibledivider/HorizontalDividerItemDecoration.java`

```java
/*
 * Replacement for com.yqritc:recyclerview-flexibledivider library
 * Simple horizontal divider implementation for RecyclerView
 */

package com.yqritc.recyclerviewflexibledivider;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

public class HorizontalDividerItemDecoration extends RecyclerView.ItemDecoration {
    private Drawable divider;
    private int dividerHeight = 1;
    private boolean showAfterLastItem = true;
    private int marginStart = 0;
    private int marginEnd = 0;

    public HorizontalDividerItemDecoration(@NonNull Context context) {
        int[] attrs = new int[]{android.R.attr.listDivider};
        android.content.res.TypedArray ta = context.obtainStyledAttributes(attrs);
        divider = ta.getDrawable(0);
        ta.recycle();
    }

    public HorizontalDividerItemDecoration(@NonNull Context context, int resId) {
        divider = ContextCompat.getDrawable(context, resId);
    }

    @Override
    public void onDraw(@NonNull Canvas canvas, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        int left = parent.getPaddingLeft() + marginStart;
        int right = parent.getWidth() - parent.getPaddingRight() - marginEnd;

        int childCount = showAfterLastItem ? parent.getChildCount() : parent.getChildCount() - 1;

        for (int i = 0; i < childCount; i++) {
            View child = parent.getChildAt(i);
            RecyclerView.LayoutParams params = (RecyclerView.LayoutParams) child.getLayoutParams();

            int top = child.getBottom() + params.bottomMargin;
            int bottom = top + (divider != null ? divider.getIntrinsicHeight() : dividerHeight);

            if (divider != null) {
                divider.setBounds(left, top, right, bottom);
                divider.draw(canvas);
            }
        }
    }

    @Override
    public void getItemOffsets(@NonNull Rect outRect, @NonNull View view, @NonNull RecyclerView parent, @NonNull RecyclerView.State state) {
        int position = parent.getChildAdapterPosition(view);
        int itemCount = state.getItemCount();

        if (showAfterLastItem || position < itemCount - 1) {
            outRect.set(0, 0, 0, divider != null ? divider.getIntrinsicHeight() : dividerHeight);
        } else {
            outRect.set(0, 0, 0, 0);
        }
    }

    public static class Builder {
        private final HorizontalDividerItemDecoration decoration;
        private final Context context;

        public Builder(@NonNull Context context) {
            this.context = context;
            decoration = new HorizontalDividerItemDecoration(context);
        }

        public Builder drawable(@NonNull Drawable drawable) {
            decoration.divider = drawable;
            return this;
        }

        public Builder drawable(int resId) {
            decoration.divider = ContextCompat.getDrawable(context, resId);
            return this;
        }

        public Builder size(int height) {
            decoration.dividerHeight = height;
            return this;
        }

        public Builder showAfterLastItem(boolean show) {
            decoration.showAfterLastItem = show;
            return this;
        }

        public Builder margin(int start, int end) {
            decoration.marginStart = start;
            decoration.marginEnd = end;
            return this;
        }

        public Builder marginResId(int startResId, int endResId) {
            // Simplified implementation
            return this;
        }

        public HorizontalDividerItemDecoration build() {
            return decoration;
        }
    }
}
```

---

## 3. AndroidManifest.xml 包可见性声明 (Android 11+)

**文件路径**: `app/src/main/AndroidManifest.xml`

**修改位置**: 在 `<application>` 标签之前添加

```xml
<!-- Android 11+ package visibility: allow querying installed apps -->
<queries>
    <!-- WeChat -->
    <package android:name="com.tencent.mm" />
    <!-- For querying all launcher apps -->
    <intent>
        <action android:name="android.intent.action.MAIN" />
    </intent>
    <!-- For camera apps -->
    <intent>
        <action android:name="android.media.action.IMAGE_CAPTURE" />
    </intent>
    <!-- For SMS apps -->
    <intent>
        <action android:name="android.intent.action.SENDTO" />
        <data android:scheme="smsto" />
    </intent>
</queries>
```

**说明**:
- Android 11 (API 30) 开始，应用默认无法看到其他已安装应用
- 必须在 `<queries>` 中声明需要查询的包或 Intent
- 微信包名 `com.tencent.mm` 需要显式声明才能被 `PackageManager` 检测到
- 同时添加了相机、短信、桌面应用的 Intent 查询，确保应用列表功能正常

---

## 4. 更新后的 BaldPhone.java (ACRA 初始化)

**文件路径**: `app/src/main/java/com/bald/uriah/baldphone/BaldPhone.java`

主要更改: 简化 ACRA 初始化以适配 5.11.x API

```java
@Override
protected void attachBaseContext(final Context base) {
    super.attachBaseContext(base);
    // ACRA 5.11.x simple initialization
    ACRA.init(this);

    Thread.setDefaultUncaughtExceptionHandler(
            new BaldUncaughtExceptionHandler(this, Thread.getDefaultUncaughtExceptionHandler())
    );
}
```

---

---

## 5. 跌倒检测功能 (新增)

### 5.1 FallDetectionService.java - 跌倒检测服务

**文件路径**: `app/src/main/java/com/bald/uriah/baldphone/services/FallDetectionService.java`

**功能说明**:
- 使用 TensorFlow Lite ML 模型进行精确跌倒检测
- 结合加速度计和陀螺仪传感器数据
- 使用高德地图 (AMap) 提供位置服务
- 检测到跌倒后触发25秒倒计时，用户可取消
- 无响应时自动发送紧急短信给联系人

**核心逻辑**:
```java
public class FallDetectionService extends Service implements SensorEventListener {
    // ML Model parameters
    private static final int SAMPLE_RATE_HZ = 40;  // 40Hz 采样率
    private static final int WINDOW_SIZE_SECONDS = 20;  // 20秒窗口
    private static final int TOTAL_SAMPLES = 800;  // 800个样本

    // Simple threshold detection (fallback)
    private static final float SIMPLE_FALL_THRESHOLD = 25.0f;

    // Countdown
    private static final long COUNTDOWN_DURATION = 25000; // 25秒倒计时

    // 传感器数据缓冲区
    private ConcurrentLinkedQueue<float[]> accBuffer;
    private ConcurrentLinkedQueue<float[]> gyrBuffer;

    // ML检测逻辑
    private void analyzeWithMLModel() {
        float[][] accData = bufferToArray(accBuffer, TOTAL_SAMPLES);
        float[][] gyrData = bufferToArray(gyrBuffer, TOTAL_SAMPLES);
        MLFallDetector.FallPredictionResult result = mlFallDetector.predictFall(accData, gyrData);
        if (result.isFall) {
            onPotentialFall();
        }
    }
}
```

---

### 5.2 MLFallDetector.java - ML 跌倒检测器

**文件路径**: `app/src/main/java/com/bald/uriah/baldphone/utils/MLFallDetector.java`

**功能说明**:
- 加载 TensorFlow Lite 模型 (`fall_detection_mlp.tflite`)
- 对传感器数据进行特征提取和标准化
- 输出跌倒概率判断

**核心代码**:
```java
public class MLFallDetector {
    private static final int INPUT_SIZE = 20;  // 20维特征
    private static final float FALL_THRESHOLD = 0.85f;  // 85%阈值

    public FallPredictionResult predictFall(float[][] accData, float[][] gyrData) {
        // 1. 提取特征
        float[] features = FallFeatureExtractor.extractFeatures(accData, gyrData);
        // 2. 标准化
        float[] normalizedFeatures = normalizeFeatures(features);
        // 3. TFLite推理
        interpreter.run(inputBuffer, output);
        // 4. 返回结果
        float fallProbability = output[0][1];
        return new FallPredictionResult(fallProbability > FALL_THRESHOLD, fallProbability);
    }
}
```

---

### 5.3 FallFeatureExtractor.java - 特征提取器

**文件路径**: `app/src/main/java/com/bald/uriah/baldphone/utils/FallFeatureExtractor.java`

**功能说明**:
- 从800个时间步的传感器数据中提取20维特征向量
- 特征包括: max, mean, median, kurtosis, variance
- 数据分为动作期(前2/3)和静止期(后1/3)分别提取

**核心代码**:
```java
public class FallFeatureExtractor {
    private static final int SAMPLE_COUNT = 800; // 20秒 * 40Hz
    private static final int FEATURE_COUNT = 20; // 20维特征

    public static float[] extractFeatures(float[][] accData, float[][] gyrData) {
        float[] features = new float[20];
        float[] accMag = calculateMagnitude(accData);
        float[] gyrMag = calculateMagnitude(gyrData);

        // 分割为动作期和静止期
        int splitPoint = (int) (totalLen * 2.0 / 3.0);

        // 加速度计特征 (10个) + 陀螺仪特征 (10个)
        System.arraycopy(getStatFeatures(accPart1), 0, features, 0, 5);
        System.arraycopy(getStatFeatures(accPart2), 0, features, 5, 5);
        System.arraycopy(getStatFeatures(gyrPart1), 0, features, 10, 5);
        System.arraycopy(getStatFeatures(gyrPart2), 0, features, 15, 5);

        return features;
    }

    private static float[] getStatFeatures(float[] data) {
        return new float[]{getMax(data), getMean(data), getMedian(data),
                          getKurtosis(data, mean, variance), getVariance(data, mean)};
    }
}
```

---

### 5.4 AMapLocationHelper.java - 高德地图定位助手

**文件路径**: `app/src/main/java/com/bald/uriah/baldphone/utils/AMapLocationHelper.java`

**功能说明**:
- 封装高德地图定位SDK
- 提供持续定位和单次定位功能
- 获取经纬度和地址信息

**核心代码**:
```java
public class AMapLocationHelper implements AMapLocationListener {
    public interface LocationCallback {
        void onLocationReceived(double latitude, double longitude, String address);
        void onLocationFailed(int errorCode, String errorMessage);
    }

    public void startLocation() {
        locationClient.startLocation();
    }

    @Override
    public void onLocationChanged(AMapLocation aMapLocation) {
        if (aMapLocation.getErrorCode() == 0) {
            callback.onLocationReceived(
                aMapLocation.getLatitude(),
                aMapLocation.getLongitude(),
                aMapLocation.getAddress()
            );
        }
    }
}
```

---

### 5.5 FallAlertDialogActivity.java - 跌倒警报对话框

**文件路径**: `app/src/main/java/com/bald/uriah/baldphone/services/FallAlertDialogActivity.java`

**功能说明**:
- 检测到跌倒时显示全屏警报
- 显示25秒倒计时
- 播放警报铃声
- 用户点击"我没事"取消紧急响应

**核心代码**:
```java
public class FallAlertDialogActivity extends AppCompatActivity {
    private static final long COUNTDOWN_DURATION = 25000;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // 显示在锁屏之上
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED |
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);

        startAlarm();
        startCountdown();
    }

    private void onUserConfirmedOkay() {
        stopAlarm();
        startService(FallDetectionService.getCancelIntent(this));
        finish();
    }
}
```

---

### 5.6 相关依赖 (build.gradle)

```groovy
// AMap Location SDK (Gaode Maps)
implementation 'com.amap.api:location:6.4.5'

// TensorFlow Lite for fall detection ML model
implementation 'org.tensorflow:tensorflow-lite:2.14.0'
implementation 'org.tensorflow:tensorflow-lite-support:0.4.4'
```

---

### 5.7 相关字符串资源 (values-zh/strings.xml)

```xml
<!-- Fall Detection -->
<string name="fall_detection">跌倒检测</string>
<string name="fall_detection_notification_desc">正在监测可能的跌倒</string>
<string name="fall_detection_active">跌倒检测已开启</string>
<string name="fall_detection_monitoring">正在监测可能的跌倒...</string>
<string name="fall_alert_title">检测到跌倒！</string>
<string name="fall_alert_message">系统检测到可能发生了跌倒。如果您没事，请点击下方按钮。如果无响应，将通知紧急联系人。</string>
<string name="fall_alert_urgent">5秒后将启动紧急响应！</string>
<string name="i_am_okay">我没事</string>
<string name="fall_emergency_message">紧急情况：检测到跌倒。位置：%s。请立即查看此人情况。</string>
<string name="location_unknown">位置未知</string>
```

---

### 5.8 布局文件 (activity_fall_alert.xml)

**文件路径**: `app/src/main/res/layout/activity_fall_alert.xml`

**UI元素**:
- `title_text`: "检测到跌倒！" 标题
- `countdown_text`: 25秒倒计时显示
- `message_text`: 警告信息
- `im_okay_button`: "我没事" 按钮

---

## 修改文件列表

| 文件路径 | 修改内容 |
|---------|---------|
| `app/src/main/java/github/nisrulz/lantern/Lantern.java` | 手电筒控制（替代 lantern 库）- 新增 |
| `app/src/main/java/com/yqritc/recyclerviewflexibledivider/HorizontalDividerItemDecoration.java` | RecyclerView 分割线（替代 recyclerview-flexibledivider 库）- 新增 |
| `app/src/main/AndroidManifest.xml` | 添加 `<queries>` 声明 (Android 11+ 包可见性) - 修改 |
| `app/src/main/java/com/bald/uriah/baldphone/services/FallDetectionService.java` | 跌倒检测后台服务 - 新增 |
| `app/src/main/java/com/bald/uriah/baldphone/utils/MLFallDetector.java` | ML跌倒检测器 - 新增 |
| `app/src/main/java/com/bald/uriah/baldphone/utils/FallFeatureExtractor.java` | 特征提取器 - 新增 |
| `app/src/main/java/com/bald/uriah/baldphone/utils/AMapLocationHelper.java` | 高德地图定位助手 - 新增 |
| `app/src/main/java/com/bald/uriah/baldphone/services/FallAlertDialogActivity.java` | 跌倒警报对话框 - 新增 |
| `app/src/main/res/layout/activity_fall_alert.xml` | 跌倒警报布局 - 新增 |
| `app/build.gradle` | 添加 TensorFlow Lite 和高德地图依赖 - 修改 |
| `app/src/main/res/values-zh/strings.xml` | 添加跌倒检测中文字符串 - 修改 |
| `MODIFICATION_REPORT.md` | 项目修改报告 |
| `NEW_Code.md` | 新增代码文档 |

---

## 6. 远程协助功能 (RustDesk 集成) - 新增

### 6.1 功能概述

将主屏地图按钮替换为远程协助按钮，点击后自动配置 RustDesk 并获取连接信息发送给紧急联系人。

### 6.2 核心文件

| 文件 | 路径 | 功能 |
|------|------|------|
| RemoteAssistAccessibilityService | services/RemoteAssistAccessibilityService.java | 无障碍服务，自动化 UI 操作 |
| RemoteAssistManager | utils/RemoteAssistManager.java | 远程协助管理器 |
| RemoteAssistActivity | activities/RemoteAssistActivity.java | 远程协助界面 |
| remote_assist_accessibility_config | res/xml/remote_assist_accessibility_config.xml | 无障碍服务配置 |

### 6.3 自动化流程

```
1. 启动 RustDesk
2. 检查 RustDesk Input 无障碍服务
   └─ 未启用 → 跳转无障碍设置
       └─ Pixel: 已下载应用 → RustDesk Input → 启用 → 允许
3. 回到 RustDesk
4. 点击"启动服务" → 确认警告
5. 屏幕共享弹窗 → 共享整个屏幕 → 确认
6. 读取 ID 和一次性密码
7. 发送短信给紧急联系人
```

### 6.4 关键代码

```java
// RemoteAssistAccessibilityService - 状态机
public enum State {
    IDLE, LAUNCH_RUSTDESK, CHECK_INPUT_CONTROL,
    GOTO_ACCESSIBILITY_SETTINGS, FIND_RUSTDESK_INPUT,
    ENABLE_RUSTDESK_INPUT, ALLOW_PERMISSION_DIALOG,
    RETURN_TO_RUSTDESK, START_SERVICE, CONFIRM_WARNING,
    HANDLE_SHARE_SCREEN, SELECT_ENTIRE_SCREEN,
    CONFIRM_SHARE_SCREEN, READ_CREDENTIALS, COMPLETE
}

// 启动流程
RemoteAssistManager manager = new RemoteAssistManager(context);
manager.startRemoteAssist();
```

### 6.5 依赖

- RustDesk 需预先安装 (`com.carriez.flutter_hbb`)
- 需要启用 BaldPhone 无障碍服务
- 需要短信发送权限

### 6.6 Android 版本适配

| 版本 | 状态 |
|------|------|
| Pixel (Android 16) | ✅ 优先适配 |
| MIUI | 🔲 待开发 |

### 6.7 修改的文件

- `fragment_home_page2.xml` - 地图按钮改为远程协助
- `HomePage2.java` - 点击事件改为启动 RemoteAssistActivity
- `AndroidManifest.xml` - 添加 RustDesk 包名查询、无障碍服务、Activity 声明
- `strings.xml` / `strings.xml (zh)` - 添加远程协助相关字符串

---

## 7. 家庭相册功能 (新增)

### 7.1 功能概述

家庭相册功能允许老年人通过 WebDAV 云存储与家人共享照片。支持扫码加入家庭、照片轮播、预览相册、查看大图等功能。

### 7.2 核心文件

| 文件 | 路径 | 功能 |
|------|------|------|
| Family | model/Family.java | 家庭数据模型 |
| PhotoMetadata | model/PhotoMetadata.java | 照片元数据模型 |
| WebDavConfig | webdav/WebDavConfig.java | WebDAV 配置模型 |
| WebDavClient | webdav/WebDavClient.java | WebDAV 客户端封装 |
| FamilyAlbumManager | util/FamilyAlbumManager.java | 家庭相册管理器 |
| QrCodeScanner | qrcode/QrCodeScanner.java | 二维码扫描和解析 |
| QrCodeGenerator | qrcode/QrCodeGenerator.java | 二维码生成 |
| FamilyAlbumView | views/home/FamilyAlbumView.java | 主屏家庭相册视图 |
| FamilyAlbumSettingsActivity | activities/FamilyAlbumSettingsActivity.java | 家庭相册设置页 |
| FamilyAlbumPreviewActivity | activities/FamilyAlbumPreviewActivity.java | 相册预览页 (网格) |
| PhotoViewActivity | activities/PhotoViewActivity.java | 大图查看页 |
| PhotoSliderAdapter | adapter/PhotoSliderAdapter.java | 照片轮播适配器 |
| PhotoGridAdapter | adapter/PhotoGridAdapter.java | 照片网格适配器 |
| FamilyDao | db/FamilyDao.java | 家庭数据库 DAO |
| FamilyDatabase | db/FamilyDatabase.java | Room 数据库 |

### 7.3 JSON 配置格式

支持简单格式（推荐）:
```json
{
  "url": "https://dav.jianguoyun.com/dav/家庭相册/",
  "user": "your_email@example.com",
  "pass": "your_app_password"
}
```

也支持复杂格式:
```json
{
  "type": "family_album",
  "version": 1,
  "familyId": "unique-id",
  "familyName": "我的家庭",
  "webDav": {
    "url": "https://dav.jianguoyun.com/dav/",
    "username": "your_email@example.com",
    "password": "your_app_password"
  },
  "albumPath": "家庭相册"
}
```

### 7.4 功能流程

```
主屏家庭相册视图
    ├── 无家庭 → 欢迎页面 (扫码/手动配置)
    └── 有家庭 → 照片轮播
         ├── 长按图片 → 查看大图
         ├── 左上角设置 → 家庭相册设置页
         └── 右上角切换 → 切换家庭

家庭相册设置页
    ├── 预览 → 照片网格预览
    ├── 设为默认
    └── 退出家庭

相册预览页
    └── 点击图片 → 全屏查看大图
```

### 7.5 关键代码

#### WebDavConfig.fromJson - JSON 解析
```java
public static WebDavConfig fromJson(JSONObject json) throws JSONException {
    // 支持简单格式 {"url": "...", "user": "...", "pass": "..."}
    if (json.has("url") && json.has("user") && json.has("pass")) {
        String url = json.getString("url");
        String username = json.getString("user");
        String password = json.getString("pass");
        // 保持原始 URL 不变
        return new WebDavConfig(url, username, password, albumPath);
    }
    // 复杂格式...
}
```

#### WebDavClient.listPhotos - 照片列表获取
```java
public List<PhotoMetadata> listPhotos() {
    String albumUrl = config.getAlbumUrl();
    List<DavResource> resources = sardine.list(albumUrl);

    for (DavResource resource : resources) {
        // 构建正确的图片 URL
        String serverUrl = extractServerUrl(config.getUrl());
        photo.setUrl(serverUrl + resource.getPath());
    }
}
```

#### PhotoSliderAdapter - 长按查看大图
```java
holder.imageView.setOnLongClickListener(v -> {
    Intent intent = new Intent(context, PhotoViewActivity.class);
    intent.putExtra(PhotoViewActivity.EXTRA_PHOTO_URL, photo.getUrl());
    intent.putExtra(PhotoViewActivity.EXTRA_FAMILY_ID, family.getFamilyId());
    context.startActivity(intent);
    return true;
});
```

### 7.6 依赖

```groovy
// WebDAV 客户端
implementation 'com.thegrizzlylabs:sardine-android:0.8'

// 二维码扫描
implementation 'com.journeyapps:zxing-android-embedded:4.3.0'
implementation 'com.google.zxing:core:3.5.2'

// 图片加载 (Glide 已有)
```

### 7.7 布局文件

| 文件 | 功能 |
|------|------|
| family_album_view.xml | 主屏家庭相册视图 |
| activity_family_album_settings.xml | 设置页布局 |
| activity_family_album_preview.xml | 预览页布局 (网格) |
| activity_photo_view.xml | 大图查看页布局 |
| item_family.xml | 家庭列表项布局 |
| item_photo_slider.xml | 轮播项布局 |

### 7.8 主屏视频按钮改为家庭相册

**fragment_home_page1.xml**:
```xml
<com.bald.uriah.baldphone.views.FirstPageAppIcon
    android:id="@+id/bt_videos"
    app:__src="@drawable/family_album_on_background"
    app:__text="@string/family_album" />
```

**HomePage1.java**:
```java
// 点击事件改为打开 FamilyAlbumSettingsActivity
setupButton(BPrefs.CUSTOM_VIDEOS_KEY, bt_family_album,
    v -> homeScreen.startActivity(new Intent(homeScreen, FamilyAlbumSettingsActivity.class)));
```

### 7.9 修改的文件列表

| 文件路径 | 修改内容 |
|---------|---------|
| model/Family.java | 家庭数据模型 - 新增 |
| model/PhotoMetadata.java | 照片元数据模型 - 新增 |
| webdav/WebDavConfig.java | WebDAV 配置，支持简单 JSON 格式 - 新增/修改 |
| webdav/WebDavClient.java | WebDAV 客户端，修复 URL 构建 - 新增/修改 |
| util/FamilyAlbumManager.java | 家庭相册管理器 - 新增 |
| qrcode/QrCodeScanner.java | 二维码扫描，支持简单格式 - 新增/修改 |
| qrcode/QrCodeGenerator.java | 二维码生成 - 新增 |
| views/home/FamilyAlbumView.java | 主屏视图，长按查看大图 - 新增/修改 |
| activities/FamilyAlbumSettingsActivity.java | 设置页，添加预览按钮 - 新增/修改 |
| activities/FamilyAlbumPreviewActivity.java | 预览页 - 新增 |
| activities/PhotoViewActivity.java | 大图查看页 - 新增 |
| adapter/PhotoSliderAdapter.java | 轮播适配器 - 新增 |
| adapter/PhotoGridAdapter.java | 网格适配器 - 新增 |
| db/FamilyDao.java | 数据库 DAO - 新增 |
| db/FamilyDatabase.java | Room 数据库 - 新增 |
| fragment_home_page1.xml | 视频按钮改为家庭相册 - 修改 |
| family_album_view.xml | 主屏视图布局 - 新增/修改 |
| item_family.xml | 添加预览按钮 - 修改 |
| activity_family_album_preview.xml | 预览页布局 - 新增 |
| activity_photo_view.xml | 大图查看页布局 - 新增 |
| drawable/family_album_on_background.xml | 家庭相册图标 - 新增 |
| drawable/back_white.xml | 白色返回箭头 - 新增 |
| values/strings.xml | 添加家庭相关字符串 - 修改 |
| values-zh/strings.xml | 添加中文翻译 - 修改 |
| AndroidManifest.xml | 添加新 Activity，竖屏配置 - 修改 |
