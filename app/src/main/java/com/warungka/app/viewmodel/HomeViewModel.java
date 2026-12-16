package com.warungka.app.viewmodel;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.ViewModel;

import com.warungka.app.model.Product;
import com.warungka.app.repository.ProductRepository;

import java.util.List;

public class HomeViewModel extends ViewModel {

    private final ProductRepository productRepository;
    private final LiveData<List<Product>> products;

    public HomeViewModel() {
        this.productRepository = ProductRepository.getInstance();
        this.products = productRepository.getProducts();
    }

    public LiveData<List<Product>> getProducts() {
        return products;
    }
}
