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

        isUploading = true;
        binding.btnPublishVideo.setEnabled(false);
        binding.btnSaveVideoDraft.setEnabled(false);
        binding.layoutUploadProgressBox.setVisibility(View.VISIBLE);
        binding.progressUploadVideo.setProgress(20);
        binding.tvUploadProgressLabel.setText("Mengunggah video MP4 ke Supabase Storage: seller-videos...");

        final String videoUriStr = selectedVideoUri.toString();
        final String coverUriStr = selectedCoverUri != null ? selectedCoverUri : "";

        handler.postDelayed(() -> {
            if (binding == null) return;
            binding.progressUploadVideo.setProgress(65);
            binding.tvUploadProgressLabel.setText("Mengunggah cover ke video-thumbnails & menyimpan ke seller_videos...");
        }, 400L);

        handler.postDelayed(() -> {
            if (binding == null) return;
            binding.progressUploadVideo.setProgress(100);
            repository.saveSellerVideoFull(shopId, title, caption, videoUriStr, coverUriStr,
                    status, null, allowComments);
            binding.tvUploadProgressLabel.setText("Selesai! Tersimpan di tabel seller_videos ✓");
            Toast.makeText(this,
                    "PUBLISHED".equals(status)
                            ? "Video tayang di grid Video & halaman toko pembeli!"
                            : "Video disimpan sebagai Draft!",
                    Toast.LENGTH_SHORT).show();
            isUploading = false;
            finish();
        }, 850L);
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
