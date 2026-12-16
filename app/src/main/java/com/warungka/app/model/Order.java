package com.warungka.app.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public class Order implements Serializable {
    private String orderId;
    private String orderNumber;
    private long timestamp;
    private String status; // e.g., "MENUNGGU_PEMBAYARAN", "LUNAS", "DIPROSES"
    private List<CartItem> items;
    private double subtotal;
    private double shippingCost;
    private double grandTotal;
    private String paymentMethod;

    public Order() {
        this.items = new ArrayList<>();
    }

    public Order(String orderId, String orderNumber, long timestamp, String status,
                 List<CartItem> items, double subtotal, double shippingCost, double grandTotal,
                 String paymentMethod) {
        this.orderId = orderId;
        this.orderNumber = orderNumber;
        this.timestamp = timestamp;
        this.status = status;
        this.items = items != null ? items : new ArrayList<>();
        this.subtotal = subtotal;
        this.shippingCost = shippingCost;
        this.grandTotal = grandTotal;
        this.paymentMethod = paymentMethod;
    }

    public String getOrderId() {
        return orderId;
    }

    public void setOrderId(String orderId) {
        this.orderId = orderId;
    }

    public String getOrderNumber() {
        return orderNumber;
    }

    public void setOrderNumber(String orderNumber) {
        this.orderNumber = orderNumber;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(long timestamp) {
        this.timestamp = timestamp;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public List<CartItem> items() {
        return items;
    }

    public List<CartItem> getItems() {
        return items;
    }

    public void setItems(List<CartItem> items) {
        this.items = items;
    }

    public double getSubtotal() {
        return subtotal;
    }

    public void setSubtotal(double subtotal) {
        this.subtotal = subtotal;
    }

    public double getShippingCost() {
        return shippingCost;
    }

    public void setShippingCost(double shippingCost) {
        this.shippingCost = shippingCost;
    }

    public double getGrandTotal() {
        return grandTotal;
    }

    public void setGrandTotal(double grandTotal) {
        this.grandTotal = grandTotal;
    }

    public String getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(String paymentMethod) {
        this.paymentMethod = paymentMethod;
    }
}
