package com.warungka.app.ui.seller;

import android.Manifest;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;

import com.google.zxing.ResultPoint;
import com.journeyapps.barcodescanner.BarcodeCallback;
import com.journeyapps.barcodescanner.BarcodeResult;
import com.journeyapps.barcodescanner.DecoratedBarcodeView;
import com.warungka.app.R;
import com.warungka.app.databinding.ActivityScanMemberQrBinding;
import com.warungka.app.model.MemberQrScan;
import com.warungka.app.model.Order;
import com.warungka.app.model.Store;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.SessionManager;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * Seller Cashier / Member QR Scanner (Java + XML, ZXing DecoratedBarcodeView):
 * - Scans buyer QR Member codes (WRK-...) or accepts manual ID input
 * - Toggle flash torch
 * - Confirmation card with actions: "Catat Kunjungan & Koin Kriya" (+25 coins with cooldown/idempotency)
 *   or "Konfirmasi Pickup Pesanan" (when an active PICKUP order exists)
 * - Displays recent scan history for the active shop
 */
public class ScanMemberQrActivity extends AppCompatActivity {

    public static final String EXTRA_SHOP_ID = "extra_shop_id";
    private static final int CAMERA_PERM_REQUEST = 301;
    private static final int VISIT_COINS_REWARD = 25;

    private ActivityScanMemberQrBinding binding;
    private WarungKaRepository repository;
    private SessionManager sessionManager;
    private String shopId;
    private Store activeStore;
    private boolean isTorchOn = false;
    private boolean isCardOpen = false;
    private String scannedMemberCode = "";
    private String scannedMemberName = "";
    private Order activePickupOrder = null;

