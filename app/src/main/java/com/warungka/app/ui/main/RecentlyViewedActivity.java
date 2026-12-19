package com.warungka.app.ui.main;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.warungka.app.R;
import com.warungka.app.databinding.ActivityRecentlyViewedBinding;
import com.warungka.app.databinding.ItemProductGridBinding;
import com.warungka.app.model.Product;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.ui.product.ProductDetailActivity;
import com.warungka.app.utils.CurrencyFormatter;
import com.warungka.app.utils.ImagePathUtils;

import java.util.ArrayList;
import java.util.List;

public class RecentlyViewedActivity extends AppCompatActivity {

    private ActivityRecentlyViewedBinding binding;
    private WarungKaRepository repository;
    private RecentAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityRecentlyViewedBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repository = WarungKaRepository.getInstance(this);
        binding.btnBackRecent.setOnClickListener(v -> finish());

        binding.btnClearRecent.setOnClickListener(v -> {
            repository.clearRecentlyViewed();
            refreshList();
            Toast.makeText(this, "Riwayat dihapus", Toast.LENGTH_SHORT).show();
        });

        adapter = new RecentAdapter();
        binding.rvRecent.setLayoutManager(new GridLayoutManager(this, 2));
        binding.rvRecent.setAdapter(adapter);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshList();
    }

    private void refreshList() {
        List<Product> raw = repository.getRecentlyViewedProducts();
        List<Product> deduped = new ArrayList<>();
        java.util.Set<String> seenIds = new java.util.HashSet<>();
        for (Product p : raw) {
            if (p != null && p.getId() != null && seenIds.add(p.getId())) {
                deduped.add(p);
            }
        }
        if (deduped.isEmpty()) {
            binding.rvRecent.setVisibility(View.GONE);
            binding.tvEmptyRecent.setVisibility(View.VISIBLE);
        } else {
            binding.tvEmptyRecent.setVisibility(View.GONE);
            binding.rvRecent.setVisibility(View.VISIBLE);
            adapter.setItems(deduped);
        }
    }

    private class RecentAdapter extends RecyclerView.Adapter<RecentAdapter.GridVH> {
        private final List<Product> items = new ArrayList<>();

        void setItems(List<Product> list) {
            items.clear();
            if (list != null) items.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public GridVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new GridVH(ItemProductGridBinding.inflate(
                    LayoutInflater.from(parent.getContext()), parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull GridVH holder, int position) {
            holder.bind(items.get(position));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class GridVH extends RecyclerView.ViewHolder {
            private final ItemProductGridBinding b;

            GridVH(ItemProductGridBinding b) {
                super(b.getRoot());
                this.b = b;
            }

            void bind(Product product) {
                b.tvProductName.setText(product.getName());
                b.tvCategory.setText(product.getCategory());
                b.tvProductPrice.setText(CurrencyFormatter.formatRupiah(product.getPrice()));
                int cornerPx = (int) (12f * getResources().getDisplayMetrics().density);
                Glide.with(RecentlyViewedActivity.this)
                        .load(ImagePathUtils.resolve(product.getImageUrl()))
                        .transform(new RoundedCorners(cornerPx))
                        .error(R.drawable.ic_logo_warungka)
                        .into(b.imgProduct);

                b.getRoot().setOnClickListener(v -> {
                    Intent intent = new Intent(RecentlyViewedActivity.this, ProductDetailActivity.class);
                    intent.putExtra(ProductDetailActivity.EXTRA_PRODUCT_ID, product.getId());
                    startActivity(intent);
                });

                b.btnQuickAdd.setOnClickListener(v -> {
                    repository.addToCart(product, 1, "");
                    Toast.makeText(RecentlyViewedActivity.this, "Ditambahkan ke keranjang", Toast.LENGTH_SHORT).show();
                });
            }
        }
    }
}
