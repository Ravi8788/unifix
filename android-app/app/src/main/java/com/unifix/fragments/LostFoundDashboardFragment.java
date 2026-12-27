package com.unifix.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.core.widget.ImageViewCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.textview.MaterialTextView;
import com.google.firebase.database.DataSnapshot;
import com.unifix.R;
import com.unifix.databinding.FragmentLostFoundDashboardBinding;
import com.unifix.models.User;
import com.unifix.repositories.ComplaintRepository;
import com.unifix.repositories.LostFoundRepository;
import com.unifix.repositories.NotificationRepository;
import com.unifix.services.AuthErrorMessages;
import com.unifix.services.UserSession;

import java.util.ArrayList;
import java.util.List;

public final class LostFoundDashboardFragment extends Fragment {
    private static final long DASHBOARD_SAMPLE_LIMIT = 101;
    private FragmentLostFoundDashboardBinding binding;
    private final LostFoundRepository repository = new LostFoundRepository();
    private final NotificationRepository notificationRepository = new NotificationRepository();
    private ComplaintRepository.Subscription unreadSubscription;
    private int pendingCountLoads;
    private int countLoadGeneration;

    public LostFoundDashboardFragment() {
        super(R.layout.fragment_lost_found_dashboard);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentLostFoundDashboardBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        binding.dashboardToolbar.getRoot().setTitle(R.string.lost_found_title);
        setupActions();
        setupRows();
        setupNotificationAction();
        binding.dashboardRetry.setOnClickListener(ignored -> loadCounts());
        User user = UserSession.getCurrentUser();
        if (user != null) {
            observeUnreadCount(user.getUid());
        } else {
            showDashboardError(getString(R.string.session_expired));
        }
    }

    @Override
    public void onResume() {
        super.onResume();
        loadCounts();
    }

    private void setupActions() {
        float fontScale = getResources().getConfiguration().fontScale;
        if (fontScale >= 1.3f) {
            LinearLayout actions = binding.getRoot().findViewById(R.id.lost_found_actions);
            actions.setOrientation(LinearLayout.VERTICAL);
            for (int index = 0; index < actions.getChildCount(); index++) {
                View child = actions.getChildAt(index);
                LinearLayout.LayoutParams params =
                        (LinearLayout.LayoutParams) child.getLayoutParams();
                params.width = ViewGroup.LayoutParams.MATCH_PARENT;
                params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
                params.weight = 0;
                params.leftMargin = 0;
                params.rightMargin = 0;
                params.setMarginStart(0);
                params.topMargin = index == 0 ? 0
                        : getResources().getDimensionPixelSize(R.dimen.space_2);
                child.setLayoutParams(params);
            }
        }
        setupActionCard(
                R.id.report_lost_action_card,
                R.drawable.ic_search,
                R.string.lost_found_action_lost_title,
                R.string.lost_found_action_lost_description,
                R.id.action_studentLostFound_to_lostFoundReportLost);
        setupActionCard(
                R.id.report_found_action_card,
                R.drawable.ic_check_circle,
                R.string.lost_found_action_found_title,
                R.string.lost_found_action_found_description,
                R.id.action_studentLostFound_to_lostFoundReportFound);
    }

    private void setupActionCard(
            int cardId,
            int icon,
            int title,
            int description,
            int destinationAction
    ) {
        MaterialCardView card = binding.getRoot().findViewById(cardId);
        card.setCardBackgroundColor(ContextCompat.getColor(requireContext(), R.color.surface));
        ImageView actionIcon = card.findViewById(R.id.action_icon);
        actionIcon.setImageResource(icon);
        ImageViewCompat.setImageTintList(actionIcon,
                android.content.res.ColorStateList.valueOf(
                        ContextCompat.getColor(requireContext(), R.color.primary)));
        ((TextView) card.findViewById(R.id.action_title)).setText(title);
        ((TextView) card.findViewById(R.id.action_description)).setText(description);
        card.setOnClickListener(ignored -> navigate(destinationAction));
    }

