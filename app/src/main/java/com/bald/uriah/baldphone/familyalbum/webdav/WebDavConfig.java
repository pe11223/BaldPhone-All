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

import com.bald.uriah.baldphone.familyalbum.model.Family;

import org.json.JSONException;
import org.json.JSONObject;

/**
 * Configuration model for WebDAV connection.
 */
public class WebDavConfig {
    private String url;
    private String username;
    private String password;
    private String albumPath;

    public WebDavConfig() {
    }

    public WebDavConfig(String url, String username, String password, String albumPath) {
        this.url = url;
        this.username = username;
        this.password = password;
        this.albumPath = albumPath;
    }

    public static WebDavConfig fromFamily(Family family) {
        return new WebDavConfig(
                family.getWebDavUrl(),
                family.getWebDavUsername(),
                family.getWebDavPassword(),
                family.getAlbumPath()
        );
    }

    // Getters and Setters
    public String getUrl() {
        return url;
    }

    public void setUrl(String url) {
        this.url = url;
    }

    public String getUsername() {
        return username;
    }

    public void setUsername(String username) {
        this.username = username;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getAlbumPath() {
        return albumPath;
    }

    public void setAlbumPath(String albumPath) {
        this.albumPath = albumPath;
    }

    /**
     * Get the full album URL.
     * For simple format (URL already contains full path), return URL directly.
     * For complex format, combine base URL with album path.
     */
    public String getAlbumUrl() {
        // If URL already contains the album path (simple format), use it directly
        if (url != null && !url.isEmpty() && albumPath != null && !albumPath.isEmpty()) {
            // Check if URL already contains the album path
            if (url.contains(albumPath)) {
                // Remove trailing slash for consistency
                if (url.endsWith("/")) {
                    return url.substring(0, url.length() - 1);
                }
                return url;
            }
        }

        // Complex format: combine base URL with album path
        String baseUrl = url;
        if (baseUrl.endsWith("/")) {
            baseUrl = baseUrl.substring(0, baseUrl.length() - 1);
        }
        String path = albumPath;
        if (path != null && !path.isEmpty()) {
            if (!path.startsWith("/")) {
                path = "/" + path;
            }
            return baseUrl + path;
        }
        return baseUrl;
    }

    /**
     * Convert to JSON for QR code generation.
     */
    public JSONObject toJson() throws JSONException {
        JSONObject webDavJson = new JSONObject();
        webDavJson.put("url", url);
        webDavJson.put("username", username);
        webDavJson.put("password", password);

        JSONObject json = new JSONObject();
        json.put("webDav", webDavJson);
        json.put("albumPath", albumPath);
        return json;
    }

    /**
     * Create from JSON (for QR code parsing).
     * Supports both simple format: {"url": "...", "user": "...", "pass": "..."}
     * And complex format: {"webDav": {"url": "...", "username": "...", "password": "..."}, "albumPath": "..."}
     */
    public static WebDavConfig fromJson(JSONObject json) throws JSONException {
        // Check for simple format (url, user, pass directly in root)
        if (json.has("url") && json.has("user") && json.has("pass")) {
            String url = json.getString("url");
            String username = json.getString("user");
            String password = json.getString("pass");

            // For simple format, the URL already contains the full path
            // Extract album path from URL for display purposes
            String albumPath = "";
            if (url.contains("/dav/")) {
                // Extract path after /dav/
                int davIndex = url.indexOf("/dav/") + 5;
                String afterDav = url.substring(davIndex);
                // Remove trailing slash
                if (afterDav.endsWith("/")) {
                    afterDav = afterDav.substring(0, afterDav.length() - 1);
                }
                albumPath = afterDav;
            }

            // Keep the original URL as-is, don't modify it
            return new WebDavConfig(url, username, password, albumPath);
        }

        // Fall back to complex format
        JSONObject webDavJson = json.getJSONObject("webDav");
        return new WebDavConfig(
                webDavJson.getString("url"),
                webDavJson.optString("username", webDavJson.optString("user", "")),
                webDavJson.optString("password", webDavJson.optString("pass", "")),
                json.optString("albumPath", "")
        );
    }

    /**
     * Get the base WebDAV URL (server URL without album path).
     * For URLs like "https://dav.jianguoyun.com/dav/家庭相册/", returns "https://dav.jianguoyun.com/dav/"
     */
    public String getBaseUrl() {
        if (url != null && url.contains("/dav/")) {
            int davIndex = url.indexOf("/dav/") + 5;
            return url.substring(0, davIndex);
        }
        return url;
    }

    @Override
    public String toString() {
        return "WebDavConfig{" +
                "url='" + url + '\'' +
                ", username='" + username + '\'' +
                ", albumPath='" + albumPath + '\'' +
                '}';
    }
}
