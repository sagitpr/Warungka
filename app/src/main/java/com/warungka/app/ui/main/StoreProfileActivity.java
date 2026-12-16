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
import com.warungka.app.model.Product;
import com.warungka.app.model.Store;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.ui.product.ProductDetailActivity;
import com.warungka.app.utils.CurrencyFormatter;
import com.warungka.app.utils.LiquidGlassAnimator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class StoreProfileActivity extends AppCompatActivity {

    public static final String EXTRA_STORE_ID = "extra_store_id";

    private static final int TAB_TOKO = 0;
    private static final int TAB_PRODUK = 1;
    private static final int TAB_KATEGORI = 2;

    private enum SortMode { POPULER, TERBARU, TERLARIS, HARGA }

    private ActivityStoreProfileBinding binding;
    private WarungKaRepository repository;
    private Store store;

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

        String storeId = getIntent().getStringExtra(EXTRA_STORE_ID);
        if (storeId == null) storeId = "st-1";

        store = repository.getStoreById(storeId);
        if (store == null) {
            store = new Store("st-1", "Galeri Kriya Bu Siti", "Anyaman & Mainan Lokal",
                    0.3, 4.9, 1240, true, false, "Diskon Rp 15.000");
        }

        storeProducts.clear();
        storeProducts.addAll(repository.getProductsByStore(store.getId()));

        bindStoreInfo();
        setupTabs();
        setupProductGrid();
        setupRecommendations();
        setupCategories();
        setupVouchers();
        setupInteractions();
        setSortMode(SortMode.POPULER);
    }

    // ==================== HEADER ====================

    private void bindStoreInfo() {
        int corner = dp(16);
        String banner = "file:///android_asset/images/banner_home_kriya.jfif";
        Glide.with(this).load(banner).centerCrop().into(binding.imgStoreBanner);
        Glide.with(this).load(banner)
                .transform(new RoundedCorners(corner))
                .centerCrop()
                .into(binding.imgGalleryBanner);
        Glide.with(this)
                .load("file:///android_asset/images/Kustomi_produk.png")
                .circleCrop()
                .error(R.drawable.ic_store)
                .into(binding.imgStoreAvatar);

        binding.tvStoreName.setText(store.getName());
        binding.tvStoreStats.setText("★ " + store.getRating() + " | " + formatFollowers(store.getFollowers()) + " Pengikut");
        binding.tvStoreVisitors.setText("Dikunjungi 10RB+ ›");
        binding.tvArtisanName.setText(store.getName().replace("Galeri Kriya ", "") + " — Pengrajin " + store.getCategory());
        binding.tvArtisanDesc.setText("Galeri kriya keluarga yang memproduksi "
                + store.getCategory().toLowerCase(Locale.ROOT)
                + " secara handmade. Setiap karya dibuat langsung oleh perajin lokal Tasikmalaya dengan bahan alami pilihan.");
        binding.tvGalleryLocation.setText("Jl. Cihideung, Tasikmalaya • " + store.getDistanceKm() + " km dari lokasi Anda");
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
        String[] titles = {"Toko", "Produk", "Kategori"};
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
        binding.rvStoreCategories.setVisibility(position == TAB_KATEGORI ? View.VISIBLE : View.GONE);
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
        binding.layoutVoucherList.removeAllViews();
        addVoucherRow("Rp15.000", "Min. Rp50rb", "Voucher Toko", "Berlaku untuk semua karya galeri", store.getActiveVoucher());
        addVoucherRow("Gratis", "Min. Rp100rb", "Gratis Ongkir", "Pengiriman lokal Tasikmalaya", "v-ongkir-" + store.getId());
    }

    private void addVoucherRow(String amount, String min, String title, String sub, String voucherId) {
        ItemStoreVoucherBinding row = ItemStoreVoucherBinding.inflate(getLayoutInflater(), binding.layoutVoucherList, false);
        row.tvVoucherAmount.setText(amount);
        row.tvVoucherMin.setText(min);
        row.tvVoucherTitle.setText(title);
        row.tvVoucherSub.setText(sub);
        row.btnClaimVoucherRow.setOnClickListener(v -> {
            repository.claimVoucher(voucherId, title + " " + amount, 15000, 50000, title);
            row.btnClaimVoucherRow.setText("Diklaim ✓");
            row.btnClaimVoucherRow.setEnabled(false);
            Toast.makeText(this, "Voucher berhasil diklaim!", Toast.LENGTH_SHORT).show();
        });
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
            boolean followed = repository.toggleFollowStore(store.getId());
            Store refreshed = repository.getStoreById(store.getId());
            if (refreshed != null) store = refreshed;
            updateFollowButton();
            binding.tvStoreStats.setText("★ " + store.getRating() + " | "
                    + formatFollowers(store.getFollowers()) + " Pengikut");
            Toast.makeText(this, followed ? "Berhasil mengikuti toko" : "Berhenti mengikuti toko", Toast.LENGTH_SHORT).show();
        });

        binding.btnChatStore.setOnClickListener(v -> {
            Intent intent = new Intent(this, ChatRoomActivity.class);
            intent.putExtra(ChatRoomActivity.EXTRA_STORE_ID, store.getId());
            intent.putExtra(ChatRoomActivity.EXTRA_STORE_NAME, store.getName());
            startActivity(intent);
        });

        binding.btnStoreVideo.setOnClickListener(v -> {
            Intent intent = new Intent(this, MainActivity.class);
            intent.putExtra(MainActivity.EXTRA_INITIAL_TAB, 2);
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
                    Toast.makeText(this, "Alamat galeri: Jl. Cihideung, Tasikmalaya", Toast.LENGTH_LONG).show();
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
                Toast.makeText(this, "Toko ini dikunjungi lebih dari 10 ribu pembeli", Toast.LENGTH_SHORT).show());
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

                long original = Math.round((product.getPrice() * 1.15) / 1000.0) * 1000;
                b.tvStoreProductOriginal.setText(CurrencyFormatter.formatRupiah(original));
                b.tvStoreProductOriginal.setPaintFlags(
                        b.tvStoreProductOriginal.getPaintFlags() | Paint.STRIKE_THRU_TEXT_FLAG);

                int discount = (int) Math.round((1 - product.getPrice() / (double) original) * 100);
                b.tvStoreProductBadge.setText(product.getSoldCount() >= 200 ? "TERLARIS" : "-" + discount + "%");

                double rating = product.getRating() > 0 ? product.getRating() : 4.8;
                b.tvStoreProductMeta.setText("★ " + rating + " • " + product.getSoldCount() + " terjual");

                Glide.with(StoreProfileActivity.this)
                        .load("file:///android_asset/images/" + product.getImageUrl())
                        .centerCrop()
                        .error(R.drawable.ic_logo_warungka)
                        .into(b.imgStoreProduct);

                b.getRoot().setOnClickListener(v -> {
                    Intent intent = new Intent(StoreProfileActivity.this, ProductDetailActivity.class);
                    intent.putExtra(ProductDetailActivity.EXTRA_PRODUCT_ID, product.getId());
                    startActivity(intent);
                });
            }
        }
    }
}
