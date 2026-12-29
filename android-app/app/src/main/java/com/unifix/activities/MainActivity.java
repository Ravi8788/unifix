package com.unifix.activities;

import android.content.res.Configuration;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.splashscreen.SplashScreen;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import androidx.navigation.fragment.NavHostFragment;
import androidx.navigation.ui.NavigationUI;

import com.google.android.material.bottomnavigation.BottomNavigationView;
import com.unifix.R;
import com.unifix.databinding.ActivityMainBinding;
import com.unifix.utils.ThemePreferences;

public final class MainActivity extends AppCompatActivity {
    private ActivityMainBinding binding;
    private int selectedTabId = View.NO_ID;
    private int activeGraphId = View.NO_ID;
    private int systemTopInset;
    private boolean syncingBottomNavigation;
    private boolean bottomNavigationAvailable;
    private boolean keyboardVisible;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemePreferences.apply(this);
        SplashScreen.installSplashScreen(this);
        setTheme(R.style.Theme_UniFix);
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        int bottomNavigationMinimumHeight = binding.bottomNavigation.getMinimumHeight();
        ViewCompat.setOnApplyWindowInsetsListener(
                binding.bottomNavigation,
                (view, windowInsets) -> {
                    int navigationBarInset = windowInsets.getInsets(
                            WindowInsetsCompat.Type.navigationBars()).bottom;
                    view.setPadding(
                            view.getPaddingLeft(),
                            view.getPaddingTop(),
                            view.getPaddingRight(),
                            navigationBarInset);
                    view.setMinimumHeight(bottomNavigationMinimumHeight + navigationBarInset);
                    return WindowInsetsCompat.CONSUMED;
                });
        NavHostFragment navHost = (NavHostFragment) getSupportFragmentManager()
                .findFragmentById(R.id.nav_host_fragment);
        if (navHost == null) {
            throw new IllegalStateException("The main navigation host is missing.");
        }

        NavController navController = navHost.getNavController();
        binding.bottomNavigation.setOnItemSelectedListener(item -> {
            if (syncingBottomNavigation) {
                return false;
            }
            boolean navigated = NavigationUI.onNavDestinationSelected(item, navController);
            if (navigated) {
                selectedTabId = item.getItemId();
            }
            return navigated;
        });
        binding.bottomNavigation.setOnItemReselectedListener(item -> {
            NavDestination current = navController.getCurrentDestination();
            if (current == null || current.getId() == item.getItemId()) {
                return;
            }
            if (!navController.popBackStack(item.getItemId(), false)) {
                NavigationUI.onNavDestinationSelected(item, navController);
            }
        });
        navController.addOnDestinationChangedListener(
                (controller, destination, arguments) -> {
                    updateBottomNavigation(controller, destination);
                    applyScreenTopInset(systemTopInset);
                });
        WindowInsetsControllerCompat insetsController =
                new WindowInsetsControllerCompat(getWindow(), binding.getRoot());
        boolean lightSystemBarIcons = (getResources().getConfiguration().uiMode
                & Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_YES;
        insetsController.setAppearanceLightStatusBars(lightSystemBarIcons);
        insetsController.setAppearanceLightNavigationBars(lightSystemBarIcons);
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (view, windowInsets) -> {
            Insets systemInsets = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            Insets imeInsets = windowInsets.getInsets(WindowInsetsCompat.Type.ime());
            keyboardVisible = windowInsets.isVisible(WindowInsetsCompat.Type.ime());
            updateBottomNavigationVisibility();
            view.setPadding(
                    systemInsets.left,
                    0,
                    systemInsets.right,
                    keyboardVisible ? imeInsets.bottom : 0);
            applyScreenTopInset(systemInsets.top);
            return windowInsets;
        });
    }

    private void applyScreenTopInset(int topInset) {
        systemTopInset = topInset;
        if (binding != null) {
            binding.navHostFragment.setPadding(0, topInset, 0, 0);
        }
    }

    private void updateBottomNavigation(
            NavController controller,
            NavDestination destination
    ) {
        int graphId = graphForDestination(destination);
        int menuId = menuForGraph(graphId);
        if (menuId == 0) {
            bottomNavigationAvailable = false;
            updateBottomNavigationVisibility();
            activeGraphId = graphId;
            return;
        }
        bottomNavigationAvailable = true;
        updateBottomNavigationVisibility();
        if (activeGraphId != graphId) {
            binding.bottomNavigation.getMenu().clear();
            getMenuInflater().inflate(menuId, binding.bottomNavigation.getMenu());
            binding.bottomNavigation.getMenu().setGroupCheckable(0, true, true);
            activeGraphId = graphId;
            selectedTabId = startDestinationForGraph(graphId);
        }
        if (binding.bottomNavigation.getMenu().findItem(destination.getId()) != null) {
            selectedTabId = destination.getId();
        }
        binding.bottomNavigation.setLabelVisibilityMode(
                BottomNavigationView.LABEL_VISIBILITY_LABELED);
        syncingBottomNavigation = true;
        try {
            android.view.Menu menu = binding.bottomNavigation.getMenu();
            if (selectedTabId != View.NO_ID
                    && binding.bottomNavigation.getSelectedItemId() != selectedTabId
                    && menu.findItem(selectedTabId) != null) {
                binding.bottomNavigation.setSelectedItemId(selectedTabId);
            }
            if (selectedTabId != View.NO_ID) {
                android.view.MenuItem selectedItem = menu.findItem(selectedTabId);
                if (selectedItem != null) {
                    selectedItem.setChecked(true);
                }
            }
        } finally {
            syncingBottomNavigation = false;
        }
        configureBottomNavigationLabels(binding.bottomNavigation);
        binding.bottomNavigation.requestLayout();
    }

    private void configureBottomNavigationLabels(View view) {
        if (view instanceof TextView) {
            TextView label = (TextView) view;
            label.setSingleLine(true);
            label.setLetterSpacing(0f);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                configureBottomNavigationLabels(group.getChildAt(index));
            }
        }
    }

    private void updateBottomNavigationVisibility() {
        binding.bottomNavigation.setVisibility(
                bottomNavigationAvailable && !keyboardVisible ? View.VISIBLE : View.GONE);
    }

    private static int menuForGraph(int graphId) {
        if (graphId == R.id.nav_graph_student) {
            return R.menu.menu_student_bottom;
        }
        if (graphId == R.id.nav_graph_admin) {
            return R.menu.menu_admin_bottom;
        }
        if (graphId == R.id.nav_graph_staff) {
            return R.menu.menu_staff_bottom;
        }
        return 0;
    }

    private static int graphForDestination(NavDestination destination) {
        NavDestination parent = destination.getParent();
        while (parent != null) {
            if (menuForGraph(parent.getId()) != 0) {
                return parent.getId();
            }
            parent = parent.getParent();
        }
        return View.NO_ID;
    }

    private static int startDestinationForGraph(int graphId) {
        if (graphId == R.id.nav_graph_student) {
            return R.id.studentHome;
        }
        if (graphId == R.id.nav_graph_admin) {
            return R.id.adminDashboard;
        }
        if (graphId == R.id.nav_graph_staff) {
            return R.id.staffDashboard;
        }
        return View.NO_ID;
    }
}
