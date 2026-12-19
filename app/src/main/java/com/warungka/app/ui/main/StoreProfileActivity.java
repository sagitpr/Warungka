package com.warungka.app.ui.main;

import android.content.Intent;
import android.graphics.Paint;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.google.android.material.tabs.TabLayout;
import com.warungka.app.R;
import com.warungka.app.databinding.ActivityStoreProfileBinding;
import com.warungka.app.databinding.ItemStoreCategoryBinding;
import com.warungka.app.databinding.ItemStoreProductBinding;
import com.warungka.app.databinding.ItemStoreVoucherBinding;
import com.warungka.app.domain.PricingCalculator;
import com.warungka.app.model.Product;
import com.warungka.app.model.ProductReview;
import com.warungka.app.model.SellerVideo;
import com.warungka.app.model.Store;
import com.warungka.app.model.StoreVoucher;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.ui.product.ProductDetailActivity;
import com.warungka.app.utils.CurrencyFormatter;
import com.warungka.app.utils.ImagePathUtils;
import com.warungka.app.utils.LiquidGlassAnimator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class StoreProfileActivity extends AppCompatActivity {

    public static final String EXTRA_STORE_ID = "extra_store_id";
    public static final String EXTRA_VIEWER_MODE = "viewer_mode";
    public static final String MODE_BUYER = "BUYER";
    public static final String MODE_SELLER_PREVIEW = "SELLER_PREVIEW";

    private static final int TAB_TOKO = 0;
    private static final int TAB_PRODUK = 1;
    private static final int TAB_VIDEO = 2;
    private static final int TAB_ULASAN = 3;

    private enum SortMode { POPULER, TERBARU, TERLARIS, HARGA }

    private ActivityStoreProfileBinding binding;
    private WarungKaRepository repository;
    private com.warungka.app.utils.SessionManager sessionManager;
    private Store store;
    private boolean isSellerPreview = false;

    private final List<Product> storeProducts = new ArrayList<>();
    private final List<Product> visibleProducts = new ArrayList<>();
    private StoreProductAdapter productAdapter;
    private StoreProductAdapter recommendationAdapter;

    private SortMode sortMode = SortMode.POPULER;
    private boolean priceAscending = true;
    private String activeCategory = null;
    private String searchQuery = "";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityStoreProfileBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (controller != null) controller.setAppearanceLightStatusBars(false);

        ViewCompat.setOnApplyWindowInsetsListener(binding.headerStore, (v, insets) -> {
            Insets statusBars = insets.getInsets(WindowInsetsCompat.Type.statusBars());
            v.setPadding(v.getPaddingLeft(), statusBars.top, v.getPaddingRight(), v.getPaddingBottom());
            return insets;
        });

        repository = WarungKaRepository.getInstance(this);
        sessionManager = new com.warungka.app.utils.SessionManager(this);

        String storeId = getIntent().getStringExtra(EXTRA_STORE_ID);
        if (storeId == null) storeId = "st-1";

        isSellerPreview = MODE_SELLER_PREVIEW.equalsIgnoreCase(getIntent().getStringExtra(EXTRA_VIEWER_MODE));

        store = repository.getStoreById(storeId);
        if (store == null) {
            store = new Store("st-1", "Galeri Kriya Bu Siti", "Anyaman & Mainan Lokal",
                    0.3, 4.9, 1240, true, false, "Diskon Rp 15.000");
        }

        storeProducts.clear();
        storeProducts.addAll(repository.getProductsByStore(store.getId()));
        if (!isSellerPreview) {
            repository.incrementStoreVisitors(store.getId());
        }

        applyViewerModeHeader();
        bindStoreInfo();
        syncShopFromSupabase();
        setupTabs();
        setupProductGrid();
        setupRecommendations();
        setupCategories();
        setupVouchers();
        setupInteractions();
        setSortMode(SortMode.POPULER);
        if (isSellerPreview) {
            // Avoid large empty center space in seller preview — open Produk Aktif immediately
            selectTab(TAB_PRODUK);
        }
    }

    private void applyViewerModeHeader() {
        if (isSellerPreview) {
            binding.bannerStoreSellerPreview.setVisibility(View.VISIBLE);
            binding.layoutStoreBuyerActions.setVisibility(View.GONE);
            binding.btnEditStoreFromPreview.setOnClickListener(v -> {
                Intent edit = new Intent(this, SellerModeActivity.class);
                edit.putExtra(SellerModeActivity.EXTRA_OPEN_TAB, 5);
                startActivity(edit);
                finish();
            });
        } else {
            binding.bannerStoreSellerPreview.setVisibility(View.GONE);
            binding.layoutStoreBuyerActions.setVisibility(View.VISIBLE);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (store == null) return;
        Store refreshed = repository.getStoreById(store.getId());
        if (refreshed != null) store = refreshed;
        storeProducts.clear();
        storeProducts.addAll(repository.getProductsByStore(store.getId()));
        bindStoreInfo();
        if (sessionManager != null) {
            syncFollowStateFromSupabase(sessionManager.getSupabaseUserId(), sessionManager.getSupabaseAccessToken());
        }
        setupRecommendations();
        setupCategories();
        setupVouchers();
        setupStoreVideos();
        setupStoreReviews();
        applyFilterAndSort();
    }

    private void syncShopFromSupabase() {
        if (store == null || sessionManager == null) return;
        String jwt = sessionManager.getSupabaseAccessToken();
        String uid = sessionManager.getSupabaseUserId();
        boolean prevFollowed = store.isFollowed();
        com.warungka.app.data.network.SupabaseDataClient.fetchShopById(
                jwt, store.getId(), repository,
                new com.warungka.app.data.network.SupabaseDataClient.CreateShopCallback() {
                    @Override
                    public void onSuccess(Store updated) {
                        if (isFinishing() || isDestroyed() || updated == null) return;
                        updated.setFollowed(prevFollowed);
                        store = updated;
                        bindStoreInfo();
                        syncFollowStateFromSupabase(uid, jwt);
                    }

                    @Override
                    public void onError(String message) {
                        syncFollowStateFromSupabase(uid, jwt);
                    }
                });
    }

    private void syncFollowStateFromSupabase(String uid, String jwt) {
        if (store == null || android.text.TextUtils.isEmpty(uid) || android.text.TextUtils.isEmpty(jwt)) return;
        com.warungka.app.data.network.SupabaseDataClient.checkShopFollowed(uid, store.getId(), jwt, (followed, msg) -> {
            if (isFinishing() || isDestroyed()) return;
            if ("FOLLOWED".equals(msg) || "NOT_FOLLOWED".equals(msg)) {
                store.setFollowed(followed);
                repository.setStoreFollowedLocal(store.getId(), followed);
                updateFollowButton();
            }
        });
    }

    // ==================== HEADER ====================

    private void bindStoreInfo() {
        int corner = dp(16);
        String resolvedBanner = com.warungka.app.utils.StorageUrlHelper.resolveShopAsset(store.getBannerUri());
        String resolvedAvatar = com.warungka.app.utils.StorageUrlHelper.resolveShopAsset(store.getAvatarUri());
        String banner = !resolvedBanner.isEmpty()
                ? resolvedBanner
                : "file:///android_asset/images/banner_home_kriya.jfif";

        Glide.with(this).load(banner).centerCrop().into(binding.imgStoreBanner);
        Glide.with(this).load(banner)
                .transform(new RoundedCorners(corner))
                .centerCrop()
                .into(binding.imgGalleryBanner);

        binding.imgStoreAvatar.clearColorFilter();
        androidx.core.widget.ImageViewCompat.setImageTintList(binding.imgStoreAvatar, null);
        if (!resolvedAvatar.isEmpty()) {
            Glide.with(this)
                    .load(resolvedAvatar)
                    .circleCrop()
                    .error(R.drawable.ic_store)
                    .into(binding.imgStoreAvatar);
        } else {
            binding.imgStoreAvatar.setImageResource(R.drawable.ic_store);
            androidx.core.widget.ImageViewCompat.setImageTintList(
                    binding.imgStoreAvatar,
                    android.content.res.ColorStateList.valueOf(getColor(R.color.emerald_primary)));
        }

        binding.tvStoreName.setText(store.getName());
        binding.tvStoreChoiceBadge.setText(store.isOpen() ? "BUKA" : "TUTUP");
        binding.tvStoreChoiceBadge.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                getColor(store.isOpen() ? R.color.emerald_primary : R.color.error_red)));
        binding.tvStoreStats.setText("★ " + store.getRating() + " | " + formatFollowers(store.getFollowers()) + " Pengikut"
                + (store.isOpen() ? " • Buka" : " • Tutup"));
        binding.tvStoreVisitors.setText("Dikunjungi " + formatFollowers(Math.max(store.getTotalVisitors(), 1)) + " ›");
        binding.tvArtisanName.setText(store.getName().replace("Galeri Kriya ", "") + " — Pengrajin " + store.getCategory());
        String desc = store.getDescription() != null && !store.getDescription().trim().isEmpty()
                ? store.getDescription()
                : "Galeri kriya lokal yang memproduksi " + store.getCategory().toLowerCase(Locale.ROOT) + " secara handmade.";
        binding.tvArtisanDesc.setText(desc);
        String addr = store.getAddress() != null && !store.getAddress().trim().isEmpty()
                ? store.getAddress() : "Tasikmalaya";
        binding.tvGalleryLocation.setText(addr + " • " + store.getDistanceKm() + " km • Buka " + store.getOpenHours());
        updateFollowButton();
    }

    private String formatFollowers(int followers) {
        if (followers >= 1000) {
            return String.format(Locale.GERMANY, "%.1fRB", followers / 1000.0);
        }
        return String.valueOf(followers);
    }

    private void updateFollowButton() {
        binding.btnFollowStore.setText(store.isFollowed() ? "Mengikuti" : "+ Ikuti");
    }

    // ==================== TABS ====================

    private void setupTabs() {
        String[] titles = {"Toko", "Produk Aktif", "Video Produk", "Ulasan Pembeli"};
        for (String title : titles) {
            binding.tabStoreSections.addTab(binding.tabStoreSections.newTab().setText(title));
        }

        binding.tabStoreSections.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                showTab(tab.getPosition());
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });
    }

    private void showTab(int position) {
        binding.contentStoreHome.setVisibility(position == TAB_TOKO ? View.VISIBLE : View.GONE);
        binding.contentStoreProducts.setVisibility(position == TAB_PRODUK ? View.VISIBLE : View.GONE);
        binding.scrollStoreVideos.setVisibility(position == TAB_VIDEO ? View.VISIBLE : View.GONE);
        binding.scrollStoreReviews.setVisibility(position == TAB_ULASAN ? View.VISIBLE : View.GONE);
        binding.rvStoreCategories.setVisibility(View.GONE);
        if (position == TAB_VIDEO) setupStoreVideos();
        if (position == TAB_ULASAN) setupStoreReviews();
    }

    private void setupStoreVideos() {
        binding.contentStoreVideos.removeAllViews();
        List<SellerVideo> videos = repository.getSellerVideosByShop(store.getId(), true);
        if (videos.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Belum ada video karya yang ditayangkan oleh toko ini.");
            empty.setTextColor(getColor(R.color.gray_muted));
            empty.setTextSize(13f);
            binding.contentStoreVideos.addView(empty);
            return;
        }
        int pad = dp(10);
        for (SellerVideo sv : videos) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.HORIZONTAL);
            card.setGravity(android.view.Gravity.CENTER_VERTICAL);
            card.setBackgroundResource(R.drawable.bg_pill_input_selector);
            card.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFF6F7F9));
            card.setPadding(pad, pad, pad, pad);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(10);
            card.setLayoutParams(lp);

            android.widget.ImageView thumb = new android.widget.ImageView(this);
            LinearLayout.LayoutParams thumbLp = new LinearLayout.LayoutParams(dp(58), dp(92));
            thumbLp.setMarginEnd(dp(12));
            thumb.setLayoutParams(thumbLp);
            thumb.setScaleType(android.widget.ImageView.ScaleType.CENTER_CROP);
            thumb.setBackgroundColor(0xFF111827);
            String cover = (sv.thumbnailPath != null && !sv.thumbnailPath.isEmpty())
                    ? sv.thumbnailPath : sv.videoPath;
            Glide.with(this)
                    .load(ImagePathUtils.resolve(cover))
                    .transform(new RoundedCorners(dp(8)))
                    .error(R.drawable.ic_logo_warungka)
                    .into(thumb);

            LinearLayout info = new LinearLayout(this);
            info.setOrientation(LinearLayout.VERTICAL);
            info.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            TextView title = new TextView(this);
            title.setText(sv.title);
            title.setTextColor(getColor(R.color.charcoal_text));
            title.setTextSize(13.5f);
            title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);

            TextView caption = new TextView(this);
            caption.setText(sv.caption != null && !sv.caption.isEmpty() ? sv.caption : "Video karya asli toko");
            caption.setTextColor(getColor(R.color.gray_muted));
            caption.setTextSize(12f);
            caption.setMaxLines(2);
            caption.setPadding(0, dp(3), 0, dp(4));

            int tagCount = sv.taggedProductIds != null ? sv.taggedProductIds.size() : 0;
            TextView meta = new TextView(this);
            meta.setText("▷ " + com.warungka.app.ui.seller.SellerVideoFragment.formatViews(sv.viewsCount)
                    + " tayangan" + (tagCount > 0 ? " • " + tagCount + " produk tertaut" : ""));
            meta.setTextColor(getColor(R.color.emerald_primary));
            meta.setTextSize(11.5f);

            info.addView(title);
            info.addView(caption);
            info.addView(meta);
            card.addView(thumb);
            card.addView(info);

            card.setClickable(true);
            card.setFocusable(true);
            card.setOnClickListener(v -> {
                v.setEnabled(false);
                v.postDelayed(() -> v.setEnabled(true), 600L);
                Intent reelsIntent = new Intent(StoreProfileActivity.this, MainActivity.class);
                reelsIntent.putExtra(MainActivity.EXTRA_INITIAL_TAB, 1);
                reelsIntent.putExtra(MainActivity.EXTRA_INITIAL_VIDEO_ID, sv.id);
                reelsIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(reelsIntent);
            });
            binding.contentStoreVideos.addView(card);
        }
    }

    private void setupStoreReviews() {
        renderStoreReviews();
        if (store != null && sessionManager != null) {
            com.warungka.app.data.network.SupabaseDataClient.fetchShopReviewsFromSupabase(
                    sessionManager.getSupabaseAccessToken(), store.getId(), repository,
                    (ok, msg) -> {
                        if (!isFinishing() && !isDestroyed() && ok) {
                            renderStoreReviews();
                        }
                    });
        }
    }

    private void renderStoreReviews() {
        binding.contentStoreReviews.removeAllViews();
        List<ProductReview> reviews = repository.getReviewsForStore(store.getId());
        if (reviews.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Belum ada ulasan pembeli untuk toko ini.");
            empty.setTextColor(getColor(R.color.gray_muted));
            empty.setTextSize(13f);
            binding.contentStoreReviews.addView(empty);
            return;
        }
        int pad = dp(12);
        for (ProductReview r : reviews) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.bg_pill_input_selector);
            card.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFFF6F7F9));
            card.setPadding(pad, pad, pad, pad);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(8);
            card.setLayoutParams(lp);

            TextView head = new TextView(this);
            head.setText(r.getBuyerName() + " • ★ " + r.getRating());
            head.setTextColor(getColor(R.color.charcoal_text));
            head.setTextSize(13f);
            head.setTypeface(head.getTypeface(), android.graphics.Typeface.BOLD);

            TextView prod = new TextView(this);
            prod.setText(r.getProductName());
            prod.setTextColor(getColor(R.color.emerald_primary));
            prod.setTextSize(11.5f);

            TextView body = new TextView(this);
            body.setText(r.getComment().isEmpty() ? "(Tanpa komentar tertulis)" : r.getComment());
            body.setTextColor(getColor(R.color.gray_muted));
            body.setTextSize(12f);
            body.setPadding(0, dp(3), 0, 0);

            card.addView(head);
            card.addView(prod);
            card.addView(body);
            binding.contentStoreReviews.addView(card);
        }
    }

    private void selectTab(int position) {
        TabLayout.Tab tab = binding.tabStoreSections.getTabAt(position);
        if (tab != null) tab.select();
        showTab(position);
    }

    // ==================== PRODUCTS ====================

    private void setupProductGrid() {
        productAdapter = new StoreProductAdapter(false);
        binding.rvStoreProducts.setLayoutManager(new GridLayoutManager(this, 2));
        binding.rvStoreProducts.setAdapter(productAdapter);
    }

    private void setupRecommendations() {
        recommendationAdapter = new StoreProductAdapter(true);
        binding.rvStoreRecommendations.setLayoutManager(
                new LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false));
        binding.rvStoreRecommendations.setAdapter(recommendationAdapter);

        List<Product> topRated = new ArrayList<>(storeProducts);
        Collections.sort(topRated, (a, b) -> Double.compare(b.getRating(), a.getRating()));
        if (topRated.size() > 6) topRated = topRated.subList(0, 6);
        recommendationAdapter.submit(topRated);
    }

    private void setupCategories() {
        Map<String, Integer> counts = new LinkedHashMap<>();
        for (Product p : storeProducts) {
            String cat = p.getCategory() == null || p.getCategory().isEmpty() ? "Kriya Lainnya" : p.getCategory();
            counts.put(cat, counts.getOrDefault(cat, 0) + 1);
        }

        List<CategoryRow> rows = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            rows.add(new CategoryRow(entry.getKey(), entry.getValue()));
        }
        rows.add(new CategoryRow("Semua Produk", storeProducts.size()));

        binding.rvStoreCategories.setLayoutManager(new LinearLayoutManager(this));
        binding.rvStoreCategories.setAdapter(new CategoryAdapter(rows));
    }

    private void setupVouchers() {
        syncStoreVouchersFromRemote();
        renderStoreVouchers();
    }

    private void syncStoreVouchersFromRemote() {
        if (store == null || sessionManager == null) return;
        String jwt = sessionManager.getSupabaseAccessToken();
        String userId = sessionManager.getSupabaseUserId();
        com.warungka.app.data.network.SupabaseDataClient.fetchShopVouchersFromSupabase(
                jwt, store.getId(), true, repository, (ok, msg) -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (!android.text.TextUtils.isEmpty(jwt) && !android.text.TextUtils.isEmpty(userId)) {
                        com.warungka.app.data.network.SupabaseDataClient.syncUserClaimedVouchers(
                                jwt, userId, repository, (ok2, msg2) -> {
                                    if (!isFinishing() && !isDestroyed()) renderStoreVouchers();
                                });
                    } else if (ok) {
                        renderStoreVouchers();
                    }
                });
    }

    private void renderStoreVouchers() {
        binding.layoutVoucherList.removeAllViews();
        List<StoreVoucher> storeVouchers = repository.getStoreVouchersByStore(store.getId(), true);
        if (storeVouchers.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Belum ada voucher toko aktif saat ini.");
            empty.setTextColor(getColor(R.color.gray_muted));
            empty.setTextSize(12f);
            binding.layoutVoucherList.addView(empty);
            return;
        }
        for (StoreVoucher sv : storeVouchers) {
            addVoucherRow(sv);
        }
    }

    private void addVoucherRow(StoreVoucher sv) {
        ItemStoreVoucherBinding row = ItemStoreVoucherBinding.inflate(getLayoutInflater(), binding.layoutVoucherList, false);
        row.tvVoucherAmount.setText(CurrencyFormatter.formatRupiah(sv.getDiscountAmount()));
        row.tvVoucherMin.setText("Min. " + CurrencyFormatter.formatRupiah(sv.getMinSpend()));
        row.tvVoucherTitle.setText(sv.getTitle());
        row.tvVoucherSub.setText("Kode: " + sv.getCode() + " • Tersisa " + sv.getRemainingQuota() + " kuota");

        boolean alreadyClaimed = repository.isVoucherClaimed(sv.getId());
        if (alreadyClaimed) {
            row.btnClaimVoucherRow.setText("Diklaim ✓");
            row.btnClaimVoucherRow.setEnabled(false);
        } else {
            row.btnClaimVoucherRow.setOnClickListener(v -> {
                String jwt = sessionManager != null ? sessionManager.getSupabaseAccessToken() : "";
                if (android.text.TextUtils.isEmpty(jwt)) {
                    Toast.makeText(this, "Silakan masuk akun terlebih dahulu untuk mengklaim voucher", Toast.LENGTH_SHORT).show();
                    return;
                }
                row.btnClaimVoucherRow.setEnabled(false);
                com.warungka.app.data.network.SupabaseDataClient.claimStoreVoucherInSupabase(jwt, sv.getId(), (ok, msg) -> {
                    if (isFinishing() || isDestroyed()) return;
                    if (ok) {
                        repository.claimStoreVoucher(sv);
                        repository.incrementStoreVoucherUsedLocal(sv.getId());
                        row.btnClaimVoucherRow.setText("Diklaim ✓");
                        row.btnClaimVoucherRow.setEnabled(false);
                        Toast.makeText(this, "Voucher " + sv.getCode() + " berhasil diklaim!", Toast.LENGTH_SHORT).show();
                    } else {
                        row.btnClaimVoucherRow.setEnabled(true);
                        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                    }
                });
            });
        }
        binding.layoutVoucherList.addView(row.getRoot());
    }

    private void applyFilterAndSort() {
        visibleProducts.clear();
        String query = searchQuery.trim().toLowerCase(Locale.ROOT);

        for (Product p : storeProducts) {
            String category = p.getCategory() == null ? "" : p.getCategory();
            if (activeCategory != null && !activeCategory.equals(category)) continue;
            if (!query.isEmpty()) {
                String haystack = (p.getName() + " " + category + " " + p.getDescription()).toLowerCase(Locale.ROOT);
                if (!haystack.contains(query)) continue;
            }
            visibleProducts.add(p);
        }

        switch (sortMode) {
            case TERBARU:
                Collections.sort(visibleProducts, (a, b) -> b.getId().compareTo(a.getId()));
                break;
            case TERLARIS:
                Collections.sort(visibleProducts, (a, b) -> Integer.compare(b.getSoldCount(), a.getSoldCount()));
                break;
            case HARGA:
                Collections.sort(visibleProducts, (a, b) -> priceAscending
                        ? Double.compare(a.getPrice(), b.getPrice())
                        : Double.compare(b.getPrice(), a.getPrice()));
                break;
            case POPULER:
            default:
                Collections.sort(visibleProducts, (a, b) -> Double.compare(b.getRating(), a.getRating()));
                break;
        }

        productAdapter.submit(visibleProducts);
    }

    // ==================== INTERACTIONS ====================

    private void setupInteractions() {
        View[] views = {binding.btnBackStore, binding.btnFollowStore, binding.btnChatStore,
                binding.btnStoreVideo, binding.btnStoreMenu, binding.btnSeeAllProducts};
        for (View v : views) {
            LiquidGlassAnimator.attachLiquidPressEffect(v);
        }

        binding.btnBackStore.setOnClickListener(v -> finish());

        binding.btnFollowStore.setOnClickListener(v -> {
            String jwt = sessionManager != null ? sessionManager.getSupabaseAccessToken() : "";
            String uid = sessionManager != null ? sessionManager.getSupabaseUserId() : "";
            if (android.text.TextUtils.isEmpty(jwt) || android.text.TextUtils.isEmpty(uid)) {
                Toast.makeText(this, "Silakan masuk akun untuk mengikuti toko", Toast.LENGTH_SHORT).show();
                return;
            }
            final boolean prevFollowed = store.isFollowed();
            final int prevFollowers = store.getFollowers();
            final boolean nextFollowed = !prevFollowed;
            final int nextFollowers = Math.max(0, prevFollowers + (nextFollowed ? 1 : -1));

            store.setFollowed(nextFollowed);
            store.setFollowers(nextFollowers);
            repository.setStoreFollowedLocal(store.getId(), nextFollowed);
            updateFollowButton();
            binding.tvStoreStats.setText("★ " + store.getRating() + " | "
                    + formatFollowers(store.getFollowers()) + " Pengikut");

            com.warungka.app.data.network.SupabaseDataClient.SimpleCallback cb = (ok, msg) -> {
                if (isFinishing() || isDestroyed()) return;
                if (!ok) {
                    store.setFollowed(prevFollowed);
                    store.setFollowers(prevFollowers);
                    repository.setStoreFollowedLocal(store.getId(), prevFollowed);
                    updateFollowButton();
                    binding.tvStoreStats.setText("★ " + store.getRating() + " | "
                            + formatFollowers(store.getFollowers()) + " Pengikut");
                    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
                } else {
                    Toast.makeText(this, nextFollowed ? "Berhasil mengikuti toko" : "Berhenti mengikuti toko", Toast.LENGTH_SHORT).show();
                }
            };
            if (nextFollowed) {
                com.warungka.app.data.network.SupabaseDataClient.followShop(uid, store.getId(), jwt, cb);
            } else {
                com.warungka.app.data.network.SupabaseDataClient.unfollowShop(uid, store.getId(), jwt, cb);
            }
        });

        binding.btnChatStore.setOnClickListener(v -> {
            Intent intent = new Intent(this, ChatRoomActivity.class);
            intent.putExtra(ChatRoomActivity.EXTRA_THREAD_ROLE, ChatRoomActivity.ROLE_BUYER);
            intent.putExtra(ChatRoomActivity.EXTRA_STORE_ID, store.getId());
            intent.putExtra(ChatRoomActivity.EXTRA_STORE_NAME, store.getName());
            startActivity(intent);
        });

        binding.btnStoreVideo.setOnClickListener(v -> {
            Intent intent = new Intent(this, MainActivity.class);
            intent.putExtra(MainActivity.EXTRA_INITIAL_TAB, 1);
            startActivity(intent);
        });

        binding.btnStoreMenu.setOnClickListener(v -> {
            PopupMenu menu = new PopupMenu(this, v);
            menu.getMenu().add("Bagikan Toko");
            menu.getMenu().add("Kunjungi Galeri");
            menu.getMenu().add("Laporkan Toko");
            menu.setOnMenuItemClickListener(item -> {
                String title = item.getTitle() == null ? "" : item.getTitle().toString();
                if (title.equals("Bagikan Toko")) {
                    Intent share = new Intent(Intent.ACTION_SEND);
                    share.setType("text/plain");
                    share.putExtra(Intent.EXTRA_TEXT, "Lihat " + store.getName() + " di WarungKa!");
                    startActivity(Intent.createChooser(share, "Bagikan toko"));
                } else if (title.equals("Kunjungi Galeri")) {
                    Toast.makeText(this, "Alamat galeri: " + store.getAddress(), Toast.LENGTH_LONG).show();
                } else {
                    Toast.makeText(this, "Laporan diterima, terima kasih.", Toast.LENGTH_SHORT).show();
                }
                return true;
            });
            menu.show();
        });

        binding.btnSeeAllProducts.setOnClickListener(v -> selectTab(TAB_PRODUK));

        binding.etStoreSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) {
                searchQuery = s.toString();
                activeCategory = null;
                if (!searchQuery.isEmpty()) selectTab(TAB_PRODUK);
                applyFilterAndSort();
            }
        });

        binding.filterPopuler.setOnClickListener(v -> setSortMode(SortMode.POPULER));
        binding.filterTerbaru.setOnClickListener(v -> setSortMode(SortMode.TERBARU));
        binding.filterTerlaris.setOnClickListener(v -> setSortMode(SortMode.TERLARIS));
        binding.filterHarga.setOnClickListener(v -> {
            if (sortMode == SortMode.HARGA) {
                priceAscending = !priceAscending;
            } else {
                priceAscending = true;
            }
            setSortMode(SortMode.HARGA);
        });

        binding.tvStoreVisitors.setOnClickListener(v ->
                Toast.makeText(this, "Total kunjungan: " + store.getTotalVisitors() + " pembeli", Toast.LENGTH_SHORT).show());
    }

    private void setSortMode(SortMode mode) {
        sortMode = mode;
        TextView[] filters = {binding.filterPopuler, binding.filterTerbaru, binding.filterTerlaris, binding.filterHarga};
        for (TextView f : filters) {
            f.setBackground(null);
            f.setTextColor(getColor(R.color.gray_muted));
        }
        TextView active = mode == SortMode.POPULER ? binding.filterPopuler
                : mode == SortMode.TERBARU ? binding.filterTerbaru
                : mode == SortMode.TERLARIS ? binding.filterTerlaris : binding.filterHarga;
        active.setBackgroundResource(R.drawable.bg_pill_input_selector);
        active.setBackgroundTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.emerald_primary)));
        active.setTextColor(getColor(R.color.surface_white));

        binding.filterHarga.setText(sortMode == SortMode.HARGA
                ? (priceAscending ? "Harga ↑" : "Harga ↓")
                : "Harga ⇅");

        applyFilterAndSort();
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    // ==================== ADAPTERS ====================

    private static class CategoryRow {
        final String name;
        final int count;

        CategoryRow(String name, int count) {
            this.name = name;
            this.count = count;
        }
    }

    private class CategoryAdapter extends RecyclerView.Adapter<CategoryAdapter.VH> {
        private final List<CategoryRow> rows;

        CategoryAdapter(List<CategoryRow> rows) {
            this.rows = rows;
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new VH(ItemStoreCategoryBinding.inflate(
                    LayoutInflater.from(parent.getContext()), parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            holder.bind(rows.get(position));
        }

        @Override
        public int getItemCount() {
            return rows.size();
        }

        class VH extends RecyclerView.ViewHolder {
            private final ItemStoreCategoryBinding b;

            VH(ItemStoreCategoryBinding b) {
                super(b.getRoot());
                this.b = b;
            }

            void bind(CategoryRow row) {
                b.tvStoreCategoryName.setText(row.name + " (" + row.count + ")");
                b.rowStoreCategory.setOnClickListener(v -> {
                    activeCategory = row.name.equals("Semua Produk") ? null : row.name;
                    selectTab(TAB_PRODUK);
                    applyFilterAndSort();
                });
            }
        }
    }

    private class StoreProductAdapter extends RecyclerView.Adapter<StoreProductAdapter.VH> {
        private final List<Product> items = new ArrayList<>();
        private final boolean horizontal;

        StoreProductAdapter(boolean horizontal) {
            this.horizontal = horizontal;
        }

        void submit(List<Product> products) {
            items.clear();
            if (products != null) items.addAll(products);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            ItemStoreProductBinding b = ItemStoreProductBinding.inflate(
                    LayoutInflater.from(parent.getContext()), parent, false);
            if (horizontal) {
                ViewGroup.LayoutParams lp = b.getRoot().getLayoutParams();
                lp.width = dp(156);
                b.getRoot().setLayoutParams(lp);
            }
            return new VH(b);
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
            private final ItemStoreProductBinding b;

            VH(ItemStoreProductBinding b) {
                super(b.getRoot());
                this.b = b;
            }

            void bind(Product product) {
                b.tvStoreProductName.setText(product.getName());
                b.tvStoreProductPrice.setText(CurrencyFormatter.formatRupiah(product.getPrice()));

                double orig = product.getOriginalPrice();
                int discount = PricingCalculator.calculateDiscountPercent(product.getPrice(), orig);
                if (discount > 0) {
                    b.tvStoreProductOriginal.setVisibility(View.VISIBLE);
                    b.tvStoreProductOriginal.setText(CurrencyFormatter.formatRupiah(orig));
                    b.tvStoreProductOriginal.setPaintFlags(
                            b.tvStoreProductOriginal.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);
                } else {
                    b.tvStoreProductOriginal.setVisibility(View.GONE);
                }

                if (product.getStock() <= 0) {
                    b.tvStoreProductBadge.setText("HABIS");
                } else if (product.getSoldCount() >= 200) {
                    b.tvStoreProductBadge.setText("TERLARIS");
                } else if (discount > 0) {
                    b.tvStoreProductBadge.setText("-" + discount + "%");
                } else {
                    b.tvStoreProductBadge.setText("BARU");
                }

                double rating = product.getRating() > 0 ? product.getRating() : 5.0;
                b.tvStoreProductMeta.setText("★ " + rating + " • " + product.getSoldCount() + " terjual");

                Glide.with(StoreProfileActivity.this)
                        .load(ImagePathUtils.resolve(product.getImageUrl()))
                        .centerCrop()
                        .error(R.drawable.ic_logo_warungka)
                        .into(b.imgStoreProduct);

                b.getRoot().setOnClickListener(v -> {
                    Intent intent = new Intent(StoreProfileActivity.this, ProductDetailActivity.class);
                    intent.putExtra(ProductDetailActivity.EXTRA_PRODUCT_ID, product.getId());
                    intent.putExtra(ProductDetailActivity.EXTRA_VIEWER_MODE,
                            isSellerPreview ? ProductDetailActivity.MODE_SELLER : ProductDetailActivity.MODE_BUYER);
                    startActivity(intent);
                });
            }
        }
    }
}
