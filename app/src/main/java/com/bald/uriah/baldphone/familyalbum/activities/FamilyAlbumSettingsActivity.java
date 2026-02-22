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

import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.FrameLayout;

import androidx.appcompat.app.AppCompatActivity;

import com.bald.uriah.baldphone.R;
import com.bald.uriah.baldphone.familyalbum.db.FamilyDao;
import com.bald.uriah.baldphone.familyalbum.db.FamilyDatabase;
import com.bald.uriah.baldphone.familyalbum.model.Family;
import com.bald.uriah.baldphone.familyalbum.qrcode.QrCodeGenerator;
import com.bald.uriah.baldphone.familyalbum.util.FamilyAlbumManager;

import java.util.List;

/**
 * Activity for managing family album settings.
 */
public class FamilyAlbumSettingsActivity extends AppCompatActivity {
    private static final int REQUEST_ADD_FAMILY = 1001;

    private LinearLayout otherFamiliesContainer;
    private FrameLayout currentFamilyContainer;
    private TextView tvCurrentLabel, tvOtherLabel, noFamiliesMessage;
    private FamilyDao familyDao;
    private FamilyAlbumManager albumManager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_family_album_settings);

        familyDao = FamilyDatabase.getInstance(this).familyDao();
        albumManager = new FamilyAlbumManager(this);

        currentFamilyContainer = findViewById(R.id.current_family_container);
        otherFamiliesContainer = findViewById(R.id.other_families_container);
        tvCurrentLabel = findViewById(R.id.tv_current_family_label);
        tvOtherLabel = findViewById(R.id.tv_other_families_label);
        noFamiliesMessage = findViewById(R.id.no_families_message);

        findViewById(R.id.btn_back).setOnClickListener(v -> finish());

        findViewById(R.id.btn_add_family).setOnClickListener(v -> {
            Intent intent = new Intent(this, QrCodeScanActivity.class);
            startActivityForResult(intent, REQUEST_ADD_FAMILY);
        });

        findViewById(R.id.btn_manual_config).setOnClickListener(v -> {
            Intent intent = new Intent(this, WebDavConfigActivity.class);
            startActivityForResult(intent, REQUEST_ADD_FAMILY);
        });

        loadFamilies();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadFamilies();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_ADD_FAMILY && resultCode == RESULT_OK) {
            loadFamilies();
        }
    }

    private void loadFamilies() {
        currentFamilyContainer.removeAllViews();
        otherFamiliesContainer.removeAllViews();

        List<Family> families = familyDao.getAllFamilies();
        if (families.isEmpty()) {
            noFamiliesMessage.setVisibility(View.VISIBLE);
            tvCurrentLabel.setVisibility(View.GONE);
            tvOtherLabel.setVisibility(View.GONE);
            return;
        }

        noFamiliesMessage.setVisibility(View.GONE);
        boolean hasDefault = false;
        boolean hasOthers = false;

        for (Family family : families) {
            if (family.isDefault()) {
                hasDefault = true;
                View familyView = getLayoutInflater().inflate(R.layout.item_family_current, null, false);

                TextView tvName = familyView.findViewById(R.id.tv_family_name);
                ImageView ivQrCode = familyView.findViewById(R.id.iv_qr_code);

                tvName.setText(family.getName());

                // Generate large QR code for current family
                Bitmap qrCode = QrCodeGenerator.generateQrCode(family, 512);
                if (qrCode != null) {
                    ivQrCode.setImageBitmap(qrCode);
                    ivQrCode.setVisibility(View.VISIBLE);

                    // Long press to show full screen
                    ivQrCode.setOnLongClickListener(v -> {
                        showFullScreenQr(qrCode);
                        return true;
                    });

                    // Short press hint
                    ivQrCode.setOnClickListener(v ->
                            Toast.makeText(this, R.string.long_press_to_view, Toast.LENGTH_SHORT).show()
                    );
                } else {
                    android.util.Log.e("FamilyAlbumSettings", "QR Code generation failed for family: " + family.getName());
                    ivQrCode.setVisibility(View.GONE);
                }

                // Preview button
                familyView.findViewById(R.id.btn_preview).setOnClickListener(v -> {
                    Intent intent = new Intent(this, FamilyAlbumPreviewActivity.class);
                    intent.putExtra(FamilyAlbumPreviewActivity.EXTRA_FAMILY_ID, family.getFamilyId());
                    startActivity(intent);
                });

                // Leave/Delete button
                familyView.findViewById(R.id.btn_delete).setOnClickListener(v -> {
                    com.bald.uriah.baldphone.utils.BDB.from(this)
                            .setTitle(R.string.leave_family)
                            .setSubText(getString(R.string.leave_family_confirm, family.getName()))
                            .addFlag(com.bald.uriah.baldphone.utils.BDialog.FLAG_YES | com.bald.uriah.baldphone.utils.BDialog.FLAG_NO)
                            .setPositiveButtonListener(params -> {
                                albumManager.deleteFamily(family.getFamilyId());
                                loadFamilies();
                                Toast.makeText(this, R.string.done, Toast.LENGTH_SHORT).show();
                                return true;
                            })
                            .show();
                });

                currentFamilyContainer.addView(familyView);

            } else {
                hasOthers = true;
                View familyView = getLayoutInflater().inflate(R.layout.item_family, null, false);

                TextView tvName = familyView.findViewById(R.id.tv_family_name);
                TextView tvDefault = familyView.findViewById(R.id.tv_default);
                ImageView ivQrCode = familyView.findViewById(R.id.iv_qr_code);

                tvName.setText(family.getName());
                tvDefault.setVisibility(View.GONE); // Should be gone for non-default anyway

                // Generate smaller QR code for other families
                Bitmap qrCode = QrCodeGenerator.generateQrCode(family, 300);
                if (qrCode != null) {
                    ivQrCode.setImageBitmap(qrCode);
                    ivQrCode.setVisibility(View.VISIBLE);
                } else {
                    ivQrCode.setVisibility(View.GONE);
                }

                // Preview button
                familyView.findViewById(R.id.btn_preview).setOnClickListener(v -> {
                    Intent intent = new Intent(this, FamilyAlbumPreviewActivity.class);
                    intent.putExtra(FamilyAlbumPreviewActivity.EXTRA_FAMILY_ID, family.getFamilyId());
                    startActivity(intent);
                });

                // Set as default button
                familyView.findViewById(R.id.btn_set_default).setOnClickListener(v -> {
                    albumManager.setDefaultFamily(family.getFamilyId());
                    loadFamilies();
                });

                // Leave/Delete button
                familyView.findViewById(R.id.btn_delete).setOnClickListener(v -> {
                    com.bald.uriah.baldphone.utils.BDB.from(this)
                            .setTitle(R.string.leave_family)
                            .setSubText(getString(R.string.leave_family_confirm, family.getName()))
                            .addFlag(com.bald.uriah.baldphone.utils.BDialog.FLAG_YES | com.bald.uriah.baldphone.utils.BDialog.FLAG_NO)
                            .setPositiveButtonListener(params -> {
                                albumManager.deleteFamily(family.getFamilyId());
                                loadFamilies();
                                Toast.makeText(this, R.string.done, Toast.LENGTH_SHORT).show();
                                return true;
                            })
                            .show();
                });

                otherFamiliesContainer.addView(familyView);
            }
        }

        tvCurrentLabel.setVisibility(hasDefault ? View.VISIBLE : View.GONE);
        tvOtherLabel.setVisibility(hasOthers ? View.VISIBLE : View.GONE);
    }

    private void showFullScreenQr(Bitmap qrBitmap) {
        android.app.Dialog dialog = new android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        ImageView imageView = new ImageView(this);
        imageView.setImageBitmap(qrBitmap);
        imageView.setScaleType(ImageView.ScaleType.FIT_CENTER);
        imageView.setBackgroundColor(android.graphics.Color.BLACK);
        imageView.setOnClickListener(v -> dialog.dismiss());
        
        dialog.setContentView(imageView, new android.view.ViewGroup.LayoutParams(
                android.view.ViewGroup.LayoutParams.MATCH_PARENT,
                android.view.ViewGroup.LayoutParams.MATCH_PARENT));
        dialog.show();
    }
}
