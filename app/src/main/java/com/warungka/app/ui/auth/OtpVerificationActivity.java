package com.warungka.app.ui.auth;

import android.content.Intent;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.text.Editable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextWatcher;
import android.text.style.ForegroundColorSpan;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.bumptech.glide.Glide;
import com.warungka.app.R;
import com.warungka.app.databinding.ActivityOtpVerificationBinding;
import com.warungka.app.utils.LiquidGlassAnimator;

import java.util.Locale;

public class OtpVerificationActivity extends AppCompatActivity {

    public static final String EXTRA_CONTACT = "extra_contact";

    private ActivityOtpVerificationBinding binding;
    private CountDownTimer resendTimer;
    private boolean canResend = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityOtpVerificationBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        Glide.with(this)
                .load("file:///android_asset/images/ic_logo_warungka.png")
                .error(R.drawable.ic_logo_warungka)
                .into(binding.imgBrandOtp);

        String contact = getIntent().getStringExtra(EXTRA_CONTACT);
        if (contact != null && !contact.isEmpty()) {
            binding.tvOtpSubtitle.setText("Masukkan 6 digit kode verifikasi yang dikirim ke " + contact);
        }

        applyBrandTitle();
        setupOtpInputs();
        setupInteractions();
        startResendCountdown();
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
            if (!canResend) return;
            Toast.makeText(this, "Kode OTP baru telah dikirim!", Toast.LENGTH_SHORT).show();
            startResendCountdown();
        });

        binding.btnVerifyOtp.setOnClickListener(v -> {
            Intent intent = new Intent(OtpVerificationActivity.this, ResetPasswordActivity.class);
            startActivity(intent);
        });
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
