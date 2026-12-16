package com.warungka.app.data.network;

import com.google.gson.annotations.SerializedName;

import java.util.List;
import java.util.Map;

import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.Field;
import retrofit2.http.FormUrlEncoded;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.POST;

/**
 * Retrofit interface for TikTok Login Kit & TikTok Display API v2.
 */
public interface TikTokApiService {

    @FormUrlEncoded
    @POST("v2/oauth/token/")
    Call<TokenResponse> exchangeToken(
            @Header("Content-Type") String contentType,
            @Field("client_key") String clientKey,
            @Field("client_secret") String clientSecret,
            @Field("code") String code,
            @Field("grant_type") String grantType,
            @Field("redirect_uri") String redirectUri,
            @Field("code_verifier") String codeVerifier
    );

    @FormUrlEncoded
    @POST("v2/oauth/token/")
    Call<TokenResponse> refreshToken(
            @Header("Content-Type") String contentType,
            @Field("client_key") String clientKey,
            @Field("client_secret") String clientSecret,
            @Field("grant_type") String grantType,
            @Field("refresh_token") String refreshToken
    );

    @GET("v2/user/info/?fields=open_id,union_id,avatar_url,display_name")
    Call<UserInfoResponse> getUserInfo(@Header("Authorization") String bearerToken);

    @POST("v2/video/list/?fields=id,title,video_description,duration,cover_image_url,share_url,embed_link")
    Call<VideoListResponse> getVideoList(
            @Header("Authorization") String bearerToken,
            @Body Map<String, Object> body
    );

    @POST("v2/video/query/?fields=id,cover_image_url,embed_link")
    Call<VideoListResponse> queryVideos(
            @Header("Authorization") String bearerToken,
            @Body Map<String, Object> body
    );

    class TokenResponse {
        @SerializedName("error") public String error;
        @SerializedName("log_id") public String logId;
        @SerializedName("access_token") public String accessToken;
        @SerializedName("refresh_token") public String refreshToken;
        @SerializedName("open_id") public String openId;
        @SerializedName("expires_in") public long expiresIn;
        @SerializedName("error_description") public String errorDescription;
    }

    class UserInfoResponse {
        @SerializedName("data") public UserData data;
        public static class UserData {
            @SerializedName("user") public User user;
        }
        public static class User {
            @SerializedName("open_id") public String openId;
            @SerializedName("display_name") public String displayName;
            @SerializedName("avatar_url") public String avatarUrl;
        }
    }

    class VideoListResponse {
        @SerializedName("data") public VideoData data;
        public static class VideoData {
            @SerializedName("videos") public List<TikTokVideo> videos;
        }
    }

    class TikTokVideo {
        @SerializedName("id") public String id;
        @SerializedName("title") public String title;
        @SerializedName("video_description") public String videoDescription;
        @SerializedName("duration") public int duration;
        @SerializedName("cover_image_url") public String coverImageUrl;
        @SerializedName("share_url") public String shareUrl;
        @SerializedName("embed_link") public String embedLink;
    }
}
