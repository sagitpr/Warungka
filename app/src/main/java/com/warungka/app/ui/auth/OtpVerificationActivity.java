package com.warungka.app.ui.auth;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.text.Editable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.bumptech.glide.Glide;
import com.warungka.app.BuildConfig;
import com.warungka.app.R;
import com.warungka.app.data.network.SupabaseDataClient;
import com.warungka.app.databinding.ActivityOtpVerificationBinding;
import com.warungka.app.model.Store;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.ui.main.MainActivity;
import com.warungka.app.ui.main.SellerModeActivity;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.NotificationHelper;
import com.warungka.app.utils.SessionManager;

import java.security.SecureRandom;
import java.util.Locale;

public class OtpVerificationActivity extends AppCompatActivity {

    public static final String EXTRA_CONTACT = "extra_contact";
    public static final String EXTRA_DEMO_LOCAL = "demo_local";
    public static final String EXTRA_USER_ID = "extra_user_id";
    public static final String EXTRA_ACCESS_TOKEN = "extra_access_token";
    public static final String EXTRA_FULL_NAME = "extra_full_name";
    public static final String EXTRA_RAW_NAME = "extra_raw_name";
    public static final String EXTRA_IS_SELLER = "extra_is_seller";

    private static final boolean ENABLE_LOCAL_OTP_DEMO = BuildConfig.DEBUG;
    private static final int DEMO_OTP_VALID_SECONDS = 120;

    private ActivityOtpVerificationBinding binding;
    private CountDownTimer resendTimer;
    private boolean canResend = false;
    private boolean isVerifying = false;
    private String contactEmail = "";

    private boolean isDemoLocal = false;
    private String demoUserId = "";
    private String demoAccessToken = "";
    private String demoFullName = "Sobat Kriya";
    private String demoRawName = "";
    private boolean demoIsSeller = false;

    private final SecureRandom secureRandom = new SecureRandom();
    private String generatedDemoOtp = "";
    private long demoOtpExpiresAtMs = 0L;

    private final ActivityResultLauncher<String> notifPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(), granted -> {
                if (granted && isDemoLocal && ENABLE_LOCAL_OTP_DEMO && !TextUtils.isEmpty(generatedDemoOtp)) {
                    NotificationHelper.notifyLocalDemoOtp(this, generatedDemoOtp, DEMO_OTP_VALID_SECONDS);
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityOtpVerificationBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        Glide.with(this)
                .load("file:///android_asset/images/ic_logo_warungka.png")
                .error(R.drawable.ic_logo_warungka)
                .into(binding.imgBrandOtp);

        Intent in = getIntent();
        String contact = in.getStringExtra(EXTRA_CONTACT);
        contactEmail = contact != null ? contact.trim() : "";

        isDemoLocal = ENABLE_LOCAL_OTP_DEMO && in.getBooleanExtra(EXTRA_DEMO_LOCAL, false);
        demoUserId = safeStr(in.getStringExtra(EXTRA_USER_ID));
        demoAccessToken = safeStr(in.getStringExtra(EXTRA_ACCESS_TOKEN));
        demoFullName = safeStr(in.getStringExtra(EXTRA_FULL_NAME));
        if (demoFullName.isEmpty()) demoFullName = "Sobat Kriya";
        demoRawName = safeStr(in.getStringExtra(EXTRA_RAW_NAME));
        demoIsSeller = in.getBooleanExtra(EXTRA_IS_SELLER, false);

        if (!contactEmail.isEmpty()) {
            binding.tvOtpSubtitle.setText("Masukkan 6 digit kode verifikasi untuk " + contactEmail);
        }

        if (isDemoLocal) {
            binding.tvDemoOtpNote.setVisibility(View.VISIBLE);
            issueLocalDemoOtpNotification();
        } else {
            binding.tvDemoOtpNote.setVisibility(View.GONE);
        }

        applyBrandTitle();
        setupOtpInputs();
        setupInteractions();
        startResendCountdown();
    }

    private void issueLocalDemoOtpNotification() {
        if (!ENABLE_LOCAL_OTP_DEMO) return;
        int code = 100000 + secureRandom.nextInt(900000);
        generatedDemoOtp = String.valueOf(code);
        demoOtpExpiresAtMs = System.currentTimeMillis() + (DEMO_OTP_VALID_SECONDS * 1000L);

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
        } else {
            NotificationHelper.notifyLocalDemoOtp(this, generatedDemoOtp, DEMO_OTP_VALID_SECONDS);
        }
        Toast.makeText(this, "[Demo Lokal] Kode OTP dikirim ke notifikasi perangkat.", Toast.LENGTH_SHORT).show();
    }

