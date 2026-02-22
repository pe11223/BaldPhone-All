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

import android.content.Context;
import android.util.Log;

import org.tensorflow.lite.Interpreter;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.FloatBuffer;

/**
 * 跌倒检测器 - 使用 TensorFlow Lite ML 模型
 *
 * 使用步骤:
 * 1. 加载 TFLite 模型
 * 2. 收集传感器数据 (800个时间步, 20秒 @ 40Hz)
 * 3. 提取特征 -> 标准化 -> 推理
 * 4. 根据输出概率判断是否跌倒
 */
public class MLFallDetector {
    private static final String TAG = "MLFallDetector";

    private Interpreter interpreter;
    private float[] featureMean;  // 标准化参数 - mean
    private float[] featureScale; // 标准化参数 - scale (std)

    // 模型输入输出配置
    private static final int INPUT_SIZE = 20;  // 20维特征
    private static final int OUTPUT_SIZE = 2;  // 2分类 (跌倒/非跌倒)
    private static final float FALL_THRESHOLD = 0.85f;  // 跌倒判断阈值
    private static final String MODEL_FILE = "fall_detection_mlp.tflite";

    private boolean isInitialized = false;

    /**
     * 构造函数 - 加载模型
     */
    public MLFallDetector(Context context) {
        try {
            // 1. 加载 TFLite 模型
            MappedByteBuffer modelBuffer = loadModelFile(context);
            Interpreter.Options options = new Interpreter.Options();
            options.setNumThreads(4);
            interpreter = new Interpreter(modelBuffer, options);

            // 2. 加载标准化参数 (从 scaler_params.json)
            loadStandardizationParams();

            isInitialized = true;
            Log.d(TAG, "TFLite模型加载成功");
        } catch (Exception e) {
            Log.e(TAG, "Failed to load TFLite model: " + e.getMessage());
            isInitialized = false;
            interpreter = null;
        }
    }

    /**
     * 从 assets 加载模型文件
     */
    private MappedByteBuffer loadModelFile(Context context) throws IOException {
        FileInputStream fileInputStream = new FileInputStream(
                context.getAssets().openFd(MODEL_FILE).getFileDescriptor());
        FileChannel fileChannel = fileInputStream.getChannel();
        long startOffset = context.getAssets().openFd(MODEL_FILE).getStartOffset();
        long declaredLength = context.getAssets().openFd(MODEL_FILE).getDeclaredLength();
        return fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength);
    }

    /**
     * 加载标准化参数 (这些值来自训练时的 StandardScaler)
     * 从 scaler_params.json 中提取的实际值
     */
    private void loadStandardizationParams() {
        // 从 scaler_params.json 提取的实际值
        featureMean = new float[]{
            10913.231f, 4216.599f, 4080.965f, 31.226f, 1466716.355f,
            6249.799f, 4183.403f, 4083.935f, 17.143f, 1058355.638f,
            4502.198f, 651.693f, 433.715f, 10.444f, 661956.278f,
            1754.149f, 498.612f, 423.040f, 6.594f, 271290.566f
        };

        featureScale = new float[]{
            5984.228f, 369.677f, 227.826f, 46.518f, 3171362.786f,
            3400.718f, 372.220f, 238.490f, 27.336f, 3387085.568f,
            3482.390f, 579.539f, 568.483f, 16.318f, 1221364.631f,
            2218.926f, 650.555f, 597.641f, 15.220f, 799283.840f
        };
    }

    /**
     * 预测是否跌倒
     *
     * @param accData 加速度计数据 [800][3]
     * @param gyrData 陀螺仪数据 [800][3]
     * @return FallPredictionResult 包含是否跌倒和置信度
     */
    public FallPredictionResult predictFall(float[][] accData, float[][] gyrData) {
        if (!isInitialized || interpreter == null) {
            Log.e(TAG, "Model not initialized");
            return new FallPredictionResult(false, 0.0f);
        }

        try {
            // 1. 提取特征
            float[] features = FallFeatureExtractor.extractFeatures(accData, gyrData);

            // 2. 标准化 (z-score normalization)
            float[] normalizedFeatures = normalizeFeatures(features);

            // 3. TFLite推理
            float[][] output = new float[1][OUTPUT_SIZE];
            FloatBuffer inputBuffer = FloatBuffer.wrap(normalizedFeatures);

            // 运行模型
            interpreter.run(inputBuffer, output);

            // 4. 解析结果
            float fallProbability = output[0][1];  // [0]=非跌倒概率, [1]=跌倒概率
            boolean isFall = fallProbability > FALL_THRESHOLD;

            Log.d(TAG, String.format("预测结果: 非跌倒=%.2f%%, 跌倒=%.2f%% -> %s",
                    output[0][0] * 100, output[0][1] * 100, isFall ? "跌倒!" : "正常"));

            return new FallPredictionResult(isFall, fallProbability);
        } catch (Exception e) {
            Log.e(TAG, "Prediction failed: " + e.getMessage());
            return new FallPredictionResult(false, 0.0f);
        }
    }

    /**
     * 简单预测接口 - 仅使用加速度计数据
     * 当没有陀螺仪数据时使用
     */
    public FallPredictionResult predictFallAccOnly(float[][] accData) {
        // 使用加速度计数据，陀螺仪数据设为0
        float[][] gyrData = new float[accData.length][3];
        return predictFall(accData, gyrData);
    }

    /**
     * 特征标准化: (x - mean) / scale
     */
    private float[] normalizeFeatures(float[] features) {
        float[] normalized = new float[features.length];
        for (int i = 0; i < features.length; i++) {
            if (featureScale[i] != 0) {
                normalized[i] = (features[i] - featureMean[i]) / featureScale[i];
            } else {
                normalized[i] = 0;
            }
        }
        return normalized;
    }

    /**
     * 释放资源
     */
    public void close() {
        if (interpreter != null) {
            interpreter.close();
            interpreter = null;
        }
        isInitialized = false;
    }

    public boolean isInitialized() {
        return isInitialized;
    }

    /**
     * 预测结果类
     */
    public static class FallPredictionResult {
        public final boolean isFall;
        public final float confidence;

        public FallPredictionResult(boolean isFall, float confidence) {
            this.isFall = isFall;
            this.confidence = confidence;
        }
    }
}
