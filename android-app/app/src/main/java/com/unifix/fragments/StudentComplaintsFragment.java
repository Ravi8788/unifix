package com.unifix.fragments;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.firebase.database.DataSnapshot;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.chip.Chip;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.unifix.R;
import com.unifix.adapters.ComplaintAdapter;
import com.unifix.databinding.DialogComplaintFiltersBinding;
import com.unifix.databinding.FragmentStudentComplaintsBinding;
import com.unifix.models.Category;
import com.unifix.models.Complaint;
import com.unifix.models.Location;
import com.unifix.models.User;
import com.unifix.repositories.CatalogRepository;
import com.unifix.repositories.ComplaintRepository;
import com.unifix.services.AuthErrorMessages;
import com.unifix.services.UserSession;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class StudentComplaintsFragment extends Fragment {
    private FragmentStudentComplaintsBinding binding;
    private DialogComplaintFiltersBinding activeFilterBinding;
    private BottomSheetDialog filterDialog;
    private final ComplaintRepository complaintRepository = new ComplaintRepository();
    private final CatalogRepository catalogRepository = new CatalogRepository();
    private ComplaintRepository.Subscription subscription;
    private ComplaintAdapter adapter;
    private final List<Complaint> complaints = new ArrayList<>();
    private final Map<String, String> categoryNames = new HashMap<>();
    private final Map<String, String> locationNames = new HashMap<>();
    private String selectedCategoryId = "";
    private String selectedPriority = "";
    private boolean rejectedOnly;
    private boolean changingStatusChip;
    private int selectedStatusChip = R.id.filter_all;

    public StudentComplaintsFragment() {
        super(R.layout.fragment_student_complaints);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentStudentComplaintsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        binding.toolbar.getRoot().setTitle(R.string.nav_my_complaints);
        binding.toolbar.getRoot().setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_notifications) {
                NavHostFragment.findNavController(this)
                        .navigate(R.id.studentNotifications);
                return true;
            }
            return false;
        });
        adapter = new ComplaintAdapter(this::openComplaint);
        binding.complaintList.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.complaintList.setAdapter(adapter);
        setupFilters();
        binding.retryButton.setOnClickListener(ignored -> observeComplaints());
        loadLabels();
        observeComplaints();
    }

    private void setupFilters() {
        binding.filterButton.setOnClickListener(ignored -> showFilterSheet());
        binding.statusChips.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty() || changingStatusChip) return;
            selectedStatusChip = checkedIds.get(0);
            rejectedOnly = false;
            render();
        });
        binding.searchInput.getEditText().addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence value, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence value, int start, int before, int count) {
                render();
            }

            @Override
            public void afterTextChanged(Editable value) {
            }
        });
    }

    private void showFilterSheet() {
        if (binding == null) return;
        filterDialog = new BottomSheetDialog(requireContext());
        activeFilterBinding = DialogComplaintFiltersBinding.inflate(
                LayoutInflater.from(requireContext()));
        DialogComplaintFiltersBinding sheet = activeFilterBinding;

        List<String> sortedCategoryIds = new ArrayList<>(categoryNames.keySet());
        Collections.sort(sortedCategoryIds, (left, right) ->
                categoryNames.get(left).compareToIgnoreCase(categoryNames.get(right)));
        List<String> categoryIds = new ArrayList<>();
        List<String> categoryLabels = new ArrayList<>();
        categoryIds.add("");
        categoryLabels.add(getString(R.string.filter_all));
        for (String id : sortedCategoryIds) {
            categoryIds.add(id);
            categoryLabels.add(categoryNames.get(id));
        }
        ArrayAdapter<String> categories = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_list_item_1, categoryLabels);
        String[] priorityLabels = {
                getString(R.string.filter_all),
                getString(R.string.priority_low),
                getString(R.string.priority_medium),
                getString(R.string.priority_high)
        };
        String[] priorityValues = {
                "",
                Complaint.PRIORITY_LOW,
                Complaint.PRIORITY_MEDIUM,
                Complaint.PRIORITY_HIGH
        };
        ArrayAdapter<String> priorities = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_list_item_1, priorityLabels);
        String[] statusLabels = {
                getString(R.string.filter_any_status),
                getString(R.string.filter_rejected_only)
        };
        ArrayAdapter<String> statuses = new ArrayAdapter<>(requireContext(),
                android.R.layout.simple_list_item_1, statusLabels);

        sheet.categoryFilter.setAdapter(categories);
        sheet.priorityFilter.setAdapter(priorities);
        sheet.rejectedFilter.setAdapter(statuses);
        sheet.categoryFilter.setText(labelFor(categoryIds, categoryLabels, selectedCategoryId), false);
        sheet.priorityFilter.setText(labelFor(priorityValues, priorityLabels, selectedPriority), false);
        sheet.rejectedFilter.setText(getString(rejectedOnly
                ? R.string.filter_rejected_only : R.string.filter_any_status), false);
        showDropdownOnClick(sheet.categoryFilter);
        showDropdownOnClick(sheet.priorityFilter);
        showDropdownOnClick(sheet.rejectedFilter);
        sheet.categoryFilter.setOnItemClickListener((parent, selected, position, id) -> {
            selectedCategoryId = categoryIds.get(position);
            render();
        });
        sheet.priorityFilter.setOnItemClickListener((parent, selected, position, id) -> {
            selectedPriority = priorityValues[position];
            render();
        });
        sheet.rejectedFilter.setOnItemClickListener((parent, selected, position, id) -> {
            rejectedOnly = position == 1;
            if (rejectedOnly) {
                selectedStatusChip = R.id.filter_all;
                changingStatusChip = true;
                binding.statusChips.check(R.id.filter_all);
                changingStatusChip = false;
            }
            render();
        });
        sheet.clearFilters.setOnClickListener(ignored -> resetFilters());
        sheet.applyFilters.setOnClickListener(ignored -> filterDialog.dismiss());
        filterDialog.setOnDismissListener(ignored -> {
            activeFilterBinding = null;
            filterDialog = null;
        });
        filterDialog.setContentView(sheet.getRoot());
        filterDialog.show();
    }

    private static void showDropdownOnClick(MaterialAutoCompleteTextView field) {
        field.setOnClickListener(ignored -> field.showDropDown());
    }

    private static String labelFor(List<String> values, List<String> labels, String selected) {
        int index = values.indexOf(selected);
        return index >= 0 && index < labels.size() ? labels.get(index) : labels.get(0);
    }

    private static String labelFor(String[] values, String[] labels, String selected) {
        for (int index = 0; index < values.length && index < labels.length; index++) {
            if (values[index].equals(selected)) return labels[index];
        }
        return labels[0];
    }

    private void loadLabels() {
        catalogRepository.getAllCategories().addOnCompleteListener(requireActivity(), task -> {
            if (!isAdded() || binding == null || !task.isSuccessful() || task.getResult() == null) {
                return;
            }
            categoryNames.clear();
            for (DataSnapshot child : task.getResult().getChildren()) {
                Category category = child.getValue(Category.class);
                if (category != null && category.getCategoryId() != null
                        && category.getName() != null) {
                    categoryNames.put(category.getCategoryId(), category.getName());
                }
            }
            updateAdapterLabels();
        });
        catalogRepository.getAllLocations().addOnCompleteListener(requireActivity(), task -> {
            if (!isAdded() || binding == null || !task.isSuccessful() || task.getResult() == null) {
                return;
            }
            locationNames.clear();
            for (DataSnapshot child : task.getResult().getChildren()) {
                Location location = child.getValue(Location.class);
                if (location != null) {
                    locationNames.put(location.getLocationId(), locationLabel(location));
                }
            }
            updateAdapterLabels();
        });
    }

    private void observeComplaints() {
        User user = UserSession.getCurrentUser();
        if (binding == null || user == null || !User.ROLE_STUDENT.equals(user.getRole())) {
            return;
        }
        if (subscription != null) {
            subscription.close();
        }
        complaints.clear();
        if (adapter != null) {
            adapter.submitList(new ArrayList<>());
        }
        binding.listProgress.setVisibility(View.VISIBLE);
        binding.listMessage.setVisibility(View.GONE);
        binding.retryButton.setVisibility(View.GONE);
        subscription = complaintRepository.observeStudentComplaints(
                user.getUid(),
                new ComplaintRepository.ComplaintListener() {
                    @Override
                    public void onChanged(@NonNull List<Complaint> result) {
                        if (!isCurrentStudent(user.getUid())) {
                            return;
                        }
                        binding.listProgress.setVisibility(View.GONE);
                        binding.listMessage.setVisibility(View.GONE);
                        binding.retryButton.setVisibility(View.GONE);
                        complaints.clear();
                        complaints.addAll(result);
                        render();
                    }

                    @Override
                    public void onError(
                            @NonNull com.google.firebase.database.DatabaseError error
                    ) {
                        if (!isCurrentStudent(user.getUid())) {
                            return;
                        }
                        binding.listProgress.setVisibility(View.GONE);
                        binding.listMessage.setText(AuthErrorMessages.fromDatabase(error));
                        binding.listMessage.setVisibility(View.VISIBLE);
                        binding.retryButton.setVisibility(View.VISIBLE);
                    }
                });
    }

    private boolean isCurrentStudent(@NonNull String expectedUid) {
        User current = UserSession.getCurrentUser();
        return isAdded() && binding != null && current != null
                && User.ROLE_STUDENT.equals(current.getRole())
                && expectedUid.equals(current.getUid());
    }

    private void render() {
        if (binding == null || adapter == null) {
            return;
        }
        String query = binding.searchInput.getEditText().getText().toString()
                .trim().toLowerCase(Locale.ROOT);
        List<Complaint> visible = new ArrayList<>();
        for (Complaint complaint : complaints) {
            if (!matchesSelectedStatus(complaint)) {
                continue;
            }
            if (!selectedPriority.isEmpty()
                    && !selectedPriority.equals(complaint.getPriority())) {
                continue;
            }
            if (!selectedCategoryId.isEmpty()
                    && !selectedCategoryId.equals(complaint.getCategoryId())) {
                continue;
            }
            String title = complaint.getTitle() == null
                    ? ""
                    : complaint.getTitle().toLowerCase(Locale.ROOT);
            String reference = complaint.getComplaintReference() == null
                    ? ""
                    : complaint.getComplaintReference().toLowerCase(Locale.ROOT);
            if (!query.isEmpty() && !title.contains(query) && !reference.contains(query)) {
                continue;
            }
            visible.add(complaint);
        }
        adapter.submitList(visible);
        updateAdapterLabels();
        updateActiveFilters();
        if (visible.isEmpty()) {
            if (complaints.isEmpty()) {
                binding.listMessage.setText(R.string.student_complaints_empty);
            } else if (!query.isEmpty()) {
                binding.listMessage.setText(R.string.complaints_search_no_matches);
            } else if (hasSelectedFilters()) {
                binding.listMessage.setText(R.string.complaints_filter_no_matches);
            } else {
                binding.listMessage.setText(R.string.complaints_no_matches);
            }
            binding.listMessage.setVisibility(View.VISIBLE);
        } else {
            binding.listMessage.setVisibility(View.GONE);
        }
    }

    private boolean matchesSelectedStatus(Complaint complaint) {
        String status = complaint.getStatus();
        if (rejectedOnly) return Complaint.STATUS_REJECTED.equals(status);
        if (selectedStatusChip == R.id.filter_pending) {
            return Complaint.STATUS_SUBMITTED.equals(status)
                    || Complaint.STATUS_UNDER_REVIEW.equals(status)
                    || Complaint.STATUS_ASSIGNED.equals(status);
        }
        if (selectedStatusChip == R.id.filter_in_progress) {
            return Complaint.STATUS_IN_PROGRESS.equals(status);
        }
        if (selectedStatusChip == R.id.filter_resolved) {
            return Complaint.STATUS_RESOLVED.equals(status);
        }
        if (selectedStatusChip == R.id.filter_closed) {
            return Complaint.STATUS_CLOSED.equals(status);
        }
        return true;
    }

    private boolean hasSelectedFilters() {
        return selectedStatusChip != R.id.filter_all
                || rejectedOnly
                || !selectedPriority.isEmpty()
                || !selectedCategoryId.isEmpty();
    }

    private void resetFilters() {
        if (binding == null) return;
        binding.searchInput.getEditText().setText("");
        selectedCategoryId = "";
        selectedPriority = "";
        rejectedOnly = false;
        selectedStatusChip = R.id.filter_all;
        changingStatusChip = true;
        binding.statusChips.check(R.id.filter_all);
        changingStatusChip = false;
        render();
    }

    private void updateActiveFilters() {
        if (binding == null) return;
        binding.activeFilters.removeAllViews();
        List<String> labels = new ArrayList<>();
        if (rejectedOnly) labels.add(getString(R.string.filter_rejected_only));
        if (!selectedCategoryId.isEmpty()) {
            String label = categoryNames.get(selectedCategoryId);
            if (label != null) labels.add(getString(R.string.filter_category) + ": " + label);
        }
        if (!selectedPriority.isEmpty()) {
            labels.add(getString(R.string.filter_priority) + ": "
                    + priorityLabel(selectedPriority));
        }
        for (String label : labels) {
            Chip chip = new Chip(requireContext());
            chip.setText(label);
            chip.setTextAppearance(R.style.TextAppearance_UniFix_Chip);
            chip.setTextColor(ContextCompat.getColor(requireContext(), R.color.primary_text));
            chip.setChipBackgroundColorResource(R.color.secondary_background);
            chip.setCloseIconVisible(true);
            chip.setCheckable(false);
            chip.setOnCloseIconClickListener(ignored -> {
                if (rejectedOnly && label.equals(getString(R.string.filter_rejected_only))) {
                    rejectedOnly = false;
                } else if (label.startsWith(getString(R.string.filter_category) + ":")) {
                    selectedCategoryId = "";
                } else {
                    selectedPriority = "";
                }
                render();
            });
            binding.activeFilters.addView(chip);
        }
        binding.activeFilters.setVisibility(labels.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private String priorityLabel(String value) {
        if (Complaint.PRIORITY_LOW.equals(value)) return getString(R.string.priority_low);
        if (Complaint.PRIORITY_MEDIUM.equals(value)) return getString(R.string.priority_medium);
        if (Complaint.PRIORITY_HIGH.equals(value)) return getString(R.string.priority_high);
        return value;
    }

    private void updateAdapterLabels() {
        if (adapter != null) {
            adapter.setLabels(categoryNames, locationNames);
        }
    }

    private void openComplaint(@NonNull Complaint complaint) {
        Bundle arguments = new Bundle();
        arguments.putString("complaintId", complaint.getComplaintId());
        NavHostFragment.findNavController(this).navigate(R.id.complaintDetail, arguments);
    }

    private static String locationLabel(Location location) {
        StringBuilder label = new StringBuilder(location.getBuilding());
        if (location.getFloor() != null && !location.getFloor().isEmpty()) {
            label.append(" · ").append(location.getFloor());
        }
        if (location.getRoom() != null && !location.getRoom().isEmpty()) {
            label.append(" · ").append(location.getRoom());
        }
        return label.toString();
    }

    @Override
    public void onDestroyView() {
        if (subscription != null) {
            subscription.close();
            subscription = null;
        }
        complaints.clear();
        if (filterDialog != null) {
            filterDialog.dismiss();
            filterDialog = null;
        }
        activeFilterBinding = null;
        binding.complaintList.setAdapter(null);
        adapter = null;
        binding = null;
        super.onDestroyView();
    }
}
