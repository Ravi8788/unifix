package com.unifix.utils;

import com.unifix.models.Complaint;

import java.util.Collection;

public final class ComplaintMetrics {
    private ComplaintMetrics() {
    }

    public static StudentCounts forStudent(Collection<Complaint> complaints) {
        int total = 0;
        int pending = 0;
        int inProgress = 0;
        int resolved = 0;
        for (Complaint complaint : complaints) {
            total++;
            String status = complaint.getStatus();
            if (Complaint.STATUS_SUBMITTED.equals(status)
                    || Complaint.STATUS_UNDER_REVIEW.equals(status)
                    || Complaint.STATUS_ASSIGNED.equals(status)) {
                pending++;
            } else if (Complaint.STATUS_IN_PROGRESS.equals(status)) {
                inProgress++;
            } else if (Complaint.STATUS_RESOLVED.equals(status)
                    || Complaint.STATUS_CLOSED.equals(status)) {
                resolved++;
            }
        }
        return new StudentCounts(total, pending, inProgress, resolved);
    }

    public static final class StudentCounts {
        public final int total;
        public final int pending;
        public final int inProgress;
        public final int resolved;

        private StudentCounts(int total, int pending, int inProgress, int resolved) {
            this.total = total;
            this.pending = pending;
            this.inProgress = inProgress;
            this.resolved = resolved;
        }
    }
}
