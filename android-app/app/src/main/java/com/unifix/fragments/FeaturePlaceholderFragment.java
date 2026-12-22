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
import com.unifix.databinding.FragmentFeaturePlaceholderBinding;

public final class FeaturePlaceholderFragment extends Fragment {
    private FragmentFeaturePlaceholderBinding binding;

    public FeaturePlaceholderFragment() {
        super(R.layout.fragment_feature_placeholder);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentFeaturePlaceholderBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        Bundle arguments = getArguments();
        if (arguments != null) {
            String title = arguments.getString("screenTitle");
            if (title != null) {
                binding.title.setText(title);
                if (title.equals(getString(R.string.nav_home))
                        || title.equals(getString(R.string.nav_dashboard))) {
                    binding.profileButton.setVisibility(View.VISIBLE);
                    binding.profileButton.setOnClickListener(ignored -> openProfile());
                }
            }
        }
        if (NavHostFragment.findNavController(this).getCurrentDestination() != null
                && NavHostFragment.findNavController(this)
                        .getCurrentDestination()
                        .getId() == R.id.adminDashboard) {
            binding.staffManagementButton.setVisibility(View.VISIBLE);
            binding.staffManagementButton.setOnClickListener(ignored ->
                    NavHostFragment.findNavController(this)
                            .navigate(R.id.action_adminDashboard_to_staffManagement));
        }
    }

    private void openProfile() {
        int destinationId = NavHostFragment.findNavController(this)
                .getCurrentDestination()
                .getId();
        if (destinationId == R.id.studentHome) {
            NavHostFragment.findNavController(this)
                    .navigate(R.id.action_studentHome_to_studentProfile);
        } else if (destinationId == R.id.adminDashboard) {
            NavHostFragment.findNavController(this)
                    .navigate(R.id.action_adminDashboard_to_adminProfile);
        } else if (destinationId == R.id.staffDashboard) {
            NavHostFragment.findNavController(this)
                    .navigate(R.id.action_staffDashboard_to_staffProfile);
        }
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
    }
}
