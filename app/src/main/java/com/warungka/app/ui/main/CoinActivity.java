package com.warungka.app.ui.main;

import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.warungka.app.databinding.ActivityCoinBinding;
import com.warungka.app.repository.WarungKaRepository;
import com.warungka.app.utils.LiquidGlassAnimator;

public class CoinActivity extends AppCompatActivity {

    private ActivityCoinBinding binding;
    private WarungKaRepository repository;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityCoinBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        repository = WarungKaRepository.getInstance(this);

        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnBackCoin);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnDailyCheckIn);

        binding.btnBackCoin.setOnClickListener(v -> finish());
        refreshCheckInState();

        binding.btnDailyCheckIn.setOnClickListener(v -> {
            int updated = repository.dailyCheckInCoins();
            if (updated < 0) {
                Toast.makeText(this, "Anda sudah check-in hari ini!", Toast.LENGTH_SHORT).show();
                refreshCheckInState();
                return;
            }
            binding.tvCoinTotal.setText(updated + " Koin");
            refreshCheckInState();
            Toast.makeText(this, "+50 Koin Kriya ditambahkan!", Toast.LENGTH_SHORT).show();
        });

        binding.tvCoinTotal.setText(repository.getKoinKriya() + " Koin");
    }

    private void refreshCheckInState() {
        boolean done = repository.hasCheckedInToday();
        binding.btnDailyCheckIn.setEnabled(!done);
        binding.btnDailyCheckIn.setText(done ? "Check-in Hari Ini Selesai ✓" : "Check-in Harian (+50 Koin)");
    }
}
