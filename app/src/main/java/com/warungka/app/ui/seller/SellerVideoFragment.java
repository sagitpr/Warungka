package com.warungka.app.ui.seller;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.AppCompatButton;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.warungka.app.BuildConfig;
import com.warungka.app.R;
import com.warungka.app.databinding.DialogSellerVideoPreviewBinding;
import com.warungka.app.databinding.FragmentSellerVideoBinding;
import com.warungka.app.databinding.ItemSellerVideoGridBinding;
import com.warungka.app.model.Product;
import com.warungka.app.model.SellerVideo;
import com.warungka.app.model.VideoReel;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.ui.main.TikTokImportActivity;
import com.warungka.app.utils.ImagePathUtils;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.SessionManager;
import com.warungka.app.utils.TikTokAuthManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Seller Video Tab (TikTok Studio–style 3-column 9:16 grid).
 * Primary action opens full-screen UploadVideoActivity; optional TikTok Import lives in a secondary sheet.
 */
public class SellerVideoFragment extends Fragment {

    private static final String ARG_SHOP_ID = "arg_shop_id";

    private FragmentSellerVideoBinding binding;
    private WarungKaRepository repository;
    private SessionManager sessionManager;
    private TikTokAuthManager tikTokAuthManager;
    private VideoGridAdapter adapter;
    private String shopId;

    public static SellerVideoFragment newInstance(String shopId) {
        SellerVideoFragment fragment = new SellerVideoFragment();
        Bundle args = new Bundle();
        args.putString(ARG_SHOP_ID, shopId);
        fragment.setArguments(args);
        return fragment;
    }

