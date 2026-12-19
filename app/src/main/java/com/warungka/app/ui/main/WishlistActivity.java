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
import com.warungka.app.databinding.ActivityWishlistBinding;
import com.warungka.app.databinding.ItemProductGridBinding;
import com.warungka.app.model.Product;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.ui.product.ProductDetailActivity;
import com.warungka.app.utils.CurrencyFormatter;
import com.warungka.app.utils.ImagePathUtils;
import com.warungka.app.utils.LiquidGlassAnimator;

import java.util.ArrayList;
import java.util.List;

public class WishlistActivity extends AppCompatActivity {

    private ActivityWishlistBinding binding;
    private WarungKaRepository repository;
    private GridAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityWishlistBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repository = WarungKaRepository.getInstance(this);

        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackWishlist);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnExploreKriya);

        binding.btnBackWishlist.setOnClickListener(v -> finish());
        binding.btnExploreKriya.setOnClickListener(v -> {
            startActivity(new Intent(this, SearchActivity.class));
            finish();
        });

        adapter = new GridAdapter();
        binding.rvWishlist.setLayoutManager(new GridLayoutManager(this, 2));
        binding.rvWishlist.setAdapter(adapter);
    }

    @Override
    protected void onResume() {
        super.onResume();
        List<Product> list = repository.getWishlistProducts();
        if (list.isEmpty()) {
            binding.rvWishlist.setVisibility(View.GONE);
            binding.layoutEmptyWishlist.setVisibility(View.VISIBLE);
        } else {
            binding.layoutEmptyWishlist.setVisibility(View.GONE);
            binding.rvWishlist.setVisibility(View.VISIBLE);
            adapter.setItems(list);
        }
    }

    private class GridAdapter extends RecyclerView.Adapter<GridAdapter.GridVH> {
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
                Glide.with(WishlistActivity.this)
                        .load(ImagePathUtils.resolve(product.getImageUrl()))
                        .transform(new RoundedCorners(cornerPx))
                        .error(R.drawable.ic_logo_warungka)
                        .into(b.imgProduct);

                b.getRoot().setOnClickListener(v -> {
                    Intent intent = new Intent(WishlistActivity.this, ProductDetailActivity.class);
                    intent.putExtra(ProductDetailActivity.EXTRA_PRODUCT_ID, product.getId());
                    startActivity(intent);
                });

                b.btnQuickAdd.setOnClickListener(v -> {
                    repository.addToCart(product, 1, "");
                    Toast.makeText(WishlistActivity.this, "Ditambahkan ke keranjang", Toast.LENGTH_SHORT).show();
                });
            }
        }
    }
}
