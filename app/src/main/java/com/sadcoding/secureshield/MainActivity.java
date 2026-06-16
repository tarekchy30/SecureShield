package com.sadcoding.secureshield;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.provider.Settings;
import android.util.Log;
import android.widget.Button;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.firebase.auth.FirebaseAuth;

public class MainActivity extends AppCompatActivity {
    private boolean isServiceRunning = false;
    private static final int PERMISSION_REQUEST_CODE = 100;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        Button manualBtn = findViewById(R.id.manualEncryptBtn);
        Button serviceToggleBtn = findViewById(R.id.serviceToggleBtn);
        Button recoveryBtn = findViewById(R.id.recoveryBtn);

        Button btnLogout = findViewById(R.id.btnLogout);

        btnLogout.setOnClickListener(v -> {
            FirebaseAuth.getInstance().signOut();

            startActivity(new Intent(
                    MainActivity.this,
                    SignInActivity.class));

            finish();
        });

        // Recovery button - goes to PIN authentication then recovery
        recoveryBtn.setOnClickListener(v -> {
            Intent intent = new Intent(this, PinAuthActivity.class);
            intent.putExtra("next_activity", "recovery");
            startActivity(intent);
        });

        // Start background service
        startShakeService();
        createNotificationChannel();

        //alternative method volume up
        checkAndEnableAccessibility();

        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
        }



        // Check if triggered from service
        if (getIntent().getBooleanExtra("trigger_panic", false)) {
            activatePanicMode();
        }

        // Request permissions
        checkAndRequestPermissions();

        // Manual encryption button
        if (manualBtn != null) {
            manualBtn.setOnClickListener(v -> {
                Toast.makeText(this, "Starting encryption...", Toast.LENGTH_SHORT).show();
                activatePanicMode();
            });
        }

        // Service toggle button
        if (serviceToggleBtn != null) {
            updateServiceButton(serviceToggleBtn);
            serviceToggleBtn.setOnClickListener(v -> {
                if (isServiceRunning) {
                    stopShakeService();
                } else {
                    startShakeService();
                }
                updateServiceButton(serviceToggleBtn);
            });
        }
    }

    private void createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            android.app.NotificationChannel channel = new android.app.NotificationChannel(
                    "shake_channel",
                    "Security Vault",
                    android.app.NotificationManager.IMPORTANCE_LOW
            );
            channel.setDescription("Background shake detection");
            android.app.NotificationManager manager = getSystemService(android.app.NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }

    private void startShakeService() {
        Intent serviceIntent = new Intent(this, ShakeDetectionService.class);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(serviceIntent);
        } else {
            startService(serviceIntent);
        }
        isServiceRunning = true;
        Toast.makeText(this, "Background monitoring started", Toast.LENGTH_SHORT).show();
    }

    private void stopShakeService() {
        Intent serviceIntent = new Intent(this, ShakeDetectionService.class);
        stopService(serviceIntent);
        isServiceRunning = false;
        Toast.makeText(this, "Background monitoring stopped", Toast.LENGTH_SHORT).show();
    }

    private void updateServiceButton(Button btn) {
        if (isServiceRunning) {
            btn.setText("STOP Background Monitoring");
            btn.setBackgroundColor(0xFFF44336);
        } else {
            btn.setText("START Background Monitoring");
            btn.setBackgroundColor(0xFF4CAF50);
        }
    }

    private void checkAndRequestPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            String[] permissions = {
                    Manifest.permission.READ_MEDIA_IMAGES,
                    Manifest.permission.READ_MEDIA_VIDEO
            };

            boolean allGranted = true;
            for (String perm : permissions) {
                if (ContextCompat.checkSelfPermission(this, perm) != PackageManager.PERMISSION_GRANTED) {
                    allGranted = false;
                    break;
                }
            }

            if (!allGranted) {
                ActivityCompat.requestPermissions(this, permissions, PERMISSION_REQUEST_CODE);
            }
        } else {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE)
                    != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this,
                        new String[]{Manifest.permission.READ_EXTERNAL_STORAGE},
                        PERMISSION_REQUEST_CODE);
            }
        }

        // For Android 11+, need MANAGE_EXTERNAL_STORAGE for full access
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                Intent intent = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                intent.setData(android.net.Uri.parse("package:" + getPackageName()));
                startActivity(intent);
            }
        }
    }

    private void activatePanicMode() {
        // Direct call to ShakeDetectionService's encryption
        Intent serviceIntent = new Intent(this, ShakeDetectionService.class);
        serviceIntent.putExtra("trigger_encryption", true);
        startService(serviceIntent);
        Toast.makeText(this, "PANIC MODE - Encrypting media...", Toast.LENGTH_SHORT).show();

        // Add a delay to refresh gallery after encryption
        new Handler().postDelayed(() -> {
            forceGalleryRefresh();
        }, 3000); // Wait 3 seconds for encryption to finish
    }

    private void forceGalleryRefresh() {
        try {
            // Send broadcast to refresh gallery
            Intent intent = new Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE);
            Uri contentUri = Uri.fromFile(Environment.getExternalStorageDirectory());
            intent.setData(contentUri);
            sendBroadcast(intent);
            Log.d("MainActivity", "Gallery refresh triggered");
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.getBooleanExtra("trigger_panic", false)) {
            activatePanicMode();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == PERMISSION_REQUEST_CODE) {
            boolean allGranted = true;
            for (int result : grantResults) {
                if (result != PackageManager.PERMISSION_GRANTED) {
                    allGranted = false;
                    break;
                }
            }
            if (allGranted) {
                Toast.makeText(this, "Permissions granted!", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Permissions required for encryption", Toast.LENGTH_LONG).show();
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        // Service continues running in background
    }



    // alternative method for volume up btn
    private void checkAndEnableAccessibility() {
        // Check if accessibility service is enabled
        if (!isAccessibilityServiceEnabled()) {
            new AlertDialog.Builder(this)
                    .setTitle("Enable Volume Button Panic")
                    .setMessage("For volume button panic trigger to work, please enable 'Panic Mode'")
                    .setPositiveButton("Open Settings", (dialog, which) -> {
                        Intent intent = new Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS);
                        startActivity(intent);
                    })
                    .setNegativeButton("Later", null)
                    .show();
        }
    }

    private boolean isAccessibilityServiceEnabled() {
        String service = getPackageName() + "/" + PanicAccessibilityService.class.getCanonicalName();
        try {
            android.provider.Settings.Secure.putString(getContentResolver(),
                    android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES, service);
            return true;
        } catch (Exception e) {
            return false;
        }
    }


}