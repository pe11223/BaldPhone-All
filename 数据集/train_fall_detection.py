"""
跌倒检测 MLP 模型训练脚本
基于论文: Real-Time Fall Detection Using Smartphone Accelerometers
数据集: FallAllD (40Hz采样率)
"""

import pickle
import numpy as np
import pandas as pd
import tensorflow as tf
from tensorflow.keras import layers, models, optimizers
from sklearn.model_selection import train_test_split
from sklearn.preprocessing import StandardScaler
from sklearn.metrics import classification_report, confusion_matrix
import warnings
warnings.filterwarnings('ignore')

# ============================================================
# 1. 数据加载与预处理
# ============================================================
print("=" * 70)
print("步骤 1/6: 加载数据集")
print("=" * 70)

# 加载数据
with open('FallAllD_40SamplesPerSec_ActivityIdsFiltered.pkl', 'rb') as f:
    df = pickle.load(f)

print(f"数据集大小: {df.shape}")
print(f"列名: {df.columns.tolist()}")

# 定义跌倒类型 (ActivityID 101-135)
FALL_IDS = range(101, 136)
# 定义日常活动类型 (ActivityID 1-100)
ADL_IDS = range(1, 101)

# ============================================================
# 2. 特征提取函数 (论文 Section II.C - Stage I)
# ============================================================
print("\n" + "=" * 70)
print("步骤 2/6: 提取特征 (20维特征向量)")
print("=" * 70)

def extract_features(sensor_data):
    """
    从传感器数据中提取论文中描述的20个特征

    论文方法:
    - 将3秒窗口分为两段: 0-2秒 (动作发生期) 和 2-3秒 (静止期)
    - 每段提取5个统计特征: max, mean, median, kurtosis, variance
    - 加速度计和陀螺仪各提取10个特征，共20个

    Args:
        sensor_data: 字典格式 {'acc': [[x,y,z],...], 'gyr': [[x,y,z],...]}

    Returns:
        features: 20维numpy数组
    """
    # 计算合量 (magnitude)
    acc = np.array(sensor_data['acc'])
    gyr = np.array(sensor_data['gyr'])

    # 计算合量: sqrt(x^2 + y^2 + z^2)
    acc_mag = np.sqrt(acc[:, 0]**2 + acc[:, 1]**2 + acc[:, 2]**2)
    gyr_mag = np.sqrt(gyr[:, 0]**2 + gyr[:, 1]**2 + gyr[:, 2]**2)

    # 提取特征的函数
    def get_stat_features(data_segment):
        """提取5个统计特征"""
        from scipy import stats
        return np.array([
            np.max(data_segment),           # Max
            np.mean(data_segment),          # Mean
            np.median(data_segment),        # Median
            stats.kurtosis(data_segment),   # Kurtosis
            np.var(data_segment)            # Variance
        ])

    # 分割数据为两段
    total_len = len(acc_mag)
    split_point = int(total_len * 2 / 3)  # 前2/3为动作期，后1/3为静止期

    # 避免分割点越界
    if split_point >= total_len:
        split_point = total_len - 1
    if split_point <= 0:
        split_point = 1

    acc_part1 = acc_mag[:split_point]
    acc_part2 = acc_mag[split_point:]
    gyr_part1 = gyr_mag[:split_point]
    gyr_part2 = gyr_mag[split_point:]

    # 提取20个特征
    features = []

    # 加速度计特征 (10个)
    if len(acc_part1) > 0:
        features.extend(get_stat_features(acc_part1))
    else:
        features.extend([0] * 5)

    if len(acc_part2) > 0:
        features.extend(get_stat_features(acc_part2))
    else:
        features.extend([0] * 5)

    # 陀螺仪特征 (10个)
    if len(gyr_part1) > 0:
        features.extend(get_stat_features(gyr_part1))
    else:
        features.extend([0] * 5)

    if len(gyr_part2) > 0:
        features.extend(get_stat_features(gyr_part2))
    else:
        features.extend([0] * 5)

    return np.array(features)

