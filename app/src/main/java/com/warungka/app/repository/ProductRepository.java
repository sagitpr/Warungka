package com.warungka.app.repository;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.warungka.app.model.Product;

import java.util.ArrayList;
import java.util.List;

/**
 * Repository for real-data product catalog + local search index for instant auto-suggest.
 */
public class ProductRepository {

    private static volatile ProductRepository instance;
    private final List<Product> productList = new ArrayList<>();
    private final List<Product> searchIndexList = new ArrayList<>();
    private final MutableLiveData<List<Product>> productsLiveData = new MutableLiveData<>(new ArrayList<>());

    private ProductRepository() {
        populateSearchIndex();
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

    private void populateSearchIndex() {
        searchIndexList.add(new Product(
                "idx-1", "WRK-MJ-01", "Meja Rotan Anyam Bulat", "Meja & Anyaman",
                "Meja ruang tamu anyaman rotan alami buatan tangan perajin Tasikmalaya.",
                245000, "img_tas_mendong.png", true
        ));
        searchIndexList.add(new Product(
                "idx-2", "WRK-MJ-02", "Meja Kopi Kayu Jati Minimalis", "Meja & Kayu",
                "Meja kopi kayu jati solid dengan finishing natural ramah lingkungan.",
                320000, "img_gasing_kayu.png", true
        ));
        searchIndexList.add(new Product(
                "idx-3", "WRK-MND-01", "Tas Anyaman Mendong Tradisional", "Anyaman",
                "Tas tangan estetik dari serat mendong alam khas Tasikmalaya.",
                125000, "img_tas_mendong.png", true
        ));
        searchIndexList.add(new Product(
                "idx-4", "WRK-PYG-02", "Payung Geulis Mini Lukis Klasik", "Hiasan",
                "Payung hias tradisional lukisan tangan khas Sunda.",
                175000, "img_payung_geulis.png", true
        ));
        searchIndexList.add(new Product(
                "idx-5", "WRK-KLM-03", "Kelom Geulis Ukir Kayu Mahoni", "Galeri",
                "Sandal kayu tradisional ukir bunga artistik.",
                145000, "img_kelom_geulis.png", false
        ));
        searchIndexList.add(new Product(
                "idx-6", "WRK-GSG-04", "Gasing Kayu Tradisional Nusantara", "Mainan",
                "Mainan edukatif ketangkasan gasing kayu putar tradisional.",
                45000, "img_gasing_kayu.png", false
        ));
    }

    public LiveData<List<Product>> getProducts() {
        return productsLiveData;
    }

    public List<Product> getSearchIndexProducts() {
        return new ArrayList<>(searchIndexList);
    }

    public void setProducts(List<Product> products) {
        productList.clear();
        if (products != null) {
            productList.addAll(products);
        }
        productsLiveData.setValue(new ArrayList<>(productList));
    }

    public Product getProductById(String productId) {
        if (productId == null) return null;
        for (Product product : productList) {
            if (product.getId() != null && product.getId().equalsIgnoreCase(productId)) {
                return product;
            }
        }
        for (Product product : searchIndexList) {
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
        for (Product product : searchIndexList) {
            if ((product.getSku() != null && product.getSku().equalsIgnoreCase(barcode))
                    || (product.getId() != null && product.getId().equalsIgnoreCase(barcode))) {
                return product;
            }
        }
        return null;
    }
}
