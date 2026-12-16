package com.warungka.app.ui.onboarding;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.bumptech.glide.Glide;
import com.warungka.app.R;
import com.warungka.app.databinding.ActivitySplashBinding;
import com.warungka.app.utils.LiquidGlassAnimator;

@SuppressLint("CustomSplashScreen")
public class SplashActivity extends AppCompatActivity {

    private static final long SPLASH_DELAY_MS = 1800L;

    private ActivitySplashBinding binding;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable navigateRunnable = () -> {
        Intent intent = new Intent(SplashActivity.this, OnboardingActivity.class);
        startActivity(intent);
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySplashBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        Glide.with(this)
                .load("file:///android_asset/images/ic_logo_warungka.png")
                .error(R.drawable.ic_logo_warungka)
                .into(binding.imgLogo);

        applyBrandTwoToneTitle();

        LiquidGlassAnimator.playLiquidDropEntrance(binding.imgLogo, 0L);
        LiquidGlassAnimator.playLiquidDropEntrance(binding.tvAppName, 120L);
        LiquidGlassAnimator.playLiquidDropEntrance(binding.tvTagline, 200L);
        LiquidGlassAnimator.animateLiquidProgressFill(binding.progressFill, SPLASH_DELAY_MS - 150L);

        handler.postDelayed(navigateRunnable, SPLASH_DELAY_MS);
    }

    private void applyBrandTwoToneTitle() {
        String brand = "WarungKa";
        SpannableString spannable = new SpannableString(brand);
        int emerald = ContextCompat.getColor(this, R.color.emerald_primary);
        spannable.setSpan(new ForegroundColorSpan(emerald), 6, brand.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        binding.tvAppName.setText(spannable);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacks(navigateRunnable);
        binding = null;
    }
}
