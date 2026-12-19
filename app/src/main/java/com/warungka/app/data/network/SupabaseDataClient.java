package com.warungka.app.data.network;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.warungka.app.BuildConfig;
import com.warungka.app.model.Store;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.utils.StorageUrlHelper;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;

/**
 * Direct REST client for Supabase Auth, Supabase PostgREST, and Vercel Signed Storage Upload.
 * Uses only SUPABASE_URL, SUPABASE_ANON_KEY, and API_BASE_URL (no service role key in APK).
 */
public final class SupabaseDataClient {

    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final OkHttpClient HTTP = new OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build();

    private SupabaseDataClient() {}

    public static final class AuthResult {
        public final String accessToken;
        public final String refreshToken;
        public final String userId;
        public final String email;
        public final String fullName;
        public final boolean requiresEmailConfirmation;

        public AuthResult(String accessToken, String refreshToken, String userId,
                          String email, String fullName, boolean requiresEmailConfirmation) {
            this.accessToken = accessToken;
            this.refreshToken = refreshToken;
            this.userId = userId;
            this.email = email;
            this.fullName = fullName;
            this.requiresEmailConfirmation = requiresEmailConfirmation;
        }
    }

    public static final class UploadResult {
        public final String publicUrl;
        public final String storagePath;

        public UploadResult(String publicUrl, String storagePath) {
            this.publicUrl = publicUrl;
            this.storagePath = storagePath;
        }
    }

    public interface AuthCallback {
        void onSuccess(AuthResult result);
        void onError(String message);
    }

    public interface ShopsCallback {
        void onSuccess(List<Store> stores);
        void onError(String message);
    }

    public interface CreateShopCallback {
        void onSuccess(Store store);
        void onError(String message);
    }

    public interface SimpleCallback {
        void onComplete(boolean success, String message);
    }

    public interface UploadCallback {
        void onSuccess(UploadResult result);
        void onError(String message);
    }

    public interface InsertVideoCallback {
        void onSuccess(String videoId);
        void onError(String message);
    }

    public static final class LikedVideoItem {
        public final String videoId;
        public final String shopId;
        public final String shopName;
        public final String title;
        public final String caption;
        public final String videoPath;
        public final String thumbnailPath;
        public final long viewsCount;

        public LikedVideoItem(String videoId, String shopId, String shopName, String title,
                              String caption, String videoPath, String thumbnailPath, long viewsCount) {
            this.videoId = videoId;
            this.shopId = shopId;
            this.shopName = shopName;
            this.title = title;
            this.caption = caption;
            this.videoPath = videoPath;
            this.thumbnailPath = thumbnailPath;
            this.viewsCount = viewsCount;
        }
    }

    public interface LikedVideosCallback {
        void onSuccess(List<LikedVideoItem> videos);
        void onError(String message);
    }

    public static final class VideoCommentItem {
        public final String id;
        public final String authorName;
        public final String body;

        public VideoCommentItem(String id, String authorName, String body) {
            this.id = id;
            this.authorName = authorName;
            this.body = body;
        }
    }

    public interface VideoCommentsCallback {
        void onSuccess(List<VideoCommentItem> comments);
        void onError(String message);
    }

    private static String supabaseBase() {
        String url = BuildConfig.SUPABASE_URL;
        return url != null && url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private static String vercelBase() {
        String url = BuildConfig.API_BASE_URL;
        return url != null && url.endsWith("/") ? url.substring(0, url.length() - 1) : url;
    }

    private static final java.util.concurrent.atomic.AtomicBoolean SIGNUP_IN_FLIGHT =
            new java.util.concurrent.atomic.AtomicBoolean(false);
    private static volatile long lastSignUpAttemptAtMs = 0L;
    private static volatile String lastSignUpContact = "";

    public static void signUp(String contact, String password, String fullName, AuthCallback callback) {
        String trimmed = contact != null ? contact.trim() : "";
        boolean isEmail = android.util.Patterns.EMAIL_ADDRESS.matcher(trimmed).matches();
        String normalizedPhone = normalizeIndonesianPhone(trimmed);
        if (!isEmail && normalizedPhone == null) {
            MAIN.post(() -> callback.onError("Masukkan email atau nomor HP yang valid."));
            return;
        }
        String canonicalContact = isEmail ? trimmed.toLowerCase(java.util.Locale.ROOT) : normalizedPhone;
        long now = System.currentTimeMillis();
        if (!SIGNUP_IN_FLIGHT.compareAndSet(false, true)) {
            return;
        }
        if (canonicalContact.equals(lastSignUpContact) && (now - lastSignUpAttemptAtMs) < 3000L) {
            SIGNUP_IN_FLIGHT.set(false);
            MAIN.post(() -> callback.onError("Permintaan sedang diproses, mohon tunggu sebentar."));
            return;
        }
        lastSignUpContact = canonicalContact;
        lastSignUpAttemptAtMs = now;

        EXECUTOR.execute(() -> {
            try {
                JsonObject meta = new JsonObject();
                meta.addProperty("full_name", TextUtils.isEmpty(fullName) ? "Sobat Kriya" : fullName);

                JsonObject body = new JsonObject();
                body.addProperty(isEmail ? "email" : "phone", canonicalContact);
                body.addProperty("password", password);
                body.add("data", meta);

                Request req = new Request.Builder()
                        .url(supabaseBase() + "/auth/v1/signup")
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Content-Type", "application/json")
                        .post(RequestBody.create(body.toString(), JSON))
                        .build();

                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "";
                    if (!res.isSuccessful()) {
                        String msg = mapSupabaseAuthError(res.code(), raw, "Gagal mendaftar (" + res.code() + ")");
                        MAIN.post(() -> callback.onError(msg));
                        return;
                    }
                    AuthResult result = parseAuthResponse(raw, canonicalContact, fullName);
                    MAIN.post(() -> callback.onSuccess(result));
                }
            } catch (Exception e) {
                MAIN.post(() -> callback.onError("Koneksi gagal: " + safeMsg(e)));
            } finally {
                SIGNUP_IN_FLIGHT.set(false);
            }
        });
    }

