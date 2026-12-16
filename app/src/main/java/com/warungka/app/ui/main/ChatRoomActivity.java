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

import com.warungka.app.data.network.WarungKaWebSocketManager;
import com.warungka.app.databinding.ActivityChatRoomBinding;
import com.warungka.app.databinding.ItemChatMessageBinding;
import com.warungka.app.model.ChatMessage;
import com.warungka.app.model.ChatThread;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.utils.CurrencyFormatter;
import com.warungka.app.utils.LiquidGlassAnimator;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ChatRoomActivity extends AppCompatActivity {

    public static final String EXTRA_THREAD_ID = "extra_thread_id";
    public static final String EXTRA_STORE_ID = "extra_store_id";
    public static final String EXTRA_STORE_NAME = "extra_store_name";
    public static final String EXTRA_PRODUCT_ID = "extra_product_id";
    public static final String EXTRA_PRODUCT_NAME = "extra_product_name";
    public static final String EXTRA_PRODUCT_PRICE = "extra_product_price";

    private ActivityChatRoomBinding binding;
    private WarungKaRepository repository;
    private WarungKaWebSocketManager webSocketManager;
    private MessageAdapter adapter;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private String threadId;
    private String storeId;
    private String storeName;
    private String contextProdId;
    private String contextProdName;
    private double contextProdPrice;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityChatRoomBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repository = WarungKaRepository.getInstance(this);

        storeId = getIntent().getStringExtra(EXTRA_STORE_ID);
        storeName = getIntent().getStringExtra(EXTRA_STORE_NAME);
        if (storeId == null) storeId = "st-1";
        if (storeName == null) storeName = "Galeri Kriya Bu Siti";

        threadId = getIntent().getStringExtra(EXTRA_THREAD_ID);
        if (threadId == null) {
            ChatThread thread = repository.openOrCreateThreadForStore(storeId, storeName);
            threadId = thread.getThreadId();
        }
        repository.markThreadRead(threadId);

        binding.tvChatStoreName.setText(storeName);

        contextProdId = getIntent().getStringExtra(EXTRA_PRODUCT_ID);
        contextProdName = getIntent().getStringExtra(EXTRA_PRODUCT_NAME);
        contextProdPrice = getIntent().getDoubleExtra(EXTRA_PRODUCT_PRICE, 0);

        setupRecyclerView();
        setupContextCard();
        setupWebSocket();
        setupInteractions();
        refreshMessages();
    }

    private void setupRecyclerView() {
        adapter = new MessageAdapter(new com.warungka.app.utils.SessionManager(this).getAvatarUri());
        LinearLayoutManager lm = new LinearLayoutManager(this);
        lm.setStackFromEnd(true);
        binding.rvChatMessages.setLayoutManager(lm);
        binding.rvChatMessages.setAdapter(adapter);
    }

    private void setupContextCard() {
        if (!TextUtils.isEmpty(contextProdName)) {
            binding.cardStickyContext.setVisibility(View.VISIBLE);
            binding.tvContextTitle.setText(contextProdName);
            binding.tvContextPrice.setText(CurrencyFormatter.formatRupiah(contextProdPrice));
            binding.btnSendContextCard.setOnClickListener(v -> {
                sendMessageAndReply(ChatMessage.TYPE_PRODUCT,
                        "Halo kak, apakah produk \"" + contextProdName + "\" ini masih tersedia?",
                        contextProdId, contextProdName, contextProdPrice);
                binding.cardStickyContext.setVisibility(View.GONE);
            });
        }
    }

    private void setupWebSocket() {
        webSocketManager = new WarungKaWebSocketManager();
        webSocketManager.setListener(new WarungKaWebSocketManager.MessageListener() {
            @Override
            public void onMessageReceived(String payload) {
                runOnUiThread(() -> {
                    repository.sendChatMessage(threadId, false, ChatMessage.TYPE_TEXT, payload, null, null, 0);
                    refreshMessages();
                });
            }

            @Override
            public void onConnectionStateChanged(boolean connected) {
                runOnUiThread(() -> {
                    if (binding != null) {
                        binding.tvChatOnlineStatus.setText(connected ? "Online • Terhubung WebSocket" : "Online • Aktif membalas");
                    }
                });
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
            Intent intent = new Intent(this, StoreProfileActivity.class);
            intent.putExtra(StoreProfileActivity.EXTRA_STORE_ID, storeId);
            startActivity(intent);
        });

        binding.btnToggleQuickActions.setOnClickListener(v -> {
            boolean show = binding.layoutQuickActions.getVisibility() != View.VISIBLE;
            binding.layoutQuickActions.setVisibility(show ? View.VISIBLE : View.GONE);
        });

        binding.btnQuickOffer.setOnClickListener(v -> showOfferDialog());
        binding.btnQuickPhoto.setOnClickListener(v -> {
            sendMessageAndReply(ChatMessage.TYPE_TEXT, "[Foto Referensi Motif Anyaman]", null, null, 0);
            binding.layoutQuickActions.setVisibility(View.GONE);
        });
        binding.btnQuickPickup.setOnClickListener(v -> {
            sendMessageAndReply(ChatMessage.TYPE_LOCATION, "Saya ingin ambil langsung di " + storeName, null, null, 0);
            binding.layoutQuickActions.setVisibility(View.GONE);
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
                    if (!val.isEmpty()) {
                        double offer = Double.parseDouble(val);
                        sendMessageAndReply(ChatMessage.TYPE_OFFER,
                                "Penawaran Harga: " + CurrencyFormatter.formatRupiah(offer),
                                contextProdId, contextProdName != null ? contextProdName : "Produk Kriya", offer);
                        binding.layoutQuickActions.setVisibility(View.GONE);
                    }
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private void sendMessageAndReply(String type, String text, String prodId, String prodName, double price) {
        repository.sendChatMessage(threadId, true, type, text, prodId, prodName, price);
        refreshMessages();

        boolean sentWs = webSocketManager.sendPayload(text);
        if (!sentWs) {
            // Smart local store auto-reply when offline / before production server
            handler.postDelayed(() -> {
                if (binding == null) return;
                String reply = ChatMessage.TYPE_OFFER.equals(type)
                        ? "Terima kasih penawarannya kak! Kami cek dulu ya, silakan lanjut checkout bila disetujui."
                        : "Baik kak, pesan sudah diterima oleh " + storeName + ". Stok siap diproses!";
                repository.sendChatMessage(threadId, false, ChatMessage.TYPE_TEXT, reply, null, null, 0);
                refreshMessages();
            }, 850L);
        }
    }

    private void refreshMessages() {
        List<ChatMessage> list = repository.getMessagesForThread(threadId);
        adapter.setItems(list);
        if (!list.isEmpty()) {
            binding.rvChatMessages.scrollToPosition(list.size() - 1);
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
        private final String buyerAvatar;

        MessageAdapter(String buyerAvatar) {
            this.buyerAvatar = buyerAvatar;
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
                if (msg.isFromBuyer()) {
                    b.bubbleLeft.setVisibility(View.GONE);
                    b.bubbleRight.setVisibility(View.VISIBLE);
                    if (TextUtils.isEmpty(buyerAvatar)) {
                        b.imgBuyerAvatar.setVisibility(View.GONE);
                    } else {
                        b.imgBuyerAvatar.setVisibility(View.VISIBLE);
                        com.warungka.app.utils.AvatarUtils.display(b.imgBuyerAvatar, buyerAvatar);
                    }
                    b.tvRightMessage.setText(msg.getContent());
                    b.tvRightTime.setText(time + " ✓✓");
                    if (!TextUtils.isEmpty(msg.getAttachedProductName())) {
                        b.tvRightAttachedProduct.setVisibility(View.VISIBLE);
                        b.tvRightAttachedProduct.setText(msg.getAttachedProductName()
                                + " (" + CurrencyFormatter.formatRupiah(msg.getAttachedProductPrice()) + ")");
                    } else {
                        b.tvRightAttachedProduct.setVisibility(View.GONE);
                    }
                } else {
                    b.bubbleRight.setVisibility(View.GONE);
                    b.bubbleLeft.setVisibility(View.VISIBLE);
                    b.tvLeftMessage.setText(msg.getContent());
                    b.tvLeftTime.setText(time);
                    b.tvLeftAttachedProduct.setVisibility(View.GONE);
                }
            }
        }
    }
}
