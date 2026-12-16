package com.warungka.app.ui.main;

import android.content.Context;
import android.content.Intent;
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
import com.warungka.app.model.Product;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.ui.product.ProductDetailActivity;
import com.warungka.app.utils.CurrencyFormatter;
import com.warungka.app.utils.LiquidGlassAnimator;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class SearchActivity extends AppCompatActivity {

    public static final String EXTRA_INITIAL_QUERY = "extra_initial_query";

    private ActivitySearchBinding binding;
    private List<Product> indexedProducts = new ArrayList<>();
    private SearchGridAdapter gridAdapter;
    private final List<String> popularKeywords = Arrays.asList(
            "Meja", "Anyaman", "Payung", "Mendong", "Kayu", "Hiasan"
    );

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySearchBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        indexedProducts = WarungKaRepository.getInstance(this).getAllProducts();

        setupGrid();
        setupSearchInput();

        String initialQuery = getIntent().getStringExtra(EXTRA_INITIAL_QUERY);
        if (!TextUtils.isEmpty(initialQuery)) {
            binding.etSearchQuery.setText(initialQuery);
            binding.etSearchQuery.setSelection(initialQuery.length());
            performSearch(initialQuery);
        } else {
            showDefaultRecommendations();
        }
    }

    private void setupGrid() {
        gridAdapter = new SearchGridAdapter();
        binding.rvSearchResults.setLayoutManager(new GridLayoutManager(this, 2));
        binding.rvSearchResults.setAdapter(gridAdapter);
    }

    private void setupSearchInput() {
        LiquidGlassAnimator.attachGlassFocusEffect(binding.etSearchQuery, binding.containerSearchInput);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackSearch);
        binding.btnBackSearch.setOnClickListener(v -> finish());

        binding.btnClearQuery.setOnClickListener(v -> {
            binding.etSearchQuery.setText("");
            showDefaultRecommendations();
        });

        binding.etSearchQuery.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                String query = s.toString().trim();
                binding.btnClearQuery.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
                if (query.isEmpty()) {
                    showDefaultRecommendations();
                } else {
                    performSearch(query);
                }
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });

        binding.etSearchQuery.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                hideKeyboard();
                String query = binding.etSearchQuery.getText() != null
                        ? binding.etSearchQuery.getText().toString().trim() : "";
                if (!query.isEmpty()) {
                    performSearch(query);
                }
                return true;
            }
            return false;
        });

        binding.etSearchQuery.requestFocus();
    }

    private void showDefaultRecommendations() {
        binding.tvKeywordHeader.setText("Kata Kunci Populer");
        binding.tvResultHeader.setText("Produk Rekomendasi");
        renderKeywordChips(popularKeywords);
        gridAdapter.setProducts(indexedProducts);
        binding.tvNoResults.setVisibility(View.GONE);
        binding.rvSearchResults.setVisibility(View.VISIBLE);
    }

    private void performSearch(String rawQuery) {
        String q = rawQuery.toLowerCase(Locale.ROOT);
        List<Product> matched = new ArrayList<>();
        List<String> suggestions = new ArrayList<>();

        for (Product product : indexedProducts) {
            String name = product.getName() != null ? product.getName().toLowerCase(Locale.ROOT) : "";
            String cat = product.getCategory() != null ? product.getCategory().toLowerCase(Locale.ROOT) : "";
            if (name.contains(q) || cat.contains(q)) {
                matched.add(product);
                if (suggestions.size() < 5 && product.getName() != null) {
                    suggestions.add(product.getName());
                }
            }
        }

        binding.tvKeywordHeader.setText("Saran Pencarian");
        renderKeywordChips(suggestions.isEmpty() ? popularKeywords : suggestions);
        binding.tvResultHeader.setText("Hasil untuk \"" + rawQuery + "\" (" + matched.size() + ")");

        if (matched.isEmpty()) {
            binding.rvSearchResults.setVisibility(View.GONE);
            binding.tvNoResults.setVisibility(View.VISIBLE);
            binding.tvNoResults.setText("Tidak ada produk untuk \"" + rawQuery + "\"");
        } else {
            binding.tvNoResults.setVisibility(View.GONE);
            binding.rvSearchResults.setVisibility(View.VISIBLE);
            gridAdapter.setProducts(matched);
        }
    }

    private void renderKeywordChips(List<String> labels) {
        binding.layoutSuggestChips.removeAllViews();
        float density = getResources().getDisplayMetrics().density;

        for (String label : labels) {
            TextView chip = new TextView(this);
            chip.setText(label);
            chip.setTextSize(12f);
            chip.setGravity(Gravity.CENTER);
            chip.setBackgroundResource(R.drawable.bg_pill_input_selector);
            chip.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.emerald_soft));
            chip.setTextColor(ContextCompat.getColor(this, R.color.emerald_primary));
            chip.setPadding((int) (14 * density), 0, (int) (14 * density), 0);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, (int) (32 * density));
            lp.setMarginEnd((int) (8 * density));
            chip.setLayoutParams(lp);

            LiquidGlassAnimator.attachLiquidPressEffect(chip);
            chip.setOnClickListener(v -> {
                binding.etSearchQuery.setText(label);
                binding.etSearchQuery.setSelection(label.length());
                hideKeyboard();
            });
            binding.layoutSuggestChips.addView(chip);
        }
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null && binding.etSearchQuery != null) {
            imm.hideSoftInputFromWindow(binding.etSearchQuery.getWindowToken(), 0);
        }
    }

    private class SearchGridAdapter extends RecyclerView.Adapter<SearchGridAdapter.GridVH> {
        private final List<Product> items = new ArrayList<>();

        void setProducts(List<Product> list) {
            items.clear();
            if (list != null) items.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public GridVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            ItemProductGridBinding itemBinding = ItemProductGridBinding.inflate(
                    LayoutInflater.from(parent.getContext()), parent, false);
            return new GridVH(itemBinding);
        }

        @Override
        public void onBindViewHolder(@NonNull GridVH holder, int position) {
            holder.bind(items.get(position));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class GridVH extends RecyclerView.ViewHolder {
            private final ItemProductGridBinding itemBinding;

            GridVH(@NonNull ItemProductGridBinding itemBinding) {
                super(itemBinding.getRoot());
                this.itemBinding = itemBinding;
            }

            void bind(Product product) {
                itemBinding.tvProductName.setText(product.getName());
                itemBinding.tvCategory.setText(product.getCategory());
                itemBinding.tvProductPrice.setText(CurrencyFormatter.formatRupiah(product.getPrice()));

                int cornerPx = (int) (12f * getResources().getDisplayMetrics().density);
                Glide.with(SearchActivity.this)
                        .load("file:///android_asset/images/" + product.getImageUrl())
                        .transform(new RoundedCorners(cornerPx))
                        .error(R.drawable.ic_logo_warungka)
                        .into(itemBinding.imgProduct);

                LiquidGlassAnimator.attachLiquidPressEffect(itemBinding.cardProductGrid);
                LiquidGlassAnimator.attachLiquidPressEffect(itemBinding.btnQuickAdd);

                itemBinding.getRoot().setOnClickListener(v -> {
                    Intent intent = new Intent(SearchActivity.this, ProductDetailActivity.class);
                    intent.putExtra(ProductDetailActivity.EXTRA_PRODUCT_ID, product.getId());
                    startActivity(intent);
                });

                itemBinding.btnQuickAdd.setOnClickListener(v -> {
                    WarungKaRepository.getInstance(SearchActivity.this).addToCart(product, 1, "");
                    Toast.makeText(SearchActivity.this,
                            product.getName() + " ditambahkan ke keranjang", Toast.LENGTH_SHORT).show();
                });
            }
        }
    }
}
