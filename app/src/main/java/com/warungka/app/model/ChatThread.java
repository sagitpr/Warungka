package com.warungka.app.model;

import java.io.Serializable;

public class ChatThread implements Serializable {
    private final String threadId;
    private final String storeId;
    private final String storeName;
    private final String lastMessage;
    private final long lastTime;
    private final int unreadCount;
    private final boolean online;

    // Context metadata for Seller inbox (buyer identity, unreplied detection, product/order badge)
    private String buyerId = "";
    private String buyerName = "Sobat Kriya";
    private String buyerAvatarUrl = "";
    private String lastSenderRole = "BUYER"; // BUYER | SELLER
    private String contextType = ""; // PRODUCT | ORDER | ""
    private String contextLabel = "";
    private String contextThumbnail = "";
    private String orderId = "";
    private String fulfillmentType = ""; // PICKUP | DELIVERY

    public ChatThread(String threadId, String storeId, String storeName,
                      String lastMessage, long lastTime, int unreadCount, boolean online) {
        this.threadId = threadId;
        this.storeId = storeId;
        this.storeName = storeName;
        this.lastMessage = lastMessage;
        this.lastTime = lastTime;
        this.unreadCount = unreadCount;
        this.online = online;
    }

    public String getThreadId() { return threadId; }
    public String getStoreId() { return storeId; }
    public String getStoreName() { return storeName; }
    public String getLastMessage() { return lastMessage; }
    public long getLastTime() { return lastTime; }
    public int getUnreadCount() { return unreadCount; }
    public boolean isOnline() { return online; }

    public String getBuyerId() { return buyerId; }
    public void setBuyerId(String buyerId) { this.buyerId = buyerId; }
    public String getBuyerName() { return buyerName; }
    public void setBuyerName(String buyerName) { this.buyerName = buyerName; }
    public String getBuyerAvatarUrl() { return buyerAvatarUrl; }
    public void setBuyerAvatarUrl(String buyerAvatarUrl) { this.buyerAvatarUrl = buyerAvatarUrl; }
    public String getLastSenderRole() { return lastSenderRole; }
    public void setLastSenderRole(String lastSenderRole) { this.lastSenderRole = lastSenderRole; }
    public String getContextType() { return contextType; }
    public void setContextType(String contextType) { this.contextType = contextType; }
    public String getContextLabel() { return contextLabel; }
    public void setContextLabel(String contextLabel) { this.contextLabel = contextLabel; }
    public String getContextThumbnail() { return contextThumbnail; }
    public void setContextThumbnail(String contextThumbnail) { this.contextThumbnail = contextThumbnail; }
    public String getOrderId() { return orderId; }
    public void setOrderId(String orderId) { this.orderId = orderId; }
    public String getFulfillmentType() { return fulfillmentType; }
    public void setFulfillmentType(String fulfillmentType) { this.fulfillmentType = fulfillmentType; }
}
