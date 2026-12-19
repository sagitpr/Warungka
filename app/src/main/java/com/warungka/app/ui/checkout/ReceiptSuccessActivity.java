package com.warungka.app.ui.checkout;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.view.animation.OvershootInterpolator;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.warungka.app.databinding.ActivityReceiptSuccessBinding;
import com.warungka.app.ui.main.ChatRoomActivity;
import com.warungka.app.ui.main.MainActivity;
import com.warungka.app.ui.main.OrderListActivity;
import com.warungka.app.utils.CurrencyFormatter;
import com.warungka.app.utils.LiquidGlassAnimator;

public class ReceiptSuccessActivity extends AppCompatActivity {

    public static final String EXTRA_ORDER_NUMBER = "extra_order_number";
    public static final String EXTRA_TOTAL_AMOUNT = "extra_total_amount";
    public static final String EXTRA_PAYMENT_METHOD = "extra_payment_method";
    public static final String EXTRA_STORE_ID = "extra_store_id";
    public static final String EXTRA_STORE_NAME = "extra_store_name";
    public static final String EXTRA_ITEMS_SUMMARY = "extra_items_summary";
    public static final String EXTRA_REMAINING_BALANCE = "extra_remaining_balance";
    public static final String EXTRA_IS_UNPAID = "extra_is_unpaid";

    private ActivityReceiptSuccessBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityReceiptSuccessBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        String orderNumber = getIntent().getStringExtra(EXTRA_ORDER_NUMBER);
        double totalAmount = getIntent().getDoubleExtra(EXTRA_TOTAL_AMOUNT, 0.0);
        String paymentMethod = getIntent().getStringExtra(EXTRA_PAYMENT_METHOD);
        String storeId = getIntent().getStringExtra(EXTRA_STORE_ID);
        String storeName = getIntent().getStringExtra(EXTRA_STORE_NAME);
        String itemsSummary = getIntent().getStringExtra(EXTRA_ITEMS_SUMMARY);
        double remainingBalance = getIntent().getDoubleExtra(EXTRA_REMAINING_BALANCE, -1.0);
        boolean isUnpaid = getIntent().getBooleanExtra(EXTRA_IS_UNPAID, false);

        String displayOrderNo = !TextUtils.isEmpty(orderNumber) ? orderNumber : "-";
        binding.tvSuccessOrderNumber.setText(displayOrderNo);
        binding.tvSuccessAmount.setText(CurrencyFormatter.formatRupiah(totalAmount));
        binding.tvSuccessPaymentMethod.setText(!TextUtils.isEmpty(paymentMethod) ? paymentMethod : "QRIS");

        binding.tvSuccessStatusPill.setText(isUnpaid
                ? "Menunggu Pembayaran • Belum Bayar"
                : "Pembayaran Terkonfirmasi • Dikemas");

        if (!TextUtils.isEmpty(storeName) || !TextUtils.isEmpty(itemsSummary)) {
            binding.layoutSuccessSummary.setVisibility(View.VISIBLE);
            binding.tvSuccessStoreName.setText(!TextUtils.isEmpty(storeName) ? storeName : "Galeri Kriya");
            binding.tvSuccessItemsSummary.setText(!TextUtils.isEmpty(itemsSummary) ? itemsSummary : "Pesanan Kriya WarungKa");
        } else {
            binding.layoutSuccessSummary.setVisibility(View.GONE);
        }

        if (remainingBalance >= 0) {
            binding.rowSuccessRemainingBalance.setVisibility(View.VISIBLE);
            binding.tvSuccessRemainingBalance.setText(CurrencyFormatter.formatRupiah(remainingBalance));
        } else {
            binding.rowSuccessRemainingBalance.setVisibility(View.GONE);
        }

        // Subtle animated entrance for the success badge
        binding.badgeSuccessCheck.setScaleX(0.6f);
        binding.badgeSuccessCheck.setScaleY(0.6f);
        binding.badgeSuccessCheck.setAlpha(0f);
        binding.badgeSuccessCheck.animate()
                .scaleX(1f)
                .scaleY(1f)
                .alpha(1f)
                .setDuration(420L)
                .setInterpolator(new OvershootInterpolator(1.4f))
                .start();

        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnCopyOrderNumber);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnTrackOrder);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnChatStoreFromSuccess);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnDone);

        binding.btnCopyOrderNumber.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm != null) {
                cm.setPrimaryClip(ClipData.newPlainText("Nomor Pesanan", displayOrderNo));
                Toast.makeText(this, "Nomor pesanan disalin", Toast.LENGTH_SHORT).show();
            }
        });

        binding.btnTrackOrder.setOnClickListener(v -> {
            Intent main = new Intent(ReceiptSuccessActivity.this, MainActivity.class);
            main.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            Intent orders = new Intent(ReceiptSuccessActivity.this, OrderListActivity.class);
            orders.putExtra(OrderListActivity.EXTRA_STATUS_INDEX, isUnpaid ? 0 : 1);
            startActivities(new Intent[]{main, orders});
            finish();
        });

        binding.btnChatStoreFromSuccess.setOnClickListener(v -> {
            if (TextUtils.isEmpty(storeId)) {
                Toast.makeText(this, "Info toko tidak tersedia", Toast.LENGTH_SHORT).show();
                return;
            }
            Intent main = new Intent(ReceiptSuccessActivity.this, MainActivity.class);
            main.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            Intent chat = new Intent(ReceiptSuccessActivity.this, ChatRoomActivity.class);
            chat.putExtra(ChatRoomActivity.EXTRA_THREAD_ROLE, ChatRoomActivity.ROLE_BUYER);
            chat.putExtra(ChatRoomActivity.EXTRA_STORE_ID, storeId);
            chat.putExtra(ChatRoomActivity.EXTRA_STORE_NAME, !TextUtils.isEmpty(storeName) ? storeName : "Galeri Kriya");
            chat.putExtra(ChatRoomActivity.EXTRA_CONTEXT_TYPE, "ORDER");
            chat.putExtra(ChatRoomActivity.EXTRA_ORDER_ID, displayOrderNo);
            startActivities(new Intent[]{main, chat});
            finish();
        });

        binding.btnDone.setOnClickListener(v -> {
            Intent intent = new Intent(ReceiptSuccessActivity.this, MainActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        });
    }
}
