package com.warungka.app.ui.product;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RatingBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.bumptech.glide.Glide;
import com.warungka.app.R;
import com.warungka.app.databinding.ActivityProductDetailBinding;
import com.warungka.app.model.Product;
import com.warungka.app.model.ProductQuestion;
import com.warungka.app.model.ProductReview;
import com.warungka.app.model.Store;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.ui.checkout.CheckoutActivity;
import com.warungka.app.ui.main.ChatRoomActivity;
import com.warungka.app.ui.main.ShopBuyerActivity;
import com.warungka.app.ui.main.ShopSellerDashboardActivity;
import com.warungka.app.utils.CurrencyFormatter;
import com.warungka.app.utils.ImagePathUtils;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.SessionManager;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Product Detail screen strictly separating BUYER vs SELLER contexts.
 * Buyer mode includes:
 * - Multi-slide ViewPager2 photo gallery + page indicator
 * - Real-time store Buka/Tutup badge, Titipan Warga badge, Pickup/Delivery + shipping estimate chips
 * - Quantity stepper capped by stock
 * - Verified reviews with rating filters + "Tulis Ulasan & Rating" for COMPLETED orders
 * - Public product Q&A / comments
 * - Chat button carrying shop_id + product context into ChatRoomActivity
 */
public class ProductDetailActivity extends AppCompatActivity {

    public static final String EXTRA_PRODUCT_ID = "extra_product_id";
    public static final String EXTRA_VIEWER_MODE = "viewer_mode";
    public static final String MODE_BUYER = "BUYER";
    public static final String MODE_SELLER = "SELLER";

    private ActivityProductDetailBinding binding;
    private WarungKaRepository repository;
    private SessionManager sessionManager;
    private Product currentProduct;
    private Store currentStore;
    private String storeId = "st-1";
    private String storeName = "Galeri Kriya Bu Siti";
    private boolean isSellerPreview = false;

    private int selectedQty = 1;
    private int selectedReviewFilter = 0; // 0: Semua, 1: 5★, 2: 4★, 3: ≤3★
    private final String[] reviewFilterLabels = {"Semua", "5★", "4★", "≤3★"};
    private final List<String> galleryImages = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityProductDetailBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repository = WarungKaRepository.getInstance(this);
        sessionManager = new SessionManager(this);

        String productId = getIntent().getStringExtra(EXTRA_PRODUCT_ID);
        if (productId == null) productId = "idx-1";

