package com.warungka.app.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.warungka.app.R;
import com.warungka.app.databinding.ItemProductHomeBinding;
import com.warungka.app.model.Product;
import com.warungka.app.utils.CurrencyFormatter;
import com.warungka.app.utils.LiquidGlassAnimator;

import java.util.ArrayList;
import java.util.List;

public class ProductAdapter extends RecyclerView.Adapter<ProductAdapter.ProductViewHolder> {

    public interface OnProductClickListener {
        void onProductClick(Product product);
    }

    public interface OnAddToCartClickListener {
        void onAddToCartClick(Product product);
    }

    private final List<Product> productList = new ArrayList<>();
    private final OnProductClickListener listener;
    private final OnAddToCartClickListener addToCartListener;

    public ProductAdapter(OnProductClickListener listener) {
        this(listener, null);
    }

    public ProductAdapter(OnProductClickListener listener, OnAddToCartClickListener addToCartListener) {
        this.listener = listener;
        this.addToCartListener = addToCartListener;
    }

    public void setProducts(List<Product> products) {
        this.productList.clear();
        if (products != null) {
            this.productList.addAll(products);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ProductViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemProductHomeBinding binding = ItemProductHomeBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false
        );
        return new ProductViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ProductViewHolder holder, int position) {
        holder.bind(productList.get(position));
    }

    @Override
    public int getItemCount() {
        return productList.size();
    }

    class ProductViewHolder extends RecyclerView.ViewHolder {
        private final ItemProductHomeBinding binding;

        public ProductViewHolder(@NonNull ItemProductHomeBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        public void bind(Product product) {
            binding.tvProductName.setText(product.getName());
            binding.tvCategory.setText(product.getCategory());
            binding.tvProductPrice.setText(CurrencyFormatter.formatRupiah(product.getPrice()));

            Context context = binding.getRoot().getContext();
            int cornerPx = (int) (12f * context.getResources().getDisplayMetrics().density);
            String imagePath = "file:///android_asset/images/" + product.getImageUrl();

            Glide.with(context)
                    .load(imagePath)
                    .transform(new RoundedCorners(cornerPx))
                    .error(R.drawable.ic_logo_warungka)
                    .into(binding.imgProduct);

            LiquidGlassAnimator.attachLiquidPressEffect(binding.cardProductHome);
            LiquidGlassAnimator.attachLiquidPressEffect(binding.btnQuickAdd);

            binding.getRoot().setOnClickListener(v -> {
                if (listener != null) {
                    listener.onProductClick(product);
                }
            });

            binding.btnQuickAdd.setOnClickListener(v -> {
                if (addToCartListener != null) {
                    addToCartListener.onAddToCartClick(product);
                } else if (listener != null) {
                    listener.onProductClick(product);
                }
            });
        }
    }
}
