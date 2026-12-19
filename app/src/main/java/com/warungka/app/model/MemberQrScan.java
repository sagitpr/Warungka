package com.warungka.app.model;

import java.io.Serializable;

public class MemberQrScan implements Serializable {
    public final String id;
    public final String shopId;
    public final String memberCode;
    public final String memberName;
    public final String actionType; // VISIT_COINS | ORDER_PICKUP
    public final String orderId;
    public final int coinsAwarded;
    public final long createdAt;

    public MemberQrScan(String id, String shopId, String memberCode, String memberName,
                        String actionType, String orderId, int coinsAwarded, long createdAt) {
        this.id = id;
        this.shopId = shopId;
        this.memberCode = memberCode;
        this.memberName = memberName;
        this.actionType = actionType;
        this.orderId = orderId;
        this.coinsAwarded = coinsAwarded;
        this.createdAt = createdAt;
    }
}
