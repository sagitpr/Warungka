package com.warungka.app.utils;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.text.TextUtils;
import android.widget.Toast;

import androidx.annotation.NonNull;

import com.tiktok.open.sdk.auth.AuthApi;
import com.tiktok.open.sdk.auth.AuthRequest;
import com.tiktok.open.sdk.auth.AuthResponse;
import com.tiktok.open.sdk.auth.utils.PKCEUtils;
import com.warungka.app.BuildConfig;
import com.warungka.app.data.network.TikTokApiService;

import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;
import retrofit2.Retrofit;
import retrofit2.converter.gson.GsonConverterFactory;

/**
 * Manages TikTok Login Kit PKCE OAuth and TikTok Display API v2 calls.
 */
public class TikTokAuthManager {

    public interface AuthCallback {
        void onSuccess(String displayName, String avatarUrl);
        void onError(String message);
    }

    public interface VideoListCallback {
        void onLoaded(List<TikTokApiService.TikTokVideo> videos);
        void onError(String message);
    }

    private static final String TIKTOK_BASE_URL = "https://open.tiktokapis.com/";
    private static final String FORM_CONTENT_TYPE = "application/x-www-form-urlencoded";
    private static volatile TikTokApiService apiService;
    private final SessionManager sessionManager;
    private final Context appContext;

    public TikTokAuthManager(Context context) {
        this.appContext = context.getApplicationContext();
        this.sessionManager = new SessionManager(appContext);
    }

    public static TikTokApiService getTikTokApi() {
        if (apiService == null) {
            synchronized (TikTokAuthManager.class) {
                if (apiService == null) {
                    // Deliberately NOT the shared WarungKa client: its interceptor adds
                    // "Authorization: Bearer <WarungKa user token>", which TikTok's
                    // /v2/oauth/token/ endpoint rejects as invalid_client.
                    OkHttpClient client = new OkHttpClient.Builder()
                            .connectTimeout(15, TimeUnit.SECONDS)
                            .readTimeout(20, TimeUnit.SECONDS)
                            .build();
                    Retrofit retrofit = new Retrofit.Builder()
                            .baseUrl(TIKTOK_BASE_URL)
                            .client(client)
                            .addConverterFactory(GsonConverterFactory.create())
                            .build();
                    apiService = retrofit.create(TikTokApiService.class);
                }
            }
        }
        return apiService;
    }

    public boolean isConnected() {
        try {
            return !TextUtils.isEmpty(sessionManager.getTikTokAccessToken());
        } catch (RuntimeException e) {
            return false;
        }
    }

    public void authorize(Activity activity) {
        if (activity == null) return;
        if (!BuildConfig.TIKTOK_ENABLED) {
            Toast.makeText(activity, "Integrasi TikTok sedang nonaktif (opsional).", Toast.LENGTH_SHORT).show();
            return;
        }
        try {
            String codeVerifier = PKCEUtils.INSTANCE.generateCodeVerifier();
            sessionManager.setTikTokCodeVerifier(codeVerifier);

            AuthApi authApi = new AuthApi(activity);
            AuthRequest request = new AuthRequest(
                    BuildConfig.TIKTOK_CLIENT_KEY,
                    "user.info.basic,video.list",
                    BuildConfig.TIKTOK_REDIRECT_URI,
                    codeVerifier,
                    false,
                    null,
                    "id"
            );

            // Prefer the installed TikTok app, fall back to a Chrome custom tab.
            if (isTikTokInstalled() && authApi.authorize(request, AuthApi.AuthMethod.TikTokApp)) {
                return;
            }
            if (!authApi.authorize(request, AuthApi.AuthMethod.ChromeTab)) {
                Toast.makeText(activity, "Tidak dapat membuka halaman login TikTok", Toast.LENGTH_SHORT).show();
            }
        } catch (RuntimeException e) {
            Toast.makeText(activity, "Gagal memulai login TikTok", Toast.LENGTH_SHORT).show();
        }
    }

