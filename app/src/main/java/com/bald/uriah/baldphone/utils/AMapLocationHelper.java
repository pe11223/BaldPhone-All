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

import com.amap.api.location.AMapLocation;
import com.amap.api.location.AMapLocationClient;
import com.amap.api.location.AMapLocationClientOption;
import com.amap.api.location.AMapLocationListener;

/**
 * Helper class for AMap (Gaode Maps) location services.
 * Provides location functionality optimized for Chinese environment.
 */
public class AMapLocationHelper implements AMapLocationListener {
    private static final String TAG = "AMapLocationHelper";

    private AMapLocationClient locationClient;
    private AMapLocationClientOption locationOption;
    private LocationCallback callback;
    private Context context;

    public interface LocationCallback {
        void onLocationReceived(double latitude, double longitude, String address);
        void onLocationFailed(int errorCode, String errorMessage);
    }

    public AMapLocationHelper(Context context) {
        this.context = context.getApplicationContext();
        initLocation();
    }

    private void initLocation() {
        try {
            // AMap Privacy Compliance (Required for newer SDK versions)
            AMapLocationClient.updatePrivacyShow(context, true, true);
            AMapLocationClient.updatePrivacyAgree(context, true);

            // Initialize location client
            locationClient = new AMapLocationClient(context);
            locationClient.setLocationListener(this);

            // Configure location options
            locationOption = new AMapLocationClientOption();
            // Set location mode to high accuracy
            locationOption.setLocationMode(AMapLocationClientOption.AMapLocationMode.Hight_Accuracy);
            // Set location interval (milliseconds)
            locationOption.setInterval(60000);
            // Get address information
            locationOption.setNeedAddress(true);
            // Set timeout
            locationOption.setHttpTimeOut(20000);
            // Enable cache
            locationOption.setLocationCacheEnable(true);
            // Set to continuous location
            locationOption.setOnceLocation(false);

            locationClient.setLocationOption(locationOption);

            Log.d(TAG, "AMap location initialized successfully");
        } catch (Exception e) {
            Log.e(TAG, "Failed to initialize AMap location: " + e.getMessage());
        }
    }

    public void setLocationCallback(LocationCallback callback) {
        this.callback = callback;
    }

    public void startLocation() {
        if (locationClient != null) {
            locationClient.startLocation();
            Log.d(TAG, "Started AMap location");
        }
    }

    public void stopLocation() {
        if (locationClient != null) {
            locationClient.stopLocation();
            Log.d(TAG, "Stopped AMap location");
        }
    }

    public void requestSingleLocation() {
        if (locationOption != null && locationClient != null) {
            locationOption.setOnceLocation(true);
            locationClient.setLocationOption(locationOption);
            locationClient.startLocation();
        }
    }

    @Override
    public void onLocationChanged(AMapLocation aMapLocation) {
        if (aMapLocation != null) {
            if (aMapLocation.getErrorCode() == 0) {
                // Location successful
                double latitude = aMapLocation.getLatitude();
                double longitude = aMapLocation.getLongitude();
                String address = aMapLocation.getAddress();

                Log.d(TAG, String.format("Location: lat=%f, lon=%f, address=%s",
                        latitude, longitude, address));

                if (callback != null) {
                    callback.onLocationReceived(latitude, longitude, address);
                }
            } else {
                // Location failed
                int errorCode = aMapLocation.getErrorCode();
                String errorMessage = aMapLocation.getErrorInfo();

                Log.e(TAG, String.format("Location failed: code=%d, msg=%s",
                        errorCode, errorMessage));

                if (callback != null) {
                    callback.onLocationFailed(errorCode, errorMessage);
                }
            }
        }
    }

    public String getLocationString() {
        // This method is for getting last known location as string
        // Will be called from service
        return null;
    }

    public void destroy() {
        if (locationClient != null) {
            locationClient.stopLocation();
            locationClient.onDestroy();
            locationClient = null;
        }
        callback = null;
    }
}
