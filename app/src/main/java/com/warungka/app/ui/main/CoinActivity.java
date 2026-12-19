package com.warungka.app.ui.main;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.warungka.app.R;
import com.warungka.app.databinding.ActivityCoinBinding;
import com.warungka.app.model.CoinHistoryEntry;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.utils.LiquidGlassAnimator;

import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class CoinActivity extends AppCompatActivity {

    private ActivityCoinBinding binding;
    private WarungKaRepository repository;
    private CoinHistoryAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityCoinBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repository = WarungKaRepository.getInstance(this);
        adapter = new CoinHistoryAdapter();
        binding.rvCoinHistory.setLayoutManager(new LinearLayoutManager(this));
        binding.rvCoinHistory.setAdapter(adapter);

        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackCoin);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnDailyCheckIn);

        binding.btnBackCoin.setOnClickListener(v -> finish());
        binding.btnDailyCheckIn.setOnClickListener(v -> {
            String jwt = new com.warungka.app.utils.SessionManager(this).getSupabaseAccessToken();
            binding.btnDailyCheckIn.setEnabled(false);
            com.warungka.app.data.network.SupabaseDataClient.dailyCoinCheckIn(jwt, (ok, msg) -> {
                if (isFinishing() || binding == null) return;
                if (!ok) {
                    binding.btnDailyCheckIn.setEnabled(true);
                    Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
                    return;
                }
                int updated = repository.dailyCheckInCoins();
                refreshCoinScreen();
                Toast.makeText(this,
                        updated < 0 ? "Anda sudah check-in hari ini!" : "+50 Koin Kriya ditambahkan!",
                        Toast.LENGTH_SHORT).show();
            });
        });

        refreshCoinScreen();
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshCoinScreen();
    }

    private void refreshCoinScreen() {
        int coins = repository.getKoinKriya();
        binding.tvCoinTotal.setText(NumberFormat.getIntegerInstance(new Locale("in", "ID")).format(coins) + " Koin");

        boolean done = repository.hasCheckedInToday();
        binding.btnDailyCheckIn.setEnabled(!done);
        binding.btnDailyCheckIn.setText(done ? "Check-in Hari Ini Selesai ✓" : "Check-in Harian (+50 Koin)");

        List<CoinHistoryEntry> history = repository.getCoinHistory();
        if (history.isEmpty()) {
            binding.rvCoinHistory.setVisibility(View.GONE);
            binding.tvEmptyCoinHistory.setVisibility(View.VISIBLE);
        } else {
            binding.tvEmptyCoinHistory.setVisibility(View.GONE);
            binding.rvCoinHistory.setVisibility(View.VISIBLE);
            adapter.setItems(history);
        }
    }

    private class CoinHistoryAdapter extends RecyclerView.Adapter<CoinHistoryAdapter.VH> {
        private final List<CoinHistoryEntry> items = new ArrayList<>();
        private final SimpleDateFormat fmt = new SimpleDateFormat("dd MMM, HH:mm", new Locale("in", "ID"));

        void setItems(List<CoinHistoryEntry> list) {
            items.clear();
            if (list != null) items.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(android.R.layout.simple_list_item_2, parent, false);
            return new VH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull VH holder, int position) {
            CoinHistoryEntry entry = items.get(position);
            holder.t1.setText(entry.getTitle());
            String sign = entry.getDelta() >= 0 ? "+" : "";
            holder.t2.setText(sign + entry.getDelta() + " Koin • " + fmt.format(new Date(entry.getTimestamp())));
            holder.t2.setTextColor(ContextCompat.getColor(CoinActivity.this,
                    entry.getDelta() >= 0 ? R.color.emerald_primary : R.color.error_red));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class VH extends RecyclerView.ViewHolder {
            final TextView t1;
            final TextView t2;

            VH(View itemView) {
                super(itemView);
                t1 = itemView.findViewById(android.R.id.text1);
                t2 = itemView.findViewById(android.R.id.text2);
            }
        }
    }
}
