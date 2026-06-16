package com.sadcoding.secureshield;

import android.os.Bundle;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import com.sadcoding.secureshield.utils.MediaEncryptor;
import java.util.List;

public class RecoveryActivity extends AppCompatActivity {
    private MediaEncryptor mediaEncryptor;
    private ProgressBar progressBar;
    private TextView progressText;
    private Button decryptBtn, deleteBtn, backBtn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_recovery);

        mediaEncryptor = new MediaEncryptor(this);

        progressBar = findViewById(R.id.progressBar);
        progressText = findViewById(R.id.progressText);
        decryptBtn = findViewById(R.id.decryptBtn);
        deleteBtn = findViewById(R.id.deleteBtn);
        backBtn = findViewById(R.id.backBtn);

        decryptBtn.setOnClickListener(v -> confirmDecrypt());
        deleteBtn.setOnClickListener(v -> confirmDelete());
        backBtn.setOnClickListener(v -> finish());

        // Show count of encrypted files
        showEncryptedFileCount();

        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
        }
    }

    private void showEncryptedFileCount() {
        java.io.File encryptedDir = new java.io.File(getFilesDir(), "encrypted_media");
        if (encryptedDir.exists()) {
            java.io.File[] files = encryptedDir.listFiles();
            int count = files != null ? files.length : 0;
            TextView countText = findViewById(R.id.fileCountText);
            countText.setText("📁 Encrypted files in vault: " + count);
        }
    }

    private void confirmDecrypt() {
        new AlertDialog.Builder(this)
                .setTitle("⚠️ Recover Files")
                .setMessage("This will decrypt ALL files and restore them to your Downloads folder.\n\nOriginal files will remain in the vault for security.")
                .setPositiveButton("Recover", (dialog, which) -> startDecryption())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void startDecryption() {
        progressBar.setVisibility(ProgressBar.VISIBLE);
        progressText.setVisibility(TextView.VISIBLE);
        decryptBtn.setEnabled(false);
        deleteBtn.setEnabled(false);

        mediaEncryptor.decryptAllFiles(new MediaEncryptor.DecryptionCallback() {


            @Override
            public void onProgress(int current, int total, String fileName) {
                runOnUiThread(() -> {
                    progressBar.setMax(total);
                    progressBar.setProgress(current);
                    progressText.setText("Decrypting: " + current + "/" + total);
                });
            }

            @Override
            public void onComplete(List<String> restoredFiles) {
                runOnUiThread(() -> {
                    progressBar.setVisibility(ProgressBar.GONE);
                    progressText.setVisibility(TextView.GONE);
                    decryptBtn.setEnabled(true);
                    deleteBtn.setEnabled(true);

                    new AlertDialog.Builder(RecoveryActivity.this)
                            .setTitle("✅ Recovery Complete")
                            .setMessage(restoredFiles.size() + " files restored to Downloads folder!\n\nCheck your gallery or Downloads folder.")
                            .setPositiveButton("OK", (dialog, which) -> {
                                showEncryptedFileCount();
                            })
                            .show();
                });
            }

            @Override
            public void onError(String error) {
                runOnUiThread(() -> {
                    progressBar.setVisibility(ProgressBar.GONE);
                    progressText.setVisibility(TextView.GONE);
                    decryptBtn.setEnabled(true);
                    deleteBtn.setEnabled(true);
                    Toast.makeText(RecoveryActivity.this, "Error: " + error, Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void confirmDelete() {
        new AlertDialog.Builder(this)
                .setTitle("⚠️ PERMANENT DELETE")
                .setMessage("This will PERMANENTLY delete ALL encrypted files from the vault.\n\nThis action CANNOT be undone!")
                .setPositiveButton("Delete Permanently", (dialog, which) -> confirmDeleteAgain())
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void confirmDeleteAgain() {
        new AlertDialog.Builder(this)
                .setTitle("⚠️ FINAL WARNING")
                .setMessage("Are you ABSOLUTELY sure?\n\nAll encrypted files will be lost forever!")
                .setPositiveButton("YES, DELETE FOREVER", (dialog, which) -> startDeletion())
                .setNegativeButton("NO, KEEP FILES", null)
                .show();
    }

    private void startDeletion() {
        progressBar.setVisibility(ProgressBar.VISIBLE);
        progressText.setText("Deleting encrypted files...");
        decryptBtn.setEnabled(false);
        deleteBtn.setEnabled(false);

        mediaEncryptor.deleteAllEncryptedFiles(new MediaEncryptor.SimpleCallback() {
            @Override
            public void onComplete(int count) {
                runOnUiThread(() -> {
                    progressBar.setVisibility(ProgressBar.GONE);
                    progressText.setText("");
                    decryptBtn.setEnabled(true);
                    deleteBtn.setEnabled(true);

                    Toast.makeText(RecoveryActivity.this, "All encrypted files deleted", Toast.LENGTH_LONG).show();
                    showEncryptedFileCount();
                });
            }

            @Override
            public void onError(String error) {
                runOnUiThread(() -> {
                    progressBar.setVisibility(ProgressBar.GONE);
                    decryptBtn.setEnabled(true);
                    deleteBtn.setEnabled(true);
                    Toast.makeText(RecoveryActivity.this, "Error: " + error, Toast.LENGTH_LONG).show();
                });
            }
        });
    }
}