# ============================================================
# 3. 处理数据并提取特征
# ============================================================
print("\n正在提取特征...")

X = []  # 特征矩阵
y = []  # 标签

fall_count = 0
adl_count = 0

for idx, row in df.iterrows():
    activity_id = row['ActivityID']
    acc_data = row['Acc']
    gyr_data = row['Gyr']

    # 检查数据有效性 - 兼容 list 和 numpy array
    if isinstance(acc_data, np.ndarray) and isinstance(gyr_data, np.ndarray):
        # 数据已经是正确的格式
        pass
    elif isinstance(acc_data, list) and isinstance(gyr_data, list):
        # 转换为 numpy array
        acc_data = np.array(acc_data)
        gyr_data = np.array(gyr_data)
    else:
        # 数据格式不正确，跳过
        continue

    # 检查数据长度
    if acc_data.shape[0] < 10 or gyr_data.shape[0] < 10:
        continue

    # 提取特征
    try:
        sensor_dict = {'acc': acc_data, 'gyr': gyr_data}
        features = extract_features(sensor_dict)

        # 检查特征是否包含NaN或Inf
        if np.any(np.isnan(features)) or np.any(np.isinf(features)):
            continue

        X.append(features)

        # 标签: 1 = 跌倒, 0 = 非跌倒
        if activity_id in FALL_IDS:
            y.append(1)
            fall_count += 1
        else:
            y.append(0)
            adl_count += 1

    except Exception as e:
        print(f"处理第 {idx} 行时出错: {e}")
        continue

X = np.array(X)
y = np.array(y)

print(f"\n特征提取完成!")
print(f"  有效样本数: {len(X)}")
print(f"  特征维度: {X.shape[1]}")
print(f"  跌倒样本: {fall_count}")
print(f"  日常活动样本: {adl_count}")
print(f"  类别比例 - 跌倒: {fall_count/len(y)*100:.1f}%, 非跌倒: {adl_count/len(y)*100:.1f}%")

# ============================================================
# 4. 数据集划分
# ============================================================
print("\n" + "=" * 70)
print("步骤 3/6: 划分数据集")
print("=" * 70)

# 划分训练集和测试集 (80% 训练, 20% 测试)
X_train, X_test, y_train, y_test = train_test_split(
    X, y, test_size=0.2, random_state=42, stratify=y
)

# 数据标准化 (重要!)
scaler = StandardScaler()
X_train_scaled = scaler.fit_transform(X_train)
X_test_scaled = scaler.transform(X_test)

print(f"训练集大小: {X_train_scaled.shape}")
print(f"测试集大小: {X_test_scaled.shape}")

# ============================================================
# 5. 构建 MLP 模型 (论文 Table III)
# ============================================================
print("\n" + "=" * 70)
print("步骤 4/6: 构建 MLP 模型")
print("=" * 70)

def build_fall_detection_mlp():
    """
    构建论文中描述的 MLP 模型

    结构 (Table III):
    - Input: 20 features
    - Dense 1: 128 neurons + ReLU + Dropout(10%)
    - Dense 2: 64 neurons + ReLU + Dropout(5%)
    - Dense 3: 32 neurons + ReLU
    - Output: 2 neurons (Fall/Non-Fall) + Softmax
    """
    model = models.Sequential(name="Fall_Detection_MLP_Paper")

    # 输入层
    model.add(layers.InputLayer(input_shape=(20,), name="Input_20Features"))

    # 第一隐藏层: 128神经元 + ReLU + Dropout(10%)
    model.add(layers.Dense(128, activation='relu', name="Dense_128"))
    model.add(layers.Dropout(0.1, name="Dropout_10"))

    # 第二隐藏层: 64神经元 + ReLU + Dropout(5%)
    model.add(layers.Dense(64, activation='relu', name="Dense_64"))
    model.add(layers.Dropout(0.05, name="Dropout_5"))

    # 第三隐藏层: 32神经元 + ReLU
    model.add(layers.Dense(32, activation='relu', name="Dense_32"))

    # 输出层: 2神经元 + Softmax
    model.add(layers.Dense(2, activation='softmax', name="Output_Binary"))

    return model

