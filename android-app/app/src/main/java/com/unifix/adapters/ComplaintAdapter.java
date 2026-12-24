package com.unifix.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.textview.MaterialTextView;
import com.google.android.material.button.MaterialButton;
import com.unifix.R;
import com.unifix.models.Complaint;
import com.unifix.ui.BadgeStyler;

import java.text.DateFormat;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

public final class ComplaintAdapter
        extends ListAdapter<Complaint, ComplaintAdapter.ComplaintViewHolder> {
    public interface OnComplaintClickListener {
        void onComplaintClick(@NonNull Complaint complaint);
    }

    private final OnComplaintClickListener clickListener;
    private final DateFormat dateFormat = DateFormat.getDateInstance(DateFormat.MEDIUM);
    private Map<String, String> categoryNames = new HashMap<>();
    private Map<String, String> locationNames = new HashMap<>();
    private Map<String, String> staffNames = new HashMap<>();
    private boolean historyMode;
    private int actionLabelResource;

    public ComplaintAdapter(@NonNull OnComplaintClickListener clickListener) {
        super(DIFF_CALLBACK);
        this.clickListener = clickListener;
    }

    public void setLabels(
            @NonNull Map<String, String> categories,
            @NonNull Map<String, String> locations
    ) {
        setLabels(categories, locations, new HashMap<>());
    }

    public void setLabels(
            @NonNull Map<String, String> categories,
            @NonNull Map<String, String> locations,
            @NonNull Map<String, String> staff
    ) {
        categoryNames = new HashMap<>(categories);
        locationNames = new HashMap<>(locations);
        staffNames = new HashMap<>(staff);
        notifyDataSetChanged();
    }

    public void setHistoryMode(boolean historyMode) {
        this.historyMode = historyMode;
        notifyDataSetChanged();
    }

    public void setActionLabel(int labelResource) {
        actionLabelResource = labelResource;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ComplaintViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.component_complaint_card, parent, false);
        return new ComplaintViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ComplaintViewHolder holder, int position) {
        Complaint complaint = getItem(position);
        holder.reference.setText(complaint.getComplaintReference());
        holder.title.setText(complaint.getTitle());
        String category = categoryNames.getOrDefault(
                complaint.getCategoryId(),
                holder.itemView.getResources().getString(R.string.catalog_unknown));
        String location = locationNames.getOrDefault(
                complaint.getLocationId(),
                holder.itemView.getResources().getString(R.string.catalog_unknown));
        String staff = staffNames.get(complaint.getAssignedStaffId());
        Long resolvedAt = complaint.getResolvedAt();
        long date = historyMode && resolvedAt != null
                ? resolvedAt
                : complaint.getCreatedAt();
        String details = String.format(
                "%1$s · %2$s · %3$s",
                category,
                location,
                dateFormat.format(date));
        if (staff != null && !staff.isEmpty()) {
            details += " · " + holder.itemView.getResources().getString(
                    R.string.assigned_staff_short,
                    staff);
        }
        holder.location.setText(details);
        holder.status.setText(statusLabel(complaint.getStatus()));
        holder.priority.setText(priorityLabel(complaint.getPriority()));
        BadgeStyler.applyComplaintStatus(holder.status, complaint.getStatus());
        BadgeStyler.applyPriority(holder.priority, complaint.getPriority());
        String resolutionNotes = complaint.getResolutionNotes();
        if (historyMode && resolutionNotes != null && !resolutionNotes.isEmpty()) {
            holder.resolutionSummary.setText(
                    holder.itemView.getResources().getString(
                            R.string.staff_resolution_notes,
                            resolutionNotes));
            holder.resolutionSummary.setVisibility(View.VISIBLE);
        } else {
            holder.resolutionSummary.setVisibility(View.GONE);
        }
        if (actionLabelResource == 0) {
            holder.actionButton.setVisibility(View.GONE);
        } else {
            holder.actionButton.setText(actionLabelResource);
            holder.actionButton.setVisibility(View.VISIBLE);
            holder.actionButton.setOnClickListener(
                    ignored -> clickListener.onComplaintClick(complaint));
        }
        holder.itemView.setOnClickListener(ignored -> clickListener.onComplaintClick(complaint));
    }

    private static int statusLabel(String status) {
        if (Complaint.STATUS_SUBMITTED.equals(status)) return R.string.status_submitted;
        if (Complaint.STATUS_UNDER_REVIEW.equals(status)) return R.string.status_under_review;
        if (Complaint.STATUS_ASSIGNED.equals(status)) return R.string.status_assigned;
        if (Complaint.STATUS_IN_PROGRESS.equals(status)) return R.string.status_in_progress;
        if (Complaint.STATUS_RESOLVED.equals(status)) return R.string.status_resolved;
        if (Complaint.STATUS_CLOSED.equals(status)) return R.string.status_closed;
        if (Complaint.STATUS_REJECTED.equals(status)) return R.string.status_rejected;
        return R.string.status_unknown;
    }

    private static int priorityLabel(String priority) {
        if (Complaint.PRIORITY_LOW.equals(priority)) return R.string.priority_low;
        if (Complaint.PRIORITY_HIGH.equals(priority)) return R.string.priority_high;
        return R.string.priority_medium;
    }

    private static final DiffUtil.ItemCallback<Complaint> DIFF_CALLBACK =
            new DiffUtil.ItemCallback<Complaint>() {
                @Override
                public boolean areItemsTheSame(
                        @NonNull Complaint oldItem,
                        @NonNull Complaint newItem
                ) {
                    return oldItem.getComplaintId().equals(newItem.getComplaintId());
                }

                @Override
                public boolean areContentsTheSame(
                        @NonNull Complaint oldItem,
                        @NonNull Complaint newItem
                ) {
                    return oldItem.getUpdatedAt() == newItem.getUpdatedAt()
                            && Objects.equals(oldItem.getStatus(), newItem.getStatus())
                            && Objects.equals(oldItem.getTitle(), newItem.getTitle())
                            && Objects.equals(oldItem.getComplaintReference(),
                                    newItem.getComplaintReference())
                            && Objects.equals(oldItem.getCategoryId(), newItem.getCategoryId())
                            && Objects.equals(oldItem.getLocationId(), newItem.getLocationId())
                            && Objects.equals(oldItem.getPriority(), newItem.getPriority())
                            && Objects.equals(oldItem.getAssignedStaffId(), newItem.getAssignedStaffId())
                            && Objects.equals(oldItem.getAssignedStaffName(), newItem.getAssignedStaffName());
                }
            };

    static final class ComplaintViewHolder extends RecyclerView.ViewHolder {
        private final MaterialTextView reference;
        private final MaterialTextView title;
        private final MaterialTextView location;
        private final MaterialTextView status;
        private final MaterialTextView priority;
        private final MaterialTextView resolutionSummary;
        private final MaterialButton actionButton;

        ComplaintViewHolder(@NonNull View itemView) {
            super(itemView);
            reference = itemView.findViewById(R.id.reference);
            title = itemView.findViewById(R.id.title);
            location = itemView.findViewById(R.id.location);
            status = itemView.findViewById(R.id.status_badge);
            priority = itemView.findViewById(R.id.priority_label);
            resolutionSummary = itemView.findViewById(R.id.resolution_summary);
            actionButton = itemView.findViewById(R.id.card_action);
        }
    }
}
