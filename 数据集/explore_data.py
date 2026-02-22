"""
探索 FallAllD 数据集结构
"""
import pickle
import numpy as np

# 1. 读取活动信息
print("=" * 60)
print("读取 activity_info.pkl...")
print("=" * 60)
with open('activity_info.pkl', 'rb') as f:
    activity_info = pickle.load(f)

print("\n活动类型映射:")
for act_id, act_name in activity_info.items():
    print(f"  ID {act_id}: {act_name}")

# 2. 读取主数据集
print("\n" + "=" * 60)
print("读取 FallAllD_40SamplesPerSec_ActivityIdsFiltered.pkl...")
print("=" * 60)
with open('FallAllD_40SamplesPerSec_ActivityIdsFiltered.pkl', 'rb') as f:
    data = pickle.load(f)

print(f"\n数据类型: {type(data)}")
print(f"数据键: {data.keys() if isinstance(data, dict) else 'N/A'}")

# 3. 分析数据结构
import pandas as pd

if isinstance(data, pd.DataFrame):
    print("\n数据集是 DataFrame 格式")
    print(f"数据形状: {data.shape}")
    print(f"\n列名:")
    print(data.columns.tolist())
    print(f"\n前5行数据:")
    print(data.head())
    print(f"\n数据类型:")
    print(data.dtypes)
    print(f"\n数据描述:")
    print(data.describe())

    # 检查是否有活动ID列
    if 'activity_id' in data.columns:
        print(f"\n活动ID分布:")
        print(data['activity_id'].value_counts().sort_index())

    # 检查是否有传感器数据列
    sensor_cols = [col for col in data.columns if 'acc' in col.lower() or 'gyr' in col.lower() or 'accel' in col.lower() or 'gyro' in col.lower()]
    if sensor_cols:
        print(f"\n传感器相关列: {sensor_cols}")

elif isinstance(data, dict):
    print("\n数据集结构:")
    for key, value in data.items():
        if isinstance(value, dict):
            print(f"\n  [{key}] (字典类型)")
            for sub_key, sub_value in value.items():
                if isinstance(sub_value, np.ndarray):
                    print(f"    - {sub_key}: {sub_value.shape} (dtype: {sub_value.dtype})")
                else:
                    print(f"    - {sub_key}: {type(sub_value)}")
        elif isinstance(value, np.ndarray):
            print(f"  {key}: {value.shape} (dtype: {value.dtype})")
        else:
            print(f"  {key}: {type(value)}")

    # 4. 查看第一个样本的详细信息
    print("\n" + "=" * 60)
    print("第一个样本详情:")
    print("=" * 60)

    # 假设数据是按活动ID组织的
    for act_id in list(data.keys())[:3]:  # 只看前3个活动
        print(f"\n活动 ID: {act_id}")
        act_data = data[act_id]

        if isinstance(act_data, dict):
            # 可能包含 'trial_1', 'trial_2' 等
            for trial_key in list(act_data.keys())[:1]:  # 只看第一个trial
                trial_data = act_data[trial_key]
                print(f"  Trial: {trial_key}")

                if isinstance(trial_data, dict):
                    for sensor_key, sensor_data in trial_data.items():
                        if isinstance(sensor_data, np.ndarray):
                            print(f"    {sensor_key}: shape={sensor_data.shape}, dtype={sensor_data.dtype}")
                            # 显示前几行数据
                            print(f"      前3行数据:\n{sensor_data[:3]}")

                        elif isinstance(sensor_data, dict):
                            print(f"    {sensor_key}:")
                            for k, v in sensor_data.items():
                                if isinstance(v, np.ndarray):
                                    print(f"      {k}: shape={v.shape}")
                                else:
                                    print(f"      {k}: {v}")

print("\n" + "=" * 60)
print("数据探索完成")
print("=" * 60)
