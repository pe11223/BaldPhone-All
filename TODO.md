# BaldPhone TODO

## 进行中的任务

### 家庭相册功能 - 基础版本完成
- [x] 创建数据库模型 (Family, PhotoMetadata, FamilyAlbum)
- [x] 实现 WebDAV 客户端 (使用 sardine-android)
- [x] 实现二维码扫描功能 (使用 ZXing)
- [x] 创建 FamilyAlbumView 替换 NotesView
- [x] 实现照片轮播 (使用 ViewPager2)
- [x] 支持多家庭切换
- [x] 添加 WebDAV 手动配置界面
- [x] 添加家庭相册设置界面
- [x] 编译通过
- [ ] WebDAV 真机测试
- [ ] 二维码扫描测试
- [ ] 照片轮播性能优化
- [ ] 添加默认云服务支持

### 远程协助功能 (RustDesk 集成) - 基础版本完成
- [x] 创建无障碍服务基础框架
- [x] 实现状态机流程控制
- [x] 替换主屏地图为远程协助按钮
- [x] 实现检测 RustDesk 安装状态
- [x] 收集 Pixel Android 16 截图
- [x] 根据截图更新 UI 元素匹配
- [x] Pixel 系统: 无障碍设置流程
- [x] Pixel 系统: 屏幕共享流程
- [x] 编译通过
- [ ] Pixel 系统: 真机测试和调试
- [ ] 完善发送短信给紧急联系人
- [ ] 错误处理和异常恢复
- [ ] 用户引导界面优化

### 跌倒检测功能
- [ ] 在真实设备上测试跌倒检测准确率
- [ ] 优化跌倒检测阈值，降低误报率
- [ ] 收集更多真实场景数据改进模型

### 测试验证
- [ ] 在 Android 12+ 设备上测试通知权限
- [ ] 测试手电筒功能（新的 Lantern 实现）
- [ ] 测试 RecyclerView 分割线显示
- [ ] 测试 YouTube 视频播放
- [ ] 测试 RTL 布局支持
- [ ] 测试高德地图定位功能
- [ ] 测试家庭相册 WebDAV 连接

## 待完成的功能

### 优化建议
- [ ] 添加更多单元测试和 UI 测试
- [ ] 优化电池消耗（跌倒检测后台服务）
- [ ] 家庭相册后台同步（使用 WorkManager）

### 可选改进
- [ ] 考虑使用 Kotlin 重构代码
- [ ] 考虑使用 Jetpack Compose 替代传统布局
- [ ] 添加跌倒历史记录功能
- [ ] 添加健康数据统计功能
- [ ] 添加家庭相册离线缓存

## 已完成

- [x] 升级 Gradle 5.4.1 → 8.6
- [x] 升级 AGP 3.5.3 → 8.4.0
- [x] 升级 compileSdk/targetSdk 29 → 34
- [x] 升级 Java 1.8 → 17
- [x] 创建 Lantern 本地替代实现
- [x] 创建 HorizontalDividerItemDecoration 本地替代实现
- [x] 修复 Android 12+ exported 属性
- [x] 修复 Android 13+ registerReceiver SecurityException
- [x] 修复 Android 11+ 外部存储权限
- [x] 修复权限检查无限循环问题
- [x] 集成 TensorFlow Lite 跌倒检测
- [x] 添加跌倒检测测试模式
- [x] 集成高德地图定位
- [x] 将 WhatsApp 替换为微信
- [x] 本地化：仅保留英文和简体中文
- [x] 家庭相册：替换笔记页面

## 项目状态

| 功能 | 状态 |
|------|------|
| 构建系统 | ✅ 完成 |
| 版本适配 | ✅ 完成 |
| 跌倒检测 | ✅ 基本完成 |
| 高德定位 | ✅ 完成 |
| 本地化 | ✅ 完成 |
| 家庭相册 | ✅ 基本完成 |
| 远程协助 | ✅ 基本完成 |

---
最后更新: 2025-02-20
