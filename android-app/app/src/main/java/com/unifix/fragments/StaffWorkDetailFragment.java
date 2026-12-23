package com.unifix.fragments;

import android.os.Bundle;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.core.content.ContextCompat;

import com.google.android.gms.tasks.Task;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.ServerValue;
import com.unifix.R;
import com.unifix.databinding.FragmentStaffWorkDetailBinding;
import com.unifix.models.Category;
import com.unifix.models.Complaint;
import com.unifix.models.ComplaintUpdate;
import com.unifix.models.Location;
import com.unifix.models.User;
import com.unifix.repositories.CatalogRepository;
import com.unifix.repositories.ComplaintRepository;
import com.unifix.services.AuthErrorMessages;
import com.unifix.ui.BadgeStyler;
import com.unifix.services.AuthNavigator;
import com.unifix.services.FirebaseServices;
import com.unifix.services.UserSession;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class StaffWorkDetailFragment extends Fragment {
    private interface Mutation {
        Task<Void> execute();
    }

    private static final class TimedNote {
        private final long createdAt;
        private final String text;

        private TimedNote(long createdAt, String text) {
            this.createdAt = createdAt;
            this.text = text;
        }
    }

    private FragmentStaffWorkDetailBinding binding;
    private final ComplaintRepository complaintRepository = new ComplaintRepository();
    private final CatalogRepository catalogRepository = new CatalogRepository();
    private ComplaintRepository.Subscription complaintSubscription;
    private ComplaintRepository.Subscription historySubscription;
    private String complaintId;
    private String staffUid;
    private Complaint complaint;
    private boolean requestInProgress;
    private final Map<String, String> categoryNames = new HashMap<>();
    private final Map<String, String> locationNames = new HashMap<>();

    public StaffWorkDetailFragment() {
        super(R.layout.fragment_staff_work_detail);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentStaffWorkDetailBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        User user = UserSession.getCurrentUser();
        if (user == null || !User.ROLE_STAFF.equals(user.getRole()) || !user.getIsActive()) {
            AuthNavigator.openLogin(this, getString(R.string.session_expired));
            return;
        }
        staffUid = user.getUid();
        Bundle arguments = getArguments();
        complaintId = arguments == null ? null : arguments.getString("complaintId");
        if (complaintId == null || complaintId.isEmpty()) {
            showError(getString(R.string.complaint_detail_missing));
            return;
        }
        binding.toolbar.getRoot().setTitle(R.string.staff_work_detail_title);
        binding.toolbar.getRoot().setNavigationIcon(R.drawable.ic_arrow_back);
        binding.toolbar.getRoot().setNavigationOnClickListener(
                ignored -> NavHostFragment.findNavController(this).navigateUp());
        binding.toolbar.getRoot().setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_notifications) {
                NavHostFragment.findNavController(this).navigate(R.id.staffNotifications);
                return true;
            }
            return false;
        });
        binding.detailRetry.setOnClickListener(ignored -> {
            loadLabels();
            observeWork();
        });
        binding.acceptWork.setOnClickListener(ignored -> confirmAccept());
        binding.startWork.setOnClickListener(ignored -> startWork());
        binding.addProgressNote.setOnClickListener(ignored -> showProgressNoteDialog());
        binding.resolveWork.setOnClickListener(ignored -> showResolutionDialog());
        loadLabels();
        observeWork();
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
            renderComplaint();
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
            renderComplaint();
        });
    }

    private void observeWork() {
        if (binding == null || complaintId == null) {
            return;
        }
        closeSubscriptions();
        binding.detailProgress.setVisibility(View.VISIBLE);
        binding.detailMessage.setVisibility(View.GONE);
        binding.detailRetry.setVisibility(View.GONE);
        binding.workActions.setVisibility(View.GONE);
        complaintSubscription = complaintRepository.observeComplaint(
                complaintId,
                new ComplaintRepository.SnapshotListener() {
                    @Override
                    public void onChanged(@NonNull DataSnapshot snapshot) {
                        if (!isAdded() || binding == null) {
                            return;
                        }
                        Complaint updated = snapshot.getValue(Complaint.class);
                        if (updated == null || !staffUid.equals(updated.getAssignedStaffId())) {
                            complaint = null;
                            binding.detailProgress.setVisibility(View.GONE);
                            binding.workActions.setVisibility(View.GONE);
                            showError(getString(R.string.staff_work_no_longer_assigned));
                            return;
                        }
                        complaint = updated;
                        binding.detailProgress.setVisibility(View.GONE);
                        binding.detailMessage.setVisibility(View.GONE);
                        binding.detailRetry.setVisibility(View.GONE);
                        renderComplaint();
                    }

                    @Override
                    public void onError(@NonNull DatabaseError error) {
                        if (!isAdded() || binding == null) {
                            return;
                        }
                        binding.detailProgress.setVisibility(View.GONE);
                        showError(error.getCode() == DatabaseError.PERMISSION_DENIED
                                ? getString(R.string.staff_work_no_longer_assigned)
                                : AuthErrorMessages.fromDatabase(error));
                    }
                });
        historySubscription = complaintRepository.observeHistory(
                complaintId,
                new ComplaintRepository.SnapshotListener() {
                    @Override
                    public void onChanged(@NonNull DataSnapshot snapshot) {
                        if (!isAdded() || binding == null) {
                            return;
                        }
                        renderHistory(snapshot);
                    }

                    @Override
                    public void onError(@NonNull DatabaseError error) {
                        if (!isAdded() || binding == null) {
                            return;
                        }
                        showError(AuthErrorMessages.fromDatabase(error));
                    }
                });
    }

    private void renderComplaint() {
        if (binding == null || complaint == null) {
            return;
        }
        binding.reference.setText(complaint.getComplaintReference());
        binding.title.setText(complaint.getTitle());
        binding.description.setText(complaint.getDescription());
        binding.statusBadge.getRoot().setText(statusLabel(complaint.getStatus()));
        BadgeStyler.applyComplaintStatus(
                binding.statusBadge.getRoot(),
                complaint.getStatus());
        binding.priorityBadge.priorityLabel.setText(priorityLabel(complaint.getPriority()));
        BadgeStyler.applyPriority(
                binding.priorityBadge.priorityLabel,
                binding.priorityBadge.priorityDot,
                complaint.getPriority());
        String category = categoryNames.getOrDefault(
                complaint.getCategoryId(),
                getString(R.string.catalog_unknown));
        String location = locationNames.getOrDefault(
                complaint.getLocationId(),
                getString(R.string.catalog_unknown));
        binding.categoryLocation.setText(
                getString(R.string.staff_category_location, category, location));
        long assignedAt = complaint.getAssignedAt() == null
                ? complaint.getCreatedAt()
                : complaint.getAssignedAt();
        binding.assignedDate.setText(getString(
                R.string.staff_assigned_date,
                DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                        .format(assignedAt)));
        String resolutionNotes = complaint.getResolutionNotes();
        if (resolutionNotes == null || resolutionNotes.isEmpty()) {
            binding.resolutionNotes.setVisibility(View.GONE);
        } else {
            binding.resolutionNotes.setText(
                    getString(R.string.staff_resolution_notes, resolutionNotes));
            binding.resolutionNotes.setVisibility(View.VISIBLE);
        }

        boolean assigned = Complaint.STATUS_ASSIGNED.equals(complaint.getStatus());
        boolean inProgress = Complaint.STATUS_IN_PROGRESS.equals(complaint.getStatus());
        binding.acceptWork.setVisibility(
                assigned && complaint.getAcceptedAt() == null ? View.VISIBLE : View.GONE);
        binding.startWork.setVisibility(
                assigned && complaint.getAcceptedAt() != null ? View.VISIBLE : View.GONE);
        binding.addProgressNote.setVisibility(inProgress ? View.VISIBLE : View.GONE);
        binding.resolveWork.setVisibility(inProgress ? View.VISIBLE : View.GONE);
        binding.workActions.setVisibility(
                binding.acceptWork.getVisibility() == View.VISIBLE
                        || binding.startWork.getVisibility() == View.VISIBLE
                        || binding.addProgressNote.getVisibility() == View.VISIBLE
                        || binding.resolveWork.getVisibility() == View.VISIBLE
                        ? View.VISIBLE : View.GONE);
        setActionEnabled(!requestInProgress);
    }

    private void renderHistory(DataSnapshot snapshot) {
        if (binding == null) {
            return;
        }
        List<TimedNote> notes = new ArrayList<>();
        for (DataSnapshot child : snapshot.getChildren()) {
            ComplaintUpdate update = child.getValue(ComplaintUpdate.class);
            if (update != null && update.getNotes() != null && !update.getNotes().isEmpty()) {
                notes.add(new TimedNote(update.getCreatedAt(), getString(
                        R.string.staff_work_history_entry,
                        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                                .format(update.getCreatedAt()),
                        statusLabel(update.getNewStatus()),
                        update.getNotes())));
            }
        }
        notes.sort(Comparator.comparingLong(note -> note.createdAt));
        if (notes.isEmpty()) {
            binding.workNotes.setText(R.string.staff_notes_empty);
            return;
        }
        StringBuilder text = new StringBuilder();
        for (TimedNote note : notes) {
            if (text.length() > 0) {
                text.append("\n\n");
            }
            text.append(note.text);
        }
        binding.workNotes.setText(text);
    }

    private void confirmAccept() {
        if (requestInProgress || complaint == null) {
            return;
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.staff_accept_work)
                .setMessage(R.string.staff_accept_confirmation)
                .setNegativeButton(R.string.cancel_action, null)
                .setPositiveButton(R.string.confirm_action, (dialog, which) -> submitMutation(
                        R.string.staff_work_accepted,
                        () -> complaintRepository.acceptStaffWork(complaint)))
                .show();
    }

    private void startWork() {
        if (requestInProgress || complaint == null) {
            return;
        }
        submitMutation(
                R.string.staff_work_started,
                () -> complaintRepository.applyStaffAction(
                        complaint,
                        new HashMap<>(),
                        Complaint.STATUS_IN_PROGRESS,
                        getString(R.string.staff_work_started_note)));
    }

    private void showProgressNoteDialog() {
        if (requestInProgress || complaint == null) {
            return;
        }
        TextInputLayout inputLayout = createNoteInput(R.string.staff_progress_note_prompt);
        TextInputEditText input = (TextInputEditText) inputLayout.getEditText();
        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.staff_progress_note_title)
                .setView(inputLayout)
                .setNegativeButton(R.string.cancel_action, null)
                .setPositiveButton(R.string.save_action, null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(
                androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
            String note = text(input);
            if (note.length() < 10 || note.length() > 500) {
                inputLayout.setError(getString(R.string.staff_progress_note_error));
                return;
            }
            inputLayout.setError(null);
            dialog.dismiss();
            submitMutation(
                    R.string.staff_progress_note_saved,
                    () -> complaintRepository.applyStaffAction(
                            complaint,
                            new HashMap<>(),
                            Complaint.STATUS_IN_PROGRESS,
                            note));
        }));
        dialog.show();
    }

    private void showResolutionDialog() {
        if (requestInProgress || complaint == null) {
            return;
        }
        TextInputLayout inputLayout = createNoteInput(R.string.staff_resolution_note_prompt);
        TextInputEditText input = (TextInputEditText) inputLayout.getEditText();
        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.staff_resolution_note_title)
                .setView(inputLayout)
                .setNegativeButton(R.string.cancel_action, null)
                .setPositiveButton(R.string.continue_action, null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(
                androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(button -> {
            String notes = text(input);
            if (notes.length() < 20 || notes.length() > 1000) {
                inputLayout.setError(getString(R.string.staff_resolution_note_error));
                return;
            }
            inputLayout.setError(null);
            dialog.dismiss();
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.staff_resolve_work)
                    .setMessage(getString(R.string.staff_resolve_confirmation) + "\n\n" + notes)
                    .setNegativeButton(R.string.cancel_action, null)
                    .setPositiveButton(R.string.confirm_action, (confirmDialog, which) -> {
                        Map<String, Object> fields = new HashMap<>();
                        fields.put("resolutionNotes", notes);
                        fields.put("resolvedAt", ServerValue.TIMESTAMP);
                        submitMutation(
                                R.string.staff_work_resolved,
                                () -> complaintRepository.applyStaffAction(
                                        complaint,
                                        fields,
                                        Complaint.STATUS_RESOLVED,
                                        notes));
                    })
                    .show();
        }));
        dialog.show();
    }

    private TextInputLayout createNoteInput(int hintResource) {
        TextInputLayout inputLayout = new TextInputLayout(requireContext());
        inputLayout.setHint(getString(hintResource));
        inputLayout.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        inputLayout.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        TextInputEditText input = new TextInputEditText(inputLayout.getContext());
        input.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setMinLines(3);
        input.setMaxLines(7);
        input.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        input.setPadding(
                getResources().getDimensionPixelSize(R.dimen.space_3),
                getResources().getDimensionPixelSize(R.dimen.space_3),
                getResources().getDimensionPixelSize(R.dimen.space_3),
                getResources().getDimensionPixelSize(R.dimen.space_3));
        inputLayout.addView(input);
        input.requestFocus();
        return inputLayout;
    }

    private void submitMutation(int successMessage, Mutation mutation) {
        if (requestInProgress || binding == null) {
            return;
        }
        requestInProgress = true;
        setActionEnabled(false);
        binding.detailProgress.setVisibility(View.VISIBLE);
        binding.detailMessage.setVisibility(View.GONE);
        FirebaseServices.awaitDatabaseConnection().addOnCompleteListener(
                requireActivity(),
                connectionTask -> {
                    if (!isAdded() || binding == null) {
                        return;
                    }
                    if (!connectionTask.isSuccessful()
                            || !Boolean.TRUE.equals(connectionTask.getResult())) {
                        finishMutation();
                        showError(getString(R.string.staff_work_connection_required));
                        return;
                    }
                    Task<Void> task;
                    try {
                        task = mutation.execute();
                    } catch (IllegalStateException exception) {
                        finishMutation();
                        showError(getString(R.string.record_changed_refresh));
                        return;
                    }
                    task.addOnCompleteListener(requireActivity(), result -> {
                        if (!isAdded() || binding == null) {
                            return;
                        }
                        finishMutation();
                        if (!result.isSuccessful()) {
                            showMutationError(result.getException());
                            return;
                        }
                        Snackbar.make(
                                binding.getRoot(),
                                getString(successMessage),
                                Snackbar.LENGTH_SHORT).show();
                        observeWork();
                    });
                });
    }

    private void finishMutation() {
        requestInProgress = false;
        if (binding != null) {
            binding.detailProgress.setVisibility(View.GONE);
            setActionEnabled(true);
        }
    }

    private void setActionEnabled(boolean enabled) {
        if (binding == null) {
            return;
        }
        binding.acceptWork.setEnabled(enabled);
        binding.startWork.setEnabled(enabled);
        binding.addProgressNote.setEnabled(enabled);
        binding.resolveWork.setEnabled(enabled);
    }

    private void showMutationError(Exception exception) {
        DatabaseError error = exception == null ? null : DatabaseError.fromException(exception);
        if (error != null && error.getCode() == DatabaseError.PERMISSION_DENIED) {
            showError(getString(R.string.record_changed_refresh));
        } else {
            showError(AuthErrorMessages.fromDatabase(exception));
        }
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

    private void showError(String message) {
        if (binding == null) {
            return;
        }
        binding.detailMessage.setText(message);
        binding.detailMessage.setVisibility(View.VISIBLE);
        binding.detailRetry.setVisibility(View.VISIBLE);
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

    private String statusLabel(String status) {
        int resource;
        if (Complaint.STATUS_SUBMITTED.equals(status)) resource = R.string.status_submitted;
        else if (Complaint.STATUS_UNDER_REVIEW.equals(status)) resource = R.string.status_under_review;
        else if (Complaint.STATUS_ASSIGNED.equals(status)) resource = R.string.status_assigned;
        else if (Complaint.STATUS_IN_PROGRESS.equals(status)) resource = R.string.status_in_progress;
        else if (Complaint.STATUS_RESOLVED.equals(status)) resource = R.string.status_resolved;
        else if (Complaint.STATUS_CLOSED.equals(status)) resource = R.string.status_closed;
        else if (Complaint.STATUS_REJECTED.equals(status)) resource = R.string.status_rejected;
        else resource = R.string.status_unknown;
        return getString(resource);
    }

    private String priorityLabel(String priority) {
        if (Complaint.PRIORITY_LOW.equals(priority)) return getString(R.string.priority_low);
        if (Complaint.PRIORITY_HIGH.equals(priority)) return getString(R.string.priority_high);
        return getString(R.string.priority_medium);
    }

    private static String text(EditText input) {
        return input == null || input.getText() == null
                ? ""
                : input.getText().toString().trim();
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
        closeSubscriptions();
        binding = null;
        super.onDestroyView();
    }
}