    public void setShopId(String shopId) {
        this.shopId = shopId;
        if (binding != null && isAdded()) {
            refreshVideos();
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentSellerVideoBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        repository = WarungKaRepository.getInstance(requireContext());
        sessionManager = new SessionManager(requireContext());
        tikTokAuthManager = new TikTokAuthManager(requireContext());

        if (getArguments() != null && shopId == null) {
            shopId = getArguments().getString(ARG_SHOP_ID);
        }

        adapter = new VideoGridAdapter();
        binding.rvSellerVideoGrid.setLayoutManager(new GridLayoutManager(requireContext(), 3));
        binding.rvSellerVideoGrid.setAdapter(adapter);

        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnOpenUploadVideo);
        binding.btnOpenUploadVideo.setOnClickListener(v -> {
            Intent intent = new Intent(requireContext(), UploadVideoActivity.class);
            intent.putExtra(UploadVideoActivity.EXTRA_SHOP_ID, shopId);
            startActivity(intent);
        });
        binding.btnMoreTikTokImport.setOnClickListener(v -> showOptionalTikTokSheet());

        refreshVideos();
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshVideos();
        if (repository != null && sessionManager != null && isAdded()) {
            com.warungka.app.data.network.SupabaseDataClient.syncPublicCatalog(
                    repository, sessionManager.getSupabaseAccessToken(), (ok, msg) -> {
                        if (ok && isAdded() && binding != null) {
                            refreshVideos();
                        }
                    });
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }

    public void refreshVideos() {
        if (binding == null || !isAdded() || shopId == null) return;
        List<SellerVideo> raw = repository.getSellerVideosByShop(shopId, false);
        java.util.Map<String, SellerVideo> uniqueMap = new java.util.LinkedHashMap<>();
        for (SellerVideo sv : raw) {
            if (sv == null || TextUtils.isEmpty(sv.id)) continue;
            if (!uniqueMap.containsKey(sv.id)) {
                uniqueMap.put(sv.id, sv);
            }
        }
        List<SellerVideo> videos = new ArrayList<>(uniqueMap.values());
        long totalViews = 0;
        for (SellerVideo sv : videos) {
            totalViews += sv.viewsCount;
        }
        binding.tvVideoTotalViews.setText(videos.size() + " video • ▷ " + formatViews(totalViews) + " tayangan");

        if (videos.isEmpty()) {
            binding.rvSellerVideoGrid.setVisibility(View.GONE);
            binding.layoutSellerVideoEmpty.setVisibility(View.VISIBLE);
        } else {
            binding.layoutSellerVideoEmpty.setVisibility(View.GONE);
            binding.rvSellerVideoGrid.setVisibility(View.VISIBLE);
            adapter.setItems(videos);
        }

        refreshOptionalTikTokReels();
    }

    private void refreshOptionalTikTokReels() {
        binding.layoutTikTokImportedList.removeAllViews();
        List<VideoReel> rawReels = repository.getPublishedReels();
        java.util.Map<String, VideoReel> uniqueReels = new java.util.LinkedHashMap<>();
        for (VideoReel r : rawReels) {
            if (r != null && !TextUtils.isEmpty(r.getId()) && !uniqueReels.containsKey(r.getId())) {
                uniqueReels.put(r.getId(), r);
            }
        }
        List<VideoReel> reels = new ArrayList<>(uniqueReels.values());
        if (reels.isEmpty()) {
            binding.layoutTikTokImportedSection.setVisibility(View.GONE);
            return;
        }
        binding.layoutTikTokImportedSection.setVisibility(View.VISIBLE);
        int pad = dp(10);
        for (VideoReel r : reels) {
            LinearLayout row = new LinearLayout(requireContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setBackgroundResource(R.drawable.bg_pill_input_selector);
            row.setBackgroundTintList(ContextCompat.getColorStateList(requireContext(), R.color.surface_white));
            row.setPadding(pad, pad, pad, pad);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(6);
            row.setLayoutParams(lp);

            TextView label = new TextView(requireContext());
            label.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            String caption = !TextUtils.isEmpty(r.getCaption()) ? r.getCaption() : r.getId();
            label.setText("[TikTok] " + caption);
            label.setMaxLines(1);
            label.setTextColor(ContextCompat.getColor(requireContext(), R.color.charcoal_text));
            label.setTextSize(12f);

            TextView btnRemove = new TextView(requireContext());
            btnRemove.setText("Turunkan");
            btnRemove.setTextColor(ContextCompat.getColor(requireContext(), R.color.error_red));
            btnRemove.setTextSize(11.5f);
            btnRemove.setPadding(dp(10), 0, 0, 0);
            btnRemove.setOnClickListener(v -> {
                repository.deletePublishedReel(r.getId());
                refreshOptionalTikTokReels();
                Toast.makeText(requireContext(), "Video TikTok diturunkan", Toast.LENGTH_SHORT).show();
            });

            row.addView(label);
            row.addView(btnRemove);
            binding.layoutTikTokImportedList.addView(row);
        }
    }

    private void showOptionalTikTokSheet() {
        BottomSheetDialog sheet = new BottomSheetDialog(requireContext());
        LinearLayout root = new LinearLayout(requireContext());
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(ContextCompat.getColor(requireContext(), R.color.surface_white));
        int pad = dp(20);
        root.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(requireContext());
        title.setText("Impor Video TikTok (Opsional)");
        title.setTextSize(15.5f);
        title.setTypeface(title.getTypeface(), android.graphics.Typeface.BOLD);
        title.setTextColor(ContextCompat.getColor(requireContext(), R.color.charcoal_text));

        TextView sub = new TextView(requireContext());
        sub.setTextSize(12.5f);
        sub.setTextColor(ContextCompat.getColor(requireContext(), R.color.gray_muted));
        sub.setPadding(0, dp(6), 0, dp(16));

        AppCompatButton btnAction = new AppCompatButton(requireContext());
        btnAction.setAllCaps(false);
        btnAction.setStateListAnimator(null);
        btnAction.setTextColor(ContextCompat.getColor(requireContext(), R.color.surface_white));
        btnAction.setBackgroundResource(R.drawable.bg_social_black);
        btnAction.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(44)));

        if (!BuildConfig.TIKTOK_ENABLED) {
            sub.setText("Fitur ini bersifat opsional. Gunakan tombol Upload Video untuk mengunggah MP4 langsung ke Supabase Storage (seller-videos).");
            btnAction.setText("TikTok Belum Dikonfigurasi");
            btnAction.setEnabled(false);
            btnAction.setAlpha(0.55f);
        } else if (tikTokAuthManager.isConnected()) {
            String ttName = sessionManager.getTikTokDisplayName();
            sub.setText("Terhubung ke akun TikTok: " + (ttName.isEmpty() ? "Akun Kreator" : ttName)
                    + ". Pilih video untuk diimpor ke etalase WarungKa.");
            btnAction.setText("Pilih & Impor Video TikTok");
            btnAction.setOnClickListener(v -> {
                sheet.dismiss();
                startActivity(new Intent(requireContext(), TikTokImportActivity.class));
            });
        } else {
            sub.setText("Hubungkan akun TikTok Anda jika ingin mengimpor Reels yang sudah ada. Opsional dan tidak memblokir upload native.");
            btnAction.setText("Hubungkan Akun TikTok");
            btnAction.setOnClickListener(v -> {
                sheet.dismiss();
                tikTokAuthManager.authorize(requireActivity());
            });
        }

        root.addView(title);
        root.addView(sub);
        root.addView(btnAction);
        sheet.setContentView(root);
        sheet.show();
    }

