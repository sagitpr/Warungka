package com.warungka.app.data.local;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/**
 * Single Source of Truth local SQLite database for WarungKa.
 * Persists products, stores, cart, wishlist, recently viewed, orders,
 * chat threads/messages, addresses, wallet transactions, and claimed vouchers.
 */
public class WarungKaDbHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "warungka_local.db";
    private static final int DB_VERSION = 2;

    private static volatile WarungKaDbHelper instance;

    public static WarungKaDbHelper getInstance(Context context) {
        if (instance == null) {
            synchronized (WarungKaDbHelper.class) {
                if (instance == null) {
                    instance = new WarungKaDbHelper(context.getApplicationContext());
                }
            }
        }
        return instance;
    }

    private WarungKaDbHelper(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override
    public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS stores ("
                + "id TEXT PRIMARY KEY,"
                + "name TEXT NOT NULL,"
                + "category TEXT,"
                + "distance_km REAL,"
                + "rating REAL,"
                + "followers INTEGER,"
                + "is_trending INTEGER DEFAULT 0,"
                + "is_followed INTEGER DEFAULT 0,"
                + "active_voucher TEXT)");

        db.execSQL("CREATE TABLE IF NOT EXISTS products ("
                + "id TEXT PRIMARY KEY,"
                + "sku TEXT,"
                + "store_id TEXT,"
                + "store_name TEXT,"
                + "name TEXT NOT NULL,"
                + "category TEXT,"
                + "description TEXT,"
                + "price REAL,"
                + "image_url TEXT,"
                + "rating REAL,"
                + "sold_count INTEGER,"
                + "customizable INTEGER DEFAULT 0)");

        db.execSQL("CREATE TABLE IF NOT EXISTS cart_items ("
                + "id TEXT PRIMARY KEY,"
                + "product_id TEXT NOT NULL,"
                + "store_id TEXT,"
                + "store_name TEXT,"
                + "product_name TEXT,"
                + "image_url TEXT,"
                + "variant TEXT,"
                + "unit_price REAL,"
                + "quantity INTEGER,"
                + "is_selected INTEGER DEFAULT 1)");

        db.execSQL("CREATE TABLE IF NOT EXISTS wishlist ("
                + "product_id TEXT PRIMARY KEY,"
                + "added_at INTEGER)");

        db.execSQL("CREATE TABLE IF NOT EXISTS recently_viewed ("
                + "product_id TEXT PRIMARY KEY,"
                + "viewed_at INTEGER)");

        db.execSQL("CREATE TABLE IF NOT EXISTS orders ("
                + "order_id TEXT PRIMARY KEY,"
                + "order_number TEXT,"
                + "store_name TEXT,"
                + "items_summary TEXT,"
                + "status TEXT,"
                + "subtotal REAL,"
                + "shipping_cost REAL,"
                + "discount REAL,"
                + "grand_total REAL,"
                + "payment_method TEXT,"
                + "delivery_method TEXT,"
                + "address_text TEXT,"
                + "created_at INTEGER)");

        db.execSQL("CREATE TABLE IF NOT EXISTS chat_threads ("
                + "thread_id TEXT PRIMARY KEY,"
                + "store_id TEXT,"
                + "store_name TEXT,"
                + "last_message TEXT,"
                + "last_time INTEGER,"
                + "unread_count INTEGER DEFAULT 0,"
                + "is_online INTEGER DEFAULT 1)");

        db.execSQL("CREATE TABLE IF NOT EXISTS chat_messages ("
                + "msg_id TEXT PRIMARY KEY,"
                + "thread_id TEXT NOT NULL,"
                + "is_from_buyer INTEGER,"
                + "msg_type TEXT,"
                + "content TEXT,"
                + "attached_product_id TEXT,"
                + "attached_product_name TEXT,"
                + "attached_product_price REAL,"
                + "timestamp INTEGER)");

        db.execSQL("CREATE TABLE IF NOT EXISTS user_addresses ("
                + "id TEXT PRIMARY KEY,"
                + "label TEXT,"
                + "recipient_name TEXT,"
                + "phone TEXT,"
                + "full_address TEXT,"
                + "latitude REAL,"
                + "longitude REAL,"
                + "is_primary INTEGER DEFAULT 0)");

        db.execSQL("CREATE TABLE IF NOT EXISTS wallet_transactions ("
                + "id TEXT PRIMARY KEY,"
                + "title TEXT,"
                + "type TEXT,"
                + "amount REAL,"
                + "timestamp INTEGER)");

        db.execSQL("CREATE TABLE IF NOT EXISTS claimed_vouchers ("
                + "id TEXT PRIMARY KEY,"
                + "title TEXT,"
                + "discount_amount REAL,"
                + "min_spend REAL,"
                + "category TEXT,"
                + "claimed_at INTEGER)");

        createPublishedReelsTable(db);

        seedInitialEcosystem(db);
    }

    private void createPublishedReelsTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS published_reels ("
                + "video_id TEXT PRIMARY KEY,"
                + "title TEXT,"
                + "description TEXT,"
                + "duration INTEGER,"
                + "cover_image_url TEXT,"
                + "embed_link TEXT,"
                + "share_url TEXT,"
                + "creator_name TEXT,"
                + "creator_avatar TEXT,"
                + "tagged_product_id TEXT,"
                + "published_at INTEGER)");
    }

    private void addColumnIfMissing(SQLiteDatabase db, String table, String column, String type) {
        boolean exists = false;
        try (Cursor c = db.rawQuery("PRAGMA table_info(" + table + ")", null)) {
            int nameIndex = c.getColumnIndex("name");
            while (c.moveToNext()) {
                if (nameIndex >= 0 && column.equalsIgnoreCase(c.getString(nameIndex))) {
                    exists = true;
                    break;
                }
            }
        }
        if (!exists) {
            db.execSQL("ALTER TABLE " + table + " ADD COLUMN " + column + " " + type);
        }
    }

    private void seedInitialEcosystem(SQLiteDatabase db) {
        // Stores
        db.execSQL("INSERT OR IGNORE INTO stores VALUES ('st-1','Galeri Kriya Bu Siti','Anyaman & Mainan Lokal',0.3,4.9,1240,1,0,'Diskon Rp 15.000')");
        db.execSQL("INSERT OR IGNORE INTO stores VALUES ('st-2','Galeri Kriya Pak Ade','Hiasan Ukir & Kerajinan',0.6,4.8,890,1,0,'Potongan Rp 10.000')");

        // Indexed Products (powers Search, Store, Detail, Cart, Checkout)
        db.execSQL("INSERT OR IGNORE INTO products VALUES ('idx-1','WRK-MJ-01','st-1','Galeri Kriya Bu Siti','Meja Rotan Anyam Bulat','Meja & Anyaman','Meja ruang tamu anyaman rotan alami buatan tangan perajin Tasikmalaya.',245000,'img_tas_mendong.png',4.9,86,1)");
        db.execSQL("INSERT OR IGNORE INTO products VALUES ('idx-2','WRK-MJ-02','st-2','Galeri Kriya Pak Ade','Meja Kopi Kayu Jati Minimalis','Meja & Kayu','Meja kopi kayu jati solid dengan finishing natural ramah lingkungan.',320000,'img_gasing_kayu.png',4.8,54,1)");
        db.execSQL("INSERT OR IGNORE INTO products VALUES ('idx-3','WRK-MND-01','st-1','Galeri Kriya Bu Siti','Tas Anyaman Mendong Tradisional','Anyaman','Tas tangan estetik dari serat mendong alam khas Tasikmalaya.',125000,'img_tas_mendong.png',4.9,210,1)");
        db.execSQL("INSERT OR IGNORE INTO products VALUES ('idx-4','WRK-PYG-02','st-2','Galeri Kriya Pak Ade','Payung Geulis Mini Lukis Klasik','Hiasan','Payung hias tradisional lukisan tangan khas Sunda.',175000,'img_payung_geulis.png',4.8,142,1)");
        db.execSQL("INSERT OR IGNORE INTO products VALUES ('idx-5','WRK-KLM-03','st-2','Galeri Kriya Pak Ade','Kelom Geulis Ukir Kayu Mahoni','Galeri','Sandal kayu tradisional ukir bunga artistik.',145000,'img_kelom_geulis.png',4.7,98,0)");
        db.execSQL("INSERT OR IGNORE INTO products VALUES ('idx-6','WRK-GSG-04','st-1','Galeri Kriya Bu Siti','Gasing Kayu Tradisional Nusantara','Mainan','Mainan edukatif ketangkasan gasing kayu putar tradisional.',45000,'img_gasing_kayu.png',4.9,315,0)");

        // Default primary address
        db.execSQL("INSERT OR IGNORE INTO user_addresses VALUES ('addr-1','Rumah','Sobat Kriya','0812-3456-7890','Jl. Kebudayaan Nusantara No. 8, Tasikmalaya',-7.3274,108.2207,1)");

        // Initial chat threads (Store & System)
        long now = System.currentTimeMillis();
        db.execSQL("INSERT OR IGNORE INTO chat_threads VALUES ('th-sys','sys','Asisten Sistem WarungKa','Selamat datang! Ada kendala pesanan atau QRIS?'," + now + ",1,1)");
        db.execSQL("INSERT OR IGNORE INTO chat_threads VALUES ('th-st-1','st-1','Galeri Kriya Bu Siti','Halo kak, anyaman mendong ready stok ya!'," + (now - 3600000) + ",1,1)");
        db.execSQL("INSERT OR IGNORE INTO chat_messages VALUES ('m-init-1','th-sys',0,'TEXT','Selamat datang di WarungKa! Ada yang bisa sistem bantu terkait pesanan atau pembayaran?',NULL,NULL,0," + now + ")");
        db.execSQL("INSERT OR IGNORE INTO chat_messages VALUES ('m-init-2','th-st-1',0,'TEXT','Halo kak! Silakan tanya stok atau kustomisasi ukuran anyaman kami.',NULL,NULL,0," + (now - 3600000) + ")");

        // Initial wallet transaction
        db.execSQL("INSERT OR IGNORE INTO wallet_transactions VALUES ('w-1','Bonus Saldo Kurator','TOPUP',250000," + (now - 86400000) + ")");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // v2: the TikTok reels table and the products rating/sold_count columns
        // shipped after the first release, so installs created with v1 never got
        // them. Without this, opening the Video tab threw
        // "no such table: published_reels".
        createPublishedReelsTable(db);
        addColumnIfMissing(db, "products", "rating", "REAL");
        addColumnIfMissing(db, "products", "sold_count", "INTEGER");
    }
}
