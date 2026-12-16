package com.warungka.app.repository;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import com.warungka.app.data.local.WarungKaDbHelper;
import com.warungka.app.model.CartItem;
import com.warungka.app.model.ChatMessage;
import com.warungka.app.model.ChatThread;
import com.warungka.app.model.ClaimedVoucher;
import com.warungka.app.model.Order;
import com.warungka.app.model.Product;
import com.warungka.app.model.Store;
import com.warungka.app.model.UserAddress;
import com.warungka.app.model.VideoReel;
import com.warungka.app.model.WalletTransaction;
import com.warungka.app.utils.SessionManager;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Single Source of Truth Repository backed by SQLite (WarungKaDbHelper) & SessionManager.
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

    // ==================== STORES ====================

    public List<Store> getAllStores() {
        List<Store> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT * FROM stores ORDER BY distance_km ASC", null)) {
            while (c.moveToNext()) {
                list.add(readStore(c));
            }
        }
        return list;
    }

    public Store getStoreById(String storeId) {
        if (storeId == null) return null;
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT * FROM stores WHERE id = ?", new String[]{storeId})) {
            if (c.moveToFirst()) return readStore(c);
        }
        return null;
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
        return new Store(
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
    }

    // ==================== PRODUCTS ====================

    public List<Product> getAllProducts() {
        List<Product> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT * FROM products", null)) {
            while (c.moveToNext()) {
                list.add(readProduct(c));
            }
        }
        return list;
    }

    public List<Product> getProductsByStore(String storeId) {
        List<Product> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT * FROM products WHERE store_id = ?", new String[]{storeId})) {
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
            if (c.moveToFirst()) return c.getString(0);
        }
        return "st-1";
    }

    public String getStoreNameForProduct(String productId) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT store_name FROM products WHERE id = ?", new String[]{productId})) {
            if (c.moveToFirst()) return c.getString(0);
        }
        return "Galeri Kriya Bu Siti";
    }

    public void addSellerProduct(String name, String category, double price, String description) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        String id = "prod-" + System.currentTimeMillis();
        ContentValues cv = new ContentValues();
        cv.put("id", id);
        cv.put("sku", "WRK-" + (System.currentTimeMillis() % 10000));
        cv.put("store_id", "st-1");
        cv.put("store_name", "Sanggar Saya");
        cv.put("name", name);
        cv.put("category", category);
        cv.put("description", description);
        cv.put("price", price);
        cv.put("image_url", "img_tas_mendong.png");
        cv.put("rating", 5.0);
        cv.put("sold_count", 0);
        cv.put("customizable", 1);
        db.insert("products", null, cv);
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
        int ratingIdx = c.getColumnIndex("rating");
        if (ratingIdx >= 0 && !c.isNull(ratingIdx)) p.setRating(c.getDouble(ratingIdx));
        int soldIdx = c.getColumnIndex("sold_count");
        if (soldIdx >= 0) p.setSoldCount(c.getInt(soldIdx));
        return p;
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

    public void addToCart(Product product, int qty, String variant) {
        if (product == null || qty <= 0) return;
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        String safeVariant = variant != null ? variant : "";

        try (Cursor c = db.rawQuery(
                "SELECT id, quantity FROM cart_items WHERE product_id = ? AND variant = ?",
                new String[]{product.getId(), safeVariant})) {
            if (c.moveToFirst()) {
                String id = c.getString(0);
                int newQty = c.getInt(1) + qty;
                ContentValues cv = new ContentValues();
                cv.put("quantity", newQty);
                db.update("cart_items", cv, "id = ?", new String[]{id});
                return;
            }
        }

        ContentValues cv = new ContentValues();
        cv.put("id", "cart-" + System.currentTimeMillis());
        cv.put("product_id", product.getId());
        cv.put("store_id", getStoreIdForProduct(product.getId()));
        cv.put("store_name", getStoreNameForProduct(product.getId()));
        cv.put("product_name", product.getName());
        cv.put("image_url", product.getImageUrl());
        cv.put("variant", safeVariant);
        cv.put("unit_price", product.getPrice());
        cv.put("quantity", qty);
        cv.put("is_selected", 1);
        db.insert("cart_items", null, cv);
    }

    public List<CartItem> getCartItems() {
        List<CartItem> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT * FROM cart_items", null)) {
            while (c.moveToNext()) {
                String prodId = c.getString(c.getColumnIndexOrThrow("product_id"));
                Product prod = getProductById(prodId);
                if (prod == null) {
                    prod = new Product(
                            prodId, prodId,
                            c.getString(c.getColumnIndexOrThrow("product_name")),
                            c.getString(c.getColumnIndexOrThrow("store_name")),
                            "", c.getDouble(c.getColumnIndexOrThrow("unit_price")),
                            c.getString(c.getColumnIndexOrThrow("image_url")), false
                    );
                }
                list.add(new CartItem(
                        c.getString(c.getColumnIndexOrThrow("id")),
                        prod,
                        c.getInt(c.getColumnIndexOrThrow("quantity")),
                        c.getString(c.getColumnIndexOrThrow("variant")),
                        c.getDouble(c.getColumnIndexOrThrow("unit_price"))
                ));
            }
        }
        return list;
    }

    public void updateCartQuantity(String cartItemId, int newQty) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        if (newQty <= 0) {
            db.delete("cart_items", "id = ?", new String[]{cartItemId});
        } else {
            ContentValues cv = new ContentValues();
            cv.put("quantity", newQty);
            db.update("cart_items", cv, "id = ?", new String[]{cartItemId});
        }
    }

    public void clearCart() {
        dbHelper.getWritableDatabase().delete("cart_items", null, null);
    }

    // ==================== ADDRESSES ====================

    public List<UserAddress> getAddresses() {
        List<UserAddress> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT * FROM user_addresses ORDER BY is_primary DESC", null)) {
            while (c.moveToNext()) {
                list.add(new UserAddress(
                        c.getString(c.getColumnIndexOrThrow("id")),
                        c.getString(c.getColumnIndexOrThrow("label")),
                        c.getString(c.getColumnIndexOrThrow("recipient_name")),
                        c.getString(c.getColumnIndexOrThrow("phone")),
                        c.getString(c.getColumnIndexOrThrow("full_address")),
                        c.getDouble(c.getColumnIndexOrThrow("latitude")),
                        c.getDouble(c.getColumnIndexOrThrow("longitude")),
                        c.getInt(c.getColumnIndexOrThrow("is_primary")) == 1
                ));
            }
        }
        return list;
    }

    public UserAddress getPrimaryAddress() {
        List<UserAddress> all = getAddresses();
        return all.isEmpty() ? null : all.get(0);
    }

    public void addAddress(String label, String recipient, String phone, String fullAddress, boolean primary) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        if (primary) {
            ContentValues reset = new ContentValues();
            reset.put("is_primary", 0);
            db.update("user_addresses", reset, null, null);
        }
        ContentValues cv = new ContentValues();
        cv.put("id", "addr-" + System.currentTimeMillis());
        cv.put("label", label);
        cv.put("recipient_name", recipient);
        cv.put("phone", phone);
        cv.put("full_address", fullAddress);
        cv.put("latitude", -7.3274);
        cv.put("longitude", 108.2207);
        cv.put("is_primary", primary ? 1 : 0);
        db.insert("user_addresses", null, cv);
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
        sessionManager.setWalletBalance(sessionManager.getWalletBalance() + amount);
        recordWalletTx(title, "TOPUP", amount);
    }

    public boolean withdrawWallet(double amount, String bank) {
        double current = sessionManager.getWalletBalance();
        if (amount <= 0 || amount > current) return false;
        sessionManager.setWalletBalance(current - amount);
        recordWalletTx("Tarik Dana ke " + bank, "WITHDRAW", -amount);
        return true;
    }

    public int dailyCheckInCoins() {
        int next = sessionManager.getKoinKriya() + 50;
        sessionManager.setKoinKriya(next);
        return next;
    }

    private void recordWalletTx(String title, String type, double amount) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("id", "w-" + System.currentTimeMillis());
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

    // ==================== VOUCHERS ====================

    public void claimVoucher(String id, String title, double discount, double minSpend, String category) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("id", id);
        cv.put("title", title);
        cv.put("discount_amount", discount);
        cv.put("min_spend", minSpend);
        cv.put("category", category);
        cv.put("claimed_at", System.currentTimeMillis());
        db.insertWithOnConflict("claimed_vouchers", null, cv, SQLiteDatabase.CONFLICT_REPLACE);
    }

    public boolean isVoucherClaimed(String id) {
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT 1 FROM claimed_vouchers WHERE id = ?", new String[]{id})) {
            return c.moveToFirst();
        }
    }

    public List<ClaimedVoucher> getClaimedVouchers() {
        List<ClaimedVoucher> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT * FROM claimed_vouchers ORDER BY claimed_at DESC", null)) {
            while (c.moveToNext()) {
                list.add(new ClaimedVoucher(
                        c.getString(c.getColumnIndexOrThrow("id")),
                        c.getString(c.getColumnIndexOrThrow("title")),
                        c.getDouble(c.getColumnIndexOrThrow("discount_amount")),
                        c.getDouble(c.getColumnIndexOrThrow("min_spend")),
                        c.getString(c.getColumnIndexOrThrow("category"))
                ));
            }
        }
        return list;
    }

    // ==================== ORDERS ====================

    public Order createOrder(List<CartItem> items, double subtotal, double shippingCost,
                             double discount, int usedCoins, String paymentMethod,
                             String deliveryMethod, String addressText) {
        double grandTotal = Math.max(0, subtotal + shippingCost - discount - (usedCoins * 10.0));
        if ("Saldo WarungKa".equalsIgnoreCase(paymentMethod)) {
            double balance = sessionManager.getWalletBalance();
            if (balance < grandTotal) return null;
            sessionManager.setWalletBalance(balance - grandTotal);
            recordWalletTx("Pembayaran Pesanan WarungKa", "PAYMENT", -grandTotal);
        }
        if (usedCoins > 0) {
            sessionManager.setKoinKriya(Math.max(0, sessionManager.getKoinKriya() - usedCoins));
        }

        StringBuilder summary = new StringBuilder();
        String storeName = "Galeri Kriya Bu Siti";
        for (CartItem item : items) {
            if (summary.length() > 0) summary.append(", ");
            summary.append(item.getProduct().getName()).append(" x").append(item.getQuantity());
            storeName = getStoreNameForProduct(item.getProduct().getId());
        }

        SimpleDateFormat sdf = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.getDefault());
        String orderId = "ord-" + System.currentTimeMillis();
        String orderNum = "WRK-" + sdf.format(new Date());
        long now = System.currentTimeMillis();
        String status = "DIKEMAS";

        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("order_id", orderId);
        cv.put("order_number", orderNum);
        cv.put("store_name", storeName);
        cv.put("items_summary", summary.toString());
        cv.put("status", status);
        cv.put("subtotal", subtotal);
        cv.put("shipping_cost", shippingCost);
        cv.put("discount", discount);
        cv.put("grand_total", grandTotal);
        cv.put("payment_method", paymentMethod);
        cv.put("delivery_method", deliveryMethod);
        cv.put("address_text", addressText);
        cv.put("created_at", now);
        db.insert("orders", null, cv);

        clearCart();

        return new Order(orderId, orderNum, now, status, items, subtotal, shippingCost, grandTotal, paymentMethod);
    }

    public List<Order> getOrdersByStatus(String status) {
        List<Order> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        String query = status == null
                ? "SELECT * FROM orders ORDER BY created_at DESC"
                : "SELECT * FROM orders WHERE status = ? ORDER BY created_at DESC";
        String[] args = status == null ? null : new String[]{status};

        try (Cursor c = db.rawQuery(query, args)) {
            while (c.moveToNext()) {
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
                // Store items_summary in a virtual CartItem so existing adapters display cleanly
                Product p = new Product("p-sum", "", c.getString(c.getColumnIndexOrThrow("items_summary")),
                        c.getString(c.getColumnIndexOrThrow("store_name")), "", o.getGrandTotal(), "", false);
                o.getItems().add(new CartItem("ci-sum", p, 1, c.getString(c.getColumnIndexOrThrow("delivery_method")), o.getGrandTotal()));
                list.add(o);
            }
        }
        return list;
    }

    public void updateOrderStatus(String orderId, String nextStatus) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("status", nextStatus);
        db.update("orders", cv, "order_id = ?", new String[]{orderId});
    }

    public void submitOrderReview(String orderId) {
        updateOrderStatus(orderId, "SELESAI");
        sessionManager.setKoinKriya(sessionManager.getKoinKriya() + 50);
    }

    // ==================== CHAT SYSTEM ====================

    public List<ChatThread> getChatThreads() {
        List<ChatThread> list = new ArrayList<>();
        SQLiteDatabase db = dbHelper.getReadableDatabase();
        try (Cursor c = db.rawQuery("SELECT * FROM chat_threads ORDER BY last_time DESC", null)) {
            while (c.moveToNext()) {
                list.add(new ChatThread(
                        c.getString(c.getColumnIndexOrThrow("thread_id")),
                        c.getString(c.getColumnIndexOrThrow("store_id")),
                        c.getString(c.getColumnIndexOrThrow("store_name")),
                        c.getString(c.getColumnIndexOrThrow("last_message")),
                        c.getLong(c.getColumnIndexOrThrow("last_time")),
                        c.getInt(c.getColumnIndexOrThrow("unread_count")),
                        c.getInt(c.getColumnIndexOrThrow("is_online")) == 1
                ));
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
        long now = System.currentTimeMillis();
        ContentValues cv = new ContentValues();
        cv.put("msg_id", "msg-" + now + "-" + (fromBuyer ? "b" : "s"));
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
        db.update("chat_threads", thCv, "thread_id = ?", new String[]{threadId});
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

    public void updatePublishedReelUrls(String videoId, String coverUrl, String embedLink) {
        SQLiteDatabase db = dbHelper.getWritableDatabase();
        ContentValues cv = new ContentValues();
        cv.put("cover_image_url", coverUrl);
        cv.put("embed_link", embedLink);
        db.update("published_reels", cv, "video_id = ?", new String[]{videoId});
    }

    public List<VideoReel> getPublishedReels() {
        List<VideoReel> list = new ArrayList<>();
        try {
            SQLiteDatabase db = dbHelper.getReadableDatabase();
            collectPublishedReels(db, list);
        } catch (RuntimeException e) {
            // A broken/unmigrated local DB must never take the Video tab down.
            return list;
        }
        return list;
    }

    private void collectPublishedReels(SQLiteDatabase db, List<VideoReel> list) {
        try (Cursor c = db.rawQuery("SELECT * FROM published_reels ORDER BY published_at DESC", null)) {
            while (c.moveToNext()) {
                String prodId = c.getString(c.getColumnIndexOrThrow("tagged_product_id"));
                VideoReel.TaggedProduct tagged = null;
                if (prodId != null && !prodId.isEmpty()) {
                    Product p = getProductById(prodId);
                    if (p != null) {
                        tagged = new VideoReel.TaggedProduct(
                                p.getId(), p.getName(), p.getPrice(),
                                "file:///android_asset/images/" + p.getImageUrl());
                    }
                }
                String desc = c.getString(c.getColumnIndexOrThrow("description"));
                String title = c.getString(c.getColumnIndexOrThrow("title"));
                String caption = (desc != null && !desc.isEmpty()) ? desc : title;

                list.add(new VideoReel(
                        c.getString(c.getColumnIndexOrThrow("video_id")),
                        c.getString(c.getColumnIndexOrThrow("embed_link")),
                        c.getString(c.getColumnIndexOrThrow("cover_image_url")),
                        caption,
                        c.getString(c.getColumnIndexOrThrow("creator_name")),
                        c.getString(c.getColumnIndexOrThrow("creator_avatar")),
                        "Galeri Kriya",
                        "0.3 km",
                        0, 0, false, tagged
                ));
            }
        }
    }
}
