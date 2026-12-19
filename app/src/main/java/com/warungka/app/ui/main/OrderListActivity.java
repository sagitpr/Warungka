package com.warungka.app.ui.main;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RatingBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.warungka.app.R;
import com.warungka.app.data.network.SupabaseDataClient;
import com.warungka.app.databinding.ActivityOrderListBinding;
import com.warungka.app.databinding.ItemOrderCardBinding;
import com.warungka.app.domain.OrderStateMachine;
import com.warungka.app.model.Order;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.ui.checkout.QrisBottomSheet;
import com.warungka.app.utils.CurrencyFormatter;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.NotificationHelper;
import com.warungka.app.utils.SessionManager;

import java.util.ArrayList;
import java.util.List;

public class OrderListActivity extends AppCompatActivity {

    public static final String EXTRA_STATUS_INDEX = "extra_status_index";

    private ActivityOrderListBinding binding;
    private WarungKaRepository repository;
    private SessionManager sessionManager;
    private OrderAdapter adapter;

    private final String[] tabLabels = {"Belum Bayar", "Dikemas", "Dikirim / Diambil", "Beri Penilaian", "Selesai", "Pengembalian"};
    private final String[] tabStatuses = {
            OrderStateMachine.STATUS_UNPAID,
            OrderStateMachine.STATUS_PACKED,
            OrderStateMachine.STATUS_SHIPPED,
            OrderStateMachine.STATUS_TO_REVIEW,
            OrderStateMachine.STATUS_COMPLETED,
            OrderStateMachine.STATUS_RETURN
    };
    private int selectedTab = 1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityOrderListBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repository = WarungKaRepository.getInstance(this);
        sessionManager = new SessionManager(this);
        selectedTab = getIntent().getIntExtra(EXTRA_STATUS_INDEX, 1);

        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackOrders);
        binding.btnBackOrders.setOnClickListener(v -> finish());

        adapter = new OrderAdapter();
        binding.rvOrders.setLayoutManager(new LinearLayoutManager(this));
        binding.rvOrders.setAdapter(adapter);

        setupTabs();
        loadOrders();
        syncBuyerOrdersFromSupabase();
    }

    @Override
    protected void onResume() {
        super.onResume();
        syncBuyerOrdersFromSupabase();
    }

    private void syncBuyerOrdersFromSupabase() {
        if (sessionManager == null) return;
        String jwt = sessionManager.getSupabaseAccessToken();
        String userId = sessionManager.getSupabaseUserId();
        SupabaseDataClient.fetchBuyerOrdersFromSupabase(jwt, userId, repository, (ok, msg) -> {
            if (!isFinishing() && !isDestroyed() && ok) {
                loadOrders();
            }
        });
    }

    private void setupTabs() {
        binding.layoutOrderTabs.removeAllViews();
        float density = getResources().getDisplayMetrics().density;

        for (int i = 0; i < tabLabels.length; i++) {
            final int idx = i;
            TextView chip = new TextView(this);
            chip.setText(tabLabels[i]);
            chip.setTextSize(12f);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding((int) (14 * density), 0, (int) (14 * density), 0);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, (int) (34 * density));
            lp.setMarginEnd((int) (8 * density));
            chip.setLayoutParams(lp);

            if (i == selectedTab) {
                chip.setBackgroundResource(R.drawable.bg_liquid_button_pill);
                chip.setTextColor(Color.WHITE);
            } else {
                chip.setBackgroundResource(R.drawable.bg_pill_input_selector);
                chip.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.chip_bg));
                chip.setTextColor(ContextCompat.getColor(this, R.color.charcoal_text));
            }

            chip.setOnClickListener(v -> {
                selectedTab = idx;
                setupTabs();
                loadOrders();
            });
            binding.layoutOrderTabs.addView(chip);
        }
    }

    private void loadOrders() {
        List<Order> orders = repository.getOrdersByStatus(tabStatuses[selectedTab]);
        if (orders.isEmpty()) {
            binding.rvOrders.setVisibility(View.GONE);
            binding.tvEmptyOrders.setVisibility(View.VISIBLE);
        } else {
            binding.tvEmptyOrders.setVisibility(View.GONE);
            binding.rvOrders.setVisibility(View.VISIBLE);
            adapter.setItems(orders);
        }
    }

    private void showPayDialog(Order order) {
        String[] methods = {"QRIS Terverifikasi", "Saldo WarungKa", "Batalkan Pesanan"};
        new AlertDialog.Builder(this)
                .setTitle("Bayar Pesanan " + order.getOrderNumber())
                .setItems(methods, (d, which) -> {
                    if (which == 0) {
                        QrisBottomSheet sheet = QrisBottomSheet.newInstance(order.getGrandTotal());
                        sheet.setOnPaymentConfirmedListener(() -> {
                            String jwt = sessionManager.getSupabaseAccessToken();
                            SupabaseDataClient.transitionOrderStatus(jwt, order.getOrderId(), "PAID", null, null, (ok, msg) -> {
                                if (isFinishing()) return;
                                if (!ok && order.getOrderId() != null && !order.getOrderId().startsWith("ord-")) {
                                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                                    return;
                                }
                                repository.payUnpaidOrder(order.getOrderId(), "QRIS");
                                Toast.makeText(this, "Pembayaran berhasil! Pesanan dikemas.", Toast.LENGTH_SHORT).show();
                                loadOrders();
                            });
                        });
                        sheet.show(getSupportFragmentManager(), "PayUnpaidQris");
                    } else if (which == 1) {
                        if (repository.getWalletBalance() < order.getGrandTotal()) {
                            Toast.makeText(this, "Saldo tidak mencukupi", Toast.LENGTH_SHORT).show();
                            return;
                        }
                        String jwt = sessionManager.getSupabaseAccessToken();
                        String uid = sessionManager.getSupabaseUserId();
                        SupabaseDataClient.transitionOrderStatus(jwt, order.getOrderId(), "PAID", null, null, (ok, msg) -> {
                            if (isFinishing()) return;
                            if (!ok && order.getOrderId() != null && !order.getOrderId().startsWith("ord-")) {
                                Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                                return;
                            }
                            repository.payUnpaidOrder(order.getOrderId(), "Saldo WarungKa");
                            SupabaseDataClient.fetchUserWalletFromSupabase(jwt, uid, repository, null);
                            Toast.makeText(this, "Lunas dengan Saldo WarungKa!", Toast.LENGTH_SHORT).show();
                            loadOrders();
                        });
                    } else {
                        String jwt = sessionManager.getSupabaseAccessToken();
                        SupabaseDataClient.transitionOrderStatus(jwt, order.getOrderId(), "CANCELLED", null,
                                "Dibatalkan pembeli sebelum bayar", (ok, msg) -> {
                                    if (isFinishing()) return;
                                    if (!ok && order.getOrderId() != null && !order.getOrderId().startsWith("ord-")) {
                                        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                                        return;
                                    }
                                    repository.cancelOrder(order.getOrderId(), "Dibatalkan pembeli sebelum bayar");
                                    Toast.makeText(this, "Pesanan dibatalkan & stok dikembalikan", Toast.LENGTH_SHORT).show();
                                    loadOrders();
                                });
                    }
                })
                .show();
    }

    private void showReturnDialog(Order order) {
        EditText etReason = new EditText(this);
        etReason.setHint("Alasan pengembalian (cth: barang rusak/tidak sesuai)");
        new AlertDialog.Builder(this)
                .setTitle("Ajukan Pengembalian")
                .setMessage(order.getOrderNumber())
                .setView(etReason)
                .setPositiveButton("Ajukan", (d, w) -> {
                    String reason = etReason.getText().toString().trim();
                    if (reason.isEmpty()) reason = "Barang tidak sesuai pesanan";
                    repository.requestReturn(order.getOrderId(), reason);
                    Toast.makeText(this, "Pengajuan pengembalian dikirim ke toko", Toast.LENGTH_SHORT).show();
                    loadOrders();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void showRatingDialog(Order order) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad / 2, pad, 0);

        RatingBar ratingBar = new RatingBar(this);
        ratingBar.setNumStars(5);
        ratingBar.setStepSize(1f);
        ratingBar.setRating(5f);

        EditText etComment = new EditText(this);
        etComment.setHint("Tulis pengalaman belanja karya kriya ini...");

        layout.addView(ratingBar);
        layout.addView(etComment);

        new AlertDialog.Builder(this)
                .setTitle("Nilai Karya Kriya")
                .setMessage("Beri rating untuk " + order.getOrderNumber())
                .setView(layout)
                .setPositiveButton("Kirim Ulasan", (d, w) -> {
                    repository.submitOrderReview(order.getOrderId(), ratingBar.getRating(),
                            etComment.getText().toString().trim());
                    Toast.makeText(this, "Terima kasih! Ulasan tersimpan di riwayat Selesai.", Toast.LENGTH_SHORT).show();
                    selectedTab = 4; // Pindah ke tab Selesai agar pesanan tetap terlihat
                    setupTabs();
                    loadOrders();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void buyOrderAgain(Order order) {
        if (order == null || order.getItems() == null || order.getItems().isEmpty()) {
            Toast.makeText(this, "Produk pesanan tidak tersedia", Toast.LENGTH_SHORT).show();
            return;
        }
        int added = 0;
        for (com.warungka.app.model.CartItem ci : order.getItems()) {
            if (ci == null || ci.getProduct() == null) continue;
            com.warungka.app.model.Product fresh = repository.getProductById(ci.getProduct().getId());
            com.warungka.app.model.Product target = fresh != null ? fresh : ci.getProduct();
            if (repository.addToCart(target, Math.max(1, ci.getQuantity()), ci.getCustomNotes())) {
                added++;
            }
        }
        if (added > 0) {
            Toast.makeText(this, "Produk ditambahkan ke keranjang", Toast.LENGTH_SHORT).show();
            startActivity(new Intent(this, CartActivity.class));
        } else {
            Toast.makeText(this, "Stok produk sedang habis atau tidak tersedia", Toast.LENGTH_SHORT).show();
        }
    }

    private class OrderAdapter extends RecyclerView.Adapter<OrderAdapter.OrderVH> {
        private final List<Order> items = new ArrayList<>();

        void setItems(List<Order> list) {
            items.clear();
            if (list != null) items.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public OrderVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new OrderVH(ItemOrderCardBinding.inflate(
                    LayoutInflater.from(parent.getContext()), parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull OrderVH holder, int position) {
            holder.bind(items.get(position));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class OrderVH extends RecyclerView.ViewHolder {
            private final ItemOrderCardBinding b;

            OrderVH(ItemOrderCardBinding b) {
                super(b.getRoot());
                this.b = b;
            }

            void bind(Order order) {
                String storeName = order.getStoreName() != null ? order.getStoreName() : "Galeri Kriya";
                String summary = order.getItemsSummary() != null ? order.getItemsSummary() : "Produk Kriya";

                String meta = order.getOrderNumber();
                if (order.getTrackingNumber() != null && !order.getTrackingNumber().isEmpty()) {
                    meta += " • Resi: " + order.getTrackingNumber();
                } else if (order.getPickupCode() != null && !order.getPickupCode().isEmpty()) {
                    meta += " • Kode Ambil: " + order.getPickupCode();
                } else if (order.getReturnReason() != null && !order.getReturnReason().isEmpty()) {
                    meta += " • Alasan: " + order.getReturnReason();
                }

                b.tvOrderStoreName.setText(storeName);
                b.tvOrderStatusBadge.setText(OrderStateMachine.getDisplayLabel(order.getStatus()));
                b.tvOrderNumber.setText(meta);
                b.tvOrderItemsSummary.setText(summary);
                b.tvOrderTotal.setText(CurrencyFormatter.formatRupiah(order.getGrandTotal()));

                b.getRoot().setOnLongClickListener(v -> {
                    if (OrderStateMachine.STATUS_SHIPPED.equals(order.getStatus())
                            || OrderStateMachine.STATUS_TO_REVIEW.equals(order.getStatus())) {
                        showReturnDialog(order);
                        return true;
                    }
                    if (OrderStateMachine.STATUS_PACKED.equals(order.getStatus())) {
                        new AlertDialog.Builder(OrderListActivity.this)
                                .setTitle("Batalkan Pesanan?")
                                .setMessage("Dana akan dikembalikan ke Saldo WarungKa dan stok dipulihkan.")
                                .setPositiveButton("Ya, Batalkan", (d, w) -> {
                                    repository.cancelOrder(order.getOrderId(), "Dibatalkan pembeli");
                                    loadOrders();
                                })
                                .setNegativeButton("Tidak", null)
                                .show();
                        return true;
                    }
                    return false;
                });

                switch (order.getStatus()) {
                    case OrderStateMachine.STATUS_UNPAID:
                        b.btnOrderBuyAgain.setVisibility(View.GONE);
                        b.btnOrderAction.setVisibility(View.VISIBLE);
                        b.btnOrderAction.setText("Bayar Sekarang");
                        b.btnOrderAction.setOnClickListener(v -> showPayDialog(order));
                        break;
                    case OrderStateMachine.STATUS_SHIPPED:
                        b.btnOrderBuyAgain.setVisibility(View.GONE);
                        b.btnOrderAction.setVisibility(View.VISIBLE);
                        b.btnOrderAction.setText("Pesanan Diterima");
                        b.btnOrderAction.setOnClickListener(v -> {
                            String jwt = sessionManager.getSupabaseAccessToken();
                            b.btnOrderAction.setEnabled(false);
                            SupabaseDataClient.transitionOrderStatus(jwt, order.getOrderId(), "COMPLETED", null, null,
                                    (ok, msg) -> {
                                        if (isFinishing()) return;
                                        b.btnOrderAction.setEnabled(true);
                                        if (!ok && order.getOrderId() != null && !order.getOrderId().startsWith("ord-")) {
                                            Toast.makeText(OrderListActivity.this, msg, Toast.LENGTH_LONG).show();
                                            return;
                                        }
                                        repository.updateOrderStatus(order.getOrderId(), OrderStateMachine.STATUS_TO_REVIEW);
                                        NotificationHelper.notifyOrderUpdate(OrderListActivity.this,
                                                "Pesanan Selesai", "Pesanan " + order.getOrderNumber() + " telah diterima. Silakan beri ulasan!", 3);
                                        Toast.makeText(OrderListActivity.this, "Pesanan diterima! Silakan beri penilaian.", Toast.LENGTH_SHORT).show();
                                        loadOrders();
                                    });
                        });
                        break;
                    case OrderStateMachine.STATUS_TO_REVIEW:
                        b.btnOrderBuyAgain.setVisibility(View.VISIBLE);
                        b.btnOrderBuyAgain.setOnClickListener(v -> buyOrderAgain(order));
                        b.btnOrderAction.setVisibility(View.VISIBLE);
                        b.btnOrderAction.setText("Beri Penilaian");
                        b.btnOrderAction.setOnClickListener(v -> showRatingDialog(order));
                        break;
                    case OrderStateMachine.STATUS_COMPLETED:
                        b.tvOrderStatusBadge.setText("Selesai • Sudah Dinilai");
                        b.btnOrderAction.setVisibility(View.GONE);
                        b.btnOrderBuyAgain.setVisibility(View.VISIBLE);
                        b.btnOrderBuyAgain.setOnClickListener(v -> buyOrderAgain(order));
                        break;
                    case OrderStateMachine.STATUS_RETURN:
                        b.btnOrderBuyAgain.setVisibility(View.GONE);
                        b.btnOrderAction.setVisibility(View.VISIBLE);
                        b.btnOrderAction.setText("Chat Penjual");
                        b.btnOrderAction.setOnClickListener(v -> openStoreChat(order));
                        break;
                    default:
                        b.btnOrderBuyAgain.setVisibility(View.GONE);
                        b.btnOrderAction.setVisibility(View.VISIBLE);
                        b.btnOrderAction.setText("Chat Penjual");
                        b.btnOrderAction.setOnClickListener(v -> openStoreChat(order));
                        break;
                }
            }

            private void openStoreChat(Order order) {
                Intent intent = new Intent(OrderListActivity.this, ChatRoomActivity.class);
                intent.putExtra(ChatRoomActivity.EXTRA_THREAD_ROLE, ChatRoomActivity.ROLE_BUYER);
                intent.putExtra(ChatRoomActivity.EXTRA_STORE_ID,
                        order.getStoreId() != null ? order.getStoreId() : "st-1");
                intent.putExtra(ChatRoomActivity.EXTRA_STORE_NAME,
                        order.getStoreName() != null ? order.getStoreName() : "Galeri Kriya");
                intent.putExtra(ChatRoomActivity.EXTRA_CONTEXT_TYPE, "ORDER");
                intent.putExtra(ChatRoomActivity.EXTRA_ORDER_ID, order.getOrderNumber());
                intent.putExtra(ChatRoomActivity.EXTRA_FULFILLMENT_TYPE,
                        order.getFulfillmentType() != null ? order.getFulfillmentType() : "DELIVERY");
                startActivity(intent);
            }
        }
    }
}
