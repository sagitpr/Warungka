package com.warungka.app.data.network;

import com.warungka.app.model.Order;
import com.warungka.app.model.Product;
import com.warungka.app.model.VideoReel;

import java.util.List;
import java.util.Map;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.POST;
import retrofit2.http.Path;
import retrofit2.http.Query;

/**
 * Retrofit REST API service mapped directly to WarungKa Vercel Serverless API endpoints.
 * No Midtrans endpoints and no provider secrets on client.
 */
public interface WarungKaApiService {

    @GET("api/products")
    Call<List<Product>> getProducts(@Query("category") String category);

    @GET("api/products/search")
    Call<List<Product>> searchProducts(@Query("q") String query);

    @GET("api/videos/reels")
    Call<List<VideoReel>> getVideoReels(@Query("tab") String tab);

    @POST("api/payments/create")
    Call<Map<String, Object>> createPayment(
            @Header("Idempotency-Key") String idempotencyKey,
            @Body Map<String, Object> body
    );

    @GET("api/payments/{id}/status")
    Call<Map<String, Object>> getPaymentStatus(@Path("id") String paymentId);

    @POST("api/orders/{id}/transition")
    Call<Map<String, Object>> transitionOrder(
            @Path("id") String orderId,
            @Body Map<String, Object> body
    );

    @POST("api/payouts/request")
    Call<Map<String, Object>> requestPayout(
            @Header("Idempotency-Key") String idempotencyKey,
            @Body Map<String, Object> body
    );

    @POST("api/videos/upload-url")
    Call<Map<String, Object>> createVideoUploadUrl(@Body Map<String, Object> body);

    @POST("api/payments/create")
    Call<Order> createOrder(@Body Order order);
}
