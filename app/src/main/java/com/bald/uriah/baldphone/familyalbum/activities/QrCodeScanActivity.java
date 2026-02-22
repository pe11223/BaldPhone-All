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
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.bald.uriah.baldphone.R;
import com.bald.uriah.baldphone.familyalbum.db.FamilyDao;
import com.bald.uriah.baldphone.familyalbum.db.FamilyDatabase;
import com.bald.uriah.baldphone.familyalbum.model.Family;
import com.bald.uriah.baldphone.familyalbum.qrcode.QrCodeScanner;
import com.bald.uriah.baldphone.familyalbum.webdav.WebDavClient;
import com.bald.uriah.baldphone.familyalbum.webdav.WebDavConfig;

/**
 * Activity for scanning QR codes to join a family album.
 */
public class QrCodeScanActivity extends AppCompatActivity {
    private static final String TAG = "QrCodeScanActivity";
    public static final String EXTRA_FAMILY_ADDED = "family_added";

    private FamilyDao familyDao;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_qr_scan);

        familyDao = FamilyDatabase.getInstance(this).familyDao();

        // Start QR code scanner immediately
        startQrScanner();
    }

    private void startQrScanner() {
        QrCodeScanner.createScanner(this).initiateScan();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);

        QrCodeScanner.FamilyInfo familyInfo = QrCodeScanner.parseScanResult(resultCode, data);

        if (familyInfo == null) {
            // User cancelled or invalid QR code
            if (resultCode != RESULT_CANCELED) {
                Toast.makeText(this, R.string.invalid_qr_code, Toast.LENGTH_SHORT).show();
            }
            finish();
            return;
        }

        // Verify connection and save family
        new VerifyAndSaveTask(familyInfo).execute();
    }

    /**
     * AsyncTask to verify WebDAV connection and save family.
     */
    private class VerifyAndSaveTask extends AsyncTask<Void, Void, Integer> {
        private static final int SUCCESS = 0;
        private static final int ERROR_CONNECTION = 1;
        private static final int ERROR_ALREADY_EXISTS = 2;

        private final QrCodeScanner.FamilyInfo familyInfo;
        private ProgressDialog progressDialog;
        private Family family;

        VerifyAndSaveTask(QrCodeScanner.FamilyInfo familyInfo) {
            this.familyInfo = familyInfo;
        }

        @Override
        protected void onPreExecute() {
            progressDialog = new ProgressDialog(QrCodeScanActivity.this);
            progressDialog.setMessage(getString(R.string.connecting_to_server));
            progressDialog.setCancelable(false);
            progressDialog.show();
        }

        @Override
        protected Integer doInBackground(Void... voids) {
            // Check if family already exists
            if (familyDao.getById(familyInfo.getFamilyId()) != null) {
                return ERROR_ALREADY_EXISTS;
            }

            // Test WebDAV connection
            WebDavConfig config = familyInfo.getWebDavConfig();
            WebDavClient client = new WebDavClient(config);

            if (!client.testConnection()) {
                return ERROR_CONNECTION;
            }

            if (!client.testAlbumConnection()) {
                return ERROR_CONNECTION;
            }

            // Create and save family
            family = QrCodeScanner.createFamily(familyInfo);

            // If this is the first family, set as default
            if (familyDao.getCount() == 0) {
                family.setDefault(true);
            }

            familyDao.insert(family);
            return SUCCESS;
        }

        @Override
        protected void onPostExecute(Integer result) {
            progressDialog.dismiss();

            switch (result) {
                case SUCCESS:
                    Toast.makeText(QrCodeScanActivity.this,
                            getString(R.string.family_added, family.getName()),
                            Toast.LENGTH_SHORT).show();
                    setResult(RESULT_OK, new Intent().putExtra(EXTRA_FAMILY_ADDED, true));
                    finish();
                    break;

                case ERROR_CONNECTION:
                    new AlertDialog.Builder(QrCodeScanActivity.this)
                            .setTitle(R.string.connection_failed)
                            .setMessage(R.string.connection_failed_message)
                            .setPositiveButton(android.R.string.ok, null)
                            .setOnDismissListener(dialog -> finish())
                            .show();
                    break;

                case ERROR_ALREADY_EXISTS:
                    Toast.makeText(QrCodeScanActivity.this,
                            R.string.family_already_exists,
                            Toast.LENGTH_SHORT).show();
                    finish();
                    break;
            }
        }
    }
}
