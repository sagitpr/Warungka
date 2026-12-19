package com.warungka.app.repository;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.warungka.app.model.CartItem;
import com.warungka.app.model.Order;
import com.warungka.app.model.Product;

import java.util.ArrayList;
import java.util.List;

/**
 * Zero-dummy cart & order state container.
 * Populated solely by real user actions and backend/repository sync.
 */
public class OrderRepository {

    private static volatile OrderRepository instance;
    private final List<CartItem> cartList = new ArrayList<>();
    private final MutableLiveData<List<CartItem>> cartLiveData = new MutableLiveData<>(new ArrayList<>());

    private final List<Order> orderHistoryList = new ArrayList<>();
    private final MutableLiveData<List<Order>> orderHistoryLiveData = new MutableLiveData<>(new ArrayList<>());

    private OrderRepository() {
    }

    public static OrderRepository getInstance() {
        if (instance == null) {
            synchronized (OrderRepository.class) {
                if (instance == null) {
                    instance = new OrderRepository();
                }
            }
        }
        return instance;
    }

    public LiveData<List<CartItem>> getCartItems() {
        return cartLiveData;
    }

    public void addToCart(Product product, int quantity, String customNotes) {
        if (product == null || quantity <= 0) return;

        boolean merged = false;
        for (CartItem item : cartList) {
            boolean sameProduct = item.getProduct().getId().equals(product.getId());
            boolean sameNotes = (customNotes == null && item.getCustomNotes() == null)
                    || (customNotes != null && customNotes.equals(item.getCustomNotes()));
            if (sameProduct && sameNotes) {
                item.setQuantity(item.getQuantity() + quantity);
                merged = true;
                break;
            }
        }

        if (!merged) {
            String cartItemId = "cart-" + System.currentTimeMillis();
            cartList.add(new CartItem(cartItemId, product, quantity, customNotes, product.getPrice()));
        }

        cartLiveData.postValue(new ArrayList<>(cartList));
    }

    public void clearCart() {
        cartList.clear();
        cartLiveData.postValue(new ArrayList<>(cartList));
    }

    public LiveData<List<Order>> getOrderHistory() {
        return orderHistoryLiveData;
    }

    public void setOrderHistory(List<Order> orders) {
        orderHistoryList.clear();
        if (orders != null) {
            orderHistoryList.addAll(orders);
        }
        orderHistoryLiveData.postValue(new ArrayList<>(orderHistoryList));
    }
}
