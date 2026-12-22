package com.unifix.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import com.unifix.models.Complaint;

import org.junit.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public final class ComplaintWorkflowTest {
    @Test
    public void referenceUsesYearAndSixUppercaseLetters() {
        String reference = ComplaintReferenceGenerator.generate(2026, new Random(7));

        assertTrue(reference.matches("UF-2026-[A-Z]{6}"));
    }

    @Test
    public void referenceUsesConfiguredPrefix() {
        String reference = ComplaintReferenceGenerator.generate("CAMP", 2026, new Random(7));

        assertTrue(reference.matches("CAMP-2026-[A-Z]{6}"));
    }

    @Test
    public void studentCountsIncludeRejectedOnlyInTotal() {
        List<Complaint> complaints = new ArrayList<>();
        complaints.add(complaint(Complaint.STATUS_SUBMITTED));
        complaints.add(complaint(Complaint.STATUS_UNDER_REVIEW));
        complaints.add(complaint(Complaint.STATUS_ASSIGNED));
        complaints.add(complaint(Complaint.STATUS_IN_PROGRESS));
        complaints.add(complaint(Complaint.STATUS_RESOLVED));
        complaints.add(complaint(Complaint.STATUS_CLOSED));
        complaints.add(complaint(Complaint.STATUS_REJECTED));

        ComplaintMetrics.StudentCounts counts = ComplaintMetrics.forStudent(complaints);

        assertEquals(7, counts.total);
        assertEquals(3, counts.pending);
        assertEquals(1, counts.inProgress);
        assertEquals(2, counts.resolved);
    }

    @Test
    public void staffCountsSeparateUnacceptedAcceptedAndActiveWork() {
        List<Complaint> complaints = new ArrayList<>();
        complaints.add(complaint(Complaint.STATUS_ASSIGNED));
        Complaint accepted = complaint(Complaint.STATUS_ASSIGNED);
        accepted.setAcceptedAt(100L);
        complaints.add(accepted);
        complaints.add(complaint(Complaint.STATUS_IN_PROGRESS));
        complaints.add(complaint(Complaint.STATUS_RESOLVED));
        complaints.add(complaint(Complaint.STATUS_CLOSED));

        StaffWorkMetrics.Counts counts = StaffWorkMetrics.summarize(complaints);

        assertEquals(1, counts.newlyAssigned);
        assertEquals(1, counts.accepted);
        assertEquals(1, counts.inProgress);
        assertEquals(2, counts.resolved);
    }

    private static Complaint complaint(String status) {
        Complaint complaint = new Complaint();
        complaint.setStatus(status);
        return complaint;
    }
}
