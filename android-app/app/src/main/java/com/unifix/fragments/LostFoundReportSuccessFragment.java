package com.unifix.fragments;

import android.os.Bundle;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.unifix.R;
import com.unifix.databinding.FragmentLostFoundReportSuccessBinding;
import com.unifix.repositories.LostFoundRepository;

import java.util.ArrayList;
import java.util.List;

public final class LostFoundReportSuccessFragment extends Fragment {
    private static final String TAG = "LostFoundSuccess";
    private FragmentLostFoundReportSuccessBinding binding;
    private final LostFoundRepository repository = new LostFoundRepository();

    public LostFoundReportSuccessFragment() {
        super(R.layout.fragment_lost_found_report_success);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentLostFoundReportSuccessBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        Bundle arguments = requireArguments();
        binding.toolbar.getRoot().setTitle(R.string.lost_found_report_success_title);
        binding.toolbar.getRoot().setNavigationIcon(R.drawable.ic_arrow_back);
        binding.toolbar.getRoot().setNavigationOnClickListener(
                ignored -> NavHostFragment.findNavController(this).navigateUp());
        binding.successItemName.setText(arguments.getString("itemName", ""));
        binding.successCategory.setText(getString(
                R.string.lost_found_success_category,
                arguments.getString("categoryName", "")));
        binding.successLocation.setText(getString(
                R.string.lost_found_success_location,
                arguments.getString("locationName", "")));
        String reference = arguments.getString("reference", "");
        binding.successReference.setVisibility(reference.trim().isEmpty() ? View.GONE : View.VISIBLE);
        if (!reference.trim().isEmpty()) {
            binding.successReference.setText(getString(R.string.lost_found_reference, reference));
        }
        binding.successStatus.setText(R.string.lost_found_status_open);
        boolean found = "foundItems".equals(arguments.getString("itemKind"));
        binding.successHandoverNote.setVisibility(found ? View.VISIBLE : View.GONE);
        binding.successCustodyStatus.setVisibility(found ? View.VISIBLE : View.GONE);
        binding.successOfficeDetails.setVisibility(found ? View.VISIBLE : View.GONE);
        if (found) {
            binding.successHandoverNote.setText(R.string.lost_found_handover_instructions);
            binding.successCustodyStatus.setText(R.string.lost_found_custody_awaiting_handover);
            binding.successOfficeDetails.setText(R.string.lost_found_office_details_fallback);
            loadOfficeDetails();
        }
        binding.viewMyReport.setOnClickListener(ignored -> viewReport(arguments));
        binding.backToLostFound.setOnClickListener(ignored ->
                NavHostFragment.findNavController(this)
                        .navigate(R.id.action_lostFoundReportSuccess_to_studentLostFound));
    }

    private void loadOfficeDetails() {
        repository.getLostFoundSettings().addOnCompleteListener(requireActivity(), task -> {
            if (binding == null || !isAdded()) return;
            if (!task.isSuccessful() || task.getResult() == null) {
                if (task.getException() != null) {
                    Log.e(TAG, "Reading settings/lostFound failed", task.getException());
                } else {
                    Log.e(TAG, "Reading settings/lostFound returned no result.");
                }
                binding.successOfficeDetails.setText(
                        R.string.lost_found_office_details_unavailable);
                return;
            }
            if (!task.getResult().exists()) {
                binding.successOfficeDetails.setText(
                        R.string.lost_found_office_details_fallback);
                return;
            }
            List<String> details = new ArrayList<>();
            addSetting(details, getString(R.string.lost_found_office_name),
                    task.getResult().child("officeName").getValue(String.class));
            addSetting(details, getString(R.string.lost_found_office_location),
                    task.getResult().child("officeLocation").getValue(String.class));
            String instructions = task.getResult()
                    .child("handoverInstructions").getValue(String.class);
            if (instructions != null && !instructions.trim().isEmpty()) {
                details.add(instructions.trim());
            }
            binding.successOfficeDetails.setText(details.isEmpty()
                    ? getString(R.string.lost_found_office_details_fallback)
                    : android.text.TextUtils.join("\n", details));
        });
    }

    private void addSetting(List<String> details, String label, String value) {
        if (value != null && !value.trim().isEmpty()) {
            details.add(label + ": " + value.trim());
        }
    }

    private void viewReport(Bundle successArguments) {
        Bundle reportArguments = new Bundle();
        reportArguments.putString("itemId", successArguments.getString("itemId", ""));
        reportArguments.putString("itemKind", successArguments.getString("itemKind", ""));
        NavHostFragment.findNavController(this).navigate(
                R.id.action_lostFoundReportSuccess_to_lostFoundReportDetails,
                reportArguments);
    }

    @Override
    public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }
}
