package com.unifix.repositories;

import androidx.annotation.NonNull;

import android.util.Log;

import com.google.android.gms.tasks.Task;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ServerValue;
import com.google.firebase.database.ValueEventListener;
import com.unifix.models.Complaint;
import com.unifix.services.FirebaseServices;
import com.unifix.services.RealtimeListenerRegistry;

import java.io.Closeable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public final class ComplaintRepository {
    private static final String TAG = "ComplaintRepository";
    public interface ComplaintListener {
        void onChanged(@NonNull List<Complaint> complaints);

        void onError(@NonNull DatabaseError error);
    }

    public interface SnapshotListener {
        void onChanged(@NonNull DataSnapshot snapshot);

        void onError(@NonNull DatabaseError error);
    }

    public DatabaseReference newComplaintReference() {
        return database().getReference("complaints").push();
    }

    public Task<DataSnapshot> getComplaint(String complaintId) {
        return database().getReference("complaints").child(complaintId).get();
    }

    public Task<DataSnapshot> getAllAdminComplaints() {
        return database().getReference("complaints").get();
    }

    public Task<DataSnapshot> getStudentProfile(String uid) {
        return database().getReference("users").child(uid).get();
    }

    public Task<DataSnapshot> getComplaintHistory(String complaintId) {
        return database().getReference("complaintUpdates").child(complaintId).get();
    }

    public Task<Void> submitFeedback(
            @NonNull Complaint complaint,
            int rating,
            @NonNull String comment
    ) {
        FirebaseUser user = FirebaseServices.auth().getCurrentUser();
        if (user == null || !user.getUid().equals(complaint.getStudentId())) {
            throw new IllegalStateException("The complaint student is required.");
        }
        if (!Complaint.STATUS_CLOSED.equals(complaint.getStatus())
                || rating < 1 || rating > 5
                || comment.length() > 500) {
            throw new IllegalArgumentException("Invalid feedback.");
        }
        DatabaseReference reference = database()
                .getReference("feedback").child(complaint.getComplaintId());
        Map<String, Object> feedback = new HashMap<>();
        feedback.put("complaintId", complaint.getComplaintId());
        feedback.put("studentId", user.getUid());
        feedback.put("rating", rating);
        if (!comment.trim().isEmpty()) feedback.put("comment", comment.trim());
        feedback.put("createdAt", ServerValue.TIMESTAMP);
        return reference.setValue(feedback);
    }

    public Task<Void> submitStudentComplaint(
            @NonNull Complaint complaint,
            @NonNull String initialNotes,
            @NonNull String photoBase64
    ) {
        FirebaseUser user = FirebaseServices.auth().getCurrentUser();
        if (user == null || !user.getUid().equals(complaint.getStudentId())) {
            throw new IllegalStateException("An authenticated student is required.");
        }
        DatabaseReference root = database().getReference();
        String updateId = requiredKey(root.child("complaintUpdates")
                .child(complaint.getComplaintId()).push());
        String notificationId = updateId;
        Object timestamp = ServerValue.TIMESTAMP;
        Map<String, Object> update = new HashMap<>();
        update.put("updateId", updateId);
        update.put("complaintId", complaint.getComplaintId());
        update.put("updatedBy", user.getUid());
        update.put("previousStatus", "");
        update.put("newStatus", Complaint.STATUS_SUBMITTED);
        update.put("notes", initialNotes);
        update.put("createdAt", timestamp);

        Map<String, Object> notification = notification(
                notificationId,
                "complaint_submitted",
                complaint.getComplaintId(),
                "Your problem report was submitted.",
                timestamp);
        Map<String, Object> commit = commit(updateId, notificationId, timestamp);

        Map<String, Object> updates = new HashMap<>();
        updates.put("complaints/" + complaint.getComplaintId(), complaintMap(complaint, timestamp));
        Map<String, Object> reference = new HashMap<>();
        reference.put("complaintId", complaint.getComplaintId());
        updates.put("complaintRefs/" + complaint.getComplaintReference(), reference);
        updates.put("complaintCommits/" + complaint.getComplaintId(), commit);
        updates.put("complaintUpdates/" + complaint.getComplaintId() + "/" + updateId, update);
        updates.put("studentComplaints/" + user.getUid() + "/" + complaint.getComplaintId(), true);
        updates.put("notifications/" + user.getUid() + "/" + notificationId, notification);
        Map<String, Object> image = new HashMap<>();
        image.put("ownerId", user.getUid());
        image.put("data", photoBase64);
        image.put("createdAt", timestamp);
        updates.put("images/complaints/" + complaint.getComplaintId(), image);
        return root.updateChildren(updates);
    }

    public Task<Void> applyAdminAction(
            @NonNull Complaint complaint,
            @NonNull Map<String, Object> fieldChanges,
            @NonNull String newStatus,
            @NonNull String notes,
            @NonNull String auditAction,
            @NonNull String auditSummary
    ) {
        FirebaseUser user = FirebaseServices.auth().getCurrentUser();
        if (user == null) {
            throw new IllegalStateException("An authenticated administrator is required.");
        }
        DatabaseReference root = database().getReference();
        String complaintId = complaint.getComplaintId();
        String updateId = requiredKey(root.child("complaintUpdates").child(complaintId).push());
        String notificationId = requiredKey(
                root.child("notifications").child(complaint.getStudentId()).push());
        Object timestamp = ServerValue.TIMESTAMP;

        Map<String, Object> updates = new HashMap<>();
        for (Map.Entry<String, Object> entry : fieldChanges.entrySet()) {
            updates.put("complaints/" + complaintId + "/" + entry.getKey(), entry.getValue());
        }
        updates.put("complaints/" + complaintId + "/status", newStatus);
        updates.put("complaints/" + complaintId + "/updatedAt", timestamp);
        updates.put("studentComplaints/" + complaint.getStudentId() + "/" + complaintId, true);

        String previousStaffId = complaint.getAssignedStaffId();
        Object changedStaff = fieldChanges.get("assignedStaffId");
        String nextStaffId = changedStaff instanceof String
                ? (String) changedStaff
                : previousStaffId;
        if (!Objects.equals(previousStaffId, nextStaffId)) {
            if (previousStaffId != null && !previousStaffId.isEmpty()) {
                updates.put("staffAssignments/" + previousStaffId + "/" + complaintId, null);
            }
            if (nextStaffId != null && !nextStaffId.isEmpty()) {
                updates.put("staffAssignments/" + nextStaffId + "/" + complaintId, true);
            }
        }

        Map<String, Object> history = new HashMap<>();
        history.put("updateId", updateId);
        history.put("complaintId", complaintId);
        history.put("updatedBy", user.getUid());
        history.put("previousStatus", complaint.getStatus());
        history.put("newStatus", newStatus);
        history.put("notes", notes);
        history.put("createdAt", timestamp);
        updates.put("complaintUpdates/" + complaintId + "/" + updateId, history);

        String type = notificationType(newStatus);
        Map<String, Object> notification = notification(
                notificationId,
                type,
                complaintId,
                "Your complaint has been updated: " + statusLabel(newStatus) + ".",
                timestamp);
        updates.put("notifications/" + complaint.getStudentId() + "/" + notificationId,
                notification);
        updates.put("complaintCommits/" + complaintId,
                commit(updateId, notificationId, timestamp));
        AuditLogRepository.addToUpdates(
                updates,
                auditAction,
                "complaint",
                complaintId,
                auditSummary);
        return root.updateChildren(updates);
    }

    public Task<Void> acceptStaffWork(@NonNull Complaint complaint) {
        FirebaseUser user = requireAssignedStaff(complaint);
        if (complaint.getAcceptedAt() != null) {
            throw new IllegalStateException("This work has already been accepted.");
        }
        DatabaseReference root = database().getReference();
        Object timestamp = ServerValue.TIMESTAMP;
        Map<String, Object> updates = new HashMap<>();
        updates.put("complaints/" + complaint.getComplaintId() + "/acceptedAt", timestamp);
        updates.put("complaints/" + complaint.getComplaintId() + "/updatedAt", timestamp);
        return root.updateChildren(updates);
    }

    public Task<Void> applyStaffAction(
            @NonNull Complaint complaint,
            @NonNull Map<String, Object> fieldChanges,
            @NonNull String newStatus,
            @NonNull String notes
    ) {
        FirebaseUser user = requireAssignedStaff(complaint);
        DatabaseReference root = database().getReference();
        String complaintId = complaint.getComplaintId();
        String updateId = requiredKey(root.child("complaintUpdates").child(complaintId).push());
        String notificationId = requiredKey(
                root.child("notifications").child(complaint.getStudentId()).push());
        Object timestamp = ServerValue.TIMESTAMP;

        Map<String, Object> updates = new HashMap<>();
        for (Map.Entry<String, Object> entry : fieldChanges.entrySet()) {
            updates.put("complaints/" + complaintId + "/" + entry.getKey(), entry.getValue());
        }
        updates.put("complaints/" + complaintId + "/status", newStatus);
        updates.put("complaints/" + complaintId + "/updatedAt", timestamp);
        updates.put("studentComplaints/" + complaint.getStudentId() + "/" + complaintId, true);

        Map<String, Object> history = new HashMap<>();
        history.put("updateId", updateId);
        history.put("complaintId", complaintId);
        history.put("updatedBy", user.getUid());
        history.put("previousStatus", complaint.getStatus());
        history.put("newStatus", newStatus);
        history.put("notes", notes);
        history.put("createdAt", timestamp);
        updates.put("complaintUpdates/" + complaintId + "/" + updateId, history);

        String type = Complaint.STATUS_IN_PROGRESS.equals(newStatus)
                && Complaint.STATUS_IN_PROGRESS.equals(complaint.getStatus())
                ? "progress_update"
                : notificationType(newStatus);
        String message = "Your complaint has been updated: " + statusLabel(newStatus) + ".";
        if ("progress_update".equals(type)) {
            message = "A new progress note was added to your complaint.";
        }
        Map<String, Object> notification = notification(
                notificationId,
                type,
                complaintId,
                message,
                timestamp);
        updates.put("notifications/" + complaint.getStudentId() + "/" + notificationId,
                notification);
        updates.put("complaintCommits/" + complaintId,
                commit(updateId, notificationId, timestamp));
        return root.updateChildren(updates);
    }

    public Subscription observeStudentComplaints(
            @NonNull String uid,
            @NonNull ComplaintListener listener
    ) {
        DatabaseReference index = database().getReference("studentComplaints").child(uid);
        Map<String, DatabaseReference> references = new HashMap<>();
        Map<String, ValueEventListener> listeners = new HashMap<>();
        Map<String, Complaint> values = new HashMap<>();

        ValueEventListener indexListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Set<String> currentIds = new HashSet<>();
                for (DataSnapshot child : snapshot.getChildren()) {
                    if (Boolean.TRUE.equals(child.getValue(Boolean.class))) {
                        currentIds.add(child.getKey());
                    }
                }
                for (String existingId : new HashSet<>(listeners.keySet())) {
                    if (!currentIds.contains(existingId)) {
                        RealtimeListenerRegistry.remove(
                                references.remove(existingId),
                                listeners.remove(existingId));
                        values.remove(existingId);
                    }
                }
                for (String id : currentIds) {
                    if (listeners.containsKey(id)) {
                        continue;
                    }
                    DatabaseReference reference = database()
                            .getReference("complaints").child(id);
                    ValueEventListener childListener = new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot childSnapshot) {
                            Complaint complaint = childSnapshot.getValue(Complaint.class);
                            if (complaint == null || !isOwnedStudentComplaint(
                                    id, uid, complaint)) {
                                values.remove(id);
                                String path = "complaints/" + id;
                                Log.e(TAG, "Ignoring invalid student complaint reference at "
                                        + "studentComplaints/" + uid + "/" + id
                                        + " (record path " + path + ").");
                                listener.onError(DatabaseError.fromException(
                                        new IllegalStateException(
                                                "Invalid complaint record at " + path
                                                        + " for student " + uid + ".")));
                            } else {
                                values.put(id, complaint);
                            }
                            publish(values, listener);
                        }

                        @Override
                        public void onCancelled(@NonNull DatabaseError error) {
                            listener.onError(error);
                        }
                    };
                    references.put(id, reference);
                    listeners.put(id, childListener);
                    RealtimeListenerRegistry.register(reference, childListener);
                    reference.addValueEventListener(childListener);
                }
                publish(values, listener);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                listener.onError(error);
            }
        };
        RealtimeListenerRegistry.register(index, indexListener);
        index.addValueEventListener(indexListener);
        return () -> {
            RealtimeListenerRegistry.remove(index, indexListener);
            for (Map.Entry<String, ValueEventListener> entry : listeners.entrySet()) {
                RealtimeListenerRegistry.remove(references.get(entry.getKey()), entry.getValue());
            }
            listeners.clear();
            references.clear();
            values.clear();
        };
    }

    static boolean isOwnedStudentComplaint(
            @NonNull String complaintId,
            @NonNull String studentUid,
            @NonNull Complaint complaint
    ) {
        if (!complaintId.equals(complaint.getComplaintId())
                || !studentUid.equals(complaint.getStudentId())
                || complaint.getTitle() == null || complaint.getTitle().trim().isEmpty()) {
            return false;
        }
        String status = complaint.getStatus();
        return Complaint.STATUS_SUBMITTED.equals(status)
                || Complaint.STATUS_UNDER_REVIEW.equals(status)
                || Complaint.STATUS_ASSIGNED.equals(status)
                || Complaint.STATUS_IN_PROGRESS.equals(status)
                || Complaint.STATUS_RESOLVED.equals(status)
                || Complaint.STATUS_CLOSED.equals(status)
                || Complaint.STATUS_REJECTED.equals(status);
    }

    public Subscription observeStaffAssignments(
            @NonNull String staffUid,
            @NonNull ComplaintListener listener
    ) {
        DatabaseReference index = database().getReference("staffAssignments").child(staffUid);
        Map<String, DatabaseReference> references = new HashMap<>();
        Map<String, ValueEventListener> listeners = new HashMap<>();
        Map<String, Complaint> values = new HashMap<>();

        ValueEventListener indexListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                Set<String> currentIds = new HashSet<>();
                for (DataSnapshot child : snapshot.getChildren()) {
                    if (Boolean.TRUE.equals(child.getValue(Boolean.class))) {
                        currentIds.add(child.getKey());
                    }
                }
                for (String existingId : new HashSet<>(listeners.keySet())) {
                    if (!currentIds.contains(existingId)) {
                        RealtimeListenerRegistry.remove(
                                references.remove(existingId),
                                listeners.remove(existingId));
                        values.remove(existingId);
                    }
                }
                for (String id : currentIds) {
                    if (listeners.containsKey(id)) {
                        continue;
                    }
                    DatabaseReference reference = database()
                            .getReference("complaints").child(id);
                    ValueEventListener childListener = new ValueEventListener() {
                        @Override
                        public void onDataChange(@NonNull DataSnapshot childSnapshot) {
                            Complaint complaint = childSnapshot.getValue(Complaint.class);
                            if (complaint == null
                                    || !staffUid.equals(complaint.getAssignedStaffId())) {
                                values.remove(id);
                            } else {
                                values.put(id, complaint);
                            }
                            publish(values, listener);
                        }

                        @Override
                        public void onCancelled(@NonNull DatabaseError error) {
                            listener.onError(error);
                        }
                    };
                    references.put(id, reference);
                    listeners.put(id, childListener);
                    RealtimeListenerRegistry.register(reference, childListener);
                    reference.addValueEventListener(childListener);
                }
                publish(values, listener);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                listener.onError(error);
            }
        };
        RealtimeListenerRegistry.register(index, indexListener);
        index.addValueEventListener(indexListener);
        return () -> {
            RealtimeListenerRegistry.remove(index, indexListener);
            for (Map.Entry<String, ValueEventListener> entry : listeners.entrySet()) {
                RealtimeListenerRegistry.remove(references.get(entry.getKey()), entry.getValue());
            }
            listeners.clear();
            references.clear();
            values.clear();
        };
    }

    public Subscription observeAllAdminComplaints(@NonNull ComplaintListener listener) {
        DatabaseReference reference = database().getReference("complaints");
        ValueEventListener valueListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                List<Complaint> complaints = new ArrayList<>();
                for (DataSnapshot child : snapshot.getChildren()) {
                    Complaint complaint = child.getValue(Complaint.class);
                    if (complaint != null) {
                        complaints.add(complaint);
                    }
                }
                listener.onChanged(complaints);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                listener.onError(error);
            }
        };
        RealtimeListenerRegistry.register(reference, valueListener);
        reference.addValueEventListener(valueListener);
        return () -> RealtimeListenerRegistry.remove(reference, valueListener);
    }

    public Subscription observeComplaint(
            @NonNull String complaintId,
            @NonNull SnapshotListener listener
    ) {
        DatabaseReference reference = database().getReference("complaints").child(complaintId);
        ValueEventListener valueListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                listener.onChanged(snapshot);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                listener.onError(error);
            }
        };
        RealtimeListenerRegistry.register(reference, valueListener);
        reference.addValueEventListener(valueListener);
        return () -> RealtimeListenerRegistry.remove(reference, valueListener);
    }

    public Subscription observeHistory(
            @NonNull String complaintId,
            @NonNull SnapshotListener listener
    ) {
        DatabaseReference reference = database().getReference("complaintUpdates")
                .child(complaintId);
        ValueEventListener valueListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                listener.onChanged(snapshot);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                listener.onError(error);
            }
        };
        RealtimeListenerRegistry.register(reference, valueListener);
        reference.addValueEventListener(valueListener);
        return () -> RealtimeListenerRegistry.remove(reference, valueListener);
    }

    private static void publish(
            Map<String, Complaint> values,
            ComplaintListener listener
    ) {
        List<Complaint> complaints = new ArrayList<>(values.values());
        complaints.sort((left, right) -> Long.compare(right.getCreatedAt(), left.getCreatedAt()));
        listener.onChanged(complaints);
    }

    private static Map<String, Object> complaintMap(Complaint complaint, Object timestamp) {
        Map<String, Object> value = new HashMap<>();
        value.put("complaintId", complaint.getComplaintId());
        value.put("complaintReference", complaint.getComplaintReference());
        value.put("studentId", complaint.getStudentId());
        value.put("studentName", complaint.getStudentName());
        value.put("title", complaint.getTitle());
        value.put("description", complaint.getDescription());
        value.put("categoryId", complaint.getCategoryId());
        value.put("locationId", complaint.getLocationId());
        value.put("priority", complaint.getPriority());
        value.put("status", Complaint.STATUS_SUBMITTED);
        value.put("createdAt", timestamp);
        value.put("updatedAt", timestamp);
        return value;
    }

    private static Map<String, Object> notification(
            String notificationId,
            String type,
            String complaintId,
            String message,
            Object timestamp
    ) {
        Map<String, Object> value = new HashMap<>();
        value.put("notificationId", notificationId);
        value.put("title", "Complaint update");
        value.put("message", message);
        value.put("type", type);
        value.put("relatedRecordId", complaintId);
        value.put("isRead", false);
        value.put("createdAt", timestamp);
        return value;
    }

    private static Map<String, Object> commit(
            String updateId,
            String notificationId,
            Object timestamp
    ) {
        Map<String, Object> value = new HashMap<>();
        value.put("updateId", updateId);
        value.put("notificationId", notificationId);
        value.put("updatedAt", timestamp);
        return value;
    }

    private static String notificationType(String status) {
        switch (status) {
            case Complaint.STATUS_SUBMITTED:
                return "complaint_submitted";
            case Complaint.STATUS_UNDER_REVIEW:
                return "complaint_under_review";
            case Complaint.STATUS_ASSIGNED:
                return "complaint_assigned";
            case Complaint.STATUS_IN_PROGRESS:
                return "work_started";
            case Complaint.STATUS_RESOLVED:
                return "complaint_resolved";
            case Complaint.STATUS_CLOSED:
                return "complaint_closed";
            case Complaint.STATUS_REJECTED:
                return "complaint_rejected";
            default:
                throw new IllegalArgumentException("Unsupported complaint status.");
        }
    }

    private static String statusLabel(String status) {
        return status.replace('_', ' ');
    }

    private static String requiredKey(DatabaseReference reference) {
        String key = reference.getKey();
        if (key == null || key.isEmpty()) {
            throw new IllegalStateException("Could not allocate a database record key.");
        }
        return key;
    }

    private FirebaseUser requireAssignedStaff(Complaint complaint) {
        FirebaseUser user = FirebaseServices.auth().getCurrentUser();
        if (user == null || !user.getUid().equals(complaint.getAssignedStaffId())) {
            throw new IllegalStateException("The assigned maintenance staff account is required.");
        }
        return user;
    }

    private static FirebaseDatabase database() {
        return FirebaseServices.database();
    }

    public interface Subscription extends Closeable {
        @Override
        void close();
    }
}
