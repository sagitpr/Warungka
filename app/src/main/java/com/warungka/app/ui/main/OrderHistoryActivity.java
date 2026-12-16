package com.warungka.app.ui.main;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.warungka.app.R;
import com.warungka.app.databinding.ActivityOrderHistoryBinding;

public class OrderHistoryActivity extends AppCompatActivity {

    private ActivityOrderHistoryBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityOrderHistoryBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        binding.btnBackHistory.setOnClickListener(v -> finish());

        if (savedInstanceState == null) {
            getSupportFragmentManager()
                    .beginTransaction()
                    .replace(R.id.historyFragmentContainer, new OrderHistoryFragment())
                    .commit();
        }
    }
}
