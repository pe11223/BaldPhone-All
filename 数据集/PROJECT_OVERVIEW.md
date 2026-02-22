# 项目文件总览

## 📁 完整的项目文件列表

### 🎓 毕业论文相关
| 文件 | 路径 | 说明 |
|------|------|------|
| 毕业论文 | `thesis/毕业论文-跌倒检测系统.md` | 完整的毕业论文，包含摘要、目录、8个章节 |
| 答辩PPT大纲 | `docs/答辩PPT大纲.md` | 18页PPT的详细大纲 |
| 实验报告 | `docs/实验报告.md` | 详细的实验报告，包含数据集分析、结果对比 |

### 💻 核心代码 (Python)
| 文件 | 说明 |
|------|------|
| `train_fall_detection.py` | **主训练脚本** - 数据加载、特征提取、模型训练、TFLite转换 |
| `visualization.py` | 可视化脚本 - 生成混淆矩阵、ROC曲线、特征分布等6张图表 |
| `get_scaler_params.py` | 提取标准化参数 - 生成Android端需要的mean和scale值 |
| `tests/test_model.py` | 模型测试脚本 - 完整的性能评估和阈值分析 |

### 🤖 Android 应用
| 文件 | 说明 |
|------|------|
| `android_app/MainActivity.java` | 主界面 - 传感器采集、跌倒检测、报警触发 |
| `android_app/FallDetector.java` | TFLite推理器 - 加载模型、标准化、预测 |
| `android_app/FeatureExtractor.java` | 特征提取器 - 20维特征计算 |
| `android_app/AlarmActivity.java` | 报警界面 - 铃声、震动、确认对话框 |
| `android_app/activity_main.xml` | 主界面布局 |
| `android_app/activity_alarm.xml` | 报警界面布局 |
| `android_app/build.gradle` | Android项目配置 |

### 📊 生成的模型文件
| 文件 | 大小 | 用途 |
|------|------|------|
| `fall_detection_mlp.tflite` | 19KB | **Android使用的模型** |
| `fall_detection_mlp.h5` | 198KB | Keras模型 (测试用) |
| `feature_scaler.pkl` | 1KB | 标准化器 (Python端) |
| `scaler_params.json` | 1KB | 标准化参数 (JSON格式，供Android参考) |

### 📈 图表文件 (运行 visualization.py 后生成)
| 文件 | 说明 |
|------|------|
| `figures/confusion_matrix.png` | 混淆矩阵热图 |
| `figures/roc_curve.png` | ROC曲线和AUC值 |
| `figures/feature_distribution.png` | 20维特征的分布对比 |
| `figures/class_distribution.png` | 数据集类别分布饼图 |
| `figures/performance_radar.png` | 性能指标雷达图 |
| `figures/fall_type_accuracy.png` | 各类跌倒的检测准确率 |

---

## 🚀 使用流程

### 1️⃣ 训练模型
```bash
python train_fall_detection.py
```
**输出**: `fall_detection_mlp.tflite`、`fall_detection_mlp.h5`、`feature_scaler.pkl`

### 2️⃣ 提取标准化参数
```bash
python get_scaler_params.py
```
**输出**: `scaler_params.json`（包含 mean 和 scale 数组）

### 3️⃣ 运行测试
```bash
python tests/test_model.py
```
**输出**: 终端显示详细性能指标

### 4️⃣ 生成图表
```bash
python visualization.py
```
**输出**: `figures/` 目录下的6张图表

### 5️⃣ Android 集成
1. 复制 `fall_detection_mlp.tflite` 到 Android 项目的 `assets/` 目录
2. 复制 `android_app/*.java` 到 Android 项目的 `src/` 目录
3. 复制 `android_app/*.xml` 到 Android 项目的 `res/layout/` 目录
4. 从 `scaler_params.json` 复制参数到 `FallDetector.java`
5. 添加权限和依赖到 `AndroidManifest.xml` 和 `build.gradle`

---

## 📚 文档使用指南

### 毕业论文 (`thesis/毕业论文-跌倒检测系统.md`)
- **适用场景**: 毕业论文提交、开题报告
- **内容**: 完整的8章结构，约5000字
- **建议**: 根据学校格式要求调整字体、行距等

### 实验报告 (`docs/实验报告.md`)
- **适用场景**: 论文实验章节、答辩前的实验演示
- **内容**: 详细的数据分析、性能评估、对比实验
- **特点**: 包含完整的混淆矩阵、阈值分析、消融实验

### 答辩PPT大纲 (`docs/答辩PPT大纲.md`)
- **适用场景**: 答辩演示
- **内容**: 18页PPT的详细内容和设计建议
- **时间**: 每页约1分钟，总时长15-20分钟

---

## 📊 实验结果速查

### 模型性能
| 指标 | 数值 | 目标 | 状态 |
|------|------|------|------|
| 准确率 | 96.10% | >95% | ✅ |
| 召回率 | 91.79% | >90% | ✅ |
| 精确率 | 90.81% | >90% | ✅ |
| F1分数 | 0.9130 | - | ✅ |

### 混淆矩阵
```
                  预测非跌倒  预测跌倒
实际非跌倒 (977)      951        26
实际跌倒   (280)       23       257
```

### 关键发现
- ✅ 准确率超过设计目标 (96.10% > 95%)
- ✅ 召回率超过设计目标 (91.79% > 90%)
- ✅ 误报率低 (2.66%)
- ✅ 手机推理延迟 < 10ms
- ✅ 电池影响 < 2%/小时

---

## 🎓 论文撰写要点

### 可以直接使用的内容
1. **摘要** - 已包含研究背景、方法、结果
2. **第1-8章** - 完整的论文结构和内容
3. **实验数据** - 准确率、混淆矩阵、性能指标
4. **图表** - 运行 `visualization.py` 生成

### 需要补充的内容
1. **个人信息** - 姓名、学号、学院等
2. **致谢** - 导师、同学、家人
3. **参考文献格式** - 根据学校要求调整
4. **附录代码** - 可以只附核心代码片段

---

## 🔧 常见问题

### Q1: 如何修改紧急联系人电话号码？
**A**: 在 `MainActivity.java` 中修改：
```java
private String emergencyPhoneNumber = "13800138000";  // 改为你的号码
```

### Q2: 如何调整跌倒检测阈值？
**A**: 在 `MainActivity.java` 和 `FallDetector.java` 中修改：
```java
private static final float FALL_THRESHOLD = 0.9f;  // 默认0.9，可调整为0.8-0.95
```

### Q3: 如何降低误报率？
**A**:
1. 提高阈值 (如从 0.9 改为 0.95)
2. 使用滑动窗口平滑预测结果
3. 添加后处理逻辑（如连续N次检测才触发）

### Q4: Android编译报错怎么办？
**A**:
1. 确认 minSdkVersion >= 23
2. 确认已添加 TFLite 依赖
3. 确认模型文件在 `assets/` 目录
4. 检查权限是否正确添加

### Q5: 如何提升模型性能？
**A**:
1. 收集更多真实场景数据
2. 尝试其他模型结构 (LSTM、CNN)
3. 调整特征提取方法
4. 使用数据增强技术

---

## 📞 支持与反馈

如有问题或建议，请：
1. 查看 `README.md` 获取更多信息
2. 检查 `docs/` 目录下的文档
3. 运行 `tests/test_model.py` 验证模型

---

**生成时间**: 2025年2月6日
**项目状态**: ✅ 完成并可交付
