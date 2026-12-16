package com.warungka.app.ui.main;

import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.warungka.app.BuildConfig;
import com.warungka.app.databinding.ActivityAccountSettingsBinding;
import com.warungka.app.utils.AvatarUtils;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.SessionManager;

import java.io.File;
import java.util.Locale;

public class AccountSettingsActivity extends AppCompatActivity {

    private ActivityAccountSettingsBinding binding;
    private SessionManager sessionManager;

    private final ActivityResultLauncher<PickVisualMediaRequest> pickPhoto =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri == null) return;
                applyAvatar(uri);
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAccountSettingsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        sessionManager = new SessionManager(this);

        binding.btnBackSettings.setOnClickListener(v -> finish());
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnSaveProfile);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnClearCache);

        loadProfile();
        setupSwitches();
        setupLanguage();
        setupCache();

        binding.tvAppVersion.setText("WarungKa v" + BuildConfig.VERSION_NAME);

        binding.btnChangeSettingsAvatar.setOnClickListener(v -> pickPhoto.launch(
                new PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                        .build()));

        binding.btnSaveProfile.setOnClickListener(v -> saveProfile());
    }

    private void loadProfile() {
        binding.etSettingsName.setText(sessionManager.getUserName());
        binding.etSettingsBio.setText(sessionManager.getUserBio());
        binding.etSettingsPhone.setText(sessionManager.getUserPhone());
        AvatarUtils.display(binding.imgSettingsAvatar, sessionManager.getAvatarUri());
    }

    private void applyAvatar(Uri uri) {
        String saved = AvatarUtils.persistFromUri(this, uri);
        if (saved == null) {
            Toast.makeText(this, "Foto gagal disimpan", Toast.LENGTH_SHORT).show();
            return;
        }
        sessionManager.setAvatarUri(saved);
        AvatarUtils.display(binding.imgSettingsAvatar, saved);
        Toast.makeText(this, "Foto profil diperbarui", Toast.LENGTH_SHORT).show();
    }

    private void saveProfile() {
        String name = binding.etSettingsName.getText().toString().trim();
        if (name.isEmpty()) {
            binding.etSettingsName.setError("Nama tidak boleh kosong");
            return;
        }
        sessionManager.setUserName(name);
        sessionManager.setUserBio(binding.etSettingsBio.getText().toString().trim());
        sessionManager.setUserPhone(binding.etSettingsPhone.getText().toString().trim());
        Toast.makeText(this, "Profil berhasil disimpan", Toast.LENGTH_SHORT).show();
    }

    private void setupSwitches() {
        binding.switchNotifOrder.setChecked(sessionManager.isNotifOrderEnabled());
        binding.switchNotifPromo.setChecked(sessionManager.isNotifPromoEnabled());

        binding.switchNotifOrder.setOnCheckedChangeListener((b, checked) ->
                sessionManager.setNotifOrderEnabled(checked));
        binding.switchNotifPromo.setOnCheckedChangeListener((b, checked) ->
                sessionManager.setNotifPromoEnabled(checked));
    }

    private void setupLanguage() {
        binding.tvLanguageValue.setText(sessionManager.getAppLanguage());
        binding.rowLanguage.setOnClickListener(v -> {
            final String[] options = {"Indonesia", "Inggris"};
            int checked = "Inggris".equals(sessionManager.getAppLanguage()) ? 1 : 0;
            new AlertDialog.Builder(this)
                    .setTitle("Pilih Bahasa")
                    .setSingleChoiceItems(options, checked, (dialog, which) -> {
                        String selected = options[which];
                        sessionManager.setAppLanguage(selected);
                        binding.tvLanguageValue.setText(selected);
                        dialog.dismiss();
                        Toast.makeText(this, "Bahasa diset ke " + selected, Toast.LENGTH_SHORT).show();
                    })
                    .setNegativeButton("Batal", null)
                    .show();
        });
    }

    private void setupCache() {
        updateCacheSize();
        binding.btnClearCache.setOnClickListener(v -> {
            deleteRecursive(getCacheDir());
            Glide.get(this).clearMemory();
            updateCacheSize();
            Toast.makeText(this, "Cache aplikasi dibersihkan", Toast.LENGTH_SHORT).show();
        });
    }

    private void updateCacheSize() {
        long bytes = dirSize(getCacheDir());
        binding.tvCacheSize.setText(formatSize(bytes));
    }

    private long dirSize(File dir) {
        if (dir == null || !dir.exists()) return 0;
        long size = 0;
        File[] files = dir.listFiles();
        if (files == null) return 0;
        for (File f : files) {
            size += f.isDirectory() ? dirSize(f) : f.length();
        }
        return size;
    }

    private void deleteRecursive(File file) {
        if (file == null || !file.exists()) return;
        File[] files = file.listFiles();
        if (files != null) {
            for (File f : files) deleteRecursive(f);
        }
        file.delete();
    }

    private String formatSize(long bytes) {
        if (bytes < 1024) return bytes + " B";
        if (bytes < 1024 * 1024) return String.format(Locale.GERMANY, "%.1f KB", bytes / 1024.0);
        return String.format(Locale.GERMANY, "%.1f MB", bytes / (1024.0 * 1024.0));
    }
}
