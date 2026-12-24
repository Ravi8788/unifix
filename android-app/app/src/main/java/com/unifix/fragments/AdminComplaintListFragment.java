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
import androidx.core.util.Pair;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.chip.Chip;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;
import com.unifix.R;
import com.unifix.adapters.ComplaintAdapter;
import com.unifix.databinding.DialogAdminComplaintFiltersBinding;
import com.unifix.databinding.FragmentAdminComplaintsBinding;
import com.unifix.models.Category;
import com.unifix.models.Complaint;
import com.unifix.models.Location;
import com.unifix.models.User;
import com.unifix.repositories.ComplaintRepository;
import com.unifix.repositories.StaffRepository;
import com.unifix.services.AuthErrorMessages;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Arrays;

public final class AdminComplaintListFragment extends Fragment {
    private FragmentAdminComplaintsBinding binding;
    private DialogAdminComplaintFiltersBinding filterBinding;
    private BottomSheetDialog filterDialog;
    private final ComplaintRepository complaintRepository = new ComplaintRepository();
    private final StaffRepository staffRepository = new StaffRepository();
    private ComplaintRepository.Subscription subscription;
    private ComplaintAdapter adapter;
    private final List<Complaint> complaints = new ArrayList<>();
    private final List<Category> categories = new ArrayList<>();
    private final List<Location> locations = new ArrayList<>();
    private final List<User> staffOptions = new ArrayList<>();
    private final Map<String, String> categoryNames = new HashMap<>();
    private final Map<String, String> locationNames = new HashMap<>();
    private final Map<String, String> staffNames = new HashMap<>();
    private Query categoriesQuery;
    private Query locationsQuery;
    private ValueEventListener categoriesListener;
    private ValueEventListener locationsListener;
    private String selectedStatus = "";
    private String selectedPriority = "";
    private String selectedCategory = "";
    private String selectedLocation = "";
    private String selectedStaff = "";
    private long dateStart = -1;
    private long dateEnd = -1;

