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
import com.warungka.app.domain.PaymentChannelCatalog;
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
    private PaymentChannelCatalog.Channel selectedChannel;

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

        binding.btnManagePaymentChannels.setOnClickListener(v ->
                startActivity(new Intent(this, com.warungka.app.ui.main.PaymentMethodsActivity.class)));

        String primaryCode = sessionManager.getPrimaryPaymentMethod();
        List<PaymentChannelCatalog.Channel> allChannels = PaymentChannelCatalog.getAllChannels(true);
        selectedChannel = allChannels.get(1); // Default QRIS
        for (PaymentChannelCatalog.Channel ch : allChannels) {
            if (ch.code.equalsIgnoreCase(primaryCode)) {
                selectedChannel = ch;
                break;
            }
        }
        renderPaymentMethods();
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    private void renderPaymentMethods() {
        if (binding == null) return;
        binding.layoutCheckoutPaymentGroups.removeAllViews();

        List<PaymentChannelCatalog.Channel> channels = PaymentChannelCatalog.getAllChannels(true);
        double walletBal = repository.getWalletBalance();
        double grandTotal = breakdown != null ? breakdown.grandTotal : 0.0;
        String currentGroup = "";

        for (PaymentChannelCatalog.Channel ch : channels) {
            if (!ch.group.equals(currentGroup)) {
                currentGroup = ch.group;
                android.widget.TextView tvGroup = new android.widget.TextView(this);
                tvGroup.setText(currentGroup);
                tvGroup.setTextSize(11.5f);
                tvGroup.setTypeface(tvGroup.getTypeface(), android.graphics.Typeface.BOLD);
                tvGroup.setTextColor(androidx.core.content.ContextCompat.getColor(this, com.warungka.app.R.color.gray_muted));
                android.widget.LinearLayout.LayoutParams glp = new android.widget.LinearLayout.LayoutParams(
                        android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
                glp.topMargin = dp(10);
                glp.bottomMargin = dp(6);
                tvGroup.setLayoutParams(glp);
                binding.layoutCheckoutPaymentGroups.addView(tvGroup);
            }

            boolean isSelected = selectedChannel != null && ch.code.equals(selectedChannel.code);
            boolean isWallet = "WALLET".equals(ch.code);
            boolean insufficient = isWallet && walletBal < grandTotal;

            android.widget.LinearLayout row = new android.widget.LinearLayout(this);
            row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(com.warungka.app.R.drawable.bg_pill_input_selector);
            row.setBackgroundTintList(androidx.core.content.ContextCompat.getColorStateList(
                    this, isSelected ? com.warungka.app.R.color.emerald_soft : com.warungka.app.R.color.surface_white));
            row.setPadding(dp(12), dp(10), dp(12), dp(10));
            android.widget.LinearLayout.LayoutParams rlp = new android.widget.LinearLayout.LayoutParams(
                    android.view.ViewGroup.LayoutParams.MATCH_PARENT, android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
            rlp.bottomMargin = dp(6);
            row.setLayoutParams(rlp);

            android.widget.ImageView icon = new android.widget.ImageView(this);
            icon.setLayoutParams(new android.widget.LinearLayout.LayoutParams(dp(48), dp(24)));
            icon.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
            icon.setAdjustViewBounds(true);
            icon.setImageResource(ch.iconRes);
            if (isWallet) {
                androidx.core.widget.ImageViewCompat.setImageTintList(icon,
                        androidx.core.content.ContextCompat.getColorStateList(this, com.warungka.app.R.color.emerald_primary));
            } else {
                icon.clearColorFilter();
                androidx.core.widget.ImageViewCompat.setImageTintList(icon, null);
            }

            android.widget.LinearLayout info = new android.widget.LinearLayout(this);
            info.setOrientation(android.widget.LinearLayout.VERTICAL);
            android.widget.LinearLayout.LayoutParams ilp = new android.widget.LinearLayout.LayoutParams(
                    0, android.view.ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            ilp.setMarginStart(dp(12));
            info.setLayoutParams(ilp);

            android.widget.TextView tvTitle = new android.widget.TextView(this);
            tvTitle.setText(ch.name);
            tvTitle.setTextSize(13.5f);
            tvTitle.setTypeface(tvTitle.getTypeface(), android.graphics.Typeface.BOLD);
            tvTitle.setTextColor(androidx.core.content.ContextCompat.getColor(this, com.warungka.app.R.color.charcoal_text));

            android.widget.TextView tvSub = new android.widget.TextView(this);
            if (isWallet) {
                tvSub.setText(insufficient
                        ? "Saldo tidak mencukupi (" + CurrencyFormatter.formatRupiah(walletBal) + ")"
                        : "Tersedia: " + CurrencyFormatter.formatRupiah(walletBal));
                tvSub.setTextColor(insufficient ? 0xFFD32F2F
                        : androidx.core.content.ContextCompat.getColor(this, com.warungka.app.R.color.emerald_primary));
            } else {
                tvSub.setText(ch.description);
                tvSub.setTextColor(androidx.core.content.ContextCompat.getColor(this, com.warungka.app.R.color.gray_muted));
            }
            tvSub.setTextSize(11f);

            info.addView(tvTitle);
            info.addView(tvSub);

            android.widget.RadioButton rb = new android.widget.RadioButton(this);
            rb.setButtonTintList(androidx.core.content.ContextCompat.getColorStateList(this, com.warungka.app.R.color.emerald_primary));
            rb.setChecked(isSelected);
            rb.setClickable(false);
            rb.setFocusable(false);

            row.addView(icon);
            row.addView(info);
            row.addView(rb);

            row.setOnClickListener(v -> {
                selectedChannel = ch;
                renderPaymentMethods();
                updateRemainingBalancePreview();
            });

            binding.layoutCheckoutPaymentGroups.addView(row);
        }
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

        binding.tvCoinSwitchLabel.setText("Tukarkan Koin Kriya (Tersedia: " + repository.getKoinKriya() + ")");
        String jwt = sessionManager.getSupabaseAccessToken();
        String uid = sessionManager.getSupabaseUserId();
        if (jwt != null && !jwt.isEmpty() && uid != null && !uid.isEmpty()) {
            com.warungka.app.data.network.SupabaseDataClient.fetchUserWalletFromSupabase(jwt, uid, repository, (ok, msg) -> {
                if (!isFinishing() && !isDestroyed() && ok) {
                    renderPaymentMethods();
                    updateRemainingBalancePreview();
                }
            });
        }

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
        renderPaymentMethods();
        updateRemainingBalancePreview();
    }

    private void updateRemainingBalancePreview() {
        if (binding == null || breakdown == null) return;
        if (selectedChannel != null && "WALLET".equals(selectedChannel.code)) {
            binding.layoutRemainingBalance.setVisibility(android.view.View.VISIBLE);
            double remaining = repository.getWalletBalance() - breakdown.grandTotal;
            if (remaining >= 0) {
                binding.tvRemainingBalance.setText(CurrencyFormatter.formatRupiah(remaining));
                binding.tvRemainingBalance.setTextColor(
                        androidx.core.content.ContextCompat.getColor(this, com.warungka.app.R.color.emerald_primary));
            } else {
                binding.tvRemainingBalance.setText("Saldo kurang " + CurrencyFormatter.formatRupiah(Math.abs(remaining)));
                binding.tvRemainingBalance.setTextColor(0xFFD32F2F);
            }
        } else {
            binding.layoutRemainingBalance.setVisibility(android.view.View.GONE);
        }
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

        String code = selectedChannel != null ? selectedChannel.code : "QRIS";
        String methodName = selectedChannel != null ? selectedChannel.name : "QRIS Instant";

        if ("WALLET".equals(code)) {
            if (repository.getWalletBalance() < breakdown.grandTotal) {
                Toast.makeText(this, "Saldo WarungKa tidak mencukupi untuk total "
                        + CurrencyFormatter.formatRupiah(breakdown.grandTotal), Toast.LENGTH_LONG).show();
                return;
            }
            if (sessionManager.hasSaldoPin()) {
                promptPinBeforeWalletOrder();
            } else {
                completeOrder("Saldo WarungKa", "wallet", OrderStateMachine.STATUS_PACKED);
            }
        } else if ("QRIS".equals(code)) {
            new AlertDialog.Builder(this)
                    .setTitle("Pembayaran QRIS")
                    .setMessage("Total: " + CurrencyFormatter.formatRupiah(breakdown.grandTotal)
                            + "\nBayar sekarang atau simpan ke Belum Bayar?")
                    .setPositiveButton("Bayar QRIS Sekarang", (d, w) -> {
                        QrisBottomSheet bottomSheet = QrisBottomSheet.newInstance(breakdown.grandTotal);
                        bottomSheet.setOnPaymentConfirmedListener(() ->
                                completeOrder("QRIS Instant", "qris_hmac", OrderStateMachine.STATUS_PACKED));
                        bottomSheet.show(getSupportFragmentManager(), "QrisBottomSheet");
                    })
                    .setNegativeButton("Bayar Nanti", (d, w) ->
                            completeOrder("QRIS Instant", "qris_hmac", OrderStateMachine.STATUS_UNPAID))
                    .show();
        } else {
            String payCode = "8808" + String.valueOf(System.currentTimeMillis()).substring(5);
            new AlertDialog.Builder(this)
                    .setTitle("Pembayaran " + methodName)
                    .setMessage("Kode / Virtual Account:\n" + payCode
                            + "\n\nTotal Tagihan: " + CurrencyFormatter.formatRupiah(breakdown.grandTotal)
                            + "\n\nLanjutkan konfirmasi pembayaran atau simpan ke Belum Bayar?")
                    .setPositiveButton("Konfirmasi Sudah Bayar", (d, w) ->
                            completeOrder(methodName, "qris_hmac", OrderStateMachine.STATUS_PACKED))
                    .setNegativeButton("Bayar Nanti", (d, w) ->
                            completeOrder(methodName, "qris_hmac", OrderStateMachine.STATUS_UNPAID))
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
                    completeOrder("Saldo WarungKa", "wallet", OrderStateMachine.STATUS_PACKED);
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void completeOrder(String paymentMethod, String providerName, String initialStatus) {
        String delivery = binding.rbSelfPickup.isChecked() ? "Ambil di Toko" : "Kurir Instan";
        String fulfillmentType = binding.rbSelfPickup.isChecked() ? "PICKUP" : "DELIVERY";
        String addressText = binding.tvCheckoutAddress.getText().toString();
        String jwt = sessionManager.getSupabaseAccessToken();

        if (jwt == null || jwt.trim().isEmpty()) {
            Toast.makeText(this, "Silakan masuk akun terlebih dahulu untuk membuat pesanan.", Toast.LENGTH_LONG).show();
            return;
        }

        java.util.Map<String, java.util.List<CartItem>> byStore = new java.util.LinkedHashMap<>();
        for (CartItem ci : cartItems) {
            String sid = ci.getStoreId() != null ? ci.getStoreId() : "";
            if (sid.isEmpty()) continue;
            byStore.computeIfAbsent(sid, k -> new java.util.ArrayList<>()).add(ci);
        }
        if (byStore.isEmpty()) {
            Toast.makeText(this, "Data toko pada keranjang tidak valid.", Toast.LENGTH_LONG).show();
            return;
        }

        binding.btnOpenQris.setEnabled(false);
        binding.btnOpenQris.setText("Memproses pesanan...");

        final int totalStores = byStore.size();
        final java.util.concurrent.atomic.AtomicInteger completedCount = new java.util.concurrent.atomic.AtomicInteger(0);
        final java.util.concurrent.atomic.AtomicBoolean hasError = new java.util.concurrent.atomic.AtomicBoolean(false);
        final java.util.List<Order> createdOrders = java.util.Collections.synchronizedList(new java.util.ArrayList<>());
        final boolean isPaidNow = OrderStateMachine.STATUS_PACKED.equals(initialStatus);
        final double balanceBeforeCheckout = repository.getWalletBalance();

        int storeIdx = 0;
        for (java.util.Map.Entry<String, java.util.List<CartItem>> entry : byStore.entrySet()) {
            storeIdx++;
            final String shopId = entry.getKey();
            final java.util.List<CartItem> storeItems = entry.getValue();
            final com.google.gson.JsonArray itemsJson = new com.google.gson.JsonArray();
            final StringBuilder summary = new StringBuilder();
            double storeSubtotal = 0;
            String storeName = "Galeri Kriya";

            for (CartItem ci : storeItems) {
                if (ci.getStoreName() != null && !ci.getStoreName().isEmpty()) {
                    storeName = ci.getStoreName();
                }
                if (summary.length() > 0) summary.append(", ");
                String prodName = ci.getProduct() != null ? ci.getProduct().getName() : "Produk";
                String prodId = ci.getProduct() != null ? ci.getProduct().getId() : ci.getId();
                summary.append(prodName).append(" x").append(ci.getQuantity());
                storeSubtotal += ci.getSubtotal();

                com.google.gson.JsonObject itemObj = new com.google.gson.JsonObject();
                itemObj.addProperty("product_id", prodId);
                itemObj.addProperty("quantity", ci.getQuantity());
                itemsJson.add(itemObj);
            }

            final String finalStoreName = storeName;
            final double finalStoreSubtotal = storeSubtotal;
            final double storeShipping = storeIdx == 1 ? shippingCost : 0;
            final double storeDiscount = storeIdx == 1 ? breakdown.totalDiscount : 0;

            com.warungka.app.data.network.SupabaseDataClient.createPaymentOrder(
                    jwt,
                    shopId,
                    fulfillmentType,
                    itemsJson,
                    (long) storeShipping,
                    (long) storeDiscount,
                    addressText,
                    providerName,
                    paymentMethod,
                    (ok, rawOrMsg) -> {
                        if (isFinishing() || isDestroyed()) return;
                        if (!ok) {
                            if (hasError.compareAndSet(false, true)) {
                                binding.btnOpenQris.setEnabled(true);
                                binding.btnOpenQris.setText("Buat Pesanan");
                                new AlertDialog.Builder(this)
                                        .setTitle("Pembayaran Gagal")
                                        .setMessage(rawOrMsg)
                                        .setPositiveButton("OK", null)
                                        .show();
                            }
                            return;
                        }

                        String serverOrderId = "";
                        String serverOrderNum = "";
                        double serverTotal = Math.max(0, finalStoreSubtotal + storeShipping - storeDiscount);
                        String serverStatus = "UNPAID";
                        double serverBalanceAfter = -1.0;
                        boolean walletDebited = false;
                        String rpcStatus = "NO_BALANCE_FIELD";
                        try {
                            com.google.gson.JsonObject root = com.google.gson.JsonParser.parseString(rawOrMsg).getAsJsonObject();
                            if (root.has("wallet_debited") && !root.get("wallet_debited").isJsonNull()) {
                                walletDebited = root.get("wallet_debited").getAsBoolean();
                            }
                            if (root.has("buyer_balance_idr") && !root.get("buyer_balance_idr").isJsonNull()) {
                                serverBalanceAfter = root.get("buyer_balance_idr").getAsDouble();
                                repository.setWalletBalanceLocal(serverBalanceAfter);
                                rpcStatus = "DEBIT_OK";
                            } else if (root.has("balance_idr") && !root.get("balance_idr").isJsonNull()) {
                                serverBalanceAfter = root.get("balance_idr").getAsDouble();
                                repository.setWalletBalanceLocal(serverBalanceAfter);
                                rpcStatus = "DEBIT_OK";
                            }
                            if (root.has("order") && root.get("order").isJsonObject()) {
                                com.google.gson.JsonObject ord = root.getAsJsonObject("order");
                                serverOrderId = ord.has("id") ? ord.get("id").getAsString() : "";
                                serverOrderNum = ord.has("order_number") ? ord.get("order_number").getAsString() : "";
                                if (ord.has("total_idr")) serverTotal = ord.get("total_idr").getAsDouble();
                                if (ord.has("status")) serverStatus = ord.get("status").getAsString();
                            }
                        } catch (Exception ignored) {
                        }

                        if (com.warungka.app.BuildConfig.DEBUG) {
                            com.warungka.app.utils.AppLogger.d("CheckoutWallet",
                                    "payment_method=" + paymentMethod
                                            + ", provider=" + providerName
                                            + ", wallet_debited=" + walletDebited
                                            + ", total_bayar=" + (long) serverTotal
                                            + ", balance_before=" + (long) balanceBeforeCheckout
                                            + ", balance_after=" + (long) serverBalanceAfter
                                            + ", rpc_status=" + rpcStatus);
                        }

                        if ("wallet".equals(providerName) && serverBalanceAfter < 0 && !walletDebited) {
                            if ("PAID".equalsIgnoreCase(serverStatus) && !serverOrderId.isEmpty()) {
                                // Server already marked PAID; sync latest balance from Supabase instead of abandoning order
                                com.warungka.app.data.network.SupabaseDataClient.fetchUserWalletFromSupabase(
                                        jwt, sessionManager.getSupabaseUserId(), repository, null);
                            } else {
                                if (hasError.compareAndSet(false, true)) {
                                    binding.btnOpenQris.setEnabled(true);
                                    binding.btnOpenQris.setText("Buat Pesanan");
                                    String snippet = rawOrMsg != null && rawOrMsg.length() > 180
                                            ? rawOrMsg.substring(0, 180) + "..." : rawOrMsg;
                                    String detail = "Debit Saldo WarungKa tidak terkonfirmasi oleh server. Pesanan tidak dilanjutkan."
                                            + (com.warungka.app.BuildConfig.DEBUG
                                            ? "\n\n[DEBUG] rpc=checkout_order_with_wallet_atomic\nresponseBody=" + snippet
                                            : "");
                                    new AlertDialog.Builder(this)
                                            .setTitle("Debit Saldo Belum Terkonfirmasi")
                                            .setMessage(detail)
                                            .setPositiveButton("OK", null)
                                            .show();
                                }
                                return;
                            }
                        }

                        final String finalOrderId = serverOrderId;
                        final String finalOrderNum = !serverOrderNum.isEmpty() ? serverOrderNum : finalOrderId;
                        final double finalTotal = serverTotal;

                        Runnable finalizeLocalAndNavigate = () -> {
                            String localStatus = isPaidNow ? OrderStateMachine.STATUS_PACKED : OrderStateMachine.STATUS_UNPAID;
                            repository.upsertRemoteOrder(
                                    finalOrderId, finalOrderNum, shopId, finalStoreName,
                                    summary.toString(), localStatus, finalStoreSubtotal,
                                    storeShipping, storeDiscount, finalTotal,
                                    paymentMethod, delivery, fulfillmentType,
                                    addressText, "", "", System.currentTimeMillis(), System.currentTimeMillis()
                            );
                            Order o = new Order(finalOrderId, finalOrderNum, System.currentTimeMillis(),
                                    localStatus, storeItems, finalStoreSubtotal, storeShipping, finalTotal, paymentMethod);
                            o.setStoreId(shopId);
                            o.setStoreName(finalStoreName);
                            createdOrders.add(o);

                            if (completedCount.incrementAndGet() == totalStores && !hasError.get()) {
                                repository.clearSelectedCartItems();
                                Order first = createdOrders.get(0);
                                String msg = createdOrders.size() > 1
                                        ? createdOrders.size() + " pesanan dibuat (dipisah per toko)"
                                        : first.getOrderNumber() + " • " + OrderStateMachine.getDisplayLabel(initialStatus);
                                NotificationHelper.notifyOrderUpdate(this, "Pesanan Dibuat", msg,
                                        OrderStateMachine.STATUS_UNPAID.equals(initialStatus) ? 0 : 1);

                                double combinedTotal = 0;
                                for (Order ordItem : createdOrders) combinedTotal += ordItem.getGrandTotal();

                                Intent intent = new Intent(this, ReceiptSuccessActivity.class);
                                intent.putExtra(ReceiptSuccessActivity.EXTRA_ORDER_NUMBER,
                                        createdOrders.size() > 1 ? (first.getOrderNumber() + " (+" + (createdOrders.size() - 1) + ")") : first.getOrderNumber());
                                intent.putExtra(ReceiptSuccessActivity.EXTRA_TOTAL_AMOUNT, combinedTotal);
                                intent.putExtra(ReceiptSuccessActivity.EXTRA_PAYMENT_METHOD, paymentMethod);
                                intent.putExtra(ReceiptSuccessActivity.EXTRA_STORE_ID, first.getStoreId());
                                intent.putExtra(ReceiptSuccessActivity.EXTRA_STORE_NAME, first.getStoreName());
                                intent.putExtra(ReceiptSuccessActivity.EXTRA_ITEMS_SUMMARY, first.getItemsSummary());
                                intent.putExtra(ReceiptSuccessActivity.EXTRA_IS_UNPAID, OrderStateMachine.STATUS_UNPAID.equals(initialStatus));
                                if ("wallet".equals(providerName)) {
                                    intent.putExtra(ReceiptSuccessActivity.EXTRA_REMAINING_BALANCE, repository.getWalletBalance());
                                }
                                intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                                startActivity(intent);
                                finish();
                            }
                        };

                        if (isPaidNow && !finalOrderId.isEmpty() && "UNPAID".equalsIgnoreCase(serverStatus)) {
                            com.warungka.app.data.network.SupabaseDataClient.transitionOrderStatus(
                                    jwt, finalOrderId, "PAID", null, null,
                                    (paidOk, paidMsg) -> finalizeLocalAndNavigate.run());
                        } else {
                            finalizeLocalAndNavigate.run();
                        }
                    }
            );
        }
    }
}
