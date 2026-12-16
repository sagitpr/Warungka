package com.warungka.app.ui.main;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.warungka.app.databinding.ActivityQrMemberBinding;
import com.warungka.app.utils.AvatarUtils;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.SessionManager;

import java.util.Locale;

public class QrMemberActivity extends AppCompatActivity {

    private ActivityQrMemberBinding binding;
    private SessionManager sessionManager;
    private String memberCode;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityQrMemberBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        sessionManager = new SessionManager(this);
        memberCode = buildMemberCode(sessionManager.getUserEmail());

        binding.tvQrMemberName.setText(sessionManager.getUserName());
        binding.tvMemberCode.setText(memberCode);
        binding.tvQrInstructions.setText(
                "1. Tunjukkan QR Member ini ke kasir galeri perajin terdekat.\n"
                        + "2. Kasir memindai QR untuk mencatat kunjungan dan menambah Koin Kriya Anda.\n"
                        + "3. Koin Kriya dapat ditukar menjadi voucher belanja di galeri mitra WarungKa.\n"
                        + "4. QR ini bersifat pribadi — jangan bagikan tangkapan layarnya ke orang lain.");

        AvatarUtils.display(binding.imgQrMemberAvatar, sessionManager.getAvatarUri());
        renderQrCode(memberCode);

        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnCopyMemberCode);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnFindGallery);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackQr);

        binding.btnBackQr.setOnClickListener(v -> finish());
        binding.btnCopyMemberCode.setOnClickListener(v -> copyMemberCode());
        binding.btnFindGallery.setOnClickListener(v -> {
            Intent intent = new Intent(this, MainActivity.class);
            intent.putExtra(MainActivity.EXTRA_INITIAL_TAB, 1);
            startActivity(intent);
        });
    }

    private String buildMemberCode(String email) {
        String seed = email == null || email.isEmpty() ? "tamu@warungka.app" : email;
        int value = Math.abs(seed.toLowerCase(Locale.ROOT).hashCode()) % 100000000;
        return String.format(Locale.US, "WRK-%08d", value);
    }

    private void renderQrCode(String payload) {
        int size = (int) (240 * getResources().getDisplayMetrics().density);
        try {
            BitMatrix matrix = new QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, size, size);
            Bitmap bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            for (int x = 0; x < size; x++) {
                for (int y = 0; y < size; y++) {
                    bitmap.setPixel(x, y, matrix.get(x, y) ? Color.BLACK : Color.WHITE);
                }
            }
            binding.imgQrCode.setImageBitmap(bitmap);
        } catch (WriterException e) {
            Toast.makeText(this, "Gagal membuat QR Code", Toast.LENGTH_SHORT).show();
        }
    }

    private void copyMemberCode() {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard != null) {
            clipboard.setPrimaryClip(ClipData.newPlainText("ID Member WarungKa", memberCode));
            Toast.makeText(this, "ID member disalin", Toast.LENGTH_SHORT).show();
        }
    }
}
