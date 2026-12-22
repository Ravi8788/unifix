package com.unifix.adapters;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.textview.MaterialTextView;
import com.unifix.R;
import com.unifix.models.NotificationRecord;

import java.text.DateFormat;

public final class NotificationAdapter
        extends ListAdapter<NotificationRecord, NotificationAdapter.NotificationViewHolder> {
    public interface OnNotificationClickListener {
        void onClick(@NonNull NotificationRecord notification);
    }

    private final OnNotificationClickListener listener;
    private final DateFormat dateFormat = DateFormat.getDateTimeInstance(
            DateFormat.MEDIUM,
            DateFormat.SHORT);

    public NotificationAdapter(@NonNull OnNotificationClickListener listener) {
        super(DIFF_CALLBACK);
        this.listener = listener;
    }

    @NonNull
    @Override
    public NotificationViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_notification, parent, false);
        return new NotificationViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull NotificationViewHolder holder, int position) {
        NotificationRecord item = getItem(position);
        holder.title.setText(item.getTitle());
        holder.message.setText(item.getMessage());
        holder.date.setText(dateFormat.format(item.getCreatedAt()));
        holder.unread.setVisibility(item.getIsRead() ? View.GONE : View.VISIBLE);
        holder.title.setTypeface(null, item.getIsRead()
                ? android.graphics.Typeface.NORMAL
                : android.graphics.Typeface.BOLD);
        holder.itemView.setOnClickListener(ignored -> listener.onClick(item));
    }

    private static final DiffUtil.ItemCallback<NotificationRecord> DIFF_CALLBACK =
            new DiffUtil.ItemCallback<NotificationRecord>() {
                @Override
                public boolean areItemsTheSame(
                        @NonNull NotificationRecord oldItem,
                        @NonNull NotificationRecord newItem
                ) {
                    return oldItem.getNotificationId().equals(newItem.getNotificationId());
                }

                @Override
                public boolean areContentsTheSame(
                        @NonNull NotificationRecord oldItem,
                        @NonNull NotificationRecord newItem
                ) {
                    return oldItem.getIsRead() == newItem.getIsRead()
                            && oldItem.getMessage().equals(newItem.getMessage())
                            && oldItem.getCreatedAt() == newItem.getCreatedAt();
                }
            };

    static final class NotificationViewHolder extends RecyclerView.ViewHolder {
        private final MaterialTextView title;
        private final MaterialTextView message;
        private final MaterialTextView date;
        private final View unread;

        NotificationViewHolder(@NonNull View itemView) {
            super(itemView);
            title = itemView.findViewById(R.id.notification_title);
            message = itemView.findViewById(R.id.notification_message);
            date = itemView.findViewById(R.id.notification_date);
            unread = itemView.findViewById(R.id.notification_unread);
        }
    }
}