    private void setupRows() {
        setupRow(
                R.id.browse_items_row,
                R.drawable.ic_search,
                R.string.lost_found_row_browse_title,
                R.string.lost_found_row_browse_description,
                R.id.action_studentLostFound_to_lostFoundBrowse);
        setupRow(
                R.id.my_reports_row,
                R.drawable.ic_history,
                R.string.lost_found_row_reports_title,
                R.string.lost_found_row_reports_description,
                R.id.action_studentLostFound_to_lostFoundMyReports);
        setupRow(
                R.id.possible_matches_row,
                R.drawable.ic_item_category,
                R.string.lost_found_row_matches_title,
                R.string.lost_found_row_matches_description,
                R.id.action_studentLostFound_to_lostFoundPossibleMatches);
        setupRow(
                R.id.verification_requests_row,
                R.drawable.ic_check_circle,
                R.string.lost_found_row_requests_title,
                R.string.lost_found_row_requests_description,
                R.id.action_studentLostFound_to_lostFoundVerificationRequests);
    }

    private void setupRow(
            int rowId,
            int icon,
            int title,
            int description,
            int destinationAction
    ) {
        MaterialCardView row = binding.getRoot().findViewById(rowId);
        ((ImageView) row.findViewById(R.id.dashboard_row_icon)).setImageResource(icon);
        ((TextView) row.findViewById(R.id.dashboard_row_title)).setText(title);
        ((TextView) row.findViewById(R.id.dashboard_row_description)).setText(description);
        ((TextView) row.findViewById(R.id.dashboard_row_count))
                .setText(R.string.value_unavailable);
        row.setOnClickListener(ignored -> navigate(destinationAction));
    }

    private void setupNotificationAction() {
        MaterialToolbar toolbar = binding.dashboardToolbar.getRoot();
        toolbar.getMenu().clear();
        toolbar.inflateMenu(R.menu.menu_lost_found_dashboard);
        MenuItem notificationItem = toolbar.getMenu()
                .findItem(R.id.action_lost_found_notifications);
        if (notificationItem == null || notificationItem.getActionView() == null) {
            throw new IllegalStateException("Lost & Found notification action is not configured.");
        }
        View actionView = notificationItem.getActionView();
        View notificationIcon = actionView.findViewById(R.id.notification_icon);
        if (notificationIcon == null) {
            throw new IllegalStateException("Lost & Found notification icon is not configured.");
        }
        notificationIcon.setOnClickListener(
                ignored -> navigate(R.id.action_studentLostFound_to_studentNotifications));
    }

    private void observeUnreadCount(String uid) {
        if (unreadSubscription != null) {
            unreadSubscription.close();
        }
        unreadSubscription = notificationRepository.observeUnreadCount(
                uid,
                new NotificationRepository.UnreadCountListener() {
                    @Override
                    public void onChanged(int unreadCount) {
                        if (!isAdded() || binding == null) return;
                        TextView badge = binding.dashboardToolbar.getRoot().getMenu()
                                .findItem(R.id.action_lost_found_notifications)
                                .getActionView().findViewById(R.id.notification_badge);
                        if (unreadCount == 0) {
                            badge.setVisibility(View.GONE);
                        } else {
                            badge.setText(unreadCount > 99 ? "99+" : String.valueOf(unreadCount));
                            badge.setVisibility(View.VISIBLE);
                        }
                    }

                    @Override
                    public void onError(@NonNull com.google.firebase.database.DatabaseError error) {
                        if (!isAdded() || binding == null) return;
                        showDashboardError(AuthErrorMessages.fromDatabase(
                                error, "notifications/" + uid));
                    }
                });
    }

    private void loadCounts() {
        if (binding == null) return;
        User user = UserSession.getCurrentUser();
        if (user == null) {
            showDashboardError(getString(R.string.session_expired));
            return;
        }
        binding.dashboardError.setVisibility(View.GONE);
        binding.dashboardRetry.setVisibility(View.GONE);
        binding.dashboardProgress.setVisibility(View.VISIBLE);
        setCount(R.id.browse_items_row, getString(R.string.value_unavailable));
        setCount(R.id.my_reports_row, getString(R.string.value_unavailable));
        setCount(R.id.possible_matches_row, getString(R.string.value_unavailable));
        setCount(R.id.verification_requests_row, getString(R.string.value_unavailable));
        int generation = ++countLoadGeneration;
        pendingCountLoads = 4;
        loadBrowseCount(generation);
        loadMyReportsCount(user.getUid(), generation);
        loadMatchCounts(user.getUid(), generation);
        loadVerificationRequestCount(user.getUid(), generation);
    }

