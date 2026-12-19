package com.warungka.app.ui.main;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.warungka.app.R;
import com.warungka.app.databinding.ActivitySearchBinding;
import com.warungka.app.databinding.ItemProductGridBinding;
import com.warungka.app.databinding.ItemStoreDirectoryCardBinding;
import com.warungka.app.model.Product;
import com.warungka.app.model.Store;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.ui.product.ProductDetailActivity;
import com.warungka.app.utils.CurrencyFormatter;
import com.warungka.app.utils.ImagePathUtils;
import com.warungka.app.utils.LiquidGlassAnimator;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Multi-entity Search Activity (Java + XML):
 * - Filter chips: Semua | Toko | Produk
 * - Multi-view-type RecyclerView (Store cards span full width; Product cards span 2 columns)
 * - Entity-aware suggestion chips navigate directly to StoreProfileActivity or ProductDetailActivity.
 */
public class SearchActivity extends AppCompatActivity {

    public static final String EXTRA_INITIAL_QUERY = "extra_initial_query";
    public static final String EXTRA_INITIAL_FILTER = "extra_initial_filter";

    public static final int FILTER_ALL = 0;
    public static final int FILTER_STORE = 1;
    public static final int FILTER_PRODUCT = 2;

    private static final int VIEW_TYPE_STORE = 1;
    private static final int VIEW_TYPE_PRODUCT = 2;

    private ActivitySearchBinding binding;
    private WarungKaRepository repository;
    private List<Product> indexedProducts = new ArrayList<>();
    private List<Store> indexedStores = new ArrayList<>();
    private final Map<String, Integer> activeProductCounts = new HashMap<>();
    private SearchMultiAdapter multiAdapter;
    private int selectedFilter = FILTER_ALL;
    private String currentQuery = "";

    private final List<String> popularKeywords = Arrays.asList(
            "Meja", "Anyaman", "Payung", "Mendong", "Kayu", "Hiasan"
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySearchBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repository = WarungKaRepository.getInstance(this);
        loadIndex();

        selectedFilter = getIntent().getIntExtra(EXTRA_INITIAL_FILTER, FILTER_ALL);
        setupGrid();
        setupFilterChips();
        setupSearchInput();

        String initialQuery = getIntent().getStringExtra(EXTRA_INITIAL_QUERY);
        if (!TextUtils.isEmpty(initialQuery)) {
            currentQuery = initialQuery.trim();
            binding.etSearchQuery.setText(currentQuery);
            binding.etSearchQuery.setSelection(currentQuery.length());
            performSearch(currentQuery);
        } else {
            showDefaultRecommendations();
        }
    }

    private void loadIndex() {
        indexedProducts = repository.getAllProducts();
        indexedStores = repository.getAllStores();
        Collections.sort(indexedStores, (a, b) -> {
            int openCmp = Boolean.compare(b.isOpen(), a.isOpen());
            if (openCmp != 0) return openCmp;
            int ratingCmp = Double.compare(b.getRating(), a.getRating());
            if (ratingCmp != 0) return ratingCmp;
            return Double.compare(a.getDistanceKm(), b.getDistanceKm());
        });
        activeProductCounts.clear();
        for (Store s : indexedStores) {
            activeProductCounts.put(s.getId(), repository.getProductsByStore(s.getId()).size());
        }
    }

