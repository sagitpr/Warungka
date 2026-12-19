package com.warungka.app.ui.seller;

import android.content.Intent;
import android.graphics.Bitmap;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.warungka.app.databinding.ActivityUploadVideoBinding;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.SessionManager;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.Locale;
import java.util.UUID;

/**
 * Simplified full-screen Video Upload Composer (Java + XML).
 * 1. Preview & pick MP4 video from gallery (no camera recorder)
 * 2. Cover / thumbnail picker (auto-extract frame or custom image)
 * 3. Title, caption, allow comments toggle, publish/draft status
 * 4. Upload progress targeting Supabase Storage buckets: seller-videos & video-thumbnails,
 *    persisted cleanly to seller_videos (no video_products insert on upload).
 */
public class UploadVideoActivity extends AppCompatActivity {

    public static final String EXTRA_SHOP_ID = "extra_shop_id";

    private ActivityUploadVideoBinding binding;
    private WarungKaRepository repository;
    private SessionManager sessionManager;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private String shopId;
    private Uri selectedVideoUri;
    private String selectedCoverUri;
    private boolean isUploading = false;

    private final ActivityResultLauncher<String> videoGalleryPicker =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    try {
                        getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    } catch (RuntimeException ignored) {
                    }
                    onVideoSelected(uri);
                }
            });

    private final ActivityResultLauncher<String> coverImagePicker =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    try {
                        getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
                    } catch (RuntimeException ignored) {
                    }
                    selectedCoverUri = uri.toString();
                    Glide.with(this).load(uri).centerCrop().into(binding.imgCoverPreview);
                    binding.tvCoverStatus.setText("Cover kustom dipilih • Bucket: video-thumbnails ✓");
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityUploadVideoBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repository = WarungKaRepository.getInstance(this);
        sessionManager = new SessionManager(this);
        shopId = getIntent().getStringExtra(EXTRA_SHOP_ID);
        if (TextUtils.isEmpty(shopId)) {
            shopId = sessionManager.getActiveSellerStoreId();
        }

        setupInteractions();
    }

    private void setupInteractions() {
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackUploadVideo);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnPublishVideo);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnSaveVideoDraft);

        binding.btnBackUploadVideo.setOnClickListener(v -> finish());
        binding.btnPickVideoGallery.setOnClickListener(v -> videoGalleryPicker.launch("video/*"));

        binding.btnExtractFrameCover.setOnClickListener(v -> {
            if (selectedVideoUri == null) {
                Toast.makeText(this, "Pilih video dari galeri terlebih dahulu", Toast.LENGTH_SHORT).show();
                return;
            }
            extractCoverFrame(selectedVideoUri);
        });
        binding.btnPickCoverImage.setOnClickListener(v -> coverImagePicker.launch("image/*"));

        binding.frameVideoComposerPreview.setOnClickListener(v -> {
            if (selectedVideoUri == null) return;
            if (binding.videoComposerPlayer.isPlaying()) {
                binding.videoComposerPlayer.pause();
            } else {
                binding.videoComposerPlayer.start();
            }
        });

        binding.btnSaveVideoDraft.setOnClickListener(v -> startUploadFlow("HIDDEN"));
        binding.btnPublishVideo.setOnClickListener(v -> {
            String status = binding.rbStatusDraft.isChecked() ? "HIDDEN" : "PUBLISHED";
            startUploadFlow(status);
        });
    }

    private void onVideoSelected(Uri uri) {
        selectedVideoUri = uri;
        binding.layoutComposerPlaceholder.setVisibility(View.GONE);
        binding.imgComposerEmptyThumb.setVisibility(View.GONE);
        binding.videoComposerPlayer.setVisibility(View.VISIBLE);

        try {
            binding.videoComposerPlayer.setVideoURI(uri);
            binding.videoComposerPlayer.setOnPreparedListener(mp -> {
                mp.setLooping(true);
                int durationMs = mp.getDuration();
                binding.tvComposerDurationBadge.setVisibility(View.VISIBLE);
                binding.tvComposerDurationBadge.setText(formatDuration(durationMs));
                binding.videoComposerPlayer.start();
            });
            binding.videoComposerPlayer.setOnErrorListener((mp, what, extra) -> {
                binding.videoComposerPlayer.setVisibility(View.GONE);
                binding.imgComposerEmptyThumb.setVisibility(View.VISIBLE);
                return true;
            });
        } catch (RuntimeException ignored) {
            binding.videoComposerPlayer.setVisibility(View.GONE);
        }

        extractCoverFrame(uri);
    }

    private void extractCoverFrame(Uri uri) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(this, uri);
            Bitmap frame = retriever.getFrameAtTime(500_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
            if (frame == null) {
                frame = retriever.getFrameAtTime(0);
            }
            if (frame != null) {
                String savedPath = saveCoverBitmap(frame);
                if (savedPath != null) {
                    selectedCoverUri = savedPath;
                    Glide.with(this).load(Uri.parse(savedPath)).centerCrop().into(binding.imgCoverPreview);
                    Glide.with(this).load(Uri.parse(savedPath)).centerCrop().into(binding.imgComposerEmptyThumb);
                    binding.tvCoverStatus.setText("Frame otomatis diambil • Siap ke video-thumbnails ✓");
                }
            } else {
                binding.tvCoverStatus.setText("Tidak dapat mengambil frame, pilih gambar cover manual.");
            }
        } catch (RuntimeException e) {
            binding.tvCoverStatus.setText("Gagal membaca frame otomatis; pilih gambar cover manual.");
        } finally {
            try {
                retriever.release();
            } catch (IOException | RuntimeException ignored) {
            }
        }
    }

    private String saveCoverBitmap(Bitmap bitmap) {
        File dir = new File(getFilesDir(), "video_thumbnails");
        if (!dir.exists() && !dir.mkdirs()) return null;
        File file = new File(dir, "cover_" + UUID.randomUUID().toString() + ".jpg");
        try (FileOutputStream out = new FileOutputStream(file)) {
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out);
            out.flush();
            return Uri.fromFile(file).toString();
        } catch (IOException e) {
            return null;
        }
    }

    private void startUploadFlow(String status) {
        if (isUploading) return;
        String title = binding.etVideoTitle.getText() != null
                ? binding.etVideoTitle.getText().toString().trim() : "";
        String caption = binding.etVideoCaption.getText() != null
                ? binding.etVideoCaption.getText().toString().trim() : "";
        boolean allowComments = binding.switchAllowComments.isChecked();

        if (selectedVideoUri == null) {
            Toast.makeText(this, "Pilih video dari galeri terlebih dahulu", Toast.LENGTH_SHORT).show();
            return;
        }
        if (title.isEmpty()) {
            binding.etVideoTitle.setError("Judul video wajib diisi");
            binding.etVideoTitle.requestFocus();
            return;
        }

        String jwt = new com.warungka.app.utils.SessionManager(this).getSupabaseAccessToken();
        if (jwt == null || jwt.trim().isEmpty()) {
            Toast.makeText(this, "Sesi login mitra tidak ditemukan. Silakan masuk ulang.", Toast.LENGTH_LONG).show();
            return;
        }

        isUploading = true;
        binding.btnPublishVideo.setEnabled(false);
        binding.btnSaveVideoDraft.setEnabled(false);
        binding.layoutUploadProgressBox.setVisibility(View.VISIBLE);
        binding.progressUploadVideo.setProgress(15);
        binding.tvUploadProgressLabel.setText("Meminta izin upload & mengunggah video MP4...");

        com.warungka.app.data.network.SupabaseDataClient.uploadFileViaVercelSignedUrl(
                this, shopId, "seller-videos", selectedVideoUri, "mp4", "video/mp4", jwt,
                new com.warungka.app.data.network.SupabaseDataClient.UploadCallback() {
                    @Override
                    public void onSuccess(com.warungka.app.data.network.SupabaseDataClient.UploadResult videoRes) {
                        if (isFinishing() || binding == null) return;
                        binding.progressUploadVideo.setProgress(55);
                        if (selectedCoverUri != null && !selectedCoverUri.trim().isEmpty()) {
                            binding.tvUploadProgressLabel.setText("Mengunggah cover ke video-thumbnails...");
                            com.warungka.app.data.network.SupabaseDataClient.uploadFileViaVercelSignedUrl(
                                    UploadVideoActivity.this, shopId, "video-thumbnails",
                                    Uri.parse(selectedCoverUri), "jpg", "image/jpeg", jwt,
                                    new com.warungka.app.data.network.SupabaseDataClient.UploadCallback() {
                                        @Override
                                        public void onSuccess(com.warungka.app.data.network.SupabaseDataClient.UploadResult thumbRes) {
                                            saveVideoMetadataToSupabase(jwt, title, caption,
                                                    videoRes.publicUrl, thumbRes.publicUrl, status, allowComments);
                                        }

                                        @Override
                                        public void onError(String message) {
                                            // Fallback: simpan video meski cover gagal
                                            saveVideoMetadataToSupabase(jwt, title, caption,
                                                    videoRes.publicUrl, "", status, allowComments);
                                        }
                                    });
                        } else {
                            saveVideoMetadataToSupabase(jwt, title, caption,
                                    videoRes.publicUrl, "", status, allowComments);
                        }
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || binding == null) return;
                        resetUploadUiOnError(message);
                    }
                });
    }

    private void saveVideoMetadataToSupabase(String jwt, String title, String caption,
                                             String videoUrl, String thumbUrl,
                                             String status, boolean allowComments) {
        if (isFinishing() || binding == null) return;
        binding.progressUploadVideo.setProgress(85);
        binding.tvUploadProgressLabel.setText("Menyimpan metadata ke Supabase seller_videos...");

        com.warungka.app.data.network.SupabaseDataClient.insertSellerVideoRecord(
                jwt, shopId, title, caption, videoUrl, thumbUrl, status,
                new com.warungka.app.data.network.SupabaseDataClient.InsertVideoCallback() {
                    @Override
                    public void onSuccess(String videoId) {
                        if (isFinishing() || binding == null) return;
                        binding.progressUploadVideo.setProgress(100);
                        if (videoId != null && !videoId.trim().isEmpty()) {
                            repository.upsertRemoteVideo(videoId, shopId, title, caption, videoUrl, thumbUrl, status, 0L);
                        } else {
                            repository.saveSellerVideoFull(shopId, title, caption, videoUrl, thumbUrl,
                                    status, null, allowComments);
                        }
                        binding.tvUploadProgressLabel.setText("Selesai! Tersimpan di Supabase seller_videos ✓");
                        Toast.makeText(UploadVideoActivity.this,
                                "PUBLISHED".equals(status)
                                        ? "Video tayang di grid Video & halaman toko pembeli!"
                                        : "Video disimpan sebagai Draft!",
                                Toast.LENGTH_SHORT).show();
                        isUploading = false;
                        finish();
                    }

                    @Override
                    public void onError(String message) {
                        if (isFinishing() || binding == null) return;
                        resetUploadUiOnError(message);
                    }
                });
    }

    private void resetUploadUiOnError(String message) {
        isUploading = false;
        binding.btnPublishVideo.setEnabled(true);
        binding.btnSaveVideoDraft.setEnabled(true);
        binding.tvUploadProgressLabel.setText("Gagal: " + message);
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private static String formatDuration(int durationMs) {
        int totalSec = Math.max(0, durationMs / 1000);
        int min = totalSec / 60;
        int sec = totalSec % 60;
        return String.format(Locale.US, "%02d:%02d", min, sec);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
        try {
            if (binding != null) binding.videoComposerPlayer.stopPlayback();
        } catch (RuntimeException ignored) {
        }
        binding = null;
    }
}
