package com.warungka.app.ui.main;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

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
        adapter = new CartAdapter((item, newQty) -> {
            repository.updateCartQuantity(item.getId(), newQty);
            refreshCart();
        });

        binding.rvCartItems.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvCartItems.setAdapter(adapter);

        binding.btnCheckout.setOnClickListener(v -> {
            Intent intent = new Intent(requireContext(), CheckoutActivity.class);
            startActivity(intent);
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshCart();
    }

    private void refreshCart() {
        List<CartItem> items = repository.getCartItems();
        double total = 0;
        for (CartItem item : items) {
            total += item.getSubtotal();
        }

        if (items.isEmpty()) {
            binding.tvEmptyCart.setVisibility(View.VISIBLE);
            binding.rvCartItems.setVisibility(View.GONE);
            binding.btnCheckout.setEnabled(false);
        } else {
            binding.tvEmptyCart.setVisibility(View.GONE);
            binding.rvCartItems.setVisibility(View.VISIBLE);
            binding.btnCheckout.setEnabled(true);
            adapter.setCartItems(items);
        }
        binding.tvTotalAmount.setText(CurrencyFormatter.formatRupiah(total));
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
