package com.warungka.app.ui.main;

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
import androidx.fragment.app.FragmentTransaction;

import com.warungka.app.R;
import com.warungka.app.databinding.ActivityMainBinding;
import com.warungka.app.utils.LiquidGlassAnimator;

public class MainActivity extends AppCompatActivity {

    public static final String EXTRA_INITIAL_TAB = "extra_initial_tab";

    private ActivityMainBinding binding;
    private int currentTab = 0;
    private int statusBarHeight = 0;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        getWindow().setStatusBarColor(Color.TRANSPARENT);

        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());

        setupWindowInsets();

        if (savedInstanceState == null) {
            loadFragment(new HomeFragment(), false, 0);
            updateStatusBarAppearance(0);
        }

        setupFloatingNavbar();

        int initialTab = getIntent().getIntExtra(EXTRA_INITIAL_TAB, 0);
        if (initialTab > 0) {
            navigateToTab(initialTab);
        }
    }

    private void setupWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (v, windowInsets) -> {
            Insets statusInsets = windowInsets.getInsets(WindowInsetsCompat.Type.statusBars());
            Insets navInsets = windowInsets.getInsets(WindowInsetsCompat.Type.navigationBars());

            statusBarHeight = statusInsets.top;

            // Keep Floating Liquid Glass Navbar above gesture/system navigation bar
            float density = getResources().getDisplayMetrics().density;
            android.view.ViewGroup.MarginLayoutParams lp =
                    (android.view.ViewGroup.MarginLayoutParams) binding.floatingNavbar.getLayoutParams();
            lp.bottomMargin = (int) (12f * density) + navInsets.bottom;
            binding.floatingNavbar.setLayoutParams(lp);

            // Home (0), Video (2), and Profile green header (4) bleed behind status bar
            boolean isFullBleed = (currentTab == 0 || currentTab == 2 || currentTab == 4);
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

        boolean isFullBleed = (tabIndex == 0 || tabIndex == 2 || tabIndex == 4);
        binding.fragmentContainer.setPadding(0, isFullBleed ? 0 : statusBarHeight, 0, 0);
        updateStatusBarAppearance(tabIndex);

        Fragment target;
        switch (tabIndex) {
            case 1:
                target = new TerdekatFragment();
                break;
            case 2:
                target = new VideoFragment();
                break;
            case 3:
                target = new VoucherFragment();
                break;
            case 4:
                target = new ProfileFragment();
                break;
            case 0:
            default:
                target = new HomeFragment();
                break;
        }

        loadFragment(target, true, tabIndex);
    }

    private void updateStatusBarAppearance(int tabIndex) {
        WindowInsetsControllerCompat controller =
                WindowCompat.getInsetsController(getWindow(), getWindow().getDecorView());
        if (controller != null) {
            // Dark background on Home banner (0), Video (2), and Profile green header (4) -> white status icons
            boolean useWhiteIcons = (tabIndex == 0 || tabIndex == 2 || tabIndex == 4);
            controller.setAppearanceLightStatusBars(!useWhiteIcons);
        }
    }

    public void loadFragment(Fragment fragment, boolean animateWaterDrop, int tabIndex) {
        FragmentTransaction transaction = getSupportFragmentManager().beginTransaction();
        transaction.replace(R.id.fragmentContainer, fragment);
        transaction.commit();

        if (animateWaterDrop) {
            View navbar = binding.floatingNavbar;
            float tabWidth = navbar.getWidth() / 5f;
            int originX = (int) (navbar.getX() + (tabIndex + 0.5f) * tabWidth);
            int originY = binding.fragmentContainer.getHeight();
            LiquidGlassAnimator.playWaterDropReveal(binding.fragmentContainer, originX, originY);
        }
    }
}
