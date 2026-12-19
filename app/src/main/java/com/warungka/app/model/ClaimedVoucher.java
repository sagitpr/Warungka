package com.warungka.app.model;

import java.io.Serializable;

public class ClaimedVoucher implements Serializable {
    private final String id;
    private final String title;
    private final double discountAmount;
    private final double minSpend;
    private final String category;
    private final String storeId;
    private final String code;
    private final boolean used;
    private final long expiresAt;

    public ClaimedVoucher(String id, String title, double discountAmount, double minSpend, String category) {
        this(id, title, discountAmount, minSpend, category, null, "", false, 0L);
    }

    public ClaimedVoucher(String id, String title, double discountAmount, double minSpend,
                          String category, String storeId, String code, boolean used, long expiresAt) {
        this.id = id;
        this.title = title;
        this.discountAmount = discountAmount;
        this.minSpend = minSpend;
        this.category = category;
        this.storeId = storeId;
        this.code = code;
        this.used = used;
        this.expiresAt = expiresAt;
    }

    public String getId() { return id; }
    public String getTitle() { return title; }
    public double getDiscountAmount() { return discountAmount; }
    public double getMinSpend() { return minSpend; }
    public String getCategory() { return category; }
    public String getStoreId() { return storeId; }
    public String getCode() { return code; }
    public boolean isUsed() { return used; }
    public long getExpiresAt() { return expiresAt; }
}
