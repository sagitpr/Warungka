package com.warungka.app.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.bumptech.glide.Glide;
import com.warungka.app.R;
import com.warungka.app.databinding.ActivityForgotPasswordBinding;
import com.warungka.app.utils.LiquidGlassAnimator;

public class ForgotPasswordActivity extends AppCompatActivity {

    private ActivityForgotPasswordBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityForgotPasswordBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        Glide.with(this)
                .load("file:///android_asset/images/ic_logo_warungka.png")
                .error(R.drawable.ic_logo_warungka)
                .into(binding.imgBrandForgot);

        applyBrandTitle();
        setupInteractions();
    }

    private void applyBrandTitle() {
        int emerald = ContextCompat.getColor(this, R.color.emerald_primary);
        String brand = "WarungKa";
        SpannableString brandSpan = new SpannableString(brand);
        brandSpan.setSpan(new ForegroundColorSpan(emerald), 6, brand.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        binding.tvTopBrandForgot.setText(brandSpan);
    }

    private void setupInteractions() {
        LiquidGlassAnimator.attachGlassFocusEffect(binding.etForgotContact, binding.containerForgotContact);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackForgot);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnSendOtp);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.tvBackToLogin);

        binding.btnBackForgot.setOnClickListener(v -> finish());
        binding.tvBackToLogin.setOnClickListener(v -> finish());

        binding.btnSendOtp.setOnClickListener(v -> {
            String contact = binding.etForgotContact.getText() != null
                    ? binding.etForgotContact.getText().toString().trim()
                    : "";
            if (TextUtils.isEmpty(contact)) {
                contact = "budi.santoso@gmail.com";
            }
            Intent intent = new Intent(ForgotPasswordActivity.this, OtpVerificationActivity.class);
            intent.putExtra(OtpVerificationActivity.EXTRA_CONTACT, contact);
            startActivity(intent);
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        binding = null;
    }
}
