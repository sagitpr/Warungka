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
        binding.btnDailyCheckIn.setOnClickListener(v -> {
            int updated = repository.dailyCheckInCoins();
            binding.tvCoinTotal.setText(updated + " Koin");
            binding.btnDailyCheckIn.setEnabled(false);
            binding.btnDailyCheckIn.setText("Check-in Hari Ini Selesai ✓");
            Toast.makeText(this, "+50 Koin Kriya ditambahkan!", Toast.LENGTH_SHORT).show();
        });

        binding.tvCoinTotal.setText(repository.getKoinKriya() + " Koin");
    }
}
