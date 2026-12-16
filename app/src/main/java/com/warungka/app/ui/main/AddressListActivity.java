package com.warungka.app.ui.main;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.warungka.app.databinding.ActivityAddressListBinding;
import com.warungka.app.model.UserAddress;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.utils.LiquidGlassAnimator;

import java.util.ArrayList;
import java.util.List;

public class AddressListActivity extends AppCompatActivity {

    private ActivityAddressListBinding binding;
    private WarungKaRepository repository;
    private AddrAdapter adapter;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAddressListBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repository = WarungKaRepository.getInstance(this);
        adapter = new AddrAdapter();
        binding.rvAddresses.setLayoutManager(new LinearLayoutManager(this));
        binding.rvAddresses.setAdapter(adapter);

        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackAddress);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnAddAddress);

        binding.btnBackAddress.setOnClickListener(v -> finish());
        binding.btnAddAddress.setOnClickListener(v -> showAddAddressDialog());

        refreshAddresses();
    }

    private void refreshAddresses() {
        adapter.setItems(repository.getAddresses());
    }

    private void showAddAddressDialog() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (20 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad / 2, pad, 0);

        EditText etLabel = new EditText(this);
        etLabel.setHint("Label (Rumah / Kantor)");
        EditText etName = new EditText(this);
        etName.setHint("Nama Penerima");
        EditText etPhone = new EditText(this);
        etPhone.setHint("Nomor HP");
        EditText etAddr = new EditText(this);
        etAddr.setHint("Alamat Lengkap");

        layout.addView(etLabel);
        layout.addView(etName);
        layout.addView(etPhone);
        layout.addView(etAddr);

        new AlertDialog.Builder(this)
                .setTitle("Tambah Alamat Baru")
                .setView(layout)
                .setPositiveButton("Simpan sebagai Utama", (d, w) -> {
                    String label = etLabel.getText().toString().trim();
                    String name = etName.getText().toString().trim();
                    String phone = etPhone.getText().toString().trim();
                    String addr = etAddr.getText().toString().trim();
                    if (addr.isEmpty()) return;
                    repository.addAddress(
                            label.isEmpty() ? "Rumah" : label,
                            name.isEmpty() ? "Sobat Kriya" : name,
                            phone.isEmpty() ? "0812-3456-7890" : phone,
                            addr, true
                    );
                    refreshAddresses();
                    Toast.makeText(this, "Alamat utama disimpan!", Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton("Batal", null)
                .show();
    }

    private static class AddrAdapter extends RecyclerView.Adapter<AddrAdapter.AddrVH> {
        private final List<UserAddress> items = new ArrayList<>();

        void setItems(List<UserAddress> list) {
            items.clear();
            if (list != null) items.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public AddrVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            View v = LayoutInflater.from(parent.getContext()).inflate(android.R.layout.simple_list_item_2, parent, false);
            return new AddrVH(v);
        }

        @Override
        public void onBindViewHolder(@NonNull AddrVH holder, int position) {
            UserAddress a = items.get(position);
            holder.t1.setText("[" + a.getLabel() + "] " + a.getRecipientName() + (a.isPrimary() ? " (Utama)" : ""));
            holder.t2.setText(a.getPhone() + " • " + a.getFullAddress());
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        static class AddrVH extends RecyclerView.ViewHolder {
            final TextView t1;
            final TextView t2;

            AddrVH(View v) {
                super(v);
                t1 = v.findViewById(android.R.id.text1);
                t2 = v.findViewById(android.R.id.text2);
            }
        }
    }
}
