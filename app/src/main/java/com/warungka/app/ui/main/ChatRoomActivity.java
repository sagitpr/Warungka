package com.warungka.app.ui.main;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.warungka.app.R;
import com.warungka.app.data.network.WarungKaWebSocketManager;
import com.warungka.app.databinding.ActivityChatRoomBinding;
import com.warungka.app.databinding.ItemChatMessageBinding;
import com.warungka.app.domain.InputValidator;
import com.warungka.app.model.ChatMessage;
import com.warungka.app.model.ChatThread;
import com.warungka.app.model.Store;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.utils.CurrencyFormatter;
import com.warungka.app.utils.ImagePathUtils;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.SessionManager;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ChatRoomActivity extends AppCompatActivity {

    public static final String EXTRA_THREAD_ROLE = "thread_role";
    public static final String ROLE_BUYER = "BUYER";
    public static final String ROLE_SELLER = "SELLER";
    public static final String EXTRA_THREAD_ID = "extra_thread_id";
    public static final String EXTRA_STORE_ID = "extra_store_id";
    public static final String EXTRA_STORE_NAME = "extra_store_name";
    public static final String EXTRA_BUYER_NAME = "extra_buyer_name";
    public static final String EXTRA_BUYER_AVATAR = "extra_buyer_avatar";
    public static final String EXTRA_ORDER_ID = "order_id";
    public static final String EXTRA_FULFILLMENT_TYPE = "extra_fulfillment_type";
    public static final String EXTRA_CONTEXT_TYPE = "extra_context_type";
    public static final String EXTRA_CONTEXT_THUMB = "extra_context_thumb";
    public static final String EXTRA_PRODUCT_ID = "extra_product_id";
    public static final String EXTRA_PRODUCT_NAME = "extra_product_name";
    public static final String EXTRA_PRODUCT_PRICE = "extra_product_price";

    private static final String SELLER_REPLY_STOCK_READY = "Stok ready kak, silakan dipesan";
    private static final String SELLER_REPLY_READY_PICKUP = "Pesanan siap diambil di toko";
    private static final String SELLER_REPLY_PACKING = "Mohon ditunggu, sedang dikemas";
    private static final String SELLER_REPLY_DELIVERY_PACKING = "Sedang dikemas, segera dikirim kurir";
    private static final String SELLER_REPLY_DELIVERY_SENT = "Pesanan sudah diserahkan ke kurir lokal";

    private ActivityChatRoomBinding binding;
    private WarungKaRepository repository;
    private WarungKaWebSocketManager webSocketManager;
    private com.warungka.app.data.network.SupabaseRealtimeClient realtimeClient;
    private SessionManager sessionManager;
    private String storeAvatarUrl = "";
    private String buyerAvatarUrl = "";
    private MessageAdapter adapter;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private String threadRole = ROLE_BUYER;
    private String threadId;
    private String storeId;
    private String storeName;
    private String buyerName;
    private String orderIdContext;
    private String fulfillmentType;
    private String contextType;
    private String contextThumb;
    private String contextProdId;
    private String contextProdName;
    private double contextProdPrice;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityChatRoomBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repository = WarungKaRepository.getInstance(this);
        sessionManager = new SessionManager(this);
        realtimeClient = new com.warungka.app.data.network.SupabaseRealtimeClient();

        String roleArg = getIntent().getStringExtra(EXTRA_THREAD_ROLE);
        threadRole = ROLE_SELLER.equalsIgnoreCase(roleArg) ? ROLE_SELLER : ROLE_BUYER;
        orderIdContext = getIntent().getStringExtra(EXTRA_ORDER_ID);
        fulfillmentType = getIntent().getStringExtra(EXTRA_FULFILLMENT_TYPE);
        contextType = getIntent().getStringExtra(EXTRA_CONTEXT_TYPE);
        contextThumb = getIntent().getStringExtra(EXTRA_CONTEXT_THUMB);
        buyerName = getIntent().getStringExtra(EXTRA_BUYER_NAME);
        buyerAvatarUrl = getIntent().getStringExtra(EXTRA_BUYER_AVATAR);
        if (buyerAvatarUrl == null) buyerAvatarUrl = "";
        contextProdId = getIntent().getStringExtra(EXTRA_PRODUCT_ID);
        contextProdName = getIntent().getStringExtra(EXTRA_PRODUCT_NAME);
        contextProdPrice = getIntent().getDoubleExtra(EXTRA_PRODUCT_PRICE, 0);

        storeId = getIntent().getStringExtra(EXTRA_STORE_ID);
        storeName = getIntent().getStringExtra(EXTRA_STORE_NAME);
        if (storeId == null) storeId = "st-1";
        if (storeName == null) storeName = "Galeri Kriya Bu Siti";

        threadId = getIntent().getStringExtra(EXTRA_THREAD_ID);
        if (threadId == null) {
            ChatThread thread = repository.openOrCreateThreadForStore(storeId, storeName);
            threadId = thread.getThreadId();
        }

        boolean hasExplicitOrder = !TextUtils.isEmpty(orderIdContext);
        boolean hasExplicitProduct = !TextUtils.isEmpty(contextProdName)
                && ("PRODUCT".equalsIgnoreCase(contextType) || TextUtils.isEmpty(contextType));

        // Hydrate missing context metadata from local chat_thread_meta
        hydrateThreadContext();

        // Persist explicit context passed by caller (Product Detail / Order screen)
        if (hasExplicitOrder) {
            repository.setChatThreadContext(threadId,
                    !TextUtils.isEmpty(buyerName) ? buyerName : new SessionManager(this).getUserName(),
                    "ORDER", orderIdContext, "", orderIdContext,
                    fulfillmentType != null ? fulfillmentType : "");
            contextType = "ORDER";
        } else if (hasExplicitProduct) {
            String explicitProd = getIntent().getStringExtra(EXTRA_PRODUCT_NAME);
            String explicitThumb = getIntent().getStringExtra(EXTRA_CONTEXT_THUMB);
            orderIdContext = "";
            fulfillmentType = "";
            contextProdName = explicitProd;
            contextThumb = explicitThumb != null ? explicitThumb : "";
            contextType = "PRODUCT";
            repository.setChatThreadContext(threadId,
                    !TextUtils.isEmpty(buyerName) ? buyerName : new SessionManager(this).getUserName(),
                    "PRODUCT", contextProdName, contextThumb, "", "");
        }

        boolean isSeller = ROLE_SELLER.equals(threadRole);
        // Only clear unread_count on open in BUYER mode; in SELLER mode it clears once the seller sends a reply
        // so the "Belum Dibalas" filter (last_sender_role = 'BUYER' AND unread_count > 0) stays accurate.
        if (!isSeller) {
            repository.markThreadRead(threadId);
        }
        Store store = repository.getStoreById(storeId);
        if (isSeller) {
            String displayBuyer = !TextUtils.isEmpty(buyerName) ? buyerName : "Sobat Kriya";
            binding.tvChatStoreName.setText(displayBuyer);
            bindBuyerHeaderAvatar(buyerAvatarUrl, displayBuyer);
            if (TextUtils.isEmpty(buyerAvatarUrl) && !TextUtils.isEmpty(storeId)) {
                com.warungka.app.data.network.SupabaseDataClient.fetchBuyerProfileAvatarsForShop(
                        sessionManager.getSupabaseAccessToken(), storeId, map -> {
                            if (isFinishing() || isDestroyed() || binding == null || map == null) return;
                            String found = map.get("name:" + displayBuyer.trim().toLowerCase(Locale.ROOT));
                            if (!TextUtils.isEmpty(found)) {
                                buyerAvatarUrl = found;
                                bindBuyerHeaderAvatar(buyerAvatarUrl, displayBuyer);
                                if (adapter != null) adapter.setBuyerAvatar(buyerAvatarUrl);
                            }
                        });
            }
            String fulfLabel = formatFulfillment(fulfillmentType);
            binding.tvChatOnlineStatus.setText(fulfLabel.isEmpty()
                    ? "Pembeli • Menunggu balasan"
                    : "Pembeli • Pesanan " + fulfLabel);
            binding.btnVisitStoreFromChat.setVisibility(View.GONE);
            binding.etChatMessage.setHint("Tulis balasan ke pembeli...");
            binding.btnQuickOffer.setText(SELLER_REPLY_STOCK_READY);
            boolean isDeliveryOrder = "DELIVERY".equalsIgnoreCase(fulfillmentType);
            binding.btnQuickPhoto.setText(isDeliveryOrder ? SELLER_REPLY_DELIVERY_PACKING : SELLER_REPLY_READY_PICKUP);
            binding.btnQuickPickup.setText(isDeliveryOrder ? SELLER_REPLY_DELIVERY_SENT : SELLER_REPLY_PACKING);
            binding.layoutQuickActions.setVisibility(View.VISIBLE);
        } else {
            binding.tvChatStoreName.setText(storeName);
            binding.tvChatHeaderInitial.setVisibility(View.GONE);
            binding.imgChatHeaderIcon.setVisibility(View.VISIBLE);
            storeAvatarUrl = store != null
                    ? com.warungka.app.utils.StorageUrlHelper.resolveShopAsset(store.getAvatarUri())
                    : "";
            bindStoreHeaderAvatar(storeAvatarUrl);
            if (TextUtils.isEmpty(storeAvatarUrl) && !TextUtils.isEmpty(storeId) && !"sys".equals(storeId)) {
                com.warungka.app.data.network.SupabaseDataClient.fetchShopById(
                        sessionManager.getSupabaseAccessToken(), storeId, repository,
                        new com.warungka.app.data.network.SupabaseDataClient.CreateShopCallback() {
                            @Override
                            public void onSuccess(Store updated) {
                                if (isFinishing() || isDestroyed() || updated == null) return;
                                storeAvatarUrl = com.warungka.app.utils.StorageUrlHelper.resolveShopAsset(updated.getAvatarUri());
                                bindStoreHeaderAvatar(storeAvatarUrl);
                                if (adapter != null) {
                                    adapter.setStoreAvatar(storeAvatarUrl);
                                }
                            }

                            @Override
                            public void onError(String message) {
                            }
                        });
            }
            String openLabel = (store != null && !store.isOpen())
                    ? "Toko Tutup • Menunggu konfirmasi"
                    : "Toko Buka • Menunggu balasan toko";
            binding.tvChatOnlineStatus.setText(openLabel);
            binding.btnVisitStoreFromChat.setVisibility(View.VISIBLE);
        }

        bindTopContextBar(isSeller);

        if (!TextUtils.isEmpty(orderIdContext)) {
            View.OnClickListener openOrderAction = v -> {
                if (isSeller) {
                    Intent sellerOrders = new Intent(this, ShopSellerDashboardActivity.class);
                    sellerOrders.putExtra(SellerModeActivity.EXTRA_OPEN_TAB, 1);
                    startActivity(sellerOrders);
                } else {
                    startActivity(new Intent(this, OrderListActivity.class));
                }
            };
            binding.btnViewOrderFromChat.setVisibility(View.VISIBLE);
            binding.btnViewOrderFromChat.setOnClickListener(openOrderAction);
            binding.layoutChatContextBar.setOnClickListener(openOrderAction);
        } else if (!isSeller) {
            binding.btnViewOrderFromChat.setVisibility(View.VISIBLE);
            binding.btnViewOrderFromChat.setOnClickListener(v ->
                    startActivity(new Intent(this, OrderListActivity.class)));
        }

        setupRecyclerView();
        setupContextCard(isSeller);
        setupWebSocket();
        setupInteractions();
        refreshMessages();
        syncMessagesFromSupabase();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (realtimeClient != null && sessionManager != null) {
            realtimeClient.setListener(new com.warungka.app.data.network.SupabaseRealtimeClient.RealtimeListener() {
                @Override
                public void onTableChange(String table, String rawJsonPayload) {
                    if ("chat_messages".equals(table) && !isFinishing() && binding != null) {
                        syncMessagesFromSupabase();
                    }
                }

                @Override
                public void onConnectionStateChanged(boolean connected) {
                    if (connected) {
                        realtimeClient.subscribeTable("chat_messages");
                    }
                }
            });
            realtimeClient.connect(
                    com.warungka.app.BuildConfig.SUPABASE_URL,
                    com.warungka.app.BuildConfig.SUPABASE_ANON_KEY,
                    sessionManager.getSupabaseAccessToken()
            );
        }
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (realtimeClient != null) realtimeClient.disconnect();
    }

    private void syncMessagesFromSupabase() {
        if (sessionManager == null || repository == null) return;
        String jwt = sessionManager.getSupabaseAccessToken();
        String uid = sessionManager.getSupabaseUserId();
        boolean isSeller = ROLE_SELLER.equals(threadRole);
        com.warungka.app.data.network.SupabaseDataClient.fetchChatMessagesForShop(
                jwt, uid, storeId, isSeller, threadId, repository, (ok, msg) -> {
                    if (!isFinishing() && !isDestroyed() && binding != null && ok) {
                        refreshMessages();
                    }
                });
    }

    private void bindBuyerHeaderAvatar(String avatarUrl, String displayBuyer) {
        if (binding == null) return;
        binding.imgChatHeaderIcon.clearColorFilter();
        androidx.core.widget.ImageViewCompat.setImageTintList(binding.imgChatHeaderIcon, null);
        if (!TextUtils.isEmpty(avatarUrl)) {
            binding.tvChatHeaderInitial.setVisibility(View.GONE);
            binding.imgChatHeaderIcon.setVisibility(View.VISIBLE);
            binding.imgChatHeaderIcon.setPadding(0, 0, 0, 0);
            Glide.with(this)
                    .load(avatarUrl)
                    .circleCrop()
                    .error(R.drawable.ic_profile)
                    .into(binding.imgChatHeaderIcon);
        } else {
            binding.imgChatHeaderIcon.setVisibility(View.GONE);
            binding.tvChatHeaderInitial.setVisibility(View.VISIBLE);
            binding.tvChatHeaderInitial.setText(extractInitial(displayBuyer));
        }
    }

    private void bindStoreHeaderAvatar(String avatarUrl) {
        if (binding == null) return;
        binding.imgChatHeaderIcon.clearColorFilter();
        androidx.core.widget.ImageViewCompat.setImageTintList(binding.imgChatHeaderIcon, null);
        if (!TextUtils.isEmpty(avatarUrl)) {
            binding.imgChatHeaderIcon.setPadding(0, 0, 0, 0);
            String busted = avatarUrl.startsWith("http")
                    ? avatarUrl + (avatarUrl.contains("?") ? "&" : "?") + "v=" + System.currentTimeMillis()
                    : avatarUrl;
            Glide.with(this)
                    .load(busted)
                    .circleCrop()
                    .error(R.drawable.ic_store)
                    .into(binding.imgChatHeaderIcon);
        } else {
            int p = dp(8);
            binding.imgChatHeaderIcon.setPadding(p, p, p, p);
            binding.imgChatHeaderIcon.setImageResource(R.drawable.ic_store);
            androidx.core.widget.ImageViewCompat.setImageTintList(
                    binding.imgChatHeaderIcon,
                    android.content.res.ColorStateList.valueOf(getColor(R.color.emerald_primary)));
        }
    }

    private void hydrateThreadContext() {
        for (ChatThread t : repository.getChatThreads()) {
            if (threadId != null && threadId.equals(t.getThreadId())) {
                if (TextUtils.isEmpty(buyerName)) buyerName = t.getBuyerName();
                if (TextUtils.isEmpty(contextType)) contextType = t.getContextType();
                if (TextUtils.isEmpty(contextThumb)) contextThumb = t.getContextThumbnail();
                if (TextUtils.isEmpty(orderIdContext)) orderIdContext = t.getOrderId();
                if (TextUtils.isEmpty(fulfillmentType)) fulfillmentType = t.getFulfillmentType();
                if (TextUtils.isEmpty(contextProdName) && "PRODUCT".equalsIgnoreCase(t.getContextType())) {
                    contextProdName = t.getContextLabel();
                }
                break;
            }
        }
        if (TextUtils.isEmpty(buyerName)) {
            buyerName = new SessionManager(this).getUserName();
        }
    }

    private void bindTopContextBar(boolean isSeller) {
        if ("ORDER".equalsIgnoreCase(contextType) || !TextUtils.isEmpty(orderIdContext)) {
            binding.layoutChatContextBar.setVisibility(View.VISIBLE);
            binding.imgChatContextThumb.setVisibility(View.GONE);
            String cleanOrd = orderIdContext != null ? orderIdContext.replace("#", "") : "";
            String fulfLabel = formatFulfillment(fulfillmentType);
            binding.tvChatOrderContextBadge.setText("Pesanan #" + cleanOrd
                    + (fulfLabel.isEmpty() ? "" : " • " + fulfLabel));
            binding.tvChatContextSub.setVisibility(View.VISIBLE);
            binding.tvChatContextSub.setText(isSeller
                    ? "Konteks Pesanan Pembeli • Ketuk Lihat Pesanan untuk memproses"
                    : "Konteks Pesanan Aktif");
        } else if ("PRODUCT".equalsIgnoreCase(contextType) || !TextUtils.isEmpty(contextProdName)) {
            binding.layoutChatContextBar.setVisibility(View.VISIBLE);
            binding.tvChatOrderContextBadge.setText(contextProdName != null ? contextProdName : "Produk Kriya");
            binding.tvChatContextSub.setVisibility(View.VISIBLE);
            binding.tvChatContextSub.setText(isSeller ? "Tanya Produk dari Pembeli" : "Tanya Produk");
            if (!TextUtils.isEmpty(contextThumb)) {
                binding.imgChatContextThumb.setVisibility(View.VISIBLE);
                Glide.with(this)
                        .load(ImagePathUtils.resolve(contextThumb))
                        .transform(new RoundedCorners(dp(6)))
                        .error(R.drawable.ic_logo_warungka)
                        .into(binding.imgChatContextThumb);
            } else {
                binding.imgChatContextThumb.setVisibility(View.GONE);
            }
        } else {
            binding.layoutChatContextBar.setVisibility(View.GONE);
        }
    }

    private static String formatFulfillment(String raw) {
        if (TextUtils.isEmpty(raw)) return "";
        if ("PICKUP".equalsIgnoreCase(raw)) return "Pickup";
        if ("DELIVERY".equalsIgnoreCase(raw)) return "Delivery";
        return raw;
    }

    private static String extractInitial(String name) {
        if (TextUtils.isEmpty(name)) return "P";
        String trimmed = name.trim();
        return trimmed.isEmpty() ? "P" : trimmed.substring(0, 1).toUpperCase(Locale.ROOT);
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    private void setupRecyclerView() {
        String activeBuyerAvatar = ROLE_SELLER.equals(threadRole)
                ? buyerAvatarUrl
                : new SessionManager(this).getAvatarUri();
        adapter = new MessageAdapter(activeBuyerAvatar, storeAvatarUrl, ROLE_SELLER.equals(threadRole));
        LinearLayoutManager lm = new LinearLayoutManager(this);
        lm.setStackFromEnd(true);
        binding.rvChatMessages.setLayoutManager(lm);
        binding.rvChatMessages.setAdapter(adapter);
    }

    private void setupContextCard(boolean isSeller) {
        if (!isSeller && !TextUtils.isEmpty(contextProdName) && contextProdPrice > 0) {
            binding.cardStickyContext.setVisibility(View.VISIBLE);
            binding.tvContextTitle.setText(contextProdName);
            binding.tvContextPrice.setText(CurrencyFormatter.formatRupiah(contextProdPrice));
            binding.btnSendContextCard.setOnClickListener(v -> {
                sendMessageAndReply(ChatMessage.TYPE_PRODUCT,
                        "Halo kak, apakah produk \"" + contextProdName + "\" ini masih tersedia?",
                        contextProdId, contextProdName, contextProdPrice);
                binding.cardStickyContext.setVisibility(View.GONE);
            });
        } else {
            binding.cardStickyContext.setVisibility(View.GONE);
        }
    }

    private void setupWebSocket() {
        webSocketManager = new WarungKaWebSocketManager();
        webSocketManager.setListener(new WarungKaWebSocketManager.MessageListener() {
            @Override
            public void onMessageReceived(String payload) {
                // Disabled local mock echo/auto-reply; real messages sync via Supabase Realtime
            }

            @Override
            public void onConnectionStateChanged(boolean connected) {
            }
        });
        webSocketManager.connect();
    }

    private void setupInteractions() {
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackChatRoom);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnSendChat);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnVisitStoreFromChat);

        binding.btnBackChatRoom.setOnClickListener(v -> finish());

        binding.btnVisitStoreFromChat.setOnClickListener(v -> {
            if ("sys".equals(storeId)) {
                Toast.makeText(this, "Asisten Sistem WarungKa", Toast.LENGTH_SHORT).show();
                return;
            }
            Intent intent = new Intent(this, ShopBuyerActivity.class);
            intent.putExtra(ShopBuyerActivity.EXTRA_STORE_ID, storeId);
            startActivity(intent);
        });

        binding.btnToggleQuickActions.setOnClickListener(v -> {
            boolean show = binding.layoutQuickActions.getVisibility() != View.VISIBLE;
            binding.layoutQuickActions.setVisibility(show ? View.VISIBLE : View.GONE);
        });

        boolean isSeller = ROLE_SELLER.equals(threadRole);
        binding.btnQuickOffer.setOnClickListener(v -> {
            if (isSeller) {
                sendMessageAndReply(ChatMessage.TYPE_TEXT, SELLER_REPLY_STOCK_READY, null, null, 0);
            } else {
                showOfferDialog();
            }
        });
        binding.btnQuickPhoto.setOnClickListener(v -> {
            if (isSeller) {
                boolean isDeliveryOrder = "DELIVERY".equalsIgnoreCase(fulfillmentType);
                sendMessageAndReply(ChatMessage.TYPE_TEXT,
                        isDeliveryOrder ? SELLER_REPLY_DELIVERY_PACKING : SELLER_REPLY_READY_PICKUP,
                        null, null, 0);
            } else {
                sendMessageAndReply(ChatMessage.TYPE_TEXT, "[Foto Referensi Motif Anyaman]", null, null, 0);
                binding.layoutQuickActions.setVisibility(View.GONE);
            }
        });
        binding.btnQuickPickup.setOnClickListener(v -> {
            if (isSeller) {
                boolean isDeliveryOrder = "DELIVERY".equalsIgnoreCase(fulfillmentType);
                sendMessageAndReply(ChatMessage.TYPE_TEXT,
                        isDeliveryOrder ? SELLER_REPLY_DELIVERY_SENT : SELLER_REPLY_PACKING,
                        null, null, 0);
            } else {
                sendMessageAndReply(ChatMessage.TYPE_LOCATION, "Saya ingin ambil langsung di " + storeName, null, null, 0);
                binding.layoutQuickActions.setVisibility(View.GONE);
            }
        });

        binding.btnSendChat.setOnClickListener(v -> {
            String text = binding.etChatMessage.getText() != null
                    ? binding.etChatMessage.getText().toString().trim() : "";
            if (TextUtils.isEmpty(text)) return;
            binding.etChatMessage.setText("");
            sendMessageAndReply(ChatMessage.TYPE_TEXT, text, null, null, 0);
        });
    }

    private void showOfferDialog() {
        EditText input = new EditText(this);
        input.setInputType(InputType.TYPE_CLASS_NUMBER);
        input.setHint("Masukkan harga penawaran (Rp)");

        new AlertDialog.Builder(this)
                .setTitle("Tawar Harga")
                .setMessage("Ajukan penawaran harga ke " + storeName)
                .setView(input)
                .setPositiveButton("Kirim Tawaran", (d, w) -> {
                    String val = input.getText().toString().trim();
                    double offer = InputValidator.parseDoubleSafe(val, -1);
                    if (!InputValidator.isValidPrice(offer)) {
                        Toast.makeText(this, "Nominal penawaran tidak valid", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    sendMessageAndReply(ChatMessage.TYPE_OFFER,
                            "Penawaran Harga: " + CurrencyFormatter.formatRupiah(offer),
                            contextProdId, contextProdName != null ? contextProdName : "Produk Kriya", offer);
                    binding.layoutQuickActions.setVisibility(View.GONE);
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void sendMessageAndReply(String type, String text, String prodId, String prodName, double price) {
        boolean fromBuyer = !ROLE_SELLER.equals(threadRole);
        repository.sendChatMessage(threadId, fromBuyer, type, text, prodId, prodName, price);
        refreshMessages();

        String jwt = sessionManager != null ? sessionManager.getSupabaseAccessToken() : "";
        String uid = sessionManager != null ? sessionManager.getSupabaseUserId() : "";
        String senderRole = fromBuyer ? "buyer" : "seller";
        com.warungka.app.data.network.SupabaseDataClient.sendChatMessageToSupabase(
                jwt, uid, storeId, senderRole, type, text, (ok, msg) -> {
                    if (isFinishing() || isDestroyed() || binding == null) return;
                    if (!ok && fromBuyer) {
                        binding.tvChatOnlineStatus.setText("Tersimpan lokal • Menunggu koneksi");
                    } else if (ok && fromBuyer) {
                        binding.tvChatOnlineStatus.setText("Pesan terkirim • Menunggu konfirmasi toko");
                    }
                });
    }

    private void refreshMessages() {
        List<ChatMessage> list = repository.getMessagesForThread(threadId);
        adapter.setItems(list);
        if (!list.isEmpty()) {
            binding.rvChatMessages.scrollToPosition(list.size() - 1);
            boolean hasSellerReply = false;
            for (ChatMessage m : list) {
                if (!m.isFromBuyer()) {
                    hasSellerReply = true;
                    break;
                }
            }
            if (ROLE_SELLER.equals(threadRole)) {
                String fulfLabel = formatFulfillment(fulfillmentType);
                String ctxSuffix = fulfLabel.isEmpty() ? "" : (" • Pesanan " + fulfLabel);
                binding.tvChatOnlineStatus.setText(hasSellerReply
                        ? ("Pembeli" + ctxSuffix + " • Percakapan aktif")
                        : ("Pembeli" + ctxSuffix + " • Menunggu balasan Anda"));
            } else {
                Store st = repository.getStoreById(storeId);
                boolean isOpen = st == null || st.isOpen();
                binding.tvChatOnlineStatus.setText(hasSellerReply
                        ? (isOpen ? "Toko Buka • Terhubung" : "Toko Tutup")
                        : (isOpen ? "Toko Buka • Menunggu balasan toko" : "Toko Tutup • Menunggu konfirmasi"));
            }
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
        if (webSocketManager != null) webSocketManager.disconnect();
        binding = null;
    }

    private static class MessageAdapter extends RecyclerView.Adapter<MessageAdapter.MsgVH> {
        private final List<ChatMessage> items = new ArrayList<>();
        private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm", Locale.getDefault());
        private String buyerAvatar;
        private String storeAvatar;
        private final boolean isSellerView;

        MessageAdapter(String buyerAvatar, String storeAvatar, boolean isSellerView) {
            this.buyerAvatar = buyerAvatar;
            this.storeAvatar = storeAvatar;
            this.isSellerView = isSellerView;
        }

        void setBuyerAvatar(String buyerAvatar) {
            this.buyerAvatar = buyerAvatar != null ? buyerAvatar : "";
            notifyDataSetChanged();
        }

        void setStoreAvatar(String storeAvatar) {
            this.storeAvatar = storeAvatar != null ? storeAvatar : "";
            notifyDataSetChanged();
        }

        void setItems(List<ChatMessage> list) {
            items.clear();
            if (list != null) items.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public MsgVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new MsgVH(ItemChatMessageBinding.inflate(
                    LayoutInflater.from(parent.getContext()), parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull MsgVH holder, int position) {
            holder.bind(items.get(position));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class MsgVH extends RecyclerView.ViewHolder {
            private final ItemChatMessageBinding b;

            MsgVH(ItemChatMessageBinding b) {
                super(b.getRoot());
                this.b = b;
            }

            void bind(ChatMessage msg) {
                String time = timeFmt.format(new Date(msg.getTimestamp()));
                boolean isMine = isSellerView ? !msg.isFromBuyer() : msg.isFromBuyer();
                if (isMine) {
                    b.rowIncoming.setVisibility(View.GONE);
                    b.bubbleLeft.setVisibility(View.GONE);
                    b.imgStoreAvatar.setVisibility(View.GONE);
                    b.bubbleRight.setVisibility(View.VISIBLE);
                    if (isSellerView || TextUtils.isEmpty(buyerAvatar)) {
                        b.imgBuyerAvatar.setVisibility(View.GONE);
                    } else {
                        b.imgBuyerAvatar.setVisibility(View.VISIBLE);
                        b.imgBuyerAvatar.clearColorFilter();
                        androidx.core.widget.ImageViewCompat.setImageTintList(b.imgBuyerAvatar, null);
                        com.warungka.app.utils.AvatarUtils.display(b.imgBuyerAvatar, buyerAvatar);
                    }
                    b.tvRightMessage.setText(msg.getContent());
                    b.tvRightTime.setText(isSellerView ? (time + " ✓✓") : (time + " • Terkirim"));
                    if (!TextUtils.isEmpty(msg.getAttachedProductName())) {
                        b.tvRightAttachedProduct.setVisibility(View.VISIBLE);
                        b.tvRightAttachedProduct.setText(msg.getAttachedProductName()
                                + " (" + CurrencyFormatter.formatRupiah(msg.getAttachedProductPrice()) + ")");
                    } else {
                        b.tvRightAttachedProduct.setVisibility(View.GONE);
                    }
                } else {
                    b.bubbleRight.setVisibility(View.GONE);
                    b.imgBuyerAvatar.setVisibility(View.GONE);
                    b.rowIncoming.setVisibility(View.VISIBLE);
                    b.bubbleLeft.setVisibility(View.VISIBLE);
                    if (!isSellerView) {
                        b.imgStoreAvatar.setVisibility(View.VISIBLE);
                        b.imgStoreAvatar.clearColorFilter();
                        androidx.core.widget.ImageViewCompat.setImageTintList(b.imgStoreAvatar, null);
                        if (!TextUtils.isEmpty(storeAvatar)) {
                            Glide.with(b.imgStoreAvatar.getContext())
                                    .load(storeAvatar)
                                    .circleCrop()
                                    .error(R.drawable.ic_store)
                                    .into(b.imgStoreAvatar);
                        } else {
                            b.imgStoreAvatar.setImageResource(R.drawable.ic_store);
                        }
                    } else if (!TextUtils.isEmpty(buyerAvatar)) {
                        b.imgStoreAvatar.setVisibility(View.VISIBLE);
                        b.imgStoreAvatar.clearColorFilter();
                        androidx.core.widget.ImageViewCompat.setImageTintList(b.imgStoreAvatar, null);
                        Glide.with(b.imgStoreAvatar.getContext())
                                .load(buyerAvatar)
                                .circleCrop()
                                .error(R.drawable.ic_profile)
                                .into(b.imgStoreAvatar);
                    } else {
                        b.imgStoreAvatar.setVisibility(View.GONE);
                    }
                    b.tvLeftMessage.setText(msg.getContent());
                    b.tvLeftTime.setText(time);
                    if (!TextUtils.isEmpty(msg.getAttachedProductName())) {
                        b.tvLeftAttachedProduct.setVisibility(View.VISIBLE);
                        b.tvLeftAttachedProduct.setText(msg.getAttachedProductName()
                                + " (" + CurrencyFormatter.formatRupiah(msg.getAttachedProductPrice()) + ")");
                    } else {
                        b.tvLeftAttachedProduct.setVisibility(View.GONE);
                    }
                }
            }
        }
    }
}
