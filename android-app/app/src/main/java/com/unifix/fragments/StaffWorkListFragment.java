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

import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.chip.Chip;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.unifix.R;
import com.unifix.adapters.ComplaintAdapter;
import com.unifix.databinding.DialogStaffWorkFiltersBinding;
import com.unifix.databinding.FragmentStaffWorkListBinding;
import com.unifix.models.Category;
import com.unifix.models.Complaint;
import com.unifix.models.Location;
import com.unifix.models.User;
import com.unifix.repositories.CatalogRepository;
import com.unifix.repositories.ComplaintRepository;
import com.unifix.services.AuthErrorMessages;
import com.unifix.services.AuthNavigator;
import com.unifix.services.UserSession;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;

public final class StaffWorkListFragment extends Fragment {
    private static final String MODE_HISTORY = "history";

    private FragmentStaffWorkListBinding binding;
    private DialogStaffWorkFiltersBinding activeFilterBinding;
    private BottomSheetDialog filterDialog;
    private final ComplaintRepository repository = new ComplaintRepository();
    private final CatalogRepository catalogRepository = new CatalogRepository();
    private ComplaintRepository.Subscription subscription;
    private ComplaintAdapter adapter;
    private List<Complaint> assignments = new ArrayList<>();
    private final Map<String, String> categoryNames = new HashMap<>();
    private final Map<String, String> locationNames = new HashMap<>();
    private boolean historyMode;
    private boolean changingStatusChip;
    private int selectedStatusPosition;
    private int selectedPriorityPosition;

