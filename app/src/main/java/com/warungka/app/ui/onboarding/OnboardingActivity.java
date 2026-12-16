package com.warungka.app.ui.onboarding;

import android.animation.ValueAnimator;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextPaint;
import android.text.method.LinkMovementMethod;
import android.text.style.ClickableSpan;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.viewpager2.widget.ViewPager2;

import com.warungka.app.R;
import com.warungka.app.databinding.ActivityOnboardingBinding;
import com.warungka.app.ui.auth.LoginActivity;
import com.warungka.app.ui.components.LegalBottomSheetDialog;
import com.warungka.app.ui.components.OnboardingAdapter;
import com.warungka.app.ui.components.OnboardingSlide;
import com.warungka.app.ui.help.HelpCenterActivity;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.SessionManager;

import java.util.Arrays;
import java.util.List;

public class OnboardingActivity extends AppCompatActivity {

    private ActivityOnboardingBinding binding;
    private SessionManager sessionManager;
    private View[] indicators;
    private int activeWidthPx;
    private int inactiveWidthPx;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityOnboardingBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        sessionManager = new SessionManager(this);

        float density = getResources().getDisplayMetrics().density;
        activeWidthPx = (int) (24f * density);
        inactiveWidthPx = (int) (7f * density);
        indicators = new View[]{binding.indicator0, binding.indicator1, binding.indicator2};

        styleTermsNotice();
        setupViewPager();
        setupInteractions();
    }

    private void styleTermsNotice() {
        String text = "Dengan mendaftar, Anda menyetujui\nKetentuan Layanan & Privasi";
        SpannableString spannable = new SpannableString(text);
        int emerald = ContextCompat.getColor(this, R.color.emerald_primary);

        int termsStart = text.indexOf("Ketentuan Layanan");
        if (termsStart >= 0) {
            int termsEnd = termsStart + "Ketentuan Layanan".length();
            spannable.setSpan(new ClickableSpan() {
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

        int privStart = text.indexOf("Privasi");
        if (privStart >= 0) {
            int privEnd = privStart + "Privasi".length();
            spannable.setSpan(new ClickableSpan() {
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

        binding.tvTermsNotice.setText(spannable);
        binding.tvTermsNotice.setMovementMethod(LinkMovementMethod.getInstance());
        binding.tvTermsNotice.setHighlightColor(Color.TRANSPARENT);
    }

    private void setupViewPager() {
        List<OnboardingSlide> slides = Arrays.asList(
                new OnboardingSlide(
                        "banner_onboarding_1",
                        "file:///android_asset/images/baner_loading.jfif",
                        "Selamat Datang di\nWarungKa",
                        "Eksplorasi aneka kerajinan tangan, kriya anyaman, dan produk kreasi dapur warga langsung dari perajin terdekat."
                ),
                new OnboardingSlide(
                        "banner_onboarding_2",
                        "file:///android_asset/images/Kustomi_produk.png",
                        "Kustomisasi Produk Sesuai Selera",
                        "Bebas tentukan pilihan varian Bentuk, ukuran, hingga kemasan kriya tradisional yang dipersonalisasi khusus untuk kebutuhanmu."
                ),
                new OnboardingSlide(
                        "banner_onboarding_3",
                        "file:///android_asset/images/Pengantaran_produk.png",
                        "Pesan Mudah, Diantar ke Rumah",
                        "Dukung perajin dan pelaku usaha lokal dengan kemudahan pemesanan cepat yang langsung dikirim aman ke depan pintu Anda."
                )
        );

        OnboardingAdapter adapter = new OnboardingAdapter(slides);
        binding.viewPagerOnboarding.setAdapter(adapter);
        // Disable horizontal swipe: user can only navigate via Bantuan / Lanjut / Masuk
        binding.viewPagerOnboarding.setUserInputEnabled(false);

        binding.viewPagerOnboarding.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                super.onPageSelected(position);
                updateIndicators(position);
                updateBottomControls(position, slides.size());
            }
        });
    }

    private void setupInteractions() {
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnHelp);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnNext);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnGetStarted);

        binding.btnHelp.setOnClickListener(v ->
                startActivity(new Intent(OnboardingActivity.this, HelpCenterActivity.class)));

        binding.btnNext.setOnClickListener(v -> {
            int current = binding.viewPagerOnboarding.getCurrentItem();
            if (current < 2) {
                binding.viewPagerOnboarding.setCurrentItem(current + 1, false);
                LiquidGlassAnimator.playLiquidBlurDepthReveal(binding.viewPagerOnboarding);
            }
        });

        binding.btnGetStarted.setOnClickListener(v -> finishOnboarding());
    }

    private void updateIndicators(int selectedPosition) {
        for (int i = 0; i < indicators.length; i++) {
            final View dot = indicators[i];
            boolean isActive = (i == selectedPosition);
            dot.setBackgroundResource(isActive
                    ? R.drawable.bg_pill_indicator_active
                    : R.drawable.bg_pill_indicator_inactive);

            int targetWidth = isActive ? activeWidthPx : inactiveWidthPx;
            int currentWidth = dot.getLayoutParams().width;
            if (currentWidth != targetWidth) {
                ValueAnimator animator = ValueAnimator.ofInt(currentWidth, targetWidth);
                animator.setDuration(220L);
                animator.setInterpolator(new DecelerateInterpolator());
                animator.addUpdateListener(valueAnimator -> {
                    ViewGroup.LayoutParams params = dot.getLayoutParams();
                    params.width = (int) valueAnimator.getAnimatedValue();
                    dot.setLayoutParams(params);
                });
                animator.start();
            }
        }
    }

    private void updateBottomControls(int position, int totalSlides) {
        if (position == totalSlides - 1) {
            binding.layoutSlideNavRow.setVisibility(View.GONE);
            binding.layoutSlideFinalAction.setVisibility(View.VISIBLE);
            LiquidGlassAnimator.playLiquidDropEntrance(binding.layoutSlideFinalAction, 40L);
        } else {
            binding.layoutSlideFinalAction.setVisibility(View.GONE);
            binding.layoutSlideNavRow.setVisibility(View.VISIBLE);
        }
    }

    private void finishOnboarding() {
        sessionManager.setOnboardingDone(true);
        startActivity(new Intent(OnboardingActivity.this, LoginActivity.class));
        overridePendingTransition(android.R.anim.fade_in, android.R.anim.fade_out);
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        binding = null;
    }
}
