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

package com.bald.uriah.baldphone.familyalbum.activities;

import android.app.ProgressDialog;
import android.content.Intent;
import android.os.AsyncTask;
import android.os.Bundle;
import android.widget.Button;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.bald.uriah.baldphone.R;
import com.bald.uriah.baldphone.familyalbum.db.FamilyDao;
import com.bald.uriah.baldphone.familyalbum.db.FamilyDatabase;
import com.bald.uriah.baldphone.familyalbum.model.Family;
import com.bald.uriah.baldphone.familyalbum.webdav.WebDavClient;
import com.bald.uriah.baldphone.familyalbum.webdav.WebDavConfig;

import java.util.UUID;

/**
 * Activity for manually configuring WebDAV connection.
 */
public class WebDavConfigActivity extends AppCompatActivity {
    private EditText etUrl;
    private EditText etUsername;
    private EditText etPassword;
    private EditText etFamilyName;
    private EditText etAlbumPath;
    private Button btnTest;
    private Button btnSave;

    private FamilyDao familyDao;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_webdav_config);

        familyDao = FamilyDatabase.getInstance(this).familyDao();

        etUrl = findViewById(R.id.et_url);
        etUsername = findViewById(R.id.et_username);
        etPassword = findViewById(R.id.et_password);
        etFamilyName = findViewById(R.id.et_family_name);
        etAlbumPath = findViewById(R.id.et_album_path);
        btnTest = findViewById(R.id.btn_test);
        btnSave = findViewById(R.id.btn_save);

        // Set default album path
        etAlbumPath.setText("/BaldPhone/FamilyAlbum");

        btnTest.setOnClickListener(v -> testConnection());
        btnSave.setOnClickListener(v -> saveConfiguration());
    }

    private void testConnection() {
        String url = etUrl.getText().toString().trim();
        String username = etUsername.getText().toString().trim();
        String password = etPassword.getText().toString().trim();
        String albumPath = etAlbumPath.getText().toString().trim();

        if (url.isEmpty()) {
            etUrl.setError(getString(R.string.required));
            return;
        }

        new TestConnectionTask(url, username, password, albumPath).execute();
    }

    private void saveConfiguration() {
        String url = etUrl.getText().toString().trim();
        String username = etUsername.getText().toString().trim();
        String password = etPassword.getText().toString().trim();
        String familyName = etFamilyName.getText().toString().trim();
        String albumPath = etAlbumPath.getText().toString().trim();

        if (url.isEmpty()) {
            etUrl.setError(getString(R.string.required));
            return;
        }

        if (familyName.isEmpty()) {
            etFamilyName.setError(getString(R.string.required));
            return;
        }

        new SaveConfigurationTask(url, username, password, familyName, albumPath).execute();
    }

    private class TestConnectionTask extends AsyncTask<Void, Void, Boolean> {
        private final String url;
        private final String username;
        private final String password;
        private final String albumPath;
        private ProgressDialog progressDialog;

        TestConnectionTask(String url, String username, String password, String albumPath) {
            this.url = url;
            this.username = username;
            this.password = password;
            this.albumPath = albumPath;
        }

        @Override
        protected void onPreExecute() {
            progressDialog = ProgressDialog.show(WebDavConfigActivity.this,
                    null, getString(R.string.connecting_to_server), true);
        }

        @Override
        protected Boolean doInBackground(Void... voids) {
            WebDavConfig config = new WebDavConfig(url, username, password, albumPath);
            WebDavClient client = new WebDavClient(config);
            return client.testConnection() && client.testAlbumConnection();
        }

        @Override
        protected void onPostExecute(Boolean success) {
            progressDialog.dismiss();
            if (success) {
                Toast.makeText(WebDavConfigActivity.this,
                        R.string.webdav_connection_success, Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(WebDavConfigActivity.this,
                        R.string.connection_failed, Toast.LENGTH_SHORT).show();
            }
        }
    }

    private class SaveConfigurationTask extends AsyncTask<Void, Void, Boolean> {
        private final String url;
        private final String username;
        private final String password;
        private final String familyName;
        private final String albumPath;
        private ProgressDialog progressDialog;

        SaveConfigurationTask(String url, String username, String password, String familyName, String albumPath) {
            this.url = url;
            this.username = username;
            this.password = password;
            this.familyName = familyName;
            this.albumPath = albumPath;
        }

        @Override
        protected void onPreExecute() {
            progressDialog = ProgressDialog.show(WebDavConfigActivity.this,
                    null, getString(R.string.connecting_to_server), true);
        }

        @Override
        protected Boolean doInBackground(Void... voids) {
            // Test connection first
            WebDavConfig config = new WebDavConfig(url, username, password, albumPath);
            WebDavClient client = new WebDavClient(config);
            if (!client.testConnection() || !client.testAlbumConnection()) {
                return false;
            }

            // Create and save family
            Family family = new Family();
            family.setFamilyId(UUID.randomUUID().toString());
            family.setName(familyName);
            family.setWebDavUrl(url);
            family.setWebDavUsername(username);
            family.setWebDavPassword(password);
            family.setAlbumPath(albumPath);

            // Set as default if first family
            if (familyDao.getCount() == 0) {
                family.setDefault(true);
            }

            familyDao.insert(family);
            return true;
        }

        @Override
        protected void onPostExecute(Boolean success) {
            progressDialog.dismiss();
            if (success) {
                Toast.makeText(WebDavConfigActivity.this,
                        getString(R.string.family_added, familyName), Toast.LENGTH_SHORT).show();
                setResult(RESULT_OK);
                finish();
            } else {
                Toast.makeText(WebDavConfigActivity.this,
                        R.string.connection_failed, Toast.LENGTH_SHORT).show();
            }
        }
    }
}
