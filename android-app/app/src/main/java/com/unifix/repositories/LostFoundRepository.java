package com.unifix.repositories;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.ServerValue;
import com.google.firebase.database.ValueEventListener;
import com.google.firebase.database.Query;
import com.unifix.models.LostFoundItem;
import com.unifix.services.FirebaseServices;
import com.unifix.services.RealtimeListenerRegistry;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Comparator;
import java.util.ArrayList;
import java.util.List;

public final class LostFoundRepository {
    private static final int DASHBOARD_SAMPLE_LIMIT = 101;
    public static final int BROWSE_PAGE_SIZE = 50;

    public interface SnapshotListener {
        void onChanged(@NonNull DataSnapshot snapshot);

        void onError(@NonNull com.google.firebase.database.DatabaseError error);
    }

    public Task<DataSnapshot> getActiveLocations() {
        return FirebaseServices.database().getReference("locations")
                .orderByChild("isActive").equalTo(true).get();
    }

    public Task<DataSnapshot> getLocations() {
        return FirebaseServices.database().getReference("locations").get();
    }

    public Task<DataSnapshot> getItemCategories() {
        return FirebaseServices.database().getReference("itemCategories").get();
    }

    public Task<DataSnapshot> getLostFoundSettings() {
        return FirebaseServices.database().getReference("settings/lostFound").get();
    }

    @Nullable
    public static LostFoundItem mapItem(@NonNull DataSnapshot child, boolean found) {
        LostFoundItem item = new LostFoundItem();
        String itemId = child.child("itemId").getValue(String.class);
        item.setItemId(itemId == null ? child.getKey() : itemId);
        item.setIsFound(found);
        item.setReporterId(child.child("reporterId").getValue(String.class));
        item.setName(child.child("name").getValue(String.class));
        item.setNameNormalized(child.child("nameNormalized").getValue(String.class));
        item.setItemCategory(child.child("itemCategory").getValue(String.class));
        item.setDescription(child.child("description").getValue(String.class));
        item.setLocationId(child.child("locationId").getValue(String.class));
        item.setReference(child.child("reference").getValue(String.class));
        item.setCustodyStatus(child.child("custodyStatus").getValue(String.class));
        item.setStatus(child.child("status").getValue(String.class));
        Long createdAt = child.child("createdAt").getValue(Long.class);
        item.setCreatedAt(createdAt == null ? 0 : createdAt);
        if (found) {
            item.setFoundAt(child.child("foundAt").getValue(Long.class));
        } else {
            item.setLostAt(child.child("lostAt").getValue(Long.class));
        }
        return item.getItemId() == null ? null : item;
    }

    public Task<DataSnapshot> getBrowseLost() {
        return FirebaseServices.database().getReference("lostItems")
                .orderByChild("createdAt").limitToLast(50).get();
    }

    public Task<DataSnapshot> getBrowseFound() {
        return FirebaseServices.database().getReference("foundItems")
                .orderByChild("createdAt").limitToLast(50).get();
    }

    public Query getBrowsePage(
            boolean found,
            @Nullable Long beforeCreatedAt,
            @Nullable String beforeItemId
    ) {
        Query query = FirebaseServices.database()
                .getReference(found ? "foundItems" : "lostItems")
                .orderByChild("createdAt");
        if (beforeCreatedAt != null && beforeItemId != null) {
            return query.endBefore(beforeCreatedAt, beforeItemId).limitToLast(BROWSE_PAGE_SIZE);
        }
        return query.limitToLast(BROWSE_PAGE_SIZE);
    }

    public Task<DataSnapshot> getDashboardOpenLost() {
        return FirebaseServices.database().getReference("lostItems")
                .orderByChild("status").equalTo("open")
                .limitToFirst(DASHBOARD_SAMPLE_LIMIT).get();
    }

    public Task<DataSnapshot> getDashboardOpenFound() {
        return FirebaseServices.database().getReference("foundItems")
                .orderByChild("status").equalTo("open")
                .limitToFirst(DASHBOARD_SAMPLE_LIMIT).get();
    }

    public Task<DataSnapshot> getDashboardMyLost(String uid) {
        return FirebaseServices.database().getReference("lostItems")
                .orderByChild("reporterId").equalTo(uid)
                .limitToFirst(DASHBOARD_SAMPLE_LIMIT).get();
    }

