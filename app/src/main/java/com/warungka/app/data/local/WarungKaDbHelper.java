package com.warungka.app.data.local;

import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

/**
 * Single Source of Truth local SQLite database for WarungKa (v3).
 * Persists stores, products (with stock & lifecycle), cart, wishlist, recently viewed,
 * orders & normalized order_items, store_vouchers, reviews, chat, addresses,
 * wallet & coin ledgers, login_devices, and offline sync_queue.
 */
public class WarungKaDbHelper extends SQLiteOpenHelper {

    private static final String DB_NAME = "warungka_local.db";
    private static final int DB_VERSION = 4;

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
                + "active_voucher TEXT,"
                + "description TEXT DEFAULT '',"
                + "address TEXT DEFAULT 'Jl. Cihideung, Tasikmalaya',"
                + "latitude REAL DEFAULT -7.3274,"
                + "longitude REAL DEFAULT 108.2207,"
                + "is_open INTEGER DEFAULT 1,"
                + "open_hours TEXT DEFAULT '08:00 - 20:00',"
                + "delivery_radius_km REAL DEFAULT 5.0,"
                + "avatar_uri TEXT DEFAULT '',"
                + "banner_uri TEXT DEFAULT '',"
                + "total_visitors INTEGER DEFAULT 0)");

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
                + "rating REAL DEFAULT 5.0,"
                + "sold_count INTEGER DEFAULT 0,"
                + "customizable INTEGER DEFAULT 0,"
                + "stock INTEGER DEFAULT 10,"
                + "low_stock_threshold INTEGER DEFAULT 5,"
                + "is_consignment INTEGER DEFAULT 0,"
                + "consignment_fee_pct REAL DEFAULT 0.0,"
                + "is_active INTEGER DEFAULT 1,"
                + "original_price REAL DEFAULT 0,"
                + "weight_gram INTEGER DEFAULT 500,"
                + "created_at INTEGER DEFAULT 0,"
                + "updated_at INTEGER DEFAULT 0)");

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
                + "store_id TEXT,"
                + "store_name TEXT,"
                + "items_summary TEXT,"
                + "status TEXT,"
                + "subtotal REAL,"
                + "shipping_cost REAL,"
                + "discount REAL,"
                + "grand_total REAL,"
                + "payment_method TEXT,"
                + "delivery_method TEXT,"
                + "fulfillment_type TEXT DEFAULT 'DELIVERY',"
                + "handover_proof_uri TEXT DEFAULT '',"
                + "address_text TEXT,"
                + "buyer_note TEXT DEFAULT '',"
                + "tracking_number TEXT DEFAULT '',"
                + "pickup_code TEXT DEFAULT '',"
                + "cancel_reason TEXT DEFAULT '',"
                + "return_reason TEXT DEFAULT '',"
                + "created_at INTEGER,"
                + "updated_at INTEGER DEFAULT 0)");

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
                + "store_id TEXT,"
                + "code TEXT DEFAULT '',"
                + "is_used INTEGER DEFAULT 0,"
                + "expires_at INTEGER DEFAULT 0,"
                + "claimed_at INTEGER)");

        createPublishedReelsTable(db);
        createV3Tables(db);
        createV4Tables(db);
        seedInitialEcosystem(db);
    }

    private void createV4Tables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS shop_members ("
                + "shop_id TEXT NOT NULL,"
                + "user_email TEXT NOT NULL,"
                + "role TEXT NOT NULL DEFAULT 'owner',"
                + "PRIMARY KEY (shop_id, user_email))");

        db.execSQL("CREATE TABLE IF NOT EXISTS seller_videos ("
                + "id TEXT PRIMARY KEY,"
                + "shop_id TEXT NOT NULL,"
                + "title TEXT NOT NULL,"
                + "caption TEXT DEFAULT '',"
                + "video_path TEXT NOT NULL,"
                + "thumbnail_path TEXT DEFAULT '',"
                + "status TEXT DEFAULT 'PUBLISHED',"
                + "views_count INTEGER DEFAULT 0,"
                + "tagged_product_id TEXT,"
                + "created_at INTEGER DEFAULT 0)");

        db.execSQL("CREATE TABLE IF NOT EXISTS video_products ("
                + "video_id TEXT NOT NULL,"
                + "product_id TEXT NOT NULL,"
                + "PRIMARY KEY (video_id, product_id))");

        db.execSQL("CREATE TABLE IF NOT EXISTS wallet_accounts ("
                + "shop_id TEXT PRIMARY KEY,"
                + "available_idr REAL DEFAULT 0,"
                + "pending_idr REAL DEFAULT 0,"
                + "updated_at INTEGER DEFAULT 0)");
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

    private void createV3Tables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS order_items ("
                + "id TEXT PRIMARY KEY,"
                + "order_id TEXT NOT NULL,"
                + "product_id TEXT NOT NULL,"
                + "product_name TEXT,"
                + "variant TEXT,"
                + "unit_price REAL,"
                + "quantity INTEGER,"
                + "subtotal REAL,"
                + "image_url TEXT)");

        db.execSQL("CREATE TABLE IF NOT EXISTS store_vouchers ("
                + "id TEXT PRIMARY KEY,"
                + "store_id TEXT NOT NULL,"
                + "code TEXT NOT NULL,"
                + "title TEXT NOT NULL,"
                + "discount_amount REAL NOT NULL,"
                + "min_spend REAL DEFAULT 0,"
                + "quota INTEGER DEFAULT 50,"
                + "used_count INTEGER DEFAULT 0,"
                + "expiry_at INTEGER DEFAULT 0,"
                + "category TEXT DEFAULT 'Voucher Toko',"
                + "is_active INTEGER DEFAULT 1,"
                + "created_at INTEGER DEFAULT 0)");

        db.execSQL("CREATE TABLE IF NOT EXISTS reviews ("
                + "id TEXT PRIMARY KEY,"
                + "order_id TEXT,"
                + "product_id TEXT,"
                + "product_name TEXT,"
                + "store_id TEXT,"
                + "rating REAL,"
                + "comment TEXT,"
                + "buyer_name TEXT,"
                + "created_at INTEGER)");

        db.execSQL("CREATE TABLE IF NOT EXISTS coin_history ("
                + "id TEXT PRIMARY KEY,"
                + "title TEXT,"
                + "delta INTEGER,"
                + "timestamp INTEGER)");

        db.execSQL("CREATE TABLE IF NOT EXISTS login_devices ("
                + "id TEXT PRIMARY KEY,"
                + "device_name TEXT,"
                + "os_version TEXT,"
                + "last_active_at INTEGER,"
                + "is_current INTEGER DEFAULT 0)");

        db.execSQL("CREATE TABLE IF NOT EXISTS sync_queue ("
                + "id TEXT PRIMARY KEY,"
                + "entity_type TEXT,"
                + "action TEXT,"
                + "payload_json TEXT,"
                + "status TEXT DEFAULT 'PENDING',"
                + "retry_count INTEGER DEFAULT 0,"
                + "created_at INTEGER)");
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
        long now = System.currentTimeMillis();
        long endOf2026 = now + (180L * 24L * 3600L * 1000L);

        // Stores (explicit column lists)
        db.execSQL("INSERT OR IGNORE INTO stores (id,name,category,distance_km,rating,followers,is_trending,is_followed,active_voucher,description,address,latitude,longitude,is_open,open_hours,total_visitors) VALUES "
                + "('st-1','Galeri Kriya Bu Siti','Anyaman & Mainan Lokal',0.3,4.9,1240,1,0,'Diskon Rp 15.000',"
                + "'Galeri kriya keluarga yang memproduksi anyaman mendong, rotan, dan mainan kayu secara handmade khas Tasikmalaya.',"
                + "'Jl. Cihideung No. 24, Tasikmalaya',-7.3258,108.2194,1,'08:00 - 20:00',10420)");
        db.execSQL("INSERT OR IGNORE INTO stores (id,name,category,distance_km,rating,followers,is_trending,is_followed,active_voucher,description,address,latitude,longitude,is_open,open_hours,total_visitors) VALUES "
                + "('st-2','Galeri Kriya Pak Ade','Hiasan Ukir & Kerajinan',0.6,4.8,890,1,0,'Potongan Rp 10.000',"
                + "'Sanggar ukir kayu, payung geulis lukis tangan, dan kelom geulis artistik langsung dari perajin senior.',"
                + "'Jl. K.H. Zaenal Mustofa No. 88, Tasikmalaya',-7.3315,108.2238,1,'09:00 - 19:00',7850)");

        // Indexed Products (powers Search, Store, Detail, Cart, Checkout)
        db.execSQL("INSERT OR IGNORE INTO products (id,sku,store_id,store_name,name,category,description,price,image_url,rating,sold_count,customizable,stock,is_active,original_price,weight_gram,created_at,updated_at) VALUES "
                + "('idx-1','WRK-MJ-01','st-1','Galeri Kriya Bu Siti','Meja Rotan Anyam Bulat','Meja & Anyaman','Meja ruang tamu anyaman rotan alami buatan tangan perajin Tasikmalaya.',245000,'img_tas_mendong.png',4.9,86,1,12,1,285000,3200," + now + "," + now + ")");
        db.execSQL("INSERT OR IGNORE INTO products (id,sku,store_id,store_name,name,category,description,price,image_url,rating,sold_count,customizable,stock,is_active,original_price,weight_gram,created_at,updated_at) VALUES "
                + "('idx-2','WRK-MJ-02','st-2','Galeri Kriya Pak Ade','Meja Kopi Kayu Jati Minimalis','Meja & Kayu','Meja kopi kayu jati solid dengan finishing natural ramah lingkungan.',320000,'img_gasing_kayu.png',4.8,54,1,8,1,365000,4500," + now + "," + now + ")");
        db.execSQL("INSERT OR IGNORE INTO products (id,sku,store_id,store_name,name,category,description,price,image_url,rating,sold_count,customizable,stock,is_active,original_price,weight_gram,created_at,updated_at) VALUES "
                + "('idx-3','WRK-MND-01','st-1','Galeri Kriya Bu Siti','Tas Anyaman Mendong Tradisional','Anyaman','Tas tangan estetik dari serat mendong alam khas Tasikmalaya.',125000,'img_tas_mendong.png',4.9,210,1,25,1,145000,450," + now + "," + now + ")");
        db.execSQL("INSERT OR IGNORE INTO products (id,sku,store_id,store_name,name,category,description,price,image_url,rating,sold_count,customizable,stock,is_active,original_price,weight_gram,created_at,updated_at) VALUES "
                + "('idx-4','WRK-PYG-02','st-2','Galeri Kriya Pak Ade','Payung Geulis Mini Lukis Klasik','Hiasan','Payung hias tradisional lukisan tangan khas Sunda.',175000,'img_payung_geulis.png',4.8,142,1,4,1,199000,600," + now + "," + now + ")");
        db.execSQL("INSERT OR IGNORE INTO products (id,sku,store_id,store_name,name,category,description,price,image_url,rating,sold_count,customizable,stock,is_active,original_price,weight_gram,created_at,updated_at) VALUES "
                + "('idx-5','WRK-KLM-03','st-2','Galeri Kriya Pak Ade','Kelom Geulis Ukir Kayu Mahoni','Galeri','Sandal kayu tradisional ukir bunga artistik.',145000,'img_kelom_geulis.png',4.7,98,0,15,1,165000,700," + now + "," + now + ")");
        db.execSQL("INSERT OR IGNORE INTO products (id,sku,store_id,store_name,name,category,description,price,image_url,rating,sold_count,customizable,stock,is_active,original_price,weight_gram,created_at,updated_at) VALUES "
                + "('idx-6','WRK-GSG-04','st-1','Galeri Kriya Bu Siti','Gasing Kayu Tradisional Nusantara','Mainan','Mainan edukatif ketangkasan gasing kayu putar tradisional.',45000,'img_gasing_kayu.png',4.9,315,0,40,1,55000,250," + now + "," + now + ")");

        // Default Store Vouchers (real seller-owned catalog)
        db.execSQL("INSERT OR IGNORE INTO store_vouchers (id,store_id,code,title,discount_amount,min_spend,quota,used_count,expiry_at,category,is_active,created_at) VALUES "
                + "('v-1','st-1','BUSITI15','Diskon Rp 15.000 Ambil di Toko',15000,50000,100,85," + endOf2026 + ",'Terdekat',1," + now + ")");
        db.execSQL("INSERT OR IGNORE INTO store_vouchers (id,store_id,code,title,discount_amount,min_spend,quota,used_count,expiry_at,category,is_active,created_at) VALUES "
                + "('v-2','all','ONGKIR15','Gratis Ongkir Kurir Instan',15000,35000,100,65," + endOf2026 + ",'Gratis Ongkir',1," + now + ")");
        db.execSQL("INSERT OR IGNORE INTO store_vouchers (id,store_id,code,title,discount_amount,min_spend,quota,used_count,expiry_at,category,is_active,created_at) VALUES "
                + "('v-3','all','VIDEO10','Cashback Rp 10.000 Belanja Video',10000,50000,50,45," + endOf2026 + ",'Eksklusif Video',1," + now + ")");
        db.execSQL("INSERT OR IGNORE INTO store_vouchers (id,store_id,code,title,discount_amount,min_spend,quota,used_count,expiry_at,category,is_active,created_at) VALUES "
                + "('v-4','st-2','PAKADE10','Potongan Rp 10.000 Anyaman & Ukir',10000,80000,60,30," + endOf2026 + ",'Voucher Toko',1," + now + ")");

        // Default primary address
        db.execSQL("INSERT OR IGNORE INTO user_addresses (id,label,recipient_name,phone,full_address,latitude,longitude,is_primary) VALUES "
                + "('addr-1','Rumah','Sobat Kriya','0812-3456-7890','Jl. Kebudayaan Nusantara No. 8, Tasikmalaya',-7.3274,108.2207,1)");

        // Initial chat threads (Store & System)
        db.execSQL("INSERT OR IGNORE INTO chat_threads (thread_id,store_id,store_name,last_message,last_time,unread_count,is_online) VALUES "
                + "('th-sys','sys','Asisten Sistem WarungKa','Selamat datang! Ada kendala pesanan atau QRIS?'," + now + ",1,1)");
        db.execSQL("INSERT OR IGNORE INTO chat_threads (thread_id,store_id,store_name,last_message,last_time,unread_count,is_online) VALUES "
                + "('th-st-1','st-1','Galeri Kriya Bu Siti','Halo kak, anyaman mendong ready stok ya!'," + (now - 3600000) + ",1,1)");
        db.execSQL("INSERT OR IGNORE INTO chat_messages (msg_id,thread_id,is_from_buyer,msg_type,content,attached_product_id,attached_product_name,attached_product_price,timestamp) VALUES "
                + "('m-init-1','th-sys',0,'TEXT','Selamat datang di WarungKa! Ada yang bisa sistem bantu terkait pesanan atau pembayaran?',NULL,NULL,0," + now + ")");
        db.execSQL("INSERT OR IGNORE INTO chat_messages (msg_id,thread_id,is_from_buyer,msg_type,content,attached_product_id,attached_product_name,attached_product_price,timestamp) VALUES "
                + "('m-init-2','th-st-1',0,'TEXT','Halo kak! Silakan tanya stok atau kustomisasi ukuran anyaman kami.',NULL,NULL,0," + (now - 3600000) + ")");

        // Initialize zero-balance wallet accounts (NO dummy money / no fake "Bonus Saldo Kurator")
        db.execSQL("INSERT OR IGNORE INTO wallet_accounts (shop_id,available_idr,pending_idr,updated_at) VALUES ('st-1',0,0," + now + ")");
        db.execSQL("INSERT OR IGNORE INTO wallet_accounts (shop_id,available_idr,pending_idr,updated_at) VALUES ('st-2',0,0," + now + ")");
    }

    @Override
    public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // v2 additions
        createPublishedReelsTable(db);
        addColumnIfMissing(db, "products", "rating", "REAL DEFAULT 5.0");
        addColumnIfMissing(db, "products", "sold_count", "INTEGER DEFAULT 0");

        // v3 additions: full store/product/order/voucher/review/sync/device schema
        createV3Tables(db);

        addColumnIfMissing(db, "stores", "description", "TEXT DEFAULT ''");
        addColumnIfMissing(db, "stores", "address", "TEXT DEFAULT 'Jl. Cihideung, Tasikmalaya'");
        addColumnIfMissing(db, "stores", "latitude", "REAL DEFAULT -7.3274");
        addColumnIfMissing(db, "stores", "longitude", "REAL DEFAULT 108.2207");
        addColumnIfMissing(db, "stores", "is_open", "INTEGER DEFAULT 1");
        addColumnIfMissing(db, "stores", "open_hours", "TEXT DEFAULT '08:00 - 20:00'");
        addColumnIfMissing(db, "stores", "avatar_uri", "TEXT DEFAULT ''");
        addColumnIfMissing(db, "stores", "banner_uri", "TEXT DEFAULT ''");
        addColumnIfMissing(db, "stores", "total_visitors", "INTEGER DEFAULT 0");

        addColumnIfMissing(db, "products", "stock", "INTEGER DEFAULT 10");
        addColumnIfMissing(db, "products", "is_active", "INTEGER DEFAULT 1");
        addColumnIfMissing(db, "products", "original_price", "REAL DEFAULT 0");
        addColumnIfMissing(db, "products", "weight_gram", "INTEGER DEFAULT 500");
        addColumnIfMissing(db, "products", "created_at", "INTEGER DEFAULT 0");
        addColumnIfMissing(db, "products", "updated_at", "INTEGER DEFAULT 0");

        addColumnIfMissing(db, "orders", "store_id", "TEXT");
        addColumnIfMissing(db, "orders", "buyer_note", "TEXT DEFAULT ''");
        addColumnIfMissing(db, "orders", "tracking_number", "TEXT DEFAULT ''");
        addColumnIfMissing(db, "orders", "pickup_code", "TEXT DEFAULT ''");
        addColumnIfMissing(db, "orders", "cancel_reason", "TEXT DEFAULT ''");
        addColumnIfMissing(db, "orders", "return_reason", "TEXT DEFAULT ''");
        addColumnIfMissing(db, "orders", "updated_at", "INTEGER DEFAULT 0");

        addColumnIfMissing(db, "claimed_vouchers", "store_id", "TEXT");
        addColumnIfMissing(db, "claimed_vouchers", "code", "TEXT DEFAULT ''");
        addColumnIfMissing(db, "claimed_vouchers", "is_used", "INTEGER DEFAULT 0");
        addColumnIfMissing(db, "claimed_vouchers", "expires_at", "INTEGER DEFAULT 0");

        // v4 additions: hybrid consignment, fulfillment, handover proof, native seller_videos, wallet escrow, shop_members
        createV4Tables(db);
        addColumnIfMissing(db, "stores", "delivery_radius_km", "REAL DEFAULT 5.0");
        addColumnIfMissing(db, "products", "low_stock_threshold", "INTEGER DEFAULT 5");
        addColumnIfMissing(db, "products", "is_consignment", "INTEGER DEFAULT 0");
        addColumnIfMissing(db, "products", "consignment_fee_pct", "REAL DEFAULT 0.0");
        addColumnIfMissing(db, "orders", "fulfillment_type", "TEXT DEFAULT 'DELIVERY'");
        addColumnIfMissing(db, "orders", "handover_proof_uri", "TEXT DEFAULT ''");

        // Remove legacy dummy bonus rows on upgraded installs
        db.delete("wallet_transactions", "id = ? AND title = ?", new String[]{"w-1", "Bonus Saldo Kurator"});
        db.delete("coin_history", "id = ? AND title = ?", new String[]{"c-1", "Bonus Koin Member Baru"});

        // Backfill missing store_vouchers / order metadata / zero-balance wallet_accounts idempotently
        seedInitialEcosystem(db);
    }
}
