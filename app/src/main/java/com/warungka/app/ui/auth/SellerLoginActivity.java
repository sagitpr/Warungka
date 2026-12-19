package com.warungka.app.ui.auth;

import android.app.ActivityManager;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.method.HideReturnsTransformationMethod;
import android.text.method.PasswordTransformationMethod;
import android.text.style.ForegroundColorSpan;
import android.view.View;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.bumptech.glide.Glide;
import com.warungka.app.BuildConfig;
import com.warungka.app.R;
import com.warungka.app.databinding.ActivitySellerLoginBinding;
import com.warungka.app.model.Store;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.ui.main.SellerModeActivity;
import com.warungka.app.utils.AppLogger;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.SessionManager;

import java.util.List;

/**
 * Dedicated Seller / Mitra Toko sign-in screen.
 * Security rule: NEVER displays public store lists before authentication.
 * After login, fetches stores linked to the user via shop_members and opens SellerModeActivity.
 */
public class SellerLoginActivity extends AppCompatActivity {

    private static final long LOGIN_INLINE_DELAY_MS = 500L;

    private ActivitySellerLoginBinding binding;
    private SessionManager sessionManager;
    private WarungKaRepository repository;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean isNavigating = false;
    private boolean isPasswordVisible = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySellerLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        sessionManager = new SessionManager(this);
        repository = WarungKaRepository.getInstance(this);

        Glide.with(this)
                .load("file:///android_asset/images/ic_logo_warungka.png")
                .error(R.drawable.ic_logo_warungka)
                .into(binding.imgBrandSeller);

