package com.warungka.app.ui.checkout;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.warungka.app.databinding.ActivityReceiptSuccessBinding;
import com.warungka.app.ui.main.MainActivity;
import com.warungka.app.utils.CurrencyFormatter;

public class ReceiptSuccessActivity extends AppCompatActivity {

    public static final String EXTRA_ORDER_NUMBER = "extra_order_number";
    public static final String EXTRA_TOTAL_AMOUNT = "extra_total_amount";

    private ActivityReceiptSuccessBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityReceiptSuccessBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        String orderNumber = getIntent().getStringExtra(EXTRA_ORDER_NUMBER);
        double totalAmount = getIntent().getDoubleExtra(EXTRA_TOTAL_AMOUNT, 0.0);

        if (orderNumber != null) {
            binding.tvSuccessOrderNumber.setText(orderNumber);
        }
        binding.tvSuccessAmount.setText(CurrencyFormatter.formatRupiah(totalAmount));

        binding.btnDone.setOnClickListener(v -> {
            Intent intent = new Intent(ReceiptSuccessActivity.this, MainActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        });
    }
}
