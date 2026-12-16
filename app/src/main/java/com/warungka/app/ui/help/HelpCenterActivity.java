package com.warungka.app.ui.help;

import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.bumptech.glide.Glide;
import com.warungka.app.R;
import com.warungka.app.databinding.ActivityHelpCenterBinding;
import com.warungka.app.utils.LiquidGlassAnimator;

public class HelpCenterActivity extends AppCompatActivity {

    private ActivityHelpCenterBinding binding;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityHelpCenterBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        Glide.with(this)
                .load("file:///android_asset/images/ic_logo_warungka.png")
                .error(R.drawable.ic_logo_warungka)
                .into(binding.imgHelpLogo);

        LiquidGlassAnimator.attachGlassFocusEffect(binding.etSearchHelp, binding.containerSearchHelp);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnLiveChat);
        LiquidGlassAnimator.attachLiquidPressEffect(binding.btnWhatsapp);

        binding.btnBackHelp.setOnClickListener(v -> finish());
        binding.btnLiveChat.setOnClickListener(v ->
                Toast.makeText(this, "Menghubungkan ke Live Chat WarungKa...", Toast.LENGTH_SHORT).show());
        binding.btnWhatsapp.setOnClickListener(v ->
                Toast.makeText(this, "Membuka WhatsApp Dukungan WarungKa...", Toast.LENGTH_SHORT).show());
        binding.tvReportOrder.setOnClickListener(v ->
                Toast.makeText(this, "Formulir kendala pesanan akan segera dibuka", Toast.LENGTH_SHORT).show());
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        binding = null;
    }
}
