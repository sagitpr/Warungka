package com.warungka.app.model;

import java.io.Serializable;

public class CartItem implements Serializable {
    private String id;
    private Product product;
    private int quantity;
    private String customNotes;
    private double unitPrice;

    public CartItem() {
    }

    public CartItem(String id, Product product, int quantity, String customNotes, double unitPrice) {
        this.id = id;
        this.product = product;
        this.quantity = quantity;
        this.customNotes = customNotes;
        this.unitPrice = unitPrice;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public Product getProduct() {
        return product;
    }

    public void setProduct(Product product) {
        this.product = product;
    }

    public int getQuantity() {
        return quantity;
    }

    public void setQuantity(int quantity) {
        this.quantity = quantity;
    }

    public String getCustomNotes() {
        return customNotes;
    }

    public void setCustomNotes(String customNotes) {
        this.customNotes = customNotes;
    }

    public double getUnitPrice() {
        return unitPrice;
    }

    public void setUnitPrice(double unitPrice) {
        this.unitPrice = unitPrice;
    }

    public double getSubtotal() {
        return unitPrice * quantity;
    }
}