    private final BarcodeCallback barcodeCallback = new BarcodeCallback() {
        @Override
        public void barcodeResult(BarcodeResult result) {
            if (result.getText() == null || isCardOpen) return;
            String raw = result.getText().trim().toUpperCase(Locale.ROOT);
            onMemberCodeDetected(raw);
        }

        @Override
        public void possibleResultPoints(List<ResultPoint> resultPoints) {
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityScanMemberQrBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repository = WarungKaRepository.getInstance(this);
        sessionManager = new SessionManager(this);

        shopId = getIntent().getStringExtra(EXTRA_SHOP_ID);
        if (TextUtils.isEmpty(shopId)) shopId = sessionManager.getActiveSellerStoreId();
        activeStore = repository.getStoreById(shopId);
        if (activeStore != null) {
            binding.tvScanMemberShopSubtitle.setText(activeStore.getName());
        }

        binding.memberBarcodeScanner.setStatusText("");
        if (binding.memberBarcodeScanner.getViewFinder() != null) {
            binding.memberBarcodeScanner.getViewFinder().setVisibility(View.GONE);
        }
        binding.memberBarcodeScanner.setTorchListener(new DecoratedBarcodeView.TorchListener() {
            @Override
            public void onTorchOn() {
                isTorchOn = true;
                if (binding != null) binding.btnToggleFlashQr.setText("Flash: ON");
            }

            @Override
            public void onTorchOff() {
                isTorchOn = false;
                if (binding != null) binding.btnToggleFlashQr.setText("Flash: OFF");
            }
        });

        setupInteractions();
        refreshRecentScans();

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.CAMERA}, CAMERA_PERM_REQUEST);
        } else {
            startScanner();
        }
    }

    private void startScanner() {
        binding.memberBarcodeScanner.decodeContinuous(barcodeCallback);
        binding.memberBarcodeScanner.resume();
    }

    private void setupInteractions() {
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackScanMember);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnActionVisitCoins);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnActionConfirmPickup);

        binding.btnBackScanMember.setOnClickListener(v -> finish());
        binding.btnToggleFlashQr.setOnClickListener(v -> toggleTorch());
        binding.btnSubmitManualCode.setOnClickListener(v -> {
            String code = binding.etManualMemberCode.getText() != null
                    ? binding.etManualMemberCode.getText().toString().trim().toUpperCase(Locale.ROOT) : "";
            if (!code.startsWith("WRK-") || code.length() < 6) {
                binding.etManualMemberCode.setError("Format ID member harus WRK-...");
                return;
            }
            onMemberCodeDetected(code);
        });

        binding.btnActionVisitCoins.setOnClickListener(v -> performRedeem("VISIT_COINS"));
        binding.btnActionConfirmPickup.setOnClickListener(v -> performRedeem("ORDER_PICKUP"));
        binding.btnRescanMember.setOnClickListener(v -> {
            isCardOpen = false;
            binding.cardScannedMember.setVisibility(View.GONE);
            binding.tvScannerHint.setText("Arahkan kamera ke QR Member pembeli");
        });
    }

    private void toggleTorch() {
        boolean hasFlash = getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_FLASH);
        if (!hasFlash) {
            Toast.makeText(this, "Perangkat ini tidak memiliki lampu flash kamera", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            if (isTorchOn) {
                binding.memberBarcodeScanner.setTorchOff();
                isTorchOn = false;
                binding.btnToggleFlashQr.setText("Flash: OFF");
            } else {
                binding.memberBarcodeScanner.setTorchOn();
                isTorchOn = true;
                binding.btnToggleFlashQr.setText("Flash: ON");
            }
        } catch (RuntimeException e) {
            Toast.makeText(this, "Tidak dapat mengaktifkan flash kamera", Toast.LENGTH_SHORT).show();
        }
    }

    private void onMemberCodeDetected(String code) {
        if (!code.startsWith("WRK-")) {
            Toast.makeText(this, "Kode QR bukan ID Member WarungKa (" + code + ")", Toast.LENGTH_SHORT).show();
            return;
        }
        isCardOpen = true;
        scannedMemberCode = code;
        scannedMemberName = resolveMemberDisplayName(code);
        activePickupOrder = repository.findActivePickupOrderForShop(shopId);

        binding.cardScannedMember.setVisibility(View.VISIBLE);
        binding.tvScannedMemberStatus.setText("Member Terverifikasi • Siap Dicatat");
        binding.tvScannedMemberName.setText(scannedMemberName);
        binding.tvScannedMemberCode.setText("ID: " + scannedMemberCode);
        binding.tvScannerHint.setText("Member terdeteksi — pilih aksi di bawah");

        if (activePickupOrder != null) {
            binding.btnActionConfirmPickup.setEnabled(true);
            binding.btnActionConfirmPickup.setAlpha(1f);
            binding.btnActionConfirmPickup.setText("Konfirmasi Pickup #" + activePickupOrder.getOrderNumber());
        } else {
            binding.btnActionConfirmPickup.setEnabled(false);
            binding.btnActionConfirmPickup.setAlpha(0.5f);
            binding.btnActionConfirmPickup.setText("Tidak Ada Pesanan Pickup Aktif");
        }
    }

    private String resolveMemberDisplayName(String code) {
        String myEmail = sessionManager.getUserEmail();
        String myCode = com.warungka.app.domain.SecurityCrypto.buildMemberCode(myEmail);
        if (code.equalsIgnoreCase(myCode)) {
            return sessionManager.getUserName();
        }
        return "Member WarungKa";
    }

    private void performRedeem(String actionType) {
        if (TextUtils.isEmpty(scannedMemberCode)) return;
        String orderId = ("ORDER_PICKUP".equals(actionType) && activePickupOrder != null)
                ? activePickupOrder.getOrderId() : null;
        String orderRef = ("ORDER_PICKUP".equals(actionType) && activePickupOrder != null)
                ? activePickupOrder.getOrderNumber() : "";
        String idempotencyKey = shopId + ":" + scannedMemberCode + ":" + actionType + ":" + UUID.randomUUID().toString();

        String result = repository.recordMemberQrScan(
                shopId,
                scannedMemberCode,
                scannedMemberName,
                actionType,
                orderId,
                orderRef,
                VISIT_COINS_REWARD,
                idempotencyKey
        );

        if ("COOLDOWN".equals(result)) {
            Toast.makeText(this, "Cooldown aktif: member ini sudah discan dalam 10 menit terakhir.", Toast.LENGTH_LONG).show();
            return;
        }
        if ("DUPLICATE".equals(result)) {
            Toast.makeText(this, "Transaksi duplikat dicegah (idempotency).", Toast.LENGTH_SHORT).show();
            return;
        }

        if ("VISIT_COINS".equals(actionType)) {
            Toast.makeText(this, "Kunjungan tercatat! +" + VISIT_COINS_REWARD + " Koin Kriya dikirim.", Toast.LENGTH_SHORT).show();
        } else {
            Toast.makeText(this, "Pickup pesanan #" + orderRef + " berhasil dikonfirmasi!", Toast.LENGTH_SHORT).show();
        }

        isCardOpen = false;
        binding.cardScannedMember.setVisibility(View.GONE);
        binding.etManualMemberCode.setText("");
        binding.tvScannerHint.setText("Arahkan kamera ke QR Member pembeli");
        refreshRecentScans();
    }

    private void refreshRecentScans() {
        binding.layoutRecentQrScans.removeAllViews();
        List<MemberQrScan> scans = repository.getMemberQrScans(shopId);
        if (scans.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("Belum ada riwayat scan QR member di toko ini.");
            empty.setTextColor(ContextCompat.getColor(this, R.color.gray_muted));
            empty.setTextSize(12.5f);
            binding.layoutRecentQrScans.addView(empty);
            return;
        }

        SimpleDateFormat fmt = new SimpleDateFormat("dd MMM, HH:mm", new Locale("in", "ID"));
        int pad = (int) (12 * getResources().getDisplayMetrics().density);
        for (MemberQrScan scan : scans) {
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.bg_pill_input_selector);
            card.setBackgroundTintList(ContextCompat.getColorStateList(this, R.color.surface_white));
            card.setPadding(pad, pad, pad, pad);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = (int) (8 * getResources().getDisplayMetrics().density);
            card.setLayoutParams(lp);

            TextView head = new TextView(this);
            head.setText(scan.memberName + " (" + scan.memberCode + ")");
            head.setTextColor(ContextCompat.getColor(this, R.color.charcoal_text));
            head.setTextSize(13f);
            head.setTypeface(head.getTypeface(), android.graphics.Typeface.BOLD);

            String actionLabel = "ORDER_PICKUP".equals(scan.actionType)
                    ? ("Pickup Pesanan #" + scan.orderId)
                    : ("Kunjungan • +" + scan.coinsAwarded + " Koin Kriya");
            TextView sub = new TextView(this);
            sub.setText(actionLabel + " • " + fmt.format(new Date(scan.createdAt)));
            sub.setTextColor(ContextCompat.getColor(this, R.color.emerald_primary));
            sub.setTextSize(11.5f);
            sub.setPadding(0, (int) (3 * getResources().getDisplayMetrics().density), 0, 0);

            card.addView(head);
            card.addView(sub);
            binding.layoutRecentQrScans.addView(card);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == CAMERA_PERM_REQUEST && grantResults.length > 0
                && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
            startScanner();
        } else {
            Toast.makeText(this, "Izin kamera ditolak — gunakan input manual ID member", Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (binding != null && ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                == PackageManager.PERMISSION_GRANTED) {
            binding.memberBarcodeScanner.resume();
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (binding != null) binding.memberBarcodeScanner.pause();
    }
}
