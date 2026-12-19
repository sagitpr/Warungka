package com.warungka.app.ui.auth;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationManager;
import android.os.Bundle;
import android.provider.Settings;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.TextUtils;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.bumptech.glide.Glide;
import com.warungka.app.R;
import com.warungka.app.databinding.ActivityRegisterBinding;
import com.warungka.app.domain.InputValidator;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.ui.components.LegalBottomSheetDialog;
import com.warungka.app.ui.main.MainActivity;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.SessionManager;

import java.io.IOException;
import java.util.List;
import java.util.Locale;

public class RegisterActivity extends AppCompatActivity {

    public static final String EXTRA_IS_SELLER = "extra_is_seller";

    private static final int LOCATION_PERMISSION_REQUEST_CODE = 301;

    private ActivityRegisterBinding binding;
    private SessionManager sessionManager;
    private boolean isSeller;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityRegisterBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        sessionManager = new SessionManager(this);
        isSeller = getIntent().getBooleanExtra(EXTRA_IS_SELLER, false);
        if (isSeller) {
            binding.tvRegisterTitle.setText("Daftar Mitra Toko");
            binding.tvRegisterHeadline.setText("Buka Galeri Kriya Anda");
            binding.tvGoLogin.setText("Masuk Toko");
        }

        Glide.with(this)
                .load("file:///android_asset/images/ic_logo_warungka.png")
                .error(R.drawable.ic_logo_warungka)
                .into(binding.imgBrandRegister);

