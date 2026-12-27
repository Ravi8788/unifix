package com.unifix.repositories;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.Query;
import com.google.firebase.database.ServerValue;
import com.unifix.models.LostFoundItem;
import com.unifix.services.FirebaseServices;
import com.unifix.utils.LostFoundMatcher;

import java.util.HashMap;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class LostFoundAdminRepository {
    private static final int ADMIN_QUERY_LIMIT = 100;

    public Task<DataSnapshot> getFoundItems() {
        return observeFoundItems().get();
    }

    public Task<DataSnapshot> getLostItems() {
        return observeLostItems().get();
    }

    public Task<DataSnapshot> getMatches() {
        return observeMatches().get();
    }

    public Query observeFoundItems() {
        return FirebaseServices.database().getReference("foundItems")
                .orderByChild("createdAt").limitToLast(ADMIN_QUERY_LIMIT);
    }

    public Query observeLostItems() {
        return FirebaseServices.database().getReference("lostItems")
                .orderByChild("createdAt").limitToLast(ADMIN_QUERY_LIMIT);
    }

    public Query observeMatches() {
        return FirebaseServices.database().getReference("itemMatches")
                .orderByChild("createdAt").limitToLast(ADMIN_QUERY_LIMIT);
    }

    public Task<DataSnapshot> getClaims(String foundItemId) {
        return FirebaseServices.database().getReference("claims").child(foundItemId).get();
    }

    public Task<DataSnapshot> getVerificationRequests(String claimantUid) {
        return FirebaseServices.database().getReference("verificationRequests")
                .child(claimantUid).orderByChild("createdAt").limitToLast(100).get();
    }

    public Task<DataSnapshot> getLostItem(String lostItemId) {
        return FirebaseServices.database().getReference("lostItems").child(lostItemId).get();
    }

    public Task<DataSnapshot> getFoundItem(String foundItemId) {
        return FirebaseServices.database().getReference("foundItems").child(foundItemId).get();
    }
    public Task<DataSnapshot> getMatch(String matchId) {
        return FirebaseServices.database().getReference("itemMatches").child(matchId).get();
    }

    public Task<DataSnapshot> getClaimWinner(String foundItemId) {
        return FirebaseServices.database().getReference("claimWinners").child(foundItemId).get();
    }

    public Task<DataSnapshot> getUser(String uid) {
        return FirebaseServices.database().getReference("users").child(uid).get();
    }

    public Task<DataSnapshot> getCustody(String foundItemId) {
        return FirebaseServices.database().getReference("custody").child(foundItemId).get();
    }

    public Task<DataSnapshot> getCustodyHistory(String foundItemId) {
        return FirebaseServices.database().getReference("custodyHistory")
                .child(foundItemId).get();
    }

    public Task<DataSnapshot> getSettings() {
        return FirebaseServices.database().getReference("settings/lostFound").get();
    }

    public Task<Void> confirmReceived(
            @NonNull LostFoundItem item,
            @NonNull String adminUid,
            @NonNull String storageLocation,
            @NonNull String internalNotes
    ) {
        DatabaseReference root = FirebaseServices.database().getReference();
        String itemId = item.getItemId();
        Map<String, Object> custody = new HashMap<>();
        custody.put("receivedAt", ServerValue.TIMESTAMP);
        custody.put("receivedBy", adminUid);
        custody.put("storageLocation", storageLocation.trim());
        custody.put("internalNotes", internalNotes.trim());
        Map<String, Object> updates = new HashMap<>();
        updates.put("foundItems/" + itemId + "/custodyStatus", "received");
        updates.put("custody/" + itemId, custody);
        updates.put("custodyHistory/" + itemId + "/received",
                history("received", adminUid));
        updates.put("notifications/" + item.getReporterId()
                        + "/found_received_" + itemId,
                notification("found_received_" + itemId, "found_received",
                        itemId, "Your found-item handover was confirmed."));
        return commitAdminUpdate(updates);
    }

    public Task<Void> confirmMatch(
            @NonNull LostFoundItem lost,
            @NonNull LostFoundItem found,
            int score,
            @NonNull Map<String, String> reasons,
            @NonNull String adminUid
    ) {
        String matchId = lost.getItemId() + "_" + found.getItemId();
        Map<String, Object> match = new HashMap<>();
        match.put("matchId", matchId);
        match.put("lostItemId", lost.getItemId());
        match.put("foundItemId", found.getItemId());
        match.put("status", "possible");
        match.put("score", score);
        match.put("reasons", reasons);
        match.put("matchingVersion", LostFoundMatcher.ENGINE_VERSION);
        match.put("createdAt", ServerValue.TIMESTAMP);
        match.put("updatedAt", ServerValue.TIMESTAMP);
        Map<String, Object> updates = new HashMap<>();
        updates.put("itemMatches/" + matchId, match);
        updates.put("userMatches/" + lost.getReporterId() + "/" + matchId, true);
        updates.put("userMatches/" + found.getReporterId() + "/" + matchId, true);
        Map<String, Object> matchNotification = notification(
                "match_found_" + matchId, "match_found", matchId,
                "The campus administrator found a possible Lost & Found match.");
        updates.put("notifications/" + lost.getReporterId()
                + "/match_found_" + matchId, matchNotification);
        updates.put("notifications/" + found.getReporterId()
                + "/match_found_" + matchId, matchNotification);
        return commitAdminUpdate(updates).continueWithTask(writeTask -> {
            if (writeTask.isSuccessful()) return Tasks.forResult(null);
            Exception writeError = writeTask.getException();
            return getMatch(matchId).continueWithTask(readTask -> {
                if (readTask.isSuccessful() && readTask.getResult() != null
                        && readTask.getResult().exists()
                        && lost.getItemId().equals(readTask.getResult()
                                .child("lostItemId").getValue(String.class))
                        && found.getItemId().equals(readTask.getResult()
                                .child("foundItemId").getValue(String.class))) {
                    String status = readTask.getResult().child("status").getValue(String.class);
                    if ("possible".equals(status) || "under_review".equals(status)
                            || "verified".equals(status)) {
                        return Tasks.forResult(null);
                    }
                }
                return Tasks.forException(writeError == null
                        ? new IllegalStateException("Possible match could not be saved.")
                        : writeError);
            });
        });
    }

    public Task<Void> updatePossibleMatchScore(
            @NonNull String matchId,
            int score,
            @NonNull Map<String, String> reasons
    ) {
        return getMatch(matchId).continueWithTask(readTask -> {
            if (!readTask.isSuccessful()) throw readTask.getException();
            DataSnapshot snapshot = readTask.getResult();
            if (snapshot == null || !snapshot.exists()
                    || !"possible".equals(snapshot.child("status").getValue(String.class))) {
                return Tasks.forResult(null);
            }
            Object previousValue = snapshot.child("score").getValue();
            Number previousScore = previousValue instanceof Number
                    ? (Number) previousValue : null;
            boolean changed = previousScore == null || previousScore.intValue() != score;
            for (Map.Entry<String, String> reason : reasons.entrySet()) {
                String previous = snapshot.child("reasons").child(reason.getKey())
                        .getValue(String.class);
                if (!reason.getValue().equals(previous)) changed = true;
            }
            if (!changed) return Tasks.forResult(null);
            Map<String, Object> updates = new HashMap<>();
            updates.put("itemMatches/" + matchId + "/score", score);
            updates.put("itemMatches/" + matchId + "/reasons", reasons);
            updates.put("itemMatches/" + matchId + "/matchingVersion",
                    LostFoundMatcher.ENGINE_VERSION);
            updates.put("itemMatches/" + matchId + "/updatedAt", ServerValue.TIMESTAMP);
            return commitAdminUpdate(updates).continueWithTask(writeTask -> {
                if (writeTask.isSuccessful()) return Tasks.forResult(null);
                Exception writeError = writeTask.getException();
                return getMatch(matchId).continueWithTask(latestTask -> {
                    if (!latestTask.isSuccessful()) {
                        return Tasks.forException(writeError == null
                                ? latestTask.getException() : writeError);
                    }
                    DataSnapshot latest = latestTask.getResult();
                    if (latest == null || !latest.exists()
                            || !"possible".equals(latest.child("status").getValue(String.class))
                            || hasMatchScore(latest, score, reasons)) {
                        return Tasks.forResult(null);
                    }
                    return Tasks.forException(writeError == null
                            ? new IllegalStateException(
                                    "Possible match score could not be refreshed.")
                            : writeError);
                });
            });
        });
    }

    private static boolean hasMatchScore(
            DataSnapshot snapshot,
            int score,
            Map<String, String> reasons
    ) {
        Object value = snapshot.child("score").getValue();
        if (!(value instanceof Number) || ((Number) value).intValue() != score
                || snapshot.child("reasons").getChildrenCount() != reasons.size()) return false;
        for (Map.Entry<String, String> reason : reasons.entrySet()) {
            if (!reason.getValue().equals(snapshot.child("reasons")
                    .child(reason.getKey()).getValue(String.class))) return false;
        }
        return LostFoundMatcher.ENGINE_VERSION.equals(
                snapshot.child("matchingVersion").getValue(String.class));
    }

    public Task<Void> changeMatchStatus(
            @NonNull String matchId,
            @NonNull String status
    ) {
        Map<String, Object> updates = new HashMap<>();
        updates.put("itemMatches/" + matchId + "/status", status);
        updates.put("itemMatches/" + matchId + "/updatedAt", ServerValue.TIMESTAMP);
        String action;
        if ("under_review".equals(status)) {
            action = "possible_match_review_started";
        } else if ("verified".equals(status)) {
            action = "possible_match_verified";
        } else if ("rejected".equals(status)) {
            action = "possible_match_dismissed";
        } else {
            throw new IllegalArgumentException("Unsupported match status: " + status);
        }
        AuditLogRepository.addToUpdates(
                updates, action, "item_match", matchId, action.replace('_', ' '));
        return commitAdminUpdate(updates);
    }

    public Task<Void> requestEvidence(
            @NonNull String foundItemId,
            @NonNull String claimantUid,
            @NonNull String message
    ) {
        FirebaseUser actor = FirebaseServices.auth().getCurrentUser();
        if (actor == null) throw new IllegalStateException("An active administrator is required.");
        DatabaseReference requestReference = FirebaseServices.database()
                .getReference("verificationRequests").child(claimantUid).push();
        String requestId = requestReference.getKey();
        if (requestId == null) throw new IllegalStateException("Could not create request ID.");
        Map<String, Object> updates = new HashMap<>();
        updates.put("claims/" + foundItemId + "/" + claimantUid + "/status", "more_evidence");
        updates.put("claims/" + foundItemId + "/" + claimantUid + "/adminRequest",
                message.trim());
        Map<String, Object> request = new HashMap<>();
        request.put("requestId", requestId);
        request.put("foundItemId", foundItemId);
        request.put("claimantUid", claimantUid);
        request.put("message", message.trim());
        request.put("status", "pending");
        request.put("createdAt", ServerValue.TIMESTAMP);
        request.put("createdBy", actor.getUid());
        updates.put("verificationRequests/" + claimantUid + "/" + requestId, request);
        String notificationId = "claim_more_evidence_" + foundItemId + "_" + claimantUid;
        DatabaseReference notificationReference = FirebaseServices.database()
                .getReference("notifications").child(claimantUid).child(notificationId);
        return notificationReference.get().continueWithTask(notificationTask -> {
            if (!notificationTask.isSuccessful()) {
                Exception error = notificationTask.getException();
                return Tasks.forException(error == null
                        ? new IllegalStateException("Could not read the claim notification.")
                        : error);
            }
            if (notificationTask.getResult() != null
                    && notificationTask.getResult().exists()) {
                updates.put("notifications/" + claimantUid + "/" + notificationId + "/isRead",
                        false);
                updates.put("notifications/" + claimantUid + "/" + notificationId + "/createdAt",
                        ServerValue.TIMESTAMP);
            } else {
                updates.put("notifications/" + claimantUid + "/" + notificationId,
                        notification(notificationId, "claim_more_evidence", foundItemId,
                                "The administrator requested more ownership evidence."));
            }
            return commitAdminUpdate(updates);
        });
    }

    public Task<Void> rejectClaim(
            @NonNull String foundItemId,
            @NonNull String claimantUid,
            @NonNull String reason
    ) {
        if (reason.trim().length() < 5 || reason.trim().length() > 500) {
            return Tasks.forException(new IllegalArgumentException(
                    "A rejection reason between 5 and 500 characters is required."));
        }
        return getVerificationRequests(claimantUid).continueWithTask(requestsTask -> {
            if (!requestsTask.isSuccessful() || requestsTask.getResult() == null) {
                throw requestsTask.getException() == null
                        ? new IllegalStateException("Could not load verification history.")
                        : requestsTask.getException();
            }
            Map<String, Object> updates = new HashMap<>();
            updates.put("claims/" + foundItemId + "/" + claimantUid + "/status", "rejected");
            updates.put("claims/" + foundItemId + "/" + claimantUid + "/rejectionReason",
                    reason.trim());
            updates.put("claims/" + foundItemId + "/" + claimantUid + "/rejectedAt",
                    ServerValue.TIMESTAMP);
            String notificationId = "claim_rejected_" + foundItemId + "_" + claimantUid;
            updates.put("notifications/" + claimantUid + "/" + notificationId,
                    notification(notificationId, "claim_rejected", foundItemId,
                            "The ownership claim was rejected. Open Verification Requests for details."));
            for (DataSnapshot request : requestsTask.getResult().getChildren()) {
                if (foundItemId.equals(request.child("foundItemId").getValue(String.class))
                        && "pending".equals(request.child("status").getValue(String.class))
                        && request.getKey() != null) {
                    String path = "verificationRequests/" + claimantUid + "/"
                            + request.getKey();
                    updates.put(path + "/status", "closed");
                    updates.put(path + "/closedAt", ServerValue.TIMESTAMP);
                }
            }
            return commitAdminUpdate(updates);
        });
    }

    public Task<Void> approveClaim(
            @NonNull String foundItemId,
            @NonNull String claimantUid
    ) {
        Task<DataSnapshot> claimTask = FirebaseServices.database().getReference("claims")
                .child(foundItemId).child(claimantUid).get();
        Task<DataSnapshot> foundTask = getFoundItem(foundItemId);
        Task<DataSnapshot> winnerTask = getClaimWinner(foundItemId);
        Task<DataSnapshot> settingsTask = getSettings();
        return Tasks.whenAll(claimTask, foundTask, winnerTask, settingsTask)
                .continueWithTask(eligibility -> {
            if (!eligibility.isSuccessful()) throw eligibility.getException();
            DataSnapshot claim = claimTask.getResult();
            DataSnapshot found = foundTask.getResult();
            DataSnapshot winner = winnerTask.getResult();
            DataSnapshot settings = settingsTask.getResult();
            String claimStatus = claim.child("status").getValue(String.class);
            if (!claim.exists() || !found.exists() || winner.exists()
                    || !("pending".equals(claimStatus)
                            || "more_evidence".equals(claimStatus))
                    || !"received".equals(
                            found.child("custodyStatus").getValue(String.class))
                    || LostFoundItem.STATUS_RETURNED.equals(
                            found.child("status").getValue(String.class))) {
                throw new IllegalStateException("This claim is no longer eligible for approval.");
            }
            String matchId = claim.child("matchId").getValue(String.class);
            String lostItemId = claim.child("lostItemId").getValue(String.class);
            if (matchId == null || matchId.trim().isEmpty()) {
                if (lostItemId != null && !lostItemId.trim().isEmpty()) {
                    return getLostItem(lostItemId).continueWithTask(lostTask -> {
                        if (!lostTask.isSuccessful()
                                || !claimantUid.equals(lostTask.getResult()
                                        .child("reporterId").getValue(String.class))) {
                            throw new IllegalStateException(
                                    "The linked Lost report is not owned by this claimant.");
                        }
                        return commitClaimApproval(foundItemId, claimantUid, settings);
                    });
                }
                return commitClaimApproval(foundItemId, claimantUid, settings);
            }
            Task<DataSnapshot> matchTask = getMatch(matchId);
            return matchTask.continueWithTask(matchResult -> {
                if (!matchResult.isSuccessful() || matchResult.getResult() == null) {
                    throw matchResult.getException() == null
                            ? new IllegalStateException("The linked match could not be loaded.")
                            : matchResult.getException();
                }
                DataSnapshot match = matchResult.getResult();
                String linkedLostId = match.child("lostItemId").getValue(String.class);
                String matchFoundId = match.child("foundItemId").getValue(String.class);
                String matchStatus = match.child("status").getValue(String.class);
                if (!foundItemId.equals(matchFoundId)
                        || linkedLostId == null || linkedLostId.trim().isEmpty()
                        || (lostItemId != null && !lostItemId.equals(linkedLostId))
                        || !("possible".equals(matchStatus)
                                || "under_review".equals(matchStatus)
                                || "verified".equals(matchStatus))) {
                    throw new IllegalStateException("The linked match is no longer eligible.");
                }
                return getLostItem(linkedLostId).continueWithTask(lostTask -> {
                    if (!lostTask.isSuccessful() || lostTask.getResult() == null
                            || !claimantUid.equals(lostTask.getResult()
                                    .child("reporterId").getValue(String.class))) {
                        throw new IllegalStateException(
                                "The linked Lost report is not owned by this claimant.");
                    }
                    return commitClaimApproval(foundItemId, claimantUid, settings);
                });
            });
        });
    }

    private Task<Void> commitClaimApproval(
            String foundItemId,
            String claimantUid,
            DataSnapshot settings
    ) {
            String officeLocation = settings == null ? null
                    : settings.child("officeLocation").getValue(String.class);
            String message = officeLocation == null || officeLocation.trim().isEmpty()
                    ? "Your ownership has been verified. Contact the campus administrator for collection instructions."
                    : "Your ownership has been verified. Please collect your item from "
                            + officeLocation.trim() + ".";
            Map<String, Object> updates = new HashMap<>();
            updates.put("claims/" + foundItemId + "/" + claimantUid + "/status", "approved");
            updates.put("claims/" + foundItemId + "/" + claimantUid + "/approvedAt",
                    ServerValue.TIMESTAMP);
            updates.put("claimWinners/" + foundItemId, claimantUid);
            updates.put("foundItems/" + foundItemId + "/custodyStatus", "reserved");
            String notificationId = "claim_approved_" + foundItemId + "_" + claimantUid;
            updates.put("notifications/" + claimantUid + "/" + notificationId,
                    notification(notificationId, "claim_approved", foundItemId, message));
            return commitAdminUpdate(updates);
    }

    public Task<Void> confirmReturned(
            @NonNull LostFoundItem found,
            @NonNull String claimantUid,
            @Nullable String lostItemId,
            @Nullable String lostReporterUid,
            @Nullable String matchId,
            @NonNull String adminUid,
            @NonNull String returnNotes
    ) {
        DatabaseReference root = FirebaseServices.database().getReference();
        String foundItemId = found.getItemId();
        FirebaseUser actor = FirebaseServices.auth().getCurrentUser();
        if (actor == null || !adminUid.equals(actor.getUid())) {
            return Tasks.forException(new IllegalStateException(
                    "An authenticated administrator is required."));
        }
        Task<DataSnapshot> foundTask = root.child("foundItems").child(foundItemId).get();
        Task<DataSnapshot> winnerTask = root.child("claimWinners").child(foundItemId).get();
        Task<DataSnapshot> claimsTask = getClaims(foundItemId);
        return Tasks.whenAll(foundTask, winnerTask, claimsTask).continueWithTask(read -> {
            if (!read.isSuccessful()) throw read.getException();
            DataSnapshot currentFound = foundTask.getResult();
            DataSnapshot winner = winnerTask.getResult();
            DataSnapshot allClaims = claimsTask.getResult();
            DataSnapshot winningClaim = allClaims.child(claimantUid);
            if (currentFound == null || !currentFound.exists()
                    || LostFoundItem.STATUS_RETURNED.equals(
                            currentFound.child("status").getValue(String.class))
                    || !"reserved".equals(
                            currentFound.child("custodyStatus").getValue(String.class))
                    || winner == null || !claimantUid.equals(winner.getValue(String.class))
                    || !"approved".equals(
                            winningClaim.child("status").getValue(String.class))) {
                throw new IllegalStateException("This item is no longer eligible for return.");
            }
            List<DataSnapshot> claimChildren = new ArrayList<>();
            List<Task<DataSnapshot>> requestTasks = new ArrayList<>();
            for (DataSnapshot child : allClaims.getChildren()) {
                if (child.getKey() == null) continue;
                claimChildren.add(child);
                requestTasks.add(getVerificationRequests(child.getKey()));
            }
            return Tasks.whenAll(requestTasks.toArray(new Task<?>[0]))
                    .continueWithTask(requestsLoaded -> {
                        if (!requestsLoaded.isSuccessful()) {
                            throw requestsLoaded.getException();
                        }
                        Map<String, Object> updates = new HashMap<>();
                        updates.put("foundItems/" + foundItemId + "/status",
                                LostFoundItem.STATUS_RETURNED);
                        updates.put("foundItems/" + foundItemId + "/custodyStatus",
                                "returned");
                        updates.put("custody/" + foundItemId + "/returnedAt",
                                ServerValue.TIMESTAMP);
                        updates.put("custody/" + foundItemId + "/returnedBy", adminUid);
                        updates.put("custody/" + foundItemId + "/claimantUid", claimantUid);
                        updates.put("custody/" + foundItemId + "/returnNotes", returnNotes.trim());
                        updates.put("custodyHistory/" + foundItemId + "/returned",
                                history("returned", adminUid));
                        updates.put("claims/" + foundItemId + "/" + claimantUid + "/status",
                                "completed");
                        updates.put("claims/" + foundItemId + "/" + claimantUid + "/completedAt",
                                ServerValue.TIMESTAMP);
                        if (lostItemId != null && !lostItemId.trim().isEmpty()) {
                            updates.put("lostItems/" + lostItemId + "/status",
                                    LostFoundItem.STATUS_RETURNED);
                        }
                        if (matchId != null && !matchId.trim().isEmpty()) {
                            updates.put("itemMatches/" + matchId + "/status", "returned");
                            updates.put("itemMatches/" + matchId + "/updatedAt",
                                    ServerValue.TIMESTAMP);
                        }
                        for (int index = 0; index < claimChildren.size(); index++) {
                            DataSnapshot other = claimChildren.get(index);
                            String otherUid = other.getKey();
                            if (otherUid == null) continue;
                            if (!claimantUid.equals(otherUid)) {
                                String status = other.child("status").getValue(String.class);
                                if ("pending".equals(status) || "more_evidence".equals(status)) {
                                    updates.put("claims/" + foundItemId + "/" + otherUid
                                            + "/status", "rejected");
                                    updates.put("claims/" + foundItemId + "/" + otherUid
                                            + "/rejectionReason",
                                            "The item was returned to another verified claimant.");
                                    updates.put("claims/" + foundItemId + "/" + otherUid
                                            + "/rejectedAt", ServerValue.TIMESTAMP);
                                    String noticeId = "claim_rejected_" + foundItemId
                                            + "_" + otherUid;
                                    updates.put("notifications/" + otherUid + "/" + noticeId,
                                            notification(noticeId, "claim_rejected", foundItemId,
                                                    "This item was returned to another verified claimant."));
                                }
                            }
                            DataSnapshot requests = requestTasks.get(index).getResult();
                            if (requests == null) continue;
                            for (DataSnapshot request : requests.getChildren()) {
                                if (foundItemId.equals(request.child("foundItemId")
                                                .getValue(String.class))
                                        && "pending".equals(request.child("status")
                                                .getValue(String.class))
                                        && request.getKey() != null) {
                                    String requestPath = "verificationRequests/" + otherUid
                                            + "/" + request.getKey();
                                    updates.put(requestPath + "/status", "closed");
                                    updates.put(requestPath + "/closedAt", ServerValue.TIMESTAMP);
                                }
                            }
                        }
                        String claimantNotification =
                                "item_returned_" + foundItemId + "_" + claimantUid;
                        updates.put("notifications/" + claimantUid + "/" + claimantNotification,
                                notification(claimantNotification, "item_returned", foundItemId,
                                        "Your claimed item was returned to you."));
                        String reporterUid = found.getReporterId();
                        String reporterNotification =
                                "item_returned_" + foundItemId + "_" + reporterUid;
                        updates.put("notifications/" + reporterUid + "/" + reporterNotification,
                                notification(reporterNotification, "item_returned", foundItemId,
                                        "The found item was returned to its verified owner."));
                        if (lostReporterUid != null && !lostReporterUid.trim().isEmpty()) {
                            String lostReporterNotification =
                                    "item_returned_" + foundItemId + "_" + lostReporterUid;
                            updates.put("notifications/" + lostReporterUid + "/"
                                            + lostReporterNotification,
                                    notification(lostReporterNotification, "item_returned",
                                            foundItemId,
                                            "The item in your Lost report was returned to its verified owner."));
                        }
                        return commitAdminUpdate(updates);
                    });
        });
    }

    public Task<Void> saveSettings(
            @NonNull String referencePrefix,
            int matchThreshold,
            @NonNull String campusName,
            @NonNull String campusAddress,
            @NonNull String officeHours,
            @NonNull String officeName,
            @NonNull String officeLocation,
            @NonNull String handoverInstructions,
            @NonNull String collectionInstructions
    ) {
        String normalizedPrefix = referencePrefix.trim();
        String normalizedCampusName = campusName.trim();
        String normalizedCampusAddress = campusAddress.trim();
        String normalizedOfficeHours = officeHours.trim();
        String normalizedOfficeName = officeName.trim();
        String normalizedOfficeLocation = officeLocation.trim();
        String normalizedHandoverInstructions = handoverInstructions.trim();
        String normalizedCollectionInstructions = collectionInstructions.trim();
        if (!normalizedPrefix.matches("[A-Z]{2,5}")
                || matchThreshold < 10 || matchThreshold > 100
                || normalizedCampusName.length() > 120
                || normalizedCampusAddress.length() > 300
                || normalizedOfficeHours.length() > 120
                || normalizedOfficeName.isEmpty() || normalizedOfficeName.length() > 120
                || normalizedOfficeLocation.isEmpty() || normalizedOfficeLocation.length() > 300
                || normalizedHandoverInstructions.length() > 1000
                || normalizedCollectionInstructions.length() > 1000) {
            return Tasks.forException(new IllegalArgumentException(
                    "Check application and Lost & Found settings and allowed field lengths."));
        }
        FirebaseUser user = FirebaseServices.auth().getCurrentUser();
        if (user == null) {
            return Tasks.forException(new IllegalStateException(
                    "An authenticated administrator is required."));
        }
        Map<String, Object> updates = new HashMap<>();
        updates.put("settings/appConfig/referencePrefix", normalizedPrefix);
        updates.put("settings/appConfig/lostFoundMatchThreshold", matchThreshold);
        updates.put("settings/appConfig/campusName", normalizedCampusName);
        updates.put("settings/appConfig/campusAddress", normalizedCampusAddress);
        updates.put("settings/appConfig/officeHours", normalizedOfficeHours);
        updates.put("settings/appConfig/updatedBy", user.getUid());
        updates.put("settings/appConfig/updatedAt", ServerValue.TIMESTAMP);
        Map<String, Object> lostFoundSettings = new HashMap<>();
        lostFoundSettings.put("officeName", normalizedOfficeName);
        lostFoundSettings.put("officeLocation", normalizedOfficeLocation);
        lostFoundSettings.put("handoverInstructions", normalizedHandoverInstructions);
        lostFoundSettings.put("collectionInstructions", normalizedCollectionInstructions);
        updates.put("settings/lostFound", lostFoundSettings);
        AuditLogRepository.addToUpdates(
                updates, "settings_updated", "settings", "appConfig",
                "Updated application and Lost & Found settings.");
        return FirebaseServices.ensureActiveAdminProfile()
                .continueWithTask(task -> {
                    if (!task.isSuccessful()) throw task.getException();
                    return FirebaseServices.database().getReference().updateChildren(updates);
                });
    }

    private Task<Void> commitAdminUpdate(Map<String, Object> updates) {
        return FirebaseServices.ensureActiveAdminProfile()
                .continueWithTask(task -> {
                    if (!task.isSuccessful()) throw task.getException();
                    return FirebaseServices.database().getReference().updateChildren(updates);
                });
    }

    private static Map<String, Object> history(String action, String actorUid) {
        Map<String, Object> history = new HashMap<>();
        history.put("action", action);
        history.put("actorUid", actorUid);
        history.put("createdAt", ServerValue.TIMESTAMP);
        return history;
    }

    private static boolean isBlank(@Nullable String value) {
        return value == null || value.trim().isEmpty();
    }

    private static Map<String, Object> notification(
            String notificationId,
            String type,
            String relatedRecordId,
            String message
    ) {
        Map<String, Object> notification = new HashMap<>();
        notification.put("notificationId", notificationId);
        notification.put("title", "Lost & Found update");
        notification.put("message", message);
        notification.put("type", type);
        notification.put("relatedRecordId", relatedRecordId);
        notification.put("isRead", false);
        notification.put("createdAt", ServerValue.TIMESTAMP);
        return notification;
    }
}