    public Task<DataSnapshot> getDashboardMyFound(String uid) {
        return FirebaseServices.database().getReference("foundItems")
                .orderByChild("reporterId").equalTo(uid)
                .limitToFirst(DASHBOARD_SAMPLE_LIMIT).get();
    }

    public Task<DataSnapshot> getMyLost(String uid) {
        return observeMyLost(uid).get();
    }

    public Task<DataSnapshot> getMyFound(String uid) {
        return observeMyFound(uid).get();
    }

    public Query observeMyLost(String uid) {
        return FirebaseServices.database().getReference("lostItems")
                .orderByChild("reporterId").equalTo(uid).limitToLast(50);
    }

    public Query observeMyFound(String uid) {
        return FirebaseServices.database().getReference("foundItems")
                .orderByChild("reporterId").equalTo(uid).limitToLast(50);
    }

    public Task<DataSnapshot> getMyMatches(String uid) {
        return FirebaseServices.database().getReference("userMatches").child(uid)
                .limitToLast(50).get();
    }

    public Task<DataSnapshot> getMyClaims(String uid) {
        return FirebaseServices.database().getReference("myClaims").child(uid)
                .limitToLast(50).get();
    }

    public Task<DataSnapshot> getMyVerificationRequests(String uid) {
        return FirebaseServices.database().getReference("verificationRequests")
                .child(uid).orderByChild("createdAt").limitToLast(100).get();
    }

    public Task<DataSnapshot> getVerificationRequest(String uid, String requestId) {
        return FirebaseServices.database().getReference("verificationRequests")
                .child(uid).child(requestId).get();
    }

    public Task<DataSnapshot> getMatch(String matchId) {
        return FirebaseServices.database().getReference("itemMatches").child(matchId).get();
    }

    public Task<Void> dismissMatchForStudent(
            @NonNull String uid,
            @NonNull String matchId
    ) {
        return FirebaseServices.database().getReference("userMatches")
                .child(uid).child(matchId).setValue(false);
    }

    public Task<Boolean> submitClaimOnce(
            @NonNull String foundItemId,
            @NonNull String claimantUid,
            @NonNull String evidence,
            @Nullable String matchId,
            @Nullable String lostItemId
    ) {
        DatabaseReference root = FirebaseServices.database().getReference();
        DatabaseReference claim = root.child("claims")
                .child(foundItemId).child(claimantUid);
        DatabaseReference myClaim = root.child("myClaims")
                .child(claimantUid).child(foundItemId);
        Map<String, Object> value = new HashMap<>();
        value.put("evidence", evidence.trim());
        if (matchId != null && !matchId.trim().isEmpty()) value.put("matchId", matchId);
        if (lostItemId != null && !lostItemId.trim().isEmpty()) {
            value.put("lostItemId", lostItemId);
        }
        value.put("status", "pending");
        value.put("createdAt", ServerValue.TIMESTAMP);
        Map<String, Object> updates = new HashMap<>();
        updates.put("claims/" + foundItemId + "/" + claimantUid, value);
        updates.put("myClaims/" + claimantUid + "/" + foundItemId, true);
        String notificationId = "claim_submitted_" + foundItemId;
        updates.put("notifications/" + claimantUid + "/" + notificationId,
                notification(notificationId, "claim_submitted", foundItemId,
                        "Your ownership verification request was submitted."));
        DatabaseReference notification = root.child("notifications")
                .child(claimantUid).child(notificationId);
        return root.updateChildren(updates).continueWithTask(write -> {
            if (write.isSuccessful()) return Tasks.forResult(true);
            Exception writeError = write.getException() == null
                    ? new IllegalStateException("The claim write was not confirmed.")
                    : write.getException();
            Task<DataSnapshot> claimTask = claim.get();
            Task<DataSnapshot> indexTask = myClaim.get();
            Task<DataSnapshot> notificationTask = notification.get();
            return Tasks.whenAll(claimTask, indexTask, notificationTask)
                    .continueWithTask(verification -> {
                if (!verification.isSuccessful()) return Tasks.forException(writeError);
                DataSnapshot persistedClaim = claimTask.getResult();
                DataSnapshot persistedIndex = indexTask.getResult();
                boolean sameClaim = persistedClaim.exists()
                        && evidence.trim().equals(
                                persistedClaim.child("evidence").getValue(String.class))
                        && "pending".equals(
                                persistedClaim.child("status").getValue(String.class))
                        && (matchId == null || matchId.trim().isEmpty()
                                || matchId.equals(
                                        persistedClaim.child("matchId").getValue(String.class)))
                        && (lostItemId == null || lostItemId.trim().isEmpty()
                                || lostItemId.equals(
                                        persistedClaim.child("lostItemId").getValue(String.class)))
                        && persistedClaim.child("createdAt").getValue(Long.class) != null
                        && Boolean.TRUE.equals(persistedIndex.getValue(Boolean.class))
                        && notificationId.equals(notificationTask.getResult()
                                .child("notificationId").getValue(String.class))
                        && "claim_submitted".equals(notificationTask.getResult()
                                .child("type").getValue(String.class));
                return sameClaim
                        ? Tasks.forResult(true)
                        : Tasks.forException(writeError);
            });
        });
    }

