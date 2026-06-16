package com.sadcoding.secureshield.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import android.util.Log;

import androidx.security.crypto.EncryptedSharedPreferences;
import androidx.security.crypto.MasterKeys;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public class SecurityUtils {
    private static final String TAG = "SecurityUtils";
    private static final String PREF_NAME = "secure_prefs";
    private static final String KEY_ALIAS = "vault_master_key";
    private static final String TRANSFORMATION = "AES/GCM/NoPadding";
    private static final int GCM_IV_LENGTH = 12;
    private static final int GCM_TAG_LENGTH = 128;

    private static SecurityUtils instance;
    private Context context;
    private SharedPreferences encryptedPrefs;
    private SecretKey masterKey;

    private SecurityUtils(Context context) {
        this.context = context.getApplicationContext();
        initEncryptedPrefs();
    }

    public static synchronized SecurityUtils getInstance(Context context) {
        if (instance == null) {
            instance = new SecurityUtils(context);
        }
        return instance;
    }

    private void initEncryptedPrefs() {
        try {
            String masterKeyAlias = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC);
            encryptedPrefs = EncryptedSharedPreferences.create(
                    PREF_NAME,
                    masterKeyAlias,
                    context,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            );
        } catch (Exception e) {
            Log.e(TAG, "Error initializing encrypted prefs", e);
        }
    }

    // Hash PIN using SHA-256
    public String hashPin(String pin) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(pin.getBytes(StandardCharsets.UTF_8));
            return Base64.encodeToString(hash, Base64.NO_WRAP);
        } catch (Exception e) {
            Log.e(TAG, "Error hashing PIN", e);
            return null;
        }
    }

    // Verify PIN
    public boolean verifyPin(String enteredPin, String storedHash) {
        String enteredHash = hashPin(enteredPin);
        return enteredHash != null && enteredHash.equals(storedHash);
    }

    // Generate secure random string
    public String generateSecureToken() {
        SecureRandom secureRandom = new SecureRandom();
        byte[] token = new byte[32];
        secureRandom.nextBytes(token);
        return Base64.encodeToString(token, Base64.NO_WRAP);
    }

    // Encrypt data with AES-GCM
    public String encryptData(String plainText) {
        try {
            generateMasterKey();
            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            cipher.init(Cipher.ENCRYPT_MODE, masterKey);

            byte[] iv = cipher.getIV();
            byte[] encryptedData = cipher.doFinal(plainText.getBytes(StandardCharsets.UTF_8));

            // Combine IV + encrypted data
            byte[] combined = new byte[iv.length + encryptedData.length];
            System.arraycopy(iv, 0, combined, 0, iv.length);
            System.arraycopy(encryptedData, 0, combined, iv.length, encryptedData.length);

            return Base64.encodeToString(combined, Base64.NO_WRAP);
        } catch (Exception e) {
            Log.e(TAG, "Encryption error", e);
            return null;
        }
    }

    // Decrypt data with AES-GCM
    public String decryptData(String encryptedText) {
        try {
            generateMasterKey();
            byte[] combined = Base64.decode(encryptedText, Base64.NO_WRAP);

            // Extract IV and encrypted data
            byte[] iv = Arrays.copyOfRange(combined, 0, GCM_IV_LENGTH);
            byte[] encryptedData = Arrays.copyOfRange(combined, GCM_IV_LENGTH, combined.length);

            Cipher cipher = Cipher.getInstance(TRANSFORMATION);
            GCMParameterSpec spec = new GCMParameterSpec(GCM_TAG_LENGTH, iv);
            cipher.init(Cipher.DECRYPT_MODE, masterKey, spec);

            byte[] decryptedData = cipher.doFinal(encryptedData);
            return new String(decryptedData, StandardCharsets.UTF_8);
        } catch (Exception e) {
            Log.e(TAG, "Decryption error", e);
            return null;
        }
    }

    private void generateMasterKey() throws Exception {
        if (masterKey == null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                KeyGenerator keyGenerator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
                KeyGenParameterSpec keySpec = new KeyGenParameterSpec.Builder(
                        KEY_ALIAS,
                        KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build();
                keyGenerator.init(keySpec);
                masterKey = keyGenerator.generateKey();
            } else {
                // Fallback for older devices
                masterKey = generateFallbackKey();
            }
        }
    }

    private SecretKey generateFallbackKey() {
        try {
            byte[] keyBytes = new byte[32];
            SecureRandom secureRandom = new SecureRandom();
            secureRandom.nextBytes(keyBytes);
            return new SecretKeySpec(keyBytes, "AES");
        } catch (Exception e) {
            Log.e(TAG, "Fallback key generation error", e);
            return null;
        }
    }

    // Clear sensitive data from memory
    public void clearSensitiveData(char[] data) {
        if (data != null) {
            Arrays.fill(data, ' ');
        }
    }

    // Prevent screenshot capture
    public void preventScreenshots(android.app.Activity activity) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.HONEYCOMB) {
            activity.getWindow().setFlags(
                    android.view.WindowManager.LayoutParams.FLAG_SECURE,
                    android.view.WindowManager.LayoutParams.FLAG_SECURE
            );
        }
    }

    // Save PIN securely
    public void savePin(String pin) {
        if (encryptedPrefs != null) {
            String hashedPin = hashPin(pin);
            encryptedPrefs.edit().putString("user_pin", hashedPin).apply();
        }
    }

    // Get stored PIN hash
    public String getStoredPinHash() {
        if (encryptedPrefs != null) {
            return encryptedPrefs.getString("user_pin", null);
        }
        return null;
    }

    // Validate PIN strength
    public boolean isPinValid(String pin) {
        if (pin == null) return false;
        // PIN must be 4-6 digits
        return pin.matches("\\d{4,6}");
    }

    // Generate random PIN (for reset functionality)
    public String generateRandomPin() {
        SecureRandom random = new SecureRandom();
        int pin = 1000 + random.nextInt(9000);
        return String.valueOf(pin);
    }
}