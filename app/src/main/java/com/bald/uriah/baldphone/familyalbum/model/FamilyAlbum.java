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

import java.util.ArrayList;
import java.util.List;

/**
 * Represents a family album with its photos.
 */
public class FamilyAlbum {
    private String familyId;
    private String familyName;
    private List<PhotoMetadata> photos;
    private int currentIndex;

    public FamilyAlbum() {
        this.photos = new ArrayList<>();
        this.currentIndex = 0;
    }

    public FamilyAlbum(String familyId, String familyName) {
        this();
        this.familyId = familyId;
        this.familyName = familyName;
    }

    // Getters and Setters
    public String getFamilyId() {
        return familyId;
    }

    public void setFamilyId(String familyId) {
        this.familyId = familyId;
    }

    public String getFamilyName() {
        return familyName;
    }

    public void setFamilyName(String familyName) {
        this.familyName = familyName;
    }

    public List<PhotoMetadata> getPhotos() {
        return photos;
    }

    public void setPhotos(List<PhotoMetadata> photos) {
        this.photos = photos != null ? photos : new ArrayList<>();
    }

    public int getCurrentIndex() {
        return currentIndex;
    }

    public void setCurrentIndex(int currentIndex) {
        this.currentIndex = currentIndex;
    }

    public int getPhotoCount() {
        return photos != null ? photos.size() : 0;
    }

    public boolean hasPhotos() {
        return photos != null && !photos.isEmpty();
    }

    public PhotoMetadata getCurrentPhoto() {
        if (hasPhotos() && currentIndex >= 0 && currentIndex < photos.size()) {
            return photos.get(currentIndex);
        }
        return null;
    }
}
