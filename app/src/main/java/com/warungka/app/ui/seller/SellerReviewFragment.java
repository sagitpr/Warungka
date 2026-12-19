package com.warungka.app.ui.seller;

import android.graphics.Color;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.warungka.app.R;
import com.warungka.app.databinding.FragmentSellerReviewBinding;
import com.warungka.app.model.ProductReview;
import com.warungka.app.repository.WarungKaRepository;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Seller Reviews Tab ("Ulasan"):
 * - Summary rating (average stars, total reviews, unreplied count)
 * - Rating filters: Semua, 5★, 4★, ≤3★, Belum Dibalas
 * - Review cards linked to product & order with persistent Seller Reply dialog
 */
public class SellerReviewFragment extends Fragment {

    private static final String ARG_SHOP_ID = "arg_shop_id";

    private FragmentSellerReviewBinding binding;
    private WarungKaRepository repository;
    private String shopId;
    private int selectedFilter = 0; // 0: Semua, 1: 5★, 2: 4★, 3: ≤3★, 4: Belum Dibalas
    private final String[] filterLabels = {"Semua", "5★", "4★", "≤3★", "Belum Dibalas"};

    public static SellerReviewFragment newInstance(String shopId) {
        SellerReviewFragment fragment = new SellerReviewFragment();
        Bundle args = new Bundle();
        args.putString(ARG_SHOP_ID, shopId);
        fragment.setArguments(args);
        return fragment;
    }

    public void setShopId(String shopId) {
        this.shopId = shopId;
        if (binding != null && isAdded()) {
            refreshReviews();
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentSellerReviewBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        repository = WarungKaRepository.getInstance(requireContext());
        if (getArguments() != null && shopId == null) {
            shopId = getArguments().getString(ARG_SHOP_ID);
        }
        setupFilterChips();
        refreshReviews();
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshReviews();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }

    private void setupFilterChips() {
        if (binding == null) return;
        binding.layoutReviewFilters.removeAllViews();
        float density = getResources().getDisplayMetrics().density;
        for (int i = 0; i < filterLabels.length; i++) {
            final int idx = i;
            TextView chip = new TextView(requireContext());
            chip.setText(filterLabels[i]);
            chip.setTextSize(12f);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding((int) (14 * density), 0, (int) (14 * density), 0);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, (int) (32 * density));
            lp.setMarginEnd((int) (8 * density));
            chip.setLayoutParams(lp);

            if (i == selectedFilter) {
                chip.setBackgroundResource(R.drawable.bg_liquid_button_pill);
                chip.setTextColor(Color.WHITE);
            } else {
                chip.setBackgroundResource(R.drawable.bg_pill_input_selector);
                chip.setBackgroundTintList(ContextCompat.getColorStateList(requireContext(), R.color.surface_white));
                chip.setTextColor(ContextCompat.getColor(requireContext(), R.color.charcoal_text));
            }
            chip.setOnClickListener(v -> {
                selectedFilter = idx;
                setupFilterChips();
                refreshReviews();
            });
            binding.layoutReviewFilters.addView(chip);
        }
    }

