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

    private ActivityResetPasswordBinding binding;
    private boolean isNewPassVisible = false;
    private boolean isConfirmPassVisible = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityResetPasswordBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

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
            Toast.makeText(this, "Kata sandi berhasil diperbarui!", Toast.LENGTH_SHORT).show();
            Intent intent = new Intent(ResetPasswordActivity.this, LoginActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
            finish();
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
