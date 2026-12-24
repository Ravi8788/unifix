package com.unifix.ui;

import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;

import com.unifix.R;
import com.unifix.models.Complaint;
import com.unifix.models.LostFoundItem;

import java.util.Locale;

public final class BadgeStyler {
    private BadgeStyler() {
    }

    public static void applyComplaintStatus(@NonNull TextView badge, String status) {
        int background;
        int foreground;
        if (Complaint.STATUS_UNDER_REVIEW.equals(status)) {
            background = R.color.warning_soft;
            foreground = R.color.warning;
        } else if (Complaint.STATUS_IN_PROGRESS.equals(status)
                || Complaint.STATUS_ASSIGNED.equals(status)) {
            background = R.color.info_soft;
            foreground = R.color.info;
        } else if (Complaint.STATUS_RESOLVED.equals(status)) {
            background = R.color.success_soft;
            foreground = R.color.success;
        } else if (Complaint.STATUS_CLOSED.equals(status)) {
            background = R.color.elevated_surface;
            foreground = R.color.secondary_text;
        } else if (Complaint.STATUS_REJECTED.equals(status)) {
            background = R.color.error_soft;
            foreground = R.color.error;
        } else {
            background = R.color.info_soft;
            foreground = R.color.info;
        }
        applyPalette(badge, background, foreground);
    }

    public static void applyPriority(
            @NonNull TextView label,
            String priority
    ) {
        int background;
        int foreground;
        if (Complaint.PRIORITY_LOW.equals(priority)) {
            background = R.color.success_soft;
            foreground = R.color.success;
        } else if (Complaint.PRIORITY_HIGH.equals(priority)) {
            background = R.color.error_soft;
            foreground = R.color.error;
        } else {
            background = R.color.warning_soft;
            foreground = R.color.warning;
        }
        applyPalette(label, background, foreground);
        label.setGravity(Gravity.CENTER);
    }

    public static void applyActiveState(@NonNull TextView badge, boolean active) {
        applyPalette(
                badge,
                active ? R.color.success_soft : R.color.elevated_surface,
                active ? R.color.success : R.color.secondary_text);
    }

    public static void applyLostFoundStatus(@NonNull TextView badge, String status) {
        if (LostFoundItem.STATUS_RETURNED.equals(status)) {
            applyPalette(badge, R.color.success_soft, R.color.success);
        } else if (LostFoundItem.STATUS_OPEN.equals(status)
                || LostFoundItem.STATUS_MATCHED.equals(status)) {
            applyPalette(badge, R.color.info_soft, R.color.info);
        } else {
            applyPalette(badge, R.color.elevated_surface, R.color.secondary_text);
        }
    }

    public static void applyWorkflowStatus(@NonNull TextView badge, String status) {
        String normalized = status == null ? "" : status.trim().toLowerCase(Locale.ROOT);
        if (normalized.contains("reject") || normalized.contains("denied")
                || normalized.contains("cancel") || normalized.contains("failed")) {
            applyPalette(badge, R.color.error_soft, R.color.error);
        } else if (normalized.contains("verified") || normalized.contains("returned")
                || normalized.contains("received") || normalized.contains("approved")
                || normalized.contains("resolved") || normalized.contains("accepted")) {
            applyPalette(badge, R.color.success_soft, R.color.success);
        } else if (normalized.contains("progress")) {
            applyPalette(badge, R.color.info_soft, R.color.info);
        } else if (normalized.contains("pending") || normalized.contains("review")
                || normalized.contains("evidence")) {
            applyPalette(badge, R.color.warning_soft, R.color.warning);
        } else if (normalized.isEmpty()) {
            applyPalette(badge, R.color.elevated_surface, R.color.secondary_text);
        } else {
            applyPalette(badge, R.color.info_soft, R.color.info);
        }
    }

    private static void applyPalette(
            @NonNull TextView view,
            int background,
            int foreground
    ) {
        view.setBackgroundTintList(ColorStateList.valueOf(
                ContextCompat.getColor(view.getContext(), background)));
        view.setTextColor(ContextCompat.getColor(view.getContext(), foreground));
    }
}
