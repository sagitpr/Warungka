package com.warungka.app.ui.main;

import android.app.TimePickerDialog;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.graphics.drawable.ColorDrawable;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.warungka.app.R;
import com.warungka.app.databinding.ActivitySellerModeBinding;
import com.warungka.app.databinding.BottomSheetSellerProductBinding;
import com.warungka.app.databinding.ItemOrderCardBinding;
import com.warungka.app.databinding.ItemProductPhotoSlotBinding;
import com.warungka.app.databinding.ItemSellerProductBinding;
import com.warungka.app.domain.InputValidator;
import com.warungka.app.domain.OrderStateMachine;
import com.warungka.app.model.Order;
import com.warungka.app.model.Product;
import com.warungka.app.model.SellerStats;
import com.warungka.app.model.Store;
import com.warungka.app.model.WalletAccount;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.ui.auth.SellerLoginActivity;
import com.warungka.app.ui.help.HelpCenterActivity;
import com.warungka.app.ui.product.ProductDetailActivity;
import com.warungka.app.ui.seller.ScanMemberQrActivity;
import com.warungka.app.ui.seller.SellerPromoFragment;
import com.warungka.app.ui.seller.SellerReviewFragment;
import com.warungka.app.ui.seller.SellerVideoFragment;
import com.warungka.app.utils.CurrencyFormatter;
import com.warungka.app.utils.ImagePathUtils;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.NotificationHelper;
import com.warungka.app.utils.SessionManager;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Full-featured Seller / Mitra WarungKa Marketplace Dashboard:
 * - Multi-store scoping (activeSellerStoreId) with store switcher
 * - Real-time KPI analytics (Revenue, Units Sold, Pending, Shipped, Returns, Low Stock)
 * - Full Inventory CRUD (Price, Original Price, Stock, Weight, Active/Archive, Custom, Photo)
 * - Complete Order Lifecycle (Ship with Tracking/Resi, Pickup Code, Return Refund Approve/Reject)
 * - Real Store Vouchers CRUD (stored in store_vouchers, visible & claimable by buyers)
 * - TikTok Reels import & unpublish management
 * - Store Profile Editor & Buyer Reviews feed
 */
public class SellerModeActivity extends AppCompatActivity {

    public static final String EXTRA_OPEN_TAB = "extra_open_tab";

    private ActivitySellerModeBinding binding;
    private WarungKaRepository repository;
    private SessionManager sessionManager;
    private SellerProductAdapter productAdapter;
    private SellerOrderAdapter orderAdapter;
    private SellerReviewFragment sellerReviewFragment;
    private SellerVideoFragment sellerVideoFragment;
    private SellerPromoFragment sellerPromoFragment;

    private String activeStoreId;
    private Store activeStore;
    private boolean isSavingStoreProfile = false;
    private int selectedProductFilter = 0; // 0: Semua, 1: Titipan, 2: Stok Tipis
    private int selectedFulfillmentFilter = 0; // 0: Semua, 1: PICKUP, 2: DELIVERY
    private int selectedOrderFilter = 0;

    private final String[] productFilterLabels = {"Semua", "Titipan Warga", "Stok Tipis"};
    private final String[] fulfillmentFilterLabels = {"Semua", "PICKUP", "DELIVERY"};
    private final String[] orderFilterLabels = {"Perlu Kirim", "Dikirim / Ambil", "Pengembalian", "Selesai"};
    private final String[] orderFilterStatuses = {
            OrderStateMachine.STATUS_PACKED,
            OrderStateMachine.STATUS_SHIPPED,
            OrderStateMachine.STATUS_RETURN,
            OrderStateMachine.STATUS_COMPLETED
    };

    private final List<String> activeSheetPhotos = new ArrayList<>();
    private BottomSheetSellerProductBinding activeProductSheetBinding = null;
    private String pendingHandoverOrderId = null;
    private String pendingStoreLogoUri = null;
    private String pendingStoreBannerUri = null;
    private String selectedOpenTime = "08:00";
    private String selectedCloseTime = "20:00";
    private double selectedStoreLat = -7.3258;
    private double selectedStoreLng = 108.2194;
    private boolean isBindingStoreSwitch = false;

