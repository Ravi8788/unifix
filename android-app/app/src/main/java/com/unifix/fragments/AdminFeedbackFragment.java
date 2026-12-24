package com.unifix.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.firebase.database.DatabaseError;
import com.unifix.R;
import com.unifix.adapters.FeedbackAdapter;
import com.unifix.databinding.FragmentAdminFeedbackBinding;
import com.unifix.models.Complaint;
import com.unifix.models.FeedbackRecord;
import com.unifix.models.User;
import com.unifix.repositories.ComplaintRepository;
import com.unifix.repositories.FeedbackRepository;
import com.unifix.services.AuthErrorMessages;
import com.unifix.services.AuthNavigator;
import com.unifix.services.UserSession;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class AdminFeedbackFragment extends Fragment {
    private FragmentAdminFeedbackBinding binding;
    private final FeedbackRepository feedbackRepository = new FeedbackRepository();
    private final ComplaintRepository complaintRepository = new ComplaintRepository();
    private ComplaintRepository.Subscription feedbackSubscription;
    private ComplaintRepository.Subscription complaintSubscription;
    private FeedbackAdapter adapter;
    private final List<FeedbackRecord> feedback = new ArrayList<>();
    private final Map<String, Complaint> complaintsById = new HashMap<>();
    private boolean feedbackReady;
    private boolean complaintsReady;
    private String errorMessage;

    public AdminFeedbackFragment() {
        super(R.layout.fragment_admin_feedback);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentAdminFeedbackBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        User user = UserSession.getCurrentUser();
        if (user == null || !User.ROLE_ADMIN.equals(user.getRole()) || !user.getIsActive()) {
            AuthNavigator.openLogin(this, getString(R.string.staff_admin_required));
            return;
        }
        binding.toolbar.getRoot().setTitle(R.string.admin_feedback_title);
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
        binding.feedbackList.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new FeedbackAdapter();
        binding.feedbackList.setAdapter(adapter);
        binding.feedbackRetry.setOnClickListener(ignored -> load());
        load();
    }

    private void load() {
        if (binding == null) return;
        if (feedbackSubscription != null) feedbackSubscription.close();
        if (complaintSubscription != null) complaintSubscription.close();
        feedback.clear();
        complaintsById.clear();
        feedbackReady = false;
        complaintsReady = false;
        errorMessage = null;
        binding.feedbackSummaryCard.setVisibility(View.GONE);
        binding.feedbackProgress.setVisibility(View.VISIBLE);
        binding.feedbackError.setVisibility(View.GONE);
        binding.feedbackRetry.setVisibility(View.GONE);
        binding.feedbackEmpty.setVisibility(View.GONE);
        feedbackSubscription = feedbackRepository.observe(new FeedbackRepository.Listener() {
            @Override
            public void onChanged(@NonNull List<FeedbackRecord> records) {
                if (!isAdded() || binding == null) return;
                feedback.clear();
                feedback.addAll(records);
                feedbackReady = true;
                render();
            }

            @Override
            public void onError(@NonNull DatabaseError error) {
                if (!isAdded() || binding == null) return;
                errorMessage = AuthErrorMessages.fromDatabase(error, "feedback");
                render();
            }
        });
        complaintSubscription = complaintRepository.observeAllAdminComplaints(
                new ComplaintRepository.ComplaintListener() {
                    @Override
                    public void onChanged(@NonNull List<Complaint> records) {
                        if (!isAdded() || binding == null) return;
                        complaintsById.clear();
                        for (Complaint complaint : records) {
                            complaintsById.put(complaint.getComplaintId(), complaint);
                        }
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
    }

    private void render() {
        if (binding == null) return;
        if (errorMessage != null) {
            binding.feedbackProgress.setVisibility(View.GONE);
            binding.feedbackSummaryCard.setVisibility(View.GONE);
            binding.feedbackList.setVisibility(View.GONE);
            binding.feedbackError.setText(errorMessage);
            binding.feedbackError.setVisibility(View.VISIBLE);
            binding.feedbackRetry.setVisibility(View.VISIBLE);
            return;
        }
        if (!feedbackReady || !complaintsReady) {
            binding.feedbackProgress.setVisibility(View.VISIBLE);
            return;
        }
        binding.feedbackProgress.setVisibility(View.GONE);
        binding.feedbackSummaryCard.setVisibility(View.VISIBLE);
        binding.feedbackList.setVisibility(View.VISIBLE);
        binding.feedbackError.setVisibility(View.GONE);
        binding.feedbackRetry.setVisibility(View.GONE);
        int[] distribution = new int[5];
        double total = 0;
        for (FeedbackRecord record : feedback) {
            distribution[record.getRating() - 1]++;
            total += record.getRating();
        }
        binding.feedbackSummary.setText(getString(
                R.string.admin_feedback_summary,
                feedback.size(),
                feedback.isEmpty() ? 0 : total / feedback.size()));
        binding.feedbackDistribution.setText(getString(
                R.string.admin_feedback_distribution,
                distribution[0], distribution[1], distribution[2],
                distribution[3], distribution[4]));
        adapter.submit(feedback, complaintsById);
        binding.feedbackEmpty.setVisibility(feedback.isEmpty() ? View.VISIBLE : View.GONE);
    }

    @Override
    public void onDestroyView() {
        if (feedbackSubscription != null) {
            feedbackSubscription.close();
            feedbackSubscription = null;
        }
        if (complaintSubscription != null) {
            complaintSubscription.close();
            complaintSubscription = null;
        }
        if (binding != null) binding.feedbackList.setAdapter(null);
        adapter = null;
        binding = null;
        super.onDestroyView();
    }
}
