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

package com.bald.uriah.baldphone.views.home;

import android.app.Activity;
import android.content.Intent;
import android.os.AsyncTask;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.viewpager2.widget.ViewPager2;

import com.bald.uriah.baldphone.R;
import com.bald.uriah.baldphone.activities.HomeScreenActivity;
import com.bald.uriah.baldphone.familyalbum.activities.FamilyAlbumSettingsActivity;
import com.bald.uriah.baldphone.familyalbum.activities.FamilyAlbumPreviewActivity;
import com.bald.uriah.baldphone.familyalbum.activities.QrCodeScanActivity;
import com.bald.uriah.baldphone.familyalbum.activities.WebDavConfigActivity;
import com.bald.uriah.baldphone.familyalbum.adapter.PhotoSliderAdapter;
import com.bald.uriah.baldphone.familyalbum.db.FamilyDao;
import com.bald.uriah.baldphone.familyalbum.db.FamilyDatabase;
import com.bald.uriah.baldphone.familyalbum.model.Family;
import com.bald.uriah.baldphone.familyalbum.model.FamilyAlbum;
import com.bald.uriah.baldphone.familyalbum.model.PhotoMetadata;
import com.bald.uriah.baldphone.familyalbum.util.FamilyAlbumManager;

import java.util.List;

/**
 * Family Album view that replaces NotesView on the home screen.
 * Shows a photo slider from WebDAV storage with automatic refresh.
 */
public class FamilyAlbumView extends HomeView {
    public static final String TAG = FamilyAlbumView.class.getSimpleName();
    private static final int REQUEST_SCAN_QR = 1001;
    private static final int REQUEST_MANUAL_CONFIG = 1002;
    private static final long SLIDER_INTERVAL_MS = 5000; // 5 seconds per photo

    // Views
    private View welcomeContainer;
    private View albumContainer;
    private ViewPager2 viewPagerPhotos;
    private TextView tvFamilyName;
    private TextView tvNoPhotos;
    private TextView tvHint;
    private ProgressBar progressLoading;
    private LinearLayout indicatorDots;

    // Data
    private FamilyDao familyDao;
    private FamilyAlbumManager albumManager;
    private Family currentFamily;
    private PhotoSliderAdapter photoAdapter;
    private Handler sliderHandler;
    private Runnable sliderRunnable;

    public FamilyAlbumView(@NonNull HomeScreenActivity activity) {
        super(activity, activity);
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container) {
        familyDao = FamilyDatabase.getInstance(getContext()).familyDao();
        albumManager = new FamilyAlbumManager(getContext());
        sliderHandler = new Handler(Looper.getMainLooper());

        final View view = inflater.inflate(R.layout.family_album_view, container, false);

        // Find views
        welcomeContainer = view.findViewById(R.id.welcome_container);
        albumContainer = view.findViewById(R.id.album_container);
        viewPagerPhotos = view.findViewById(R.id.viewpager_photos);
        tvFamilyName = view.findViewById(R.id.tv_family_name);
        tvFamilyName.setOnClickListener(v -> {
            if (currentFamily != null) {
                Intent intent = new Intent(getContext(), FamilyAlbumPreviewActivity.class);
                intent.putExtra(FamilyAlbumPreviewActivity.EXTRA_FAMILY_ID, currentFamily.getFamilyId());
                getContext().startActivity(intent);
            }
        });
        tvNoPhotos = view.findViewById(R.id.tv_no_photos);
        tvHint = view.findViewById(R.id.tv_hint);
        progressLoading = view.findViewById(R.id.progress_loading);
        indicatorDots = view.findViewById(R.id.indicator_dots);

        // Setup welcome screen buttons
        Button btnScanQr = view.findViewById(R.id.btn_scan_qr);
        Button btnManualConfig = view.findViewById(R.id.btn_manual_config);

        btnScanQr.setOnClickListener(v -> {
            Intent intent = new Intent(getContext(), QrCodeScanActivity.class);
            ((Activity) getContext()).startActivityForResult(intent, REQUEST_SCAN_QR);
        });

        btnManualConfig.setOnClickListener(v -> {
            Intent intent = new Intent(getContext(), WebDavConfigActivity.class);
            ((Activity) getContext()).startActivityForResult(intent, REQUEST_MANUAL_CONFIG);
        });

        // Setup album buttons
        ImageButton btnSwitchFamily = view.findViewById(R.id.btn_switch_family);
        ImageButton btnSettings = view.findViewById(R.id.btn_settings);

        btnSwitchFamily.setOnClickListener(v -> showFamilySwitcher());
        btnSettings.setOnClickListener(v -> Toast.makeText(getContext(), R.string.long_press_for_settings, Toast.LENGTH_SHORT).show());
        btnSettings.setOnLongClickListener(v -> {
            Intent intent = new Intent(getContext(), FamilyAlbumSettingsActivity.class);
            getContext().startActivity(intent);
            return true;
        });

        // Setup slider runnable
        sliderRunnable = new Runnable() {
            @Override
            public void run() {
                if (viewPagerPhotos != null && photoAdapter != null && photoAdapter.getItemCount() > 1) {
                    int currentItem = viewPagerPhotos.getCurrentItem();
                    int nextItem = (currentItem + 1) % photoAdapter.getItemCount();
                    viewPagerPhotos.setCurrentItem(nextItem, true);
                    sliderHandler.postDelayed(this, SLIDER_INTERVAL_MS);
                }
            }
        };

        // Load initial state
        loadInitialState();

        return view;
    }

