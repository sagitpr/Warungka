package com.warungka.app.model;

import java.io.Serializable;

public class ProductQuestion implements Serializable {
    public final String id;
    public final String productId;
    public final String shopId;
    public final String userName;
    public final boolean isSeller;
    public final String body;
    public final long createdAt;

    public ProductQuestion(String id, String productId, String shopId,
                           String userName, boolean isSeller, String body, long createdAt) {
        this.id = id;
        this.productId = productId;
        this.shopId = shopId;
        this.userName = userName;
        this.isSeller = isSeller;
        this.body = body;
        this.createdAt = createdAt;
    }
}
