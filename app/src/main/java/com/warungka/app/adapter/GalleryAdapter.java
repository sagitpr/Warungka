package com.warungka.app.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.warungka.app.databinding.ItemGalleryHomeBinding;
import com.warungka.app.utils.LiquidGlassAnimator;

import java.util.List;

public class GalleryAdapter extends RecyclerView.Adapter<GalleryAdapter.GalleryViewHolder> {

    public static class GalleryItem {
        public final String name;
        public final String subtitle;
        public final String meta;

        public GalleryItem(String name, String subtitle, String meta) {
            this.name = name;
            this.subtitle = subtitle;
            this.meta = meta;
        }
    }

    public interface OnGalleryClickListener {
        void onGalleryClick(GalleryItem item);
    }

    private final List<GalleryItem> items;
    private final OnGalleryClickListener listener;

    public GalleryAdapter(List<GalleryItem> items, OnGalleryClickListener listener) {
        this.items = items;
        this.listener = listener;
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
            binding.tvGalleryName.setText(item.name);
            binding.tvGallerySubtitle.setText(item.subtitle);
            binding.tvGalleryMeta.setText(item.meta);

            LiquidGlassAnimator.attachLiquidPressEffect(binding.cardGalleryHome);
            binding.getRoot().setOnClickListener(v -> {
                if (listener != null) {
                    listener.onGalleryClick(item);
                }
            });
        }
    }
}
