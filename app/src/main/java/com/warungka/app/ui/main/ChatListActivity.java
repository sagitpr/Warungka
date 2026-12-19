package com.warungka.app.ui.main;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.resource.bitmap.RoundedCorners;
import com.warungka.app.R;
import com.warungka.app.databinding.ActivityChatListBinding;
import com.warungka.app.databinding.ItemChatThreadBinding;
import com.warungka.app.model.ChatThread;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.utils.ImagePathUtils;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.SessionManager;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ChatListActivity extends AppCompatActivity {

    public static final String EXTRA_THREAD_ROLE = "thread_role";
    public static final String EXTRA_SHOP_ID = "shop_id";

    private ActivityChatListBinding binding;
    private WarungKaRepository repository;
    private SessionManager sessionManager;
    private ThreadAdapter adapter;
    private List<ChatThread> allThreads = new ArrayList<>();
    private final java.util.Map<String, String> buyerAvatarMap = new java.util.HashMap<>();
    private boolean onlyUnreadOrUnreplied = false;
    private String threadRole = ChatRoomActivity.ROLE_BUYER;
    private String scopedShopId = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityChatListBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repository = WarungKaRepository.getInstance(this);
        sessionManager = new SessionManager(this);

        String roleArg = getIntent().getStringExtra(EXTRA_THREAD_ROLE);
        if (ChatRoomActivity.ROLE_SELLER.equalsIgnoreCase(roleArg)) {
            threadRole = ChatRoomActivity.ROLE_SELLER;
            scopedShopId = getIntent().getStringExtra(EXTRA_SHOP_ID);
            binding.tvChatListTitle.setText("Chat Pembeli (Mitra)");
            binding.chipChatUnread.setText("Belum Dibalas");
            binding.etSearchChat.setHint("Cari pesan pembeli...");
        } else {
            threadRole = ChatRoomActivity.ROLE_BUYER;
            binding.tvChatListTitle.setText("Pesan & Chat Toko");
            binding.chipChatUnread.setText("Belum Dibaca");
        }

        adapter = new ThreadAdapter();
        binding.rvChatThreads.setLayoutManager(new LinearLayoutManager(this));
        binding.rvChatThreads.setAdapter(adapter);

        LiquidGlassAnimator.attachGlassFocusEffect(binding.etSearchChat, binding.containerSearchChat);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackChat);
        binding.btnBackChat.setOnClickListener(v -> finish());

        binding.chipChatAll.setOnClickListener(v -> {
            onlyUnreadOrUnreplied = false;
            styleFilterChips();
            applyFilter();
        });
        binding.chipChatUnread.setOnClickListener(v -> {
            onlyUnreadOrUnreplied = true;
            styleFilterChips();
            applyFilter();
        });

        binding.etSearchChat.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { applyFilter(); }
            @Override public void afterTextChanged(Editable s) {}
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        allThreads = repository.getChatThreads();
        applyFilter();
        if (ChatRoomActivity.ROLE_SELLER.equals(threadRole)) {
            String shopTarget = !TextUtils.isEmpty(scopedShopId)
                    ? scopedShopId
                    : sessionManager.getActiveSellerStoreId();
            com.warungka.app.data.network.SupabaseDataClient.fetchBuyerProfileAvatarsForShop(
                    sessionManager.getSupabaseAccessToken(), shopTarget, map -> {
                        if (isFinishing() || isDestroyed() || binding == null || map == null || map.isEmpty()) return;
                        buyerAvatarMap.clear();
                        buyerAvatarMap.putAll(map);
                        if (adapter != null) adapter.notifyDataSetChanged();
                    });
        }
    }

    private void styleFilterChips() {
        int white = Color.WHITE;
        int dark = ContextCompat.getColor(this, R.color.charcoal_text);

        binding.chipChatAll.setBackgroundResource(onlyUnreadOrUnreplied ? R.drawable.bg_pill_input_selector : R.drawable.bg_liquid_button_pill);
        binding.chipChatAll.setTextColor(onlyUnreadOrUnreplied ? dark : white);

        binding.chipChatUnread.setBackgroundResource(onlyUnreadOrUnreplied ? R.drawable.bg_liquid_button_pill : R.drawable.bg_pill_input_selector);
        binding.chipChatUnread.setTextColor(onlyUnreadOrUnreplied ? white : dark);
    }

    private void applyFilter() {
        String q = binding.etSearchChat.getText() != null
                ? binding.etSearchChat.getText().toString().trim().toLowerCase(Locale.ROOT) : "";
        boolean isSeller = ChatRoomActivity.ROLE_SELLER.equals(threadRole);
        List<ChatThread> filtered = new ArrayList<>();
        for (ChatThread t : allThreads) {
            if (isSeller) {
                if ("sys".equalsIgnoreCase(t.getStoreId())) continue;
                if (!TextUtils.isEmpty(scopedShopId) && !scopedShopId.equals(t.getStoreId())) continue;
                if (onlyUnreadOrUnreplied) {
                    boolean unrepliedFromBuyer = "BUYER".equalsIgnoreCase(t.getLastSenderRole())
                            && t.getUnreadCount() > 0;
                    if (!unrepliedFromBuyer) continue;
                }
            } else {
                if (onlyUnreadOrUnreplied && t.getUnreadCount() <= 0) continue;
            }

            if (!q.isEmpty()) {
                String buyer = t.getBuyerName() != null ? t.getBuyerName().toLowerCase(Locale.ROOT) : "";
                String store = t.getStoreName() != null ? t.getStoreName().toLowerCase(Locale.ROOT) : "";
                String msg = t.getLastMessage() != null ? t.getLastMessage().toLowerCase(Locale.ROOT) : "";
                String ctx = t.getContextLabel() != null ? t.getContextLabel().toLowerCase(Locale.ROOT) : "";
                String ord = t.getOrderId() != null ? t.getOrderId().toLowerCase(Locale.ROOT) : "";
                boolean hit = isSeller
                        ? (buyer.contains(q) || msg.contains(q) || ctx.contains(q) || ord.contains(q))
                        : (store.contains(q) || msg.contains(q) || ctx.contains(q) || ord.contains(q));
                if (!hit) continue;
            }
            filtered.add(t);
        }
        adapter.setItems(filtered);
        if (filtered.isEmpty()) {
            binding.rvChatThreads.setVisibility(View.GONE);
            binding.tvChatEmptyState.setVisibility(View.VISIBLE);
            if (isSeller && onlyUnreadOrUnreplied) {
                binding.tvChatEmptyState.setText("Semua chat pembeli sudah dibalas.");
            } else if (isSeller) {
                binding.tvChatEmptyState.setText("Belum ada pesan masuk dari pembeli untuk toko ini.");
            } else {
                binding.tvChatEmptyState.setText("Belum ada percakapan di filter ini.");
            }
        } else {
            binding.tvChatEmptyState.setVisibility(View.GONE);
            binding.rvChatThreads.setVisibility(View.VISIBLE);
        }
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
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

    private class ThreadAdapter extends RecyclerView.Adapter<ThreadAdapter.ThreadVH> {
        private final List<ChatThread> items = new ArrayList<>();
        private final SimpleDateFormat timeFmt = new SimpleDateFormat("HH:mm", Locale.getDefault());

        void setItems(List<ChatThread> list) {
            items.clear();
            if (list != null) items.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public ThreadVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            return new ThreadVH(ItemChatThreadBinding.inflate(
                    LayoutInflater.from(parent.getContext()), parent, false));
        }

        @Override
        public void onBindViewHolder(@NonNull ThreadVH holder, int position) {
            holder.bind(items.get(position));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class ThreadVH extends RecyclerView.ViewHolder {
            private final ItemChatThreadBinding b;

            ThreadVH(ItemChatThreadBinding b) {
                super(b.getRoot());
                this.b = b;
            }

            void bind(ChatThread thread) {
                boolean isSeller = ChatRoomActivity.ROLE_SELLER.equals(threadRole);
                String buyerDisplay = !TextUtils.isEmpty(thread.getBuyerName())
                        ? thread.getBuyerName() : "Sobat Kriya";

                if (isSeller) {
                    // Seller inbox displays BUYER identity + profile photo (fallback initial if empty)
                    b.tvThreadStoreName.setText(buyerDisplay);
                    b.imgThreadAvatarIcon.setVisibility(View.GONE);
                    String resolvedBuyerAvatar = thread.getBuyerAvatarUrl();
                    if (TextUtils.isEmpty(resolvedBuyerAvatar) && !TextUtils.isEmpty(thread.getBuyerId())) {
                        resolvedBuyerAvatar = buyerAvatarMap.get(thread.getBuyerId());
                    }
                    if (TextUtils.isEmpty(resolvedBuyerAvatar)) {
                        resolvedBuyerAvatar = buyerAvatarMap.get("name:" + buyerDisplay.trim().toLowerCase(Locale.ROOT));
                    }
                    b.imgThreadAvatarPhoto.clearColorFilter();
                    androidx.core.widget.ImageViewCompat.setImageTintList(b.imgThreadAvatarPhoto, null);
                    if (!TextUtils.isEmpty(resolvedBuyerAvatar)) {
                        b.tvThreadAvatarInitial.setVisibility(View.GONE);
                        b.imgThreadAvatarPhoto.setVisibility(View.VISIBLE);
                        Glide.with(ChatListActivity.this)
                                .load(resolvedBuyerAvatar)
                                .circleCrop()
                                .error(R.drawable.ic_profile)
                                .into(b.imgThreadAvatarPhoto);
                    } else {
                        b.imgThreadAvatarPhoto.setVisibility(View.GONE);
                        b.tvThreadAvatarInitial.setVisibility(View.VISIBLE);
                        b.tvThreadAvatarInitial.setText(extractInitial(buyerDisplay));
                    }
                } else {
                    b.tvThreadStoreName.setText(thread.getStoreName());
                    b.tvThreadAvatarInitial.setVisibility(View.GONE);
                    b.imgThreadAvatarPhoto.setVisibility(View.GONE);
                    b.imgThreadAvatarIcon.setVisibility(View.VISIBLE);
                }

                // Context badge: Tanya Produk (+ thumbnail) or Pesanan #ID (Pickup / Delivery)
                String ctxType = thread.getContextType() != null ? thread.getContextType() : "";
                String ctxLabel = thread.getContextLabel() != null ? thread.getContextLabel() : "";
                String orderId = thread.getOrderId() != null ? thread.getOrderId() : "";
                String fulfLabel = formatFulfillment(thread.getFulfillmentType());

                if ("ORDER".equalsIgnoreCase(ctxType) || !TextUtils.isEmpty(orderId)) {
                    b.layoutThreadContextBadge.setVisibility(View.VISIBLE);
                    b.imgThreadContextThumb.setVisibility(View.GONE);
                    String cleanOrd = orderId.replace("#", "");
                    String badge = "Pesanan #" + (cleanOrd.isEmpty() ? ctxLabel : cleanOrd)
                            + (fulfLabel.isEmpty() ? "" : " • " + fulfLabel);
                    b.tvThreadContextBadge.setText(badge);
                } else if ("PRODUCT".equalsIgnoreCase(ctxType) || !TextUtils.isEmpty(ctxLabel)) {
                    b.layoutThreadContextBadge.setVisibility(View.VISIBLE);
                    b.tvThreadContextBadge.setText("Tanya Produk: " + ctxLabel);
                    if (!TextUtils.isEmpty(thread.getContextThumbnail())) {
                        b.imgThreadContextThumb.setVisibility(View.VISIBLE);
                        Glide.with(ChatListActivity.this)
                                .load(ImagePathUtils.resolve(thread.getContextThumbnail()))
                                .transform(new RoundedCorners(dp(4)))
                                .error(R.drawable.ic_logo_warungka)
                                .into(b.imgThreadContextThumb);
                    } else {
                        b.imgThreadContextThumb.setVisibility(View.GONE);
                    }
                } else {
                    b.layoutThreadContextBadge.setVisibility(View.GONE);
                    b.imgThreadContextThumb.setVisibility(View.GONE);
                }

                b.tvThreadLastMsg.setText(thread.getLastMessage());
                b.tvThreadTime.setText(timeFmt.format(new Date(thread.getLastTime())));
                b.viewOnlineDot.setVisibility(thread.isOnline() ? View.VISIBLE : View.GONE);

                boolean showBadge = isSeller
                        ? ("BUYER".equalsIgnoreCase(thread.getLastSenderRole()) && thread.getUnreadCount() > 0)
                        : (thread.getUnreadCount() > 0);
                if (showBadge) {
                    b.tvUnreadBadge.setVisibility(View.VISIBLE);
                    b.tvUnreadBadge.setText(String.valueOf(thread.getUnreadCount()));
                } else {
                    b.tvUnreadBadge.setVisibility(View.GONE);
                }

                b.getRoot().setOnClickListener(v -> {
                    Intent intent = new Intent(ChatListActivity.this, ChatRoomActivity.class);
                    intent.putExtra(ChatRoomActivity.EXTRA_THREAD_ROLE, threadRole);
                    intent.putExtra(ChatRoomActivity.EXTRA_THREAD_ID, thread.getThreadId());
                    intent.putExtra(ChatRoomActivity.EXTRA_STORE_ID, thread.getStoreId());
                    intent.putExtra(ChatRoomActivity.EXTRA_STORE_NAME, thread.getStoreName());
                    intent.putExtra(ChatRoomActivity.EXTRA_BUYER_NAME, buyerDisplay);
                    String passAvatar = thread.getBuyerAvatarUrl();
                    if (TextUtils.isEmpty(passAvatar) && !TextUtils.isEmpty(thread.getBuyerId())) {
                        passAvatar = buyerAvatarMap.get(thread.getBuyerId());
                    }
                    if (TextUtils.isEmpty(passAvatar)) {
                        passAvatar = buyerAvatarMap.get("name:" + buyerDisplay.trim().toLowerCase(Locale.ROOT));
                    }
                    if (!TextUtils.isEmpty(passAvatar)) {
                        intent.putExtra(ChatRoomActivity.EXTRA_BUYER_AVATAR, passAvatar);
                    }
                    intent.putExtra(ChatRoomActivity.EXTRA_CONTEXT_TYPE, ctxType);
                    intent.putExtra(ChatRoomActivity.EXTRA_CONTEXT_THUMB, thread.getContextThumbnail());
                    if (!TextUtils.isEmpty(orderId)) {
                        intent.putExtra(ChatRoomActivity.EXTRA_ORDER_ID, orderId);
                    }
                    if (!TextUtils.isEmpty(thread.getFulfillmentType())) {
                        intent.putExtra(ChatRoomActivity.EXTRA_FULFILLMENT_TYPE, thread.getFulfillmentType());
                    }
                    if ("PRODUCT".equalsIgnoreCase(ctxType) && !TextUtils.isEmpty(ctxLabel)) {
                        intent.putExtra(ChatRoomActivity.EXTRA_PRODUCT_NAME, ctxLabel);
                    }
                    startActivity(intent);
                });
            }
        }
    }
}
