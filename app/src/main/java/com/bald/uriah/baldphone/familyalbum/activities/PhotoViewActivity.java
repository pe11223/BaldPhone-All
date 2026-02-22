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

import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.view.View;
import android.widget.ImageView;
import android.widget.ProgressBar;

import androidx.appcompat.app.AppCompatActivity;

import com.bald.uriah.baldphone.R;
import com.bald.uriah.baldphone.familyalbum.db.FamilyDatabase;
import com.bald.uriah.baldphone.familyalbum.model.Family;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.DataSource;
import com.bumptech.glide.load.engine.GlideException;
import com.bumptech.glide.load.model.GlideUrl;
import com.bumptech.glide.load.model.LazyHeaders;
import com.bumptech.glide.request.RequestListener;
import com.bumptech.glide.request.target.Target;

import java.lang.ref.WeakReference;

/**
 * Activity for viewing a single photo in full screen.
 */
public class PhotoViewActivity extends AppCompatActivity {
    public static final String EXTRA_PHOTO_URL = "photo_url";
    public static final String EXTRA_FAMILY_ID = "family_id";

    private ImageView photoView;
    private ProgressBar progressBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_photo_view);

        String photoUrl = getIntent().getStringExtra(EXTRA_PHOTO_URL);
        String familyId = getIntent().getStringExtra(EXTRA_FAMILY_ID);

        if (photoUrl == null) {
            finish();
            return;
        }

        photoView = findViewById(R.id.photo_view);
        progressBar = findViewById(R.id.progress_loading);

        // Get family for authentication
        Family family = null;
        if (familyId != null) {
            family = FamilyDatabase.getInstance(this).familyDao().getById(familyId);
        }

        loadImage(photoUrl, family);

        // Back button
        findViewById(R.id.btn_back).setOnClickListener(v -> finish());
    }

    private void loadImage(String url, Family family) {
        GlideUrl glideUrl;

        if (family != null) {
            glideUrl = new GlideUrl(
                    url,
                    new LazyHeaders.Builder()
                            .addHeader("Authorization", "Basic " +
                                    android.util.Base64.encodeToString(
                                            (family.getWebDavUsername() + ":" + family.getWebDavPassword()).getBytes(),
                                            android.util.Base64.NO_WRAP
                                    )
                            )
                            .build()
            );
        } else {
            glideUrl = new GlideUrl(url);
        }

        Glide.with(this)
                .load(glideUrl)
                .listener(new GlideRequestListener(this))
                .into(photoView);
    }

    private static class GlideRequestListener implements RequestListener<Drawable> {
        private final WeakReference<PhotoViewActivity> activityRef;

        GlideRequestListener(PhotoViewActivity activity) {
            this.activityRef = new WeakReference<>(activity);
        }

        @Override
        public boolean onLoadFailed(GlideException e, Object model, Target<Drawable> target, boolean isFirstResource) {
            PhotoViewActivity activity = activityRef.get();
            if (activity != null) {
                activity.progressBar.setVisibility(View.GONE);
            }
            return false;
        }

        @Override
        public boolean onResourceReady(Drawable resource, Object model, Target<Drawable> target, DataSource dataSource, boolean isFirstResource) {
            PhotoViewActivity activity = activityRef.get();
            if (activity != null) {
                activity.progressBar.setVisibility(View.GONE);
            }
            return false;
        }
    }
}
