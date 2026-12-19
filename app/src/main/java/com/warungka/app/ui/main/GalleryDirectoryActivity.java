package com.warungka.app.ui.main;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.warungka.app.R;
import com.warungka.app.databinding.ActivityGalleryDirectoryBinding;
import com.warungka.app.databinding.ItemStoreDirectoryCardBinding;
import com.warungka.app.model.Store;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.utils.ImagePathUtils;
import com.warungka.app.utils.LiquidGlassAnimator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Direktori Galeri & Toko Rekomendasi (Buyer):
 * - Loaded from shops mirror via WarungKaRepository
 * - Sorted by recommendation (Open first, Rating DESC, Distance ASC)
 * - Displays logo/banner, store name, category, rating, distance, Buka/Tutup badge,
 *   active product count, and Kunjungi button.
 */
public class GalleryDirectoryActivity extends AppCompatActivity {

    private ActivityGalleryDirectoryBinding binding;
    private WarungKaRepository repository;
    private StoreDirectoryAdapter adapter;

    private final List<Store> allStores = new ArrayList<>();
    private final Map<String, Integer> activeProductCounts = new HashMap<>();
    private final String[] filterLabels = {"Rekomendasi", "Sedang Buka", "Rating Tertinggi", "Jarak Terdekat"};
    private int selectedFilter = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityGalleryDirectoryBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repository = WarungKaRepository.getInstance(this);

