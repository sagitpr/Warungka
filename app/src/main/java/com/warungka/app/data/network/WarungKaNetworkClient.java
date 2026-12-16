package com.warungka.app.data.network;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/**
 * Singleton Retrofit + OkHttp client with Auth Interceptor.
 */
public final class WarungKaNetworkClient {

    private static final String BASE_URL = "https://api.warungka.app/";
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
                    Retrofit retrofit = new Retrofit.Builder()
                            .baseUrl(BASE_URL)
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
