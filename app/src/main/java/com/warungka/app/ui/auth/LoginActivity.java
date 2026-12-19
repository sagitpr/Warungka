package com.warungka.app.ui.auth;

import android.content.Intent;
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

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.bumptech.glide.Glide;
import com.warungka.app.R;
import com.warungka.app.databinding.ActivityLoginBinding;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.ui.main.MainActivity;
import com.warungka.app.ui.main.SellerModeActivity;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.SessionManager;

public class LoginActivity extends AppCompatActivity {

    private static final long LOGIN_INLINE_DELAY_MS = 650L;

    private ActivityLoginBinding binding;
    private SessionManager sessionManager;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean isNavigating = false;
    private boolean isPasswordVisible = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityLoginBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        sessionManager = new SessionManager(this);

        Glide.with(this)
                .load("file:///android_asset/images/ic_logo_warungka.png")
                .error(R.drawable.ic_logo_warungka)
                .into(binding.imgBrand);

        applyTwoToneTexts();
        setupInteractions();
    }

    private void applyTwoToneTexts() {
        int emerald = ContextCompat.getColor(this, R.color.emerald_primary);

        String brand = "WarungKa";
        SpannableString brandSpan = new SpannableString(brand);
        brandSpan.setSpan(new ForegroundColorSpan(emerald), 6, brand.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        binding.tvTopBrandName.setText(brandSpan);
    }

    private void setupInteractions() {
        LiquidGlassAnimator.attachGlassFocusEffect(binding.etEmail, binding.containerEmailInput);
        LiquidGlassAnimator.attachGlassFocusEffect(binding.etPassword, binding.containerPasswordInput);

        LiquidGlassAnimator.attachGlassBubbleEffect(binding.btnBackLogin);
        LiquidGlassAnimator.attachGlassBubbleEffect(binding.tvForgotPassword);
        LiquidGlassAnimator.attachGlassBubbleEffect(binding.btnLogin);
        LiquidGlassAnimator.attachGlassBubbleEffect(binding.btnSocialGoogle);
        LiquidGlassAnimator.attachGlassBubbleEffect(binding.btnSocialFacebook);
        LiquidGlassAnimator.attachGlassBubbleEffect(binding.btnSocialApple);
        LiquidGlassAnimator.attachGlassBubbleEffect(binding.tvGoRegister);
        LiquidGlassAnimator.attachGlassBubbleEffect(binding.cardMitraWarungKa);

        binding.btnBackLogin.setOnClickListener(v -> finish());

        binding.btnTogglePassword.setOnClickListener(v -> {
            isPasswordVisible = !isPasswordVisible;
            if (isPasswordVisible) {
                binding.etPassword.setTransformationMethod(HideReturnsTransformationMethod.getInstance());
                binding.btnTogglePassword.setImageResource(R.drawable.ic_visibility);
            } else {
                binding.etPassword.setTransformationMethod(PasswordTransformationMethod.getInstance());
                binding.btnTogglePassword.setImageResource(R.drawable.ic_visibility_off);
            }
            if (binding.etPassword.getText() != null) {
                binding.etPassword.setSelection(binding.etPassword.getText().length());
            }
        });

        binding.tvForgotPassword.setOnClickListener(v ->
                startActivity(new Intent(LoginActivity.this, ForgotPasswordActivity.class)));

        binding.tvGoRegister.setOnClickListener(v ->
                startActivity(new Intent(LoginActivity.this, RegisterActivity.class)));

        binding.btnLogin.setOnClickListener(v -> {
            if (isNavigating) return;

            String email = binding.etEmail.getText() != null
                    ? binding.etEmail.getText().toString().trim() : "";
            String password = binding.etPassword.getText() != null
                    ? binding.etPassword.getText().toString().trim() : "";

            boolean hasError = false;
            if (TextUtils.isEmpty(email)) {
                binding.tvEmailError.setVisibility(View.VISIBLE);
                hasError = true;
            } else {
                binding.tvEmailError.setVisibility(View.GONE);
            }

            if (TextUtils.isEmpty(password)) {
                binding.tvPasswordError.setVisibility(View.VISIBLE);
                hasError = true;
            } else {
                binding.tvPasswordError.setVisibility(View.GONE);
            }

            if (hasError) return;

            if (sessionManager.hasPasswordHash() && !sessionManager.verifyPassword(password)) {
                binding.tvPasswordError.setText("Kata sandi tidak cocok");
                binding.tvPasswordError.setVisibility(View.VISIBLE);
                return;
            }

            sessionManager.saveUser(sessionManager.getUserName(), email);
            WarungKaRepository.getInstance(this).recordCurrentDevice();
            showInlineLoadingAndNavigate();
        });

        View.OnClickListener socialListener = v -> {
            if (isNavigating) return;
            sessionManager.saveUser("Sobat Kriya", "social@warungka.app");
            showInlineLoadingAndNavigate();
        };
        binding.btnSocialGoogle.setOnClickListener(socialListener);
        binding.btnSocialFacebook.setOnClickListener(socialListener);
        binding.btnSocialApple.setOnClickListener(socialListener);

        binding.cardMitraWarungKa.setOnClickListener(v ->
                startActivity(new Intent(LoginActivity.this, SellerLoginActivity.class)));
    }

    private void showInlineLoadingAndNavigate() {
        isNavigating = true;
        binding.etEmail.setEnabled(false);
        binding.etPassword.setEnabled(false);
        binding.btnLogin.setEnabled(false);
        binding.progressLoginBtn.setVisibility(View.VISIBLE);
        binding.tvLoginBtnText.setText("Memproses...");

        handler.postDelayed(() -> {
            Intent intent = new Intent(LoginActivity.this, MainActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
            finish();
        }, LOGIN_INLINE_DELAY_MS);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
        binding = null;
    }
}