        adapter = new StoreDirectoryAdapter();
        binding.rvGalleryDirectory.setLayoutManager(new LinearLayoutManager(this));
        binding.rvGalleryDirectory.setAdapter(adapter);

        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackDirectory);
        binding.btnBackDirectory.setOnClickListener(v -> finish());
        binding.btnDirectorySearch.setOnClickListener(v -> {
            Intent intent = new Intent(this, SearchActivity.class);
            intent.putExtra(SearchActivity.EXTRA_INITIAL_FILTER, SearchActivity.FILTER_STORE);
            startActivity(intent);
        });

        setupFilterChips();
        loadStores();
    }

    @Override
    protected void onResume() {
        super.onResume();
        loadStores();
    }

    private void setupFilterChips() {
        binding.layoutDirectoryFilters.removeAllViews();
        float d = getResources().getDisplayMetrics().density;
        for (int i = 0; i < filterLabels.length; i++) {
            final int idx = i;
            TextView chip = new TextView(this);
            chip.setText(filterLabels[i]);
            chip.setTextSize(12f);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding((int) (14 * d), 0, (int) (14 * d), 0);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, (int) (32 * d));
            lp.setMarginEnd((int) (8 * d));
            chip.setLayoutParams(lp);

            if (i == selectedFilter) {
                chip.setBackgroundResource(R.drawable.bg_liquid_button_pill);
                chip.setTextColor(Color.WHITE);
            } else {
                chip.setBackgroundResource(R.drawable.bg_pill_input_selector);
                chip.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.surface_white));
                chip.setTextColor(ContextCompat.getColor(this, R.color.charcoal_text));
            }
            chip.setOnClickListener(v -> {
                selectedFilter = idx;
                setupFilterChips();
                applyFilterAndSort();
            });
            binding.layoutDirectoryFilters.addView(chip);
        }
    }

    private void loadStores() {
        allStores.clear();
        activeProductCounts.clear();
        List<Store> fetched = repository.getAllStores();
        allStores.addAll(fetched);
        for (Store s : fetched) {
            activeProductCounts.put(s.getId(), repository.getProductsByStore(s.getId()).size());
        }
        binding.tvDirectorySubtitle.setText(allStores.size() + " galeri & toko kriya lokal terdaftar");
        applyFilterAndSort();
    }

    private void applyFilterAndSort() {
        List<Store> filtered = new ArrayList<>();
        for (Store s : allStores) {
            if (selectedFilter == 1 && !s.isOpen()) continue;
            filtered.add(s);
        }

        switch (selectedFilter) {
            case 2: // Rating Tertinggi
                Collections.sort(filtered, (a, b) -> Double.compare(b.getRating(), a.getRating()));
                break;
            case 3: // Jarak Terdekat
                Collections.sort(filtered, (a, b) -> Double.compare(a.getDistanceKm(), b.getDistanceKm()));
                break;
            case 0:
            case 1:
            default: // Rekomendasi: Buka dulu -> Rating DESC -> Jarak ASC
                Collections.sort(filtered, (a, b) -> {
                    int openCmp = Boolean.compare(b.isOpen(), a.isOpen());
                    if (openCmp != 0) return openCmp;
                    int ratingCmp = Double.compare(b.getRating(), a.getRating());
                    if (ratingCmp != 0) return ratingCmp;
                    return Double.compare(a.getDistanceKm(), b.getDistanceKm());
                });
                break;
        }

        if (filtered.isEmpty()) {
            binding.rvGalleryDirectory.setVisibility(View.GONE);
            binding.tvDirectoryEmpty.setVisibility(View.VISIBLE);
        } else {
            binding.tvDirectoryEmpty.setVisibility(View.GONE);
            binding.rvGalleryDirectory.setVisibility(View.VISIBLE);
            adapter.setItems(filtered);
        }
    }

    private void openStore(Store store) {
        Intent intent = new Intent(this, StoreProfileActivity.class);
        intent.putExtra(StoreProfileActivity.EXTRA_STORE_ID, store.getId());
        intent.putExtra(StoreProfileActivity.EXTRA_VIEWER_MODE, StoreProfileActivity.MODE_BUYER);
        startActivity(intent);
    }

    private class StoreDirectoryAdapter extends RecyclerView.Adapter<StoreDirectoryAdapter.VH> {
        private final List<Store> items = new ArrayList<>();

        void setItems(List<Store> list) {
            items.clear();
            if (list != null) items.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new VH(ItemStoreDirectoryCardBinding.inflate(
                    LayoutInflater.from(parent.getContext()), parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            holder.bind(items.get(position));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class VH extends RecyclerView.ViewHolder {
            private final ItemStoreDirectoryCardBinding b;

            VH(ItemStoreDirectoryCardBinding b) {
                super(b.getRoot());
                this.b = b;
            }

            void bind(Store store) {
                b.tvStoreCardName.setText(store.getName());
                b.tvStoreCardCategory.setText(store.getCategory());
                b.tvStoreCardMeta.setText(String.format(Locale.US, "★ %.1f • %.1f km",
                        store.getRating(), store.getDistanceKm()));
                int count = activeProductCounts.getOrDefault(store.getId(), 0);
                b.tvStoreCardProductCount.setText("• " + count + " produk aktif");

                b.tvStoreCardStatus.setText(store.isOpen() ? "Buka" : "Tutup");
                b.tvStoreCardStatus.setBackgroundColor(store.isOpen()
                        ? ContextCompat.getColor(GalleryDirectoryActivity.this, R.color.emerald_primary)
                        : 0xFF6B7280);

                String resolvedBanner = com.warungka.app.utils.StorageUrlHelper.resolveShopAsset(store.getBannerUri());
                String banner = !TextUtils.isEmpty(resolvedBanner)
                        ? resolvedBanner
                        : "file:///android_asset/images/banner_home_kriya.jfif";
                Glide.with(GalleryDirectoryActivity.this)
                        .load(banner)
                        .centerCrop()
                        .error(R.drawable.ic_logo_warungka)
                        .into(b.imgStoreCardBanner);

                String resolvedLogo = com.warungka.app.utils.StorageUrlHelper.resolveShopAsset(store.getAvatarUri());
                Glide.with(GalleryDirectoryActivity.this)
                        .load(!TextUtils.isEmpty(resolvedLogo) ? resolvedLogo : R.drawable.ic_store)
                        .circleCrop()
                        .error(R.drawable.ic_store)
                        .into(b.imgStoreCardLogo);

                LiquidGlassAnimator.attachLiquidPressEffect(b.cardStoreDirectory);
                LiquidGlassAnimator.attachLiquidPressEffect(b.btnVisitStoreCard);
                b.cardStoreDirectory.setOnClickListener(v -> openStore(store));
                b.btnVisitStoreCard.setOnClickListener(v -> openStore(store));
            }
        }
    }
}
