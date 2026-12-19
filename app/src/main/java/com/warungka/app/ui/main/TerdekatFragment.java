package com.warungka.app.ui.main;

import android.Manifest;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.LocationManager;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.warungka.app.R;
import com.warungka.app.databinding.FragmentTerdekatBinding;
import com.warungka.app.model.Store;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.utils.LiquidGlassAnimator;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public class TerdekatFragment extends Fragment {

    private FragmentTerdekatBinding binding;
    private WarungKaRepository repository;
    private NearbyStoreAdapter adapter;
    private List<Store> allStores = new ArrayList<>();

    private final ActivityResultLauncher<String[]> locationPermLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                boolean granted = Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_FINE_LOCATION))
                        || Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_COARSE_LOCATION));
                if (granted) {
                    checkLocationStatus();
                } else if (getContext() != null) {
                    Toast.makeText(getContext(), "Izin lokasi diperlukan untuk mendeteksi toko terdekat", Toast.LENGTH_SHORT).show();
                }
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentTerdekatBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        repository = WarungKaRepository.getInstance(requireContext());
        allStores = repository.getAllStores();

        // Load real circular store photos into the map pins
        Glide.with(this).load("file:///android_asset/images/img_tas_mendong.png")
                .circleCrop().error(R.drawable.ic_store).into(binding.imgPin1);
        Glide.with(this).load("file:///android_asset/images/img_payung_geulis.png")
                .circleCrop().error(R.drawable.ic_store).into(binding.imgPin2);

        adapter = new NearbyStoreAdapter();
        binding.rvNearbyStores.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.rvNearbyStores.setAdapter(adapter);
        adapter.setItems(allStores);

        LiquidGlassAnimator.attachGlassFocusEffect(binding.etSearchNearby, binding.containerSearchNearby);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnDetectGps);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.pinStore1);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.pinStore2);

        binding.btnDetectGps.setOnClickListener(v -> checkLocationStatus());
        binding.pinStore1.setOnClickListener(v -> openStore("st-1"));
        binding.pinStore2.setOnClickListener(v -> openStore("st-2"));

        binding.etSearchNearby.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { filterStores(s.toString()); }
            @Override public void afterTextChanged(Editable s) {}
        });
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshStores();
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden) refreshStores();
    }

    private void refreshStores() {
        if (binding == null || repository == null) return;
        allStores = repository.getAllStores();
        String q = binding.etSearchNearby.getText() != null ? binding.etSearchNearby.getText().toString() : "";
        filterStores(q);
    }

    private void filterStores(String query) {
        String q = query.trim().toLowerCase(Locale.ROOT);
        if (q.isEmpty()) {
            adapter.setItems(allStores);
            return;
        }
        List<Store> filtered = new ArrayList<>();
        for (Store s : allStores) {
            if (s.getName().toLowerCase(Locale.ROOT).contains(q)
                    || s.getCategory().toLowerCase(Locale.ROOT).contains(q)) {
                filtered.add(s);
            }
        }
        adapter.setItems(filtered);
    }

    private void openStore(String storeId) {
        Intent intent = new Intent(requireContext(), StoreProfileActivity.class);
        intent.putExtra(StoreProfileActivity.EXTRA_STORE_ID, storeId);
        startActivity(intent);
    }

    private void checkLocationStatus() {
        boolean hasPerm = ContextCompat.checkSelfPermission(requireContext(),
                Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
                || ContextCompat.checkSelfPermission(requireContext(),
                Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED;

        if (!hasPerm) {
            locationPermLauncher.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            });
            return;
        }

        LocationManager lm = (LocationManager) requireContext().getSystemService(Context.LOCATION_SERVICE);
        boolean enabled = lm != null && (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
                || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER));

        if (!enabled) {
            new AlertDialog.Builder(requireContext())
                    .setTitle("Aktifkan Lokasi / GPS")
                    .setMessage("Aktifkan GPS perangkat Anda untuk menghitung jarak ke galeri kriya terdekat.")
                    .setPositiveButton("Buka Pengaturan", (d, w) ->
                            startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)))
                    .setNegativeButton("Batal", null)
                    .show();
        } else {
            binding.tvLocationStatus.setText("GPS Aktif");
            Toast.makeText(requireContext(), "GPS aktif — menampilkan toko terdekat", Toast.LENGTH_SHORT).show();
        }
    }

    private class NearbyStoreAdapter extends RecyclerView.Adapter<NearbyStoreAdapter.StoreVH> {
        private final List<Store> items = new ArrayList<>();

        void setItems(List<Store> list) {
            items.clear();
            if (list != null) items.addAll(list);
            notifyDataSetChanged();
        }

        @NonNull
        @Override
        public StoreVH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            float d = getResources().getDisplayMetrics().density;
            LinearLayout root = new LinearLayout(parent.getContext());
            root.setOrientation(LinearLayout.VERTICAL);
            root.setLayoutParams(new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            LinearLayout row = new LinearLayout(parent.getContext());
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding((int) (16 * d), (int) (14 * d), (int) (16 * d), (int) (14 * d));
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);

            ImageView avatar = new ImageView(parent.getContext());
            avatar.setId(android.R.id.icon);
            avatar.setLayoutParams(new LinearLayout.LayoutParams((int) (46 * d), (int) (46 * d)));
            row.addView(avatar);

            LinearLayout info = new LinearLayout(parent.getContext());
            info.setOrientation(LinearLayout.VERTICAL);
            LinearLayout.LayoutParams infoLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            infoLp.setMarginStart((int) (12 * d));
            info.setLayoutParams(infoLp);

            TextView title = new TextView(parent.getContext());
            title.setId(android.R.id.text1);
            title.setTextSize(14f);
            title.setTextColor(ContextCompat.getColor(requireContext(), R.color.charcoal_text));

            TextView sub = new TextView(parent.getContext());
            sub.setId(android.R.id.text2);
            sub.setTextSize(12f);
            sub.setTextColor(ContextCompat.getColor(requireContext(), R.color.gray_muted));

            info.addView(title);
            info.addView(sub);
            row.addView(info);

            TextView visit = new TextView(parent.getContext());
            visit.setText("Lihat ›");
            visit.setTextSize(12.5f);
            visit.setTextColor(ContextCompat.getColor(requireContext(), R.color.emerald_primary));
            row.addView(visit);

            View divider = new View(parent.getContext());
            divider.setLayoutParams(new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, (int) (1 * d)));
            divider.setBackgroundColor(android.graphics.Color.parseColor("#EEEEEE"));

            root.addView(row);
            root.addView(divider);
            return new StoreVH(root);
        }

        @Override
        public void onBindViewHolder(@NonNull StoreVH holder, int position) {
            holder.bind(items.get(position));
        }

        @Override
        public int getItemCount() {
            return items.size();
        }

        class StoreVH extends RecyclerView.ViewHolder {
            final ImageView avatar;
            final TextView title;
            final TextView sub;

            StoreVH(View v) {
                super(v);
                avatar = v.findViewById(android.R.id.icon);
                title = v.findViewById(android.R.id.text1);
                sub = v.findViewById(android.R.id.text2);
            }

            void bind(Store store) {
                String status = store.isOpen() ? "Buka" : "Tutup";
                title.setText(store.getName() + " • " + store.getDistanceKm() + " km");
                sub.setText(status + " • ★ " + store.getRating() + " • " + store.getCategory() + " • " + store.getActiveVoucher());
                String img = "st-1".equals(store.getId()) ? "img_tas_mendong.png" : "img_payung_geulis.png";
                Glide.with(TerdekatFragment.this)
                        .load("file:///android_asset/images/" + img)
                        .circleCrop().error(R.drawable.ic_store).into(avatar);
                itemView.setOnClickListener(v -> openStore(store.getId()));
            }
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
