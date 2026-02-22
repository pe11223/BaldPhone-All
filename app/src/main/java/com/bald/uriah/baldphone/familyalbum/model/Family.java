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

package com.bald.uriah.baldphone.familyalbum.model;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.PrimaryKey;

/**
 * Represents a family configuration for the family album feature.
 * Each family has its own WebDAV configuration and album path.
 */
@Entity(tableName = "families")
public class Family {
    @NonNull
    @PrimaryKey
    private String familyId = "";
    private String name;
    private String webDavUrl;
    private String webDavUsername;
    private String webDavPassword; // Encrypted
    private String albumPath;
    private long createdAt;
    private boolean isDefault;

    public Family() {
        this.createdAt = System.currentTimeMillis();
    }

    // Getters and Setters
    public String getFamilyId() {
        return familyId;
    }

    public void setFamilyId(String familyId) {
        this.familyId = familyId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getWebDavUrl() {
        return webDavUrl;
    }

    public void setWebDavUrl(String webDavUrl) {
        this.webDavUrl = webDavUrl;
    }

    public String getWebDavUsername() {
        return webDavUsername;
    }

    public void setWebDavUsername(String webDavUsername) {
        this.webDavUsername = webDavUsername;
    }

    public String getWebDavPassword() {
        return webDavPassword;
    }

    public void setWebDavPassword(String webDavPassword) {
        this.webDavPassword = webDavPassword;
    }

    public String getAlbumPath() {
        return albumPath;
    }

    public void setAlbumPath(String albumPath) {
        this.albumPath = albumPath;
    }

    public long getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(long createdAt) {
        this.createdAt = createdAt;
    }

    public boolean isDefault() {
        return isDefault;
    }

    public void setDefault(boolean aDefault) {
        isDefault = aDefault;
    }
}
