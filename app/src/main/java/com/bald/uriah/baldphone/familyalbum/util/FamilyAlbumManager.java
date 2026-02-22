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

package com.bald.uriah.baldphone.familyalbum.util;

import android.content.Context;
import android.util.Log;

import com.bald.uriah.baldphone.familyalbum.db.FamilyDao;
import com.bald.uriah.baldphone.familyalbum.db.FamilyDatabase;
import com.bald.uriah.baldphone.familyalbum.model.Family;
import com.bald.uriah.baldphone.familyalbum.model.PhotoMetadata;
import com.bald.uriah.baldphone.familyalbum.webdav.WebDavClient;
import com.bald.uriah.baldphone.familyalbum.webdav.WebDavConfig;

import java.util.List;

/**
 * Manager class for family album operations.
 */
public class FamilyAlbumManager {
    private static final String TAG = "FamilyAlbumManager";

    private final Context context;
    private final FamilyDao familyDao;

    public FamilyAlbumManager(Context context) {
        this.context = context;
        this.familyDao = FamilyDatabase.getInstance(context).familyDao();
    }

    /**
     * Load photos from WebDAV for a specific family.
     *
     * @param family The family to load photos for
     * @return List of photo metadata, or empty list if failed
     */
    public List<PhotoMetadata> loadPhotos(Family family) {
        if (family == null) {
            return new java.util.ArrayList<>();
        }

        try {
            WebDavConfig config = WebDavConfig.fromFamily(family);
            WebDavClient client = new WebDavClient(config);
            return client.listPhotos();
        } catch (Exception e) {
            Log.e(TAG, "Failed to load photos for family: " + family.getName(), e);
            return new java.util.ArrayList<>();
        }
    }

    /**
     * Test WebDAV connection for a family.
     *
     * @param family The family to test
     * @return true if connection is successful
     */
    public boolean testConnection(Family family) {
        if (family == null) return false;

        try {
            WebDavConfig config = WebDavConfig.fromFamily(family);
            WebDavClient client = new WebDavClient(config);
            return client.testConnection() && client.testAlbumConnection();
        } catch (Exception e) {
            Log.e(TAG, "Connection test failed", e);
            return false;
        }
    }

    /**
     * Add a new family and set as default if it's the first one.
     *
     * @param family The family to add
     * @return true if added successfully
     */
    public boolean addFamily(Family family) {
        try {
            if (familyDao.getCount() == 0) {
                family.setDefault(true);
            }
            familyDao.insert(family);
            return true;
        } catch (Exception e) {
            Log.e(TAG, "Failed to add family", e);
            return false;
        }
    }

    /**
     * Delete a family and update default if needed.
     *
     * @param familyId The family ID to delete
     */
    public void deleteFamily(String familyId) {
        try {
            Family family = familyDao.getById(familyId);
            if (family != null) {
                familyDao.delete(family);

                // If deleted family was default, set another as default
                if (family.isDefault()) {
                    java.util.List<Family> remaining = familyDao.getAllFamilies();
                    if (!remaining.isEmpty()) {
                        familyDao.clearDefaultFlag();
                        familyDao.setDefault(remaining.get(0).getFamilyId());
                    }
                }
            }
        } catch (Exception e) {
            Log.e(TAG, "Failed to delete family", e);
        }
    }

    /**
     * Set a family as the default.
     *
     * @param familyId The family ID to set as default
     */
    public void setDefaultFamily(String familyId) {
        try {
            familyDao.clearDefaultFlag();
            familyDao.setDefault(familyId);
        } catch (Exception e) {
            Log.e(TAG, "Failed to set default family", e);
        }
    }

    /**
     * Get the current default family.
     *
     * @return The default family, or null if none exists
     */
    public Family getDefaultFamily() {
        return familyDao.getDefaultFamily();
    }

    /**
     * Get all families.
     *
     * @return List of all families
     */
    public java.util.List<Family> getAllFamilies() {
        return familyDao.getAllFamilies();
    }
}
