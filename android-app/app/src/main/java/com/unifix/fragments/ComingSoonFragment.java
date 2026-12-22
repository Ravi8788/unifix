package com.unifix.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.unifix.R;
import com.unifix.databinding.FragmentFeaturePlaceholderBinding;

public final class ComingSoonFragment extends Fragment {
    private FragmentFeaturePlaceholderBinding binding;

    public ComingSoonFragment() {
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
        binding.title.setText(R.string.nav_lost_found);
        binding.description.setText(R.string.lost_found_coming_soon);
        binding.profileButton.setVisibility(View.GONE);
        binding.staffManagementButton.setVisibility(View.GONE);
    }

    @Override
    public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }
}
