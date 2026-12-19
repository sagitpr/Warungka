package com.warungka.app.ui.main;

import android.animation.ObjectAnimator;
import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.bumptech.glide.Glide;
import com.warungka.app.R;
import com.warungka.app.adapter.GalleryAdapter;
import com.warungka.app.adapter.ProductAdapter;
import com.warungka.app.databinding.FragmentHomeBinding;
import com.warungka.app.model.Product;
import com.warungka.app.model.Store;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.ui.product.ProductDetailActivity;
import com.warungka.app.ui.scanner.SmartScanActivity;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.SessionManager;

import java.util.ArrayList;
import java.util.List;

public class HomeFragment extends Fragment implements ProductAdapter.OnProductClickListener {

    private static final long SKELETON_DURATION_MS = 550L;

    private FragmentHomeBinding binding;
    private WarungKaRepository repository;
    private ProductAdapter favoriteAdapter;
    private ProductAdapter decorAdapter;
    private GalleryAdapter galleryAdapter;
    private ObjectAnimator skeletonAnimator;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentHomeBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        repository = WarungKaRepository.getInstance(requireContext());

        applyStatusBarInsets();
        setupGreeting();
        loadHeroBanner();
        setupRecyclerViews();
        setupInteractions();
        startSkeletonLoading();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (binding != null && binding.layoutHomeContent.getVisibility() == View.VISIBLE) {
            refreshBuyerCatalog();
            syncRemoteCatalog();
        }
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden && binding != null && binding.layoutHomeContent.getVisibility() == View.VISIBLE) {
            refreshBuyerCatalog();
        }
    }

    private void applyStatusBarInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.layoutTopBanner, (v, insets) -> {
            Insets statusBars = insets.getInsets(WindowInsetsCompat.Type.statusBars());
            float density = getResources().getDisplayMetrics().density;
            int extraTop = (int) (10f * density);
            binding.layoutTopBar.setPadding(
                    binding.layoutTopBar.getPaddingLeft(),
                    statusBars.top + extraTop,
                    binding.layoutTopBar.getPaddingRight(),
                    binding.layoutTopBar.getPaddingBottom()
            );
            int baseBannerPx = (int) (136f * density);
            binding.layoutTopBanner.getLayoutParams().height = baseBannerPx + statusBars.top;
            binding.layoutTopBanner.requestLayout();
            return insets;
        });
    }

    private void setupGreeting() {
        SessionManager sessionManager = new SessionManager(requireContext());
        binding.tvGreeting.setText("Hi, " + sessionManager.getUserName());
    }

    private void loadHeroBanner() {
        int resId = requireContext().getResources().getIdentifier(
                "banner_home_kriya", "drawable", requireContext().getPackageName());
        Object bannerSource = resId != 0 ? resId : "file:///android_asset/images/banner_home_kriya.jfif";

        Glide.with(this)
                .load(bannerSource)
                .error(R.drawable.ic_logo_warungka)
                .into(binding.imgHeroBanner);
    }

    private void setupRecyclerViews() {
        ProductAdapter.OnAddToCartClickListener quickAddListener = product -> {
            if (repository.addToCart(product, 1, "")) {
                Toast.makeText(requireContext(), product.getName() + " disimpan ke keranjang", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(requireContext(), "Stok produk tidak mencukupi", Toast.LENGTH_SHORT).show();
            }
        };

        favoriteAdapter = new ProductAdapter(this, quickAddListener);
        binding.rvProducts.setLayoutManager(
                new LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false));
        binding.rvProducts.setAdapter(favoriteAdapter);

        decorAdapter = new ProductAdapter(this, quickAddListener);
        binding.rvDecorToys.setLayoutManager(
                new LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false));
        binding.rvDecorToys.setAdapter(decorAdapter);

        galleryAdapter = new GalleryAdapter(new ArrayList<>(), item -> {
            Intent intent = new Intent(requireContext(), StoreProfileActivity.class);
            intent.putExtra(StoreProfileActivity.EXTRA_STORE_ID, item.storeId);
            startActivity(intent);
        });
        binding.rvGalleries.setLayoutManager(
                new LinearLayoutManager(requireContext(), LinearLayoutManager.HORIZONTAL, false));
        binding.rvGalleries.setAdapter(galleryAdapter);
    }

    private void setupInteractions() {
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnSearchBar);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnTopBag);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnTopChat);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnQuickScanBadge);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.catAnyaman);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.catMainan);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.catHiasan);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.catGaleri);

        binding.btnSearchBar.setOnClickListener(v -> openSearch(null));

        // Top-left icon: Saved Cart
        binding.btnTopBag.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), CartActivity.class)));

        // Top-right icon: Chat with Seller or System
        binding.btnTopChat.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), ChatListActivity.class)));

        // Inline QR Scan button
        binding.btnQuickScanBadge.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), SmartScanActivity.class)));

        binding.catAnyaman.setOnClickListener(v -> openSearch("Anyaman"));
        binding.catMainan.setOnClickListener(v -> openSearch("Mainan"));
        binding.catHiasan.setOnClickListener(v -> openSearch("Hiasan"));
        binding.catGaleri.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), GalleryDirectoryActivity.class)));

        binding.tvSeeAllFavorite.setOnClickListener(v -> openSearch(null));
        binding.tvSeeAllGalleries.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), GalleryDirectoryActivity.class)));
        binding.tvSeeAllDecor.setOnClickListener(v -> openSearch("Hiasan"));
    }

    private void openSearch(String query) {
        Intent intent = new Intent(requireContext(), SearchActivity.class);
        if (query != null) {
            intent.putExtra(SearchActivity.EXTRA_INITIAL_QUERY, query);
        }
        startActivity(intent);
    }

    private void refreshBuyerCatalog() {
        List<Product> rawProducts = repository.getAllProducts();
        List<Product> favoriteProducts = new ArrayList<>();
        List<Product> decorProducts = new ArrayList<>();
        java.util.Set<String> seenProductIds = new java.util.HashSet<>();

        if (rawProducts != null) {
            for (Product p : rawProducts) {
                if (p == null || p.getId() == null || !seenProductIds.add(p.getId())) continue;
                favoriteProducts.add(p);

                String cat = (p.getCategory() != null ? p.getCategory() : "").toLowerCase(java.util.Locale.ROOT);
                String title = (p.getName() != null ? p.getName() : "").toLowerCase(java.util.Locale.ROOT);
                if (cat.contains("mainan") || cat.contains("dekorasi") || cat.contains("hiasan")
                        || title.contains("mainan") || title.contains("dekorasi") || title.contains("hiasan")) {
                    decorProducts.add(p);
                }
            }
        }

        favoriteAdapter.setProducts(favoriteProducts);
        binding.rvProducts.setVisibility(favoriteProducts.isEmpty() ? View.GONE : View.VISIBLE);
        binding.tvEmptyProducts.setVisibility(favoriteProducts.isEmpty() ? View.VISIBLE : View.GONE);

        decorAdapter.setProducts(decorProducts);
        binding.rvDecorToys.setVisibility(decorProducts.isEmpty() ? View.GONE : View.VISIBLE);

        List<Store> rawStores = repository.getAllStores();
        List<GalleryAdapter.GalleryItem> galleryItems = new ArrayList<>();
        java.util.Set<String> seenStoreIds = new java.util.HashSet<>();
        if (rawStores != null) {
            for (Store s : rawStores) {
                if (s == null || s.getId() == null || !seenStoreIds.add(s.getId())) continue;
                galleryItems.add(new GalleryAdapter.GalleryItem(
                        s.getId(),
                        s.getName(),
                        s.getCategory(),
                        String.format(java.util.Locale.US, "%.1f km • ★ %.1f", s.getDistanceKm(), s.getRating()),
                        s.getAvatarUri()
                ));
            }
        }
        if (galleryAdapter != null) {
            galleryAdapter.setItems(galleryItems);
        }
        binding.rvGalleries.setVisibility(galleryItems.isEmpty() ? View.GONE : View.VISIBLE);
        binding.tvEmptyGalleries.setVisibility(galleryItems.isEmpty() ? View.VISIBLE : View.GONE);

        if (com.warungka.app.BuildConfig.DEBUG) {
            com.warungka.app.utils.AppLogger.d("HomeCatalog",
                    "favorite_count=" + favoriteProducts.size()
                            + ", category_count=" + decorProducts.size()
                            + ", shops_count=" + galleryItems.size()
                            + ", is_fallback=false");
        }
    }

    private void startSkeletonLoading() {
        binding.layoutSkeleton.getRoot().setVisibility(View.VISIBLE);
        binding.layoutHomeContent.setVisibility(View.GONE);
        skeletonAnimator = LiquidGlassAnimator.startSkeletonPulse(binding.layoutSkeleton.getRoot());

        refreshBuyerCatalog();
        syncRemoteCatalog();

        handler.postDelayed(() -> {
            if (binding == null) return;
            if (skeletonAnimator != null) skeletonAnimator.cancel();

            binding.layoutSkeleton.getRoot().animate()
                    .alpha(0f)
                    .setDuration(200L)
                    .withEndAction(() -> {
                        if (binding == null) return;
                        binding.layoutSkeleton.getRoot().setVisibility(View.GONE);
                        binding.layoutHomeContent.setAlpha(0f);
                        binding.layoutHomeContent.setVisibility(View.VISIBLE);
                        binding.layoutHomeContent.animate()
                                .alpha(1f)
                                .setDuration(260L)
                                .start();
                    })
                    .start();
        }, SKELETON_DURATION_MS);
    }

    private void syncRemoteCatalog() {
        if (repository == null || !isAdded()) return;
        String jwt = new SessionManager(requireContext()).getSupabaseAccessToken();
        com.warungka.app.data.network.SupabaseDataClient.syncPublicCatalog(
                repository, jwt, (ok, msg) -> {
                    if (ok && isAdded() && binding != null) {
                        refreshBuyerCatalog();
                    }
                });
    }

    @Override
    public void onProductClick(Product product) {
        Intent intent = new Intent(requireContext(), ProductDetailActivity.class);
        intent.putExtra(ProductDetailActivity.EXTRA_PRODUCT_ID, product.getId());
        intent.putExtra(ProductDetailActivity.EXTRA_VIEWER_MODE, ProductDetailActivity.MODE_BUYER);
        startActivity(intent);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        handler.removeCallbacksAndMessages(null);
        if (skeletonAnimator != null) skeletonAnimator.cancel();
        binding = null;
    }
}
