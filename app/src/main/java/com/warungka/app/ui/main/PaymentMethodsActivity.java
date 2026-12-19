package com.warungka.app.ui.main;

import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.warungka.app.R;
import com.warungka.app.databinding.ActivityPaymentMethodsBinding;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.SessionManager;

/**
 * Active payment channels list backed by user_payment_methods & SessionManager preference.
 * Allows selecting the primary payment method with crisp ic_pay_* vector drawables.
 */
public class PaymentMethodsActivity extends AppCompatActivity {

    private ActivityPaymentMethodsBinding binding;
    private SessionManager sessionManager;

    private static final String[] CODES = {"QRIS", "GOPAY", "OVO", "DANA", "SHOPEEPAY", "BCA_VA", "BRI_VA", "MANDIRI_VA", "BNI_VA"};
    private static final String[] NAMES = {"QRIS Instant", "GoPay", "OVO", "DANA", "ShopeePay", "BCA Virtual Account", "BRI Virtual Account", "Mandiri Virtual Account", "BNI Virtual Account"};
    private static final String[] DESCS = {
            "Bebas biaya admin • Verifikasi otomatis",
            "E-Wallet • Terhubung lewat verifikasi OTP",
            "E-Wallet • Pembayaran instan",
            "E-Wallet • Aman & cepat",
            "E-Wallet • Praktis untuk pesanan lokal",
            "Transfer Bank • Virtual Account BCA",
            "Transfer Bank • Virtual Account BRI",
            "Transfer Bank • Virtual Account Mandiri",
            "Transfer Bank • Virtual Account BNI"
    };
    private static final int[] ICONS = {
            R.drawable.ic_pay_qris,
            R.drawable.ic_pay_gopay,
            R.drawable.ic_pay_ovo,
            R.drawable.ic_pay_dana,
            R.drawable.ic_pay_shopeepay,
            R.drawable.ic_pay_bank_bca,
            R.drawable.ic_pay_bank_bri,
            R.drawable.ic_pay_bank_mandiri,
            R.drawable.ic_pay_bank_bni
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityPaymentMethodsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        sessionManager = new SessionManager(this);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackPayMethods);
        binding.btnBackPayMethods.setOnClickListener(v -> finish());

        renderChannels();
    }

    private void renderChannels() {
        binding.layoutPaymentChannels.removeAllViews();
        String primary = sessionManager.getPrimaryPaymentMethod();
        int pad = dp(14);

        for (int i = 0; i < CODES.length; i++) {
            final String code = CODES[i];
            final String name = NAMES[i];
            boolean isPrimary = code.equalsIgnoreCase(primary);

            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setBackgroundResource(R.drawable.bg_pill_input_selector);
            card.setBackgroundTintList(ContextCompat.getColorStateList(this,
                    isPrimary ? R.color.emerald_soft : R.color.surface_white));
            card.setPadding(pad, pad, pad, pad);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(10);
            card.setLayoutParams(lp);

            ImageView icon = new ImageView(this);
            icon.setLayoutParams(new LinearLayout.LayoutParams(dp(64), dp(26)));
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            icon.setAdjustViewBounds(true);
            icon.setImageResource(ICONS[i]);

            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams ilp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            ilp.setMarginStart(dp(12));
            info.setLayoutParams(ilp);

            TextView tvName = new TextView(this);
            tvName.setText(name);
            tvName.setTextColor(ContextCompat.getColor(this, R.color.charcoal_text));
            tvName.setTextSize(14f);
            tvName.setTypeface(tvName.getTypeface(), android.graphics.Typeface.BOLD);

            TextView tvDesc = new TextView(this);
            tvDesc.setText(DESCS[i]);
            tvDesc.setTextColor(ContextCompat.getColor(this, R.color.gray_muted));
            tvDesc.setTextSize(11.5f);

            info.addView(tvName);
            info.addView(tvDesc);

            TextView badge = new TextView(this);
            badge.setText(isPrimary ? "Utama ✓" : "Pilih");
            badge.setTextSize(11.5f);
            badge.setPadding(dp(10), dp(4), dp(10), dp(4));
            badge.setBackgroundColor(isPrimary ? 0xFF00A854 : 0xFFF3F4F6);
            badge.setTextColor(isPrimary ? 0xFFFFFFFF : ContextCompat.getColor(this, R.color.charcoal_text));

            card.addView(icon);
            card.addView(info);
            card.addView(badge);

            card.setOnClickListener(v -> {
                sessionManager.setPrimaryPaymentMethod(code);
                Toast.makeText(this, name + " ditetapkan sebagai metode utama", Toast.LENGTH_SHORT).show();
                renderChannels();
            });
            binding.layoutPaymentChannels.addView(card);
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }
}