    private void loadInitialState() {
        // Check if any family exists
        List<Family> families = familyDao.getAllFamilies();
        if (families.isEmpty()) {
            showWelcomeScreen();
        } else {
            // Get default family or first one
            currentFamily = familyDao.getDefaultFamily();
            if (currentFamily == null && !families.isEmpty()) {
                currentFamily = families.get(0);
            }
            if (currentFamily != null) {
                showAlbumScreen();
                loadPhotos();
            } else {
                showWelcomeScreen();
            }
        }
    }

    private void showWelcomeScreen() {
        welcomeContainer.setVisibility(View.VISIBLE);
        albumContainer.setVisibility(View.GONE);
    }

    private void showAlbumScreen() {
        welcomeContainer.setVisibility(View.GONE);
        albumContainer.setVisibility(View.VISIBLE);
        tvFamilyName.setText(currentFamily.getName());
    }

    private void loadPhotos() {
        progressLoading.setVisibility(View.VISIBLE);
        tvNoPhotos.setVisibility(View.GONE);
        viewPagerPhotos.setVisibility(View.GONE);

        new LoadPhotosTask().execute();
    }

    private void displayPhotos(List<PhotoMetadata> photos) {
        progressLoading.setVisibility(View.GONE);

        if (photos == null || photos.isEmpty()) {
            tvNoPhotos.setVisibility(View.VISIBLE);
            tvHint.setVisibility(View.GONE);
            viewPagerPhotos.setVisibility(View.GONE);
            indicatorDots.removeAllViews();
        } else {
            tvNoPhotos.setVisibility(View.GONE);
            tvHint.setVisibility(View.VISIBLE);
            viewPagerPhotos.setVisibility(View.VISIBLE);

            photoAdapter = new PhotoSliderAdapter(getContext(), photos, currentFamily);
            viewPagerPhotos.setAdapter(photoAdapter);

            // Update indicator dots
            updateIndicatorDots(photos.size());

            // Start auto-sliding
            startAutoSlide();
        }
    }

    private void updateIndicatorDots(int count) {
        indicatorDots.removeAllViews();
        if (count <= 1) return;

        for (int i = 0; i < count; i++) {
            View dot = new View(getContext());
            int size = (int) (8 * getContext().getResources().getDisplayMetrics().density);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(size, size);
            params.setMargins(size / 2, 0, size / 2, 0);
            dot.setLayoutParams(params);
            dot.setBackgroundResource(i == 0 ? R.drawable.bald_circle_selected : R.drawable.bald_circle_default);
            indicatorDots.addView(dot);
        }

        viewPagerPhotos.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                for (int i = 0; i < indicatorDots.getChildCount(); i++) {
                    View dot = indicatorDots.getChildAt(i);
                    dot.setBackgroundResource(i == position ? R.drawable.bald_circle_selected : R.drawable.bald_circle_default);
                }
            }
        });
    }

    private void startAutoSlide() {
        sliderHandler.removeCallbacks(sliderRunnable);
        sliderHandler.postDelayed(sliderRunnable, SLIDER_INTERVAL_MS);
    }

    private void stopAutoSlide() {
        sliderHandler.removeCallbacks(sliderRunnable);
    }

    private void showFamilySwitcher() {
        List<Family> families = familyDao.getAllFamilies();
        if (families.size() <= 1) {
            Toast.makeText(getContext(), R.string.no_families, Toast.LENGTH_SHORT).show();
            return;
        }

        String[] names = new String[families.size()];
        for (int i = 0; i < families.size(); i++) {
            names[i] = families.get(i).getName();
        }

        new android.app.AlertDialog.Builder(getContext())
                .setTitle(R.string.switch_family)
                .setItems(names, (dialog, which) -> {
                    currentFamily = families.get(which);
                    showAlbumScreen();
                    loadPhotos();
                })
                .show();
    }

    public void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQUEST_SCAN_QR || requestCode == REQUEST_MANUAL_CONFIG) {
            if (resultCode == Activity.RESULT_OK) {
                // Family was added, refresh the view
                loadInitialState();
            }
        }
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        stopAutoSlide();
    }

    @Override
    protected void onWindowVisibilityChanged(int visibility) {
        super.onWindowVisibilityChanged(visibility);
        if (visibility == View.VISIBLE && photoAdapter != null && photoAdapter.getItemCount() > 1) {
            startAutoSlide();
        } else {
            stopAutoSlide();
        }
    }

    /**
     * AsyncTask to load photos from WebDAV.
     */
    private class LoadPhotosTask extends AsyncTask<Void, Void, List<PhotoMetadata>> {
        @Override
        protected List<PhotoMetadata> doInBackground(Void... voids) {
            if (currentFamily == null) return null;
            return albumManager.loadPhotos(currentFamily);
        }

        @Override
        protected void onPostExecute(List<PhotoMetadata> photos) {
            displayPhotos(photos);
        }
    }
}
