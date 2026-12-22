package com.unifix.fragments;

import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.GridLayout;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textview.MaterialTextView;
import com.google.firebase.database.DataSnapshot;
import com.unifix.R;
import com.unifix.adapters.ComplaintAdapter;
import com.unifix.databinding.FragmentAdminDashboardBinding;
import com.unifix.models.Category;
import com.unifix.models.Complaint;
import com.unifix.models.Location;
import com.unifix.models.User;
import com.unifix.repositories.AdminMetricsRepository;
import com.unifix.repositories.CatalogRepository;
import com.unifix.repositories.ComplaintRepository;
import com.unifix.services.AuthErrorMessages;
import com.unifix.services.UserSession;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class AdminDashboardFragment extends Fragment {
    private FragmentAdminDashboardBinding binding;
    private final ComplaintRepository complaintRepository = new ComplaintRepository();
    private final CatalogRepository catalogRepository = new CatalogRepository();
    private final AdminMetricsRepository metricsRepository = new AdminMetricsRepository();
    private ComplaintRepository.Subscription complaintSubscription;
    private AdminMetricsRepository.Subscription metricsSubscription;
    private AdminMetricsRepository.Metrics metrics;
    private ComplaintAdapter recentAdapter;
    private ComplaintAdapter reviewAdapter;
    private ComplaintAdapter assignmentAdapter;
    private final Map<String, String> categoryNames = new HashMap<>();
    private final Map<String, String> locationNames = new HashMap<>();
    private List<Complaint> complaints = new ArrayList<>();
    private boolean complaintsReady;

    public AdminDashboardFragment() {
        super(R.layout.fragment_admin_dashboard);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentAdminDashboardBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        User user = UserSession.getCurrentUser();
        if (user == null || !User.ROLE_ADMIN.equals(user.getRole()) || !user.getIsActive()) {
            return;
        }
        binding.adminName.setText(user.getName());
        binding.toolbar.getRoot().setTitle(R.string.nav_dashboard);
        binding.toolbar.getRoot().setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_notifications) {
                NavHostFragment.findNavController(this).navigate(R.id.adminNotifications);
                return true;
            }
            return false;
        });
        binding.quickReviewButton.setOnClickListener(ignored ->
                NavHostFragment.findNavController(this).navigate(R.id.adminComplaints));
        binding.quickManagementButton.setOnClickListener(ignored ->
                NavHostFragment.findNavController(this).navigate(R.id.adminManagement));
        binding.dashboardRetry.setOnClickListener(ignored -> load());

        recentAdapter = createAdapter();
        reviewAdapter = createAdapter();
        assignmentAdapter = createAdapter();
        setupList(binding.recentList, recentAdapter);
        setupList(binding.awaitingReviewList, reviewAdapter);
        setupList(binding.awaitingAssignmentList, assignmentAdapter);
        load();
    }

    private ComplaintAdapter createAdapter() {
        return new ComplaintAdapter(complaint -> {
            Bundle arguments = new Bundle();
            arguments.putString("complaintId", complaint.getComplaintId());
            NavHostFragment.findNavController(this)
                    .navigate(R.id.complaintDetail, arguments);
        });
    }

    private void setupList(
            androidx.recyclerview.widget.RecyclerView list,
            ComplaintAdapter adapter
    ) {
        list.setLayoutManager(new LinearLayoutManager(requireContext()));
        list.setAdapter(adapter);
    }

    private void load() {
        if (binding == null) {
            return;
        }
        metrics = null;
        complaintsReady = false;
        complaints.clear();
        binding.adminStatsGrid.setVisibility(View.GONE);
        binding.dashboardProgress.setVisibility(View.VISIBLE);
        binding.dashboardMessage.setVisibility(View.GONE);
        binding.dashboardRetry.setVisibility(View.GONE);
        loadLabels();
        observeMetrics();
        observeComplaints();
    }

    private void observeComplaints() {
        if (complaintSubscription != null) {
            complaintSubscription.close();
        }
        complaintSubscription = complaintRepository.observeAllAdminComplaints(
                new ComplaintRepository.ComplaintListener() {
                    @Override
                    public void onChanged(@NonNull List<Complaint> result) {
                        if (!isAdded() || binding == null) {
                            return;
                        }
                        complaints = new ArrayList<>(result);
                        complaintsReady = true;
                        binding.dashboardProgress.setVisibility(
                                metrics == null ? View.VISIBLE : View.GONE);
                        renderDashboard();
                    }

                    @Override
                    public void onError(
                            @NonNull com.google.firebase.database.DatabaseError error
                    ) {
                        if (!isAdded() || binding == null) {
                            return;
                        }
                        complaintsReady = false;
                        binding.adminStatsGrid.setVisibility(View.GONE);
                        binding.dashboardProgress.setVisibility(View.GONE);
                        binding.dashboardMessage.setText(AuthErrorMessages.fromDatabase(error));
                        binding.dashboardMessage.setVisibility(View.VISIBLE);
                        binding.dashboardRetry.setVisibility(View.VISIBLE);
                    }
                });
    }

    private void observeMetrics() {
        if (metricsSubscription != null) metricsSubscription.close();
        metricsSubscription = metricsRepository.observe(new AdminMetricsRepository.Listener() {
            @Override
            public void onChanged(@NonNull AdminMetricsRepository.Metrics result) {
                if (!isAdded() || binding == null) return;
                metrics = result;
                binding.dashboardProgress.setVisibility(View.GONE);
                binding.dashboardMessage.setVisibility(View.GONE);
                binding.dashboardRetry.setVisibility(View.GONE);
                renderDashboard();
            }

            @Override
            public void onError(@NonNull com.google.firebase.database.DatabaseError error,
                                @NonNull String path) {
                if (!isAdded() || binding == null) return;
                metrics = null;
                binding.dashboardProgress.setVisibility(View.GONE);
                binding.adminStatsGrid.setVisibility(View.GONE);
                binding.dashboardMessage.setText(AuthErrorMessages.fromDatabase(
                        error, path));
                binding.dashboardMessage.setVisibility(View.VISIBLE);
                binding.dashboardRetry.setVisibility(View.VISIBLE);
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
            setAdapterLabels();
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
            setAdapterLabels();
        });
    }

    private void renderDashboard() {
        if (binding == null) {
            return;
        }
        if (metrics == null || !complaintsReady) {
            binding.adminStatsGrid.setVisibility(View.GONE);
            return;
        }
        binding.adminStatsGrid.setVisibility(View.VISIBLE);
        int submitted = count(Complaint.STATUS_SUBMITTED);
        int underReview = count(Complaint.STATUS_UNDER_REVIEW);
        int assigned = count(Complaint.STATUS_ASSIGNED);
        int inProgress = count(Complaint.STATUS_IN_PROGRESS);
        int resolved = count(Complaint.STATUS_RESOLVED);
        int closed = count(Complaint.STATUS_CLOSED);
        int rejected = count(Complaint.STATUS_REJECTED);
        List<Metric> metrics = new ArrayList<>();
        metrics.add(new Metric(getString(R.string.metric_total), complaints.size()));
        metrics.add(new Metric(getString(R.string.status_submitted), submitted));
        metrics.add(new Metric(getString(R.string.status_under_review), underReview));
        metrics.add(new Metric(getString(R.string.status_assigned), assigned));
        metrics.add(new Metric(getString(R.string.status_in_progress), inProgress));
        metrics.add(new Metric(getString(R.string.status_resolved), resolved));
        metrics.add(new Metric(getString(R.string.status_closed), closed));
        metrics.add(new Metric(getString(R.string.status_rejected), rejected));
        metrics.add(new Metric(getString(R.string.active_student_count),
                this.metrics.activeStudents));
        metrics.add(new Metric(getString(R.string.active_staff_count),
                this.metrics.activeStaff));
        metrics.add(new Metric(getString(R.string.metric_lost_reports),
                this.metrics.lostReports));
        metrics.add(new Metric(getString(R.string.metric_found_reports),
                this.metrics.foundReports));
        metrics.add(new Metric(getString(R.string.metric_pending_handovers),
                this.metrics.pendingHandovers));
        metrics.add(new Metric(getString(R.string.metric_pending_claims),
                this.metrics.pendingClaims));
        metrics.add(new Metric(getString(R.string.metric_returned_items),
                this.metrics.returnedItems));
        metrics.add(new Metric(getString(R.string.metric_feedback_count),
                this.metrics.feedbackCount));
        renderMetrics(metrics);

        List<Complaint> sorted = new ArrayList<>(complaints);
        sorted.sort(Comparator.comparingLong(Complaint::getCreatedAt).reversed());
        List<Complaint> review = filterByStatus(sorted, Complaint.STATUS_SUBMITTED);
        List<Complaint> assignment = filterByStatus(sorted, Complaint.STATUS_UNDER_REVIEW);
        submitTop(recentAdapter, sorted);
        submitTop(reviewAdapter, review);
        submitTop(assignmentAdapter, assignment);
        binding.recentEmpty.setVisibility(sorted.isEmpty() ? View.VISIBLE : View.GONE);
        binding.awaitingReviewEmpty.setVisibility(review.isEmpty() ? View.VISIBLE : View.GONE);
        binding.awaitingAssignmentEmpty.setVisibility(
                assignment.isEmpty() ? View.VISIBLE : View.GONE);
        setAdapterLabels();
    }

    private int count(String status) {
        int result = 0;
        for (Complaint complaint : complaints) {
            if (status.equals(complaint.getStatus())) {
                result++;
            }
        }
        return result;
    }

    private static List<Complaint> filterByStatus(List<Complaint> all, String status) {
        List<Complaint> result = new ArrayList<>();
        for (Complaint complaint : all) {
            if (status.equals(complaint.getStatus())) {
                result.add(complaint);
            }
        }
        return result;
    }

    private static void submitTop(ComplaintAdapter adapter, List<Complaint> all) {
        if (adapter != null) {
            adapter.submitList(new ArrayList<>(all.subList(0, Math.min(3, all.size()))));
        }
    }

    private void renderMetrics(List<Metric> metrics) {
        binding.adminStatsGrid.removeAllViews();
        for (Metric metric : metrics) {
            binding.adminStatsGrid.addView(createMetricCard(requireContext(), metric));
        }
    }

    private View createMetricCard(Context context, Metric metric) {
        MaterialCardView card = new MaterialCardView(context);
        card.setCardBackgroundColor(ContextCompat.getColor(context, R.color.surface));
        card.setStrokeColor(ContextCompat.getColor(context, R.color.border));
        card.setStrokeWidth(1);
        card.setRadius(getResources().getDimension(R.dimen.card_corner_radius));
        int padding = getResources().getDimensionPixelSize(R.dimen.space_4);
        card.setContentPadding(padding, padding, padding, padding);
        GridLayout.LayoutParams params = new GridLayout.LayoutParams(
                GridLayout.spec(GridLayout.UNDEFINED, 1, GridLayout.FILL),
                GridLayout.spec(GridLayout.UNDEFINED, 1, GridLayout.FILL, 1f));
        params.width = 0;
        params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        params.setMargins(
                getResources().getDimensionPixelSize(R.dimen.space_1),
                getResources().getDimensionPixelSize(R.dimen.space_1),
                getResources().getDimensionPixelSize(R.dimen.space_1),
                getResources().getDimensionPixelSize(R.dimen.space_1));
        card.setLayoutParams(params);
        card.setMinimumWidth(0);

        LinearLayout content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        MaterialTextView label = new MaterialTextView(context);
        label.setText(metric.label);
        label.setMaxLines(2);
        label.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodySmall);
        label.setTextColor(ContextCompat.getColor(context, R.color.secondary_text));
        MaterialTextView value = new MaterialTextView(context);
        value.setText(metric.value == null ? "—" : String.valueOf(metric.value));
        value.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleLarge);
        content.addView(label);
        content.addView(value);
        card.addView(content);
        return card;
    }

    private void setAdapterLabels() {
        if (recentAdapter != null) recentAdapter.setLabels(categoryNames, locationNames);
        if (reviewAdapter != null) reviewAdapter.setLabels(categoryNames, locationNames);
        if (assignmentAdapter != null) assignmentAdapter.setLabels(categoryNames, locationNames);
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
        if (metricsSubscription != null) {
            metricsSubscription.close();
            metricsSubscription = null;
        }
        binding.recentList.setAdapter(null);
        binding.awaitingReviewList.setAdapter(null);
        binding.awaitingAssignmentList.setAdapter(null);
        recentAdapter = null;
        reviewAdapter = null;
        assignmentAdapter = null;
        binding = null;
        super.onDestroyView();
    }

    private static final class Metric {
        private final String label;
        private final Integer value;

        private Metric(String label, Integer value) {
            this.label = label;
            this.value = value;
        }
    }
}
