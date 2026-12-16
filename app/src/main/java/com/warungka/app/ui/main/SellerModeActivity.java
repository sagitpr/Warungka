package com.warungka.app.ui.main;

import android.content.Intent;
import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.warungka.app.R;
import com.warungka.app.data.network.TikTokApiService;
import com.warungka.app.databinding.ActivitySellerModeBinding;
import com.warungka.app.databinding.ItemOrderCardBinding;
import com.warungka.app.model.Order;
import com.warungka.app.model.Product;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.utils.CurrencyFormatter;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.SessionManager;
import com.warungka.app.utils.TikTokAuthManager;

import java.util.ArrayList;
import java.util.List;

public class SellerModeActivity extends AppCompatActivity {

    private ActivitySellerModeBinding binding;
    private WarungKaRepository repository;
    private TikTokAuthManager tikTokAuthManager;
    private SessionManager sessionManager;
    private SellerOrderAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySellerModeBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repository = WarungKaRepository.getInstance(this);
        tikTokAuthManager = new TikTokAuthManager(this);
        sessionManager = new SessionManager(this);

        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackSeller);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnRegisterSellerStore);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnConnectTikTok);

        binding.btnBackSeller.setOnClickListener(v -> finish());
        binding.btnRegisterSellerStore.setOnClickListener(v -> showAddProductDialog());
        binding.btnConnectTikTok.setOnClickListener(v -> onConnectOrImportTikTok());

        adapter = new SellerOrderAdapter();
        binding.rvSellerOrders.setLayoutManager(new LinearLayoutManager(this));
        binding.rvSellerOrders.setAdapter(adapter);

        refreshTikTokStatus();
        refreshDashboard();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshTikTokStatus();
    }

    private void refreshTikTokStatus() {
        if (tikTokAuthManager.isConnected()) {
            String ttName = sessionManager.getTikTokDisplayName();
            String ttAvatar = sessionManager.getTikTokAvatarUrl();
            binding.tvTikTokStatusTitle.setText("Terhubung: " + (ttName.isEmpty() ? "Akun TikTok" : ttName));
            binding.tvTikTokStatusSub.setText("Centang video di galeri TikTok, tautkan produk, lalu tayangkan");
            binding.btnConnectTikTok.setText("Hubungkan Akun TikTok & Impor Reels");
            if (!ttAvatar.isEmpty()) {
                Glide.with(this).load(ttAvatar).circleCrop().error(R.drawable.ic_video_play).into(binding.imgTikTokAvatar);
            }
        } else {
            binding.tvTikTokStatusTitle.setText("Akun TikTok belum terhubung");
            binding.tvTikTokStatusSub.setText("Hubungkan untuk menayangkan video kerajinan Anda di tab Video");
            binding.btnConnectTikTok.setText("Hubungkan Akun TikTok & Impor Reels");
        }
    }

    private void onConnectOrImportTikTok() {
        if (!tikTokAuthManager.isConnected()) {
            tikTokAuthManager.authorize(this);
            return;
        }
        startActivity(new Intent(this, TikTokImportActivity.class));
    }

    private void refreshDashboard() {
        List<Order> pending = repository.getOrdersByStatus("DIKEMAS");
        int prodCount = repository.getAllProducts().size();

        binding.tvSellerPendingOrders.setText(String.valueOf(pending.size()));
        binding.tvSellerProductCount.setText(String.valueOf(prodCount));

        if (pending.isEmpty()) {
            binding.rvSellerOrders.setVisibility(View.GONE);
            binding.tvSellerNoOrders.setVisibility(View.VISIBLE);
        } else {
            binding.tvSellerNoOrders.setVisibility(View.GONE);
            binding.rvSellerOrders.setVisibility(View.VISIBLE);
            adapter.setItems(pending);
        }
    }

    private void showAddProductDialog() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad / 2, pad, 0);

        EditText etName = new EditText(this);
        etName.setHint("Nama Produk Kriya");
        EditText etCat = new EditText(this);
        etCat.setHint("Kategori (mis: Anyaman / Meja)");
        EditText etPrice = new EditText(this);
        etPrice.setHint("Harga (Rp)");
        etPrice.setInputType(InputType.TYPE_CLASS_NUMBER);

        layout.addView(etName);
        layout.addView(etCat);
        layout.addView(etPrice);

        new AlertDialog.Builder(this)
                .setTitle("Tambah Produk Baru")
                .setView(layout)
                .setPositiveButton("Simpan ke Katalog", (d, w) -> {
                    String name = etName.getText().toString().trim();
                    String cat = etCat.getText().toString().trim();
                    String priceStr = etPrice.getText().toString().trim();
                    if (name.isEmpty() || priceStr.isEmpty()) return;
                    double price = Double.parseDouble(priceStr);
                    repository.addSellerProduct(name, cat.isEmpty() ? "Kriya" : cat, price, "Karya asli pengrajin WarungKa.");
                    refreshDashboard();
                    Toast.makeText(this, name + " ditambahkan ke katalog!", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private class SellerOrderAdapter extends RecyclerView.Adapter<SellerOrderAdapter.OrderVH> {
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
                String summary = !order.getItems().isEmpty() && order.getItems().get(0).getProduct() != null
                        ? order.getItems().get(0).getProduct().getName() : "Pesanan Kriya";
                b.tvOrderStoreName.setText(order.getOrderNumber());
                b.tvOrderStatusBadge.setText("SIAP PROSES");
                b.tvOrderNumber.setText("Metode: " + order.getPaymentMethod());
                b.tvOrderItemsSummary.setText(summary);
                b.tvOrderTotal.setText(CurrencyFormatter.formatRupiah(order.getGrandTotal()));
                b.btnOrderAction.setText("Kirim Pesanan");
                b.btnOrderAction.setOnClickListener(v -> {
                    repository.updateOrderStatus(order.getOrderId(), "DIKIRIM");
                    Toast.makeText(SellerModeActivity.this, "Status diperbarui: Dikirim / Siap Diambil", Toast.LENGTH_SHORT).show();
                    refreshDashboard();
                });
            }
        }
    }
}
