package com.warungka.app.ui.main;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Location;
import android.location.LocationManager;
import android.os.Bundle;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.media3.common.MediaItem;
import androidx.media3.common.Player;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.bumptech.glide.Glide;
import com.warungka.app.BuildConfig;
import com.warungka.app.R;
import com.warungka.app.adapter.VideoReelAdapter;
import com.warungka.app.data.network.SupabaseDataClient;
import com.warungka.app.data.network.TikTokApiService;
import com.warungka.app.databinding.FragmentVideoBinding;
import com.warungka.app.model.VideoReel;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.ui.components.VideoCommentsBottomSheet;
import com.warungka.app.ui.product.ProductDetailActivity;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.SessionManager;
import com.warungka.app.utils.TikTokAuthManager;
import com.warungka.app.viewmodel.VideoViewModel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

public class VideoFragment extends Fragment {

    private FragmentVideoBinding binding;
    private VideoViewModel viewModel;
    private WarungKaRepository repository;
    private TikTokAuthManager tikTokAuthManager;
    private VideoReelAdapter adapter;
    private ExoPlayer exoPlayer;
    private boolean isMuted = false;
    private boolean isNearbyTabActive = false;
    private String activePlayingReelId = "";
    private String pendingFocusVideoId = null;
    private final Set<String> countedSessionIds = new HashSet<>();

    public void focusVideoById(String videoId) {
        this.pendingFocusVideoId = videoId;
        if (binding == null || adapter == null || videoId == null || videoId.isEmpty()) return;
        for (int i = 0; i < adapter.getItemCount(); i++) {
            VideoReel r = adapter.getItem(i);
            if (r != null && videoId.equals(r.getId())) {
                final int targetIdx = i;
                pendingFocusVideoId = null;
                binding.viewPagerVideos.post(() -> {
                    if (binding != null && adapter != null && targetIdx < adapter.getItemCount()) {
                        binding.viewPagerVideos.setCurrentItem(targetIdx, false);
                        loadTikTokEmbedAt(targetIdx);
                    }
                });
                return;
            }
        }
    }