    public Task<DataSnapshot> getItem(String kind, String itemId) {
        return FirebaseServices.database().getReference(kind).child(itemId).get();
    }

    public Task<DataSnapshot> getImage(String kind, String itemId) {
        return FirebaseServices.database().getReference("images")
                .child(kind).child(itemId).get();
    }

    public Task<DataSnapshot> getImageThumbnail(String kind, String itemId) {
        return FirebaseServices.database().getReference("imageThumbs")
                .child(kind).child(itemId).get();
    }

    @NonNull
    public String prepareItemId(boolean found) {
        String kind = found ? "foundItems" : "lostItems";
        String itemId = FirebaseServices.database().getReference(kind).push().getKey();
        if (itemId == null) {
            throw new IllegalStateException("Could not allocate a Lost & Found report key.");
        }
        return itemId;
    }

    public Task<Void> reportWithId(
            @NonNull String itemId,
            @NonNull String reference,
            boolean found,
            @NonNull String name,
            @NonNull String category,
            @NonNull String description,
            @NonNull String locationId,
            long eventTime,
            @Nullable String photoBase64,
            @Nullable String thumbnailBase64
    ) {
        FirebaseUser user = FirebaseServices.auth().getCurrentUser();
        if (user == null) throw new IllegalStateException("An authenticated student is required.");
        if (itemId.trim().isEmpty()) throw new IllegalArgumentException("A report key is required.");
        if (!reference.matches("^LF-[0-9]{4}-[A-Z]{6}$")) {
            throw new IllegalArgumentException("A valid Lost & Found reference is required.");
        }
        if (eventTime <= 0 || eventTime > System.currentTimeMillis()) {
            throw new IllegalArgumentException("Report date and time must not be in the future.");
        }
        if (found && (photoBase64 == null || thumbnailBase64 == null)) {
            throw new IllegalArgumentException("A photo is required for Found reports.");
        }

        String kind = found ? "foundItems" : "lostItems";
        String eventTimeField = found ? "foundAt" : "lostAt";
        String normalizedName = normalize(name);
        Map<String, Object> item = new HashMap<>();
        item.put("itemId", itemId);
        item.put("reference", reference);
        item.put("reporterId", user.getUid());
        item.put("name", name.trim());
        item.put("nameNormalized", normalizedName);
        item.put("itemCategory", category);
        item.put("description", description.trim());
        item.put("locationId", locationId);
        item.put(eventTimeField, eventTime);
        item.put("status", "open");
        if (found) item.put("custodyStatus", "pending_handover");
        item.put("createdAt", ServerValue.TIMESTAMP);

        DatabaseReference root = FirebaseServices.database().getReference();
        Task<Void> writeTask = writeReport(
                root, kind, itemId, item, user.getUid(), photoBase64, thumbnailBase64);
        return writeTask.continueWithTask(result -> {
            if (result.isSuccessful()) return Tasks.forResult(null);
            Exception writeError = result.getException() == null
                    ? new IllegalStateException("The report write was not confirmed.")
                    : result.getException();
            return FirebaseServices.awaitDatabaseConnection().continueWithTask(connection -> {
                if (!connection.isSuccessful() || !Boolean.TRUE.equals(connection.getResult())) {
                    return Tasks.forException(writeError);
                }
                return verifyPersistedReport(
                        root, kind, itemId, eventTimeField, item, user.getUid(),
                        photoBase64, thumbnailBase64
                ).continueWithTask(verification -> {
                    if (verification.isSuccessful() && Boolean.TRUE.equals(verification.getResult())) {
                        return Tasks.forResult(null);
                    }
                    return Tasks.forException(writeError);
                });
            });
        });
    }

