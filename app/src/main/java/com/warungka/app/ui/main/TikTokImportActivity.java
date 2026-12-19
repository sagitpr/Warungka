package com.warungka.app.ui.main;

import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.warungka.app.R;
import com.warungka.app.data.network.TikTokApiService;
import com.warungka.app.databinding.ActivityTiktokImportBinding;
import com.warungka.app.databinding.ItemTiktokVideoBinding;
import com.warungka.app.model.Product;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.utils.AvatarUtils;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.SessionManager;
import com.warungka.app.utils.TikTokAuthManager;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Lets the seller pick TikTok videos, link them to one of their products and
 * publish them to the WarungKa reels feed.
 */
public class TikTokImportActivity extends AppCompatActivity {

    private ActivityTiktokImportBinding binding;
    private TikTokAuthManager tikTokAuthManager;
    private SessionManager sessionManager;
    private WarungKaRepository repository;

    private final List<TikTokApiService.TikTokVideo> videos = new ArrayList<>();
    private final Set<String> selectedIds = new LinkedHashSet<>();
    private VideoAdapter adapter;
    private Product linkedProduct;
    private boolean isSubmitting = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityTiktokImportBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        tikTokAuthManager = new TikTokAuthManager(this);
        sessionManager = new SessionManager(this);
        repository = WarungKaRepository.getInstance(this);

