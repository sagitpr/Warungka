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
import com.warungka.app.data.network.SupabaseDataClient;
import com.warungka.app.databinding.FragmentVoucherBinding;
import com.warungka.app.model.StoreVoucher;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.utils.CurrencyFormatter;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.SessionManager;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class VoucherFragment extends Fragment {

    private FragmentVoucherBinding binding;
    private WarungKaRepository repository;
    private SessionManager sessionManager;
    private VoucherAdapter adapter;
    private final List<VoucherAdapter.VoucherItem> allVouchers = new ArrayList<>();
    private final Map<String, StoreVoucher> voucherById = new HashMap<>();
    private final java.util.Set<String> claimingIds = new java.util.HashSet<>();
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
        sessionManager = new SessionManager(requireContext());
        setupChips();
        setupRecyclerView();
        setupInteractions();
        populateVouchers();
        syncVouchersFromSupabase();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (binding != null) {
            populateVouchers();
            syncVouchersFromSupabase();
        }
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden && binding != null) {
            populateVouchers();
            syncVouchersFromSupabase();
        }
    }

    private void syncVouchersFromSupabase() {
        if (sessionManager == null || repository == null) return;
        String jwt = sessionManager.getSupabaseAccessToken();
        String userId = sessionManager.getSupabaseUserId();
        SupabaseDataClient.fetchAllActiveVouchersFromSupabase(jwt, repository, (ok, msg) -> {
            if (!isAdded() || binding == null) return;
            if (!TextUtils.isEmpty(jwt) && !TextUtils.isEmpty(userId)) {
                SupabaseDataClient.syncUserClaimedVouchers(jwt, userId, repository, (ok2, msg2) -> {
                    if (isAdded() && binding != null) populateVouchers();
                });
            } else if (ok) {
                populateVouchers();
            }
        });
    }

    private void populateVouchers() {
        allVouchers.clear();
        voucherById.clear();

        SimpleDateFormat fmt = new SimpleDateFormat("dd MMM yyyy", new Locale("in", "ID"));
        List<StoreVoucher> dbVouchers = repository.getAllActiveStoreVouchers();

        for (StoreVoucher sv : dbVouchers) {
            voucherById.put(sv.getId(), sv);
            String cat = sv.getCategory() != null ? sv.getCategory() : "Voucher Toko";
            String stubLabel = "GALERI";
            int stubColor = Color.parseColor("#065F46");
            int iconRes = R.drawable.ic_store;

            if ("Terdekat".equalsIgnoreCase(cat)) {
                stubLabel = "TERDEKAT";
                stubColor = Color.parseColor("#00A854");
                iconRes = R.drawable.ic_location_pin;
            } else if ("Gratis Ongkir".equalsIgnoreCase(cat)) {
                stubLabel = "ONGKIR";
                stubColor = Color.parseColor("#0D9488");
                iconRes = R.drawable.ic_truck;
            } else if ("Eksklusif Video".equalsIgnoreCase(cat)) {
                stubLabel = "VIDEO";
                stubColor = Color.parseColor("#D97706");
                iconRes = R.drawable.ic_video_play;
            }

            int pct = sv.getUsagePercent();
            int remainingPct = Math.max(0, 100 - pct);
            String quotaText = (pct >= 80 ? "Segera habis" : "Tersedia") + " • Tersisa " + remainingPct + "%";
            String expiryText = sv.getExpiryAt() > 0
                    ? "Berlaku s/d " + fmt.format(new Date(sv.getExpiryAt()))
                    : "Berlaku selamanya";
            String sub = sv.getStoreName() + " • Kode " + sv.getCode()
                    + " | Min. " + CurrencyFormatter.formatRupiah(sv.getMinSpend());

            VoucherAdapter.VoucherItem item = new VoucherAdapter.VoucherItem(
                    sv.getId(), cat, stubLabel, stubColor, iconRes,
                    sv.getTitle(), sub, pct, quotaText, expiryText
            );
            item.claimed = repository.isVoucherClaimed(sv.getId());
            allVouchers.add(item);
        }

        if (adapter != null) filterVouchers();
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
            StoreVoucher sv = voucherById.get(item.id);
            if (!repository.isVoucherClaimed(item.id)) {
                if (sv == null || claimingIds.contains(item.id)) return;
                String jwt = sessionManager != null ? sessionManager.getSupabaseAccessToken() : "";
                if (TextUtils.isEmpty(jwt)) {
                    Snackbar.make(binding.getRoot(), "Silakan masuk akun terlebih dahulu untuk mengklaim voucher", Snackbar.LENGTH_SHORT).show();
                    return;
                }
                claimingIds.add(item.id);
                Snackbar.make(binding.getRoot(), "Mengklaim voucher...", Snackbar.LENGTH_SHORT).show();
                SupabaseDataClient.claimStoreVoucherInSupabase(jwt, sv.getId(), (ok, msg) -> {
                    claimingIds.remove(item.id);
                    if (!isAdded() || binding == null) return;
                    if (ok) {
                        repository.claimStoreVoucher(sv);
                        repository.incrementStoreVoucherUsedLocal(sv.getId());
                        item.claimed = true;
                        adapter.notifyDataSetChanged();
                        Snackbar.make(binding.getRoot(), msg, Snackbar.LENGTH_SHORT).show();
                    } else {
                        Snackbar.make(binding.getRoot(), msg, Snackbar.LENGTH_LONG).show();
                    }
                });
            } else {
                startActivity(new Intent(requireContext(), SearchActivity.class));
            }
        });
        binding.rvVouchers.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvVouchers.setAdapter(adapter);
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
                return;
            }
            StoreVoucher found = repository.findStoreVoucherByCode(code);
            if (found == null) {
                Snackbar.make(binding.getRoot(), "Kode \"" + code + "\" tidak ditemukan atau tidak aktif", Snackbar.LENGTH_SHORT).show();
                return;
            }
            String jwt = sessionManager != null ? sessionManager.getSupabaseAccessToken() : "";
            if (TextUtils.isEmpty(jwt)) {
                Snackbar.make(binding.getRoot(), "Silakan masuk akun terlebih dahulu untuk mengklaim voucher", Snackbar.LENGTH_SHORT).show();
                return;
            }
            SupabaseDataClient.claimStoreVoucherInSupabase(jwt, found.getId(), (ok, msg) -> {
                if (!isAdded() || binding == null) return;
                if (ok) {
                    repository.claimStoreVoucher(found);
                    repository.incrementStoreVoucherUsedLocal(found.getId());
                    binding.etVoucherCode.setText("");
                    populateVouchers();
                    Snackbar.make(binding.getRoot(), "Voucher \"" + found.getTitle() + "\" diklaim!", Snackbar.LENGTH_SHORT).show();
                } else {
                    Snackbar.make(binding.getRoot(), msg, Snackbar.LENGTH_SHORT).show();
                }
            });
        });

        binding.cardCoinExchange.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), CoinActivity.class)));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
