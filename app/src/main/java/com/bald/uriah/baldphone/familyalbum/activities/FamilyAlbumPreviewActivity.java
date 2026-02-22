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

import android.content.Intent;
import android.graphics.Point;
import android.os.AsyncTask;
import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bald.uriah.baldphone.R;
import com.bald.uriah.baldphone.familyalbum.adapter.PhotoGridAdapter;
import com.bald.uriah.baldphone.familyalbum.db.FamilyDatabase;
import com.bald.uriah.baldphone.familyalbum.model.Family;
import com.bald.uriah.baldphone.familyalbum.model.PhotoMetadata;
import com.bald.uriah.baldphone.familyalbum.util.FamilyAlbumManager;
import com.bald.uriah.baldphone.views.ModularRecyclerView;

import java.util.List;

/**
 * Activity for previewing family album photos in a grid.
 */
public class FamilyAlbumPreviewActivity extends AppCompatActivity {
    public static final String EXTRA_FAMILY_ID = "family_id";

    private Family family;
    private FamilyAlbumManager albumManager;
    private ModularRecyclerView recyclerView;
    private View loadingContainer;
    private TextView tvNoPhotos;
    private TextView tvTitle;
    private PhotoGridAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_family_album_preview);

        String familyId = getIntent().getStringExtra(EXTRA_FAMILY_ID);
        if (familyId != null) {
            family = FamilyDatabase.getInstance(this).familyDao().getById(familyId);
        }

        if (family == null) {
            // Try to get default family if none specified
            family = FamilyDatabase.getInstance(this).familyDao().getDefaultFamily();
        }

        if (family == null) {
            // If still no family, open settings or finish
            // For now, let's open settings so user can add one
            startActivity(new Intent(this, FamilyAlbumSettingsActivity.class));
            finish();
            return;
        }

        albumManager = new FamilyAlbumManager(this);

        initViews();
        loadPhotos();
    }

    private void initViews() {
        recyclerView = findViewById(R.id.grid_photos);
        loadingContainer = findViewById(R.id.loading_container);
        tvNoPhotos = findViewById(R.id.tv_no_photos);
        tvTitle = findViewById(R.id.tv_title);

        tvTitle.setText(family.getName());
        
        // Setup buttons
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
        
        findViewById(R.id.btn_settings).setOnClickListener(v -> {
            Intent intent = new Intent(this, FamilyAlbumSettingsActivity.class);
            startActivity(intent);
        });

        // Setup RecyclerView Grid
        final Point point = new Point();
        getWindowManager().getDefaultDisplay().getSize(point);
        final int num = (point.x / point.y) > 0 ? 6 : 3; // 3 columns portrait, 6 landscape
        final GridLayoutManager gridLayoutManager = new GridLayoutManager(this, num, RecyclerView.VERTICAL, false);
        
        recyclerView.setLayoutManager(gridLayoutManager);
    }

    private void loadPhotos() {
        loadingContainer.setVisibility(View.VISIBLE);
        recyclerView.setVisibility(View.GONE);

        new LoadPhotosTask().execute();
    }

    private void displayPhotos(List<PhotoMetadata> photos) {
        loadingContainer.setVisibility(View.GONE);

        if (photos == null || photos.isEmpty()) {
            recyclerView.setVisibility(View.GONE);
            TextView tvCount = findViewById(R.id.tv_photo_count);
            tvCount.setText(getString(R.string.photo_count, 0));
        } else {
            recyclerView.setVisibility(View.VISIBLE);

            adapter = new PhotoGridAdapter(this, photos, family);
            recyclerView.setAdapter(adapter);

            adapter.setOnItemClickListener((photo, position) -> {
                Intent intent = new Intent(this, PhotoViewActivity.class);
                intent.putExtra(PhotoViewActivity.EXTRA_PHOTO_URL, photo.getUrl());
                intent.putExtra(PhotoViewActivity.EXTRA_FAMILY_ID, family.getFamilyId());
                startActivity(intent);
            });

            TextView tvCount = findViewById(R.id.tv_photo_count);
            tvCount.setText(getString(R.string.photo_count, photos.size()));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Refresh photos/family when returning (e.g. from Settings)
        // If family was deleted or changed, we might need to handle that
        if (family != null) {
            Family updatedFamily = FamilyDatabase.getInstance(this).familyDao().getById(family.getFamilyId());
            if (updatedFamily == null) {
                // Family was deleted
                finish();
                return;
            }
            family = updatedFamily;
            tvTitle.setText(family.getName());
            loadPhotos();
        }
    }

    private class LoadPhotosTask extends AsyncTask<Void, Void, List<PhotoMetadata>> {
        @Override
        protected List<PhotoMetadata> doInBackground(Void... voids) {
            return albumManager.loadPhotos(family);
        }

        @Override
        protected void onPostExecute(List<PhotoMetadata> photos) {
            displayPhotos(photos);
        }
    }
}
