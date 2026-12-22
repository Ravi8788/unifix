package com.unifix.services;

import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import androidx.navigation.NavOptions;
import androidx.navigation.fragment.NavHostFragment;

import com.unifix.R;
import com.unifix.models.User;

public final class AuthNavigator {
    private AuthNavigator() {
    }

    public static void openRoleDashboard(@NonNull Fragment fragment, @NonNull User user) {
        UserSession.setCurrentUser(user);
        int graphId;
        switch (user.getRole()) {
            case User.ROLE_STUDENT:
                graphId = R.id.nav_graph_student;
                break;
            case User.ROLE_ADMIN:
                graphId = R.id.nav_graph_admin;
                break;
            case User.ROLE_STAFF:
                graphId = R.id.nav_graph_staff;
                break;
            default:
                throw new IllegalArgumentException("Unsupported account role.");
        }
        NavOptions options = new NavOptions.Builder()
                .setPopUpTo(R.id.splashFragment, true)
                .build();
        NavHostFragment.findNavController(fragment).navigate(graphId, null, options);
    }

    public static void openLogin(@NonNull Fragment fragment, String message) {
        NavController controller = NavHostFragment.findNavController(fragment);
        Bundle arguments = new Bundle();
        if (message != null) {
            arguments.putString("feedback", message);
        }
        NavDestination destination = controller.getCurrentDestination();
        NavDestination parent = destination == null ? null : destination.getParent();
        if (parent != null && isRoleGraph(parent.getId())) {
            controller.setGraph(R.navigation.nav_graph, arguments);
            return;
        }
        NavOptions options = new NavOptions.Builder()
                .setPopUpTo(R.id.splashFragment, true)
                .build();
        controller.navigate(R.id.loginFragment, arguments, options);
    }

    private static boolean isRoleGraph(int graphId) {
        return graphId == R.id.nav_graph_student
                || graphId == R.id.nav_graph_admin
                || graphId == R.id.nav_graph_staff;
    }

    public static void openCompleteProfile(@NonNull Fragment fragment, Bundle arguments) {
        NavController controller = NavHostFragment.findNavController(fragment);
        controller.navigate(R.id.completeProfileFragment, arguments);
    }
}
