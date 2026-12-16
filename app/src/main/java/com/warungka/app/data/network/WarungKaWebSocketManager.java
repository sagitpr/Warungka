package com.warungka.app.data.network;

import androidx.annotation.NonNull;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

/**
 * Real-time WebSocket manager (wss://api.warungka.app/ws/chat) for two-way chat
 * and live order status updates.
 */
public class WarungKaWebSocketManager {

    public interface MessageListener {
        void onMessageReceived(String payload);
        void onConnectionStateChanged(boolean connected);
    }

    private static final String WS_URL = "wss://api.warungka.app/ws/chat";
    private final OkHttpClient client = WarungKaNetworkClient.createHttpClient();
    private WebSocket webSocket;
    private MessageListener listener;
    private boolean isConnected = false;

    public void setListener(MessageListener listener) {
        this.listener = listener;
    }

    public void connect() {
        if (isConnected) return;
        Request request = new Request.Builder().url(WS_URL).build();
        webSocket = client.newWebSocket(request, new WebSocketListener() {
            @Override
            public void onOpen(@NonNull WebSocket webSocket, @NonNull okhttp3.Response response) {
                isConnected = true;
                if (listener != null) listener.onConnectionStateChanged(true);
            }

            @Override
            public void onMessage(@NonNull WebSocket webSocket, @NonNull String text) {
                if (listener != null) listener.onMessageReceived(text);
            }

            @Override
            public void onClosed(@NonNull WebSocket webSocket, int code, @NonNull String reason) {
                isConnected = false;
                if (listener != null) listener.onConnectionStateChanged(false);
            }

            @Override
            public void onFailure(@NonNull WebSocket webSocket, @NonNull Throwable t, okhttp3.Response response) {
                isConnected = false;
                if (listener != null) listener.onConnectionStateChanged(false);
            }
        });
    }

    public boolean sendPayload(String jsonPayload) {
        if (webSocket != null && isConnected) {
            return webSocket.send(jsonPayload);
        }
        return false;
    }

    public void disconnect() {
        if (webSocket != null) {
            webSocket.close(1000, "User left chat");
            webSocket = null;
        }
        isConnected = false;
    }
}
