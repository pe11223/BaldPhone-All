/*
 * Copyright 2019 Uriah Shaul Mandel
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

package com.bald.uriah.baldphone.activities;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.Nullable;

import com.bald.uriah.baldphone.R;
import com.bald.uriah.baldphone.services.UnifiedRemoteAssistService;
import com.bald.uriah.baldphone.utils.BaldToast;
import com.bald.uriah.baldphone.utils.RemoteAssistManager;
import com.bald.uriah.baldphone.views.BaldLinearLayoutButton;

import static com.bald.uriah.baldphone.activities.BaldActivity.PERMISSION_NONE;
import static com.bald.uriah.baldphone.activities.BaldActivity.PERMISSION_SEND_SMS;

/**
 * Activity for managing Remote Assist (RustDesk) functionality.
 * Displays progress and guides the user through the setup process.
 */
public class RemoteAssistActivity extends BaldActivity {
    private static final String TAG = "RemoteAssistActivity";

    private TextView tvStatus;
    private TextView tvCredentials;
    private ProgressBar progressBar;
    private BaldLinearLayoutButton btnStart;
    private BaldLinearLayoutButton btnInstallRustDesk;
    private BaldLinearLayoutButton btnEnableAccessibility;
    private View credentialsContainer;

    private RemoteAssistManager remoteAssistManager;
    private String rustDeskId;
    private String rustDeskPassword;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_remote_assist);

        initViews();
        initManager();
        updateUI();
    }

    private void initViews() {
        tvStatus = findViewById(R.id.tv_status);
        tvCredentials = findViewById(R.id.tv_credentials);
        progressBar = findViewById(R.id.progress_bar);
        btnStart = findViewById(R.id.btn_start);
        btnInstallRustDesk = findViewById(R.id.btn_install_rustdesk);
        btnEnableAccessibility = findViewById(R.id.btn_enable_accessibility);
        credentialsContainer = findViewById(R.id.credentials_container);

        btnStart.setOnClickListener(v -> startRemoteAssist());
        btnInstallRustDesk.setOnClickListener(v -> installRustDesk());
        btnEnableAccessibility.setOnClickListener(v -> enableAccessibility());
    }

    private void initManager() {
        remoteAssistManager = new RemoteAssistManager(this);
        remoteAssistManager.setCallback(new RemoteAssistManager.RemoteAssistCallback() {
            @Override
            public void onFlowStarted() {
                runOnUiThread(() -> {
                    btnStart.setEnabled(false);
                    progressBar.setVisibility(View.VISIBLE);
                    tvStatus.setText(R.string.remote_assist_state_launching);
                });
            }

            @Override
            public void onStateChanged(String state) {
                runOnUiThread(() -> {
                    tvStatus.setText(RemoteAssistManager.getStateDescription(
                            RemoteAssistActivity.this, state));
                });
            }

            @Override
            public void onCredentialsReady(String id, String password) {
                runOnUiThread(() -> {
                    rustDeskId = id;
                    rustDeskPassword = password;
                    showCredentials(id, password);
                });
            }

            @Override
            public void onSmsSent(int successCount, int failCount) {
                runOnUiThread(() -> {
                    if (successCount > 0) {
                        String msg = getString(R.string.remote_assist_sms_sent, successCount);
                        BaldToast.from(RemoteAssistActivity.this)
                                .setText(msg)
                                .show();
                    }
                    if (failCount > 0) {
                        String msg = getString(R.string.remote_assist_sms_failed, failCount);
                        BaldToast.from(RemoteAssistActivity.this)
                                .setType(BaldToast.TYPE_ERROR)
                                .setText(msg)
                                .show();
                    }
                });
            }

            @Override
            public void onError(String message) {
                runOnUiThread(() -> {
                    BaldToast.from(RemoteAssistActivity.this)
                            .setType(BaldToast.TYPE_ERROR)
                            .setText(message)
                            .show();
                    btnStart.setEnabled(true);
                    progressBar.setVisibility(View.GONE);
                    tvStatus.setText(message);
                    updateUI();
                });
            }

            @Override
            public void onComplete() {
                runOnUiThread(() -> {
                    progressBar.setVisibility(View.GONE);
                    tvStatus.setText(R.string.remote_assist_state_complete);
                    btnStart.setEnabled(true);
                });
            }
        });
    }

    private void updateUI() {
        boolean rustDeskInstalled = remoteAssistManager.isRustDeskInstalled();
        boolean accessibilityEnabled = remoteAssistManager.isAccessibilityServiceEnabled();

        if (!rustDeskInstalled) {
            btnStart.setVisibility(View.GONE);
            btnEnableAccessibility.setVisibility(View.GONE);
            btnInstallRustDesk.setVisibility(View.VISIBLE);
            tvStatus.setText(R.string.remote_assist_rustdesk_not_installed);
        } else if (!accessibilityEnabled) {
            btnStart.setVisibility(View.GONE);
            btnInstallRustDesk.setVisibility(View.GONE);
            btnEnableAccessibility.setVisibility(View.VISIBLE);
            tvStatus.setText(R.string.remote_assist_accessibility_not_enabled);
        } else {
            btnInstallRustDesk.setVisibility(View.GONE);
            btnEnableAccessibility.setVisibility(View.GONE);
            btnStart.setVisibility(View.VISIBLE);
            tvStatus.setText(R.string.remote_assist_state_idle);
        }
    }

    private void startRemoteAssist() {
        credentialsContainer.setVisibility(View.GONE);
        remoteAssistManager.startRemoteAssist();
    }

    private void installRustDesk() {
        remoteAssistManager.openRustDeskInAppStore();
    }

    private void enableAccessibility() {
        remoteAssistManager.openAccessibilitySettings();
    }

    private void showCredentials(String id, String password) {
        credentialsContainer.setVisibility(View.VISIBLE);
        tvCredentials.setText(getString(R.string.remote_assist_sms_message, id, password));
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Re-check status when returning from settings
        updateUI();
    }

    @Override
    protected int requiredPermissions() {
        return PERMISSION_SEND_SMS;
    }
}