model = build_fall_detection_mlp()

print("\n模型结构:")
model.summary()

# 编译模型
model.compile(
    optimizer=optimizers.Adam(learning_rate=0.001),
    loss='sparse_categorical_crossentropy',
    metrics=['accuracy']
)

# ============================================================
# 6. 训练模型
# ============================================================
print("\n" + "=" * 70)
print("步骤 5/6: 训练模型")
print("=" * 70)

history = model.fit(
    X_train_scaled, y_train,
    validation_split=0.2,
    epochs=50,
    batch_size=32,
    verbose=1,
    callbacks=[
        tf.keras.callbacks.EarlyStopping(
            monitor='val_loss',
            patience=10,
            restore_best_weights=True
        ),
        tf.keras.callbacks.ReduceLROnPlateau(
            monitor='val_loss',
            factor=0.5,
            patience=5,
            min_lr=1e-6
        )
    ]
)

# ============================================================
# 7. 评估模型
# ============================================================
print("\n" + "=" * 70)
print("步骤 6/6: 评估模型性能")
print("=" * 70)

# 测试集评估
test_loss, test_acc = model.evaluate(X_test_scaled, y_test, verbose=0)
print(f"\n测试集准确率: {test_acc*100:.2f}%")
print(f"测试集损失: {test_loss:.4f}")

# 详细分类报告
y_pred = np.argmax(model.predict(X_test_scaled), axis=1)
print("\n分类报告:")
print(classification_report(y_test, y_pred, target_names=['Non-Fall', 'Fall']))

# 混淆矩阵
cm = confusion_matrix(y_test, y_pred)
print("\n混淆矩阵:")
print("              预测非跌倒  预测跌倒")
print(f"实际非跌倒:     {cm[0][0]:6d}    {cm[0][1]:6d}")
print(f"实际跌倒:       {cm[1][0]:6d}    {cm[1][1]:6d}")

# 计算关键指标
tn, fp, fn, tp = cm.ravel()
sensitivity = tp / (tp + fn) if (tp + fn) > 0 else 0  # 召回率 (跌倒检测率)
specificity = tn / (tn + fp) if (tn + fp) > 0 else 0  # 特异性
precision = tp / (tp + fp) if (tp + fp) > 0 else 0     # 精确率
f1_score = 2 * (precision * sensitivity) / (precision + sensitivity) if (precision + sensitivity) > 0 else 0

print(f"\n关键指标:")
print(f"  敏感度 (Sensitivity/Recall): {sensitivity*100:.2f}% - 跌倒检测率")
print(f"  特异性 (Specificity):         {specificity*100:.2f}%")
print(f"  精确率 (Precision):           {precision*100:.2f}%")
print(f"  F1分数:                       {f1_score:.4f}")

# ============================================================
# 8. 导出模型
# ============================================================
print("\n" + "=" * 70)
print("导出模型")
print("=" * 70)

# 保存 Keras 模型
model.save('fall_detection_mlp.h5')
print("[OK] Keras模型已保存: fall_detection_mlp.h5")

# 保存标准化器 (用于Android端预处理)
import joblib
joblib.dump(scaler, 'feature_scaler.pkl')
print("[OK] 标准化器已保存: feature_scaler.pkl")

# 转换为 TFLite
converter = tf.lite.TFLiteConverter.from_keras_model(model)
converter.optimizations = [tf.lite.Optimize.DEFAULT]
tflite_model = converter.convert()

with open('fall_detection_mlp.tflite', 'wb') as f:
    f.write(tflite_model)
print("[OK] TFLite模型已保存: fall_detection_mlp.tflite")

print("\n" + "=" * 70)
print("训练完成!")
print("=" * 70)
print("\n使用说明:")
print("1. 将 'fall_detection_mlp.tflite' 复制到 Android 项目的 assets 目录")
print("2. 将 'feature_scaler.pkl' 用于理解标准化参数 (mean_, scale_)")
print("3. 在 Android 端使用相同的特征提取方法")
