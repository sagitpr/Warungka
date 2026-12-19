package com.warungka.app.model;

import java.io.Serializable;

public class VideoReel implements Serializable {

    public static class TaggedProduct implements Serializable {
        private final String productId;
        private final String productName;
        private final double productPrice;
        private final String productImageUrl;

        public TaggedProduct(String productId, String productName, double productPrice, String productImageUrl) {
            this.productId = productId;
            this.productName = productName;
            this.productPrice = productPrice;
            this.productImageUrl = productImageUrl;
        }

        public String getProductId() {
            return productId;
        }

        public String getProductName() {
            return productName;
        }

        public double getProductPrice() {
            return productPrice;
        }

        public String getProductImageUrl() {
            return productImageUrl;
        }
    }

    private final String id;
    private final String videoUrl;
    private final String thumbnailUrl;
    private final String caption;
    private final String creatorName;
    private final String creatorAvatarUrl;
    private final String galleryName;
    private final String distanceText;
    private int likeCount;
    private int commentCount;
    private boolean isLiked;
    private String shopId = "";
    private boolean isFollowing = false;
    private final TaggedProduct taggedProduct;

    public VideoReel(String id, String videoUrl, String thumbnailUrl, String caption,
                     String creatorName, String creatorAvatarUrl, String galleryName,
                     String distanceText, int likeCount, int commentCount,
                     boolean isLiked, TaggedProduct taggedProduct) {
        this.id = id;
        this.videoUrl = videoUrl;
        this.thumbnailUrl = thumbnailUrl;
        this.caption = caption;
        this.creatorName = creatorName;
        this.creatorAvatarUrl = creatorAvatarUrl;
        this.galleryName = galleryName;
        this.distanceText = distanceText;
        this.likeCount = likeCount;
        this.commentCount = commentCount;
        this.isLiked = isLiked;
        this.taggedProduct = taggedProduct;
    }

    public String getId() {
        return id;
    }

    public String getVideoUrl() {
        return videoUrl;
    }

    public String getThumbnailUrl() {
        return thumbnailUrl;
    }

    public String getCaption() {
        return caption;
    }

    public String getCreatorName() {
        return creatorName;
    }

    public String getCreatorAvatarUrl() {
        return creatorAvatarUrl;
    }

    public String getGalleryName() {
        return galleryName;
    }

    public String getDistanceText() {
        return distanceText;
    }

    public int getLikeCount() {
        return likeCount;
    }

    public void setLikeCount(int likeCount) {
        this.likeCount = likeCount;
    }

    public int getCommentCount() {
        return commentCount;
    }

    public void setCommentCount(int commentCount) {
        this.commentCount = Math.max(0, commentCount);
    }

    public String getShopId() {
        return shopId != null ? shopId : "";
    }

    public void setShopId(String shopId) {
        this.shopId = shopId != null ? shopId : "";
    }

    public boolean isFollowing() {
        return isFollowing;
    }

    public void setFollowing(boolean following) {
        isFollowing = following;
    }

    public boolean isLiked() {
        return isLiked;
    }

    public void setLiked(boolean liked) {
        isLiked = liked;
    }

    public TaggedProduct getTaggedProduct() {
        return taggedProduct;
    }
}
