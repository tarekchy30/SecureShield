package com.sadcoding.secureshield.utils;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.provider.MediaStore;
import android.util.Log;
import java.io.*;
import java.util.*;

public class MediaEncryptor {
    private Context context;
    private File encryptedDir;
    private Handler mainHandler = new Handler(Looper.getMainLooper());

    public MediaEncryptor(Context context) {
        this.context = context;
        this.encryptedDir = new File(context.getFilesDir(), "encrypted_media");
        if (!encryptedDir.exists()) {
            encryptedDir.mkdirs();
        }
    }

    public interface EncryptionCallback {
        void onProgress(int current, int total, String fileName);
        void onComplete(List<String> encryptedFiles);
        void onError(String error);
    }

    public interface DecryptionCallback {
        void onProgress(int current, int total, String fileName);
        void onComplete(List<String> restoredFiles);
        void onError(String error);
    }

    public interface SimpleCallback {
        void onComplete(int count);
        void onError(String error);
    }

    public void encryptAllSensitiveMedia(EncryptionCallback callback) {
        new Thread(() -> {
            try {
                Log.e("MediaEncryptor", "========== STARTING ENCRYPTION ==========");

                List<File> mediaFiles = getAllMediaFilesFromMediaStore();

                Log.e("MediaEncryptor", "Total files found: " + mediaFiles.size());

                if (mediaFiles.isEmpty()) {
                    mainHandler.post(() -> callback.onError("No media files found. Please take some photos first."));
                    return;
                }

                List<String> encrypted = new ArrayList<>();
                int total = mediaFiles.size();

                for (int i = 0; i < total; i++) {
                    File file = mediaFiles.get(i);
                    int finalI = i;
                    mainHandler.post(() -> callback.onProgress(finalI + 1, total, file.getName()));

                    File encryptedFile = new File(encryptedDir, System.currentTimeMillis() + "_" + file.getName() + ".encrypted");
                    if (xorEncrypt(file, encryptedFile)) {
                        removeFromMediaStore(file);
                        if (file.delete()) {
                            encrypted.add(file.getName());
                            Log.d("MediaEncryptor", "Encrypted: " + file.getName());
                        }
                    }
                }

                mainHandler.post(() -> callback.onComplete(encrypted));
            } catch (Exception e) {
                Log.e("MediaEncryptor", "Error", e);
                mainHandler.post(() -> callback.onError(e.getMessage()));
            }
        }).start();
    }

    public void decryptAllFiles(DecryptionCallback callback) {
        new Thread(() -> {
            try {
                File[] files = encryptedDir.listFiles();
                if (files == null || files.length == 0) {
                    mainHandler.post(() -> callback.onError("No encrypted files found"));
                    return;
                }

                File downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
                if (!downloadDir.exists()) {
                    downloadDir.mkdirs();
                }

                List<String> restored = new ArrayList<>();

                for (int i = 0; i < files.length; i++) {
                    int finalI = i;
                    mainHandler.post(() -> callback.onProgress(finalI + 1, files.length, files[finalI].getName()));

                    String originalName = files[i].getName().replace(".encrypted", "");
                    if (originalName.contains("_")) {
                        originalName = originalName.substring(originalName.indexOf("_") + 1);
                    }

                    File restoredFile = new File(downloadDir, originalName);
                    if (xorDecrypt(files[i], restoredFile)) {
                        restored.add(originalName);
                        // CRITICAL: Add back to MediaStore so it appears in Gallery
                        addToMediaStore(restoredFile);
                        Log.d("MediaEncryptor", "Decrypted and added to gallery: " + originalName);
                    }
                }

                // Force gallery refresh
                refreshGallery();

                mainHandler.post(() -> callback.onComplete(restored));
            } catch (Exception e) {
                Log.e("MediaEncryptor", "Decryption error", e);
                mainHandler.post(() -> callback.onError(e.getMessage()));
            }
        }).start();
    }

    // CRITICAL: This method adds files back to Gallery
    private void addToMediaStore(File file) {
        try {
            ContentResolver resolver = context.getContentResolver();
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, file.getName());
            values.put(MediaStore.MediaColumns.MIME_TYPE, getMimeType(file.getName()));

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
                values.put(MediaStore.MediaColumns.IS_PENDING, 0);
            } else {
                values.put(MediaStore.MediaColumns.DATA, file.getAbsolutePath());
            }

            // Insert into appropriate collection based on file type
            String mimeType = getMimeType(file.getName());
            Uri collection;

            if (mimeType.startsWith("image/")) {
                collection = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
            } else if (mimeType.startsWith("video/")) {
                collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
            } else {
                collection = MediaStore.Files.getContentUri("external");
            }

            Uri uri = resolver.insert(collection, values);

