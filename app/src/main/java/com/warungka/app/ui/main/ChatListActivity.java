package com.warungka.app.ui.main;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.warungka.app.R;
import com.warungka.app.databinding.ActivityChatListBinding;
import com.warungka.app.databinding.ItemChatThreadBinding;
import com.warungka.app.model.ChatThread;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.utils.LiquidGlassAnimator;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class ChatListActivity extends AppCompatActivity {

    private ActivityChatListBinding binding;
    private WarungKaRepository repository;
    private ThreadAdapter adapter;
    private List<ChatThread> allThreads = new ArrayList<>();
    private boolean onlyUnread = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityChatListBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repository = WarungKaRepository.getInstance(this);

        adapter = new ThreadAdapter();
        binding.rvChatThreads.setLayoutManager(new LinearLayoutManager(this));
        binding.rvChatThreads.setAdapter(adapter);

        LiquidGlassAnimator.attachGlassFocusEffect(binding.etSearchChat, binding.containerSearchChat);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackChat);
        binding.btnBackChat.setOnClickListener(v -> finish());

        binding.chipChatAll.setOnClickListener(v -> {
            onlyUnread = false;
            styleFilterChips();
            applyFilter();
        });
        binding.chipChatUnread.setOnClickListener(v -> {
            onlyUnread = true;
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
    }

    private void styleFilterChips() {
        int white = Color.WHITE;
        int dark = ContextCompat.getColor(this, R.color.charcoal_text);

        binding.chipChatAll.setBackgroundResource(onlyUnread ? R.drawable.bg_pill_input_selector : R.drawable.bg_liquid_button_pill);
        binding.chipChatAll.setTextColor(onlyUnread ? dark : white);

        binding.chipChatUnread.setBackgroundResource(onlyUnread ? R.drawable.bg_liquid_button_pill : R.drawable.bg_pill_input_selector);
        binding.chipChatUnread.setTextColor(onlyUnread ? white : dark);
    }

    private void applyFilter() {
        String q = binding.etSearchChat.getText() != null
                ? binding.etSearchChat.getText().toString().trim().toLowerCase(Locale.ROOT) : "";
        List<ChatThread> filtered = new ArrayList<>();
        for (ChatThread t : allThreads) {
            if (onlyUnread && t.getUnreadCount() <= 0) continue;
            if (!q.isEmpty() && !t.getStoreName().toLowerCase(Locale.ROOT).contains(q)
                    && !t.getLastMessage().toLowerCase(Locale.ROOT).contains(q)) continue;
            filtered.add(t);
        }
        adapter.setItems(filtered);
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
                b.tvThreadStoreName.setText(thread.getStoreName());
                b.tvThreadLastMsg.setText(thread.getLastMessage());
                b.tvThreadTime.setText(timeFmt.format(new Date(thread.getLastTime())));
                b.viewOnlineDot.setVisibility(thread.isOnline() ? View.VISIBLE : View.GONE);

                if (thread.getUnreadCount() > 0) {
                    b.tvUnreadBadge.setVisibility(View.VISIBLE);
                    b.tvUnreadBadge.setText(String.valueOf(thread.getUnreadCount()));
                } else {
                    b.tvUnreadBadge.setVisibility(View.GONE);
                }

                b.getRoot().setOnClickListener(v -> {
                    Intent intent = new Intent(ChatListActivity.this, ChatRoomActivity.class);
                    intent.putExtra(ChatRoomActivity.EXTRA_THREAD_ID, thread.getThreadId());
                    intent.putExtra(ChatRoomActivity.EXTRA_STORE_ID, thread.getStoreId());
                    intent.putExtra(ChatRoomActivity.EXTRA_STORE_NAME, thread.getStoreName());
                    startActivity(intent);
                });
            }
        }
    }
}
