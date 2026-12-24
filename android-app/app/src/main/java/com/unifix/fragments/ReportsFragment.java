package com.unifix.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.firebase.database.DatabaseError;
import com.unifix.R;
import com.unifix.databinding.FragmentReportsBinding;
import com.unifix.models.Complaint;
import com.unifix.repositories.AdminMetricsRepository;
import com.unifix.repositories.ComplaintRepository;
import com.unifix.services.AuthErrorMessages;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ReportsFragment extends Fragment {
    private static final long DAY_MILLIS = 24L * 60L * 60L * 1000L;

    private FragmentReportsBinding binding;
    private final ComplaintRepository complaintRepository = new ComplaintRepository();
    private final AdminMetricsRepository metricsRepository = new AdminMetricsRepository();
    private ComplaintRepository.Subscription complaintSubscription;
    private AdminMetricsRepository.Subscription metricsSubscription;
    private final List<Complaint> complaints = new ArrayList<>();
    private AdminMetricsRepository.Metrics metrics;
    private boolean complaintsReady;
    private String errorMessage;
    private Long fromDate;
    private Long toDate;

    public ReportsFragment() {
        super(R.layout.fragment_reports);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentReportsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        binding.toolbar.getRoot().setTitle(R.string.reports_title);
        binding.toolbar.getRoot().setNavigationIcon(R.drawable.ic_arrow_back);
        binding.toolbar.getRoot().setNavigationOnClickListener(
                ignored -> NavHostFragment.findNavController(this).navigateUp());
        binding.toolbar.getRoot().setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_notifications) {
                NavHostFragment.findNavController(this).navigate(R.id.adminNotifications);
                return true;
            }
            return false;
        });
        binding.reportFromDate.setOnClickListener(ignored -> chooseDate(true));
        binding.reportToDate.setOnClickListener(ignored -> chooseDate(false));
        binding.reportClearDates.setOnClickListener(ignored -> {
            fromDate = null;
            toDate = null;
            updateDateLabels();
            render();
        });
        binding.reportRetry.setOnClickListener(ignored -> load());
        load();
    }

    private void load() {
        if (binding == null) return;
        if (complaintSubscription != null) complaintSubscription.close();
        if (metricsSubscription != null) metricsSubscription.close();
        complaints.clear();
        complaintsReady = false;
        metrics = null;
        errorMessage = null;
        binding.reportError.setVisibility(View.GONE);
        binding.reportRetry.setVisibility(View.GONE);
        binding.reportProgress.setVisibility(View.VISIBLE);
        setReportValuesVisibility(View.GONE);

        complaintSubscription = complaintRepository.observeAllAdminComplaints(
                new ComplaintRepository.ComplaintListener() {
                    @Override
                    public void onChanged(@NonNull List<Complaint> records) {
                        if (!isAdded() || binding == null) return;
                        complaints.clear();
                        complaints.addAll(records);
                        complaintsReady = true;
                        render();
                    }

                    @Override
                    public void onError(@NonNull DatabaseError error) {
                        if (!isAdded() || binding == null) return;
                        errorMessage = AuthErrorMessages.fromDatabase(error, "complaints");
                        render();
                    }
                });
        metricsSubscription = metricsRepository.observe(new AdminMetricsRepository.Listener() {
            @Override
            public void onChanged(@NonNull AdminMetricsRepository.Metrics result) {
                if (!isAdded() || binding == null) return;
                metrics = result;
                render();
            }

            @Override
            public void onError(@NonNull DatabaseError error, @NonNull String path) {
                if (!isAdded() || binding == null) return;
                errorMessage = AuthErrorMessages.fromDatabase(error, path);
                render();
            }
        });
    }

    private void chooseDate(boolean isFromDate) {
        Long current = isFromDate ? fromDate : toDate;
        MaterialDatePicker.Builder<Long> builder = MaterialDatePicker.Builder.datePicker()
                .setTitleText(isFromDate ? R.string.report_from_date : R.string.report_to_date);
        if (current != null) builder.setSelection(current);
        MaterialDatePicker<Long> picker = builder.build();
        picker.addOnPositiveButtonClickListener(selection -> {
            if (isFromDate) fromDate = selection;
            else toDate = selection + DAY_MILLIS - 1;
            updateDateLabels();
            render();
        });
        picker.show(getChildFragmentManager(), "report-date");
    }

    private void updateDateLabels() {
        if (binding == null) return;
        binding.reportFromDate.setText(fromDate == null
                ? getString(R.string.report_from_date)
                : getString(R.string.report_date_value, DateFormat.getDateInstance()
                        .format(new Date(fromDate))));
        binding.reportToDate.setText(toDate == null
                ? getString(R.string.report_to_date)
                : getString(R.string.report_date_value, DateFormat.getDateInstance()
                        .format(new Date(toDate))));
    }

    private void render() {
        if (binding == null) return;
        if (fromDate != null && toDate != null && fromDate > toDate) {
            binding.reportProgress.setVisibility(View.GONE);
            setReportValuesVisibility(View.GONE);
            binding.reportError.setText(R.string.report_invalid_range);
            binding.reportError.setVisibility(View.VISIBLE);
            binding.reportRetry.setVisibility(View.GONE);
            return;
        }
        if (errorMessage != null) {
            binding.reportProgress.setVisibility(View.GONE);
            setReportValuesVisibility(View.GONE);
            binding.reportError.setText(errorMessage);
            binding.reportError.setVisibility(View.VISIBLE);
            binding.reportRetry.setVisibility(View.VISIBLE);
            return;
        }
        if (!complaintsReady || metrics == null) {
            binding.reportProgress.setVisibility(View.VISIBLE);
            setReportValuesVisibility(View.GONE);
            return;
        }
        binding.reportProgress.setVisibility(View.GONE);
        binding.reportError.setVisibility(View.GONE);
        binding.reportRetry.setVisibility(View.GONE);
        setReportValuesVisibility(View.VISIBLE);

        List<Complaint> filtered = new ArrayList<>();
        for (Complaint complaint : complaints) {
            long createdAt = complaint.getCreatedAt();
            if ((fromDate == null || createdAt >= fromDate)
                    && (toDate == null || createdAt <= toDate)) {
                filtered.add(complaint);
            }
        }
        int submitted = count(filtered, Complaint.STATUS_SUBMITTED);
        int underReview = count(filtered, Complaint.STATUS_UNDER_REVIEW);
        int assigned = count(filtered, Complaint.STATUS_ASSIGNED);
        int inProgress = count(filtered, Complaint.STATUS_IN_PROGRESS);
        int resolved = count(filtered, Complaint.STATUS_RESOLVED);
        int closed = count(filtered, Complaint.STATUS_CLOSED);
        int rejected = count(filtered, Complaint.STATUS_REJECTED);
        int low = 0;
        int medium = 0;
        int high = 0;
        Set<String> assignedStaff = new HashSet<>();
        int assignments = 0;
        for (Complaint complaint : filtered) {
            if ("low".equals(complaint.getPriority())) low++;
            else if ("medium".equals(complaint.getPriority())) medium++;
            else if ("high".equals(complaint.getPriority())) high++;
            if (complaint.getAssignedStaffId() != null
                    && !complaint.getAssignedStaffId().isEmpty()) {
                assignedStaff.add(complaint.getAssignedStaffId());
                assignments++;
            }
        }
        binding.reportTotal.setText(getString(R.string.report_total, filtered.size()));
        binding.reportStatus.setText(getString(R.string.report_status,
                submitted, underReview, assigned, inProgress, resolved, closed, rejected));
        binding.reportPriority.setText(getString(R.string.report_priority, low, medium, high));
        binding.reportStaff.setText(getString(
                R.string.report_staff, assignedStaff.size(), assignments));
        binding.reportUsers.setText(getString(
                R.string.report_users, metrics.activeStudents, metrics.activeStaff));
        binding.reportFeedback.setText(getString(
                R.string.report_feedback, metrics.feedbackCount, metrics.averageRating));
        binding.reportLostFound.setText(getString(
                R.string.report_lost_found,
                metrics.lostReports,
                metrics.foundReports,
                metrics.pendingHandovers,
                metrics.pendingClaims,
                metrics.returnedItems));
    }

    private void setReportValuesVisibility(int visibility) {
        binding.reportMetricsCard.setVisibility(visibility);
        binding.reportWorkflowCard.setVisibility(visibility);
        binding.reportCampusCard.setVisibility(visibility);
        binding.reportTotal.setVisibility(visibility);
        binding.reportStatus.setVisibility(visibility);
        binding.reportPriority.setVisibility(visibility);
        binding.reportStaff.setVisibility(visibility);
        binding.reportUsers.setVisibility(visibility);
        binding.reportFeedback.setVisibility(visibility);
        binding.reportLostFound.setVisibility(visibility);
    }

    private static int count(List<Complaint> complaints, String status) {
        int result = 0;
        for (Complaint complaint : complaints) {
            if (status.equals(complaint.getStatus())) result++;
        }
        return result;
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
        binding = null;
        super.onDestroyView();
    }
}
