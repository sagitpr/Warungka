package com.warungka.app.ui.main;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.warungka.app.adapter.CartAdapter;
import com.warungka.app.databinding.FragmentCartBinding;
import com.warungka.app.model.CartItem;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.ui.checkout.CheckoutActivity;
import com.warungka.app.utils.CurrencyFormatter;

import java.util.List;

public class CartFragment extends Fragment {

    private FragmentCartBinding binding;
    private WarungKaRepository repository;
    private CartAdapter adapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentCartBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        repository = WarungKaRepository.getInstance(requireContext());
        adapter = new CartAdapter(
                (item, newQty) -> {
                    boolean ok = repository.updateCartQuantity(item.getId(), newQty);
                    if (!ok) {
                        Toast.makeText(requireContext(), "Jumlah melebihi stok tersedia", Toast.LENGTH_SHORT).show();
                    }
                    refreshCart();
                },
                (item, selected) -> {
                    repository.setCartItemSelected(item.getId(), selected);
                    updateTotalsOnly();
                }
        );

        binding.rvCartItems.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvCartItems.setAdapter(adapter);

        binding.btnCheckout.setOnClickListener(v -> {
            if (repository.getSelectedCartItems().isEmpty()) {
                Toast.makeText(requireContext(), "Pilih minimal 1 produk untuk checkout", Toast.LENGTH_SHORT).show();
                return;
            }
            startActivity(new Intent(requireContext(), CheckoutActivity.class));
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshCart();
    }

    private void refreshCart() {
        List<CartItem> items = repository.getCartItems();
        if (items.isEmpty()) {
            binding.tvEmptyCart.setVisibility(View.VISIBLE);
            binding.rvCartItems.setVisibility(View.GONE);
            binding.btnCheckout.setEnabled(false);
            binding.tvTotalAmount.setText(CurrencyFormatter.formatRupiah(0));
        } else {
            binding.tvEmptyCart.setVisibility(View.GONE);
            binding.rvCartItems.setVisibility(View.VISIBLE);
            adapter.setCartItems(items);
            updateTotalsOnly();
        }
    }

    private void updateTotalsOnly() {
        List<CartItem> selected = repository.getSelectedCartItems();
        double total = 0;
        for (CartItem item : selected) {
            total += item.getSubtotal();
        }
        binding.btnCheckout.setEnabled(!selected.isEmpty());
        binding.tvTotalAmount.setText(CurrencyFormatter.formatRupiah(total));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
