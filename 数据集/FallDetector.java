package com.example.falldetection;

import android.content.Context;
import org.tensorflow.lite.Interpreter;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.Map;

/**
 * 跌倒检测器 - Android端推理类
 *
 * 使用步骤:
 * 1. 加载 TFLite 模型
 * 2. 收集传感器数据 (800个时间步)
 * 3. 提取特征 -> 标准化 -> 推理
 * 4. 根据输出概率判断是否跌倒
 */
public class FallDetector {

    private Interpreter interpreter;
    private float[] featureMean;  // 标准化参数 - mean
    private float[] featureScale; // 标准化参数 - scale (std)

    // 模型输入输出配置
    private static final int INPUT_SIZE = 20;  // 20维特征
    private static final int OUTPUT_SIZE = 2;  // 2分类 (跌倒/非跌倒)
    private static final float FALL_THRESHOLD = 0.9f;  // 跌倒判断阈值

    /**
     * 构造函数 - 加载模型
     */
    public FallDetector(Context context) throws IOException {
        // 1. 加载 TFLite 模型
        MappedByteBuffer modelBuffer = loadModelFile(context);
        interpreter = new Interpreter(modelBuffer);

        // 2. 加载标准化参数 (从训练时保存的 feature_scaler.pkl 提取)
        // 你需要先运行一个Python脚本来获取这些值:
        // import joblib; scaler = joblib.load('feature_scaler.pkl'); print(scaler.mean_); print(scaler.scale_)
        loadStandardizationParams();

        System.out.println("TFLite模型加载成功");
    }

    /**
     * 从 assets 加载模型文件
     */
    private MappedByteBuffer loadModelFile(Context context) throws IOException {
        FileInputStream fileInputStream = new FileInputStream(context.getAssets().openFd("fall_detection_mlp.tflite").getFileDescriptor());
        FileChannel fileChannel = fileInputStream.getChannel();
        long startOffset = context.getAssets().openFd("fall_detection_mlp.tflite").getStartOffset();
        long declaredLength = context.getAssets().openFd("fall_detection_mlp.tflite").getDeclaredLength();
        return fileChannel.map(FileChannel.MapMode.READ_ONLY, startOffset, declaredLength);
    }

    /**
     * 加载标准化参数 (这些值来自训练时的 StandardScaler)
     *
     * 获取方法:
     * Python: import joblib; scaler = joblib.load('feature_scaler.pkl'); print('mean:', scaler.mean_); print('scale:', scaler.scale_)
     */
    private void loadStandardizationParams() {
        // TODO: 这里需要用你训练时实际得到的值替换
        // 示例值 (请用你的真实值替换):
        featureMean = new float[]{
            9.8f, 10.2f, 10.0f, 0.5f, 1.2f,   // Acc part1
            9.7f, 9.9f, 9.8f, 0.3f, 0.8f,     // Acc part2
            500f, 520f, 510f, 2.0f, 50f,      // Gyr part1
            480f, 490f, 485f, 1.5f, 30f       // Gyr part2
        };

        featureScale = new float[]{
            2.5f, 3.0f, 2.8f, 1.0f, 0.5f,     // Acc part1
            2.3f, 2.5f, 2.4f, 0.8f, 0.3f,     // Acc part2
            100f, 120f, 110f, 3.0f, 20f,      // Gyr part1
            90f, 100f, 95f, 2.5f, 15f         // Gyr part2
        };
    }

    /**
     * 预测是否跌倒
     *
     * @param accData 加速度计数据 [800][3]
     * @param gyrData 陀螺仪数据 [800][3]
     * @return true=跌倒, false=非跌倒
     */
    public boolean predictFall(float[][] accData, float[][] gyrData) {
        // 1. 提取特征
        float[] features = FeatureExtractor.extractFeatures(accData, gyrData);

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

        System.out.println(String.format("非跌倒: %.2f%%, 跌倒: %.2f%% -> %s",
            output[0][0] * 100, output[0][1] * 100, isFall ? "FALL!" : "OK"));

        return isFall;
    }

    /**
     * 特征标准化: (x - mean) / scale
     */
    private float[] normalizeFeatures(float[] features) {
        float[] normalized = new float[features.length];
        for (int i = 0; i < features.length; i++) {
            normalized[i] = (features[i] - featureMean[i]) / featureScale[i];
        }
        return normalized;
    }

    /**
     * 释放资源
     */
    public void close() {
        if (interpreter != null) {
            interpreter.close();
        }
    }
}
