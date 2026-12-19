package com.warungka.app.adapter;

import android.content.Context;
import android.content.res.ColorStateList;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.warungka.app.R;
import com.warungka.app.databinding.ItemGalleryHomeBinding;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.StorageUrlHelper;

import java.util.ArrayList;
import java.util.List;

public class GalleryAdapter extends RecyclerView.Adapter<GalleryAdapter.GalleryViewHolder> {

    public static class GalleryItem {
        public final String storeId;
        public final String name;
        public final String subtitle;
        public final String meta;
        public final String avatarUrl;

        public GalleryItem(String storeId, String name, String subtitle, String meta, String avatarUrl) {
            this.storeId = storeId;
            this.name = name;
            this.subtitle = subtitle;
            this.meta = meta;
            this.avatarUrl = avatarUrl;
        }
    }

    public interface OnGalleryClickListener {
        void onGalleryClick(GalleryItem item);
    }

    private final List<GalleryItem> items = new ArrayList<>();
    private final OnGalleryClickListener listener;

    public GalleryAdapter(List<GalleryItem> items, OnGalleryClickListener listener) {
        if (items != null) this.items.addAll(items);
        this.listener = listener;
    }

    public void setItems(List<GalleryItem> newItems) {
        this.items.clear();
        if (newItems != null) this.items.addAll(newItems);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public GalleryViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemGalleryHomeBinding binding = ItemGalleryHomeBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false
        );
        return new GalleryViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull GalleryViewHolder holder, int position) {
        holder.bind(items.get(position));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    class GalleryViewHolder extends RecyclerView.ViewHolder {
        private final ItemGalleryHomeBinding binding;

        GalleryViewHolder(@NonNull ItemGalleryHomeBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(GalleryItem item) {
            Context context = binding.getRoot().getContext();
            binding.tvGalleryName.setText(item.name);
            binding.tvGallerySubtitle.setText(item.subtitle);
            binding.tvGalleryMeta.setText(item.meta);

            String resolvedAvatar = StorageUrlHelper.resolveShopAsset(item.avatarUrl);
            binding.imgGalleryLogo.clearColorFilter();
            ImageViewCompat.setImageTintList(binding.imgGalleryLogo, null);
            if (!TextUtils.isEmpty(resolvedAvatar)) {
                binding.imgGalleryLogo.setPadding(0, 0, 0, 0);
                Glide.with(context)
                        .load(resolvedAvatar)
                        .circleCrop()
                        .error(R.drawable.ic_store)
                        .into(binding.imgGalleryLogo);
            } else {
                int pad = (int) (10f * context.getResources().getDisplayMetrics().density);
                binding.imgGalleryLogo.setPadding(pad, pad, pad, pad);
                binding.imgGalleryLogo.setImageResource(R.drawable.ic_store);
                ImageViewCompat.setImageTintList(
                        binding.imgGalleryLogo,
                        ColorStateList.valueOf(ContextCompat.getColor(context, R.color.emerald_primary)));
            }

            LiquidGlassAnimator.attachLiquidPressEffect(binding.cardGalleryHome);
            binding.getRoot().setOnClickListener(v -> {
                if (listener != null) {
                    listener.onGalleryClick(item);
                }
            });
        }
    }
}