    public static void signIn(String contact, String password, AuthCallback callback) {
        String trimmed = contact != null ? contact.trim() : "";
        boolean isEmail = android.util.Patterns.EMAIL_ADDRESS.matcher(trimmed).matches();
        String normalizedPhone = normalizeIndonesianPhone(trimmed);
        if (!isEmail && normalizedPhone == null) {
            MAIN.post(() -> callback.onError("Masukkan email atau nomor HP yang valid."));
            return;
        }
        String canonicalContact = isEmail ? trimmed.toLowerCase(java.util.Locale.ROOT) : normalizedPhone;

        EXECUTOR.execute(() -> {
            try {
                JsonObject body = new JsonObject();
                body.addProperty(isEmail ? "email" : "phone", canonicalContact);
                body.addProperty("password", password);

                Request req = new Request.Builder()
                        .url(supabaseBase() + "/auth/v1/token?grant_type=password")
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Content-Type", "application/json")
                        .post(RequestBody.create(body.toString(), JSON))
                        .build();

                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "";
                    if (!res.isSuccessful()) {
                        String msg = mapSupabaseAuthError(res.code(), raw, "Email/HP atau kata sandi salah (" + res.code() + ")");
                        MAIN.post(() -> callback.onError(msg));
                        return;
                    }
                    AuthResult result = parseAuthResponse(raw, canonicalContact, "");
                    MAIN.post(() -> callback.onSuccess(result));
                }
            } catch (Exception e) {
                MAIN.post(() -> callback.onError("Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    private static String normalizeIndonesianPhone(String raw) {
        if (TextUtils.isEmpty(raw)) return null;
        String digits = raw.replaceAll("[\\s\\-()]", "");
        if (digits.startsWith("08") && digits.length() >= 10 && digits.length() <= 15) {
            return "+62" + digits.substring(1);
        }
        if (digits.startsWith("628") && digits.length() >= 11 && digits.length() <= 15) {
            return "+" + digits;
        }
        if (digits.startsWith("+") && digits.substring(1).matches("\\d{9,15}")) {
            return digits;
        }
        return null;
    }

    public static void fetchMyShopsAndSync(String userId, String userEmail, String jwt,
                                           WarungKaRepository repo, ShopsCallback callback) {
        EXECUTOR.execute(() -> {
            try {
                String url = supabaseBase()
                        + "/rest/v1/shop_members?user_id=eq." + Uri.encode(userId)
                        + "&select=role,shops(*)";
                Request req = new Request.Builder()
                        .url(url)
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .get()
                        .build();

                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "[]";
                    if (!res.isSuccessful()) {
                        String msg = extractErrorMessage(raw, "Gagal memuat toko (" + res.code() + ")");
                        MAIN.post(() -> callback.onError(msg));
                        return;
                    }
                    List<Store> stores = new ArrayList<>();
                    JsonArray arr = JsonParser.parseString(raw).getAsJsonArray();
                    for (JsonElement el : arr) {
                        if (!el.isJsonObject()) continue;
                        JsonObject row = el.getAsJsonObject();
                        String role = getStr(row, "role", "owner");
                        JsonObject shop = row.has("shops") && row.get("shops").isJsonObject()
                                ? row.getAsJsonObject("shops") : null;
                        if (shop == null) continue;
                        Store s = mapShopJson(shop);
                        repo.upsertRemoteStore(
                                s.getId(), s.getName(), s.getCategory(), s.getDescription(),
                                s.getAddress(), s.getLatitude(), s.getLongitude(),
                                s.getDeliveryRadiusKm(), s.getOpenHours(), s.isOpen(),
                                s.getRating(), s.getFollowers(),
                                s.getAvatarUri(), s.getBannerUri()
                        );
                        repo.ensureShopMember(s.getId(), userEmail, role);
                        stores.add(s);
                    }
                    MAIN.post(() -> callback.onSuccess(stores));
                }
            } catch (Exception e) {
                MAIN.post(() -> callback.onError("Gagal mengambil data toko: " + safeMsg(e)));
            }
        });
    }

    private static final java.util.concurrent.atomic.AtomicBoolean CREATE_SHOP_IN_FLIGHT =
            new java.util.concurrent.atomic.AtomicBoolean(false);

    public static void createSellerShop(String userId, String userEmail, String jwt,
                                        String shopName, String category, String address,
                                        WarungKaRepository repo, CreateShopCallback callback) {
        if (TextUtils.isEmpty(jwt)) {
            MAIN.post(() -> callback.onError("Sesi autentikasi tidak ditemukan. Silakan masuk ulang."));
            return;
        }
        if (!CREATE_SHOP_IN_FLIGHT.compareAndSet(false, true)) {
            return;
        }
        EXECUTOR.execute(() -> {
            String base = vercelBase();
            if (base != null && base.endsWith("/api")) {
                base = base.substring(0, base.length() - 4);
            }
            String endpointUrl = base + "/api/shops/create";
            com.warungka.app.utils.AppLogger.d("SupabaseDataClient", "POST " + endpointUrl);

            try {
                JsonObject payload = new JsonObject();
                payload.addProperty("name", shopName);
                payload.addProperty("category", TextUtils.isEmpty(category) ? "Kriya Lokal" : category);
                payload.addProperty("address", TextUtils.isEmpty(address) ? "Tasikmalaya" : address);

                Request req = new Request.Builder()
                        .url(endpointUrl)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .addHeader("Content-Type", "application/json")
                        .post(RequestBody.create(payload.toString(), JSON))
                        .build();

                Store createdStore;
                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "";
                    if (!res.isSuccessful()) {
                        String msg = extractErrorMessage(raw, "Gagal membuat toko (" + res.code() + ")");
                        if (BuildConfig.DEBUG) {
                            msg = msg + "\n[DEBUG] POST " + endpointUrl + " -> HTTP " + res.code();
                        }
                        final String finalMsg = msg;
                        MAIN.post(() -> callback.onError(finalMsg));
                        return;
                    }
                    JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
                    JsonObject shopObj = obj.has("shop") && obj.get("shop").isJsonObject()
                            ? obj.getAsJsonObject("shop") : obj;
                    createdStore = mapShopJson(shopObj);
                }

                repo.upsertRemoteStore(
                        createdStore.getId(), createdStore.getName(), createdStore.getCategory(),
                        createdStore.getDescription(), createdStore.getAddress(),
                        createdStore.getLatitude(), createdStore.getLongitude(),
                        createdStore.getDeliveryRadiusKm(), createdStore.getOpenHours(),
                        createdStore.isOpen(), createdStore.getRating(), createdStore.getFollowers(),
                        createdStore.getAvatarUri(), createdStore.getBannerUri()
                );
                repo.ensureShopMember(createdStore.getId(), userEmail, "owner");

                MAIN.post(() -> callback.onSuccess(createdStore));
            } catch (Exception e) {
                MAIN.post(() -> callback.onError("Gagal membuat toko: " + safeMsg(e)));
            } finally {
                CREATE_SHOP_IN_FLIGHT.set(false);
            }
        });
    }

    public static void upsertProductToSupabase(String jwt, String shopId, String existingIdOrNull,
                                               String title, String description, long priceIdr,
                                               int stock, int lowStockThreshold, boolean isConsignment,
                                               double consignmentFeePct, String imageUrl,
                                               boolean isActive, InsertVideoCallback callback) {
        if (TextUtils.isEmpty(jwt)) {
            MAIN.post(() -> callback.onError("Sesi login mitra tidak ditemukan."));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                boolean isUuidUpdate = !TextUtils.isEmpty(existingIdOrNull) && !existingIdOrNull.startsWith("prod-");
                String url = isUuidUpdate
                        ? supabaseBase() + "/rest/v1/products?id=eq." + Uri.encode(existingIdOrNull)
                        : supabaseBase() + "/rest/v1/products";

                JsonObject payload = new JsonObject();
                payload.addProperty("shop_id", shopId);
                payload.addProperty("title", title);
                payload.addProperty("description", description != null ? description : "");
                payload.addProperty("price_idr", Math.max(100L, priceIdr));
                payload.addProperty("stock", Math.max(0, stock));
                payload.addProperty("low_stock_threshold", Math.max(0, lowStockThreshold));
                payload.addProperty("is_consignment", isConsignment);
                payload.addProperty("consignment_fee_pct", consignmentFeePct);
                payload.addProperty("image_path", imageUrl != null ? imageUrl : "");
                payload.addProperty("status", isActive ? "ACTIVE" : "ARCHIVED");

                Request.Builder rb = new Request.Builder()
                        .url(url)
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .addHeader("Content-Type", "application/json")
                        .addHeader("Prefer", "return=representation");

                RequestBody reqBody = RequestBody.create(payload.toString(), JSON);
                Request req = isUuidUpdate ? rb.patch(reqBody).build() : rb.post(reqBody).build();

                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "";
                    if (!res.isSuccessful()) {
                        String msg = extractErrorMessage(raw, "Gagal menyimpan produk (" + res.code() + ")");
                        if (BuildConfig.DEBUG) {
                            com.warungka.app.utils.AppLogger.w("ProductUpload",
                                    "[DEBUG] step=insert_product HTTP " + res.code() + " body=" + raw);
                            msg = msg + "\n[DEBUG] step=insert_product • HTTP " + res.code();
                        }
                        final String finalMsg = msg;
                        MAIN.post(() -> callback.onError(finalMsg));
                        return;
                    }
                    JsonArray arr = JsonParser.parseString(TextUtils.isEmpty(raw) ? "[]" : raw).getAsJsonArray();
                    if (arr.size() == 0) {
                        String rlsMsg = "Perubahan produk ditolak (0 baris diperbarui di public.products). "
                                + "Pastikan akun terdaftar di shop_members dan policy UPDATE public.products aktif.";
                        if (BuildConfig.DEBUG) {
                            rlsMsg += "\n[DEBUG] " + (isUuidUpdate ? "PATCH " : "POST ") + url + " -> HTTP " + res.code() + " body=[]";
                        }
                        com.warungka.app.utils.AppLogger.w("ProductUpload", rlsMsg);
                        final String finalRlsMsg = rlsMsg;
                        MAIN.post(() -> callback.onError(finalRlsMsg));
                        return;
                    }
                    JsonObject savedRow = arr.get(0).getAsJsonObject();
                    String id = getStr(savedRow, "id", existingIdOrNull);
                    if (BuildConfig.DEBUG) {
                        com.warungka.app.utils.AppLogger.d("ProductUpload",
                                "Saved product id=" + id + ", stock=" + getInt(savedRow, "stock", stock));
                    }
                    MAIN.post(() -> callback.onSuccess(id != null ? id : ""));
                }
            } catch (Exception e) {
                MAIN.post(() -> callback.onError("Gagal simpan produk: " + safeMsg(e)));
            }
        });
    }

    public static void fetchProductByIdFromSupabase(String jwtOrNull, String productId,
                                                    WarungKaRepository repo, SimpleCallback callback) {
        String prodUuid = normalizeUuidOrNull(productId);
        if (prodUuid == null || repo == null) {
            if (callback != null) MAIN.post(() -> callback.onComplete(false, "Invalid product id"));
            return;
        }
        String auth = !TextUtils.isEmpty(jwtOrNull) ? jwtOrNull : BuildConfig.SUPABASE_ANON_KEY;
        EXECUTOR.execute(() -> {
            try {
                String url = supabaseBase() + "/rest/v1/products?id=eq." + Uri.encode(prodUuid)
                        + "&select=*,shops(name)&limit=1";
                Request req = new Request.Builder()
                        .url(url)
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + auth)
                        .get()
                        .build();
                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "[]";
                    if (!res.isSuccessful()) {
                        if (callback != null) MAIN.post(() -> callback.onComplete(false, extractErrorMessage(raw, "HTTP " + res.code())));
                        return;
                    }
                    JsonArray arr = JsonParser.parseString(raw).getAsJsonArray();
                    if (arr.size() == 0) {
                        if (callback != null) MAIN.post(() -> callback.onComplete(false, "Produk tidak ditemukan"));
                        return;
                    }
                    JsonObject p = arr.get(0).getAsJsonObject();
                    String shopId = getStr(p, "shop_id", "");
                    String shopName = "Mitra WarungKa";
                    if (p.has("shops") && p.get("shops").isJsonObject()) {
                        shopName = getStr(p.getAsJsonObject("shops"), "name", shopName);
                    }
                    repo.upsertRemoteProduct(
                            getStr(p, "id", prodUuid),
                            shopId,
                            shopName,
                            getStr(p, "title", ""),
                            getStr(p, "sku", ""),
                            getStr(p, "description", ""),
                            getDouble(p, "price_idr", 0),
                            getInt(p, "stock", 0),
                            getInt(p, "low_stock_threshold", 5),
                            getBool(p, "is_consignment", false),
                            getDouble(p, "consignment_fee_pct", 0),
                            getStr(p, "image_path", ""),
                            "ACTIVE".equalsIgnoreCase(getStr(p, "status", "ACTIVE"))
                    );
                    if (callback != null) MAIN.post(() -> callback.onComplete(true, "OK"));
                }
            } catch (Exception e) {
                if (callback != null) MAIN.post(() -> callback.onComplete(false, safeMsg(e)));
            }
        });
    }

    public static void fetchShopById(String jwt, String shopId, WarungKaRepository repo, CreateShopCallback callback) {
        if (TextUtils.isEmpty(shopId)) {
            if (callback != null) MAIN.post(() -> callback.onError("shop_id kosong"));
            return;
        }
        String auth = !TextUtils.isEmpty(jwt) ? jwt : BuildConfig.SUPABASE_ANON_KEY;
        EXECUTOR.execute(() -> {
            try {
                String url = supabaseBase() + "/rest/v1/shops?id=eq." + Uri.encode(shopId) + "&select=*&limit=1";
                Request req = new Request.Builder()
                        .url(url)
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + auth)
                        .get()
                        .build();
                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "[]";
                    if (!res.isSuccessful()) {
                        if (callback != null) {
                            MAIN.post(() -> callback.onError(extractErrorMessage(raw, "Gagal memuat toko (" + res.code() + ")")));
                        }
                        return;
                    }
                    JsonArray arr = JsonParser.parseString(raw).getAsJsonArray();
                    if (arr.size() == 0) {
                        if (callback != null) MAIN.post(() -> callback.onError("Toko tidak ditemukan"));
                        return;
                    }
                    Store s = mapShopJson(arr.get(0).getAsJsonObject());
                    if (repo != null) {
                        repo.upsertRemoteStore(
                                s.getId(), s.getName(), s.getCategory(), s.getDescription(),
                                s.getAddress(), s.getLatitude(), s.getLongitude(),
                                s.getDeliveryRadiusKm(), s.getOpenHours(), s.isOpen(),
                                s.getRating(), s.getFollowers(),
                                s.getAvatarUri(), s.getBannerUri()
                        );
                    }
                    if (callback != null) MAIN.post(() -> callback.onSuccess(s));
                }
            } catch (Exception e) {
                if (callback != null) MAIN.post(() -> callback.onError("Gagal memuat toko: " + safeMsg(e)));
            }
        });
    }

    public static void updateShopProfile(String jwt, String shopId, String name, String category,
                                         String description, String address, double lat, double lng,
                                         String openHours, double radiusKm, boolean isOpen,
                                         String avatarPath, String bannerPath, SimpleCallback callback) {
        if (TextUtils.isEmpty(jwt)) {
            MAIN.post(() -> callback.onComplete(false, "Sesi login mitra tidak ditemukan. Silakan masuk ulang."));
            return;
        }
        EXECUTOR.execute(() -> {
            String url = supabaseBase() + "/rest/v1/shops?id=eq." + Uri.encode(shopId);
            com.warungka.app.utils.AppLogger.d("SupabaseDataClient", "PATCH " + url);
            try {
                JsonObject payload = new JsonObject();
                payload.addProperty("name", name);
                payload.addProperty("category", category);
                payload.addProperty("description", description != null ? description : "");
                payload.addProperty("address", address != null ? address : "");
                payload.addProperty("lat", lat);
                payload.addProperty("lng", lng);
                payload.addProperty("open_hours", openHours);
                payload.addProperty("delivery_radius_km", radiusKm);
                payload.addProperty("is_open", isOpen);
                if (!TextUtils.isEmpty(avatarPath)) {
                    payload.addProperty("avatar_path", avatarPath);
                }
                if (!TextUtils.isEmpty(bannerPath)) {
                    payload.addProperty("banner_path", bannerPath);
                }

                Request req = new Request.Builder()
                        .url(url)
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .addHeader("Content-Type", "application/json")
                        .addHeader("Prefer", "return=representation")
                        .patch(RequestBody.create(payload.toString(), JSON))
                        .build();

                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "";
                    if (!res.isSuccessful()) {
                        String msg = extractErrorMessage(raw, "Gagal memperbarui profil toko (" + res.code() + ")");
                        if (BuildConfig.DEBUG) {
                            String snippet = raw.length() > 160 ? raw.substring(0, 160) : raw;
                            msg = msg + "\n[DEBUG] PATCH " + url + " -> HTTP " + res.code()
                                    + (snippet.isEmpty() ? "" : " • " + snippet);
                        }
                        final String finalMsg = msg;
                        MAIN.post(() -> callback.onComplete(false, finalMsg));
                        return;
                    }
                    JsonArray updatedRows = JsonParser.parseString(
                            TextUtils.isEmpty(raw) ? "[]" : raw).getAsJsonArray();
                    if (updatedRows.size() == 0) {
                        String rlsMsg = "Perubahan profil toko ditolak (0 baris diperbarui di public.shops). "
                                + "Pastikan akun terdaftar di shop_members dan policy UPDATE public.shops aktif.";
                        if (BuildConfig.DEBUG) {
                            rlsMsg = rlsMsg + "\n[DEBUG] PATCH " + url + " -> HTTP " + res.code() + " body=[]";
                        }
                        com.warungka.app.utils.AppLogger.w("SupabaseDataClient", rlsMsg);
                        final String finalRlsMsg = rlsMsg;
                        MAIN.post(() -> callback.onComplete(false, finalRlsMsg));
                        return;
                    }
                    JsonObject updatedShop = updatedRows.get(0).getAsJsonObject();
                    com.warungka.app.utils.AppLogger.d("SupabaseDataClient",
                            "PATCH shops OK -> avatar_path=" + getStr(updatedShop, "avatar_path", "")
                                    + ", banner_path=" + getStr(updatedShop, "banner_path", ""));
                    MAIN.post(() -> callback.onComplete(true, "Profil toko diperbarui di Supabase"));
                }
            } catch (Exception e) {
                MAIN.post(() -> callback.onComplete(false, "Gagal memperbarui toko: " + safeMsg(e)));
            }
        });
    }

    private static volatile long lastCatalogSyncAtMs = 0L;

    public static void syncPublicCatalog(WarungKaRepository repo, String jwtOrNull, SimpleCallback callback) {
        long now = System.currentTimeMillis();
        if (now - lastCatalogSyncAtMs < 15_000L) {
            if (callback != null) MAIN.post(() -> callback.onComplete(true, "Cached"));
            return;
        }
        lastCatalogSyncAtMs = now;

        EXECUTOR.execute(() -> {
            try {
                // Prefer Vercel Edge CDN cached endpoint (/api/catalog/public) to offload Supabase
                Request cdnReq = new Request.Builder()
                        .url(vercelBaseNormalized() + "/api/catalog/public")
                        .get()
                        .build();

                try (Response cdnRes = HTTP.newCall(cdnReq).execute()) {
                    if (cdnRes.isSuccessful() && cdnRes.body() != null) {
                        JsonObject root = JsonParser.parseString(cdnRes.body().string()).getAsJsonObject();
                        JsonArray shopsArr = root.has("shops") && root.get("shops").isJsonArray()
                                ? root.getAsJsonArray("shops") : new JsonArray();
                        JsonArray prodsArr = root.has("products") && root.get("products").isJsonArray()
                                ? root.getAsJsonArray("products") : new JsonArray();
                        JsonArray vidsArr = root.has("videos") && root.get("videos").isJsonArray()
                                ? root.getAsJsonArray("videos") : new JsonArray();
                        JsonArray vouchersArr = root.has("vouchers") && root.get("vouchers").isJsonArray()
                                ? root.getAsJsonArray("vouchers") : new JsonArray();
                        applyCatalogArrays(repo, shopsArr, prodsArr, vidsArr, vouchersArr);
                        if (callback != null) MAIN.post(() -> callback.onComplete(true, "CDN Synced"));
                        return;
                    }
                }
            } catch (Exception ignored) {
                // Fall back to direct Supabase PostgREST if CDN route is not yet deployed
            }

            String auth = !TextUtils.isEmpty(jwtOrNull) ? jwtOrNull : BuildConfig.SUPABASE_ANON_KEY;
            try {
                JsonArray shopsArr = new JsonArray();
                JsonArray prodsArr = new JsonArray();
                JsonArray vidsArr = new JsonArray();
                JsonArray vouchersArr = new JsonArray();

                Request shopsReq = new Request.Builder()
                        .url(supabaseBase() + "/rest/v1/shops?is_open=eq.true&select=*")
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + auth)
                        .get()
                        .build();
                try (Response r = HTTP.newCall(shopsReq).execute()) {
                    if (r.isSuccessful() && r.body() != null) {
                        shopsArr = JsonParser.parseString(r.body().string()).getAsJsonArray();
                    }
                }

                Request prodReq = new Request.Builder()
                        .url(supabaseBase() + "/rest/v1/products?status=eq.ACTIVE&select=*")
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + auth)
                        .get()
                        .build();
                try (Response r = HTTP.newCall(prodReq).execute()) {
                    if (r.isSuccessful() && r.body() != null) {
                        prodsArr = JsonParser.parseString(r.body().string()).getAsJsonArray();
                    }
                }

                Request vidReq = new Request.Builder()
                        .url(supabaseBase() + "/rest/v1/seller_videos?status=eq.PUBLISHED&select=*&order=created_at.desc")
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + auth)
                        .get()
                        .build();
                try (Response r = HTTP.newCall(vidReq).execute()) {
                    if (r.isSuccessful() && r.body() != null) {
                        vidsArr = JsonParser.parseString(r.body().string()).getAsJsonArray();
                    }
                }

                Request voucherReq = new Request.Builder()
                        .url(supabaseBase() + "/rest/v1/store_vouchers?is_active=eq.true&select=*&order=created_at.desc")
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + auth)
                        .get()
                        .build();
                try (Response r = HTTP.newCall(voucherReq).execute()) {
                    if (r.isSuccessful() && r.body() != null) {
                        vouchersArr = JsonParser.parseString(r.body().string()).getAsJsonArray();
                    }
                }

                applyCatalogArrays(repo, shopsArr, prodsArr, vidsArr, vouchersArr);
                if (callback != null) MAIN.post(() -> callback.onComplete(true, "Synced"));
            } catch (Exception e) {
                if (callback != null) MAIN.post(() -> callback.onComplete(false, safeMsg(e)));
            }
        });
    }

    private static void applyCatalogArrays(WarungKaRepository repo, JsonArray shopsArr,
                                           JsonArray prodsArr, JsonArray vidsArr,
                                           JsonArray vouchersArr) {
        Map<String, String> shopNames = new HashMap<>();
        Map<String, String> shopAvatars = new HashMap<>();
        java.util.Set<String> validStoreIds = new java.util.HashSet<>();
        java.util.Set<String> validProductIds = new java.util.HashSet<>();
        for (JsonElement el : shopsArr) {
            if (!el.isJsonObject()) continue;
            Store s = mapShopJson(el.getAsJsonObject());
            if (!TextUtils.isEmpty(s.getId())) validStoreIds.add(s.getId());
            shopNames.put(s.getId(), s.getName());
            shopAvatars.put(s.getId(), s.getAvatarUri());
            repo.upsertRemoteStore(
                    s.getId(), s.getName(), s.getCategory(), s.getDescription(),
                    s.getAddress(), s.getLatitude(), s.getLongitude(),
                    s.getDeliveryRadiusKm(), s.getOpenHours(), s.isOpen(),
                    s.getRating(), s.getFollowers(),
                    s.getAvatarUri(), s.getBannerUri()
            );
        }
        for (JsonElement el : prodsArr) {
            if (!el.isJsonObject()) continue;
            JsonObject p = el.getAsJsonObject();
            String pid = getStr(p, "id", "");
            if (!TextUtils.isEmpty(pid)) validProductIds.add(pid);
            String shopId = getStr(p, "shop_id", "");
            repo.upsertRemoteProduct(
                    pid,
                    shopId,
                    shopNames.getOrDefault(shopId, "Mitra WarungKa"),
                    getStr(p, "title", ""),
                    getStr(p, "sku", ""),
                    getStr(p, "description", ""),
                    getDouble(p, "price_idr", 0),
                    getInt(p, "stock", 0),
                    getInt(p, "low_stock_threshold", 5),
                    getBool(p, "is_consignment", false),
                    getDouble(p, "consignment_fee_pct", 0),
                    getStr(p, "image_path", ""),
                    "ACTIVE".equalsIgnoreCase(getStr(p, "status", "ACTIVE"))
            );
        }
        repo.pruneCatalogToRemoteIds(validStoreIds, validProductIds);
        for (JsonElement el : vidsArr) {
            if (!el.isJsonObject()) continue;
            JsonObject v = el.getAsJsonObject();
            String vidShopId = getStr(v, "shop_id", "");
            repo.upsertRemoteVideo(
                    getStr(v, "id", ""),
                    vidShopId,
                    getStr(v, "title", "Video Karya"),
                    getStr(v, "caption", ""),
                    getStr(v, "video_path", ""),
                    getStr(v, "thumbnail_path", ""),
                    getStr(v, "status", "PUBLISHED"),
                    getLong(v, "views_count", 0),
                    shopNames.getOrDefault(vidShopId, "Mitra WarungKa"),
                    shopAvatars.getOrDefault(vidShopId, "")
            );
        }
        applyVoucherArray(repo, vouchersArr);
    }

    private static void applyVoucherArray(WarungKaRepository repo, JsonArray vouchersArr) {
        if (repo == null || vouchersArr == null) return;
        for (JsonElement el : vouchersArr) {
            if (!el.isJsonObject()) continue;
            JsonObject vo = el.getAsJsonObject();
            repo.upsertRemoteStoreVoucher(
                    getStr(vo, "id", ""),
                    getStr(vo, "shop_id", ""),
                    getStr(vo, "code", ""),
                    getStr(vo, "title", "Voucher Toko"),
                    getDouble(vo, "discount_idr", 0),
                    getDouble(vo, "min_spend_idr", 0),
                    getInt(vo, "quota", 50),
                    getInt(vo, "used_count", 0),
                    parseIsoTimestampMs(getStr(vo, "expires_at", "")),
                    getStr(vo, "category", "Voucher Toko"),
                    getBool(vo, "is_active", true)
            );
        }
    }

    public static void uploadFileViaVercelSignedUrl(Context context, String shopId, String bucket,
                                                    Uri uri, String fileExt, String contentType,
                                                    String jwt, UploadCallback callback) {
        EXECUTOR.execute(() -> {
            try {
                JsonObject reqBody = new JsonObject();
                reqBody.addProperty("shop_id", shopId);
                reqBody.addProperty("bucket", bucket);
                reqBody.addProperty("file_ext", fileExt);
                reqBody.addProperty("content_type", contentType);

                Request signReq = new Request.Builder()
                        .url(vercelBaseNormalized() + "/api/storage/signed-upload")
                        .addHeader("Authorization", "Bearer " + jwt)
                        .addHeader("Content-Type", "application/json")
                        .post(RequestBody.create(reqBody.toString(), JSON))
                        .build();

                String signedUrl;
                String publicUrl;
                String path;
                try (Response signRes = HTTP.newCall(signReq).execute()) {
                    String raw = signRes.body() != null ? signRes.body().string() : "";
                    if (!signRes.isSuccessful()) {
                        String msg = extractErrorMessage(raw, "Gagal meminta URL upload (" + signRes.code() + ")");
                        if (BuildConfig.DEBUG) {
                            com.warungka.app.utils.AppLogger.w("StorageUpload",
                                    "[DEBUG] step=upload_storage(signed_url) HTTP " + signRes.code() + " body=" + raw);
                            msg = msg + "\n[DEBUG] step=upload_storage • HTTP " + signRes.code();
                        }
                        final String finalMsg = msg;
                        MAIN.post(() -> callback.onError(finalMsg));
                        return;
                    }
                    JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
                    signedUrl = getStr(obj, "signed_url", "");
                    publicUrl = getStr(obj, "public_url", "");
                    path = getStr(obj, "path", "");
                    if (TextUtils.isEmpty(signedUrl)) {
                        MAIN.post(() -> callback.onError("Signed URL tidak valid"));
                        return;
                    }
                }

                byte[] bytes = (contentType != null && contentType.startsWith("image/"))
                        ? readCompressedImageOrRaw(context, uri)
                        : readBytesFromUri(context, uri);
                if (bytes == null || bytes.length == 0) {
                    String err = "File kosong atau tidak dapat dibaca";
                    if (BuildConfig.DEBUG) {
                        com.warungka.app.utils.AppLogger.w("StorageUpload", "[DEBUG] step=compress empty bytes for uri=" + uri);
                        err += "\n[DEBUG] step=compress • empty/unreadable Uri";
                    }
                    final String finalErr = err;
                    MAIN.post(() -> callback.onError(finalErr));
                    return;
                }

                Request putReq = new Request.Builder()
                        .url(signedUrl)
                        .addHeader("Content-Type", contentType)
                        .put(RequestBody.create(bytes, MediaType.get(contentType)))
                        .build();

                try (Response putRes = HTTP.newCall(putReq).execute()) {
                    if (!putRes.isSuccessful()) {
                        String putRaw = putRes.body() != null ? putRes.body().string() : "";
                        String err = "Gagal mengunggah file ke Storage (" + putRes.code() + ")";
                        if (BuildConfig.DEBUG) {
                            com.warungka.app.utils.AppLogger.w("StorageUpload",
                                    "[DEBUG] step=upload_storage(put) HTTP " + putRes.code() + " body=" + putRaw);
                            err += "\n[DEBUG] step=upload_storage • HTTP " + putRes.code();
                        }
                        final String finalErr = err;
                        MAIN.post(() -> callback.onError(finalErr));
                        return;
                    }
                }

                UploadResult result = new UploadResult(publicUrl, path);
                MAIN.post(() -> callback.onSuccess(result));
            } catch (Throwable e) {
                String err = "Upload gagal: " + (e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName());
                if (BuildConfig.DEBUG) {
                    com.warungka.app.utils.AppLogger.e("StorageUpload", "[DEBUG] step=compress/upload_storage exception", e);
                    err += "\n[DEBUG] step=upload_storage • " + e.getClass().getSimpleName();
                }
                final String finalErr = err;
                MAIN.post(() -> callback.onError(finalErr));
            }
        });
    }

    private static byte[] readCompressedImageOrRaw(Context context, Uri uri) {
        try {
            android.graphics.BitmapFactory.Options bounds = new android.graphics.BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            try (InputStream is = context.getContentResolver().openInputStream(uri)) {
                if (is != null) android.graphics.BitmapFactory.decodeStream(is, null, bounds);
            }
            int sample = 1;
            int maxDim = 1280;
            while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
                sample *= 2;
            }
            android.graphics.BitmapFactory.Options opts = new android.graphics.BitmapFactory.Options();
            opts.inSampleSize = Math.max(1, sample);
            android.graphics.Bitmap bmp = null;
            try (InputStream is2 = context.getContentResolver().openInputStream(uri)) {
                if (is2 != null) bmp = android.graphics.BitmapFactory.decodeStream(is2, null, opts);
            }
            if (bmp != null) {
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, baos);
                bmp.recycle();
                return baos.toByteArray();
            }
        } catch (Throwable ignored) {
        }
        try {
            return readBytesFromUri(context, uri);
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void insertSellerVideoRecord(String jwt, String shopId, String title,
                                               String caption, String videoUrl, String thumbUrl,
                                               String status, InsertVideoCallback callback) {
        EXECUTOR.execute(() -> {
            try {
                JsonObject payload = new JsonObject();
                payload.addProperty("shop_id", shopId);
                payload.addProperty("title", title);
                payload.addProperty("caption", caption != null ? caption : "");
                payload.addProperty("video_path", videoUrl);
                payload.addProperty("thumbnail_path", thumbUrl != null ? thumbUrl : "");
                payload.addProperty("status", status != null ? status : "PUBLISHED");

                Request req = new Request.Builder()
                        .url(supabaseBase() + "/rest/v1/seller_videos")
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .addHeader("Content-Type", "application/json")
                        .addHeader("Prefer", "return=representation")
                        .post(RequestBody.create(payload.toString(), JSON))
                        .build();

                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "";
                    if (!res.isSuccessful()) {
                        String msg = extractErrorMessage(raw, "Gagal menyimpan metadata video (" + res.code() + ")");
                        MAIN.post(() -> callback.onError(msg));
                        return;
                    }
                    JsonArray arr = JsonParser.parseString(raw).getAsJsonArray();
                    String id = arr.size() > 0 ? getStr(arr.get(0).getAsJsonObject(), "id", "") : "";
                    MAIN.post(() -> callback.onSuccess(id));
                }
            } catch (Exception e) {
                MAIN.post(() -> callback.onError("Gagal simpan video: " + safeMsg(e)));
            }
        });
    }

    public static void fetchFollowedShops(String userId, String jwt, ShopsCallback callback) {
        EXECUTOR.execute(() -> {
            if (TextUtils.isEmpty(userId) || TextUtils.isEmpty(jwt)) {
                MAIN.post(() -> callback.onError("Silakan login terlebih dahulu untuk melihat galeri diikuti."));
                return;
            }
            try {
                String url = supabaseBase()
                        + "/rest/v1/shop_followers?user_id=eq." + Uri.encode(userId)
                        + "&select=created_at,shops(*)&order=created_at.desc";
                Request req = new Request.Builder()
                        .url(url)
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .get()
                        .build();

                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "[]";
                    if (!res.isSuccessful()) {
                        String msg = extractErrorMessage(raw, "Gagal memuat galeri diikuti (" + res.code() + ")");
                        MAIN.post(() -> callback.onError(msg));
                        return;
                    }
                    List<Store> stores = new ArrayList<>();
                    JsonArray arr = JsonParser.parseString(raw).getAsJsonArray();
                    for (JsonElement el : arr) {
                        if (!el.isJsonObject()) continue;
                        JsonObject row = el.getAsJsonObject();
                        JsonObject shop = row.has("shops") && row.get("shops").isJsonObject()
                                ? row.getAsJsonObject("shops") : null;
                        if (shop == null) continue;
                        Store s = mapShopJson(shop);
                        s.setFollowed(true);
                        stores.add(s);
                    }
                    MAIN.post(() -> callback.onSuccess(stores));
                }
            } catch (Exception e) {
                MAIN.post(() -> callback.onError("Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    public static void unfollowShop(String userId, String shopId, String jwt, SimpleCallback callback) {
        EXECUTOR.execute(() -> {
            if (TextUtils.isEmpty(userId) || TextUtils.isEmpty(jwt)) {
                MAIN.post(() -> callback.onComplete(false, "Sesi login tidak ditemukan"));
                return;
            }
            try {
                String url = supabaseBase()
                        + "/rest/v1/shop_followers?user_id=eq." + Uri.encode(userId)
                        + "&shop_id=eq." + Uri.encode(shopId);
                Request req = new Request.Builder()
                        .url(url)
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .delete()
                        .build();
                try (Response res = HTTP.newCall(req).execute()) {
                    if (!res.isSuccessful()) {
                        String raw = res.body() != null ? res.body().string() : "";
                        String msg = extractErrorMessage(raw, "Gagal batal mengikuti (" + res.code() + ")");
                        MAIN.post(() -> callback.onComplete(false, msg));
                        return;
                    }
                    MAIN.post(() -> callback.onComplete(true, "Batal mengikuti toko"));
                }
            } catch (Exception e) {
                MAIN.post(() -> callback.onComplete(false, "Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    public static void followShop(String userId, String shopId, String jwt, SimpleCallback callback) {
        EXECUTOR.execute(() -> {
            if (TextUtils.isEmpty(userId) || TextUtils.isEmpty(jwt) || TextUtils.isEmpty(shopId)) {
                MAIN.post(() -> callback.onComplete(false, "Silakan login terlebih dahulu untuk mengikuti toko"));
                return;
            }
            try {
                JsonObject body = new JsonObject();
                body.addProperty("user_id", userId);
                body.addProperty("shop_id", shopId);
                Request req = new Request.Builder()
                        .url(supabaseBase() + "/rest/v1/shop_followers?on_conflict=user_id,shop_id")
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .addHeader("Content-Type", "application/json")
                        .addHeader("Prefer", "resolution=merge-duplicates")
                        .post(RequestBody.create(body.toString(), JSON))
                        .build();
                try (Response res = HTTP.newCall(req).execute()) {
                    if (!res.isSuccessful()) {
                        String raw = res.body() != null ? res.body().string() : "";
                        MAIN.post(() -> callback.onComplete(false, extractErrorMessage(raw, "Gagal mengikuti toko (" + res.code() + ")")));
                        return;
                    }
                    MAIN.post(() -> callback.onComplete(true, "Berhasil mengikuti toko"));
                }
            } catch (Exception e) {
                MAIN.post(() -> callback.onComplete(false, "Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    public static void checkShopFollowed(String userId, String shopId, String jwt, SimpleCallback callback) {
        if (TextUtils.isEmpty(userId) || TextUtils.isEmpty(jwt) || TextUtils.isEmpty(shopId)) {
            if (callback != null) MAIN.post(() -> callback.onComplete(false, "No session"));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                String url = supabaseBase() + "/rest/v1/shop_followers?user_id=eq." + Uri.encode(userId)
                        + "&shop_id=eq." + Uri.encode(shopId) + "&select=shop_id&limit=1";
                Request req = new Request.Builder()
                        .url(url)
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .get()
                        .build();
                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "[]";
                    if (!res.isSuccessful()) {
                        if (callback != null) MAIN.post(() -> callback.onComplete(false, "HTTP " + res.code()));
                        return;
                    }
                    JsonArray arr = JsonParser.parseString(raw).getAsJsonArray();
                    boolean followed = arr.size() > 0;
                    if (callback != null) MAIN.post(() -> callback.onComplete(followed, followed ? "FOLLOWED" : "NOT_FOLLOWED"));
                }
            } catch (Exception e) {
                if (callback != null) MAIN.post(() -> callback.onComplete(false, safeMsg(e)));
            }
        });
    }

    public static void fetchVideoSocialStates(String userIdOrNull, String jwtOrNull,
                                              List<String> videoIds, WarungKaRepository repo,
                                              SimpleCallback callback) {
        if (videoIds == null || videoIds.isEmpty() || repo == null) {
            if (callback != null) MAIN.post(() -> callback.onComplete(true, "Empty"));
            return;
        }
        EXECUTOR.execute(() -> {
            String auth = !TextUtils.isEmpty(jwtOrNull) ? jwtOrNull : BuildConfig.SUPABASE_ANON_KEY;
            try {
                List<String> uuids = new ArrayList<>();
                for (String id : videoIds) {
                    String u = normalizeUuidOrNull(id);
                    if (u != null) uuids.add(u);
                }
                if (!uuids.isEmpty()) {
                    String inFilter = "(" + TextUtils.join(",", uuids) + ")";
                    Map<String, Integer> likesMap = new HashMap<>();
                    Map<String, Integer> commentsMap = new HashMap<>();
                    java.util.Set<String> likedSet = new java.util.HashSet<>();

                    Request likesReq = new Request.Builder()
                            .url(supabaseBase() + "/rest/v1/video_likes?video_id=in." + Uri.encode(inFilter) + "&select=video_id,user_id")
                            .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                            .addHeader("Authorization", "Bearer " + auth)
                            .get()
                            .build();
                    try (Response r = HTTP.newCall(likesReq).execute()) {
                        if (r.isSuccessful() && r.body() != null) {
                            JsonArray arr = JsonParser.parseString(r.body().string()).getAsJsonArray();
                            for (JsonElement el : arr) {
                                if (!el.isJsonObject()) continue;
                                JsonObject o = el.getAsJsonObject();
                                String vid = getStr(o, "video_id", "");
                                String uid = getStr(o, "user_id", "");
                                likesMap.put(vid, likesMap.getOrDefault(vid, 0) + 1);
                                if (!TextUtils.isEmpty(userIdOrNull) && userIdOrNull.equals(uid)) {
                                    likedSet.add(vid);
                                }
                            }
                        }
                    }

                    Request commentsReq = new Request.Builder()
                            .url(supabaseBase() + "/rest/v1/video_comments?video_id=in." + Uri.encode(inFilter) + "&select=video_id")
                            .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                            .addHeader("Authorization", "Bearer " + auth)
                            .get()
                            .build();
                    try (Response r = HTTP.newCall(commentsReq).execute()) {
                        if (r.isSuccessful() && r.body() != null) {
                            JsonArray arr = JsonParser.parseString(r.body().string()).getAsJsonArray();
                            for (JsonElement el : arr) {
                                if (!el.isJsonObject()) continue;
                                String vid = getStr(el.getAsJsonObject(), "video_id", "");
                                commentsMap.put(vid, commentsMap.getOrDefault(vid, 0) + 1);
                            }
                        }
                    }

                    for (String vid : uuids) {
                        repo.saveVideoSocialState(
                                vid,
                                likesMap.getOrDefault(vid, 0),
                                commentsMap.getOrDefault(vid, 0),
                                likedSet.contains(vid)
                        );
                    }
                }

                if (!TextUtils.isEmpty(userIdOrNull) && !TextUtils.isEmpty(jwtOrNull)) {
                    Request followReq = new Request.Builder()
                            .url(supabaseBase() + "/rest/v1/shop_followers?user_id=eq." + Uri.encode(userIdOrNull) + "&select=shop_id")
                            .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                            .addHeader("Authorization", "Bearer " + jwtOrNull)
                            .get()
                            .build();
                    try (Response r = HTTP.newCall(followReq).execute()) {
                        if (r.isSuccessful() && r.body() != null) {
                            JsonArray arr = JsonParser.parseString(r.body().string()).getAsJsonArray();
                            for (JsonElement el : arr) {
                                if (!el.isJsonObject()) continue;
                                String sid = getStr(el.getAsJsonObject(), "shop_id", "");
                                if (!TextUtils.isEmpty(sid)) repo.setStoreFollowedLocal(sid, true);
                            }
                        }
                    }
                }

                if (callback != null) MAIN.post(() -> callback.onComplete(true, "OK"));
            } catch (Exception e) {
                if (callback != null) MAIN.post(() -> callback.onComplete(false, safeMsg(e)));
            }
        });
    }

    public static void likeVideo(String userId, String videoId, String jwt, SimpleCallback callback) {
        String uuid = normalizeUuidOrNull(videoId);
        if (uuid == null) {
            MAIN.post(() -> callback.onComplete(false, "Video lokal belum tersinkron ke server."));
            return;
        }
        EXECUTOR.execute(() -> {
            if (TextUtils.isEmpty(userId) || TextUtils.isEmpty(jwt)) {
                MAIN.post(() -> callback.onComplete(false, "Silakan masuk akun untuk menyukai video"));
                return;
            }
            try {
                JsonObject payload = new JsonObject();
                payload.addProperty("video_id", uuid);
                payload.addProperty("user_id", userId);

                Request req = new Request.Builder()
                        .url(supabaseBase() + "/rest/v1/video_likes")
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .addHeader("Content-Type", "application/json")
                        .addHeader("Prefer", "resolution=ignore-duplicates")
                        .post(RequestBody.create(payload.toString(), JSON))
                        .build();
                try (Response res = HTTP.newCall(req).execute()) {
                    if (!res.isSuccessful()) {
                        String raw = res.body() != null ? res.body().string() : "";
                        MAIN.post(() -> callback.onComplete(false, extractErrorMessage(raw, "Gagal menyukai (" + res.code() + ")")));
                        return;
                    }
                    MAIN.post(() -> callback.onComplete(true, "Disukai"));
                }
            } catch (Exception e) {
                MAIN.post(() -> callback.onComplete(false, "Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    private static final java.util.regex.Pattern UUID_REGEX =
            java.util.regex.Pattern.compile("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    public static String normalizeUuidOrNull(String rawId) {
        if (TextUtils.isEmpty(rawId)) return null;
        String cleaned = rawId.trim();
        if (cleaned.startsWith("vid-")) {
            cleaned = cleaned.substring(4);
        }
        return UUID_REGEX.matcher(cleaned).matches() ? cleaned.toLowerCase(java.util.Locale.ROOT) : null;
    }

    public static void incrementVideoViews(String videoId, SimpleCallback callback) {
        String uuid = normalizeUuidOrNull(videoId);
        if (uuid == null) {
            if (callback != null) MAIN.post(() -> callback.onComplete(true, "Local demo video"));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                JsonObject payload = new JsonObject();
                payload.addProperty("p_video_id", uuid);
                Request req = new Request.Builder()
                        .url(supabaseBase() + "/rest/v1/rpc/increment_video_views")
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Content-Type", "application/json")
                        .post(RequestBody.create(payload.toString(), JSON))
                        .build();
                try (Response res = HTTP.newCall(req).execute()) {
                    if (callback != null) {
                        boolean ok = res.isSuccessful();
                        MAIN.post(() -> callback.onComplete(ok, ok ? "OK" : "HTTP " + res.code()));
                    }
                }
            } catch (Exception e) {
                if (callback != null) MAIN.post(() -> callback.onComplete(false, safeMsg(e)));
            }
        });
    }

    public static void fetchVideoComments(String videoId, VideoCommentsCallback callback) {
        String uuid = normalizeUuidOrNull(videoId);
        if (uuid == null) {
            MAIN.post(() -> callback.onSuccess(new ArrayList<>()));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                String url = supabaseBase()
                        + "/rest/v1/video_comments?video_id=eq." + Uri.encode(uuid)
                        + "&select=id,author_name,body&order=created_at.asc";
                Request req = new Request.Builder()
                        .url(url)
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + BuildConfig.SUPABASE_ANON_KEY)
                        .get()
                        .build();
                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "[]";
                    if (!res.isSuccessful()) {
                        MAIN.post(() -> callback.onError(extractErrorMessage(raw, "Gagal memuat komentar (" + res.code() + ")")));
                        return;
                    }
                    List<VideoCommentItem> list = new ArrayList<>();
                    JsonArray arr = JsonParser.parseString(raw).getAsJsonArray();
                    for (JsonElement el : arr) {
                        if (!el.isJsonObject()) continue;
                        JsonObject o = el.getAsJsonObject();
                        list.add(new VideoCommentItem(
                                getStr(o, "id", ""),
                                getStr(o, "author_name", "Sobat Kriya"),
                                getStr(o, "body", "")
                        ));
                    }
                    MAIN.post(() -> callback.onSuccess(list));
                }
            } catch (Exception e) {
                MAIN.post(() -> callback.onError("Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    public static void postVideoComment(String jwt, String videoId, String userId,
                                        String authorName, String body, SimpleCallback callback) {
        String uuid = normalizeUuidOrNull(videoId);
        if (uuid == null) {
            MAIN.post(() -> callback.onComplete(false, "Video demo lokal belum tersinkron ke Supabase."));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                // Pre-check FK target (public.seller_videos.id) before inserting into video_comments
                Request checkReq = new Request.Builder()
                        .url(supabaseBase() + "/rest/v1/seller_videos?id=eq." + Uri.encode(uuid) + "&select=id&limit=1")
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .get()
                        .build();
                try (Response checkRes = HTTP.newCall(checkReq).execute()) {
                    String checkRaw = checkRes.body() != null ? checkRes.body().string() : "[]";
                    if (checkRes.isSuccessful()) {
                        JsonArray checkArr = JsonParser.parseString(checkRaw).getAsJsonArray();
                        if (checkArr.size() == 0) {
                            if (BuildConfig.DEBUG) {
                                com.warungka.app.utils.AppLogger.w("VideoComments",
                                        "FK pre-check failed: video_id=" + uuid + " not found in seller_videos (video_comments_video_id_fkey)");
                            }
                            String msg = "Video belum terdaftar di server sehingga komentar tidak dapat disimpan ke Supabase.";
                            if (BuildConfig.DEBUG) {
                                msg += "\n[DEBUG] video_id=" + uuid + " • FK: video_comments_video_id_fkey";
                            }
                            final String finalMsg = msg;
                            MAIN.post(() -> callback.onComplete(false, finalMsg));
                            return;
                        }
                    }
                }

                JsonObject payload = new JsonObject();
                payload.addProperty("video_id", uuid);
                payload.addProperty("user_id", userId);
                payload.addProperty("author_name", TextUtils.isEmpty(authorName) ? "Sobat Kriya" : authorName);
                payload.addProperty("body", body);

                Request req = new Request.Builder()
                        .url(supabaseBase() + "/rest/v1/video_comments")
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .addHeader("Content-Type", "application/json")
                        .post(RequestBody.create(payload.toString(), JSON))
                        .build();
                try (Response res = HTTP.newCall(req).execute()) {
                    if (!res.isSuccessful()) {
                        String raw = res.body() != null ? res.body().string() : "";
                        String lower = raw.toLowerCase(java.util.Locale.ROOT);
                        if (BuildConfig.DEBUG) {
                            com.warungka.app.utils.AppLogger.e("VideoComments",
                                    "POST video_comments failed (" + res.code() + ") video_id=" + uuid + " body=" + raw, null);
                        }
                        String msg;
                        if (lower.contains("foreign key") || lower.contains("23503") || lower.contains("video_comments_video_id_fkey")) {
                            msg = "Video belum terdaftar di tabel seller_videos, komentar tidak dapat disimpan.";
                            if (BuildConfig.DEBUG) {
                                msg += "\n[DEBUG] video_id=" + uuid + " • FK: video_comments_video_id_fkey";
                            }
                        } else {
                            msg = extractErrorMessage(raw, "Gagal mengirim komentar (" + res.code() + ")");
                        }
                        final String finalMsg = msg;
                        MAIN.post(() -> callback.onComplete(false, finalMsg));
                        return;
                    }
                    MAIN.post(() -> callback.onComplete(true, "Komentar terkirim"));
                }
            } catch (Exception e) {
                MAIN.post(() -> callback.onComplete(false, "Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    public static void fetchLikedVideos(String userId, String jwt, LikedVideosCallback callback) {
        EXECUTOR.execute(() -> {
            if (TextUtils.isEmpty(userId) || TextUtils.isEmpty(jwt)) {
                MAIN.post(() -> callback.onError("Silakan login terlebih dahulu untuk melihat video disukai."));
                return;
            }
            try {
                String url = supabaseBase()
                        + "/rest/v1/video_likes?user_id=eq." + Uri.encode(userId)
                        + "&select=created_at,seller_videos(*,shops(name))&order=created_at.desc";
                Request req = new Request.Builder()
                        .url(url)
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .get()
                        .build();

                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "[]";
                    if (!res.isSuccessful()) {
                        String msg = extractErrorMessage(raw, "Gagal memuat video disukai (" + res.code() + ")");
                        MAIN.post(() -> callback.onError(msg));
                        return;
                    }
                    List<LikedVideoItem> list = new ArrayList<>();
                    JsonArray arr = JsonParser.parseString(raw).getAsJsonArray();
                    for (JsonElement el : arr) {
                        if (!el.isJsonObject()) continue;
                        JsonObject row = el.getAsJsonObject();
                        JsonObject vid = row.has("seller_videos") && row.get("seller_videos").isJsonObject()
                                ? row.getAsJsonObject("seller_videos") : null;
                        if (vid == null) continue;
                        String shopName = "Mitra WarungKa";
                        if (vid.has("shops") && vid.get("shops").isJsonObject()) {
                            String sn = getStr(vid.getAsJsonObject("shops"), "name", "");
                            if (!TextUtils.isEmpty(sn)) shopName = sn;
                        }
                        list.add(new LikedVideoItem(
                                getStr(vid, "id", ""),
                                getStr(vid, "shop_id", ""),
                                shopName,
                                getStr(vid, "title", "Video Karya"),
                                getStr(vid, "caption", ""),
                                getStr(vid, "video_path", ""),
                                getStr(vid, "thumbnail_path", ""),
                                getLong(vid, "views_count", 0L)
                        ));
                    }
                    MAIN.post(() -> callback.onSuccess(list));
                }
            } catch (Exception e) {
                MAIN.post(() -> callback.onError("Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    public static void unlikeVideo(String userId, String videoId, String jwt, SimpleCallback callback) {
        EXECUTOR.execute(() -> {
            if (TextUtils.isEmpty(userId) || TextUtils.isEmpty(jwt)) {
                MAIN.post(() -> callback.onComplete(false, "Sesi login tidak ditemukan"));
                return;
            }
            try {
                String url = supabaseBase()
                        + "/rest/v1/video_likes?user_id=eq." + Uri.encode(userId)
                        + "&video_id=eq." + Uri.encode(videoId);
                Request req = new Request.Builder()
                        .url(url)
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .delete()
                        .build();
                try (Response res = HTTP.newCall(req).execute()) {
                    if (!res.isSuccessful()) {
                        String raw = res.body() != null ? res.body().string() : "";
                        String msg = extractErrorMessage(raw, "Gagal menghapus suka (" + res.code() + ")");
                        MAIN.post(() -> callback.onComplete(false, msg));
                        return;
                    }
                    MAIN.post(() -> callback.onComplete(true, "Dihapus dari Video Disukai"));
                }
            } catch (Exception e) {
                MAIN.post(() -> callback.onComplete(false, "Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    private static byte[] readBytesFromUri(Context context, Uri uri) throws IOException {
        if ("file".equalsIgnoreCase(uri.getScheme()) && uri.getPath() != null) {
            try (InputStream in = new FileInputStream(new File(uri.getPath()))) {
                return readAll(in);
            }
        }
        try (InputStream in = context.getContentResolver().openInputStream(uri)) {
            if (in == null) return null;
            return readAll(in);
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) != -1) {
            out.write(buf, 0, n);
        }
        return out.toByteArray();
    }

    private static AuthResult parseAuthResponse(String raw, String fallbackEmail, String fallbackName) {
        JsonObject root = JsonParser.parseString(raw).getAsJsonObject();
        String accessToken = getStr(root, "access_token", "");
        String refreshToken = getStr(root, "refresh_token", "");

        JsonObject user = root.has("user") && root.get("user").isJsonObject()
                ? root.getAsJsonObject("user") : root;
        String userId = getStr(user, "id", "");
        String email = getStr(user, "email", fallbackEmail);
        String fullName = fallbackName;
        if (user.has("user_metadata") && user.get("user_metadata").isJsonObject()) {
            String metaName = getStr(user.getAsJsonObject("user_metadata"), "full_name", "");
            if (!TextUtils.isEmpty(metaName)) fullName = metaName;
        }
        boolean requiresConfirmation = TextUtils.isEmpty(accessToken);
        return new AuthResult(accessToken, refreshToken, userId, email, fullName, requiresConfirmation);
    }

    private static Store mapShopJson(JsonObject shop) {
        Store s = new Store(
                getStr(shop, "id", ""),
                getStr(shop, "name", "Toko WarungKa"),
                getStr(shop, "category", "Kriya Lokal"),
                0.5,
                getDouble(shop, "rating_avg", 5.0),
                getInt(shop, "follower_count", 0),
                false,
                false,
                ""
        );
        s.setDescription(getStr(shop, "description", ""));
        s.setAddress(getStr(shop, "address", ""));
        s.setLatitude(getDouble(shop, "lat", -7.3274));
        s.setLongitude(getDouble(shop, "lng", 108.2207));
        s.setDeliveryRadiusKm(getDouble(shop, "delivery_radius_km", 5.0));
        s.setOpenHours(getStr(shop, "open_hours", "08:00 - 20:00"));
        s.setOpen(getBool(shop, "is_open", true));
        s.setAvatarUri(StorageUrlHelper.resolveShopAsset(getStr(shop, "avatar_path", "")));
        s.setBannerUri(StorageUrlHelper.resolveShopAsset(getStr(shop, "banner_path", "")));
        return s;
    }

    public static void upsertUserProfile(String userId, String fullName, String email, String jwt) {
        if (TextUtils.isEmpty(userId) || TextUtils.isEmpty(jwt)) return;
        EXECUTOR.execute(() -> {
            try {
                JsonObject payload = new JsonObject();
                payload.addProperty("id", userId);
                payload.addProperty("full_name", TextUtils.isEmpty(fullName) ? "Sobat Kriya" : fullName);
                payload.addProperty("email", email != null ? email : "");

                Request req = new Request.Builder()
                        .url(supabaseBase() + "/rest/v1/profiles?on_conflict=id")
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .addHeader("Content-Type", "application/json")
                        .addHeader("Prefer", "resolution=merge-duplicates")
                        .post(RequestBody.create(payload.toString(), JSON))
                        .build();
                try (Response ignored = HTTP.newCall(req).execute()) {
                    // Best-effort sync; does not block sign-up if profiles table is optional
                }
            } catch (Exception ignored) {
            }
        });
    }

    private static String mapSupabaseAuthError(int httpCode, String raw, String fallback) {
        String extracted = extractErrorMessage(raw, fallback);
        String combined = ((raw != null ? raw : "") + " " + extracted).toLowerCase(java.util.Locale.ROOT);
        if (httpCode == 429
                || combined.contains("over_email_send_rate_limit")
                || combined.contains("email rate limit exceeded")
                || combined.contains("rate limit")) {
            return "Batas pengiriman email tercapai (terlalu banyak percobaan). Tunggu beberapa menit atau langsung Masuk jika akun Anda sudah terdaftar.";
        }
        if (combined.contains("user_already_exists")
                || combined.contains("already registered")
                || combined.contains("already exists")) {
            return "Email ini sudah terdaftar. Silakan langsung Masuk menggunakan akun tersebut.";
        }
        if (combined.contains("invalid_credentials")
                || combined.contains("invalid login credentials")) {
            return "Email atau kata sandi salah.";
        }
        if (combined.contains("email_not_confirmed")
                || combined.contains("email not confirmed")) {
            return "Email belum dikonfirmasi. Silakan cek kotak masuk atau spam email Anda.";
        }
        if (combined.contains("weak_password")
                || combined.contains("password should be at least")) {
            return "Kata sandi terlalu lemah. Gunakan minimal 6 karakter.";
        }
        if (combined.contains("smtp")
                || combined.contains("error sending")
                || combined.contains("unexpected_failure")) {
            return "Layanan email (SMTP) Supabase belum dikonfigurasi atau gagal mengirim email. Pastikan SMTP aktif di Supabase Dashboard.";
        }
        if (combined.contains("otp_expired")
                || combined.contains("token has expired")
                || combined.contains("invalid token")) {
            return "Kode OTP tidak valid atau sudah kedaluwarsa.";
        }
        return extracted;
    }

    public static void sendPasswordRecoveryOtp(String email, SimpleCallback callback) {
        EXECUTOR.execute(() -> {
            try {
                JsonObject body = new JsonObject();
                body.addProperty("email", email);

                Request req = new Request.Builder()
                        .url(supabaseBase() + "/auth/v1/recover")
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Content-Type", "application/json")
                        .post(RequestBody.create(body.toString(), JSON))
                        .build();

                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "";
                    if (!res.isSuccessful()) {
                        String msg = mapSupabaseAuthError(res.code(), raw, "Gagal mengirim kode verifikasi (" + res.code() + ")");
                        MAIN.post(() -> callback.onComplete(false, msg));
                        return;
                    }
                    MAIN.post(() -> callback.onComplete(true, "Kode verifikasi telah dikirim ke " + email));
                }
            } catch (Exception e) {
                MAIN.post(() -> callback.onComplete(false, "Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    public static void verifyRecoveryOtp(String email, String otpCode, AuthCallback callback) {
        EXECUTOR.execute(() -> {
            try {
                JsonObject body = new JsonObject();
                body.addProperty("type", "recovery");
                body.addProperty("email", email);
                body.addProperty("token", otpCode);

                Request req = new Request.Builder()
                        .url(supabaseBase() + "/auth/v1/verify")
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Content-Type", "application/json")
                        .post(RequestBody.create(body.toString(), JSON))
                        .build();

                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "";
                    if (!res.isSuccessful()) {
                        String msg = mapSupabaseAuthError(res.code(), raw, "Kode OTP tidak valid (" + res.code() + ")");
                        MAIN.post(() -> callback.onError(msg));
                        return;
                    }
                    AuthResult result = parseAuthResponse(raw, email, "");
                    MAIN.post(() -> callback.onSuccess(result));
                }
            } catch (Exception e) {
                MAIN.post(() -> callback.onError("Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    public static void updatePasswordWithToken(String accessToken, String newPassword, SimpleCallback callback) {
        EXECUTOR.execute(() -> {
            if (TextUtils.isEmpty(accessToken)) {
                MAIN.post(() -> callback.onComplete(false, "Token sesi verifikasi tidak ditemukan. Ulangi proses OTP."));
                return;
            }
            try {
                JsonObject body = new JsonObject();
                body.addProperty("password", newPassword);

                Request req = new Request.Builder()
                        .url(supabaseBase() + "/auth/v1/user")
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + accessToken)
                        .addHeader("Content-Type", "application/json")
                        .put(RequestBody.create(body.toString(), JSON))
                        .build();

                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "";
                    if (!res.isSuccessful()) {
                        String msg = mapSupabaseAuthError(res.code(), raw, "Gagal memperbarui kata sandi (" + res.code() + ")");
                        MAIN.post(() -> callback.onComplete(false, msg));
                        return;
                    }
                    MAIN.post(() -> callback.onComplete(true, "Kata sandi berhasil diperbarui!"));
                }
            } catch (Exception e) {
                MAIN.post(() -> callback.onComplete(false, "Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    public static void createWalletTopUp(String jwt, long amountIdr, String channelCode, SimpleCallback callback) {
        if (TextUtils.isEmpty(jwt)) {
            MAIN.post(() -> callback.onComplete(false, "Silakan masuk akun untuk isi saldo."));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                String apiChannel = channelCode != null && channelCode.contains("VA") ? "BANK" : channelCode;
                JsonObject payload = new JsonObject();
                payload.addProperty("amount_idr", amountIdr);
                payload.addProperty("channel_code", apiChannel != null ? apiChannel : "QRIS");
                payload.addProperty("idempotency_key", "topup-" + java.util.UUID.randomUUID().toString());

                Request req = new Request.Builder()
                        .url(vercelBaseNormalized() + "/api/wallet/topup")
                        .addHeader("Authorization", "Bearer " + jwt)
                        .addHeader("Content-Type", "application/json")
                        .post(RequestBody.create(payload.toString(), JSON))
                        .build();

                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "";
                    if (!res.isSuccessful()) {
                        MAIN.post(() -> callback.onComplete(false, extractErrorMessage(raw, "Gagal membuat top-up (" + res.code() + ")")));
                        return;
                    }
                    String payCode = "";
                    try {
                        JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
                        if (obj.has("topup") && obj.get("topup").isJsonObject()) {
                            payCode = getStr(obj.getAsJsonObject("topup"), "payment_code", "");
                        }
                    } catch (Exception ignored) {
                    }
                    final String finalCode = payCode;
                    MAIN.post(() -> callback.onComplete(true, finalCode));
                }
            } catch (Exception e) {
                MAIN.post(() -> callback.onComplete(false, "Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    public static void requestSellerPayout(String jwt, String shopId, long amountIdr,
                                           String bankName, String accountNumber, SimpleCallback callback) {
        if (TextUtils.isEmpty(jwt)) {
            MAIN.post(() -> callback.onComplete(false, "Silakan masuk akun untuk menarik dana."));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                JsonObject payload = new JsonObject();
                payload.addProperty("shop_id", shopId);
                payload.addProperty("amount_idr", amountIdr);
                payload.addProperty("bank_name", bankName);
                payload.addProperty("account_number", accountNumber);

                Request req = new Request.Builder()
                        .url(vercelBaseNormalized() + "/api/payouts/request")
                        .addHeader("Authorization", "Bearer " + jwt)
                        .addHeader("Idempotency-Key", "po-" + java.util.UUID.randomUUID().toString())
                        .addHeader("Content-Type", "application/json")
                        .post(RequestBody.create(payload.toString(), JSON))
                        .build();

                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "";
                    if (!res.isSuccessful()) {
                        MAIN.post(() -> callback.onComplete(false, extractErrorMessage(raw, "Gagal menarik dana (" + res.code() + ")")));
                        return;
                    }
                    MAIN.post(() -> callback.onComplete(true, "Permintaan penarikan diproses!"));
                }
            } catch (Exception e) {
                MAIN.post(() -> callback.onComplete(false, "Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    public static void dailyCoinCheckIn(String jwt, SimpleCallback callback) {
        if (TextUtils.isEmpty(jwt)) {
            MAIN.post(() -> callback.onComplete(false, "Silakan masuk akun untuk check-in koin."));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                Request req = new Request.Builder()
                        .url(vercelBaseNormalized() + "/api/coins/checkin")
                        .addHeader("Authorization", "Bearer " + jwt)
                        .addHeader("Content-Type", "application/json")
                        .post(RequestBody.create("{}", JSON))
                        .build();

                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "";
                    if (!res.isSuccessful()) {
                        MAIN.post(() -> callback.onComplete(false, extractErrorMessage(raw, "Gagal check-in (" + res.code() + ")")));
                        return;
                    }
                    MAIN.post(() -> callback.onComplete(true, raw));
                }
            } catch (Exception e) {
                MAIN.post(() -> callback.onComplete(false, "Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    public static void createPaymentOrder(String jwt, String shopId, String fulfillmentType,
                                          JsonArray itemsArray, long shippingIdr, long discountIdr,
                                          String deliveryAddress, String providerName, SimpleCallback callback) {
        createPaymentOrder(jwt, shopId, fulfillmentType, itemsArray, shippingIdr, discountIdr,
                deliveryAddress, providerName, null, callback);
    }

    public static void createPaymentOrder(String jwt, String shopId, String fulfillmentType,
                                          JsonArray itemsArray, long shippingIdr, long discountIdr,
                                          String deliveryAddress, String providerName,
                                          String paymentMethodLabel, SimpleCallback callback) {
        if (TextUtils.isEmpty(jwt)) {
            MAIN.post(() -> callback.onComplete(false, "Silakan masuk akun untuk checkout."));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                JsonObject payload = new JsonObject();
                payload.addProperty("shop_id", shopId);
                payload.addProperty("fulfillment_type", fulfillmentType);
                payload.add("items", itemsArray);
                payload.addProperty("shipping_idr", Math.max(0L, shippingIdr));
                payload.addProperty("discount_idr", Math.max(0L, discountIdr));
                payload.addProperty("delivery_address", deliveryAddress != null ? deliveryAddress : "");
                payload.addProperty("provider_name", !TextUtils.isEmpty(providerName) ? providerName : "qris_hmac");
                if (!TextUtils.isEmpty(paymentMethodLabel)) {
                    payload.addProperty("payment_method", paymentMethodLabel);
                }

                Request req = new Request.Builder()
                        .url(vercelBaseNormalized() + "/api/payments/create")
                        .addHeader("Authorization", "Bearer " + jwt)
                        .addHeader("Idempotency-Key", "pay-" + java.util.UUID.randomUUID().toString())
                        .addHeader("Content-Type", "application/json")
                        .post(RequestBody.create(payload.toString(), JSON))
                        .build();

                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "";
                    if (BuildConfig.DEBUG) {
                        com.warungka.app.utils.AppLogger.d("CheckoutAPI",
                                "POST /api/payments/create provider=" + providerName
                                        + " httpCode=" + res.code() + " body=" + raw);
                    }
                    if (!res.isSuccessful()) {
                        String rawMsg = extractErrorMessage(raw, "Gagal membuat pembayaran (" + res.code() + ")");
                        String friendlyMsg = mapFriendlyCheckoutError(rawMsg);
                        if (BuildConfig.DEBUG) {
                            friendlyMsg = friendlyMsg + "\n[DEBUG] httpCode=" + res.code() + " rpc=checkout_order_with_wallet_atomic";
                        }
                        final String finalMsg = friendlyMsg;
                        MAIN.post(() -> callback.onComplete(false, finalMsg));
                        return;
                    }
                    MAIN.post(() -> callback.onComplete(true, raw));
                }
            } catch (Exception e) {
                MAIN.post(() -> callback.onComplete(false, "Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    public static void transitionOrderStatus(String jwt, String orderId, String nextStatus,
                                             String trackingNumber, String cancelReason, SimpleCallback callback) {
        if (TextUtils.isEmpty(jwt)) {
            MAIN.post(() -> callback.onComplete(false, "Sesi login tidak ditemukan."));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                JsonObject payload = new JsonObject();
                payload.addProperty("next_status", nextStatus);
                if (!TextUtils.isEmpty(trackingNumber)) payload.addProperty("tracking_number", trackingNumber);
                if (!TextUtils.isEmpty(cancelReason)) payload.addProperty("cancel_reason", cancelReason);

                Request req = new Request.Builder()
                        .url(vercelBaseNormalized() + "/api/orders/" + Uri.encode(orderId) + "/transition")
                        .addHeader("Authorization", "Bearer " + jwt)
                        .addHeader("Content-Type", "application/json")
                        .post(RequestBody.create(payload.toString(), JSON))
                        .build();

                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "";
                    if (!res.isSuccessful()) {
                        MAIN.post(() -> callback.onComplete(false, extractErrorMessage(raw, "Gagal memperbarui status pesanan (" + res.code() + ")")));
                        return;
                    }
                    MAIN.post(() -> callback.onComplete(true, "Status pesanan diperbarui"));
                }
            } catch (Exception e) {
                MAIN.post(() -> callback.onComplete(false, "Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    public static void fetchBuyerOrdersFromSupabase(String jwt, String buyerId, WarungKaRepository repo, SimpleCallback callback) {
        if (TextUtils.isEmpty(jwt) || TextUtils.isEmpty(buyerId)) {
            if (callback != null) MAIN.post(() -> callback.onComplete(false, "Sesi login diperlukan"));
            return;
        }
        String url = supabaseBase() + "/rest/v1/orders?buyer_id=eq." + Uri.encode(buyerId)
                + "&select=*,shops(name),order_items(product_name,quantity)&order=created_at.desc";
        fetchOrdersInternal(jwt, url, repo, callback);
    }

    public static void fetchSellerOrdersFromSupabase(String jwt, String shopId, WarungKaRepository repo, SimpleCallback callback) {
        if (TextUtils.isEmpty(jwt) || TextUtils.isEmpty(shopId)) {
            if (callback != null) MAIN.post(() -> callback.onComplete(false, "Sesi toko diperlukan"));
            return;
        }
        String url = supabaseBase() + "/rest/v1/orders?shop_id=eq." + Uri.encode(shopId)
                + "&select=*,shops(name),order_items(product_name,quantity)&order=created_at.desc";
        fetchOrdersInternal(jwt, url, repo, callback);
    }

    private static void fetchOrdersInternal(String jwt, String url, WarungKaRepository repo, SimpleCallback callback) {
        EXECUTOR.execute(() -> {
            try {
                Request req = new Request.Builder()
                        .url(url)
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .get()
                        .build();
                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "[]";
                    if (!res.isSuccessful()) {
                        if (callback != null) MAIN.post(() -> callback.onComplete(false, extractErrorMessage(raw, "Gagal memuat pesanan (" + res.code() + ")")));
                        return;
                    }
                    JsonArray arr = JsonParser.parseString(raw).getAsJsonArray();
                    for (JsonElement el : arr) {
                        if (!el.isJsonObject()) continue;
                        JsonObject o = el.getAsJsonObject();
                        String shopName = "Galeri Kriya";
                        if (o.has("shops") && o.get("shops").isJsonObject()) {
                            shopName = getStr(o.getAsJsonObject("shops"), "name", shopName);
                        }
                        StringBuilder summary = new StringBuilder();
                        if (o.has("order_items") && o.get("order_items").isJsonArray()) {
                            for (JsonElement itemEl : o.getAsJsonArray("order_items")) {
                                if (!itemEl.isJsonObject()) continue;
                                JsonObject itemObj = itemEl.getAsJsonObject();
                                if (summary.length() > 0) summary.append(", ");
                                summary.append(getStr(itemObj, "product_name", "Produk"))
                                        .append(" x")
                                        .append(getInt(itemObj, "quantity", 1));
                            }
                        }
                        repo.upsertRemoteOrder(
                                getStr(o, "id", ""),
                                getStr(o, "order_number", ""),
                                getStr(o, "shop_id", ""),
                                shopName,
                                summary.length() > 0 ? summary.toString() : "Pesanan Kriya",
                                getStr(o, "status", "UNPAID"),
                                getDouble(o, "subtotal_idr", 0),
                                getDouble(o, "shipping_idr", 0),
                                getDouble(o, "discount_idr", 0),
                                getDouble(o, "total_idr", 0),
                                getStr(o, "payment_method", "QRIS"),
                                "",
                                getStr(o, "fulfillment_type", "DELIVERY"),
                                getStr(o, "delivery_address", ""),
                                getStr(o, "tracking_number", ""),
                                getStr(o, "cancel_reason", ""),
                                parseIsoTimestampMs(getStr(o, "created_at", "")),
                                parseIsoTimestampMs(getStr(o, "updated_at", ""))
                        );
                    }
                    if (callback != null) MAIN.post(() -> callback.onComplete(true, "OK"));
                }
            } catch (Exception e) {
                if (callback != null) MAIN.post(() -> callback.onComplete(false, "Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    public static void setProductStatusInSupabase(String jwt, String productId, boolean active, SimpleCallback callback) {
        if (TextUtils.isEmpty(jwt) || TextUtils.isEmpty(productId) || productId.startsWith("prod-")) {
            if (callback != null) MAIN.post(() -> callback.onComplete(true, "Local only"));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                JsonObject payload = new JsonObject();
                payload.addProperty("status", active ? "ACTIVE" : "ARCHIVED");
                Request req = new Request.Builder()
                        .url(supabaseBase() + "/rest/v1/products?id=eq." + Uri.encode(productId))
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .addHeader("Content-Type", "application/json")
                        .patch(RequestBody.create(payload.toString(), JSON))
                        .build();
                try (Response res = HTTP.newCall(req).execute()) {
                    if (!res.isSuccessful()) {
                        String raw = res.body() != null ? res.body().string() : "";
                        if (callback != null) MAIN.post(() -> callback.onComplete(false, extractErrorMessage(raw, "Gagal memperbarui produk (" + res.code() + ")")));
                        return;
                    }
                    if (callback != null) MAIN.post(() -> callback.onComplete(true, "OK"));
                }
            } catch (Exception e) {
                if (callback != null) MAIN.post(() -> callback.onComplete(false, "Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    public static void deleteProductInSupabase(String jwt, String productId, SimpleCallback callback) {
        if (TextUtils.isEmpty(jwt) || TextUtils.isEmpty(productId) || productId.startsWith("prod-")) {
            if (callback != null) MAIN.post(() -> callback.onComplete(true, "Local only"));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                Request req = new Request.Builder()
                        .url(supabaseBase() + "/rest/v1/products?id=eq." + Uri.encode(productId))
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .delete()
                        .build();
                try (Response res = HTTP.newCall(req).execute()) {
                    if (!res.isSuccessful()) {
                        String raw = res.body() != null ? res.body().string() : "";
                        if (callback != null) MAIN.post(() -> callback.onComplete(false, extractErrorMessage(raw, "Gagal menghapus produk (" + res.code() + ")")));
                        return;
                    }
                    if (callback != null) MAIN.post(() -> callback.onComplete(true, "OK"));
                }
            } catch (Exception e) {
                if (callback != null) MAIN.post(() -> callback.onComplete(false, "Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    public static void setSellerVideoStatusInSupabase(String jwt, String videoId, String nextStatus, SimpleCallback callback) {
        if (TextUtils.isEmpty(jwt) || TextUtils.isEmpty(videoId) || videoId.startsWith("vid-")) {
            if (callback != null) MAIN.post(() -> callback.onComplete(true, "Local only"));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                JsonObject payload = new JsonObject();
                payload.addProperty("status", nextStatus);
                Request req = new Request.Builder()
                        .url(supabaseBase() + "/rest/v1/seller_videos?id=eq." + Uri.encode(videoId))
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .addHeader("Content-Type", "application/json")
                        .patch(RequestBody.create(payload.toString(), JSON))
                        .build();
                try (Response res = HTTP.newCall(req).execute()) {
                    if (!res.isSuccessful()) {
                        String raw = res.body() != null ? res.body().string() : "";
                        if (callback != null) MAIN.post(() -> callback.onComplete(false, extractErrorMessage(raw, "Gagal memperbarui video (" + res.code() + ")")));
                        return;
                    }
                    if (callback != null) MAIN.post(() -> callback.onComplete(true, "OK"));
                }
            } catch (Exception e) {
                if (callback != null) MAIN.post(() -> callback.onComplete(false, "Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    public static void deleteSellerVideoInSupabase(String jwt, String videoId, SimpleCallback callback) {
        if (TextUtils.isEmpty(jwt) || TextUtils.isEmpty(videoId) || videoId.startsWith("vid-")) {
            if (callback != null) MAIN.post(() -> callback.onComplete(true, "Local only"));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                Request req = new Request.Builder()
                        .url(supabaseBase() + "/rest/v1/seller_videos?id=eq." + Uri.encode(videoId))
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .delete()
                        .build();
                try (Response res = HTTP.newCall(req).execute()) {
                    if (!res.isSuccessful()) {
                        String raw = res.body() != null ? res.body().string() : "";
                        if (callback != null) MAIN.post(() -> callback.onComplete(false, extractErrorMessage(raw, "Gagal menghapus video (" + res.code() + ")")));
                        return;
                    }
                    if (callback != null) MAIN.post(() -> callback.onComplete(true, "OK"));
                }
            } catch (Exception e) {
                if (callback != null) MAIN.post(() -> callback.onComplete(false, "Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    // ==================== STORE VOUCHERS (SELLER CRUD & BUYER CLAIM) ====================

    public static void upsertStoreVoucherToSupabase(String jwt, String shopId, String existingIdOrNull,
                                                    String code, String title, long discountIdr,
                                                    long minSpendIdr, int quota, String category,
                                                    long expiresAtMs, boolean isActive,
                                                    InsertVideoCallback callback) {
        if (TextUtils.isEmpty(jwt)) {
            MAIN.post(() -> callback.onError("Sesi login mitra tidak ditemukan. Silakan masuk ulang."));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                boolean isUuidUpdate = !TextUtils.isEmpty(existingIdOrNull) && !existingIdOrNull.startsWith("sv-");
                String url = isUuidUpdate
                        ? supabaseBase() + "/rest/v1/store_vouchers?id=eq." + Uri.encode(existingIdOrNull)
                        : supabaseBase() + "/rest/v1/store_vouchers";

                JsonObject payload = new JsonObject();
                payload.addProperty("shop_id", shopId);
                payload.addProperty("code", code.trim().toUpperCase(java.util.Locale.US));
                payload.addProperty("title", title.trim());
                payload.addProperty("discount_idr", Math.max(1L, discountIdr));
                payload.addProperty("min_spend_idr", Math.max(0L, minSpendIdr));
                payload.addProperty("quota", Math.max(1, quota));
                payload.addProperty("category", !TextUtils.isEmpty(category) ? category.trim() : "Voucher Toko");
                payload.addProperty("is_active", isActive);
                if (!isUuidUpdate && expiresAtMs > 0) {
                    java.text.SimpleDateFormat iso = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", java.util.Locale.US);
                    iso.setTimeZone(java.util.TimeZone.getTimeZone("UTC"));
                    payload.addProperty("expires_at", iso.format(new java.util.Date(expiresAtMs)));
                }

                Request.Builder rb = new Request.Builder()
                        .url(url)
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .addHeader("Content-Type", "application/json")
                        .addHeader("Prefer", "return=representation");

                RequestBody body = RequestBody.create(payload.toString(), JSON);
                Request req = isUuidUpdate ? rb.patch(body).build() : rb.post(body).build();

                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "";
                    if (!res.isSuccessful()) {
                        String lower = raw.toLowerCase(java.util.Locale.ROOT);
                        if (BuildConfig.DEBUG) {
                            com.warungka.app.utils.AppLogger.w("StoreVouchers",
                                    "UPSERT store_vouchers HTTP " + res.code() + " url=" + url + " body=" + raw);
                        }
                        String msg;
                        if (lower.contains("schema cache") || lower.contains("pgrst205") || lower.contains("does not exist")) {
                            msg = "Tabel voucher toko belum tersedia di Supabase. Jalankan migrasi SQL 011_store_vouchers.sql terlebih dahulu.";
                            if (BuildConfig.DEBUG) {
                                msg += "\n[DEBUG] HTTP " + res.code() + " • public.store_vouchers missing in schema cache";
                            }
                        } else {
                            msg = extractErrorMessage(raw, "Gagal menyimpan voucher (" + res.code() + ")");
                        }
                        final String finalMsg = msg;
                        MAIN.post(() -> callback.onError(finalMsg));
                        return;
                    }
                    JsonArray arr = JsonParser.parseString(TextUtils.isEmpty(raw) ? "[]" : raw).getAsJsonArray();
                    if (arr.size() == 0) {
                        MAIN.post(() -> callback.onError("Voucher gagal disimpan (0 baris). Pastikan akun adalah anggota toko."));
                        return;
                    }
                    String id = getStr(arr.get(0).getAsJsonObject(), "id", existingIdOrNull);
                    MAIN.post(() -> callback.onSuccess(id != null ? id : ""));
                }
            } catch (Exception e) {
                MAIN.post(() -> callback.onError("Gagal simpan voucher: " + safeMsg(e)));
            }
        });
    }

    public static void setStoreVoucherActiveInSupabase(String jwt, String voucherId, boolean active, SimpleCallback callback) {
        if (TextUtils.isEmpty(jwt) || TextUtils.isEmpty(voucherId) || voucherId.startsWith("sv-")) {
            if (callback != null) MAIN.post(() -> callback.onComplete(true, "Local only"));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                JsonObject payload = new JsonObject();
                payload.addProperty("is_active", active);
                Request req = new Request.Builder()
                        .url(supabaseBase() + "/rest/v1/store_vouchers?id=eq." + Uri.encode(voucherId))
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .addHeader("Content-Type", "application/json")
                        .patch(RequestBody.create(payload.toString(), JSON))
                        .build();
                try (Response res = HTTP.newCall(req).execute()) {
                    if (!res.isSuccessful()) {
                        String raw = res.body() != null ? res.body().string() : "";
                        if (callback != null) MAIN.post(() -> callback.onComplete(false, extractErrorMessage(raw, "Gagal ubah status voucher (" + res.code() + ")")));
                        return;
                    }
                    if (callback != null) MAIN.post(() -> callback.onComplete(true, "OK"));
                }
            } catch (Exception e) {
                if (callback != null) MAIN.post(() -> callback.onComplete(false, "Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    public static void deleteStoreVoucherInSupabase(String jwt, String voucherId, SimpleCallback callback) {
        if (TextUtils.isEmpty(jwt) || TextUtils.isEmpty(voucherId) || voucherId.startsWith("sv-")) {
            if (callback != null) MAIN.post(() -> callback.onComplete(true, "Local only"));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                Request req = new Request.Builder()
                        .url(supabaseBase() + "/rest/v1/store_vouchers?id=eq." + Uri.encode(voucherId))
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .delete()
                        .build();
                try (Response res = HTTP.newCall(req).execute()) {
                    if (!res.isSuccessful()) {
                        String raw = res.body() != null ? res.body().string() : "";
                        if (callback != null) MAIN.post(() -> callback.onComplete(false, extractErrorMessage(raw, "Gagal menghapus voucher (" + res.code() + ")")));
                        return;
                    }
                    if (callback != null) MAIN.post(() -> callback.onComplete(true, "OK"));
                }
            } catch (Exception e) {
                if (callback != null) MAIN.post(() -> callback.onComplete(false, "Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    public static void fetchShopVouchersFromSupabase(String jwtOrNull, String shopId, boolean onlyActive,
                                                   WarungKaRepository repo, SimpleCallback callback) {
        if (TextUtils.isEmpty(shopId)) {
            if (callback != null) MAIN.post(() -> callback.onComplete(false, "shop_id kosong"));
            return;
        }
        String auth = !TextUtils.isEmpty(jwtOrNull) ? jwtOrNull : BuildConfig.SUPABASE_ANON_KEY;
        EXECUTOR.execute(() -> {
            try {
                String url = supabaseBase() + "/rest/v1/store_vouchers?shop_id=eq." + Uri.encode(shopId)
                        + (onlyActive ? "&is_active=eq.true" : "")
                        + "&select=*&order=created_at.desc";
                Request req = new Request.Builder()
                        .url(url)
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + auth)
                        .get()
                        .build();
                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "[]";
                    if (!res.isSuccessful()) {
                        if (callback != null) MAIN.post(() -> callback.onComplete(false, extractErrorMessage(raw, "Gagal memuat voucher (" + res.code() + ")")));
                        return;
                    }
                    JsonArray arr = JsonParser.parseString(raw).getAsJsonArray();
                    applyVoucherArray(repo, arr);
                    if (callback != null) MAIN.post(() -> callback.onComplete(true, "OK"));
                }
            } catch (Exception e) {
                if (callback != null) MAIN.post(() -> callback.onComplete(false, "Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    public static void fetchAllActiveVouchersFromSupabase(String jwtOrNull, WarungKaRepository repo, SimpleCallback callback) {
        String auth = !TextUtils.isEmpty(jwtOrNull) ? jwtOrNull : BuildConfig.SUPABASE_ANON_KEY;
        EXECUTOR.execute(() -> {
            try {
                String url = supabaseBase() + "/rest/v1/store_vouchers?is_active=eq.true&select=*&order=created_at.desc";
                Request req = new Request.Builder()
                        .url(url)
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + auth)
                        .get()
                        .build();
                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "[]";
                    if (!res.isSuccessful()) {
                        if (callback != null) MAIN.post(() -> callback.onComplete(false, extractErrorMessage(raw, "Gagal memuat voucher (" + res.code() + ")")));
                        return;
                    }
                    JsonArray arr = JsonParser.parseString(raw).getAsJsonArray();
                    applyVoucherArray(repo, arr);
                    if (callback != null) MAIN.post(() -> callback.onComplete(true, "OK"));
                }
            } catch (Exception e) {
                if (callback != null) MAIN.post(() -> callback.onComplete(false, "Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    public static void claimStoreVoucherInSupabase(String jwt, String voucherId, SimpleCallback callback) {
        if (TextUtils.isEmpty(jwt)) {
            MAIN.post(() -> callback.onComplete(false, "Silakan masuk akun terlebih dahulu untuk mengklaim voucher."));
            return;
        }
        if (TextUtils.isEmpty(voucherId) || voucherId.startsWith("sv-")) {
            MAIN.post(() -> callback.onComplete(false, "Voucher ini belum tersinkron ke server."));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                JsonObject body = new JsonObject();
                body.addProperty("p_voucher_id", voucherId);
                Request req = new Request.Builder()
                        .url(supabaseBase() + "/rest/v1/rpc/claim_store_voucher_atomic")
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .addHeader("Content-Type", "application/json")
                        .post(RequestBody.create(body.toString(), JSON))
                        .build();
                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "";
                    if (!res.isSuccessful()) {
                        String lower = raw.toLowerCase(java.util.Locale.ROOT);
                        if (BuildConfig.DEBUG) {
                            com.warungka.app.utils.AppLogger.w("VoucherClaim",
                                    "[DEBUG] RPC claim_store_voucher_atomic HTTP " + res.code() + " body=" + raw);
                        }
                        String msg;
                        if (lower.contains("schema cache") || lower.contains("pgrst202") || lower.contains("could not find the function")) {
                            msg = "Fungsi klaim voucher belum tersedia di Supabase. Jalankan migrasi SQL 011_store_vouchers.sql terlebih dahulu.";
                            if (BuildConfig.DEBUG) {
                                msg += "\n[DEBUG] HTTP " + res.code() + " • claim_store_voucher_atomic missing";
                            }
                        } else {
                            msg = extractErrorMessage(raw, "Gagal mengklaim voucher (" + res.code() + ")");
                        }
                        final String finalMsg = msg;
                        MAIN.post(() -> callback.onComplete(false, finalMsg));
                        return;
                    }
                    String status = "OK";
                    try {
                        JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
                        status = getStr(obj, "status", "OK");
                    } catch (Exception ignored) {
                    }
                    String successMsg = "ALREADY_CLAIMED".equalsIgnoreCase(status)
                            ? "Voucher sudah Anda klaim!"
                            : "Voucher berhasil diklaim!";
                    MAIN.post(() -> callback.onComplete(true, successMsg));
                }
            } catch (Exception e) {
                MAIN.post(() -> callback.onComplete(false, "Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    public static void syncUserClaimedVouchers(String jwt, String userId, WarungKaRepository repo, SimpleCallback callback) {
        if (TextUtils.isEmpty(jwt) || TextUtils.isEmpty(userId)) {
            if (callback != null) MAIN.post(() -> callback.onComplete(true, "No session"));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                String url = supabaseBase() + "/rest/v1/user_vouchers?user_id=eq." + Uri.encode(userId) + "&select=*";
                Request req = new Request.Builder()
                        .url(url)
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .get()
                        .build();
                try (Response res = HTTP.newCall(req).execute()) {
                    if (!res.isSuccessful() || res.body() == null) {
                        if (callback != null) MAIN.post(() -> callback.onComplete(false, "Gagal sinkron voucher diklaim"));
                        return;
                    }
                    JsonArray arr = JsonParser.parseString(res.body().string()).getAsJsonArray();
                    for (JsonElement el : arr) {
                        if (!el.isJsonObject()) continue;
                        JsonObject uv = el.getAsJsonObject();
                        repo.upsertRemoteClaimedVoucher(
                                getStr(uv, "voucher_id", getStr(uv, "id", "")),
                                getStr(uv, "title", "Voucher Toko"),
                                getDouble(uv, "discount_idr", 0),
                                getDouble(uv, "min_spend_idr", 0),
                                getStr(uv, "category", "Voucher Toko"),
                                getStr(uv, "shop_id", ""),
                                getStr(uv, "code", ""),
                                getBool(uv, "is_used", false),
                                parseIsoTimestampMs(getStr(uv, "expires_at", ""))
                        );
                    }
                    if (callback != null) MAIN.post(() -> callback.onComplete(true, "OK"));
                }
            } catch (Exception e) {
                if (callback != null) MAIN.post(() -> callback.onComplete(false, safeMsg(e)));
            }
        });
    }

    private static long parseIsoTimestampMs(String iso) {
        if (TextUtils.isEmpty(iso)) return System.currentTimeMillis() + (30L * 24L * 3600L * 1000L);
        try {
            String normalized = iso.trim();
            if (normalized.contains(".")) {
                int dot = normalized.indexOf('.');
                int tzIdx = Math.max(normalized.indexOf('Z', dot), Math.max(normalized.indexOf('+', dot), normalized.indexOf('-', dot)));
                if (tzIdx > dot) {
                    normalized = normalized.substring(0, dot) + normalized.substring(tzIdx);
                }
            }
            if (normalized.endsWith("Z")) {
                normalized = normalized.substring(0, normalized.length() - 1) + "+0000";
            } else if (normalized.length() > 6 && normalized.charAt(normalized.length() - 3) == ':') {
                normalized = normalized.substring(0, normalized.length() - 3) + normalized.substring(normalized.length() - 2);
            }
            java.text.SimpleDateFormat sdf = new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssZ", java.util.Locale.US);
            java.util.Date parsed = sdf.parse(normalized);
            if (parsed != null) return parsed.getTime();
        } catch (Exception ignored) {
        }
        return System.currentTimeMillis() + (30L * 24L * 3600L * 1000L);
    }

    // ==================== REALTIME CHAT (BUYER <-> SELLER) ====================

    public static void sendChatMessageToSupabase(String jwt, String userId, String shopId,
                                                 String senderRole, String messageType,
                                                 String content, SimpleCallback callback) {
        if (TextUtils.isEmpty(jwt) || TextUtils.isEmpty(userId) || TextUtils.isEmpty(shopId)) {
            if (callback != null) MAIN.post(() -> callback.onComplete(false, "Sesi login diperlukan"));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                // 1. Ensure chat_thread exists for (shop_id, buyer_id) or fetch existing
                String threadUuid = null;
                String lookupUrl = "buyer".equalsIgnoreCase(senderRole)
                        ? supabaseBase() + "/rest/v1/chat_threads?shop_id=eq." + Uri.encode(shopId)
                                + "&buyer_id=eq." + Uri.encode(userId) + "&select=id&limit=1"
                        : supabaseBase() + "/rest/v1/chat_threads?shop_id=eq." + Uri.encode(shopId)
                                + "&select=id&order=updated_at.desc&limit=1";
                Request getReq = new Request.Builder()
                        .url(lookupUrl)
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .get()
                        .build();
                try (Response r = HTTP.newCall(getReq).execute()) {
                    if (r.isSuccessful() && r.body() != null) {
                        JsonArray arr = JsonParser.parseString(r.body().string()).getAsJsonArray();
                        if (arr.size() > 0) threadUuid = getStr(arr.get(0).getAsJsonObject(), "id", null);
                    }
                }

                if (TextUtils.isEmpty(threadUuid) && "buyer".equalsIgnoreCase(senderRole)) {
                    JsonObject tPayload = new JsonObject();
                    tPayload.addProperty("shop_id", shopId);
                    tPayload.addProperty("buyer_id", userId);
                    Request createT = new Request.Builder()
                            .url(supabaseBase() + "/rest/v1/chat_threads")
                            .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                            .addHeader("Authorization", "Bearer " + jwt)
                            .addHeader("Content-Type", "application/json")
                            .addHeader("Prefer", "return=representation")
                            .post(RequestBody.create(tPayload.toString(), JSON))
                            .build();
                    try (Response r = HTTP.newCall(createT).execute()) {
                        if (r.isSuccessful() && r.body() != null) {
                            JsonArray arr = JsonParser.parseString(r.body().string()).getAsJsonArray();
                            if (arr.size() > 0) threadUuid = getStr(arr.get(0).getAsJsonObject(), "id", null);
                        }
                    }
                }

                if (TextUtils.isEmpty(threadUuid)) {
                    if (callback != null) MAIN.post(() -> callback.onComplete(false, "Thread chat belum tersedia di server"));
                    return;
                }

                JsonObject msgPayload = new JsonObject();
                msgPayload.addProperty("thread_id", threadUuid);
                msgPayload.addProperty("sender_id", userId);
                msgPayload.addProperty("sender_role", senderRole);
                msgPayload.addProperty("message_type", !TextUtils.isEmpty(messageType) ? messageType : "TEXT");
                msgPayload.addProperty("body", content);

                Request postMsg = new Request.Builder()
                        .url(supabaseBase() + "/rest/v1/chat_messages")
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .addHeader("Content-Type", "application/json")
                        .post(RequestBody.create(msgPayload.toString(), JSON))
                        .build();
                try (Response r = HTTP.newCall(postMsg).execute()) {
                    if (!r.isSuccessful()) {
                        String raw = r.body() != null ? r.body().string() : "";
                        if (callback != null) MAIN.post(() -> callback.onComplete(false, extractErrorMessage(raw, "Gagal mengirim pesan (" + r.code() + ")")));
                        return;
                    }
                    final String finalThreadUuid = threadUuid;
                    if (callback != null) MAIN.post(() -> callback.onComplete(true, finalThreadUuid));
                }
            } catch (Exception e) {
                if (callback != null) MAIN.post(() -> callback.onComplete(false, "Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    public static void fetchChatMessagesForShop(String jwt, String userId, String shopId,
                                                boolean isSeller, String localThreadId,
                                                WarungKaRepository repo, SimpleCallback callback) {
        if (TextUtils.isEmpty(jwt) || TextUtils.isEmpty(userId) || TextUtils.isEmpty(shopId)) {
            if (callback != null) MAIN.post(() -> callback.onComplete(false, "No session"));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                String tUrl = isSeller
                        ? supabaseBase() + "/rest/v1/chat_threads?shop_id=eq." + Uri.encode(shopId) + "&select=id&order=updated_at.desc&limit=1"
                        : supabaseBase() + "/rest/v1/chat_threads?shop_id=eq." + Uri.encode(shopId) + "&buyer_id=eq." + Uri.encode(userId) + "&select=id&limit=1";
                String threadUuid = null;
                Request tReq = new Request.Builder()
                        .url(tUrl)
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .get()
                        .build();
                try (Response r = HTTP.newCall(tReq).execute()) {
                    if (r.isSuccessful() && r.body() != null) {
                        JsonArray arr = JsonParser.parseString(r.body().string()).getAsJsonArray();
                        if (arr.size() > 0) threadUuid = getStr(arr.get(0).getAsJsonObject(), "id", null);
                    }
                }
                if (TextUtils.isEmpty(threadUuid)) {
                    if (callback != null) MAIN.post(() -> callback.onComplete(true, "Empty"));
                    return;
                }
                Request mReq = new Request.Builder()
                        .url(supabaseBase() + "/rest/v1/chat_messages?thread_id=eq." + Uri.encode(threadUuid) + "&select=*&order=created_at.asc")
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .get()
                        .build();
                try (Response r = HTTP.newCall(mReq).execute()) {
                    if (r.isSuccessful() && r.body() != null) {
                        JsonArray arr = JsonParser.parseString(r.body().string()).getAsJsonArray();
                        for (JsonElement el : arr) {
                            if (!el.isJsonObject()) continue;
                            JsonObject m = el.getAsJsonObject();
                            String role = getStr(m, "sender_role", "buyer");
                            boolean fromBuyer = "buyer".equalsIgnoreCase(role);
                            repo.upsertRemoteChatMessage(
                                    getStr(m, "id", ""),
                                    localThreadId,
                                    fromBuyer,
                                    getStr(m, "message_type", "TEXT"),
                                    getStr(m, "body", ""),
                                    parseIsoTimestampMs(getStr(m, "created_at", ""))
                            );
                        }
                    }
                }
                if (callback != null) MAIN.post(() -> callback.onComplete(true, "OK"));
            } catch (Exception e) {
                if (callback != null) MAIN.post(() -> callback.onComplete(false, safeMsg(e)));
            }
        });
    }

    public interface BuyerAvatarsCallback {
        void onLoaded(java.util.Map<String, String> avatarsByKey);
    }

    public static void fetchBuyerProfileAvatarsForShop(String jwt, String shopId, BuyerAvatarsCallback callback) {
        if (TextUtils.isEmpty(jwt) || TextUtils.isEmpty(shopId)) {
            if (callback != null) MAIN.post(() -> callback.onLoaded(new java.util.HashMap<>()));
            return;
        }
        String shopUuid = normalizeUuidOrNull(shopId);
        if (shopUuid == null) {
            if (callback != null) MAIN.post(() -> callback.onLoaded(new java.util.HashMap<>()));
            return;
        }
        EXECUTOR.execute(() -> {
            java.util.Map<String, String> map = new java.util.HashMap<>();
            try {
                String tUrl = supabaseBase() + "/rest/v1/chat_threads?shop_id=eq."
                        + Uri.encode(shopUuid) + "&select=id,buyer_id";
                java.util.Set<String> buyerIds = new java.util.LinkedHashSet<>();
                Request tReq = new Request.Builder()
                        .url(tUrl)
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .get()
                        .build();
                try (Response r = HTTP.newCall(tReq).execute()) {
                    if (r.isSuccessful() && r.body() != null) {
                        JsonArray arr = JsonParser.parseString(r.body().string()).getAsJsonArray();
                        for (JsonElement el : arr) {
                            if (!el.isJsonObject()) continue;
                            String bid = getStr(el.getAsJsonObject(), "buyer_id", "");
                            if (!TextUtils.isEmpty(bid)) buyerIds.add(bid);
                        }
                    }
                }
                if (!buyerIds.isEmpty()) {
                    StringBuilder inList = new StringBuilder("(");
                    int i = 0;
                    for (String id : buyerIds) {
                        if (i++ > 0) inList.append(",");
                        inList.append(id);
                    }
                    inList.append(")");
                    String pUrl = supabaseBase() + "/rest/v1/profiles?id=in."
                            + Uri.encode(inList.toString()) + "&select=id,full_name,avatar_url,avatar_path";
                    Request pReq = new Request.Builder()
                            .url(pUrl)
                            .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                            .addHeader("Authorization", "Bearer " + jwt)
                            .get()
                            .build();
                    try (Response r = HTTP.newCall(pReq).execute()) {
                        if (r.isSuccessful() && r.body() != null) {
                            JsonArray arr = JsonParser.parseString(r.body().string()).getAsJsonArray();
                            for (JsonElement el : arr) {
                                if (!el.isJsonObject()) continue;
                                JsonObject p = el.getAsJsonObject();
                                String id = getStr(p, "id", "");
                                String name = getStr(p, "full_name", "");
                                String rawAvatar = getStr(p, "avatar_url", "");
                                if (TextUtils.isEmpty(rawAvatar)) rawAvatar = getStr(p, "avatar_path", "");
                                String resolved = com.warungka.app.utils.StorageUrlHelper.resolveBucketAsset("avatars", rawAvatar);
                                if (!TextUtils.isEmpty(resolved)) {
                                    if (!TextUtils.isEmpty(id)) map.put(id, resolved);
                                    if (!TextUtils.isEmpty(name)) map.put("name:" + name.trim().toLowerCase(java.util.Locale.ROOT), resolved);
                                }
                            }
                        }
                    }
                }
            } catch (Exception ignored) {
            }
            if (callback != null) MAIN.post(() -> callback.onLoaded(map));
        });
    }

    // ==================== PRODUCT REVIEWS & QUESTIONS ====================

    public static void upsertProductReviewToSupabase(String jwt, String buyerId, String buyerName,
                                                     String productId, String shopId,
                                                     float rating, String comment,
                                                     InsertVideoCallback callback) {
        if (TextUtils.isEmpty(jwt) || TextUtils.isEmpty(buyerId)) {
            if (callback != null) MAIN.post(() -> callback.onError("Silakan masuk akun untuk memberi ulasan."));
            return;
        }
        String prodUuid = normalizeUuidOrNull(productId);
        String shopUuid = normalizeUuidOrNull(shopId);
        if (prodUuid == null || shopUuid == null) {
            if (callback != null) MAIN.post(() -> callback.onSuccess(""));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                JsonObject payload = new JsonObject();
                payload.addProperty("product_id", prodUuid);
                payload.addProperty("shop_id", shopUuid);
                payload.addProperty("buyer_id", buyerId);
                payload.addProperty("buyer_name", !TextUtils.isEmpty(buyerName) ? buyerName : "Sobat Kriya");
                payload.addProperty("rating", Math.max(1.0, Math.min(5.0, rating)));
                payload.addProperty("comment", comment != null ? comment.trim() : "");

                Request req = new Request.Builder()
                        .url(supabaseBase() + "/rest/v1/product_reviews?on_conflict=product_id,buyer_id")
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .addHeader("Content-Type", "application/json")
                        .addHeader("Prefer", "resolution=merge-duplicates,return=representation")
                        .post(RequestBody.create(payload.toString(), JSON))
                        .build();

                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "";
                    if (!res.isSuccessful()) {
                        if (callback != null) MAIN.post(() -> callback.onError(extractErrorMessage(raw, "Gagal mengirim ulasan (" + res.code() + ")")));
                        return;
                    }
                    JsonArray arr = JsonParser.parseString(TextUtils.isEmpty(raw) ? "[]" : raw).getAsJsonArray();
                    String id = arr.size() > 0 ? getStr(arr.get(0).getAsJsonObject(), "id", "") : "";
                    if (callback != null) MAIN.post(() -> callback.onSuccess(id));
                }
            } catch (Exception e) {
                if (callback != null) MAIN.post(() -> callback.onError("Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    public static void fetchProductReviewsFromSupabase(String jwtOrNull, String productId, String productName,
                                                       WarungKaRepository repo, SimpleCallback callback) {
        String prodUuid = normalizeUuidOrNull(productId);
        if (prodUuid == null || repo == null) {
            if (callback != null) MAIN.post(() -> callback.onComplete(true, "Local"));
            return;
        }
        String auth = !TextUtils.isEmpty(jwtOrNull) ? jwtOrNull : BuildConfig.SUPABASE_ANON_KEY;
        EXECUTOR.execute(() -> {
            try {
                String url = supabaseBase() + "/rest/v1/product_reviews?product_id=eq."
                        + Uri.encode(prodUuid) + "&select=*&order=created_at.desc";
                Request req = new Request.Builder()
                        .url(url)
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + auth)
                        .get()
                        .build();
                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "[]";
                    if (!res.isSuccessful()) {
                        if (callback != null) MAIN.post(() -> callback.onComplete(false, extractErrorMessage(raw, "HTTP " + res.code())));
                        return;
                    }
                    JsonArray arr = JsonParser.parseString(raw).getAsJsonArray();
                    for (JsonElement el : arr) {
                        if (!el.isJsonObject()) continue;
                        JsonObject r = el.getAsJsonObject();
                        repo.upsertBuyerProductReview(
                                getStr(r, "id", ""),
                                getStr(r, "product_id", prodUuid),
                                getStr(r, "shop_id", ""),
                                productName,
                                getStr(r, "buyer_name", "Sobat Kriya"),
                                (float) getDouble(r, "rating", 5.0),
                                getStr(r, "comment", ""),
                                getStr(r, "seller_reply", ""),
                                parseIsoTimestampMs(getStr(r, "created_at", ""))
                        );
                    }
                    if (callback != null) MAIN.post(() -> callback.onComplete(true, "OK"));
                }
            } catch (Exception e) {
                if (callback != null) MAIN.post(() -> callback.onComplete(false, safeMsg(e)));
            }
        });
    }

    public static void fetchShopReviewsFromSupabase(String jwtOrNull, String shopId,
                                                    WarungKaRepository repo, SimpleCallback callback) {
        String shopUuid = normalizeUuidOrNull(shopId);
        if (shopUuid == null || repo == null) {
            if (callback != null) MAIN.post(() -> callback.onComplete(true, "Local"));
            return;
        }
        String auth = !TextUtils.isEmpty(jwtOrNull) ? jwtOrNull : BuildConfig.SUPABASE_ANON_KEY;
        EXECUTOR.execute(() -> {
            try {
                String url = supabaseBase() + "/rest/v1/product_reviews?shop_id=eq."
                        + Uri.encode(shopUuid) + "&select=*,products(title)&order=created_at.desc";
                Request req = new Request.Builder()
                        .url(url)
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + auth)
                        .get()
                        .build();
                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "[]";
                    if (!res.isSuccessful()) {
                        if (callback != null) MAIN.post(() -> callback.onComplete(false, extractErrorMessage(raw, "HTTP " + res.code())));
                        return;
                    }
                    JsonArray arr = JsonParser.parseString(raw).getAsJsonArray();
                    for (JsonElement el : arr) {
                        if (!el.isJsonObject()) continue;
                        JsonObject r = el.getAsJsonObject();
                        String prodTitle = "Produk Kriya";
                        if (r.has("products") && r.get("products").isJsonObject()) {
                            prodTitle = getStr(r.getAsJsonObject("products"), "title", prodTitle);
                        }
                        repo.upsertBuyerProductReview(
                                getStr(r, "id", ""),
                                getStr(r, "product_id", ""),
                                shopUuid,
                                prodTitle,
                                getStr(r, "buyer_name", "Sobat Kriya"),
                                (float) getDouble(r, "rating", 5.0),
                                getStr(r, "comment", ""),
                                getStr(r, "seller_reply", ""),
                                parseIsoTimestampMs(getStr(r, "created_at", ""))
                        );
                    }
                    if (callback != null) MAIN.post(() -> callback.onComplete(true, "OK"));
                }
            } catch (Exception e) {
                if (callback != null) MAIN.post(() -> callback.onComplete(false, safeMsg(e)));
            }
        });
    }

    public static void postProductQuestionToSupabase(String jwt, String userId, String userName,
                                                     String productId, String shopId,
                                                     boolean isSeller, String body,
                                                     SimpleCallback callback) {
        if (TextUtils.isEmpty(jwt) || TextUtils.isEmpty(userId)) {
            if (callback != null) MAIN.post(() -> callback.onComplete(false, "Silakan masuk akun untuk mengirim diskusi."));
            return;
        }
        String prodUuid = normalizeUuidOrNull(productId);
        String shopUuid = normalizeUuidOrNull(shopId);
        if (prodUuid == null || shopUuid == null) {
            if (callback != null) MAIN.post(() -> callback.onComplete(true, "Local"));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                JsonObject payload = new JsonObject();
                payload.addProperty("product_id", prodUuid);
                payload.addProperty("shop_id", shopUuid);
                payload.addProperty("user_id", userId);
                payload.addProperty("user_name", !TextUtils.isEmpty(userName) ? userName : "Sobat Kriya");
                payload.addProperty("is_seller", isSeller);
                payload.addProperty("body", body);

                Request req = new Request.Builder()
                        .url(supabaseBase() + "/rest/v1/product_questions")
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .addHeader("Content-Type", "application/json")
                        .post(RequestBody.create(payload.toString(), JSON))
                        .build();
                try (Response res = HTTP.newCall(req).execute()) {
                    if (!res.isSuccessful()) {
                        String raw = res.body() != null ? res.body().string() : "";
                        if (callback != null) MAIN.post(() -> callback.onComplete(false, extractErrorMessage(raw, "Gagal mengirim diskusi (" + res.code() + ")")));
                        return;
                    }
                    if (callback != null) MAIN.post(() -> callback.onComplete(true, "OK"));
                }
            } catch (Exception e) {
                if (callback != null) MAIN.post(() -> callback.onComplete(false, "Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    public static void fetchProductQuestionsFromSupabase(String jwtOrNull, String productId,
                                                         WarungKaRepository repo, SimpleCallback callback) {
        String prodUuid = normalizeUuidOrNull(productId);
        if (prodUuid == null || repo == null) {
            if (callback != null) MAIN.post(() -> callback.onComplete(true, "Local"));
            return;
        }
        String auth = !TextUtils.isEmpty(jwtOrNull) ? jwtOrNull : BuildConfig.SUPABASE_ANON_KEY;
        EXECUTOR.execute(() -> {
            try {
                String url = supabaseBase() + "/rest/v1/product_questions?product_id=eq."
                        + Uri.encode(prodUuid) + "&select=*&order=created_at.asc";
                Request req = new Request.Builder()
                        .url(url)
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + auth)
                        .get()
                        .build();
                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "[]";
                    if (!res.isSuccessful()) {
                        if (callback != null) MAIN.post(() -> callback.onComplete(false, extractErrorMessage(raw, "HTTP " + res.code())));
                        return;
                    }
                    JsonArray arr = JsonParser.parseString(raw).getAsJsonArray();
                    for (JsonElement el : arr) {
                        if (!el.isJsonObject()) continue;
                        JsonObject q = el.getAsJsonObject();
                        repo.upsertRemoteProductQuestion(
                                getStr(q, "id", ""),
                                getStr(q, "product_id", prodUuid),
                                getStr(q, "shop_id", ""),
                                getStr(q, "user_name", "Sobat Kriya"),
                                getBool(q, "is_seller", false),
                                getStr(q, "body", ""),
                                parseIsoTimestampMs(getStr(q, "created_at", ""))
                        );
                    }
                    if (callback != null) MAIN.post(() -> callback.onComplete(true, "OK"));
                }
            } catch (Exception e) {
                if (callback != null) MAIN.post(() -> callback.onComplete(false, safeMsg(e)));
            }
        });
    }

    // ==================== USER ADDRESSES ====================

    public static void saveUserAddressToSupabase(String jwt, String userId, String label,
                                                 String recipientName, String phone,
                                                 String province, String city, String district,
                                                 String subdistrict, String postalCode,
                                                 String fullAddress, String landmark,
                                                 double latitude, double longitude,
                                                 boolean isDefault, InsertVideoCallback callback) {
        if (TextUtils.isEmpty(jwt) || TextUtils.isEmpty(userId)) {
            if (callback != null) MAIN.post(() -> callback.onError("Silakan masuk akun untuk menyimpan alamat."));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                if (isDefault) {
                    JsonObject resetPatch = new JsonObject();
                    resetPatch.addProperty("is_default", false);
                    Request resetReq = new Request.Builder()
                            .url(supabaseBase() + "/rest/v1/user_addresses?user_id=eq." + Uri.encode(userId))
                            .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                            .addHeader("Authorization", "Bearer " + jwt)
                            .addHeader("Content-Type", "application/json")
                            .patch(RequestBody.create(resetPatch.toString(), JSON))
                            .build();
                    try (Response ignored = HTTP.newCall(resetReq).execute()) {
                    }
                }

                JsonObject payload = new JsonObject();
                payload.addProperty("user_id", userId);
                payload.addProperty("label", !TextUtils.isEmpty(label) ? label : "Rumah");
                payload.addProperty("recipient_name", recipientName);
                payload.addProperty("phone", phone);
                payload.addProperty("province", province != null ? province : "");
                payload.addProperty("city", city != null ? city : "");
                payload.addProperty("district", district != null ? district : "");
                payload.addProperty("subdistrict", subdistrict != null ? subdistrict : "");
                payload.addProperty("postal_code", postalCode != null ? postalCode : "");
                payload.addProperty("full_address", fullAddress);
                payload.addProperty("landmark", landmark != null ? landmark : "");
                payload.addProperty("latitude", latitude);
                payload.addProperty("longitude", longitude);
                payload.addProperty("is_default", isDefault);

                Request req = new Request.Builder()
                        .url(supabaseBase() + "/rest/v1/user_addresses")
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .addHeader("Content-Type", "application/json")
                        .addHeader("Prefer", "return=representation")
                        .post(RequestBody.create(payload.toString(), JSON))
                        .build();

                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "";
                    if (!res.isSuccessful()) {
                        if (callback != null) MAIN.post(() -> callback.onError(extractErrorMessage(raw, "Gagal menyimpan alamat (" + res.code() + ")")));
                        return;
                    }
                    JsonArray arr = JsonParser.parseString(TextUtils.isEmpty(raw) ? "[]" : raw).getAsJsonArray();
                    String id = arr.size() > 0 ? getStr(arr.get(0).getAsJsonObject(), "id", "") : "";
                    if (callback != null) MAIN.post(() -> callback.onSuccess(id));
                }
            } catch (Exception e) {
                if (callback != null) MAIN.post(() -> callback.onError("Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    public static void fetchUserAddressesFromSupabase(String jwt, String userId,
                                                      WarungKaRepository repo, SimpleCallback callback) {
        if (TextUtils.isEmpty(jwt) || TextUtils.isEmpty(userId) || repo == null) {
            if (callback != null) MAIN.post(() -> callback.onComplete(false, "No session"));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                String url = supabaseBase() + "/rest/v1/user_addresses?user_id=eq."
                        + Uri.encode(userId) + "&select=*&order=is_default.desc,created_at.desc";
                Request req = new Request.Builder()
                        .url(url)
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .get()
                        .build();
                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "[]";
                    if (!res.isSuccessful()) {
                        if (callback != null) MAIN.post(() -> callback.onComplete(false, extractErrorMessage(raw, "HTTP " + res.code())));
                        return;
                    }
                    JsonArray arr = JsonParser.parseString(raw).getAsJsonArray();
                    for (JsonElement el : arr) {
                        if (!el.isJsonObject()) continue;
                        JsonObject a = el.getAsJsonObject();
                        repo.saveCompleteAddress(
                                getStr(a, "id", ""),
                                getStr(a, "label", "Rumah"),
                                getStr(a, "recipient_name", ""),
                                getStr(a, "phone", ""),
                                getStr(a, "province", ""),
                                getStr(a, "city", ""),
                                getStr(a, "district", ""),
                                getStr(a, "subdistrict", ""),
                                getStr(a, "postal_code", ""),
                                getStr(a, "full_address", ""),
                                getStr(a, "landmark", ""),
                                getDouble(a, "latitude", 0),
                                getDouble(a, "longitude", 0),
                                getBool(a, "is_default", false)
                        );
                    }
                    if (callback != null) MAIN.post(() -> callback.onComplete(true, "OK"));
                }
            } catch (Exception e) {
                if (callback != null) MAIN.post(() -> callback.onComplete(false, safeMsg(e)));
            }
        });
    }

    // ==================== BUYER WALLET (ATOMIC LEDGER & REALTIME SYNC) ====================

    public static void applyWalletEntryViaVercel(String jwt, String txType, long amountIdr,
                                                 String title, String referenceId,
                                                 String idempotencyKey, SimpleCallback callback) {
        if (TextUtils.isEmpty(jwt)) {
            if (callback != null) MAIN.post(() -> callback.onComplete(false, "Silakan masuk akun terlebih dahulu."));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                JsonObject payload = new JsonObject();
                payload.addProperty("tx_type", txType);
                payload.addProperty("amount_idr", amountIdr);
                payload.addProperty("title", title != null ? title : "");
                payload.addProperty("reference_id", referenceId != null ? referenceId : "");
                payload.addProperty("idempotency_key", !TextUtils.isEmpty(idempotencyKey)
                        ? idempotencyKey : ("wtx-" + java.util.UUID.randomUUID().toString()));

                Request req = new Request.Builder()
                        .url(vercelBaseNormalized() + "/api/wallet/entry")
                        .addHeader("Authorization", "Bearer " + jwt)
                        .addHeader("Content-Type", "application/json")
                        .post(RequestBody.create(payload.toString(), JSON))
                        .build();

                try (Response res = HTTP.newCall(req).execute()) {
                    String raw = res.body() != null ? res.body().string() : "";
                    if (!res.isSuccessful()) {
                        if (callback != null) MAIN.post(() -> callback.onComplete(false, extractErrorMessage(raw, "Transaksi saldo gagal (" + res.code() + ")")));
                        return;
                    }
                    long bal = 0L;
                    try {
                        JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
                        bal = getLong(obj, "balance_idr", 0L);
                    } catch (Exception ignored) {
                    }
                    final String balStr = String.valueOf(bal);
                    if (callback != null) MAIN.post(() -> callback.onComplete(true, balStr));
                }
            } catch (Exception e) {
                if (callback != null) MAIN.post(() -> callback.onComplete(false, "Koneksi gagal: " + safeMsg(e)));
            }
        });
    }

    public static void fetchUserWalletFromSupabase(String jwt, String userId,
                                                   WarungKaRepository repo, SimpleCallback callback) {
        if (TextUtils.isEmpty(jwt) || TextUtils.isEmpty(userId) || repo == null) {
            if (callback != null) MAIN.post(() -> callback.onComplete(false, "No session"));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                double balance = repo.getWalletBalance();
                Request wReq = new Request.Builder()
                        .url(supabaseBase() + "/rest/v1/wallets?user_id=eq." + Uri.encode(userId) + "&select=balance_idr&limit=1")
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .get()
                        .build();
                try (Response r = HTTP.newCall(wReq).execute()) {
                    if (r.isSuccessful() && r.body() != null) {
                        JsonArray arr = JsonParser.parseString(r.body().string()).getAsJsonArray();
                        if (arr.size() > 0) {
                            balance = getDouble(arr.get(0).getAsJsonObject(), "balance_idr", 0.0);
                        }
                    }
                }

                List<com.warungka.app.model.WalletTransaction> txs = new ArrayList<>();
                Request txReq = new Request.Builder()
                        .url(supabaseBase() + "/rest/v1/wallet_transactions?user_id=eq." + Uri.encode(userId) + "&select=*&order=created_at.desc&limit=50")
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .get()
                        .build();
                try (Response r = HTTP.newCall(txReq).execute()) {
                    if (r.isSuccessful() && r.body() != null) {
                        JsonArray arr = JsonParser.parseString(r.body().string()).getAsJsonArray();
                        for (JsonElement el : arr) {
                            if (!el.isJsonObject()) continue;
                            JsonObject t = el.getAsJsonObject();
                            String type = getStr(t, "tx_type", "CREDIT");
                            double amt = getDouble(t, "amount_idr", 0.0);
                            double signedAmt = "DEBIT".equalsIgnoreCase(type) ? -Math.abs(amt) : Math.abs(amt);
                            txs.add(new com.warungka.app.model.WalletTransaction(
                                    getStr(t, "id", ""),
                                    getStr(t, "title", "Transaksi Saldo"),
                                    type,
                                    signedAmt,
                                    parseIsoTimestampMs(getStr(t, "created_at", ""))
                            ));
                        }
                    }
                }

                repo.syncRemoteWallet(balance, txs);
                if (callback != null) MAIN.post(() -> callback.onComplete(true, "OK"));
            } catch (Exception e) {
                if (callback != null) MAIN.post(() -> callback.onComplete(false, safeMsg(e)));
            }
        });
    }

    public static void fetchShopWalletFromSupabase(String jwt, String shopId,
                                                   WarungKaRepository repo, SimpleCallback callback) {
        String shopUuid = normalizeUuidOrNull(shopId);
        if (TextUtils.isEmpty(jwt) || shopUuid == null || repo == null) {
            if (callback != null) MAIN.post(() -> callback.onComplete(false, "No shop session"));
            return;
        }
        EXECUTOR.execute(() -> {
            try {
                Request req = new Request.Builder()
                        .url(supabaseBase() + "/rest/v1/shop_wallets?shop_id=eq." + Uri.encode(shopUuid) + "&select=balance_idr,pending_idr&limit=1")
                        .addHeader("apikey", BuildConfig.SUPABASE_ANON_KEY)
                        .addHeader("Authorization", "Bearer " + jwt)
                        .get()
                        .build();
                try (Response r = HTTP.newCall(req).execute()) {
                    if (r.isSuccessful() && r.body() != null) {
                        JsonArray arr = JsonParser.parseString(r.body().string()).getAsJsonArray();
                        if (arr.size() > 0) {
                            JsonObject w = arr.get(0).getAsJsonObject();
                            double avail = getDouble(w, "balance_idr", 0.0);
                            double pending = getDouble(w, "pending_idr", 0.0);
                            repo.syncRemoteShopWallet(shopUuid, avail, pending);
                        }
                    }
                }
                if (callback != null) MAIN.post(() -> callback.onComplete(true, "OK"));
            } catch (Exception e) {
                if (callback != null) MAIN.post(() -> callback.onComplete(false, safeMsg(e)));
            }
        });
    }

    private static String mapFriendlyCheckoutError(String rawMsg) {
        if (TextUtils.isEmpty(rawMsg)) return "Gagal membuat pembayaran";
        String lower = rawMsg.toLowerCase(java.util.Locale.ROOT);
        if (lower.contains("insufficient stock for product")) {
            java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("Insufficient stock for product (.+?) \\(available: (\\d+)\\)",
                            java.util.regex.Pattern.CASE_INSENSITIVE)
                    .matcher(rawMsg);
            if (m.find()) {
                return "Stok produk " + m.group(1) + " tidak mencukupi (tersisa " + m.group(2) + " unit).";
            }
            return "Stok produk tidak mencukupi.";
        }
        return rawMsg;
    }

    private static String vercelBaseNormalized() {
        String base = vercelBase();
        if (base != null && base.endsWith("/api")) {
            base = base.substring(0, base.length() - 4);
        }
        return base;
    }

    private static String extractErrorMessage(String raw, String fallback) {
        try {
            JsonObject obj = JsonParser.parseString(raw).getAsJsonObject();
            String msg = getStr(obj, "error_description", "");
            if (TextUtils.isEmpty(msg)) msg = getStr(obj, "msg", "");
            if (TextUtils.isEmpty(msg)) msg = getStr(obj, "message", "");
            if (TextUtils.isEmpty(msg)) msg = getStr(obj, "error", "");
            return TextUtils.isEmpty(msg) ? fallback : msg;
        } catch (Exception ignored) {
            return fallback;
        }
    }

    private static String getStr(JsonObject o, String key, String def) {
        if (o == null || !o.has(key) || o.get(key).isJsonNull()) return def;
        try { return o.get(key).getAsString(); } catch (Exception e) { return def; }
    }

    private static double getDouble(JsonObject o, String key, double def) {
        if (o == null || !o.has(key) || o.get(key).isJsonNull()) return def;
        try { return o.get(key).getAsDouble(); } catch (Exception e) { return def; }
    }

    private static int getInt(JsonObject o, String key, int def) {
        if (o == null || !o.has(key) || o.get(key).isJsonNull()) return def;
        try { return o.get(key).getAsInt(); } catch (Exception e) { return def; }
    }

    private static long getLong(JsonObject o, String key, long def) {
        if (o == null || !o.has(key) || o.get(key).isJsonNull()) return def;
        try { return o.get(key).getAsLong(); } catch (Exception e) { return def; }
    }

    private static boolean getBool(JsonObject o, String key, boolean def) {
        if (o == null || !o.has(key) || o.get(key).isJsonNull()) return def;
        try { return o.get(key).getAsBoolean(); } catch (Exception e) { return def; }
    }

    private static String safeMsg(Exception e) {
        return e.getMessage() != null ? e.getMessage() : e.getClass().getSimpleName();
    }
}
