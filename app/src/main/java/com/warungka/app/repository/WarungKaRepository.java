package com.warungka.app.repository;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Build;
import android.text.TextUtils;

import com.warungka.app.data.local.WarungKaDbHelper;
import com.warungka.app.domain.OrderStateMachine;
import com.warungka.app.domain.PricingCalculator;
import com.warungka.app.domain.SecurityCrypto;
import com.warungka.app.domain.ShippingCalculator;
import com.warungka.app.model.CartItem;
import com.warungka.app.model.ChatMessage;
import com.warungka.app.model.ChatThread;
import com.warungka.app.model.ClaimedVoucher;
import com.warungka.app.model.CoinHistoryEntry;
import com.warungka.app.model.LoginDevice;
import com.warungka.app.model.MemberQrScan;
import com.warungka.app.model.Order;
import com.warungka.app.model.Product;
import com.warungka.app.model.ProductQuestion;
import com.warungka.app.model.ProductReview;
import com.warungka.app.model.SellerStats;
import com.warungka.app.model.SellerVideo;
import com.warungka.app.model.Store;
import com.warungka.app.model.StoreVoucher;
import com.warungka.app.model.UserAddress;
import com.warungka.app.model.VideoReel;
import com.warungka.app.model.WalletAccount;
import com.warungka.app.model.WalletTransaction;
import com.warungka.app.utils.ImagePathUtils;
import com.warungka.app.utils.SessionManager;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * Single Source of Truth Repository backed by SQLite v3 (WarungKaDbHelper) & SessionManager.
 * Enforces transactional integrity, stock checks, multi-store order splitting, escrow settlement,
 * real store vouchers, reviews, coin ledger, login device history, and offline sync queue.
 */
public class WarungKaRepository {

    private static volatile WarungKaRepository instance;
    private final WarungKaDbHelper dbHelper;
    private final SessionManager sessionManager;

    private WarungKaRepository(Context context) {
        this.dbHelper = WarungKaDbHelper.getInstance(context);
        this.sessionManager = new SessionManager(context);
    }

    public static WarungKaRepository getInstance(Context context) {
        if (instance == null) {
            synchronized (WarungKaRepository.class) {
                if (instance == null) {
                    instance = new WarungKaRepository(context.getApplicationContext());
                }
            }
        }
        return instance;
    }

    private static String newId(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString();
    }

    // ==================== STORES ====================

