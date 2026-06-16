package com.sadcoding.secureshield;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.sadcoding.secureshield.utils.BiometricHelper;
import com.sadcoding.secureshield.utils.SecurityUtils;

public class PinAuthActivity extends AppCompatActivity {
    private EditText pinInput;
    private Button submitBtn, biometricBtn;
    private SecurityUtils securityUtils;
    private BiometricHelper biometricHelper;
    private boolean isExitAuth = false;
    private LinearLayout setupLayout, loginLayout;
    private EditText newPin, confirmPin;
    private Button setupPinBtn;
    private TextView errorMessage;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_pin_auth);

        securityUtils = SecurityUtils.getInstance(this);
        isExitAuth = getIntent().getBooleanExtra("is_exit_auth", false);


        pinInput = findViewById(R.id.pin_input);
        submitBtn = findViewById(R.id.submit_pin);
        biometricBtn = findViewById(R.id.biometric_btn);
        setupLayout = findViewById(R.id.setup_layout);
        loginLayout = findViewById(R.id.login_layout);
        newPin = findViewById(R.id.new_pin);
        confirmPin = findViewById(R.id.confirm_pin);
        setupPinBtn = findViewById(R.id.setup_pin_btn);
        errorMessage = findViewById(R.id.error_message);


        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
        }

        biometricHelper = new BiometricHelper(this, new BiometricHelper.OnBiometricCallback() {
            @Override
            public void onSuccess() {
                runOnUiThread(() -> {
                    Toast.makeText(PinAuthActivity.this, "Biometric authentication successful", Toast.LENGTH_SHORT).show();
                    handleSuccessfulAuth();
                });
            }

            @Override
            public void onFailure(String errorMessage) {
                runOnUiThread(() -> {
                    Toast.makeText(PinAuthActivity.this, errorMessage, Toast.LENGTH_SHORT).show();
                    showError(errorMessage);
                });
            }

            @Override
            public void onError(int errorCode, String errorMessage) {
                runOnUiThread(() -> {
                    Toast.makeText(PinAuthActivity.this, "Error: " + errorMessage, Toast.LENGTH_SHORT).show();
                    showError(errorMessage);
                });
            }
        });


        if (securityUtils.getStoredPinHash() == null) {
            showSetupMode();
        } else {
            showLoginMode();
        }

        setupListeners();
    }

    private void setupListeners() {
        submitBtn.setOnClickListener(v -> checkPin(pinInput.getText().toString()));
        biometricBtn.setOnClickListener(v -> {
            if (biometricHelper.isBiometricAvailable()) {
                biometricHelper.authenticateWithBiometrics();
            } else {
                Toast.makeText(this, "Biometric not available. Please use PIN.", Toast.LENGTH_LONG).show();
            }
        });
        setupPinBtn.setOnClickListener(v -> setupPin());
    }

    private void showSetupMode() {
        setupLayout.setVisibility(View.VISIBLE);
        loginLayout.setVisibility(View.GONE);
    }

    private void showLoginMode() {
        setupLayout.setVisibility(View.GONE);
        loginLayout.setVisibility(View.VISIBLE);
    }

    private void setupPin() {
        String pin1 = newPin.getText().toString();
        String pin2 = confirmPin.getText().toString();

        if (!securityUtils.isPinValid(pin1)) {
            showError("PIN must be 4-6 digits");
            return;
        }

        if (pin1.equals(pin2)) {
            securityUtils.savePin(pin1);
            Toast.makeText(this, "PIN set successfully", Toast.LENGTH_SHORT).show();
            handleSuccessfulAuth();
        } else {
            showError("PINs do not match");
        }
    }

    private void checkPin(String pin) {
        String storedHash = securityUtils.getStoredPinHash();

        if (storedHash != null && securityUtils.verifyPin(pin, storedHash)) {
            handleSuccessfulAuth();
        } else {
            showError("Wrong PIN. Please try again.");
            pinInput.setText("");
        }
    }



    private void handleSuccessfulAuth() {
        String nextActivity = getIntent().getStringExtra("next_activity");

        if (isExitAuth) {
            setResult(RESULT_OK);
            finish();
        } else if ("recovery".equals(nextActivity)) {
            startActivity(new Intent(this, RecoveryActivity.class));
            finish();
        } else {

            finish();
        }
    }

    private void showError(String message) {
        errorMessage.setText(message);
        errorMessage.setVisibility(View.VISIBLE);

        // Hide error after 3 seconds
        errorMessage.postDelayed(() -> errorMessage.setVisibility(View.GONE), 3000);
    }


}