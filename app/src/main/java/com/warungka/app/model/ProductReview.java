package com.warungka.app.model;

import java.io.Serializable;

public class ProductReview implements Serializable {
    private final String id;
    private final String orderId;
    private final String productId;
    private final String productName;
    private final String storeId;
    private final float rating;
    private final String comment;
    private final String buyerName;
    private final long createdAt;

    private String sellerReply = "";
    private long repliedAt = 0L;

    public ProductReview(String id, String orderId, String productId, String productName,
                         String storeId, float rating, String comment, String buyerName, long createdAt) {
        this.id = id;
        this.orderId = orderId;
        this.productId = productId;
        this.productName = productName;
        this.storeId = storeId;
        this.rating = rating;
        this.comment = comment;
        this.buyerName = buyerName;
        this.createdAt = createdAt;
    }

    public String getId() { return id; }
    public String getOrderId() { return orderId; }
    public String getProductId() { return productId; }
    public String getProductName() { return productName; }
    public String getStoreId() { return storeId; }
    public float getRating() { return rating; }
    public String getComment() { return comment; }
    public String getBuyerName() { return buyerName; }
    public long getCreatedAt() { return createdAt; }

    public String getSellerReply() { return sellerReply; }
    public void setSellerReply(String sellerReply) { this.sellerReply = sellerReply != null ? sellerReply : ""; }
    public long getRepliedAt() { return repliedAt; }
    public void setRepliedAt(long repliedAt) { this.repliedAt = repliedAt; }
}
