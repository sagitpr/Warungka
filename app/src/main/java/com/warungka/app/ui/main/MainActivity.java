package com.warungka.app.ui.main;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.View;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;

import com.warungka.app.R;
import com.warungka.app.databinding.ActivityMainBinding;
import com.warungka.app.utils.LiquidGlassAnimator;

public class MainActivity extends AppCompatActivity {

    public static final String EXTRA_INITIAL_TAB = "extra_initial_tab";
    public static final String EXTRA_INITIAL_VIDEO_ID = "extra_initial_video_id";

    private ActivityMainBinding binding;
    private int currentTab = 0;
    private int statusBarHeight = 0;
    private String pendingInitialVideoId = null;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setupWindowInsets();
        setupFloatingNavbar();

        int initialTab = getIntent() != null ? getIntent().getIntExtra(EXTRA_INITIAL_TAB, 0) : 0;
        pendingInitialVideoId = getIntent() != null ? getIntent().getStringExtra(EXTRA_INITIAL_VIDEO_ID) : null;
        if (savedInstanceState == null) {
            currentTab = initialTab;
            binding.floatingNavbar.setSelectedTab(initialTab, false);
            showTabFragment(initialTab, false);
            updateStatusBarAppearance(initialTab);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        if (intent != null) {
            pendingInitialVideoId = intent.getStringExtra(EXTRA_INITIAL_VIDEO_ID);
            if (intent.hasExtra(EXTRA_INITIAL_TAB)) {
                int tab = intent.getIntExtra(EXTRA_INITIAL_TAB, 0);
                navigateToTab(tab);
            }
            if (pendingInitialVideoId != null && !pendingInitialVideoId.isEmpty()) {
                Fragment f = getSupportFragmentManager().findFragmentByTag("tab_1");
                if (f instanceof VideoFragment) {
                    ((VideoFragment) f).focusVideoById(pendingInitialVideoId);
                    pendingInitialVideoId = null;
                }
            }
        }
    }

    private void setupWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, windowInsets) -> {
            Insets statusInsets = windowInsets.getInsets(WindowInsetsCompat.Type.statusBars());
            Insets navInsets = windowInsets.getInsets(WindowInsetsCompat.Type.navigationBars());

            statusBarHeight = statusInsets.top;

            // Dock standard Android bottom navbar flush to bottom, padding for system navigation bar
            float density = getResources().getDisplayMetrics().density;
            int baseHeightPx = (int) (64f * density);
            binding.floatingNavbar.setPadding(0, 0, 0, navInsets.bottom);
            android.view.ViewGroup.LayoutParams lp = binding.floatingNavbar.getLayoutParams();
            lp.height = baseHeightPx + navInsets.bottom;
            binding.floatingNavbar.setLayoutParams(lp);

            // Home (0), Video (1), and Profile green header (3) bleed behind status bar
            boolean isFullBleed = (currentTab == 0 || currentTab == 1 || currentTab == 3);
            binding.fragmentContainer.setPadding(0, isFullBleed ? 0 : statusBarHeight, 0, 0);

            return windowInsets;
        });
    }

    private void setupFloatingNavbar() {
        binding.floatingNavbar.setOnTabSelectedListener(this::switchTab);
    }

    public void navigateToTab(int tabIndex) {
        binding.floatingNavbar.setSelectedTab(tabIndex, true);
        switchTab(tabIndex);
    }

    private void switchTab(int tabIndex) {
        if (currentTab == tabIndex) return;
        currentTab = tabIndex;

        boolean isFullBleed = (tabIndex == 0 || tabIndex == 1 || tabIndex == 3);
        binding.fragmentContainer.setPadding(0, isFullBleed ? 0 : statusBarHeight, 0, 0);
        updateStatusBarAppearance(tabIndex);
        showTabFragment(tabIndex, true);
    }

    private void updateStatusBarAppearance(int tabIndex) {
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (controller != null) {
            boolean useWhiteIcons = (tabIndex == 0 || tabIndex == 1 || tabIndex == 3);
            controller.setAppearanceLightStatusBars(!useWhiteIcons);
        }
    }

    private void showTabFragment(int tabIndex, boolean animateWaterDrop) {
        FragmentManager fm = getSupportFragmentManager();
        FragmentTransaction transaction = fm.beginTransaction();

        String targetTag = "tab_" + tabIndex;
        for (int i = 0; i < 4; i++) {
            Fragment existing = fm.findFragmentByTag("tab_" + i);
            if (existing != null && i != tabIndex) {
                transaction.hide(existing);
            }
        }

        Fragment target = fm.findFragmentByTag(targetTag);
        if (target == null) {
            target = createFragmentForTab(tabIndex);
            transaction.add(R.id.fragmentContainer, target, targetTag);
        } else {
            transaction.show(target);
        }

        if (animateWaterDrop) {
            View navbar = binding.floatingNavbar;
            float tabWidth = navbar.getWidth() / 4f;
            int originX = (int) (navbar.getX() + (tabIndex + 0.5f) * tabWidth);
            int originY = binding.fragmentContainer.getHeight();
            LiquidGlassAnimator.playWaterDropReveal(binding.fragmentContainer, originX, originY);
        }

        transaction.commitNow();
        if (tabIndex == 1 && pendingInitialVideoId != null && !pendingInitialVideoId.isEmpty()) {
            Fragment f = fm.findFragmentByTag("tab_1");
            if (f instanceof VideoFragment) {
                ((VideoFragment) f).focusVideoById(pendingInitialVideoId);
                pendingInitialVideoId = null;
            }
        }
    }

    private Fragment createFragmentForTab(int tabIndex) {
        switch (tabIndex) {
            case 1:
                return new VideoFragment();
            case 2:
                return new VoucherFragment();
            case 3:
                return new ProfileFragment();
            case 0:
            default:
                return new HomeFragment();
        }
    }
}
