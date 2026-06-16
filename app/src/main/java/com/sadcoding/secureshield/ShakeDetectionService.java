package com.sadcoding.secureshield;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;
import androidx.core.app.NotificationCompat;
import com.sadcoding.secureshield.utils.MediaEncryptor;
import java.util.List;

public class ShakeDetectionService extends Service {
    private static final String TAG = "ShakeService";
    private PanicShakeDetector shakeDetector;
    private boolean isEncrypting = false;
    private Handler mainHandler = new Handler(Looper.getMainLooper());

    @Override
    public void onCreate() {
        super.onCreate();
        Log.e(TAG, "========== SERVICE CREATED ==========");

        mainHandler.post(() -> {
            Toast.makeText(ShakeDetectionService.this, "Security Service Active! Shake phone!", Toast.LENGTH_LONG).show();
        });

        createNotificationChannel();
        startForeground(1, getNotification());

        shakeDetector = new PanicShakeDetector(this, () -> {
            Log.e(TAG, "!!!!! CALLBACK EXECUTED - Starting encryption !!!!!");

            mainHandler.post(() -> {
                Toast.makeText(ShakeDetectionService.this, "Shake detected! Encrypting...", Toast.LENGTH_LONG).show();
            });

            if (!isEncrypting) {
                startEncryption();
            }
        });
        shakeDetector.start();
        Log.e(TAG, "Shake detector is now LISTENING");
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    "shake_channel",
                    "Security Vault",
                    NotificationManager.IMPORTANCE_HIGH
            );
            channel.setDescription("Monitoring for shake gestures");
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    private android.app.Notification getNotification() {
        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, "shake_channel")
                .setContentTitle("Security Vault Active")
                .setContentText("Ready - Shake 2 times to encrypt")
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setOngoing(true);
        return builder.build();
    }

    private void startEncryption() {
        Log.e(TAG, "START_ENCRYPTION CALLED");
        isEncrypting = true;
        showEncryptionNotification();

        // Delay to ensure everything is ready
        mainHandler.postDelayed(() -> {
            try {
                Log.e(TAG, "Creating MediaEncryptor and starting encryption");
                MediaEncryptor encryptor = new MediaEncryptor(getApplicationContext());

                encryptor.encryptAllSensitiveMedia(new MediaEncryptor.EncryptionCallback() {
                    @Override
                    public void onProgress(int current, int total, String fileName) {
                        Log.d(TAG, "Progress: " + current + "/" + total + " - " + fileName);
                    }

                    @Override
                    public void onComplete(List<String> encryptedFiles) {
                        Log.e(TAG, "ENCRYPTION COMPLETE! " + encryptedFiles.size() + " files");
                        mainHandler.post(() -> {
                            Toast.makeText(ShakeDetectionService.this, "Encrypted " + encryptedFiles.size() + " files!", Toast.LENGTH_LONG).show();
                        });
                        showResultNotification(encryptedFiles.size());
                        openApp();
                        isEncrypting = false;
                    }

                    @Override
                    public void onError(String error) {
                        Log.e(TAG, "ENCRYPTION ERROR: " + error);
                        mainHandler.post(() -> {
                            Toast.makeText(ShakeDetectionService.this, "Error: " + error, Toast.LENGTH_LONG).show();
                        });
                        showErrorNotification(error);
                        isEncrypting = false;
                    }
                });
            } catch (Exception e) {
                Log.e(TAG, "Exception in startEncryption: " + e.getMessage());
                showErrorNotification(e.getMessage());
                isEncrypting = false;
            }
        }, 500);
    }

    private void showEncryptionNotification() {
        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, "shake_channel")
                .setContentTitle("PANIC MODE ACTIVATED")
                .setContentText("Encrypting your sensitive media...")
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .setPriority(NotificationCompat.PRIORITY_HIGH);

        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.notify(2, builder.build());
        }
    }

    private void showResultNotification(int count) {
        String message = count > 0 ?
                "✅ " + count + " files encrypted and hidden from gallery!" :
                "⚠️ No media files found. Take some photos first.";

        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, "shake_channel")
                .setContentTitle("Encryption Complete")
                .setContentText(message)
                .setSmallIcon(android.R.drawable.ic_lock_lock)
                .setAutoCancel(true);

        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.notify(3, builder.build());
        }
    }

    private void showErrorNotification(String error) {
        NotificationCompat.Builder builder = new NotificationCompat.Builder(this, "shake_channel")
                .setContentTitle("Encryption Error")
                .setContentText(error)
                .setSmallIcon(android.R.drawable.stat_notify_error)
                .setAutoCancel(true);

        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.notify(4, builder.build());
        }
    }

    private void openApp() {
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP);
        intent.putExtra("trigger_panic", true);
        startActivity(intent);
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        Log.d(TAG, "onStartCommand called");
        if (intent != null && intent.getBooleanExtra("trigger_encryption", false)) {
            Log.d(TAG, "Manual trigger via intent");
            if (!isEncrypting) {
                startEncryption();
            }
        }
        return START_STICKY;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (shakeDetector != null) shakeDetector.stop();
        Log.d(TAG, "Service destroyed");
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}