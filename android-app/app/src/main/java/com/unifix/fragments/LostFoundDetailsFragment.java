package com.unifix.fragments;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.util.Base64;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.database.DataSnapshot;
import com.unifix.R;
import com.unifix.constants.LostFoundArguments;
import com.unifix.databinding.FragmentLostFoundDetailsBinding;
import com.unifix.models.Category;
import com.unifix.models.Location;
import com.unifix.models.LostFoundItem;
import com.unifix.models.User;
import com.unifix.repositories.LostFoundRepository;
import com.unifix.services.AuthErrorMessages;
import com.unifix.services.UserSession;
import com.unifix.ui.BadgeStyler;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class LostFoundDetailsFragment extends Fragment {
    private static final String TAG = "LostFoundDetails";
    private FragmentLostFoundDetailsBinding binding;
    private final LostFoundRepository repository = new LostFoundRepository();
    private final Map<String, String> categoryNames = new HashMap<>();
    private final Map<String, String> locationNames = new HashMap<>();
    private String itemId;
    private String itemKind;
    private boolean reportDetails;
    private int loadGeneration;
    private Bitmap fullPhoto;
    private Dialog photoDialog;

    public LostFoundDetailsFragment() {
        super(R.layout.fragment_lost_found_details);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Bundle arguments = getArguments();
        itemId = arguments == null ? null : arguments.getString(LostFoundArguments.ITEM_ID);
        itemKind = arguments == null ? null : arguments.getString(LostFoundArguments.ITEM_KIND);
        reportDetails = arguments != null
                && arguments.getBoolean(LostFoundArguments.IS_REPORT, false);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentLostFoundDetailsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        binding.toolbar.getRoot().setTitle(reportDetails
                ? R.string.lost_found_report_details_title
                : R.string.lost_found_item_details_title);
        binding.toolbar.getRoot().setNavigationIcon(R.drawable.ic_arrow_back);
        binding.toolbar.getRoot().setNavigationOnClickListener(
                ignored -> NavHostFragment.findNavController(this).navigateUp());
        binding.detailsRetry.setOnClickListener(ignored -> loadDetails());
        binding.detailsClaimAction.setOnClickListener(ignored -> {
            Bundle claimArguments = new Bundle();
            claimArguments.putString(LostFoundArguments.FOUND_ITEM_ID, itemId);
            NavHostFragment.findNavController(this).navigate(
                    R.id.action_lostFoundItemDetails_to_lostFoundClaimForm,
                    claimArguments);
        });
        loadDetails();
    }

    private void loadDetails() {
        if (binding == null) return;
        int generation = ++loadGeneration;
        binding.detailsProgress.setVisibility(View.VISIBLE);
        binding.detailsContent.setVisibility(View.GONE);
        binding.detailsError.setVisibility(View.GONE);
        binding.detailsRetry.setVisibility(View.GONE);
        if (itemId == null || itemId.isEmpty()
                || (!"lostItems".equals(itemKind) && !"foundItems".equals(itemKind))) {
            showError(getString(R.string.lost_found_item_not_found), false);
            return;
        }
        Task<DataSnapshot> itemTask = repository.getItem(itemKind, itemId);
        Task<DataSnapshot> categoriesTask = repository.getItemCategories();
        Task<DataSnapshot> locationsTask = repository.getLocations();
        Tasks.whenAll(itemTask, categoriesTask, locationsTask)
                .addOnCompleteListener(requireActivity(), result -> {
                    if (!isCurrentLoad(generation)) return;
                    binding.detailsProgress.setVisibility(View.GONE);
                    if (!itemTask.isSuccessful()) {
                        showError(AuthErrorMessages.fromDatabase(
                                itemTask.getException(), itemKind + "/" + itemId), true);
                        return;
                    }
                    if (!categoriesTask.isSuccessful()) {
                        showError(AuthErrorMessages.fromDatabase(
                                categoriesTask.getException(), "itemCategories"), true);
                        return;
                    }
                    if (!locationsTask.isSuccessful()) {
                        showError(AuthErrorMessages.fromDatabase(
                                locationsTask.getException(), "locations"), true);
                        return;
                    }
                    DataSnapshot snapshot = itemTask.getResult();
                    if (snapshot == null || !snapshot.exists()) {
                        showError(getString(R.string.lost_found_item_not_found), false);
                        return;
                    }
                    LostFoundItem item = LostFoundRepository.mapItem(
                            snapshot, "foundItems".equals(itemKind));
                    if (item == null) {
                        showError(getString(R.string.lost_found_item_not_found), false);
                        return;
                    }
                    User user = UserSession.getCurrentUser();
                    if (reportDetails && (user == null || user.getUid() == null
                            || !user.getUid().equals(item.getReporterId()))) {
                        showError(getString(R.string.lost_found_report_not_owned), false);
                        return;
                    }
                    mapCategories(categoriesTask.getResult());
                    mapLocations(locationsTask.getResult());
                    renderItem(item);
                    renderReportTimeline(item, generation);
                });
    }

    private void mapCategories(DataSnapshot snapshot) {
        categoryNames.clear();
        for (DataSnapshot child : snapshot.getChildren()) {
            Category category = child.getValue(Category.class);
            if (category == null || category.getName() == null) continue;
            String id = category.getCategoryId() == null
                    ? child.getKey() : category.getCategoryId();
            if (id != null && !category.getName().trim().isEmpty()) {
                categoryNames.put(id, category.getName().trim());
            }
        }
    }

    private void mapLocations(DataSnapshot snapshot) {
        locationNames.clear();
        for (DataSnapshot child : snapshot.getChildren()) {
            Location location = child.getValue(Location.class);
            if (location == null) continue;
            String id = location.getLocationId() == null
                    ? child.getKey() : location.getLocationId();
            String label = locationLabel(location);
            if (id != null && label != null) locationNames.put(id, label);
        }
    }

    private void renderItem(LostFoundItem item) {
        binding.detailsName.setText(item.getName() == null
                ? getString(R.string.value_unavailable) : item.getName());
        binding.detailsType.setText(item.getIsFound()
                ? R.string.lost_found_detail_type_found
                : R.string.lost_found_detail_type_lost);
        String reference = item.getReference();
        if (reference == null || reference.trim().isEmpty()) {
            binding.detailsReference.setVisibility(View.GONE);
        } else {
            binding.detailsReference.setVisibility(View.VISIBLE);
            binding.detailsReference.setText(getString(R.string.lost_found_reference, reference));
        }
        if (item.getIsFound()) {
            binding.detailsCustodyStatus.setVisibility(View.VISIBLE);
            binding.detailsCustodyStatus.setText(getString(
                    R.string.lost_found_custody_status,
                    custodyStatusLabel(item.getCustodyStatus())));
        } else {
            binding.detailsCustodyStatus.setVisibility(View.GONE);
        }
        String category = categoryNames.get(item.getItemCategory());
        binding.detailsCategory.setText(getString(
                R.string.lost_found_card_category,
                category == null
                        ? getString(R.string.lost_found_category_unavailable) : category));
        String location = locationNames.get(item.getLocationId());
        binding.detailsLocation.setText(getString(
                R.string.lost_found_card_location,
                location == null
                        ? getString(R.string.lost_found_location_unavailable) : location));
        long date = eventTime(item);
        String dateLabel = date <= 0
                ? getString(R.string.value_unavailable)
                : DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                        .format(date);
        binding.detailsEventTime.setText(getString(
                item.getIsFound()
                        ? R.string.lost_found_detail_event_found
                        : R.string.lost_found_detail_event_lost,
                dateLabel));
        binding.detailsStatus.setText(getString(
                R.string.lost_found_detail_status, statusLabel(item)));
        BadgeStyler.applyLostFoundStatus(binding.detailsStatus, item.getStatus());
        User user = UserSession.getCurrentUser();
        boolean canClaim = !reportDetails && item.getIsFound()
                && LostFoundItem.STATUS_OPEN.equals(item.getStatus())
                && user != null && user.getUid() != null
                && !user.getUid().equals(item.getReporterId());
        binding.detailsClaimAction.setVisibility(canClaim ? View.VISIBLE : View.GONE);
        binding.detailsDescription.setText(item.getDescription() == null
                || item.getDescription().trim().isEmpty()
                ? getString(R.string.value_unavailable)
                : item.getDescription());
        binding.detailsPhoto.setImageResource(R.drawable.ic_item_category);
        binding.detailsPhoto.setContentDescription(getString(R.string.lost_found_category_icon));
        binding.detailsPhoto.setOnClickListener(null);
        binding.detailsContent.setVisibility(View.VISIBLE);
        if (canViewPhoto(item, categoryNames.get(item.getItemCategory()))) {
            loadPhoto(item, loadGeneration);
        }
    }

    private void renderReportTimeline(LostFoundItem item, int generation) {
        if (!reportDetails || binding == null) return;
        binding.detailsTimelineTitle.setVisibility(View.VISIBLE);
        binding.detailsTimeline.setVisibility(View.VISIBLE);
        binding.detailsNextAction.setVisibility(View.VISIBLE);
        List<TimelineEvent> events = new ArrayList<>();
        addTimelineEvent(events, R.string.lost_found_stage_reported, item.getCreatedAt());
        if (item.getIsFound()) {
            if ("pending_handover".equals(item.getCustodyStatus())) {
                addTimelineEvent(events, R.string.lost_found_stage_awaiting_handover,
                        item.getCreatedAt());
            }
            showTimeline(events);
            String nextAction;
            if (LostFoundItem.STATUS_RETURNED.equals(item.getStatus())) {
                nextAction = getString(R.string.lost_found_action_returned);
            } else if ("received".equals(item.getCustodyStatus())) {
                nextAction = getString(R.string.lost_found_action_received);
            } else if ("pending_handover".equals(item.getCustodyStatus())) {
                nextAction = getString(R.string.lost_found_action_handover);
            } else {
                nextAction = getString(R.string.lost_found_action_unavailable);
            }
            binding.detailsNextAction.setText(
                    getString(R.string.lost_found_next_action, nextAction));
            return;
        }

        User user = UserSession.getCurrentUser();
        if (user == null || user.getUid() == null) {
            showTimeline(events);
            binding.detailsNextAction.setText(getString(
                    R.string.lost_found_next_action,
                    getString(R.string.lost_found_action_unavailable)));
            return;
        }
        Task<DataSnapshot> matchesTask = repository.getMyMatches(user.getUid());
        Task<DataSnapshot> claimsIndexTask = repository.getMyClaims(user.getUid());
        Tasks.whenAll(matchesTask, claimsIndexTask).addOnCompleteListener(requireActivity(), result -> {
            if (!isCurrentLoad(generation)) return;
            if (!result.isSuccessful()) {
                Log.e(TAG, "Could not load report timeline for " + item.getItemId(),
                        result.getException());
                binding.detailsError.setText(AuthErrorMessages.fromDatabase(
                        result.getException(), "userMatches/myClaims/" + user.getUid()));
                binding.detailsError.setVisibility(View.VISIBLE);
                binding.detailsRetry.setVisibility(View.VISIBLE);
                showTimeline(events);
                binding.detailsNextAction.setText(getString(
                        R.string.lost_found_next_action,
                        getString(R.string.lost_found_action_unavailable)));
                return;
            }
            List<String> matchIds = new ArrayList<>();
            for (DataSnapshot child : matchesTask.getResult().getChildren()) {
                if (Boolean.TRUE.equals(child.getValue(Boolean.class)) && child.getKey() != null) {
                    matchIds.add(child.getKey());
                }
            }
            List<Task<DataSnapshot>> matchTasks = new ArrayList<>();
            for (String matchId : matchIds) matchTasks.add(repository.getMatch(matchId));
            Tasks.whenAll(matchTasks).addOnCompleteListener(requireActivity(), matchResult -> {
                if (!isCurrentLoad(generation)) return;
                if (!matchResult.isSuccessful()) {
                    Log.e(TAG, "Could not load possible matches for " + item.getItemId(),
                            matchResult.getException());
                    binding.detailsError.setText(AuthErrorMessages.fromDatabase(
                            matchResult.getException(), "itemMatches from userMatches"));
                    binding.detailsError.setVisibility(View.VISIBLE);
                    binding.detailsRetry.setVisibility(View.VISIBLE);
                    showTimeline(events);
                    return;
                }
                Map<String, Set<String>> matchIdsByFoundItem = new HashMap<>();
                Set<String> relatedFoundIds = new LinkedHashSet<>();
                for (int index = 0; index < matchTasks.size(); index++) {
                    DataSnapshot snapshot = matchTasks.get(index).getResult();
                    if (snapshot == null || !snapshot.exists()
                            || !item.getItemId().equals(
                                    snapshot.child("lostItemId").getValue(String.class))
                            || "rejected".equals(
                                    snapshot.child("status").getValue(String.class))) continue;
                    String foundId = snapshot.child("foundItemId").getValue(String.class);
                    if (foundId == null || foundId.trim().isEmpty()) continue;
                    relatedFoundIds.add(foundId);
                    Set<String> matchingIds = matchIdsByFoundItem.get(foundId);
                    if (matchingIds == null) {
                        matchingIds = new LinkedHashSet<>();
                        matchIdsByFoundItem.put(foundId, matchingIds);
                    }
                    matchingIds.add(matchIds.get(index));
                    addTimelineEvent(events, R.string.lost_found_stage_possible_match,
                            timestamp(snapshot.child("createdAt")));
                }
                DataSnapshot claimsIndex = claimsIndexTask.getResult();
                for (DataSnapshot child : claimsIndex.getChildren()) {
                    if (Boolean.TRUE.equals(child.getValue(Boolean.class)) && child.getKey() != null) {
                        relatedFoundIds.add(child.getKey());
                    }
                }
                List<String> foundIds = new ArrayList<>(relatedFoundIds);
                List<Task<DataSnapshot>> claimTasks = new ArrayList<>();
                for (String foundId : foundIds) {
                    claimTasks.add(repository.getClaim(foundId, user.getUid()));
                }
                Tasks.whenAll(claimTasks).addOnCompleteListener(requireActivity(), claimResult -> {
                    if (!isCurrentLoad(generation)) return;
                    String latestClaimStatus = null;
                    long latestClaimTime = 0;
                    if (claimResult.isSuccessful()) {
                        for (int index = 0; index < claimTasks.size(); index++) {
                            DataSnapshot claim = claimTasks.get(index).getResult();
                            if (claim == null || !claim.exists()) continue;
                            String foundId = foundIds.get(index);
                            String lostItemId = claim.child("lostItemId").getValue(String.class);
                            String linkedMatchId = claim.child("matchId").getValue(String.class);
                            Set<String> matchIdsForFound = matchIdsByFoundItem.get(foundId);
                            boolean linkedToReport = item.getItemId().equals(lostItemId)
                                    || matchIdsForFound != null
                                    && matchIdsForFound.contains(linkedMatchId);
                            if (!linkedToReport) continue;
                            long createdAt = timestamp(claim.child("createdAt"));
                            String status = claim.child("status").getValue(String.class);
                            if ("pending".equals(status) || "more_evidence".equals(status)) {
                                addTimelineEvent(events,
                                        R.string.lost_found_stage_verification_pending, createdAt);
                            }
                            if (createdAt > latestClaimTime) {
                                latestClaimTime = createdAt;
                                latestClaimStatus = status;
                            }
                        }
                    } else {
                        Log.e(TAG, "Could not load verification requests for " + item.getItemId(),
                                claimResult.getException());
                    }
                    showTimeline(events);
                    binding.detailsNextAction.setText(getString(
                            R.string.lost_found_next_action,
                            nextLostReportAction(item, latestClaimStatus,
                                    !matchIdsByFoundItem.isEmpty())));
                });
            });
        });
    }

    private String nextLostReportAction(
            LostFoundItem item,
            @Nullable String claimStatus,
            boolean hasPossibleMatch
    ) {
        if (LostFoundItem.STATUS_RETURNED.equals(item.getStatus())) {
            return getString(R.string.lost_found_action_resolved);
        }
        if ("approved".equals(claimStatus)) {
            return getString(R.string.lost_found_action_approved);
        }
        if ("more_evidence".equals(claimStatus)) {
            return getString(R.string.lost_found_action_more_evidence);
        }
        if ("rejected".equals(claimStatus)) {
            return getString(R.string.lost_found_action_rejected);
        }
        if ("pending".equals(claimStatus)) {
            return getString(R.string.lost_found_action_pending_claim);
        }
        if (hasPossibleMatch || LostFoundItem.STATUS_MATCHED.equals(item.getStatus())) {
            return getString(R.string.lost_found_action_matched_lost);
        }
        return getString(R.string.lost_found_action_open_lost);
    }

    private void addTimelineEvent(List<TimelineEvent> events, int title, long timestamp) {
        if (timestamp > 0) events.add(new TimelineEvent(getString(title), timestamp));
    }

    private void showTimeline(List<TimelineEvent> events) {
        if (binding == null) return;
        Collections.sort(events, (left, right) -> Long.compare(left.timestamp, right.timestamp));
        List<String> labels = new ArrayList<>();
        for (TimelineEvent event : events) {
            labels.add(getString(R.string.lost_found_timeline_event,
                    event.title, DateFormat.getDateTimeInstance(
                            DateFormat.MEDIUM, DateFormat.SHORT).format(event.timestamp)));
        }
        binding.detailsTimeline.setText(android.text.TextUtils.join("\n", labels));
    }

    private static long timestamp(DataSnapshot snapshot) {
        Long value = snapshot.getValue(Long.class);
        return value == null ? 0 : value;
    }

    private void loadPhoto(LostFoundItem item, int generation) {
        String imagePath = "images/" + itemKind + "/" + itemId;
        repository.getImage(itemKind, itemId).addOnCompleteListener(requireActivity(), task -> {
            if (!isCurrentLoad(generation)) return;
            if (!task.isSuccessful() || task.getResult() == null) {
                if (task.getException() != null) {
                    binding.detailsError.setText(AuthErrorMessages.fromDatabase(
                            task.getException(), imagePath));
                    binding.detailsError.setVisibility(View.VISIBLE);
                }
                return;
            }
            String encoded = task.getResult().child("data").getValue(String.class);
            if (encoded == null || encoded.isEmpty()) return;
            try {
                byte[] bytes = Base64.decode(encoded, Base64.DEFAULT);
                Bitmap decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                if (decoded == null) {
                    showError(getString(R.string.photo_load_error), false);
                    return;
                }
                fullPhoto = decoded;
                binding.detailsPhoto.setImageBitmap(decoded);
                binding.detailsPhoto.setContentDescription(getString(R.string.lost_found_item_photo));
                binding.detailsPhoto.setClickable(true);
                binding.detailsPhoto.setFocusable(true);
                binding.detailsPhoto.setOnClickListener(ignored -> showFullScreenPhoto());
            } catch (IllegalArgumentException error) {
                Log.e(TAG, "Invalid image data at " + imagePath, error);
                showError(getString(R.string.photo_load_error), false);
            }
        });
    }

    private void showFullScreenPhoto() {
        if (fullPhoto == null || !isAdded()) return;
        Dialog dialog = new Dialog(requireContext(), android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        ImageView image = new ImageView(requireContext());
        image.setImageBitmap(fullPhoto);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setContentDescription(getString(R.string.lost_found_item_photo));
        image.setOnClickListener(ignored -> dialog.dismiss());
        photoDialog = dialog;
        dialog.setContentView(image);
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }
    }

    private boolean canViewPhoto(LostFoundItem item, @Nullable String categoryName) {
        String categoryId = item.getItemCategory();
        boolean privateCategory = "cat_lf_documents".equals(categoryId)
                || "cat_lf_wallets".equals(categoryId)
                || "cat_lf_accessories".equals(categoryId)
                || "Identity Cards".equalsIgnoreCase(categoryId)
                || "Wallets".equalsIgnoreCase(categoryId)
                || "ID Cards & Documents".equalsIgnoreCase(categoryId)
                || "Wallets, Keys & Accessories".equalsIgnoreCase(categoryId)
                || "Identity Cards".equalsIgnoreCase(categoryName)
                || "Wallets".equalsIgnoreCase(categoryName)
                || "ID Cards & Documents".equalsIgnoreCase(categoryName)
                || "Wallets, Keys & Accessories".equalsIgnoreCase(categoryName);
        if (!privateCategory) return true;
        User user = UserSession.getCurrentUser();
        return user != null && (User.ROLE_ADMIN.equals(user.getRole())
                || user.getUid().equals(item.getReporterId()));
    }

    private void showError(String message, boolean allowRetry) {
        if (binding == null) return;
        binding.detailsProgress.setVisibility(View.GONE);
        binding.detailsError.setText(message);
        binding.detailsError.setVisibility(View.VISIBLE);
        binding.detailsRetry.setVisibility(allowRetry ? View.VISIBLE : View.GONE);
    }

    private boolean isCurrentLoad(int generation) {
        return isAdded() && binding != null && generation == loadGeneration;
    }

    private static long eventTime(LostFoundItem item) {
        if (item.getLostAt() != null) return item.getLostAt();
        if (item.getFoundAt() != null) return item.getFoundAt();
        return item.getCreatedAt();
    }

    private String statusLabel(LostFoundItem item) {
        String status = item.getStatus();
        if (LostFoundItem.STATUS_OPEN.equals(status)) {
            return getString(R.string.lost_found_status_open_value);
        }
        if (LostFoundItem.STATUS_MATCHED.equals(status)) {
            return getString(R.string.lost_found_status_matched_value);
        }
        if (LostFoundItem.STATUS_RETURNED.equals(status)) {
            return getString(item.getIsFound()
                    ? R.string.lost_found_status_returned_value
                    : R.string.status_resolved);
        }
        return status == null || status.isEmpty()
                ? getString(R.string.lost_found_status_unknown_value) : status;
    }

    private String custodyStatusLabel(@Nullable String status) {
        if ("pending_handover".equals(status)) {
            return getString(R.string.lost_found_awaiting_handover);
        }
        if ("received".equals(status)) {
            return getString(R.string.lost_found_received_by_admin);
        }
        return getString(R.string.lost_found_handover_status_unavailable);
    }

    private static final class TimelineEvent {
        private final String title;
        private final long timestamp;

        private TimelineEvent(String title, long timestamp) {
            this.title = title;
            this.timestamp = timestamp;
        }
    }

    @Nullable
    private static String locationLabel(Location location) {
        List<String> parts = new ArrayList<>();
        addPart(parts, location.getBuilding());
        addPart(parts, location.getFloor());
        addPart(parts, location.getRoom());
        return parts.isEmpty() ? null : android.text.TextUtils.join(", ", parts);
    }

    private static void addPart(List<String> parts, @Nullable String value) {
        if (value == null || value.trim().isEmpty()) return;
        parts.add(value.trim());
    }

    @Override
    public void onDestroyView() {
        loadGeneration++;
        if (photoDialog != null && photoDialog.isShowing()) photoDialog.dismiss();
        photoDialog = null;
        if (fullPhoto != null && !fullPhoto.isRecycled()) fullPhoto.recycle();
        fullPhoto = null;
        binding = null;
        super.onDestroyView();
    }
}
