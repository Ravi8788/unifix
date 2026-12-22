package com.unifix.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.unifix.R;
import com.unifix.models.Complaint;
import com.unifix.models.FeedbackRecord;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;

public final class FeedbackAdapter extends RecyclerView.Adapter<FeedbackAdapter.Holder> {
    private List<FeedbackRecord> records = new ArrayList<>();
    private Map<String, Complaint> complaints = Map.of();

    public void submit(
            @NonNull List<FeedbackRecord> records,
            @NonNull Map<String, Complaint> complaints
    ) {
        this.records = new ArrayList<>(records);
        this.complaints = complaints;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_admin_feedback, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        FeedbackRecord record = records.get(position);
        Complaint complaint = complaints.get(record.getComplaintId());
        holder.rating.setText(holder.itemView.getContext().getString(
                R.string.admin_feedback_rating_value, record.getRating()));
        if (complaint == null) {
            holder.complaint.setText(holder.itemView.getContext().getString(
                    R.string.admin_feedback_complaint_id, record.getComplaintId()));
        } else {
            holder.complaint.setText(holder.itemView.getContext().getString(
                    R.string.admin_feedback_complaint_details,
                    complaint.getComplaintReference(),
                    complaint.getTitle(),
                    complaint.getStatus() == null
                            ? "Unavailable" : complaint.getStatus().replace('_', ' ')));
        }
        if (record.getComment() == null || record.getComment().isEmpty()) {
            holder.comment.setText(R.string.admin_feedback_no_comment);
        } else {
            holder.comment.setText(record.getComment());
        }
        holder.date.setText(DateFormat.getDateTimeInstance(
                DateFormat.MEDIUM, DateFormat.SHORT).format(new Date(record.getCreatedAt())));
    }

    @Override
    public int getItemCount() {
        return records.size();
    }

    static final class Holder extends RecyclerView.ViewHolder {
        private final TextView rating;
        private final TextView complaint;
        private final TextView comment;
        private final TextView date;

        Holder(@NonNull View itemView) {
            super(itemView);
            rating = itemView.findViewById(R.id.feedback_rating);
            complaint = itemView.findViewById(R.id.feedback_complaint);
            comment = itemView.findViewById(R.id.feedback_comment);
            date = itemView.findViewById(R.id.feedback_date);
        }
    }
}