    public void refreshReviews() {
        if (binding == null || !isAdded() || shopId == null) return;
        binding.layoutSellerReviewList.removeAllViews();

        List<ProductReview> all = repository.getReviewsForStore(shopId);
        float sum = 0f;
        int unrepliedCount = 0;
        for (ProductReview r : all) {
            sum += r.getRating();
            if (TextUtils.isEmpty(r.getSellerReply())) unrepliedCount++;
        }
        float avg = all.isEmpty() ? 0f : (sum / all.size());
        binding.tvReviewAvgRating.setText(String.format(Locale.US, "%.1f", avg));
        binding.tvReviewTotalCount.setText(all.size() + " Ulasan Pembeli");
        binding.tvReviewUnrepliedCount.setText(unrepliedCount + " ulasan belum dibalas");

        List<ProductReview> filtered = new ArrayList<>();
        for (ProductReview r : all) {
            boolean match;
            switch (selectedFilter) {
                case 1:
                    match = r.getRating() >= 4.5f;
                    break;
                case 2:
                    match = r.getRating() >= 3.5f && r.getRating() < 4.5f;
                    break;
                case 3:
                    match = r.getRating() < 3.5f;
                    break;
                case 4:
                    match = TextUtils.isEmpty(r.getSellerReply());
                    break;
                default:
                    match = true;
                    break;
            }
            if (match) filtered.add(r);
        }

        if (filtered.isEmpty()) {
            binding.tvReviewEmptyState.setVisibility(View.VISIBLE);
            return;
        }
        binding.tvReviewEmptyState.setVisibility(View.GONE);

        SimpleDateFormat fmt = new SimpleDateFormat("dd MMM yyyy", new Locale("in", "ID"));
        int pad = dp(14);
        for (ProductReview r : filtered) {
            LinearLayout card = new LinearLayout(requireContext());
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.bg_pill_input_selector);
            card.setBackgroundTintList(ContextCompat.getColorStateList(requireContext(), R.color.surface_white));
            card.setPadding(pad, pad, pad, pad);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(10);
            card.setLayoutParams(lp);

            TextView head = new TextView(requireContext());
            head.setText(r.getBuyerName() + " • ★ " + String.format(Locale.US, "%.1f", r.getRating())
                    + " • " + fmt.format(new Date(r.getCreatedAt())));
            head.setTextColor(ContextCompat.getColor(requireContext(), R.color.charcoal_text));
            head.setTextSize(13f);
            head.setTypeface(head.getTypeface(), android.graphics.Typeface.BOLD);

            String ordRef = !TextUtils.isEmpty(r.getOrderId()) ? " • Pesanan #" + r.getOrderId() : "";
            TextView prod = new TextView(requireContext());
            prod.setText(r.getProductName() + ordRef);
            prod.setTextColor(ContextCompat.getColor(requireContext(), R.color.emerald_primary));
            prod.setTextSize(11.5f);
            prod.setPadding(0, dp(2), 0, 0);

            TextView body = new TextView(requireContext());
            body.setText(TextUtils.isEmpty(r.getComment()) ? "(Tanpa komentar tertulis)" : r.getComment());
            body.setTextColor(ContextCompat.getColor(requireContext(), R.color.gray_muted));
            body.setTextSize(12.5f);
            body.setPadding(0, dp(6), 0, 0);

            card.addView(head);
            card.addView(prod);
            card.addView(body);

            boolean hasReply = !TextUtils.isEmpty(r.getSellerReply());
            if (hasReply) {
                LinearLayout replyBox = new LinearLayout(requireContext());
                replyBox.setOrientation(LinearLayout.VERTICAL);
                replyBox.setBackgroundColor(0xFFE6F6EE);
                replyBox.setPadding(dp(10), dp(8), dp(10), dp(8));
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.topMargin = dp(8);
                replyBox.setLayoutParams(rlp);

                TextView replyTitle = new TextView(requireContext());
                replyTitle.setText("Balasan Toko");
                replyTitle.setTextColor(ContextCompat.getColor(requireContext(), R.color.emerald_primary));
                replyTitle.setTextSize(11f);
                replyTitle.setTypeface(replyTitle.getTypeface(), android.graphics.Typeface.BOLD);

                TextView replyBody = new TextView(requireContext());
                replyBody.setText(r.getSellerReply());
                replyBody.setTextColor(ContextCompat.getColor(requireContext(), R.color.charcoal_text));
                replyBody.setTextSize(12f);
                replyBody.setPadding(0, dp(2), 0, 0);

                replyBox.addView(replyTitle);
                replyBox.addView(replyBody);
                card.addView(replyBox);
            }

            TextView btnReply = new TextView(requireContext());
            btnReply.setText(hasReply ? "Edit Balasan" : "Balas Ulasan");
            btnReply.setTextColor(ContextCompat.getColor(requireContext(), R.color.emerald_primary));
            btnReply.setTextSize(12f);
            btnReply.setTypeface(btnReply.getTypeface(), android.graphics.Typeface.BOLD);
            btnReply.setPadding(0, dp(10), 0, dp(2));
            btnReply.setOnClickListener(v -> showReplyDialog(r));

            card.addView(btnReply);
            binding.layoutSellerReviewList.addView(card);
        }
    }

    private void showReplyDialog(ProductReview review) {
        LinearLayout layout = new LinearLayout(requireContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        layout.setPadding(pad, pad / 2, pad, 0);

        EditText etReply = new EditText(requireContext());
        etReply.setHint("Terima kasih sudah berbelanja di toko kami!");
        etReply.setMinLines(2);
        if (!TextUtils.isEmpty(review.getSellerReply())) {
            etReply.setText(review.getSellerReply());
        }
        layout.addView(etReply);

        new AlertDialog.Builder(requireContext())
                .setTitle("Balas Ulasan " + review.getBuyerName())
                .setMessage(review.getProductName())
                .setView(layout)
                .setPositiveButton("Kirim Balasan", (d, w) -> {
                    String text = etReply.getText().toString().trim();
                    if (text.isEmpty()) {
                        Toast.makeText(requireContext(), "Balasan tidak boleh kosong", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    repository.saveReviewReply(review.getId(), text);
                    Toast.makeText(requireContext(), "Balasan ulasan disimpan!", Toast.LENGTH_SHORT).show();
                    refreshReviews();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }
}
