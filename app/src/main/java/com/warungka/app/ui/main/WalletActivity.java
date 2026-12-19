package com.warungka.app.ui.main;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.warungka.app.R;
import com.warungka.app.databinding.ActivityWalletBinding;
import com.warungka.app.model.WalletTransaction;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.utils.CurrencyFormatter;
import com.warungka.app.utils.LiquidGlassAnimator;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class WalletActivity extends AppCompatActivity {

    private ActivityWalletBinding binding;
    private WarungKaRepository repository;
    private com.warungka.app.utils.SessionManager sessionManager;
    private com.warungka.app.data.network.SupabaseRealtimeClient realtimeClient;
    private TxAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityWalletBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repository = WarungKaRepository.getInstance(this);
        sessionManager = new com.warungka.app.utils.SessionManager(this);
        realtimeClient = new com.warungka.app.data.network.SupabaseRealtimeClient();
        adapter = new TxAdapter();
        binding.rvWalletTransactions.setLayoutManager(new LinearLayoutManager(this));
        binding.rvWalletTransactions.setAdapter(adapter);

        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackWallet);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnTopUpWallet);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnWithdrawWallet);

        binding.btnBackWallet.setOnClickListener(v -> finish());
        binding.btnTopUpWallet.setOnClickListener(v ->
                startActivity(new Intent(this, TopUpActivity.class)));
        binding.btnWithdrawWallet.setOnClickListener(v ->
                startActivity(new Intent(this, WithdrawActivity.class)));

        refreshWallet();
    }

    @Override
    protected void onStart() {
        super.onStart();
        if (realtimeClient != null && sessionManager != null) {
            realtimeClient.setListener(new com.warungka.app.data.network.SupabaseRealtimeClient.RealtimeListener() {
                @Override
                public void onTableChange(String table, String rawJsonPayload) {
                    if (("wallets".equals(table) || "wallet_transactions".equals(table))
                            && !isFinishing() && binding != null) {
                        syncWalletFromSupabase();
                    }
                }

                @Override
                public void onConnectionStateChanged(boolean connected) {
                    if (connected) {
                        realtimeClient.subscribeTable("wallets");
                        realtimeClient.subscribeTable("wallet_transactions");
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

    @Override
    protected void onResume() {
        super.onResume();
        refreshWallet();
        syncWalletFromSupabase();
    }

    private void syncWalletFromSupabase() {
        if (sessionManager == null || repository == null) return;
        com.warungka.app.data.network.SupabaseDataClient.fetchUserWalletFromSupabase(
                sessionManager.getSupabaseAccessToken(),
                sessionManager.getSupabaseUserId(),
                repository,
                (ok, msg) -> {
                    if (!isFinishing() && !isDestroyed() && binding != null && ok) {
                        refreshWallet();
                    }
                });
    }

    private void refreshWallet() {
        binding.tvWalletBalance.setText(CurrencyFormatter.formatRupiah(repository.getWalletBalance()));
        adapter.setItems(repository.getWalletTransactions());
    }

    private class TxAdapter extends RecyclerView.Adapter<TxAdapter.TxVH> {
        private final List<WalletTransaction> items = new ArrayList<>();
        private final SimpleDateFormat fmt = new SimpleDateFormat("dd MMM, HH:mm", new Locale("in", "ID"));

        void setItems(List<WalletTransaction> list) {
            items.clear();
            if (list != null) items.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public TxVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(android.R.layout.simple_list_item_2, parent, false);
            return new TxVH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull TxVH holder, int position) {
            WalletTransaction tx = items.get(position);
            holder.t1.setText(tx.getTitle());
            String sign = tx.getAmount() >= 0 ? "+" : "";
            holder.t2.setText(sign + CurrencyFormatter.formatRupiah(tx.getAmount()) + " • " + fmt.format(new Date(tx.getTimestamp())));
            holder.t2.setTextColor(ContextCompat.getColor(WalletActivity.this,
                    tx.getAmount() >= 0 ? R.color.emerald_primary : R.color.error_red));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class TxVH extends RecyclerView.ViewHolder {
            final TextView t1;
            final TextView t2;

            TxVH(View itemView) {
                super(itemView);
                t1 = itemView.findViewById(android.R.id.text1);
                t2 = itemView.findViewById(android.R.id.text2);
            }
        }
    }
}