        binding.btnBackImport.setOnClickListener(v -> finish());
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnLinkProduct);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnSaveReels);

        if (!tikTokAuthManager.isConnected()) {
            Toast.makeText(this, "Hubungkan akun TikTok terlebih dahulu", Toast.LENGTH_SHORT).show();
            tikTokAuthManager.authorize(this);
            finish();
            return;
        }

        String displayName = sessionManager.getTikTokDisplayName();
        binding.tvTikTokAccountName.setText(TextUtils.isEmpty(displayName)
                ? "Akun TikTok Terhubung" : displayName);
        AvatarUtils.display(binding.imgTikTokAccount, sessionManager.getTikTokAvatarUrl());

        adapter = new VideoAdapter();
        binding.rvTikTokVideos.setLayoutManager(new GridLayoutManager(this, 2));
        binding.rvTikTokVideos.setAdapter(adapter);

        binding.btnLinkProduct.setOnClickListener(v -> showProductPicker());
        binding.btnSaveReels.setOnClickListener(v -> saveSelectedReels());

        loadVideos();
    }

    private void loadVideos() {
        binding.progressImport.setVisibility(View.VISIBLE);
        binding.tvImportEmpty.setVisibility(View.GONE);
        tikTokAuthManager.fetchVideoList(new TikTokAuthManager.VideoListCallback() {
            @Override
            public void onLoaded(List<TikTokApiService.TikTokVideo> loaded) {
                binding.progressImport.setVisibility(View.GONE);
                videos.clear();
                if (loaded != null) {
                    Set<String> seen = new LinkedHashSet<>();
                    for (TikTokApiService.TikTokVideo v : loaded) {
                        if (v != null && !TextUtils.isEmpty(v.id) && seen.add(v.id)) {
                            videos.add(v);
                        }
                    }
                }
                adapter.notifyDataSetChanged();
                if (videos.isEmpty()) {
                    binding.tvImportEmpty.setVisibility(View.VISIBLE);
                }
            }

            @Override
            public void onError(String message) {
                binding.progressImport.setVisibility(View.GONE);
                binding.tvImportEmpty.setVisibility(View.VISIBLE);
                binding.tvImportEmpty.setText("Gagal memuat video: " + message);
            }
        });
    }

    private void showProductPicker() {
        List<Product> products = repository.getSellerProducts(sessionManager.getActiveSellerStoreId());
        if (products.isEmpty()) {
            Toast.makeText(this, "Belum ada produk untuk ditautkan", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] names = new String[products.size() + 1];
        names[0] = "Tanpa tautan produk";
        for (int i = 0; i < products.size(); i++) {
            names[i + 1] = products.get(i).getName();
        }
        new AlertDialog.Builder(this)
                .setTitle("Tautkan Produk")
                .setItems(names, (dialog, which) -> {
                    linkedProduct = which == 0 ? null : products.get(which - 1);
                    binding.btnLinkProduct.setText(linkedProduct == null
                            ? "Tautkan Produk: Belum dipilih"
                            : "Tautkan Produk: " + linkedProduct.getName());
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void saveSelectedReels() {
        if (isSubmitting) return;
        if (selectedIds.isEmpty()) {
            Toast.makeText(this, "Centang minimal satu video", Toast.LENGTH_SHORT).show();
            return;
        }
        isSubmitting = true;
        binding.btnSaveReels.setEnabled(false);

        String creator = sessionManager.getTikTokDisplayName();
        String creatorAvatar = sessionManager.getTikTokAvatarUrl();
        String productId = linkedProduct != null ? linkedProduct.getId() : null;
        int saved = 0;
        Set<String> savedNow = new LinkedHashSet<>();

        for (TikTokApiService.TikTokVideo video : videos) {
            if (video == null || TextUtils.isEmpty(video.id)) continue;
            if (!selectedIds.contains(video.id) || !savedNow.add(video.id)) continue;
            repository.savePublishedReel(
                    video.id,
                    video.title,
                    video.videoDescription,
                    video.duration,
                    video.coverImageUrl,
                    video.embedLink,
                    video.shareUrl,
                    TextUtils.isEmpty(creator) ? "Kreator WarungKa" : creator,
                    creatorAvatar,
                    productId
            );
            saved++;
        }

        Toast.makeText(this, saved + " video ditayangkan ke tab Video", Toast.LENGTH_SHORT).show();
        finish();
    }

    private String formatDuration(int seconds) {
        return String.format(Locale.US, "%02d:%02d", seconds / 60, seconds % 60);
    }

    private void updateSaveButton() {
        binding.btnSaveReels.setText(selectedIds.isEmpty()
                ? "Simpan ke Feed Video"
                : "Simpan ke Feed Video (" + selectedIds.size() + ")");
    }

    private class VideoAdapter extends RecyclerView.Adapter<VideoAdapter.VH> {

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new VH(ItemTiktokVideoBinding.inflate(
                    LayoutInflater.from(parent.getContext()), parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            holder.bind(videos.get(position));
        }

        @Override
        public int getItemCount() {
            return videos.size();
        }

        class VH extends RecyclerView.ViewHolder {
            private final ItemTiktokVideoBinding b;

            VH(ItemTiktokVideoBinding b) {
                super(b.getRoot());
                this.b = b;
            }

            void bind(TikTokApiService.TikTokVideo video) {
                String caption = !TextUtils.isEmpty(video.videoDescription)
                        ? video.videoDescription : video.title;
                b.tvVideoCaption.setText(TextUtils.isEmpty(caption) ? "Video TikTok" : caption);
                b.tvVideoDuration.setText(formatDuration(video.duration));

                Glide.with(TikTokImportActivity.this)
                        .load(video.coverImageUrl)
                        .centerCrop()
                        .error(R.drawable.ic_logo_warungka)
                        .into(b.imgVideoCover);

                setSelected(b, selectedIds.contains(video.id));

                b.getRoot().setOnClickListener(v -> {
                    if (selectedIds.contains(video.id)) {
                        selectedIds.remove(video.id);
                        setSelected(b, false);
                    } else {
                        selectedIds.add(video.id);
                        setSelected(b, true);
                    }
                    updateSaveButton();
                });
            }

            private void setSelected(ItemTiktokVideoBinding b, boolean selected) {
                b.overlaySelected.setVisibility(selected ? View.VISIBLE : View.GONE);
                b.tvSelectedMark.setVisibility(selected ? View.VISIBLE : View.GONE);
            }
        }
    }
}