    private Task<Boolean> verifyPersistedReport(
            DatabaseReference root,
            String kind,
            String itemId,
            String eventTimeField,
            Map<String, Object> expected,
            String ownerId,
            @Nullable String photoBase64,
            @Nullable String thumbnailBase64
    ) {
        Task<DataSnapshot> itemTask = root.child(kind).child(itemId).get();
        if (photoBase64 == null) {
            return itemTask.continueWith(task -> task.isSuccessful()
                    && matchesReport(task.getResult(), expected, eventTimeField));
        }

        Task<DataSnapshot> imageTask =
                root.child("images").child(kind).child(itemId).get();
        Task<DataSnapshot> thumbnailTask =
                root.child("imageThumbs").child(kind).child(itemId).get();
        return Tasks.whenAll(itemTask, imageTask, thumbnailTask).continueWith(task -> {
            if (!task.isSuccessful()
                    || !matchesReport(itemTask.getResult(), expected, eventTimeField)) {
                return false;
            }
            return matchesImage(imageTask.getResult(), ownerId, photoBase64)
                    && matchesImage(thumbnailTask.getResult(), ownerId, thumbnailBase64);
        });
    }

    private static boolean matchesReport(
            @Nullable DataSnapshot snapshot,
            Map<String, Object> expected,
            String eventTimeField
    ) {
        if (snapshot == null || !snapshot.exists()) return false;
        Long createdAt = snapshot.child("createdAt").getValue(Long.class);
        Long eventTime = snapshot.child(eventTimeField).getValue(Long.class);
        return createdAt != null
                && eventTime != null
                && "open".equals(snapshot.child("status").getValue(String.class))
                && expected.get("itemId").equals(snapshot.child("itemId").getValue(String.class))
                && expected.get("reporterId").equals(snapshot.child("reporterId").getValue(String.class))
                && expected.get("name").equals(snapshot.child("name").getValue(String.class))
                && expected.get("nameNormalized").equals(
                        snapshot.child("nameNormalized").getValue(String.class))
                && expected.get("itemCategory").equals(
                        snapshot.child("itemCategory").getValue(String.class))
                && expected.get("description").equals(
                        snapshot.child("description").getValue(String.class))
                && expected.get("locationId").equals(
                        snapshot.child("locationId").getValue(String.class))
                && expected.get("reference").equals(
                        snapshot.child("reference").getValue(String.class))
                && (!expected.containsKey("custodyStatus")
                        || expected.get("custodyStatus").equals(
                                snapshot.child("custodyStatus").getValue(String.class)))
                && expected.get(eventTimeField).equals(eventTime);
    }

    private static boolean matchesImage(
            @Nullable DataSnapshot snapshot,
            String ownerId,
            String encoded
    ) {
        if (snapshot == null || !snapshot.exists()) return false;
        return ownerId.equals(snapshot.child("ownerId").getValue(String.class))
                && encoded.equals(snapshot.child("data").getValue(String.class))
                && snapshot.child("createdAt").getValue(Long.class) != null;
    }

    public ComplaintRepository.Subscription observeLostFound(SnapshotListener listener) {
        DatabaseReference lost = FirebaseServices.database().getReference("lostItems");
        DatabaseReference found = FirebaseServices.database().getReference("foundItems");
        ValueEventListener[] listeners = new ValueEventListener[2];
        listeners[0] = new ValueEventListener() {
            @Override public void onDataChange(@NonNull DataSnapshot snapshot) {
                listener.onChanged(snapshot);
            }
            @Override public void onCancelled(@NonNull com.google.firebase.database.DatabaseError error) {
                listener.onError(error);
            }
        };
        listeners[1] = new ValueEventListener() {
            @Override public void onDataChange(@NonNull DataSnapshot snapshot) {
            }
            @Override public void onCancelled(@NonNull com.google.firebase.database.DatabaseError error) {
                listener.onError(error);
            }
        };
        RealtimeListenerRegistry.register(lost, listeners[0]);
        lost.addValueEventListener(listeners[0]);
        return () -> RealtimeListenerRegistry.remove(lost, listeners[0]);
    }

