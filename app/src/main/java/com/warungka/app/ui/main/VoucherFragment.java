package com.warungka.app.ui.main;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.snackbar.Snackbar;
import com.warungka.app.R;
import com.warungka.app.adapter.VoucherAdapter;
import com.warungka.app.databinding.FragmentVoucherBinding;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.utils.LiquidGlassAnimator;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class VoucherFragment extends Fragment {

    private FragmentVoucherBinding binding;
    private WarungKaRepository repository;
    private VoucherAdapter adapter;
    private final List<VoucherAdapter.VoucherItem> allVouchers = new ArrayList<>();
    private final String[] categories = {"Semua", "Terdekat", "Gratis Ongkir", "Voucher Toko", "Eksklusif Video"};
    private String selectedCategory = "Semua";

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentVoucherBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        repository = WarungKaRepository.getInstance(requireContext());
        populateVouchers();
        setupChips();
        setupRecyclerView();
        setupInteractions();
    }

    private void populateVouchers() {
        allVouchers.clear();
        allVouchers.add(new VoucherAdapter.VoucherItem(
                "v-1", "Terdekat", "TERDEKAT", Color.parseColor("#00A854"), R.drawable.ic_location_pin,
                "Diskon Rp 15.000 Ambil di Toko",
                "Galeri Kriya Bu Siti • 0.3 km | Min. blj Rp 50.000",
                85, "Segera habis • Tersisa 15%", "Berlaku s/d 31 Des 2026"
        ));
        allVouchers.add(new VoucherAdapter.VoucherItem(
                "v-2", "Gratis Ongkir", "ONGKIR", Color.parseColor("#0D9488"), R.drawable.ic_truck,
                "Gratis Ongkir Kurir Instan",
                "Semua pengrajin lokal | Min. blj Rp 35.000",
                65, "Tersedia • Tersisa 35%", "Berlaku s/d 31 Des 2026"
        ));
        allVouchers.add(new VoucherAdapter.VoucherItem(
                "v-3", "Eksklusif Video", "VIDEO", Color.parseColor("#D97706"), R.drawable.ic_video_play,
                "Cashback 10% Belanja via Video",
                "Khusus checkout Keranjang Hijau | Maks. Rp 20.000",
                90, "Segera habis • Tersisa 10%", "Berlaku s/d 20 Des 2026"
        ));
        allVouchers.add(new VoucherAdapter.VoucherItem(
                "v-4", "Voucher Toko", "GALERI", Color.parseColor("#065F46"), R.drawable.ic_store,
                "Potongan Rp 10.000 Anyaman",
                "Galeri Kriya Pak Ade | Min. blj Rp 80.000",
                50, "Tersedia • Tersisa 50%", "Berlaku s/d 31 Des 2026"
        ));
        for (VoucherAdapter.VoucherItem item : allVouchers) {
            item.claimed = repository.isVoucherClaimed(item.id);
        }
    }

    private void setupChips() {
        binding.layoutVoucherChips.removeAllViews();
        float density = getResources().getDisplayMetrics().density;

        for (String cat : categories) {
            TextView chip = new TextView(requireContext());
            chip.setText(cat);
            chip.setTextSize(12f);
            chip.setGravity(Gravity.CENTER);
            chip.setPadding((int) (16 * density), 0, (int) (16 * density), 0);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, (int) (34 * density));
            lp.setMarginEnd((int) (8 * density));
            chip.setLayoutParams(lp);

            styleChip(chip, cat.equals(selectedCategory));
            LiquidGlassAnimator.attachLiquidPressEffect(chip);
            chip.setOnClickListener(v -> {
                selectedCategory = cat;
                setupChips();
                filterVouchers();
            });
            binding.layoutVoucherChips.addView(chip);
        }
    }

    private void styleChip(TextView chip, boolean active) {
        if (active) {
            chip.setBackgroundResource(R.drawable.bg_liquid_button_pill);
            chip.setTextColor(Color.WHITE);
        } else {
            chip.setBackgroundResource(R.drawable.bg_pill_input_selector);
            chip.setBackgroundTintList(ContextCompat.getColorStateList(requireContext(), R.color.surface_white));
            chip.setTextColor(ContextCompat.getColor(requireContext(), R.color.charcoal_text));
        }
    }

    private void setupRecyclerView() {
        adapter = new VoucherAdapter(item -> {
            if (!repository.isVoucherClaimed(item.id)) {
                repository.claimVoucher(item.id, item.title, 15000, 50000, item.category);
                Snackbar.make(binding.getRoot(), "Voucher berhasil diklaim!", Snackbar.LENGTH_SHORT).show();
            } else {
                startActivity(new Intent(requireContext(), SearchActivity.class));
            }
        });
        binding.rvVouchers.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvVouchers.setAdapter(adapter);
        filterVouchers();
    }

    private void filterVouchers() {
        if ("Semua".equals(selectedCategory)) {
            adapter.setVouchers(allVouchers);
            return;
        }
        List<VoucherAdapter.VoucherItem> filtered = new ArrayList<>();
        for (VoucherAdapter.VoucherItem item : allVouchers) {
            if (selectedCategory.equals(item.category)) {
                filtered.add(item);
            }
        }
        adapter.setVouchers(filtered);
    }

    private void setupInteractions() {
        LiquidGlassAnimator.attachGlassFocusEffect(binding.etVoucherCode, binding.containerVoucherCode);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnApplyCode);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.cardCoinExchange);

        binding.btnApplyCode.setOnClickListener(v -> {
            String code = binding.etVoucherCode.getText() != null
                    ? binding.etVoucherCode.getText().toString().trim() : "";
            if (TextUtils.isEmpty(code)) {
                Toast.makeText(requireContext(), "Masukkan kode voucher terlebih dahulu", Toast.LENGTH_SHORT).show();
            } else {
                Snackbar.make(binding.getRoot(), "Kode \"" + code + "\" diterapkan!", Snackbar.LENGTH_SHORT).show();
            }
        });

        binding.cardCoinExchange.setOnClickListener(v ->
                Snackbar.make(binding.getRoot(), "Penukaran 1.450 Koin Kriya segera tersedia", Snackbar.LENGTH_SHORT).show());
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
