package com.unifix.fragments;

import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.util.Base64;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.ImageView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.NavDestination;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.database.DataSnapshot;
import com.unifix.R;
import com.unifix.adapters.LostFoundSectionAdapter;
import com.unifix.adapters.LostFoundSectionAdapter.SectionRow;
import com.unifix.constants.LostFoundArguments;
import com.unifix.databinding.FragmentLostFoundSectionBinding;
import com.unifix.models.Category;
import com.unifix.models.Location;
import com.unifix.models.LostFoundItem;
import com.unifix.models.User;
import com.unifix.repositories.LostFoundRepository;
import com.unifix.services.AuthErrorMessages;
import com.unifix.services.FirebaseServices;
import com.unifix.services.UserSession;
import com.unifix.ui.BadgeStyler;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

public final class LostFoundSectionFragment extends Fragment {
    private static final String TAG = "LostFoundSection";
    private static final String STATE_EVIDENCE = "lost_found_claim_evidence";
    private static final String STATE_CLAIM_WHY = "lost_found_claim_why";
    private static final String STATE_CLAIM_BRAND = "lost_found_claim_brand";
    private static final String STATE_CLAIM_COLOUR = "lost_found_claim_colour";
    private static final String STATE_CLAIM_MARKS = "lost_found_claim_marks";
    private static final String STATE_LOST_ITEM_ID = "lost_found_claim_lost_item_id";
    private static final int SCREEN_MATCHES = 1;
    private static final int SCREEN_MATCH_DETAILS = 2;
    private static final int SCREEN_CLAIM = 3;
    private static final int SCREEN_REQUESTS = 4;
    private static final int SCREEN_REQUEST_DETAILS = 5;

    private FragmentLostFoundSectionBinding binding;
    private final LostFoundRepository repository = new LostFoundRepository();
    private final Map<String, String> categoryNames = new HashMap<>();
    private final Map<String, String> locationNames = new HashMap<>();
    private LostFoundSectionAdapter adapter;
    private ArrayAdapter<ClaimLostReportOption> claimLostReportAdapter;
    private Dialog photoDialog;
    private String currentUid;
    private String matchId;
    private String foundItemId;
    private String linkedLostItemId = "";
    private String requesterUid;
    private String verificationRequestId;
    private String selectedLostItemId = "";
    private String currentClaimStatus;
    private boolean canReplyToRequest;
    private boolean claimSubmissionInFlight;
    private String currentMatchStatus;
    private int screen;
    private int generation;
    private String savedEvidence = "";
    private String savedClaimWhy = "";
    private String savedClaimBrand = "";
    private String savedClaimColour = "";
    private String savedClaimMarks = "";

    public LostFoundSectionFragment() {
        super(R.layout.fragment_lost_found_section);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentLostFoundSectionBinding.inflate(inflater, container, false);
        if (savedInstanceState != null) {
            savedEvidence = savedInstanceState.getString(STATE_EVIDENCE, "");
            savedClaimWhy = savedInstanceState.getString(STATE_CLAIM_WHY, "");
            savedClaimBrand = savedInstanceState.getString(STATE_CLAIM_BRAND, "");
            savedClaimColour = savedInstanceState.getString(STATE_CLAIM_COLOUR, "");
            savedClaimMarks = savedInstanceState.getString(STATE_CLAIM_MARKS, "");
            selectedLostItemId = savedInstanceState.getString(STATE_LOST_ITEM_ID, "");
        }
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        NavDestination destination = NavHostFragment.findNavController(this).getCurrentDestination();
        if (destination == null) {
            showError(getString(R.string.lost_found_section_unavailable), false);
            return;
        }
        binding.sectionToolbar.setTitle(destination.getLabel());
        binding.sectionToolbar.setNavigationIcon(R.drawable.ic_arrow_back);
        binding.sectionToolbar.setNavigationOnClickListener(
                ignored -> NavHostFragment.findNavController(this).navigateUp());
        binding.claimEvidence.setText(savedEvidence);
        binding.claimWhy.setText(savedClaimWhy);
        binding.claimBrandModel.setText(savedClaimBrand);
        binding.claimColour.setText(savedClaimColour);
        binding.claimUniqueMarks.setText(savedClaimMarks);
        binding.claimLostReport.setOnClickListener(
                ignored -> binding.claimLostReport.showDropDown());
        binding.claimLostReport.setOnItemClickListener((parent, selected, position, id) -> {
            ClaimLostReportOption option = claimLostReportAdapter == null
                    ? null : claimLostReportAdapter.getItem(position);
            selectedLostItemId = option == null ? "" : option.id;
            binding.claimLostReportLayout.setError(null);
        });
        binding.sectionRetry.setOnClickListener(ignored -> loadCurrentScreen());
        binding.matchClaimAction.setOnClickListener(ignored -> openMatchNextAction());
        binding.matchNotMyItemAction.setOnClickListener(ignored -> confirmDismissMatch());
        binding.claimSubmit.setOnClickListener(ignored -> submitClaim());
        binding.requestAdditionalEvidenceSubmit.setOnClickListener(
                ignored -> submitAdditionalEvidence());
        binding.sectionRows.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new LostFoundSectionAdapter(this::openRow);
        binding.sectionRows.setAdapter(adapter);
        Bundle arguments = getArguments();
        if (arguments != null) {
            matchId = arguments.getString(LostFoundArguments.MATCH_ID);
            foundItemId = arguments.getString(LostFoundArguments.FOUND_ITEM_ID);
            linkedLostItemId = arguments.getString(LostFoundArguments.LOST_ITEM_ID, "");
            requesterUid = arguments.getString(LostFoundArguments.REQUESTER_UID);
            verificationRequestId =
                    arguments.getString(LostFoundArguments.VERIFICATION_REQUEST_ID);
        }
        int destinationId = destination.getId();
        if (destinationId == R.id.lostFoundPossibleMatches) {
            screen = SCREEN_MATCHES;
        } else if (destinationId == R.id.lostFoundMatchDetails) {
            screen = SCREEN_MATCH_DETAILS;
        } else if (destinationId == R.id.lostFoundClaimForm) {
            screen = SCREEN_CLAIM;
        } else if (destinationId == R.id.lostFoundVerificationRequests) {
            screen = SCREEN_REQUESTS;
        } else if (destinationId == R.id.lostFoundRequestDetails) {
            screen = SCREEN_REQUEST_DETAILS;
        } else {
            showError(getString(R.string.lost_found_section_unavailable), false);
            return;
        }
        if (screen == SCREEN_MATCH_DETAILS && isBlank(matchId)) {
            showError(getString(R.string.lost_found_match_not_available), false);
            return;
        }
        if (screen == SCREEN_CLAIM && isBlank(foundItemId)) {
            showError(getString(R.string.lost_found_claim_item_unavailable), false);
            return;
        }
        if (screen == SCREEN_REQUEST_DETAILS
                && (isBlank(foundItemId) || isBlank(requesterUid))) {
            showError(getString(R.string.lost_found_request_not_available), false);
            return;
        }
        loadCurrentScreen();
    }

    private void loadCurrentScreen() {
        if (binding == null) return;
        User user = UserSession.getCurrentUser();
        if (user == null || user.getUid() == null) {
            showError(getString(R.string.session_expired), false);
            return;
        }
        currentUid = user.getUid();
        showLoading();
        if (screen == SCREEN_MATCHES) {
            loadMatchRows();
        } else if (screen == SCREEN_MATCH_DETAILS) {
            loadMatchDetails();
        } else if (screen == SCREEN_CLAIM) {
            loadClaimForm();
        } else if (screen == SCREEN_REQUESTS) {
            loadRequestRows();
        } else if (screen == SCREEN_REQUEST_DETAILS) {
            loadRequestDetails();
        } else {
            showError(getString(R.string.lost_found_section_unavailable), false);
        }
    }

