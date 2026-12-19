package com.warungka.app.ui.main;

import android.annotation.SuppressLint;
import android.content.Intent;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.bumptech.glide.Glide;
import com.warungka.app.BuildConfig;
import com.warungka.app.R;
import com.warungka.app.adapter.VideoReelAdapter;
import com.warungka.app.data.network.TikTokApiService;
import com.warungka.app.databinding.FragmentVideoBinding;
import com.warungka.app.model.VideoReel;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.ui.product.ProductDetailActivity;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.TikTokAuthManager;
import com.warungka.app.viewmodel.VideoViewModel;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class VideoFragment extends Fragment {

    private FragmentVideoBinding binding;
    private VideoViewModel viewModel;
    private WarungKaRepository repository;
    private TikTokAuthManager tikTokAuthManager;
    private VideoReelAdapter adapter;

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
            public void onCommentClick(VideoReel reel) {
                if (reel == null || binding == null) return;
                Toast.makeText(requireContext(), "Komentar untuk " + reel.getCreatorName(), Toast.LENGTH_SHORT).show();
            }

            @Override
            public void onShareClick(VideoReel reel) {
                if (binding == null) return;
                Toast.makeText(requireContext(), "Bagikan video karya", Toast.LENGTH_SHORT).show();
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
            return;
        }
        viewModel.setReelsFromServer(saved);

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
            // No embed link yet: keep the cover placeholder instead of loading an invalid URL.
            holder.binding.webViewReel.setVisibility(View.GONE);
            return;
        }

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
            webView.loadUrl(embedUrl.trim());
        } catch (RuntimeException e) {
            // WebView unavailable (missing system component) - fall back to the cover image.
            holder.binding.imgReelCoverPlaceholder.setVisibility(View.VISIBLE);
            holder.binding.webViewReel.setVisibility(View.GONE);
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
        binding.tabVideoNearby.setOnClickListener(v ->
                Toast.makeText(requireContext(), "Menampilkan video terdekat", Toast.LENGTH_SHORT).show());
        binding.tabVideoForYou.setOnClickListener(v ->
                Toast.makeText(requireContext(), "Menampilkan video untukmu", Toast.LENGTH_SHORT).show());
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
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden && binding != null) loadPublishedReels();
    }

    @Override
    public void onDestroyView() {
        if (binding != null) {
            binding.viewPagerVideos.setAdapter(null);
        }
        adapter = null;
        super.onDestroyView();
        binding = null;
    }
}