    private void loadBrowseCount(int generation) {
        Task<DataSnapshot> lostTask = repository.getDashboardOpenLost();
        Task<DataSnapshot> foundTask = repository.getDashboardOpenFound();
        Tasks.whenAll(lostTask, foundTask).addOnCompleteListener(requireActivity(), result -> {
            if (!isCurrentCountLoad(generation)) return;
            if (!lostTask.isSuccessful() || !foundTask.isSuccessful()) {
                showDashboardError(AuthErrorMessages.fromDatabase(
                        firstFailure(lostTask, foundTask), "lostItems/foundItems open query"));
            } else {
                long lostCount = lostTask.getResult().getChildrenCount();
                long foundCount = foundTask.getResult().getChildrenCount();
                boolean capped = lostCount >= DASHBOARD_SAMPLE_LIMIT
                        || foundCount >= DASHBOARD_SAMPLE_LIMIT;
                setCount(R.id.browse_items_row,
                        capped ? "100+" : String.valueOf(lostCount + foundCount));
            }
            finishCountLoad();
        });
    }

    private void loadMyReportsCount(String uid, int generation) {
        Task<DataSnapshot> lostTask = repository.getDashboardMyLost(uid);
        Task<DataSnapshot> foundTask = repository.getDashboardMyFound(uid);
        Tasks.whenAll(lostTask, foundTask).addOnCompleteListener(requireActivity(), result -> {
            if (!isCurrentCountLoad(generation)) return;
            if (!lostTask.isSuccessful() || !foundTask.isSuccessful()) {
                showDashboardError(AuthErrorMessages.fromDatabase(
                        firstFailure(lostTask, foundTask),
                        "lostItems/foundItems reporterId=" + uid));
            } else {
                long lostCount = lostTask.getResult().getChildrenCount();
                long foundCount = foundTask.getResult().getChildrenCount();
                boolean capped = lostCount >= DASHBOARD_SAMPLE_LIMIT
                        || foundCount >= DASHBOARD_SAMPLE_LIMIT;
                setCount(R.id.my_reports_row,
                        capped ? "100+" : String.valueOf(lostCount + foundCount));
            }
            finishCountLoad();
        });
    }

    private void loadMatchCounts(String uid, int generation) {
        repository.getMyMatches(uid).addOnCompleteListener(requireActivity(), task -> {
            if (!isCurrentCountLoad(generation)) return;
            if (!task.isSuccessful() || task.getResult() == null) {
                showDashboardError(AuthErrorMessages.fromDatabase(
                        task.getException(), "userMatches/" + uid));
                finishCountLoad();
                return;
            }
            List<Task<DataSnapshot>> matchTasks = new ArrayList<>();
            for (DataSnapshot child : task.getResult().getChildren()) {
                if (!Boolean.TRUE.equals(child.getValue(Boolean.class))) continue;
                String matchId = child.getKey();
                if (matchId != null) matchTasks.add(repository.getMatch(matchId));
            }
            if (matchTasks.isEmpty()) {
                setCount(R.id.possible_matches_row, "0");
                finishCountLoad();
                return;
            }
            Task<?>[] taskArray = matchTasks.toArray(new Task<?>[0]);
            Tasks.whenAll(taskArray).addOnCompleteListener(requireActivity(), matchResult -> {
                if (!isCurrentCountLoad(generation)) return;
                if (!matchResult.isSuccessful()) {
                    showDashboardError(AuthErrorMessages.fromDatabase(
                            matchResult.getException(), "itemMatches (verification requests)"));
                    finishCountLoad();
                } else {
                    List<DataSnapshot> activeMatches = new ArrayList<>();
                    for (Task<DataSnapshot> matchTask : matchTasks) {
                        DataSnapshot match = matchTask.getResult();
                        if (match == null || !match.exists()) continue;
                        String status = match.child("status").getValue(String.class);
                        if ("possible".equals(status) || "under_review".equals(status)
                                || "verified".equals(status)) activeMatches.add(match);
                    }
                    countAvailableMatches(activeMatches, uid, generation);
                }
            });
        });
    }

