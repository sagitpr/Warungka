package com.warungka.app.repository;

import android.content.Context;

import com.warungka.app.model.SellerVideo;

import java.util.List;

/**
 * Domain repository for Seller Videos (public.seller_videos) synced between Seller Studio & Buyer Shop.
 */
public class VideoRepository {

    private final WarungKaRepository delegate;

    public VideoRepository(Context context) {
        this.delegate = WarungKaRepository.getInstance(context);
    }

    public List<SellerVideo> getVideosByShop(String shopId, boolean onlyPublished) {
        return delegate.getSellerVideosByShop(shopId, onlyPublished);
    }

    public String saveVideo(String shopId, String title, String caption, String videoPath,
                            String thumbnailPath, String status, boolean allowComments) {
        return delegate.saveSellerVideoFull(shopId, title, caption, videoPath,
                thumbnailPath, status, null, allowComments);
    }

    public void updateVideoStatus(String videoId, String status) {
        delegate.updateSellerVideoStatus(videoId, status);
    }

    public void incrementViews(String videoId) {
        delegate.incrementSellerVideoViews(videoId);
    }

    public void deleteVideo(String videoId) {
        delegate.deleteSellerVideo(videoId);
    }
}