    public Task<Void> reportLost(
            @NonNull String name,
            @NonNull String category,
            @NonNull String categoryName,
            @NonNull String description,
            @NonNull String locationId,
            long eventTime,
            String photoBase64,
            String thumbnailBase64
    ) {
        FirebaseUser user = FirebaseServices.auth().getCurrentUser();
        if (user == null) throw new IllegalStateException("An authenticated student is required.");
        if (eventTime > System.currentTimeMillis()) throw new IllegalArgumentException("Lost date cannot be in the future.");
        DatabaseReference root = FirebaseServices.database().getReference();
        DatabaseReference collection = root.child("lostItems");
        return collection.orderByChild("reporterId").equalTo(user.getUid()).get()
                .continueWithTask(task -> {
                    if (!task.isSuccessful()) throw task.getException();
                    String normalized = name.trim().toLowerCase(Locale.ROOT);
                    for (DataSnapshot child : task.getResult().getChildren()) {
                        String existingCategory =
                                child.child("itemCategory").getValue(String.class);
                        if (locationId.equals(child.child("locationId").getValue(String.class))
                                && (category.equals(existingCategory)
                                || normalize(categoryName).equals(normalize(existingCategory)))
                                && normalized.equals(child.child("nameNormalized").getValue(String.class))
                                && "open".equals(child.child("status").getValue(String.class))) {
                            throw new IllegalStateException("This item report may already exist.");
                        }
                    }
                    DatabaseReference push = collection.push();
                    String id = push.getKey();
                    if (id == null) throw new IllegalStateException("Could not allocate a Lost & Found key.");
                    Map<String, Object> value = new HashMap<>();
                    value.put("itemId", id);
                    value.put("reporterId", user.getUid());
                    value.put("name", name.trim());
                    value.put("nameNormalized", normalized);
                    value.put("itemCategory", category);
                    value.put("description", description.trim());
                    value.put("locationId", locationId);
                    value.put("lostAt", eventTime);
                    value.put("status", "open");
                    value.put("createdAt", ServerValue.TIMESTAMP);
                    return writeReport(root, "lostItems", id, value,
                            user.getUid(), photoBase64, thumbnailBase64);
                });
    }

    public Task<Void> reportFound(
            @NonNull String name,
            @NonNull String category,
            @NonNull String categoryName,
            @NonNull String description,
            @NonNull String locationId,
            long eventTime,
            String photoBase64,
            String thumbnailBase64
    ) {
        FirebaseUser user = FirebaseServices.auth().getCurrentUser();
        if (user == null) throw new IllegalStateException("An authenticated student is required.");
        if (photoBase64 == null || thumbnailBase64 == null) {
            throw new IllegalArgumentException("A photo is required for Found reports.");
        }
        if (eventTime > System.currentTimeMillis()) throw new IllegalArgumentException("Found date cannot be in the future.");
        DatabaseReference root = FirebaseServices.database().getReference();
        DatabaseReference collection = root.child("foundItems");
        return collection.orderByChild("reporterId").equalTo(user.getUid()).get()
                .continueWithTask(task -> {
                    if (!task.isSuccessful()) throw task.getException();
                    String normalized = name.trim().toLowerCase(Locale.ROOT);
                    for (DataSnapshot child : task.getResult().getChildren()) {
                        String existingCategory =
                                child.child("itemCategory").getValue(String.class);
                        if (locationId.equals(child.child("locationId").getValue(String.class))
                                && (category.equals(existingCategory)
                                || normalize(categoryName).equals(normalize(existingCategory)))
                                && normalized.equals(child.child("nameNormalized").getValue(String.class))
                                && "open".equals(child.child("status").getValue(String.class))) {
                            throw new IllegalStateException("This item report may already exist.");
                        }
                    }
                    DatabaseReference push = collection.push();
                    String id = push.getKey();
                    if (id == null) throw new IllegalStateException("Could not allocate a Lost & Found key.");
                    Map<String, Object> value = new HashMap<>();
                    value.put("itemId", id);
                    value.put("reporterId", user.getUid());
                    value.put("name", name.trim());
                    value.put("nameNormalized", normalized);
                    value.put("itemCategory", category);
                    value.put("description", description.trim());
                    value.put("locationId", locationId);
                    value.put("foundAt", eventTime);
                    value.put("status", "open");
                    value.put("createdAt", ServerValue.TIMESTAMP);
                    return writeReport(root, "foundItems", id, value,
                            user.getUid(), photoBase64, thumbnailBase64);
                });
    }

