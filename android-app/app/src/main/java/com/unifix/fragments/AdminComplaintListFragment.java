package com.unifix.fragments;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Spinner;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.util.Pair;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;
import com.unifix.R;
import com.unifix.adapters.ComplaintAdapter;
import com.unifix.databinding.FragmentAdminComplaintsBinding;
import com.unifix.models.Category;
import com.unifix.models.Complaint;
import com.unifix.models.Location;
import com.unifix.models.User;
import com.unifix.repositories.ComplaintRepository;
import com.unifix.repositories.StaffRepository;
import com.unifix.services.AuthErrorMessages;
import com.unifix.utils.SpinnerSelectionListener;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class AdminComplaintListFragment extends Fragment {
    private FragmentAdminComplaintsBinding binding;
    private final ComplaintRepository complaintRepository = new ComplaintRepository();
    private final StaffRepository staffRepository = new StaffRepository();
    private ComplaintRepository.Subscription subscription;
    private ComplaintAdapter adapter;
    private final List<Complaint> complaints = new ArrayList<>();
    private final List<Category> categories = new ArrayList<>();
    private final List<Location> locations = new ArrayList<>();
    private final Map<String, String> categoryNames = new HashMap<>();
    private final Map<String, String> locationNames = new HashMap<>();
    private final Map<String, String> staffNames = new HashMap<>();
    private Query categoriesQuery;
    private Query locationsQuery;
    private ValueEventListener categoriesListener;
    private ValueEventListener locationsListener;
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
        binding.dateFilterButton.setOnClickListener(ignored -> showDatePicker());
        binding.clearFiltersButton.setOnClickListener(ignored -> clearFilters());
        binding.retryButton.setOnClickListener(ignored -> {
            loadFilterOptions();
            observeComplaints();
        });
        loadFilterOptions();
        observeComplaints();
    }

    private void setupFilters() {
        setSpinner(binding.statusFilter, new String[]{
                getString(R.string.filter_all),
                getString(R.string.status_submitted),
                getString(R.string.status_under_review),
                getString(R.string.status_assigned),
                getString(R.string.status_in_progress),
                getString(R.string.status_resolved),
                getString(R.string.status_closed),
                getString(R.string.status_rejected)
        });
        setSpinner(binding.priorityFilter, new String[]{
                getString(R.string.filter_all),
                getString(R.string.priority_low),
                getString(R.string.priority_medium),
                getString(R.string.priority_high)
        });
        SpinnerSelectionListener changed = new SpinnerSelectionListener(this::render);
        binding.statusFilter.setOnItemSelectedListener(changed);
        binding.priorityFilter.setOnItemSelectedListener(changed);
        binding.categoryFilter.setOnItemSelectedListener(changed);
        binding.locationFilter.setOnItemSelectedListener(changed);
        binding.staffFilter.setOnItemSelectedListener(changed);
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

    private void loadFilterOptions() {
        removeCatalogListeners();
        categoriesQuery = com.unifix.services.FirebaseServices.database()
                .getReference("categories").orderByChild("name");
        categoriesListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded() || binding == null) return;
                String selected = selectedId(binding.categoryFilter);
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
                setEntitySpinner(binding.categoryFilter, categories, true);
                restoreFilterSelection(binding.categoryFilter, selected);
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
                String selected = selectedId(binding.locationFilter);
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
                setEntitySpinner(binding.locationFilter, locations, false);
                restoreFilterSelection(binding.locationFilter, selected);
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
            List<String> labels = new ArrayList<>();
            List<String> ids = new ArrayList<>();
            labels.add(getString(R.string.filter_all));
            ids.add("");
            for (DataSnapshot child : task.getResult().getChildren()) {
                User user = child.getValue(User.class);
                if (user != null) {
                    staffNames.put(user.getUid(), user.getName());
                    labels.add(user.getName() + (user.getIsActive()
                            ? ""
                            : " · " + getString(R.string.staff_inactive)));
                    ids.add(user.getUid());
                }
            }
            setSpinner(binding.staffFilter, labels.toArray(new String[0]));
            binding.staffFilter.setTag(ids);
            updateAdapterLabels();
        });
    }

    private void restoreFilterSelection(Spinner spinner, String selectedId) {
        if (selectedId == null || selectedId.isEmpty()) return;
        Object tag = spinner.getTag();
        if (!(tag instanceof List)) return;
        List<?> ids = (List<?>) tag;
        for (int index = 0; index < ids.size(); index++) {
            if (selectedId.equals(ids.get(index))) {
                spinner.setSelection(index);
                return;
            }
        }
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

    private void setEntitySpinner(Spinner spinner, List<?> entities, boolean categoryMode) {
        List<String> labels = new ArrayList<>();
        List<String> ids = new ArrayList<>();
        labels.add(getString(R.string.filter_all));
        ids.add("");
        for (Object entity : entities) {
            if (categoryMode) {
                Category category = (Category) entity;
                labels.add(category.getName() + (category.getIsActive()
                        ? ""
                        : " · " + getString(R.string.catalog_inactive)));
                ids.add(category.getCategoryId());
            } else {
                Location location = (Location) entity;
                labels.add(locationLabel(location) + (location.getIsActive()
                        ? ""
                        : " · " + getString(R.string.catalog_inactive)));
                ids.add(location.getLocationId());
            }
        }
        setSpinner(spinner, labels.toArray(new String[0]));
        spinner.setTag(ids);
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
        String status = selectedStatus(binding.statusFilter.getSelectedItemPosition());
        String priority = selectedPriority(binding.priorityFilter.getSelectedItemPosition());
        String category = selectedId(binding.categoryFilter);
        String location = selectedId(binding.locationFilter);
        String staff = selectedId(binding.staffFilter);
        List<Complaint> visible = new ArrayList<>();
        for (Complaint complaint : complaints) {
            if (!status.isEmpty() && !status.equals(complaint.getStatus())) continue;
            if (!priority.isEmpty() && !priority.equals(complaint.getPriority())) continue;
            if (!category.isEmpty() && !category.equals(complaint.getCategoryId())) continue;
            if (!location.isEmpty() && !location.equals(complaint.getLocationId())) continue;
            if (!staff.isEmpty() && !staff.equals(complaint.getAssignedStaffId())) continue;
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
        MaterialDatePicker<Pair<Long, Long>> picker = MaterialDatePicker.Builder.dateRangePicker()
                .setTitleText(R.string.filter_date_title)
                .build();
        picker.addOnPositiveButtonClickListener(range -> {
            if (range == null || range.first == null || range.second == null) return;
            dateStart = range.first;
            dateEnd = range.second + 86_399_999L;
            DateFormat format = DateFormat.getDateInstance(DateFormat.MEDIUM);
            binding.dateFilterButton.setText(getString(
                    R.string.filter_date_range,
                    format.format(new Date(dateStart)),
                    format.format(new Date(dateEnd))));
            render();
        });
        picker.show(getParentFragmentManager(), "complaint-date-range");
    }

    private void clearFilters() {
        if (binding == null) return;
        binding.statusFilter.setSelection(0);
        binding.priorityFilter.setSelection(0);
        binding.categoryFilter.setSelection(0);
        binding.locationFilter.setSelection(0);
        binding.staffFilter.setSelection(0);
        binding.searchInput.setText("");
        dateStart = -1;
        dateEnd = -1;
        binding.dateFilterButton.setText(R.string.filter_date);
        render();
    }

    private String selectedId(Spinner spinner) {
        Object tag = spinner.getTag();
        if (!(tag instanceof List)) return "";
        List<?> ids = (List<?>) tag;
        int position = spinner.getSelectedItemPosition();
        return position >= 0 && position < ids.size() ? String.valueOf(ids.get(position)) : "";
    }

    private String selectedStatus(int position) {
        String[] statuses = {
                "",
                Complaint.STATUS_SUBMITTED,
                Complaint.STATUS_UNDER_REVIEW,
                Complaint.STATUS_ASSIGNED,
                Complaint.STATUS_IN_PROGRESS,
                Complaint.STATUS_RESOLVED,
                Complaint.STATUS_CLOSED,
                Complaint.STATUS_REJECTED
        };
        return position >= 0 && position < statuses.length ? statuses[position] : "";
    }

    private String selectedPriority(int position) {
        String[] priorities = {
                "",
                Complaint.PRIORITY_LOW,
                Complaint.PRIORITY_MEDIUM,
                Complaint.PRIORITY_HIGH
        };
        return position >= 0 && position < priorities.length ? priorities[position] : "";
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

    private static void setSpinner(Spinner spinner, String[] values) {
        spinner.setAdapter(new ArrayAdapter<>(
                spinner.getContext(),
                android.R.layout.simple_spinner_dropdown_item,
                values));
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
}
