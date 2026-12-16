package com.warungka.app.ui.components;

import android.content.Context;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.bumptech.glide.load.resource.drawable.DrawableTransitionOptions;
import com.warungka.app.R;
import com.warungka.app.databinding.ItemOnboardingSlideBinding;

import java.util.List;

public class OnboardingAdapter extends RecyclerView.Adapter<OnboardingAdapter.SlideViewHolder> {

    private final List<OnboardingSlide> slides;

    public OnboardingAdapter(List<OnboardingSlide> slides) {
        this.slides = slides;
    }

    @NonNull
    @Override
    public SlideViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemOnboardingSlideBinding binding = ItemOnboardingSlideBinding.inflate(
                LayoutInflater.from(parent.getContext()),
                parent,
                false
        );
        return new SlideViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull SlideViewHolder holder, int position) {
        holder.bind(slides.get(position));
    }

    @Override
    public int getItemCount() {
        return slides.size();
    }

    static class SlideViewHolder extends RecyclerView.ViewHolder {
        private final ItemOnboardingSlideBinding binding;

        SlideViewHolder(@NonNull ItemOnboardingSlideBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(OnboardingSlide slide) {
            Context context = binding.getRoot().getContext();
            String title = slide.getTitle();

            int kaIndex = title.indexOf("WarungKa");
            if (kaIndex >= 0) {
                SpannableString spannable = new SpannableString(title);
                int emerald = ContextCompat.getColor(context, R.color.emerald_primary);
                spannable.setSpan(
                        new ForegroundColorSpan(emerald),
                        kaIndex + 6,
                        kaIndex + 8,
                        Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                );
                binding.tvSlideTitle.setText(spannable);
            } else {
                binding.tvSlideTitle.setText(title);
            }

            binding.tvSlideDescription.setText(slide.getDescription());

            int resId = context.getResources().getIdentifier(
                    slide.getDrawableName(),
                    "drawable",
                    context.getPackageName()
            );

            int cornerRadiusPx = (int) (24f * context.getResources().getDisplayMetrics().density);
            Object imageSource = resId != 0 ? resId : slide.getAssetFallbackPath();
            Glide.with(context)
                    .load(imageSource)
                    .transform(new RoundedCorners(cornerRadiusPx))
                    .transition(DrawableTransitionOptions.withCrossFade(220))
                    .error(R.drawable.ic_logo_warungka)
                    .into(binding.imgSlideBanner);
        }
    }
}
