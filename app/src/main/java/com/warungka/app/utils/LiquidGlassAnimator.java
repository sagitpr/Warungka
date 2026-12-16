package com.warungka.app.utils;

import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewAnimationUtils;
import android.view.ViewGroup;
import android.widget.EditText;

import androidx.interpolator.view.animation.FastOutSlowInInterpolator;

/**
 * Clean, smooth iOS-style UI animation helper (subtle tap dim/scale, smooth ease transitions).
 */
public final class LiquidGlassAnimator {

    private static final float IOS_PRESS_SCALE = 0.97f;
    private static final float IOS_PRESS_ALPHA = 0.85f;
    private static final long PRESS_DURATION_MS = 90L;
    private static final long RELEASE_DURATION_MS = 180L;
    private static final FastOutSlowInInterpolator EASE = new FastOutSlowInInterpolator();

    private LiquidGlassAnimator() {
    }

    /**
     * Smooth iOS-like button/card tap feedback (subtle scale 0.97f + alpha 0.85f).
     */
    @SuppressLint("ClickableViewAccessibility")
    public static void attachGlassBubbleEffect(View view) {
        if (view == null) return;

        view.setOnTouchListener((v, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    v.animate().cancel();
                    v.animate()
                            .scaleX(IOS_PRESS_SCALE)
                            .scaleY(IOS_PRESS_SCALE)
                            .alpha(IOS_PRESS_ALPHA)
                            .setDuration(PRESS_DURATION_MS)
                            .setInterpolator(EASE)
                            .start();
                    break;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    v.animate().cancel();
                    v.animate()
                            .scaleX(1.0f)
                            .scaleY(1.0f)
                            .alpha(1.0f)
                            .setDuration(RELEASE_DURATION_MS)
                            .setInterpolator(EASE)
                            .start();
                    break;
            }
            return false;
        });
    }

    public static void attachLiquidPressEffect(View view) {
        attachGlassBubbleEffect(view);
    }

    /**
     * Smooth iOS-like focus state transition on input containers.
     */
    public static void attachGlassFocusEffect(EditText editText, View container) {
        if (editText == null || container == null) return;

        editText.setOnFocusChangeListener((v, hasFocus) -> container.setActivated(hasFocus));
    }

    /**
     * Smooth, subtle entrance animation (fade + slight upward glide).
     */
    public static void playLiquidDropEntrance(View view, long delayMs) {
        if (view == null) return;

        float density = view.getResources().getDisplayMetrics().density;
        view.setAlpha(0f);
        view.setTranslationY(10f * density);

        view.animate()
                .alpha(1f)
                .translationY(0f)
                .setStartDelay(delayMs)
                .setDuration(360L)
                .setInterpolator(EASE)
                .start();
    }

    /**
     * Smooth progress bar fill animation.
     */
    public static void animateLiquidProgressFill(View fillView, long durationMs) {
        if (fillView == null) return;

        fillView.post(() -> {
            View parent = (View) fillView.getParent();
            int targetWidth = parent != null ? parent.getWidth() : 0;
            if (targetWidth <= 0) return;

            ValueAnimator animator = ValueAnimator.ofInt(0, targetWidth);
            animator.setDuration(durationMs);
            animator.setInterpolator(EASE);
            animator.addUpdateListener(anim -> {
                ViewGroup.LayoutParams params = fillView.getLayoutParams();
                params.width = (int) anim.getAnimatedValue();
                fillView.setLayoutParams(params);
            });
            animator.start();
        });
    }

    /**
     * Kept for compatibility; no-op for clean calm loading UI.
     */
    public static ObjectAnimator startLiquidBreathing(View view) {
        return null;
    }

    /**
     * Smooth iOS-like slide transition (gentle fade + subtle scale 0.97f -> 1.0f).
     */
    public static void playLiquidBlurDepthReveal(View view) {
        if (view == null) return;

        view.animate().cancel();
        view.setAlpha(0f);
        view.setScaleX(0.97f);
        view.setScaleY(0.97f);

        view.animate()
                .alpha(1f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(280L)
                .setInterpolator(EASE)
                .start();
    }

    /**
     * Water-drop ("tetesan air") circular reveal transition when switching pages from a navbar tab.
     */
    public static void playWaterDropReveal(View container, int originX, int originY) {
        if (container == null) return;

        container.post(() -> {
            if (!container.isAttachedToWindow()) return;
            int w = container.getWidth();
            int h = container.getHeight();
            if (w <= 0 || h <= 0) return;

            float endRadius = (float) Math.hypot(Math.max(originX, w - originX), Math.max(originY, h - originY));
            container.setAlpha(0.75f);
            container.animate().alpha(1f).setDuration(260L).setInterpolator(EASE).start();

            ViewAnimationUtils.createCircularReveal(container, originX, originY, 0f, endRadius)
                    .setDuration(360L)
                    .start();
        });
    }

    /**
     * Calm opacity pulse for skeleton loading placeholders.
     */
    public static ObjectAnimator startSkeletonPulse(View skeletonView) {
        if (skeletonView == null) return null;
        ObjectAnimator animator = ObjectAnimator.ofFloat(skeletonView, View.ALPHA, 1.0f, 0.45f);
        animator.setDuration(750L);
        animator.setRepeatCount(ValueAnimator.INFINITE);
        animator.setRepeatMode(ValueAnimator.REVERSE);
        animator.setInterpolator(EASE);
        animator.start();
        return animator;
    }
}
