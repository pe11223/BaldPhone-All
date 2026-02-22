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

package com.bald.uriah.baldphone.familyalbum.webdav;

import android.util.Log;

import com.bald.uriah.baldphone.familyalbum.model.PhotoMetadata;
import com.thegrizzlylabs.sardineandroid.Sardine;
import com.thegrizzlylabs.sardineandroid.impl.OkHttpSardine;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * WebDAV client wrapper for family album feature.
 */
public class WebDavClient {
    private static final String TAG = "WebDavClient";

    private final Sardine sardine;
    private final WebDavConfig config;

    public WebDavClient(WebDavConfig config) {
        this.config = config;
        this.sardine = new OkHttpSardine();
        sardine.setCredentials(config.getUsername(), config.getPassword());
    }

    /**
     * Test the connection to the WebDAV server.
     *
     * @return true if connection is successful
     */
    public boolean testConnection() {
        try {
            return sardine.exists(config.getUrl());
        } catch (IOException e) {
            Log.e(TAG, "Connection test failed", e);
            return false;
        }
    }

    /**
     * Test the connection to the album directory.
     *
     * @return true if album directory exists and is accessible
     */
    public boolean testAlbumConnection() {
        try {
            String albumUrl = config.getAlbumUrl();
            // Try to create the directory if it doesn't exist
            if (!sardine.exists(albumUrl)) {
                sardine.createDirectory(albumUrl);
            }
            return sardine.exists(albumUrl);
        } catch (IOException e) {
            Log.e(TAG, "Album connection test failed", e);
            return false;
        }
    }

    /**
     * List all photos in the album directory.
     *
     * @return List of photo metadata
     */
    public List<PhotoMetadata> listPhotos() {
        List<PhotoMetadata> photos = new ArrayList<>();
        try {
            String albumUrl = config.getAlbumUrl();
            Log.d(TAG, "Listing photos from: " + albumUrl);

            if (!sardine.exists(albumUrl)) {
                sardine.createDirectory(albumUrl);
            }

            List<com.thegrizzlylabs.sardineandroid.DavResource> resources = sardine.list(albumUrl);
            Log.d(TAG, "Found " + resources.size() + " resources");

            for (com.thegrizzlylabs.sardineandroid.DavResource resource : resources) {
                // Skip the directory itself
                if (resource.isDirectory()) {
                    continue;
                }

                PhotoMetadata photo = new PhotoMetadata();
                photo.setName(resource.getName());
                photo.setPath(resource.getPath());
                photo.setContentType(resource.getContentType());
                photo.setSize(resource.getContentLength() != null ? resource.getContentLength() : 0);
                photo.setModifiedTime(resource.getModified() != null ? resource.getModified().getTime() : 0);

                // Build full URL for the photo
                // The resource path from sardine is the full path like "/dav/家庭相册/photo.jpg"
                // We need to combine it with the server URL
                String resourcePath = resource.getPath();
                Log.d(TAG, "Resource path: " + resourcePath);

                // Extract server base URL (protocol + host)
                String fullUrl = config.getUrl();
                String serverUrl;
                if (fullUrl.startsWith("https://")) {
                    int pathStart = fullUrl.indexOf("/", 8); // After "https://"
                    if (pathStart > 0) {
                        serverUrl = fullUrl.substring(0, pathStart);
                    } else {
                        serverUrl = fullUrl;
                    }
                } else if (fullUrl.startsWith("http://")) {
                    int pathStart = fullUrl.indexOf("/", 7); // After "http://"
                    if (pathStart > 0) {
                        serverUrl = fullUrl.substring(0, pathStart);
                    } else {
                        serverUrl = fullUrl;
                    }
                } else {
                    serverUrl = fullUrl;
                }

                // Combine server URL with resource path
                if (resourcePath.startsWith("/")) {
                    photo.setUrl(serverUrl + resourcePath);
                } else {
                    photo.setUrl(serverUrl + "/" + resourcePath);
                }

                Log.d(TAG, "Photo: " + photo.getName() + " URL: " + photo.getUrl());

                // Only add image files
                if (photo.isImage()) {
                    photos.add(photo);
                }
            }

            // Sort by modified time (newest first)
            photos.sort((a, b) -> Long.compare(b.getModifiedTime(), a.getModifiedTime()));

        } catch (IOException e) {
            Log.e(TAG, "Failed to list photos", e);
        }
        return photos;
    }

    /**
     * Get the URL for loading a photo with authentication.
     * Since Glide doesn't support WebDAV authentication directly,
     * we need to use a custom URL or download the file first.
     *
     * @param photo The photo metadata
     * @return URL string for the photo
     */
    public String getPhotoUrl(PhotoMetadata photo) {
        return photo.getUrl();
    }

    /**
     * Get the authentication credentials for use with Glide or manual download.
     *
     * @return Array with [username, password]
     */
    public String[] getCredentials() {
        return new String[]{config.getUsername(), config.getPassword()};
    }

    /**
     * Check if a file exists on the server.
     *
     * @param url URL of the file
     * @return true if file exists
     */
    public boolean exists(String url) {
        try {
            return sardine.exists(url);
        } catch (IOException e) {
            Log.e(TAG, "Failed to check existence: " + url, e);
            return false;
        }
    }

    /**
     * Get the underlying Sardine instance for advanced operations.
     *
     * @return Sardine instance
     */
    public Sardine getSardine() {
        return sardine;
    }

    /**
     * Get the configuration.
     *
     * @return WebDavConfig instance
     */
    public WebDavConfig getConfig() {
        return config;
    }
}
