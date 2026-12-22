package com.unifix.repositories;

import android.content.Context;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.TaskCompletionSource;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.ServerValue;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.Query;
import com.unifix.models.User;
import com.unifix.services.FirebaseServices;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class StaffRepository {
    public Task<CreateResult> createStaff(
            Context context,
            String name,
            String email,
            String phone,
            String department,
            String specialization,
            String temporaryPassword
    ) {
        TaskCompletionSource<CreateResult> completion = new TaskCompletionSource<>();
        FirebaseApp primaryApp = FirebaseApp.getInstance();
        FirebaseApp secondaryApp;
        try {
            secondaryApp = FirebaseApp.initializeApp(
                    context.getApplicationContext(),
                    primaryApp.getOptions(),
                    "unifix-staff-" + UUID.randomUUID());
        } catch (IllegalStateException exception) {
            completion.setException(exception);
            return completion.getTask();
        }

        FirebaseAuth secondaryAuth = FirebaseAuth.getInstance(secondaryApp);
        secondaryAuth.createUserWithEmailAndPassword(email.trim(), temporaryPassword)
                .addOnCompleteListener(createTask -> {
                    if (!createTask.isSuccessful()) {
                        finishWithError(
                                secondaryApp,
                                secondaryAuth,
                                completion,
                                exceptionOrFallback(createTask.getException()));
                        return;
                    }

                    FirebaseUser staffUser = createTask.getResult() == null
                            ? null
                            : createTask.getResult().getUser();
                    if (staffUser == null) {
                        finishWithError(
                                secondaryApp,
                                secondaryAuth,
                                completion,
                                new IllegalStateException("Firebase did not return the new staff account."));
                        return;
                    }

                    Task<Boolean> connectionCheck;
                    try {
                        connectionCheck = FirebaseServices.awaitDatabaseConnection();
                    } catch (IllegalStateException exception) {
                        deleteNewAuthUser(
                                secondaryApp,
                                secondaryAuth,
                                completion,
                                exception);
                        return;
                    }
                    connectionCheck.addOnCompleteListener(connectionTask -> {
                        if (!connectionTask.isSuccessful()
                                || !Boolean.TRUE.equals(connectionTask.getResult())) {
                            Exception connectionError = connectionTask.isSuccessful()
                                    ? new OfflineException()
                                    : exceptionOrFallback(connectionTask.getException());
                            deleteNewAuthUser(
                                    secondaryApp,
                                    secondaryAuth,
                                    completion,
                                    connectionError);
                            return;
                        }
                        writeStaffProfile(
                                secondaryApp,
                                secondaryAuth,
                                completion,
                                staffUser,
                                name,
                                email,
                                phone,
                                department,
                                specialization);
                    });
                });
        return completion.getTask();
    }

    public Task<DataSnapshot> getStaff() {
        Query query = FirebaseServices.database()
                .getReference("users")
                .orderByChild("role")
                .equalTo("staff");
        return query.get();
    }

    public Task<Void> deactivateStaff(String uid) {
        return setStaffActive(uid, false);
    }

    public Task<Void> setStaffActive(String uid, boolean active) {
        return FirebaseServices.ensureActiveAdminProfile()
                .continueWithTask(task -> {
                    if (!task.isSuccessful()) throw task.getException();
                    return setStaffActiveMutation(uid, active);
                });
    }

    private Task<Void> setStaffActiveMutation(String uid, boolean active) {
        DatabaseReference root = FirebaseServices.database().getReference();
        Map<String, Object> updates = new HashMap<>();
        updates.put("users/" + uid + "/isActive", active);
        updates.put("users/" + uid + "/updatedAt", ServerValue.TIMESTAMP);
        AuditLogRepository.addToUpdates(
                updates,
                active ? "staff_activated" : "staff_deactivated",
                "user",
                uid,
                "Staff access " + (active ? "activated." : "deactivated."));
        return root.updateChildren(updates);
    }

    public Task<Void> updateStaffProfile(
            String uid,
            String name,
            String phone,
            String department,
            String specialization
    ) {
        return FirebaseServices.ensureActiveAdminProfile()
                .continueWithTask(task -> {
                    if (!task.isSuccessful()) throw task.getException();
                    return updateStaffProfileMutation(
                            uid, name, phone, department, specialization);
                });
    }

    private Task<Void> updateStaffProfileMutation(
            String uid,
            String name,
            String phone,
            String department,
            String specialization
    ) {
        DatabaseReference root = FirebaseServices.database().getReference();
        Map<String, Object> updates = new HashMap<>();
        updates.put("users/" + uid + "/name", name.trim());
        updates.put("users/" + uid + "/phone", phone.trim());
        updates.put("users/" + uid + "/department", department.trim());
        updates.put("users/" + uid + "/specialization", specialization.trim());
        updates.put("users/" + uid + "/updatedAt", ServerValue.TIMESTAMP);
        AuditLogRepository.addToUpdates(
                updates,
                "staff_profile_updated",
                "user",
                uid,
                "Staff profile updated.");
        return root.updateChildren(updates);
    }

    private void writeStaffProfile(
            FirebaseApp secondaryApp,
            FirebaseAuth secondaryAuth,
            TaskCompletionSource<CreateResult> completion,
            FirebaseUser staffUser,
            String name,
            String email,
            String phone,
            String department,
            String specialization
    ) {
        Map<String, Object> profile = new HashMap<>();
        profile.put("uid", staffUser.getUid());
        profile.put("name", name.trim());
        profile.put("email", staffUser.getEmail() == null ? email.trim() : staffUser.getEmail());
        profile.put("phone", phone.trim());
        profile.put("role", User.ROLE_STAFF);
        profile.put("department", department.trim());
        profile.put("rollNumber", "");
        profile.put("academicYear", "");
        profile.put("specialization", specialization.trim());
        profile.put("isActive", true);
        profile.put("createdAt", ServerValue.TIMESTAMP);
        profile.put("updatedAt", ServerValue.TIMESTAMP);

        DatabaseReference root;
        Map<String, Object> updates = new HashMap<>();
        try {
            root = FirebaseServices.database().getReference();
            updates.put("users/" + staffUser.getUid(), profile);
            AuditLogRepository.addToUpdates(
                    updates,
                    "staff_created",
                    "user",
                    staffUser.getUid(),
                    "Staff profile created.");
        } catch (IllegalStateException exception) {
            deleteNewAuthUser(secondaryApp, secondaryAuth, completion, exception);
            return;
        }
        root.updateChildren(updates)
                .addOnCompleteListener(profileTask -> {
                    if (!profileTask.isSuccessful()) {
                        deleteNewAuthUser(
                                secondaryApp,
                                secondaryAuth,
                                completion,
                                exceptionOrFallback(profileTask.getException()));
                        return;
                    }
                    secondaryAuth.sendPasswordResetEmail(profile.get("email").toString())
                            .addOnCompleteListener(resetTask -> {
                                closeSecondaryApp(secondaryApp, secondaryAuth);
                                completion.setResult(new CreateResult(resetTask.isSuccessful()));
                            });
                });
    }

    private void deleteNewAuthUser(
            FirebaseApp secondaryApp,
            FirebaseAuth secondaryAuth,
            TaskCompletionSource<CreateResult> completion,
            Exception profileError
    ) {
        FirebaseUser staffUser = secondaryAuth.getCurrentUser();
        if (staffUser == null) {
            finishWithError(secondaryApp, secondaryAuth, completion, profileError);
            return;
        }
        staffUser.delete().addOnCompleteListener(deleteTask -> {
            Exception failure = profileError;
            if (!deleteTask.isSuccessful()) {
                failure = new ProvisioningException(
                        profileError,
                        exceptionOrFallback(deleteTask.getException()));
            }
            finishWithError(secondaryApp, secondaryAuth, completion, failure);
        });
    }

    private void finishWithError(
            FirebaseApp secondaryApp,
            FirebaseAuth secondaryAuth,
            TaskCompletionSource<CreateResult> completion,
            Exception exception
    ) {
        closeSecondaryApp(secondaryApp, secondaryAuth);
        completion.setException(exception);
    }

    private void closeSecondaryApp(FirebaseApp secondaryApp, FirebaseAuth secondaryAuth) {
        secondaryAuth.signOut();
        secondaryApp.delete();
    }

    private Exception exceptionOrFallback(Exception exception) {
        return exception == null
                ? new IllegalStateException("The staff account could not be created.")
                : exception;
    }

    public static final class CreateResult {
        private final boolean resetEmailSent;

        private CreateResult(boolean resetEmailSent) {
            this.resetEmailSent = resetEmailSent;
        }

        public boolean isResetEmailSent() {
            return resetEmailSent;
        }
    }

    public static final class ProvisioningException extends Exception {
        private final Exception profileError;

        public ProvisioningException(Exception profileError, Exception cleanupError) {
            super("The staff profile failed to save and its temporary Auth account could not be removed.",
                    cleanupError);
            this.profileError = profileError;
        }

        public Exception getProfileError() {
            return profileError;
        }
    }

    public static final class OfflineException extends Exception {
        public OfflineException() {
            super("The database is offline.");
        }
    }
}