    private void showVideoPreviewSheet(SellerVideo video) {
        BottomSheetDialog sheet = new BottomSheetDialog(requireContext());
        DialogSellerVideoPreviewBinding pb = DialogSellerVideoPreviewBinding.inflate(getLayoutInflater());
        sheet.setContentView(pb.getRoot());

        boolean isPublished = "PUBLISHED".equalsIgnoreCase(video.status);
        pb.tvPreviewVideoTitle.setText(video.title);
        pb.tvPreviewVideoStatus.setText(statusLabel(video.status));
        pb.tvPreviewVideoStatus.setBackgroundColor(isPublished ? 0xFFE6F6EE : 0xFFF3F4F6);
        pb.tvPreviewVideoStatus.setTextColor(ContextCompat.getColor(requireContext(),
                isPublished ? R.color.emerald_primary : R.color.gray_muted));
        pb.tvPreviewVideoCaption.setText(TextUtils.isEmpty(video.caption) ? "(Tanpa caption)" : video.caption);
        pb.tvPreviewViewsOverlay.setText("▷ " + formatViews(video.viewsCount) + " tayangan");
        pb.btnPreviewToggleStatus.setText(isPublished ? "Arsipkan (Draft)" : "Tayangkan");

        List<String> taggedIds = video.taggedProductIds != null ? video.taggedProductIds : new ArrayList<>();
        List<String> taggedNames = new ArrayList<>();
        for (String pid : taggedIds) {
            Product p = repository.getProductById(pid);
            if (p != null) taggedNames.add(p.getName());
        }
        pb.tvPreviewTaggedProducts.setText(taggedNames.isEmpty()
                ? "Belum ada produk tertaut"
                : "Produk Tertaut (" + taggedNames.size() + "): " + TextUtils.join(", ", taggedNames));

        Glide.with(this)
                .load(ImagePathUtils.resolve(video.thumbnailPath))
                .centerCrop()
                .error(R.drawable.ic_logo_warungka)
                .into(pb.imgPreviewFallback);

        if (!TextUtils.isEmpty(video.videoPath)) {
            try {
                pb.videoPreviewPlayer.setVideoURI(Uri.parse(video.videoPath));
                pb.videoPreviewPlayer.setOnPreparedListener(mp -> {
                    mp.setLooping(true);
                    pb.imgPreviewFallback.setVisibility(View.GONE);
                    pb.videoPreviewPlayer.start();
                });
                pb.videoPreviewPlayer.setOnErrorListener((mp, what, extra) -> {
                    pb.imgPreviewFallback.setVisibility(View.VISIBLE);
                    return true;
                });
            } catch (RuntimeException ignored) {
                pb.imgPreviewFallback.setVisibility(View.VISIBLE);
            }
        }

        pb.btnPreviewEditTags.setOnClickListener(v -> showEditTagsDialog(video, sheet));
        pb.btnPreviewComments.setOnClickListener(v ->
                com.warungka.app.ui.components.VideoCommentsBottomSheet.show(
                        requireContext(), video.id, video.title, null));
        pb.btnPreviewShareVideo.setOnClickListener(v -> {
            Intent sendIntent = new Intent(Intent.ACTION_SEND);
            sendIntent.setType("text/plain");
            String shareText = video.title
                    + (TextUtils.isEmpty(video.caption) ? "" : "\n" + video.caption)
                    + (TextUtils.isEmpty(video.videoPath) ? "" : "\n" + video.videoPath);
            sendIntent.putExtra(Intent.EXTRA_TEXT, shareText);
            startActivity(Intent.createChooser(sendIntent, "Bagikan Video Karya"));
        });
        pb.btnPreviewToggleStatus.setOnClickListener(v -> {
            String nextStatus = isPublished ? "HIDDEN" : "PUBLISHED";
            String jwt = sessionManager.getSupabaseAccessToken();
            pb.btnPreviewToggleStatus.setEnabled(false);
            com.warungka.app.data.network.SupabaseDataClient.setSellerVideoStatusInSupabase(
                    jwt, video.id, nextStatus, (ok, msg) -> {
                        if (!isAdded()) return;
                        pb.btnPreviewToggleStatus.setEnabled(true);
                        if (!ok) {
                            Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show();
                            return;
                        }
                        repository.updateSellerVideoStatus(video.id, nextStatus);
                        Toast.makeText(requireContext(),
                                "PUBLISHED".equals(nextStatus) ? "Video ditayangkan ke toko buyer!" : "Video dipindahkan ke Draft",
                                Toast.LENGTH_SHORT).show();
                        sheet.dismiss();
                        refreshVideos();
                    });
        });
        pb.btnPreviewDeleteVideo.setOnClickListener(v -> new AlertDialog.Builder(requireContext())
                .setTitle("Hapus Video?")
                .setMessage("Video \"" + video.title + "\" akan dihapus permanen.")
                .setPositiveButton("Hapus", (d, w) -> {
                    String jwt = sessionManager.getSupabaseAccessToken();
                    com.warungka.app.data.network.SupabaseDataClient.deleteSellerVideoInSupabase(
                            jwt, video.id, (ok, msg) -> {
                                if (!isAdded()) return;
                                if (!ok) {
                                    Toast.makeText(requireContext(), msg, Toast.LENGTH_LONG).show();
                                    return;
                                }
                                repository.deleteSellerVideo(video.id);
                                Toast.makeText(requireContext(), "Video dihapus", Toast.LENGTH_SHORT).show();
                                sheet.dismiss();
                                refreshVideos();
                            });
                })
                .setNegativeButton("Batal", null)
                .show());

        sheet.setOnDismissListener(d -> {
            try {
                pb.videoPreviewPlayer.stopPlayback();
            } catch (RuntimeException ignored) {
            }
        });
        sheet.show();
    }