        binding.vpProductGallery.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                if (!galleryImages.isEmpty()) {
                    binding.tvGalleryIndicator.setText((position + 1) + " / " + galleryImages.size());
                }
            }
        });
        loadProduct(productId);
        applyRoleSeparation();
        setupReviewFilterChips();
        setupInteractions();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (currentProduct != null) {
            Product fresh = repository.getProductById(currentProduct.getId());
            if (fresh != null) {
                currentProduct = fresh;
                currentStore = repository.getStoreById(storeId);
                bindProductData(currentProduct);
                applyRoleSeparation();
            }
            refreshProductFromSupabase();
        }
    }

    private void loadProduct(String productId) {
        currentProduct = repository.getProductById(productId);
        if (currentProduct == null) {
            List<Product> all = repository.getAllProducts();
            currentProduct = all.isEmpty() ? null : all.get(0);
        }

        if (currentProduct != null) {
            storeId = currentProduct.getStoreId() != null
                    ? currentProduct.getStoreId() : repository.getStoreIdForProduct(currentProduct.getId());
            storeName = currentProduct.getStoreName() != null
                    ? currentProduct.getStoreName() : repository.getStoreNameForProduct(currentProduct.getId());
            currentStore = repository.getStoreById(storeId);

            String requestedMode = getIntent().getStringExtra(EXTRA_VIEWER_MODE);
            boolean isMember = repository.isUserMemberOfStore(storeId, sessionManager.getUserEmail())
                    || storeId.equals(sessionManager.getActiveSellerStoreId());
            isSellerPreview = MODE_SELLER.equalsIgnoreCase(requestedMode) && isMember;

            if (!isSellerPreview) {
                repository.recordRecentlyViewed(currentProduct.getId());
            }
            bindProductData(currentProduct);
            refreshProductFromSupabase();
            syncProductSocialFromSupabase();
        }
    }

    private void refreshProductFromSupabase() {
        if (currentProduct == null || sessionManager == null) return;
        String jwt = sessionManager.getSupabaseAccessToken();
        com.warungka.app.data.network.SupabaseDataClient.fetchProductByIdFromSupabase(
                jwt, currentProduct.getId(), repository, (ok, msg) -> {
                    if (isFinishing() || isDestroyed() || binding == null || !ok) return;
                    Product updated = repository.getProductById(currentProduct.getId());
                    if (updated != null) {
                        currentProduct = updated;
                        int maxStock = Math.max(0, updated.getStock());
                        if (maxStock > 0 && selectedQty > maxStock) {
                            selectedQty = maxStock;
                        } else if (maxStock > 0 && selectedQty < 1) {
                            selectedQty = 1;
                        }
                        bindProductData(currentProduct);
                        applyRoleSeparation();
                    }
                });
    }

    private void syncProductSocialFromSupabase() {
        if (currentProduct == null || sessionManager == null) return;
        String jwt = sessionManager.getSupabaseAccessToken();
        com.warungka.app.data.network.SupabaseDataClient.fetchProductReviewsFromSupabase(
                jwt, currentProduct.getId(), currentProduct.getName(), repository,
                (ok, msg) -> {
                    if (!isFinishing() && !isDestroyed() && ok) refreshReviewsSection();
                });
        com.warungka.app.data.network.SupabaseDataClient.fetchProductQuestionsFromSupabase(
                jwt, currentProduct.getId(), repository,
                (ok, msg) -> {
                    if (!isFinishing() && !isDestroyed() && ok) refreshQuestionsSection();
                });
    }

    private void applyRoleSeparation() {
        if (isSellerPreview) {
            binding.bannerSellerPreview.setVisibility(View.VISIBLE);
            binding.cardSellerProductInfo.setVisibility(View.VISIBLE);
            binding.layoutSellerBottomBar.setVisibility(View.VISIBLE);
            binding.layoutBuyerBottomBar.setVisibility(View.GONE);
            binding.layoutBuyerCustomSection.setVisibility(View.GONE);
            binding.btnWishlist.setVisibility(View.GONE);
            binding.btnVisitStoreDetail.setVisibility(View.GONE);
            binding.btnWriteProductReview.setVisibility(View.GONE);

            if (currentProduct != null) {
                SimpleDateFormat fmt = new SimpleDateFormat("dd MMM yyyy, HH:mm", new Locale("in", "ID"));
                binding.tvSellerInternalSku.setText("SKU: " + (currentProduct.getSku() != null ? currentProduct.getSku() : "-")
                        + "  •  Status: " + (currentProduct.isActive() ? "AKTIF" : "DIARSIPKAN"));
                String consignText = currentProduct.isConsignment()
                        ? ("Titipan Warga (Komisi: " + currentProduct.getConsignmentFeePct() + "%)")
                        : "Stok Milik Toko Sendiri (Komisi: 0%)";
                binding.tvSellerInternalConsignment.setText(consignText + "  •  Berat: " + currentProduct.getWeightGram() + " gr");
                String updatedText = currentProduct.getUpdatedAt() > 0
                        ? fmt.format(new Date(currentProduct.getUpdatedAt())) : "-";
                binding.tvSellerInternalStockHistory.setText("Stok saat ini: " + currentProduct.getStock()
                        + " pcs (Batas tipis: " + currentProduct.getLowStockThreshold() + ")"
                        + "  •  Terjual: " + currentProduct.getSoldCount()
                        + "  •  Update: " + updatedText);
                binding.btnSellerToggleArchive.setText(currentProduct.isActive() ? "Arsipkan" : "Aktifkan");
            }
        } else {
            binding.bannerSellerPreview.setVisibility(View.GONE);
            binding.cardSellerProductInfo.setVisibility(View.GONE);
            binding.layoutSellerBottomBar.setVisibility(View.GONE);
            binding.layoutBuyerBottomBar.setVisibility(View.VISIBLE);
            binding.layoutBuyerCustomSection.setVisibility(View.VISIBLE);
            binding.btnWishlist.setVisibility(View.VISIBLE);
            binding.btnVisitStoreDetail.setVisibility(View.VISIBLE);
        }
    }

    private void bindProductData(Product product) {
        binding.tvDetailTitle.setText(product.getName());
        List<ProductReview> productReviews = repository.getReviewsForProduct(product.getId());
        double headerRating = product.getRating();
        if (!productReviews.isEmpty()) {
            double s = 0;
            for (ProductReview pr : productReviews) s += pr.getRating();
            headerRating = s / productReviews.size();
        }
        String stockText = product.getStock() > 0 ? ("Stok " + product.getStock()) : "Stok Habis";
        binding.tvDetailCategory.setText(product.getCategory() + " • ★ " + String.format(Locale.US, "%.1f", headerRating)
                + " • " + product.getSoldCount() + " terjual • " + stockText);
        binding.tvDetailPrice.setText(CurrencyFormatter.formatRupiah(product.getPrice()));
        binding.tvDetailDescription.setText(product.getDescription());
        binding.tvDetailStoreName.setText(storeName);

        String storeAvatarUrl = currentStore != null
                ? com.warungka.app.utils.StorageUrlHelper.resolveShopAsset(currentStore.getAvatarUri())
                : "";
        binding.imgDetailStoreAvatar.clearColorFilter();
        androidx.core.widget.ImageViewCompat.setImageTintList(binding.imgDetailStoreAvatar, null);
        if (!TextUtils.isEmpty(storeAvatarUrl)) {
            binding.imgDetailStoreAvatar.setPadding(0, 0, 0, 0);
            Glide.with(this)
                    .load(storeAvatarUrl)
                    .circleCrop()
                    .error(R.drawable.ic_store)
                    .into(binding.imgDetailStoreAvatar);
        } else {
            int p = dp(10);
            binding.imgDetailStoreAvatar.setPadding(p, p, p, p);
            binding.imgDetailStoreAvatar.setImageResource(R.drawable.ic_store);
            androidx.core.widget.ImageViewCompat.setImageTintList(
                    binding.imgDetailStoreAvatar,
                    android.content.res.ColorStateList.valueOf(ContextCompat.getColor(this, R.color.emerald_primary)));
        }

        // Consignment & Store operational badges
        binding.tvBadgeConsignment.setVisibility(product.isConsignment() ? View.VISIBLE : View.GONE);
        boolean storeOpen = currentStore == null || currentStore.isOpen();
        binding.tvDetailStoreStatus.setText(storeOpen ? "Buka" : "Tutup");
        binding.tvDetailStoreStatus.setBackgroundColor(storeOpen ? 0xFFE6F6EE : 0xFFF3F4F6);
        binding.tvDetailStoreStatus.setTextColor(ContextCompat.getColor(this,
                storeOpen ? R.color.emerald_primary : R.color.gray_muted));

        if (currentStore != null) {
            binding.tvDetailStoreDist.setText(String.format(Locale.US, "%.1f km • %s",
                    currentStore.getDistanceKm(),
                    currentStore.getOpenHours() != null ? currentStore.getOpenHours() : "08:00 - 20:00"));
            binding.chipServicePickup.setVisibility(currentStore.isAllowPickup() ? View.VISIBLE : View.GONE);
            if (currentStore.isAllowDelivery()) {
                binding.chipServiceDelivery.setVisibility(View.VISIBLE);
                String ongkir = currentStore.getBaseShippingIdr() > 0
                        ? ("Est. " + CurrencyFormatter.formatRupiah(currentStore.getBaseShippingIdr()))
                        : "Gratis";
                binding.chipServiceDelivery.setText("Antar Lokal • " + ongkir);
            } else {
                binding.chipServiceDelivery.setVisibility(View.GONE);
            }
        }

        // Multi-slide ViewPager2 gallery
        galleryImages.clear();
        List<String> saved = repository.getProductImages(product.getId());
        if (!saved.isEmpty()) {
            galleryImages.addAll(saved);
        } else if (!TextUtils.isEmpty(product.getImageUrl())) {
            galleryImages.add(product.getImageUrl());
        }
        if (galleryImages.isEmpty()) galleryImages.add("img_tas_mendong.png");

        binding.vpProductGallery.setAdapter(new GalleryPagerAdapter(galleryImages));
        binding.tvGalleryIndicator.setText("1 / " + galleryImages.size());
        binding.tvGalleryIndicator.setVisibility(galleryImages.size() > 1 ? View.VISIBLE : View.GONE);

        // Quantity stepper bounded by available stock
        int maxStock = Math.max(0, product.getStock());
        if (maxStock == 0) {
            selectedQty = 0;
        } else if (selectedQty < 1) {
            selectedQty = 1;
        } else if (selectedQty > maxStock) {
            selectedQty = maxStock;
        }
        binding.tvQtyValue.setText(String.valueOf(selectedQty));
        binding.tvQtyStockHint.setText(maxStock > 0 ? ("Stok tersedia: " + maxStock + " pcs") : "Stok habis");

        boolean canBuy = product.isActive() && maxStock > 0 && storeOpen;
        binding.btnAddToCart.setEnabled(canBuy);
        binding.btnAddToCart.setAlpha(canBuy ? 1f : 0.5f);
        binding.btnBuyNow.setEnabled(canBuy);
        binding.btnBuyNow.setAlpha(canBuy ? 1f : 0.5f);
        if (!storeOpen) {
            binding.btnBuyNow.setText("Toko Tutup");
        } else if (maxStock <= 0) {
            binding.btnBuyNow.setText("Stok Habis");
        } else {
            binding.btnBuyNow.setText("Beli Sekarang");
        }

        updateWishlistIcon(repository.isWishlisted(product.getId()));
        refreshReviewsSection();
        refreshQuestionsSection();
    }

    private void setupReviewFilterChips() {
        binding.layoutProductReviewFilters.removeAllViews();
        float d = getResources().getDisplayMetrics().density;
        for (int i = 0; i < reviewFilterLabels.length; i++) {
            final int idx = i;
            TextView chip = new TextView(this);
            chip.setText(reviewFilterLabels[i]);
            chip.setTextSize(11.5f);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding((int) (12 * d), 0, (int) (12 * d), 0);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, (int) (30 * d));
            lp.setMarginEnd((int) (6 * d));
            chip.setLayoutParams(lp);

            if (i == selectedReviewFilter) {
                chip.setBackgroundResource(R.drawable.bg_liquid_button_pill);
                chip.setTextColor(Color.WHITE);
            } else {
                chip.setBackgroundResource(R.drawable.bg_pill_input_selector);
                chip.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.chip_bg));
                chip.setTextColor(ContextCompat.getColor(this, R.color.charcoal_text));
            }
            chip.setOnClickListener(v -> {
                selectedReviewFilter = idx;
                setupReviewFilterChips();
                refreshReviewsSection();
            });
            binding.layoutProductReviewFilters.addView(chip);
        }
    }

    private void refreshReviewsSection() {
        if (currentProduct == null) return;
        binding.layoutProductReviewList.removeAllViews();

        List<ProductReview> all = repository.getReviewsForProduct(currentProduct.getId());
        float sum = 0f;
        for (ProductReview r : all) sum += r.getRating();
        float avg = all.isEmpty() ? 0f : (sum / all.size());
        binding.tvProductReviewSummary.setText(String.format(Locale.US, "★ %.1f • %d ulasan", avg, all.size()));
        String stockText = currentProduct.getStock() > 0 ? ("Stok " + currentProduct.getStock()) : "Stok Habis";
        binding.tvDetailCategory.setText(currentProduct.getCategory() + " • ★ " + String.format(Locale.US, "%.1f", avg)
                + " • " + currentProduct.getSoldCount() + " terjual • " + stockText);

        ProductReview myReview = null;
        String currentBuyerName = sessionManager.getUserName();
        for (ProductReview r : all) {
            if (currentBuyerName != null && currentBuyerName.equalsIgnoreCase(r.getBuyerName())) {
                myReview = r;
                break;
            }
        }

        if (!isSellerPreview) {
            final ProductReview existingReview = myReview;
            binding.btnWriteProductReview.setVisibility(View.VISIBLE);
            binding.btnWriteProductReview.setText(existingReview != null ? "Edit Ulasan Saya" : "Tulis Ulasan & Rating");
            binding.btnWriteProductReview.setOnClickListener(v -> showWriteReviewDialog(existingReview));
        } else {
            binding.btnWriteProductReview.setVisibility(View.GONE);
        }

        List<ProductReview> filtered = new ArrayList<>();
        for (ProductReview r : all) {
            boolean match;
            switch (selectedReviewFilter) {
                case 1: match = r.getRating() >= 4.5f; break;
                case 2: match = r.getRating() >= 3.5f && r.getRating() < 4.5f; break;
                case 3: match = r.getRating() < 3.5f; break;
                default: match = true; break;
            }
            if (match) filtered.add(r);
        }

        if (filtered.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Belum ada ulasan pada filter ini.");
            empty.setTextColor(ContextCompat.getColor(this, R.color.gray_muted));
            empty.setTextSize(12.5f);
            binding.layoutProductReviewList.addView(empty);
            return;
        }

        SimpleDateFormat fmt = new SimpleDateFormat("dd MMM yyyy", new Locale("in", "ID"));
        int pad = dp(12);
        for (ProductReview r : filtered) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.bg_pill_input_selector);
            card.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.chip_bg));
            card.setPadding(pad, pad, pad, pad);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(8);
            card.setLayoutParams(lp);

            TextView head = new TextView(this);
            head.setText(r.getBuyerName() + " • ★ " + String.format(Locale.US, "%.1f", r.getRating())
                    + " • " + fmt.format(new Date(r.getCreatedAt())));
            head.setTextColor(ContextCompat.getColor(this, R.color.charcoal_text));
            head.setTextSize(12.5f);
            head.setTypeface(head.getTypeface(), android.graphics.Typeface.BOLD);

            TextView body = new TextView(this);
            body.setText(TextUtils.isEmpty(r.getComment()) ? "(Tanpa komentar tertulis)" : r.getComment());
            body.setTextColor(ContextCompat.getColor(this, R.color.gray_muted));
            body.setTextSize(12f);
            body.setPadding(0, dp(4), 0, 0);

            card.addView(head);
            card.addView(body);

            if (!TextUtils.isEmpty(r.getSellerReply())) {
                LinearLayout replyBox = new LinearLayout(this);
                replyBox.setOrientation(LinearLayout.VERTICAL);
                replyBox.setBackgroundColor(0xFFE6F6EE);
                replyBox.setPadding(dp(10), dp(6), dp(10), dp(6));
                LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                rlp.topMargin = dp(6);
                replyBox.setLayoutParams(rlp);

                TextView rTitle = new TextView(this);
                rTitle.setText("Balasan Penjual");
                rTitle.setTextColor(ContextCompat.getColor(this, R.color.emerald_primary));
                rTitle.setTextSize(11f);
                rTitle.setTypeface(rTitle.getTypeface(), android.graphics.Typeface.BOLD);

                TextView rBody = new TextView(this);
                rBody.setText(r.getSellerReply());
                rBody.setTextColor(ContextCompat.getColor(this, R.color.charcoal_text));
                rBody.setTextSize(11.5f);

                replyBox.addView(rTitle);
                replyBox.addView(rBody);
                card.addView(replyBox);
            }
            binding.layoutProductReviewList.addView(card);
        }
    }

    private void showWriteReviewDialog(@androidx.annotation.Nullable ProductReview existingReview) {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        layout.setPadding(pad, pad / 2, pad, 0);

        RatingBar ratingBar = new RatingBar(this);
        ratingBar.setNumStars(5);
        ratingBar.setStepSize(1f);
        ratingBar.setRating(existingReview != null ? existingReview.getRating() : 5f);

        EditText etComment = new EditText(this);
        etComment.setHint("Tulis pengalaman Anda menggunakan produk ini...");
        etComment.setMinLines(2);
        if (existingReview != null && !TextUtils.isEmpty(existingReview.getComment())) {
            etComment.setText(existingReview.getComment());
        }

        layout.addView(ratingBar);
        layout.addView(etComment);

        new AlertDialog.Builder(this)
                .setTitle(existingReview != null ? "Edit Ulasan & Rating" : "Tulis Ulasan & Rating")
                .setMessage(currentProduct.getName())
                .setView(layout)
                .setPositiveButton(existingReview != null ? "Simpan Perubahan" : "Kirim Ulasan", (d, w) -> {
                    float chosenRating = Math.max(1f, ratingBar.getRating());
                    String commentText = etComment.getText() != null ? etComment.getText().toString().trim() : "";
                    String jwt = sessionManager.getSupabaseAccessToken();
                    String uid = sessionManager.getSupabaseUserId();
                    String buyerName = sessionManager.getUserName();

                    if (TextUtils.isEmpty(jwt) || TextUtils.isEmpty(uid)) {
                        Toast.makeText(this, "Silakan masuk akun terlebih dahulu untuk mengirim ulasan.", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    // Optimistic update locally
                    repository.upsertBuyerProductReview(
                            existingReview != null ? existingReview.getId() : null,
                            currentProduct.getId(),
                            storeId,
                            currentProduct.getName(),
                            buyerName,
                            chosenRating,
                            commentText,
                            existingReview != null ? existingReview.getSellerReply() : "",
                            System.currentTimeMillis()
                    );
                    refreshReviewsSection();

                    com.warungka.app.data.network.SupabaseDataClient.upsertProductReviewToSupabase(
                            jwt, uid, buyerName, currentProduct.getId(), storeId, chosenRating, commentText,
                            new com.warungka.app.data.network.SupabaseDataClient.InsertVideoCallback() {
                                @Override
                                public void onSuccess(String id) {
                                    if (isFinishing() || isDestroyed()) return;
                                    if (!TextUtils.isEmpty(id)) {
                                        repository.upsertBuyerProductReview(
                                                id, currentProduct.getId(), storeId, currentProduct.getName(),
                                                buyerName, chosenRating, commentText,
                                                existingReview != null ? existingReview.getSellerReply() : "",
                                                System.currentTimeMillis());
                                    }
                                    Toast.makeText(ProductDetailActivity.this,
                                            existingReview != null ? "Ulasan berhasil diperbarui!" : "Ulasan berhasil dikirim!",
                                            Toast.LENGTH_SHORT).show();
                                    refreshReviewsSection();
                                }

                                @Override
                                public void onError(String message) {
                                    if (isFinishing() || isDestroyed()) return;
                                    Toast.makeText(ProductDetailActivity.this, message, Toast.LENGTH_LONG).show();
                                }
                            });
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void refreshQuestionsSection() {
        if (currentProduct == null) return;
        binding.layoutProductQuestionList.removeAllViews();

        List<ProductQuestion> list = repository.getQuestionsForProduct(currentProduct.getId());
        if (list.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Belum ada pertanyaan. Jadilah yang pertama bertanya tentang produk ini!");
            empty.setTextColor(ContextCompat.getColor(this, R.color.gray_muted));
            empty.setTextSize(12f);
            binding.layoutProductQuestionList.addView(empty);
            return;
        }

        SimpleDateFormat fmt = new SimpleDateFormat("dd MMM, HH:mm", new Locale("in", "ID"));
        int pad = dp(10);
        for (ProductQuestion q : list) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundColor(q.isSeller ? 0xFFE6F6EE : 0xFFF9FAFB);
            card.setPadding(pad, pad, pad, pad);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(6);
            card.setLayoutParams(lp);

            TextView head = new TextView(this);
            String roleTag = q.isSeller ? " (Penjual)" : "";
            head.setText(q.userName + roleTag + " • " + fmt.format(new Date(q.createdAt)));
            head.setTextColor(ContextCompat.getColor(this,
                    q.isSeller ? R.color.emerald_primary : R.color.charcoal_text));
            head.setTextSize(11.5f);
            head.setTypeface(head.getTypeface(), android.graphics.Typeface.BOLD);

            TextView body = new TextView(this);
            body.setText(q.body);
            body.setTextColor(ContextCompat.getColor(this, R.color.charcoal_text));
            body.setTextSize(12.5f);
            body.setPadding(0, dp(3), 0, 0);

            card.addView(head);
            card.addView(body);
            binding.layoutProductQuestionList.addView(card);
        }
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
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnSellerToggleArchive);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnSellerEditProduct);

        binding.btnBack.setOnClickListener(v -> finish());

        // Quantity stepper
        binding.btnQtyMinus.setOnClickListener(v -> {
            if (currentProduct == null || selectedQty <= 1) return;
            selectedQty--;
            binding.tvQtyValue.setText(String.valueOf(selectedQty));
        });
        binding.btnQtyPlus.setOnClickListener(v -> {
            if (currentProduct == null) return;
            int max = Math.max(0, currentProduct.getStock());
            if (selectedQty < max) {
                selectedQty++;
                binding.tvQtyValue.setText(String.valueOf(selectedQty));
            } else {
                Toast.makeText(this, "Maksimal sesuai stok tersedia (" + max + ")", Toast.LENGTH_SHORT).show();
            }
        });

        // Public Q&A submission
        binding.btnSendProductQuestion.setOnClickListener(v -> {
            if (currentProduct == null) return;
            String text = binding.etProductQuestion.getText() != null
                    ? binding.etProductQuestion.getText().toString().trim() : "";
            if (text.isEmpty()) {
                binding.etProductQuestion.setError("Tulis pertanyaan atau komentar");
                return;
            }
            binding.btnSendProductQuestion.setEnabled(false);
            boolean isShopMember = repository.isUserMemberOfStore(storeId, sessionManager.getUserEmail())
                    || (isSellerPreview && storeId.equals(sessionManager.getActiveSellerStoreId()));
            String senderName = isShopMember ? storeName : sessionManager.getUserName();
            repository.addProductQuestion(currentProduct.getId(), storeId, senderName, isShopMember, text);
            binding.etProductQuestion.setText("");
            refreshQuestionsSection();

            String jwt = sessionManager.getSupabaseAccessToken();
            String uid = sessionManager.getSupabaseUserId();
            com.warungka.app.data.network.SupabaseDataClient.postProductQuestionToSupabase(
                    jwt, uid, senderName, currentProduct.getId(), storeId, isShopMember, text,
                    (ok, msg) -> {
                        if (isFinishing() || isDestroyed()) return;
                        binding.btnSendProductQuestion.setEnabled(true);
                        if (ok) {
                            Toast.makeText(this, "Komentar terkirim!", Toast.LENGTH_SHORT).show();
                        }
                    });
        });

        // SELLER actions
        binding.btnSellerToggleArchive.setOnClickListener(v -> {
            if (currentProduct == null || !isSellerPreview) return;
            boolean next = !currentProduct.isActive();
            repository.setProductActive(currentProduct.getId(), next);
            currentProduct.setActive(next);
            bindProductData(currentProduct);
            applyRoleSeparation();
            Toast.makeText(this, next ? "Produk diaktifkan kembali" : "Produk diarsipkan dari pembeli",
                    Toast.LENGTH_SHORT).show();
        });

        binding.btnSellerEditProduct.setOnClickListener(v -> {
            if (currentProduct == null || !isSellerPreview) return;
            Intent edit = new Intent(this, ShopSellerDashboardActivity.class);
            edit.putExtra(ShopSellerDashboardActivity.EXTRA_EDIT_PRODUCT_ID, currentProduct.getId());
            startActivity(edit);
        });

        // BUYER actions
        binding.btnWishlist.setOnClickListener(v -> {
            if (currentProduct == null || isSellerPreview) return;
            boolean added = repository.toggleWishlist(currentProduct.getId());
            updateWishlistIcon(added);
            Toast.makeText(this, added ? "Disimpan ke Favorit Saya" : "Dihapus dari Favorit", Toast.LENGTH_SHORT).show();
        });

        binding.btnVisitStoreDetail.setOnClickListener(v -> {
            Intent intent = new Intent(this, ShopBuyerActivity.class);
            intent.putExtra(ShopBuyerActivity.EXTRA_STORE_ID, storeId);
            startActivity(intent);
        });

        binding.btnChatSeller.setOnClickListener(v -> {
            Intent intent = new Intent(this, ChatRoomActivity.class);
            intent.putExtra(ChatRoomActivity.EXTRA_THREAD_ROLE, ChatRoomActivity.ROLE_BUYER);
            intent.putExtra(ChatRoomActivity.EXTRA_STORE_ID, storeId);
            intent.putExtra(ChatRoomActivity.EXTRA_STORE_NAME, storeName);
            intent.putExtra(ChatRoomActivity.EXTRA_BUYER_NAME, sessionManager.getUserName());
            if (currentProduct != null) {
                intent.putExtra(ChatRoomActivity.EXTRA_CONTEXT_TYPE, "PRODUCT");
                intent.putExtra(ChatRoomActivity.EXTRA_CONTEXT_THUMB, currentProduct.getImageUrl());
                intent.putExtra(ChatRoomActivity.EXTRA_PRODUCT_ID, currentProduct.getId());
                intent.putExtra(ChatRoomActivity.EXTRA_PRODUCT_NAME, currentProduct.getName());
                intent.putExtra(ChatRoomActivity.EXTRA_PRODUCT_PRICE, currentProduct.getPrice());
            }
            startActivity(intent);
        });

        binding.btnAddToCart.setOnClickListener(v -> {
            if (currentProduct == null || isSellerPreview) return;
            int qty = Math.max(1, selectedQty);
            String note = binding.etCustomNote.getText() != null
                    ? binding.etCustomNote.getText().toString().trim() : "";
            if (repository.addToCart(currentProduct, qty, note)) {
                Toast.makeText(this, qty + " produk ditambahkan ke keranjang!", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, "Stok tidak mencukupi untuk ditambah lagi", Toast.LENGTH_SHORT).show();
            }
        });

        binding.btnBuyNow.setOnClickListener(v -> {
            if (currentProduct == null || isSellerPreview) return;
            int qty = Math.max(1, selectedQty);
            String note = binding.etCustomNote.getText() != null
                    ? binding.etCustomNote.getText().toString().trim() : "";
            if (repository.addToCart(currentProduct, qty, note)) {
                startActivity(new Intent(this, CheckoutActivity.class));
            } else {
                Toast.makeText(this, "Stok produk tidak mencukupi", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    private class GalleryPagerAdapter extends RecyclerView.Adapter<GalleryPagerAdapter.PageVH> {
        private final List<String> urls;

        GalleryPagerAdapter(List<String> urls) {
            this.urls = urls;
        }

        @NonNull
        @Override
        public PageVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            ImageView iv = new ImageView(parent.getContext());
            iv.setLayoutParams(new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
            iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
            return new PageVH(iv);
        }

        @Override
        public void onBindViewHolder(@NonNull PageVH holder, int position) {
            Glide.with(ProductDetailActivity.this)
                    .load(ImagePathUtils.resolve(urls.get(position)))
                    .error(R.drawable.ic_logo_warungka)
                    .into(holder.imageView);
        }

        @Override
        public int getItemCount() {
            return urls.size();
        }

        class PageVH extends RecyclerView.ViewHolder {
            final ImageView imageView;

            PageVH(@NonNull ImageView imageView) {
                super(imageView);
                this.imageView = imageView;
            }
        }
    }
}
