package com.unifix.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.textview.MaterialTextView;
import com.unifix.R;
import com.unifix.ui.BadgeStyler;

import java.util.Objects;

public final class LostFoundSectionAdapter extends ListAdapter<
        LostFoundSectionAdapter.SectionRow, LostFoundSectionAdapter.ViewHolder> {
    public interface OnRowClickListener {
        void onClick(@NonNull SectionRow row);
    }

    private final OnRowClickListener listener;

    public LostFoundSectionAdapter(@NonNull OnRowClickListener listener) {
        super(DIFF_CALLBACK);
        this.listener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_lost_found_section, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        SectionRow row = getItem(position);
        holder.title.setText(row.title);
        holder.subtitle.setText(row.subtitle);
        holder.status.setText(row.status);
        BadgeStyler.applyWorkflowStatus(holder.status, row.status);
        holder.itemView.setOnClickListener(ignored -> listener.onClick(row));
    }

    private static final DiffUtil.ItemCallback<SectionRow> DIFF_CALLBACK =
            new DiffUtil.ItemCallback<SectionRow>() {
                @Override
                public boolean areItemsTheSame(
                        @NonNull SectionRow oldItem,
                        @NonNull SectionRow newItem
                ) {
                    return oldItem.id.equals(newItem.id);
                }

                @Override
                public boolean areContentsTheSame(
                        @NonNull SectionRow oldItem,
                        @NonNull SectionRow newItem
                ) {
                    return oldItem.equals(newItem);
                }
            };

    public static final class SectionRow {
        public final String id;
        public final String title;
        public final String subtitle;
        public final String status;
        @Nullable public final String foundItemId;
        @Nullable public final String requesterUid;
        @Nullable public final String requestId;

        public SectionRow(
                @NonNull String id,
                @NonNull String title,
                @NonNull String subtitle,
                @NonNull String status,
                @Nullable String foundItemId,
                @Nullable String requesterUid
        ) {
            this(id, title, subtitle, status, foundItemId, requesterUid, null);
        }

        public SectionRow(
                @NonNull String id,
                @NonNull String title,
                @NonNull String subtitle,
                @NonNull String status,
                @Nullable String foundItemId,
                @Nullable String requesterUid,
                @Nullable String requestId
        ) {
            this.id = id;
            this.title = title;
            this.subtitle = subtitle;
            this.status = status;
            this.foundItemId = foundItemId;
            this.requesterUid = requesterUid;
            this.requestId = requestId;
        }

        @Override
        public boolean equals(@Nullable Object object) {
            if (this == object) return true;
            if (!(object instanceof SectionRow)) return false;
            SectionRow other = (SectionRow) object;
            return id.equals(other.id)
                    && title.equals(other.title)
                    && subtitle.equals(other.subtitle)
                    && status.equals(other.status)
                    && Objects.equals(foundItemId, other.foundItemId)
                    && Objects.equals(requesterUid, other.requesterUid)
                    && Objects.equals(requestId, other.requestId);
        }

        @Override
        public int hashCode() {
            return Objects.hash(id, title, subtitle, status, foundItemId, requesterUid, requestId);
        }
    }

    static final class ViewHolder extends RecyclerView.ViewHolder {
        private final MaterialTextView title;
        private final MaterialTextView subtitle;
        private final MaterialTextView status;

        ViewHolder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.section_row_title);
            subtitle = itemView.findViewById(R.id.section_row_subtitle);
            status = itemView.findViewById(R.id.section_row_status);
        }
    }
}
