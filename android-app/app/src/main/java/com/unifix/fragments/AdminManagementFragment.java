package com.unifix.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.unifix.R;
import com.unifix.databinding.FragmentAdminManagementBinding;
import com.unifix.models.User;
import com.unifix.services.AuthNavigator;
import com.unifix.services.UserSession;

public final class AdminManagementFragment extends Fragment {
    private FragmentAdminManagementBinding binding;

    public AdminManagementFragment() {
        super(R.layout.fragment_admin_management);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentAdminManagementBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        User user = UserSession.getCurrentUser();
        if (user == null || !User.ROLE_ADMIN.equals(user.getRole()) || !user.getIsActive()) {
            AuthNavigator.openLogin(this, getString(R.string.staff_admin_required));
            return;
        }
        binding.toolbar.getRoot().setTitle(R.string.nav_management);
        binding.toolbar.getRoot().setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_notifications) {
                NavHostFragment.findNavController(this).navigate(R.id.adminNotifications);
                return true;
            }
            return false;
        });
        binding.staffManagementButton.setOnClickListener(ignored ->
                NavHostFragment.findNavController(this)
                        .navigate(R.id.action_adminManagement_to_staffManagement));
        binding.studentManagementButton.setOnClickListener(ignored ->
                NavHostFragment.findNavController(this)
                        .navigate(R.id.action_adminManagement_to_studentManagement));
        binding.categoriesButton.setOnClickListener(ignored ->
                NavHostFragment.findNavController(this)
                        .navigate(R.id.action_adminManagement_to_adminCategories));
        binding.itemCategoriesButton.setOnClickListener(ignored ->
                NavHostFragment.findNavController(this)
                        .navigate(R.id.action_adminManagement_to_adminItemCategories));
        binding.locationsButton.setOnClickListener(ignored ->
                NavHostFragment.findNavController(this)
                        .navigate(R.id.action_adminManagement_to_adminLocations));
        binding.reportsButton.setOnClickListener(ignored ->
                NavHostFragment.findNavController(this)
                        .navigate(R.id.action_adminManagement_to_adminReports));
        binding.feedbackButton.setOnClickListener(ignored ->
                NavHostFragment.findNavController(this)
                        .navigate(R.id.action_adminManagement_to_adminFeedback));
        binding.lostFoundManagementButton.setOnClickListener(ignored ->
                NavHostFragment.findNavController(this)
                        .navigate(R.id.action_adminManagement_to_adminLostFound));
    }

    @Override
    public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }
}