    private void countAvailableMatches(List<DataSnapshot> matches, String uid, int generation) {
        if (matches.isEmpty()) {
            setCount(R.id.possible_matches_row, "0");
            finishCountLoad();
            return;
        }
        List<Task<DataSnapshot>> itemTasks = new ArrayList<>();
        for (DataSnapshot match : matches) {
            String lostId = match.child("lostItemId").getValue(String.class);
            String foundId = match.child("foundItemId").getValue(String.class);
            if (lostId == null || foundId == null) continue;
            itemTasks.add(repository.getItem("lostItems", lostId));
            itemTasks.add(repository.getItem("foundItems", foundId));
        }
        if (itemTasks.isEmpty()) {
            setCount(R.id.possible_matches_row, "0");
            finishCountLoad();
            return;
        }
        Tasks.whenAll(itemTasks).addOnCompleteListener(requireActivity(), result -> {
            if (!isCurrentCountLoad(generation)) return;
            if (!result.isSuccessful()) {
                showDashboardError(AuthErrorMessages.fromDatabase(
                        result.getException(), "matched lostItems/foundItems"));
            } else {
                int count = 0;
                for (int index = 0; index + 1 < itemTasks.size(); index += 2) {
                    DataSnapshot lost = itemTasks.get(index).getResult();
                    DataSnapshot found = itemTasks.get(index + 1).getResult();
                    String lostStatus = lost == null ? null
                            : lost.child("status").getValue(String.class);
                    String foundStatus = found == null ? null
                            : found.child("status").getValue(String.class);
                    String custodyStatus = found == null ? null
                            : found.child("custodyStatus").getValue(String.class);
                    String lostOwner = lost == null ? null
                            : lost.child("reporterId").getValue(String.class);
                    String foundOwner = found == null ? null
                            : found.child("reporterId").getValue(String.class);
                    if (lost != null && lost.exists() && found != null && found.exists()
                            && !"returned".equals(lostStatus)
                            && !"returned".equals(foundStatus)
                            && "received".equals(custodyStatus)
                            && (uid.equals(lostOwner) || uid.equals(foundOwner))) count++;
                }
                setCount(R.id.possible_matches_row, String.valueOf(count));
            }
            finishCountLoad();
        });
    }

    private void loadVerificationRequestCount(String uid, int generation) {
        repository.getMyVerificationRequests(uid).addOnCompleteListener(
                requireActivity(), task -> {
            if (!isCurrentCountLoad(generation)) return;
            if (!task.isSuccessful() || task.getResult() == null) {
                showDashboardError(AuthErrorMessages.fromDatabase(
                        task.getException(), "verificationRequests/" + uid));
                finishCountLoad();
            } else {
                List<Task<DataSnapshot>> claimTasks = new ArrayList<>();
                for (DataSnapshot request : task.getResult().getChildren()) {
                    if (!"pending".equals(
                            request.child("status").getValue(String.class))) continue;
                    String foundItemId = request.child("foundItemId").getValue(String.class);
                    if (foundItemId != null) claimTasks.add(
                            repository.getClaim(foundItemId, uid));
                }
                if (claimTasks.isEmpty()) {
                    setCount(R.id.verification_requests_row, "0");
                    finishCountLoad();
                    return;
                }
                Tasks.whenAll(claimTasks.toArray(new Task<?>[0]))
                        .addOnCompleteListener(requireActivity(), claimsResult -> {
                    if (!isCurrentCountLoad(generation)) return;
                    if (!claimsResult.isSuccessful()) {
                        showDashboardError(AuthErrorMessages.fromDatabase(
                                claimsResult.getException(), "claims for pending requests"));
                    } else {
                        int pending = 0;
                        for (Task<DataSnapshot> claimTask : claimTasks) {
                            DataSnapshot claim = claimTask.getResult();
                            if (claim != null && "more_evidence".equals(
                                    claim.child("status").getValue(String.class))) pending++;
                        }
                        setCount(R.id.verification_requests_row, String.valueOf(pending));
                    }
                    finishCountLoad();
                });
            }
        });
    }

    private static Exception firstFailure(Task<?> first, Task<?> second) {
        return !first.isSuccessful() ? first.getException() : second.getException();
    }

    private void setCount(int rowId, String count) {
        View row = binding.getRoot().findViewById(rowId);
        TextView countView = row.findViewById(R.id.dashboard_row_count);
        countView.setText(count);
    }

    private void finishCountLoad() {
        pendingCountLoads--;
        if (pendingCountLoads <= 0 && binding != null) {
            binding.dashboardProgress.setVisibility(View.GONE);
        }
    }

    private boolean isCurrentCountLoad(int generation) {
        return isAdded() && binding != null && generation == countLoadGeneration;
    }

    private void showDashboardError(String message) {
        if (binding == null) return;
        binding.dashboardError.setText(message);
        binding.dashboardError.setVisibility(View.VISIBLE);
        binding.dashboardRetry.setVisibility(View.VISIBLE);
    }

    private void navigate(int actionId) {
        NavHostFragment.findNavController(this).navigate(actionId);
    }

    @Override
    public void onDestroyView() {
        if (unreadSubscription != null) {
            unreadSubscription.close();
            unreadSubscription = null;
        }
        binding = null;
        super.onDestroyView();
    }
}
