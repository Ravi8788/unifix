package com.unifix.utils;

import com.unifix.models.Complaint;

import java.util.List;

public final class StaffWorkMetrics {
    public static final class Counts {
        public final int newlyAssigned;
        public final int accepted;
        public final int inProgress;
        public final int resolved;

        private Counts(int newlyAssigned, int accepted, int inProgress, int resolved) {
            this.newlyAssigned = newlyAssigned;
            this.accepted = accepted;
            this.inProgress = inProgress;
            this.resolved = resolved;
        }
    }

    private StaffWorkMetrics() {
    }

    public static Counts summarize(List<Complaint> complaints) {
        int newlyAssigned = 0;
        int accepted = 0;
        int inProgress = 0;
        int resolved = 0;
        for (Complaint complaint : complaints) {
            if (Complaint.STATUS_ASSIGNED.equals(complaint.getStatus())) {
                if (complaint.getAcceptedAt() == null) {
                    newlyAssigned++;
                } else {
                    accepted++;
                }
            } else if (Complaint.STATUS_IN_PROGRESS.equals(complaint.getStatus())) {
                inProgress++;
            } else if (Complaint.STATUS_RESOLVED.equals(complaint.getStatus())
                    || Complaint.STATUS_CLOSED.equals(complaint.getStatus())) {
                resolved++;
            }
        }
        return new Counts(newlyAssigned, accepted, inProgress, resolved);
    }
}
