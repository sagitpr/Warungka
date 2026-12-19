package com.warungka.app.ui.main;

import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.VideoView;

import androidx.activity.EdgeToEdge;
import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import androidx.viewpager2.widget.ViewPager2;

import com.bumptech.glide.Glide;
import com.google.android.material.button.MaterialButton;
import com.warungka.app.BuildConfig;
import com.warungka.app.R;
import com.warungka.app.data.network.SupabaseDataClient;
import com.warungka.app.data.network.SupabaseDataClient.LikedVideoItem;
import com.warungka.app.data.network.SupabaseRealtimeClient;
import com.warungka.app.databinding.ActivityLikedVideosBinding;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.SessionManager;

import java.util.ArrayList;
import java.util.List;

public class LikedVideosActivity extends AppCompatActivity {

    private ActivityLikedVideosBinding binding;
    private SessionManager sessionManager;
    private LikedGridAdapter gridAdapter;
    private LikedPlayerAdapter playerAdapter;
    private final List<LikedVideoItem> likedVideos = new ArrayList<>();
    private final SupabaseRealtimeClient realtimeClient = new SupabaseRealtimeClient();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        EdgeToEdge.enable(this);
        super.onCreate(savedInstanceState);
        binding = ActivityLikedVideosBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        sessionManager = new SessionManager(this);
        applyInsets();
        setupGridAndPlayer();
        setupInteractions();
        loadLikedVideos();
    }

    private void applyInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.layoutLikedHeader, (v, insets) -> {
            Insets statusBars = insets.getInsets(WindowInsetsCompat.Type.statusBars());
            v.setPadding(v.getPaddingLeft(), statusBars.top + 12, v.getPaddingRight(), v.getPaddingBottom());
            return insets;
        });
        ViewCompat.setOnApplyWindowInsetsListener(binding.layoutPlayerTopBar, (v, insets) -> {
            Insets statusBars = insets.getInsets(WindowInsetsCompat.Type.statusBars());
            v.setPadding(v.getPaddingLeft(), statusBars.top + 12, v.getPaddingRight(), v.getPaddingBottom());
            return insets;
        });
    }

    private void setupGridAndPlayer() {
        gridAdapter = new LikedGridAdapter(likedVideos, position -> openPlayerAt(position));
        binding.rvLikedVideosGrid.setLayoutManager(new GridLayoutManager(this, 3));
        binding.rvLikedVideosGrid.setAdapter(gridAdapter);

        playerAdapter = new LikedPlayerAdapter(likedVideos, this::unlikeItem);
        binding.vpLikedVideosPlayer.setAdapter(playerAdapter);
        binding.vpLikedVideosPlayer.registerOnPageChangeCallback(new ViewPager2.OnPageChangeCallback() {
            @Override
            public void onPageSelected(int position) {
                super.onPageSelected(position);
                playerAdapter.notifyDataSetChanged();
            }
        });
    }

    private void setupInteractions() {
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackLiked);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnRetryLiked);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnCloseLikedPlayer);

        binding.btnBackLiked.setOnClickListener(v -> finish());
        binding.btnRetryLiked.setOnClickListener(v -> loadLikedVideos());
        binding.btnCloseLikedPlayer.setOnClickListener(v -> closePlayerOverlay());

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (binding != null && binding.layoutLikedPlayerOverlay.getVisibility() == View.VISIBLE) {
                    closePlayerOverlay();
                } else {
                    setEnabled(false);
                    getOnBackPressedDispatcher().onBackPressed();
                }
            }
        });
    }

    private void openPlayerAt(int position) {
        if (binding == null || likedVideos.isEmpty()) return;
        binding.layoutLikedPlayerOverlay.setVisibility(View.VISIBLE);
        binding.vpLikedVideosPlayer.setCurrentItem(position, false);
    }

    private void closePlayerOverlay() {
        if (binding == null) return;
        binding.layoutLikedPlayerOverlay.setVisibility(View.GONE);
        playerAdapter.notifyDataSetChanged();
    }

    private void unlikeItem(LikedVideoItem item) {
        String userId = sessionManager.getSupabaseUserId();
        String jwt = sessionManager.getSupabaseAccessToken();
        SupabaseDataClient.unlikeVideo(userId, item.videoId, jwt, (ok, msg) -> {
            if (isFinishing() || binding == null) return;
            if (ok) {
                for (int i = 0; i < likedVideos.size(); i++) {
                    if (likedVideos.get(i).videoId.equals(item.videoId)) {
                        likedVideos.remove(i);
                        break;
                    }
                }
                gridAdapter.notifyDataSetChanged();
                playerAdapter.notifyDataSetChanged();
                if (likedVideos.isEmpty()) {
                    closePlayerOverlay();
                }
                updateEmptyState(null);
                Toast.makeText(this, "Dihapus dari Video Disukai", Toast.LENGTH_SHORT).show();
            } else {
                Toast.makeText(this, msg, Toast.LENGTH_SHORT).show();
            }
        });
    }

    private void loadLikedVideos() {
        if (binding == null) return;
        binding.progressLiked.setVisibility(View.VISIBLE);
        binding.layoutLikedEmpty.setVisibility(View.GONE);

        String userId = sessionManager.getSupabaseUserId();
        String jwt = sessionManager.getSupabaseAccessToken();

        SupabaseDataClient.fetchLikedVideos(userId, jwt, new SupabaseDataClient.LikedVideosCallback() {
            @Override
            public void onSuccess(List<LikedVideoItem> videos) {
                if (isFinishing() || binding == null) return;
                binding.progressLiked.setVisibility(View.GONE);
                likedVideos.clear();
                if (videos != null) likedVideos.addAll(videos);
                gridAdapter.notifyDataSetChanged();
                playerAdapter.notifyDataSetChanged();
                if (likedVideos.isEmpty()) closePlayerOverlay();
                updateEmptyState(null);
            }

            @Override
            public void onError(String message) {
                if (isFinishing() || binding == null) return;
                binding.progressLiked.setVisibility(View.GONE);
                likedVideos.clear();
                gridAdapter.notifyDataSetChanged();
                playerAdapter.notifyDataSetChanged();
                closePlayerOverlay();
                updateEmptyState(message);
            }
        });
    }

    private void updateEmptyState(String errorMessage) {
        if (binding == null) return;
        int count = likedVideos.size();
        binding.tvLikedCount.setText(count + " video disukai");
        boolean isEmpty = count == 0;
        binding.rvLikedVideosGrid.setVisibility(isEmpty ? View.GONE : View.VISIBLE);
        binding.layoutLikedEmpty.setVisibility(isEmpty ? View.VISIBLE : View.GONE);
        if (isEmpty) {
            if (errorMessage != null && !errorMessage.trim().isEmpty()) {
                binding.tvLikedEmptyTitle.setText("Gagal Memuat Video Disukai");
                binding.tvLikedEmptyDesc.setText(errorMessage);
            } else {
                binding.tvLikedEmptyTitle.setText("Belum Ada Video Disukai");
                binding.tvLikedEmptyDesc.setText("Video karya perajin yang kamu sukai akan tersimpan di sini.");
            }
        }
    }

    @Override
    protected void onStart() {
        super.onStart();
        realtimeClient.setListener(new SupabaseRealtimeClient.RealtimeListener() {
            @Override
            public void onTableChange(String table, String rawJsonPayload) {
                if ("video_likes".equals(table) && !isFinishing() && binding != null) {
                    loadLikedVideos();
                }
            }

            @Override
            public void onConnectionStateChanged(boolean connected) {
                if (connected) {
                    realtimeClient.subscribeTable("video_likes");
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

    private static final class LikedGridAdapter extends RecyclerView.Adapter<LikedGridAdapter.VH> {
        interface OnItemClickListener {
            void onClick(int position);
        }

        private final List<LikedVideoItem> items;
        private final OnItemClickListener listener;

        LikedGridAdapter(List<LikedVideoItem> items, OnItemClickListener listener) {
            this.items = items;
            this.listener = listener;
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_liked_video_grid, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            LikedVideoItem item = items.get(position);
            holder.tvTitle.setText(item.title);
            holder.tvViews.setText("▷ " + item.viewsCount);
            Glide.with(holder.itemView.getContext())
                    .load(item.thumbnailPath != null && !item.thumbnailPath.isEmpty()
                            ? item.thumbnailPath : item.videoPath)
                    .placeholder(R.drawable.ic_logo_warungka)
                    .error(R.drawable.ic_logo_warungka)
                    .centerCrop()
                    .into(holder.imgThumb);

            holder.itemView.setOnClickListener(v -> {
                int pos = holder.getAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) listener.onClick(pos);
            });
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static final class VH extends RecyclerView.ViewHolder {
            final ImageView imgThumb;
            final TextView tvTitle;
            final TextView tvViews;

            VH(@NonNull View itemView) {
                super(itemView);
                imgThumb = itemView.findViewById(R.id.imgLikedThumb);
                tvTitle = itemView.findViewById(R.id.tvLikedGridTitle);
                tvViews = itemView.findViewById(R.id.tvLikedGridViews);
            }
        }
    }

    private static final class LikedPlayerAdapter extends RecyclerView.Adapter<LikedPlayerAdapter.VH> {
        interface OnUnlikeListener {
            void onUnlike(LikedVideoItem item);
        }

        private final List<LikedVideoItem> items;
        private final OnUnlikeListener unlikeListener;

        LikedPlayerAdapter(List<LikedVideoItem> items, OnUnlikeListener unlikeListener) {
            this.items = items;
            this.unlikeListener = unlikeListener;
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext())
                    .inflate(R.layout.item_liked_video_player, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            LikedVideoItem item = items.get(position);
            holder.tvShopName.setText("@" + item.shopName);
            holder.tvTitle.setText(item.title);
            holder.tvCaption.setText(item.caption);

            holder.imgCover.setVisibility(View.VISIBLE);
            Glide.with(holder.itemView.getContext())
                    .load(item.thumbnailPath)
                    .centerCrop()
                    .into(holder.imgCover);

            if (item.videoPath != null && !item.videoPath.trim().isEmpty()) {
                holder.videoView.setVideoURI(Uri.parse(item.videoPath));
                holder.videoView.setOnPreparedListener(mp -> {
                    mp.setLooping(true);
                    holder.imgCover.setVisibility(View.GONE);
                    holder.videoView.start();
                });
                holder.videoView.setOnErrorListener((mp, what, extra) -> {
                    holder.imgCover.setVisibility(View.VISIBLE);
                    return true;
                });
            }

            holder.videoView.setOnClickListener(v -> {
                if (holder.videoView.isPlaying()) {
                    holder.videoView.pause();
                } else {
                    holder.videoView.start();
                }
            });

            holder.btnUnlike.setOnClickListener(v -> unlikeListener.onUnlike(item));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static final class VH extends RecyclerView.ViewHolder {
            final VideoView videoView;
            final ImageView imgCover;
            final TextView tvShopName;
            final TextView tvTitle;
            final TextView tvCaption;
            final MaterialButton btnUnlike;

            VH(@NonNull View itemView) {
                super(itemView);
                videoView = itemView.findViewById(R.id.videoLikedPlayer);
                imgCover = itemView.findViewById(R.id.imgLikedPlayerCover);
                tvShopName = itemView.findViewById(R.id.tvPlayerShopName);
                tvTitle = itemView.findViewById(R.id.tvPlayerVideoTitle);
                tvCaption = itemView.findViewById(R.id.tvPlayerVideoCaption);
                btnUnlike = itemView.findViewById(R.id.btnUnlikeVideo);
            }
        }
    }
}
