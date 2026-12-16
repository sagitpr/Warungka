package com.warungka.app.ui.components;

import android.app.Dialog;
import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.text.HtmlCompat;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.bottomsheet.BottomSheetDialogFragment;
import com.warungka.app.databinding.BottomSheetLegalBinding;
import com.warungka.app.utils.LiquidGlassAnimator;

public class LegalBottomSheetDialog extends BottomSheetDialogFragment {

    public static final int TYPE_TERMS = 1;
    public static final int TYPE_PRIVACY = 2;

    private static final String ARG_LEGAL_TYPE = "arg_legal_type";

    private BottomSheetLegalBinding binding;
    private int legalType = TYPE_TERMS;

    public static LegalBottomSheetDialog newInstance(int type) {
        LegalBottomSheetDialog fragment = new LegalBottomSheetDialog();
        Bundle args = new Bundle();
        args.putInt(ARG_LEGAL_TYPE, type);
        fragment.setArguments(args);
        return fragment;
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (getArguments() != null) {
            legalType = getArguments().getInt(ARG_LEGAL_TYPE, TYPE_TERMS);
        }
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        BottomSheetDialog dialog = (BottomSheetDialog) super.onCreateDialog(savedInstanceState);
        dialog.setOnShowListener(dialogInterface -> {
            View bottomSheet = dialog.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bottomSheet != null) {
                bottomSheet.setBackgroundColor(Color.TRANSPARENT);
            }
        });
        return dialog;
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = BottomSheetLegalBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        if (legalType == TYPE_PRIVACY) {
            binding.tvLegalTitle.setText("Kebijakan Privasi WarungKa");
            binding.tvLegalContent.setText(HtmlCompat.fromHtml(
                    getPrivacyContentHtml(),
                    HtmlCompat.FROM_HTML_MODE_LEGACY
            ));
        } else {
            binding.tvLegalTitle.setText("Ketentuan Layanan WarungKa");
            binding.tvLegalContent.setText(HtmlCompat.fromHtml(
                    getTermsContentHtml(),
                    HtmlCompat.FROM_HTML_MODE_LEGACY
            ));
        }

        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnLegalAgree);
        binding.btnLegalAgree.setOnClickListener(v -> dismiss());
    }

    private String getTermsContentHtml() {
        return "<b>1. Ruang Lingkup Layanan</b><br/>"
                + "WarungKa adalah platform penghubung hyperlocal antara perajin kriya lokal Tasikmalaya dengan konsumen.<br/><br/>"
                + "<b>2. Pesanan Kustomisasi (Bespoke)</b><br/>"
                + "Produk dengan spesifikasi khusus (ukuran, motif batik, grafir nama) yang telah masuk tahap pengerjaan perajin tidak dapat dibatalkan secara sepihak.<br/><br/>"
                + "<b>3. Transparansi Harga &amp; Pembayaran</b><br/>"
                + "Seluruh biaya produk, tambahan kustomisasi, dan ongkos kirim lokal ditampilkan di awal dan dibayarkan melalui kanal resmi QRIS terverifikasi.<br/><br/>"
                + "<b>4. Autentikasi Karya (Smart Scan)</b><br/>"
                + "Pembeli berhak memindai kode QR pada paket pesanan untuk memvalidasi keaslian karya sanggar perajin.";
    }

    private String getPrivacyContentHtml() {
        return "<b>1. Data yang Dikumpulkan</b><br/>"
                + "Nama lengkap, nomor telepon (untuk verifikasi OTP &amp; koordinasi kurir), serta alamat pengantaran hyperlocal.<br/><br/>"
                + "<b>2. Penggunaan Data</b><br/>"
                + "Data hanya digunakan untuk memproses pesanan kustomisasi, pengiriman lokal, dan peningkatan layanan tanpa diperjualbelikan kepada pihak ketiga.<br/><br/>"
                + "<b>3. Keamanan Transaksi</b><br/>"
                + "Seluruh komunikasi data dan verifikasi identitas dienkripsi untuk melindungi privasi pembeli maupun mitra perajin.";
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