    private final ActivityResultLauncher<String[]> locationPermLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                boolean granted = Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_FINE_LOCATION))
                        || Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_COARSE_LOCATION));
                if (granted) {
                    activateNearbyFeedIfGpsReady();
                } else if (isAdded()) {
                    Toast.makeText(requireContext(), "Izin lokasi diperlukan untuk tab Terdekat", Toast.LENGTH_SHORT).show();
                }
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentVideoBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        viewModel = new ViewModelProvider(this).get(VideoViewModel.class);
        try {
            repository = WarungKaRepository.getInstance(requireContext());
            tikTokAuthManager = new TikTokAuthManager(requireContext());
        } catch (RuntimeException e) {
            repository = null;
            tikTokAuthManager = null;
        }

        applyStatusBarInsets();
        setupPager();
        setupInteractions();
        observeState();
        loadPublishedReels();
    }

    private void applyStatusBarInsets() {
        if (binding == null) return;
        ViewCompat.setOnApplyWindowInsetsListener(binding.layoutVideoTopBar, (v, insets) -> {
            Insets statusBars = insets.getInsets(WindowInsetsCompat.Type.statusBars());
            int extraTop = (int) (10f * getResources().getDisplayMetrics().density);
            v.setPadding(v.getPaddingLeft(), statusBars.top + extraTop, v.getPaddingRight(), v.getPaddingBottom());
            return insets;
        });
    }

    private void setupPager() {
        if (binding == null) return;
        adapter = new VideoReelAdapter(new VideoReelAdapter.OnReelActionListener() {
            @Override
            public void onBuyTaggedProduct(VideoReel.TaggedProduct product) {
                if (product == null || binding == null) return;
                Intent intent = new Intent(requireContext(), ProductDetailActivity.class);
                intent.putExtra(ProductDetailActivity.EXTRA_PRODUCT_ID, product.getProductId());
                startActivity(intent);
            }

            @Override
            public void onLikeToggle(VideoReel reel, Runnable rollback) {
                if (reel == null || !isAdded()) return;
                SessionManager session = new SessionManager(requireContext());
                String uid = session.getSupabaseUserId();
                String jwt = session.getSupabaseAccessToken();
                if (TextUtils.isEmpty(uid) || TextUtils.isEmpty(jwt)) {
                    rollback.run();
                    Toast.makeText(requireContext(), "Silakan masuk akun untuk menyukai video", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (repository != null) {
                    repository.setVideoLikeState(reel.getId(), reel.isLiked(), reel.getLikeCount());
                }
                SupabaseDataClient.SimpleCallback cb = (ok, msg) -> {
                    if (!ok && isAdded()) {
                        rollback.run();
                        if (repository != null) {
                            repository.setVideoLikeState(reel.getId(), reel.isLiked(), reel.getLikeCount());
                        }
                        Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show();
                    }
                };
                if (reel.isLiked()) {
                    SupabaseDataClient.likeVideo(uid, reel.getId(), jwt, cb);
                } else {
                    SupabaseDataClient.unlikeVideo(uid, reel.getId(), jwt, cb);
                }
            }

            @Override
            public void onCommentClick(VideoReel reel) {
                if (reel == null || binding == null || !isAdded()) return;
                VideoCommentsBottomSheet.show(
                        requireContext(),
                        reel.getId(),
                        reel.getCreatorName(),
                        () -> {
                            reel.setCommentCount(reel.getCommentCount() + 1);
                            if (repository != null) {
                                repository.setVideoCommentCount(reel.getId(), reel.getCommentCount());
                            }
                            if (adapter != null) adapter.notifyDataSetChanged();
                            Toast.makeText(requireContext(), "Komentar ditambahkan", Toast.LENGTH_SHORT).show();
                        }
                );
            }

            @Override
            public void onShareClick(VideoReel reel) {
                if (reel == null || binding == null || !isAdded()) return;
                Intent sendIntent = new Intent(Intent.ACTION_SEND);
                sendIntent.setType("text/plain");
                String text = reel.getCreatorName()
                        + (TextUtils.isEmpty(reel.getCaption()) ? "" : "\n" + reel.getCaption())
                        + (TextUtils.isEmpty(reel.getVideoUrl()) ? "" : "\n" + reel.getVideoUrl());
                sendIntent.putExtra(Intent.EXTRA_TEXT, text);
                startActivity(Intent.createChooser(sendIntent, "Bagikan Video Karya"));
            }

            @Override
            public void onFollowClick(VideoReel reel, Runnable rollback) {
                if (reel == null || !isAdded()) return;
                String shopId = reel.getShopId();
                if (TextUtils.isEmpty(shopId)) {
                    rollback.run();
                    Toast.makeText(requireContext(), "ID toko tidak tersedia", Toast.LENGTH_SHORT).show();
                    return;
                }
                SessionManager session = new SessionManager(requireContext());
                String uid = session.getSupabaseUserId();
                String jwt = session.getSupabaseAccessToken();
                if (TextUtils.isEmpty(uid) || TextUtils.isEmpty(jwt)) {
                    rollback.run();
                    Toast.makeText(requireContext(), "Silakan masuk akun untuk mengikuti toko", Toast.LENGTH_SHORT).show();
                    return;
                }
                if (repository != null) {
                    repository.setStoreFollowedLocal(shopId, reel.isFollowing());
                }
                SupabaseDataClient.SimpleCallback cb = (ok, msg) -> {
                    if (!isAdded()) return;
                    if (!ok) {
                        rollback.run();
                        if (repository != null) {
                            repository.setStoreFollowedLocal(shopId, reel.isFollowing());
                        }
                        Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(requireContext(),
                                reel.isFollowing() ? "Mengikuti " + reel.getCreatorName() : "Batal mengikuti",
                                Toast.LENGTH_SHORT).show();
                    }
                };
                if (reel.isFollowing()) {
                    SupabaseDataClient.followShop(uid, shopId, jwt, cb);
                } else {
                    SupabaseDataClient.unfollowShop(uid, shopId, jwt, cb);
                }
            }
        });

        binding.viewPagerVideos.setAdapter(adapter);
        binding.viewPagerVideos.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                super.onPageSelected(position);
                // The pager can report a stale position after the list shrank
                // (e.g. refresh returned no reels) - never index into nothing.
                if (adapter == null || position < 0 || position >= adapter.getItemCount()) return;
                try {
                    loadTikTokEmbedAt(position);
                } catch (RuntimeException ignored) {
                    // A single broken reel must not force-close the tab.
                }
            }
        });
    }

    private void loadPublishedReels() {
        if (binding == null || viewModel == null) return;

        List<VideoReel> saved;
        try {
            saved = repository != null ? repository.getPublishedReels() : null;
        } catch (RuntimeException e) {
            saved = null;
        }
        if (saved == null) saved = Collections.emptyList();

        if (saved.isEmpty()) {
            viewModel.setReelsFromServer(Collections.emptyList());
        } else {
            viewModel.setReelsFromServer(saved);
        }

        if (repository != null && isAdded()) {
            SessionManager session = new SessionManager(requireContext());
            String jwt = session.getSupabaseAccessToken();
            String uid = session.getSupabaseUserId();
            List<String> initialIds = new ArrayList<>();
            for (VideoReel r : saved) {
                if (r != null && !TextUtils.isEmpty(r.getId())) initialIds.add(r.getId());
            }
            if (!initialIds.isEmpty()) {
                SupabaseDataClient.fetchVideoSocialStates(uid, jwt, initialIds, repository, (sOk, sMsg) -> {
                    if (!sOk || !isAdded() || binding == null || viewModel == null) return;
                    try {
                        List<VideoReel> updated = repository.getPublishedReels();
                        if (updated != null && !updated.isEmpty()) viewModel.setReelsFromServer(updated);
                    } catch (RuntimeException ignored) {
                    }
                });
            }
            SupabaseDataClient.syncPublicCatalog(repository, jwt, (ok, msg) -> {
                if (!ok || !isAdded() || binding == null || viewModel == null) return;
                try {
                    List<VideoReel> refreshed = repository.getPublishedReels();
                    if (refreshed != null && !refreshed.isEmpty()) {
                        viewModel.setReelsFromServer(refreshed);
                        List<String> ids = new ArrayList<>();
                        for (VideoReel r : refreshed) {
                            if (r != null && !TextUtils.isEmpty(r.getId())) ids.add(r.getId());
                        }
                        if (!ids.isEmpty()) {
                            SupabaseDataClient.fetchVideoSocialStates(uid, jwt, ids, repository, (sOk, sMsg) -> {
                                if (!sOk || !isAdded() || binding == null || viewModel == null) return;
                                List<VideoReel> synced = repository.getPublishedReels();
                                if (synced != null && !synced.isEmpty()) viewModel.setReelsFromServer(synced);
                            });
                        }
                    }
                } catch (RuntimeException ignored) {
                }
            });
        }
        if (saved.isEmpty()) return;

        // Refresh cover_image_url & embed_link via POST /v2/video/query/
        if (tikTokAuthManager != null && tikTokAuthManager.isConnected()) {
            List<String> ids = new ArrayList<>();
            for (VideoReel r : saved) {
                if (r != null && !TextUtils.isEmpty(r.getId())) ids.add(r.getId());
            }
            if (ids.isEmpty()) return;
            try {
                tikTokAuthManager.queryFreshVideos(ids, new TikTokAuthManager.VideoListCallback() {
                    @Override
                    public void onLoaded(List<TikTokApiService.TikTokVideo> videos) {
                        if (videos == null || videos.isEmpty() || !isAdded() || binding == null) return;
                        try {
                            for (TikTokApiService.TikTokVideo v : videos) {
                                if (v == null || TextUtils.isEmpty(v.id)) continue;
                                repository.updatePublishedReelUrls(v.id, v.coverImageUrl, v.embedLink);
                            }
                            viewModel.setReelsFromServer(repository.getPublishedReels());
                        } catch (RuntimeException ignored) {
                            // Keep showing the cached reels if the refresh fails.
                        }
                    }

                    @Override
                    public void onError(String message) {
                        // Offline / expired token: cached reels stay on screen.
                    }
                });
            } catch (RuntimeException ignored) {
                // Network layer unavailable - cached reels are still displayed.
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private void loadTikTokEmbedAt(int position) {
        if (binding == null || adapter == null) return;

        VideoReel reel = adapter.getItem(position);
        if (reel == null) return;

        View child = binding.viewPagerVideos.getChildAt(0);
        if (!(child instanceof RecyclerView)) return;
        RecyclerView.ViewHolder vh = ((RecyclerView) child).findViewHolderForAdapterPosition(position);
        if (!(vh instanceof VideoReelAdapter.ReelViewHolder)) return;

        VideoReelAdapter.ReelViewHolder holder = (VideoReelAdapter.ReelViewHolder) vh;
        holder.binding.imgReelCoverPlaceholder.setVisibility(View.VISIBLE);

        try {
            Glide.with(this)
                    .load(reel.getThumbnailUrl())
                    .error(R.drawable.ic_logo_warungka)
                    .into(holder.binding.imgReelCoverPlaceholder);
        } catch (RuntimeException ignored) {
            // Placeholder drawable already covers the empty image case.
        }

        String embedUrl = reel.getVideoUrl();
        if (!isLoadableUrl(embedUrl)) {
            holder.binding.webViewReel.setVisibility(View.GONE);
            holder.binding.playerView.setVisibility(View.GONE);
            return;
        }

        String cleanUrl = embedUrl.trim();
        String lower = cleanUrl.toLowerCase(Locale.ROOT);
        boolean isDirectVideo = lower.contains("/seller-videos/")
                || lower.endsWith(".mp4")
                || lower.endsWith(".webm")
                || lower.endsWith(".mov");

        if (isDirectVideo) {
            activePlayingReelId = reel.getId();
            holder.binding.webViewReel.setVisibility(View.GONE);
            holder.binding.playerView.setVisibility(View.VISIBLE);
            ensureExoPlayer();
            detachAllOtherPlayerViews(holder.binding.playerView);
            holder.binding.playerView.setPlayer(exoPlayer);
            exoPlayer.setMediaItem(MediaItem.fromUri(cleanUrl));
            exoPlayer.setRepeatMode(Player.REPEAT_MODE_ONE);
            exoPlayer.setVolume(isMuted ? 0f : 1f);
            exoPlayer.prepare();
            exoPlayer.setPlayWhenReady(true);
            holder.binding.imgReelCoverPlaceholder.setVisibility(View.GONE);

            holder.binding.btnMuteToggle.setText(isMuted ? "Bisu" : "Suara");
            holder.binding.btnMuteToggle.setOnClickListener(v -> {
                isMuted = !isMuted;
                if (exoPlayer != null) exoPlayer.setVolume(isMuted ? 0f : 1f);
                holder.binding.btnMuteToggle.setText(isMuted ? "Bisu" : "Suara");
            });
            holder.binding.playerView.setOnClickListener(v -> {
                if (exoPlayer != null) {
                    exoPlayer.setPlayWhenReady(!exoPlayer.getPlayWhenReady());
                }
            });
            return;
        }

        if (exoPlayer != null) {
            exoPlayer.pause();
        }
        holder.binding.playerView.setVisibility(View.GONE);

        try {
            WebView webView = holder.binding.webViewReel;
            WebSettings settings = webView.getSettings();
            settings.setJavaScriptEnabled(true);
            settings.setDomStorageEnabled(true);
            settings.setAllowFileAccess(false);
            settings.setAllowContentAccess(false);
            webView.setVerticalScrollBarEnabled(false);
            webView.setHorizontalScrollBarEnabled(false);
            webView.setWebViewClient(new WebViewClient() {
                @Override
                public void onPageFinished(WebView view, String url) {
                    if (binding == null) return;
                    holder.binding.imgReelCoverPlaceholder.setVisibility(View.GONE);
                    holder.binding.webViewReel.setVisibility(View.VISIBLE);
                }
            });
            webView.setVisibility(View.VISIBLE);
            webView.loadUrl(cleanUrl);
        } catch (RuntimeException e) {
            holder.binding.imgReelCoverPlaceholder.setVisibility(View.VISIBLE);
            holder.binding.webViewReel.setVisibility(View.GONE);
        }
    }

    private void ensureExoPlayer() {
        if (exoPlayer == null && isAdded()) {
            exoPlayer = new ExoPlayer.Builder(requireContext()).build();
            exoPlayer.addListener(new Player.Listener() {
                @Override
                public void onPlaybackStateChanged(int playbackState) {
                    maybeCountVideoView();
                }

                @Override
                public void onPlayWhenReadyChanged(boolean playWhenReady, int reason) {
                    maybeCountVideoView();
                }
            });
        }
    }

    private void maybeCountVideoView() {
        if (exoPlayer == null || TextUtils.isEmpty(activePlayingReelId)) return;
        if (exoPlayer.getPlayWhenReady() && exoPlayer.getPlaybackState() == Player.STATE_READY) {
            if (countedSessionIds.add(activePlayingReelId)) {
                final String countedId = activePlayingReelId;
                if (repository != null) {
                    repository.incrementVideoViewLocal(countedId);
                }
                SupabaseDataClient.incrementVideoViews(countedId, null);
            }
        }
    }

    private void detachAllOtherPlayerViews(androidx.media3.ui.PlayerView activeView) {
        if (binding == null) return;
        View child = binding.viewPagerVideos.getChildAt(0);
        if (!(child instanceof RecyclerView)) return;
        RecyclerView rv = (RecyclerView) child;
        for (int i = 0; i < rv.getChildCount(); i++) {
            RecyclerView.ViewHolder vh = rv.getChildViewHolder(rv.getChildAt(i));
            if (vh instanceof VideoReelAdapter.ReelViewHolder) {
                androidx.media3.ui.PlayerView pv = ((VideoReelAdapter.ReelViewHolder) vh).binding.playerView;
                if (pv != activeView && pv.getPlayer() != null) {
                    pv.setPlayer(null);
                }
            }
        }
    }

    private boolean isLoadableUrl(String url) {
        if (TextUtils.isEmpty(url)) return false;
        String trimmed = url.trim().toLowerCase(Locale.ROOT);
        return trimmed.startsWith("https://") || trimmed.startsWith("http://");
    }

    private void setupInteractions() {
        if (binding == null) return;

        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnConnectTikTokVideo);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnRefreshVideos);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnSearchVideo);

        if (!BuildConfig.TIKTOK_ENABLED) {
            binding.btnConnectTikTokVideo.setVisibility(View.GONE);
        } else {
            binding.btnConnectTikTokVideo.setVisibility(View.VISIBLE);
            binding.btnConnectTikTokVideo.setOnClickListener(v -> {
                if (binding == null || tikTokAuthManager == null) return;
                if (!tikTokAuthManager.isConnected()) {
                    try {
                        tikTokAuthManager.authorize(requireActivity());
                    } catch (RuntimeException e) {
                        Toast.makeText(requireContext(), "Tidak dapat membuka login TikTok", Toast.LENGTH_SHORT).show();
                    }
                } else {
                    startActivity(new Intent(requireContext(), SellerModeActivity.class));
                }
            });
        }

        binding.btnRefreshVideos.setOnClickListener(v -> loadPublishedReels());
        binding.btnSearchVideo.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), SearchActivity.class)));
        binding.tabVideoNearby.setOnClickListener(v -> activateNearbyFeedIfGpsReady());
        binding.tabVideoForYou.setOnClickListener(v -> {
            isNearbyTabActive = false;
            updateFeedTabStyles();
            loadPublishedReels();
        });
    }

    private void updateFeedTabStyles() {
        if (binding == null) return;
        binding.tabVideoNearby.setAlpha(isNearbyTabActive ? 1.0f : 0.65f);
        binding.tabVideoForYou.setAlpha(isNearbyTabActive ? 0.65f : 1.0f);
    }

    private void activateNearbyFeedIfGpsReady() {
        if (!isAdded()) return;
        boolean fine = ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        boolean coarse = ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        if (!fine && !coarse) {
            locationPermLauncher.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            });
            return;
        }
        LocationManager lm = (LocationManager) requireContext().getSystemService(Context.LOCATION_SERVICE);
        boolean gpsOn = lm != null && (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
                || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER));
        if (!gpsOn) {
            new AlertDialog.Builder(requireContext())
                    .setTitle("Aktifkan Lokasi / GPS")
                    .setMessage("Tab Terdekat memerlukan GPS/Lokasi aktif untuk menampilkan video dari toko terdekat.")
                    .setPositiveButton("Buka Pengaturan Lokasi", (d, w) ->
                            startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)))
                    .setNegativeButton("Batal", null)
                    .show();
            return;
        }

        isNearbyTabActive = true;
        updateFeedTabStyles();
        try {
            Location loc = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER);
            if (loc == null) loc = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER);
            if (loc != null) {
                Toast.makeText(requireContext(),
                        String.format(Locale.US, "Menampilkan video terdekat (%.3f, %.3f)",
                                loc.getLatitude(), loc.getLongitude()),
                        Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(requireContext(), "Lokasi aktif • Memuat video terdekat", Toast.LENGTH_SHORT).show();
            }
        } catch (SecurityException ignored) {
        }
        loadPublishedReels();
    }

    private void observeState() {
        if (binding == null) return;

        viewModel.getUiState().observe(getViewLifecycleOwner(), state -> {
            if (binding == null) return;
            boolean loading = state == VideoViewModel.UiState.LOADING;
            boolean empty = state == VideoViewModel.UiState.EMPTY || state == VideoViewModel.UiState.ERROR;
            boolean content = state == VideoViewModel.UiState.CONTENT;

            binding.progressVideoLoading.setVisibility(loading ? View.VISIBLE : View.GONE);
            binding.layoutVideoEmpty.setVisibility(empty ? View.VISIBLE : View.GONE);
            binding.viewPagerVideos.setVisibility(content ? View.VISIBLE : View.GONE);
        });

        viewModel.getReels().observe(getViewLifecycleOwner(), reels -> {
            if (binding == null || adapter == null) return;
            adapter.setReels(reels);

            if (reels == null || reels.isEmpty()) {
                // Never leave the pager pointing at a page index that no longer exists.
                if (binding.viewPagerVideos.getCurrentItem() != 0) {
                    binding.viewPagerVideos.setCurrentItem(0, false);
                }
                return;
            }
            binding.viewPagerVideos.post(() -> {
                if (binding == null || adapter == null || adapter.getItemCount() == 0) return;
                if (pendingFocusVideoId != null && !pendingFocusVideoId.isEmpty()) {
                    for (int i = 0; i < adapter.getItemCount(); i++) {
                        VideoReel r = adapter.getItem(i);
                        if (r != null && pendingFocusVideoId.equals(r.getId())) {
                            pendingFocusVideoId = null;
                            binding.viewPagerVideos.setCurrentItem(i, false);
                            try {
                                loadTikTokEmbedAt(i);
                            } catch (RuntimeException ignored) {
                            }
                            return;
                        }
                    }
                }
                int target = Math.min(binding.viewPagerVideos.getCurrentItem(), adapter.getItemCount() - 1);
                if (target < 0) target = 0;
                try {
                    loadTikTokEmbedAt(target);
                } catch (RuntimeException ignored) {
                    // Keep the cover placeholder if the embed cannot be created.
                }
            });
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        if (binding != null) loadPublishedReels();
    }

    @Override
    public void onPause() {
        super.onPause();
        if (exoPlayer != null) exoPlayer.pause();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (hidden) {
            if (exoPlayer != null) exoPlayer.pause();
        } else if (binding != null) {
            loadPublishedReels();
        }
    }

    @Override
    public void onDestroyView() {
        if (exoPlayer != null) {
            exoPlayer.release();
            exoPlayer = null;
        }
        if (binding != null) {
            binding.viewPagerVideos.setAdapter(null);
        }
        adapter = null;
        super.onDestroyView();
        binding = null;
    }
}
