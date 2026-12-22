package com.unifix.repositories;

import androidx.annotation.NonNull;

import com.google.android.gms.tasks.Task;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.Query;
import com.google.firebase.database.ServerValue;
import com.unifix.models.User;
import com.unifix.services.FirebaseServices;

import java.util.HashMap;
import java.util.Map;

public final class StudentRepository {
    private static final int HISTORY_LIMIT = 100;

    public Query observeStudents() {
        return FirebaseServices.database().getReference("users")
                .orderByChild("role").equalTo(User.ROLE_STUDENT);
    }

    public Query getComplaintHistory(@NonNull String uid) {
        return FirebaseServices.database().getReference("complaints")
                .orderByChild("studentId").equalTo(uid).limitToLast(HISTORY_LIMIT);
    }

    public Query getLostHistory(@NonNull String uid) {
        return FirebaseServices.database().getReference("lostItems")
                .orderByChild("reporterId").equalTo(uid).limitToLast(HISTORY_LIMIT);
    }

    public Query getFoundHistory(@NonNull String uid) {
        return FirebaseServices.database().getReference("foundItems")
                .orderByChild("reporterId").equalTo(uid).limitToLast(HISTORY_LIMIT);
    }

    public Task<Void> setActive(@NonNull User student, boolean isActive) {
        DatabaseReference root = FirebaseServices.database().getReference();
        return FirebaseServices.ensureActiveAdminProfile()
                .continueWithTask(task -> {
                    if (!task.isSuccessful()) throw task.getException();
                    Map<String, Object> updates = new HashMap<>();
                    updates.put("users/" + student.getUid() + "/isActive", isActive);
                    updates.put("users/" + student.getUid() + "/updatedAt",
                            ServerValue.TIMESTAMP);
                    AuditLogRepository.addToUpdates(
                            updates,
                            isActive ? "student_activated" : "student_deactivated",
                            "user",
                            student.getUid(),
                            isActive ? "Student activated" : "Student deactivated");
                    return root.updateChildren(updates);
                });
    }

    public static User readStudent(@NonNull DataSnapshot snapshot) {
        User student = snapshot.getValue(User.class);
        if (student == null || !User.ROLE_STUDENT.equals(student.getRole())
                || !snapshot.getKey().equals(student.getUid())) {
            throw new IllegalStateException(
                    "Invalid student profile at users/" + snapshot.getKey() + ".");
        }
        return student;
    }
}
