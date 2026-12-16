package com.warungka.app.ui.main;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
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
    private TxAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityWalletBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repository = WarungKaRepository.getInstance(this);
        adapter = new TxAdapter();
        binding.rvWalletTransactions.setLayoutManager(new LinearLayoutManager(this));
        binding.rvWalletTransactions.setAdapter(adapter);

        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackWallet);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnTopUpWallet);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnWithdrawWallet);

        binding.btnBackWallet.setOnClickListener(v -> finish());

        binding.btnTopUpWallet.setOnClickListener(v -> {
            String[] opts = {"Rp 50.000 (QRIS)", "Rp 100.000 (VA Bank)", "Rp 250.000 (QRIS)"};
            double[] vals = {50000, 100000, 250000};
            new AlertDialog.Builder(this)
                    .setTitle("Isi Saldo WarungKa")
                    .setItems(opts, (d, which) -> {
                        repository.topUpWallet(vals[which], "Isi Saldo " + opts[which]);
                        refreshWallet();
                        Toast.makeText(this, "Saldo berhasil ditambahkan!", Toast.LENGTH_SHORT).show();
                    })
                    .show();
        });

        binding.btnWithdrawWallet.setOnClickListener(v -> {
            String[] banks = {"BCA", "BRI", "Mandiri"};
            new AlertDialog.Builder(this)
                    .setTitle("Tarik Dana Rp 50.000")
                    .setItems(banks, (d, which) -> {
                        if (repository.withdrawWallet(50000, banks[which])) {
                            refreshWallet();
                            Toast.makeText(this, "Penarikan ke " + banks[which] + " berhasil", Toast.LENGTH_SHORT).show();
                        } else {
                            Toast.makeText(this, "Saldo tidak mencukupi", Toast.LENGTH_SHORT).show();
                        }
                    })
                    .show();
        });

        refreshWallet();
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
