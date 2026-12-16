package com.warungka.app.adapter;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;

import com.warungka.app.R;
import com.warungka.app.databinding.ItemVoucherTicketBinding;
import com.warungka.app.utils.LiquidGlassAnimator;

import java.util.ArrayList;
import java.util.List;

public class VoucherAdapter extends RecyclerView.Adapter<VoucherAdapter.VoucherViewHolder> {

    public static class VoucherItem {
        public final String id;
        public final String category;
        public final String stubLabel;
        public final int stubColor;
        public final int iconRes;
        public final String title;
        public final String subtitle;
        public final int quotaProgress;
        public final String quotaLabel;
        public final String expiry;
        public boolean claimed;

        public VoucherItem(String id, String category, String stubLabel, int stubColor, int iconRes,
                           String title, String subtitle, int quotaProgress, String quotaLabel, String expiry) {
            this.id = id;
            this.category = category;
            this.stubLabel = stubLabel;
            this.stubColor = stubColor;
            this.iconRes = iconRes;
            this.title = title;
            this.subtitle = subtitle;
            this.quotaProgress = quotaProgress;
            this.quotaLabel = quotaLabel;
            this.expiry = expiry;
        }
    }

    public interface OnVoucherActionListener {
        void onVoucherAction(VoucherItem item);
    }

    private final List<VoucherItem> items = new ArrayList<>();
    private final OnVoucherActionListener listener;

    public VoucherAdapter(OnVoucherActionListener listener) {
        this.listener = listener;
    }

    public void setVouchers(List<VoucherItem> list) {
        items.clear();
        if (list != null) items.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VoucherViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemVoucherTicketBinding binding = ItemVoucherTicketBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new VoucherViewHolder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull VoucherViewHolder holder, int position) {
        holder.bind(items.get(position));
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    class VoucherViewHolder extends RecyclerView.ViewHolder {
        private final ItemVoucherTicketBinding binding;

        VoucherViewHolder(@NonNull ItemVoucherTicketBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(VoucherItem item) {
            binding.layoutTicketStub.setBackgroundColor(item.stubColor);
            binding.imgStubCategory.setImageResource(item.iconRes);
            binding.tvStubLabel.setText(item.stubLabel);
            binding.tvVoucherTitle.setText(item.title);
            binding.tvVoucherSubtitle.setText(item.subtitle);
            binding.progressQuota.setProgress(item.quotaProgress);
            binding.tvQuotaLabel.setText(item.quotaLabel);
            binding.tvVoucherExpiry.setText(item.expiry);

            updateButtonState(item.claimed);
            LiquidGlassAnimator.attachLiquidPressEffect(binding.btnClaimVoucher);

            binding.btnClaimVoucher.setOnClickListener(v -> {
                if (!item.claimed) {
                    item.claimed = true;
                    updateButtonState(true);
                }
                if (listener != null) {
                    listener.onVoucherAction(item);
                }
            });
        }

        private void updateButtonState(boolean claimed) {
            if (claimed) {
                binding.btnClaimVoucher.setText("Pakai");
                binding.btnClaimVoucher.setBackgroundResource(R.drawable.bg_voucher_outline_btn);
                binding.btnClaimVoucher.setTextColor(
                        ContextCompat.getColor(binding.getRoot().getContext(), R.color.emerald_primary));
            } else {
                binding.btnClaimVoucher.setText("Klaim");
                binding.btnClaimVoucher.setBackgroundResource(R.drawable.bg_liquid_button);
                binding.btnClaimVoucher.setTextColor(Color.WHITE);
            }
        }
    }
}
