package com.warungka.app.model;

import java.io.Serializable;

public class ChatMessage implements Serializable {
    public static final String TYPE_TEXT = "TEXT";
    public static final String TYPE_PRODUCT = "PRODUCT";
    public static final String TYPE_OFFER = "OFFER";
    public static final String TYPE_LOCATION = "LOCATION";

    private final String msgId;
    private final String threadId;
    private final boolean fromBuyer;
    private final String msgType;
    private final String content;
    private final String attachedProductId;
    private final String attachedProductName;
    private final double attachedProductPrice;
    private final long timestamp;

    public ChatMessage(String msgId, String threadId, boolean fromBuyer, String msgType,
                       String content, String attachedProductId, String attachedProductName,
                       double attachedProductPrice, long timestamp) {
        this.msgId = msgId;
        this.threadId = threadId;
        this.fromBuyer = fromBuyer;
        this.msgType = msgType;
        this.content = content;
        this.attachedProductId = attachedProductId;
        this.attachedProductName = attachedProductName;
        this.attachedProductPrice = attachedProductPrice;
        this.timestamp = timestamp;
    }

    public String getMsgId() { return msgId; }
    public String getThreadId() { return threadId; }
    public boolean isFromBuyer() { return fromBuyer; }
    public String getMsgType() { return msgType; }
    public String getContent() { return content; }
    public String getAttachedProductId() { return attachedProductId; }
    public String getAttachedProductName() { return attachedProductName; }
    public double getAttachedProductPrice() { return attachedProductPrice; }
    public long getTimestamp() { return timestamp; }
}
