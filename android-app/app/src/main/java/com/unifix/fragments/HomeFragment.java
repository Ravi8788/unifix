package com.unifix.fragments;

import android.animation.ValueAnimator;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;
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
import java.util.Calendar;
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
    private boolean countsAnimated;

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
        String studentName = user == null || user.getName() == null
                ? ""
                : user.getName().trim();
        binding.welcomeTitle.setText(greeting());
        binding.studentName.setText(studentName);
        binding.homeAvatarInitials.setText(initials(studentName));
        binding.homeAvatar.setOnClickListener(ignored ->
                NavHostFragment.findNavController(this)
                        .navigate(R.id.action_studentHome_to_studentProfile));
        binding.notificationButton.setOnClickListener(ignored ->
                NavHostFragment.findNavController(this)
                        .navigate(R.id.action_studentHome_to_studentNotifications));
        View recentHeader = binding.getRoot().findViewById(R.id.recent_section_header);
        com.google.android.material.textview.MaterialTextView recentTitle =
                recentHeader.findViewById(R.id.section_title);
        com.google.android.material.textview.MaterialTextView recentAction =
                recentHeader.findViewById(R.id.section_action);
        recentTitle.setText(R.string.recent_complaints);
        recentAction.setText(R.string.see_all_action);
        recentAction.setVisibility(View.VISIBLE);
        recentAction.setOnClickListener(ignored ->
                NavHostFragment.findNavController(this)
                        .navigate(R.id.action_studentHome_to_studentComplaints));
        View lostFoundHeader = binding.getRoot().findViewById(R.id.lost_found_section_header);
        ((com.google.android.material.textview.MaterialTextView) lostFoundHeader
                .findViewById(R.id.section_title)).setText(R.string.nav_lost_found);
        setStat(binding.totalCount, R.string.metric_total, "—", R.drawable.ic_complaints,
                R.color.primary_soft, R.color.primary);
        setStat(binding.pendingCount, R.string.metric_pending, "—", R.drawable.ic_history,
                R.color.warning_soft, R.color.warning);
        setStat(binding.inProgressCount, R.string.metric_in_progress, "—", R.drawable.ic_management,
                R.color.info_soft, R.color.info);
        setStat(binding.resolvedCount, R.string.metric_resolved, "—", R.drawable.ic_check_circle,
                R.color.success_soft, R.color.success);

        complaintAdapter = new ComplaintAdapter(this::openComplaint);
        binding.recentComplaintsList.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.recentComplaintsList.setAdapter(complaintAdapter);
        binding.reportProblemButton.setOnClickListener(ignored ->
                NavHostFragment.findNavController(this)
                        .navigate(R.id.action_studentHome_to_reportProblem));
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
                        boolean animateCounts = !countsAnimated && animationsEnabled();
                        setCount(binding.totalCount.value, counts.total, animateCounts);
                        setCount(binding.pendingCount.value, counts.pending, animateCounts);
                        setCount(binding.inProgressCount.value, counts.inProgress, animateCounts);
                        setCount(binding.resolvedCount.value, counts.resolved, animateCounts);
                        countsAnimated = true;
                        List<Complaint> recent = new ArrayList<>(
                                complaints.subList(0, Math.min(3, complaints.size())));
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
            int icon,
            int backgroundColor,
            int iconColor
    ) {
        stat.label.setText(label);
        stat.value.setText(value);
        stat.icon.setImageResource(icon);
        stat.iconContainer.setBackgroundResource(R.drawable.bg_icon_tinted);
        stat.iconContainer.setBackgroundTintList(ColorStateList.valueOf(
                ContextCompat.getColor(stat.iconContainer.getContext(), backgroundColor)));
        stat.getRoot().setCardBackgroundColor(
                ContextCompat.getColor(stat.getRoot().getContext(), R.color.surface));
        ImageViewCompat.setImageTintList(
                stat.icon,
                ColorStateList.valueOf(ContextCompat.getColor(stat.icon.getContext(), iconColor)));
        stat.supportingText.setVisibility(View.GONE);
    }

    private static void setCount(
            com.google.android.material.textview.MaterialTextView view,
            int count,
            boolean animate
    ) {
        if (!animate) {
            view.setText(String.valueOf(count));
            return;
        }
        ValueAnimator animator = ValueAnimator.ofInt(0, count);
        animator.setDuration(500);
        animator.setInterpolator(new DecelerateInterpolator());
        animator.addUpdateListener(value -> view.setText(
                String.valueOf(value.getAnimatedValue())));
        animator.start();
    }

    private boolean animationsEnabled() {
        return Settings.Global.getFloat(
                requireContext().getContentResolver(),
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f) > 0f;
    }

    private String greeting() {
        int hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY);
        if (hour < 12) return getString(R.string.home_greeting_morning);
        if (hour < 17) return getString(R.string.home_greeting_afternoon);
        return getString(R.string.home_greeting_evening);
    }

    private static String initials(String name) {
        if (name == null || name.trim().isEmpty()) return "?";
        String[] parts = name.trim().split("\\s+");
        if (parts.length == 1) {
            return parts[0].substring(0, Math.min(2, parts[0].length())).toUpperCase();
        }
        return (parts[0].substring(0, 1) + parts[parts.length - 1].substring(0, 1))
                .toUpperCase();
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
