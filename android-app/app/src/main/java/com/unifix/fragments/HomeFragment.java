package com.unifix.fragments;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.unifix.R;
import com.unifix.adapters.ComplaintAdapter;
import com.unifix.databinding.ComponentStatCardBinding;
import com.unifix.databinding.FragmentHomeBinding;
import com.unifix.models.Category;
import com.unifix.models.Complaint;
import com.unifix.models.Location;
import com.unifix.models.User;
import com.unifix.repositories.CatalogRepository;
import com.unifix.repositories.ComplaintRepository;
import com.unifix.repositories.NotificationRepository;
import com.unifix.services.AuthErrorMessages;
import com.unifix.services.UserSession;
import com.unifix.utils.ComplaintMetrics;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class HomeFragment extends Fragment {
    private FragmentHomeBinding binding;
    private final ComplaintRepository complaintRepository = new ComplaintRepository();
    private final CatalogRepository catalogRepository = new CatalogRepository();
    private ComplaintRepository.Subscription complaintSubscription;
    private ComplaintRepository.Subscription notificationSubscription;
    private ComplaintAdapter complaintAdapter;
    private final Map<String, String> categoryNames = new HashMap<>();
    private final Map<String, String> locationNames = new HashMap<>();

    public HomeFragment() {
        super(R.layout.fragment_home);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull android.view.LayoutInflater inflater,
            @Nullable android.view.ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentHomeBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        User user = UserSession.getCurrentUser();
        binding.studentName.setText(user == null ? "" : user.getName());
        binding.notificationButton.setOnClickListener(ignored ->
                NavHostFragment.findNavController(this)
                        .navigate(R.id.action_studentHome_to_studentNotifications));
        setStat(binding.totalCount, R.string.metric_total, "—", R.drawable.ic_complaints);
        setStat(binding.pendingCount, R.string.metric_pending, "—", R.drawable.ic_history);
        setStat(binding.inProgressCount, R.string.metric_in_progress, "—", R.drawable.ic_complaints);
        setStat(binding.resolvedCount, R.string.metric_resolved, "—", R.drawable.ic_check_circle);

        complaintAdapter = new ComplaintAdapter(this::openComplaint);
        binding.recentComplaintsList.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.recentComplaintsList.setAdapter(complaintAdapter);
        binding.reportProblemButton.setOnClickListener(ignored ->
                NavHostFragment.findNavController(this)
                        .navigate(R.id.action_studentHome_to_reportProblem));
        binding.seeAllComplaintsButton.setOnClickListener(ignored ->
                NavHostFragment.findNavController(this)
                        .navigate(R.id.action_studentHome_to_studentComplaints));
        binding.lostFoundReportLost.setOnClickListener(ignored ->
                NavHostFragment.findNavController(this)
                        .navigate(R.id.action_studentHome_to_studentLostFound));
        binding.lostFoundReportFound.setOnClickListener(ignored ->
                NavHostFragment.findNavController(this)
                        .navigate(R.id.action_studentHome_to_studentLostFound));
        binding.lostFoundBrowse.setOnClickListener(ignored ->
                NavHostFragment.findNavController(this)
                        .navigate(R.id.action_studentHome_to_studentLostFound));
        binding.dashboardRetryButton.setOnClickListener(ignored -> observeComplaints());
        loadCatalogLabels();
        observeComplaints();
        observeNotifications();
    }

    private void loadCatalogLabels() {
        catalogRepository.getAllCategories().addOnCompleteListener(requireActivity(), task -> {
            if (!isAdded() || binding == null || !task.isSuccessful() || task.getResult() == null) {
                return;
            }
            categoryNames.clear();
            for (com.google.firebase.database.DataSnapshot child : task.getResult().getChildren()) {
                Category category = child.getValue(Category.class);
                if (category != null) {
                    categoryNames.put(category.getCategoryId(), category.getName());
                }
            }
            refreshAdapterLabels();
        });
        catalogRepository.getAllLocations().addOnCompleteListener(requireActivity(), task -> {
            if (!isAdded() || binding == null || !task.isSuccessful() || task.getResult() == null) {
                return;
            }
            locationNames.clear();
            for (com.google.firebase.database.DataSnapshot child : task.getResult().getChildren()) {
                Location location = child.getValue(Location.class);
                if (location != null) {
                    locationNames.put(location.getLocationId(), locationLabel(location));
                }
            }
            refreshAdapterLabels();
        });
    }

    private void observeComplaints() {
        if (binding == null) {
            return;
        }
        User user = UserSession.getCurrentUser();
        if (user == null || !User.ROLE_STUDENT.equals(user.getRole())) {
            return;
        }
        if (complaintSubscription != null) {
            complaintSubscription.close();
        }
        binding.dashboardProgress.setVisibility(View.VISIBLE);
        binding.dashboardRetryButton.setVisibility(View.GONE);
        binding.dashboardMessage.setVisibility(View.GONE);
        complaintSubscription = complaintRepository.observeStudentComplaints(
                user.getUid(),
                new ComplaintRepository.ComplaintListener() {
                    @Override
                    public void onChanged(@NonNull List<Complaint> complaints) {
                        if (!isAdded() || binding == null) {
                            return;
                        }
                        binding.dashboardProgress.setVisibility(View.GONE);
                        ComplaintMetrics.StudentCounts counts =
                                ComplaintMetrics.forStudent(complaints);
                        binding.totalCount.value.setText(String.valueOf(counts.total));
                        binding.pendingCount.value.setText(String.valueOf(counts.pending));
                        binding.inProgressCount.value.setText(String.valueOf(counts.inProgress));
                        binding.resolvedCount.value.setText(String.valueOf(counts.resolved));
                        List<Complaint> recent = new ArrayList<>(
                                complaints.subList(0, Math.min(5, complaints.size())));
                        complaintAdapter.submitList(recent);
                        refreshAdapterLabels();
                        if (complaints.isEmpty()) {
                            binding.dashboardMessage.setText(R.string.student_complaints_empty);
                            binding.dashboardMessage.setVisibility(View.VISIBLE);
                        } else {
                            binding.dashboardMessage.setVisibility(View.GONE);
                        }
                    }

                    @Override
                    public void onError(@NonNull com.google.firebase.database.DatabaseError error) {
                        if (!isAdded() || binding == null) {
                            return;
                        }
                        binding.dashboardProgress.setVisibility(View.GONE);
                        binding.dashboardMessage.setText(AuthErrorMessages.fromDatabase(error));
                        binding.dashboardMessage.setVisibility(View.VISIBLE);
                        binding.dashboardRetryButton.setVisibility(View.VISIBLE);
                    }
                });
    }

    private void observeNotifications() {
        User user = UserSession.getCurrentUser();
        if (binding == null || user == null) {
            return;
        }
        if (notificationSubscription != null) {
            notificationSubscription.close();
        }
        NotificationRepository repository = new NotificationRepository();
        notificationSubscription = repository.observe(
                user.getUid(),
                new NotificationRepository.Listener() {
                    @Override
                    public void onChanged(@NonNull java.util.List<com.unifix.models.NotificationRecord> notifications) {
                        if (!isAdded() || binding == null) {
                            return;
                        }
                        int unread = 0;
                        for (com.unifix.models.NotificationRecord notification : notifications) {
                            if (!notification.getIsRead()) {
                                unread++;
                            }
                        }
                        if (unread == 0) {
                            binding.unreadBadge.setVisibility(View.GONE);
                        } else {
                            binding.unreadBadge.setText(unread > 99 ? "99+" : String.valueOf(unread));
                            binding.unreadBadge.setVisibility(View.VISIBLE);
                        }
                    }

                    @Override
                    public void onError(@NonNull com.google.firebase.database.DatabaseError error) {
                        if (!isAdded() || binding == null) {
                            return;
                        }
                        binding.unreadBadge.setVisibility(View.GONE);
                    }
                });
    }

    private void openComplaint(@NonNull Complaint complaint) {
        Bundle arguments = new Bundle();
        arguments.putString("complaintId", complaint.getComplaintId());
        NavHostFragment.findNavController(this).navigate(R.id.complaintDetail, arguments);
    }

    private void refreshAdapterLabels() {
        if (complaintAdapter != null) {
            complaintAdapter.setLabels(categoryNames, locationNames);
        }
    }

    private static void setStat(
            ComponentStatCardBinding stat,
            int label,
            String value,
            int icon
    ) {
        stat.label.setText(label);
        stat.value.setText(value);
        stat.icon.setImageResource(icon);
        stat.iconContainer.setBackgroundResource(R.drawable.bg_icon_tinted);
        stat.supportingText.setVisibility(View.GONE);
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
        if (complaintSubscription != null) {
            complaintSubscription.close();
            complaintSubscription = null;
        }
        if (notificationSubscription != null) {
            notificationSubscription.close();
            notificationSubscription = null;
        }
        binding.recentComplaintsList.setAdapter(null);
        complaintAdapter = null;
        binding = null;
        super.onDestroyView();
    }
}
