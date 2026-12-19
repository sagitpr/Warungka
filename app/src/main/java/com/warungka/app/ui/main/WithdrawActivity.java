package com.warungka.app.ui.main;

import android.content.Intent;
import android.graphics.Color;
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
import com.warungka.app.databinding.ActivityWithdrawBinding;
import com.warungka.app.domain.InputValidator;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.utils.CurrencyFormatter;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.SessionManager;

/**
 * Full Withdraw / Payout flow targeting POST /api/payouts/request on Vercel:
 * Validates amount <= active balance, payout destination, and hashed PIN Saldo.
 */
public class WithdrawActivity extends AppCompatActivity {

    private ActivityWithdrawBinding binding;
    private WarungKaRepository repository;
    private SessionManager sessionManager;
    private String selectedDestination = "BCA";

    private static final String[] CODES = {"BCA", "BRI", "MANDIRI", "BNI", "GOPAY", "OVO", "DANA", "SHOPEEPAY"};
    private static final String[] NAMES = {"Bank BCA", "Bank BRI", "Bank Mandiri", "Bank BNI", "GoPay", "OVO", "DANA", "ShopeePay"};
    private static final int[] ICONS = {
            R.drawable.ic_pay_bank_bca, R.drawable.ic_pay_bank_bri,
            R.drawable.ic_pay_bank_mandiri, R.drawable.ic_pay_bank_bni,
            R.drawable.ic_pay_gopay, R.drawable.ic_pay_ovo,
            R.drawable.ic_pay_dana, R.drawable.ic_pay_shopeepay
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityWithdrawBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repository = WarungKaRepository.getInstance(this);
        sessionManager = new SessionManager(this);

        binding.tvWithdrawAvailableBalance.setText("Saldo Aktif: " + CurrencyFormatter.formatRupiah(repository.getWalletBalance()));
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackWithdraw);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnSubmitWithdraw);
        binding.btnBackWithdraw.setOnClickListener(v -> finish());

        renderDestinations();

        binding.btnSubmitWithdraw.setOnClickListener(v -> {
            double balance = repository.getWalletBalance();
            double amount = InputValidator.parseDoubleSafe(binding.etWithdrawAmount.getText().toString(), 0);
            String account = binding.etWithdrawAccount.getText().toString().trim();
            String pin = binding.etWithdrawPin.getText().toString().trim();

            if (amount < 10000) {
                binding.etWithdrawAmount.setError("Minimal Rp 10.000");
                return;
            }
            if (amount > balance) {
                binding.etWithdrawAmount.setError("Melebihi saldo aktif (" + CurrencyFormatter.formatRupiah(balance) + ")");
                return;
            }
            if (account.length() < 6) {
                binding.etWithdrawAccount.setError("Nomor tujuan tidak valid");
                return;
            }
            if (sessionManager.hasSaldoPin() && !sessionManager.verifySaldoPin(pin)) {
                binding.etWithdrawPin.setError("PIN Saldo salah");
                return;
            }
            if (!sessionManager.hasSaldoPin()) {
                Toast.makeText(this, "Atur PIN Saldo terlebih dahulu di Keamanan Akun", Toast.LENGTH_LONG).show();
                startActivity(new Intent(this, SecurityPinActivity.class));
                return;
            }

            String jwt = sessionManager.getSupabaseAccessToken();
            String shopId = sessionManager.getActiveSellerStoreId();
            binding.btnSubmitWithdraw.setEnabled(false);
            com.warungka.app.data.network.SupabaseDataClient.requestSellerPayout(
                    jwt, shopId, (long) amount, selectedDestination, account, (ok, msg) -> {
                        if (isFinishing() || binding == null) return;
                        binding.btnSubmitWithdraw.setEnabled(true);
                        if (!ok) {
                            Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                            return;
                        }
                        String masked = account.length() > 4 ? "****" + account.substring(account.length() - 4) : account;
                        repository.withdrawWallet(amount, selectedDestination + " " + masked);
                        Toast.makeText(this, "Penarikan " + CurrencyFormatter.formatRupiah(amount) + " diproses!", Toast.LENGTH_SHORT).show();
                        finish();
                    });
        });
    }

    private void renderDestinations() {
        binding.layoutWithdrawChannels.removeAllViews();
        int pad = dp(12);
        for (int i = 0; i < CODES.length; i++) {
            final String code = CODES[i];
            boolean selected = code.equalsIgnoreCase(selectedDestination);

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
            label.setTextSize(13f);

            TextView dot = new TextView(this);
            dot.setText(selected ? "✓" : "");
            dot.setTextColor(Color.parseColor("#00A854"));
            dot.setTextSize(15f);

            row.addView(icon);
            row.addView(label);
            row.addView(dot);
            row.setOnClickListener(v -> {
                selectedDestination = code;
                renderDestinations();
            });
            binding.layoutWithdrawChannels.addView(row);
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }
}
