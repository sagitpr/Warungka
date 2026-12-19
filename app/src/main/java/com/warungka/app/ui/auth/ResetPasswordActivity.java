package com.warungka.app.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.method.HideReturnsTransformationMethod;
import android.text.method.PasswordTransformationMethod;
import android.text.style.ForegroundColorSpan;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.bumptech.glide.Glide;
import com.warungka.app.R;
import com.warungka.app.databinding.ActivityResetPasswordBinding;
import com.warungka.app.utils.LiquidGlassAnimator;

public class ResetPasswordActivity extends AppCompatActivity {

    public static final String EXTRA_ACCESS_TOKEN = "extra_access_token";

    private ActivityResetPasswordBinding binding;
    private boolean isNewPassVisible = false;
    private boolean isConfirmPassVisible = false;
    private String recoveryAccessToken = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityResetPasswordBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        recoveryAccessToken = getIntent().getStringExtra(EXTRA_ACCESS_TOKEN);
        if (recoveryAccessToken == null) recoveryAccessToken = "";

        Glide.with(this)
                .load("file:///android_asset/images/ic_logo_warungka.png")
                .error(R.drawable.ic_logo_warungka)
                .into(binding.imgBrandReset);

        applyBrandTitle();
        setupInteractions();
    }

    private void applyBrandTitle() {
        int emerald = ContextCompat.getColor(this, R.color.emerald_primary);
        String brand = "WarungKa";
        SpannableString brandSpan = new SpannableString(brand);
        brandSpan.setSpan(new ForegroundColorSpan(emerald), 6, brand.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        binding.tvTopBrandReset.setText(brandSpan);
    }

    private void setupInteractions() {
        LiquidGlassAnimator.attachGlassFocusEffect(binding.etNewPassword, binding.containerNewPassword);
        LiquidGlassAnimator.attachGlassFocusEffect(binding.etConfirmNewPassword, binding.containerConfirmNewPassword);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackReset);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnSavePassword);

        binding.btnBackReset.setOnClickListener(v -> finish());

        binding.btnToggleNewPassword.setOnClickListener(v -> {
            isNewPassVisible = !isNewPassVisible;
            togglePasswordField(binding.etNewPassword, binding.btnToggleNewPassword, isNewPassVisible);
        });

        binding.btnToggleConfirmPassword.setOnClickListener(v -> {
            isConfirmPassVisible = !isConfirmPassVisible;
            togglePasswordField(binding.etConfirmNewPassword, binding.btnToggleConfirmPassword, isConfirmPassVisible);
        });

        binding.btnSavePassword.setOnClickListener(v -> {
            String newPass = binding.etNewPassword.getText() != null
                    ? binding.etNewPassword.getText().toString().trim() : "";
            String confirmPass = binding.etConfirmNewPassword.getText() != null
                    ? binding.etConfirmNewPassword.getText().toString().trim() : "";

            if (newPass.length() < 6) {
                binding.etNewPassword.setError("Minimal 6 karakter");
                return;
            }
            if (!newPass.equals(confirmPass)) {
                binding.etConfirmNewPassword.setError("Konfirmasi kata sandi tidak sama");
                return;
            }
            if (recoveryAccessToken.isEmpty()) {
                Toast.makeText(this, "Sesi OTP tidak valid. Ulangi proses Lupa Kata Sandi.", Toast.LENGTH_LONG).show();
                return;
            }

            binding.btnSavePassword.setEnabled(false);
            com.warungka.app.data.network.SupabaseDataClient.updatePasswordWithToken(
                    recoveryAccessToken, newPass, (ok, msg) -> {
                        if (isFinishing() || binding == null) return;
                        binding.btnSavePassword.setEnabled(true);
                        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                        if (ok) {
                            Intent intent = new Intent(ResetPasswordActivity.this, LoginActivity.class);
                            intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                            startActivity(intent);
                            finish();
                        }
                    });
        });
    }

    private void togglePasswordField(EditText field, ImageButton button, boolean visible) {
        if (visible) {
            field.setTransformationMethod(HideReturnsTransformationMethod.getInstance());
            button.setImageResource(R.drawable.ic_visibility);
        } else {
            field.setTransformationMethod(PasswordTransformationMethod.getInstance());
            button.setImageResource(R.drawable.ic_visibility_off);
        }
        if (field.getText() != null) {
            field.setSelection(field.getText().length());
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        binding = null;
    }
}
