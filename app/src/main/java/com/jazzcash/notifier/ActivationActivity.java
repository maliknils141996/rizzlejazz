package com.jazzcash.notifier;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

public class ActivationActivity extends Activity {

    private static final String SUPPORT_WHATSAPP_NUMBER = "923067791206";

    private TextView tvDeviceId;
    private EditText etLicenseKey;
    private TextView tvStatusMessage;
    private Button btnActivate;
    private Button btnCopyDeviceId;
    private Button btnShareDeviceIdWhatsApp;
    private Button btnPasteLicenseKey;
    private Button btnWhatsAppSupport;
    private View llActivationPermBanner;
    private Button btnActivationAllowPerm;
    private String currentDeviceId;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // If license already active, jump straight to MainActivity
        if (LicenseManager.isLicenseActive(this)) {
            launchMainActivity();
            return;
        }

        setContentView(R.layout.activity_activation);

        tvDeviceId = findViewById(R.id.tvDeviceId);
        etLicenseKey = findViewById(R.id.etLicenseKey);
        tvStatusMessage = findViewById(R.id.tvStatusMessage);
        btnActivate = findViewById(R.id.btnActivate);
        btnCopyDeviceId = findViewById(R.id.btnCopyDeviceId);
        btnShareDeviceIdWhatsApp = findViewById(R.id.btnShareDeviceIdWhatsApp);
        btnPasteLicenseKey = findViewById(R.id.btnPasteLicenseKey);
        btnWhatsAppSupport = findViewById(R.id.btnWhatsAppSupport);
        llActivationPermBanner = findViewById(R.id.llActivationPermBanner);
        btnActivationAllowPerm = findViewById(R.id.btnActivationAllowPerm);

        currentDeviceId = LicenseManager.getDeviceId(this);
        tvDeviceId.setText(currentDeviceId);

        // Check live blacklist status on launch
        LicenseManager.checkBlacklistAsync(this, () -> runOnUiThread(() -> {
            showError("🚫 Yeh device block ho chuki hai! Naye mobile par apna license use karein ya Admin se rabta karein.");
        }));
        if (LicenseManager.isDeviceBlacklisted(this)) {
            showError("🚫 Yeh device block ho chuki hai! Admin se rabta karein.");
        }

        btnCopyDeviceId.setOnClickListener(v -> copyDeviceIdToClipboard());
        if (btnShareDeviceIdWhatsApp != null) {
            btnShareDeviceIdWhatsApp.setOnClickListener(v -> openWhatsAppForSupport());
        }
        if (btnPasteLicenseKey != null) {
            btnPasteLicenseKey.setOnClickListener(v -> pasteLicenseFromClipboard());
        }
        btnActivate.setOnClickListener(v -> handleActivation());
        btnWhatsAppSupport.setOnClickListener(v -> openWhatsAppForSupport());

        btnActivationAllowPerm.setOnClickListener(v -> {
            PermissionHelper.handleSmartSmsPermission(this);
        });

        // Prompt permissions directly on launch if not already granted
        if (!PermissionHelper.hasAllRequiredPermissions(this)) {
            PermissionHelper.requestAppPermissions(this);
        }
        updatePermissionBanner();
    }

    private void updatePermissionBanner() {
        boolean hasPerms = PermissionHelper.hasAllRequiredPermissions(this);
        if (llActivationPermBanner != null) {
            llActivationPermBanner.setVisibility(hasPerms ? View.GONE : View.VISIBLE);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (LicenseManager.isLicenseActive(this)) {
            launchMainActivity();
            return;
        }
        updatePermissionBanner();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        updatePermissionBanner();
        PermissionHelper.onPermissionResult(this);
    }

    private void handleActivation() {
        String key = etLicenseKey.getText().toString().trim();
        if (key.isEmpty()) {
            showError("Please enter your license key.");
            return;
        }

        LicenseManager.ValidationResult result = LicenseManager.activateLicense(this, key);
        if (result.success) {
            tvStatusMessage.setTextColor(Color.parseColor("#10B981"));
            tvStatusMessage.setText(result.message);
            Toast.makeText(this, result.message, Toast.LENGTH_LONG).show();

            // Smooth transition to Main Khata
            new Handler(Looper.getMainLooper()).postDelayed(this::launchMainActivity, 600);
        } else {
            showError(result.message);
        }
    }

    private void showError(String msg) {
        tvStatusMessage.setTextColor(Color.parseColor("#F43F5E"));
        tvStatusMessage.setText("⚠️ " + msg);
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
    }

    private void copyDeviceIdToClipboard() {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        ClipData clip = ClipData.newPlainText("Device ID", currentDeviceId);
        if (clipboard != null) {
            clipboard.setPrimaryClip(clip);
            Toast.makeText(this, "Device ID copied to clipboard: " + currentDeviceId, Toast.LENGTH_SHORT).show();
        }
    }

    private void pasteLicenseFromClipboard() {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null || !clipboard.hasPrimaryClip() || clipboard.getPrimaryClip() == null
                || clipboard.getPrimaryClip().getItemCount() == 0) {
            Toast.makeText(this, "Clipboard is empty", Toast.LENGTH_SHORT).show();
            return;
        }
        CharSequence text = clipboard.getPrimaryClip().getItemAt(0).coerceToText(this);
        if (text == null || text.toString().trim().isEmpty()) {
            Toast.makeText(this, "Clipboard is empty", Toast.LENGTH_SHORT).show();
            return;
        }
        String pasted = text.toString().trim();
        etLicenseKey.setText(pasted);
        etLicenseKey.setSelection(pasted.length());
        Toast.makeText(this, "License key pasted!", Toast.LENGTH_SHORT).show();
    }

    private void openWhatsAppForSupport() {
        try {
            String text = "Assalam-o-Alaikum! Mujhe PayVox Soundbox ka Trial / License chahiye.\nMy Device ID: " + currentDeviceId;
            String encoded = URLEncoder.encode(text, StandardCharsets.UTF_8.name());
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setData(Uri.parse("https://wa.me/" + SUPPORT_WHATSAPP_NUMBER + "?text=" + encoded));
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, "WhatsApp could not be opened: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void launchMainActivity() {
        Intent intent = new Intent(this, MainActivity.class);
        startActivity(intent);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }
}
