import pickle
import pandas as pd
import numpy as np

# 加载过滤后的主力数据
with open('FallAllD_40SamplesPerSec_ActivityIdsFiltered.pkl', 'rb') as f:
    data = pickle.load(f)

# 探索结构（关键！根据输出调整后续代码）
print("数据类型:", type(data))
if isinstance(data, list):
    print("样本数量:", len(data))
    print("第一个样本的键:", data[0].keys() if isinstance(data[0], dict) else "非字典")
    if 'sensor_data' in data[0]:
        print("传感器数据示例:\n", data[0]['sensor_data'].head(3))
        print("标签字段示例:", {k:v for k,v in data[0].items() if 'label' in k.lower() or 'activity' in k.lower()})