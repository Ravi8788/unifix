package com.unifix.fragments;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.android.material.textview.MaterialTextView;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.ServerValue;
import android.util.Base64;
import com.unifix.R;
import com.unifix.databinding.FragmentComplaintDetailBinding;
import com.unifix.models.Category;
import com.unifix.models.Complaint;
import com.unifix.models.ComplaintUpdate;
import com.unifix.models.Location;
import com.unifix.models.User;
import com.unifix.repositories.CatalogRepository;
import com.unifix.repositories.ComplaintRepository;
import com.unifix.repositories.StaffRepository;
import com.unifix.services.AuthErrorMessages;
import com.unifix.ui.BadgeStyler;
import com.unifix.services.AuthNavigator;
import com.unifix.services.FirebaseServices;
import com.unifix.services.UserSession;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ComplaintDetailFragment extends Fragment {
    private FragmentComplaintDetailBinding binding;
    private final ComplaintRepository complaintRepository = new ComplaintRepository();
    private final CatalogRepository catalogRepository = new CatalogRepository();
    private final StaffRepository staffRepository = new StaffRepository();
    private ComplaintRepository.Subscription complaintSubscription;
    private ComplaintRepository.Subscription historySubscription;
    private String complaintId;
    private boolean isAdmin;
    private boolean requestInProgress;
    private Complaint complaint;
    private List<ComplaintUpdate> history = new ArrayList<>();
    private final Map<String, String> categoryNames = new HashMap<>();
    private final Map<String, String> locationNames = new HashMap<>();
    private User studentProfile;
    private String studentProfileUid;
    private boolean complaintPhotoRequested;
    private byte[] complaintPhotoBytes;

    public ComplaintDetailFragment() {
        super(R.layout.fragment_complaint_detail);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentComplaintDetailBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        User user = UserSession.getCurrentUser();
        if (user == null || !user.getIsActive()) {
            AuthNavigator.openLogin(this, getString(R.string.session_expired));
            return;
        }
        isAdmin = User.ROLE_ADMIN.equals(user.getRole());
        Bundle arguments = getArguments();
        complaintId = arguments == null ? null : arguments.getString("complaintId");
        if (complaintId == null || complaintId.isEmpty()) {
            showError(getString(R.string.complaint_detail_missing));
            return;
        }
        binding.toolbar.getRoot().setTitle(R.string.complaint_details_title);
        binding.toolbar.getRoot().setNavigationIcon(R.drawable.ic_arrow_back);
        binding.toolbar.getRoot().setNavigationOnClickListener(
                ignored -> NavHostFragment.findNavController(this).navigateUp());
        binding.detailRetryButton.setOnClickListener(ignored -> load());
        binding.complaintPhotoRetry.setOnClickListener(ignored -> {
            complaintPhotoRequested = false;
            loadComplaintPhoto();
        });
        binding.complaintPhoto.setOnClickListener(ignored -> showFullScreenPhoto());
        binding.adminActions.setVisibility(isAdmin ? View.VISIBLE : View.GONE);
        binding.rejectAction.setOnClickListener(ignored -> showRejectDialog());
        binding.feedbackSubmit.setOnClickListener(ignored -> submitFeedback());
        loadLabels();
        load();
    }

    private void loadLabels() {
        catalogRepository.getAllCategories().addOnCompleteListener(requireActivity(), task -> {
            if (!isAdded() || binding == null || !task.isSuccessful() || task.getResult() == null) {
                return;
            }
            for (DataSnapshot child : task.getResult().getChildren()) {
                Category item = child.getValue(Category.class);
                if (item != null && item.getCategoryId() != null) {
                    categoryNames.put(item.getCategoryId(), item.getName());
                }
            }
            renderComplaint();
        });
        catalogRepository.getAllLocations().addOnCompleteListener(requireActivity(), task -> {
            if (!isAdded() || binding == null || !task.isSuccessful() || task.getResult() == null) {
                return;
            }
            for (DataSnapshot child : task.getResult().getChildren()) {
                Location item = child.getValue(Location.class);
                if (item != null && item.getLocationId() != null) {
                    locationNames.put(item.getLocationId(), locationLabel(item));
                }
            }
            renderComplaint();
        });
    }

    private void load() {
        if (binding == null || complaintId == null) return;
        closeSubscriptions();
        binding.detailProgress.setVisibility(View.VISIBLE);
        binding.statusMessage.setVisibility(View.GONE);
        binding.detailRetryButton.setVisibility(View.GONE);
        complaintSubscription = complaintRepository.observeComplaint(
                complaintId,
                new ComplaintRepository.SnapshotListener() {
                    @Override
                    public void onChanged(@NonNull DataSnapshot snapshot) {
                        if (!isAdded() || binding == null) return;
                        complaint = snapshot.getValue(Complaint.class);
                        binding.detailProgress.setVisibility(View.GONE);
                        if (complaint == null) {
                            showError(getString(R.string.complaint_detail_missing));
                            return;
                        }
                        renderComplaint();
                        loadComplaintPhoto();
                        if (isAdmin && complaint.getStudentId() != null
                                && !complaint.getStudentId().equals(studentProfileUid)) {
                            loadStudentProfile(complaint.getStudentId());
                        }
                    }

                    @Override
                    public void onError(@NonNull DatabaseError error) {
                        if (!isAdded() || binding == null) return;
                        binding.detailProgress.setVisibility(View.GONE);
                        showError(AuthErrorMessages.fromDatabase(error));
                        binding.detailRetryButton.setVisibility(View.VISIBLE);
                    }
                });
        historySubscription = complaintRepository.observeHistory(
                complaintId,
                new ComplaintRepository.SnapshotListener() {
                    @Override
                    public void onChanged(@NonNull DataSnapshot snapshot) {
                        if (!isAdded() || binding == null) return;
                        history.clear();
                        for (DataSnapshot child : snapshot.getChildren()) {
                            ComplaintUpdate update = child.getValue(ComplaintUpdate.class);
                            if (update != null) history.add(update);
                        }
                        history.sort(Comparator.comparingLong(ComplaintUpdate::getCreatedAt));
                        renderTimeline();
                    }

                    @Override
                    public void onError(@NonNull DatabaseError error) {
                        if (!isAdded() || binding == null) return;
                        showError(AuthErrorMessages.fromDatabase(error));
                    }
                });
    }

    private void loadComplaintPhoto() {
        if (binding == null || complaintId == null || complaintPhotoRequested) return;
        complaintPhotoRequested = true;
        binding.complaintPhotoProgress.setVisibility(View.VISIBLE);
        binding.complaintPhotoError.setVisibility(View.GONE);
        binding.complaintPhotoRetry.setVisibility(View.GONE);
        FirebaseServices.database().getReference("images/complaints")
                .child(complaintId).get().addOnCompleteListener(requireActivity(), task -> {
                    if (!isAdded() || binding == null) return;
                    binding.complaintPhotoProgress.setVisibility(View.GONE);
                    if (!task.isSuccessful() || task.getResult() == null) {
                        showPhotoLoadError();
                        return;
                    }
                    String encoded = task.getResult().child("data").getValue(String.class);
                    if (encoded == null || encoded.isEmpty()) return;
                    try {
                        complaintPhotoBytes = Base64.decode(encoded, Base64.DEFAULT);
                        Bitmap bitmap = BitmapFactory.decodeByteArray(
                                complaintPhotoBytes, 0, complaintPhotoBytes.length);
                        if (bitmap == null) {
                            showPhotoLoadError();
                            return;
                        }
                        binding.complaintPhoto.setImageBitmap(bitmap);
                        binding.complaintPhotoCard.setVisibility(View.VISIBLE);
                    } catch (IllegalArgumentException error) {
                        showPhotoLoadError();
                    }
                });
    }

    private void showPhotoLoadError() {
        if (binding == null) return;
        binding.complaintPhotoError.setVisibility(View.VISIBLE);
        binding.complaintPhotoRetry.setVisibility(View.VISIBLE);
    }

    private void showFullScreenPhoto() {
        if (complaintPhotoBytes == null || !isAdded()) return;
        Bitmap bitmap = BitmapFactory.decodeByteArray(
                complaintPhotoBytes, 0, complaintPhotoBytes.length);
        if (bitmap == null) {
            showPhotoLoadError();
            return;
        }
        Dialog dialog = new Dialog(requireContext(),
                android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        ImageView image = new ImageView(requireContext());
        image.setBackgroundColor(Color.BLACK);
        image.setImageBitmap(bitmap);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setOnClickListener(ignored -> dialog.dismiss());
        dialog.setContentView(image);
        dialog.show();
        Window window = dialog.getWindow();
        if (window != null) {
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT);
        }
    }

    private void loadStudentProfile(String uid) {
        studentProfileUid = uid;
        complaintRepository.getStudentProfile(uid).addOnCompleteListener(requireActivity(), task -> {
            if (!isAdded() || binding == null) {
                return;
            }
            if (!task.isSuccessful() || task.getResult() == null) {
                showError(AuthErrorMessages.fromDatabase(task.getException()));
                return;
            }
            studentProfile = task.getResult().getValue(User.class);
            renderStudentDetails();
        });
    }

    private void renderComplaint() {
        if (binding == null || complaint == null) return;
        binding.reference.setText(complaint.getComplaintReference());
        binding.title.setText(complaint.getTitle());
        binding.description.setText(complaint.getDescription());
        binding.categoryLocation.setText(getString(
                R.string.complaint_category_location_format,
                categoryNames.containsKey(complaint.getCategoryId())
                        ? categoryNames.get(complaint.getCategoryId())
                        : getString(R.string.catalog_unknown),
                locationNames.containsKey(complaint.getLocationId())
                        ? locationNames.get(complaint.getLocationId())
                        : getString(R.string.catalog_unknown)));
        MaterialTextView status = binding.getRoot().findViewById(R.id.status_badge);
        status.setText(statusString(complaint.getStatus()));
        BadgeStyler.applyComplaintStatus(status, complaint.getStatus());
        MaterialTextView priority = binding.getRoot().findViewById(R.id.priority_label);
        priority.setText(priorityString(complaint.getPriority()));
        BadgeStyler.applyPriority(priority, complaint.getPriority());

        if (complaint.getAssignedStaffName() != null
                && !complaint.getAssignedStaffName().isEmpty()) {
            binding.assignedStaff.setText(getString(
                    R.string.complaint_assigned_staff,
                    complaint.getAssignedStaffName()));
        } else {
            binding.assignedStaff.setText(R.string.complaint_awaiting_staff_assignment);
        }
        binding.assignedStaff.setVisibility(View.VISIBLE);
        if (complaint.getRejectionReason() != null
                && !complaint.getRejectionReason().isEmpty()) {
            binding.rejectionReason.setText(getString(
                    R.string.complaint_rejection_reason,
                    complaint.getRejectionReason()));
            binding.rejectionReason.setVisibility(View.VISIBLE);
        } else {
            binding.rejectionReason.setVisibility(View.GONE);
        }
        if (complaint.getResolutionNotes() != null
                && !complaint.getResolutionNotes().isEmpty()) {
            binding.resolutionNotes.setText(getString(
                    R.string.complaint_resolution_notes,
                    complaint.getResolutionNotes()));
            binding.resolutionNotes.setVisibility(View.VISIBLE);
        } else {
            binding.resolutionNotes.setVisibility(View.GONE);
        }
        renderTimestamps();
        renderAdminActions();
        renderStudentDetails();
        renderTimeline();
        renderFeedback();
    }

    private void renderFeedback() {
        if (binding == null || complaint == null) return;
        User user = UserSession.getCurrentUser();
        boolean canSubmit = user != null
                && !isAdmin
                && User.ROLE_STUDENT.equals(user.getRole())
                && user.getUid().equals(complaint.getStudentId())
                && Complaint.STATUS_CLOSED.equals(complaint.getStatus());
        if (!canSubmit) {
            binding.feedbackSection.setVisibility(View.GONE);
            return;
        }
        FirebaseServices.database().getReference("feedback")
                .child(complaint.getComplaintId()).get()
                .addOnCompleteListener(requireActivity(), task -> {
                    if (!isAdded() || binding == null) return;
                    boolean exists = task.isSuccessful()
                            && task.getResult() != null
                            && task.getResult().exists();
                    binding.feedbackSection.setVisibility(exists ? View.GONE : View.VISIBLE);
                    if (exists) {
                        String comment = task.getResult().child("comment").getValue(String.class);
                        long rating = 0;
                        Long ratingValue = task.getResult().child("rating").getValue(Long.class);
                        if (ratingValue != null) rating = ratingValue;
                        binding.statusMessage.setText(getString(
                                R.string.feedback_saved_with_rating,
                                rating,
                                comment == null || comment.isEmpty()
                                        ? getString(R.string.feedback_no_comment)
                                        : comment));
                        binding.statusMessage.setTextColor(
                                androidx.core.content.ContextCompat.getColor(
                                        requireContext(), R.color.success));
                        binding.statusMessage.setVisibility(View.VISIBLE);
                    }
                });
    }

    private void submitFeedback() {
        if (requestInProgress || binding == null || complaint == null) return;
        int rating = (int) binding.feedbackRating.getRating();
        String comment = binding.feedbackComment.getText() == null
                ? ""
                : binding.feedbackComment.getText().toString().trim();
        if (rating < 1 || rating > 5 || comment.length() > 500) {
            showError(getString(R.string.feedback_error));
            return;
        }
        requestInProgress = true;
        FirebaseServices.awaitDatabaseConnection().addOnCompleteListener(
                requireActivity(),
                connectionTask -> {
                    if (!isAdded() || binding == null) return;
                    if (!connectionTask.isSuccessful()
                            || !Boolean.TRUE.equals(connectionTask.getResult())) {
                        requestInProgress = false;
                        showError(getString(R.string.offline_submission_blocked));
                        return;
                    }
                    complaintRepository.submitFeedback(complaint, rating, comment)
                            .addOnCompleteListener(requireActivity(), task -> {
                                requestInProgress = false;
                                if (!isAdded() || binding == null) return;
                                if (!task.isSuccessful()) {
                                    showError(AuthErrorMessages.fromDatabase(task.getException()));
                                    return;
                                }
                                binding.feedbackSection.setVisibility(View.GONE);
                                binding.statusMessage.setText(R.string.feedback_saved);
                                binding.statusMessage.setTextColor(
                                        androidx.core.content.ContextCompat.getColor(
                                                requireContext(), R.color.success));
                                binding.statusMessage.setVisibility(View.VISIBLE);
                            });
                });
    }

    private void renderStudentDetails() {
        if (binding == null || !isAdmin || studentProfile == null) return;
        String details = getString(
                R.string.admin_student_details,
                studentProfile.getName(),
                nullToEmpty(studentProfile.getEmail()),
                nullToEmpty(studentProfile.getDepartment()),
                nullToEmpty(studentProfile.getRollNumber()),
                nullToEmpty(studentProfile.getAcademicYear()),
                nullToEmpty(studentProfile.getSpecialization()));
        binding.studentDetails.setText(details);
        binding.studentDetails.setVisibility(View.VISIBLE);
    }

    private void renderTimestamps() {
        if (complaint == null) return;
        DateFormat format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT);
        StringBuilder values = new StringBuilder(getString(
                R.string.complaint_timestamp_created,
                format.format(new Date(complaint.getCreatedAt()))));
        appendTimestamp(values, R.string.complaint_timestamp_updated, complaint.getUpdatedAt(), format);
        appendTimestamp(values, R.string.complaint_timestamp_reviewed, complaint.getReviewedAt(), format);
        appendTimestamp(values, R.string.complaint_timestamp_verified, complaint.getVerifiedAt(), format);
        appendTimestamp(values, R.string.complaint_timestamp_assigned, complaint.getAssignedAt(), format);
        appendTimestamp(values, R.string.complaint_timestamp_accepted, complaint.getAcceptedAt(), format);
        appendTimestamp(values, R.string.complaint_timestamp_resolved, complaint.getResolvedAt(), format);
        appendTimestamp(values, R.string.complaint_timestamp_closed, complaint.getClosedAt(), format);
        appendTimestamp(values, R.string.complaint_timestamp_rejected, complaint.getRejectedAt(), format);
        binding.timestamps.setText(values);
        binding.timestamps.setVisibility(View.VISIBLE);
    }

    private void appendTimestamp(
            StringBuilder output,
            int label,
            @Nullable Long timestamp,
            DateFormat format
    ) {
        if (timestamp != null && timestamp > 0) {
            output.append('\n').append(getString(label, format.format(new Date(timestamp))));
        }
    }

    private void renderTimeline() {
        if (binding == null || complaint == null) return;
        binding.timelineContainer.removeAllViews();
        for (int index = 0; index < history.size(); index++) {
            ComplaintUpdate update = history.get(index);
            if (Complaint.STATUS_REJECTED.equals(update.getNewStatus())) continue;
            addTimelineEntry(
                    statusString(update.getNewStatus()),
                    update.getNotes(),
                    update.getCreatedAt(),
                    complaint.getStatus().equals(update.getNewStatus()),
                    false);
        }
        if (Complaint.STATUS_REJECTED.equals(complaint.getStatus())) {
            MaterialTextView rejectedHeading = new MaterialTextView(requireContext());
            rejectedHeading.setText(R.string.timeline_rejected_title);
            rejectedHeading.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleSmall);
            rejectedHeading.setTextColor(ContextCompat.getColor(requireContext(), R.color.error));
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            params.topMargin = getResources().getDimensionPixelSize(R.dimen.space_3);
            rejectedHeading.setLayoutParams(params);
            binding.timelineContainer.addView(rejectedHeading);
            for (ComplaintUpdate update : history) {
                if (Complaint.STATUS_REJECTED.equals(update.getNewStatus())) {
                    addTimelineEntry(
                            R.string.status_rejected,
                            update.getNotes(),
                            update.getCreatedAt(),
                            true,
                            false);
                }
            }
        }
    }

    private void addTimelineEntry(
            int title,
            String notes,
            long timestamp,
            boolean current,
            boolean pending
    ) {
        View row = LayoutInflater.from(requireContext())
                .inflate(R.layout.component_timeline_entry, binding.timelineContainer, false);
        MaterialTextView titleView = row.findViewById(R.id.timeline_title);
        MaterialTextView noteView = row.findViewById(R.id.timeline_note);
        MaterialTextView timestampView = row.findViewById(R.id.timeline_timestamp);
        android.widget.ImageView marker = row.findViewById(R.id.timeline_marker);
        titleView.setText(title);
        titleView.setTextColor(ContextCompat.getColor(
                requireContext(),
                current ? R.color.primary : pending ? R.color.secondary_text : R.color.primary_text));
        if (notes == null || notes.isEmpty()) {
            noteView.setVisibility(View.GONE);
        } else {
            noteView.setText(notes);
        }
        if (pending) {
            timestampView.setText(R.string.timeline_pending);
            marker.setColorFilter(ContextCompat.getColor(requireContext(), R.color.border));
        } else {
            DateFormat format = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT);
            timestampView.setText(format.format(new Date(timestamp)));
            if (current) {
                marker.setColorFilter(ContextCompat.getColor(requireContext(), R.color.primary));
            }
        }
        binding.timelineContainer.addView(row);
    }

    private void renderAdminActions() {
        if (binding == null || !isAdmin || complaint == null) return;
        binding.adminActions.setVisibility(View.VISIBLE);
        binding.primaryAction.setVisibility(View.VISIBLE);
        binding.secondaryAction.setVisibility(View.GONE);
        binding.rejectAction.setVisibility(View.GONE);
        switch (complaint.getStatus()) {
            case Complaint.STATUS_SUBMITTED:
                binding.primaryAction.setText(R.string.complaint_start_review);
                binding.primaryAction.setOnClickListener(ignored -> startReview());
                break;
            case Complaint.STATUS_UNDER_REVIEW:
                if (complaint.getVerifiedAt() == null) {
                    binding.primaryAction.setText(R.string.complaint_verify_action);
                    binding.primaryAction.setOnClickListener(ignored -> verifyComplaint());
                    binding.secondaryAction.setText(R.string.complaint_assign_action);
                    binding.secondaryAction.setVisibility(View.GONE);
                } else {
                    binding.primaryAction.setText(R.string.complaint_assign_action);
                    binding.primaryAction.setOnClickListener(ignored -> chooseStaff(false));
                }
                binding.rejectAction.setVisibility(View.VISIBLE);
                break;
            case Complaint.STATUS_ASSIGNED:
            case Complaint.STATUS_IN_PROGRESS:
                binding.primaryAction.setText(R.string.complaint_reassign_action);
                binding.primaryAction.setOnClickListener(ignored -> chooseStaff(true));
                break;
            case Complaint.STATUS_RESOLVED:
                binding.primaryAction.setText(R.string.complaint_close_action);
                binding.primaryAction.setOnClickListener(ignored -> closeComplaint());
                break;
            default:
                binding.primaryAction.setVisibility(View.GONE);
                break;
        }
    }

    private void startReview() {
        confirmAction(R.string.complaint_start_review, () -> {
            Map<String, Object> fields = new HashMap<>();
            fields.put("reviewedAt", ServerValue.TIMESTAMP);
            applyAdminAction(
                    fields,
                    Complaint.STATUS_UNDER_REVIEW,
                    getString(R.string.history_review_started),
                    "complaint_review_started",
                    getString(R.string.audit_review_started));
        });
    }

    private void verifyComplaint() {
        confirmAction(R.string.complaint_verify_action, () -> {
            Map<String, Object> fields = new HashMap<>();
            fields.put("verifiedAt", ServerValue.TIMESTAMP);
            fields.put("verifiedBy", UserSession.getCurrentUser().getUid());
            applyAdminAction(
                    fields,
                    Complaint.STATUS_UNDER_REVIEW,
                    getString(R.string.history_verified),
                    "complaint_verified",
                    getString(R.string.audit_verified));
        });
    }

    private void chooseStaff(boolean reassign) {
        staffRepository.getStaff().addOnCompleteListener(requireActivity(), staffTask -> {
            if (!isAdded() || binding == null) return;
            if (!staffTask.isSuccessful() || staffTask.getResult() == null) {
                showError(AuthErrorMessages.fromDatabase(staffTask.getException()));
                return;
            }
            complaintRepository.getAllAdminComplaints().addOnCompleteListener(
                    requireActivity(),
                    complaintsTask -> {
                        if (!isAdded() || binding == null) return;
                        if (!complaintsTask.isSuccessful() || complaintsTask.getResult() == null) {
                            showError(AuthErrorMessages.fromDatabase(complaintsTask.getException()));
                            return;
                        }
                        showStaffPicker(staffTask.getResult(), complaintsTask.getResult(), reassign);
                    });
        });
    }

    private void showStaffPicker(
            DataSnapshot staffSnapshot,
            DataSnapshot complaintSnapshot,
            boolean reassign
    ) {
        List<User> activeStaff = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (DataSnapshot child : staffSnapshot.getChildren()) {
            User staff = child.getValue(User.class);
            if (staff != null
                    && User.ROLE_STAFF.equals(staff.getRole())
                    && staff.getIsActive()
                    && (!reassign || !staff.getUid().equals(complaint.getAssignedStaffId()))) {
                activeStaff.add(staff);
                int workload = openWorkload(complaintSnapshot, staff.getUid());
                labels.add(getString(
                        R.string.assignment_staff_summary,
                        staff.getName(),
                        nullToEmpty(staff.getDepartment()),
                        nullToEmpty(staff.getSpecialization()),
                        workload));
            }
        }
        if (activeStaff.isEmpty()) {
            showError(getString(R.string.no_active_staff));
            return;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(reassign
                        ? R.string.complaint_reassign_action
                        : R.string.complaint_assign_action)
                .setItems(labels.toArray(new String[0]), (dialog, which) -> {
                    User selected = activeStaff.get(which);
                    confirmAssignment(selected, reassign);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private static int openWorkload(DataSnapshot snapshot, String staffUid) {
        int count = 0;
        for (DataSnapshot child : snapshot.getChildren()) {
            Complaint item = child.getValue(Complaint.class);
            if (item != null
                    && staffUid.equals(item.getAssignedStaffId())
                    && (Complaint.STATUS_ASSIGNED.equals(item.getStatus())
                    || Complaint.STATUS_IN_PROGRESS.equals(item.getStatus()))) {
                count++;
            }
        }
        return count;
    }

    private void confirmAssignment(User staff, boolean reassign) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(reassign
                        ? R.string.complaint_reassign_action
                        : R.string.complaint_assign_action)
                .setMessage(getString(R.string.assignment_confirmation, staff.getName()))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.confirm_action, (dialog, which) -> assign(staff, reassign))
                .show();
    }

    private void assign(User staff, boolean reassign) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("assignedStaffId", staff.getUid());
        fields.put("assignedStaffName", staff.getName());
        fields.put("assignedAt", ServerValue.TIMESTAMP);
        if (reassign) fields.put("acceptedAt", null);
        applyAdminAction(
                fields,
                Complaint.STATUS_ASSIGNED,
                getString(reassign ? R.string.history_reassigned : R.string.history_assigned, staff.getName()),
                reassign ? "complaint_reassigned" : "complaint_assigned",
                getString(reassign ? R.string.audit_reassigned : R.string.audit_assigned, staff.getName()));
    }

    private void showRejectDialog() {
        TextInputLayout input = new TextInputLayout(
                requireContext(),
                null,
                com.google.android.material.R.attr.textInputOutlinedStyle);
        input.setHint(R.string.complaint_rejection_reason_label);
        input.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        TextInputEditText editText = new TextInputEditText(requireContext());
        editText.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        editText.setMinLines(3);
        input.addView(editText);
        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.complaint_reject_action)
                .setMessage(R.string.complaint_rejection_prompt)
                .setView(input)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.complaint_reject_action, null)
                .create();
        dialog.setOnShowListener(ignored ->
                dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
                        .setOnClickListener(button -> {
                            String reason = editText.getText() == null
                                    ? ""
                                    : editText.getText().toString().trim();
                            if (reason.length() < 5 || reason.length() > 500) {
                                input.setError(getString(R.string.complaint_rejection_error));
                                return;
                            }
                            dialog.dismiss();
                            reject(reason);
                        }));
        dialog.show();
    }

    private void reject(String reason) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("rejectionReason", reason);
        fields.put("rejectedAt", ServerValue.TIMESTAMP);
        fields.put("rejectedBy", UserSession.getCurrentUser().getUid());
        applyAdminAction(
                fields,
                Complaint.STATUS_REJECTED,
                reason,
                "complaint_rejected",
                getString(R.string.audit_rejected));
    }

    private void closeComplaint() {
        confirmAction(R.string.complaint_close_action, () -> {
            Map<String, Object> fields = new HashMap<>();
            fields.put("closedAt", ServerValue.TIMESTAMP);
            applyAdminAction(
                    fields,
                    Complaint.STATUS_CLOSED,
                    getString(R.string.history_closed),
                    "complaint_closed",
                    getString(R.string.audit_closed));
        });
    }

    private void confirmAction(int title, Runnable action) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(title)
                .setMessage(R.string.complaint_action_confirmation)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.confirm_action, (dialog, which) -> action.run())
                .show();
    }

    private void applyAdminAction(
            Map<String, Object> fields,
            String newStatus,
            String notes,
            String auditAction,
            String auditSummary
    ) {
        if (requestInProgress || binding == null || complaint == null) return;
        requestInProgress = true;
        setActionsEnabled(false);
        FirebaseServices.awaitDatabaseConnection().addOnCompleteListener(
                requireActivity(),
                connectionTask -> {
                    if (!isAdded() || binding == null) return;
                    if (!connectionTask.isSuccessful()
                            || !Boolean.TRUE.equals(connectionTask.getResult())) {
                        finishAction();
                        showError(getString(R.string.offline_submission_blocked));
                        return;
                    }
                    complaintRepository.applyAdminAction(
                                    complaint,
                                    fields,
                                    newStatus,
                                    notes,
                                    auditAction,
                                    auditSummary)
                            .addOnCompleteListener(requireActivity(), task -> {
                                if (!isAdded() || binding == null) return;
                                finishAction();
                                if (!task.isSuccessful()) {
                                    DatabaseError error = DatabaseError.fromException(
                                            task.getException());
                                    if (error.getCode() == DatabaseError.PERMISSION_DENIED) {
                                        showError(getString(R.string.record_changed_refresh));
                                        binding.detailRetryButton.setVisibility(View.VISIBLE);
                                    } else {
                                        showError(AuthErrorMessages.fromDatabase(error));
                                    }
                                    return;
                                }
                                binding.statusMessage.setText(R.string.admin_action_saved);
                                binding.statusMessage.setTextColor(ContextCompat.getColor(
                                        requireContext(),
                                        R.color.success));
                                binding.statusMessage.setVisibility(View.VISIBLE);
                            });
                });
    }

    private void finishAction() {
        requestInProgress = false;
        setActionsEnabled(true);
    }

    private void setActionsEnabled(boolean enabled) {
        if (binding == null) return;
        binding.primaryAction.setEnabled(enabled);
        binding.secondaryAction.setEnabled(enabled);
        binding.rejectAction.setEnabled(enabled);
    }

    private void showError(String message) {
        if (binding == null) return;
        binding.statusMessage.setText(message);
        binding.statusMessage.setTextColor(ContextCompat.getColor(requireContext(), R.color.error));
        binding.statusMessage.setVisibility(View.VISIBLE);
    }

    private static int milestoneIndex(String status, String[] milestones) {
        for (int index = 0; index < milestones.length; index++) {
            if (milestones[index].equals(status)) return index;
        }
        return -1;
    }

    private int statusString(String status) {
        switch (status) {
            case Complaint.STATUS_SUBMITTED: return R.string.status_submitted;
            case Complaint.STATUS_UNDER_REVIEW: return R.string.status_under_review;
            case Complaint.STATUS_ASSIGNED: return R.string.status_assigned;
            case Complaint.STATUS_IN_PROGRESS: return R.string.status_in_progress;
            case Complaint.STATUS_RESOLVED: return R.string.status_resolved;
            case Complaint.STATUS_CLOSED: return R.string.status_closed;
            case Complaint.STATUS_REJECTED: return R.string.status_rejected;
            default: return R.string.status_unknown;
        }
    }

    private int priorityString(String priority) {
        if (Complaint.PRIORITY_LOW.equals(priority)) return R.string.priority_low;
        if (Complaint.PRIORITY_HIGH.equals(priority)) return R.string.priority_high;
        return R.string.priority_medium;
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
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

    private void closeSubscriptions() {
        if (complaintSubscription != null) {
            complaintSubscription.close();
            complaintSubscription = null;
        }
        if (historySubscription != null) {
            historySubscription.close();
            historySubscription = null;
        }
    }

    @Override
    public void onDestroyView() {
        closeSubscriptions();
        binding = null;
        super.onDestroyView();
    }
}
