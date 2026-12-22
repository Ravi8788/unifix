package com.unifix.models;

public final class FeedbackRecord {
    private final String complaintId;
    private final String studentId;
    private final int rating;
    private final String comment;
    private final long createdAt;

    public FeedbackRecord(
            String complaintId,
            String studentId,
            int rating,
            String comment,
            long createdAt
    ) {
        this.complaintId = complaintId;
        this.studentId = studentId;
        this.rating = rating;
        this.comment = comment;
        this.createdAt = createdAt;
    }

    public String getComplaintId() {
        return complaintId;
    }

    public String getStudentId() {
        return studentId;
    }

    public int getRating() {
        return rating;
    }

    public String getComment() {
        return comment;
    }

    public long getCreatedAt() {
        return createdAt;
    }
}
