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
import com.unifix.adapters.NotificationAdapter;
import com.unifix.databinding.FragmentNotificationsBinding;
import com.unifix.models.NotificationRecord;
import com.unifix.models.User;
import com.unifix.repositories.ComplaintRepository;
import com.unifix.repositories.NotificationRepository;
import com.unifix.services.AuthErrorMessages;
import com.unifix.services.UserSession;

public final class NotificationsFragment extends Fragment {
    private FragmentNotificationsBinding binding;
    private final NotificationRepository repository = new NotificationRepository();
    private ComplaintRepository.Subscription subscription;
    private NotificationAdapter adapter;
    private boolean actionInProgress;

    public NotificationsFragment() {
        super(R.layout.fragment_notifications);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentNotificationsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        binding.toolbar.setNavigationOnClickListener(
                ignored -> NavHostFragment.findNavController(this).navigateUp());
        adapter = new NotificationAdapter(this::openNotification);
        binding.notificationsList.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.notificationsList.setAdapter(adapter);
        binding.notificationsRetry.setOnClickListener(ignored -> observe());
        binding.notificationsMarkAll.setOnClickListener(ignored -> markAllRead());
        observe();
    }

    private void observe() {
        User user = UserSession.getCurrentUser();
        if (binding == null || user == null) {
            return;
        }
        if (subscription != null) {
            subscription.close();
        }
        binding.notificationsProgress.setVisibility(View.VISIBLE);
        binding.notificationsMessage.setVisibility(View.GONE);
        binding.notificationsRetry.setVisibility(View.GONE);
        subscription = repository.observe(user.getUid(), new NotificationRepository.Listener() {
            @Override
            public void onChanged(
                    @NonNull java.util.List<NotificationRecord> notifications
            ) {
                if (!isAdded() || binding == null) {
                    return;
                }
                binding.notificationsProgress.setVisibility(View.GONE);
                adapter.submitList(notifications);
                binding.notificationsMessage.setVisibility(
                        notifications.isEmpty() ? View.VISIBLE : View.GONE);
                if (notifications.isEmpty()) {
                    binding.notificationsMessage.setText(R.string.notifications_empty);
                }
            }

            @Override
            public void onError(@NonNull DatabaseError error) {
                showError(error);
            }
        });
    }

    private void openNotification(@NonNull NotificationRecord notification) {
        User user = UserSession.getCurrentUser();
        if (user == null || binding == null || actionInProgress) {
            return;
        }
        if (notification.getIsRead()) {
            openComplaint(notification);
            return;
        }
        setActionInProgress(true);
        binding.notificationsProgress.setVisibility(View.VISIBLE);
        repository.markRead(user.getUid(), notification.getNotificationId())
                .addOnCompleteListener(requireActivity(), task -> {
                    if (!isAdded() || binding == null) {
                        return;
                    }
                    binding.notificationsProgress.setVisibility(View.GONE);
                    if (!task.isSuccessful()) {
                        setActionInProgress(false);
                        showError(DatabaseError.fromException(task.getException()));
                        return;
                    }
                    setActionInProgress(false);
                    openComplaint(notification);
                });
    }

    private void markAllRead() {
        User user = UserSession.getCurrentUser();
        if (user == null || binding == null || actionInProgress) return;
        setActionInProgress(true);
        binding.notificationsProgress.setVisibility(View.VISIBLE);
        repository.markAllRead(user.getUid()).addOnCompleteListener(requireActivity(), task -> {
            if (!isAdded() || binding == null) return;
            binding.notificationsProgress.setVisibility(View.GONE);
            setActionInProgress(false);
            if (!task.isSuccessful()) {
                showError(DatabaseError.fromException(task.getException()));
            }
        });
    }

    private void setActionInProgress(boolean inProgress) {
        actionInProgress = inProgress;
        if (binding == null) return;
        binding.notificationsMarkAll.setEnabled(!inProgress);
        binding.notificationsRetry.setEnabled(!inProgress);
    }

    private void openComplaint(NotificationRecord notification) {
        User user = UserSession.getCurrentUser();
        String recordId = notification.getRelatedRecordId();
        if (user == null || recordId == null || recordId.isEmpty()) {
            return;
        }
        String type = notification.getType();
        if ("match_found".equals(type)
                || "claim_submitted".equals(type)
                || "claim_more_evidence".equals(type)
                || "claim_approved".equals(type)
                || "claim_rejected".equals(type)
                || "found_submitted".equals(type)
                || "found_received".equals(type)
                || "claim_decided".equals(type)
                || "item_returned".equals(type)) {
            NavHostFragment.findNavController(this)
                    .navigate(R.id.action_studentNotifications_to_studentLostFound);
            return;
        }
        String complaintId = recordId;
        Bundle arguments = new Bundle();
        arguments.putString("complaintId", complaintId);
        int detailDestination = User.ROLE_STAFF.equals(user.getRole())
                ? R.id.staffWorkDetail
                : R.id.complaintDetail;
        NavHostFragment.findNavController(this).navigate(detailDestination, arguments);
    }

    private void showError(DatabaseError error) {
        if (!isAdded() || binding == null) {
            return;
        }
        binding.notificationsProgress.setVisibility(View.GONE);
        binding.notificationsMessage.setText(AuthErrorMessages.fromDatabase(error));
        binding.notificationsMessage.setVisibility(View.VISIBLE);
        binding.notificationsRetry.setVisibility(View.VISIBLE);
    }

    @Override
    public void onDestroyView() {
        actionInProgress = false;
        if (subscription != null) {
            subscription.close();
            subscription = null;
        }
        binding.notificationsList.setAdapter(null);
        adapter = null;
        binding = null;
        super.onDestroyView();
    }
}
