import pickle
import numpy as np

with open('FallAllD_40SamplesPerSec_ActivityIdsFiltered.pkl', 'rb') as f:
    df = pickle.load(f)

print("前3行数据:")
for idx in range(min(3, len(df))):
    row = df.iloc[idx]
    print(f"\n=== 第 {idx} 行 ===")
    print(f"ActivityID: {row['ActivityID']}")
    print(f"Acc 类型: {type(row['Acc'])}")
    print(f"Acc shape: {row['Acc'].shape}")

    acc = row['Acc']
    if isinstance(acc, np.ndarray):
        print(f"Acc shape: {acc.shape}")
        print(f"Acc 前2个数据点:\n{acc[:2]}")

    gyr = row['Gyr']
    if isinstance(gyr, np.ndarray):
        print(f"Gyr shape: {gyr.shape}")
        print(f"Gyr 前2个数据点:\n{gyr[:2]}")
