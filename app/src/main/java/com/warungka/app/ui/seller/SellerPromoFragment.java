package com.warungka.app.ui.seller;

import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.warungka.app.R;
import com.warungka.app.data.network.SupabaseDataClient;
import com.warungka.app.databinding.FragmentSellerPromoBinding;
import com.warungka.app.domain.InputValidator;
import com.warungka.app.model.StoreVoucher;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.utils.CurrencyFormatter;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.NotificationHelper;
import com.warungka.app.utils.SessionManager;

import java.util.List;
import java.util.Locale;

/**
 * Seller Promo Tab: Full store voucher CRUD (Create, Edit, Quota, Min. Spend, Toggle Active, Delete).
 */
public class SellerPromoFragment extends Fragment {

    private static final String ARG_SHOP_ID = "arg_shop_id";

    private FragmentSellerPromoBinding binding;
    private WarungKaRepository repository;
    private SessionManager sessionManager;
    private String shopId;

    public static SellerPromoFragment newInstance(String shopId) {
        SellerPromoFragment fragment = new SellerPromoFragment();
        Bundle args = new Bundle();
        args.putString(ARG_SHOP_ID, shopId);
        fragment.setArguments(args);
        return fragment;
    }

    public void setShopId(String shopId) {
        this.shopId = shopId;
        if (binding != null && isAdded()) {
            refreshVouchers();
            syncShopVouchersFromRemote();
        }
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentSellerPromoBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        repository = WarungKaRepository.getInstance(requireContext());
        sessionManager = new SessionManager(requireContext());
        if (getArguments() != null && shopId == null) {
            shopId = getArguments().getString(ARG_SHOP_ID);
        }

        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnCreateStorePromo);
        binding.btnCreateStorePromo.setOnClickListener(v -> showVoucherDialog(null));
        refreshVouchers();
        syncShopVouchersFromRemote();
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshVouchers();
        syncShopVouchersFromRemote();
    }

    private void syncShopVouchersFromRemote() {
        if (shopId == null || sessionManager == null) return;
        SupabaseDataClient.fetchShopVouchersFromSupabase(
                sessionManager.getSupabaseAccessToken(),
                shopId,
                false,
                repository,
                (ok, msg) -> {
                    if (isAdded() && binding != null && ok) {
                        refreshVouchers();
                    }
                });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }

    public void refreshVouchers() {
        if (binding == null || !isAdded() || shopId == null) return;
        binding.layoutPromoVoucherList.removeAllViews();

        List<StoreVoucher> vouchers = repository.getStoreVouchersByStore(shopId, false);
        int activeCount = 0;
        for (StoreVoucher v : vouchers) {
            if (v.isActive()) activeCount++;
        }
        binding.tvPromoSummaryCount.setText(activeCount + " voucher aktif dari " + vouchers.size()
                + " total • Tampil di halaman toko pembeli");

        if (vouchers.isEmpty()) {
            binding.tvPromoEmptyState.setVisibility(View.VISIBLE);
            return;
        }
        binding.tvPromoEmptyState.setVisibility(View.GONE);

        int pad = dp(14);
        for (StoreVoucher sv : vouchers) {
            LinearLayout card = new LinearLayout(requireContext());
            card.setOrientation(LinearLayout.VERTICAL);
            card.setBackgroundResource(R.drawable.bg_pill_input_selector);
            card.setBackgroundTintList(ContextCompat.getColorStateList(requireContext(), R.color.surface_white));
            card.setPadding(pad, pad, pad, pad);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.bottomMargin = dp(10);
            card.setLayoutParams(lp);

            LinearLayout topRow = new LinearLayout(requireContext());
            topRow.setOrientation(LinearLayout.HORIZONTAL);
            topRow.setGravity(android.view.Gravity.CENTER_VERTICAL);

            TextView tvTitle = new TextView(requireContext());
            tvTitle.setLayoutParams(new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            tvTitle.setText(sv.getCode() + " — " + sv.getTitle());
            tvTitle.setTextColor(ContextCompat.getColor(requireContext(), R.color.charcoal_text));
            tvTitle.setTextSize(13.5f);
            tvTitle.setTypeface(tvTitle.getTypeface(), android.graphics.Typeface.BOLD);

            TextView tvBadge = new TextView(requireContext());
            tvBadge.setText(sv.isActive() ? "Aktif" : "Nonaktif");
            tvBadge.setTextSize(10.5f);
            tvBadge.setPadding(dp(8), dp(2), dp(8), dp(2));
            tvBadge.setBackgroundColor(sv.isActive() ? 0xFFE6F6EE : 0xFFF3F4F6);
            tvBadge.setTextColor(ContextCompat.getColor(requireContext(),
                    sv.isActive() ? R.color.emerald_primary : R.color.gray_muted));

            topRow.addView(tvTitle);
            topRow.addView(tvBadge);

            TextView tvMeta = new TextView(requireContext());
            tvMeta.setText("Potongan " + CurrencyFormatter.formatRupiah(sv.getDiscountAmount())
                    + " • Min. belanja " + CurrencyFormatter.formatRupiah(sv.getMinSpend())
                    + "\nKategori: " + sv.getCategory()
                    + " • Kuota terpakai " + sv.getUsedCount() + "/" + sv.getQuota());
            tvMeta.setTextColor(ContextCompat.getColor(requireContext(), R.color.gray_muted));
            tvMeta.setTextSize(11.5f);
            tvMeta.setPadding(0, dp(6), 0, dp(6));

            ProgressBar quotaBar = new ProgressBar(requireContext(), null,
                    android.R.attr.progressBarStyleHorizontal);
            quotaBar.setMax(Math.max(1, sv.getQuota()));
            quotaBar.setProgress(Math.min(sv.getQuota(), sv.getUsedCount()));
            quotaBar.setProgressTintList(ContextCompat.getColorStateList(requireContext(), R.color.emerald_primary));
            LinearLayout.LayoutParams barLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(5));
            barLp.bottomMargin = dp(10);
            quotaBar.setLayoutParams(barLp);

            LinearLayout actions = new LinearLayout(requireContext());
            actions.setOrientation(LinearLayout.HORIZONTAL);

            TextView btnEdit = new TextView(requireContext());
            btnEdit.setText("Edit");
            btnEdit.setTextColor(ContextCompat.getColor(requireContext(), R.color.charcoal_text));
            btnEdit.setTextSize(12f);
            btnEdit.setTypeface(btnEdit.getTypeface(), android.graphics.Typeface.BOLD);
            btnEdit.setPadding(0, dp(2), dp(20), dp(2));
            btnEdit.setOnClickListener(v -> showVoucherDialog(sv));

            TextView btnToggle = new TextView(requireContext());
            btnToggle.setText(sv.isActive() ? "Nonaktifkan" : "Aktifkan");
            btnToggle.setTextColor(ContextCompat.getColor(requireContext(), R.color.emerald_primary));
            btnToggle.setTextSize(12f);
            btnToggle.setPadding(0, dp(2), dp(20), dp(2));
            btnToggle.setOnClickListener(v -> {
                boolean nextActive = !sv.isActive();
                btnToggle.setEnabled(false);
                String jwt = sessionManager != null ? sessionManager.getSupabaseAccessToken() : "";
                SupabaseDataClient.setStoreVoucherActiveInSupabase(jwt, sv.getId(), nextActive, (ok, msg) -> {
                    if (!isAdded()) return;
                    btnToggle.setEnabled(true);
                    if (ok) {
                        repository.setStoreVoucherActive(sv.getId(), nextActive);
                        refreshVouchers();
                    } else {
                        Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show();
                    }
                });
            });

            TextView btnDel = new TextView(requireContext());
            btnDel.setText("Hapus");
            btnDel.setTextColor(ContextCompat.getColor(requireContext(), R.color.error_red));
            btnDel.setTextSize(12f);
            btnDel.setPadding(0, dp(2), 0, dp(2));
            btnDel.setOnClickListener(v -> new AlertDialog.Builder(requireContext())
                    .setTitle("Hapus Voucher?")
                    .setMessage("Voucher \"" + sv.getCode() + "\" akan dihapus dari toko.")
                    .setPositiveButton("Hapus", (d, w) -> {
                        String jwt = sessionManager != null ? sessionManager.getSupabaseAccessToken() : "";
                        SupabaseDataClient.deleteStoreVoucherInSupabase(jwt, sv.getId(), (ok, msg) -> {
                            if (!isAdded()) return;
                            if (ok) {
                                repository.deleteStoreVoucher(sv.getId());
                                refreshVouchers();
                                Toast.makeText(requireContext(), "Voucher dihapus", Toast.LENGTH_SHORT).show();
                            } else {
                                Toast.makeText(requireContext(), msg, Toast.LENGTH_SHORT).show();
                            }
                        });
                    })
                    .setNegativeButton("Batal", null)
                    .show());

            actions.addView(btnEdit);
            actions.addView(btnToggle);
            actions.addView(btnDel);

            card.addView(topRow);
            card.addView(tvMeta);
            card.addView(quotaBar);
            card.addView(actions);
            binding.layoutPromoVoucherList.addView(card);
        }
    }

    private void showVoucherDialog(@Nullable StoreVoucher existing) {
        boolean isEdit = existing != null;
        LinearLayout layout = new LinearLayout(requireContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(20);
        layout.setPadding(pad, pad / 2, pad, 0);

        EditText etCode = addLabeledInput(layout, "Kode Voucher (huruf/angka)", "Cth: KRIYA20",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS);
        EditText etTitle = addLabeledInput(layout, "Judul Promo", "Cth: Diskon Rp 20.000",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        EditText etAmount = addLabeledInput(layout, "Nominal Potongan (Rp)", "20000",
                InputType.TYPE_CLASS_NUMBER);
        EditText etMin = addLabeledInput(layout, "Minimum Belanja (Rp)", "50000",
                InputType.TYPE_CLASS_NUMBER);
        EditText etQuota = addLabeledInput(layout, "Kuota Klaim", "50",
                InputType.TYPE_CLASS_NUMBER);
        EditText etCategory = addLabeledInput(layout, "Kategori Voucher", "Voucher Toko",
                InputType.TYPE_CLASS_TEXT);

        if (isEdit) {
            etCode.setText(existing.getCode());
            etTitle.setText(existing.getTitle());
            etAmount.setText(String.valueOf((long) existing.getDiscountAmount()));
            etMin.setText(String.valueOf((long) existing.getMinSpend()));
            etQuota.setText(String.valueOf(existing.getQuota()));
            etCategory.setText(existing.getCategory());
        } else {
            etQuota.setText("50");
            etCategory.setText("Voucher Toko");
        }

        AlertDialog dialog = new AlertDialog.Builder(requireContext())
                .setTitle(isEdit ? "Edit Voucher Toko" : "Buat Voucher Toko")
                .setView(layout)
                .setPositiveButton(isEdit ? "Simpan" : "Terbitkan", null)
                .setNegativeButton("Batal", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String code = etCode.getText().toString().trim().toUpperCase(Locale.US);
            String title = etTitle.getText().toString().trim();
            double amount = InputValidator.parseDoubleSafe(etAmount.getText().toString(), -1);
            double minSpend = InputValidator.parseDoubleSafe(etMin.getText().toString(), 0);
            int quota = InputValidator.parseIntSafe(etQuota.getText().toString(), 50);
            String category = etCategory.getText().toString().trim();
            if (category.isEmpty()) category = "Voucher Toko";

            if (!InputValidator.isValidVoucherCode(code)) {
                etCode.setError("3-20 karakter huruf/angka");
                return;
            }
            if (title.isEmpty()) {
                etTitle.setError("Judul wajib diisi");
                return;
            }
            if (!InputValidator.isValidPrice(amount)) {
                etAmount.setError("Nominal tidak valid");
                return;
            }
            if (quota <= 0) quota = 1;

            final String finalCategory = category;
            final int finalQuota = quota;
            final long expiry = isEdit ? existing.getExpiryAt() : (System.currentTimeMillis() + (30L * 24L * 3600L * 1000L));
            final boolean isActive = !isEdit || existing.isActive();
            final android.widget.Button posBtn = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
            posBtn.setEnabled(false);
            posBtn.setText("Menyimpan...");

            String jwt = sessionManager != null ? sessionManager.getSupabaseAccessToken() : "";
            SupabaseDataClient.upsertStoreVoucherToSupabase(
                    jwt,
                    shopId,
                    isEdit ? existing.getId() : null,
                    code,
                    title,
                    Math.round(amount),
                    Math.round(minSpend),
                    finalQuota,
                    finalCategory,
                    expiry,
                    isActive,
                    new SupabaseDataClient.InsertVideoCallback() {
                        @Override
                        public void onSuccess(String remoteId) {
                            if (!isAdded()) return;
                            String resolvedId = (remoteId != null && !remoteId.isEmpty())
                                    ? remoteId
                                    : (isEdit ? existing.getId() : repository.createStoreVoucher(
                                            shopId, code, title, amount, minSpend, finalQuota, finalCategory, expiry));
                            repository.upsertRemoteStoreVoucher(
                                    resolvedId, shopId, code, title, amount, minSpend,
                                    finalQuota, isEdit ? existing.getUsedCount() : 0, expiry, finalCategory, isActive);
                            if (isEdit) {
                                Toast.makeText(requireContext(), "Voucher diperbarui di Supabase!", Toast.LENGTH_SHORT).show();
                            } else {
                                NotificationHelper.notifyPromo(requireContext(), "Voucher Baru: " + code, title + " tersedia di toko!");
                                Toast.makeText(requireContext(), "Voucher toko aktif & tampil ke pembeli!", Toast.LENGTH_SHORT).show();
                            }
                            refreshVouchers();
                            dialog.dismiss();
                        }

                        @Override
                        public void onError(String message) {
                            if (!isAdded()) return;
                            posBtn.setEnabled(true);
                            posBtn.setText(isEdit ? "Simpan" : "Terbitkan");
                            Toast.makeText(requireContext(), message, Toast.LENGTH_LONG).show();
                        }
                    });
        }));
        dialog.show();
    }

    private EditText addLabeledInput(LinearLayout parent, String label, String hint, int inputType) {
        TextView tv = new TextView(requireContext());
        tv.setText(label);
        tv.setTextSize(11.5f);
        tv.setTextColor(ContextCompat.getColor(requireContext(), R.color.charcoal_text));
        tv.setPadding(0, dp(8), 0, dp(2));
        parent.addView(tv);

        EditText et = new EditText(requireContext());
        et.setHint(hint);
        et.setInputType(inputType);
        et.setTextSize(13f);
        parent.addView(et);
        return et;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }
}
