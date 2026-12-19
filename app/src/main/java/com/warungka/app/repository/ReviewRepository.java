package com.warungka.app.repository;

import android.content.Context;

import com.warungka.app.model.ProductQuestion;
import com.warungka.app.model.ProductReview;

import java.util.List;

/**
 * Domain repository for verified Product Reviews & public Product Questions (Q&A).
 */
public class ReviewRepository {

    private final WarungKaRepository delegate;

    public ReviewRepository(Context context) {
        this.delegate = WarungKaRepository.getInstance(context);
    }

    public List<ProductReview> getReviewsForShop(String shopId) {
        return delegate.getReviewsForStore(shopId);
    }

    public List<ProductReview> getReviewsForProduct(String productId) {
        return delegate.getReviewsForProduct(productId);
    }

    public String findEligibleCompletedOrderId(String productId) {
        return delegate.findEligibleOrderIdForReview(productId);
    }

    public boolean submitVerifiedReview(String orderId, String productId, String shopId,
                                        String productName, float rating, String comment) {
        return delegate.submitProductReview(orderId, productId, shopId, productName, rating, comment);
    }

    public void replyToReview(String reviewId, String replyText) {
        delegate.saveReviewReply(reviewId, replyText);
    }

    public List<ProductQuestion> getQuestionsForProduct(String productId) {
        return delegate.getQuestionsForProduct(productId);
    }

    public void postQuestion(String productId, String shopId, String userName, boolean isSeller, String body) {
        delegate.addProductQuestion(productId, shopId, userName, isSeller, body);
    }
}
