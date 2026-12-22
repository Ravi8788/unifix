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
import com.unifix.constants.LostFoundArguments;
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
        Bundle arguments = getArguments();
        String itemId = arguments == null
                ? null : arguments.getString(LostFoundArguments.ITEM_ID);
        String itemKind = arguments == null
                ? null : arguments.getString(LostFoundArguments.ITEM_KIND);
        binding.toolbar.getRoot().setTitle(R.string.lost_found_report_success_title);
        binding.toolbar.getRoot().setNavigationIcon(R.drawable.ic_arrow_back);
        binding.toolbar.getRoot().setNavigationOnClickListener(
                ignored -> NavHostFragment.findNavController(this).navigateUp());
        binding.backToLostFound.setOnClickListener(ignored ->
                NavHostFragment.findNavController(this)
                        .navigate(R.id.action_lostFoundReportSuccess_to_studentLostFound));
        if (arguments == null || isBlank(itemId)
                || (!"lostItems".equals(itemKind) && !"foundItems".equals(itemKind))) {
            binding.successStatus.setText(R.string.lost_found_item_not_found);
            binding.successStatus.setVisibility(View.VISIBLE);
            binding.viewMyReport.setEnabled(false);
            return;
        }
        binding.successItemName.setText(arguments.getString(LostFoundArguments.ITEM_NAME, ""));
        binding.successCategory.setText(getString(
                R.string.lost_found_success_category,
                arguments.getString(LostFoundArguments.CATEGORY_NAME, "")));
        binding.successLocation.setText(getString(
                R.string.lost_found_success_location,
                arguments.getString(LostFoundArguments.LOCATION_NAME, "")));
        String reference = arguments.getString(LostFoundArguments.REFERENCE, "");
        binding.successReference.setVisibility(reference.trim().isEmpty() ? View.GONE : View.VISIBLE);
        if (!reference.trim().isEmpty()) {
            binding.successReference.setText(getString(R.string.lost_found_reference, reference));
        }
        binding.successStatus.setText(R.string.lost_found_status_open);
        boolean found = "foundItems".equals(itemKind);
        binding.successHandoverNote.setVisibility(found ? View.VISIBLE : View.GONE);
        binding.successCustodyStatus.setVisibility(found ? View.VISIBLE : View.GONE);
        binding.successOfficeDetails.setVisibility(found ? View.VISIBLE : View.GONE);
        if (found) {
            binding.successHandoverNote.setText(R.string.lost_found_handover_instructions);
            binding.successCustodyStatus.setText(R.string.lost_found_custody_awaiting_handover);
            binding.successOfficeDetails.setText(R.string.lost_found_office_details_fallback);
            loadOfficeDetails();
        }
        binding.viewMyReport.setOnClickListener(ignored -> viewReport(itemId, itemKind));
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

    private void viewReport(String itemId, String itemKind) {
        Bundle reportArguments = new Bundle();
        reportArguments.putString(LostFoundArguments.ITEM_ID, itemId);
        reportArguments.putString(LostFoundArguments.ITEM_KIND, itemKind);
        NavHostFragment.findNavController(this).navigate(
                R.id.action_lostFoundReportSuccess_to_lostFoundReportDetails,
                reportArguments);
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }

    @Override
    public void onDestroyView() {
        binding = null;
        super.onDestroyView();
    }
}
