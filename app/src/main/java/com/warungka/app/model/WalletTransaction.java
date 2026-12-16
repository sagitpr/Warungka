package com.warungka.app.model;

import java.io.Serializable;

public class WalletTransaction implements Serializable {
    private final String id;
    private final String title;
    private final String type; // TOPUP, PAYMENT, REFUND, WITHDRAW, SALE
    private final double amount;
    private final long timestamp;

    public WalletTransaction(String id, String title, String type, double amount, long timestamp) {
        this.id = id;
        this.title = title;
        this.type = type;
        this.amount = amount;
        this.timestamp = timestamp;
    }

    public String getId() { return id; }
    public String getTitle() { return title; }
    public String getType() { return type; }
    public double getAmount() { return amount; }
    public long getTimestamp() { return timestamp; }
}
