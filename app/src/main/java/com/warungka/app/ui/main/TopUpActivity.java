package com.warungka.app.ui.main;

import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.warungka.app.R;
import com.warungka.app.databinding.ActivityTopUpBinding;
import com.warungka.app.domain.InputValidator;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.utils.CurrencyFormatter;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.SessionManager;

/**
 * Full Top-Up Wallet flow targeting POST /api/wallet/topup on Vercel:
 * Select/input amount -> pick channel (ic_pay_*) -> show payment code & status -> credit wallet & ledger.
 */
public class TopUpActivity extends AppCompatActivity {

    private ActivityTopUpBinding binding;
    private WarungKaRepository repository;
    private SessionManager sessionManager;
    private String selectedChannel = "QRIS";
    private double pendingAmount = 0;
    private String pendingTopUpCode = "";
    private boolean isConfirmingTopUp = false;

    private static final double[] QUICK_AMOUNTS = {20000, 50000, 100000, 250000};
    private static final String[] CODES = {"QRIS", "GOPAY", "OVO", "DANA", "SHOPEEPAY", "BCA_VA", "BRI_VA", "MANDIRI_VA", "BNI_VA"};
    private static final String[] NAMES = {"QRIS Instant", "GoPay", "OVO", "DANA", "ShopeePay", "BCA Virtual Account", "BRI Virtual Account", "Mandiri Virtual Account", "BNI Virtual Account"};
    private static final int[] ICONS = {
            R.drawable.ic_pay_qris, R.drawable.ic_pay_gopay, R.drawable.ic_pay_ovo,
            R.drawable.ic_pay_dana, R.drawable.ic_pay_shopeepay,
            R.drawable.ic_pay_bank_bca, R.drawable.ic_pay_bank_bri,
            R.drawable.ic_pay_bank_mandiri, R.drawable.ic_pay_bank_bni
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityTopUpBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repository = WarungKaRepository.getInstance(this);
        sessionManager = new SessionManager(this);
        selectedChannel = sessionManager.getPrimaryPaymentMethod();

        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackTopUp);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnCreateTopUp);
        binding.btnBackTopUp.setOnClickListener(v -> finish());

        renderQuickAmounts();
        renderChannels();

        binding.btnCreateTopUp.setOnClickListener(v -> {
            double amount = InputValidator.parseDoubleSafe(binding.etTopUpAmount.getText().toString(), 0);
            if (amount < 10000) {
                binding.etTopUpAmount.setError("Minimal Rp 10.000");
                return;
            }
            String jwt = sessionManager.getSupabaseAccessToken();
            binding.btnCreateTopUp.setEnabled(false);
            com.warungka.app.data.network.SupabaseDataClient.createWalletTopUp(
                    jwt, (long) amount, selectedChannel, (ok, msgOrCode) -> {
                        if (isFinishing() || binding == null) return;
                        binding.btnCreateTopUp.setEnabled(true);
                        if (!ok) {
                            Toast.makeText(this, msgOrCode, Toast.LENGTH_LONG).show();
                            return;
                        }
                        pendingAmount = amount;
                        String code = (msgOrCode != null && !msgOrCode.isEmpty())
                                ? msgOrCode
                                : ("QRIS".equals(selectedChannel)
                                        ? "QRIS-WRK-" + (System.currentTimeMillis() % 100000000L)
                                        : selectedChannel + "-8801" + (System.currentTimeMillis() % 1000000L));
                        pendingTopUpCode = code;

                        binding.cardTopUpInstruction.setVisibility(View.VISIBLE);
                        binding.tvTopUpStatus.setText("Menunggu Pembayaran • " + selectedChannel);
                        binding.tvTopUpCode.setText(code);
                        binding.tvTopUpInstructionText.setText("Selesaikan pembayaran sebesar "
                                + CurrencyFormatter.formatRupiah(amount)
                                + " melalui " + selectedChannel + ".");
                        binding.btnCreateTopUp.setVisibility(View.GONE);
                    });
        });

        binding.btnConfirmTopUpPaid.setOnClickListener(v -> {
            if (pendingAmount < 10000 || isConfirmingTopUp) return;
            String jwt = sessionManager.getSupabaseAccessToken();
            if (android.text.TextUtils.isEmpty(jwt)) {
                Toast.makeText(this, "Silakan masuk akun untuk isi saldo.", Toast.LENGTH_SHORT).show();
                return;
            }
            isConfirmingTopUp = true;
            binding.btnConfirmTopUpPaid.setEnabled(false);
            binding.btnConfirmTopUpPaid.setText("Memproses...");

            com.warungka.app.data.network.SupabaseDataClient.applyWalletEntryViaVercel(
                    jwt,
                    "CREDIT",
                    Math.round(pendingAmount),
                    "Isi Saldo via " + selectedChannel,
                    pendingTopUpCode,
                    "topup-credit-" + pendingTopUpCode,
                    (ok, balanceOrMsg) -> {
                        isConfirmingTopUp = false;
                        if (isFinishing() || isDestroyed()) return;
                        if (!ok) {
                            binding.btnConfirmTopUpPaid.setEnabled(true);
                            binding.btnConfirmTopUpPaid.setText("Saya Sudah Bayar");
                            Toast.makeText(this, balanceOrMsg, Toast.LENGTH_LONG).show();
                            return;
                        }
                        try {
                            double newBal = Double.parseDouble(balanceOrMsg);
                            repository.setWalletBalanceLocal(newBal);
                        } catch (NumberFormatException ignored) {
                            repository.topUpWallet(pendingAmount, "Isi Saldo via " + selectedChannel);
                        }
                        Toast.makeText(this, "Saldo " + CurrencyFormatter.formatRupiah(pendingAmount) + " berhasil masuk!", Toast.LENGTH_SHORT).show();
                        finish();
                    });
        });
    }

    private void renderQuickAmounts() {
        binding.layoutQuickTopUpChips.removeAllViews();
        for (double amt : QUICK_AMOUNTS) {
            TextView chip = new TextView(this);
            chip.setText(CurrencyFormatter.formatRupiah(amt).replace("Rp ", ""));
            chip.setTextSize(11.5f);
            chip.setGravity(Gravity.CENTER);
            chip.setBackgroundResource(R.drawable.bg_pill_input_selector);
            chip.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.emerald_soft));
            chip.setTextColor(ContextCompat.getColor(this, R.color.emerald_primary));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(32), 1f);
            lp.setMarginEnd(dp(6));
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> binding.etTopUpAmount.setText(String.valueOf((long) amt)));
            binding.layoutQuickTopUpChips.addView(chip);
        }
    }

    private void renderChannels() {
        binding.layoutTopUpChannels.removeAllViews();
        int pad = dp(12);
        for (int i = 0; i < CODES.length; i++) {
            final String code = CODES[i];
            boolean selected = code.equalsIgnoreCase(selectedChannel);

            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(R.drawable.bg_pill_input_selector);
            row.setBackgroundTintList(ContextCompat.getColorStateList(this,
                    selected ? R.color.emerald_soft : R.color.surface_white));
            row.setPadding(pad, pad, pad, pad);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(8);
            row.setLayoutParams(lp);

            ImageView icon = new ImageView(this);
            icon.setLayoutParams(new LinearLayout.LayoutParams(dp(60), dp(24)));
            icon.setScaleType(ImageView.ScaleType.FIT_CENTER);
            icon.setAdjustViewBounds(true);
            icon.setImageResource(ICONS[i]);

            TextView label = new TextView(this);
            label.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            label.setText(NAMES[i]);
            label.setPadding(dp(12), 0, 0, 0);
            label.setTextColor(ContextCompat.getColor(this, R.color.charcoal_text));
            label.setTextSize(13.5f);

            TextView dot = new TextView(this);
            dot.setText(selected ? "✓" : "");
            dot.setTextColor(Color.parseColor("#00A854"));
            dot.setTextSize(15f);

            row.addView(icon);
            row.addView(label);
            row.addView(dot);
            row.setOnClickListener(v -> {
                selectedChannel = code;
                renderChannels();
            });
            binding.layoutTopUpChannels.addView(row);
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }
}
