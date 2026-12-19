package com.warungka.app.ui.main;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.button.MaterialButton;
import com.warungka.app.BuildConfig;
import com.warungka.app.R;
import com.warungka.app.data.network.SupabaseDataClient;
import com.warungka.app.data.network.SupabaseRealtimeClient;
import com.warungka.app.databinding.ActivityFollowedShopsBinding;
import com.warungka.app.model.Store;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.SessionManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class FollowedShopsActivity extends AppCompatActivity {

    private ActivityFollowedShopsBinding binding;
    private SessionManager sessionManager;
    private FollowedShopAdapter adapter;
    private final SupabaseRealtimeClient realtimeClient = new SupabaseRealtimeClient();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        binding = ActivityFollowedShopsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        sessionManager = new SessionManager(this);
        applyInsets();
        setupRecycler();
        setupInteractions();
        loadFollowedShops();
    }

    private void applyInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.layoutFollowedHeader, (v, insets) -> {
            Insets statusBars = insets.getInsets(WindowInsetsCompat.Type.statusBars());
            v.setPadding(v.getPaddingLeft(), statusBars.top + 12, v.getPaddingRight(), v.getPaddingBottom());
            return insets;
        });
    }

    private void setupRecycler() {
        adapter = new FollowedShopAdapter(new FollowedShopAdapter.Listener() {
            @Override
            public void onVisitShop(Store store) {
                Intent intent = new Intent(FollowedShopsActivity.this, StoreProfileActivity.class);
                intent.putExtra(StoreProfileActivity.EXTRA_STORE_ID, store.getId());
                startActivity(intent);
            }

            @Override
            public void onUnfollowShop(Store store) {
                String userId = sessionManager.getSupabaseUserId();
                String jwt = sessionManager.getSupabaseAccessToken();
                SupabaseDataClient.unfollowShop(userId, store.getId(), jwt, (ok, msg) -> {
                    if (isFinishing() || binding == null) return;
                    if (ok) {
                        adapter.removeStoreById(store.getId());
                        updateHeaderAndEmptyState(adapter.getItemCount(), null);
                        Toast.makeText(FollowedShopsActivity.this,
                                "Berhenti mengikuti " + store.getName(), Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(FollowedShopsActivity.this, msg, Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
        binding.rvFollowedShops.setLayoutManager(new LinearLayoutManager(this));
        binding.rvFollowedShops.setAdapter(adapter);
    }

    private void setupInteractions() {
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackFollowed);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnRetryFollowed);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnExploreDirectory);

        binding.btnBackFollowed.setOnClickListener(v -> finish());
        binding.btnRetryFollowed.setOnClickListener(v -> loadFollowedShops());
        binding.btnExploreDirectory.setOnClickListener(v ->
                startActivity(new Intent(this, GalleryDirectoryActivity.class)));
    }

    private void loadFollowedShops() {
        if (binding == null) return;
        binding.progressFollowed.setVisibility(View.VISIBLE);
        binding.layoutFollowedEmpty.setVisibility(View.GONE);

        String userId = sessionManager.getSupabaseUserId();
        String jwt = sessionManager.getSupabaseAccessToken();

        SupabaseDataClient.fetchFollowedShops(userId, jwt, new SupabaseDataClient.ShopsCallback() {
            @Override
            public void onSuccess(List<Store> stores) {
                if (isFinishing() || binding == null) return;
                binding.progressFollowed.setVisibility(View.GONE);
                adapter.submitList(stores);
                updateHeaderAndEmptyState(stores.size(), null);
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || binding == null) return;
                binding.progressFollowed.setVisibility(View.GONE);
                adapter.submitList(new ArrayList<>());
                updateHeaderAndEmptyState(0, message);
            }
        });
    }

    private void updateHeaderAndEmptyState(int count, String errorMessage) {
        if (binding == null) return;
        binding.tvFollowedCount.setText(count + " toko diikuti");
        boolean isEmpty = count == 0;
        binding.rvFollowedShops.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
        binding.layoutFollowedEmpty.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        if (isEmpty) {
            if (errorMessage != null && !errorMessage.trim().isEmpty()) {
                binding.tvFollowedEmptyTitle.setText("Gagal Memuat Galeri Diikuti");
                binding.tvFollowedEmptyDesc.setText(errorMessage);
            } else {
                binding.tvFollowedEmptyTitle.setText("Belum Ada Galeri Diikuti");
                binding.tvFollowedEmptyDesc.setText("Ikuti galeri kriya favoritmu agar mudah melihat produk baru dan promo terbaru.");
            }
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        realtimeClient.setListener(new SupabaseRealtimeClient.RealtimeListener() {
            @Override
            public void onTableChange(String table, String rawJsonPayload) {
                if ("shop_followers".equals(table) && !isFinishing() && binding != null) {
                    loadFollowedShops();
                }
            }

            @Override
            public void onConnectionStateChanged(boolean connected) {
                if (connected) {
                    realtimeClient.subscribeTable("shop_followers");
                }
            }
        });
        realtimeClient.connect(
                BuildConfig.SUPABASE_URL,
                BuildConfig.SUPABASE_ANON_KEY,
                sessionManager.getSupabaseAccessToken()
        );
    }

    @Override
    protected void onStop() {
        super.onStop();
        realtimeClient.disconnect();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        binding = null;
    }

    private static final class FollowedShopAdapter extends RecyclerView.Adapter<FollowedShopAdapter.VH> {

        interface Listener {
            void onVisitShop(Store store);
            void onUnfollowShop(Store store);
        }

        private final List<Store> items = new ArrayList<>();
        private final Listener listener;

        FollowedShopAdapter(Listener listener) {
            this.listener = listener;
        }

        void submitList(List<Store> stores) {
            items.clear();
            if (stores != null) items.addAll(stores);
            notifyDataSetChanged();
        }

        void removeStoreById(String shopId) {
            for (int i = 0; i < items.size(); i++) {
                if (items.get(i).getId().equals(shopId)) {
                    items.remove(i);
                    notifyItemRemoved(i);
                    break;
                }
            }
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_followed_shop, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            Store s = items.get(position);
            String name = s.getName() != null ? s.getName() : "Toko";
            String initials = name.length() >= 2
                    ? name.substring(0, 2).toUpperCase(Locale.ROOT)
                    : name.toUpperCase(Locale.ROOT);
            String bannerUrl = com.warungka.app.utils.StorageUrlHelper.resolveShopAsset(s.getBannerUri());
            String finalBanner = !android.text.TextUtils.isEmpty(bannerUrl)
                    ? bannerUrl
                    : "file:///android_asset/images/banner_home_kriya.jfif";
            com.bumptech.glide.Glide.with(holder.itemView.getContext())
                    .load(finalBanner)
                    .centerCrop()
                    .error(R.drawable.ic_logo_warungka)
                    .into(holder.imgBanner);

            String avatarUrl = com.warungka.app.utils.StorageUrlHelper.resolveShopAsset(s.getAvatarUri());
            if (!android.text.TextUtils.isEmpty(avatarUrl)) {
                holder.tvInitial.setVisibility(View.GONE);
                holder.imgLogo.setVisibility(View.VISIBLE);
                holder.imgLogo.clearColorFilter();
                androidx.core.widget.ImageViewCompat.setImageTintList(holder.imgLogo, null);
                com.bumptech.glide.Glide.with(holder.itemView.getContext())
                        .load(avatarUrl)
                        .circleCrop()
                        .error(R.drawable.ic_store)
                        .into(holder.imgLogo);
            } else {
                holder.imgLogo.setVisibility(View.GONE);
                holder.tvInitial.setVisibility(View.VISIBLE);
                holder.tvInitial.setText(initials);
            }

            holder.tvName.setText(name);
            holder.tvMeta.setText(String.format(Locale.US, "%s • ★ %.1f", s.getCategory(), s.getRating()));
            holder.tvAddress.setText(s.getAddress() != null && !s.getAddress().isEmpty()
                    ? s.getAddress() : "Tasikmalaya");

            if (s.isOpen()) {
                holder.tvStatus.setText("Buka");
                holder.tvStatus.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                        holder.itemView.getContext().getColor(R.color.emerald_primary)));
                holder.tvStatus.setTextColor(holder.itemView.getContext().getColor(R.color.surface_white));
            } else {
                holder.tvStatus.setText("Tutup");
                holder.tvStatus.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xFF6B7280));
                holder.tvStatus.setTextColor(holder.itemView.getContext().getColor(R.color.surface_white));
            }

            holder.itemView.setOnClickListener(v -> listener.onVisitShop(s));
            holder.btnVisit.setOnClickListener(v -> listener.onVisitShop(s));
            holder.btnUnfollow.setOnClickListener(v -> listener.onUnfollowShop(s));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static final class VH extends RecyclerView.ViewHolder {
            final android.widget.ImageView imgBanner;
            final android.widget.ImageView imgLogo;
            final TextView tvInitial;
            final TextView tvName;
            final TextView tvStatus;
            final TextView tvMeta;
            final TextView tvAddress;
            final MaterialButton btnUnfollow;
            final MaterialButton btnVisit;

            VH(@NonNull View itemView) {
                super(itemView);
                imgBanner = itemView.findViewById(R.id.imgFollowedShopBanner);
                imgLogo = itemView.findViewById(R.id.imgFollowedShopLogo);
                tvInitial = itemView.findViewById(R.id.tvShopInitial);
                tvName = itemView.findViewById(R.id.tvFollowedShopName);
                tvStatus = itemView.findViewById(R.id.tvFollowedShopStatus);
                tvMeta = itemView.findViewById(R.id.tvFollowedShopMeta);
                tvAddress = itemView.findViewById(R.id.tvFollowedShopAddress);
                btnUnfollow = itemView.findViewById(R.id.btnUnfollowShop);
                btnVisit = itemView.findViewById(R.id.btnVisitShop);
            }
        }
    }
}
