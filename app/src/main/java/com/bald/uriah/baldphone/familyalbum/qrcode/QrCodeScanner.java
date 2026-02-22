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

import android.content.Intent;

import com.bald.uriah.baldphone.familyalbum.model.Family;
import com.bald.uriah.baldphone.familyalbum.webdav.WebDavConfig;
import com.google.zxing.integration.android.IntentIntegrator;
import com.google.zxing.integration.android.IntentResult;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.UUID;

/**
 * Manager class for QR code scanning and parsing.
 */
public class QrCodeScanner {
    private static final String TAG = "QrCodeScanner";
    public static final String QR_TYPE_FAMILY_ALBUM = "family_album";
    public static final int QR_VERSION = 1;

    /**
     * Create an IntentIntegrator for scanning QR codes.
     *
     * @param activity The activity that will receive the result
     * @return Configured IntentIntegrator
     */
    public static IntentIntegrator createScanner(androidx.appcompat.app.AppCompatActivity activity) {
        IntentIntegrator integrator = new IntentIntegrator(activity);
        integrator.setDesiredBarcodeFormats(IntentIntegrator.QR_CODE);
        integrator.setPrompt("Scan family QR code");
        integrator.setCameraId(0);
        integrator.setBeepEnabled(true);
        integrator.setBarcodeImageEnabled(false);
        integrator.setOrientationLocked(true); // Lock to portrait orientation
        return integrator;
    }

    /**
     * Parse the scan result and extract family information.
     *
     * @param resultCode The result code from onActivityResult
     * @param data       The intent data from onActivityResult
     * @return Parsed FamilyInfo or null if invalid
     */
    public static FamilyInfo parseScanResult(int resultCode, Intent data) {
        IntentResult result = IntentIntegrator.parseActivityResult(IntentIntegrator.REQUEST_CODE, resultCode, data);
        if (result == null || result.getContents() == null) {
            return null;
        }

        return parseQrContent(result.getContents());
    }

    /**
     * Parse QR code content string into FamilyInfo.
     * Supports both simple format: {"url": "...", "user": "...", "pass": "..."}
     * And complex format with type, version, familyId, familyName, webDav, albumPath
     *
     * @param content The QR code content
     * @return Parsed FamilyInfo or null if invalid
     */
    public static FamilyInfo parseQrContent(String content) {
        try {
            JSONObject json = new JSONObject(content);

            // Check for simple format (url, user, pass directly in root)
            if (json.has("url") && json.has("user") && json.has("pass") && !json.has("type")) {
                // Simple format - generate defaults
                String familyId = UUID.randomUUID().toString();
                String familyName = "家庭相册"; // Default family name

                WebDavConfig webDavConfig = WebDavConfig.fromJson(json);
                return new FamilyInfo(familyId, familyName, webDavConfig);
            }

            // Complex format - validate type
            String type = json.optString("type", "");
            if (!QR_TYPE_FAMILY_ALBUM.equals(type)) {
                return null;
            }

            // Validate version
            int version = json.optInt("version", 0);
            if (version > QR_VERSION) {
                return null; // Unsupported version
            }

            String familyId = json.getString("familyId");
            String familyName = json.getString("familyName");

            // Parse WebDAV config
            WebDavConfig webDavConfig = WebDavConfig.fromJson(json);

            return new FamilyInfo(familyId, familyName, webDavConfig);

        } catch (JSONException e) {
            return null;
        }
    }

    /**
     * Generate QR code content for a family.
     *
     * @param family The family to generate QR code for
     * @return JSON string for QR code
     */
    public static String generateQrContent(Family family) {
        try {
            JSONObject json = new JSONObject();
            json.put("type", QR_TYPE_FAMILY_ALBUM);
            json.put("version", QR_VERSION);
            json.put("familyId", family.getFamilyId());
            json.put("familyName", family.getName());

            WebDavConfig config = WebDavConfig.fromFamily(family);
            json.put("webDav", config.toJson().getJSONObject("webDav"));
            json.put("albumPath", family.getAlbumPath());

            return json.toString();
        } catch (JSONException e) {
            return null;
        }
    }

    /**
     * Create a Family object from parsed FamilyInfo.
     *
     * @param info The parsed family info
     * @return Family object
     */
    public static Family createFamily(FamilyInfo info) {
        Family family = new Family();
        family.setFamilyId(info.getFamilyId());
        family.setName(info.getFamilyName());
        family.setWebDavUrl(info.getWebDavConfig().getUrl());
        family.setWebDavUsername(info.getWebDavConfig().getUsername());
        family.setWebDavPassword(info.getWebDavConfig().getPassword());
        family.setAlbumPath(info.getWebDavConfig().getAlbumPath());
        family.setCreatedAt(System.currentTimeMillis());
        return family;
    }

    /**
     * Data class for parsed family information from QR code.
     */
    public static class FamilyInfo {
        private final String familyId;
        private final String familyName;
        private final WebDavConfig webDavConfig;

        public FamilyInfo(String familyId, String familyName, WebDavConfig webDavConfig) {
            this.familyId = familyId;
            this.familyName = familyName;
            this.webDavConfig = webDavConfig;
        }

        public String getFamilyId() {
            return familyId;
        }

        public String getFamilyName() {
            return familyName;
        }

        public WebDavConfig getWebDavConfig() {
            return webDavConfig;
        }
    }
}
