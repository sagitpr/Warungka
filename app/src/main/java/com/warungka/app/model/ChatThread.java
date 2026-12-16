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
}
