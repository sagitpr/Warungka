package com.warungka.app.ui.components;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
import android.view.animation.OvershootInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;

import com.warungka.app.R;

/**
 * Light-themed iOS 26 Floating Liquid Glass Navbar with 5 symmetric tabs,
 * bright frosted translucent glass pill, optical magnification, chromatic rim refraction,
 * drag gesture support, and fluid spring stretch-and-squish lens animation.
 */
public class FloatingLiquidGlassNavbar extends FrameLayout {

    public interface OnTabSelectedListener {
        void onTabSelected(int index);
    }

    private static final int TAB_COUNT = 5;

    private final LinearLayout tabRow;
    private final ImageView[] tabIcons = new ImageView[TAB_COUNT];
    private final TextView[] tabLabels = new TextView[TAB_COUNT];

    private final Paint pillBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lensFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lensSpecularPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lensCyanPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint lensPurplePaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF pillRect = new RectF();
    private final RectF lensRect = new RectF();

    private int selectedIndex = 0;
    private float lensProgress = 0f;
    private float stretchFactor = 0f;
    private boolean isDragging = false;
    private float downX = 0f;
    private float lastX = 0f;
    private int touchSlop;

    private ValueAnimator springAnimator;
    private OnTabSelectedListener listener;

    public FloatingLiquidGlassNavbar(@NonNull Context context) {
        this(context, null);
    }

    public FloatingLiquidGlassNavbar(@NonNull Context context, @Nullable AttributeSet attrs) {
        this(context, attrs, 0);
    }

    public FloatingLiquidGlassNavbar(@NonNull Context context, @Nullable AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        setWillNotDraw(false);
        touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();

        initPaints();

        tabRow = new LinearLayout(context);
        tabRow.setOrientation(LinearLayout.HORIZONTAL);
        tabRow.setGravity(Gravity.CENTER_VERTICAL);
        addView(tabRow, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));

