package com.warungka.app.data.network;

import com.warungka.app.model.Order;
import com.warungka.app.model.Product;
import com.warungka.app.model.VideoReel;

import java.util.List;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.Query;

/**
 * Retrofit REST API service definition for WarungKa backend integration.
 */
public interface WarungKaApiService {

    @GET("v1/products")
    Call<List<Product>> getProducts(@Query("category") String category);

    @GET("v1/products/search")
    Call<List<Product>> searchProducts(@Query("q") String query);

    @GET("v1/videos/reels")
    Call<List<VideoReel>> getVideoReels(@Query("tab") String tab);

    @POST("v1/orders")
    Call<Order> createOrder(@Body Order order);
}
