package com.warungka.app.ui.checkout;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.warungka.app.databinding.ActivityCheckoutBinding;
import com.warungka.app.model.CartItem;
import com.warungka.app.model.ClaimedVoucher;
import com.warungka.app.model.Order;
import com.warungka.app.model.UserAddress;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.ui.main.AddressListActivity;
import com.warungka.app.utils.CurrencyFormatter;
import com.warungka.app.utils.LiquidGlassAnimator;

import java.util.List;

public class CheckoutActivity extends AppCompatActivity {

    private ActivityCheckoutBinding binding;
    private WarungKaRepository repository;
    private List<CartItem> cartItems;
    private double subtotal = 0;
    private double shippingCost = 15000;
    private double voucherDiscount = 0;
    private int usedCoins = 0;
    private double grandTotal = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityCheckoutBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repository = WarungKaRepository.getInstance(this);

        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackCheckout);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnOpenQris);

        binding.btnBackCheckout.setOnClickListener(v -> finish());
        binding.btnChangeAddress.setOnClickListener(v ->
                startActivity(new Intent(this, AddressListActivity.class)));

        binding.rgDeliveryMethod.setOnCheckedChangeListener((group, checkedId) -> {
            shippingCost = (checkedId == binding.rbSelfPickup.getId()) ? 0 : 15000;
            recalculate();
        });

        binding.btnSelectVoucherCheckout.setOnClickListener(v -> showVoucherPicker());

        binding.switchUseCoins.setOnCheckedChangeListener((buttonView, isChecked) -> {
            usedCoins = isChecked ? Math.min(500, repository.getKoinKriya()) : 0;
            recalculate();
        });

        binding.btnOpenQris.setOnClickListener(v -> {
            if (cartItems == null || cartItems.isEmpty()) {
                Toast.makeText(this, "Keranjang kosong", Toast.LENGTH_SHORT).show();
                return;
            }
            if (binding.rbPayWallet.isChecked()) {
                if (repository.getWalletBalance() < grandTotal) {
                    Toast.makeText(this, "Saldo WarungKa tidak mencukupi", Toast.LENGTH_SHORT).show();
                    return;
                }
                completeOrder("Saldo WarungKa");
            } else {
                QrisBottomSheet bottomSheet = QrisBottomSheet.newInstance(grandTotal);
                bottomSheet.setOnPaymentConfirmedListener(() -> completeOrder("QRIS"));
                bottomSheet.show(getSupportFragmentManager(), "QrisBottomSheet");
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadAddressAndCart();
    }

    private void loadAddressAndCart() {
        UserAddress primary = repository.getPrimaryAddress();
        if (primary != null) {
            binding.tvCheckoutCustomer.setText(primary.getRecipientName() + " (" + primary.getPhone() + ")");
            binding.tvCheckoutAddress.setText("[" + primary.getLabel() + "] " + primary.getFullAddress());
        } else {
            binding.tvCheckoutCustomer.setText("Belum ada alamat");
            binding.tvCheckoutAddress.setText("Ketuk Ubah untuk menambahkan alamat");
        }

        binding.rbPayWallet.setText("Saldo WarungKa (" + CurrencyFormatter.formatRupiah(repository.getWalletBalance()) + ")");
        binding.tvCoinSwitchLabel.setText("Tukarkan Koin Kriya (Tersedia: " + repository.getKoinKriya() + ")");

        cartItems = repository.getCartItems();
        subtotal = 0;
        for (CartItem item : cartItems) {
            subtotal += item.getSubtotal();
        }
        recalculate();
    }

    private void showVoucherPicker() {
        List<ClaimedVoucher> claimed = repository.getClaimedVouchers();
        if (claimed.isEmpty()) {
            Toast.makeText(this, "Belum ada voucher diklaim. Klaim di tab Voucher!", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] titles = new String[claimed.size()];
        for (int i = 0; i < claimed.size(); i++) {
            titles[i] = claimed.get(i).getTitle();
        }
        new AlertDialog.Builder(this)
                .setTitle("Pilih Voucher Diklaim")
                .setItems(titles, (d, which) -> {
                    ClaimedVoucher v = claimed.get(which);
                    voucherDiscount = v.getDiscountAmount();
                    binding.tvSelectedVoucher.setText(v.getTitle());
                    recalculate();
                })
                .show();
    }

    private void recalculate() {
        double coinDiscount = usedCoins * 10.0;
        double totalDiscount = voucherDiscount + coinDiscount;
        grandTotal = Math.max(0, subtotal + shippingCost - totalDiscount);

        binding.tvSubtotal.setText(CurrencyFormatter.formatRupiah(subtotal));
        binding.tvShippingCost.setText(CurrencyFormatter.formatRupiah(shippingCost));
        binding.tvDiscount.setText("-" + CurrencyFormatter.formatRupiah(totalDiscount));
        binding.tvGrandTotal.setText(CurrencyFormatter.formatRupiah(grandTotal));
    }

    private void completeOrder(String paymentMethod) {
        String delivery = binding.rbSelfPickup.isChecked() ? "Ambil di Toko" : "Kurir Instan";
        String addressText = binding.tvCheckoutAddress.getText().toString();
        Order order = repository.createOrder(cartItems, subtotal, shippingCost,
                voucherDiscount, usedCoins, paymentMethod, delivery, addressText);
        if (order != null) {
            Intent intent = new Intent(this, ReceiptSuccessActivity.class);
            intent.putExtra(ReceiptSuccessActivity.EXTRA_ORDER_NUMBER, order.getOrderNumber());
            intent.putExtra(ReceiptSuccessActivity.EXTRA_TOTAL_AMOUNT, order.getGrandTotal());
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
        }
    }
}
