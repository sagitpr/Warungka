package com.warungka.app.ui.main;

import android.Manifest;
import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationManager;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.bottomsheet.BottomSheetBehavior;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.warungka.app.data.network.SupabaseDataClient;
import com.warungka.app.databinding.ActivityAddressListBinding;
import com.warungka.app.databinding.BottomSheetAddAddressBinding;
import com.warungka.app.model.UserAddress;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.SessionManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AddressListActivity extends AppCompatActivity {

    private ActivityAddressListBinding binding;
    private WarungKaRepository repository;
    private SessionManager sessionManager;
    private AddrAdapter adapter;
    private final ExecutorService geoExecutor = Executors.newSingleThreadExecutor();

    private BottomSheetAddAddressBinding activeSheetBinding = null;
    private double pickedLat = 0.0;
    private double pickedLng = 0.0;
    private boolean isFetchingGps = false;
    private boolean isSavingAddress = false;

    private final ActivityResultLauncher<String[]> locationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestMultiplePermissions(), result -> {
                boolean granted = Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_FINE_LOCATION))
                        || Boolean.TRUE.equals(result.get(Manifest.permission.ACCESS_COARSE_LOCATION));
                if (granted && activeSheetBinding != null) {
                    fetchCurrentGpsAndGeocode(activeSheetBinding);
                } else {
                    isFetchingGps = false;
                    resetGpsButtonState();
                    Toast.makeText(this, "Izin lokasi diperlukan untuk mengisi alamat otomatis", Toast.LENGTH_SHORT).show();
                }
            });

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityAddressListBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repository = WarungKaRepository.getInstance(this);
        sessionManager = new SessionManager(this);
        adapter = new AddrAdapter();
        binding.rvAddresses.setLayoutManager(new LinearLayoutManager(this));
        binding.rvAddresses.setAdapter(adapter);

        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackAddress);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnAddAddress);

        binding.btnBackAddress.setOnClickListener(v -> finish());
        binding.btnAddAddress.setOnClickListener(v -> showAddAddressSheet());

        refreshAddresses();
        syncAddressesFromSupabase();
    }

    private void syncAddressesFromSupabase() {
        String jwt = sessionManager.getSupabaseAccessToken();
        String uid = sessionManager.getSupabaseUserId();
        SupabaseDataClient.fetchUserAddressesFromSupabase(jwt, uid, repository, (ok, msg) -> {
            if (!isFinishing() && !isDestroyed() && ok) {
                refreshAddresses();
            }
        });
    }

    private void refreshAddresses() {
        adapter.setItems(repository.getAddresses());
    }

    private void showAddAddressSheet() {
        BottomSheetAddAddressBinding sb = BottomSheetAddAddressBinding.inflate(getLayoutInflater());
        activeSheetBinding = sb;
        pickedLat = 0.0;
        pickedLng = 0.0;
        isFetchingGps = false;
        isSavingAddress = false;

        if (!TextUtils.isEmpty(sessionManager.getUserName())) {
            sb.etAddrRecipient.setText(sessionManager.getUserName());
        }
        if (!TextUtils.isEmpty(sessionManager.getUserPhone())) {
            sb.etAddrPhone.setText(sessionManager.getUserPhone());
        }

        BottomSheetDialog sheet = new BottomSheetDialog(this);
        sheet.setContentView(sb.getRoot());
        sheet.setOnDismissListener(d -> activeSheetBinding = null);
        sheet.setOnShowListener(d -> {
            View bs = sheet.findViewById(com.google.android.material.R.id.design_bottom_sheet);
            if (bs != null) {
                BottomSheetBehavior<View> behavior = BottomSheetBehavior.from(bs);
                behavior.setState(BottomSheetBehavior.STATE_EXPANDED);
                behavior.setSkipCollapsed(true);
            }
        });

        sb.btnCloseAddressSheet.setOnClickListener(v -> sheet.dismiss());
        sb.btnCancelAddressSheet.setOnClickListener(v -> sheet.dismiss());
        sb.btnUseGpsLocation.setOnClickListener(v -> {
            if (isFetchingGps) return;
            requestGpsLocation(sb);
        });

        sb.btnSaveAddressSheet.setOnClickListener(v -> {
            if (isSavingAddress) return;
            sb.tilAddrRecipient.setError(null);
            sb.tilAddrPhone.setError(null);
            sb.tilAddrFull.setError(null);

            String label = textOf(sb.etAddrLabel);
            if (label.isEmpty()) label = "Rumah";
            String recipient = textOf(sb.etAddrRecipient);
            String phone = textOf(sb.etAddrPhone);
            String province = textOf(sb.etAddrProvince);
            String city = textOf(sb.etAddrCity);
            String district = textOf(sb.etAddrDistrict);
            String subdistrict = textOf(sb.etAddrSubdistrict);
            String postalCode = textOf(sb.etAddrPostalCode);
            String fullAddr = textOf(sb.etAddrFull);
            String landmark = textOf(sb.etAddrLandmark);
            boolean isPrimary = sb.switchAddrDefault.isChecked();

            if (recipient.isEmpty()) {
                sb.tilAddrRecipient.setError("Nama penerima wajib diisi");
                sb.etAddrRecipient.requestFocus();
                return;
            }
            if (phone.length() < 8) {
                sb.tilAddrPhone.setError("Nomor HP tidak valid");
                sb.etAddrPhone.requestFocus();
                return;
            }
            if (fullAddr.isEmpty()) {
                sb.tilAddrFull.setError("Alamat lengkap wajib diisi");
                sb.etAddrFull.requestFocus();
                return;
            }

            isSavingAddress = true;
            sb.btnSaveAddressSheet.setEnabled(false);
            sb.btnSaveAddressSheet.setText("Menyimpan...");

            String jwt = sessionManager.getSupabaseAccessToken();
            String uid = sessionManager.getSupabaseUserId();
            final String fLabel = label;
            if (!TextUtils.isEmpty(jwt) && !TextUtils.isEmpty(uid)) {
                SupabaseDataClient.saveUserAddressToSupabase(
                        jwt, uid, fLabel, recipient, phone, province, city, district,
                        subdistrict, postalCode, fullAddr, landmark, pickedLat, pickedLng,
                        isPrimary, new SupabaseDataClient.InsertVideoCallback() {
                            @Override
                            public void onSuccess(String remoteId) {
                                isSavingAddress = false;
                                if (isFinishing() || isDestroyed()) return;
                                repository.saveCompleteAddress(remoteId, fLabel, recipient, phone,
                                        province, city, district, subdistrict, postalCode,
                                        fullAddr, landmark, pickedLat, pickedLng, isPrimary);
                                refreshAddresses();
                                Toast.makeText(AddressListActivity.this, "Alamat berhasil disimpan!", Toast.LENGTH_SHORT).show();
                                if (sheet.isShowing()) sheet.dismiss();
                            }

                            @Override
                            public void onError(String message) {
                                isSavingAddress = false;
                                if (isFinishing() || isDestroyed()) return;
                                sb.btnSaveAddressSheet.setEnabled(true);
                                sb.btnSaveAddressSheet.setText("Simpan Alamat");
                                Toast.makeText(AddressListActivity.this, message, Toast.LENGTH_LONG).show();
                            }
                        });
            } else {
                isSavingAddress = false;
                repository.saveCompleteAddress(null, fLabel, recipient, phone,
                        province, city, district, subdistrict, postalCode,
                        fullAddr, landmark, pickedLat, pickedLng, isPrimary);
                refreshAddresses();
                Toast.makeText(this, "Alamat tersimpan di perangkat!", Toast.LENGTH_SHORT).show();
                sheet.dismiss();
            }
        });

        sheet.show();
    }

    private void requestGpsLocation(BottomSheetAddAddressBinding sb) {
        boolean fine = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        boolean coarse = ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
        if (!fine && !coarse) {
            locationPermissionLauncher.launch(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
            });
            return;
        }
        fetchCurrentGpsAndGeocode(sb);
    }

    @SuppressLint("MissingPermission")
    private void fetchCurrentGpsAndGeocode(BottomSheetAddAddressBinding sb) {
        LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
        boolean gpsOn = lm != null && (lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
                || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER));
        if (!gpsOn) {
            new AlertDialog.Builder(this)
                    .setTitle("Aktifkan Lokasi / GPS")
                    .setMessage("Aktifkan GPS perangkat agar alamat dan titik koordinat dapat diisi otomatis.")
                    .setPositiveButton("Buka Pengaturan Lokasi", (d, w) ->
                            startActivity(new Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)))
                    .setNegativeButton("Batal", null)
                    .show();
            return;
        }

        isFetchingGps = true;
        sb.btnUseGpsLocation.setEnabled(false);
        sb.btnUseGpsLocation.setText("Mengambil lokasi GPS...");

        String provider = lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
                ? LocationManager.GPS_PROVIDER : LocationManager.NETWORK_PROVIDER;

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            CancellationSignal signal = new CancellationSignal();
            lm.getCurrentLocation(provider, signal, ContextCompat.getMainExecutor(this), loc -> {
                if (loc != null) {
                    applyLocationAndReverseGeocode(sb, loc);
                } else {
                    Location fallback = getBestLastKnownLocation(lm);
                    if (fallback != null) {
                        applyLocationAndReverseGeocode(sb, fallback);
                    } else {
                        onGpsFailed("Lokasi belum tersedia. Pastikan berada di area terbuka atau isi manual.");
                    }
                }
            });
        } else {
            Location fallback = getBestLastKnownLocation(lm);
            if (fallback != null) {
                applyLocationAndReverseGeocode(sb, fallback);
            } else {
                onGpsFailed("Lokasi terakhir belum tersedia. Silakan isi alamat manual.");
            }
        }
    }

    @SuppressLint("MissingPermission")
    private Location getBestLastKnownLocation(LocationManager lm) {
        Location gps = null;
        Location net = null;
        try { gps = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER); } catch (SecurityException ignored) {}
        try { net = lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER); } catch (SecurityException ignored) {}
        if (gps != null && net != null) {
            return gps.getTime() >= net.getTime() ? gps : net;
        }
        return gps != null ? gps : net;
    }

    private void applyLocationAndReverseGeocode(BottomSheetAddAddressBinding sb, Location loc) {
        pickedLat = loc.getLatitude();
        pickedLng = loc.getLongitude();
        sb.tvGpsCoordSummary.setText(String.format(Locale.US,
                "Koordinat GPS aktif: %.5f, %.5f", pickedLat, pickedLng));

        geoExecutor.execute(() -> {
            String fullLine = "";
            String province = "";
            String city = "";
            String district = "";
            String subdistrict = "";
            String postal = "";
            try {
                Geocoder geocoder = new Geocoder(this, new Locale("in", "ID"));
                List<Address> addresses = geocoder.getFromLocation(pickedLat, pickedLng, 1);
                if (addresses != null && !addresses.isEmpty()) {
                    Address a = addresses.get(0);
                    if (a.getMaxAddressLineIndex() >= 0) {
                        fullLine = safeStr(a.getAddressLine(0));
                    }
                    province = safeStr(a.getAdminArea());
                    city = !TextUtils.isEmpty(a.getSubAdminArea()) ? safeStr(a.getSubAdminArea()) : safeStr(a.getLocality());
                    district = !TextUtils.isEmpty(a.getLocality()) ? safeStr(a.getLocality()) : safeStr(a.getSubLocality());
                    subdistrict = safeStr(a.getSubLocality());
                    postal = safeStr(a.getPostalCode());
                }
            } catch (Exception ignored) {
            }

            final String fFull = fullLine;
            final String fProv = province;
            final String fCity = city;
            final String fDist = district;
            final String fSub = subdistrict;
            final String fPost = postal;

            runOnUiThread(() -> {
                isFetchingGps = false;
                resetGpsButtonState();
                if (activeSheetBinding == null) return;
                if (!fFull.isEmpty()) activeSheetBinding.etAddrFull.setText(fFull);
                if (!fProv.isEmpty()) activeSheetBinding.etAddrProvince.setText(fProv);
                if (!fCity.isEmpty()) activeSheetBinding.etAddrCity.setText(fCity);
                if (!fDist.isEmpty()) activeSheetBinding.etAddrDistrict.setText(fDist);
                if (!fSub.isEmpty()) activeSheetBinding.etAddrSubdistrict.setText(fSub);
                if (!fPost.isEmpty()) activeSheetBinding.etAddrPostalCode.setText(fPost);
                Toast.makeText(this, "Lokasi GPS berhasil diterapkan!", Toast.LENGTH_SHORT).show();
            });
        });
    }

    private void onGpsFailed(String message) {
        isFetchingGps = false;
        resetGpsButtonState();
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    private void resetGpsButtonState() {
        if (activeSheetBinding != null) {
            activeSheetBinding.btnUseGpsLocation.setEnabled(true);
            activeSheetBinding.btnUseGpsLocation.setText("Gunakan Lokasi GPS Otomatis");
        }
    }

    private static String textOf(android.widget.EditText et) {
        return et != null && et.getText() != null ? et.getText().toString().trim() : "";
    }

    private static String safeStr(String s) {
        return s != null ? s.trim() : "";
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        geoExecutor.shutdownNow();
        binding = null;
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
            StringBuilder sub = new StringBuilder(a.getPhone() + " • " + a.getFullAddress());
            if (!TextUtils.isEmpty(a.getLandmark())) {
                sub.append("\nPatokan: ").append(a.getLandmark());
            }
            if (a.getLatitude() != 0 || a.getLongitude() != 0) {
                sub.append(String.format(Locale.US, " (%.4f, %.4f)", a.getLatitude(), a.getLongitude()));
            }
            holder.t2.setText(sub.toString());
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