        applyTwoToneTexts();
        setupGlassBubbleInteractions();
    }

    private void applyTwoToneTexts() {
        int emerald = ContextCompat.getColor(this, R.color.emerald_primary);

        String brand = "WarungKa";
        SpannableString brandSpan = new SpannableString(brand);
        brandSpan.setSpan(new ForegroundColorSpan(emerald), 6, brand.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        binding.tvTopBrandRegister.setText(brandSpan);

        String termsText = "Saya menyetujui Syarat & Ketentuan serta Kebijakan Privasi WarungKa.";
        SpannableString termsSpan = new SpannableString(termsText);

        int termsStart = termsText.indexOf("Syarat & Ketentuan");
        if (termsStart >= 0) {
            int termsEnd = termsStart + "Syarat & Ketentuan".length();
            termsSpan.setSpan(new ClickableSpan() {
                @Override
                public void onClick(@NonNull View widget) {
                    LegalBottomSheetDialog.newInstance(LegalBottomSheetDialog.TYPE_TERMS)
                            .show(getSupportFragmentManager(), "LegalTerms");
                }

                @Override
                public void updateDrawState(@NonNull TextPaint ds) {
                    super.updateDrawState(ds);
                    ds.setColor(emerald);
                    ds.setUnderlineText(true);
                }
            }, termsStart, termsEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }

        int privStart = termsText.indexOf("Kebijakan Privasi");
        if (privStart >= 0) {
            int privEnd = privStart + "Kebijakan Privasi".length();
            termsSpan.setSpan(new ClickableSpan() {
                @Override
                public void onClick(@NonNull View widget) {
                    LegalBottomSheetDialog.newInstance(LegalBottomSheetDialog.TYPE_PRIVACY)
                            .show(getSupportFragmentManager(), "LegalPrivacy");
                }

                @Override
                public void updateDrawState(@NonNull TextPaint ds) {
                    super.updateDrawState(ds);
                    ds.setColor(emerald);
                    ds.setUnderlineText(true);
                }
            }, privStart, privEnd, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }

        binding.tvRegisterTerms.setText(termsSpan);
        binding.tvRegisterTerms.setMovementMethod(LinkMovementMethod.getInstance());
        binding.tvRegisterTerms.setHighlightColor(Color.TRANSPARENT);
    }

    private void setupGlassBubbleInteractions() {
        LiquidGlassAnimator.attachGlassFocusEffect(binding.etFullName, binding.containerFullName);
        LiquidGlassAnimator.attachGlassFocusEffect(binding.etRegEmail, binding.containerRegEmail);
        LiquidGlassAnimator.attachGlassFocusEffect(binding.etPhone, binding.containerPhone);
        LiquidGlassAnimator.attachGlassFocusEffect(binding.etRegPassword, binding.containerRegPassword);
        LiquidGlassAnimator.attachGlassFocusEffect(binding.etRegConfirmPassword, binding.containerRegConfirmPassword);
        LiquidGlassAnimator.attachGlassFocusEffect(binding.etAddress, binding.containerAddress);

        LiquidGlassAnimator.attachGlassBubbleEffect(binding.btnBackRegister);
        LiquidGlassAnimator.attachGlassBubbleEffect(binding.tvQuickDetect);
        LiquidGlassAnimator.attachGlassBubbleEffect(binding.btnRegisterSubmit);
        LiquidGlassAnimator.attachGlassBubbleEffect(binding.tvGoLogin);

        binding.btnBackRegister.setOnClickListener(v -> finish());
        binding.tvGoLogin.setOnClickListener(v -> {
            if (isSeller) {
                startActivity(new Intent(RegisterActivity.this, SellerLoginActivity.class));
            }
            finish();
        });

        binding.tvQuickDetect.setOnClickListener(v -> handleQuickDetectLocation());

        binding.btnRegisterSubmit.setOnClickListener(v -> {
            String name = binding.etFullName.getText() != null
                    ? binding.etFullName.getText().toString().trim() : "";
            String email = binding.etRegEmail.getText() != null
                    ? binding.etRegEmail.getText().toString().trim() : "";
            String password = binding.etRegPassword.getText() != null
                    ? binding.etRegPassword.getText().toString().trim() : "";
            String confirm = binding.etRegConfirmPassword.getText() != null
                    ? binding.etRegConfirmPassword.getText().toString().trim() : "";

            if (!TextUtils.isEmpty(password) && !InputValidator.isValidPassword(password)) {
                binding.etRegPassword.setError("Minimal 6 karakter");
                return;
            }
            if (!TextUtils.isEmpty(password) && !password.equals(confirm)) {
                binding.etRegConfirmPassword.setError("Konfirmasi kata sandi tidak sama");
                return;
            }

            sessionManager.saveUser(
                    TextUtils.isEmpty(name) ? "Sobat Kriya" : name,
                    TextUtils.isEmpty(email) ? "sobat@warungka.app" : email
            );
            if (!TextUtils.isEmpty(password)) {
                sessionManager.setPassword(password);
            }
            WarungKaRepository repo = WarungKaRepository.getInstance(this);
            repo.recordCurrentDevice();
            if (isSeller) {
                repo.ensureShopMember(
                        sessionManager.getActiveSellerStoreId(),
                        TextUtils.isEmpty(email) ? "sobat@warungka.app" : email,
                        "owner"
                );
            }

            Toast.makeText(this, isSeller
                    ? "Akun mitra toko berhasil dibuat!"
                    : "Akun WarungKa berhasil dibuat!", Toast.LENGTH_SHORT).show();
            Intent intent = new Intent(RegisterActivity.this,
                    isSeller ? com.warungka.app.ui.main.SellerModeActivity.class : MainActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            finish();
        });
    }

    private void handleQuickDetectLocation() {
        boolean hasFine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        boolean hasCoarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;

        if (!hasFine && !hasCoarse) {
            ActivityCompat.requestPermissions(
                    this,
                    new String[]{Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION},
                    LOCATION_PERMISSION_REQUEST_CODE
            );
            return;
        }

        if (!isLocationEnabled()) {
            new AlertDialog.Builder(this)
                    .setTitle("Aktifkan Lokasi / GPS")
                    .setMessage("Untuk menggunakan Deteksi Cepat, aktifkan layanan Lokasi (GPS) pada perangkat Anda terlebih dahulu.")
                    .setPositiveButton("Buka Pengaturan", (dialog, which) ->
                            startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)))
                    .setNegativeButton("Batal", null)
                    .show();
            return;
        }

        detectCurrentArea();
    }

    private boolean isLocationEnabled() {
        LocationManager locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        if (locationManager == null) return false;
        return locationManager.isProviderEnabled(LocationManager.GPS_PROVIDER)
                || locationManager.isProviderEnabled(LocationManager.NETWORK_PROVIDER);
    }

    @SuppressLint("MissingPermission")
    private void detectCurrentArea() {
        LocationManager locationManager = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        if (locationManager == null) return;

        Location location = locationManager.getLastKnownLocation(LocationManager.GPS_PROVIDER);
        if (location == null) {
            location = locationManager.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
        }

        if (location != null) {
            Geocoder geocoder = new Geocoder(this, new Locale("in", "ID"));
            try {
                List<Address> addresses = geocoder.getFromLocation(location.getLatitude(), location.getLongitude(), 1);
                if (addresses != null && !addresses.isEmpty()) {
                    Address address = addresses.get(0);
                    StringBuilder sb = new StringBuilder();
                    if (address.getSubLocality() != null) sb.append(address.getSubLocality());
                    if (address.getLocality() != null) {
                        if (sb.length() > 0) sb.append(", ");
                        sb.append(address.getLocality());
                    }
                    if (address.getPostalCode() != null) {
                        if (sb.length() > 0) sb.append(" ");
                        sb.append(address.getPostalCode());
                    }
                    binding.etAddress.setText(sb.length() > 0 ? sb.toString() : address.getAddressLine(0));
                    Toast.makeText(this, "Lokasi berhasil dideteksi", Toast.LENGTH_SHORT).show();
                    return;
                }
            } catch (IOException ignored) {
            }
            binding.etAddress.setText(String.format(Locale.getDefault(),
                    "Lat %.4f, Lng %.4f", location.getLatitude(), location.getLongitude()));
            Toast.makeText(this, "Koordinat GPS terdeteksi", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "GPS aktif. Mencari sinyal lokasi, coba lagi sebentar.", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == LOCATION_PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                handleQuickDetectLocation();
            } else {
                Toast.makeText(this, "Izin lokasi diperlukan untuk Deteksi Cepat", Toast.LENGTH_SHORT).show();
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        binding = null;
    }
}
