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

import android.os.Build;
import android.text.TextUtils;

/**
 * Utility class for device and system detection.
 */
public class DeviceUtils {

    private static Boolean isMiui = null;
    private static Boolean isEmui = null;
    private static Boolean isOnePlus = null;

    /**
     * Check if the device is running MIUI (Xiaomi)
     */
    public static boolean isMiui() {
        if (isMiui != null) {
            return isMiui;
        }

        // Check MIUI version property
        String miuiVersion = getSystemProperty("ro.miui.ui.version.name");
        isMiui = !TextUtils.isEmpty(miuiVersion);

        // Also check manufacturer
        if (!isMiui) {
            String manufacturer = Build.MANUFACTURER.toLowerCase();
            isMiui = manufacturer.contains("xiaomi") || manufacturer.contains("redmi");
        }

        return isMiui;
    }

    /**
     * Check if the device is running EMUI (Huawei)
     */
    public static boolean isEmui() {
        if (isEmui != null) {
            return isEmui;
        }

        String emuiVersion = getSystemProperty("ro.build.version.emui");
        isEmui = !TextUtils.isEmpty(emuiVersion);

        return isEmui;
    }

    /**
     * Check if the device is OnePlus
     */
    public static boolean isOnePlus() {
        if (isOnePlus != null) {
            return isOnePlus;
        }

        String manufacturer = Build.MANUFACTURER.toLowerCase();
        isOnePlus = manufacturer.contains("oneplus");

        return isOnePlus;
    }

    /**
     * Check if the device is running a custom ROM (Pixel-like experience)
     * This includes Pixel devices and AOSP-based ROMs
     */
    public static boolean isPixelLike() {
        return !isMiui() && !isEmui();
    }

    /**
     * Get the device type for accessibility service handling
     */
    public static DeviceType getDeviceType() {
        if (isMiui()) {
            return DeviceType.MIUI;
        } else if (isEmui()) {
            return DeviceType.EMUI;
        } else {
            return DeviceType.PIXEL;
        }
    }

    /**
     * Get system property using reflection
     */
    private static String getSystemProperty(String key) {
        try {
            Class<?> clazz = Class.forName("android.os.SystemProperties");
            java.lang.reflect.Method method = clazz.getMethod("get", String.class);
            return (String) method.invoke(null, key);
        } catch (Exception e) {
            return "";
        }
    }

    /**
     * Device type enum for different accessibility handling
     */
    public enum DeviceType {
        MIUI,       // Xiaomi devices with MIUI
        EMUI,       // Huawei devices with EMUI
        PIXEL       // Pixel and AOSP-based devices
    }
}
