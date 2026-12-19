package com.warungka.app.repository;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.warungka.app.model.Product;

import java.util.ArrayList;
import java.util.List;

/**
 * Zero-dummy in-memory product cache populated exclusively from real backend / SQLite sync.
 * Empty list represents a genuine empty catalog state.
 */
public class ProductRepository {

    private static volatile ProductRepository instance;
    private final List<Product> productList = new ArrayList<>();
    private final MutableLiveData<List<Product>> productsLiveData = new MutableLiveData<>(new ArrayList<>());

    private ProductRepository() {
    }

    public static ProductRepository getInstance() {
        if (instance == null) {
            synchronized (ProductRepository.class) {
                if (instance == null) {
                    instance = new ProductRepository();
                }
            }
        }
        return instance;
    }

    public LiveData<List<Product>> getProducts() {
        return productsLiveData;
    }

    public List<Product> getSearchIndexProducts() {
        return new ArrayList<>(productList);
    }

    public void setProducts(List<Product> products) {
        productList.clear();
        if (products != null) {
            productList.addAll(products);
        }
        productsLiveData.postValue(new ArrayList<>(productList));
    }

    public Product getProductById(String productId) {
        if (productId == null) return null;
        for (Product product : productList) {
            if (product.getId() != null && product.getId().equalsIgnoreCase(productId)) {
                return product;
            }
        }
        return null;
    }

    public Product getProductBySkuOrBarcode(String barcode) {
        if (barcode == null) return null;
        for (Product product : productList) {
            if ((product.getSku() != null && product.getSku().equalsIgnoreCase(barcode))
                    || (product.getId() != null && product.getId().equalsIgnoreCase(barcode))) {
                return product;
            }
        }
        return null;
    }
}
