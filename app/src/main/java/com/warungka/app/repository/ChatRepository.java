package com.warungka.app.repository;

import android.content.Context;

import com.warungka.app.model.ChatMessage;
import com.warungka.app.model.ChatThread;

import java.util.List;

/**
 * Domain repository for Buyer-Seller Chat Threads & Messages with product/order context.
 */
public class ChatRepository {

    private final WarungKaRepository delegate;

    public ChatRepository(Context context) {
        this.delegate = WarungKaRepository.getInstance(context);
    }

    public List<ChatThread> getThreads() {
        return delegate.getChatThreads();
    }

    public ChatThread openOrCreateThread(String shopId, String shopName) {
        return delegate.openOrCreateThreadForStore(shopId, shopName);
    }

    public void setThreadContext(String threadId, String buyerName, String contextType,
                                 String contextLabel, String contextThumbnail,
                                 String orderId, String fulfillmentType) {
        delegate.setChatThreadContext(threadId, buyerName, contextType, contextLabel,
                contextThumbnail, orderId, fulfillmentType);
    }

    public List<ChatMessage> getMessages(String threadId) {
        return delegate.getMessagesForThread(threadId);
    }

    public void sendMessage(String threadId, boolean fromBuyer, String msgType, String content,
                            String prodId, String prodName, double prodPrice) {
        delegate.sendChatMessage(threadId, fromBuyer, msgType, content, prodId, prodName, prodPrice);
    }

    public void markRead(String threadId) {
        delegate.markThreadRead(threadId);
    }
}
