package com.unifix.activities;

import android.content.res.Configuration;
import android.os.Bundle;
import android.view.View;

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
    private boolean syncingBottomNavigation;
    private boolean bottomNavigationAvailable;
    private boolean keyboardVisible;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        ThemePreferences.apply(this);
        SplashScreen.installSplashScreen(this);
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        NavHostFragment navHost = (NavHostFragment) getSupportFragmentManager()
                .findFragmentById(R.id.nav_host_fragment);
        if (navHost == null) {
            throw new IllegalStateException("The main navigation host is missing.");
        }
        NavController navController = navHost.getNavController();
        binding.bottomNavigation.setOnItemSelectedListener(item -> {
            if (syncingBottomNavigation) {
                return true;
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
                (controller, destination, arguments) -> updateBottomNavigation(
                        controller,
                        destination));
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
                    systemInsets.top,
                    systemInsets.right,
                    Math.max(systemInsets.bottom, imeInsets.bottom));
            return windowInsets;
        });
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
            activeGraphId = graphId;
            selectedTabId = startDestinationForGraph(graphId);
        }
        if (binding.bottomNavigation.getMenu().findItem(destination.getId()) != null) {
            selectedTabId = destination.getId();
        }
        syncingBottomNavigation = true;
        try {
            binding.bottomNavigation.setLabelVisibilityMode(
                    BottomNavigationView.LABEL_VISIBILITY_LABELED);
            if (selectedTabId != View.NO_ID
                    && binding.bottomNavigation.getSelectedItemId() != selectedTabId
                    && binding.bottomNavigation.getMenu().findItem(selectedTabId) != null) {
                binding.bottomNavigation.setSelectedItemId(selectedTabId);
            }
        } finally {
            syncingBottomNavigation = false;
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
