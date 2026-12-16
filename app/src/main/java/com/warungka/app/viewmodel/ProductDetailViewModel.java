package com.warungka.app.viewmodel;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.ViewModel;

import com.warungka.app.model.Product;
import com.warungka.app.repository.OrderRepository;
import com.warungka.app.repository.ProductRepository;

public class ProductDetailViewModel extends ViewModel {

    private final ProductRepository productRepository;
    private final OrderRepository orderRepository;
    private final MutableLiveData<Product> productLiveData = new MutableLiveData<>();
    private final MutableLiveData<Boolean> addedToCartEvent = new MutableLiveData<>(false);

    public ProductDetailViewModel() {
        this.productRepository = ProductRepository.getInstance();
        this.orderRepository = OrderRepository.getInstance();
    }

    public void loadProduct(String productId) {
        Product product = productRepository.getProductById(productId);
        productLiveData.setValue(product);
    }

    public LiveData<Product> getProduct() {
        return productLiveData;
    }

    public LiveData<Boolean> getAddedToCartEvent() {
        return addedToCartEvent;
    }

    public void addToCart(int quantity, String customNotes) {
        Product currentProduct = productLiveData.getValue();
        if (currentProduct != null) {
            orderRepository.addToCart(currentProduct, quantity, customNotes);
            addedToCartEvent.setValue(true);
        }
    }

    public void resetAddedToCartEvent() {
        addedToCartEvent.setValue(false);
    }
}
