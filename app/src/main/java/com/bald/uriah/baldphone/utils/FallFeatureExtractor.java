/*
 * Copyright 2019 Uriah Shaul Mandel
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.bald.uriah.baldphone.utils;

import java.util.Arrays;

/**
 * 特征提取工具类 - Android端
 *
 * 对应论文 Section II.C - Stage I 的特征提取方法
 * 必须与训练脚本中的 extract_features() 函数保持一致
 */
public class FallFeatureExtractor {

    private static final int SAMPLE_COUNT = 800; // 800个时间步 (20秒 * 40Hz)
    private static final int FEATURE_COUNT = 20; // 20维特征向量

    /**
     * 从传感器数据中提取20维特征向量
     *
     * @param accData 加速度计数据, 格式: float[800][3] (800个时间步, 每步x,y,z)
     * @param gyrData 陀螺仪数据, 格式: float[800][3]
     * @return 20维特征数组
     */
    public static float[] extractFeatures(float[][] accData, float[][] gyrData) {
        float[] features = new float[FEATURE_COUNT];

        // 1. 计算合量 (magnitude)
        float[] accMag = calculateMagnitude(accData);
        float[] gyrMag = calculateMagnitude(gyrData);

        // 2. 分割数据为两段 (前2/3为动作期, 后1/3为静止期)
        int totalLen = accMag.length;
        int splitPoint = (int) (totalLen * 2.0 / 3.0);

        if (splitPoint >= totalLen) splitPoint = totalLen - 1;
        if (splitPoint <= 0) splitPoint = 1;

        // 3. 提取加速度计特征 (10个)
        float[] accPart1 = subarray(accMag, 0, splitPoint);
        float[] accPart2 = subarray(accMag, splitPoint, totalLen);

        System.arraycopy(getStatFeatures(accPart1), 0, features, 0, 5);
        System.arraycopy(getStatFeatures(accPart2), 0, features, 5, 5);

        // 4. 提取陀螺仪特征 (10个)
        float[] gyrPart1 = subarray(gyrMag, 0, splitPoint);
        float[] gyrPart2 = subarray(gyrMag, splitPoint, totalLen);

        System.arraycopy(getStatFeatures(gyrPart1), 0, features, 10, 5);
        System.arraycopy(getStatFeatures(gyrPart2), 0, features, 15, 5);

        return features;
    }

    /**
     * 计算合量: sqrt(x^2 + y^2 + z^2)
     */
    private static float[] calculateMagnitude(float[][] data) {
        float[] magnitude = new float[data.length];
        for (int i = 0; i < data.length; i++) {
            float x = data[i][0];
            float y = data[i][1];
            float z = data[i][2];
            magnitude[i] = (float) Math.sqrt(x * x + y * y + z * z);
        }
        return magnitude;
    }

    /**
     * 提取5个统计特征: max, mean, median, kurtosis, variance
     */
    private static float[] getStatFeatures(float[] data) {
        if (data.length == 0) {
            return new float[]{0, 0, 0, 0, 0};
        }

        float max = getMax(data);
        float mean = getMean(data);
        float median = getMedian(data);
        float variance = getVariance(data, mean);
        float kurtosis = getKurtosis(data, mean, variance);

        return new float[]{max, mean, median, kurtosis, variance};
    }

    // ==================== 统计函数实现 ====================

    private static float getMax(float[] data) {
        float max = data[0];
        for (float v : data) {
            if (v > max) max = v;
        }
        return max;
    }

    private static float getMean(float[] data) {
        float sum = 0;
        for (float v : data) {
            sum += v;
        }
        return sum / data.length;
    }

    private static float getMedian(float[] data) {
        float[] sorted = data.clone();
        Arrays.sort(sorted);

        int mid = sorted.length / 2;
        if (sorted.length % 2 == 0) {
            return (sorted[mid - 1] + sorted[mid]) / 2.0f;
        } else {
            return sorted[mid];
        }
    }

    private static float getVariance(float[] data, float mean) {
        float sum = 0;
        for (float v : data) {
            float diff = v - mean;
            sum += diff * diff;
        }
        return sum / data.length;
    }

    private static float getKurtosis(float[] data, float mean, float variance) {
        if (variance == 0) return 0;

        float sum = 0;
        for (float v : data) {
            float diff = v - mean;
            sum += (float) Math.pow(diff, 4);
        }

        float n = data.length;
        float kurtosis = (sum / n) / (variance * variance) - 3.0f;  // 减3得到excess kurtosis
        return kurtosis;
    }

    private static float[] subarray(float[] array, int start, int end) {
        float[] result = new float[end - start];
        System.arraycopy(array, start, result, 0, end - start);
        return result;
    }

    public static int getSampleCount() {
        return SAMPLE_COUNT;
    }

    public static int getFeatureCount() {
        return FEATURE_COUNT;
    }
}
