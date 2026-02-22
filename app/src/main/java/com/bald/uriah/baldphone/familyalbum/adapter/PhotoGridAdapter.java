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
import android.util.Base64;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bald.uriah.baldphone.R;
import com.bald.uriah.baldphone.familyalbum.model.Family;
import com.bald.uriah.baldphone.familyalbum.model.PhotoMetadata;
import com.bald.uriah.baldphone.views.ModularRecyclerView;
import com.bumptech.glide.Glide;
import com.bumptech.glide.load.model.GlideUrl;
import com.bumptech.glide.load.model.LazyHeaders;

import java.util.List;

/**
 * RecyclerView adapter for displaying family album photos.
 */
public class PhotoGridAdapter extends ModularRecyclerView.ModularAdapter<PhotoGridAdapter.ViewHolder> {
    private final Context context;
    private final List<PhotoMetadata> photos;
    private final Family family;
    private OnItemClickListener listener;

    public interface OnItemClickListener {
        void onItemClick(PhotoMetadata photo, int position);
    }

    public void setOnItemClickListener(OnItemClickListener listener) {
        this.listener = listener;
    }

    public PhotoGridAdapter(Context context, List<PhotoMetadata> photos, Family family) {
        this.context = context;
        this.photos = photos;
        this.family = family;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        // Using media_item layout which contains BaldConstraintLayoutButton
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.media_item, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        super.onBindViewHolder(holder, position);
        PhotoMetadata photo = photos.get(position);

        GlideUrl glideUrl = new GlideUrl(
                photo.getUrl(),
                new LazyHeaders.Builder()
                        .addHeader("Authorization", "Basic " +
                                Base64.encodeToString(
                                        (family.getWebDavUsername() + ":" + family.getWebDavPassword()).getBytes(),
                                        Base64.NO_WRAP
                                )
                        )
                        .build()
        );

        Glide.with(context)
                .load(glideUrl)
                .placeholder(R.color.gray)
                .error(R.drawable.error_on_background)
                .centerCrop()
                .into(holder.pic);

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) {
                listener.onItemClick(photo, position);
            }
        });
    }

    @Override
    public int getItemCount() {
        return photos.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        final ImageView pic;

        ViewHolder(View itemView) {
            super(itemView);
            // In media_item.xml, the ImageView has id 'pic'
            pic = itemView.findViewById(R.id.pic);
        }
    }
}
