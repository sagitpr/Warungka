package com.warungka.app.model;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

public class SellerVideo implements Serializable {
    public final String id;
    public final String shopId;
    public final String title;
    public final String caption;
    public final String videoPath;
    public final String thumbnailPath;
    public final String status; // PROCESSING | PUBLISHED | HIDDEN (Draft)
    public final long viewsCount;
    public final String taggedProductId;
    public final long createdAt;

    public boolean allowComments = true;
    public List<String> taggedProductIds = new ArrayList<>();

    public SellerVideo(String id, String shopId, String title, String caption,
                       String videoPath, String thumbnailPath, String status,
                       long viewsCount, String taggedProductId, long createdAt) {
        this.id = id;
        this.shopId = shopId;
        this.title = title;
        this.caption = caption;
        this.videoPath = videoPath;
        this.thumbnailPath = thumbnailPath;
        this.status = status;
        this.viewsCount = viewsCount;
        this.taggedProductId = taggedProductId;
        this.createdAt = createdAt;
        if (taggedProductId != null && !taggedProductId.trim().isEmpty()) {
            this.taggedProductIds.add(taggedProductId);
        }
    }
}
