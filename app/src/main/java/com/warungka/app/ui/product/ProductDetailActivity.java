package com.warungka.app.ui.product;

import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;

import com.bumptech.glide.Glide;
import com.warungka.app.R;
import com.warungka.app.databinding.ActivityProductDetailBinding;
import com.warungka.app.model.Product;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.ui.checkout.CheckoutActivity;
import com.warungka.app.ui.main.ChatRoomActivity;
import com.warungka.app.ui.main.StoreProfileActivity;
import com.warungka.app.utils.CurrencyFormatter;
import com.warungka.app.utils.LiquidGlassAnimator;

public class ProductDetailActivity extends AppCompatActivity {

    public static final String EXTRA_PRODUCT_ID = "extra_product_id";

    private ActivityProductDetailBinding binding;
    private WarungKaRepository repository;
    private Product currentProduct;
    private String storeId = "st-1";
    private String storeName = "Galeri Kriya Bu Siti";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityProductDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repository = WarungKaRepository.getInstance(this);

        String productId = getIntent().getStringExtra(EXTRA_PRODUCT_ID);
        if (productId == null) productId = "idx-1";

        currentProduct = repository.getProductById(productId);
        if (currentProduct == null) {
            currentProduct = repository.getAllProducts().isEmpty() ? null : repository.getAllProducts().get(0);
        }

        if (currentProduct != null) {
            repository.recordRecentlyViewed(currentProduct.getId());
            storeId = repository.getStoreIdForProduct(currentProduct.getId());
            storeName = repository.getStoreNameForProduct(currentProduct.getId());
            bindProductData(currentProduct);
        }

        setupInteractions();
    }

    private void bindProductData(Product product) {
        binding.tvDetailTitle.setText(product.getName());
        binding.tvDetailCategory.setText(product.getCategory() + " • ★ 4.9 • Terjual");
        binding.tvDetailPrice.setText(CurrencyFormatter.formatRupiah(product.getPrice()));
        binding.tvDetailDescription.setText(product.getDescription());
        binding.tvDetailStoreName.setText(storeName);

        Glide.with(this)
                .load("file:///android_asset/images/" + product.getImageUrl())
                .error(R.drawable.ic_logo_warungka)
                .into(binding.imgProductHero);

        updateWishlistIcon(repository.isWishlisted(product.getId()));
    }

    private void updateWishlistIcon(boolean wishlisted) {
        int color = ContextCompat.getColor(this, wishlisted ? R.color.error_red : R.color.gray_muted);
        binding.btnWishlist.setColorFilter(color);
    }

    private void setupInteractions() {
        LiquidGlassAnimator.attachGlassFocusEffect(binding.etCustomNote, binding.containerCustomNote);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBack);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnWishlist);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnVisitStoreDetail);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnChatSeller);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnAddToCart);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBuyNow);

        binding.btnBack.setOnClickListener(v -> finish());

        binding.btnWishlist.setOnClickListener(v -> {
            if (currentProduct == null) return;
            boolean added = repository.toggleWishlist(currentProduct.getId());
            updateWishlistIcon(added);
            Toast.makeText(this, added ? "Disimpan ke Favorit Saya" : "Dihapus dari Favorit", Toast.LENGTH_SHORT).show();
        });

        binding.btnVisitStoreDetail.setOnClickListener(v -> {
            Intent intent = new Intent(this, StoreProfileActivity.class);
            intent.putExtra(StoreProfileActivity.EXTRA_STORE_ID, storeId);
            startActivity(intent);
        });

        binding.btnChatSeller.setOnClickListener(v -> {
            Intent intent = new Intent(this, ChatRoomActivity.class);
            intent.putExtra(ChatRoomActivity.EXTRA_STORE_ID, storeId);
            intent.putExtra(ChatRoomActivity.EXTRA_STORE_NAME, storeName);
            if (currentProduct != null) {
                intent.putExtra(ChatRoomActivity.EXTRA_PRODUCT_ID, currentProduct.getId());
                intent.putExtra(ChatRoomActivity.EXTRA_PRODUCT_NAME, currentProduct.getName());
                intent.putExtra(ChatRoomActivity.EXTRA_PRODUCT_PRICE, currentProduct.getPrice());
            }
            startActivity(intent);
        });

        binding.btnAddToCart.setOnClickListener(v -> {
            if (currentProduct == null) return;
            String note = binding.etCustomNote.getText() != null
                    ? binding.etCustomNote.getText().toString().trim() : "";
            repository.addToCart(currentProduct, 1, note);
            Toast.makeText(this, "Produk ditambahkan ke keranjang!", Toast.LENGTH_SHORT).show();
        });

        binding.btnBuyNow.setOnClickListener(v -> {
            if (currentProduct == null) return;
            String note = binding.etCustomNote.getText() != null
                    ? binding.etCustomNote.getText().toString().trim() : "";
            repository.addToCart(currentProduct, 1, note);
            startActivity(new Intent(this, CheckoutActivity.class));
        });
    }
}