    private boolean isTikTokInstalled() {
        PackageManager pm = appContext.getPackageManager();
        try {
            pm.getPackageInfo("com.zhiliaoapp.musically", 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            try {
                pm.getPackageInfo("com.ss.android.ugc.trill", 0);
                return true;
            } catch (PackageManager.NameNotFoundException ex) {
                return false;
            }
        }
    }

    public void handleAuthIntent(Activity activity, Intent intent, AuthCallback callback) {
        if (intent == null) {
            callback.onError("Intent kosong");
            return;
        }
        AuthResponse response;
        try {
            AuthApi authApi = new AuthApi(activity);
            response = authApi.getAuthResponseFromIntent(intent, BuildConfig.TIKTOK_REDIRECT_URI);
        } catch (RuntimeException e) {
            callback.onError("Tidak dapat membaca respons login TikTok");
            return;
        }
        if (response == null || TextUtils.isEmpty(response.getAuthCode())) {
            callback.onError(response != null && response.getErrorMsg() != null
                    ? response.getErrorMsg() : "Otorisasi TikTok dibatalkan");
            return;
        }

        String verifier = sessionManager.getTikTokCodeVerifier();
        try {
            exchangeCode(response.getAuthCode(), verifier, callback);
        } catch (RuntimeException e) {
            callback.onError("Kesalahan jaringan: " + e.getMessage());
        }
    }

    private void exchangeCode(String authCode, String verifier, AuthCallback callback) {
        getTikTokApi().exchangeToken(
                FORM_CONTENT_TYPE,
                BuildConfig.TIKTOK_CLIENT_KEY,
                BuildConfig.TIKTOK_CLIENT_SECRET,
                authCode,
                "authorization_code",
                BuildConfig.TIKTOK_REDIRECT_URI,
                verifier
        ).enqueue(new Callback<TikTokApiService.TokenResponse>() {
            @Override
            public void onResponse(@NonNull Call<TikTokApiService.TokenResponse> call,
                                   @NonNull Response<TikTokApiService.TokenResponse> res) {
                TikTokApiService.TokenResponse body = res.body();
                if (res.isSuccessful() && body != null && !TextUtils.isEmpty(body.accessToken)) {
                    sessionManager.saveTikTokTokens(body.accessToken, body.refreshToken, body.openId, body.expiresIn);
                    fetchUserProfile(body.accessToken, callback);
                } else if (body != null && !TextUtils.isEmpty(body.error)) {
                    callback.onError("TikTok: " + body.error
                            + (TextUtils.isEmpty(body.errorDescription) ? "" : " - " + body.errorDescription));
                } else {
                    callback.onError("Gagal menukar token TikTok (HTTP " + res.code() + ")");
                }
            }

            @Override
            public void onFailure(@NonNull Call<TikTokApiService.TokenResponse> call, @NonNull Throwable t) {
                callback.onError("Kesalahan jaringan: " + t.getMessage());
            }
        });
    }

    private void fetchUserProfile(String accessToken, AuthCallback callback) {
        try {
            fetchUserProfileInternal(accessToken, callback);
        } catch (RuntimeException e) {
            callback.onSuccess("Kreator TikTok", "");
        }
    }

    private void fetchUserProfileInternal(String accessToken, AuthCallback callback) {
        getTikTokApi().getUserInfo("Bearer " + accessToken).enqueue(new Callback<TikTokApiService.UserInfoResponse>() {
            @Override
            public void onResponse(@NonNull Call<TikTokApiService.UserInfoResponse> call,
                                   @NonNull Response<TikTokApiService.UserInfoResponse> res) {
                String name = "Kreator TikTok";
                String avatar = "";
                if (res.isSuccessful() && res.body() != null && res.body().data != null
                        && res.body().data.user != null) {
                    name = res.body().data.user.displayName;
                    avatar = res.body().data.user.avatarUrl;
                }
                sessionManager.saveTikTokProfile(name, avatar);
                callback.onSuccess(name, avatar);
            }

            @Override
            public void onFailure(@NonNull Call<TikTokApiService.UserInfoResponse> call, @NonNull Throwable t) {
                callback.onSuccess("Kreator TikTok", "");
            }
        });
    }

    private void ensureValidToken(Runnable onReady, AuthCallback onError) {
        String access;
        long expiresAt;
        String refresh;
        try {
            access = sessionManager.getTikTokAccessToken();
            expiresAt = sessionManager.getTikTokExpiresAt();
            refresh = sessionManager.getTikTokRefreshToken();
        } catch (RuntimeException e) {
            onError.onError("Tidak dapat membaca sesi TikTok");
            return;
        }

        if (TextUtils.isEmpty(access)) {
            onError.onError("Akun TikTok belum terhubung");
            return;
        }
        if (System.currentTimeMillis() < expiresAt - 60000L) {
            onReady.run();
            return;
        }
        if (TextUtils.isEmpty(refresh)) {
            onReady.run();
            return;
        }
        try {
            getTikTokApi().refreshToken(
                    FORM_CONTENT_TYPE,
                    BuildConfig.TIKTOK_CLIENT_KEY,
                    BuildConfig.TIKTOK_CLIENT_SECRET,
                    "refresh_token",
                    refresh
            ).enqueue(new Callback<TikTokApiService.TokenResponse>() {
                @Override
                public void onResponse(@NonNull Call<TikTokApiService.TokenResponse> call,
                                       @NonNull Response<TikTokApiService.TokenResponse> res) {
                    try {
                        if (res.isSuccessful() && res.body() != null && !TextUtils.isEmpty(res.body().accessToken)) {
                            sessionManager.saveTikTokTokens(res.body().accessToken, res.body().refreshToken,
                                    res.body().openId, res.body().expiresIn);
                        }
                    } catch (RuntimeException ignored) {
                        // Keep the existing token and try the request anyway.
                    }
                    onReady.run();
                }

                @Override
                public void onFailure(@NonNull Call<TikTokApiService.TokenResponse> call, @NonNull Throwable t) {
                    onReady.run();
                }
            });
        } catch (RuntimeException e) {
            onReady.run();
        }
    }

    public void fetchVideoList(VideoListCallback callback) {
        ensureValidToken(() -> {
            try {
                Map<String, Object> body = new HashMap<>();
                body.put("max_count", 20);
                getTikTokApi().getVideoList("Bearer " + sessionManager.getTikTokAccessToken(), body)
                        .enqueue(new Callback<TikTokApiService.VideoListResponse>() {
                        @Override
                        public void onResponse(@NonNull Call<TikTokApiService.VideoListResponse> call,
                                               @NonNull Response<TikTokApiService.VideoListResponse> res) {
                            if (res.isSuccessful() && res.body() != null && res.body().data != null
                                    && res.body().data.videos != null) {
                                callback.onLoaded(res.body().data.videos);
                            } else {
                                callback.onLoaded(Collections.emptyList());
                            }
                        }

                            @Override
                            public void onFailure(@NonNull Call<TikTokApiService.VideoListResponse> call, @NonNull Throwable t) {
                                callback.onError(t.getMessage());
                            }
                        });
            } catch (RuntimeException e) {
                callback.onError(e.getMessage());
            }
        }, new AuthCallback() {
            @Override public void onSuccess(String d, String a) {}
            @Override public void onError(String msg) { callback.onError(msg); }
        });
    }

    public void queryFreshVideos(List<String> videoIds, VideoListCallback callback) {
        if (videoIds == null || videoIds.isEmpty()) {
            callback.onLoaded(Collections.emptyList());
            return;
        }
        ensureValidToken(() -> {
            try {
                Map<String, Object> filters = new HashMap<>();
                filters.put("video_ids", videoIds);
                Map<String, Object> body = new HashMap<>();
                body.put("filters", filters);

                getTikTokApi().queryVideos("Bearer " + sessionManager.getTikTokAccessToken(), body)
                        .enqueue(new Callback<TikTokApiService.VideoListResponse>() {
                            @Override
                            public void onResponse(@NonNull Call<TikTokApiService.VideoListResponse> call,
                                                   @NonNull Response<TikTokApiService.VideoListResponse> res) {
                                if (res.isSuccessful() && res.body() != null && res.body().data != null
                                        && res.body().data.videos != null) {
                                    callback.onLoaded(res.body().data.videos);
                                } else {
                                    callback.onLoaded(Collections.emptyList());
                                }
                            }

                            @Override
                            public void onFailure(@NonNull Call<TikTokApiService.VideoListResponse> call, @NonNull Throwable t) {
                                callback.onError(t.getMessage());
                            }
                        });
            } catch (RuntimeException e) {
                callback.onError(e.getMessage());
            }
        }, new AuthCallback() {
            @Override public void onSuccess(String d, String a) {}
            @Override public void onError(String msg) { callback.onError(msg); }
        });
    }
}
