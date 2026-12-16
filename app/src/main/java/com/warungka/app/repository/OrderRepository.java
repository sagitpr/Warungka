package com.warungka.app.repository;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.warungka.app.model.CartItem;
import com.warungka.app.model.Order;
import com.warungka.app.model.Product;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class OrderRepository {

    private static volatile OrderRepository instance;
    private final List<CartItem> cartList = new ArrayList<>();
    private final MutableLiveData<List<CartItem>> cartLiveData = new MutableLiveData<>(new ArrayList<>());

    private final List<Order> orderHistoryList = new ArrayList<>();
    private final MutableLiveData<List<Order>> orderHistoryLiveData = new MutableLiveData<>(new ArrayList<>());

    private OrderRepository() {
        // Pre-populate with initial sample order history
        SimpleDateFormat sdf = new SimpleDateFormat("yyyyMMdd", Locale.getDefault());
        String dateCode = sdf.format(new Date());

        List<CartItem> sampleItems = new ArrayList<>();
        Product sampleProduct = ProductRepository.getInstance().getProducts().getValue() != null &&
                !ProductRepository.getInstance().getProducts().getValue().isEmpty()
                ? ProductRepository.getInstance().getProducts().getValue().get(0)
                : null;

        if (sampleProduct != null) {
            sampleItems.add(new CartItem("c-init-1", sampleProduct, 1, "Grafir Inisial 'WK'", sampleProduct.getPrice() + 15000));
        }

        Order initialOrder = new Order(
                "ord-001",
                "WRK-" + dateCode + "-001",
                System.currentTimeMillis() - (1000 * 60 * 60 * 24),
                "LUNAS",
                sampleItems,
                140000,
                15000,
                155000,
                "QRIS"
        );
        orderHistoryList.add(initialOrder);
        orderHistoryLiveData.setValue(new ArrayList<>(orderHistoryList));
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

        // Check if item already exists with exact same notes
        boolean merged = false;
        for (CartItem item : cartList) {
            boolean sameProduct = item.getProduct().getId().equals(product.getId());
            boolean sameNotes = (customNotes == null && item.getCustomNotes() == null) ||
                    (customNotes != null && customNotes.equals(item.getCustomNotes()));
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

        cartLiveData.setValue(new ArrayList<>(cartList));
    }

    public void clearCart() {
        cartList.clear();
        cartLiveData.setValue(new ArrayList<>(cartList));
    }

    public LiveData<List<Order>> getOrderHistory() {
        return orderHistoryLiveData;
    }

    public Order createOrderFromCart(String paymentMethod, double shippingCost) {
        if (cartList.isEmpty()) return null;

        double subtotal = 0;
        List<CartItem> itemsSnapshot = new ArrayList<>(cartList);
        for (CartItem item : itemsSnapshot) {
            subtotal += item.getSubtotal();
        }

        double grandTotal = subtotal + shippingCost;
        SimpleDateFormat sdf = new SimpleDateFormat("yyyyMMdd-HHmm", Locale.getDefault());
        String orderNumber = "WRK-" + sdf.format(new Date());

        Order order = new Order(
                "ord-" + System.currentTimeMillis(),
                orderNumber,
                System.currentTimeMillis(),
                "LUNAS",
                itemsSnapshot,
                subtotal,
                shippingCost,
                grandTotal,
                paymentMethod
        );

        orderHistoryList.add(0, order);
        orderHistoryLiveData.setValue(new ArrayList<>(orderHistoryList));
        clearCart();

        return order;
    }
}