    private void loadMatchRows() {
        int requestGeneration = ++generation;
        loadMyMatchRecords(requestGeneration, records -> {
            if (!isCurrent(requestGeneration)) return;
            if (records.isEmpty()) {
                showEmptyList(getString(R.string.lost_found_matches_empty), false);
                return;
            }
            List<Task<DataSnapshot>> itemTasks = new ArrayList<>();
            for (MatchRecord record : records) {
                itemTasks.add(repository.getItem("lostItems", record.lostItemId));
                itemTasks.add(repository.getItem("foundItems", record.foundItemId));
            }
            Tasks.whenAll(itemTasks).addOnCompleteListener(result -> {
                if (!isCurrent(requestGeneration)) return;
                if (!result.isSuccessful()) {
                    showError(AuthErrorMessages.fromDatabase(
                            result.getException(), "lostItems/foundItems for userMatches"), true);
                    return;
                }
                loadCatalogs(requestGeneration, () -> {
                    List<SectionRow> rows = new ArrayList<>();
                    for (int index = 0; index < records.size(); index++) {
                        DataSnapshot lostSnapshot = itemTasks.get(index * 2).getResult();
                        DataSnapshot foundSnapshot = itemTasks.get(index * 2 + 1).getResult();
                        LostFoundItem lost = lostSnapshot == null ? null
                                : LostFoundRepository.mapItem(lostSnapshot, false);
                        LostFoundItem found = foundSnapshot == null ? null
                                : LostFoundRepository.mapItem(foundSnapshot, true);
                        if (lost == null || found == null
                                || LostFoundItem.STATUS_RETURNED.equals(lost.getStatus())
                                || LostFoundItem.STATUS_RETURNED.equals(found.getStatus())
                                || !"received".equals(found.getCustodyStatus())
                                || (!currentUid.equals(lost.getReporterId())
                                        && !currentUid.equals(found.getReporterId()))) continue;
                        MatchRecord match = records.get(index);
                        String status = matchStatusLabel(match.status);
                        String score = match.score == null
                                ? "" : getString(R.string.lost_found_match_score, match.score);
                        String reasons = isBlank(match.reasons) ? ""
                                : " · " + match.reasons.replace("\n• ", ", ");
                        rows.add(new SectionRow(
                                match.matchId,
                                getString(R.string.lost_found_match_row_title,
                                        displayName(lost), displayName(found)),
                                getString(R.string.lost_found_match_row_subtitle,
                                        itemMeta(lost), itemMeta(found))
                                        + (score.isEmpty() ? "" : " · " + score) + reasons,
                                status,
                                match.foundItemId,
                                currentUid));
                    }
                    if (rows.isEmpty()) {
                        showEmptyList(getString(R.string.lost_found_matches_empty), false);
                    } else {
                        showRows(rows);
                    }
                });
            });
        });
    }

    private void loadMatchDetails() {
        int requestGeneration = ++generation;
        if (isBlank(matchId)) {
            showError(getString(R.string.lost_found_match_not_available), false);
            return;
        }
        loadMatchForCurrentUser(matchId, requestGeneration, match -> {
            if (!isCurrent(requestGeneration)) return;
            Task<DataSnapshot> lostTask = repository.getItem("lostItems", match.lostItemId);
            Task<DataSnapshot> foundTask = repository.getItem("foundItems", match.foundItemId);
            Task<DataSnapshot> claimTask = repository.getClaim(match.foundItemId, currentUid);
            Tasks.whenAll(lostTask, foundTask, claimTask)
                    .addOnCompleteListener(result -> {
                        if (!isCurrent(requestGeneration)) return;
                        if (!result.isSuccessful()) {
                            showError(AuthErrorMessages.fromDatabase(
                                    result.getException(), "matched items and claims"), true);
                            return;
                        }
                        DataSnapshot lostSnapshot = lostTask.getResult();
                        DataSnapshot foundSnapshot = foundTask.getResult();
                        LostFoundItem lost = lostSnapshot == null ? null
                                : LostFoundRepository.mapItem(lostSnapshot, false);
                        LostFoundItem found = foundSnapshot == null ? null
                                : LostFoundRepository.mapItem(foundSnapshot, true);
                        if (lost == null || found == null
                                || LostFoundItem.STATUS_RETURNED.equals(lost.getStatus())
                                || LostFoundItem.STATUS_RETURNED.equals(found.getStatus())
                                || (!currentUid.equals(lost.getReporterId())
                                        && !currentUid.equals(found.getReporterId()))) {
                            showError(getString(R.string.lost_found_match_not_available), false);
                            return;
                        }
                        linkedLostItemId = match.lostItemId;
                        foundItemId = match.foundItemId;
                        loadCatalogs(requestGeneration, () -> renderMatchDetails(
                                match, lost, found, claimTask.getResult()));
                    });
        });
    }

    private void renderMatchDetails(
            MatchRecord match,
            LostFoundItem lost,
            LostFoundItem found,
            @Nullable DataSnapshot claim
    ) {
        binding.matchLostName.setText(displayName(lost));
        binding.matchLostMeta.setText(itemMeta(lost));
        binding.matchLostDescription.setText(displayDescription(lost));
        binding.matchFoundName.setText(displayName(found));
        binding.matchFoundMeta.setText(itemMeta(found));
        binding.matchFoundDescription.setText(displayDescription(found));
        binding.matchStatus.setText(getString(
                R.string.lost_found_match_status, matchStatusLabel(match.status)));
        BadgeStyler.applyWorkflowStatus(binding.matchStatus, match.status);
        currentMatchStatus = match.status;
        currentClaimStatus = claim == null || !claim.exists() ? null
                : claim.child("status").getValue(String.class);
        binding.matchScore.setText(match.score == null
                ? getString(R.string.lost_found_match_score_unavailable)
                : getString(R.string.lost_found_match_score, match.score));
        binding.matchReasons.setText(isBlank(match.reasons)
                ? getString(R.string.lost_found_match_reasons_unavailable) : match.reasons);
        boolean ownsLostReport = currentUid.equals(lost.getReporterId());
        boolean activeMatch = isActiveMatchStatus(match.status);
        boolean activeStudent = isActiveStudent();
        boolean hasClaim = claim != null && claim.exists();
        binding.matchNotMyItemAction.setVisibility(
                ownsLostReport && activeStudent && activeMatch && !hasClaim
                        ? View.VISIBLE : View.GONE);
        binding.matchClaimAction.setVisibility(View.VISIBLE);
        binding.matchClaimExists.setVisibility(View.VISIBLE);
        if (hasClaim) {
            binding.matchClaimAction.setText(claimActionLabel(currentClaimStatus));
            binding.matchClaimExists.setText(claimStatusMessage(currentClaimStatus));
            binding.matchClaimExists.setTextColor(requireContext().getColor(
                    "rejected".equals(currentClaimStatus) ? R.color.error : R.color.secondary_text));
            binding.matchClaimAction.setEnabled(activeStudent);
        } else if (!activeStudent) {
            binding.matchClaimAction.setText(R.string.lost_found_claim_unavailable);
            binding.matchClaimExists.setText(R.string.lost_found_claim_student_only);
            binding.matchClaimAction.setEnabled(false);
        } else if (!ownsLostReport) {
            binding.matchClaimAction.setText(R.string.lost_found_claim_unavailable);
            binding.matchClaimExists.setText(R.string.lost_found_claim_lost_owner_only);
            binding.matchClaimAction.setEnabled(false);
        } else if (currentUid.equals(found.getReporterId())) {
            binding.matchClaimAction.setText(R.string.lost_found_claim_unavailable);
            binding.matchClaimExists.setText(R.string.lost_found_claim_found_reporter_only);
            binding.matchClaimAction.setEnabled(false);
        } else if (!activeMatch || "rejected".equals(match.status)) {
            binding.matchClaimAction.setText(R.string.lost_found_claim_unavailable);
            binding.matchClaimExists.setText(R.string.lost_found_match_no_longer_active);
            binding.matchClaimAction.setEnabled(false);
        } else if ("returned".equals(found.getStatus())
                || "reserved".equals(found.getCustodyStatus())) {
            binding.matchClaimAction.setText(R.string.lost_found_claim_unavailable);
            binding.matchClaimExists.setText(R.string.lost_found_claim_item_unavailable);
            binding.matchClaimAction.setEnabled(false);
        } else if (!"received".equals(found.getCustodyStatus())) {
            binding.matchClaimAction.setText(R.string.lost_found_claim_unavailable);
            binding.matchClaimExists.setText("The found item is awaiting handover to the admin.");
            binding.matchClaimAction.setEnabled(false);
        } else if (!("open".equals(found.getStatus()) || "matched".equals(found.getStatus()))) {
            binding.matchClaimAction.setText(R.string.lost_found_claim_unavailable);
            binding.matchClaimExists.setText(R.string.lost_found_claim_unavailable);
            binding.matchClaimAction.setEnabled(false);
        } else {
            binding.matchClaimAction.setText(R.string.lost_found_claim_this_item);
            binding.matchClaimExists.setText(R.string.lost_found_claim_eligibility_note);
            binding.matchClaimAction.setEnabled(true);
        }
        binding.matchDetailContent.setVisibility(View.VISIBLE);
        loadPhoto("lostItems", lost, binding.matchLostPhoto, generation);
        loadPhoto("foundItems", found, binding.matchFoundPhoto, generation);
    }