    private Task<Void> writeReport(
            DatabaseReference root,
            String kind,
            String itemId,
            Map<String, Object> item,
            String ownerId,
            String photoBase64,
            String thumbnailBase64
    ) {
        if ((photoBase64 == null) != (thumbnailBase64 == null)) {
            throw new IllegalArgumentException("Photo and thumbnail must be saved together.");
        }
        Map<String, Object> updates = new HashMap<>();
        updates.put(kind + "/" + itemId, item);
        if (photoBase64 != null) {
            Map<String, Object> image = imageValue(ownerId, photoBase64);
            Map<String, Object> thumbnail = imageValue(ownerId, thumbnailBase64);
            updates.put("images/" + kind + "/" + itemId, image);
            updates.put("imageThumbs/" + kind + "/" + itemId, thumbnail);
        }
        if ("foundItems".equals(kind)) {
            String notificationId = "found_submitted_" + itemId;
            updates.put("notifications/" + ownerId + "/" + notificationId,
                    notification(notificationId, "found_submitted", itemId,
                            "Your found-item report was submitted. Please hand over the item to the campus Lost & Found office."));
        }
        return root.updateChildren(updates);
    }

    private static Map<String, Object> notification(
            String notificationId,
            String type,
            String relatedRecordId,
            String message
    ) {
        Map<String, Object> value = new HashMap<>();
        value.put("notificationId", notificationId);
        value.put("title", "Lost & Found update");
        value.put("message", message);
        value.put("type", type);
        value.put("relatedRecordId", relatedRecordId);
        value.put("isRead", false);
        value.put("createdAt", ServerValue.TIMESTAMP);
        return value;
    }

    private Map<String, Object> imageValue(String ownerId, String data) {
        Map<String, Object> value = new HashMap<>();
        value.put("ownerId", ownerId);
        value.put("data", data);
        value.put("createdAt", ServerValue.TIMESTAMP);
        return value;
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT);
    }

    public Task<Void> submitClaim(
            @NonNull String foundItemId,
            @NonNull String evidence
    ) {
        FirebaseUser user = FirebaseServices.auth().getCurrentUser();
        if (user == null) throw new IllegalStateException("An authenticated student is required.");
        return submitClaimOnce(foundItemId, user.getUid(), evidence, null, null)
                .continueWithTask(task -> {
            if (!task.isSuccessful()) {
                Exception error = task.getException() == null
                        ? new IllegalStateException("The claim write was not confirmed.")
                        : task.getException();
                return Tasks.forException(error);
            }
            if (!Boolean.TRUE.equals(task.getResult())) {
                return Tasks.forException(new IllegalStateException(
                        "A claim already exists for this item."));
            }
            return Tasks.forResult(null);
        });
    }

    public Task<DataSnapshot> getClaim(String foundItemId, String uid) {
        return FirebaseServices.database().getReference("claims")
                .child(foundItemId).child(uid).get();
    }

    public Task<Void> submitAdditionalEvidence(
            @NonNull String foundItemId,
            @NonNull String claimantUid,
            @Nullable String requestId,
            @NonNull String additionalEvidence
    ) {
        if (requestId == null || requestId.trim().isEmpty()) {
            return FirebaseServices.database().getReference("claims")
                    .child(foundItemId).child(claimantUid).child("additionalEvidence")
                    .setValue(additionalEvidence.trim());
        }
        Map<String, Object> updates = new HashMap<>();
        updates.put("claims/" + foundItemId + "/" + claimantUid + "/additionalEvidence",
                additionalEvidence.trim());
        updates.put("verificationRequests/" + claimantUid + "/" + requestId + "/status",
                "responded");
        updates.put("verificationRequests/" + claimantUid + "/" + requestId + "/response",
                additionalEvidence.trim());
        updates.put("verificationRequests/" + claimantUid + "/" + requestId + "/respondedAt",
                ServerValue.TIMESTAMP);
        return FirebaseServices.database().getReference("claims")
                .getRoot().updateChildren(updates);
    }

    public Task<DataSnapshot> getClaimWinner(String foundItemId) {
        return FirebaseServices.database().getReference("claimWinners")
                .child(foundItemId).get();
    }
}
