package com.warungka.app.ui.main;

import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.warungka.app.R;
import com.warungka.app.databinding.ActivitySecurityPinBinding;
import com.warungka.app.databinding.DialogPinSetupBinding;
import com.warungka.app.domain.InputValidator;
import com.warungka.app.model.LoginDevice;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.utils.LiquidGlassAnimator;
import com.warungka.app.utils.SessionManager;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class SecurityPinActivity extends AppCompatActivity {

    private ActivitySecurityPinBinding binding;
    private SessionManager sessionManager;
    private WarungKaRepository repository;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySecurityPinBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        sessionManager = new SessionManager(this);
        repository = WarungKaRepository.getInstance(this);

        binding.btnBackSecurity.setOnClickListener(v -> finish());
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnSetPin);

        binding.switchBiometric.setChecked(sessionManager.isBiometricEnabled());
        binding.switchBiometric.setOnCheckedChangeListener((b, checked) -> {
            sessionManager.setBiometricEnabled(checked);
            Toast.makeText(this, checked
                    ? "Login biometrik diaktifkan"
                    : "Login biometrik dimatikan", Toast.LENGTH_SHORT).show();
        });

        binding.btnSetPin.setOnClickListener(v -> showPinDialog());
        binding.rowChangePassword.setOnClickListener(v -> showChangePasswordDialog());

        populateDevices();
        updatePinStatus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        updatePinStatus();
    }

    private boolean hasPin() {
        return sessionManager.hasSaldoPin();
    }

    private void updatePinStatus() {
        boolean hasPin = hasPin();
        binding.tvPinStatus.setText(hasPin
                ? "PIN 6 digit aktif. Digunakan untuk konfirmasi pembayaran dengan Saldo WarungKa."
                : "Belum ada PIN. Buat PIN 6 digit agar Saldo WarungKa aman saat checkout.");
        binding.btnSetPin.setText(hasPin ? "Ubah PIN Saldo" : "Atur PIN Saldo");
    }

    private void showPinDialog() {
        DialogPinSetupBinding dialogBinding = DialogPinSetupBinding.inflate(getLayoutInflater());
        boolean hasPin = hasPin();
        dialogBinding.etCurrentPin.setVisibility(hasPin ? View.VISIBLE : View.GONE);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(hasPin ? "Ubah PIN Saldo" : "Atur PIN Saldo")
                .setView(dialogBinding.getRoot())
                .setPositiveButton("Simpan", null)
                .setNegativeButton("Batal", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String current = dialogBinding.etCurrentPin.getText().toString().trim();
                    String newPin = dialogBinding.etNewPin.getText().toString().trim();
                    String confirm = dialogBinding.etConfirmPin.getText().toString().trim();

                    String error = null;
                    if (hasPin && !sessionManager.verifySaldoPin(current)) {
                        error = "PIN saat ini salah";
                    } else if (!InputValidator.isValidPin(newPin)) {
                        error = "PIN harus tepat 6 digit angka";
                    } else if (!newPin.equals(confirm)) {
                        error = "Konfirmasi PIN tidak sama";
                    }

                    if (error != null) {
                        dialogBinding.tvPinError.setText(error);
                        dialogBinding.tvPinError.setVisibility(View.VISIBLE);
                        return;
                    }

                    sessionManager.setSaldoPin(newPin);
                    updatePinStatus();
                    Toast.makeText(this, "PIN Saldo berhasil disimpan", Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                }));
        dialog.show();
    }

    private void showChangePasswordDialog() {
        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (22 * getResources().getDisplayMetrics().density);
        layout.setPadding(pad, pad / 2, pad, 0);

        EditText etOld = new EditText(this);
        etOld.setHint("Kata sandi saat ini");
        etOld.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        EditText etNew = new EditText(this);
        etNew.setHint("Kata sandi baru (min. 6 karakter)");
        etNew.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);

        layout.addView(etOld);
        layout.addView(etNew);

        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Ubah Kata Sandi")
                .setView(layout)
                .setPositiveButton("Simpan", null)
                .setNegativeButton("Batal", null)
                .create();

        dialog.setOnShowListener(d -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> {
                    String oldPass = etOld.getText().toString().trim();
                    String newPass = etNew.getText().toString().trim();
                    if (sessionManager.hasPasswordHash() && !sessionManager.verifyPassword(oldPass)) {
                        etOld.setError("Kata sandi saat ini tidak cocok");
                        return;
                    }
                    if (!sessionManager.hasPasswordHash() && TextUtils.isEmpty(oldPass)) {
                        etOld.setError("Masukkan kata sandi saat ini");
                        return;
                    }
                    if (!InputValidator.isValidPassword(newPass)) {
                        etNew.setError("Minimal 6 karakter");
                        return;
                    }
                    sessionManager.setPassword(newPass);
                    Toast.makeText(this, "Kata sandi berhasil diperbarui & dienkripsi", Toast.LENGTH_SHORT).show();
                    dialog.dismiss();
                }));
        dialog.show();
    }

    private void populateDevices() {
        binding.layoutLoginDevices.removeAllViews();
        List<LoginDevice> devices = repository.getLoginDevices();
        SimpleDateFormat fmt = new SimpleDateFormat("dd MMM yyyy, HH:mm", new Locale("in", "ID"));
        for (LoginDevice d : devices) {
            String subtitle = (d.current ? "Aktif sekarang • " : "Terakhir aktif " + fmt.format(new Date(d.lastActiveAt)) + " • ")
                    + d.osVersion;
            addDeviceRow(d.deviceName, subtitle, d.current);
        }
    }

    private void addDeviceRow(String title, String subtitle, boolean current) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.VERTICAL);
        int padH = (int) (16 * getResources().getDisplayMetrics().density);
        int padV = (int) (12 * getResources().getDisplayMetrics().density);
        row.setPadding(padH, padV, padH, padV);

        LinearLayout titleRow = new LinearLayout(this);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);

        TextView name = new TextView(this);
        name.setText(title);
        name.setTextSize(13.5f);
        name.setTextColor(getColor(R.color.charcoal_text));
        name.setTypeface(name.getTypeface(), android.graphics.Typeface.BOLD);
        titleRow.addView(name);

        if (current) {
            TextView badge = new TextView(this);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
            lp.setMarginStart((int) (8 * getResources().getDisplayMetrics().density));
            badge.setLayoutParams(lp);
            badge.setText("Perangkat ini");
            badge.setTextSize(9.5f);
            badge.setTextColor(getColor(R.color.surface_white));
            badge.setBackgroundResource(R.drawable.bg_badge_light);
            badge.setBackgroundTintList(android.content.res.ColorStateList.valueOf(getColor(R.color.emerald_primary)));
            badge.setPadding(10, 3, 10, 3);
            titleRow.addView(badge);
        }

        TextView sub = new TextView(this);
        sub.setText(subtitle);
        sub.setTextSize(11.5f);
        sub.setTextColor(getColor(R.color.gray_muted));
        sub.setPadding(0, 3, 0, 0);

        View divider = new View(this);
        divider.setLayoutParams(new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 1));
        divider.setBackgroundColor(0xFFEEEEEE);

        row.addView(titleRow);
        row.addView(sub);

        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        wrapper.addView(row);
        wrapper.addView(divider);
        binding.layoutLoginDevices.addView(wrapper);
    }
}
