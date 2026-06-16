package com.sadcoding.secureshield;

import android.accessibilityservice.AccessibilityService;
import android.content.Intent;
import android.util.Log;
import android.view.KeyEvent;
import android.view.accessibility.AccessibilityEvent;

public class PanicAccessibilityService extends AccessibilityService {

    private static final String TAG = "PanicService";
    private static final int REQUIRED_PRESSES = 3;
    private static final long TIME_WINDOW = 3000;

    private int volumeUpCount = 0;
    private long firstPressTime = 0;

    @Override
    protected boolean onKeyEvent(KeyEvent event) {
        if (event.getAction() == KeyEvent.ACTION_DOWN &&
                event.getKeyCode() == KeyEvent.KEYCODE_VOLUME_UP) {
            handleVolumeUpPress();
            return true;
        }
        return super.onKeyEvent(event);
    }

    private void handleVolumeUpPress() {
        long now = System.currentTimeMillis();

        if (firstPressTime == 0 || (now - firstPressTime) > TIME_WINDOW) {
            firstPressTime = now;
            volumeUpCount = 1;
            Log.d(TAG, "Volume press 1/" + REQUIRED_PRESSES);
        } else {
            volumeUpCount++;
            Log.d(TAG, "Volume press " + volumeUpCount + "/" + REQUIRED_PRESSES);

            if (volumeUpCount >= REQUIRED_PRESSES) {
                Log.e(TAG, "PANIC MODE ACTIVATED by Volume Button! ");
                triggerPanicMode();
                volumeUpCount = 0;
                firstPressTime = 0;
            }
        }
    }

    private void triggerPanicMode() {
        try {
            // Start the encryption service
            Intent intent = new Intent(this, ShakeDetectionService.class);
            intent.putExtra("trigger_encryption", true);
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startService(intent);

            // Also open the app to show progress
            Intent appIntent = new Intent(this, MainActivity.class);
            appIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            appIntent.putExtra("trigger_panic", true);
            startActivity(appIntent);

            Log.d(TAG, "Encryption triggered by volume button");
        } catch (Exception e) {
            Log.e(TAG, "Failed to trigger encryption", e);
        }
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        // Not needed
    }

    @Override
    public void onInterrupt() {
        Log.d(TAG, "Service interrupted");
    }
}