    private void openMatchNextAction() {
        if (screen != SCREEN_MATCH_DETAILS || isBlank(foundItemId)) return;
        if (currentClaimStatus == null) {
            openClaimForm();
            return;
        }
        Bundle arguments = new Bundle();
        arguments.putString(LostFoundArguments.FOUND_ITEM_ID, foundItemId);
        arguments.putString(LostFoundArguments.REQUESTER_UID, currentUid);
        NavHostFragment.findNavController(this).navigate(
                R.id.action_lostFoundMatchDetails_to_lostFoundRequestDetails, arguments);
    }

    private void confirmDismissMatch() {
        if (binding == null || isBlank(matchId) || !isActiveStudent()) return;
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.lost_found_dismiss_match_title)
                .setMessage(R.string.lost_found_dismiss_match_confirmation)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.lost_found_dismiss_match_action, (dialog, which) -> {
                    binding.matchNotMyItemAction.setEnabled(false);
                    repository.dismissMatchForStudent(currentUid, matchId)
                            .addOnCompleteListener(result -> {
                                if (binding == null || !isAdded()) return;
                                binding.matchNotMyItemAction.setEnabled(true);
                                if (!result.isSuccessful()) {
                                    showError(AuthErrorMessages.fromDatabase(
                                            result.getException(),
                                            "userMatches/" + currentUid + "/" + matchId), true);
                                    return;
                                }
                                NavHostFragment.findNavController(this).navigateUp();
                            });
                })
                .show();
    }

    private boolean isActiveStudent() {
        User user = UserSession.getCurrentUser();
        return user != null && currentUid != null && currentUid.equals(user.getUid())
                && User.ROLE_STUDENT.equals(user.getRole()) && user.getIsActive();
    }

    private static boolean isActiveMatchStatus(@Nullable String status) {
        return "possible".equals(status) || "under_review".equals(status)
                || "verified".equals(status);
    }

    private int claimActionLabel(@Nullable String status) {
        if ("more_evidence".equals(status)) return R.string.lost_found_claim_respond;
        if ("approved".equals(status)) return R.string.lost_found_claim_collection_instructions;
        return R.string.lost_found_claim_view;
    }

    private int claimStatusMessage(@Nullable String status) {
        if ("pending".equals(status)) return R.string.lost_found_claim_pending_message;
        if ("more_evidence".equals(status)) return R.string.lost_found_claim_response_required;
        if ("approved".equals(status)) return R.string.lost_found_claim_approved_message;
        if ("rejected".equals(status)) return R.string.lost_found_claim_rejected_message;
        if ("completed".equals(status)) return R.string.lost_found_claim_completed_message;
        return R.string.lost_found_claim_already_submitted;
    }

    private void openClaimForm() {
        if (screen != SCREEN_MATCH_DETAILS || isBlank(matchId) || isBlank(foundItemId)
                || isBlank(linkedLostItemId) || currentClaimStatus != null
                || !isActiveMatchStatus(currentMatchStatus) || !isActiveStudent()) return;
        Bundle arguments = new Bundle();
        arguments.putString(LostFoundArguments.MATCH_ID, matchId);
        arguments.putString(LostFoundArguments.FOUND_ITEM_ID, foundItemId);
        arguments.putString(LostFoundArguments.LOST_ITEM_ID, linkedLostItemId);
        NavHostFragment.findNavController(this).navigate(
                R.id.action_lostFoundMatchDetails_to_lostFoundClaimForm, arguments);
    }

    private void loadClaimForm() {
        int requestGeneration = ++generation;
        if (isBlank(foundItemId)) {
            showError(getString(R.string.lost_found_claim_item_unavailable), false);
            return;
        }
        Task<DataSnapshot> foundTask = repository.getItem("foundItems", foundItemId);
        Task<DataSnapshot> claimTask = repository.getClaim(foundItemId, currentUid);
        Task<DataSnapshot> lostReportsTask = repository.getMyLost(currentUid);
        Tasks.whenAll(foundTask, claimTask, lostReportsTask)
                .addOnCompleteListener(result -> {
            if (!isCurrent(requestGeneration)) return;
            if (!result.isSuccessful()) {
                showError(AuthErrorMessages.fromDatabase(
                        result.getException(), "foundItems/" + foundItemId + ", claims/"
                                + foundItemId + "/" + currentUid
                                + ", or lostItems reporterId=" + currentUid), true);
                return;
            }
            DataSnapshot foundSnapshot = foundTask.getResult();
            LostFoundItem found = foundSnapshot == null ? null
                    : LostFoundRepository.mapItem(foundSnapshot, true);
            if (found == null || !(LostFoundItem.STATUS_OPEN.equals(found.getStatus())
                    || (!isBlank(matchId) && "matched".equals(found.getStatus())))
                    || !isActiveStudent() || currentUid.equals(found.getReporterId())
                    || !"received".equals(found.getCustodyStatus())
                    || "reserved".equals(found.getCustodyStatus())) {
                showError(getString(R.string.lost_found_claim_item_unavailable), false);
                return;
            }
            if (!isBlank(matchId)) {
                repository.getMatch(matchId).addOnCompleteListener(matchTask -> {
                    if (!isCurrent(requestGeneration)) return;
                    if (!matchTask.isSuccessful() || matchTask.getResult() == null) {
                        showError(AuthErrorMessages.fromDatabase(
                                matchTask.getException(), "itemMatches/" + matchId), true);
                        return;
                    }
                    MatchRecord match = matchRecord(matchId, matchTask.getResult());
                    DataSnapshot linkedLost = lostReportsTask.getResult() == null
                            ? null : lostReportsTask.getResult().child(linkedLostItemId);
                    if (match == null || !foundItemId.equals(match.foundItemId)
                            || !linkedLostItemId.equals(match.lostItemId)
                            || !isActiveMatchStatus(match.status)
                            || linkedLost == null || !linkedLost.exists()
                            || !("open".equals(linkedLost.child("status").getValue(String.class))
                                    || "matched".equals(
                                            linkedLost.child("status").getValue(String.class)))) {
                        showError(getString(R.string.lost_found_claim_item_unavailable), false);
                        return;
                    }
                    loadCatalogs(requestGeneration, () -> renderClaimForm(
                            found, claimTask.getResult(), lostReportsTask.getResult()));
                });
                return;
            }
            loadCatalogs(requestGeneration, () ->
                    renderClaimForm(found, claimTask.getResult(), lostReportsTask.getResult()));
        });
    }

    private void renderClaimForm(
            LostFoundItem item,
            @Nullable DataSnapshot existingClaim,
            @NonNull DataSnapshot lostReports
    ) {
        binding.claimItemName.setText(displayName(item));
        binding.claimItemMeta.setText(itemMeta(item));
        binding.claimFormContent.setVisibility(View.VISIBLE);
        loadPhoto("foundItems", item, binding.claimItemPhoto, generation);
        List<ClaimLostReportOption> lostReportOptions = new ArrayList<>();
        lostReportOptions.add(new ClaimLostReportOption(
                "", getString(R.string.lost_found_claim_no_lost_report)));
        for (DataSnapshot child : lostReports.getChildren()) {
            LostFoundItem lostItem = LostFoundRepository.mapItem(child, false);
            if (lostItem == null) continue;
            String id = isBlank(lostItem.getItemId()) ? child.getKey() : lostItem.getItemId();
            if (isBlank(id)) continue;
            long lostAt = eventTime(lostItem);
            String lostAtLabel = lostAt <= 0
                    ? getString(R.string.value_unavailable) : formatDate(lostAt);
            lostReportOptions.add(new ClaimLostReportOption(
                    id, displayName(lostItem) + " · " + lostAtLabel));
        }
        claimLostReportAdapter = new ArrayAdapter<>(
                requireContext(), R.layout.item_lost_found_dropdown, lostReportOptions);
        binding.claimLostReport.setAdapter(claimLostReportAdapter);
        binding.claimLostReport.setEnabled(isBlank(matchId));
        String preferredLostItemId = !isBlank(selectedLostItemId)
                ? selectedLostItemId : linkedLostItemId;
        int selectedPosition = 0;
        for (int index = 1; index < lostReportOptions.size(); index++) {
            if (lostReportOptions.get(index).id.equals(preferredLostItemId)) {
                selectedPosition = index;
                break;
            }
        }
        ClaimLostReportOption selectedOption = lostReportOptions.get(selectedPosition);
        selectedLostItemId = selectedOption.id;
        binding.claimLostReport.setText(selectedOption.label, false);
        if (existingClaim != null && existingClaim.exists()) {
            binding.claimWhy.setEnabled(false);
            binding.claimBrandModel.setEnabled(false);
            binding.claimColour.setEnabled(false);
            binding.claimUniqueMarks.setEnabled(false);
            binding.claimEvidence.setEnabled(false);
            binding.claimSubmit.setVisibility(View.GONE);
            String status = existingClaim.child("status").getValue(String.class);
            binding.claimResult.setText("more_evidence".equals(status)
                    ? R.string.lost_found_claim_reply_in_requests
                    : R.string.lost_found_claim_duplicate);
            binding.claimResult.setTextColor(requireContext().getColor(R.color.warning));
            binding.claimResult.setVisibility(View.VISIBLE);
        } else {
            binding.claimWhy.setEnabled(true);
            binding.claimBrandModel.setEnabled(true);
            binding.claimColour.setEnabled(true);
            binding.claimUniqueMarks.setEnabled(true);
            binding.claimEvidence.setEnabled(true);
            binding.claimSubmit.setVisibility(View.VISIBLE);
            binding.claimResult.setVisibility(View.GONE);
        }
    }

    private void submitClaim() {
        if (binding == null || isBlank(foundItemId) || claimSubmissionInFlight) return;
        String why = binding.claimWhy.getText() == null
                ? "" : binding.claimWhy.getText().toString().trim();
        String brand = binding.claimBrandModel.getText() == null
                ? "" : binding.claimBrandModel.getText().toString().trim();
        String colour = binding.claimColour.getText() == null
                ? "" : binding.claimColour.getText().toString().trim();
        String marks = binding.claimUniqueMarks.getText() == null
                ? "" : binding.claimUniqueMarks.getText().toString().trim();
        String extra = binding.claimEvidence.getText() == null
                ? "" : binding.claimEvidence.getText().toString().trim();
        if (why.length() < 10 || brand.length() < 2 || colour.length() < 2
                || marks.length() < 2) {
            binding.claimWhyLayout.setError(
                    getString(R.string.lost_found_claim_fields_required));
            return;
        }
        String evidence = "Why it is yours: " + why + "\nBrand/model: " + brand
                + "\nColour: " + colour + "\nUnique marks: " + marks
                + (extra.isEmpty() ? "" : "\nExtra evidence: " + extra);
        if (evidence.length() > 2000) {
            binding.claimWhyLayout.setError(
                    getString(R.string.lost_found_claim_evidence_error));
            return;
        }
        binding.claimWhyLayout.setError(null);
        claimSubmissionInFlight = true;
        binding.claimSubmit.setEnabled(false);
        FirebaseServices.awaitDatabaseConnection().addOnCompleteListener(connection -> {
            if (binding == null || !isAdded()) return;
            if (!connection.isSuccessful() || !Boolean.TRUE.equals(connection.getResult())) {
                claimSubmissionInFlight = false;
                binding.claimSubmit.setEnabled(true);
                binding.claimResult.setText(R.string.offline_submission_blocked);
                binding.claimResult.setTextColor(requireContext().getColor(R.color.error));
                binding.claimResult.setVisibility(View.VISIBLE);
                return;
            }
            int requestGeneration = ++generation;
            repository.submitClaimOnce(
                    foundItemId, currentUid, evidence, matchId, selectedLostItemId)
                    .addOnCompleteListener(result -> {
                        if (!isCurrent(requestGeneration)) return;
                        claimSubmissionInFlight = false;
                        binding.claimSubmit.setEnabled(true);
                        if (!result.isSuccessful()) {
                            Log.e(TAG, "Claim write failed path=claims/" + foundItemId
                                    + "/" + currentUid, result.getException());
                            binding.claimResult.setText(AuthErrorMessages.fromDatabase(
                                    result.getException(), "claims/" + foundItemId + "/" + currentUid));
                            binding.claimResult.setTextColor(
                                    requireContext().getColor(R.color.error));
                            binding.claimResult.setVisibility(View.VISIBLE);
                            return;
                        }
                        if (!Boolean.TRUE.equals(result.getResult())) {
                            binding.claimEvidence.setEnabled(false);
                            binding.claimSubmit.setVisibility(View.GONE);
                            binding.claimResult.setText(R.string.lost_found_claim_duplicate);
                            binding.claimResult.setTextColor(
                                    requireContext().getColor(R.color.warning));
                            binding.claimResult.setVisibility(View.VISIBLE);
                            return;
                        }
                        binding.claimEvidence.setEnabled(false);
                        binding.claimSubmit.setVisibility(View.GONE);
                        binding.claimResult.setText(R.string.lost_found_claim_submitted);
                        binding.claimResult.setTextColor(
                                requireContext().getColor(R.color.success));
                        binding.claimResult.setVisibility(View.VISIBLE);
                    });
        });
    }

    private void loadRequestRows() {
        int requestGeneration = ++generation;
        Task<DataSnapshot> requestsTask = repository.getMyVerificationRequests(currentUid);
        Task<DataSnapshot> claimIndexTask = repository.getMyClaims(currentUid);
        Tasks.whenAll(requestsTask, claimIndexTask).addOnCompleteListener(
                requireActivity(), result -> {
            if (!isCurrent(requestGeneration)) return;
            if (!result.isSuccessful()) {
                showError(AuthErrorMessages.fromDatabase(
                        result.getException(), "verificationRequests/" + currentUid
                                + " and myClaims/" + currentUid), true);
                return;
            }
            List<RequestRowData> requestRows = new ArrayList<>();
            LinkedHashSet<String> requestedItemIds = new LinkedHashSet<>();
            for (DataSnapshot child : requestsTask.getResult().getChildren()) {
                String requestId = child.getKey();
                String itemId = child.child("foundItemId").getValue(String.class);
                String status = child.child("status").getValue(String.class);
                if (isBlank(requestId) || isBlank(itemId)
                        || (!"pending".equals(status) && !"responded".equals(status)
                                && !"closed".equals(status))) {
                    Log.e(TAG, "Invalid verification request at verificationRequests/"
                            + currentUid + "/" + child.getKey());
                    showError(getString(R.string.lost_found_request_not_available), false);
                    return;
                }
                requestRows.add(new RequestRowData(
                        requestId,
                        itemId,
                        child.child("message").getValue(String.class),
                        status,
                        valueLong(child.child("createdAt"))));
                requestedItemIds.add(itemId);
            }
            List<String> legacyClaimIds = new ArrayList<>();
            for (DataSnapshot child : claimIndexTask.getResult().getChildren()) {
                if (child.getKey() != null
                        && Boolean.TRUE.equals(child.getValue(Boolean.class))
                        && !requestedItemIds.contains(child.getKey())) {
                    legacyClaimIds.add(child.getKey());
                }
            }
            List<Task<DataSnapshot>> legacyClaimTasks = new ArrayList<>();
            for (String id : legacyClaimIds) legacyClaimTasks.add(repository.getClaim(id, currentUid));
            Task<?>[] legacyTasks = legacyClaimTasks.toArray(new Task<?>[0]);
            Tasks.whenAll(legacyTasks).addOnCompleteListener(legacyResult -> {
                if (!isCurrent(requestGeneration)) return;
                if (!legacyResult.isSuccessful()) {
                    showError(AuthErrorMessages.fromDatabase(
                            legacyResult.getException(), "claims legacy request history"), true);
                    return;
                }
                for (int index = 0; index < legacyClaimTasks.size(); index++) {
                    DataSnapshot claim = legacyClaimTasks.get(index).getResult();
                    if (claim == null || !"more_evidence".equals(
                            claim.child("status").getValue(String.class))) continue;
                    String itemId = legacyClaimIds.get(index);
                    requestRows.add(new RequestRowData(
                            null,
                            itemId,
                            claim.child("adminRequest").getValue(String.class),
                            "more_evidence",
                            valueLong(claim.child("createdAt"))));
                    requestedItemIds.add(itemId);
                }
                if (requestRows.isEmpty()) {
                    showEmptyList(getString(R.string.lost_found_requests_empty), false);
                    return;
                }
                List<Task<DataSnapshot>> itemTasks = new ArrayList<>();
                for (String id : requestedItemIds) {
                    itemTasks.add(repository.getItem("foundItems", id));
                }
                Tasks.whenAll(itemTasks).addOnCompleteListener(itemResult -> {
                    if (!isCurrent(requestGeneration)) return;
                    if (!itemResult.isSuccessful()) {
                        showError(AuthErrorMessages.fromDatabase(
                                itemResult.getException(),
                                "foundItems for verification requests"), true);
                        return;
                    }
                    loadCatalogs(requestGeneration, () -> {
                        Map<String, LostFoundItem> items = new HashMap<>();
                        int index = 0;
                        for (String id : requestedItemIds) {
                            DataSnapshot snapshot = itemTasks.get(index++).getResult();
                            LostFoundItem item = snapshot == null ? null
                                    : LostFoundRepository.mapItem(snapshot, true);
                            if (item != null) items.put(id, item);
                        }
                        requestRows.sort((left, right) ->
                                Long.compare(right.createdAt, left.createdAt));
                        List<SectionRow> rows = new ArrayList<>();
                        for (RequestRowData request : requestRows) {
                            LostFoundItem item = items.get(request.foundItemId);
                            if (item == null) continue;
                            String date = request.createdAt <= 0
                                    ? getString(R.string.value_unavailable)
                                    : formatDate(request.createdAt);
                            String subtitle = getString(
                                    R.string.lost_found_request_date, date);
                            if (!isBlank(request.message)) subtitle += " · " + request.message;
                            String rowId = request.requestId == null
                                    ? "legacy_" + request.foundItemId : request.requestId;
                            rows.add(new SectionRow(
                                    rowId,
                                    getString(R.string.lost_found_request_row_title,
                                            displayName(item)),
                                    subtitle,
                                    requestStatusLabel(request.status),
                                    request.foundItemId,
                                    currentUid,
                                    request.requestId));
                        }
                        if (rows.isEmpty()) {
                            showEmptyList(getString(R.string.lost_found_requests_empty), false);
                        } else {
                            showRows(rows);
                        }
                    });
                });
            });
        });
    }

    private void loadRequestDetails() {
        int requestGeneration = ++generation;
        if (isBlank(foundItemId) || isBlank(requesterUid)
                || !currentUid.equals(requesterUid)) {
            showError(getString(R.string.lost_found_request_not_available), false);
            return;
        }
        Task<DataSnapshot> claimTask = repository.getClaim(foundItemId, currentUid);
        Task<DataSnapshot> itemTask = repository.getItem("foundItems", foundItemId);
        Tasks.whenAll(claimTask, itemTask).addOnCompleteListener(result -> {
            if (!isCurrent(requestGeneration)) return;
            if (!result.isSuccessful()) {
                showError(AuthErrorMessages.fromDatabase(
                        result.getException(), "claims/" + foundItemId + "/" + currentUid), true);
                return;
            }
            DataSnapshot claim = claimTask.getResult();
            DataSnapshot itemSnapshot = itemTask.getResult();
            LostFoundItem item = itemSnapshot == null ? null
                    : LostFoundRepository.mapItem(itemSnapshot, true);
            if (claim == null || !claim.exists() || item == null) {
                showError(getString(R.string.lost_found_request_not_available), false);
                return;
            }
            repository.getMyVerificationRequests(currentUid).addOnCompleteListener(requestTask -> {
                if (!isCurrent(requestGeneration)) return;
                if (!requestTask.isSuccessful()) {
                    Log.e(TAG, "Could not load optional verification history for claims/"
                            + foundItemId + "/" + currentUid, requestTask.getException());
                    verificationRequestId = null;
                    renderRequestDetailsWithCatalogs(
                            requestGeneration, item, claim, null, null,
                            AuthErrorMessages.fromDatabase(requestTask.getException(),
                                    "verificationRequests/" + currentUid));
                    return;
                }
                DataSnapshot requests = requestTask.getResult();
                DataSnapshot selectedRequest = null;
                long latestPending = Long.MIN_VALUE;
                long latestRequest = Long.MIN_VALUE;
                String latestRequestId = null;
                for (DataSnapshot child : requests.getChildren()) {
                    if (!foundItemId.equals(
                            child.child("foundItemId").getValue(String.class))
                            || !currentUid.equals(
                                    child.child("claimantUid").getValue(String.class))
                            || !child.getKey().equals(
                                    child.child("requestId").getValue(String.class))) continue;
                    long createdAt = valueLong(child.child("createdAt"));
                    if (createdAt > latestRequest) {
                        latestRequest = createdAt;
                        latestRequestId = child.getKey();
                    }
                    if ("pending".equals(child.child("status").getValue(String.class))
                            && createdAt > latestPending) {
                        latestPending = createdAt;
                        if (isBlank(verificationRequestId)) selectedRequest = child;
                    }
                    if (!isBlank(verificationRequestId)
                            && verificationRequestId.equals(child.getKey())) {
                        selectedRequest = child;
                    }
                }
                if (!isBlank(verificationRequestId) && selectedRequest == null) {
                    showError(getString(R.string.lost_found_request_not_available), false);
                    return;
                }
                if (isBlank(verificationRequestId)) {
                    if (selectedRequest == null && latestRequestId != null) {
                        selectedRequest = requests.child(latestRequestId);
                    }
                    verificationRequestId = selectedRequest == null
                            ? null : selectedRequest.getKey();
                }
                renderRequestDetailsWithCatalogs(
                        requestGeneration, item, claim, selectedRequest, requests, null);
            });
        });
    }

    private void renderRequestDetailsWithCatalogs(
            int requestGeneration,
            LostFoundItem item,
            DataSnapshot claim,
            @Nullable DataSnapshot request,
            @Nullable DataSnapshot allRequests,
            @Nullable String historyError
    ) {
        loadCatalogs(requestGeneration, () -> {
            renderRequestDetails(item, claim, request, allRequests, historyError);
            if ("approved".equals(currentClaimStatus)) {
                loadCollectionInstructions(requestGeneration);
            }
        });
    }

    private void loadCollectionInstructions(int requestGeneration) {
        repository.getLostFoundSettings().addOnCompleteListener(task -> {
            if (!isCurrent(requestGeneration)) return;
            if (!task.isSuccessful() || task.getResult() == null) {
                binding.requestCollectionInstructions.setText(AuthErrorMessages.fromDatabase(
                        task.getException(), "settings/lostFound"));
                binding.requestCollectionInstructions.setVisibility(View.VISIBLE);
                return;
            }
            DataSnapshot settings = task.getResult();
            String office = settings.child("officeName").getValue(String.class);
            if (isBlank(office)) {
                office = getString(R.string.lost_found_collection_office_fallback);
            }
            String location = settings.child("officeLocation").getValue(String.class);
            if (isBlank(location)) {
                location = getString(R.string.lost_found_collection_location_fallback);
            }
            String instructions = settings.child("collectionInstructions").getValue(String.class);
            if (isBlank(instructions)) {
                instructions = getString(R.string.lost_found_collection_fallback);
            }
            binding.requestCollectionInstructions.setText(getString(
                    R.string.lost_found_collection_details, office, location, instructions));
            binding.requestCollectionInstructions.setVisibility(View.VISIBLE);
        });
    }

    private void renderRequestDetails(
            LostFoundItem item,
            DataSnapshot claim,
            @Nullable DataSnapshot request,
            @Nullable DataSnapshot allRequests,
            @Nullable String historyError
    ) {
        binding.requestItemName.setText(displayName(item));
        binding.requestItemMeta.setText(getString(
                R.string.lost_found_reference_meta,
                isBlank(item.getReference())
                        ? getString(R.string.lost_found_reference_legacy) : item.getReference(),
                itemMeta(item)));
        long createdAt = valueLong(claim.child("createdAt"));
        binding.requestDate.setText(getString(
                R.string.lost_found_request_date,
                createdAt <= 0 ? getString(R.string.value_unavailable) : formatDate(createdAt)));
        currentClaimStatus = claim.child("status").getValue(String.class);
        String displayedRequestStatus = request == null
                ? currentClaimStatus : request.child("status").getValue(String.class);
        if ("pending".equals(displayedRequestStatus)
                && !"more_evidence".equals(currentClaimStatus)) {
            displayedRequestStatus = currentClaimStatus;
        }
        binding.requestStatus.setText(getString(
                R.string.lost_found_request_status, requestStatusLabel(displayedRequestStatus)));
        BadgeStyler.applyWorkflowStatus(binding.requestStatus, displayedRequestStatus);
        binding.requestClaimEvidence.setText(getString(
                R.string.lost_found_my_claim_evidence,
                claim.child("evidence").getValue(String.class)));
        binding.requestHistory.setText(buildClaimTimeline(claim, allRequests, historyError));
        binding.requestCollectionInstructions.setVisibility(View.GONE);
        String rejectionReason = claim.child("rejectionReason").getValue(String.class);
        if (!isBlank(rejectionReason)) {
            binding.requestRejectionReason.setText(getString(
                    R.string.lost_found_request_rejection_reason, rejectionReason));
            binding.requestRejectionReason.setVisibility(View.VISIBLE);
        } else {
            binding.requestRejectionReason.setVisibility(View.GONE);
        }
        String adminRequest = request != null && request.exists()
                ? request.child("message").getValue(String.class)
                : claim.child("adminRequest").getValue(String.class);
        if (!isBlank(adminRequest)) {
            binding.requestAdminMessage.setText(getString(
                    R.string.lost_found_admin_evidence_request, adminRequest));
            binding.requestAdminMessage.setVisibility(View.VISIBLE);
        } else {
            binding.requestAdminMessage.setVisibility(View.GONE);
        }
        String response = request == null
                ? null : request.child("response").getValue(String.class);
        if (!isBlank(response)) {
            binding.requestStudentResponse.setText(getString(
                    R.string.lost_found_student_evidence_response, response));
            binding.requestStudentResponse.setVisibility(View.VISIBLE);
        } else {
            binding.requestStudentResponse.setVisibility(View.GONE);
        }
        canReplyToRequest = "more_evidence".equals(currentClaimStatus)
                && (request == null
                        || "pending".equals(request.child("status").getValue(String.class)));
        boolean canReply = canReplyToRequest;
        binding.requestAdditionalEvidenceWarning.setVisibility(
                canReply ? View.VISIBLE : View.GONE);
        binding.requestAdditionalEvidenceLayout.setVisibility(
                canReply ? View.VISIBLE : View.GONE);
        binding.requestAdditionalEvidenceSubmit.setVisibility(
                canReply ? View.VISIBLE : View.GONE);
        binding.requestAdditionalEvidenceResult.setVisibility(View.GONE);
        String additionalEvidence = request == null
                ? claim.child("additionalEvidence").getValue(String.class) : response;
        binding.requestAdditionalEvidence.setText(
                additionalEvidence == null ? "" : additionalEvidence);
        binding.requestDetailContent.setVisibility(View.VISIBLE);
    }

    private String buildClaimTimeline(
            DataSnapshot claim,
            @Nullable DataSnapshot requests,
            @Nullable String historyError
    ) {
        if (historyError != null) return historyError;
        List<String> events = new ArrayList<>();
        long submittedAt = valueLong(claim.child("createdAt"));
        events.add("Claim submitted · " + (submittedAt <= 0
                ? getString(R.string.value_unavailable) : formatDate(submittedAt)));
        if (requests != null) {
            List<DataSnapshot> ordered = new ArrayList<>();
            for (DataSnapshot request : requests.getChildren()) {
                if (foundItemId.equals(request.child("foundItemId")
                        .getValue(String.class))) ordered.add(request);
            }
            ordered.sort((left, right) -> Long.compare(
                    valueLong(left.child("createdAt")), valueLong(right.child("createdAt"))));
            for (DataSnapshot request : ordered) {
                long requestedAt = valueLong(request.child("createdAt"));
                events.add("Admin question · " + (requestedAt <= 0
                        ? getString(R.string.value_unavailable) : formatDate(requestedAt))
                        + ": " + request.child("message").getValue(String.class));
                if ("responded".equals(request.child("status").getValue(String.class))) {
                    long respondedAt = valueLong(request.child("respondedAt"));
                    events.add("Your response · " + (respondedAt <= 0
                            ? getString(R.string.value_unavailable) : formatDate(respondedAt))
                            + ": " + request.child("response").getValue(String.class));
                } else if ("closed".equals(
                        request.child("status").getValue(String.class))) {
                    long closedAt = valueLong(request.child("closedAt"));
                    events.add("Request closed · " + (closedAt <= 0
                            ? getString(R.string.value_unavailable) : formatDate(closedAt)));
                }
            }
        }
        long decidedAt = valueLong(claim.child("approvedAt"));
        String decision = "approved".equals(
                claim.child("status").getValue(String.class)) ? "Claim approved" : null;
        if (decision == null) {
            decidedAt = valueLong(claim.child("rejectedAt"));
            if ("rejected".equals(claim.child("status").getValue(String.class))) {
                decision = "Claim rejected";
            }
        }
        if (decision != null) {
            events.add(decision + " · " + (decidedAt <= 0
                    ? getString(R.string.value_unavailable) : formatDate(decidedAt)));
        }
        long completedAt = valueLong(claim.child("completedAt"));
        if ("completed".equals(claim.child("status").getValue(String.class))) {
            events.add("Item returned · " + (completedAt <= 0
                    ? getString(R.string.value_unavailable) : formatDate(completedAt)));
        }
        return android.text.TextUtils.join("\n", events);
    }

    private void submitAdditionalEvidence() {
        if (binding == null || !canReplyToRequest
                || isBlank(foundItemId) || isBlank(currentUid)) return;
        String evidence = binding.requestAdditionalEvidence.getText() == null
                ? "" : binding.requestAdditionalEvidence.getText().toString().trim();
        if (evidence.length() < 10 || evidence.length() > 2000) {
            binding.requestAdditionalEvidenceLayout.setError(
                    getString(R.string.lost_found_claim_evidence_error));
            return;
        }
        binding.requestAdditionalEvidenceLayout.setError(null);
        binding.requestAdditionalEvidenceSubmit.setEnabled(false);
        FirebaseServices.awaitDatabaseConnection().addOnCompleteListener(
                requireActivity(), connection -> {
            if (binding == null) return;
            if (!connection.isSuccessful() || !Boolean.TRUE.equals(connection.getResult())) {
                binding.requestAdditionalEvidenceSubmit.setEnabled(true);
                showAdditionalEvidenceResult(
                        getString(R.string.offline_submission_blocked), true);
                return;
            }
            repository.submitAdditionalEvidence(
                    foundItemId, currentUid, verificationRequestId, evidence)
                    .addOnCompleteListener(result -> {
                if (binding == null) return;
                binding.requestAdditionalEvidenceSubmit.setEnabled(true);
                if (!result.isSuccessful()) {
                    Log.e(TAG, "Additional evidence write failed at claims/" + foundItemId
                            + "/" + currentUid + "/additionalEvidence", result.getException());
                    showAdditionalEvidenceResult(AuthErrorMessages.fromDatabase(
                            result.getException(),
                            "claims/" + foundItemId + "/" + currentUid
                                    + "/additionalEvidence"), true);
                    return;
                }
                showAdditionalEvidenceResult(
                        getString(R.string.lost_found_additional_evidence_saved), false);
                binding.requestAdditionalEvidence.setEnabled(false);
                binding.requestAdditionalEvidenceSubmit.setVisibility(View.GONE);
                canReplyToRequest = false;
            });
        });
    }

    private void showAdditionalEvidenceResult(String message, boolean error) {
        if (binding == null) return;
        binding.requestAdditionalEvidenceResult.setText(message);
        binding.requestAdditionalEvidenceResult.setTextColor(
                requireContext().getColor(error ? R.color.error : R.color.success));
        binding.requestAdditionalEvidenceResult.setVisibility(View.VISIBLE);
    }

    private void loadMyMatchRecords(int requestGeneration, MatchListCallback callback) {
        Task<DataSnapshot> userMatches = repository.getMyMatches(currentUid);
        userMatches.addOnCompleteListener(result -> {
            if (!isCurrent(requestGeneration)) return;
            if (!result.isSuccessful() || result.getResult() == null) {
                showError(AuthErrorMessages.fromDatabase(
                        result.getException(), "userMatches/" + currentUid), true);
                return;
            }
            List<String> ids = matchIds(result.getResult());
            if (ids.isEmpty()) {
                callback.onLoaded(Collections.emptyList());
                return;
            }
            List<Task<DataSnapshot>> tasks = new ArrayList<>();
            for (String id : ids) tasks.add(repository.getMatch(id));
            Tasks.whenAll(tasks).addOnCompleteListener(matchResult -> {
                if (!isCurrent(requestGeneration)) return;
                if (!matchResult.isSuccessful()) {
                    showError(AuthErrorMessages.fromDatabase(
                            matchResult.getException(), "itemMatches from userMatches"), true);
                    return;
                }
                List<MatchRecord> records = new ArrayList<>();
                for (int index = 0; index < tasks.size(); index++) {
                    MatchRecord record = matchRecord(ids.get(index), tasks.get(index).getResult());
                    if (record != null) records.add(record);
                }
                callback.onLoaded(records);
            });
        });
    }

    private void loadMatchForCurrentUser(
            String requestedMatchId,
            int requestGeneration,
            MatchCallback callback
    ) {
        repository.getMyMatches(currentUid).addOnCompleteListener(userMatches -> {
            if (!isCurrent(requestGeneration)) return;
            if (!userMatches.isSuccessful() || userMatches.getResult() == null) {
                showError(AuthErrorMessages.fromDatabase(
                        userMatches.getException(), "userMatches/" + currentUid), true);
                return;
            }
            Boolean linked = userMatches.getResult().child(requestedMatchId).getValue(Boolean.class);
            if (!Boolean.TRUE.equals(linked)) {
                showError(getString(R.string.lost_found_match_not_available), false);
                return;
            }
            repository.getMatch(requestedMatchId).addOnCompleteListener(result -> {
                if (!isCurrent(requestGeneration)) return;
                if (!result.isSuccessful() || result.getResult() == null) {
                    showError(AuthErrorMessages.fromDatabase(
                            result.getException(), "itemMatches/" + requestedMatchId), true);
                    return;
                }
                MatchRecord record = matchRecord(requestedMatchId, result.getResult());
                if (record == null) {
                    showError(getString(R.string.lost_found_match_not_available), false);
                    return;
                }
                callback.onLoaded(record);
            });
        });
    }

    private void loadCatalogs(int requestGeneration, Runnable onLoaded) {
        Task<DataSnapshot> categories = repository.getItemCategories();
        Task<DataSnapshot> locations = repository.getLocations();
        Tasks.whenAll(categories, locations).addOnCompleteListener(result -> {
            if (!isCurrent(requestGeneration)) return;
            if (!result.isSuccessful()) {
                showError(AuthErrorMessages.fromDatabase(
                        result.getException(), "itemCategories and locations"), true);
                return;
            }
            mapCatalogs(categories.getResult(), locations.getResult());
            onLoaded.run();
        });
    }

    private void mapCatalogs(DataSnapshot categories, DataSnapshot locations) {
        categoryNames.clear();
        locationNames.clear();
        for (DataSnapshot child : categories.getChildren()) {
            Category category = child.getValue(Category.class);
            if (category == null || isBlank(category.getName())) continue;
            String id = isBlank(category.getCategoryId()) ? child.getKey() : category.getCategoryId();
            if (!isBlank(id)) categoryNames.put(id, category.getName().trim());
        }
        for (DataSnapshot child : locations.getChildren()) {
            Location location = child.getValue(Location.class);
            if (location == null) continue;
            String id = isBlank(location.getLocationId()) ? child.getKey() : location.getLocationId();
            String label = locationLabel(location);
            if (!isBlank(id) && !isBlank(label)) locationNames.put(id, label);
        }
    }

    private void loadPhoto(
            String kind,
            LostFoundItem item,
            ImageView imageView,
            int requestGeneration
    ) {
        imageView.setImageResource(R.drawable.ic_item_category);
        imageView.setContentDescription(getString(R.string.lost_found_category_icon));
        imageView.setOnClickListener(null);
        if (!canViewPhoto(item)) return;
        String path = "images/" + kind + "/" + item.getItemId();
        repository.getImage(kind, item.getItemId()).addOnCompleteListener(task -> {
            if (!isCurrent(requestGeneration)) return;
            if (!task.isSuccessful() || task.getResult() == null) {
                if (task.getException() != null) {
                    Log.e(TAG, "Photo read failed at " + path, task.getException());
                }
                return;
            }
            String encoded = task.getResult().child("data").getValue(String.class);
            if (isBlank(encoded)) return;
            try {
                byte[] bytes = Base64.decode(encoded, Base64.DEFAULT);
                Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                if (bitmap == null) {
                    Log.e(TAG, "Photo payload could not be decoded at " + path);
                    return;
                }
                imageView.setImageBitmap(bitmap);
                imageView.setContentDescription(getString(R.string.lost_found_item_photo));
                imageView.setClickable(true);
                imageView.setFocusable(true);
                imageView.setOnClickListener(ignored -> showFullScreenPhoto(bitmap));
            } catch (IllegalArgumentException error) {
                Log.e(TAG, "Invalid Base64 photo at " + path, error);
            }
        });
    }

    private boolean canViewPhoto(LostFoundItem item) {
        String categoryId = item.getItemCategory();
        String categoryName = categoryNames.get(categoryId);
        boolean privateCategory = "cat_lf_documents".equals(categoryId)
                || "cat_lf_wallets".equals(categoryId)
                || "cat_lf_accessories".equals(categoryId)
                || "Identity Cards".equalsIgnoreCase(categoryId)
                || "Wallets".equalsIgnoreCase(categoryId)
                || "ID Cards & Documents".equalsIgnoreCase(categoryId)
                || "Wallets, Keys & Accessories".equalsIgnoreCase(categoryId)
                || "Identity Cards".equalsIgnoreCase(categoryName)
                || "Wallets".equalsIgnoreCase(categoryName)
                || "ID Cards & Documents".equalsIgnoreCase(categoryName)
                || "Wallets, Keys & Accessories".equalsIgnoreCase(categoryName);
        if (!privateCategory) return true;
        User user = UserSession.getCurrentUser();
        return user != null && (User.ROLE_ADMIN.equals(user.getRole())
                || user.getUid().equals(item.getReporterId()));
    }

    private void showFullScreenPhoto(Bitmap bitmap) {
        if (!isAdded()) return;
        Dialog dialog = new Dialog(
                requireContext(), android.R.style.Theme_Black_NoTitleBar_Fullscreen);
        ImageView image = new ImageView(requireContext());
        image.setImageBitmap(bitmap);
        image.setScaleType(ImageView.ScaleType.FIT_CENTER);
        image.setContentDescription(getString(R.string.lost_found_item_photo));
        image.setOnClickListener(ignored -> dialog.dismiss());
        photoDialog = dialog;
        dialog.setContentView(image);
        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setLayout(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        }
    }

    private void openRow(SectionRow row) {
        Bundle arguments = new Bundle();
        if (screen == SCREEN_MATCHES) {
            arguments.putString(LostFoundArguments.MATCH_ID, row.id);
            NavHostFragment.findNavController(this).navigate(
                    R.id.action_lostFoundPossibleMatches_to_lostFoundMatchDetails, arguments);
        } else if (screen == SCREEN_REQUESTS) {
            arguments.putString(LostFoundArguments.FOUND_ITEM_ID, row.foundItemId);
            arguments.putString(LostFoundArguments.REQUESTER_UID, row.requesterUid);
            arguments.putString(
                    LostFoundArguments.VERIFICATION_REQUEST_ID, row.requestId);
            NavHostFragment.findNavController(this).navigate(
                    R.id.action_lostFoundVerificationRequests_to_lostFoundRequestDetails,
                    arguments);
        }
    }

    private void showLoading() {
        generation++;
        binding.sectionProgress.setVisibility(View.VISIBLE);
        binding.sectionError.setVisibility(View.GONE);
        binding.sectionRetry.setVisibility(View.GONE);
        setPanelsGone();
    }

    private void showRows(List<SectionRow> rows) {
        if (binding == null) return;
        binding.sectionProgress.setVisibility(View.GONE);
        binding.sectionListContent.setVisibility(View.VISIBLE);
        binding.sectionEmpty.setVisibility(View.GONE);
        binding.sectionRows.setVisibility(View.VISIBLE);
        adapter.submitList(rows);
    }

    private void showEmptyList(String message, boolean showRetry) {
        if (binding == null) return;
        binding.sectionProgress.setVisibility(View.GONE);
        binding.sectionListContent.setVisibility(View.VISIBLE);
        binding.sectionRows.setVisibility(View.GONE);
        binding.sectionEmpty.setText(message);
        binding.sectionEmpty.setVisibility(View.VISIBLE);
        binding.sectionRetry.setVisibility(showRetry ? View.VISIBLE : View.GONE);
        adapter.submitList(Collections.emptyList());
    }

    private void showError(String message, boolean allowRetry) {
        if (binding == null) return;
        binding.sectionProgress.setVisibility(View.GONE);
        setPanelsGone();
        binding.sectionError.setText(message);
        binding.sectionError.setVisibility(View.VISIBLE);
        binding.sectionRetry.setVisibility(allowRetry ? View.VISIBLE : View.GONE);
    }

    private void setPanelsGone() {
        binding.sectionListContent.setVisibility(View.GONE);
        binding.matchDetailContent.setVisibility(View.GONE);
        binding.claimFormContent.setVisibility(View.GONE);
        binding.requestDetailContent.setVisibility(View.GONE);
    }

    private boolean isCurrent(int requestGeneration) {
        return isAdded() && binding != null && generation == requestGeneration;
    }

    private void showItemDetailsPanel(View panel) {
        if (binding == null) return;
        binding.sectionProgress.setVisibility(View.GONE);
        binding.sectionError.setVisibility(View.GONE);
        binding.sectionRetry.setVisibility(View.GONE);
        setPanelsGone();
        panel.setVisibility(View.VISIBLE);
    }

    private static List<String> matchIds(DataSnapshot snapshot) {
        List<String> ids = new ArrayList<>();
        for (DataSnapshot child : snapshot.getChildren()) {
            if (Boolean.TRUE.equals(child.getValue(Boolean.class)) && child.getKey() != null) {
                ids.add(child.getKey());
            }
        }
        return ids;
    }

    @Nullable
    private static MatchRecord matchRecord(String key, @Nullable DataSnapshot snapshot) {
        if (snapshot == null || !snapshot.exists()) return null;
        String id = snapshot.child("matchId").getValue(String.class);
        String lostId = snapshot.child("lostItemId").getValue(String.class);
        String foundId = snapshot.child("foundItemId").getValue(String.class);
        String status = snapshot.child("status").getValue(String.class);
        if (isBlank(lostId) || isBlank(foundId)
                || !("possible".equals(status) || "under_review".equals(status)
                        || "verified".equals(status))) return null;
        Object scoreValue = snapshot.child("score").getValue();
        Integer score = scoreValue instanceof Number
                ? ((Number) scoreValue).intValue() : null;
        List<String> reasons = new ArrayList<>();
        DataSnapshot reasonSnapshot = snapshot.child("reasons");
        for (String reasonKey : new String[] {
                "category", "name", "description", "location", "time"
        }) {
            String reason = reasonSnapshot.child(reasonKey).getValue(String.class);
            if (!isBlank(reason)) reasons.add(reason);
        }
        return new MatchRecord(
                isBlank(id) ? key : id, lostId, foundId, status, score,
                android.text.TextUtils.join("\n• ", reasons));
    }

    private String itemMeta(LostFoundItem item) {
        String category = categoryNames.get(item.getItemCategory());
        String location = locationNames.get(item.getLocationId());
        String date = eventTime(item) <= 0
                ? getString(R.string.value_unavailable)
                : formatDate(eventTime(item));
        return getString(
                R.string.lost_found_section_meta,
                isBlank(category) ? getString(R.string.lost_found_category_unavailable) : category,
                isBlank(location) ? getString(R.string.lost_found_location_unavailable) : location,
                date);
    }

    private String displayName(LostFoundItem item) {
        return isBlank(item.getName())
                ? getString(R.string.value_unavailable) : item.getName().trim();
    }

    private String displayDescription(LostFoundItem item) {
        return isBlank(item.getDescription())
                ? getString(R.string.value_unavailable) : item.getDescription().trim();
    }

    private String matchStatusLabel(@Nullable String status) {
        if ("possible".equals(status)) return getString(R.string.lost_found_match_possible);
        if ("under_review".equals(status)) return getString(R.string.lost_found_match_under_review);
        if ("verified".equals(status)) return getString(R.string.lost_found_match_verified);
        if ("rejected".equals(status)) return getString(R.string.lost_found_match_rejected);
        if ("returned".equals(status)) return getString(R.string.lost_found_match_returned);
        return isBlank(status) ? getString(R.string.lost_found_status_unknown_value) : status;
    }

    private String requestStatusLabel(@Nullable String status) {
        if ("pending".equals(status)) return getString(R.string.lost_found_request_pending);
        if ("responded".equals(status)) {
            return getString(R.string.lost_found_request_responded);
        }
        if ("closed".equals(status)) return getString(R.string.lost_found_request_closed);
        if ("more_evidence".equals(status)) {
            return getString(R.string.lost_found_request_more_evidence);
        }
        if ("approved".equals(status)) return getString(R.string.lost_found_request_approved);
        if ("rejected".equals(status)) return getString(R.string.lost_found_request_rejected);
        return isBlank(status) ? getString(R.string.lost_found_status_unknown_value) : status;
    }

    private static String locationLabel(Location location) {
        List<String> parts = new ArrayList<>();
        addPart(parts, location.getBuilding());
        addPart(parts, location.getFloor());
        addPart(parts, location.getRoom());
        if (parts.isEmpty()) addPart(parts, location.getDescription());
        return parts.isEmpty() ? null : android.text.TextUtils.join(", ", parts);
    }

    private static void addPart(List<String> parts, @Nullable String value) {
        if (value != null && !value.trim().isEmpty()) parts.add(value.trim());
    }

    private static long eventTime(LostFoundItem item) {
        if (item.getLostAt() != null) return item.getLostAt();
        if (item.getFoundAt() != null) return item.getFoundAt();
        return item.getCreatedAt();
    }

    private static long valueLong(DataSnapshot snapshot) {
        Long value = snapshot.getValue(Long.class);
        return value == null ? 0 : value;
    }

    private String formatDate(long time) {
        return DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                .format(time);
    }

    private static boolean isBlank(@Nullable String value) {
        return value == null || value.trim().isEmpty();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        if (binding != null && binding.claimEvidence.getText() != null) {
            outState.putString(STATE_EVIDENCE, binding.claimEvidence.getText().toString());
            outState.putString(STATE_CLAIM_WHY, binding.claimWhy.getText() == null
                    ? "" : binding.claimWhy.getText().toString());
            outState.putString(STATE_CLAIM_BRAND, binding.claimBrandModel.getText() == null
                    ? "" : binding.claimBrandModel.getText().toString());
            outState.putString(STATE_CLAIM_COLOUR, binding.claimColour.getText() == null
                    ? "" : binding.claimColour.getText().toString());
            outState.putString(STATE_CLAIM_MARKS, binding.claimUniqueMarks.getText() == null
                    ? "" : binding.claimUniqueMarks.getText().toString());
            outState.putString(STATE_LOST_ITEM_ID, selectedLostItemId);
        }
        super.onSaveInstanceState(outState);
    }

    @Override
    public void onDestroyView() {
        generation++;
        if (photoDialog != null && photoDialog.isShowing()) photoDialog.dismiss();
        photoDialog = null;
        claimSubmissionInFlight = false;
        if (binding != null) binding.sectionRows.setAdapter(null);
        adapter = null;
        claimLostReportAdapter = null;
        binding = null;
        super.onDestroyView();
    }

    private interface MatchListCallback {
        void onLoaded(@NonNull List<MatchRecord> records);
    }

    private interface MatchCallback {
        void onLoaded(@NonNull MatchRecord match);
    }

    private static final class MatchRecord {
        private final String matchId;
        private final String lostItemId;
        private final String foundItemId;
        @Nullable private final String status;
        @Nullable private final Integer score;
        @Nullable private final String reasons;

        private MatchRecord(
                String matchId,
                String lostItemId,
                String foundItemId,
                @Nullable String status,
                @Nullable Integer score,
                @Nullable String reasons
        ) {
            this.matchId = matchId;
            this.lostItemId = lostItemId;
            this.foundItemId = foundItemId;
            this.status = status;
            this.score = score;
            this.reasons = reasons;
        }
    }

    private static final class RequestRowData {
        @Nullable private final String requestId;
        private final String foundItemId;
        @Nullable private final String message;
        private final String status;
        private final long createdAt;

        private RequestRowData(
                @Nullable String requestId,
                String foundItemId,
                @Nullable String message,
                String status,
                long createdAt
        ) {
            this.requestId = requestId;
            this.foundItemId = foundItemId;
            this.message = message;
            this.status = status;
            this.createdAt = createdAt;
        }
    }

    private static final class ClaimLostReportOption {
        private final String id;
        private final String label;

        private ClaimLostReportOption(String id, String label) {
            this.id = id;
            this.label = label;
        }

        @Override
        public String toString() {
            return label;
        }
    }
}
