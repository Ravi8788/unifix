package com.unifix.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.NavController;
import androidx.navigation.fragment.NavHostFragment;

import com.unifix.R;
import com.unifix.databinding.FragmentComplaintSubmittedBinding;

public final class ComplaintSubmittedFragment extends Fragment {
    private FragmentComplaintSubmittedBinding binding;

    public ComplaintSubmittedFragment() {
        super(R.layout.fragment_complaint_submitted);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentComplaintSubmittedBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        Bundle arguments = getArguments();
        String complaintId = arguments == null ? null : arguments.getString("complaintId");
        String reference = arguments == null ? null : arguments.getString("complaintReference");
        String title = arguments == null ? null : arguments.getString("complaintTitle");
        String status = arguments == null ? null : arguments.getString("complaintStatus");
        binding.complaintReference.setText(
                getString(R.string.complaint_reference_format, reference == null ? "" : reference));
        binding.complaintTitle.setText(title == null || title.isEmpty()
                ? getString(R.string.complaint_success_title)
                : title);
        binding.complaintStatus.setText(status == null
                ? getString(R.string.status_submitted)
                : getString(R.string.status_submitted));
        binding.viewComplaintButton.setOnClickListener(ignored -> {
            if (complaintId == null) {
                return;
            }
            Bundle detailArguments = new Bundle();
            detailArguments.putString("complaintId", complaintId);
            NavHostFragment.findNavController(this)
                    .navigate(R.id.complaintDetail, detailArguments);
        });
        binding.dashboardButton.setOnClickListener(ignored -> {
            NavController controller = NavHostFragment.findNavController(this);
            controller.popBackStack(R.id.studentHome, false);
        });
    }

    @Override
    public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }
}
