package com.warungka.app.ui.components;

import android.animation.ValueAnimator;
import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.ViewConfiguration;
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
 * Standard Android Bottom Navigation Bar with a smooth Sliding Pill indicator.
 */
public class FloatingLiquidGlassNavbar extends FrameLayout {

    public interface OnTabSelectedListener {
        void onTabSelected(int index);
    }

    private static final int TAB_COUNT = 4;
    private static final FastOutSlowInInterpolator SMOOTH_EASE = new FastOutSlowInInterpolator();

    private final LinearLayout tabRow;
    private final ImageView[] tabIcons = new ImageView[TAB_COUNT];
    private final TextView[] tabLabels = new TextView[TAB_COUNT];

    private final Paint barBgPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint topDividerPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillFillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillBorderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    private final RectF pillRect = new RectF();

    private int selectedIndex = 0;
    private float pillPosition = 0f; // 0..3 continuous horizontal position
    private boolean isDragging = false;
    private float downX = 0f;
    private int touchSlop;

    private ValueAnimator slideAnimator;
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
        barBgPaint.setStyle(Paint.Style.FILL);
        barBgPaint.setColor(Color.WHITE);

        topDividerPaint.setStyle(Paint.Style.STROKE);
        topDividerPaint.setStrokeWidth(dp(1f));
        topDividerPaint.setColor(Color.parseColor("#EEEEEE"));

        pillFillPaint.setStyle(Paint.Style.FILL);
        pillFillPaint.setColor(Color.parseColor("#E6F6EE"));

        pillBorderPaint.setStyle(Paint.Style.STROKE);
        pillBorderPaint.setStrokeWidth(dp(1f));
        pillBorderPaint.setColor(Color.parseColor("#3300A854"));
    }

    private void buildDefaultTabs(Context context) {
        int[] icons = {
                R.drawable.ic_home,
                R.drawable.ic_video_play,
                R.drawable.ic_voucher_ticket,
                R.drawable.ic_profile
        };
        String[] titles = {"Beranda", "Video", "Voucher", "Profil"};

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
            label.setTextSize(11f);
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
            slidePillTo(index);
        } else {
            pillPosition = index;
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

            float targetScale = isActive ? 1.08f : 1.0f;
            tabIcons[i].animate()
                    .scaleX(targetScale)
                    .scaleY(targetScale)
                    .setDuration(220L)
                    .setInterpolator(SMOOTH_EASE)
                    .start();
        }
    }

    private void slidePillTo(int targetIndex) {
        if (slideAnimator != null) slideAnimator.cancel();

        final float startPos = pillPosition;
        slideAnimator = ValueAnimator.ofFloat(startPos, (float) targetIndex);
        slideAnimator.setDuration(280L);
        slideAnimator.setInterpolator(SMOOTH_EASE);
        slideAnimator.addUpdateListener(anim -> {
            pillPosition = (float) anim.getAnimatedValue();
            invalidate();
        });
        slideAnimator.start();
    }

    @Override
    protected void onDraw(@NonNull Canvas canvas) {
        int w = getWidth();
        int h = getHeight();
        int contentHeight = h - getPaddingBottom();
        if (w <= 0 || contentHeight <= 0) {
            super.onDraw(canvas);
            return;
        }

        // 1. Standard Docked White Bottom Bar + Top 1dp #EEEEEE Divider
        canvas.drawRect(0, 0, w, h, barBgPaint);
        canvas.drawLine(0, dp(0.5f), w, dp(0.5f), topDividerPaint);

        // 2. Smooth Sliding Pill Indicator
        float tabWidth = w / (float) TAB_COUNT;
        float centerX = (pillPosition + 0.5f) * tabWidth;
        float pillW = tabWidth * 0.84f;
        float pillH = contentHeight - dp(12f);

        float left = centerX - pillW / 2f;
        float right = centerX + pillW / 2f;
        float top = (contentHeight - pillH) / 2f;
        float bottom = top + pillH;
        pillRect.set(left, top, right, bottom);
        float radius = pillH / 2f;

        canvas.drawRoundRect(pillRect, radius, radius, pillFillPaint);
        canvas.drawRoundRect(pillRect, radius, radius, pillBorderPaint);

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
                isDragging = false;
                if (slideAnimator != null) slideAnimator.cancel();
                return true;

            case MotionEvent.ACTION_MOVE:
                if (Math.abs(x - downX) > touchSlop) {
                    isDragging = true;
                }
                if (isDragging) {
                    float targetPos = (x / tabWidth) - 0.5f;
                    pillPosition = Math.max(0f, Math.min(TAB_COUNT - 1, targetPos));

                    int hoverIdx = Math.max(0, Math.min(TAB_COUNT - 1, Math.round(pillPosition)));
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
                slidePillTo(targetIdx);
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
