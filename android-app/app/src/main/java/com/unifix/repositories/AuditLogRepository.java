package com.unifix.repositories;

import androidx.annotation.NonNull;

import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.FirebaseDatabase;
import com.google.firebase.database.ServerValue;
import com.unifix.services.FirebaseServices;

import java.util.HashMap;
import java.util.Map;

public final class AuditLogRepository {
    private AuditLogRepository() {
    }

    public static void addToUpdates(
            @NonNull Map<String, Object> updates,
            @NonNull String action,
            @NonNull String entityType,
            @NonNull String entityId,
            @NonNull String summary
    ) {
        FirebaseUser user = FirebaseServices.auth().getCurrentUser();
        if (user == null) {
            throw new IllegalStateException("An authenticated administrator is required.");
        }
        DatabaseReference reference = database().getReference("auditLogs").push();
        String logId = reference.getKey();
        if (logId == null || logId.isEmpty()) {
            throw new IllegalStateException("Could not allocate an audit record key.");
        }
        Map<String, Object> log = new HashMap<>();
        log.put("logId", logId);
        log.put("actorId", user.getUid());
        log.put("actorRole", "admin");
        log.put("action", action);
        log.put("entityType", entityType);
        log.put("entityId", entityId);
        log.put("summary", summary);
        log.put("createdAt", ServerValue.TIMESTAMP);
        updates.put("auditLogs/" + logId, log);
    }

    private static FirebaseDatabase database() {
        return FirebaseServices.database();
    }
}
