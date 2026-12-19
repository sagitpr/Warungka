package com.warungka.app.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.warungka.app.R;
import com.warungka.app.databinding.ItemCartBinding;
import com.warungka.app.model.CartItem;
import com.warungka.app.utils.CurrencyFormatter;
import com.warungka.app.utils.ImagePathUtils;

import java.util.ArrayList;
import java.util.List;

public class CartAdapter extends RecyclerView.Adapter<CartAdapter.CartViewHolder> {

    public interface OnQuantityChangeListener {
        void onQuantityChanged(CartItem item, int newQty);
    }

    public interface OnSelectionChangeListener {
        void onSelectionChanged(CartItem item, boolean selected);
    }

    private final List<CartItem> cartItems = new ArrayList<>();
    private final OnQuantityChangeListener qtyListener;
    private final OnSelectionChangeListener selectionListener;

    public CartAdapter() {
        this(null, null);
    }

    public CartAdapter(OnQuantityChangeListener qtyListener) {
        this(qtyListener, null);
    }

    public CartAdapter(OnQuantityChangeListener qtyListener, OnSelectionChangeListener selectionListener) {
        this.qtyListener = qtyListener;
        this.selectionListener = selectionListener;
    }

    public void setCartItems(List<CartItem> items) {
        this.cartItems.clear();
        if (items != null) {
            this.cartItems.addAll(items);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public CartViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemCartBinding binding = ItemCartBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false
        );
        return new CartViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull CartViewHolder holder, int position) {
        holder.bind(cartItems.get(position));
    }

    @Override
    public int getItemCount() {
        return cartItems.size();
    }

    class CartViewHolder extends RecyclerView.ViewHolder {
        private final ItemCartBinding binding;

        public CartViewHolder(@NonNull ItemCartBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        public void bind(CartItem item) {
            String prodName = item.getProduct() != null ? item.getProduct().getName() : "-";
            String storeName = item.getStoreName() != null && !item.getStoreName().isEmpty()
                    ? item.getStoreName() : "Galeri Kriya";
            binding.tvCartStoreName.setText(storeName + " ›");
            binding.tvCartItemName.setText(prodName);
            binding.tvCartItemPrice.setText(CurrencyFormatter.formatRupiah(item.getSubtotal()));
            binding.tvCartItemQuantity.setText(String.valueOf(item.getQuantity()));

            binding.cbSelectCartItem.setOnCheckedChangeListener(null);
            binding.cbSelectCartItem.setChecked(item.isSelected());
            binding.cbSelectCartItem.setOnCheckedChangeListener((b, checked) -> {
                item.setSelected(checked);
                if (selectionListener != null) selectionListener.onSelectionChanged(item, checked);
            });

            if (item.getProduct() != null) {
                Glide.with(binding.getRoot().getContext())
                        .load(ImagePathUtils.resolve(item.getProduct().getImageUrl()))
                        .error(R.drawable.ic_logo_warungka)
                        .into(binding.imgCartItem);
            }

            String note = item.getCustomNotes() != null ? item.getCustomNotes().trim() : "";
            int stock = item.getProduct() != null ? item.getProduct().getStock() : 0;
            String meta = note.isEmpty() ? ("Sisa stok: " + stock) : ("Varian: " + note + " • Stok: " + stock);
            binding.tvCartItemCustomNote.setText(meta);
            binding.tvCartItemCustomNote.setVisibility(View.VISIBLE);

            binding.btnQtyMinus.setOnClickListener(v -> {
                if (qtyListener != null) qtyListener.onQuantityChanged(item, item.getQuantity() - 1);
            });
            binding.btnQtyPlus.setOnClickListener(v -> {
                if (qtyListener != null) qtyListener.onQuantityChanged(item, item.getQuantity() + 1);
            });
            binding.btnDeleteCartItem.setOnClickListener(v -> {
                if (qtyListener != null) qtyListener.onQuantityChanged(item, 0);
            });
        }
    }
}
