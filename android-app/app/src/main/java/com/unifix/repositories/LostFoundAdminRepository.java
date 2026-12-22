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

import java.util.HashMap;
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

    public Task<DataSnapshot> getLostItem(String lostItemId) {
        return FirebaseServices.database().getReference("lostItems").child(lostItemId).get();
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
            @NonNull String adminUid
    ) {
        DatabaseReference root = FirebaseServices.database().getReference();
        String matchId = lost.getItemId() + "_" + found.getItemId();
        Map<String, Object> match = new HashMap<>();
        match.put("matchId", matchId);
        match.put("lostItemId", lost.getItemId());
        match.put("foundItemId", found.getItemId());
        match.put("status", "possible");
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
        return commitAdminUpdate(updates);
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
        Map<String, Object> updates = new HashMap<>();
        updates.put("claims/" + foundItemId + "/" + claimantUid + "/status", "more_evidence");
        updates.put("claims/" + foundItemId + "/" + claimantUid + "/adminRequest",
                message.trim());
        String notificationId = "claim_more_evidence_" + foundItemId + "_" + claimantUid;
        updates.put("notifications/" + claimantUid + "/" + notificationId,
                notification(notificationId, "claim_more_evidence", foundItemId,
                        "The administrator requested more ownership evidence."));
        return commitAdminUpdate(updates);
    }

    public Task<Void> rejectClaim(
            @NonNull String foundItemId,
            @NonNull String claimantUid,
            @NonNull String reason
    ) {
        Map<String, Object> updates = new HashMap<>();
        updates.put("claims/" + foundItemId + "/" + claimantUid + "/status", "rejected");
        updates.put("claims/" + foundItemId + "/" + claimantUid + "/rejectionReason",
                reason.trim());
        String notificationId = "claim_rejected_" + foundItemId + "_" + claimantUid;
        updates.put("notifications/" + claimantUid + "/" + notificationId,
                notification(notificationId, "claim_rejected", foundItemId,
                        "The ownership claim was rejected. Open Verification Requests for details."));
        return commitAdminUpdate(updates);
    }

    public Task<Void> approveClaim(
            @NonNull String foundItemId,
            @NonNull String claimantUid
    ) {
        return getSettings().continueWithTask(settingsTask -> {
            if (!settingsTask.isSuccessful()) throw settingsTask.getException();
            DataSnapshot settings = settingsTask.getResult();
            String officeLocation = settings == null ? null
                    : settings.child("officeLocation").getValue(String.class);
            String message = officeLocation == null || officeLocation.trim().isEmpty()
                    ? "Your ownership has been verified. Contact the campus administrator for collection instructions."
                    : "Your ownership has been verified. Please collect your item from "
                            + officeLocation.trim() + ".";
            Map<String, Object> updates = new HashMap<>();
            updates.put("claims/" + foundItemId + "/" + claimantUid + "/status", "approved");
            updates.put("claimWinners/" + foundItemId, claimantUid);
            String notificationId = "claim_approved_" + foundItemId + "_" + claimantUid;
            updates.put("notifications/" + claimantUid + "/" + notificationId,
                    notification(notificationId, "claim_approved", foundItemId, message));
            return commitAdminUpdate(updates);
        });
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
        Map<String, Object> updates = new HashMap<>();
        updates.put("foundItems/" + foundItemId + "/status", LostFoundItem.STATUS_RETURNED);
        updates.put("custody/" + foundItemId + "/returnedAt", ServerValue.TIMESTAMP);
        updates.put("custody/" + foundItemId + "/returnedBy", adminUid);
        updates.put("custody/" + foundItemId + "/claimantUid", claimantUid);
        updates.put("custody/" + foundItemId + "/returnNotes", returnNotes.trim());
        updates.put("custodyHistory/" + foundItemId + "/returned",
                history("returned", adminUid));
        if (lostItemId != null && !lostItemId.trim().isEmpty()) {
            updates.put("lostItems/" + lostItemId + "/status", LostFoundItem.STATUS_RETURNED);
        }
        if (matchId != null && !matchId.trim().isEmpty()) {
            updates.put("itemMatches/" + matchId + "/status", "returned");
            updates.put("itemMatches/" + matchId + "/updatedAt", ServerValue.TIMESTAMP);
        }
        String claimantNotification = "item_returned_" + foundItemId + "_" + claimantUid;
        updates.put("notifications/" + claimantUid + "/" + claimantNotification,
                notification(claimantNotification, "item_returned", foundItemId,
                        "Your claimed item was returned to you."));
        String reporterUid = found.getReporterId();
        String reporterNotification = "item_returned_" + foundItemId + "_" + reporterUid;
        updates.put("notifications/" + reporterUid + "/" + reporterNotification,
                notification(reporterNotification, "item_returned", foundItemId,
                        "The found item was returned to its verified owner."));
        if (lostReporterUid != null && !lostReporterUid.trim().isEmpty()) {
            String lostReporterNotification =
                    "item_returned_" + foundItemId + "_" + lostReporterUid;
            updates.put("notifications/" + lostReporterUid + "/" + lostReporterNotification,
                    notification(lostReporterNotification, "item_returned", foundItemId,
                            "The item in your Lost report was returned to its verified owner."));
        }
        return commitAdminUpdate(updates);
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
