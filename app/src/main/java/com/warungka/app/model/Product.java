package com.warungka.app.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public class Product implements Serializable {
    private String id;
    private String sku;
    private String name;
    private String category;
    private String description;
    private double price;
    private String imageUrl;
    private boolean customizable;
    private double rating;
    private int soldCount;
    private String storeId;
    private String storeName;
    private int stock = 10;
    private int lowStockThreshold = 5;
    private boolean consignment = false;
    private double consignmentFeePct = 0.0;
    private boolean active = true;
    private double originalPrice = 0;
    private int weightGram = 500;
    private long createdAt;
    private long updatedAt;
    private List<CustomizationSpec> availableCustomizations;

    public Product() {
        this.availableCustomizations = new ArrayList<>();
    }

    public Product(String id, String sku, String name, String category, String description,
                   double price, String imageUrl, boolean customizable) {
        this.id = id;
        this.sku = sku;
        this.name = name;
        this.category = category;
        this.description = description;
        this.price = price;
        this.imageUrl = imageUrl;
        this.customizable = customizable;
        this.availableCustomizations = new ArrayList<>();
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getSku() {
        return sku;
    }

    public void setSku(String sku) {
        this.sku = sku;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public double getPrice() {
        return price;
    }

    public void setPrice(double price) {
        this.price = price;
    }

    public String getImageUrl() {
        return imageUrl;
    }

    public void setImageUrl(String imageUrl) {
        this.imageUrl = imageUrl;
    }

    public double getRating() {
        return rating;
    }

    public void setRating(double rating) {
        this.rating = rating;
    }

    public int getSoldCount() {
        return soldCount;
    }

    public void setSoldCount(int soldCount) {
        this.soldCount = soldCount;
    }

    public boolean isCustomizable() {
        return customizable;
    }

    public void setCustomizable(boolean customizable) {
        this.customizable = customizable;
    }

    public List<CustomizationSpec> getAvailableCustomizations() {
        return availableCustomizations;
    }

    public void setAvailableCustomizations(List<CustomizationSpec> availableCustomizations) {
        this.availableCustomizations = availableCustomizations;
    }

    public String getStoreId() { return storeId; }
    public void setStoreId(String storeId) { this.storeId = storeId; }

    public String getStoreName() { return storeName; }
    public void setStoreName(String storeName) { this.storeName = storeName; }

    public int getStock() { return stock; }
    public void setStock(int stock) { this.stock = stock; }

    public int getLowStockThreshold() { return lowStockThreshold; }
    public void setLowStockThreshold(int lowStockThreshold) { this.lowStockThreshold = Math.max(0, lowStockThreshold); }

    public boolean isConsignment() { return consignment; }
    public void setConsignment(boolean consignment) { this.consignment = consignment; }

    public double getConsignmentFeePct() { return consignmentFeePct; }
    public void setConsignmentFeePct(double consignmentFeePct) { this.consignmentFeePct = Math.max(0.0, Math.min(100.0, consignmentFeePct)); }

    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }

    public double getOriginalPrice() { return originalPrice; }
    public void setOriginalPrice(double originalPrice) { this.originalPrice = originalPrice; }

    public int getWeightGram() { return weightGram; }
    public void setWeightGram(int weightGram) { this.weightGram = weightGram; }

    public long getCreatedAt() { return createdAt; }
    public void setCreatedAt(long createdAt) { this.createdAt = createdAt; }

    public long getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(long updatedAt) { this.updatedAt = updatedAt; }
}