    public StaffWorkListFragment() {
        super(R.layout.fragment_staff_work_list);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentStaffWorkListBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        User user = UserSession.getCurrentUser();
        if (user == null || !User.ROLE_STAFF.equals(user.getRole()) || !user.getIsActive()) {
            AuthNavigator.openLogin(this, getString(R.string.session_expired));
            return;
        }
        Bundle arguments = getArguments();
        historyMode = arguments != null
                && MODE_HISTORY.equals(arguments.getString("staffListMode"));
        binding.toolbar.getRoot().setTitle(
                historyMode ? R.string.staff_list_history_title : R.string.staff_list_assigned_title);
        binding.toolbar.getRoot().setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_notifications) {
                NavHostFragment.findNavController(this).navigate(R.id.staffNotifications);
                return true;
            }
            return false;
        });
        binding.chipStatusPrimary.setText(historyMode
                ? R.string.staff_filter_resolved : R.string.staff_filter_assigned);
        binding.chipStatusSecondary.setText(historyMode
                ? R.string.staff_filter_closed : R.string.staff_filter_in_progress);
        binding.complaintList.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new ComplaintAdapter(this::openWork);
        adapter.setHistoryMode(historyMode);
        if (!historyMode) adapter.setActionLabel(R.string.staff_update_task);
        binding.complaintList.setAdapter(adapter);
        setupFilters();
        binding.searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence value, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence value, int start, int before, int count) {
                renderFiltered();
            }

            @Override
            public void afterTextChanged(Editable value) {
            }
        });
        binding.retryButton.setOnClickListener(ignored -> load());
        load();
    }

    private void load() {
        loadLabels();
        observeAssignments();
    }

    private void loadLabels() {
        catalogRepository.getAllCategories().addOnCompleteListener(requireActivity(), task -> {
            if (!isAdded() || binding == null) {
                return;
            }
            if (!task.isSuccessful() || task.getResult() == null) {
                showLabelError(task.getException());
                return;
            }
            categoryNames.clear();
            for (DataSnapshot child : task.getResult().getChildren()) {
                Category category = child.getValue(Category.class);
                if (category != null && category.getCategoryId() != null) {
                    categoryNames.put(category.getCategoryId(), category.getName());
                }
            }
            setAdapterLabels();
        });
        catalogRepository.getAllLocations().addOnCompleteListener(requireActivity(), task -> {
            if (!isAdded() || binding == null) {
                return;
            }
            if (!task.isSuccessful() || task.getResult() == null) {
                showLabelError(task.getException());
                return;
            }
            locationNames.clear();
            for (DataSnapshot child : task.getResult().getChildren()) {
                Location location = child.getValue(Location.class);
                if (location != null && location.getLocationId() != null) {
                    locationNames.put(location.getLocationId(), locationLabel(location));
                }
            }
            setAdapterLabels();
        });
    }

    private void setupFilters() {
        binding.filterButton.setOnClickListener(ignored -> showFilterSheet());
        binding.statusChips.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty() || changingStatusChip) return;
            int checkedId = checkedIds.get(0);
            selectedStatusPosition = checkedId == R.id.chip_status_primary
                    ? 1 : checkedId == R.id.chip_status_secondary ? 2 : 0;
            renderFiltered();
        });
    }

    private void showFilterSheet() {
        if (binding == null) return;
        filterDialog = new BottomSheetDialog(requireContext());
        activeFilterBinding = DialogStaffWorkFiltersBinding.inflate(
                LayoutInflater.from(requireContext()));
        DialogStaffWorkFiltersBinding sheet = activeFilterBinding;
        String[] labels = {
                getString(R.string.staff_filter_all_priorities),
                getString(R.string.priority_low),
                getString(R.string.priority_medium),
                getString(R.string.priority_high)
        };
        ArrayAdapter<String> priorityAdapter = new ArrayAdapter<>(
                requireContext(), R.layout.item_lost_found_dropdown, labels);
        sheet.priorityFilter.setAdapter(priorityAdapter);
        sheet.priorityFilter.setText(labels[selectedPriorityPosition], false);
        sheet.priorityFilter.setOnClickListener(
                ignored -> sheet.priorityFilter.showDropDown());
        sheet.priorityFilter.setOnItemClickListener((parent, selected, position, id) -> {
            selectedPriorityPosition = position;
            updateActiveFilters();
            renderFiltered();
        });
        sheet.clearFilters.setOnClickListener(ignored -> {
            selectedStatusPosition = 0;
            selectedPriorityPosition = 0;
            changingStatusChip = true;
            binding.statusChips.check(R.id.chip_status_all);
            changingStatusChip = false;
            binding.searchInput.setText("");
            updateActiveFilters();
            renderFiltered();
            sheet.priorityFilter.setText(labels[0], false);
        });
        sheet.applyFilters.setOnClickListener(ignored -> filterDialog.dismiss());
        filterDialog.setOnDismissListener(ignored -> {
            activeFilterBinding = null;
            filterDialog = null;
        });
        filterDialog.setContentView(sheet.getRoot());
        filterDialog.show();
    }

    private void observeAssignments() {
        User user = UserSession.getCurrentUser();
        if (binding == null || user == null) {
            return;
        }
        if (subscription != null) {
            subscription.close();
        }
        binding.listProgress.setVisibility(View.VISIBLE);
        binding.listMessage.setVisibility(View.GONE);
        binding.retryButton.setVisibility(View.GONE);
        subscription = repository.observeStaffAssignments(
                user.getUid(),
                new ComplaintRepository.ComplaintListener() {
                    @Override
                    public void onChanged(@NonNull List<Complaint> complaints) {
                        if (!isAdded() || binding == null) {
                            return;
                        }
                        binding.listProgress.setVisibility(View.GONE);
                        binding.listMessage.setVisibility(View.GONE);
                        binding.retryButton.setVisibility(View.GONE);
                        assignments = new ArrayList<>(complaints);
                        renderFiltered();
                    }

                    @Override
                    public void onError(@NonNull DatabaseError error) {
                        showError(error);
                    }
                });
    }

    private void renderFiltered() {
        if (binding == null || adapter == null) {
            return;
        }
        String query = binding.searchInput.getText() == null
                ? ""
                : binding.searchInput.getText().toString().trim().toLowerCase(Locale.ROOT);
        int statusPosition = selectedStatusPosition;
        int priorityPosition = selectedPriorityPosition;
        List<Complaint> filtered = new ArrayList<>();
        for (Complaint complaint : assignments) {
            if (!matchesMode(complaint) || !matchesStatus(complaint, statusPosition)
                    || !matchesPriority(complaint, priorityPosition)
                    || !matchesSearch(complaint, query)) {
                continue;
            }
            filtered.add(complaint);
        }
        filtered.sort(Comparator.comparingLong(Complaint::getUpdatedAt).reversed());
        adapter.submitList(filtered);
        updateActiveFilters();
        boolean empty = filtered.isEmpty();
        binding.listMessage.setVisibility(empty ? View.VISIBLE : View.GONE);
        if (empty) {
            binding.listMessage.setText(
                    assignments.isEmpty() && !historyMode
                            ? R.string.staff_work_empty
                            : R.string.staff_no_work_matches);
        }
    }

    private void setAdapterLabels() {
        if (adapter != null) {
            adapter.setLabels(categoryNames, locationNames);
        }
    }

    private void updateActiveFilters() {
        if (binding == null) return;
        binding.activeFilters.removeAllViews();
        if (selectedPriorityPosition <= 0) {
            binding.activeFilters.setVisibility(View.GONE);
        } else {
            String priority = priorityLabel(selectedPriorityPosition);
            Chip chip = new Chip(requireContext());
            chip.setText(getString(
                    R.string.staff_priority_filter_selected,
                    getString(R.string.filter_priority),
                    priority));
            chip.setTextAppearance(R.style.TextAppearance_UniFix_Chip);
            chip.setTextColor(ContextCompat.getColor(requireContext(), R.color.primary_text));
            chip.setChipBackgroundColorResource(R.color.secondary_background);
            chip.setCloseIconVisible(true);
            chip.setOnCloseIconClickListener(ignored -> {
                selectedPriorityPosition = 0;
                updateActiveFilters();
                renderFiltered();
            });
            binding.activeFilters.addView(chip);
            binding.activeFilters.setVisibility(View.VISIBLE);
        }
        if (activeFilterBinding != null) {
            String[] labels = {
                    getString(R.string.staff_filter_all_priorities),
                    getString(R.string.priority_low),
                    getString(R.string.priority_medium),
                    getString(R.string.priority_high)
            };
            activeFilterBinding.priorityFilter.setText(
                    labels[selectedPriorityPosition], false);
        }
    }

    private String priorityLabel(int position) {
        if (position == 1) return getString(R.string.priority_low);
        if (position == 2) return getString(R.string.priority_medium);
        return getString(R.string.priority_high);
    }

    private boolean matchesMode(Complaint complaint) {
        if (historyMode) {
            return Complaint.STATUS_RESOLVED.equals(complaint.getStatus())
                    || Complaint.STATUS_CLOSED.equals(complaint.getStatus());
        }
        return Complaint.STATUS_ASSIGNED.equals(complaint.getStatus())
                || Complaint.STATUS_IN_PROGRESS.equals(complaint.getStatus());
    }

    private boolean matchesStatus(Complaint complaint, int position) {
        if (position <= 0) {
            return true;
        }
        if (historyMode) {
            return position == 1
                    ? Complaint.STATUS_RESOLVED.equals(complaint.getStatus())
                    : Complaint.STATUS_CLOSED.equals(complaint.getStatus());
        }
        return position == 1
                ? Complaint.STATUS_ASSIGNED.equals(complaint.getStatus())
                : Complaint.STATUS_IN_PROGRESS.equals(complaint.getStatus());
    }

    private boolean matchesPriority(Complaint complaint, int position) {
        if (position <= 0) {
            return true;
        }
        String priority = position == 1
                ? Complaint.PRIORITY_LOW
                : position == 2 ? Complaint.PRIORITY_MEDIUM : Complaint.PRIORITY_HIGH;
        return priority.equals(complaint.getPriority());
    }

    private static boolean matchesSearch(Complaint complaint, String query) {
        return query.isEmpty()
                || value(complaint.getComplaintReference()).contains(query)
                || value(complaint.getTitle()).contains(query);
    }

    private static String value(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT);
    }

    private void openWork(@NonNull Complaint complaint) {
        Bundle arguments = new Bundle();
        arguments.putString("complaintId", complaint.getComplaintId());
        NavHostFragment.findNavController(this).navigate(R.id.staffWorkDetail, arguments);
    }

    private void showError(DatabaseError error) {
        if (!isAdded() || binding == null) {
            return;
        }
        binding.listProgress.setVisibility(View.GONE);
        binding.listMessage.setText(AuthErrorMessages.fromDatabase(error));
        binding.listMessage.setVisibility(View.VISIBLE);
        binding.retryButton.setVisibility(View.VISIBLE);
    }

    private void showError(Exception exception) {
        if (!isAdded() || binding == null) {
            return;
        }
        binding.listProgress.setVisibility(View.GONE);
        binding.listMessage.setText(AuthErrorMessages.fromDatabase(exception));
        binding.listMessage.setVisibility(View.VISIBLE);
        binding.retryButton.setVisibility(View.VISIBLE);
    }

    private void showLabelError(Exception exception) {
        if (!isAdded() || binding == null) {
            return;
        }
        Snackbar.make(
                binding.getRoot(),
                AuthErrorMessages.fromDatabase(exception),
                Snackbar.LENGTH_LONG)
                .setAction(R.string.component_retry, ignored -> loadLabels())
                .show();
    }

    private static String locationLabel(Location location) {
        StringBuilder label = new StringBuilder(location.getBuilding());
        if (location.getFloor() != null && !location.getFloor().isEmpty()) {
            label.append(", ").append(location.getFloor());
        }
        if (location.getRoom() != null && !location.getRoom().isEmpty()) {
            label.append(", ").append(location.getRoom());
        }
        return label.toString();
    }

    @Override
    public void onDestroyView() {
        if (subscription != null) {
            subscription.close();
            subscription = null;
        }
        if (filterDialog != null) {
            filterDialog.dismiss();
            filterDialog = null;
        }
        activeFilterBinding = null;
        binding = null;
        adapter = null;
        assignments.clear();
        super.onDestroyView();
    }
}
