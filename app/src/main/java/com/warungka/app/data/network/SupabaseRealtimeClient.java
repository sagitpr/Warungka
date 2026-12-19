package com.warungka.app.data.network;

import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.Collections;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.WebSocket;
import okhttp3.WebSocketListener;

/**
 * Lightweight Supabase Realtime WebSocket Client (Phoenix Channels v1 protocol).
 * Uses ONLY the public Supabase URL & Anon Key (never SERVICE_ROLE_KEY).
 * Subscribes to postgres_changes on public tables for instant multi-device updates.
 */
public class SupabaseRealtimeClient {

    public interface RealtimeListener {
        void onTableChange(String table, String rawJsonPayload);
        void onConnectionStateChanged(boolean connected);
    }

    private static final long HEARTBEAT_INTERVAL_MS = 25_000L;

    private final OkHttpClient client;
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final AtomicInteger refCounter = new AtomicInteger(1);
    private final Set<String> subscribedTables = Collections.newSetFromMap(new ConcurrentHashMap<>());

    private String supabaseUrl = "";
    private String anonKey = "";
    private String userJwt = "";
    private WebSocket webSocket;
    private RealtimeListener listener;
    private boolean connected = false;

    private final Runnable heartbeatTask = new Runnable() {
        @Override
        public void run() {
            if (connected && webSocket != null) {
                int ref = refCounter.getAndIncrement();
                String payload = "{\"topic\":\"phoenix\",\"event\":\"heartbeat\",\"payload\":{},\"ref\":\"" + ref + "\"}";
                webSocket.send(payload);
                mainHandler.postDelayed(this, HEARTBEAT_INTERVAL_MS);
            }
        }
    };

    public SupabaseRealtimeClient() {
        this.client = new OkHttpClient.Builder()
                .connectTimeout(12, TimeUnit.SECONDS)
                .readTimeout(0, TimeUnit.MILLISECONDS)
                .pingInterval(20, TimeUnit.SECONDS)
                .build();
    }

    public void setListener(@Nullable RealtimeListener listener) {
        this.listener = listener;
    }

    public void connect(String supabaseUrl, String anonKey, @Nullable String userJwt) {
        if (TextUtils.isEmpty(supabaseUrl) || TextUtils.isEmpty(anonKey)) {
            notifyState(false);
            return;
        }
        this.supabaseUrl = supabaseUrl.trim().replaceAll("/+$", "");
        this.anonKey = anonKey.trim();
        this.userJwt = userJwt != null ? userJwt.trim() : "";

        disconnect();

        String wsUrl = this.supabaseUrl
                .replaceFirst("^https://", "wss://")
                .replaceFirst("^http://", "ws://")
                + "/realtime/v1/websocket?apikey=" + this.anonKey + "&vsn=1.0.0";

        Request request = new Request.Builder().url(wsUrl).build();
        webSocket = client.newWebSocket(request, new WebSocketListener() {
            @Override
            public void onOpen(@NonNull WebSocket ws, @NonNull Response response) {
                connected = true;
                notifyState(true);
                mainHandler.removeCallbacks(heartbeatTask);
                mainHandler.postDelayed(heartbeatTask, HEARTBEAT_INTERVAL_MS);
                for (String table : subscribedTables) {
                    sendJoinFrame(ws, table);
                }
            }

            @Override
            public void onMessage(@NonNull WebSocket ws, @NonNull String text) {
                if (listener == null) return;
                String matchedTable = detectTableFromPayload(text);
                if (matchedTable != null) {
                    mainHandler.post(() -> {
                        if (listener != null) listener.onTableChange(matchedTable, text);
                    });
                }
            }

            @Override
            public void onClosing(@NonNull WebSocket ws, int code, @NonNull String reason) {
                connected = false;
                mainHandler.removeCallbacks(heartbeatTask);
                notifyState(false);
            }

            @Override
            public void onFailure(@NonNull WebSocket ws, @NonNull Throwable t, @Nullable Response response) {
                connected = false;
                mainHandler.removeCallbacks(heartbeatTask);
                notifyState(false);
            }
        });
    }

    public void subscribeTable(String tableName) {
        if (TextUtils.isEmpty(tableName)) return;
        String clean = tableName.trim().toLowerCase();
        subscribedTables.add(clean);
        if (connected && webSocket != null) {
            sendJoinFrame(webSocket, clean);
        }
    }

    public void disconnect() {
        mainHandler.removeCallbacks(heartbeatTask);
        connected = false;
        if (webSocket != null) {
            webSocket.close(1000, "Client closing");
            webSocket = null;
        }
    }

    public boolean isConnected() {
        return connected;
    }

    private void sendJoinFrame(WebSocket ws, String table) {
        int ref = refCounter.getAndIncrement();
        String tokenPart = !userJwt.isEmpty() ? ",\"access_token\":\"" + userJwt + "\"" : "";
        String frame = "{"
                + "\"topic\":\"realtime:public:" + table + "\","
                + "\"event\":\"phx_join\","
                + "\"payload\":{"
                + "\"config\":{"
                + "\"broadcast\":{\"self\":false},"
                + "\"presence\":{\"key\":\"\"},"
                + "\"postgres_changes\":[{\"event\":\"*\",\"schema\":\"public\",\"table\":\"" + table + "\"}]"
                + "}" + tokenPart
                + "},"
                + "\"ref\":\"" + ref + "\""
                + "}";
        ws.send(frame);
    }

    @Nullable
    private String detectTableFromPayload(String text) {
        if (text == null || !text.contains("postgres_changes")) return null;
        for (String table : subscribedTables) {
            if (text.contains("\"table\":\"" + table + "\"")
                    || text.contains("\"topic\":\"realtime:public:" + table + "\"")) {
                return table;
            }
        }
        return null;
    }

    private void notifyState(boolean isConn) {
        mainHandler.post(() -> {
            if (listener != null) listener.onConnectionStateChanged(isConn);
        });
    }
}