        buildDefaultTabs(context);
        updateTabVisuals(0);
    }

    private void initPaints() {
        // Bright light frosted glass base (matching WarungKa light theme)
        pillBgPaint.setStyle(Paint.Style.FILL);
        pillBgPaint.setColor(Color.parseColor("#EBFDFBF7"));

        // Specular 1dp glass border
        pillBorderPaint.setStyle(Paint.Style.STROKE);
        pillBorderPaint.setStrokeWidth(dp(1.1f));

        // Convex glass lens fill
        lensFillPaint.setStyle(Paint.Style.FILL);

        // Specular top highlight
        lensSpecularPaint.setStyle(Paint.Style.STROKE);
        lensSpecularPaint.setStrokeWidth(dp(1.4f));

        // Subtle chromatic aberration rim accents (cyan-emerald-purple)
        lensCyanPaint.setStyle(Paint.Style.STROKE);
        lensCyanPaint.setStrokeWidth(dp(1.2f));
        lensCyanPaint.setColor(Color.parseColor("#4D00E5FF"));

        lensPurplePaint.setStyle(Paint.Style.STROKE);
        lensPurplePaint.setStrokeWidth(dp(1.2f));
        lensPurplePaint.setColor(Color.parseColor("#403B82F6"));
    }

    private void buildDefaultTabs(Context context) {
        int[] icons = {
                R.drawable.ic_home,
                R.drawable.ic_location_pin,
                R.drawable.ic_video_play,
                R.drawable.ic_voucher_ticket,
                R.drawable.ic_profile
        };
        String[] titles = {"Beranda", "Terdekat", "Video", "Voucher", "Profil"};

        int padV = (int) dp(6f);
        for (int i = 0; i < TAB_COUNT; i++) {
            LinearLayout item = new LinearLayout(context);
            item.setOrientation(LinearLayout.VERTICAL);
            item.setGravity(Gravity.CENTER);
            item.setPadding(0, padV, 0, padV);

            ImageView icon = new ImageView(context);
            int iconSize = (int) dp(21f);
            LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(iconSize, iconSize);
            icon.setLayoutParams(iconLp);
            icon.setImageResource(icons[i]);
            icon.setContentDescription(titles[i]);

            TextView label = new TextView(context);
            label.setText(titles[i]);
            label.setTextSize(10.5f);
            label.setMaxLines(1);
            LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                    LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
            labelLp.topMargin = (int) dp(2f);
            label.setLayoutParams(labelLp);

            item.addView(icon);
            item.addView(label);

            LinearLayout.LayoutParams itemLp = new LinearLayout.LayoutParams(0, LayoutParams.MATCH_PARENT, 1f);
            tabRow.addView(item, itemLp);

            tabIcons[i] = icon;
            tabLabels[i] = label;
        }
    }

    public void setOnTabSelectedListener(OnTabSelectedListener listener) {
        this.listener = listener;
    }

    public void setSelectedTab(int index, boolean animate) {
        if (index < 0 || index >= TAB_COUNT) return;
        selectedIndex = index;
        updateTabVisuals(index);
        if (animate) {
            animateLensTo(index);
        } else {
            lensProgress = index;
            stretchFactor = 0f;
            invalidate();
        }
    }

    public int getSelectedTab() {
        return selectedIndex;
    }

    private void updateTabVisuals(int activeIndex) {
        int activeColor = ContextCompat.getColor(getContext(), R.color.emerald_primary);
        int inactiveColor = ContextCompat.getColor(getContext(), R.color.gray_muted);

        for (int i = 0; i < TAB_COUNT; i++) {
            boolean isActive = (i == activeIndex);
            int tint = isActive ? activeColor : inactiveColor;
            tabIcons[i].setColorFilter(tint);
            tabLabels[i].setTextColor(tint);

            float targetScale = isActive ? 1.10f : 1.0f;
            tabIcons[i].animate().scaleX(targetScale).scaleY(targetScale)
                    .setDuration(200L).setInterpolator(new FastOutSlowInInterpolator()).start();
            tabLabels[i].animate().scaleX(isActive ? 1.05f : 1.0f).scaleY(isActive ? 1.05f : 1.0f)
                    .setDuration(200L).setInterpolator(new FastOutSlowInInterpolator()).start();
        }
    }

    private void animateLensTo(int targetIndex) {
        if (springAnimator != null) springAnimator.cancel();

        final float startProgress = lensProgress;
        final float distance = Math.abs(targetIndex - startProgress);

        springAnimator = ValueAnimator.ofFloat(0f, 1f);
        springAnimator.setDuration(420L);
        springAnimator.setInterpolator(new OvershootInterpolator(1.25f));
        springAnimator.addUpdateListener(anim -> {
            float t = (float) anim.getAnimatedValue();
            lensProgress = startProgress + (targetIndex - startProgress) * t;
            float rawFraction = anim.getAnimatedFraction();
            stretchFactor = (float) Math.sin(rawFraction * Math.PI) * Math.min(distance * 0.14f, 0.24f);
            invalidate();
        });
        springAnimator.start();
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        pillBorderPaint.setShader(new LinearGradient(
                0, 0, w, h,
                new int[]{Color.parseColor("#FFFFFFFF"), Color.parseColor("#FFE5E7EB"), Color.parseColor("#FFFFFFFF")},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP
        ));
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            super.onDraw(canvas);
            return;
        }

        float inset = dp(1f);
        float pillRadius = h / 2f;
        pillRect.set(inset, inset, w - inset, h - inset);

        // 1. Light Frosted Glass Pill + Crisp Specular Border
        canvas.drawRoundRect(pillRect, pillRadius, pillRadius, pillBgPaint);
        canvas.drawRoundRect(pillRect, pillRadius, pillRadius, pillBorderPaint);

        // 2. Moving Liquid Glass Lens Bubble
        float tabWidth = w / (float) TAB_COUNT;
        float centerX = (lensProgress + 0.5f) * tabWidth;
        float baseLensW = tabWidth * 0.92f;
        float baseLensH = h - dp(8f);

        float stretchedW = baseLensW * (1f + stretchFactor);
        float squishedH = baseLensH * (1f - stretchFactor * 0.35f);

        float left = Math.max(dp(4f), centerX - stretchedW / 2f);
        float right = Math.min(w - dp(4f), centerX + stretchedW / 2f);
        float top = (h - squishedH) / 2f;
        float bottom = top + squishedH;
        lensRect.set(left, top, right, bottom);
        float lensRadius = squishedH / 2f;

        // Clear convex glass lens over bright capsule (soft emerald-white tint)
        lensFillPaint.setShader(new LinearGradient(
                left, top, left, bottom,
                Color.parseColor("#CCF0FDF4"),
                Color.parseColor("#99E6F6EE"),
                Shader.TileMode.CLAMP
        ));
        canvas.drawRoundRect(lensRect, lensRadius, lensRadius, lensFillPaint);

        // Subtle chromatic rim refraction
        RectF cyanRect = new RectF(left - dp(0.7f), top, right - dp(0.7f), bottom);
        canvas.drawRoundRect(cyanRect, lensRadius, lensRadius, lensCyanPaint);

        RectF blueRect = new RectF(left + dp(0.7f), top, right + dp(0.7f), bottom);
        canvas.drawRoundRect(blueRect, lensRadius, lensRadius, lensPurplePaint);

        // Crisp specular highlight rim
        lensSpecularPaint.setShader(new LinearGradient(
                left, top, right, bottom,
                new int[]{Color.parseColor("#FFFFFFFF"), Color.parseColor("#6600A854"), Color.parseColor("#CCFFFFFF")},
                new float[]{0f, 0.5f, 1f},
                Shader.TileMode.CLAMP
        ));
        canvas.drawRoundRect(lensRect, lensRadius, lensRadius, lensSpecularPaint);

        super.onDraw(canvas);
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        return true;
    }

    @SuppressLint("ClickableViewAccessibility")
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        float x = event.getX();
        int w = getWidth();
        if (w <= 0) return false;
        float tabWidth = w / (float) TAB_COUNT;

        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = x;
                lastX = x;
                isDragging = false;
                if (springAnimator != null) springAnimator.cancel();
                return true;

            case MotionEvent.ACTION_MOVE:
                if (Math.abs(x - downX) > touchSlop) {
                    isDragging = true;
                }
                if (isDragging) {
                    float dx = x - lastX;
                    lastX = x;
                    float targetProgress = (x / tabWidth) - 0.5f;
                    lensProgress = Math.max(0f, Math.min(TAB_COUNT - 1, targetProgress));
                    stretchFactor = Math.min(0.26f, Math.abs(dx) / dp(28f));

                    int hoverIdx = Math.max(0, Math.min(TAB_COUNT - 1, Math.round(lensProgress)));
                    if (hoverIdx != selectedIndex) {
                        selectedIndex = hoverIdx;
                        updateTabVisuals(hoverIdx);
                    }
                    invalidate();
                }
                return true;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                int targetIdx = Math.max(0, Math.min(TAB_COUNT - 1, (int) (x / tabWidth)));
                selectedIndex = targetIdx;
                updateTabVisuals(targetIdx);
                animateLensTo(targetIdx);
                if (listener != null) {
                    listener.onTabSelected(targetIdx);
                }
                isDragging = false;
                return true;
        }
        return super.onTouchEvent(event);
    }

    private float dp(float value) {
        return value * getResources().getDisplayMetrics().density;
    }
}
