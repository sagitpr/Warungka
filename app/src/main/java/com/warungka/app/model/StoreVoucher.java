package com.warungka.app.model;

import java.io.Serializable;

public class StoreVoucher implements Serializable {
    private final String id;
    private final String storeId;
    private final String storeName;
    private final String code;
    private final String title;
    private final double discountAmount;
    private final double minSpend;
    private final int quota;
    private final int usedCount;
    private final long expiryAt;
    private final String category;
    private final boolean active;

    public StoreVoucher(String id, String storeId, String storeName, String code, String title,
                        double discountAmount, double minSpend, int quota, int usedCount,
                        long expiryAt, String category, boolean active) {
        this.id = id;
        this.storeId = storeId;
        this.storeName = storeName;
        this.code = code;
        this.title = title;
        this.discountAmount = discountAmount;
        this.minSpend = minSpend;
        this.quota = quota;
        this.usedCount = usedCount;
        this.expiryAt = expiryAt;
        this.category = category;
        this.active = active;
    }

    public String getId() { return id; }
    public String getStoreId() { return storeId; }
    public String getStoreName() { return storeName; }
    public String getCode() { return code; }
    public String getTitle() { return title; }
    public double getDiscountAmount() { return discountAmount; }
    public double getMinSpend() { return minSpend; }
    public int getQuota() { return quota; }
    public int getUsedCount() { return usedCount; }
    public long getExpiryAt() { return expiryAt; }
    public String getCategory() { return category; }
    public boolean isActive() { return active; }

    public int getUsagePercent() {
        if (quota <= 0) return 0;
        return Math.min(100, Math.round((usedCount * 100f) / quota));
    }

    public int getRemainingQuota() {
        return Math.max(0, quota - usedCount);
    }
}