    private void showEditTagsDialog(SellerVideo video, BottomSheetDialog parentSheet) {
        List<Product> storeProducts = repository.getSellerProducts(shopId);
        if (storeProducts.isEmpty()) {
            Toast.makeText(requireContext(), "Tambahkan produk toko terlebih dahulu", Toast.LENGTH_SHORT).show();
            return;
        }
        String[] labels = new String[storeProducts.size()];
        boolean[] checked = new boolean[storeProducts.size()];
        List<String> currentTags = video.taggedProductIds != null ? video.taggedProductIds : new ArrayList<>();

        for (int i = 0; i < storeProducts.size(); i++) {
            Product p = storeProducts.get(i);
            labels[i] = p.getName();
            checked[i] = currentTags.contains(p.getId());
        }

        new AlertDialog.Builder(requireContext())
                .setTitle("Edit Tag Produk (Maks. 5)")
                .setMultiChoiceItems(labels, checked, (dialog, which, isChecked) -> {
                    int count = 0;
                    for (boolean b : checked) if (b) count++;
                    if (isChecked && count > 5) {
                        checked[which] = false;
                        ((AlertDialog) dialog).getListView().setItemChecked(which, false);
                        Toast.makeText(requireContext(), "Maksimal 5 produk per video", Toast.LENGTH_SHORT).show();
                    }
                })
                .setPositiveButton("Simpan Tag", (d, w) -> {
                    List<String> selectedIds = new ArrayList<>();
                    for (int i = 0; i < storeProducts.size(); i++) {
                        if (checked[i]) selectedIds.add(storeProducts.get(i).getId());
                    }
                    repository.updateSellerVideoTags(video.id, selectedIds);
                    Toast.makeText(requireContext(), selectedIds.size() + " produk ditautkan ke video", Toast.LENGTH_SHORT).show();
                    parentSheet.dismiss();
                    refreshVideos();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    public static String statusLabel(String status) {
        if ("PUBLISHED".equalsIgnoreCase(status)) return "Tayang";
        if ("PROCESSING".equalsIgnoreCase(status)) return "Proses";
        return "Draft";
    }

    public static String formatViews(long count) {
        if (count >= 1_000_000L) {
            return String.format(Locale.US, "%.1f jt", count / 1_000_000.0).replace('.', ',');
        }
        if (count >= 1_000L) {
            return String.format(Locale.US, "%.1f rb", count / 1_000.0).replace('.', ',');
        }
        return String.valueOf(Math.max(0L, count));
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    private class VideoGridAdapter extends RecyclerView.Adapter<VideoGridAdapter.VH> {
        private final List<SellerVideo> items = new ArrayList<>();

        void setItems(List<SellerVideo> list) {
            items.clear();
            if (list != null) {
                java.util.Set<String> seen = new java.util.HashSet<>();
                for (SellerVideo sv : list) {
                    if (sv != null && !TextUtils.isEmpty(sv.id) && seen.add(sv.id)) {
                        items.add(sv);
                    }
                }
            }
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new VH(ItemSellerVideoGridBinding.inflate(
                    LayoutInflater.from(parent.getContext()), parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            holder.bind(items.get(position));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class VH extends RecyclerView.ViewHolder {
            private final ItemSellerVideoGridBinding b;

            VH(ItemSellerVideoGridBinding b) {
                super(b.getRoot());
                this.b = b;
            }

            void bind(SellerVideo sv) {
                String thumb = !TextUtils.isEmpty(sv.thumbnailPath) ? sv.thumbnailPath : sv.videoPath;
                Glide.with(SellerVideoFragment.this)
                        .load(ImagePathUtils.resolve(thumb))
                        .centerCrop()
                        .error(R.drawable.ic_logo_warungka)
                        .into(b.imgVideoGridThumb);

                boolean isPublished = "PUBLISHED".equalsIgnoreCase(sv.status);
                b.tvVideoStatusBadge.setText(statusLabel(sv.status));
                b.tvVideoStatusBadge.setBackgroundColor(isPublished
                        ? ContextCompat.getColor(requireContext(), R.color.emerald_primary)
                        : 0xAA1F2937);
                b.tvVideoViewsBadge.setText("▷ " + formatViews(sv.viewsCount));

                int tagCount = sv.taggedProductIds != null ? sv.taggedProductIds.size() : 0;
                if (tagCount > 0) {
                    b.tvVideoTagCount.setVisibility(View.VISIBLE);
                    b.tvVideoTagCount.setText(tagCount + " prod");
                } else {
                    b.tvVideoTagCount.setVisibility(View.GONE);
                }

                b.getRoot().setOnClickListener(v -> showVideoPreviewSheet(sv));
            }
        }
    }
}
