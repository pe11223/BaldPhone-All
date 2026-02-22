/*
 * Replacement for com.github.nisrulz:lantern library
 * Uses Android native CameraManager API for flashlight control
 */

package github.nisrulz.lantern;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Build;

import androidx.annotation.NonNull;
import androidx.core.app.ActivityCompat;

public class Lantern {
    private final Context context;
    private final CameraManager cameraManager;
    private String cameraId;
    private boolean torchAvailable = false;
    private boolean torchEnabled = false;

    public Lantern(@NonNull Context context) {
        this.context = context.getApplicationContext();
        this.cameraManager = (CameraManager) this.context.getSystemService(Context.CAMERA_SERVICE);
    }

    @NonNull
    public Lantern observeLifecycle(@NonNull Object lifecycleOwner) {
        // No-op for compatibility with original API
        return this;
    }

    public boolean initTorch() {
        if (cameraManager == null) {
            return false;
        }

        try {
            for (String id : cameraManager.getCameraIdList()) {
                CameraCharacteristics characteristics = cameraManager.getCameraCharacteristics(id);
                Integer facing = characteristics.get(CameraCharacteristics.LENS_FACING);
                if (facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) {
                    Boolean flashAvailable = characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE);
                    if (flashAvailable != null && flashAvailable) {
                        cameraId = id;
                        torchAvailable = true;
                        return true;
                    }
                }
            }
        } catch (CameraAccessException e) {
            e.printStackTrace();
        }
        return false;
    }

    public void enableTorchMode(boolean enable) {
        if (!torchAvailable || cameraId == null || cameraManager == null) {
            return;
        }

        if (ActivityCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                cameraManager.setTorchMode(cameraId, enable);
                torchEnabled = enable;
            }
        } catch (CameraAccessException e) {
            e.printStackTrace();
        }
    }

    public boolean isTorchEnabled() {
        return torchEnabled;
    }

    public boolean isTorchAvailable() {
        return torchAvailable;
    }
}
