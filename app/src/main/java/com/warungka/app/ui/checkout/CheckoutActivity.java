package com.warungka.app.ui.checkout;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputFilter;
import android.text.InputType;
import android.widget.EditText;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.warungka.app.databinding.ActivityCheckoutBinding;
import com.warungka.app.domain.OrderStateMachine;
import com.warungka.app.domain.PricingCalculator;
import com.warungka.app.domain.ShippingCalculator;
import com.warungka.app.model.CartItem;
import com.warungka.app.model.ClaimedVoucher;
import com.warungka.app.model.Order;
import com.warungka.app.model.Store;
import com.warungka.app.model.UserAddress;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.ui.main.AddressListActivity;
import com.warungka.app.utils.CurrencyFormatter;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.NotificationHelper;
import com.warungka.app.utils.SessionManager;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class CheckoutActivity extends AppCompatActivity {

    private ActivityCheckoutBinding binding;
    private WarungKaRepository repository;
    private SessionManager sessionManager;
    private List<CartItem> cartItems;
    private ClaimedVoucher selectedVoucher = null;
    private double subtotal = 0;
    private double shippingCost = 0;
    private double computedCourierFee = 12000;
    private int requestedCoins = 0;
    private PricingCalculator.CheckoutBreakdown breakdown;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityCheckoutBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repository = WarungKaRepository.getInstance(this);
        sessionManager = new SessionManager(this);

        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackCheckout);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnOpenQris);

        binding.btnBackCheckout.setOnClickListener(v -> finish());
        binding.btnChangeAddress.setOnClickListener(v ->
                startActivity(new Intent(this, AddressListActivity.class)));

        binding.rgDeliveryMethod.setOnCheckedChangeListener((group, checkedId) -> {
            shippingCost = (checkedId == binding.rbSelfPickup.getId()) ? 0 : computedCourierFee;
            recalculate();
        });

        binding.btnSelectVoucherCheckout.setOnClickListener(v -> showVoucherPicker());

        binding.switchUseCoins.setOnCheckedChangeListener((buttonView, isChecked) -> {
            requestedCoins = isChecked ? repository.getKoinKriya() : 0;
            recalculate();
        });

        binding.btnOpenQris.setOnClickListener(v -> onSubmitCheckout());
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

        cartItems = repository.getSelectedCartItems();
        subtotal = 0;
        int totalWeight = 0;
        Set<String> storeIds = new HashSet<>();
        for (CartItem item : cartItems) {
            subtotal += item.getSubtotal();
            if (item.getProduct() != null) {
                totalWeight += Math.max(50, item.getProduct().getWeightGram()) * item.getQuantity();
            }
            storeIds.add(item.getStoreId() != null ? item.getStoreId() : "st-1");
        }

        // Compute real local courier fee using Haversine distance
        double maxDist = 0.5;
        if (primary != null) {
            for (String sId : storeIds) {
                Store st = repository.getStoreById(sId);
                if (st != null) {
                    double d = ShippingCalculator.haversineKm(
                            primary.getLatitude(), primary.getLongitude(),
                            st.getLatitude(), st.getLongitude());
                    maxDist = Math.max(maxDist, d);
                }
            }
        }
        computedCourierFee = ShippingCalculator.calculateFee(maxDist, totalWeight, false) * Math.max(1, storeIds.size());
        binding.rbInstantCourier.setText("Kurir Instan (" + CurrencyFormatter.formatRupiah(computedCourierFee) + ")");
        shippingCost = binding.rbSelfPickup.isChecked() ? 0 : computedCourierFee;

        // Re-validate selected voucher against updated subtotal
        if (selectedVoucher != null && !PricingCalculator.isVoucherEligible(
                subtotal, selectedVoucher.getMinSpend(), selectedVoucher.isUsed(),
                selectedVoucher.getExpiresAt(), System.currentTimeMillis())) {
            selectedVoucher = null;
            binding.tvSelectedVoucher.setText("Pilih Voucher ›");
        }

        recalculate();
    }

    private void showVoucherPicker() {
        List<ClaimedVoucher> claimed = repository.getClaimedVouchers(true);
        if (claimed.isEmpty()) {
            Toast.makeText(this, "Belum ada voucher tersedia. Klaim di tab Voucher!", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] titles = new String[claimed.size() + 1];
        titles[0] = "Jangan gunakan voucher";
        for (int i = 0; i < claimed.size(); i++) {
            ClaimedVoucher v = claimed.get(i);
            boolean eligible = PricingCalculator.isVoucherEligible(
                    subtotal, v.getMinSpend(), v.isUsed(), v.getExpiresAt(), System.currentTimeMillis());
            titles[i + 1] = v.getTitle() + (eligible ? "" : " (Min. " + CurrencyFormatter.formatRupiah(v.getMinSpend()) + ")");
        }
        new AlertDialog.Builder(this)
                .setTitle("Pilih Voucher Diklaim")
                .setItems(titles, (d, which) -> {
                    if (which == 0) {
                        selectedVoucher = null;
                        binding.tvSelectedVoucher.setText("Pilih Voucher ›");
                    } else {
                        ClaimedVoucher v = claimed.get(which - 1);
                        if (!PricingCalculator.isVoucherEligible(
                                subtotal, v.getMinSpend(), v.isUsed(), v.getExpiresAt(), System.currentTimeMillis())) {
                            Toast.makeText(this, "Minimal belanja " + CurrencyFormatter.formatRupiah(v.getMinSpend())
                                    + " untuk voucher ini", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        selectedVoucher = v;
                        binding.tvSelectedVoucher.setText(v.getTitle());
                    }
                    recalculate();
                })
                .show();
    }

    private void recalculate() {
        double vDisc = selectedVoucher != null ? selectedVoucher.getDiscountAmount() : 0;
        breakdown = PricingCalculator.calculate(
                subtotal, shippingCost, vDisc, requestedCoins, repository.getKoinKriya());

        binding.tvSubtotal.setText(CurrencyFormatter.formatRupiah(breakdown.subtotal));
        binding.tvShippingCost.setText(CurrencyFormatter.formatRupiah(breakdown.shippingCost));
        binding.tvDiscount.setText("-" + CurrencyFormatter.formatRupiah(breakdown.totalDiscount));
        binding.tvGrandTotal.setText(CurrencyFormatter.formatRupiah(breakdown.grandTotal));
    }

    private void onSubmitCheckout() {
        if (cartItems == null || cartItems.isEmpty()) {
            Toast.makeText(this, "Tidak ada produk yang dipilih", Toast.LENGTH_SHORT).show();
            return;
        }
        if (repository.getPrimaryAddress() == null && !binding.rbSelfPickup.isChecked()) {
            Toast.makeText(this, "Tambahkan alamat pengiriman terlebih dahulu", Toast.LENGTH_SHORT).show();
            return;
        }

        if (binding.rbPayWallet.isChecked()) {
            if (repository.getWalletBalance() < breakdown.grandTotal) {
                Toast.makeText(this, "Saldo WarungKa tidak mencukupi", Toast.LENGTH_SHORT).show();
                return;
            }
            if (sessionManager.hasSaldoPin()) {
                promptPinBeforeWalletOrder();
            } else {
                completeOrder("Saldo WarungKa", OrderStateMachine.STATUS_PACKED);
            }
        } else {
            new AlertDialog.Builder(this)
                    .setTitle("Pembayaran QRIS")
                    .setMessage("Total: " + CurrencyFormatter.formatRupiah(breakdown.grandTotal)
                            + "\nBayar sekarang atau simpan ke Belum Bayar?")
                    .setPositiveButton("Bayar QRIS Sekarang", (d, w) -> {
                        QrisBottomSheet bottomSheet = QrisBottomSheet.newInstance(breakdown.grandTotal);
                        bottomSheet.setOnPaymentConfirmedListener(() ->
                                completeOrder("QRIS", OrderStateMachine.STATUS_PACKED));
                        bottomSheet.show(getSupportFragmentManager(), "QrisBottomSheet");
                    })
                    .setNegativeButton("Bayar Nanti", (d, w) ->
                            completeOrder("QRIS", OrderStateMachine.STATUS_UNPAID))
                    .show();
        }
    }

    private void promptPinBeforeWalletOrder() {
        EditText etPin = new EditText(this);
        etPin.setHint("Masukkan 6 digit PIN Saldo");
        etPin.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        etPin.setFilters(new InputFilter[]{new InputFilter.LengthFilter(6)});
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        etPin.setPadding(pad, pad / 2, pad, pad / 2);

        new AlertDialog.Builder(this)
                .setTitle("Verifikasi PIN Saldo")
                .setMessage("Konfirmasi pembayaran " + CurrencyFormatter.formatRupiah(breakdown.grandTotal))
                .setView(etPin)
                .setPositiveButton("Konfirmasi", (d, w) -> {
                    String entered = etPin.getText().toString().trim();
                    if (!sessionManager.verifySaldoPin(entered)) {
                        Toast.makeText(this, "PIN Saldo salah!", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    completeOrder("Saldo WarungKa", OrderStateMachine.STATUS_PACKED);
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void completeOrder(String paymentMethod, String initialStatus) {
        String delivery = binding.rbSelfPickup.isChecked() ? "Ambil di Toko" : "Kurir Instan";
        String fulfillmentType = binding.rbSelfPickup.isChecked() ? "PICKUP" : "DELIVERY";
        String addressText = binding.tvCheckoutAddress.getText().toString();
        String jwt = sessionManager.getSupabaseAccessToken();

        // Dispatch real server-side checkout & atomic stock deduction via Vercel /api/payments/create
        if (jwt != null && !jwt.trim().isEmpty()) {
            java.util.Map<String, com.google.gson.JsonArray> byStore = new java.util.LinkedHashMap<>();
            for (CartItem ci : cartItems) {
                String sid = ci.getStoreId() != null ? ci.getStoreId() : "";
                if (sid.isEmpty()) continue;
                com.google.gson.JsonArray arr = byStore.get(sid);
                if (arr == null) {
                    arr = new com.google.gson.JsonArray();
                    byStore.put(sid, arr);
                }
                com.google.gson.JsonObject itemObj = new com.google.gson.JsonObject();
                String prodId = ci.getProduct() != null ? ci.getProduct().getId() : ci.getId();
                itemObj.addProperty("product_id", prodId);
                itemObj.addProperty("quantity", ci.getQuantity());
                arr.add(itemObj);
            }
            for (java.util.Map.Entry<String, com.google.gson.JsonArray> entry : byStore.entrySet()) {
                com.warungka.app.data.network.SupabaseDataClient.createPaymentOrder(
                        jwt,
                        entry.getKey(),
                        fulfillmentType,
                        entry.getValue(),
                        (long) shippingCost,
                        (long) breakdown.totalDiscount,
                        addressText,
                        "QRIS".equalsIgnoreCase(paymentMethod) ? "qris" : "wallet",
                        (ok, msg) -> {}
                );
            }
        }

        List<Order> orders = repository.createOrdersFromCart(
                cartItems, shippingCost, selectedVoucher, breakdown.coinsUsed,
                paymentMethod, delivery, addressText, "", initialStatus);
        if (orders.isEmpty()) {
            Toast.makeText(this, "Gagal membuat pesanan. Cek stok produk atau saldo Anda.", Toast.LENGTH_LONG).show();
            return;
        }
        Order first = orders.get(0);
        String msg = orders.size() > 1
                ? orders.size() + " pesanan dibuat (dipisah per toko)"
                : first.getOrderNumber() + " • " + OrderStateMachine.getDisplayLabel(initialStatus);
        NotificationHelper.notifyOrderUpdate(this, "Pesanan Dibuat", msg,
                OrderStateMachine.STATUS_UNPAID.equals(initialStatus) ? 0 : 1);

        double combinedTotal = 0;
        for (Order o : orders) combinedTotal += o.getGrandTotal();

        Intent intent = new Intent(this, ReceiptSuccessActivity.class);
        intent.putExtra(ReceiptSuccessActivity.EXTRA_ORDER_NUMBER,
                orders.size() > 1 ? (first.getOrderNumber() + " (+" + (orders.size() - 1) + ")") : first.getOrderNumber());
        intent.putExtra(ReceiptSuccessActivity.EXTRA_TOTAL_AMOUNT, combinedTotal);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
