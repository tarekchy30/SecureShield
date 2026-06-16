package com.sadcoding.secureshield;

import android.content.Context;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.util.Log;
import android.widget.Toast;

public class PanicShakeDetector implements SensorEventListener {
    private static final String TAG = "ShakeDetector";

    // MUCH MORE SENSITIVE
    private static final float SHAKE_THRESHOLD_GRAVITY = 1.5f;  // Changed from 2.7
    private static final int SHAKE_REQUIRED_COUNT = 2;  // Changed from 3 to 2
    private static final long SHAKE_TIMEOUT_MS = 800;
    private static final long RESET_TIMEOUT_MS = 2000;

    private SensorManager sensorManager;
    private Sensor accelerometer;
    private Context context;
    private Runnable onPanicTrigger;
    private int shakeCount = 0;
    private long lastShakeTime = 0;
    private Vibrator vibrator;
    private float lastX, lastY, lastZ;

    public PanicShakeDetector(Context context, Runnable onPanicTrigger) {
        this.context = context;
        this.onPanicTrigger = onPanicTrigger;
        sensorManager = (SensorManager) context.getSystemService(Context.SENSOR_SERVICE);
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
        vibrator = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
        Log.d(TAG, "ShakeDetector created");
    }

    public void start() {
        if (accelerometer != null) {
            sensorManager.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI);
            Log.d(TAG, "Shake detector started - Listening for shakes");
            if (context != null) {
                Toast.makeText(context, "Shake detector active! Shake 2 times!", Toast.LENGTH_SHORT).show();
            }
        } else {
            Log.e(TAG, "Accelerometer not available");
        }
    }

    public void stop() {
        if (sensorManager != null) {
            sensorManager.unregisterListener(this);
            Log.d(TAG, "Shake detector stopped");
        }
    }

    @Override
    public void onSensorChanged(SensorEvent event) {
        if (event.sensor.getType() == Sensor.TYPE_ACCELEROMETER) {
            float x = event.values[0];
            float y = event.values[1];
            float z = event.values[2];

            float deltaX = Math.abs(x - lastX);
            float deltaY = Math.abs(y - lastY);
            float deltaZ = Math.abs(z - lastZ);

            lastX = x;
            lastY = y;
            lastZ = z;

            float acceleration = deltaX + deltaY + deltaZ;

            if (acceleration > SHAKE_THRESHOLD_GRAVITY) {
                long now = System.currentTimeMillis();

                if (now - lastShakeTime > SHAKE_TIMEOUT_MS) {
                    shakeCount++;
                    lastShakeTime = now;
                    Log.e(TAG, "SHAKE " + shakeCount + "! Accel: " + acceleration);

                    if (shakeCount >= SHAKE_REQUIRED_COUNT) {
                        Log.e(TAG, "PANIC TRIGGERED!");
                        if (context != null) {
                            Toast.makeText(context, "PANIC TRIGGERED!", Toast.LENGTH_LONG).show();
                        }
                        vibrateLong();
                        if (onPanicTrigger != null) {
                            onPanicTrigger.run();
                        } else {
                            Log.e(TAG, "onPanicTrigger is NULL!");
                        }
                        resetShakeCount();
                    } else {
                        vibrateBriefly();
                    }
                }
            } else {
                if (System.currentTimeMillis() - lastShakeTime > RESET_TIMEOUT_MS) {
                    if (shakeCount > 0) {
                        Log.d(TAG, "Reset shake count");
                        resetShakeCount();
                    }
                }
            }
        }
    }

    private void resetShakeCount() {
        shakeCount = 0;
    }

    private void vibrateBriefly() {
        if (vibrator != null && vibrator.hasVibrator()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(50, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                vibrator.vibrate(50);
            }
        }
    }

    private void vibrateLong() {
        if (vibrator != null && vibrator.hasVibrator()) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(VibrationEffect.createOneShot(500, VibrationEffect.DEFAULT_AMPLITUDE));
            } else {
                vibrator.vibrate(500);
            }
        }
    }

    @Override
    public void onAccuracyChanged(Sensor sensor, int accuracy) {
    }
}