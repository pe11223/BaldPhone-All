"""
提取标准化参数用于Android端

运行此脚本后，将输出的 mean_ 和 scale_ 数组复制到 FallDetector.java 的 loadStandardizationParams() 方法中
"""

import joblib
import json

# 加载标准化器
scaler = joblib.load('feature_scaler.pkl')

print("=" * 70)
print("标准化参数 (用于Android端)")
print("=" * 70)

print("\n1. featureMean 数组 (共20个值):")
print("-" * 70)
mean_values = scaler.mean_.tolist()
print("featureMean = new float[]{")
for i in range(0, 20, 5):
    chunk = mean_values[i:i+5]
    formatted = ", ".join([f"{v:.2f}f" for v in chunk])
    if i + 5 < 20:
        print(f"    {formatted},   // 特征 {i+1}-{i+5}")
    else:
        print(f"    {formatted}      // 特征 {i+1}-{i+5}")
print("};")

print("\n2. featureScale 数组 (共20个值):")
print("-" * 70)
scale_values = scaler.scale_.tolist()
print("featureScale = new float[]{")
for i in range(0, 20, 5):
    chunk = scale_values[i:i+5]
    formatted = ", ".join([f"{v:.2f}f" for v in chunk])
    if i + 5 < 20:
        print(f"    {formatted},   // 特征 {i+1}-{i+5}")
    else:
        print(f"    {formatted}      // 特征 {i+1}-{i+5}")
print("};")

# 保存为JSON文件（方便读取）
params = {
    "mean": mean_values,
    "scale": scale_values
}

with open('scaler_params.json', 'w') as f:
    json.dump(params, f, indent=2)

print("\n" + "=" * 70)
print("参数已保存到: scaler_params.json")
print("=" * 70)

# 打印每个特征的含义
print("\n特征对应关系:")
print("-" * 70)
feature_names = [
    "Acc_动作段_Max", "Acc_动作段_Mean", "Acc_动作段_Median", "Acc_动作段_Kurtosis", "Acc_动作段_Variance",
    "Acc_静止段_Max", "Acc_静止段_Mean", "Acc_静止段_Median", "Acc_静止段_Kurtosis", "Acc_静止段_Variance",
    "Gyr_动作段_Max", "Gyr_动作段_Mean", "Gyr_动作段_Median", "Gyr_动作段_Kurtosis", "Gyr_动作段_Variance",
    "Gyr_静止段_Max", "Gyr_静止段_Mean", "Gyr_静止段_Median", "Gyr_静止段_Kurtosis", "Gyr_静止段_Variance"
]

for i, name in enumerate(feature_names):
    print(f"  [{i:2d}] {name:20s} mean={mean_values[i]:10.2f}  scale={scale_values[i]:10.2f}")