    private void setupGrid() {
        multiAdapter = new SearchMultiAdapter();
        GridLayoutManager glm = new GridLayoutManager(this, 2);
        glm.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override
            public int getSpanSize(int position) {
                return multiAdapter.getItemViewType(position) == VIEW_TYPE_STORE ? 2 : 1;
            }
        });
        binding.rvSearchResults.setLayoutManager(glm);
        binding.rvSearchResults.setAdapter(multiAdapter);
    }

    private void setupFilterChips() {
        updateFilterChipStyles();
        binding.chipFilterAll.setOnClickListener(v -> {
            selectedFilter = FILTER_ALL;
            updateFilterChipStyles();
            refreshResults();
        });
        binding.chipFilterStore.setOnClickListener(v -> {
            selectedFilter = FILTER_STORE;
            updateFilterChipStyles();
            refreshResults();
        });
        binding.chipFilterProduct.setOnClickListener(v -> {
            selectedFilter = FILTER_PRODUCT;
            updateFilterChipStyles();
            refreshResults();
        });
    }

    private void updateFilterChipStyles() {
        styleFilterChip(binding.chipFilterAll, selectedFilter == FILTER_ALL);
        styleFilterChip(binding.chipFilterStore, selectedFilter == FILTER_STORE);
        styleFilterChip(binding.chipFilterProduct, selectedFilter == FILTER_PRODUCT);
    }

    private void styleFilterChip(TextView chip, boolean active) {
        if (active) {
            chip.setBackgroundResource(R.drawable.bg_liquid_button_pill);
            chip.setBackgroundTintList(null);
            chip.setTextColor(Color.WHITE);
        } else {
            chip.setBackgroundResource(R.drawable.bg_pill_input_selector);
            chip.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.chip_bg));
            chip.setTextColor(ContextCompat.getColor(this, R.color.charcoal_text));
        }
    }

    private void setupSearchInput() {
        LiquidGlassAnimator.attachGlassFocusEffect(binding.etSearchQuery, binding.containerSearchInput);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackSearch);
        binding.btnBackSearch.setOnClickListener(v -> finish());

        binding.btnClearQuery.setOnClickListener(v -> {
            currentQuery = "";
            binding.etSearchQuery.setText("");
            showDefaultRecommendations();
        });

        binding.etSearchQuery.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void afterTextChanged(Editable s) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                currentQuery = s.toString().trim();
                binding.btnClearQuery.setVisibility(currentQuery.isEmpty() ? View.GONE : View.VISIBLE);
                refreshResults();
            }
        });

        binding.etSearchQuery.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                hideKeyboard();
                refreshResults();
                return true;
            }
            return false;
        });

        binding.etSearchQuery.requestFocus();
    }

    private void refreshResults() {
        if (currentQuery.isEmpty()) {
            showDefaultRecommendations();
        } else {
            performSearch(currentQuery);
        }
    }

    private void showDefaultRecommendations() {
        binding.tvKeywordHeader.setText("Kata Kunci Populer");
        List<SuggestionItem> defaultSuggestions = new ArrayList<>();
        for (String kw : popularKeywords) {
            defaultSuggestions.add(SuggestionItem.keyword(kw));
        }
        renderSuggestionChips(defaultSuggestions);

        List<SearchResultItem> results = new ArrayList<>();
        if (selectedFilter == FILTER_ALL) {
            int maxStores = Math.min(indexedStores.size(), 2);
            for (int i = 0; i < maxStores; i++) {
                results.add(SearchResultItem.ofStore(indexedStores.get(i)));
            }
            for (Product p : indexedProducts) {
                results.add(SearchResultItem.ofProduct(p));
            }
            binding.tvResultHeader.setText("Toko & Produk Rekomendasi");
        } else if (selectedFilter == FILTER_STORE) {
            for (Store s : indexedStores) {
                results.add(SearchResultItem.ofStore(s));
            }
            binding.tvResultHeader.setText("Toko Rekomendasi (" + results.size() + ")");
        } else {
            for (Product p : indexedProducts) {
                results.add(SearchResultItem.ofProduct(p));
            }
            binding.tvResultHeader.setText("Produk Rekomendasi (" + results.size() + ")");
        }

        displayResults(results, "Belum ada rekomendasi untuk filter ini.");
    }

    private void performSearch(String rawQuery) {
        String q = rawQuery.toLowerCase(Locale.ROOT);
        List<SearchResultItem> results = new ArrayList<>();
        List<SuggestionItem> suggestions = new ArrayList<>();

        if (selectedFilter == FILTER_ALL || selectedFilter == FILTER_STORE) {
            for (Store store : indexedStores) {
                String name = store.getName() != null ? store.getName().toLowerCase(Locale.ROOT) : "";
                String cat = store.getCategory() != null ? store.getCategory().toLowerCase(Locale.ROOT) : "";
                String addr = store.getAddress() != null ? store.getAddress().toLowerCase(Locale.ROOT) : "";
                if (name.contains(q) || cat.contains(q) || addr.contains(q)) {
                    results.add(SearchResultItem.ofStore(store));
                    if (suggestions.size() < 3) {
                        suggestions.add(SuggestionItem.store(store.getId(), store.getName()));
                    }
                }
            }
        }

        if (selectedFilter == FILTER_ALL || selectedFilter == FILTER_PRODUCT) {
            for (Product product : indexedProducts) {
                String name = product.getName() != null ? product.getName().toLowerCase(Locale.ROOT) : "";
                String cat = product.getCategory() != null ? product.getCategory().toLowerCase(Locale.ROOT) : "";
                String storeName = product.getStoreName() != null ? product.getStoreName().toLowerCase(Locale.ROOT) : "";
                if (name.contains(q) || cat.contains(q) || storeName.contains(q)) {
                    results.add(SearchResultItem.ofProduct(product));
                    if (suggestions.size() < 6 && product.getName() != null) {
                        suggestions.add(SuggestionItem.product(product.getId(), product.getName()));
                    }
                }
            }
        }

        binding.tvKeywordHeader.setText("Saran Pencarian");
        if (suggestions.isEmpty()) {
            List<SuggestionItem> fallback = new ArrayList<>();
            for (String kw : popularKeywords) fallback.add(SuggestionItem.keyword(kw));
            renderSuggestionChips(fallback);
        } else {
            renderSuggestionChips(suggestions);
        }

        String filterLabel = selectedFilter == FILTER_STORE ? "Toko"
                : (selectedFilter == FILTER_PRODUCT ? "Produk" : "Semua");
        binding.tvResultHeader.setText("Hasil " + filterLabel + " untuk \"" + rawQuery + "\" (" + results.size() + ")");
        displayResults(results, "Tidak ada hasil " + filterLabel.toLowerCase(Locale.ROOT) + " untuk \"" + rawQuery + "\"");
    }

    private void displayResults(List<SearchResultItem> results, String emptyText) {
        if (results.isEmpty()) {
            binding.rvSearchResults.setVisibility(View.GONE);
            binding.tvNoResults.setVisibility(View.VISIBLE);
            binding.tvNoResults.setText(emptyText);
        } else {
            binding.tvNoResults.setVisibility(View.GONE);
            binding.rvSearchResults.setVisibility(View.VISIBLE);
            multiAdapter.setItems(results);
        }
    }

    private void renderSuggestionChips(List<SuggestionItem> items) {
        binding.layoutSuggestChips.removeAllViews();
        float density = getResources().getDisplayMetrics().density;

        for (SuggestionItem item : items) {
            TextView chip = new TextView(this);
            String prefix = item.type == SuggestionItem.TYPE_STORE ? "Toko: " : "";
            chip.setText(prefix + item.label);
            chip.setTextSize(12f);
            chip.setGravity(Gravity.CENTER);
            chip.setBackgroundResource(R.drawable.bg_pill_input_selector);
            chip.setBackgroundTintList(ContextCompat.getColorStateList(this,
                    item.type == SuggestionItem.TYPE_STORE ? R.color.chip_bg : R.color.emerald_soft));
            chip.setTextColor(ContextCompat.getColor(this,
                    item.type == SuggestionItem.TYPE_STORE ? R.color.charcoal_text : R.color.emerald_primary));
            chip.setPadding((int) (14 * density), 0, (int) (14 * density), 0);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, (int) (32 * density));
            lp.setMarginEnd((int) (8 * density));
            chip.setLayoutParams(lp);

            LiquidGlassAnimator.attachLiquidPressEffect(chip);
            chip.setOnClickListener(v -> {
                hideKeyboard();
                if (item.type == SuggestionItem.TYPE_STORE) {
                    openStore(item.entityId);
                } else if (item.type == SuggestionItem.TYPE_PRODUCT) {
                    openProduct(item.entityId);
                } else {
                    currentQuery = item.label;
                    binding.etSearchQuery.setText(item.label);
                    binding.etSearchQuery.setSelection(item.label.length());
                    performSearch(item.label);
                }
            });
            binding.layoutSuggestChips.addView(chip);
        }
    }

    private void openStore(String storeId) {
        Intent intent = new Intent(this, StoreProfileActivity.class);
        intent.putExtra(StoreProfileActivity.EXTRA_STORE_ID, storeId);
        intent.putExtra(StoreProfileActivity.EXTRA_VIEWER_MODE, StoreProfileActivity.MODE_BUYER);
        startActivity(intent);
    }

    private void openProduct(String productId) {
        Intent intent = new Intent(this, ProductDetailActivity.class);
        intent.putExtra(ProductDetailActivity.EXTRA_PRODUCT_ID, productId);
        intent.putExtra(ProductDetailActivity.EXTRA_VIEWER_MODE, ProductDetailActivity.MODE_BUYER);
        startActivity(intent);
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null && binding.etSearchQuery != null) {
            imm.hideSoftInputFromWindow(binding.etSearchQuery.getWindowToken(), 0);
        }
    }

    private static class SuggestionItem {
        static final int TYPE_KEYWORD = 0;
        static final int TYPE_STORE = 1;
        static final int TYPE_PRODUCT = 2;

        final int type;
        final String entityId;
        final String label;

        private SuggestionItem(int type, String entityId, String label) {
            this.type = type;
            this.entityId = entityId;
            this.label = label;
        }

        static SuggestionItem keyword(String label) { return new SuggestionItem(TYPE_KEYWORD, null, label); }
        static SuggestionItem store(String id, String name) { return new SuggestionItem(TYPE_STORE, id, name); }
        static SuggestionItem product(String id, String name) { return new SuggestionItem(TYPE_PRODUCT, id, name); }
    }

    private static class SearchResultItem {
        final int viewType;
        final Store store;
        final Product product;

        private SearchResultItem(int viewType, Store store, Product product) {
            this.viewType = viewType;
            this.store = store;
            this.product = product;
        }

        static SearchResultItem ofStore(Store store) {
            return new SearchResultItem(VIEW_TYPE_STORE, store, null);
        }

        static SearchResultItem ofProduct(Product product) {
            return new SearchResultItem(VIEW_TYPE_PRODUCT, null, product);
        }
    }

    private class SearchMultiAdapter extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        private final List<SearchResultItem> items = new ArrayList<>();

        void setItems(List<SearchResultItem> list) {
            items.clear();
            if (list != null) items.addAll(list);
            notifyDataSetChanged();
        }

        @Override
        public int getItemViewType(int position) {
            return items.get(position).viewType;
        }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            LayoutInflater inflater = LayoutInflater.from(parent.getContext());
            if (viewType == VIEW_TYPE_STORE) {
                return new StoreVH(ItemStoreDirectoryCardBinding.inflate(inflater, parent, false));
            }
            return new ProductVH(ItemProductGridBinding.inflate(inflater, parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
            SearchResultItem item = items.get(position);
            if (holder instanceof StoreVH && item.store != null) {
                ((StoreVH) holder).bind(item.store);
            } else if (holder instanceof ProductVH && item.product != null) {
                ((ProductVH) holder).bind(item.product);
            }
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class StoreVH extends RecyclerView.ViewHolder {
            private final ItemStoreDirectoryCardBinding b;

            StoreVH(@NonNull ItemStoreDirectoryCardBinding b) {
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
                        ? ContextCompat.getColor(SearchActivity.this, R.color.emerald_primary)
                        : 0xFF6B7280);

                String banner = !TextUtils.isEmpty(store.getBannerUri())
                        ? store.getBannerUri()
                        : "file:///android_asset/images/banner_home_kriya.jfif";
                Glide.with(SearchActivity.this)
                        .load(ImagePathUtils.resolve(banner))
                        .centerCrop()
                        .error(R.drawable.ic_logo_warungka)
                        .into(b.imgStoreCardBanner);

                Glide.with(SearchActivity.this)
                        .load(ImagePathUtils.resolve(store.getAvatarUri()))
                        .circleCrop()
                        .error(R.drawable.ic_store)
                        .into(b.imgStoreCardLogo);

                LiquidGlassAnimator.attachLiquidPressEffect(b.cardStoreDirectory);
                LiquidGlassAnimator.attachLiquidPressEffect(b.btnVisitStoreCard);
                b.cardStoreDirectory.setOnClickListener(v -> openStore(store.getId()));
                b.btnVisitStoreCard.setOnClickListener(v -> openStore(store.getId()));
            }
        }

        class ProductVH extends RecyclerView.ViewHolder {
            private final ItemProductGridBinding itemBinding;

            ProductVH(@NonNull ItemProductGridBinding itemBinding) {
                super(itemBinding.getRoot());
                this.itemBinding = itemBinding;
            }

            void bind(Product product) {
                itemBinding.tvProductName.setText(product.getName());
                itemBinding.tvCategory.setText(product.getCategory());
                itemBinding.tvProductPrice.setText(CurrencyFormatter.formatRupiah(product.getPrice()));

                int cornerPx = (int) (12f * getResources().getDisplayMetrics().density);
                Glide.with(SearchActivity.this)
                        .load(ImagePathUtils.resolve(product.getImageUrl()))
                        .transform(new RoundedCorners(cornerPx))
                        .error(R.drawable.ic_logo_warungka)
                        .into(itemBinding.imgProduct);

                LiquidGlassAnimator.attachLiquidPressEffect(itemBinding.cardProductGrid);
                LiquidGlassAnimator.attachLiquidPressEffect(itemBinding.btnQuickAdd);

                itemBinding.getRoot().setOnClickListener(v -> openProduct(product.getId()));
                itemBinding.btnQuickAdd.setOnClickListener(v -> {
                    boolean added = repository.addToCart(product, 1, "");
                    Toast.makeText(SearchActivity.this,
                            added ? (product.getName() + " ditambahkan ke keranjang")
                                    : "Stok produk tidak mencukupi",
                            Toast.LENGTH_SHORT).show();
                });
            }
        }
    }
}