    private final ActivityResultLauncher<String> storeLogoPicker =
            registerForActivityResult(new ActivityResultContracts.GetContent(), (Uri uri) -> {
                if (uri == null) return;
                try {
                    getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (RuntimeException ignored) {
                }
                pendingStoreLogoUri = uri.toString();
                Glide.with(this).load(uri).circleCrop().into(binding.imgSellerLogoPreview);
                showShopAssetUploadProgress("Mengunggah logo toko ke shop-assets...");
            });

    private final ActivityResultLauncher<String> storeBannerPicker =
            registerForActivityResult(new ActivityResultContracts.GetContent(), (Uri uri) -> {
                if (uri == null) return;
                try {
                    getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (RuntimeException ignored) {
                }
                pendingStoreBannerUri = uri.toString();
                Glide.with(this).load(uri).centerCrop().into(binding.imgSellerBannerPreview);
                showShopAssetUploadProgress("Mengunggah banner toko ke shop-assets...");
            });

    private final ActivityResultLauncher<String> productMultiImagePicker =
            registerForActivityResult(new ActivityResultContracts.GetMultipleContents(), uris -> {
                if (uris == null || uris.isEmpty()) return;
                for (Uri uri : uris) {
                    if (uri == null) continue;
                    try {
                        getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    } catch (RuntimeException ignored) {
                    }
                    activeSheetPhotos.add(uri.toString());
                }
                if (activeProductSheetBinding != null) {
                    renderPhotoSlots(activeProductSheetBinding);
                    activeProductSheetBinding.tvPhotoUploadStatus.setText(
                            activeSheetPhotos.size() + " foto siap diunggah ke Supabase Storage: product-images");
                }
            });

    private final ActivityResultLauncher<Void> productCameraLauncher =
            registerForActivityResult(new ActivityResultContracts.TakePicturePreview(), (Bitmap bitmap) -> {
                if (bitmap == null) return;
                String savedUri = saveCameraBitmap(bitmap);
                if (savedUri != null) {
                    activeSheetPhotos.add(savedUri);
                    if (activeProductSheetBinding != null) {
                        renderPhotoSlots(activeProductSheetBinding);
                        activeProductSheetBinding.tvPhotoUploadStatus.setText(
                                "Foto kamera ditambahkan • Bucket: product-images");
                    }
                } else {
                    Toast.makeText(this, "Gagal menyimpan foto kamera", Toast.LENGTH_SHORT).show();
                }
            });

    private final ActivityResultLauncher<String> handoverProofPicker =
            registerForActivityResult(new ActivityResultContracts.GetContent(), (Uri uri) -> {
                if (uri != null && pendingHandoverOrderId != null) {
                    try {
                        getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    } catch (RuntimeException ignored) {
                    }
                    repository.setOrderHandoverProof(pendingHandoverOrderId, uri.toString());
                    Toast.makeText(this, "Bukti serah terima tersimpan ✓", Toast.LENGTH_SHORT).show();
                    pendingHandoverOrderId = null;
                    refreshOrdersList();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySellerModeBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repository = WarungKaRepository.getInstance(this);
        sessionManager = new SessionManager(this);
        activeStoreId = sessionManager.getActiveSellerStoreId();

        setupRecyclerViews();
        setupSellerFragments();
        setupInteractions();
        setupBackHandler();
        setupProductFilterChips();
        setupFulfillmentFilterChips();
        setupOrderFilterChips();
        selectSellerTab(getIntent().getIntExtra(EXTRA_OPEN_TAB, 0));
        refreshDashboard();

        String editProdId = getIntent().getStringExtra(ShopSellerDashboardActivity.EXTRA_EDIT_PRODUCT_ID);
        if (editProdId != null && !editProdId.isEmpty()) {
            Product target = repository.getProductById(editProdId);
            if (target != null) {
                showProductCrudDialog(target);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshDashboard();
    }

    private void setupSellerFragments() {
        sellerReviewFragment = (SellerReviewFragment) getSupportFragmentManager()
                .findFragmentByTag("seller_review_tab");
        if (sellerReviewFragment == null) {
            sellerReviewFragment = SellerReviewFragment.newInstance(activeStoreId);
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.containerSellerReviewFragment, sellerReviewFragment, "seller_review_tab")
                    .commit();
        } else {
            sellerReviewFragment.setShopId(activeStoreId);
        }

        sellerVideoFragment = (SellerVideoFragment) getSupportFragmentManager()
                .findFragmentByTag("seller_video_tab");
        if (sellerVideoFragment == null) {
            sellerVideoFragment = SellerVideoFragment.newInstance(activeStoreId);
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.containerSellerVideoFragment, sellerVideoFragment, "seller_video_tab")
                    .commit();
        } else {
            sellerVideoFragment.setShopId(activeStoreId);
        }

        sellerPromoFragment = (SellerPromoFragment) getSupportFragmentManager()
                .findFragmentByTag("seller_promo_tab");
        if (sellerPromoFragment == null) {
            sellerPromoFragment = SellerPromoFragment.newInstance(activeStoreId);
            getSupportFragmentManager().beginTransaction()
                    .replace(R.id.containerSellerPromoFragment, sellerPromoFragment, "seller_promo_tab")
                    .commit();
        } else {
            sellerPromoFragment.setShopId(activeStoreId);
        }
    }

    private void setupRecyclerViews() {
        productAdapter = new SellerProductAdapter();
        binding.rvSellerProducts.setLayoutManager(new LinearLayoutManager(this));
        binding.rvSellerProducts.setAdapter(productAdapter);

        orderAdapter = new SellerOrderAdapter();
        binding.rvSellerOrders.setLayoutManager(new LinearLayoutManager(this));
        binding.rvSellerOrders.setAdapter(orderAdapter);
    }

    private void setupInteractions() {
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnSellerChat);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnSellerOverflow);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnSellerScanQr);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnSellerPreviewStore);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnSellerWallet);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnRegisterSellerStore);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnSaveStoreProfile);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnSellerNotificationPrefs);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnSellerLogout);

        binding.btnSellerOverflow.setOnClickListener(this::showSellerOverflowMenu);
        binding.btnSellerScanQr.setOnClickListener(v -> {
            Intent intent = new Intent(this, ScanMemberQrActivity.class);
            intent.putExtra(ScanMemberQrActivity.EXTRA_SHOP_ID, activeStoreId);
            startActivity(intent);
        });
        binding.btnSellerNotificationPrefs.setOnClickListener(v ->
                startActivity(new Intent(this, AccountSettingsActivity.class)));
        binding.btnSellerLogout.setOnClickListener(v -> showSellerLogoutDialog());
        binding.btnSwitchStore.setOnClickListener(v -> showStoreSwitcherDialog());
        binding.btnSellerPreviewStore.setOnClickListener(v -> {
            Intent intent = new Intent(this, StoreProfileActivity.class);
            intent.putExtra(StoreProfileActivity.EXTRA_STORE_ID, activeStoreId);
            intent.putExtra(StoreProfileActivity.EXTRA_VIEWER_MODE, StoreProfileActivity.MODE_SELLER_PREVIEW);
            startActivity(intent);
        });
        binding.btnChangeStoreLogo.setOnClickListener(v -> storeLogoPicker.launch("image/*"));
        binding.btnChangeStoreBanner.setOnClickListener(v -> storeBannerPicker.launch("image/*"));
        binding.btnPickOpenTime.setOnClickListener(v -> openTimePicker(true));
        binding.btnPickCloseTime.setOnClickListener(v -> openTimePicker(false));
        binding.btnPickStoreCoords.setOnClickListener(v -> showCoordinatesDialog());
        binding.switchStoreOpen.setOnCheckedChangeListener((btn, checked) -> {
            if (isBindingStoreSwitch || activeStoreId == null) return;
            repository.setStoreOpenStatus(activeStoreId, checked);
            if (activeStore != null) {
                activeStore.setOpen(checked);
                binding.tvSellerStoreSubtitle.setText(activeStore.getName()
                        + (checked ? " • Buka ▾" : " • Tutup ▾"));
            }
            Toast.makeText(this, checked
                    ? "Toko dibuka & siap menerima pesanan (shops.is_open = true)"
                    : "Toko ditutup sementara (shops.is_open = false)", Toast.LENGTH_SHORT).show();
        });
        binding.btnSellerChat.setOnClickListener(v -> {
            Intent intent = new Intent(this, ChatListActivity.class);
            intent.putExtra(ChatListActivity.EXTRA_THREAD_ROLE, ChatRoomActivity.ROLE_SELLER);
            intent.putExtra(ChatListActivity.EXTRA_SHOP_ID, activeStoreId);
            startActivity(intent);
        });
        binding.btnSellerWallet.setOnClickListener(v ->
                startActivity(new Intent(this, WalletActivity.class)));
        binding.layoutSellerEscrowSummary.setOnClickListener(v ->
                startActivity(new Intent(this, WalletActivity.class)));

        binding.tabSellerProducts.setOnClickListener(v -> selectSellerTab(0));
        binding.tabSellerOrders.setOnClickListener(v -> selectSellerTab(1));
        binding.tabSellerReviews.setOnClickListener(v -> selectSellerTab(2));
        binding.tabSellerVideo.setOnClickListener(v -> selectSellerTab(3));
        binding.tabSellerPromo.setOnClickListener(v -> selectSellerTab(4));
        binding.tabSellerSettings.setOnClickListener(v -> selectSellerTab(5));

        binding.btnRegisterSellerStore.setOnClickListener(v -> showProductCrudDialog(null));
        binding.btnSaveStoreProfile.setOnClickListener(v -> saveStoreProfileChanges());
    }

    private void setupBackHandler() {
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                handleBackNavigation();
            }
        });
    }

    private void handleBackNavigation() {
        if (isTaskRoot()) {
            Intent homeIntent = new Intent(this, MainActivity.class);
            homeIntent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(homeIntent);
            finish();
        } else {
            finish();
        }
    }

    private void showSellerOverflowMenu(View anchor) {
        View menuView = LayoutInflater.from(this).inflate(R.layout.item_seller_overflow_menu, null);
        PopupWindow popup = new PopupWindow(
                menuView,
                dp(216),
                ViewGroup.LayoutParams.WRAP_CONTENT,
                true
        );
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setOutsideTouchable(true);
        popup.setElevation(dp(8));

        menuView.findViewById(R.id.menuItemShopSettings).setOnClickListener(v -> {
            popup.dismiss();
            selectSellerTab(5);
            binding.scrollSellerBody.post(() -> {
                if (binding == null) return;
                binding.scrollSellerBody.smoothScrollTo(0, binding.cardSellerAccountSession.getTop());
            });
        });

        menuView.findViewById(R.id.menuItemHelp).setOnClickListener(v -> {
            popup.dismiss();
            startActivity(new Intent(this, HelpCenterActivity.class));
        });

        menuView.findViewById(R.id.menuItemLogout).setOnClickListener(v -> {
            popup.dismiss();
            showSellerLogoutDialog();
        });

        // Align popup cleanly below the right edge of the overflow button
        int xOffset = -(dp(216) - anchor.getWidth());
        popup.showAsDropDown(anchor, xOffset, dp(6));
    }

    private void showSellerLogoutDialog() {
        new AlertDialog.Builder(this)
                .setTitle("Keluar dari Mitra Toko?")
                .setMessage("Sesi login dan token akun Mitra akan dibersihkan dari perangkat ini. Anda perlu masuk kembali untuk mengelola toko.")
                .setPositiveButton("Keluar (Logout)", (d, w) -> {
                    sessionManager.clearSession();
                    Intent loginIntent = new Intent(this, SellerLoginActivity.class);
                    loginIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
                    startActivity(loginIntent);
                    finish();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void showStoreSwitcherDialog() {
        List<Store> stores = repository.getAllStores();
        if (stores.isEmpty()) return;
        String[] labels = new String[stores.size()];
        int checked = 0;
        for (int i = 0; i < stores.size(); i++) {
            Store s = stores.get(i);
            labels[i] = s.getName() + (s.isOpen() ? " (Buka)" : " (Tutup)");
            if (s.getId().equals(activeStoreId)) checked = i;
        }
        new AlertDialog.Builder(this)
                .setTitle("Pilih Toko Dikelola")
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    activeStoreId = stores.get(which).getId();
                    sessionManager.setActiveSellerStoreId(activeStoreId);
                    dialog.dismiss();
                    refreshDashboard();
                    Toast.makeText(this, "Mengelola " + stores.get(which).getName(), Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void selectSellerTab(int tabIndex) {
        binding.sectionSellerProducts.setVisibility(tabIndex == 0 ? View.VISIBLE : View.GONE);
        binding.sectionSellerOrders.setVisibility(tabIndex == 1 ? View.VISIBLE : View.GONE);
        binding.containerSellerReviewFragment.setVisibility(tabIndex == 2 ? View.VISIBLE : View.GONE);
        binding.containerSellerVideoFragment.setVisibility(tabIndex == 3 ? View.VISIBLE : View.GONE);
        binding.containerSellerPromoFragment.setVisibility(tabIndex == 4 ? View.VISIBLE : View.GONE);
        binding.sectionSellerSettings.setVisibility(tabIndex == 5 ? View.VISIBLE : View.GONE);

        int active = ContextCompat.getColor(this, R.color.emerald_primary);
        int inactive = ContextCompat.getColor(this, R.color.gray_muted);
        TextView[] tabs = {binding.tabSellerProducts, binding.tabSellerOrders,
                binding.tabSellerReviews, binding.tabSellerVideo,
                binding.tabSellerPromo, binding.tabSellerSettings};
        for (int i = 0; i < tabs.length; i++) {
            tabs[i].setTextColor(i == tabIndex ? active : inactive);
        }

        if (tabIndex == 2 && sellerReviewFragment != null) {
            sellerReviewFragment.refreshReviews();
        } else if (tabIndex == 3 && sellerVideoFragment != null) {
            sellerVideoFragment.refreshVideos();
        } else if (tabIndex == 4 && sellerPromoFragment != null) {
            sellerPromoFragment.refreshVouchers();
        }
    }

    private void setupProductFilterChips() {
        binding.layoutSellerProductFilters.removeAllViews();
        renderFilterChipRow(binding.layoutSellerProductFilters, productFilterLabels, selectedProductFilter, idx -> {
            selectedProductFilter = idx;
            setupProductFilterChips();
            refreshProductsList();
        });
    }

    private void setupFulfillmentFilterChips() {
        binding.layoutSellerFulfillmentFilters.removeAllViews();
        renderFilterChipRow(binding.layoutSellerFulfillmentFilters, fulfillmentFilterLabels, selectedFulfillmentFilter, idx -> {
            selectedFulfillmentFilter = idx;
            setupFulfillmentFilterChips();
            refreshOrdersList();
        });
    }

    private interface ChipClickListener {
        void onClick(int index);
    }

    private void renderFilterChipRow(LinearLayout container, String[] labels, int activeIdx, ChipClickListener listener) {
        float density = getResources().getDisplayMetrics().density;
        for (int i = 0; i < labels.length; i++) {
            final int idx = i;
            TextView chip = new TextView(this);
            chip.setText(labels[i]);
            chip.setTextSize(11.5f);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding((int) (12 * density), 0, (int) (12 * density), 0);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, (int) (32 * density));
            lp.setMarginEnd((int) (8 * density));
            chip.setLayoutParams(lp);

            if (i == activeIdx) {
                chip.setBackgroundResource(R.drawable.bg_liquid_button_pill);
                chip.setTextColor(Color.WHITE);
            } else {
                chip.setBackgroundResource(R.drawable.bg_pill_input_selector);
                chip.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.surface_white));
                chip.setTextColor(ContextCompat.getColor(this, R.color.charcoal_text));
            }
            chip.setOnClickListener(v -> listener.onClick(idx));
            container.addView(chip);
        }
    }

    private void setupOrderFilterChips() {
        binding.layoutSellerOrderFilters.removeAllViews();
        renderFilterChipRow(binding.layoutSellerOrderFilters, orderFilterLabels, selectedOrderFilter, idx -> {
            selectedOrderFilter = idx;
            setupOrderFilterChips();
            refreshOrdersList();
        });
    }

    private void refreshDashboard() {
        activeStore = repository.getStoreById(activeStoreId);
        if (activeStore == null) {
            List<Store> all = repository.getAllStores();
            if (!all.isEmpty()) {
                activeStore = all.get(0);
                activeStoreId = activeStore.getId();
                sessionManager.setActiveSellerStoreId(activeStoreId);
            }
        }

        if (activeStore != null) {
            binding.tvSellerStoreSubtitle.setText(activeStore.getName()
                    + (activeStore.isOpen() ? " • Buka ▾" : " • Tutup ▾"));
            binding.etStoreNameEdit.setText(activeStore.getName());
            binding.etStoreCategoryEdit.setText(activeStore.getCategory());
            binding.etStoreAddressEdit.setText(activeStore.getAddress());

            selectedStoreLat = activeStore.getLatitude();
            selectedStoreLng = activeStore.getLongitude();
            binding.tvStoreCoordinates.setText(String.format(Locale.US,
                    "Koordinat: %.4f, %.4f", selectedStoreLat, selectedStoreLng));

            String rawHours = activeStore.getOpenHours() != null ? activeStore.getOpenHours() : "08:00 - 20:00";
            String[] parts = rawHours.split("-");
            selectedOpenTime = parts.length >= 1 && !parts[0].trim().isEmpty() ? parts[0].trim() : "08:00";
            selectedCloseTime = parts.length >= 2 && !parts[1].trim().isEmpty() ? parts[1].trim() : "20:00";
            binding.btnPickOpenTime.setText("Buka: " + selectedOpenTime);
            binding.btnPickCloseTime.setText("Tutup: " + selectedCloseTime);
            binding.etStoreHoursEdit.setText(selectedOpenTime + " - " + selectedCloseTime);

            binding.etStoreRadiusEdit.setText(String.valueOf(activeStore.getDeliveryRadiusKm()));
            binding.etStoreBaseShipping.setText(String.valueOf((long) activeStore.getBaseShippingIdr()));
            binding.etStoreFreeShipMin.setText(String.valueOf((long) activeStore.getFreeShippingMinIdr()));
            binding.etStoreDescEdit.setText(activeStore.getDescription());
            binding.switchAllowPickup.setChecked(activeStore.isAllowPickup());
            binding.switchAllowDelivery.setChecked(activeStore.isAllowDelivery());

            isBindingStoreSwitch = true;
            binding.switchStoreOpen.setChecked(activeStore.isOpen());
            isBindingStoreSwitch = false;

            if (!isLocalMediaUri(pendingStoreLogoUri)) {
                pendingStoreLogoUri = activeStore.getAvatarUri();
            }
            if (!isLocalMediaUri(pendingStoreBannerUri)) {
                pendingStoreBannerUri = activeStore.getBannerUri();
            }
            renderStoreLogoAndBannerPreview(pendingStoreLogoUri, pendingStoreBannerUri, false);
        }

        SellerStats stats = repository.getSellerStats(activeStoreId);
        WalletAccount wallet = repository.getWalletAccount(activeStoreId);
        binding.tvSellerPendingOrders.setText(String.valueOf(stats.pendingOrders));
        binding.tvSellerProductCount.setText(String.valueOf(stats.activeProducts));
        binding.tvSellerLowStock.setText(String.valueOf(stats.lowStockProducts));
        binding.tvSellerBalance.setText(CurrencyFormatter.formatRupiah(wallet.availableIdr));
        binding.tvSellerAvailableBalance.setText(CurrencyFormatter.formatRupiah(wallet.availableIdr));
        binding.tvSellerPendingBalance.setText(CurrencyFormatter.formatRupiah(wallet.pendingIdr));
        binding.tvSellerAnalyticsStrip.setText("Omzet " + CurrencyFormatter.formatRupiah(stats.grossRevenue)
                + " • " + stats.totalUnitsSold + " Terjual • "
                + stats.shippedOrders + " Dikirim • "
                + stats.returnOrders + " Retur");

        refreshProductsList();
        refreshOrdersList();
        syncSellerOrdersFromSupabase();
        com.warungka.app.data.network.SupabaseDataClient.fetchShopWalletFromSupabase(
                sessionManager.getSupabaseAccessToken(), activeStoreId, repository, (ok, msg) -> {
                    if (isFinishing() || isDestroyed() || binding == null || !ok) return;
                    WalletAccount updatedWallet = repository.getWalletAccount(activeStoreId);
                    binding.tvSellerBalance.setText(CurrencyFormatter.formatRupiah(updatedWallet.availableIdr));
                    binding.tvSellerAvailableBalance.setText(CurrencyFormatter.formatRupiah(updatedWallet.availableIdr));
                    binding.tvSellerPendingBalance.setText(CurrencyFormatter.formatRupiah(updatedWallet.pendingIdr));
                });
        if (sellerReviewFragment != null) sellerReviewFragment.setShopId(activeStoreId);
        if (sellerVideoFragment != null) sellerVideoFragment.setShopId(activeStoreId);
        if (sellerPromoFragment != null) sellerPromoFragment.setShopId(activeStoreId);
    }

    private void syncSellerOrdersFromSupabase() {
        if (activeStoreId == null || sessionManager == null) return;
        String jwt = sessionManager.getSupabaseAccessToken();
        com.warungka.app.data.network.SupabaseDataClient.fetchSellerOrdersFromSupabase(
                jwt, activeStoreId, repository, (ok, msg) -> {
                    if (isFinishing() || isDestroyed() || !ok) return;
                    SellerStats stats = repository.getSellerStats(activeStoreId);
                    binding.tvSellerPendingOrders.setText(String.valueOf(stats.pendingOrders));
                    binding.tvSellerAnalyticsStrip.setText("Omzet " + CurrencyFormatter.formatRupiah(stats.grossRevenue)
                            + " • " + stats.totalUnitsSold + " Terjual • "
                            + stats.shippedOrders + " Dikirim • "
                            + stats.returnOrders + " Retur");
                    refreshOrdersList();
                });
    }

    private void refreshProductsList() {
        List<Product> all = repository.getSellerProducts(activeStoreId);
        List<Product> filtered = new ArrayList<>();
        for (Product p : all) {
            if (selectedProductFilter == 1 && !p.isConsignment()) continue;
            if (selectedProductFilter == 2 && p.getStock() > p.getLowStockThreshold()) continue;
            filtered.add(p);
        }
        productAdapter.setItems(filtered);
        binding.tvSellerProductEmpty.setVisibility(filtered.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void refreshOrdersList() {
        String status = orderFilterStatuses[selectedOrderFilter];
        List<Order> raw = repository.getOrdersForSeller(activeStoreId, status);
        List<Order> orders = new ArrayList<>();
        for (Order o : raw) {
            String ft = o.getFulfillmentType() != null ? o.getFulfillmentType() : "DELIVERY";
            if (selectedFulfillmentFilter == 1 && !"PICKUP".equalsIgnoreCase(ft)) continue;
            if (selectedFulfillmentFilter == 2 && !"DELIVERY".equalsIgnoreCase(ft)) continue;
            orders.add(o);
        }
        if (orders.isEmpty()) {
            binding.rvSellerOrders.setVisibility(View.GONE);
            binding.tvSellerNoOrders.setVisibility(View.VISIBLE);
        } else {
            binding.tvSellerNoOrders.setVisibility(View.GONE);
            binding.rvSellerOrders.setVisibility(View.VISIBLE);
            orderAdapter.setItems(orders);
        }
    }

    private void renderStoreLogoAndBannerPreview(String logoUri, String bannerUri, boolean bustCache) {
        if (binding == null) return;
        String resolvedLogo = com.warungka.app.utils.StorageUrlHelper.resolveShopAsset(logoUri);
        String resolvedBanner = com.warungka.app.utils.StorageUrlHelper.resolveShopAsset(bannerUri);
        String finalLogo = !resolvedLogo.isEmpty() ? resolvedLogo : "";
        String finalBanner = !resolvedBanner.isEmpty()
                ? resolvedBanner
                : "file:///android_asset/images/banner_home_kriya.jfif";

        if (bustCache) {
            long ts = System.currentTimeMillis();
            if (finalLogo.startsWith("http")) {
                finalLogo = finalLogo + (finalLogo.contains("?") ? "&" : "?") + "v=" + ts;
            }
            if (finalBanner.startsWith("http")) {
                finalBanner = finalBanner + (finalBanner.contains("?") ? "&" : "?") + "v=" + ts;
            }
        }

        com.warungka.app.utils.AppLogger.d("SellerProfile",
                "renderStoreLogoAndBannerPreview: avatar_path=" + finalLogo + ", banner_path=" + finalBanner);

        if (!finalLogo.isEmpty()) {
            com.bumptech.glide.RequestBuilder<android.graphics.drawable.Drawable> logoReq = Glide.with(this)
                    .load(finalLogo)
                    .circleCrop()
                    .error(R.drawable.ic_store);
            if (bustCache) {
                logoReq = logoReq
                        .diskCacheStrategy(com.bumptech.glide.load.engine.DiskCacheStrategy.NONE)
                        .skipMemoryCache(true);
            }
            logoReq.into(binding.imgSellerLogoPreview);
        } else {
            binding.imgSellerLogoPreview.setImageResource(R.drawable.ic_store);
        }

        com.bumptech.glide.RequestBuilder<android.graphics.drawable.Drawable> bannerReq = Glide.with(this)
                .load(finalBanner)
                .centerCrop()
                .error(R.drawable.ic_logo_warungka);
        if (bustCache) {
            bannerReq = bannerReq
                    .diskCacheStrategy(com.bumptech.glide.load.engine.DiskCacheStrategy.NONE)
                    .skipMemoryCache(true);
        }
        bannerReq.into(binding.imgSellerBannerPreview);
    }

    private void showShopAssetUploadProgress(String message) {
        binding.progressShopAssetsUpload.setVisibility(View.VISIBLE);
        binding.progressShopAssetsUpload.setProgress(50);
        binding.tvShopAssetsUploadStatus.setText(message);
        binding.progressShopAssetsUpload.postDelayed(() -> {
            if (binding == null) return;
            binding.progressShopAssetsUpload.setProgress(100);
            binding.tvShopAssetsUploadStatus.setText("Preview siap • Ketuk Simpan Profil Toko untuk sinkron ke shop-assets ✓");
            binding.progressShopAssetsUpload.setVisibility(View.GONE);
        }, 400L);
    }

    private void openTimePicker(boolean isOpen) {
        String current = isOpen ? selectedOpenTime : selectedCloseTime;
        int hour = isOpen ? 8 : 20;
        int minute = 0;
        try {
            String[] hm = current.split(":");
            hour = Integer.parseInt(hm[0].trim());
            minute = Integer.parseInt(hm[1].trim());
        } catch (RuntimeException ignored) {
        }
        new TimePickerDialog(this, (view, selectedHour, selectedMinute) -> {
            String formatted = String.format(Locale.US, "%02d:%02d", selectedHour, selectedMinute);
            if (isOpen) {
                selectedOpenTime = formatted;
                binding.btnPickOpenTime.setText("Buka: " + formatted);
            } else {
                selectedCloseTime = formatted;
                binding.btnPickCloseTime.setText("Tutup: " + formatted);
            }
            binding.etStoreHoursEdit.setText(selectedOpenTime + " - " + selectedCloseTime);
        }, hour, minute, true).show();
    }

    private void showCoordinatesDialog() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        layout.setPadding(pad, pad / 2, pad, 0);

        EditText etLat = new EditText(this);
        etLat.setHint("Latitude (cth: -7.3258)");
        etLat.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        etLat.setText(String.valueOf(selectedStoreLat));

        EditText etLng = new EditText(this);
        etLng.setHint("Longitude (cth: 108.2194)");
        etLng.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        etLng.setText(String.valueOf(selectedStoreLng));

        layout.addView(etLat);
        layout.addView(etLng);

        new AlertDialog.Builder(this)
                .setTitle("Titik Koordinat Galeri")
                .setMessage("Digunakan untuk menghitung jarak & radius antar lokal di peta Terdekat.")
                .setView(layout)
                .setPositiveButton("Simpan Titik", (d, w) -> {
                    try {
                        selectedStoreLat = Double.parseDouble(etLat.getText().toString().trim());
                        selectedStoreLng = Double.parseDouble(etLng.getText().toString().trim());
                        binding.tvStoreCoordinates.setText(String.format(Locale.US,
                                "Koordinat: %.4f, %.4f", selectedStoreLat, selectedStoreLng));
                    } catch (NumberFormatException e) {
                        Toast.makeText(this, "Format koordinat tidak valid", Toast.LENGTH_SHORT).show();
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void saveStoreProfileChanges() {
        if (isSavingStoreProfile) return;

        String name = binding.etStoreNameEdit.getText().toString().trim();
        String cat = binding.etStoreCategoryEdit.getText().toString().trim();
        String addr = binding.etStoreAddressEdit.getText().toString().trim();
        String hours = selectedOpenTime + " - " + selectedCloseTime;
        double radius = InputValidator.parseDoubleSafe(binding.etStoreRadiusEdit.getText().toString(), 5.0);
        double baseShip = InputValidator.parseDoubleSafe(binding.etStoreBaseShipping.getText().toString(), 8000);
        double freeMin = InputValidator.parseDoubleSafe(binding.etStoreFreeShipMin.getText().toString(), 100000);
        String desc = binding.etStoreDescEdit.getText().toString().trim();
        boolean allowPickup = binding.switchAllowPickup.isChecked();
        boolean allowDelivery = binding.switchAllowDelivery.isChecked();
        boolean isOpen = binding.switchStoreOpen.isChecked();

        if (name.isEmpty()) {
            binding.etStoreNameEdit.setError("Nama toko wajib diisi");
            return;
        }
        if (!allowPickup && !allowDelivery) {
            Toast.makeText(this, "Aktifkan minimal satu layanan (Pickup atau Delivery)", Toast.LENGTH_SHORT).show();
            return;
        }

        String jwt = sessionManager.getSupabaseAccessToken();
        if (jwt == null || jwt.trim().isEmpty()) {
            new AlertDialog.Builder(this)
                    .setTitle("Sesi Kedaluwarsa")
                    .setMessage("Sesi login mitra tidak ditemukan. Silakan masuk ulang sebagai Mitra Toko.")
                    .setPositiveButton("OK", null)
                    .show();
            return;
        }

        isSavingStoreProfile = true;
        binding.btnSaveStoreProfile.setEnabled(false);
        binding.btnSaveStoreProfile.setText("Menyimpan...");
        binding.progressShopAssetsUpload.setVisibility(View.VISIBLE);
        binding.progressShopAssetsUpload.setProgress(20);
        binding.tvShopAssetsUploadStatus.setText("Menyinkronkan aset ke Supabase shop-assets...");

        final String safeCat = cat.isEmpty() ? "Kriya Lokal" : cat;
        final double safeRadius = Math.max(0.5, radius);
        final double safeBaseShip = Math.max(0, baseShip);
        final double safeFreeMin = Math.max(0, freeMin);

        uploadLogoThenBannerAndPatch(jwt, name, safeCat, desc, addr, hours,
                safeRadius, safeBaseShip, safeFreeMin, allowPickup, allowDelivery, isOpen);
    }

    private static boolean isLocalMediaUri(String uri) {
        return uri != null && (uri.startsWith("content://") || uri.startsWith("file://"));
    }

    private void uploadLogoThenBannerAndPatch(String jwt, String name, String cat, String desc,
                                              String addr, String hours, double radius,
                                              double baseShip, double freeMin,
                                              boolean allowPickup, boolean allowDelivery, boolean isOpen) {
        if (isLocalMediaUri(pendingStoreLogoUri)) {
            binding.tvShopAssetsUploadStatus.setText("Mengunggah logo toko ke shop-assets...");
            com.warungka.app.data.network.SupabaseDataClient.uploadFileViaVercelSignedUrl(
                    this, activeStoreId, "shop-assets", Uri.parse(pendingStoreLogoUri),
                    "jpg", "image/jpeg", jwt,
                    new com.warungka.app.data.network.SupabaseDataClient.UploadCallback() {
                        @Override
                        public void onSuccess(com.warungka.app.data.network.SupabaseDataClient.UploadResult res) {
                            if (isFinishing() || binding == null) return;
                            pendingStoreLogoUri = res.publicUrl;
                            binding.progressShopAssetsUpload.setProgress(55);
                            uploadBannerThenPatch(jwt, name, cat, desc, addr, hours, radius,
                                    baseShip, freeMin, allowPickup, allowDelivery, isOpen);
                        }

                        @Override
                        public void onError(String message) {
                            if (isFinishing() || binding == null) return;
                            onStoreProfileSaveFailed("Upload Logo Gagal", message);
                        }
                    });
        } else {
            binding.progressShopAssetsUpload.setProgress(55);
            uploadBannerThenPatch(jwt, name, cat, desc, addr, hours, radius,
                    baseShip, freeMin, allowPickup, allowDelivery, isOpen);
        }
    }

    private void uploadBannerThenPatch(String jwt, String name, String cat, String desc,
                                       String addr, String hours, double radius,
                                       double baseShip, double freeMin,
                                       boolean allowPickup, boolean allowDelivery, boolean isOpen) {
        if (isLocalMediaUri(pendingStoreBannerUri)) {
            binding.tvShopAssetsUploadStatus.setText("Mengunggah banner toko ke shop-assets...");
            com.warungka.app.data.network.SupabaseDataClient.uploadFileViaVercelSignedUrl(
                    this, activeStoreId, "shop-assets", Uri.parse(pendingStoreBannerUri),
                    "jpg", "image/jpeg", jwt,
                    new com.warungka.app.data.network.SupabaseDataClient.UploadCallback() {
                        @Override
                        public void onSuccess(com.warungka.app.data.network.SupabaseDataClient.UploadResult res) {
                            if (isFinishing() || binding == null) return;
                            pendingStoreBannerUri = res.publicUrl;
                            binding.progressShopAssetsUpload.setProgress(80);
                            patchStoreProfileToSupabase(jwt, name, cat, desc, addr, hours, radius,
                                    baseShip, freeMin, allowPickup, allowDelivery, isOpen);
                        }

                        @Override
                        public void onError(String message) {
                            if (isFinishing() || binding == null) return;
                            onStoreProfileSaveFailed("Upload Banner Gagal", message);
                        }
                    });
        } else {
            binding.progressShopAssetsUpload.setProgress(80);
            patchStoreProfileToSupabase(jwt, name, cat, desc, addr, hours, radius,
                    baseShip, freeMin, allowPickup, allowDelivery, isOpen);
        }
    }

    private void patchStoreProfileToSupabase(String jwt, String name, String cat, String desc,
                                             String addr, String hours, double radius,
                                             double baseShip, double freeMin,
                                             boolean allowPickup, boolean allowDelivery, boolean isOpen) {
        binding.tvShopAssetsUploadStatus.setText("Menyimpan profil ke tabel shops...");
        com.warungka.app.data.network.SupabaseDataClient.updateShopProfile(
                jwt, activeStoreId, name, cat, desc, addr,
                selectedStoreLat, selectedStoreLng, hours, radius, isOpen,
                pendingStoreLogoUri, pendingStoreBannerUri,
                (ok, msg) -> {
                    if (isFinishing() || binding == null) return;
                    if (!ok) {
                        onStoreProfileSaveFailed("Gagal Simpan Profil Toko", msg);
                        return;
                    }
                    binding.progressShopAssetsUpload.setProgress(100);
                    binding.progressShopAssetsUpload.setVisibility(View.GONE);
                    binding.tvShopAssetsUploadStatus.setText("Tersimpan di Supabase shop-assets & shops ✓");

                    com.warungka.app.utils.AppLogger.d("SellerProfile",
                            "Saved shop profile: avatar_path=" + pendingStoreLogoUri + ", banner_path=" + pendingStoreBannerUri);

                    repository.updateStoreFullProfile(activeStoreId, name, cat, desc, addr,
                            selectedStoreLat, selectedStoreLng, hours, radius,
                            baseShip, freeMin, allowPickup, allowDelivery, isOpen,
                            pendingStoreLogoUri, pendingStoreBannerUri);

                    isSavingStoreProfile = false;
                    binding.btnSaveStoreProfile.setEnabled(true);
                    binding.btnSaveStoreProfile.setText("Simpan Profil Toko");

                    com.warungka.app.data.network.SupabaseDataClient.fetchShopById(
                            jwt, activeStoreId, repository,
                            new com.warungka.app.data.network.SupabaseDataClient.CreateShopCallback() {
                                @Override
                                public void onSuccess(Store reloaded) {
                                    if (isFinishing() || binding == null) return;
                                    pendingStoreLogoUri = reloaded.getAvatarUri();
                                    pendingStoreBannerUri = reloaded.getBannerUri();
                                    refreshDashboard();
                                    renderStoreLogoAndBannerPreview(pendingStoreLogoUri, pendingStoreBannerUri, true);
                                    Toast.makeText(SellerModeActivity.this,
                                            "Profil toko & aset shop-assets tersinkron!", Toast.LENGTH_SHORT).show();
                                }

                                @Override
                                public void onError(String err) {
                                    if (isFinishing() || binding == null) return;
                                    refreshDashboard();
                                    renderStoreLogoAndBannerPreview(pendingStoreLogoUri, pendingStoreBannerUri, true);
                                    Toast.makeText(SellerModeActivity.this,
                                            "Profil toko tersimpan!", Toast.LENGTH_SHORT).show();
                                }
                            });
                });
    }

    private void onStoreProfileSaveFailed(String title, String message) {
        com.warungka.app.utils.AppLogger.e("SellerProfile", title + ": " + message, null);
        isSavingStoreProfile = false;
        binding.btnSaveStoreProfile.setEnabled(true);
        binding.btnSaveStoreProfile.setText("Simpan Profil Toko");
        binding.progressShopAssetsUpload.setVisibility(View.GONE);
        binding.tvShopAssetsUploadStatus.setText(title + " • " + message);
        new AlertDialog.Builder(this)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton("OK", null)
                .show();
    }

    private String saveCameraBitmap(Bitmap bitmap) {
        File dir = new File(getFilesDir(), "product_photos");
        if (!dir.exists() && !dir.mkdirs()) return null;
        File file = new File(dir, "cam_" + UUID.randomUUID().toString() + ".jpg");
        try (FileOutputStream out = new FileOutputStream(file)) {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out);
            out.flush();
            return Uri.fromFile(file).toString();
        } catch (IOException e) {
            return null;
        }
    }

    private void renderPhotoSlots(BottomSheetSellerProductBinding sb) {
        sb.layoutPhotoSlots.removeAllViews();

        if (activeSheetPhotos.isEmpty()) {
            sb.imgPrimaryProductPhoto.setImageResource(R.drawable.ic_logo_warungka);
            sb.tvPrimaryPhotoBadge.setText("Belum Ada Foto");
            sb.btnRemovePrimaryPhoto.setVisibility(View.GONE);
            return;
        }

        String primaryUri = activeSheetPhotos.get(0);
        sb.tvPrimaryPhotoBadge.setText("Foto Utama (1/" + activeSheetPhotos.size() + ")");
        sb.btnRemovePrimaryPhoto.setVisibility(View.VISIBLE);
        Glide.with(this)
                .load(ImagePathUtils.resolve(primaryUri))
                .centerCrop()
                .error(R.drawable.ic_logo_warungka)
                .into(sb.imgPrimaryProductPhoto);

        sb.btnRemovePrimaryPhoto.setOnClickListener(v -> {
            if (!activeSheetPhotos.isEmpty()) {
                activeSheetPhotos.remove(0);
                renderPhotoSlots(sb);
            }
        });

        for (int i = 0; i < activeSheetPhotos.size(); i++) {
            final int index = i;
            String uri = activeSheetPhotos.get(i);
            ItemProductPhotoSlotBinding slot = ItemProductPhotoSlotBinding.inflate(
                    getLayoutInflater(), sb.layoutPhotoSlots, false);

            Glide.with(this)
                    .load(ImagePathUtils.resolve(uri))
                    .centerCrop()
                    .error(R.drawable.ic_logo_warungka)
                    .into(slot.imgSlotThumb);

            slot.tvSlotBadge.setVisibility(index == 0 ? View.VISIBLE : View.GONE);
            slot.btnMoveLeft.setEnabled(index > 0);
            slot.btnMoveLeft.setAlpha(index > 0 ? 1f : 0.3f);
            slot.btnMoveRight.setEnabled(index < activeSheetPhotos.size() - 1);
            slot.btnMoveRight.setAlpha(index < activeSheetPhotos.size() - 1 ? 1f : 0.3f);
            slot.btnSetPrimary.setAlpha(index == 0 ? 0.35f : 1f);

            slot.btnDeleteSlot.setOnClickListener(v -> {
                if (index < activeSheetPhotos.size()) {
                    activeSheetPhotos.remove(index);
                    renderPhotoSlots(sb);
                }
            });
            slot.btnMoveLeft.setOnClickListener(v -> {
                if (index > 0 && index < activeSheetPhotos.size()) {
                    Collections.swap(activeSheetPhotos, index, index - 1);
                    renderPhotoSlots(sb);
                }
            });
            slot.btnMoveRight.setOnClickListener(v -> {
                if (index < activeSheetPhotos.size() - 1) {
                    Collections.swap(activeSheetPhotos, index, index + 1);
                    renderPhotoSlots(sb);
                }
            });
            slot.btnSetPrimary.setOnClickListener(v -> {
                if (index > 0 && index < activeSheetPhotos.size()) {
                    String picked = activeSheetPhotos.remove(index);
                    activeSheetPhotos.add(0, picked);
                    renderPhotoSlots(sb);
                }
            });
            slot.imgSlotThumb.setOnClickListener(v -> {
                if (index > 0 && index < activeSheetPhotos.size()) {
                    String picked = activeSheetPhotos.remove(index);
                    activeSheetPhotos.add(0, picked);
                    renderPhotoSlots(sb);
                }
            });

            sb.layoutPhotoSlots.addView(slot.getRoot());
        }
    }

    private void showProductCrudDialog(Product existing) {
        boolean isEdit = existing != null;

        activeSheetPhotos.clear();
        if (isEdit) {
            List<String> savedGallery = repository.getProductImages(existing.getId());
            if (!savedGallery.isEmpty()) {
                activeSheetPhotos.addAll(savedGallery);
            } else if (existing.getImageUrl() != null && !existing.getImageUrl().trim().isEmpty()) {
                activeSheetPhotos.add(existing.getImageUrl());
            }
        }

        BottomSheetSellerProductBinding sb = BottomSheetSellerProductBinding.inflate(getLayoutInflater());
        activeProductSheetBinding = sb;

        BottomSheetDialog sheetDialog = new BottomSheetDialog(this);
        sheetDialog.setContentView(sb.getRoot());
        sheetDialog.setOnDismissListener(d -> activeProductSheetBinding = null);
        sheetDialog.setOnShowListener(d -> {
            View bottomSheet = sheetDialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bottomSheet);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(true);
            }
        });

        sb.tvProductSheetTitle.setText(isEdit ? "Edit Produk" : "Tambah Produk Baru");
        sb.btnSheetSaveProduct.setText(isEdit ? "Simpan Perubahan" : "Terbitkan Produk");

        if (isEdit) {
            sb.etSheetProdName.setText(existing.getName());
            sb.etSheetProdCategory.setText(existing.getCategory());
            sb.etSheetProdPrice.setText(String.valueOf((long) existing.getPrice()));
            if (existing.getOriginalPrice() > 0) {
                sb.etSheetProdOriginalPrice.setText(String.valueOf((long) existing.getOriginalPrice()));
            }
            sb.etSheetProdStock.setText(String.valueOf(existing.getStock()));
            sb.etSheetProdLowStock.setText(String.valueOf(existing.getLowStockThreshold()));
            sb.etSheetProdWeight.setText(String.valueOf(existing.getWeightGram()));
            sb.etSheetProdDesc.setText(existing.getDescription());
            sb.cbSheetConsignment.setChecked(existing.isConsignment());
            sb.layoutSheetConsignFee.setVisibility(existing.isConsignment() ? View.VISIBLE : View.GONE);
            if (existing.getConsignmentFeePct() > 0) {
                sb.etSheetConsignFee.setText(String.valueOf(existing.getConsignmentFeePct()));
            }
            sb.cbSheetCustomizable.setChecked(existing.isCustomizable());
            sb.cbSheetActive.setChecked(existing.isActive());
        } else {
            sb.etSheetProdStock.setText("10");
            sb.etSheetProdLowStock.setText("5");
            sb.etSheetProdWeight.setText("500");
            sb.cbSheetCustomizable.setChecked(true);
            sb.cbSheetActive.setChecked(true);
        }

        sb.cbSheetConsignment.setOnCheckedChangeListener((buttonView, checked) ->
                sb.layoutSheetConsignFee.setVisibility(checked ? View.VISIBLE : View.GONE));

        sb.btnPickPhotoCamera.setOnClickListener(v -> {
            try {
                productCameraLauncher.launch(null);
            } catch (RuntimeException e) {
                Toast.makeText(this, "Kamera tidak tersedia di perangkat ini", Toast.LENGTH_SHORT).show();
            }
        });
        sb.btnPickPhotoGallery.setOnClickListener(v -> productMultiImagePicker.launch("image/*"));
        sb.btnCloseProductSheet.setOnClickListener(v -> sheetDialog.dismiss());
        sb.btnSheetCancel.setOnClickListener(v -> sheetDialog.dismiss());

        renderPhotoSlots(sb);

        sb.btnSheetSaveProduct.setOnClickListener(v -> {
            String name = sb.etSheetProdName.getText().toString().trim();
            String cat = sb.etSheetProdCategory.getText().toString().trim();
            String desc = sb.etSheetProdDesc.getText().toString().trim();
            double price = InputValidator.parseDoubleSafe(sb.etSheetProdPrice.getText().toString(), -1);
            double origPrice = InputValidator.parseDoubleSafe(sb.etSheetProdOriginalPrice.getText().toString(), 0);
            int stock = InputValidator.parseIntSafe(sb.etSheetProdStock.getText().toString(), -1);
            int lowThreshold = InputValidator.parseIntSafe(sb.etSheetProdLowStock.getText().toString(), 5);
            int weight = InputValidator.parseIntSafe(sb.etSheetProdWeight.getText().toString(), 500);

            if (name.isEmpty()) {
                sb.etSheetProdName.setError("Nama produk wajib diisi");
                sb.etSheetProdName.requestFocus();
                return;
            }
            if (!InputValidator.isValidPrice(price)) {
                sb.etSheetProdPrice.setError("Harga minimal Rp 100");
                sb.etSheetProdPrice.requestFocus();
                return;
            }
            if (!InputValidator.isValidStock(stock)) {
                sb.etSheetProdStock.setError("Stok harus 0 - 100.000");
                sb.etSheetProdStock.requestFocus();
                return;
            }
            if (lowThreshold < 0) lowThreshold = 0;
            if (weight < 50) weight = 500;

            boolean isConsign = sb.cbSheetConsignment.isChecked();
            double consignFee = isConsign
                    ? Math.max(0.0, Math.min(100.0, InputValidator.parseDoubleSafe(sb.etSheetConsignFee.getText().toString(), 0)))
                    : 0.0;

            String primaryImage = activeSheetPhotos.isEmpty() ? "img_tas_mendong.png" : activeSheetPhotos.get(0);
            String safeCat = cat.isEmpty() ? "Kriya" : cat;
            String safeDesc = desc.isEmpty() ? "Karya asli pengrajin Mitra WarungKa." : desc;

            String jwt = sessionManager.getSupabaseAccessToken();
            if (jwt == null || jwt.trim().isEmpty()) {
                Toast.makeText(this, "Sesi mitra kedaluwarsa. Silakan masuk ulang.", Toast.LENGTH_LONG).show();
                return;
            }

            // Upload primary photo to Supabase Storage product-images, then upsert to public.products
            sb.btnSheetSaveProduct.setEnabled(false);
            sb.progressPhotoUpload.setVisibility(View.VISIBLE);
            sb.progressPhotoUpload.setProgress(25);
            sb.tvPhotoUploadStatus.setText("Mengunggah foto ke Supabase product-images...");

            final int fLow = lowThreshold;
            final int fWeight = weight;
            final boolean fCustom = sb.cbSheetCustomizable.isChecked();
            final boolean fActive = sb.cbSheetActive.isChecked();
            final List<String> snapshotPhotos = new ArrayList<>(activeSheetPhotos);
            final String existingProdId = isEdit ? existing.getId() : null;

            if (!snapshotPhotos.isEmpty() && isLocalMediaUri(snapshotPhotos.get(0))) {
                com.warungka.app.data.network.SupabaseDataClient.uploadFileViaVercelSignedUrl(
                        this, activeStoreId, "product-images", Uri.parse(snapshotPhotos.get(0)),
                        "jpg", "image/jpeg", jwt,
                        new com.warungka.app.data.network.SupabaseDataClient.UploadCallback() {
                            @Override
                            public void onSuccess(com.warungka.app.data.network.SupabaseDataClient.UploadResult uploadRes) {
                                if (isFinishing() || isDestroyed()) return;
                                snapshotPhotos.set(0, uploadRes.publicUrl);
                                saveProductRecordToSupabase(jwt, sb, sheetDialog, isEdit, existingProdId,
                                        name, safeCat, safeDesc, price, origPrice, stock, fLow, fWeight,
                                        isConsign, consignFee, uploadRes.publicUrl, fCustom, fActive, snapshotPhotos);
                            }

                            @Override
                            public void onError(String message) {
                                if (isFinishing() || isDestroyed()) return;
                                sb.btnSheetSaveProduct.setEnabled(true);
                                sb.progressPhotoUpload.setVisibility(View.GONE);
                                sb.tvPhotoUploadStatus.setText("Upload gagal: " + message);
                                Toast.makeText(SellerModeActivity.this, message, Toast.LENGTH_LONG).show();
                            }
                        });
            } else {
                saveProductRecordToSupabase(jwt, sb, sheetDialog, isEdit, existingProdId,
                        name, safeCat, safeDesc, price, origPrice, stock, fLow, fWeight,
                        isConsign, consignFee, primaryImage, fCustom, fActive, snapshotPhotos);
            }
        });

        sheetDialog.show();
    }

    private void saveProductRecordToSupabase(String jwt, BottomSheetSellerProductBinding sb,
                                             BottomSheetDialog sheetDialog, boolean isEdit,
                                             String existingProdId, String name, String safeCat,
                                             String safeDesc, double price, double origPrice,
                                             int stock, int fLow, int fWeight, boolean isConsign,
                                             double consignFee, String primaryImage,
                                             boolean fCustom, boolean fActive, List<String> snapshotPhotos) {
        sb.progressPhotoUpload.setProgress(70);
        sb.tvPhotoUploadStatus.setText("Menyimpan produk ke Supabase public.products...");
        com.warungka.app.data.network.SupabaseDataClient.upsertProductToSupabase(
                jwt, activeStoreId, existingProdId, name, safeDesc, (long) price,
                stock, fLow, isConsign, consignFee, primaryImage, fActive,
                new com.warungka.app.data.network.SupabaseDataClient.InsertVideoCallback() {
                    @Override
                    public void onSuccess(String remoteId) {
                        if (isFinishing() || isDestroyed()) return;
                        try {
                            sb.progressPhotoUpload.setProgress(100);
                            sb.tvPhotoUploadStatus.setText("Tersimpan di Supabase public.products ✓");

                            String storeName = activeStore != null ? activeStore.getName() : "Mitra WarungKa";
                            String finalId = (remoteId != null && !remoteId.isEmpty()) ? remoteId : existingProdId;
                            if (finalId != null && !finalId.isEmpty()) {
                                repository.upsertRemoteProduct(finalId, activeStoreId, storeName, name, "",
                                        safeDesc, price, stock, fLow, isConsign, consignFee, primaryImage, fActive);
                                repository.saveProductImages(finalId, snapshotPhotos);
                            } else if (isEdit) {
                                repository.updateSellerProduct(existingProdId, name, safeCat, price, origPrice,
                                        stock, fWeight, safeDesc, primaryImage, fCustom, fActive);
                                repository.updateConsignmentMetadata(existingProdId, fLow, isConsign, consignFee);
                                repository.saveProductImages(existingProdId, snapshotPhotos);
                            }

                            Toast.makeText(SellerModeActivity.this,
                                    isEdit ? "Produk diperbarui di Supabase!" : name + " terbit di katalog Buyer!",
                                    Toast.LENGTH_SHORT).show();
                            refreshDashboard();
                            if (sheetDialog.isShowing()) sheetDialog.dismiss();
                        } catch (Throwable t) {
                            com.warungka.app.utils.AppLogger.e("ProductUpload", "Post-save UI error", t);
                            sb.btnSheetSaveProduct.setEnabled(true);
                            sb.progressPhotoUpload.setVisibility(View.GONE);
                            Toast.makeText(SellerModeActivity.this,
                                    "Produk tersimpan, namun gagal memperbarui tampilan: " + t.getMessage(),
                                    Toast.LENGTH_LONG).show();
                        }
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || isDestroyed()) return;
                        sb.btnSheetSaveProduct.setEnabled(true);
                        sb.progressPhotoUpload.setVisibility(View.GONE);
                        sb.tvPhotoUploadStatus.setText("Gagal: " + message);
                        Toast.makeText(SellerModeActivity.this, message, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void showShipOrderDialog(Order order) {
        boolean isPickup = "Ambil di Toko".equalsIgnoreCase(order.getDeliveryMethod());
        EditText input = new EditText(this);
        if (isPickup) {
            input.setHint("Masukkan Kode Ambil Pembeli (opsional)");
            if (order.getPickupCode() != null && !order.getPickupCode().isEmpty()) {
                input.setText(order.getPickupCode());
            }
        } else {
            input.setHint("Masukkan Nomor Resi Kurir");
        }
        new AlertDialog.Builder(this)
                .setTitle(isPickup ? "Siapkan Pengambilan di Toko" : "Kirim Pesanan")
                .setMessage(order.getOrderNumber() + "\n" + order.getItemsSummary())
                .setView(input)
                .setPositiveButton("Konfirmasi Kirim", (d, w) -> {
                    String ref = input.getText().toString().trim();
                    if (ref.isEmpty()) {
                        ref = isPickup ? "PICKUP-READY" : "WRK-KURIR-" + (System.currentTimeMillis() % 100000);
                    }
                    final String finalRef = ref;
                    String jwt = sessionManager.getSupabaseAccessToken();
                    String nextStatus = isPickup ? "READY_FOR_PICKUP" : "SHIPPED";
                    com.warungka.app.data.network.SupabaseDataClient.transitionOrderStatus(
                            jwt, order.getOrderId(), nextStatus, isPickup ? null : finalRef, null,
                            (ok, msg) -> {
                                if (isFinishing()) return;
                                if (!ok) {
                                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                                    return;
                                }
                                repository.shipOrder(order.getOrderId(), finalRef);
                                NotificationHelper.notifyOrderUpdate(this,
                                        "Pesanan Dikirim", order.getOrderNumber() + " • Resi: " + finalRef, 2);
                                Toast.makeText(this, "Pesanan dikirim / siap diambil!", Toast.LENGTH_SHORT).show();
                                refreshDashboard();
                            });
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void showReturnDecisionDialog(Order order) {
        new AlertDialog.Builder(this)
                .setTitle("Kelola Pengembalian")
                .setMessage("Alasan pembeli: " + (order.getReturnReason() != null && !order.getReturnReason().isEmpty()
                        ? order.getReturnReason() : "Tidak disebutkan")
                        + "\nTotal: " + CurrencyFormatter.formatRupiah(order.getGrandTotal()))
                .setPositiveButton("Setujui Refund", (d, w) -> {
                    String jwt = sessionManager.getSupabaseAccessToken();
                    com.warungka.app.data.network.SupabaseDataClient.transitionOrderStatus(
                            jwt, order.getOrderId(), "REFUNDED", null, order.getReturnReason(),
                            (ok, msg) -> {
                                if (isFinishing()) return;
                                if (!ok) {
                                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                                    return;
                                }
                                repository.approveReturnRefund(order.getOrderId());
                                NotificationHelper.notifyOrderUpdate(this,
                                        "Refund Disetujui", "Dana " + order.getOrderNumber() + " dikembalikan ke Saldo WarungKa.", 4);
                                Toast.makeText(this, "Refund disetujui & stok dikembalikan", Toast.LENGTH_SHORT).show();
                                refreshDashboard();
                            });
                })
                .setNegativeButton("Tolak (Selesaikan)", (d, w) -> {
                    String jwt = sessionManager.getSupabaseAccessToken();
                    com.warungka.app.data.network.SupabaseDataClient.transitionOrderStatus(
                            jwt, order.getOrderId(), "COMPLETED", null, null,
                            (ok, msg) -> {
                                if (isFinishing()) return;
                                if (!ok) {
                                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                                    return;
                                }
                                repository.rejectReturn(order.getOrderId());
                                Toast.makeText(this, "Pengembalian ditolak, pesanan selesai", Toast.LENGTH_SHORT).show();
                                refreshDashboard();
                            });
                })
                .setNeutralButton("Tutup", null)
                .show();
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    private class SellerProductAdapter extends RecyclerView.Adapter<SellerProductAdapter.ProdVH> {
        private final List<Product> items = new ArrayList<>();

        void setItems(List<Product> list) {
            items.clear();
            if (list != null) items.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public ProdVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new ProdVH(ItemSellerProductBinding.inflate(
                    LayoutInflater.from(parent.getContext()), parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull ProdVH holder, int position) {
            holder.bind(items.get(position));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class ProdVH extends RecyclerView.ViewHolder {
            private final ItemSellerProductBinding b;

            ProdVH(ItemSellerProductBinding b) {
                super(b.getRoot());
                this.b = b;
            }

            void bind(Product p) {
                b.tvSellerProdName.setText(p.getName());
                String tag = p.isConsignment()
                        ? ("Titipan (" + p.getConsignmentFeePct() + "%)")
                        : (p.isCustomizable() ? "Kustom" : "Toko Sendiri");
                b.tvSellerProdCategory.setText(p.getCategory() + " • " + tag);
                String statusText = p.isActive() ? "Aktif" : "Diarsipkan";
                boolean low = p.getStock() <= p.getLowStockThreshold();
                String stockText = "Stok: " + p.getStock() + (low ? " (Tipis!)" : "");
                b.tvSellerProdMeta.setText(stockText + " • Terjual: " + p.getSoldCount() + " • " + statusText);
                b.tvSellerProdMeta.setTextColor(ContextCompat.getColor(SellerModeActivity.this,
                        low && p.isActive() ? R.color.error_red : R.color.gray_muted));
                b.tvSellerProdPrice.setText(CurrencyFormatter.formatRupiah(p.getPrice()));
                b.btnToggleActiveSellerProd.setText(p.isActive() ? "Arsip" : "Aktifkan");

                int corner = dp(10);
                Glide.with(SellerModeActivity.this)
                        .load(ImagePathUtils.resolve(p.getImageUrl()))
                        .transform(new RoundedCorners(corner))
                        .error(R.drawable.ic_logo_warungka)
                        .into(b.imgSellerProduct);

                b.btnPreviewBuyer.setOnClickListener(v -> {
                    Intent intent = new Intent(SellerModeActivity.this, ProductDetailActivity.class);
                    intent.putExtra(ProductDetailActivity.EXTRA_PRODUCT_ID, p.getId());
                    intent.putExtra(ProductDetailActivity.EXTRA_VIEWER_MODE, ProductDetailActivity.MODE_SELLER);
                    startActivity(intent);
                });

                b.btnToggleActiveSellerProd.setOnClickListener(v -> {
                    boolean next = !p.isActive();
                    String jwt = sessionManager.getSupabaseAccessToken();
                    b.btnToggleActiveSellerProd.setEnabled(false);
                    com.warungka.app.data.network.SupabaseDataClient.setProductStatusInSupabase(
                            jwt, p.getId(), next, (ok, msg) -> {
                                if (isFinishing()) return;
                                b.btnToggleActiveSellerProd.setEnabled(true);
                                if (!ok) {
                                    Toast.makeText(SellerModeActivity.this, msg, Toast.LENGTH_LONG).show();
                                    return;
                                }
                                repository.setProductActive(p.getId(), next);
                                Toast.makeText(SellerModeActivity.this,
                                        next ? "Produk ditayangkan kembali" : "Produk diarsipkan dari pembeli",
                                        Toast.LENGTH_SHORT).show();
                                refreshDashboard();
                            });
                });

                b.btnEditSellerProd.setOnClickListener(v -> showProductCrudDialog(p));

                b.btnDeleteSellerProd.setOnClickListener(v ->
                        new AlertDialog.Builder(SellerModeActivity.this)
                                .setTitle("Hapus Produk?")
                                .setMessage("Produk \"" + p.getName() + "\" akan dihapus dari katalog pembeli.")
                                .setPositiveButton("Hapus", (d, w) -> {
                                    String jwt = sessionManager.getSupabaseAccessToken();
                                    com.warungka.app.data.network.SupabaseDataClient.deleteProductInSupabase(
                                            jwt, p.getId(), (ok, msg) -> {
                                                if (isFinishing()) return;
                                                if (!ok) {
                                                    Toast.makeText(SellerModeActivity.this, msg, Toast.LENGTH_LONG).show();
                                                    return;
                                                }
                                                repository.deleteSellerProduct(p.getId());
                                                refreshDashboard();
                                                Toast.makeText(SellerModeActivity.this, "Produk dihapus", Toast.LENGTH_SHORT).show();
                                            });
                                })
                                .setNegativeButton("Batal", null)
                                .show());
            }
        }
    }

    private class SellerOrderAdapter extends RecyclerView.Adapter<SellerOrderAdapter.OrderVH> {
        private final List<Order> items = new ArrayList<>();

        void setItems(List<Order> list) {
            items.clear();
            if (list != null) items.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public OrderVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new OrderVH(ItemOrderCardBinding.inflate(
                    LayoutInflater.from(parent.getContext()), parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull OrderVH holder, int position) {
            holder.bind(items.get(position));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class OrderVH extends RecyclerView.ViewHolder {
            private final ItemOrderCardBinding b;

            OrderVH(ItemOrderCardBinding b) {
                super(b.getRoot());
                this.b = b;
            }

            void bind(Order order) {
                b.tvOrderStoreName.setText(order.getOrderNumber());
                b.tvOrderStatusBadge.setText(OrderStateMachine.getDisplayLabel(order.getStatus()));
                String meta = "[" + order.getFulfillmentType() + "] " + order.getPaymentMethod();
                if (order.getTrackingNumber() != null && !order.getTrackingNumber().isEmpty()) {
                    meta += " • Resi: " + order.getTrackingNumber();
                } else if (order.getPickupCode() != null && !order.getPickupCode().isEmpty()) {
                    meta += " • Kode Ambil: " + order.getPickupCode();
                }
                if (order.getHandoverProofUri() != null && !order.getHandoverProofUri().isEmpty()) {
                    meta += " • Bukti ✓";
                }
                b.tvOrderNumber.setText(meta);
                b.tvOrderItemsSummary.setText(order.getItemsSummary() != null ? order.getItemsSummary() : "Pesanan Kriya");
                b.tvOrderTotal.setText(CurrencyFormatter.formatRupiah(order.getGrandTotal()));

                b.getRoot().setOnLongClickListener(v -> {
                    pendingHandoverOrderId = order.getOrderId();
                    handoverProofPicker.launch("image/*");
                    return true;
                });

                switch (order.getStatus()) {
                    case OrderStateMachine.STATUS_PACKED:
                        b.btnOrderAction.setText("Kirim / Proses");
                        b.btnOrderAction.setOnClickListener(v -> showShipOrderDialog(order));
                        break;
                    case OrderStateMachine.STATUS_RETURN:
                        b.btnOrderAction.setText("Tinjau Refund");
                        b.btnOrderAction.setOnClickListener(v -> showReturnDecisionDialog(order));
                        break;
                    default:
                        b.btnOrderAction.setText("Chat Pembeli");
                        b.btnOrderAction.setOnClickListener(v -> {
                            Intent intent = new Intent(SellerModeActivity.this, ChatRoomActivity.class);
                            intent.putExtra(ChatRoomActivity.EXTRA_THREAD_ROLE, ChatRoomActivity.ROLE_SELLER);
                            intent.putExtra(ChatRoomActivity.EXTRA_STORE_ID, activeStoreId);
                            intent.putExtra(ChatRoomActivity.EXTRA_CONTEXT_TYPE, "ORDER");
                            intent.putExtra(ChatRoomActivity.EXTRA_ORDER_ID, order.getOrderNumber());
                            intent.putExtra(ChatRoomActivity.EXTRA_FULFILLMENT_TYPE,
                                    order.getFulfillmentType() != null ? order.getFulfillmentType() : "DELIVERY");
                            intent.putExtra(ChatRoomActivity.EXTRA_STORE_NAME,
                                    activeStore != null ? activeStore.getName() : "Galeri Kriya");
                            startActivity(intent);
                        });
                        break;
                }
            }
        }
    }
}
