package com.unifix.repositories;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.unifix.models.Complaint;

import org.junit.Test;

public final class StudentComplaintIsolationTest {
    @Test
    public void acceptsOnlyWellFormedComplaintOwnedByRequestedStudent() {
        Complaint complaint = complaint("complaint_1", "student_1");

        assertTrue(ComplaintRepository.isOwnedStudentComplaint(
                "complaint_1", "student_1", complaint));
        assertFalse(ComplaintRepository.isOwnedStudentComplaint(
                "complaint_1", "student_2", complaint));
        assertFalse(ComplaintRepository.isOwnedStudentComplaint(
                "lost_item_1", "student_1", complaint));
    }

    @Test
    public void rejectsLostFoundLikeRecordsAndUnknownComplaintStatuses() {
        Complaint foundItem = complaint(null, null);
        foundItem.setStatus("received");
        assertFalse(ComplaintRepository.isOwnedStudentComplaint(
                "found_item_1", "student_1", foundItem));

        Complaint invalidStatus = complaint("complaint_1", "student_1");
        invalidStatus.setStatus("received");
        assertFalse(ComplaintRepository.isOwnedStudentComplaint(
                "complaint_1", "student_1", invalidStatus));
    }

    private static Complaint complaint(String id, String studentId) {
        Complaint complaint = new Complaint();
        complaint.setComplaintId(id);
        complaint.setStudentId(studentId);
        complaint.setTitle("Broken classroom fan");
        complaint.setStatus(Complaint.STATUS_SUBMITTED);
        return complaint;
    }
}
