package com.unifix.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.android.material.snackbar.Snackbar;
import com.unifix.R;
import com.unifix.adapters.ComplaintAdapter;
import com.unifix.databinding.FragmentStaffDashboardBinding;
import com.unifix.models.Category;
import com.unifix.models.Complaint;
import com.unifix.models.Location;
import com.unifix.models.User;
import com.unifix.repositories.CatalogRepository;
import com.unifix.repositories.ComplaintRepository;
import com.unifix.services.AuthErrorMessages;
import com.unifix.services.AuthNavigator;
import com.unifix.services.UserSession;
import com.unifix.utils.StaffWorkMetrics;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import android.content.res.ColorStateList;

public final class StaffDashboardFragment extends Fragment {
    private FragmentStaffDashboardBinding binding;
    private final ComplaintRepository complaintRepository = new ComplaintRepository();
    private final CatalogRepository catalogRepository = new CatalogRepository();
    private ComplaintRepository.Subscription subscription;
    private ComplaintAdapter recentAdapter;
    private ComplaintAdapter highPriorityAdapter;
    private final Map<String, String> categoryNames = new HashMap<>();
    private final Map<String, String> locationNames = new HashMap<>();

    public StaffDashboardFragment() {
        super(R.layout.fragment_staff_dashboard);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentStaffDashboardBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        User user = UserSession.getCurrentUser();
        if (user == null || !User.ROLE_STAFF.equals(user.getRole()) || !user.getIsActive()) {
            AuthNavigator.openLogin(this, getString(R.string.session_expired));
            return;
        }
        binding.toolbar.getRoot().setTitle(R.string.nav_dashboard);
        binding.toolbar.getRoot().setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_notifications) {
                NavHostFragment.findNavController(this).navigate(R.id.staffNotifications);
                return true;
            }
            return false;
        });
        binding.staffWelcome.setText(getString(R.string.staff_dashboard_welcome, user.getName()));
        binding.viewAssignedWork.setOnClickListener(
                ignored -> NavHostFragment.findNavController(this).navigate(R.id.staffAssignedWork));
        binding.dashboardRetry.setOnClickListener(ignored -> load());
        recentAdapter = createAdapter();
        highPriorityAdapter = createAdapter();
        setupList(binding.recentWorkList, recentAdapter);
        setupList(binding.highPriorityList, highPriorityAdapter);
        setCountLabels();
        binding.dashboardProgress.setVisibility(View.VISIBLE);
        load();
    }

    private void load() {
        loadLabels();
        observeAssignments();
    }

    private ComplaintAdapter createAdapter() {
        ComplaintAdapter adapter = new ComplaintAdapter(complaint -> {
            Bundle arguments = new Bundle();
            arguments.putString("complaintId", complaint.getComplaintId());
            NavHostFragment.findNavController(this)
                    .navigate(R.id.staffWorkDetail, arguments);
        });
        adapter.setActionLabel(R.string.staff_update_task);
        return adapter;
    }

    private void setupList(
            androidx.recyclerview.widget.RecyclerView list,
            ComplaintAdapter adapter
    ) {
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);
    }

    private void setCountLabels() {
        binding.countNewlyAssigned.label.setText(R.string.staff_count_assigned);
        binding.countInProgress.label.setText(R.string.staff_count_in_progress);
        binding.countResolved.label.setText(R.string.staff_count_completed);
        styleCountCard(binding.countNewlyAssigned, R.drawable.ic_complaints,
                R.color.primary_soft, R.color.primary);
        styleCountCard(binding.countInProgress, R.drawable.ic_complaints,
                R.color.info_soft, R.color.info);
        styleCountCard(binding.countResolved, R.drawable.ic_check_circle,
                R.color.success_soft, R.color.success);
    }

    private static void styleCountCard(
            com.unifix.databinding.ComponentStaffStatCardBinding stat,
            int icon,
            int backgroundColor,
            int iconColor
    ) {
        stat.icon.setImageResource(icon);
        stat.getRoot().setCardBackgroundColor(
                ContextCompat.getColor(stat.getRoot().getContext(), backgroundColor));
        ImageViewCompat.setImageTintList(
                stat.icon,
                ColorStateList.valueOf(ContextCompat.getColor(stat.icon.getContext(), iconColor)));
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

    private void observeAssignments() {
        User user = UserSession.getCurrentUser();
        if (binding == null || user == null) {
            return;
        }
        if (subscription != null) {
            subscription.close();
        }
        binding.dashboardProgress.setVisibility(View.VISIBLE);
        binding.dashboardError.setVisibility(View.GONE);
        binding.dashboardRetry.setVisibility(View.GONE);
        subscription = complaintRepository.observeStaffAssignments(
                user.getUid(),
                new ComplaintRepository.ComplaintListener() {
                    @Override
                    public void onChanged(@NonNull List<Complaint> complaints) {
                        if (!isAdded() || binding == null) {
                            return;
                        }
                        binding.dashboardProgress.setVisibility(View.GONE);
                        binding.dashboardError.setVisibility(View.GONE);
                        binding.dashboardRetry.setVisibility(View.GONE);
                        render(complaints);
                    }

                    @Override
                    public void onError(@NonNull DatabaseError error) {
                        showError(error);
                    }
                });
    }

    private void render(List<Complaint> complaints) {
        if (binding == null) {
            return;
        }
        List<Complaint> ordered = new ArrayList<>(complaints);
        ordered.sort(Comparator.comparingLong(Complaint::getCreatedAt).reversed());
        StaffWorkMetrics.Counts counts = StaffWorkMetrics.summarize(ordered);
        binding.countNewlyAssigned.value.setText(
                String.valueOf(counts.newlyAssigned + counts.accepted));
        binding.countInProgress.value.setText(String.valueOf(counts.inProgress));
        binding.countResolved.value.setText(String.valueOf(counts.resolved));

        List<Complaint> recent = ordered.subList(0, Math.min(3, ordered.size()));
        recentAdapter.submitList(new ArrayList<>(recent));
        binding.recentMessage.setVisibility(recent.isEmpty() ? View.VISIBLE : View.GONE);

        List<Complaint> highPriority = new ArrayList<>();
        for (Complaint complaint : ordered) {
            boolean open = Complaint.STATUS_ASSIGNED.equals(complaint.getStatus())
                    || Complaint.STATUS_IN_PROGRESS.equals(complaint.getStatus());
            if (open && Complaint.PRIORITY_HIGH.equals(complaint.getPriority())) {
                highPriority.add(complaint);
            }
            if (highPriority.size() == 3) {
                break;
            }
        }
        highPriorityAdapter.submitList(highPriority);
        binding.highPriorityMessage.setVisibility(
                highPriority.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void setAdapterLabels() {
        if (recentAdapter != null) {
            recentAdapter.setLabels(categoryNames, locationNames);
        }
        if (highPriorityAdapter != null) {
            highPriorityAdapter.setLabels(categoryNames, locationNames);
        }
    }

    private void showError(DatabaseError error) {
        if (!isAdded() || binding == null) {
            return;
        }
        binding.dashboardProgress.setVisibility(View.GONE);
        binding.dashboardError.setText(AuthErrorMessages.fromDatabase(error));
        binding.dashboardError.setVisibility(View.VISIBLE);
        binding.dashboardRetry.setVisibility(View.VISIBLE);
    }

    private void showError(Exception exception) {
        if (!isAdded() || binding == null) {
            return;
        }
        binding.dashboardProgress.setVisibility(View.GONE);
        binding.dashboardError.setText(AuthErrorMessages.fromDatabase(exception));
        binding.dashboardError.setVisibility(View.VISIBLE);
        binding.dashboardRetry.setVisibility(View.VISIBLE);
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
        binding = null;
        recentAdapter = null;
        highPriorityAdapter = null;
        super.onDestroyView();
    }
}