            if (uri != null) {
                Log.d("MediaEncryptor", "Added to MediaStore: " + file.getName() + " at " + uri);
            } else {
                Log.e("MediaEncryptor", "Failed to add to MediaStore, trying alternative method");
                // Alternative method for older Android
                MediaScannerConnection.scanFile(context, new String[]{file.getAbsolutePath()}, null, null);
            }

        } catch (Exception e) {
            Log.e("MediaEncryptor", "Error adding to MediaStore", e);
            // Fallback: Use MediaScanner
            try {
                MediaScannerConnection.scanFile(context, new String[]{file.getAbsolutePath()}, null, null);
            } catch (Exception ex) {
                Log.e("MediaEncryptor", "MediaScanner also failed", ex);
            }
        }
    }

    // Force Android to scan for new files
    private void refreshGallery() {
        try {
            // Scan the Downloads folder
            File downloadDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
            MediaScannerConnection.scanFile(context, new String[]{downloadDir.getAbsolutePath()}, null, null);

            // Also scan each file individually via broadcast
            Intent scanIntent = new Intent(Intent.ACTION_MEDIA_SCANNER_SCAN_FILE);
            scanIntent.setData(Uri.fromFile(downloadDir));
            context.sendBroadcast(scanIntent);

            Log.d("MediaEncryptor", "Gallery refresh triggered");
        } catch (Exception e) {
            Log.e("MediaEncryptor", "Refresh failed", e);
        }
    }

    private String getMimeType(String fileName) {
        String lower = fileName.toLowerCase();
        if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
        if (lower.endsWith(".png")) return "image/png";
        if (lower.endsWith(".gif")) return "image/gif";
        if (lower.endsWith(".mp4")) return "video/mp4";
        if (lower.endsWith(".3gp")) return "video/3gpp";
        if (lower.endsWith(".mov")) return "video/quicktime";
        return "application/octet-stream";
    }

    private List<File> getAllMediaFilesFromMediaStore() {
        List<File> files = new ArrayList<>();

        try {
            ContentResolver resolver = context.getContentResolver();
            String[] projection = {MediaStore.MediaColumns.DATA, MediaStore.MediaColumns.DISPLAY_NAME};

            // Get images
            Uri imageUri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
            Cursor imageCursor = resolver.query(imageUri, projection, null, null, null);
            if (imageCursor != null) {
                int dataColumn = imageCursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATA);
                while (imageCursor.moveToNext()) {
                    String path = imageCursor.getString(dataColumn);
                    if (path != null) {
                        File file = new File(path);
                        if (file.exists()) {
                            files.add(file);
                        }
                    }
                }
                imageCursor.close();
            }

            // Get videos
            Uri videoUri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
            Cursor videoCursor = resolver.query(videoUri, projection, null, null, null);
            if (videoCursor != null) {
                int dataColumn = videoCursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATA);
                while (videoCursor.moveToNext()) {
                    String path = videoCursor.getString(dataColumn);
                    if (path != null) {
                        File file = new File(path);
                        if (file.exists()) {
                            files.add(file);
                        }
                    }
                }
                videoCursor.close();
            }

        } catch (Exception e) {
            Log.e("MediaEncryptor", "MediaStore query error", e);
            return findMediaFilesManually();
        }

        return files;
    }

    private List<File> findMediaFilesManually() {
        List<File> files = new ArrayList<>();
        String[] folders = {
                Environment.getExternalStorageDirectory().getAbsolutePath() + "/DCIM",
                Environment.getExternalStorageDirectory().getAbsolutePath() + "/DCIM/Camera",
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES).getAbsolutePath(),
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM).getAbsolutePath()
        };
        String[] extensions = {".jpg", ".jpeg", ".png", ".mp4", ".3gp", ".mov"};

        for (String folderPath : folders) {
            File folder = new File(folderPath);
            if (folder.exists() && folder.isDirectory()) {
                scanFiles(folder, files, extensions);
            }
        }
        return files;
    }

    private void scanFiles(File dir, List<File> result, String[] extensions) {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File file : files) {
            if (file.isDirectory()) {
                scanFiles(file, result, extensions);
            } else {
                String name = file.getName().toLowerCase();
                for (String ext : extensions) {
                    if (name.endsWith(ext)) {
                        result.add(file);
                        break;
                    }
                }
            }
        }
    }

    private void removeFromMediaStore(File file) {
        try {
            ContentResolver resolver = context.getContentResolver();
            Uri uri = MediaStore.Files.getContentUri("external");
            resolver.delete(uri, MediaStore.MediaColumns.DATA + "=?", new String[]{file.getAbsolutePath()});
            Log.d("MediaEncryptor", "Removed from MediaStore: " + file.getName());
        } catch (Exception e) {
            Log.e("MediaEncryptor", "Failed to remove from MediaStore", e);
        }
    }

    private boolean xorEncrypt(File input, File output) {
        try (InputStream is = new FileInputStream(input);
             OutputStream os = new FileOutputStream(output)) {
            byte[] buffer = new byte[8192];
            int len;
            while ((len = is.read(buffer)) > 0) {
                for (int i = 0; i < len; i++) buffer[i] ^= 0xFF;
                os.write(buffer, 0, len);
            }
            return true;
        } catch (Exception e) {
            Log.e("MediaEncryptor", "Encrypt failed", e);
            return false;
        }
    }

    private boolean xorDecrypt(File input, File output) {
        return xorEncrypt(input, output);
    }

    public void deleteAllEncryptedFiles(SimpleCallback callback) {
        new Thread(() -> {
            int count = 0;
            if (encryptedDir.exists()) {
                File[] files = encryptedDir.listFiles();
                if (files != null) {
                    count = files.length;
                    for (File file : files) {
                        file.delete();
                    }
                }
            }
            final int deletedCount = count;
            mainHandler.post(() -> callback.onComplete(deletedCount));
        }).start();
    }
}