        applyTwoToneBrand();
        setupInteractions();
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                handleBackNavigation();
            }
        });
    }

    private void applyTwoToneBrand() {
        int emerald = ContextCompat.getColor(this, R.color.emerald_primary);
        String brand = "WarungKa";
        SpannableString span = new SpannableString(brand);
        span.setSpan(new ForegroundColorSpan(emerald), 6, brand.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        binding.tvTopBrandSeller.setText(span);
    }

    private void setupInteractions() {
        LiquidGlassAnimator.attachGlassFocusEffect(binding.etSellerEmail, binding.containerSellerEmail);
        LiquidGlassAnimator.attachGlassFocusEffect(binding.etSellerPassword, binding.containerSellerPassword);

        LiquidGlassAnimator.attachGlassBubbleEffect(binding.btnBackSellerLogin);
        LiquidGlassAnimator.attachGlassBubbleEffect(binding.tvSellerForgotPassword);
        LiquidGlassAnimator.attachGlassBubbleEffect(binding.btnSellerLogin);
        LiquidGlassAnimator.attachGlassBubbleEffect(binding.tvGoRegisterSeller);
        LiquidGlassAnimator.attachGlassBubbleEffect(binding.tvBackToBuyerLogin);

        binding.btnBackSellerLogin.setOnClickListener(v -> handleBackNavigation());
        binding.tvBackToBuyerLogin.setOnClickListener(v -> handleBackNavigation());

        binding.btnToggleSellerPassword.setOnClickListener(v -> {
            isPasswordVisible = !isPasswordVisible;
            if (isPasswordVisible) {
                binding.etSellerPassword.setTransformationMethod(HideReturnsTransformationMethod.getInstance());
                binding.btnToggleSellerPassword.setImageResource(R.drawable.ic_visibility);
            } else {
                binding.etSellerPassword.setTransformationMethod(PasswordTransformationMethod.getInstance());
                binding.btnToggleSellerPassword.setImageResource(R.drawable.ic_visibility_off);
            }
            if (binding.etSellerPassword.getText() != null) {
                binding.etSellerPassword.setSelection(binding.etSellerPassword.getText().length());
            }
        });

        binding.tvSellerForgotPassword.setOnClickListener(v ->
                startActivity(new Intent(SellerLoginActivity.this, ForgotPasswordActivity.class)));

        binding.tvGoRegisterSeller.setOnClickListener(v -> {
            Intent intent = new Intent(SellerLoginActivity.this, RegisterActivity.class);
            intent.putExtra(RegisterActivity.EXTRA_IS_SELLER, true);
            startActivity(intent);
        });

        binding.btnSellerLogin.setOnClickListener(v -> submitSellerLogin());
    }

    private void submitSellerLogin() {
        if (isNavigating) return;

        String email = binding.etSellerEmail.getText() != null
                ? binding.etSellerEmail.getText().toString().trim() : "";
        String password = binding.etSellerPassword.getText() != null
                ? binding.etSellerPassword.getText().toString().trim() : "";

        boolean hasError = false;
        if (TextUtils.isEmpty(email)) {
            binding.tvSellerEmailError.setVisibility(View.VISIBLE);
            hasError = true;
        } else {
            binding.tvSellerEmailError.setVisibility(View.GONE);
        }

        if (TextUtils.isEmpty(password)) {
            binding.tvSellerPasswordError.setText("Kata sandi wajib diisi");
            binding.tvSellerPasswordError.setVisibility(View.VISIBLE);
            hasError = true;
        } else {
            binding.tvSellerPasswordError.setVisibility(View.GONE);
        }

        if (hasError) return;

        // Authenticate against Supabase Auth, then fetch shops via shop_members
        setLoadingState(true);
        com.warungka.app.data.network.SupabaseDataClient.signIn(email, password,
                new com.warungka.app.data.network.SupabaseDataClient.AuthCallback() {
                    @Override
                    public void onSuccess(com.warungka.app.data.network.SupabaseDataClient.AuthResult result) {
                        if (isFinishing() || binding == null) return;
                        if (result.requiresEmailConfirmation) {
                            setLoadingState(false);
                            binding.tvSellerPasswordError.setText("Silakan konfirmasi email Anda terlebih dahulu.");
                            binding.tvSellerPasswordError.setVisibility(View.VISIBLE);
                            return;
                        }
                        sessionManager.saveSupabaseSession(result.accessToken, result.refreshToken, result.userId);
                        com.warungka.app.data.network.SupabaseDataClient.fetchMyShopsAndSync(
                                result.userId, result.email, result.accessToken, repository,
                                new com.warungka.app.data.network.SupabaseDataClient.ShopsCallback() {
                                    @Override
                                    public void onSuccess(List<Store> memberStores) {
                                        if (isFinishing() || binding == null) return;
                                        if (memberStores.isEmpty()) {
                                            setLoadingState(false);
                                            showNoMembershipDialog(result.email);
                                            return;
                                        }
                                        if (memberStores.size() == 1) {
                                            enterDashboard(result.email, memberStores.get(0));
                                        } else {
                                            setLoadingState(false);
                                            showPostAuthStorePicker(result.email, memberStores);
                                        }
                                    }

                                    @Override
                                    public void onError(String message) {
                                        if (isFinishing() || binding == null) return;
                                        setLoadingState(false);
                                        binding.tvSellerPasswordError.setText(message);
                                        binding.tvSellerPasswordError.setVisibility(View.VISIBLE);
                                    }
                                });
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || binding == null) return;
                        setLoadingState(false);
                        binding.tvSellerPasswordError.setText(message);
                        binding.tvSellerPasswordError.setVisibility(View.VISIBLE);
                    }
                });
    }

    private void showNoMembershipDialog(String email) {
        new AlertDialog.Builder(this)
                .setTitle("Belum Ada Keanggotaan Toko")
                .setMessage("Akun " + email + " belum terdaftar sebagai pemilik/staf toko di perangkat ini.\n"
                        + "Daftar Mitra Toko baru atau hubungkan ke toko yang sudah terdaftar.")
                .setPositiveButton("Daftar Mitra Toko", (d, w) -> {
                    Intent intent = new Intent(SellerLoginActivity.this, RegisterActivity.class);
                    intent.putExtra(RegisterActivity.EXTRA_IS_SELLER, true);
                    intent.putExtra(RegisterActivity.EXTRA_ALREADY_AUTHENTICATED, true);
                    intent.putExtra(RegisterActivity.EXTRA_PREFILL_EMAIL, email);
                    intent.putExtra(RegisterActivity.EXTRA_PREFILL_USER_ID, sessionManager.getSupabaseUserId());
                    intent.putExtra(RegisterActivity.EXTRA_PREFILL_ACCESS_TOKEN, sessionManager.getSupabaseAccessToken());
                    startActivity(intent);
                })
                .setNegativeButton("Tutup", null)
                .show();
    }

    private void showPostAuthStorePicker(String email, List<Store> stores) {
        String[] names = new String[stores.size()];
        for (int i = 0; i < stores.size(); i++) {
            names[i] = stores.get(i).getName() + " • " + stores.get(i).getCategory();
        }
        new AlertDialog.Builder(this)
                .setTitle("Pilih Toko Anda")
                .setItems(names, (dialog, which) -> enterDashboard(email, stores.get(which)))
                .setNegativeButton("Batal", null)
                .show();
    }

    private void enterDashboard(String email, Store store) {
        sessionManager.setActiveSellerStoreId(store.getId());
        sessionManager.saveUser(store.getName(), email);
        repository.recordCurrentDevice();

        Toast.makeText(this, "Masuk ke " + store.getName(), Toast.LENGTH_SHORT).show();
        Intent intent = new Intent(SellerLoginActivity.this, SellerModeActivity.class);
        startActivity(intent);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }

    private void setLoadingState(boolean loading) {
        isNavigating = loading;
        binding.etSellerEmail.setEnabled(!loading);
        binding.etSellerPassword.setEnabled(!loading);
        binding.btnSellerLogin.setEnabled(!loading);
        binding.progressSellerLoginBtn.setVisibility(loading ? View.VISIBLE : View.GONE);
        binding.tvSellerLoginBtnText.setText(loading ? "Memverifikasi..." : "Masuk ke Toko");
    }

    private void handleBackNavigation() {
        boolean taskRoot = isTaskRoot();
        int stackCount = getTaskActivityCount();
        if (BuildConfig.DEBUG) {
            AppLogger.d("SellerLoginNav", "handleBackNavigation: isTaskRoot=" + taskRoot
                    + ", stackCount=" + stackCount + ", isNavigating=" + isNavigating);
        }
        if (taskRoot) {
            try {
                Intent intent = new Intent(SellerLoginActivity.this, LoginActivity.class);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(intent);
                overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            } catch (Exception e) {
                if (BuildConfig.DEBUG) {
                    AppLogger.e("SellerLoginNav", "Error navigating from SellerLoginActivity root to LoginActivity", e);
                }
            }
        }
        finish();
    }

    private int getTaskActivityCount() {
        try {
            ActivityManager am = (ActivityManager) getSystemService(ACTIVITY_SERVICE);
            if (am != null) {
                List<ActivityManager.AppTask> tasks = am.getAppTasks();
                if (tasks != null && !tasks.isEmpty()) {
                    ActivityManager.RecentTaskInfo info = tasks.get(0).getTaskInfo();
                    if (info != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                        return info.numActivities;
                    }
                }
            }
        } catch (Exception e) {
            if (BuildConfig.DEBUG) {
                AppLogger.e("SellerLoginNav", "Failed reading stackCount", e);
            }
        }
        return -1;
    }

    @Override
    protected void onDestroy() {
        if (BuildConfig.DEBUG) {
            AppLogger.d("SellerLoginNav", "onDestroy: isFinishing=" + isFinishing() + ", isTaskRoot=" + isTaskRoot());
        }
        handler.removeCallbacksAndMessages(null);
        if (binding != null) {
            binding.btnBackSellerLogin.setOnClickListener(null);
            binding.tvBackToBuyerLogin.setOnClickListener(null);
            binding.btnSellerLogin.setOnClickListener(null);
            binding.btnToggleSellerPassword.setOnClickListener(null);
            binding.tvSellerForgotPassword.setOnClickListener(null);
            binding.tvGoRegisterSeller.setOnClickListener(null);
            binding = null;
        }
        super.onDestroy();
    }
}