    public AdminComplaintListFragment() {
        super(R.layout.fragment_admin_complaints);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentAdminComplaintsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        binding.toolbar.getRoot().setTitle(R.string.nav_complaints);
        binding.toolbar.getRoot().setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_notifications) {
                NavHostFragment.findNavController(this).navigate(R.id.adminNotifications);
                return true;
            }
            return false;
        });
        adapter = new ComplaintAdapter(this::openComplaint);
        binding.complaintList.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.complaintList.setAdapter(adapter);
        setupFilters();
        binding.filterButton.setOnClickListener(ignored -> showFilterSheet());
        binding.clearFiltersButton.setOnClickListener(ignored -> clearFilters());
        binding.retryButton.setOnClickListener(ignored -> {
            loadFilterOptions();
            observeComplaints();
        });
        loadFilterOptions();
        observeComplaints();
    }

    private void setupFilters() {
        binding.statusChips.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            selectedStatus = statusForChip(checkedIds.get(0));
            render();
        });
        binding.searchInput.addTextChangedListener(new TextWatcher() {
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

    private String statusForChip(int chipId) {
        if (chipId == R.id.chip_status_submitted) return Complaint.STATUS_SUBMITTED;
        if (chipId == R.id.chip_status_under_review) return Complaint.STATUS_UNDER_REVIEW;
        if (chipId == R.id.chip_status_assigned) return Complaint.STATUS_ASSIGNED;
        if (chipId == R.id.chip_status_in_progress) return Complaint.STATUS_IN_PROGRESS;
        if (chipId == R.id.chip_status_resolved) return Complaint.STATUS_RESOLVED;
        if (chipId == R.id.chip_status_closed) return Complaint.STATUS_CLOSED;
        if (chipId == R.id.chip_status_rejected) return Complaint.STATUS_REJECTED;
        return "";
    }

    private void showFilterSheet() {
        if (binding == null) return;
        filterDialog = new BottomSheetDialog(requireContext());
        filterBinding = DialogAdminComplaintFiltersBinding.inflate(
                LayoutInflater.from(requireContext()));
        populateFilterSheet();
        filterBinding.dateFilterButton.setText(dateFilterLabel());
        filterBinding.dateFilterButton.setOnClickListener(ignored -> showDatePicker());
        filterBinding.clearFilters.setOnClickListener(ignored -> clearFilters());
        filterBinding.applyFilters.setOnClickListener(ignored -> {
            if (filterDialog != null) filterDialog.dismiss();
        });
        filterDialog.setOnDismissListener(ignored -> {
            filterBinding = null;
            filterDialog = null;
        });
        filterDialog.setContentView(filterBinding.getRoot());
        filterDialog.show();
    }

    private void populateFilterSheet() {
        if (filterBinding == null) return;
        List<String> priorityLabels = Arrays.asList(
                getString(R.string.filter_all),
                getString(R.string.priority_low),
                getString(R.string.priority_medium),
                getString(R.string.priority_high));
        List<String> priorityValues = Arrays.asList(
                "",
                Complaint.PRIORITY_LOW,
                Complaint.PRIORITY_MEDIUM,
                Complaint.PRIORITY_HIGH);
        setupFilterDropdown(
                filterBinding.priorityFilter,
                priorityLabels,
                priorityValues,
                selectedPriority,
                value -> {
                    selectedPriority = value;
                    render();
                });

        List<String> categoryLabels = new ArrayList<>();
        List<String> categoryValues = new ArrayList<>();
        categoryLabels.add(getString(R.string.filter_all));
        categoryValues.add("");
        for (Category category : categories) {
            categoryLabels.add(category.getName() + (category.getIsActive()
                    ? ""
                    : " · " + getString(R.string.catalog_inactive)));
            categoryValues.add(category.getCategoryId());
        }
        setupFilterDropdown(
                filterBinding.categoryFilter,
                categoryLabels,
                categoryValues,
                selectedCategory,
                value -> {
                    selectedCategory = value;
                    render();
                });

        List<String> locationLabels = new ArrayList<>();
        List<String> locationValues = new ArrayList<>();
        locationLabels.add(getString(R.string.filter_all));
        locationValues.add("");
        for (Location location : locations) {
            locationLabels.add(locationLabel(location) + (location.getIsActive()
                    ? ""
                    : " · " + getString(R.string.catalog_inactive)));
            locationValues.add(location.getLocationId());
        }
        setupFilterDropdown(
                filterBinding.locationFilter,
                locationLabels,
                locationValues,
                selectedLocation,
                value -> {
                    selectedLocation = value;
                    render();
                });

        List<String> staffLabels = new ArrayList<>();
        List<String> staffValues = new ArrayList<>();
        staffLabels.add(getString(R.string.filter_all));
        staffValues.add("");
        for (User user : staffOptions) {
            staffLabels.add(user.getName() + (user.getIsActive()
                    ? ""
                    : " · " + getString(R.string.staff_inactive)));
            staffValues.add(user.getUid());
        }
        setupFilterDropdown(
                filterBinding.staffFilter,
                staffLabels,
                staffValues,
                selectedStaff,
                value -> {
                    selectedStaff = value;
                    render();
                });
    }

    private void setupFilterDropdown(
            MaterialAutoCompleteTextView dropdown,
            List<String> labels,
            List<String> values,
            String selected,
            FilterValueChanged onSelectionChanged
    ) {
        ArrayAdapter<String> dropdownAdapter = new ArrayAdapter<>(
                requireContext(), R.layout.item_lost_found_dropdown, labels);
        dropdown.setAdapter(dropdownAdapter);
        int selectedPosition = values.indexOf(selected);
        dropdown.setText(labels.get(Math.max(0, selectedPosition)), false);
        dropdown.setOnClickListener(ignored -> dropdown.showDropDown());
        dropdown.setOnItemClickListener((parent, selectedView, position, id) ->
                onSelectionChanged.onValue(values.get(position)));
    }

    private void loadFilterOptions() {
        removeCatalogListeners();
        categoriesQuery = com.unifix.services.FirebaseServices.database()
                .getReference("categories").orderByChild("name");
        categoriesListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded() || binding == null) return;
                categories.clear();
                categoryNames.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    Category category = child.getValue(Category.class);
                    if (category == null) continue;
                    if (category.getCategoryId() == null) {
                        category.setCategoryId(child.getKey());
                    }
                    categories.add(category);
                    categoryNames.put(category.getCategoryId(), category.getName());
                }
                populateFilterSheet();
                updateAdapterLabels();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                showCatalogFilterError(error, "categories");
            }
        };
        categoriesQuery.addValueEventListener(categoriesListener);

        locationsQuery = com.unifix.services.FirebaseServices.database()
                .getReference("locations").orderByChild("building");
        locationsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded() || binding == null) return;
                locations.clear();
                locationNames.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    Location location = child.getValue(Location.class);
                    if (location == null) continue;
                    if (location.getLocationId() == null) {
                        location.setLocationId(child.getKey());
                    }
                    locations.add(location);
                    locationNames.put(location.getLocationId(), locationLabel(location));
                }
                populateFilterSheet();
                updateAdapterLabels();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                showCatalogFilterError(error, "locations");
            }
        };
        locationsQuery.addValueEventListener(locationsListener);
        staffRepository.getStaff().addOnCompleteListener(requireActivity(), task -> {
            if (!isAdded() || binding == null || !task.isSuccessful() || task.getResult() == null) {
                return;
            }
            staffNames.clear();
            staffOptions.clear();
            for (DataSnapshot child : task.getResult().getChildren()) {
                User user = child.getValue(User.class);
                if (user != null) {
                    staffNames.put(user.getUid(), user.getName());
                    staffOptions.add(user);
                }
            }
            populateFilterSheet();
            updateAdapterLabels();
        });
    }

    private void showCatalogFilterError(DatabaseError error, String path) {
        if (!isAdded() || binding == null) return;
        com.google.android.material.snackbar.Snackbar.make(
                binding.getRoot(),
                AuthErrorMessages.fromDatabase(error.toException(), path),
                com.google.android.material.snackbar.Snackbar.LENGTH_LONG).show();
    }

    private void removeCatalogListeners() {
        if (categoriesQuery != null && categoriesListener != null) {
            categoriesQuery.removeEventListener(categoriesListener);
        }
        if (locationsQuery != null && locationsListener != null) {
            locationsQuery.removeEventListener(locationsListener);
        }
        categoriesQuery = null;
        locationsQuery = null;
        categoriesListener = null;
        locationsListener = null;
    }

    private void observeComplaints() {
        if (binding == null) return;
        if (subscription != null) subscription.close();
        binding.listProgress.setVisibility(View.VISIBLE);
        binding.listMessage.setVisibility(View.GONE);
        binding.retryButton.setVisibility(View.GONE);
        subscription = complaintRepository.observeAllAdminComplaints(
                new ComplaintRepository.ComplaintListener() {
                    @Override
                    public void onChanged(@NonNull List<Complaint> result) {
                        if (!isAdded() || binding == null) return;
                        binding.listProgress.setVisibility(View.GONE);
                        complaints.clear();
                        complaints.addAll(result);
                        render();
                    }

                    @Override
                    public void onError(
                            @NonNull com.google.firebase.database.DatabaseError error
                    ) {
                        if (!isAdded() || binding == null) return;
                        binding.listProgress.setVisibility(View.GONE);
                        binding.listMessage.setText(AuthErrorMessages.fromDatabase(error));
                        binding.listMessage.setVisibility(View.VISIBLE);
                        binding.retryButton.setVisibility(View.VISIBLE);
                    }
                });
    }

    private void render() {
        if (binding == null || adapter == null) return;
        String query = binding.searchInput.getText() == null
                ? ""
                : binding.searchInput.getText().toString().trim().toLowerCase(Locale.ROOT);
        List<Complaint> visible = new ArrayList<>();
        for (Complaint complaint : complaints) {
            if (!selectedStatus.isEmpty()
                    && !selectedStatus.equals(complaint.getStatus())) continue;
            if (!selectedPriority.isEmpty()
                    && !selectedPriority.equals(complaint.getPriority())) continue;
            if (!selectedCategory.isEmpty()
                    && !selectedCategory.equals(complaint.getCategoryId())) continue;
            if (!selectedLocation.isEmpty()
                    && !selectedLocation.equals(complaint.getLocationId())) continue;
            if (!selectedStaff.isEmpty()
                    && !selectedStaff.equals(complaint.getAssignedStaffId())) continue;
            if (dateStart >= 0
                    && (complaint.getCreatedAt() < dateStart || complaint.getCreatedAt() > dateEnd)) {
                continue;
            }
            String title = complaint.getTitle() == null
                    ? ""
                    : complaint.getTitle().toLowerCase(Locale.ROOT);
            String reference = complaint.getComplaintReference() == null
                    ? ""
                    : complaint.getComplaintReference().toLowerCase(Locale.ROOT);
            if (!query.isEmpty() && !title.contains(query) && !reference.contains(query)) continue;
            visible.add(complaint);
        }
        visible.sort(Comparator.comparingLong(Complaint::getCreatedAt).reversed());
        adapter.submitList(visible);
        updateAdapterLabels();
        updateActiveFilters();
        if (visible.isEmpty()) {
            binding.listMessage.setText(complaints.isEmpty()
                    ? R.string.admin_queue_empty
                    : R.string.complaints_no_matches);
            binding.listMessage.setVisibility(View.VISIBLE);
        } else {
            binding.listMessage.setVisibility(View.GONE);
        }
    }

    private void showDatePicker() {
        if (binding == null) return;
        MaterialDatePicker<Pair<Long, Long>> picker = MaterialDatePicker.Builder.dateRangePicker()
                .setTitleText(R.string.filter_date_title)
                .build();
        picker.addOnPositiveButtonClickListener(range -> {
            if (range == null || range.first == null || range.second == null) return;
            dateStart = range.first;
            dateEnd = range.second + 86_399_999L;
            if (filterBinding != null) {
                filterBinding.dateFilterButton.setText(dateFilterLabel());
            }
            render();
        });
        picker.show(getParentFragmentManager(), "complaint-date-range");
    }

    private void clearFilters() {
        if (binding == null) return;
        selectedStatus = "";
        selectedPriority = "";
        selectedCategory = "";
        selectedLocation = "";
        selectedStaff = "";
        binding.searchInput.setText("");
        dateStart = -1;
        dateEnd = -1;
        binding.statusChips.check(R.id.chip_status_all);
        populateFilterSheet();
        render();
    }

    private String dateFilterLabel() {
        if (dateStart < 0 || dateEnd < dateStart) {
            return getString(R.string.filter_date);
        }
        DateFormat format = DateFormat.getDateInstance(DateFormat.MEDIUM);
        return getString(
                R.string.filter_date_range,
                format.format(new Date(dateStart)),
                format.format(new Date(dateEnd)));
    }

    private void updateActiveFilters() {
        if (binding == null) return;
        binding.activeFilters.removeAllViews();
        int activeCount = 0;
        if (!selectedStatus.isEmpty()) {
            addActiveFilter(
                    getString(
                            R.string.filter_chip_value,
                            getString(R.string.filter_status),
                            statusLabel(selectedStatus)),
                    () -> binding.statusChips.check(R.id.chip_status_all));
            activeCount++;
        }
        if (!selectedPriority.isEmpty()) {
            addActiveFilter(
                    getString(
                            R.string.filter_chip_value,
                            getString(R.string.filter_priority),
                            priorityLabel(selectedPriority)),
                    () -> selectedPriority = "");
            activeCount++;
        }
        if (!selectedCategory.isEmpty()) {
            addActiveFilter(
                    getString(
                            R.string.filter_chip_value,
                            getString(R.string.filter_category),
                            categoryNames.getOrDefault(selectedCategory, selectedCategory)),
                    () -> selectedCategory = "");
            activeCount++;
        }
        if (!selectedLocation.isEmpty()) {
            addActiveFilter(
                    getString(
                            R.string.filter_chip_value,
                            getString(R.string.filter_location),
                            locationNames.getOrDefault(selectedLocation, selectedLocation)),
                    () -> selectedLocation = "");
            activeCount++;
        }
        if (!selectedStaff.isEmpty()) {
            addActiveFilter(
                    getString(
                            R.string.filter_chip_value,
                            getString(R.string.filter_staff),
                            staffNames.getOrDefault(selectedStaff, selectedStaff)),
                    () -> selectedStaff = "");
            activeCount++;
        }
        if (dateStart >= 0) {
            addActiveFilter(dateFilterLabel(), () -> {
                dateStart = -1;
                dateEnd = -1;
            });
            activeCount++;
        }
        binding.activeFiltersScroll.setVisibility(
                activeCount == 0 ? View.GONE : View.VISIBLE);
    }

    private void addActiveFilter(String label, Runnable onRemove) {
        Chip chip = new Chip(requireContext());
        chip.setText(label);
        chip.setTextAppearance(R.style.TextAppearance_UniFix_Chip);
        chip.setTextColor(requireContext().getColor(R.color.primary_text));
        chip.setChipBackgroundColorResource(R.color.secondary_background);
        chip.setCloseIconVisible(true);
        chip.setOnCloseIconClickListener(ignored -> {
            onRemove.run();
            if (filterBinding != null) populateFilterSheet();
            render();
        });
        binding.activeFilters.addView(chip);
    }

    private String statusLabel(String status) {
        if (Complaint.STATUS_SUBMITTED.equals(status)) return getString(R.string.status_submitted);
        if (Complaint.STATUS_UNDER_REVIEW.equals(status)) {
            return getString(R.string.status_under_review);
        }
        if (Complaint.STATUS_ASSIGNED.equals(status)) return getString(R.string.status_assigned);
        if (Complaint.STATUS_IN_PROGRESS.equals(status)) {
            return getString(R.string.status_in_progress);
        }
        if (Complaint.STATUS_RESOLVED.equals(status)) return getString(R.string.status_resolved);
        if (Complaint.STATUS_CLOSED.equals(status)) return getString(R.string.status_closed);
        return getString(R.string.status_rejected);
    }

    private String priorityLabel(String priority) {
        if (Complaint.PRIORITY_LOW.equals(priority)) return getString(R.string.priority_low);
        if (Complaint.PRIORITY_MEDIUM.equals(priority)) {
            return getString(R.string.priority_medium);
        }
        return getString(R.string.priority_high);
    }

    private void updateAdapterLabels() {
        if (adapter != null) {
            adapter.setLabels(categoryNames, locationNames, staffNames);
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
        if (filterDialog != null) {
            filterDialog.setOnDismissListener(null);
            filterDialog.dismiss();
            filterDialog = null;
            filterBinding = null;
        }
        removeCatalogListeners();
        if (subscription != null) {
            subscription.close();
            subscription = null;
        }
        binding.complaintList.setAdapter(null);
        adapter = null;
        binding = null;
        super.onDestroyView();
    }

    private interface FilterValueChanged {
        void onValue(String value);
    }
}