    private void applyBrandTitle() {
        int emerald = ContextCompat.getColor(this, R.color.emerald_primary);
        String brand = "WarungKa";
        SpannableString brandSpan = new SpannableString(brand);
        brandSpan.setSpan(new ForegroundColorSpan(emerald), 6, brand.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        binding.tvTopBrandOtp.setText(brandSpan);
    }

    private void setupOtpInputs() {
        EditText[] boxes = {
                binding.etOtp1, binding.etOtp2, binding.etOtp3,
                binding.etOtp4, binding.etOtp5, binding.etOtp6
        };

        for (int i = 0; i < boxes.length; i++) {
            final int index = i;
            boxes[i].addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                }

                @Override
                public void afterTextChanged(Editable s) {
                    if (s.length() == 1 && index < boxes.length - 1) {
                        boxes[index + 1].requestFocus();
                    } else if (s.length() == 0 && index > 0) {
                        boxes[index - 1].requestFocus();
                    }
                }
            });
        }
        boxes[0].requestFocus();
    }

    private void setupInteractions() {
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackOtp);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.tvResendOtp);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnVerifyOtp);

        binding.btnBackOtp.setOnClickListener(v -> finish());

        binding.tvResendOtp.setOnClickListener(v -> {
            if (!canResend || contactEmail.isEmpty()) return;
            if (isDemoLocal && ENABLE_LOCAL_OTP_DEMO) {
                issueLocalDemoOtpNotification();
                startResendCountdown();
                return;
            }
            canResend = false;
            binding.tvResendOtp.setText("Mengirim ulang...");
            SupabaseDataClient.sendPasswordRecoveryOtp(contactEmail, (ok, msg) -> {
                if (isFinishing() || binding == null) return;
                if (ok) {
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                    startResendCountdown();
                } else {
                    canResend = true;
                    binding.tvResendOtp.setText("Kirim ulang kode");
                    new AlertDialog.Builder(this)
                            .setTitle("Gagal Mengirim Ulang OTP")
                            .setMessage(msg)
                            .setPositiveButton("OK", null)
                            .show();
                }
            });
        });

        binding.btnVerifyOtp.setOnClickListener(v -> {
            if (isVerifying) return;
            String otpCode = readOtpInput();
            if (otpCode.length() < 6) {
                Toast.makeText(this, "Masukkan 6 digit kode OTP terlebih dahulu", Toast.LENGTH_SHORT).show();
                return;
            }
            if (contactEmail.isEmpty()) {
                Toast.makeText(this, "Kontak tidak ditemukan.", Toast.LENGTH_SHORT).show();
                return;
            }

            if (isDemoLocal && ENABLE_LOCAL_OTP_DEMO) {
                verifyDemoLocalOtp(otpCode);
                return;
            }

            isVerifying = true;
            binding.btnVerifyOtp.setEnabled(false);
            SupabaseDataClient.verifyRecoveryOtp(contactEmail, otpCode,
                    new SupabaseDataClient.AuthCallback() {
                        @Override
                        public void onSuccess(SupabaseDataClient.AuthResult result) {
                            if (isFinishing() || binding == null) return;
                            isVerifying = false;
                            binding.btnVerifyOtp.setEnabled(true);
                            Intent intent = new Intent(OtpVerificationActivity.this, ResetPasswordActivity.class);
                            intent.putExtra(ResetPasswordActivity.EXTRA_ACCESS_TOKEN, result.accessToken);
                            startActivity(intent);
                            finish();
                        }

                        @Override
                        public void onError(String message) {
                            if (isFinishing() || binding == null) return;
                            isVerifying = false;
                            binding.btnVerifyOtp.setEnabled(true);
                            new AlertDialog.Builder(OtpVerificationActivity.this)
                                    .setTitle("Verifikasi OTP Gagal")
                                    .setMessage(message)
                                    .setPositiveButton("OK", null)
                                    .show();
                        }
                    });
        });
    }

    private void verifyDemoLocalOtp(String otpCode) {
        if (System.currentTimeMillis() > demoOtpExpiresAtMs) {
            new AlertDialog.Builder(this)
                    .setTitle("OTP Demo Kedaluwarsa")
                    .setMessage("Kode OTP lokal telah kedaluwarsa (120 detik). Tekan 'Kirim ulang kode' untuk membuat kode baru.")
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }
        if (!otpCode.equals(generatedDemoOtp)) {
            new AlertDialog.Builder(this)
                    .setTitle("Kode OTP Tidak Cocok")
                    .setMessage("Periksa kembali 6 digit kode pada notifikasi [Demo Lokal] perangkat Anda.")
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }

        isVerifying = true;
        binding.btnVerifyOtp.setEnabled(false);
        binding.btnVerifyOtp.setText("Menyelesaikan...");

        SessionManager sessionManager = new SessionManager(this);
        WarungKaRepository repo = WarungKaRepository.getInstance(this);
        repo.recordCurrentDevice();
        SupabaseDataClient.upsertUserProfile(demoUserId, demoFullName, contactEmail, demoAccessToken);

        if (demoIsSeller) {
            String storeName = TextUtils.isEmpty(demoRawName) ? "Toko Kriya" : demoRawName;
            SupabaseDataClient.createSellerShop(
                    demoUserId, contactEmail, demoAccessToken,
                    storeName, "Kriya Lokal", "Tasikmalaya", repo,
                    new SupabaseDataClient.CreateShopCallback() {
                        @Override
                        public void onSuccess(Store store) {
                            if (isFinishing()) return;
                            sessionManager.setActiveSellerStoreId(store.getId());
                            Toast.makeText(OtpVerificationActivity.this,
                                    "Akun & toko mitra berhasil diverifikasi!", Toast.LENGTH_SHORT).show();
                            Intent intent = new Intent(OtpVerificationActivity.this, SellerModeActivity.class);
                            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                            startActivity(intent);
                            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                            finish();
                        }

                        @Override
                        public void onError(String message) {
                            if (isFinishing() || binding == null) return;
                            isVerifying = false;
                            binding.btnVerifyOtp.setEnabled(true);
                            binding.btnVerifyOtp.setText("Verifikasi");
                            Toast.makeText(OtpVerificationActivity.this, message, Toast.LENGTH_LONG).show();
                        }
                    });
        } else {
            SupabaseDataClient.syncPublicCatalog(repo, demoAccessToken, (ok, msg) -> {
                if (isFinishing()) return;
                Toast.makeText(OtpVerificationActivity.this,
                        "Akun WarungKa berhasil diverifikasi!", Toast.LENGTH_SHORT).show();
                Intent intent = new Intent(OtpVerificationActivity.this, MainActivity.class);
                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                startActivity(intent);
                overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
                finish();
            });
        }
    }

    private String readOtpInput() {
        return getText(binding.etOtp1)
                + getText(binding.etOtp2)
                + getText(binding.etOtp3)
                + getText(binding.etOtp4)
                + getText(binding.etOtp5)
                + getText(binding.etOtp6);
    }

    private static String getText(EditText et) {
        return et.getText() != null ? et.getText().toString().trim() : "";
    }

    private static String safeStr(String s) {
        return s != null ? s : "";
    }

    private void startResendCountdown() {
        if (resendTimer != null) resendTimer.cancel();
        canResend = false;
        resendTimer = new CountDownTimer(25000L, 1000L) {
            @Override
            public void onTick(long millisUntilFinished) {
                long sec = millisUntilFinished / 1000L;
                binding.tvResendOtp.setText(String.format(Locale.getDefault(), "Kirim ulang (00:%02d)", sec));
            }

            @Override
            public void onFinish() {
                canResend = true;
                binding.tvResendOtp.setText("Kirim ulang kode");
            }
        }.start();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (resendTimer != null) resendTimer.cancel();
        binding = null;
    }
}
