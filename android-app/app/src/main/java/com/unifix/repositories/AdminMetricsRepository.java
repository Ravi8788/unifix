package com.unifix.repositories;

import androidx.annotation.NonNull;

import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ValueEventListener;
import com.unifix.models.User;
import com.unifix.services.FirebaseServices;
import com.unifix.services.RealtimeListenerRegistry;

import java.util.HashMap;
import java.util.Map;

public final class AdminMetricsRepository {
    private static final String[] PATHS = {
            "users", "lostItems", "foundItems", "feedback"
    };

    public interface Listener {
        void onChanged(@NonNull Metrics metrics);

        void onError(@NonNull DatabaseError error, @NonNull String path);
    }

    public interface Subscription {
        void close();
    }

    public static final class Metrics {
        public final int activeStudents;
        public final int activeStaff;
        public final int lostReports;
        public final int foundReports;
        public final int pendingHandovers;
        public final int pendingClaims;
        public final int returnedItems;
        public final int feedbackCount;
        public final double averageRating;

        private Metrics(
                int activeStudents,
                int activeStaff,
                int lostReports,
                int foundReports,
                int pendingHandovers,
                int pendingClaims,
                int returnedItems,
                int feedbackCount,
                double averageRating
        ) {
            this.activeStudents = activeStudents;
            this.activeStaff = activeStaff;
            this.lostReports = lostReports;
            this.foundReports = foundReports;
            this.pendingHandovers = pendingHandovers;
            this.pendingClaims = pendingClaims;
            this.returnedItems = returnedItems;
            this.feedbackCount = feedbackCount;
            this.averageRating = averageRating;
        }
    }

    public Subscription observe(@NonNull Listener callback) {
        Map<String, DataSnapshot> snapshots = new HashMap<>();
        Map<String, DatabaseReference> references = new HashMap<>();
        Map<String, ValueEventListener> listeners = new HashMap<>();
        Map<String, DataSnapshot> claimSnapshots = new HashMap<>();
        Map<String, DatabaseReference> claimReferences = new HashMap<>();
        Map<String, ValueEventListener> claimListeners = new HashMap<>();
        int[] claimGeneration = {0};
        Runnable recompute = () -> {
            DataSnapshot foundItems = snapshots.get("foundItems");
            if (snapshots.size() != PATHS.length || foundItems == null
                    || claimSnapshots.size() != foundItems.getChildrenCount()) return;
            try {
                callback.onChanged(calculate(snapshots, claimSnapshots));
            } catch (RuntimeException error) {
                callback.onError(DatabaseError.fromException(error), "admin metrics");
            }
        };
        for (String path : PATHS) {
            DatabaseReference reference = FirebaseServices.database().getReference(path);
            ValueEventListener listener = new ValueEventListener() {
                @Override
                public void onDataChange(@NonNull DataSnapshot snapshot) {
                    snapshots.put(path, snapshot);
                    if ("foundItems".equals(path)) {
                        removeClaimListeners(claimReferences, claimListeners);
                        claimSnapshots.clear();
                        int generation = ++claimGeneration[0];
                        for (DataSnapshot item : snapshot.getChildren()) {
                            String foundItemId = item.getKey();
                            if (foundItemId == null) continue;
                            DatabaseReference claimReference = FirebaseServices.database()
                                    .getReference("claims").child(foundItemId);
                            ValueEventListener claimListener = new ValueEventListener() {
                                @Override
                                public void onDataChange(@NonNull DataSnapshot claims) {
                                    if (generation != claimGeneration[0]) return;
                                    claimSnapshots.put(foundItemId, claims);
                                    recompute.run();
                                }

                                @Override
                                public void onCancelled(@NonNull DatabaseError error) {
                                    if (generation == claimGeneration[0]) {
                                        callback.onError(error, "claims/" + foundItemId);
                                    }
                                }
                            };
                            claimReferences.put(foundItemId, claimReference);
                            claimListeners.put(foundItemId, claimListener);
                            RealtimeListenerRegistry.register(claimReference, claimListener);
                            claimReference.addValueEventListener(claimListener);
                        }
                    }
                    recompute.run();
                }

                @Override
                public void onCancelled(@NonNull DatabaseError error) {
                    callback.onError(error, path);
                }
            };
            references.put(path, reference);
            listeners.put(path, listener);
            RealtimeListenerRegistry.register(reference, listener);
            reference.addValueEventListener(listener);
        }
        return () -> {
            for (String path : PATHS) {
                DatabaseReference reference = references.get(path);
                ValueEventListener listener = listeners.get(path);
                if (reference != null && listener != null) {
                    RealtimeListenerRegistry.remove(reference, listener);
                }
            }
            claimGeneration[0]++;
            removeClaimListeners(claimReferences, claimListeners);
        };
    }

    private static void removeClaimListeners(
            @NonNull Map<String, DatabaseReference> references,
            @NonNull Map<String, ValueEventListener> listeners
    ) {
        for (String foundItemId : references.keySet()) {
            DatabaseReference reference = references.get(foundItemId);
            ValueEventListener listener = listeners.get(foundItemId);
            if (reference != null && listener != null) {
                RealtimeListenerRegistry.remove(reference, listener);
            }
        }
        references.clear();
        listeners.clear();
    }

    @NonNull
    private static Metrics calculate(
            @NonNull Map<String, DataSnapshot> snapshots,
            @NonNull Map<String, DataSnapshot> claimSnapshots
    ) {
        int activeStudents = 0;
        int activeStaff = 0;
        for (DataSnapshot user : snapshots.get("users").getChildren()) {
            String role = user.child("role").getValue(String.class);
            Boolean active = user.child("isActive").getValue(Boolean.class);
            if (User.ROLE_STUDENT.equals(role) && Boolean.TRUE.equals(active)) activeStudents++;
            if (User.ROLE_STAFF.equals(role) && Boolean.TRUE.equals(active)) activeStaff++;
        }
        DataSnapshot lost = snapshots.get("lostItems");
        DataSnapshot found = snapshots.get("foundItems");
        int pendingHandovers = 0;
        int returnedItems = 0;
        for (DataSnapshot item : found.getChildren()) {
            String status = item.child("status").getValue(String.class);
            String custodyStatus = item.child("custodyStatus").getValue(String.class);
            if ("returned".equals(status)) returnedItems++;
            else if (!"received".equals(custodyStatus)) pendingHandovers++;
        }
        int pendingClaims = 0;
        for (DataSnapshot itemClaims : claimSnapshots.values()) {
            for (DataSnapshot claim : itemClaims.getChildren()) {
                String status = claim.child("status").getValue(String.class);
                if ("pending".equals(status) || "more_evidence".equals(status)) {
                    pendingClaims++;
                }
            }
        }
        int feedbackCount = 0;
        double ratingTotal = 0;
        for (DataSnapshot feedback : snapshots.get("feedback").getChildren()) {
            Long rating = feedback.child("rating").getValue(Long.class);
            if (rating == null || rating < 1 || rating > 5) {
                throw new IllegalStateException(
                        "Invalid rating at feedback/" + feedback.getKey() + "/rating.");
            }
            feedbackCount++;
            ratingTotal += rating;
        }
        return new Metrics(
                activeStudents,
                activeStaff,
                (int) lost.getChildrenCount(),
                (int) found.getChildrenCount(),
                pendingHandovers,
                pendingClaims,
                returnedItems,
                feedbackCount,
                feedbackCount == 0 ? 0 : ratingTotal / feedbackCount);
    }

}
