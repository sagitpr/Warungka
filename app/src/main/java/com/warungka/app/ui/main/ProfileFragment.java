package com.warungka.app.ui.main;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;

import com.warungka.app.databinding.FragmentProfileBinding;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.ui.auth.LoginActivity;
import com.warungka.app.ui.help.HelpCenterActivity;
import com.warungka.app.utils.AvatarUtils;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.SessionManager;

public class ProfileFragment extends Fragment {

    private FragmentProfileBinding binding;
    private SessionManager sessionManager;
    private WarungKaRepository repository;

    private final ActivityResultLauncher<PickVisualMediaRequest> pickAvatar =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri -> {
                if (uri != null) applyAvatar(uri);
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentProfileBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        sessionManager = new SessionManager(requireContext());
        repository = WarungKaRepository.getInstance(requireContext());
        binding.tvUserName.setText(sessionManager.getUserName());
        binding.tvUserEmail.setText(sessionManager.getUserEmail());

        applyStatusBarInsets();
        setupInteractions();
        loadAvatar();
    }

    @Override
    public void onResume() {
        super.onResume();
        if (binding == null) return;
        binding.tvUserName.setText(sessionManager.getUserName());
        binding.tvUserEmail.setText(sessionManager.getUserEmail());
        loadAvatar();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden && binding != null) {
            binding.tvUserName.setText(sessionManager.getUserName());
            binding.tvUserEmail.setText(sessionManager.getUserEmail());
            loadAvatar();
        }
    }

    private void loadAvatar() {
        AvatarUtils.display(binding.imgAvatar, sessionManager.getAvatarUri());
    }

    private void applyAvatar(Uri uri) {
        String saved = AvatarUtils.persistFromUri(requireContext(), uri);
        if (saved == null) {
            Toast.makeText(requireContext(), "Foto gagal disimpan", Toast.LENGTH_SHORT).show();
            return;
        }
        sessionManager.setAvatarUri(saved);
        loadAvatar();
        Toast.makeText(requireContext(), "Foto profil diperbarui", Toast.LENGTH_SHORT).show();
    }

    private void applyStatusBarInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.layoutProfileHeader, (v, insets) -> {
            Insets statusBars = insets.getInsets(WindowInsetsCompat.Type.statusBars());
            int extraTop = (int) (12f * getResources().getDisplayMetrics().density);
            v.setPadding(v.getPaddingLeft(), statusBars.top + extraTop, v.getPaddingRight(), v.getPaddingBottom());
            return insets;
        });
    }

    private void setupInteractions() {
        View[] clickableViews = {
                binding.btnMyStore, binding.btnQrMember, binding.btnSettings,
                binding.btnViewOrderHistory, binding.statusUnpaid, binding.statusPacked,
                binding.statusShipped, binding.statusReview, binding.statusReturn,
                binding.assetBalance, binding.assetCoins, binding.assetVouchers, binding.assetPaymentMethod,
                binding.colFavorites, binding.colFollowing, binding.colRecent, binding.colLikedVideos,
                binding.menuAddressList, binding.menuSecurity, binding.menuHelpAdmin, binding.btnLogout,
                binding.btnChangeAvatar
        };
        for (View v : clickableViews) {
            LiquidGlassAnimator.attachLiquidPressEffect(v);
        }

        binding.btnMyStore.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), SellerModeActivity.class)));

        binding.btnViewOrderHistory.setOnClickListener(v -> openOrderTab(1));
        binding.statusUnpaid.setOnClickListener(v -> openOrderTab(0));
        binding.statusPacked.setOnClickListener(v -> openOrderTab(1));
        binding.statusShipped.setOnClickListener(v -> openOrderTab(2));
        binding.statusReview.setOnClickListener(v -> openOrderTab(3));
        binding.statusReturn.setOnClickListener(v -> openOrderTab(4));

        binding.assetBalance.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), WalletActivity.class)));

        binding.assetCoins.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), CoinActivity.class)));

        binding.assetVouchers.setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).navigateToTab(2);
            }
        });

        binding.colFavorites.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), WishlistActivity.class)));

        binding.colRecent.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), RecentlyViewedActivity.class)));

        binding.menuAddressList.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), AddressListActivity.class)));

        binding.menuHelpAdmin.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), HelpCenterActivity.class)));

        binding.colFollowing.setOnClickListener(v -> {
            Intent intent = new Intent(requireContext(), StoreProfileActivity.class);
            intent.putExtra(StoreProfileActivity.EXTRA_STORE_ID, "st-1");
            startActivity(intent);
        });

        binding.colLikedVideos.setOnClickListener(v -> {
            if (getActivity() instanceof MainActivity) {
                ((MainActivity) getActivity()).navigateToTab(1);
            }
        });

        binding.btnChangeAvatar.setOnClickListener(v -> pickAvatar.launch(
                new PickVisualMediaRequest.Builder()
                        .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                        .build()));

        binding.btnQrMember.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), QrMemberActivity.class)));

        binding.btnSettings.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), AccountSettingsActivity.class)));

        binding.assetPaymentMethod.setOnClickListener(v -> ProfileSectionActivity.start(
                requireContext(), "Metode Pembayaran", "QRIS & Saldo WarungKa",
                "Atur metode pembayaran utama Anda untuk checkout lebih cepat."));

        binding.menuSecurity.setOnClickListener(v ->
                startActivity(new Intent(requireContext(), SecurityPinActivity.class)));

        binding.btnLogout.setOnClickListener(v -> {
            sessionManager.clearSession();
            Intent intent = new Intent(requireContext(), LoginActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            requireActivity().finish();
        });
    }

    private void openOrderTab(int statusIndex) {
        Intent intent = new Intent(requireContext(), OrderListActivity.class);
        intent.putExtra(OrderListActivity.EXTRA_STATUS_INDEX, statusIndex);
        startActivity(intent);
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
