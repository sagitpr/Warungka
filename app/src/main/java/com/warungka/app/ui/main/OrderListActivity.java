package com.warungka.app.ui.main;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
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
import com.warungka.app.databinding.ActivityOrderListBinding;
import com.warungka.app.databinding.ItemOrderCardBinding;
import com.warungka.app.model.Order;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.utils.CurrencyFormatter;
import com.warungka.app.utils.LiquidGlassAnimator;

import java.util.ArrayList;
import java.util.List;

public class OrderListActivity extends AppCompatActivity {

    public static final String EXTRA_STATUS_INDEX = "extra_status_index";

    private ActivityOrderListBinding binding;
    private WarungKaRepository repository;
    private OrderAdapter adapter;

    private final String[] tabLabels = {"Belum Bayar", "Dikemas", "Dikirim / Diambil", "Beri Penilaian", "Pengembalian"};
    private final String[] tabStatuses = {"BELUM_BAYAR", "DIKEMAS", "DIKIRIM", "PENILAIAN", "PENGEMBALIAN"};
    private int selectedTab = 1; // Default: Dikemas

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityOrderListBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repository = WarungKaRepository.getInstance(this);
        selectedTab = getIntent().getIntExtra(EXTRA_STATUS_INDEX, 1);

        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackOrders);
        binding.btnBackOrders.setOnClickListener(v -> finish());

        adapter = new OrderAdapter();
        binding.rvOrders.setLayoutManager(new LinearLayoutManager(this));
        binding.rvOrders.setAdapter(adapter);

        setupTabs();
        loadOrders();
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

    private void showRatingDialog(Order order) {
        RatingBar ratingBar = new RatingBar(this);
        ratingBar.setNumStars(5);
        ratingBar.setStepSize(1f);
        ratingBar.setRating(5f);

        new AlertDialog.Builder(this)
                .setTitle("Nilai Karya Kriya")
                .setMessage("Beri rating untuk pesanan " + order.getOrderNumber() + " dan dapatkan +50 Koin Kriya!")
                .setView(ratingBar)
                .setPositiveButton("Kirim Ulasan", (d, w) -> {
                    repository.submitOrderReview(order.getOrderId());
                    Toast.makeText(this, "Terima kasih! +50 Koin Kriya ditambahkan", Toast.LENGTH_SHORT).show();
                    loadOrders();
                })
                .setNegativeButton("Batal", null)
                .show();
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
                String storeName = !order.getItems().isEmpty() && order.getItems().get(0).getProduct() != null
                        ? order.getItems().get(0).getProduct().getCategory() : "Galeri Kriya";
                String summary = !order.getItems().isEmpty() && order.getItems().get(0).getProduct() != null
                        ? order.getItems().get(0).getProduct().getName() : "Produk Kriya";

                b.tvOrderStoreName.setText(storeName);
                b.tvOrderStatusBadge.setText(order.getStatus());
                b.tvOrderNumber.setText(order.getOrderNumber());
                b.tvOrderItemsSummary.setText(summary);
                b.tvOrderTotal.setText(CurrencyFormatter.formatRupiah(order.getGrandTotal()));

                switch (order.getStatus()) {
                    case "DIKIRIM":
                        b.btnOrderAction.setText("Pesanan Diterima");
                        b.btnOrderAction.setOnClickListener(v -> {
                            repository.updateOrderStatus(order.getOrderId(), "PENILAIAN");
                            Toast.makeText(OrderListActivity.this, "Pesanan diterima!", Toast.LENGTH_SHORT).show();
                            loadOrders();
                        });
                        break;
                    case "PENILAIAN":
                        b.btnOrderAction.setText("Nilai Produk");
                        b.btnOrderAction.setOnClickListener(v -> showRatingDialog(order));
                        break;
                    default:
                        b.btnOrderAction.setText("Chat Penjual");
                        b.btnOrderAction.setOnClickListener(v -> {
                            Intent intent = new Intent(OrderListActivity.this, ChatRoomActivity.class);
                            intent.putExtra(ChatRoomActivity.EXTRA_STORE_NAME, storeName);
                            startActivity(intent);
                        });
                        break;
                }
            }
        }
    }
}
