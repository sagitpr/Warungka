package com.warungka.app.viewmodel;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.Transformations;
import androidx.lifecycle.ViewModel;

import com.warungka.app.model.CartItem;
import com.warungka.app.repository.OrderRepository;

import java.util.List;

public class CartViewModel extends ViewModel {

    private final OrderRepository orderRepository;
    private final LiveData<List<CartItem>> cartItems;
    private final LiveData<Double> totalPrice;

    public CartViewModel() {
        this.orderRepository = OrderRepository.getInstance();
        this.cartItems = orderRepository.getCartItems();
        this.totalPrice = Transformations.map(cartItems, items -> {
            double sum = 0;
            if (items != null) {
                for (CartItem item : items) {
                    sum += item.getSubtotal();
                }
            }
            return sum;
        });
    }

    public LiveData<List<CartItem>> getCartItems() {
        return cartItems;
    }

    public LiveData<Double> getTotalPrice() {
        return totalPrice;
    }

    public void clearCart() {
        orderRepository.clearCart();
    }
}
