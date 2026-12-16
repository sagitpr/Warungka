package com.warungka.app.model;

import java.io.Serializable;

public class ClaimedVoucher implements Serializable {
    private final String id;
    private final String title;
    private final double discountAmount;
    private final double minSpend;
    private final String category;

    public ClaimedVoucher(String id, String title, double discountAmount, double minSpend, String category) {
        this.id = id;
        this.title = title;
        this.discountAmount = discountAmount;
        this.minSpend = minSpend;
        this.category = category;
    }

    public String getId() { return id; }
    public String getTitle() { return title; }
    public double getDiscountAmount() { return discountAmount; }
    public double getMinSpend() { return minSpend; }
    public String getCategory() { return category; }
}
