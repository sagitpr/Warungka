package com.warungka.app.data.network;

import com.warungka.app.BuildConfig;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/**
 * Singleton Retrofit + OkHttp client pointing to Vercel API (BuildConfig.API_BASE_URL)
 * with Supabase user JWT Bearer Auth Interceptor.
 */
public final class WarungKaNetworkClient {

    private static volatile WarungKaApiService apiService;
    private static String authToken = "";

    private WarungKaNetworkClient() {
    }

    public static void setAuthToken(String token) {
        authToken = token != null ? token : "";
    }

    public static OkHttpClient createHttpClient() {
        return new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(20, TimeUnit.SECONDS)
                .addInterceptor(chain -> {
                    Request original = chain.request();
                    Request.Builder builder = original.newBuilder()
                            .header("Accept", "application/json");
                    if (!authToken.isEmpty()) {
                        builder.header("Authorization", "Bearer " + authToken);
                    }
                    return chain.proceed(builder.build());
                })
                .build();
    }

    public static WarungKaApiService getApiService() {
        if (apiService == null) {
            synchronized (WarungKaNetworkClient.class) {
                if (apiService == null) {
                    String base = BuildConfig.API_BASE_URL;
                    if (base == null || base.trim().isEmpty()) {
                        base = "https://api.warungka.app/";
                    } else if (!base.endsWith("/")) {
                        base = base + "/";
                    }
                    Retrofit retrofit = new Retrofit.Builder()
                            .baseUrl(base)
                            .client(createHttpClient())
                            .addConverterFactory(GsonConverterFactory.create())
                            .build();
                    apiService = retrofit.create(WarungKaApiService.class);
                }
            }
        }
        return apiService;
    }
}
