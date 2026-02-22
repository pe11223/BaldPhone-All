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

package com.bald.uriah.baldphone.familyalbum.adapter;

import android.content.Context;
import android.content.Intent;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bald.uriah.baldphone.R;
import com.bald.uriah.baldphone.familyalbum.activities.FamilyAlbumPreviewActivity;
import com.bald.uriah.baldphone.familyalbum.activities.PhotoViewActivity;
import com.bald.uriah.baldphone.familyalbum.model.Family;
import com.bald.uriah.baldphone.familyalbum.model.PhotoMetadata;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.model.GlideUrl;
import com.bumptech.glide.load.model.LazyHeaders;

import java.util.ArrayList;
import java.util.List;

/**
 * RecyclerView adapter for the photo slider.
 */
public class PhotoSliderAdapter extends RecyclerView.Adapter<PhotoSliderAdapter.PhotoViewHolder> {

    private final Context context;
    private final List<PhotoMetadata> photos;
    private final Family family;

    public PhotoSliderAdapter(Context context, List<PhotoMetadata> photos, Family family) {
        this.context = context;
        this.photos = photos != null ? photos : new ArrayList<>();
        this.family = family;
    }

    @NonNull
    @Override
    public PhotoViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_photo_slider, parent, false);
        return new PhotoViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull PhotoViewHolder holder, int position) {
        PhotoMetadata photo = photos.get(position);

        // Create authenticated URL for Glide
        GlideUrl glideUrl = new GlideUrl(
                photo.getUrl(),
                new LazyHeaders.Builder()
                        .addHeader("Authorization", "Basic " +
                                android.util.Base64.encodeToString(
                                        (family.getWebDavUsername() + ":" + family.getWebDavPassword()).getBytes(),
                                        android.util.Base64.NO_WRAP
                                )
                        )
                        .build()
        );

        Glide.with(context)
                .load(glideUrl)
                .placeholder(R.color.gray)
                .error(R.color.gray)
                .centerCrop()
                .into(holder.imageView);

        // Single click to open Family Album Preview (Grid)
        holder.imageView.setOnClickListener(v -> {
            Intent intent = new Intent(context, FamilyAlbumPreviewActivity.class);
            intent.putExtra(FamilyAlbumPreviewActivity.EXTRA_FAMILY_ID, family.getFamilyId());
            context.startActivity(intent);
        });

        // Long click to view full photo
        holder.imageView.setOnLongClickListener(v -> {
            Intent intent = new Intent(context, PhotoViewActivity.class);
            intent.putExtra(PhotoViewActivity.EXTRA_PHOTO_URL, photo.getUrl());
            intent.putExtra(PhotoViewActivity.EXTRA_FAMILY_ID, family.getFamilyId());
            context.startActivity(intent);
            return true;
        });
    }

    @Override
    public int getItemCount() {
        return photos.size();
    }

    static class PhotoViewHolder extends RecyclerView.ViewHolder {
        ImageView imageView;

        PhotoViewHolder(@NonNull View itemView) {
            super(itemView);
            imageView = itemView.findViewById(R.id.image_photo);
        }
    }
}