    public List<Store> getAllStores() {
        List<Store> list = new ArrayList<>();
        UserAddress primary = getPrimaryAddress();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT * FROM stores ORDER BY distance_km ASC", null)) {
            while (c.moveToNext()) {
                Store s = readStore(c);
                if (primary != null) {
                    double dist = ShippingCalculator.haversineKm(
                            primary.getLatitude(), primary.getLongitude(),
                            s.getLatitude(), s.getLongitude());
                    if (dist > 0) s.setDistanceKm(dist);
                }
                list.add(s);
            }
        }
        return list;
    }

    public Store getStoreById(String storeId) {
        if (storeId == null) return null;
        UserAddress primary = getPrimaryAddress();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT * FROM stores WHERE id = ?", new String[]{storeId})) {
            if (c.moveToFirst()) {
                Store s = readStore(c);
                if (primary != null) {
                    double dist = ShippingCalculator.haversineKm(
                            primary.getLatitude(), primary.getLongitude(),
                            s.getLatitude(), s.getLongitude());
                    if (dist > 0) s.setDistanceKm(dist);
                }
                return s;
            }
        }
        return null;
    }

    public void updateStoreProfile(String storeId, String name, String category, String description,
                                   String address, String openHours, boolean isOpen) {
        updateStoreProfile(storeId, name, category, description, address, openHours, 5.0, isOpen);
    }

    public void updateStoreProfile(String storeId, String name, String category, String description,
                                   String address, String openHours, double deliveryRadiusKm, boolean isOpen) {
        if (TextUtils.isEmpty(storeId)) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues cv = new ContentValues();
            cv.put("name", name);
            cv.put("category", category);
            cv.put("description", description);
            cv.put("address", address);
            cv.put("open_hours", openHours);
            cv.put("delivery_radius_km", Math.max(0.0, deliveryRadiusKm));
            cv.put("is_open", isOpen ? 1 : 0);
            db.update("stores", cv, "id = ?", new String[]{storeId});

            // Keep denormalized store_name in sync on products & cart
            ContentValues nameCv = new ContentValues();
            nameCv.put("store_name", name);
            db.update("products", nameCv, "store_id = ?", new String[]{storeId});
            db.update("cart_items", nameCv, "store_id = ?", new String[]{storeId});
            enqueueSyncInternal(db, "store", "UPDATE", "{\"store_id\":\"" + storeId + "\"}");
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    /** Returns ONLY stores where the authenticated user is a member in shop_members. */
    public List<Store> getStoresForMember(String userEmail) {
        List<Store> list = new ArrayList<>();
        if (TextUtils.isEmpty(userEmail)) return list;
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        String sql = "SELECT s.* FROM stores s INNER JOIN shop_members m ON s.id = m.shop_id "
                + "WHERE LOWER(m.user_email) = LOWER(?) ORDER BY s.name ASC";
        try (Cursor c = db.rawQuery(sql, new String[]{userEmail.trim()})) {
            while (c.moveToNext()) list.add(readStore(c));
        }
        return list;
    }

    public boolean isUserMemberOfStore(String shopId, String userEmail) {
        if (TextUtils.isEmpty(shopId) || TextUtils.isEmpty(userEmail)) return false;
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT 1 FROM shop_members WHERE shop_id = ? AND LOWER(user_email) = LOWER(?)",
                new String[]{shopId, userEmail.trim()})) {
            return c.moveToFirst();
        }
    }

    public void ensureShopMember(String shopId, String userEmail, String role) {
        if (TextUtils.isEmpty(shopId) || TextUtils.isEmpty(userEmail)) return;
        ContentValues cv = new ContentValues();
        cv.put("shop_id", shopId);
        cv.put("user_email", userEmail.trim().toLowerCase(Locale.ROOT));
        cv.put("role", TextUtils.isEmpty(role) ? "owner" : role);
        dbHelper.getWritableDatabase().insertWithOnConflict(
                "shop_members", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public WalletAccount getWalletAccount(String shopId) {
        if (TextUtils.isEmpty(shopId)) return new WalletAccount("", 0, 0);
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT shop_id, available_idr, pending_idr FROM wallet_accounts WHERE shop_id = ?",
                new String[]{shopId})) {
            if (c.moveToFirst()) {
                return new WalletAccount(c.getString(0), c.getDouble(1), c.getDouble(2));
            }
        }
        return new WalletAccount(shopId, 0, 0);
    }

    public void updateConsignmentMetadata(String productId, int lowStockThreshold,
                                          boolean isConsignment, double consignmentFeePct) {
        if (TextUtils.isEmpty(productId)) return;
        ContentValues cv = new ContentValues();
        cv.put("low_stock_threshold", Math.max(0, lowStockThreshold));
        cv.put("is_consignment", isConsignment ? 1 : 0);
        cv.put("consignment_fee_pct", Math.max(0.0, Math.min(100.0, consignmentFeePct)));
        cv.put("updated_at", System.currentTimeMillis());
        dbHelper.getWritableDatabase().update("products", cv, "id = ?", new String[]{productId});
    }

    private void ensureSellerVideoMetaTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS seller_video_meta ("
                + "video_id TEXT PRIMARY KEY,"
                + "allow_comments INTEGER DEFAULT 1)");
    }

    public String saveSellerVideo(String shopId, String title, String caption, String videoPath,
                                  String thumbnailPath, String status, String taggedProductId) {
        List<String> tags = new ArrayList<>();
        if (!TextUtils.isEmpty(taggedProductId)) tags.add(taggedProductId);
        return saveSellerVideoFull(shopId, title, caption, videoPath, thumbnailPath, status, tags, true);
    }

    public String saveSellerVideoFull(String shopId, String title, String caption, String videoPath,
                                      String thumbnailPath, String status,
                                      List<String> taggedProductIds, boolean allowComments) {
        String id = newId("vid");
        long now = System.currentTimeMillis();
        String primaryProductId = (taggedProductIds != null && !taggedProductIds.isEmpty())
                ? taggedProductIds.get(0) : null;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ensureSellerVideoMetaTable(db);
        db.beginTransaction();
        try {
            ContentValues cv = new ContentValues();
            cv.put("id", id);
            cv.put("shop_id", shopId);
            cv.put("title", title != null ? title.trim() : "Video Karya");
            cv.put("caption", caption != null ? caption.trim() : "");
            cv.put("video_path", videoPath != null ? videoPath : "");
            cv.put("thumbnail_path", thumbnailPath != null ? thumbnailPath : "");
            cv.put("status", TextUtils.isEmpty(status) ? "PUBLISHED" : status);
            cv.put("views_count", 0);
            cv.put("tagged_product_id", primaryProductId);
            cv.put("created_at", now);
            db.insert("seller_videos", null, cv);

            ContentValues meta = new ContentValues();
            meta.put("video_id", id);
            meta.put("allow_comments", allowComments ? 1 : 0);
            db.insertWithOnConflict("seller_video_meta", null, meta, SQLiteDatabase.CONFLICT_REPLACE);

            if (taggedProductIds != null) {
                int limit = Math.min(taggedProductIds.size(), 5);
                for (int i = 0; i < limit; i++) {
                    String pid = taggedProductIds.get(i);
                    if (TextUtils.isEmpty(pid)) continue;
                    ContentValues vp = new ContentValues();
                    vp.put("video_id", id);
                    vp.put("product_id", pid);
                    db.insertWithOnConflict("video_products", null, vp, SQLiteDatabase.CONFLICT_IGNORE);
                }
            }
            enqueueSyncInternal(db, "seller_video", "CREATE", "{\"id\":\"" + id + "\"}");
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return id;
    }

    public List<String> getVideoProductIds(String videoId) {
        List<String> ids = new ArrayList<>();
        if (TextUtils.isEmpty(videoId)) return ids;
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT product_id FROM video_products WHERE video_id = ?",
                new String[]{videoId})) {
            while (c.moveToNext()) {
                String pid = c.getString(0);
                if (!TextUtils.isEmpty(pid)) ids.add(pid);
            }
        }
        return ids;
    }

    public void updateSellerVideoTags(String videoId, List<String> taggedProductIds) {
        if (TextUtils.isEmpty(videoId)) return;
        String primaryProductId = (taggedProductIds != null && !taggedProductIds.isEmpty())
                ? taggedProductIds.get(0) : null;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("video_products", "video_id = ?", new String[]{videoId});
            if (taggedProductIds != null) {
                int limit = Math.min(taggedProductIds.size(), 5);
                for (int i = 0; i < limit; i++) {
                    String pid = taggedProductIds.get(i);
                    if (TextUtils.isEmpty(pid)) continue;
                    ContentValues vp = new ContentValues();
                    vp.put("video_id", videoId);
                    vp.put("product_id", pid);
                    db.insertWithOnConflict("video_products", null, vp, SQLiteDatabase.CONFLICT_IGNORE);
                }
            }
            ContentValues cv = new ContentValues();
            cv.put("tagged_product_id", primaryProductId);
            db.update("seller_videos", cv, "id = ?", new String[]{videoId});
            enqueueSyncInternal(db, "seller_video", "UPDATE_TAGS", "{\"id\":\"" + videoId + "\"}");
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void updateSellerVideoStatus(String videoId, String status) {
        if (TextUtils.isEmpty(videoId) || TextUtils.isEmpty(status)) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("status", status);
        db.update("seller_videos", cv, "id = ?", new String[]{videoId});
        enqueueSyncInternal(db, "seller_video", "UPDATE_STATUS",
                "{\"id\":\"" + videoId + "\",\"status\":\"" + status + "\"}");
    }

    public void incrementSellerVideoViews(String videoId) {
        if (TextUtils.isEmpty(videoId)) return;
        dbHelper.getWritableDatabase().execSQL(
                "UPDATE seller_videos SET views_count = COALESCE(views_count, 0) + 1 WHERE id = ?",
                new Object[]{videoId});
    }

    public List<SellerVideo> getSellerVideosByShop(String shopId, boolean onlyPublished) {
        List<SellerVideo> list = new ArrayList<>();
        if (TextUtils.isEmpty(shopId)) return list;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ensureSellerVideoMetaTable(db);
        String sql = onlyPublished
                ? "SELECT v.*, COALESCE(m.allow_comments, 1) AS allow_comments FROM seller_videos v "
                + "LEFT JOIN seller_video_meta m ON v.id = m.video_id "
                + "WHERE v.shop_id = ? AND v.status = 'PUBLISHED' ORDER BY v.created_at DESC"
                : "SELECT v.*, COALESCE(m.allow_comments, 1) AS allow_comments FROM seller_videos v "
                + "LEFT JOIN seller_video_meta m ON v.id = m.video_id "
                + "WHERE v.shop_id = ? ORDER BY v.created_at DESC";
        try (Cursor c = db.rawQuery(sql, new String[]{shopId})) {
            while (c.moveToNext()) {
                String vid = c.getString(c.getColumnIndexOrThrow("id"));
                SellerVideo sv = new SellerVideo(
                        vid,
                        c.getString(c.getColumnIndexOrThrow("shop_id")),
                        c.getString(c.getColumnIndexOrThrow("title")),
                        c.getString(c.getColumnIndexOrThrow("caption")),
                        c.getString(c.getColumnIndexOrThrow("video_path")),
                        c.getString(c.getColumnIndexOrThrow("thumbnail_path")),
                        c.getString(c.getColumnIndexOrThrow("status")),
                        c.getLong(c.getColumnIndexOrThrow("views_count")),
                        c.getString(c.getColumnIndexOrThrow("tagged_product_id")),
                        c.getLong(c.getColumnIndexOrThrow("created_at"))
                );
                int acIdx = c.getColumnIndex("allow_comments");
                sv.allowComments = acIdx < 0 || c.getInt(acIdx) == 1;
                List<String> prodIds = getVideoProductIds(vid);
                if (!prodIds.isEmpty()) {
                    sv.taggedProductIds = prodIds;
                }
                list.add(sv);
            }
        }
        return list;
    }

    public void deleteSellerVideo(String videoId) {
        if (TextUtils.isEmpty(videoId)) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ensureSellerVideoMetaTable(db);
        db.delete("video_products", "video_id = ?", new String[]{videoId});
        db.delete("seller_video_meta", "video_id = ?", new String[]{videoId});
        db.delete("seller_videos", "id = ?", new String[]{videoId});
    }

    public void setOrderHandoverProof(String orderId, String proofUri) {
        if (TextUtils.isEmpty(orderId) || TextUtils.isEmpty(proofUri)) return;
        ContentValues cv = new ContentValues();
        cv.put("handover_proof_uri", proofUri);
        cv.put("updated_at", System.currentTimeMillis());
        dbHelper.getWritableDatabase().update("orders", cv, "order_id = ?", new String[]{orderId});
    }

    private void ensureProductImagesTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS product_images ("
                + "id TEXT PRIMARY KEY,"
                + "product_id TEXT NOT NULL,"
                + "image_uri TEXT NOT NULL,"
                + "sort_order INTEGER DEFAULT 0)");
    }

    public void saveProductImages(String productId, List<String> imageUris) {
        if (TextUtils.isEmpty(productId)) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ensureProductImagesTable(db);
        db.beginTransaction();
        try {
            db.delete("product_images", "product_id = ?", new String[]{productId});
            if (imageUris != null) {
                for (int i = 0; i < imageUris.size(); i++) {
                    String uri = imageUris.get(i);
                    if (TextUtils.isEmpty(uri)) continue;
                    ContentValues cv = new ContentValues();
                    cv.put("id", newId("pimg"));
                    cv.put("product_id", productId);
                    cv.put("image_uri", uri);
                    cv.put("sort_order", i);
                    db.insert("product_images", null, cv);
                }
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public List<String> getProductImages(String productId) {
        List<String> list = new ArrayList<>();
        if (TextUtils.isEmpty(productId)) return list;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ensureProductImagesTable(db);
        try (Cursor c = db.rawQuery(
                "SELECT image_uri FROM product_images WHERE product_id = ? ORDER BY sort_order ASC",
                new String[]{productId})) {
            while (c.moveToNext()) {
                list.add(c.getString(0));
            }
        }
        return list;
    }

    public void incrementStoreVisitors(String storeId) {
        if (TextUtils.isEmpty(storeId)) return;
        dbHelper.getWritableDatabase().execSQL(
                "UPDATE stores SET total_visitors = COALESCE(total_visitors, 0) + 1 WHERE id = ?",
                new Object[]{storeId});
    }

    public boolean toggleFollowStore(String storeId) {
        Store s = getStoreById(storeId);
        if (s == null) return false;
        boolean next = !s.isFollowed();
        int followers = Math.max(0, s.getFollowers() + (next ? 1 : -1));
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("is_followed", next ? 1 : 0);
        cv.put("followers", followers);
        db.update("stores", cv, "id = ?", new String[]{storeId});
        return next;
    }

    private Store readStore(Cursor c) {
        Store s = new Store(
                c.getString(c.getColumnIndexOrThrow("id")),
                c.getString(c.getColumnIndexOrThrow("name")),
                c.getString(c.getColumnIndexOrThrow("category")),
                c.getDouble(c.getColumnIndexOrThrow("distance_km")),
                c.getDouble(c.getColumnIndexOrThrow("rating")),
                c.getInt(c.getColumnIndexOrThrow("followers")),
                c.getInt(c.getColumnIndexOrThrow("is_trending")) == 1,
                c.getInt(c.getColumnIndexOrThrow("is_followed")) == 1,
                c.getString(c.getColumnIndexOrThrow("active_voucher"))
        );
        int descIdx = c.getColumnIndex("description");
        if (descIdx >= 0 && !c.isNull(descIdx)) s.setDescription(c.getString(descIdx));
        int addrIdx = c.getColumnIndex("address");
        if (addrIdx >= 0 && !c.isNull(addrIdx)) s.setAddress(c.getString(addrIdx));
        int latIdx = c.getColumnIndex("latitude");
        if (latIdx >= 0 && !c.isNull(latIdx)) s.setLatitude(c.getDouble(latIdx));
        int lngIdx = c.getColumnIndex("longitude");
        if (lngIdx >= 0 && !c.isNull(lngIdx)) s.setLongitude(c.getDouble(lngIdx));
        int openIdx = c.getColumnIndex("is_open");
        if (openIdx >= 0 && !c.isNull(openIdx)) s.setOpen(c.getInt(openIdx) == 1);
        int hrsIdx = c.getColumnIndex("open_hours");
        if (hrsIdx >= 0 && !c.isNull(hrsIdx)) s.setOpenHours(c.getString(hrsIdx));
        int radIdx = c.getColumnIndex("delivery_radius_km");
        if (radIdx >= 0 && !c.isNull(radIdx)) s.setDeliveryRadiusKm(c.getDouble(radIdx));
        int avIdx = c.getColumnIndex("avatar_uri");
        if (avIdx >= 0 && !c.isNull(avIdx)) s.setAvatarUri(c.getString(avIdx));
        int bnIdx = c.getColumnIndex("banner_uri");
        if (bnIdx >= 0 && !c.isNull(bnIdx)) s.setBannerUri(c.getString(bnIdx));
        int visIdx = c.getColumnIndex("total_visitors");
        if (visIdx >= 0 && !c.isNull(visIdx)) s.setTotalVisitors(c.getInt(visIdx));

        // Load extended operational fields safely (base shipping, free shipping min, pickup/delivery toggles)
        loadStoreOpsExt(s);
        return s;
    }

    private void ensureStoreOpsExtTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS store_ops_ext ("
                + "store_id TEXT PRIMARY KEY,"
                + "base_shipping_idr REAL DEFAULT 8000,"
                + "free_shipping_min_idr REAL DEFAULT 100000,"
                + "allow_pickup INTEGER DEFAULT 1,"
                + "allow_delivery INTEGER DEFAULT 1)");
    }

    private void loadStoreOpsExt(Store s) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ensureStoreOpsExtTable(db);
        try (Cursor ec = db.rawQuery(
                "SELECT base_shipping_idr, free_shipping_min_idr, allow_pickup, allow_delivery FROM store_ops_ext WHERE store_id = ?",
                new String[]{s.getId()})) {
            if (ec.moveToFirst()) {
                s.setBaseShippingIdr(ec.getDouble(0));
                s.setFreeShippingMinIdr(ec.getDouble(1));
                s.setAllowPickup(ec.getInt(2) == 1);
                s.setAllowDelivery(ec.getInt(3) == 1);
            }
        }
    }

    public void setStoreOpenStatus(String storeId, boolean isOpen) {
        if (TextUtils.isEmpty(storeId)) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("is_open", isOpen ? 1 : 0);
        db.update("stores", cv, "id = ?", new String[]{storeId});
        enqueueSyncInternal(db, "store", "TOGGLE_OPEN",
                "{\"shop_id\":\"" + storeId + "\",\"is_open\":" + isOpen + "}");
    }

    public void updateStoreFullProfile(String storeId, String name, String category, String description,
                                       String address, double lat, double lng,
                                       String openHours, double deliveryRadiusKm,
                                       double baseShippingIdr, double freeShippingMinIdr,
                                       boolean allowPickup, boolean allowDelivery,
                                       boolean isOpen, String avatarUri, String bannerUri) {
        if (TextUtils.isEmpty(storeId)) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ensureStoreOpsExtTable(db);
        db.beginTransaction();
        try {
            ContentValues cv = new ContentValues();
            cv.put("name", name);
            cv.put("category", category);
            cv.put("description", description);
            cv.put("address", address);
            cv.put("latitude", lat);
            cv.put("longitude", lng);
            cv.put("open_hours", openHours);
            cv.put("delivery_radius_km", Math.max(0.0, deliveryRadiusKm));
            cv.put("is_open", isOpen ? 1 : 0);
            if (!TextUtils.isEmpty(avatarUri)) cv.put("avatar_uri", avatarUri);
            if (!TextUtils.isEmpty(bannerUri)) cv.put("banner_uri", bannerUri);
            db.update("stores", cv, "id = ?", new String[]{storeId});

            ContentValues ext = new ContentValues();
            ext.put("store_id", storeId);
            ext.put("base_shipping_idr", Math.max(0.0, baseShippingIdr));
            ext.put("free_shipping_min_idr", Math.max(0.0, freeShippingMinIdr));
            ext.put("allow_pickup", allowPickup ? 1 : 0);
            ext.put("allow_delivery", allowDelivery ? 1 : 0);
            db.insertWithOnConflict("store_ops_ext", null, ext, SQLiteDatabase.CONFLICT_REPLACE);

            ContentValues nameCv = new ContentValues();
            nameCv.put("store_name", name);
            db.update("products", nameCv, "store_id = ?", new String[]{storeId});
            db.update("cart_items", nameCv, "store_id = ?", new String[]{storeId});
            enqueueSyncInternal(db, "store", "UPDATE_PROFILE", "{\"shop_id\":\"" + storeId + "\"}");
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    // ==================== PRODUCTS ====================

    /** Returns active products for Buyer surfaces. */
    public List<Product> getAllProducts() {
        List<Product> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT * FROM products WHERE COALESCE(is_active, 1) = 1 ORDER BY updated_at DESC, sold_count DESC",
                null)) {
            while (c.moveToNext()) {
                list.add(readProduct(c));
            }
        }
        return list;
    }

    /** Returns active products for a specific store (Buyer Store Profile). */
    public List<Product> getProductsByStore(String storeId) {
        List<Product> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT * FROM products WHERE store_id = ? AND COALESCE(is_active, 1) = 1 ORDER BY sold_count DESC",
                new String[]{storeId})) {
            while (c.moveToNext()) {
                list.add(readProduct(c));
            }
        }
        return list;
    }

    /** Returns ALL products (active + archived) owned by the seller store. */
    public List<Product> getSellerProducts(String storeId) {
        List<Product> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT * FROM products WHERE store_id = ? ORDER BY is_active DESC, updated_at DESC",
                new String[]{storeId})) {
            while (c.moveToNext()) {
                list.add(readProduct(c));
            }
        }
        return list;
    }

    public Product getProductById(String productId) {
        if (productId == null) return null;
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT * FROM products WHERE id = ? OR sku = ?", new String[]{productId, productId})) {
            if (c.moveToFirst()) return readProduct(c);
        }
        return null;
    }

    public String getStoreIdForProduct(String productId) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT store_id FROM products WHERE id = ?", new String[]{productId})) {
            if (c.moveToFirst() && !c.isNull(0)) return c.getString(0);
        }
        return "st-1";
    }

    public String getStoreNameForProduct(String productId) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT store_name FROM products WHERE id = ?", new String[]{productId})) {
            if (c.moveToFirst() && !c.isNull(0)) return c.getString(0);
        }
        return "Galeri Kriya Bu Siti";
    }

    public void addSellerProduct(String name, String category, double price, String description) {
        addSellerProduct(sessionManager.getActiveSellerStoreId(), name, category, price, 0,
                10, 500, description, "img_tas_mendong.png", true, true);
    }

    public void addSellerProduct(String name, String category, double price,
                                 String description, String imageUrl, boolean customizable) {
        addSellerProduct(sessionManager.getActiveSellerStoreId(), name, category, price, 0,
                10, 500, description, imageUrl, customizable, true);
    }

    public String addSellerProduct(String storeId, String name, String category, double price,
                                   double originalPrice, int stock, int weightGram,
                                   String description, String imageUrl, boolean customizable, boolean active) {
        Store store = getStoreById(storeId);
        String resolvedStoreId = store != null ? store.getId() : "st-1";
        String resolvedStoreName = store != null ? store.getName() : "Galeri Kriya Bu Siti";
        long now = System.currentTimeMillis();
        String id = newId("prod");
        String sku = "WRK-" + id.substring(5, 11).toUpperCase(Locale.US);

        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues cv = new ContentValues();
            cv.put("id", id);
            cv.put("sku", sku);
            cv.put("store_id", resolvedStoreId);
            cv.put("store_name", resolvedStoreName);
            cv.put("name", name);
            cv.put("category", category);
            cv.put("description", description);
            cv.put("price", price);
            cv.put("original_price", originalPrice > price ? originalPrice : 0);
            cv.put("stock", Math.max(0, stock));
            cv.put("weight_gram", Math.max(50, weightGram));
            cv.put("image_url", !TextUtils.isEmpty(imageUrl) ? imageUrl : "img_tas_mendong.png");
            cv.put("rating", 5.0);
            cv.put("sold_count", 0);
            cv.put("customizable", customizable ? 1 : 0);
            cv.put("is_active", active ? 1 : 0);
            cv.put("created_at", now);
            cv.put("updated_at", now);
            db.insert("products", null, cv);
            enqueueSyncInternal(db, "product", "CREATE", "{\"id\":\"" + id + "\"}");
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return id;
    }

    public void updateSellerProduct(String productId, String name, String category,
                                    double price, String description, String imageUrl, boolean customizable) {
        Product existing = getProductById(productId);
        if (existing == null) return;
        updateSellerProduct(productId, name, category, price, existing.getOriginalPrice(),
                existing.getStock(), existing.getWeightGram(), description, imageUrl, customizable, existing.isActive());
    }

    public void updateSellerProduct(String productId, String name, String category, double price,
                                    double originalPrice, int stock, int weightGram,
                                    String description, String imageUrl, boolean customizable, boolean active) {
        if (productId == null) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues cv = new ContentValues();
            cv.put("name", name);
            cv.put("category", category);
            cv.put("price", price);
            cv.put("original_price", originalPrice > price ? originalPrice : 0);
            cv.put("stock", Math.max(0, stock));
            cv.put("weight_gram", Math.max(50, weightGram));
            cv.put("description", description);
            if (!TextUtils.isEmpty(imageUrl)) {
                cv.put("image_url", imageUrl);
            }
            cv.put("customizable", customizable ? 1 : 0);
            cv.put("is_active", active ? 1 : 0);
            cv.put("updated_at", System.currentTimeMillis());
            db.update("products", cv, "id = ?", new String[]{productId});
            enqueueSyncInternal(db, "product", "UPDATE", "{\"id\":\"" + productId + "\"}");
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void setProductActive(String productId, boolean active) {
        if (productId == null) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("is_active", active ? 1 : 0);
        cv.put("updated_at", System.currentTimeMillis());
        db.update("products", cv, "id = ?", new String[]{productId});
    }

    public void deleteSellerProduct(String productId) {
        if (productId == null) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("products", "id = ?", new String[]{productId});
            db.delete("cart_items", "product_id = ?", new String[]{productId});
            db.delete("wishlist", "product_id = ?", new String[]{productId});
            db.delete("recently_viewed", "product_id = ?", new String[]{productId});
            ContentValues unlink = new ContentValues();
            unlink.putNull("tagged_product_id");
            db.update("published_reels", unlink, "tagged_product_id = ?", new String[]{productId});
            enqueueSyncInternal(db, "product", "DELETE", "{\"id\":\"" + productId + "\"}");
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private Product readProduct(Cursor c) {
        Product p = new Product(
                c.getString(c.getColumnIndexOrThrow("id")),
                c.getString(c.getColumnIndexOrThrow("sku")),
                c.getString(c.getColumnIndexOrThrow("name")),
                c.getString(c.getColumnIndexOrThrow("category")),
                c.getString(c.getColumnIndexOrThrow("description")),
                c.getDouble(c.getColumnIndexOrThrow("price")),
                c.getString(c.getColumnIndexOrThrow("image_url")),
                c.getInt(c.getColumnIndexOrThrow("customizable")) == 1
        );
        int storeIdIdx = c.getColumnIndex("store_id");
        if (storeIdIdx >= 0 && !c.isNull(storeIdIdx)) p.setStoreId(c.getString(storeIdIdx));
        int storeNameIdx = c.getColumnIndex("store_name");
        if (storeNameIdx >= 0 && !c.isNull(storeNameIdx)) p.setStoreName(c.getString(storeNameIdx));
        int ratingIdx = c.getColumnIndex("rating");
        if (ratingIdx >= 0 && !c.isNull(ratingIdx)) p.setRating(c.getDouble(ratingIdx));
        int soldIdx = c.getColumnIndex("sold_count");
        if (soldIdx >= 0 && !c.isNull(soldIdx)) p.setSoldCount(c.getInt(soldIdx));
        int stockIdx = c.getColumnIndex("stock");
        if (stockIdx >= 0 && !c.isNull(stockIdx)) p.setStock(c.getInt(stockIdx));
        int lowIdx = c.getColumnIndex("low_stock_threshold");
        if (lowIdx >= 0 && !c.isNull(lowIdx)) p.setLowStockThreshold(c.getInt(lowIdx));
        int consIdx = c.getColumnIndex("is_consignment");
        if (consIdx >= 0 && !c.isNull(consIdx)) p.setConsignment(c.getInt(consIdx) == 1);
        int feeIdx = c.getColumnIndex("consignment_fee_pct");
        if (feeIdx >= 0 && !c.isNull(feeIdx)) p.setConsignmentFeePct(c.getDouble(feeIdx));
        int activeIdx = c.getColumnIndex("is_active");
        if (activeIdx >= 0 && !c.isNull(activeIdx)) p.setActive(c.getInt(activeIdx) == 1);
        int origIdx = c.getColumnIndex("original_price");
        if (origIdx >= 0 && !c.isNull(origIdx)) p.setOriginalPrice(c.getDouble(origIdx));
        int wtIdx = c.getColumnIndex("weight_gram");
        if (wtIdx >= 0 && !c.isNull(wtIdx)) p.setWeightGram(c.getInt(wtIdx));
        int caIdx = c.getColumnIndex("created_at");
        if (caIdx >= 0 && !c.isNull(caIdx)) p.setCreatedAt(c.getLong(caIdx));
        int uaIdx = c.getColumnIndex("updated_at");
        if (uaIdx >= 0 && !c.isNull(uaIdx)) p.setUpdatedAt(c.getLong(uaIdx));
        return p;
    }

    // ==================== SELLER STATS ====================

    public SellerStats getSellerStats(String storeId) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        int active = 0, archived = 0, lowStock = 0, unitsSold = 0;
        try (Cursor c = db.rawQuery(
                "SELECT is_active, stock, COALESCE(low_stock_threshold, 5), sold_count FROM products WHERE store_id = ?",
                new String[]{storeId})) {
            while (c.moveToNext()) {
                boolean isAct = c.getInt(0) == 1;
                int stock = c.getInt(1);
                int threshold = c.getInt(2);
                if (isAct) {
                    active++;
                    if (stock <= threshold) lowStock++;
                } else {
                    archived++;
                }
                unitsSold += c.getInt(3);
            }
        }

        int pending = 0, shipped = 0, returns = 0, completed = 0;
        double revenue = 0;
        try (Cursor c = db.rawQuery(
                "SELECT status, grand_total FROM orders WHERE store_id = ? OR (store_id IS NULL AND store_name = (SELECT name FROM stores WHERE id = ?))",
                new String[]{storeId, storeId})) {
            while (c.moveToNext()) {
                String st = c.getString(0);
                double total = c.getDouble(1);
                if (OrderStateMachine.STATUS_PACKED.equals(st)) {
                    pending++;
                    revenue += total;
                } else if (OrderStateMachine.STATUS_SHIPPED.equals(st)) {
                    shipped++;
                    revenue += total;
                } else if (OrderStateMachine.STATUS_RETURN.equals(st)) {
                    returns++;
                } else if (OrderStateMachine.STATUS_TO_REVIEW.equals(st)
                        || OrderStateMachine.STATUS_COMPLETED.equals(st)) {
                    completed++;
                    revenue += total;
                }
            }
        }

        int activeVouchers = 0;
        try (Cursor c = db.rawQuery(
                "SELECT COUNT(*) FROM store_vouchers WHERE store_id = ? AND is_active = 1",
                new String[]{storeId})) {
            if (c.moveToFirst()) activeVouchers = c.getInt(0);
        }

        return new SellerStats(active, archived, lowStock, pending, shipped, returns,
                completed, revenue, unitsSold, activeVouchers);
    }

    // ==================== WISHLIST & RECENTLY VIEWED ====================

    public boolean isWishlisted(String productId) {
        if (productId == null) return false;
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT 1 FROM wishlist WHERE product_id = ?", new String[]{productId})) {
            return c.moveToFirst();
        }
    }

    public boolean toggleWishlist(String productId) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        if (isWishlisted(productId)) {
            db.delete("wishlist", "product_id = ?", new String[]{productId});
            return false;
        } else {
            ContentValues cv = new ContentValues();
            cv.put("product_id", productId);
            cv.put("added_at", System.currentTimeMillis());
            db.insert("wishlist", null, cv);
            return true;
        }
    }

    public List<Product> getWishlistProducts() {
        List<Product> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT p.* FROM products p INNER JOIN wishlist w ON p.id = w.product_id ORDER BY w.added_at DESC",
                null)) {
            while (c.moveToNext()) list.add(readProduct(c));
        }
        return list;
    }

    public void recordRecentlyViewed(String productId) {
        if (productId == null) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("product_id", productId);
        cv.put("viewed_at", System.currentTimeMillis());
        db.insertWithOnConflict("recently_viewed", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public List<Product> getRecentlyViewedProducts() {
        List<Product> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT p.* FROM products p INNER JOIN recently_viewed r ON p.id = r.product_id ORDER BY r.viewed_at DESC",
                null)) {
            while (c.moveToNext()) list.add(readProduct(c));
        }
        return list;
    }

    public void clearRecentlyViewed() {
        dbHelper.getWritableDatabase().delete("recently_viewed", null, null);
    }

    // ==================== CART ====================

    public boolean addToCart(Product product, int qty, String variant) {
        if (product == null || qty <= 0) return false;
        Product fresh = getProductById(product.getId());
        if (fresh == null || !fresh.isActive() || fresh.getStock() <= 0) return false;

        SQLiteDatabase db = dbHelper.getWritableDatabase();
        String safeVariant = variant != null ? variant : "";

        try (Cursor c = db.rawQuery(
                "SELECT id, quantity FROM cart_items WHERE product_id = ? AND variant = ?",
                new String[]{fresh.getId(), safeVariant})) {
            if (c.moveToFirst()) {
                String id = c.getString(0);
                int currentQty = c.getInt(1);
                if (currentQty + qty > fresh.getStock()) return false;
                ContentValues cv = new ContentValues();
                cv.put("quantity", currentQty + qty);
                cv.put("unit_price", fresh.getPrice());
                cv.put("is_selected", 1);
                db.update("cart_items", cv, "id = ?", new String[]{id});
                return true;
            }
        }

        if (qty > fresh.getStock()) return false;
        ContentValues cv = new ContentValues();
        cv.put("id", newId("cart"));
        cv.put("product_id", fresh.getId());
        cv.put("store_id", fresh.getStoreId() != null ? fresh.getStoreId() : "st-1");
        cv.put("store_name", fresh.getStoreName() != null ? fresh.getStoreName() : "Galeri Kriya Bu Siti");
        cv.put("product_name", fresh.getName());
        cv.put("image_url", fresh.getImageUrl());
        cv.put("variant", safeVariant);
        cv.put("unit_price", fresh.getPrice());
        cv.put("quantity", qty);
        cv.put("is_selected", 1);
        db.insert("cart_items", null, cv);
        return true;
    }

    /** Eliminates N+1 queries using LEFT JOIN with products. */
    public List<CartItem> getCartItems() {
        List<CartItem> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        String sql = "SELECT c.*, p.sku AS p_sku, p.name AS p_name, p.category AS p_category, "
                + "p.description AS p_desc, p.price AS p_price, p.image_url AS p_img, "
                + "p.customizable AS p_custom, p.stock AS p_stock, p.weight_gram AS p_weight, "
                + "p.is_active AS p_active "
                + "FROM cart_items c LEFT JOIN products p ON c.product_id = p.id";
        try (Cursor c = db.rawQuery(sql, null)) {
            while (c.moveToNext()) {
                String prodId = c.getString(c.getColumnIndexOrThrow("product_id"));
                String storeId = c.getString(c.getColumnIndexOrThrow("store_id"));
                String storeName = c.getString(c.getColumnIndexOrThrow("store_name"));
                double fallbackPrice = c.getDouble(c.getColumnIndexOrThrow("unit_price"));

                int pNameIdx = c.getColumnIndex("p_name");
                Product prod;
                if (pNameIdx >= 0 && !c.isNull(pNameIdx)) {
                    prod = new Product(
                            prodId,
                            c.getString(c.getColumnIndexOrThrow("p_sku")),
                            c.getString(pNameIdx),
                            c.getString(c.getColumnIndexOrThrow("p_category")),
                            c.getString(c.getColumnIndexOrThrow("p_desc")),
                            c.getDouble(c.getColumnIndexOrThrow("p_price")),
                            c.getString(c.getColumnIndexOrThrow("p_img")),
                            c.getInt(c.getColumnIndexOrThrow("p_custom")) == 1
                    );
                    prod.setStoreId(storeId);
                    prod.setStoreName(storeName);
                    prod.setStock(c.getInt(c.getColumnIndexOrThrow("p_stock")));
                    prod.setWeightGram(c.getInt(c.getColumnIndexOrThrow("p_weight")));
                    prod.setActive(c.getInt(c.getColumnIndexOrThrow("p_active")) == 1);
                } else {
                    prod = new Product(prodId, prodId,
                            c.getString(c.getColumnIndexOrThrow("product_name")),
                            storeName, "", fallbackPrice,
                            c.getString(c.getColumnIndexOrThrow("image_url")), false);
                    prod.setStoreId(storeId);
                    prod.setStoreName(storeName);
                    prod.setStock(0);
                    prod.setActive(false);
                }

                CartItem ci = new CartItem(
                        c.getString(c.getColumnIndexOrThrow("id")),
                        prod,
                        c.getInt(c.getColumnIndexOrThrow("quantity")),
                        c.getString(c.getColumnIndexOrThrow("variant")),
                        prod.getPrice() > 0 ? prod.getPrice() : fallbackPrice
                );
                ci.setStoreId(storeId);
                ci.setStoreName(storeName);
                ci.setSelected(c.getInt(c.getColumnIndexOrThrow("is_selected")) == 1);
                list.add(ci);
            }
        }
        return list;
    }

    public List<CartItem> getSelectedCartItems() {
        List<CartItem> selected = new ArrayList<>();
        for (CartItem item : getCartItems()) {
            if (item.isSelected()) selected.add(item);
        }
        return selected;
    }

    public void setCartItemSelected(String cartItemId, boolean selected) {
        if (cartItemId == null) return;
        ContentValues cv = new ContentValues();
        cv.put("is_selected", selected ? 1 : 0);
        dbHelper.getWritableDatabase().update("cart_items", cv, "id = ?", new String[]{cartItemId});
    }

    public boolean updateCartQuantity(String cartItemId, int newQty) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        if (newQty <= 0) {
            db.delete("cart_items", "id = ?", new String[]{cartItemId});
            return true;
        }
        try (Cursor c = db.rawQuery(
                "SELECT p.stock FROM cart_items ci LEFT JOIN products p ON ci.product_id = p.id WHERE ci.id = ?",
                new String[]{cartItemId})) {
            if (c.moveToFirst() && !c.isNull(0)) {
                int stock = c.getInt(0);
                if (newQty > stock) return false;
            }
        }
        ContentValues cv = new ContentValues();
        cv.put("quantity", newQty);
        db.update("cart_items", cv, "id = ?", new String[]{cartItemId});
        return true;
    }

    public void clearCart() {
        dbHelper.getWritableDatabase().delete("cart_items", null, null);
    }

    public void upsertRemoteChatMessage(String msgId, String threadId, boolean fromBuyer,
                                        String messageType, String content, long timestampMs) {
        if (TextUtils.isEmpty(msgId) || TextUtils.isEmpty(threadId) || TextUtils.isEmpty(content)) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("id", msgId);
        cv.put("thread_id", threadId);
        cv.put("from_buyer", fromBuyer ? 1 : 0);
        cv.put("message_type", !TextUtils.isEmpty(messageType) ? messageType : ChatMessage.TYPE_TEXT);
        cv.put("content", content);
        cv.put("timestamp", timestampMs > 0 ? timestampMs : System.currentTimeMillis());
        db.insertWithOnConflict("chat_messages", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public void upsertBuyerProductReview(String reviewId, String productId, String storeId,
                                         String productName, String buyerName, float rating,
                                         String comment, String sellerReply, long createdAtMs) {
        if (TextUtils.isEmpty(productId)) return;
        String safeBuyer = !TextUtils.isEmpty(buyerName) ? buyerName : sessionManager.getUserName();
        String safeId = !TextUtils.isEmpty(reviewId) ? reviewId : newId("rev");
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ensureReviewRepliesTable(db);
        db.beginTransaction();
        try {
            // Avoid duplicate local review rows for same buyer + product when editing
            db.delete("reviews", "product_id = ? AND buyer_name = ?", new String[]{productId, safeBuyer});
            ContentValues rCv = new ContentValues();
            rCv.put("id", safeId);
            rCv.put("order_id", "");
            rCv.put("product_id", productId);
            rCv.put("product_name", !TextUtils.isEmpty(productName) ? productName : "Produk Kriya");
            rCv.put("store_id", !TextUtils.isEmpty(storeId) ? storeId : "st-1");
            rCv.put("rating", Math.max(1f, Math.min(5f, rating)));
            rCv.put("comment", comment != null ? comment.trim() : "");
            rCv.put("buyer_name", safeBuyer);
            rCv.put("created_at", createdAtMs > 0 ? createdAtMs : System.currentTimeMillis());
            db.insertWithOnConflict("reviews", null, rCv, SQLiteDatabase.CONFLICT_REPLACE);

            if (!TextUtils.isEmpty(sellerReply)) {
                ContentValues repCv = new ContentValues();
                repCv.put("review_id", safeId);
                repCv.put("reply_text", sellerReply);
                repCv.put("replied_at", System.currentTimeMillis());
                db.insertWithOnConflict("review_replies", null, repCv, SQLiteDatabase.CONFLICT_REPLACE);
            }

            db.execSQL("UPDATE products SET rating = ROUND(COALESCE((SELECT AVG(rating) FROM reviews WHERE product_id = ?), 0), 1) WHERE id = ?",
                    new Object[]{productId, productId});
            if (!TextUtils.isEmpty(storeId)) {
                db.execSQL("UPDATE stores SET rating = ROUND(COALESCE((SELECT AVG(rating) FROM reviews WHERE store_id = ?), rating), 1) WHERE id = ?",
                        new Object[]{storeId, storeId});
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void upsertRemoteProductQuestion(String id, String productId, String shopId,
                                            String userName, boolean isSeller, String body,
                                            long createdAtMs) {
        if (TextUtils.isEmpty(id) || TextUtils.isEmpty(productId) || TextUtils.isEmpty(body)) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ensureProductQuestionsTable(db);
        ContentValues cv = new ContentValues();
        cv.put("id", id);
        cv.put("product_id", productId);
        cv.put("shop_id", shopId != null ? shopId : "");
        cv.put("user_name", !TextUtils.isEmpty(userName) ? userName : "Sobat Kriya");
        cv.put("is_seller", isSeller ? 1 : 0);
        cv.put("body", body);
        cv.put("created_at", createdAtMs > 0 ? createdAtMs : System.currentTimeMillis());
        db.insertWithOnConflict("product_questions", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public void setWalletBalanceLocal(double balanceIdr) {
        sessionManager.setWalletBalance(Math.max(0.0, balanceIdr));
    }

    public void syncRemoteWallet(double balanceIdr, List<WalletTransaction> remoteTxs) {
        sessionManager.setWalletBalance(Math.max(0.0, balanceIdr));
        if (remoteTxs == null) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            db.delete("wallet_transactions", null, null);
            for (WalletTransaction tx : remoteTxs) {
                ContentValues cv = new ContentValues();
                cv.put("id", tx.getId());
                cv.put("title", tx.getTitle());
                cv.put("type", tx.getType());
                cv.put("amount", tx.getAmount());
                cv.put("timestamp", tx.getTimestamp());
                db.insertWithOnConflict("wallet_transactions", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void clearSelectedCartItems() {
        dbHelper.getWritableDatabase().delete("cart_items", "is_selected = 1", null);
    }

    // ==================== ADDRESSES ====================

    private void ensureAddressExtTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS user_address_ext ("
                + "address_id TEXT PRIMARY KEY,"
                + "province TEXT DEFAULT '',"
                + "city TEXT DEFAULT '',"
                + "district TEXT DEFAULT '',"
                + "subdistrict TEXT DEFAULT '',"
                + "postal_code TEXT DEFAULT '',"
                + "landmark TEXT DEFAULT '')");
    }

    public List<UserAddress> getAddresses() {
        List<UserAddress> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ensureAddressExtTable(db);
        String sql = "SELECT a.*, e.province, e.city, e.district, e.subdistrict, e.postal_code, e.landmark "
                + "FROM user_addresses a LEFT JOIN user_address_ext e ON a.id = e.address_id "
                + "ORDER BY a.is_primary DESC";
        try (Cursor c = db.rawQuery(sql, null)) {
            while (c.moveToNext()) {
                UserAddress ua = new UserAddress(
                        c.getString(c.getColumnIndexOrThrow("id")),
                        c.getString(c.getColumnIndexOrThrow("label")),
                        c.getString(c.getColumnIndexOrThrow("recipient_name")),
                        c.getString(c.getColumnIndexOrThrow("phone")),
                        c.getString(c.getColumnIndexOrThrow("full_address")),
                        c.getDouble(c.getColumnIndexOrThrow("latitude")),
                        c.getDouble(c.getColumnIndexOrThrow("longitude")),
                        c.getInt(c.getColumnIndexOrThrow("is_primary")) == 1
                );
                int pIdx = c.getColumnIndex("province");
                if (pIdx >= 0 && !c.isNull(pIdx)) ua.setProvince(c.getString(pIdx));
                int cIdx = c.getColumnIndex("city");
                if (cIdx >= 0 && !c.isNull(cIdx)) ua.setCity(c.getString(cIdx));
                int dIdx = c.getColumnIndex("district");
                if (dIdx >= 0 && !c.isNull(dIdx)) ua.setDistrict(c.getString(dIdx));
                int sIdx = c.getColumnIndex("subdistrict");
                if (sIdx >= 0 && !c.isNull(sIdx)) ua.setSubdistrict(c.getString(sIdx));
                int pcIdx = c.getColumnIndex("postal_code");
                if (pcIdx >= 0 && !c.isNull(pcIdx)) ua.setPostalCode(c.getString(pcIdx));
                int lIdx = c.getColumnIndex("landmark");
                if (lIdx >= 0 && !c.isNull(lIdx)) ua.setLandmark(c.getString(lIdx));
                list.add(ua);
            }
        }
        return list;
    }

    public UserAddress getPrimaryAddress() {
        List<UserAddress> all = getAddresses();
        return all.isEmpty() ? null : all.get(0);
    }

    public void addAddress(String label, String recipient, String phone, String fullAddress, boolean primary) {
        addAddress(label, recipient, phone, fullAddress, -7.3274, 108.2207, primary);
    }

    public void addAddress(String label, String recipient, String phone, String fullAddress,
                           double latitude, double longitude, boolean primary) {
        saveCompleteAddress(null, label, recipient, phone, "", "", "", "", "",
                fullAddress, "", latitude, longitude, primary);
    }

    public String saveCompleteAddress(String remoteIdOrNull, String label, String recipient, String phone,
                                      String province, String city, String district, String subdistrict,
                                      String postalCode, String fullAddress, String landmark,
                                      double latitude, double longitude, boolean primary) {
        String id = !TextUtils.isEmpty(remoteIdOrNull) ? remoteIdOrNull : newId("addr");
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ensureAddressExtTable(db);
        db.beginTransaction();
        try {
            if (primary) {
                ContentValues reset = new ContentValues();
                reset.put("is_primary", 0);
                db.update("user_addresses", reset, null, null);
            }
            ContentValues cv = new ContentValues();
            cv.put("id", id);
            cv.put("label", !TextUtils.isEmpty(label) ? label : "Rumah");
            cv.put("recipient_name", recipient);
            cv.put("phone", phone);
            cv.put("full_address", fullAddress);
            cv.put("latitude", latitude);
            cv.put("longitude", longitude);
            cv.put("is_primary", primary ? 1 : 0);
            db.insertWithOnConflict("user_addresses", null, cv, SQLiteDatabase.CONFLICT_REPLACE);

            ContentValues ext = new ContentValues();
            ext.put("address_id", id);
            ext.put("province", province != null ? province : "");
            ext.put("city", city != null ? city : "");
            ext.put("district", district != null ? district : "");
            ext.put("subdistrict", subdistrict != null ? subdistrict : "");
            ext.put("postal_code", postalCode != null ? postalCode : "");
            ext.put("landmark", landmark != null ? landmark : "");
            db.insertWithOnConflict("user_address_ext", null, ext, SQLiteDatabase.CONFLICT_REPLACE);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        return id;
    }

    // ==================== WALLET & KOIN KRIYA ====================

    public double getWalletBalance() {
        return sessionManager.getWalletBalance();
    }

    public int getKoinKriya() {
        return sessionManager.getKoinKriya();
    }

    public void topUpWallet(double amount, String title) {
        if (amount <= 0) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            recordWalletTxInternal(db, title, "TOPUP", amount);
            db.setTransactionSuccessful();
            sessionManager.setWalletBalance(sessionManager.getWalletBalance() + amount);
        } finally {
            db.endTransaction();
        }
    }

    public boolean withdrawWallet(double amount, String bank) {
        double current = sessionManager.getWalletBalance();
        if (amount <= 0 || amount > current) return false;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            recordWalletTxInternal(db, "Tarik Dana ke " + bank, "WITHDRAW", -amount);
            db.setTransactionSuccessful();
            sessionManager.setWalletBalance(current - amount);
            return true;
        } finally {
            db.endTransaction();
        }
    }

    public boolean hasCheckedInToday() {
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        return today.equals(sessionManager.getLastCheckInDate());
    }

    /** Returns updated coin total, or -1 if already checked in today. */
    public int dailyCheckInCoins() {
        String today = new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
        if (today.equals(sessionManager.getLastCheckInDate())) {
            return -1;
        }
        int next = sessionManager.getKoinKriya() + 50;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            recordCoinHistoryInternal(db, "Check-in Harian", 50);
            db.setTransactionSuccessful();
            sessionManager.setKoinKriya(next);
            sessionManager.setLastCheckInDate(today);
        } finally {
            db.endTransaction();
        }
        return next;
    }

    public List<CoinHistoryEntry> getCoinHistory() {
        List<CoinHistoryEntry> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT * FROM coin_history ORDER BY timestamp DESC", null)) {
            while (c.moveToNext()) {
                list.add(new CoinHistoryEntry(
                        c.getString(c.getColumnIndexOrThrow("id")),
                        c.getString(c.getColumnIndexOrThrow("title")),
                        c.getInt(c.getColumnIndexOrThrow("delta")),
                        c.getLong(c.getColumnIndexOrThrow("timestamp"))
                ));
            }
        }
        return list;
    }

    private void recordCoinHistoryInternal(SQLiteDatabase db, String title, int delta) {
        ContentValues cv = new ContentValues();
        cv.put("id", newId("c"));
        cv.put("title", title);
        cv.put("delta", delta);
        cv.put("timestamp", System.currentTimeMillis());
        db.insert("coin_history", null, cv);
    }

    private void recordWalletTxInternal(SQLiteDatabase db, String title, String type, double amount) {
        ContentValues cv = new ContentValues();
        cv.put("id", newId("w"));
        cv.put("title", title);
        cv.put("type", type);
        cv.put("amount", amount);
        cv.put("timestamp", System.currentTimeMillis());
        db.insert("wallet_transactions", null, cv);
    }

    public List<WalletTransaction> getWalletTransactions() {
        List<WalletTransaction> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT * FROM wallet_transactions ORDER BY timestamp DESC", null)) {
            while (c.moveToNext()) {
                list.add(new WalletTransaction(
                        c.getString(c.getColumnIndexOrThrow("id")),
                        c.getString(c.getColumnIndexOrThrow("title")),
                        c.getString(c.getColumnIndexOrThrow("type")),
                        c.getDouble(c.getColumnIndexOrThrow("amount")),
                        c.getLong(c.getColumnIndexOrThrow("timestamp"))
                ));
            }
        }
        return list;
    }

    // ==================== STORE VOUCHERS (SELLER) & CLAIMED (BUYER) ====================

    public List<StoreVoucher> getAllActiveStoreVouchers() {
        return queryStoreVouchers("WHERE v.is_active = 1", null);
    }

    public List<StoreVoucher> getStoreVouchersByStore(String storeId, boolean onlyActive) {
        String where = onlyActive
                ? "WHERE v.store_id = ? AND v.is_active = 1"
                : "WHERE v.store_id = ?";
        return queryStoreVouchers(where, new String[]{storeId});
    }

    private List<StoreVoucher> queryStoreVouchers(String whereClause, String[] args) {
        List<StoreVoucher> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        String sql = "SELECT v.*, COALESCE(s.name, 'WarungKa') AS store_name "
                + "FROM store_vouchers v LEFT JOIN stores s ON v.store_id = s.id "
                + whereClause + " ORDER BY v.created_at DESC";
        try (Cursor c = db.rawQuery(sql, args)) {
            while (c.moveToNext()) {
                list.add(readStoreVoucher(c));
            }
        }
        return list;
    }

    private StoreVoucher readStoreVoucher(Cursor c) {
        int sNameIdx = c.getColumnIndex("store_name");
        return new StoreVoucher(
                c.getString(c.getColumnIndexOrThrow("id")),
                c.getString(c.getColumnIndexOrThrow("store_id")),
                sNameIdx >= 0 && !c.isNull(sNameIdx) ? c.getString(sNameIdx) : "WarungKa",
                c.getString(c.getColumnIndexOrThrow("code")),
                c.getString(c.getColumnIndexOrThrow("title")),
                c.getDouble(c.getColumnIndexOrThrow("discount_amount")),
                c.getDouble(c.getColumnIndexOrThrow("min_spend")),
                c.getInt(c.getColumnIndexOrThrow("quota")),
                c.getInt(c.getColumnIndexOrThrow("used_count")),
                c.getLong(c.getColumnIndexOrThrow("expiry_at")),
                c.getString(c.getColumnIndexOrThrow("category")),
                c.getInt(c.getColumnIndexOrThrow("is_active")) == 1
        );
    }

    public StoreVoucher findStoreVoucherByCode(String rawCode) {
        if (TextUtils.isEmpty(rawCode)) return null;
        String code = rawCode.trim().toUpperCase(Locale.US);
        List<StoreVoucher> list = queryStoreVouchers("WHERE UPPER(v.code) = ? AND v.is_active = 1", new String[]{code});
        return list.isEmpty() ? null : list.get(0);
    }

    public String createStoreVoucher(String storeId, String code, String title,
                                     double discountAmount, double minSpend, int quota,
                                     String category, long expiryAt) {
        String id = newId("sv");
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("id", id);
        cv.put("store_id", storeId);
        cv.put("code", code.trim().toUpperCase(Locale.US));
        cv.put("title", title.trim());
        cv.put("discount_amount", discountAmount);
        cv.put("min_spend", Math.max(0, minSpend));
        cv.put("quota", Math.max(1, quota));
        cv.put("used_count", 0);
        cv.put("expiry_at", expiryAt);
        cv.put("category", !TextUtils.isEmpty(category) ? category : "Voucher Toko");
        cv.put("is_active", 1);
        cv.put("created_at", System.currentTimeMillis());
        db.insert("store_vouchers", null, cv);

        // Update store highlight badge
        ContentValues stCv = new ContentValues();
        stCv.put("active_voucher", title.trim());
        db.update("stores", stCv, "id = ?", new String[]{storeId});
        return id;
    }

    public void updateStoreVoucher(String voucherId, String code, String title,
                                   double discountAmount, double minSpend, int quota, String category) {
        if (TextUtils.isEmpty(voucherId)) return;
        ContentValues cv = new ContentValues();
        cv.put("code", code.trim().toUpperCase(Locale.US));
        cv.put("title", title.trim());
        cv.put("discount_amount", discountAmount);
        cv.put("min_spend", Math.max(0, minSpend));
        cv.put("quota", Math.max(1, quota));
        cv.put("category", !TextUtils.isEmpty(category) ? category : "Voucher Toko");
        dbHelper.getWritableDatabase().update("store_vouchers", cv, "id = ?", new String[]{voucherId});
    }

    public void setStoreVoucherActive(String voucherId, boolean active) {
        ContentValues cv = new ContentValues();
        cv.put("is_active", active ? 1 : 0);
        dbHelper.getWritableDatabase().update("store_vouchers", cv, "id = ?", new String[]{voucherId});
    }

    public void deleteStoreVoucher(String voucherId) {
        dbHelper.getWritableDatabase().delete("store_vouchers", "id = ?", new String[]{voucherId});
    }

    public boolean claimStoreVoucher(StoreVoucher sv) {
        if (sv == null || !sv.isActive() || sv.getRemainingQuota() <= 0) return false;
        claimVoucher(sv.getId(), sv.getTitle(), sv.getDiscountAmount(), sv.getMinSpend(),
                sv.getCategory(), sv.getStoreId(), sv.getCode(), sv.getExpiryAt());
        return true;
    }

    public void claimVoucher(String id, String title, double discount, double minSpend, String category) {
        claimVoucher(id, title, discount, minSpend, category, null, "", 0L);
    }

    public void claimVoucher(String id, String title, double discount, double minSpend,
                             String category, String storeId, String code, long expiresAt) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("id", id);
        cv.put("title", title);
        cv.put("discount_amount", discount);
        cv.put("min_spend", minSpend);
        cv.put("category", category);
        cv.put("store_id", storeId);
        cv.put("code", code != null ? code : "");
        cv.put("is_used", 0);
        cv.put("expires_at", expiresAt);
        cv.put("claimed_at", System.currentTimeMillis());
        db.insertWithOnConflict("claimed_vouchers", null, cv, SQLiteDatabase.CONFLICT_IGNORE);
    }

    public boolean isVoucherClaimed(String id) {
        if (id == null) return false;
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT 1 FROM claimed_vouchers WHERE id = ?", new String[]{id})) {
            return c.moveToFirst();
        }
    }

    public List<ClaimedVoucher> getClaimedVouchers() {
        return getClaimedVouchers(true);
    }

    public List<ClaimedVoucher> getClaimedVouchers(boolean onlyUnused) {
        List<ClaimedVoucher> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        String sql = onlyUnused
                ? "SELECT * FROM claimed_vouchers WHERE COALESCE(is_used, 0) = 0 ORDER BY claimed_at DESC"
                : "SELECT * FROM claimed_vouchers ORDER BY claimed_at DESC";
        try (Cursor c = db.rawQuery(sql, null)) {
            while (c.moveToNext()) {
                int sIdx = c.getColumnIndex("store_id");
                int codeIdx = c.getColumnIndex("code");
                int usedIdx = c.getColumnIndex("is_used");
                int expIdx = c.getColumnIndex("expires_at");
                list.add(new ClaimedVoucher(
                        c.getString(c.getColumnIndexOrThrow("id")),
                        c.getString(c.getColumnIndexOrThrow("title")),
                        c.getDouble(c.getColumnIndexOrThrow("discount_amount")),
                        c.getDouble(c.getColumnIndexOrThrow("min_spend")),
                        c.getString(c.getColumnIndexOrThrow("category")),
                        sIdx >= 0 && !c.isNull(sIdx) ? c.getString(sIdx) : null,
                        codeIdx >= 0 && !c.isNull(codeIdx) ? c.getString(codeIdx) : "",
                        usedIdx >= 0 && c.getInt(usedIdx) == 1,
                        expIdx >= 0 ? c.getLong(expIdx) : 0L
                ));
            }
        }
        return list;
    }

    // ==================== ORDERS (ATOMIC + MULTI-STORE SPLIT + ESCROW) ====================

    public Order createOrder(List<CartItem> items, double subtotal, double shippingCost,
                             double discount, int usedCoins, String paymentMethod,
                             String deliveryMethod, String addressText) {
        List<Order> orders = createOrdersFromCart(items, shippingCost, null, usedCoins,
                paymentMethod, deliveryMethod, addressText, "", OrderStateMachine.STATUS_PACKED);
        return orders.isEmpty() ? null : orders.get(0);
    }

    public List<Order> createOrdersFromCart(List<CartItem> items, double totalShippingCost,
                                            ClaimedVoucher voucher, int requestedCoins,
                                            String paymentMethod, String deliveryMethod,
                                            String addressText, String buyerNote, String initialStatus) {
        List<Order> createdOrders = new ArrayList<>();
        if (items == null || items.isEmpty()) return createdOrders;

        // Group items by storeId for proper multi-store order splitting
        Map<String, List<CartItem>> byStore = new LinkedHashMap<>();
        double fullSubtotal = 0;
        for (CartItem ci : items) {
            if (ci.getProduct() == null) continue;
            String sId = !TextUtils.isEmpty(ci.getStoreId()) ? ci.getStoreId()
                    : (!TextUtils.isEmpty(ci.getProduct().getStoreId()) ? ci.getProduct().getStoreId() : "st-1");
            byStore.computeIfAbsent(sId, k -> new ArrayList<>()).add(ci);
            fullSubtotal += ci.getSubtotal();
        }

        double voucherDiscount = 0;
        long now = System.currentTimeMillis();
        boolean voucherStoreMatch = voucher == null
                || TextUtils.isEmpty(voucher.getStoreId())
                || "all".equalsIgnoreCase(voucher.getStoreId())
                || byStore.containsKey(voucher.getStoreId());
        if (voucher != null && voucherStoreMatch && PricingCalculator.isVoucherEligible(
                fullSubtotal, voucher.getMinSpend(), voucher.isUsed(), voucher.getExpiresAt(), now)) {
            voucherDiscount = voucher.getDiscountAmount();
        }

        PricingCalculator.CheckoutBreakdown totalBreakdown = PricingCalculator.calculate(
                fullSubtotal, totalShippingCost, voucherDiscount, requestedCoins, sessionManager.getKoinKriya());

        boolean payWithWallet = "Saldo WarungKa".equalsIgnoreCase(paymentMethod)
                && !OrderStateMachine.STATUS_UNPAID.equals(initialStatus);
        if (payWithWallet && sessionManager.getWalletBalance() < totalBreakdown.grandTotal) {
            return createdOrders;
        }

        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            // Verify stock atomically for every item before creating any order
            for (CartItem ci : items) {
                try (Cursor c = db.rawQuery("SELECT stock, is_active FROM products WHERE id = ?",
                        new String[]{ci.getProduct().getId()})) {
                    if (!c.moveToFirst()) return new ArrayList<>();
                    int stock = c.getInt(0);
                    boolean active = c.getInt(1) == 1;
                    if (!active || stock < ci.getQuantity()) {
                        return new ArrayList<>();
                    }
                }
            }

            SimpleDateFormat sdf = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US);
            int storeCount = byStore.size();
            int storeIdx = 0;

            for (Map.Entry<String, List<CartItem>> entry : byStore.entrySet()) {
                storeIdx++;
                String storeId = entry.getKey();
                List<CartItem> storeItems = entry.getValue();
                Store store = getStoreById(storeId);
                String storeName = store != null ? store.getName()
                        : (storeItems.get(0).getStoreName() != null ? storeItems.get(0).getStoreName() : "Galeri Kriya");

                double storeSubtotal = 0;
                StringBuilder summary = new StringBuilder();
                for (CartItem ci : storeItems) {
                    storeSubtotal += ci.getSubtotal();
                    if (summary.length() > 0) summary.append(", ");
                    summary.append(ci.getProduct().getName()).append(" x").append(ci.getQuantity());
                }

                double shareRatio = fullSubtotal > 0 ? (storeSubtotal / fullSubtotal) : (1.0 / storeCount);
                double storeShipping = Math.round((totalShippingCost / storeCount) / 100.0) * 100.0;
                double storeDiscount = Math.round((totalBreakdown.totalDiscount * shareRatio) / 100.0) * 100.0;
                double storeGrand = Math.max(0.0, storeSubtotal + storeShipping - storeDiscount);

                String orderId = newId("ord");
                String orderNum = "WRK-" + sdf.format(new Date(now)) + "-" + storeIdx;
                boolean isPickup = "Ambil di Toko".equalsIgnoreCase(deliveryMethod)
                        || "PICKUP".equalsIgnoreCase(deliveryMethod);
                String fulfillment = isPickup ? "PICKUP" : "DELIVERY";
                String pickupCode = isPickup ? SecurityCrypto.generatePickupCode(orderId) : "";

                ContentValues cv = new ContentValues();
                cv.put("order_id", orderId);
                cv.put("order_number", orderNum);
                cv.put("store_id", storeId);
                cv.put("store_name", storeName);
                cv.put("items_summary", summary.toString());
                cv.put("status", initialStatus);
                cv.put("subtotal", storeSubtotal);
                cv.put("shipping_cost", storeShipping);
                cv.put("discount", storeDiscount);
                cv.put("grand_total", storeGrand);
                cv.put("payment_method", paymentMethod);
                cv.put("delivery_method", deliveryMethod);
                cv.put("fulfillment_type", fulfillment);
                cv.put("handover_proof_uri", "");
                cv.put("address_text", addressText);
                cv.put("buyer_note", buyerNote != null ? buyerNote : "");
                cv.put("tracking_number", "");
                cv.put("pickup_code", pickupCode);
                cv.put("created_at", now);
                cv.put("updated_at", now);
                db.insert("orders", null, cv);

                // Escrow hold on shop wallet_accounts when order is paid
                if (!OrderStateMachine.STATUS_UNPAID.equals(initialStatus)) {
                    db.execSQL("INSERT OR IGNORE INTO wallet_accounts (shop_id, available_idr, pending_idr, updated_at) VALUES (?, 0, 0, ?)",
                            new Object[]{storeId, now});
                    db.execSQL("UPDATE wallet_accounts SET pending_idr = pending_idr + ?, updated_at = ? WHERE shop_id = ?",
                            new Object[]{storeGrand, now, storeId});
                }

                for (CartItem ci : storeItems) {
                    ContentValues itemCv = new ContentValues();
                    itemCv.put("id", newId("oi"));
                    itemCv.put("order_id", orderId);
                    itemCv.put("product_id", ci.getProduct().getId());
                    itemCv.put("product_name", ci.getProduct().getName());
                    itemCv.put("variant", ci.getCustomNotes() != null ? ci.getCustomNotes() : "");
                    itemCv.put("unit_price", ci.getUnitPrice());
                    itemCv.put("quantity", ci.getQuantity());
                    itemCv.put("subtotal", ci.getSubtotal());
                    itemCv.put("image_url", ci.getProduct().getImageUrl());
                    db.insert("order_items", null, itemCv);

                    // Decrement stock atomically & increment sold count
                    db.execSQL("UPDATE products SET stock = MAX(0, stock - ?), sold_count = sold_count + ? WHERE id = ?",
                            new Object[]{ci.getQuantity(), ci.getQuantity(), ci.getProduct().getId()});
                }

                Order o = new Order(orderId, orderNum, now, initialStatus, storeItems,
                        storeSubtotal, storeShipping, storeGrand, paymentMethod);
                o.setStoreId(storeId);
                o.setStoreName(storeName);
                o.setItemsSummary(summary.toString());
                o.setDiscount(storeDiscount);
                o.setDeliveryMethod(deliveryMethod);
                o.setAddressText(addressText);
                o.setBuyerNote(buyerNote);
                o.setPickupCode(pickupCode);
                createdOrders.add(o);

                enqueueSyncInternal(db, "order", "CREATE", "{\"order_id\":\"" + orderId + "\"}");
            }

            // Mark voucher used & increment store_vouchers quota
            if (voucher != null && voucherDiscount > 0) {
                ContentValues vCv = new ContentValues();
                vCv.put("is_used", 1);
                db.update("claimed_vouchers", vCv, "id = ?", new String[]{voucher.getId()});
                db.execSQL("UPDATE store_vouchers SET used_count = used_count + 1 WHERE id = ?",
                        new Object[]{voucher.getId()});
            }

            if (totalBreakdown.coinsUsed > 0) {
                recordCoinHistoryInternal(db, "Potongan Belanja (" + createdOrders.size() + " pesanan)",
                        -totalBreakdown.coinsUsed);
            }

            if (payWithWallet) {
                recordWalletTxInternal(db, "Pembayaran Pesanan (" + createdOrders.size() + " toko)",
                        "PAYMENT", -totalBreakdown.grandTotal);
            }

            // Remove only selected cart items
            db.delete("cart_items", "is_selected = 1", null);
            db.setTransactionSuccessful();

            if (totalBreakdown.coinsUsed > 0) {
                sessionManager.setKoinKriya(Math.max(0, sessionManager.getKoinKriya() - totalBreakdown.coinsUsed));
            }
            if (payWithWallet) {
                sessionManager.setWalletBalance(sessionManager.getWalletBalance() - totalBreakdown.grandTotal);
            }
        } finally {
            db.endTransaction();
        }
        return createdOrders;
    }

    public List<Order> getOrdersByStatus(String status) {
        return queryOrders(status == null ? null : "WHERE status = ?",
                status == null ? null : new String[]{status});
    }

    public List<Order> getOrdersForSeller(String storeId, String status) {
        if (status == null) {
            return queryOrders("WHERE (store_id = ? OR store_id IS NULL)", new String[]{storeId});
        }
        return queryOrders("WHERE (store_id = ? OR store_id IS NULL) AND status = ?",
                new String[]{storeId, status});
    }

    private List<Order> queryOrders(String whereClause, String[] args) {
        List<Order> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        String query = "SELECT * FROM orders "
                + (whereClause != null ? whereClause + " " : "")
                + "ORDER BY created_at DESC";
        try (Cursor c = db.rawQuery(query, args)) {
            while (c.moveToNext()) {
                Order o = readOrder(c);
                // Populate real line items if present; fallback to summary item
                List<CartItem> lineItems = getOrderItemsInternal(db, o.getOrderId());
                if (lineItems.isEmpty()) {
                    Product p = new Product("p-sum", "", o.getItemsSummary(),
                            o.getStoreName(), "", o.getGrandTotal(), "", false);
                    lineItems.add(new CartItem("ci-sum", p, 1, o.getDeliveryMethod(), o.getGrandTotal()));
                }
                o.setItems(lineItems);
                list.add(o);
            }
        }
        return list;
    }

    private Order readOrder(Cursor c) {
        Order o = new Order(
                c.getString(c.getColumnIndexOrThrow("order_id")),
                c.getString(c.getColumnIndexOrThrow("order_number")),
                c.getLong(c.getColumnIndexOrThrow("created_at")),
                c.getString(c.getColumnIndexOrThrow("status")),
                new ArrayList<>(),
                c.getDouble(c.getColumnIndexOrThrow("subtotal")),
                c.getDouble(c.getColumnIndexOrThrow("shipping_cost")),
                c.getDouble(c.getColumnIndexOrThrow("grand_total")),
                c.getString(c.getColumnIndexOrThrow("payment_method"))
        );
        int sIdIdx = c.getColumnIndex("store_id");
        if (sIdIdx >= 0 && !c.isNull(sIdIdx)) o.setStoreId(c.getString(sIdIdx));
        o.setStoreName(c.getString(c.getColumnIndexOrThrow("store_name")));
        o.setItemsSummary(c.getString(c.getColumnIndexOrThrow("items_summary")));
        o.setDiscount(c.getDouble(c.getColumnIndexOrThrow("discount")));
        o.setDeliveryMethod(c.getString(c.getColumnIndexOrThrow("delivery_method")));
        int ftIdx = c.getColumnIndex("fulfillment_type");
        if (ftIdx >= 0 && !c.isNull(ftIdx)) {
            o.setFulfillmentType(c.getString(ftIdx));
        } else {
            o.setFulfillmentType("Ambil di Toko".equalsIgnoreCase(o.getDeliveryMethod()) ? "PICKUP" : "DELIVERY");
        }
        int hpIdx = c.getColumnIndex("handover_proof_uri");
        if (hpIdx >= 0 && !c.isNull(hpIdx)) o.setHandoverProofUri(c.getString(hpIdx));
        o.setAddressText(c.getString(c.getColumnIndexOrThrow("address_text")));
        int bnIdx = c.getColumnIndex("buyer_note");
        if (bnIdx >= 0 && !c.isNull(bnIdx)) o.setBuyerNote(c.getString(bnIdx));
        int trIdx = c.getColumnIndex("tracking_number");
        if (trIdx >= 0 && !c.isNull(trIdx)) o.setTrackingNumber(c.getString(trIdx));
        int pcIdx = c.getColumnIndex("pickup_code");
        if (pcIdx >= 0 && !c.isNull(pcIdx)) o.setPickupCode(c.getString(pcIdx));
        int crIdx = c.getColumnIndex("cancel_reason");
        if (crIdx >= 0 && !c.isNull(crIdx)) o.setCancelReason(c.getString(crIdx));
        int rrIdx = c.getColumnIndex("return_reason");
        if (rrIdx >= 0 && !c.isNull(rrIdx)) o.setReturnReason(c.getString(rrIdx));
        int uaIdx = c.getColumnIndex("updated_at");
        if (uaIdx >= 0 && !c.isNull(uaIdx)) o.setUpdatedAt(c.getLong(uaIdx));
        return o;
    }

    private List<CartItem> getOrderItemsInternal(SQLiteDatabase db, String orderId) {
        List<CartItem> items = new ArrayList<>();
        try (Cursor c = db.rawQuery("SELECT * FROM order_items WHERE order_id = ?", new String[]{orderId})) {
            while (c.moveToNext()) {
                Product p = new Product(
                        c.getString(c.getColumnIndexOrThrow("product_id")),
                        "",
                        c.getString(c.getColumnIndexOrThrow("product_name")),
                        "",
                        "",
                        c.getDouble(c.getColumnIndexOrThrow("unit_price")),
                        c.getString(c.getColumnIndexOrThrow("image_url")),
                        false
                );
                items.add(new CartItem(
                        c.getString(c.getColumnIndexOrThrow("id")),
                        p,
                        c.getInt(c.getColumnIndexOrThrow("quantity")),
                        c.getString(c.getColumnIndexOrThrow("variant")),
                        c.getDouble(c.getColumnIndexOrThrow("unit_price"))
                ));
            }
        }
        return items;
    }

    public Order getOrderById(String orderId) {
        List<Order> list = queryOrders("WHERE order_id = ?", new String[]{orderId});
        return list.isEmpty() ? null : list.get(0);
    }

    public boolean updateOrderStatus(String orderId, String nextStatus) {
        return transitionOrder(orderId, nextStatus, null, null, null);
    }

    public boolean shipOrder(String orderId, String trackingNumber) {
        return transitionOrder(orderId, OrderStateMachine.STATUS_SHIPPED, trackingNumber, null, null);
    }

    public boolean cancelOrder(String orderId, String reason) {
        return transitionOrder(orderId, OrderStateMachine.STATUS_CANCELLED, null, reason, null);
    }

    public boolean requestReturn(String orderId, String reason) {
        return transitionOrder(orderId, OrderStateMachine.STATUS_RETURN, null, null, reason);
    }

    public boolean approveReturnRefund(String orderId) {
        return transitionOrder(orderId, OrderStateMachine.STATUS_CANCELLED, null, "Pengembalian disetujui toko", null);
    }

    public boolean rejectReturn(String orderId) {
        return transitionOrder(orderId, OrderStateMachine.STATUS_COMPLETED, null, null, null);
    }

    public boolean payUnpaidOrder(String orderId, String paymentMethod) {
        Order order = getOrderById(orderId);
        if (order == null || !OrderStateMachine.STATUS_UNPAID.equals(order.getStatus())) return false;
        if ("Saldo WarungKa".equalsIgnoreCase(paymentMethod)) {
            if (sessionManager.getWalletBalance() < order.getGrandTotal()) return false;
            sessionManager.setWalletBalance(sessionManager.getWalletBalance() - order.getGrandTotal());
        }
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues cv = new ContentValues();
            cv.put("status", OrderStateMachine.STATUS_PACKED);
            cv.put("payment_method", paymentMethod);
            cv.put("updated_at", System.currentTimeMillis());
            db.update("orders", cv, "order_id = ?", new String[]{orderId});
            if ("Saldo WarungKa".equalsIgnoreCase(paymentMethod)) {
                recordWalletTxInternal(db, "Bayar Pesanan " + order.getOrderNumber(),
                        "PAYMENT", -order.getGrandTotal());
            }
            enqueueSyncInternal(db, "order", "PAY", "{\"order_id\":\"" + orderId + "\"}");
            db.setTransactionSuccessful();
            return true;
        } finally {
            db.endTransaction();
        }
    }

    private boolean transitionOrder(String orderId, String nextStatus, String trackingNumber,
                                    String cancelReason, String returnReason) {
        Order order = getOrderById(orderId);
        if (order == null) return false;
        String fromStatus = order.getStatus();
        if (!OrderStateMachine.canTransition(fromStatus, nextStatus)) return false;

        boolean restoreStock = OrderStateMachine.shouldRestoreStockOnTransition(fromStatus, nextStatus);
        boolean refundBuyer = OrderStateMachine.shouldRefundBuyerWallet(fromStatus, nextStatus, order.getPaymentMethod());
        boolean settleEscrow = OrderStateMachine.shouldSettleSellerEscrow(fromStatus, nextStatus);

        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            ContentValues cv = new ContentValues();
            cv.put("status", nextStatus);
            cv.put("updated_at", System.currentTimeMillis());
            if (!TextUtils.isEmpty(trackingNumber)) cv.put("tracking_number", trackingNumber.trim());
            if (!TextUtils.isEmpty(cancelReason)) cv.put("cancel_reason", cancelReason.trim());
            if (!TextUtils.isEmpty(returnReason)) cv.put("return_reason", returnReason.trim());
            db.update("orders", cv, "order_id = ?", new String[]{orderId});

            if (restoreStock) {
                List<CartItem> lineItems = getOrderItemsInternal(db, orderId);
                for (CartItem ci : lineItems) {
                    db.execSQL("UPDATE products SET stock = stock + ?, sold_count = MAX(0, sold_count - ?) WHERE id = ?",
                            new Object[]{ci.getQuantity(), ci.getQuantity(), ci.getProduct().getId()});
                }
            }

            if (refundBuyer) {
                long t = System.currentTimeMillis();
                String sId = order.getStoreId() != null ? order.getStoreId() : "st-1";
                db.execSQL("UPDATE wallet_accounts SET pending_idr = MAX(0, pending_idr - ?), updated_at = ? WHERE shop_id = ?",
                        new Object[]{order.getGrandTotal(), t, sId});
                recordWalletTxInternal(db, "Pengembalian Dana " + order.getOrderNumber(),
                        "REFUND", order.getGrandTotal());
            }

            if (settleEscrow) {
                long t = System.currentTimeMillis();
                String sId = order.getStoreId() != null ? order.getStoreId() : "st-1";
                db.execSQL("INSERT OR IGNORE INTO wallet_accounts (shop_id, available_idr, pending_idr, updated_at) VALUES (?, 0, 0, ?)",
                        new Object[]{sId, t});
                db.execSQL("UPDATE wallet_accounts SET pending_idr = MAX(0, pending_idr - ?), available_idr = available_idr + ?, updated_at = ? WHERE shop_id = ?",
                        new Object[]{order.getGrandTotal(), order.getGrandTotal(), t, sId});
            }

            enqueueSyncInternal(db, "order", "STATUS_" + nextStatus, "{\"order_id\":\"" + orderId + "\"}");
            db.setTransactionSuccessful();

            if (refundBuyer) {
                sessionManager.setWalletBalance(sessionManager.getWalletBalance() + order.getGrandTotal());
            }
            return true;
        } finally {
            db.endTransaction();
        }
    }

    public void submitOrderReview(String orderId) {
        submitOrderReview(orderId, 5f, "Produk kriya sangat bagus dan rapi!");
    }

    public void submitOrderReview(String orderId, float rating, String comment) {
        Order order = getOrderById(orderId);
        if (order == null) return;

        SQLiteDatabase db = dbHelper.getWritableDatabase();
        long now = System.currentTimeMillis();
        db.beginTransaction();
        try {
            ContentValues cv = new ContentValues();
            cv.put("status", OrderStateMachine.STATUS_COMPLETED);
            cv.put("updated_at", now);
            db.update("orders", cv, "order_id = ?", new String[]{orderId});

            List<CartItem> items = getOrderItemsInternal(db, orderId);
            String buyerName = sessionManager.getUserName();
            for (CartItem ci : items) {
                ContentValues rCv = new ContentValues();
                rCv.put("id", newId("rev"));
                rCv.put("order_id", orderId);
                rCv.put("product_id", ci.getProduct().getId());
                rCv.put("product_name", ci.getProduct().getName());
                rCv.put("store_id", order.getStoreId() != null ? order.getStoreId() : "st-1");
                rCv.put("rating", Math.max(1f, Math.min(5f, rating)));
                rCv.put("comment", comment != null ? comment.trim() : "");
                rCv.put("buyer_name", buyerName);
                rCv.put("created_at", now);
                db.insert("reviews", null, rCv);

                // Recalculate product average rating
                db.execSQL("UPDATE products SET rating = ROUND((SELECT AVG(rating) FROM reviews WHERE product_id = ?), 1) WHERE id = ?",
                        new Object[]{ci.getProduct().getId(), ci.getProduct().getId()});
            }

            if (order.getStoreId() != null) {
                db.execSQL("UPDATE stores SET rating = ROUND(COALESCE((SELECT AVG(rating) FROM reviews WHERE store_id = ?), rating), 1) WHERE id = ?",
                        new Object[]{order.getStoreId(), order.getStoreId()});
            }

            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    private void ensureReviewRepliesTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS review_replies ("
                + "review_id TEXT PRIMARY KEY,"
                + "reply_text TEXT NOT NULL,"
                + "replied_at INTEGER DEFAULT 0)");
    }

    public void saveReviewReply(String reviewId, String replyText) {
        if (TextUtils.isEmpty(reviewId) || TextUtils.isEmpty(replyText)) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ensureReviewRepliesTable(db);
        ContentValues cv = new ContentValues();
        cv.put("review_id", reviewId);
        cv.put("reply_text", replyText.trim());
        cv.put("replied_at", System.currentTimeMillis());
        db.insertWithOnConflict("review_replies", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
        enqueueSyncInternal(db, "review_reply", "UPSERT", "{\"review_id\":\"" + reviewId + "\"}");
    }

    public List<ProductReview> getReviewsForProduct(String productId) {
        List<ProductReview> list = new ArrayList<>();
        if (TextUtils.isEmpty(productId)) return list;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ensureReviewRepliesTable(db);
        String sql = "SELECT r.*, rr.reply_text AS seller_reply, rr.replied_at AS replied_at "
                + "FROM reviews r LEFT JOIN review_replies rr ON r.id = rr.review_id "
                + "WHERE r.product_id = ? ORDER BY r.created_at DESC";
        try (Cursor c = db.rawQuery(sql, new String[]{productId})) {
            while (c.moveToNext()) {
                ProductReview review = new ProductReview(
                        c.getString(c.getColumnIndexOrThrow("id")),
                        c.getString(c.getColumnIndexOrThrow("order_id")),
                        c.getString(c.getColumnIndexOrThrow("product_id")),
                        c.getString(c.getColumnIndexOrThrow("product_name")),
                        c.getString(c.getColumnIndexOrThrow("store_id")),
                        c.getFloat(c.getColumnIndexOrThrow("rating")),
                        c.getString(c.getColumnIndexOrThrow("comment")),
                        c.getString(c.getColumnIndexOrThrow("buyer_name")),
                        c.getLong(c.getColumnIndexOrThrow("created_at"))
                );
                int repIdx = c.getColumnIndex("seller_reply");
                if (repIdx >= 0 && !c.isNull(repIdx)) review.setSellerReply(c.getString(repIdx));
                int repAtIdx = c.getColumnIndex("replied_at");
                if (repAtIdx >= 0 && !c.isNull(repAtIdx)) review.setRepliedAt(c.getLong(repAtIdx));
                list.add(review);
            }
        }
        return list;
    }

    /** Returns an unreviewed COMPLETED order_id containing productId, or null if not eligible. */
    public String findEligibleOrderIdForReview(String productId) {
        if (TextUtils.isEmpty(productId)) return null;
        String buyerName = sessionManager.getUserName();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        String sql = "SELECT o.order_id FROM orders o "
                + "INNER JOIN order_items oi ON oi.order_id = o.order_id "
                + "WHERE o.status = 'COMPLETED' AND oi.product_id = ? "
                + "AND NOT EXISTS ("
                + "  SELECT 1 FROM reviews r WHERE r.order_id = o.order_id "
                + "  AND r.product_id = oi.product_id AND r.buyer_name = ?"
                + ") ORDER BY o.updated_at DESC LIMIT 1";
        try (Cursor c = db.rawQuery(sql, new String[]{productId, buyerName})) {
            if (c.moveToFirst()) return c.getString(0);
        }
        return null;
    }

    public boolean submitProductReview(String orderId, String productId, String storeId,
                                       String productName, float rating, String comment) {
        if (TextUtils.isEmpty(orderId) || TextUtils.isEmpty(productId)) return false;
        String buyerName = sessionManager.getUserName();
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        try (Cursor dup = db.rawQuery(
                "SELECT 1 FROM reviews WHERE order_id = ? AND product_id = ? AND buyer_name = ?",
                new String[]{orderId, productId, buyerName})) {
            if (dup.moveToFirst()) return false;
        }
        long now = System.currentTimeMillis();
        db.beginTransaction();
        try {
            ContentValues rCv = new ContentValues();
            rCv.put("id", newId("rev"));
            rCv.put("order_id", orderId);
            rCv.put("product_id", productId);
            rCv.put("product_name", productName != null ? productName : "Produk Kriya");
            rCv.put("store_id", storeId != null ? storeId : "st-1");
            rCv.put("rating", Math.max(1f, Math.min(5f, rating)));
            rCv.put("comment", comment != null ? comment.trim() : "");
            rCv.put("buyer_name", buyerName);
            rCv.put("created_at", now);
            db.insert("reviews", null, rCv);

            db.execSQL("UPDATE products SET rating = ROUND((SELECT AVG(rating) FROM reviews WHERE product_id = ?), 1) WHERE id = ?",
                    new Object[]{productId, productId});
            if (!TextUtils.isEmpty(storeId)) {
                db.execSQL("UPDATE stores SET rating = ROUND(COALESCE((SELECT AVG(rating) FROM reviews WHERE store_id = ?), rating), 1) WHERE id = ?",
                        new Object[]{storeId, storeId});
            }
            enqueueSyncInternal(db, "product_review", "CREATE", "{\"order_id\":\"" + orderId + "\",\"product_id\":\"" + productId + "\"}");
            db.setTransactionSuccessful();
            return true;
        } finally {
            db.endTransaction();
        }
    }

    private void ensureProductQuestionsTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS product_questions ("
                + "id TEXT PRIMARY KEY,"
                + "product_id TEXT NOT NULL,"
                + "shop_id TEXT NOT NULL,"
                + "user_name TEXT NOT NULL,"
                + "is_seller INTEGER DEFAULT 0,"
                + "body TEXT NOT NULL,"
                + "created_at INTEGER DEFAULT 0)");
    }

    public List<ProductQuestion> getQuestionsForProduct(String productId) {
        List<ProductQuestion> list = new ArrayList<>();
        if (TextUtils.isEmpty(productId)) return list;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ensureProductQuestionsTable(db);
        try (Cursor c = db.rawQuery(
                "SELECT * FROM product_questions WHERE product_id = ? ORDER BY created_at ASC",
                new String[]{productId})) {
            while (c.moveToNext()) {
                list.add(new ProductQuestion(
                        c.getString(c.getColumnIndexOrThrow("id")),
                        c.getString(c.getColumnIndexOrThrow("product_id")),
                        c.getString(c.getColumnIndexOrThrow("shop_id")),
                        c.getString(c.getColumnIndexOrThrow("user_name")),
                        c.getInt(c.getColumnIndexOrThrow("is_seller")) == 1,
                        c.getString(c.getColumnIndexOrThrow("body")),
                        c.getLong(c.getColumnIndexOrThrow("created_at"))
                ));
            }
        }
        return list;
    }

    public void addProductQuestion(String productId, String shopId, String userName, boolean isSeller, String body) {
        if (TextUtils.isEmpty(productId) || TextUtils.isEmpty(body)) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ensureProductQuestionsTable(db);
        ContentValues cv = new ContentValues();
        cv.put("id", newId("pq"));
        cv.put("product_id", productId);
        cv.put("shop_id", shopId != null ? shopId : "st-1");
        cv.put("user_name", !TextUtils.isEmpty(userName) ? userName : "Sobat Kriya");
        cv.put("is_seller", isSeller ? 1 : 0);
        cv.put("body", body.trim());
        cv.put("created_at", System.currentTimeMillis());
        db.insert("product_questions", null, cv);
        enqueueSyncInternal(db, "product_question", "CREATE", "{\"product_id\":\"" + productId + "\"}");
    }

    public List<ProductReview> getReviewsForStore(String storeId) {
        List<ProductReview> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ensureReviewRepliesTable(db);
        String sql = "SELECT r.*, rr.reply_text AS seller_reply, rr.replied_at AS replied_at "
                + "FROM reviews r LEFT JOIN review_replies rr ON r.id = rr.review_id "
                + "WHERE r.store_id = ? ORDER BY r.created_at DESC";
        try (Cursor c = db.rawQuery(sql, new String[]{storeId})) {
            while (c.moveToNext()) {
                ProductReview review = new ProductReview(
                        c.getString(c.getColumnIndexOrThrow("id")),
                        c.getString(c.getColumnIndexOrThrow("order_id")),
                        c.getString(c.getColumnIndexOrThrow("product_id")),
                        c.getString(c.getColumnIndexOrThrow("product_name")),
                        c.getString(c.getColumnIndexOrThrow("store_id")),
                        c.getFloat(c.getColumnIndexOrThrow("rating")),
                        c.getString(c.getColumnIndexOrThrow("comment")),
                        c.getString(c.getColumnIndexOrThrow("buyer_name")),
                        c.getLong(c.getColumnIndexOrThrow("created_at"))
                );
                int repIdx = c.getColumnIndex("seller_reply");
                if (repIdx >= 0 && !c.isNull(repIdx)) review.setSellerReply(c.getString(repIdx));
                int repAtIdx = c.getColumnIndex("replied_at");
                if (repAtIdx >= 0 && !c.isNull(repAtIdx)) review.setRepliedAt(c.getLong(repAtIdx));
                list.add(review);
            }
        }
        return list;
    }

    // ==================== CHAT SYSTEM (WITH BUYER IDENTITY & CONTEXT) ====================

    private void ensureChatMetaTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS chat_thread_meta ("
                + "thread_id TEXT PRIMARY KEY,"
                + "buyer_name TEXT DEFAULT 'Sobat Kriya',"
                + "last_sender_role TEXT DEFAULT 'BUYER',"
                + "context_type TEXT DEFAULT '',"
                + "context_label TEXT DEFAULT '',"
                + "context_thumbnail TEXT DEFAULT '',"
                + "order_id TEXT DEFAULT '',"
                + "fulfillment_type TEXT DEFAULT '')");
    }

    public void setChatThreadContext(String threadId, String buyerName, String contextType,
                                     String contextLabel, String contextThumbnail,
                                     String orderId, String fulfillmentType) {
        if (TextUtils.isEmpty(threadId)) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ensureChatMetaTable(db);
        ContentValues cv = new ContentValues();
        cv.put("thread_id", threadId);
        cv.put("buyer_name", !TextUtils.isEmpty(buyerName) ? buyerName : "Sobat Kriya");
        cv.put("context_type", contextType != null ? contextType : "");
        cv.put("context_label", contextLabel != null ? contextLabel : "");
        cv.put("context_thumbnail", contextThumbnail != null ? contextThumbnail : "");
        cv.put("order_id", orderId != null ? orderId : "");
        cv.put("fulfillment_type", fulfillmentType != null ? fulfillmentType : "");
        try (Cursor c = db.rawQuery("SELECT last_sender_role FROM chat_thread_meta WHERE thread_id = ?",
                new String[]{threadId})) {
            if (c.moveToFirst() && !c.isNull(0)) {
                cv.put("last_sender_role", c.getString(0));
            } else {
                cv.put("last_sender_role", "BUYER");
            }
        }
        db.insertWithOnConflict("chat_thread_meta", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public List<ChatThread> getChatThreads() {
        List<ChatThread> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ensureChatMetaTable(db);
        String sql = "SELECT t.*, m.buyer_name, m.last_sender_role, m.context_type, "
                + "m.context_label, m.context_thumbnail, m.order_id, m.fulfillment_type "
                + "FROM chat_threads t LEFT JOIN chat_thread_meta m ON t.thread_id = m.thread_id "
                + "ORDER BY t.last_time DESC";
        try (Cursor c = db.rawQuery(sql, null)) {
            while (c.moveToNext()) {
                ChatThread th = new ChatThread(
                        c.getString(c.getColumnIndexOrThrow("thread_id")),
                        c.getString(c.getColumnIndexOrThrow("store_id")),
                        c.getString(c.getColumnIndexOrThrow("store_name")),
                        c.getString(c.getColumnIndexOrThrow("last_message")),
                        c.getLong(c.getColumnIndexOrThrow("last_time")),
                        c.getInt(c.getColumnIndexOrThrow("unread_count")),
                        c.getInt(c.getColumnIndexOrThrow("is_online")) == 1
                );
                int bIdx = c.getColumnIndex("buyer_name");
                if (bIdx >= 0 && !c.isNull(bIdx)) th.setBuyerName(c.getString(bIdx));
                int rIdx = c.getColumnIndex("last_sender_role");
                if (rIdx >= 0 && !c.isNull(rIdx)) th.setLastSenderRole(c.getString(rIdx));
                else th.setLastSenderRole(th.getUnreadCount() > 0 ? "BUYER" : "SELLER");
                int ctIdx = c.getColumnIndex("context_type");
                if (ctIdx >= 0 && !c.isNull(ctIdx)) th.setContextType(c.getString(ctIdx));
                int clIdx = c.getColumnIndex("context_label");
                if (clIdx >= 0 && !c.isNull(clIdx)) th.setContextLabel(c.getString(clIdx));
                int thumbIdx = c.getColumnIndex("context_thumbnail");
                if (thumbIdx >= 0 && !c.isNull(thumbIdx)) th.setContextThumbnail(c.getString(thumbIdx));
                int oIdx = c.getColumnIndex("order_id");
                if (oIdx >= 0 && !c.isNull(oIdx)) th.setOrderId(c.getString(oIdx));
                int fIdx = c.getColumnIndex("fulfillment_type");
                if (fIdx >= 0 && !c.isNull(fIdx)) th.setFulfillmentType(c.getString(fIdx));
                list.add(th);
            }
        }
        return list;
    }

    public ChatThread openOrCreateThreadForStore(String storeId, String storeName) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        try (Cursor c = db.rawQuery("SELECT * FROM chat_threads WHERE store_id = ?", new String[]{storeId})) {
            if (c.moveToFirst()) {
                return new ChatThread(
                        c.getString(c.getColumnIndexOrThrow("thread_id")),
                        c.getString(c.getColumnIndexOrThrow("store_id")),
                        c.getString(c.getColumnIndexOrThrow("store_name")),
                        c.getString(c.getColumnIndexOrThrow("last_message")),
                        c.getLong(c.getColumnIndexOrThrow("last_time")),
                        c.getInt(c.getColumnIndexOrThrow("unread_count")),
                        c.getInt(c.getColumnIndexOrThrow("is_online")) == 1
                );
            }
        }
        String threadId = "th-" + storeId;
        long now = System.currentTimeMillis();
        ContentValues cv = new ContentValues();
        cv.put("thread_id", threadId);
        cv.put("store_id", storeId);
        cv.put("store_name", storeName);
        cv.put("last_message", "Mulai percakapan dengan " + storeName);
        cv.put("last_time", now);
        cv.put("unread_count", 0);
        cv.put("is_online", 1);
        db.insert("chat_threads", null, cv);
        return new ChatThread(threadId, storeId, storeName, "Mulai percakapan dengan " + storeName, now, 0, true);
    }

    public void markThreadRead(String threadId) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("unread_count", 0);
        db.update("chat_threads", cv, "thread_id = ?", new String[]{threadId});
    }

    public List<ChatMessage> getMessagesForThread(String threadId) {
        List<ChatMessage> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT * FROM chat_messages WHERE thread_id = ? ORDER BY timestamp ASC",
                new String[]{threadId})) {
            while (c.moveToNext()) {
                list.add(new ChatMessage(
                        c.getString(c.getColumnIndexOrThrow("msg_id")),
                        c.getString(c.getColumnIndexOrThrow("thread_id")),
                        c.getInt(c.getColumnIndexOrThrow("is_from_buyer")) == 1,
                        c.getString(c.getColumnIndexOrThrow("msg_type")),
                        c.getString(c.getColumnIndexOrThrow("content")),
                        c.getString(c.getColumnIndexOrThrow("attached_product_id")),
                        c.getString(c.getColumnIndexOrThrow("attached_product_name")),
                        c.getDouble(c.getColumnIndexOrThrow("attached_product_price")),
                        c.getLong(c.getColumnIndexOrThrow("timestamp"))
                ));
            }
        }
        return list;
    }

    public void sendChatMessage(String threadId, boolean fromBuyer, String msgType, String content,
                                String prodId, String prodName, double prodPrice) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ensureChatMetaTable(db);
        long now = System.currentTimeMillis();
        ContentValues cv = new ContentValues();
        cv.put("msg_id", newId("msg"));
        cv.put("thread_id", threadId);
        cv.put("is_from_buyer", fromBuyer ? 1 : 0);
        cv.put("msg_type", msgType);
        cv.put("content", content);
        cv.put("attached_product_id", prodId);
        cv.put("attached_product_name", prodName);
        cv.put("attached_product_price", prodPrice);
        cv.put("timestamp", now);
        db.insert("chat_messages", null, cv);

        ContentValues thCv = new ContentValues();
        thCv.put("last_message", content);
        thCv.put("last_time", now);
        if (!fromBuyer) {
            thCv.put("unread_count", 0);
        }
        db.update("chat_threads", thCv, "thread_id = ?", new String[]{threadId});
        if (fromBuyer) {
            db.execSQL("UPDATE chat_threads SET unread_count = unread_count + 1 WHERE thread_id = ?",
                    new Object[]{threadId});
        }

        // Update chat_thread_meta last_sender_role and product context if attached
        String existingBuyer = sessionManager.getUserName();
        String ctxType = "";
        String ctxLabel = "";
        String ctxThumb = "";
        String ordId = "";
        String fulf = "";
        try (Cursor mc = db.rawQuery("SELECT buyer_name, context_type, context_label, context_thumbnail, order_id, fulfillment_type FROM chat_thread_meta WHERE thread_id = ?",
                new String[]{threadId})) {
            if (mc.moveToFirst()) {
                existingBuyer = mc.getString(0);
                ctxType = mc.getString(1);
                ctxLabel = mc.getString(2);
                ctxThumb = mc.getString(3);
                ordId = mc.getString(4);
                fulf = mc.getString(5);
            }
        }
        if (!TextUtils.isEmpty(prodName)) {
            ctxType = "PRODUCT";
            ctxLabel = prodName;
            if (!TextUtils.isEmpty(prodId)) {
                Product p = getProductById(prodId);
                if (p != null && p.getImageUrl() != null) ctxThumb = p.getImageUrl();
            }
        }
        ContentValues metaCv = new ContentValues();
        metaCv.put("thread_id", threadId);
        metaCv.put("buyer_name", !TextUtils.isEmpty(existingBuyer) ? existingBuyer : "Sobat Kriya");
        metaCv.put("last_sender_role", fromBuyer ? "BUYER" : "SELLER");
        metaCv.put("context_type", ctxType != null ? ctxType : "");
        metaCv.put("context_label", ctxLabel != null ? ctxLabel : "");
        metaCv.put("context_thumbnail", ctxThumb != null ? ctxThumb : "");
        metaCv.put("order_id", ordId != null ? ordId : "");
        metaCv.put("fulfillment_type", fulf != null ? fulf : "");
        db.insertWithOnConflict("chat_thread_meta", null, metaCv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    // ==================== PUBLISHED TIKTOK REELS ====================

    public void savePublishedReel(String videoId, String title, String description, int duration,
                                  String coverUrl, String embedLink, String shareUrl,
                                  String creatorName, String creatorAvatar, String taggedProductId) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("video_id", videoId);
        cv.put("title", title != null ? title : "");
        cv.put("description", description != null ? description : "");
        cv.put("duration", duration);
        cv.put("cover_image_url", coverUrl != null ? coverUrl : "");
        cv.put("embed_link", embedLink != null ? embedLink : "");
        cv.put("share_url", shareUrl != null ? shareUrl : "");
        cv.put("creator_name", creatorName != null ? creatorName : "Kreator WarungKa");
        cv.put("creator_avatar", creatorAvatar != null ? creatorAvatar : "");
        cv.put("tagged_product_id", taggedProductId);
        cv.put("published_at", System.currentTimeMillis());
        db.insertWithOnConflict("published_reels", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public void deletePublishedReel(String videoId) {
        if (TextUtils.isEmpty(videoId)) return;
        dbHelper.getWritableDatabase().delete("published_reels", "video_id = ?", new String[]{videoId});
    }

    public void updatePublishedReelUrls(String videoId, String coverUrl, String embedLink) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("cover_image_url", coverUrl);
        cv.put("embed_link", embedLink);
        db.update("published_reels", cv, "video_id = ?", new String[]{videoId});
    }

    private void ensureVideoSocialTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS video_social_state ("
                + "video_id TEXT PRIMARY KEY,"
                + "likes_count INTEGER DEFAULT 0,"
                + "comments_count INTEGER DEFAULT 0,"
                + "is_liked INTEGER DEFAULT 0)");
    }

    public void saveVideoSocialState(String videoId, int likesCount, int commentsCount, boolean isLiked) {
        if (TextUtils.isEmpty(videoId)) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ensureVideoSocialTable(db);
        ContentValues cv = new ContentValues();
        cv.put("video_id", videoId);
        cv.put("likes_count", Math.max(0, likesCount));
        cv.put("comments_count", Math.max(0, commentsCount));
        cv.put("is_liked", isLiked ? 1 : 0);
        db.insertWithOnConflict("video_social_state", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public void setVideoLikeState(String videoId, boolean isLiked, int likesCount) {
        if (TextUtils.isEmpty(videoId)) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ensureVideoSocialTable(db);
        db.execSQL("INSERT INTO video_social_state (video_id, likes_count, comments_count, is_liked) "
                + "VALUES (?, ?, 0, ?) ON CONFLICT(video_id) DO UPDATE SET likes_count = ?, is_liked = ?",
                new Object[]{videoId, Math.max(0, likesCount), isLiked ? 1 : 0, Math.max(0, likesCount), isLiked ? 1 : 0});
    }

    public void setVideoCommentCount(String videoId, int commentsCount) {
        if (TextUtils.isEmpty(videoId)) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ensureVideoSocialTable(db);
        db.execSQL("INSERT INTO video_social_state (video_id, likes_count, comments_count, is_liked) "
                + "VALUES (?, 0, ?, 0) ON CONFLICT(video_id) DO UPDATE SET comments_count = ?",
                new Object[]{videoId, Math.max(0, commentsCount), Math.max(0, commentsCount)});
    }

    public void setStoreFollowedLocal(String shopId, boolean followed) {
        if (TextUtils.isEmpty(shopId)) return;
        ContentValues cv = new ContentValues();
        cv.put("is_followed", followed ? 1 : 0);
        dbHelper.getWritableDatabase().update("stores", cv, "id = ?", new String[]{shopId});
    }

    /** Eliminates N+1 queries using LEFT JOIN with products, seller_videos, stores, and social state. */
    public List<VideoReel> getPublishedReels() {
        List<VideoReel> list = new ArrayList<>();
        try {
            SQLiteDatabase db = dbHelper.getWritableDatabase();
            ensureVideoSocialTable(db);
            String sql = "SELECT r.*, p.id AS p_id, p.name AS p_name, p.price AS p_price, p.image_url AS p_img, "
                    + "sv.shop_id AS v_shop_id, COALESCE(st.is_followed, 0) AS v_following, "
                    + "COALESCE(vs.likes_count, 0) AS v_likes, COALESCE(vs.comments_count, 0) AS v_comments, "
                    + "COALESCE(vs.is_liked, 0) AS v_liked "
                    + "FROM published_reels r "
                    + "LEFT JOIN products p ON r.tagged_product_id = p.id "
                    + "LEFT JOIN seller_videos sv ON r.video_id = sv.id "
                    + "LEFT JOIN stores st ON sv.shop_id = st.id "
                    + "LEFT JOIN video_social_state vs ON r.video_id = vs.video_id "
                    + "ORDER BY r.published_at DESC";
            try (Cursor c = db.rawQuery(sql, null)) {
                while (c.moveToNext()) {
                    VideoReel.TaggedProduct tagged = null;
                    int pIdIdx = c.getColumnIndex("p_id");
                    if (pIdIdx >= 0 && !c.isNull(pIdIdx)) {
                        tagged = new VideoReel.TaggedProduct(
                                c.getString(pIdIdx),
                                c.getString(c.getColumnIndexOrThrow("p_name")),
                                c.getDouble(c.getColumnIndexOrThrow("p_price")),
                                ImagePathUtils.resolve(c.getString(c.getColumnIndexOrThrow("p_img")))
                        );
                    }
                    String desc = c.getString(c.getColumnIndexOrThrow("description"));
                    String title = c.getString(c.getColumnIndexOrThrow("title"));
                    String caption = (desc != null && !desc.isEmpty()) ? desc : title;

                    int likesIdx = c.getColumnIndex("v_likes");
                    int commentsIdx = c.getColumnIndex("v_comments");
                    int likedIdx = c.getColumnIndex("v_liked");
                    int shopIdx = c.getColumnIndex("v_shop_id");
                    int followIdx = c.getColumnIndex("v_following");

                    VideoReel reel = new VideoReel(
                            c.getString(c.getColumnIndexOrThrow("video_id")),
                            c.getString(c.getColumnIndexOrThrow("embed_link")),
                            c.getString(c.getColumnIndexOrThrow("cover_image_url")),
                            caption,
                            c.getString(c.getColumnIndexOrThrow("creator_name")),
                            c.getString(c.getColumnIndexOrThrow("creator_avatar")),
                            "Galeri Kriya",
                            "0.3 km",
                            likesIdx >= 0 ? c.getInt(likesIdx) : 0,
                            commentsIdx >= 0 ? c.getInt(commentsIdx) : 0,
                            likedIdx >= 0 && c.getInt(likedIdx) == 1,
                            tagged
                    );
                    if (shopIdx >= 0 && !c.isNull(shopIdx)) reel.setShopId(c.getString(shopIdx));
                    if (followIdx >= 0) reel.setFollowing(c.getInt(followIdx) == 1);
                    list.add(reel);
                }
            }
        } catch (RuntimeException e) {
            return list;
        }
        return list;
    }

    // ==================== MEMBER QR SCANS (SELLER CASHIER) ====================

    private void ensureMemberQrScansTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS member_qr_scans ("
                + "id TEXT PRIMARY KEY,"
                + "shop_id TEXT NOT NULL,"
                + "member_code TEXT NOT NULL,"
                + "member_name TEXT DEFAULT 'Member WarungKa',"
                + "action_type TEXT NOT NULL,"
                + "order_id TEXT DEFAULT '',"
                + "coins_awarded INTEGER DEFAULT 0,"
                + "idempotency_key TEXT UNIQUE,"
                + "created_at INTEGER DEFAULT 0)");
    }

    public Order findActivePickupOrderForShop(String shopId) {
        if (TextUtils.isEmpty(shopId)) return null;
        for (Order o : getOrdersForSeller(shopId, OrderStateMachine.STATUS_PACKED)) {
            if ("PICKUP".equalsIgnoreCase(o.getFulfillmentType())) return o;
        }
        for (Order o : getOrdersForSeller(shopId, OrderStateMachine.STATUS_SHIPPED)) {
            if ("PICKUP".equalsIgnoreCase(o.getFulfillmentType())) return o;
        }
        return null;
    }

    /**
     * Records a member QR scan atomically with idempotency_key & 10-minute cooldown for VISIT_COINS.
     * Returns "OK", "DUPLICATE", or "COOLDOWN".
     */
    public String recordMemberQrScan(String shopId, String memberCode, String memberName,
                                     String actionType, String orderId, String orderRef,
                                     int coinsAwarded, String idempotencyKey) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ensureMemberQrScansTable(db);
        long now = System.currentTimeMillis();
        String safeCode = memberCode != null ? memberCode.trim().toUpperCase(Locale.US) : "";

        // 1. Idempotency check
        try (Cursor dup = db.rawQuery(
                "SELECT 1 FROM member_qr_scans WHERE idempotency_key = ?",
                new String[]{idempotencyKey})) {
            if (dup.moveToFirst()) return "DUPLICATE";
        }

        // 2. 10-minute cooldown guard for VISIT_COINS
        if ("VISIT_COINS".equals(actionType)) {
            long cooldownStart = now - (10L * 60L * 1000L);
            try (Cursor recent = db.rawQuery(
                    "SELECT 1 FROM member_qr_scans WHERE shop_id = ? AND UPPER(member_code) = ? "
                            + "AND action_type = 'VISIT_COINS' AND created_at >= ? LIMIT 1",
                    new String[]{shopId, safeCode, String.valueOf(cooldownStart)})) {
                if (recent.moveToFirst()) return "COOLDOWN";
            }
        }

        int finalCoins = "VISIT_COINS".equals(actionType) ? Math.max(0, coinsAwarded) : 0;
        db.beginTransaction();
        try {
            ContentValues cv = new ContentValues();
            cv.put("id", newId("qrs"));
            cv.put("shop_id", shopId);
            cv.put("member_code", safeCode);
            cv.put("member_name", !TextUtils.isEmpty(memberName) ? memberName : "Member WarungKa");
            cv.put("action_type", actionType);
            cv.put("order_id", !TextUtils.isEmpty(orderRef) ? orderRef : (orderId != null ? orderId : ""));
            cv.put("coins_awarded", finalCoins);
            cv.put("idempotency_key", idempotencyKey);
            cv.put("created_at", now);
            db.insert("member_qr_scans", null, cv);

            if ("VISIT_COINS".equals(actionType) && finalCoins > 0) {
                recordCoinHistoryInternal(db, "Kunjungan Galeri QR (" + safeCode + ")", finalCoins);
                sessionManager.setKoinKriya(sessionManager.getKoinKriya() + finalCoins);
            } else if ("ORDER_PICKUP".equals(actionType) && !TextUtils.isEmpty(orderId)) {
                ContentValues ordCv = new ContentValues();
                ordCv.put("status", OrderStateMachine.STATUS_TO_REVIEW);
                ordCv.put("updated_at", now);
                db.update("orders", ordCv, "order_id = ?", new String[]{orderId});
            }

            enqueueSyncInternal(db, "member_qr_scan", "REDEEM",
                    "{\"shop_id\":\"" + shopId + "\",\"member_code\":\"" + safeCode
                            + "\",\"action_type\":\"" + actionType + "\",\"idempotency_key\":\"" + idempotencyKey + "\"}");
            db.setTransactionSuccessful();
            return "OK";
        } finally {
            db.endTransaction();
        }
    }

    public List<MemberQrScan> getMemberQrScans(String shopId) {
        List<MemberQrScan> list = new ArrayList<>();
        if (TextUtils.isEmpty(shopId)) return list;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ensureMemberQrScansTable(db);
        try (Cursor c = db.rawQuery(
                "SELECT * FROM member_qr_scans WHERE shop_id = ? ORDER BY created_at DESC LIMIT 30",
                new String[]{shopId})) {
            while (c.moveToNext()) {
                list.add(new MemberQrScan(
                        c.getString(c.getColumnIndexOrThrow("id")),
                        c.getString(c.getColumnIndexOrThrow("shop_id")),
                        c.getString(c.getColumnIndexOrThrow("member_code")),
                        c.getString(c.getColumnIndexOrThrow("member_name")),
                        c.getString(c.getColumnIndexOrThrow("action_type")),
                        c.getString(c.getColumnIndexOrThrow("order_id")),
                        c.getInt(c.getColumnIndexOrThrow("coins_awarded")),
                        c.getLong(c.getColumnIndexOrThrow("created_at"))
                ));
            }
        }
        return list;
    }

    // ==================== LOGIN DEVICES & OFFLINE SYNC QUEUE ====================

    public void recordCurrentDevice() {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        String deviceId = "dev-current";
        String deviceName = Build.MANUFACTURER + " " + Build.MODEL;
        String osVersion = "Android " + Build.VERSION.RELEASE;
        long now = System.currentTimeMillis();
        ContentValues cv = new ContentValues();
        cv.put("id", deviceId);
        cv.put("device_name", deviceName);
        cv.put("os_version", osVersion);
        cv.put("last_active_at", now);
        cv.put("is_current", 1);
        db.insertWithOnConflict("login_devices", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public List<LoginDevice> getLoginDevices() {
        recordCurrentDevice();
        List<LoginDevice> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT * FROM login_devices ORDER BY is_current DESC, last_active_at DESC", null)) {
            while (c.moveToNext()) {
                list.add(new LoginDevice(
                        c.getString(c.getColumnIndexOrThrow("id")),
                        c.getString(c.getColumnIndexOrThrow("device_name")),
                        c.getString(c.getColumnIndexOrThrow("os_version")),
                        c.getLong(c.getColumnIndexOrThrow("last_active_at")),
                        c.getInt(c.getColumnIndexOrThrow("is_current")) == 1
                ));
            }
        }
        return list;
    }

    private void enqueueSyncInternal(SQLiteDatabase db, String entityType, String action, String payloadJson) {
        ContentValues cv = new ContentValues();
        cv.put("id", newId("sq"));
        cv.put("entity_type", entityType);
        cv.put("action", action);
        cv.put("payload_json", payloadJson != null ? payloadJson : "{}");
        cv.put("status", "PENDING");
        cv.put("retry_count", 0);
        cv.put("created_at", System.currentTimeMillis());
        db.insert("sync_queue", null, cv);
    }

    public List<String> getPendingSyncIds(int limit) {
        List<String> ids = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery(
                "SELECT id FROM sync_queue WHERE status = 'PENDING' ORDER BY created_at ASC LIMIT ?",
                new String[]{String.valueOf(Math.max(1, limit))})) {
            while (c.moveToNext()) ids.add(c.getString(0));
        }
        return ids;
    }

    // ==================== REMOTE SUPABASE MIRROR UPSERTS ====================

    public void upsertRemoteStore(String id, String name, String category, String description,
                                  String address, double lat, double lng, double radiusKm,
                                  String openHours, boolean isOpen, double ratingAvg, int followers) {
        upsertRemoteStore(id, name, category, description, address, lat, lng, radiusKm,
                openHours, isOpen, ratingAvg, followers, "", "");
    }

    public void upsertRemoteStore(String id, String name, String category, String description,
                                  String address, double lat, double lng, double radiusKm,
                                  String openHours, boolean isOpen, double ratingAvg, int followers,
                                  String avatarUri, String bannerUri) {
        if (TextUtils.isEmpty(id) || TextUtils.isEmpty(name)) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("id", id);
        cv.put("name", name);
        cv.put("category", category != null ? category : "Kriya Lokal");
        cv.put("description", description != null ? description : "");
        cv.put("address", address != null ? address : "");
        cv.put("latitude", lat != 0 ? lat : -7.3274);
        cv.put("longitude", lng != 0 ? lng : 108.2207);
        cv.put("delivery_radius_km", radiusKm > 0 ? radiusKm : 5.0);
        cv.put("open_hours", openHours != null ? openHours : "08:00 - 20:00");
        cv.put("is_open", isOpen ? 1 : 0);
        cv.put("rating", ratingAvg > 0 ? ratingAvg : 5.0);
        cv.put("followers", Math.max(0, followers));
        cv.put("avatar_uri", avatarUri != null ? avatarUri : "");
        cv.put("banner_uri", bannerUri != null ? bannerUri : "");
        cv.put("distance_km", 0.5);
        db.insertWithOnConflict("stores", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public void upsertRemoteProduct(String id, String shopId, String storeName, String title,
                                    String sku, String description, double priceIdr, int stock,
                                    int lowStockThreshold, boolean isConsignment,
                                    double consignmentFeePct, String imageUrl, boolean isActive) {
        if (TextUtils.isEmpty(id) || TextUtils.isEmpty(title)) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("id", id);
        cv.put("store_id", shopId);
        cv.put("store_name", storeName != null ? storeName : "Mitra WarungKa");
        cv.put("name", title);
        cv.put("sku", sku != null ? sku : "");
        cv.put("category", "Kriya Lokal");
        cv.put("description", description != null ? description : "");
        cv.put("price", priceIdr);
        cv.put("stock", Math.max(0, stock));
        cv.put("low_stock_threshold", Math.max(0, lowStockThreshold));
        cv.put("is_consignment", isConsignment ? 1 : 0);
        cv.put("consignment_fee_pct", consignmentFeePct);
        cv.put("image_url", imageUrl != null ? imageUrl : "");
        cv.put("is_active", isActive ? 1 : 0);
        cv.put("updated_at", System.currentTimeMillis());
        db.insertWithOnConflict("products", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public void upsertRemoteVideo(String id, String shopId, String title, String caption,
                                  String videoPath, String thumbnailPath, String status,
                                  long viewsCount) {
        upsertRemoteVideo(id, shopId, title, caption, videoPath, thumbnailPath, status, viewsCount,
                "Mitra WarungKa", "");
    }

    public void upsertRemoteVideo(String id, String shopId, String title, String caption,
                                  String videoPath, String thumbnailPath, String status,
                                  long viewsCount, String creatorName, String creatorAvatar) {
        if (TextUtils.isEmpty(id) || TextUtils.isEmpty(videoPath)) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("id", id);
        cv.put("shop_id", shopId != null ? shopId : "");
        cv.put("title", title != null ? title : "Video Karya");
        cv.put("caption", caption != null ? caption : "");
        cv.put("video_path", videoPath);
        cv.put("thumbnail_path", thumbnailPath != null ? thumbnailPath : "");
        cv.put("status", status != null ? status : "PUBLISHED");
        cv.put("views_count", Math.max(0, viewsCount));
        cv.put("created_at", System.currentTimeMillis());
        db.insertWithOnConflict("seller_videos", null, cv, SQLiteDatabase.CONFLICT_REPLACE);

        if ("PUBLISHED".equalsIgnoreCase(status)) {
            ContentValues reel = new ContentValues();
            reel.put("video_id", id);
            reel.put("title", title != null ? title : "Video Karya");
            reel.put("description", caption != null ? caption : "");
            reel.put("duration", 0);
            reel.put("cover_image_url", thumbnailPath != null ? thumbnailPath : "");
            reel.put("embed_link", videoPath);
            reel.put("share_url", videoPath);
            reel.put("creator_name", !TextUtils.isEmpty(creatorName) ? creatorName : "Mitra WarungKa");
            reel.put("creator_avatar", creatorAvatar != null ? creatorAvatar : "");
            reel.put("tagged_product_id", "");
            reel.put("published_at", System.currentTimeMillis());
            db.insertWithOnConflict("published_reels", null, reel, SQLiteDatabase.CONFLICT_REPLACE);
        }
    }

    public void incrementVideoViewLocal(String videoId) {
        if (TextUtils.isEmpty(videoId)) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.execSQL("UPDATE seller_videos SET views_count = COALESCE(views_count, 0) + 1 WHERE id = ?",
                new Object[]{videoId});
    }

    public void upsertRemoteStoreVoucher(String id, String storeId, String code, String title,
                                         double discountAmount, double minSpend, int quota,
                                         int usedCount, long expiryAt, String category, boolean isActive) {
        if (TextUtils.isEmpty(id) || TextUtils.isEmpty(storeId) || TextUtils.isEmpty(code)) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("id", id);
        cv.put("store_id", storeId);
        cv.put("code", code.trim().toUpperCase(Locale.US));
        cv.put("title", title != null ? title.trim() : "Voucher Toko");
        cv.put("discount_amount", Math.max(0.0, discountAmount));
        cv.put("min_spend", Math.max(0.0, minSpend));
        cv.put("quota", Math.max(1, quota));
        cv.put("used_count", Math.max(0, usedCount));
        cv.put("expiry_at", expiryAt);
        cv.put("category", !TextUtils.isEmpty(category) ? category : "Voucher Toko");
        cv.put("is_active", isActive ? 1 : 0);
        cv.put("created_at", System.currentTimeMillis());
        db.insertWithOnConflict("store_vouchers", null, cv, SQLiteDatabase.CONFLICT_REPLACE);

        if (isActive && !TextUtils.isEmpty(title)) {
            ContentValues stCv = new ContentValues();
            stCv.put("active_voucher", title.trim());
            db.update("stores", stCv, "id = ?", new String[]{storeId});
        }
    }

    public void upsertRemoteClaimedVoucher(String voucherId, String title, double discountAmount,
                                           double minSpend, String category, String storeId,
                                           String code, boolean isUsed, long expiresAt) {
        if (TextUtils.isEmpty(voucherId)) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("id", voucherId);
        cv.put("title", title != null ? title : "Voucher Toko");
        cv.put("discount_amount", Math.max(0.0, discountAmount));
        cv.put("min_spend", Math.max(0.0, minSpend));
        cv.put("category", !TextUtils.isEmpty(category) ? category : "Voucher Toko");
        cv.put("store_id", storeId != null ? storeId : "");
        cv.put("code", code != null ? code : "");
        cv.put("is_used", isUsed ? 1 : 0);
        cv.put("expires_at", expiresAt);
        cv.put("claimed_at", System.currentTimeMillis());
        db.insertWithOnConflict("claimed_vouchers", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public void incrementStoreVoucherUsedLocal(String voucherId) {
        if (TextUtils.isEmpty(voucherId)) return;
        dbHelper.getWritableDatabase().execSQL(
                "UPDATE store_vouchers SET used_count = MIN(quota, COALESCE(used_count, 0) + 1) WHERE id = ?",
                new Object[]{voucherId});
    }

    public void pruneCatalogToRemoteIds(java.util.Set<String> validStoreIds, java.util.Set<String> validProductIds) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        db.beginTransaction();
        try {
            if (validProductIds != null) {
                if (validProductIds.isEmpty()) {
                    db.delete("products", null, null);
                } else {
                    StringBuilder placeholders = new StringBuilder();
                    String[] args = new String[validProductIds.size()];
                    int i = 0;
                    for (String id : validProductIds) {
                        if (i > 0) placeholders.append(",");
                        placeholders.append("?");
                        args[i++] = id;
                    }
                    db.delete("products", "id NOT IN (" + placeholders + ")", args);
                }
            }
            if (validStoreIds != null && !validStoreIds.isEmpty()) {
                StringBuilder placeholders = new StringBuilder();
                String[] args = new String[validStoreIds.size()];
                int i = 0;
                for (String id : validStoreIds) {
                    if (i > 0) placeholders.append(",");
                    placeholders.append("?");
                    args[i++] = id;
                }
                db.delete("stores", "id NOT IN (" + placeholders + ")", args);
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void syncRemoteShopWallet(String shopId, double availableIdr, double pendingIdr) {
        if (TextUtils.isEmpty(shopId)) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("shop_id", shopId);
        cv.put("available_idr", Math.max(0.0, availableIdr));
        cv.put("pending_idr", Math.max(0.0, pendingIdr));
        cv.put("updated_at", System.currentTimeMillis());
        db.insertWithOnConflict("wallet_accounts", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public void upsertRemoteOrder(String orderId, String orderNumber, String storeId, String storeName,
                                  String itemsSummary, String status, double subtotal, double shippingCost,
                                  double discount, double grandTotal, String paymentMethod,
                                  String deliveryMethod, String fulfillmentType, String addressText,
                                  String trackingNumber, String cancelReason,
                                  long createdAtMs, long updatedAtMs) {
        if (TextUtils.isEmpty(orderId)) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        String mappedStatus = OrderStateMachine.fromServerStatus(status);
        // Preserve local PENILAIAN state if buyer has received order locally but hasn't reviewed yet
        try (Cursor c = db.rawQuery("SELECT status FROM orders WHERE order_id = ?", new String[]{orderId})) {
            if (c.moveToFirst()) {
                String existing = c.getString(0);
                if (OrderStateMachine.STATUS_TO_REVIEW.equals(existing)
                        && OrderStateMachine.STATUS_COMPLETED.equals(mappedStatus)) {
                    mappedStatus = OrderStateMachine.STATUS_TO_REVIEW;
                }
            }
        }
        ContentValues cv = new ContentValues();
        cv.put("order_id", orderId);
        cv.put("order_number", !TextUtils.isEmpty(orderNumber) ? orderNumber : orderId);
        cv.put("store_id", storeId != null ? storeId : "");
        cv.put("store_name", !TextUtils.isEmpty(storeName) ? storeName : "Galeri Kriya");
        cv.put("items_summary", !TextUtils.isEmpty(itemsSummary) ? itemsSummary : "Pesanan Kriya");
        cv.put("status", mappedStatus);
        cv.put("subtotal", Math.max(0.0, subtotal));
        cv.put("shipping_cost", Math.max(0.0, shippingCost));
        cv.put("discount", Math.max(0.0, discount));
        cv.put("grand_total", Math.max(0.0, grandTotal));
        cv.put("payment_method", !TextUtils.isEmpty(paymentMethod) ? paymentMethod : "QRIS");
        cv.put("delivery_method", !TextUtils.isEmpty(deliveryMethod) ? deliveryMethod :
                ("PICKUP".equalsIgnoreCase(fulfillmentType) ? "Ambil di Toko" : "Kurir Instan"));
        cv.put("fulfillment_type", !TextUtils.isEmpty(fulfillmentType) ? fulfillmentType : "DELIVERY");
        cv.put("address_text", addressText != null ? addressText : "");
        cv.put("tracking_number", trackingNumber != null ? trackingNumber : "");
        cv.put("cancel_reason", cancelReason != null ? cancelReason : "");
        cv.put("created_at", createdAtMs > 0 ? createdAtMs : System.currentTimeMillis());
        cv.put("updated_at", updatedAtMs > 0 ? updatedAtMs : System.currentTimeMillis());
        db.insertWithOnConflict("orders", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }
}
