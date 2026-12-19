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
    public static final String EXTRA_ALREADY_AUTHENTICATED = "extra_already_authenticated";
    public static final String EXTRA_PREFILL_EMAIL = "extra_prefill_email";
    public static final String EXTRA_PREFILL_USER_ID = "extra_prefill_user_id";
    public static final String EXTRA_PREFILL_ACCESS_TOKEN = "extra_prefill_access_token";

    private static final int LOCATION_PERMISSION_REQUEST_CODE = 301;

    private ActivityRegisterBinding binding;
    private SessionManager sessionManager;
    private boolean isSeller;
    private boolean alreadyAuthenticated = false;
    private boolean isSubmitting = false;
    private CharSequence originalSubmitText;
    private String signedUpUserId = "";
    private String signedUpEmail = "";
    private String signedUpAccessToken = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityRegisterBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        sessionManager = new SessionManager(this);
        isSeller = getIntent().getBooleanExtra(EXTRA_IS_SELLER, false);
        alreadyAuthenticated = getIntent().getBooleanExtra(EXTRA_ALREADY_AUTHENTICATED, false);
        if (isSeller) {
            binding.tvRegisterTitle.setText("Daftar Mitra Toko");
            binding.tvRegisterHeadline.setText(alreadyAuthenticated
                    ? "Lengkapi Data Toko Anda"
                    : "Buka Galeri Kriya Anda");
            binding.tvGoLogin.setText("Masuk Toko");
        }
        if (alreadyAuthenticated) {
            String prefillEmail = getIntent().getStringExtra(EXTRA_PREFILL_EMAIL);
            String prefillUid = getIntent().getStringExtra(EXTRA_PREFILL_USER_ID);
            String prefillJwt = getIntent().getStringExtra(EXTRA_PREFILL_ACCESS_TOKEN);
            if (TextUtils.isEmpty(prefillUid)) prefillUid = sessionManager.getSupabaseUserId();
            if (TextUtils.isEmpty(prefillJwt)) prefillJwt = sessionManager.getSupabaseAccessToken();
            if (!TextUtils.isEmpty(prefillEmail)) {
                binding.etRegEmail.setText(prefillEmail);
                binding.etRegEmail.setEnabled(false);
                signedUpEmail = prefillEmail;
            }
            signedUpUserId = prefillUid != null ? prefillUid : "";
            signedUpAccessToken = prefillJwt != null ? prefillJwt : "";
            binding.etRegPassword.setEnabled(false);
            binding.etRegPassword.setHint("Sudah terverifikasi");
            binding.etRegConfirmPassword.setEnabled(false);
            binding.etRegConfirmPassword.setHint("Sudah terverifikasi");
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
            if (isSubmitting) return;

            String name = binding.etFullName.getText() != null
                    ? binding.etFullName.getText().toString().trim() : "";
            String email = binding.etRegEmail.getText() != null
                    ? binding.etRegEmail.getText().toString().trim() : "";
            String password = binding.etRegPassword.getText() != null
                    ? binding.etRegPassword.getText().toString().trim() : "";
            String confirm = binding.etRegConfirmPassword.getText() != null
                    ? binding.etRegConfirmPassword.getText().toString().trim() : "";

            if (TextUtils.isEmpty(email)) {
                binding.etRegEmail.setError("Email wajib diisi");
                return;
            }
            if (!alreadyAuthenticated) {
                if (!InputValidator.isValidPassword(password)) {
                    binding.etRegPassword.setError("Minimal 6 karakter");
                    return;
                }
                if (!password.equals(confirm)) {
                    binding.etRegConfirmPassword.setError("Konfirmasi kata sandi tidak sama");
                    return;
                }
            }

            String finalName = TextUtils.isEmpty(name) ? "Sobat Kriya" : name;
            setSubmittingState(true);

            // If user already authenticated (e.g. from SellerLoginActivity) or retrying after Auth, skip signUp
            if (!TextUtils.isEmpty(signedUpAccessToken)
                    && !TextUtils.isEmpty(signedUpUserId)
                    && (alreadyAuthenticated || email.equalsIgnoreCase(signedUpEmail))) {
                proceedAfterSignUp(signedUpUserId, email, signedUpAccessToken, finalName, name);
                return;
            }

            com.warungka.app.data.network.SupabaseDataClient.signUp(email, password, finalName,
                    new com.warungka.app.data.network.SupabaseDataClient.AuthCallback() {
                        @Override
                        public void onSuccess(com.warungka.app.data.network.SupabaseDataClient.AuthResult result) {
                            if (isFinishing() || binding == null) return;
                            if (result.requiresEmailConfirmation) {
                                setSubmittingState(false);
                                String confirmMsg = "Akun berhasil dibuat! Silakan cek kotak masuk email Anda untuk konfirmasi lalu masuk.";
                                if (com.warungka.app.BuildConfig.DEBUG) {
                                    confirmMsg += "\n\n[DEBUG] Jika ingin langsung masuk tanpa verifikasi email saat development, nonaktifkan 'Confirm email' di Supabase Auth.";
                                }
                                new AlertDialog.Builder(RegisterActivity.this)
                                        .setTitle("Konfirmasi Email")
                                        .setMessage(confirmMsg)
                                        .setPositiveButton("Masuk", (d, w) -> navigateToLoginScreen())
                                        .setCancelable(false)
                                        .show();
                                return;
                            }
                            if (com.warungka.app.BuildConfig.DEBUG) {
                                com.warungka.app.utils.AppLogger.d("RegisterAuth",
                                        "Email confirmation disabled in Supabase — entering active session directly.");
                            }
                            signedUpUserId = result.userId;
                            signedUpEmail = result.email;
                            signedUpAccessToken = result.accessToken;
                            sessionManager.saveSupabaseSession(result.accessToken, result.refreshToken, result.userId);
                            sessionManager.saveUser(finalName, result.email);

                            if (com.warungka.app.BuildConfig.DEBUG) {
                                setSubmittingState(false);
                                Intent otpIntent = new Intent(RegisterActivity.this, OtpVerificationActivity.class);
                                otpIntent.putExtra(OtpVerificationActivity.EXTRA_CONTACT, result.email);
                                otpIntent.putExtra(OtpVerificationActivity.EXTRA_DEMO_LOCAL, true);
                                otpIntent.putExtra(OtpVerificationActivity.EXTRA_USER_ID, result.userId);
                                otpIntent.putExtra(OtpVerificationActivity.EXTRA_ACCESS_TOKEN, result.accessToken);
                                otpIntent.putExtra(OtpVerificationActivity.EXTRA_FULL_NAME, finalName);
                                otpIntent.putExtra(OtpVerificationActivity.EXTRA_RAW_NAME, name);
                                otpIntent.putExtra(OtpVerificationActivity.EXTRA_IS_SELLER, isSeller);
                                startActivity(otpIntent);
                                return;
                            }

                            proceedAfterSignUp(result.userId, result.email, result.accessToken, finalName, name);
                        }

                        @Override
                        public void onError(String message) {
                            if (isFinishing() || binding == null) return;
                            String lower = message != null ? message.toLowerCase(Locale.ROOT) : "";
                            if (isSeller && (lower.contains("sudah terdaftar") || lower.contains("already registered") || lower.contains("already exists"))) {
                                // Deadlock recovery: sign in existing auth.users account, then check shop_members
                                recoverExistingSellerAccount(email, password, finalName, name);
                                return;
                            }
                            setSubmittingState(false);
                            showSignUpErrorDialog(message);
                        }
                    });
        });
    }

    private void recoverExistingSellerAccount(String email, String password, String finalName, String rawName) {
        com.warungka.app.data.network.SupabaseDataClient.signIn(email, password,
                new com.warungka.app.data.network.SupabaseDataClient.AuthCallback() {
                    @Override
                    public void onSuccess(com.warungka.app.data.network.SupabaseDataClient.AuthResult result) {
                        if (isFinishing() || binding == null) return;
                        signedUpUserId = result.userId;
                        signedUpEmail = result.email;
                        signedUpAccessToken = result.accessToken;
                        sessionManager.saveSupabaseSession(result.accessToken, result.refreshToken, result.userId);
                        sessionManager.saveUser(finalName, result.email);

                        WarungKaRepository repo = WarungKaRepository.getInstance(RegisterActivity.this);
                        com.warungka.app.data.network.SupabaseDataClient.fetchMyShopsAndSync(
                                result.userId, result.email, result.accessToken, repo,
                                new com.warungka.app.data.network.SupabaseDataClient.ShopsCallback() {
                                    @Override
                                    public void onSuccess(java.util.List<com.warungka.app.model.Store> stores) {
                                        if (isFinishing()) return;
                                        if (stores == null || stores.isEmpty()) {
                                            proceedAfterSignUp(result.userId, result.email, result.accessToken, finalName, rawName);
                                        } else {
                                            sessionManager.setActiveSellerStoreId(stores.get(0).getId());
                                            Intent intent = new Intent(RegisterActivity.this,
                                                    com.warungka.app.ui.main.SellerModeActivity.class);
                                            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                                            startActivity(intent);
                                            finish();
                                        }
                                    }

                                    @Override
                                    public void onError(String message) {
                                        if (isFinishing() || binding == null) return;
                                        setSubmittingState(false);
                                        Toast.makeText(RegisterActivity.this, message, Toast.LENGTH_LONG).show();
                                    }
                                });
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || binding == null) return;
                        setSubmittingState(false);
                        showSignUpErrorDialog("Email ini sudah terdaftar. Jika kata sandi berbeda, silakan masuk lewat halaman Masuk Toko.\n\n(" + message + ")");
                    }
                });
    }

    private void proceedAfterSignUp(String userId, String email, String accessToken,
                                    String finalName, String rawName) {
        WarungKaRepository repo = WarungKaRepository.getInstance(RegisterActivity.this);
        repo.recordCurrentDevice();
        com.warungka.app.data.network.SupabaseDataClient.upsertUserProfile(userId, finalName, email, accessToken);

        if (isSeller) {
            String storeName = TextUtils.isEmpty(rawName) ? "Toko Kriya" : rawName;
            com.warungka.app.data.network.SupabaseDataClient.createSellerShop(
                    userId, email, accessToken,
                    storeName, "Kriya Lokal", "Tasikmalaya", repo,
                    new com.warungka.app.data.network.SupabaseDataClient.CreateShopCallback() {
                        @Override
                        public void onSuccess(com.warungka.app.model.Store store) {
                            if (isFinishing()) return;
                            sessionManager.setActiveSellerStoreId(store.getId());
                            Toast.makeText(RegisterActivity.this,
                                    "Akun & toko mitra berhasil dibuat!", Toast.LENGTH_SHORT).show();
                            Intent intent = new Intent(RegisterActivity.this,
                                    com.warungka.app.ui.main.SellerModeActivity.class);
                            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                            startActivity(intent);
                            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                            finish();
                        }

                        @Override
                        public void onError(String message) {
                            if (isFinishing() || binding == null) return;
                            setSubmittingState(false);
                            new AlertDialog.Builder(RegisterActivity.this)
                                    .setTitle("Gagal Membuat Toko")
                                    .setMessage(message)
                                    .setPositiveButton("OK", null)
                                    .show();
                        }
                    });
        } else {
            com.warungka.app.data.network.SupabaseDataClient.syncPublicCatalog(
                    repo, accessToken, (ok, msg) -> {
                        if (isFinishing()) return;
                        Toast.makeText(RegisterActivity.this,
                                "Akun WarungKa berhasil dibuat!", Toast.LENGTH_SHORT).show();
                        Intent intent = new Intent(RegisterActivity.this, MainActivity.class);
                        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                        startActivity(intent);
                        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                        finish();
                    });
        }
    }

    private void setSubmittingState(boolean submitting) {
        isSubmitting = submitting;
        if (binding == null) return;
        if (originalSubmitText == null) {
            originalSubmitText = binding.btnRegisterSubmit.getText();
        }
        binding.btnRegisterSubmit.setEnabled(!submitting);
        binding.btnRegisterSubmit.setText(submitting ? "Mendaftarkan..." : originalSubmitText);
    }

    private void showSignUpErrorDialog(String message) {
        String lower = message != null ? message.toLowerCase(Locale.ROOT) : "";
        boolean suggestLogin = lower.contains("sudah terdaftar")
                || lower.contains("batas pengiriman email")
                || lower.contains("masuk");
        AlertDialog.Builder builder = new AlertDialog.Builder(this)
                .setTitle(suggestLogin ? "Pendaftaran Tidak Dapat Dilanjutkan" : "Gagal Mendaftar")
                .setMessage(message);
        if (suggestLogin) {
            builder.setPositiveButton("Masuk", (d, w) -> navigateToLoginScreen());
            builder.setNegativeButton("Tutup", null);
        } else {
            builder.setPositiveButton("OK", null);
        }
        builder.show();
    }

    private void navigateToLoginScreen() {
        Intent intent = new Intent(this, isSeller ? SellerLoginActivity.class : LoginActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startActivity(intent);
        finish();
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
