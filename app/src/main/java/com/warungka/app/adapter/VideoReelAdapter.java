package com.warungka.app.adapter;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.widget.ImageViewCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.warungka.app.R;
import com.warungka.app.databinding.ItemVideoReelBinding;
import com.warungka.app.model.VideoReel;
import com.warungka.app.utils.CurrencyFormatter;
import com.warungka.app.utils.LiquidGlassAnimator;

import java.util.ArrayList;
import java.util.List;

public class VideoReelAdapter extends RecyclerView.Adapter<VideoReelAdapter.ReelViewHolder> {

    public interface OnReelActionListener {
        void onBuyTaggedProduct(VideoReel.TaggedProduct product);
        void onLikeToggle(VideoReel reel, Runnable rollback);
        void onCommentClick(VideoReel reel);
        void onShareClick(VideoReel reel);
        void onFollowClick(VideoReel reel, Runnable rollback);
    }

    private final List<VideoReel> reels = new ArrayList<>();
    private final OnReelActionListener listener;

    public VideoReelAdapter(OnReelActionListener listener) {
        this.listener = listener;
    }

    public void setReels(List<VideoReel> list) {
        reels.clear();
        if (list != null) reels.addAll(list);
        notifyDataSetChanged();
    }

    public VideoReel getItem(int position) {
        if (position < 0 || position >= reels.size()) return null;
        return reels.get(position);
    }

    @NonNull
    @Override
    public ReelViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemVideoReelBinding binding = ItemVideoReelBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new ReelViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull ReelViewHolder holder, int position) {
        holder.bind(reels.get(position));
    }

    @Override
    public int getItemCount() {
        return reels.size();
    }

    public class ReelViewHolder extends RecyclerView.ViewHolder {
        public final ItemVideoReelBinding binding;

        ReelViewHolder(@NonNull ItemVideoReelBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(VideoReel reel) {
            Context context = binding.getRoot().getContext();
            binding.tvCreatorName.setText(reel.getCreatorName());
            binding.tvVideoCaption.setText(reel.getCaption());
            binding.tvLikeCount.setText(String.valueOf(reel.getLikeCount()));
            binding.tvCommentCount.setText(String.valueOf(reel.getCommentCount()));

            Glide.with(context)
                    .load(reel.getCreatorAvatarUrl())
                    .circleCrop()
                    .placeholder(R.drawable.ic_logo_warungka)
                    .error(R.drawable.ic_logo_warungka)
                    .into(binding.imgCreatorAvatar);

            applyLikeVisual(reel.isLiked());
            applyFollowVisual(reel.isFollowing());

            binding.btnFollowCreator.setOnClickListener(v -> {
                final boolean prevFollowing = reel.isFollowing();
                final boolean nextFollowing = !prevFollowing;
                reel.setFollowing(nextFollowing);
                applyFollowVisual(nextFollowing);
                if (listener != null) {
                    listener.onFollowClick(reel, () -> {
                        reel.setFollowing(prevFollowing);
                        applyFollowVisual(prevFollowing);
                    });
                }
            });

            if (!TextUtils.isEmpty(reel.getDistanceText())) {
                binding.pillVideoLocation.setVisibility(View.VISIBLE);
                binding.tvVideoLocation.setText(reel.getDistanceText());
            } else {
                binding.pillVideoLocation.setVisibility(View.GONE);
            }

            if (reel.getTaggedProduct() != null) {
                VideoReel.TaggedProduct prod = reel.getTaggedProduct();
                binding.cardTaggedProduct.setVisibility(View.VISIBLE);
                binding.tvTaggedProductName.setText(prod.getProductName());
                binding.tvTaggedProductPrice.setText(CurrencyFormatter.formatRupiah(prod.getProductPrice()));
                Glide.with(context)
                        .load(prod.getProductImageUrl())
                        .error(R.drawable.ic_logo_warungka)
                        .into(binding.imgTaggedProduct);
                LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBuyTaggedProduct);
                binding.btnBuyTaggedProduct.setOnClickListener(v -> {
                    if (listener != null) listener.onBuyTaggedProduct(prod);
                });
            } else {
                binding.cardTaggedProduct.setVisibility(View.GONE);
            }

            binding.btnLikeVideo.setOnClickListener(v -> {
                final boolean prevLiked = reel.isLiked();
                final int prevCount = reel.getLikeCount();
                final boolean nextLiked = !prevLiked;
                final int nextCount = Math.max(0, prevCount + (nextLiked ? 1 : -1));

                reel.setLiked(nextLiked);
                reel.setLikeCount(nextCount);
                binding.tvLikeCount.setText(String.valueOf(nextCount));
                applyLikeVisual(nextLiked);
                binding.btnLikeVideo.animate().scaleX(1.22f).scaleY(1.22f).setDuration(110L)
                        .withEndAction(() -> binding.btnLikeVideo.animate().scaleX(1f).scaleY(1f).setDuration(110L).start())
                        .start();

                if (listener != null) {
                    listener.onLikeToggle(reel, () -> {
                        reel.setLiked(prevLiked);
                        reel.setLikeCount(prevCount);
                        binding.tvLikeCount.setText(String.valueOf(prevCount));
                        applyLikeVisual(prevLiked);
                    });
                }
            });

            binding.btnCommentVideo.setOnClickListener(v -> {
                if (listener != null) listener.onCommentClick(reel);
            });

            binding.btnShareVideo.setOnClickListener(v -> {
                if (listener != null) listener.onShareClick(reel);
            });
        }

        private void applyLikeVisual(boolean liked) {
            int color = liked ? Color.parseColor("#FF2D55") : Color.WHITE;
            ImageViewCompat.setImageTintList(binding.btnLikeVideo, ColorStateList.valueOf(color));
        }

        private void applyFollowVisual(boolean following) {
            binding.btnFollowCreator.setImageResource(following ? R.drawable.ic_check : R.drawable.ic_add_plus);
            binding.btnFollowCreator.setVisibility(View.VISIBLE);
        }
    }
}
