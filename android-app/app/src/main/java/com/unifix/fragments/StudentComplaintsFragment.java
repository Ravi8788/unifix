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
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.firebase.database.DataSnapshot;
import com.unifix.R;
import com.unifix.adapters.ComplaintAdapter;
import com.unifix.databinding.FragmentStudentComplaintsBinding;
import com.unifix.models.Category;
import com.unifix.models.Complaint;
import com.unifix.models.Location;
import com.unifix.models.User;
import com.unifix.repositories.CatalogRepository;
import com.unifix.repositories.ComplaintRepository;
import com.unifix.services.AuthErrorMessages;
import com.unifix.services.UserSession;
import com.unifix.utils.SpinnerSelectionListener;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class StudentComplaintsFragment extends Fragment {
    private FragmentStudentComplaintsBinding binding;
    private final ComplaintRepository complaintRepository = new ComplaintRepository();
    private final CatalogRepository catalogRepository = new CatalogRepository();
    private ComplaintRepository.Subscription subscription;
    private ComplaintAdapter adapter;
    private final List<Complaint> complaints = new ArrayList<>();
    private final Map<String, String> categoryNames = new HashMap<>();
    private final Map<String, String> locationNames = new HashMap<>();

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
        binding.resetFiltersButton.setOnClickListener(ignored -> resetFilters());
        loadLabels();
        observeComplaints();
    }

    private void setupFilters() {
        String[] statuses = {
                getString(R.string.filter_all),
                getString(R.string.status_submitted),
                getString(R.string.status_under_review),
                getString(R.string.status_assigned),
                getString(R.string.status_in_progress),
                getString(R.string.status_resolved),
                getString(R.string.status_closed),
                getString(R.string.status_rejected)
        };
        String[] priorities = {
                getString(R.string.filter_all),
                getString(R.string.priority_low),
                getString(R.string.priority_medium),
                getString(R.string.priority_high)
        };
        setSpinner(binding.statusFilter, statuses);
        setSpinner(binding.priorityFilter, priorities);
        binding.statusFilter.setOnItemSelectedListener(new SpinnerSelectionListener(this::render));
        binding.priorityFilter.setOnItemSelectedListener(new SpinnerSelectionListener(this::render));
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

    private void loadLabels() {
        catalogRepository.getAllCategories().addOnCompleteListener(requireActivity(), task -> {
            if (!isAdded() || binding == null || !task.isSuccessful() || task.getResult() == null) {
                return;
            }
            categoryNames.clear();
            for (DataSnapshot child : task.getResult().getChildren()) {
                Category category = child.getValue(Category.class);
                if (category != null) {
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
        binding.listProgress.setVisibility(View.VISIBLE);
        binding.listMessage.setVisibility(View.GONE);
        binding.retryButton.setVisibility(View.GONE);
        subscription = complaintRepository.observeStudentComplaints(
                user.getUid(),
                new ComplaintRepository.ComplaintListener() {
                    @Override
                    public void onChanged(@NonNull List<Complaint> result) {
                        if (!isAdded() || binding == null) {
                            return;
                        }
                        binding.listProgress.setVisibility(View.GONE);
                        complaints.clear();
                        complaints.addAll(result);
                        render();
                    }

                    @Override
                    public void onError(
                            @NonNull com.google.firebase.database.DatabaseError error
                    ) {
                        if (!isAdded() || binding == null) {
                            return;
                        }
                        binding.listProgress.setVisibility(View.GONE);
                        binding.listMessage.setText(AuthErrorMessages.fromDatabase(error));
                        binding.listMessage.setVisibility(View.VISIBLE);
                        binding.retryButton.setVisibility(View.VISIBLE);
                    }
                });
    }

    private void render() {
        if (binding == null || adapter == null) {
            return;
        }
        String query = binding.searchInput.getEditText().getText().toString()
                .trim().toLowerCase(Locale.ROOT);
        String status = selectedStatus(binding.statusFilter.getSelectedItemPosition());
        String priority = selectedPriority(binding.priorityFilter.getSelectedItemPosition());
        List<Complaint> visible = new ArrayList<>();
        for (Complaint complaint : complaints) {
            if (!status.isEmpty() && !status.equals(complaint.getStatus())) {
                continue;
            }
            if (!priority.isEmpty() && !priority.equals(complaint.getPriority())) {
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
        if (visible.isEmpty()) {
            if (complaints.isEmpty()) {
                binding.listMessage.setText(R.string.student_complaints_empty);
            } else if (!query.isEmpty()) {
                binding.listMessage.setText(R.string.complaints_search_no_matches);
            } else if (!status.isEmpty() || !priority.isEmpty()) {
                binding.listMessage.setText(R.string.complaints_filter_no_matches);
            } else {
                binding.listMessage.setText(R.string.complaints_no_matches);
            }
            binding.listMessage.setVisibility(View.VISIBLE);
        } else {
            binding.listMessage.setVisibility(View.GONE);
        }
    }

    private void resetFilters() {
        if (binding == null) return;
        binding.searchInput.getEditText().setText("");
        binding.statusFilter.setSelection(0);
        binding.priorityFilter.setSelection(0);
        render();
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

    private String selectedStatus(int position) {
        String[] values = {
                "",
                Complaint.STATUS_SUBMITTED,
                Complaint.STATUS_UNDER_REVIEW,
                Complaint.STATUS_ASSIGNED,
                Complaint.STATUS_IN_PROGRESS,
                Complaint.STATUS_RESOLVED,
                Complaint.STATUS_CLOSED,
                Complaint.STATUS_REJECTED
        };
        return position >= 0 && position < values.length ? values[position] : "";
    }

    private String selectedPriority(int position) {
        String[] values = {
                "",
                Complaint.PRIORITY_LOW,
                Complaint.PRIORITY_MEDIUM,
                Complaint.PRIORITY_HIGH
        };
        return position >= 0 && position < values.length ? values[position] : "";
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
