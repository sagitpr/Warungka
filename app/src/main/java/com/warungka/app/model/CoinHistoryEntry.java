package com.warungka.app.model;

public class CoinHistoryEntry {
    public final String id;
    public final String title;
    public final int delta;
    public final long timestamp;

    public CoinHistoryEntry(String id, String title, int delta, long timestamp) {
        this.id = id;
        this.title = title;
        this.delta = delta;
        this.timestamp = timestamp;
    }

    public String getId() { return id; }
    public String getTitle() { return title; }
    public int getDelta() { return delta; }
    public long getTimestamp() { return timestamp; }
}
