package com.warungka.app.ui.scanner;

import android.Manifest;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.interpolator.view.animation.FastOutSlowInInterpolator;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.ResultPoint;
import com.google.zxing.common.HybridBinarizer;
import com.journeyapps.barcodescanner.BarcodeCallback;
import com.journeyapps.barcodescanner.BarcodeResult;
import com.warungka.app.databinding.ActivitySmartScanBinding;
import com.warungka.app.model.Product;
import com.warungka.app.repository.ProductRepository;
import com.warungka.app.ui.product.ProductDetailActivity;
import com.warungka.app.utils.LiquidGlassAnimator;

import java.io.InputStream;
import java.util.List;

public class SmartScanActivity extends AppCompatActivity {

    private static final int CAMERA_PERMISSION_REQUEST_CODE = 200;

    private ActivitySmartScanBinding binding;
    private boolean isHandled = false;
    private boolean isTorchOn = false;
    private ObjectAnimator laserAnimator;

    private final ActivityResultLauncher<String> galleryPickerLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), this::decodeImageFromUri);

    private final BarcodeCallback callback = new BarcodeCallback() {
        @Override
        public void barcodeResult(BarcodeResult result) {
            if (result.getText() != null && !isHandled) {
                isHandled = true;
                handleScanResult(result.getText());
            }
        }

        @Override
        public void possibleResultPoints(List<ResultPoint> resultPoints) {
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySmartScanBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        // Hide default ZXing English status text & default viewfinder box
        binding.barcodeScannerView.setStatusText("");
        if (binding.barcodeScannerView.getViewFinder() != null) {
            binding.barcodeScannerView.getViewFinder().setVisibility(View.GONE);
        }

        setupInteractions();
        startLaserAnimation();

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
                != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.CAMERA},
                    CAMERA_PERMISSION_REQUEST_CODE);
        } else {
            initScanner();
        }
    }

    private void setupInteractions() {
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackScan);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnToggleFlash);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnPickGallery);

        binding.btnBackScan.setOnClickListener(v -> finish());

        binding.btnToggleFlash.setOnClickListener(v -> {
            isTorchOn = !isTorchOn;
            if (isTorchOn) {
                binding.barcodeScannerView.setTorchOn();
                binding.tvFlashLabel.setText("Matikan Flash");
            } else {
                binding.barcodeScannerView.setTorchOff();
                binding.tvFlashLabel.setText("Nyalakan Flash");
            }
        });

        binding.btnPickGallery.setOnClickListener(v -> galleryPickerLauncher.launch("image/*"));
    }

    private void startLaserAnimation() {
        binding.viewScanLaser.post(() -> {
            float travelPx = 228f * getResources().getDisplayMetrics().density;
            laserAnimator = ObjectAnimator.ofFloat(binding.viewScanLaser, View.TRANSLATION_Y, 12f, travelPx);
            laserAnimator.setDuration(1700L);
            laserAnimator.setRepeatCount(ValueAnimator.INFINITE);
            laserAnimator.setRepeatMode(ValueAnimator.REVERSE);
            laserAnimator.setInterpolator(new FastOutSlowInInterpolator());
            laserAnimator.start();
        });
    }

    private void decodeImageFromUri(Uri uri) {
        if (uri == null) return;
        try (InputStream is = getContentResolver().openInputStream(uri)) {
            Bitmap bitmap = BitmapFactory.decodeStream(is);
            if (bitmap == null) {
                Toast.makeText(this, "Gagal membaca gambar", Toast.LENGTH_SHORT).show();
                return;
            }
            int w = bitmap.getWidth();
            int h = bitmap.getHeight();
            int[] pixels = new int[w * h];
            bitmap.getPixels(pixels, 0, w, 0, 0, w, h);

            RGBLuminanceSource source = new RGBLuminanceSource(w, h, pixels);
            BinaryBitmap binaryBitmap = new BinaryBitmap(new HybridBinarizer(source));
            Result result = new MultiFormatReader().decode(binaryBitmap);
            if (result != null && result.getText() != null) {
                handleScanResult(result.getText());
            }
        } catch (Exception e) {
            Toast.makeText(this, "Kode QR / Barcode tidak ditemukan pada gambar", Toast.LENGTH_SHORT).show();
        }
    }

    private void initScanner() {
        binding.barcodeScannerView.decodeContinuous(callback);
    }

    private void handleScanResult(String rawResult) {
        Product matchedProduct = ProductRepository.getInstance().getProductBySkuOrBarcode(rawResult);
        if (matchedProduct != null) {
            Toast.makeText(this, "Produk terdeteksi: " + matchedProduct.getName(), Toast.LENGTH_SHORT).show();
            Intent intent = new Intent(this, ProductDetailActivity.class);
            intent.putExtra(ProductDetailActivity.EXTRA_PRODUCT_ID, matchedProduct.getId());
            startActivity(intent);
            finish();
        } else {
            Toast.makeText(this, "Kode QR terdeteksi: " + rawResult, Toast.LENGTH_LONG).show();
            isHandled = false;
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == CAMERA_PERMISSION_REQUEST_CODE) {
            if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                initScanner();
                binding.barcodeScannerView.resume();
            } else {
                Toast.makeText(this, "Izin kamera diperlukan untuk memindai QR kriya", Toast.LENGTH_SHORT).show();
                finish();
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        isHandled = false;
        binding.barcodeScannerView.resume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        binding.barcodeScannerView.pause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (laserAnimator != null) laserAnimator.cancel();
        binding = null;
    }
}
