/*
 * Copyright 2025 BaldPhone Project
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

package com.bald.uriah.baldphone.familyalbum.qrcode;

import android.graphics.Bitmap;

import com.bald.uriah.baldphone.familyalbum.model.Family;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.qrcode.QRCodeWriter;

import java.util.HashMap;
import java.util.Map;

/**
 * Utility class for generating QR code images.
 */
public class QrCodeGenerator {
    private static final String TAG = "QrCodeGenerator";

    /**
     * Generate a QR code bitmap for a family.
     *
     * @param family  The family to generate QR code for
     * @param size    The size of the QR code in pixels
     * @return Bitmap of the QR code, or null if generation fails
     */
    public static Bitmap generateQrCode(Family family, int size) {
        String content = QrCodeScanner.generateQrContent(family);
        if (content == null) {
            return null;
        }
        return generateQrCode(content, size);
    }

    /**
     * Generate a QR code bitmap from content string.
     *
     * @param content The content to encode
     * @param size    The size of the QR code in pixels
     * @return Bitmap of the QR code, or null if generation fails
     */
    public static Bitmap generateQrCode(String content, int size) {
        try {
            QRCodeWriter writer = new QRCodeWriter();
            Map<EncodeHintType, Object> hints = new HashMap<>();
            hints.put(EncodeHintType.MARGIN, 1);
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");

            com.google.zxing.common.BitMatrix bitMatrix = writer.encode(
                    content,
                    BarcodeFormat.QR_CODE,
                    size,
                    size,
                    hints
            );

            int width = bitMatrix.getWidth();
            int height = bitMatrix.getHeight();
            int[] pixels = new int[width * height];

            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    pixels[y * width + x] = bitMatrix.get(x, y) ? 0xFF000000 : 0xFFFFFFFF;
                }
            }

            return Bitmap.createBitmap(pixels, 0, width, width, height, Bitmap.Config.ARGB_8888);
        } catch (WriterException e) {
            return null;
        }
    }
}
