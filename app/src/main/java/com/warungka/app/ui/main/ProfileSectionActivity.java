package com.warungka.app.ui.main;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.warungka.app.databinding.ActivityProfileSectionBinding;

public class ProfileSectionActivity extends AppCompatActivity {

    public static final String EXTRA_TITLE = "extra_title";
    public static final String EXTRA_HEADING = "extra_heading";
    public static final String EXTRA_DESC = "extra_desc";

    public static void start(Context context, String title, String heading, String description) {
        Intent intent = new Intent(context, ProfileSectionActivity.class);
        intent.putExtra(EXTRA_TITLE, title);
        intent.putExtra(EXTRA_HEADING, heading);
        intent.putExtra(EXTRA_DESC, description);
        context.startActivity(intent);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        ActivityProfileSectionBinding binding = ActivityProfileSectionBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        String title = getIntent().getStringExtra(EXTRA_TITLE);
        String heading = getIntent().getStringExtra(EXTRA_HEADING);
        String desc = getIntent().getStringExtra(EXTRA_DESC);

        binding.tvSectionTitle.setText(title != null ? title : "Detail");
        binding.tvSectionHeading.setText(heading != null ? heading : "");
        binding.tvSectionDescription.setText(desc != null ? desc : "");
        binding.btnBackSection.setOnClickListener(v -> finish());
    }
}
