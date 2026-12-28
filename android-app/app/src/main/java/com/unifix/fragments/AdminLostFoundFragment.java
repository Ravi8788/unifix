package com.unifix.fragments;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.InputType;
import android.text.InputFilter;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.widget.ArrayAdapter;
import android.util.Base64;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseReference;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;
import com.unifix.R;
import com.unifix.adapters.LostFoundSectionAdapter;
import com.unifix.adapters.LostFoundSectionAdapter.SectionRow;
import com.unifix.databinding.FragmentAdminLostFoundBinding;
import com.unifix.models.Category;
import com.unifix.models.Location;
import com.unifix.models.LostFoundItem;
import com.unifix.models.User;
import com.unifix.repositories.LostFoundAdminRepository;
import com.unifix.repositories.LostFoundRepository;
import com.unifix.services.AuthErrorMessages;
import com.unifix.services.AuthNavigator;
import com.unifix.services.FirebaseServices;
import com.unifix.services.UserSession;
import com.unifix.utils.LostFoundMatcher;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class AdminLostFoundFragment extends Fragment {
    private static final int TAB_LOST = 0;
    private static final int TAB_FOUND = 1;
    private static final int TAB_MATCHES = 2;
    private static final int TAB_CLAIMS = 3;
    private static final int TAB_SETTINGS = 4;
    private static final String TAG = "AdminLostFound";

    private FragmentAdminLostFoundBinding binding;
    private final LostFoundAdminRepository repository = new LostFoundAdminRepository();
    private final LostFoundRepository catalogRepository = new LostFoundRepository();
    private LostFoundSectionAdapter adapter;
    private final Map<String, String> categoryNames = new HashMap<>();
    private final Map<String, String> locationNames = new HashMap<>();
    private final Map<String, LostFoundItem> foundById = new HashMap<>();
    private final Map<String, LostFoundItem> lostById = new HashMap<>();
    private final Map<String, DataSnapshot> existingMatchesById = new HashMap<>();
    private final List<LostFoundItem> foundItems = new ArrayList<>();
    private final List<LostFoundItem> lostItems = new ArrayList<>();
    private final List<MatchCandidate> candidates = new ArrayList<>();
    private final List<AdminClaim> claims = new ArrayList<>();
    private final List<SectionRow> allRows = new ArrayList<>();
    private Query lostItemsQuery;
    private Query foundItemsQuery;
    private Query matchesQuery;
    private DatabaseReference appConfigReference;
    private ValueEventListener lostItemsListener;
    private ValueEventListener foundItemsListener;
    private ValueEventListener matchesListener;
    private ValueEventListener appConfigListener;
    private String adminUid;
    private String searchText = "";
    private String claimStatusFilter = "";
    private int matchThreshold = 50;
    private int selectedTab = TAB_FOUND;
    private boolean adminActionInProgress;

    public AdminLostFoundFragment() {
        super(R.layout.fragment_admin_lost_found);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentAdminLostFoundBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        User user = UserSession.getCurrentUser();
        if (user == null || !User.ROLE_ADMIN.equals(user.getRole()) || !user.getIsActive()) {
            AuthNavigator.openLogin(this, getString(R.string.staff_admin_required));
            return;
        }
        adminUid = user.getUid();
        binding.toolbar.getRoot().setTitle(R.string.admin_lost_found_title);
        binding.toolbar.getRoot().setNavigationIcon(R.drawable.ic_arrow_back);
        binding.toolbar.getRoot().setNavigationOnClickListener(
                ignored -> NavHostFragment.findNavController(this).navigateUp());
        binding.toolbar.getRoot().setOnMenuItemClickListener(item -> {
            if (item.getItemId() == R.id.action_notifications) {
                NavHostFragment.findNavController(this).navigate(R.id.adminNotifications);
                return true;
            }
            return false;
        });
        binding.adminLfList.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new LostFoundSectionAdapter(this::openRow);
        binding.adminLfList.setAdapter(adapter);
        String[] claimFilterLabels = {
                getString(R.string.admin_lf_claim_filter_all),
                getString(R.string.admin_lf_claim_filter_pending),
                getString(R.string.admin_lf_claim_filter_more_evidence),
                getString(R.string.admin_lf_claim_filter_approved),
                getString(R.string.admin_lf_claim_filter_rejected),
                getString(R.string.admin_lf_claim_filter_completed)
        };
        String[] claimFilterStatuses = {
                "", "pending", "more_evidence", "approved", "rejected", "completed"
        };
        binding.adminLfClaimFilter.setAdapter(new ArrayAdapter<>(
                requireContext(), R.layout.item_lost_found_dropdown, claimFilterLabels));
        binding.adminLfClaimFilter.setText(claimFilterLabels[0], false);
        binding.adminLfClaimFilter.setOnItemClickListener((parent, selected, position, id) -> {
            claimStatusFilter = claimFilterStatuses[position];
            if (selectedTab == TAB_CLAIMS) loadClaims();
        });
        binding.adminLfTabs.addTab(binding.adminLfTabs.newTab()
                .setText(R.string.admin_lf_lost_tab));
        binding.adminLfTabs.addTab(binding.adminLfTabs.newTab()
                .setText(R.string.admin_lf_found_tab));
        binding.adminLfTabs.addTab(binding.adminLfTabs.newTab()
                .setText(R.string.admin_lf_matches_tab));
        binding.adminLfTabs.addTab(binding.adminLfTabs.newTab()
                .setText(R.string.admin_lf_claims_tab));
        binding.adminLfTabs.addTab(binding.adminLfTabs.newTab()
                .setText(R.string.admin_lf_settings_tab));
        binding.adminLfTabs.addOnTabSelectedListener(new com.google.android.material.tabs.TabLayout
                .OnTabSelectedListener() {
            @Override
            public void onTabSelected(com.google.android.material.tabs.TabLayout.Tab tab) {
                selectedTab = tab.getPosition();
                searchText = "";
                binding.adminLfSearch.setText("");
                loadSelectedTab();
            }

            @Override
            public void onTabUnselected(com.google.android.material.tabs.TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(com.google.android.material.tabs.TabLayout.Tab tab) {
                loadSelectedTab();
            }
        });
        binding.adminLfTabs.selectTab(binding.adminLfTabs.getTabAt(TAB_FOUND));
        binding.adminLfSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence value, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence value, int start, int before, int count) {
                searchText = value == null ? "" : value.toString().trim();
                renderRows();
            }

            @Override
            public void afterTextChanged(Editable value) {
            }
        });
        binding.adminLfRetry.setOnClickListener(ignored -> loadSelectedTab());
        binding.adminLfRefreshMatches.setOnClickListener(ignored -> loadMatches());
        binding.adminLfSaveSettings.setOnClickListener(ignored -> saveSettings());
        startRealtimeReportListeners();
        startAppConfigListener();
    }

    private void startRealtimeReportListeners() {
        lostItemsQuery = repository.observeLostItems();
        foundItemsQuery = repository.observeFoundItems();
        matchesQuery = repository.observeMatches();
        lostItemsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isCurrentView()) return;
                lostItems.clear();
                lostById.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    LostFoundItem item = LostFoundRepository.mapItem(child, false);
                    if (item != null) {
                        lostItems.add(item);
                        lostById.put(item.getItemId(), item);
                    }
                }
                refreshRealtimeItems(TAB_LOST);
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (isCurrentView()) {
                    showError(error.toException(), "lostItems bounded admin query");
                }
            }
        };
        foundItemsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isCurrentView()) return;
                foundItems.clear();
                foundById.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    LostFoundItem item = LostFoundRepository.mapItem(child, true);
                    if (item != null) {
                        foundItems.add(item);
                        foundById.put(item.getItemId(), item);
                    }
                }
                refreshRealtimeItems(TAB_FOUND);
                if (selectedTab == TAB_CLAIMS) loadClaims();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (isCurrentView()) {
                    showError(error.toException(), "foundItems bounded admin query");
                }
            }
        };
        matchesListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (isCurrentView() && selectedTab == TAB_MATCHES) loadMatches();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (isCurrentView()) {
                    showError(error.toException(), "itemMatches bounded admin query");
                }
            }
        };
        lostItemsQuery.addValueEventListener(lostItemsListener);
        foundItemsQuery.addValueEventListener(foundItemsListener);
        matchesQuery.addValueEventListener(matchesListener);
    }

    private void startAppConfigListener() {
        appConfigReference = FirebaseServices.database().getReference("settings/appConfig");
        appConfigListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isCurrentView()) return;
                if (!snapshot.exists()) {
                    matchThreshold = 50;
                    return;
                }
                Object value = snapshot.child("lostFoundMatchThreshold").getValue();
                if (!(value instanceof Number)) {
                    showError(new IllegalArgumentException(
                            "Invalid settings/appConfig/lostFoundMatchThreshold."),
                            "settings/appConfig/lostFoundMatchThreshold");
                    return;
                }
                Number threshold = (Number) value;
                int parsedThreshold = threshold.intValue();
                if (parsedThreshold != threshold.doubleValue()
                        || parsedThreshold < 10 || parsedThreshold > 100) {
                    showError(new IllegalArgumentException(
                            "Invalid settings/appConfig/lostFoundMatchThreshold."),
                            "settings/appConfig/lostFoundMatchThreshold");
                    return;
                }
                matchThreshold = parsedThreshold;
                if (selectedTab == TAB_MATCHES) loadMatches();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (isCurrentView()) {
                    showError(error.toException(), "settings/appConfig/lostFoundMatchThreshold");
                }
            }
        };
        appConfigReference.addValueEventListener(appConfigListener);
    }

    private void refreshRealtimeItems(int tab) {
        if (selectedTab == TAB_MATCHES) {
            loadMatches();
            return;
        }
        if (selectedTab != tab) return;
        loadCatalogLabels(() -> {
            allRows.clear();
            if (tab == TAB_LOST) {
                for (LostFoundItem item : lostItems) allRows.add(lostRow(item));
            } else {
                for (LostFoundItem item : foundItems) allRows.add(foundRow(item));
            }
            finishRows();
        });
    }

    private void loadSelectedTab() {
        if (binding == null) return;
        clearError();
        binding.adminLfRefreshMatches.setVisibility(
                selectedTab == TAB_MATCHES ? View.VISIBLE : View.GONE);
        binding.adminLfClaimFilterLayout.setVisibility(
                selectedTab == TAB_CLAIMS ? View.VISIBLE : View.GONE);
        binding.adminLfProgress.setVisibility(View.VISIBLE);
        binding.adminLfSearchLayout.setVisibility(
                selectedTab == TAB_SETTINGS ? View.GONE : View.VISIBLE);
        binding.adminLfList.setVisibility(selectedTab == TAB_SETTINGS ? View.GONE : View.VISIBLE);
        binding.adminLfSettingsPanel.setVisibility(
                selectedTab == TAB_SETTINGS ? View.VISIBLE : View.GONE);
        if (selectedTab == TAB_LOST) {
            loadLostItems();
        } else if (selectedTab == TAB_FOUND) {
            loadFoundItems();
        } else if (selectedTab == TAB_MATCHES) {
            loadMatches();
        } else if (selectedTab == TAB_CLAIMS) {
            loadClaims();
        } else {
            loadSettings();
        }
    }

    private void loadLostItems() {
        repository.getLostItems().addOnCompleteListener(requireActivity(), result -> {
            if (!isCurrentView()) return;
            if (!result.isSuccessful() || result.getResult() == null) {
                showError(result.getException(), "lostItems bounded admin query");
                return;
            }
            lostItems.clear();
            for (DataSnapshot child : result.getResult().getChildren()) {
                LostFoundItem item = LostFoundRepository.mapItem(child, false);
                if (item != null) lostItems.add(item);
            }
            loadCatalogLabels(() -> {
                allRows.clear();
                for (LostFoundItem item : lostItems) allRows.add(lostRow(item));
                finishRows();
            });
        });
    }

    private void loadFoundItems() {
        repository.getFoundItems().addOnCompleteListener(requireActivity(), result -> {
            if (!isCurrentView()) return;
            if (!result.isSuccessful() || result.getResult() == null) {
                showError(result.getException(), "foundItems bounded admin query");
                return;
            }
            foundItems.clear();
            foundById.clear();
            for (DataSnapshot child : result.getResult().getChildren()) {
                LostFoundItem item = LostFoundRepository.mapItem(child, true);
                if (item != null) {
                    foundItems.add(item);
                    foundById.put(item.getItemId(), item);
                }
            }
            loadCatalogLabels(() -> {
                allRows.clear();
                for (LostFoundItem item : foundItems) allRows.add(foundRow(item));
                finishRows();
            });
        });
    }

    private void loadMatches() {
        Task<DataSnapshot> lostTask = repository.getLostItems();
        Task<DataSnapshot> foundTask = repository.getFoundItems();
        Task<DataSnapshot> matchTask = repository.getMatches();
        Tasks.whenAll(lostTask, foundTask, matchTask)
                .addOnCompleteListener(requireActivity(), result -> {
                    if (!isCurrentView()) return;
                    if (!result.isSuccessful()) {
                        showError(result.getException(),
                                "lostItems/foundItems/itemMatches bounded admin queries");
                        return;
                    }
                    lostItems.clear();
                    lostById.clear();
                    foundItems.clear();
                    foundById.clear();
                    existingMatchesById.clear();
                    for (DataSnapshot child : lostTask.getResult().getChildren()) {
                        LostFoundItem item = LostFoundRepository.mapItem(child, false);
                        if (item != null) {
                            lostItems.add(item);
                            lostById.put(item.getItemId(), item);
                        }
                    }
                    for (DataSnapshot child : foundTask.getResult().getChildren()) {
                        LostFoundItem item = LostFoundRepository.mapItem(child, true);
                        if (item != null) {
                            foundItems.add(item);
                            foundById.put(item.getItemId(), item);
                        }
                    }
                    Set<String> existing = new HashSet<>();
                    for (DataSnapshot child : matchTask.getResult().getChildren()) {
                        String lostId = child.child("lostItemId").getValue(String.class);
                        String foundId = child.child("foundItemId").getValue(String.class);
                        if (lostId != null && foundId != null) {
                            existing.add(lostId + "_" + foundId);
                            existingMatchesById.put(lostId + "_" + foundId, child);
                        }
                    }
                    loadCatalogLabels(() -> buildCandidates(existing));
                });
    }

    private void buildCandidates(Set<String> existing) {
        candidates.clear();
        allRows.clear();
        for (LostFoundItem lost : lostItems) {
            if (!LostFoundItem.STATUS_OPEN.equals(lost.getStatus())) continue;
            for (LostFoundItem found : foundItems) {
                if (!LostFoundItem.STATUS_OPEN.equals(found.getStatus())
                        || !"received".equals(found.getCustodyStatus())) continue;
                String matchId = lost.getItemId() + "_" + found.getItemId();
                if (existing.contains(matchId)) continue;
                LostFoundMatcher.MatchScore score = LostFoundMatcher.score(lost, found);
                if (!LostFoundMatcher.meetsThreshold(score, matchThreshold)) continue;
                MatchCandidate candidate = new MatchCandidate(lost, found, score);
                candidates.add(candidate);
                allRows.add(new SectionRow(
                        matchId,
                        displayName(lost) + " ↔ " + displayName(found),
                        getString(R.string.admin_lf_match_candidate_score,
                                score.getScore(),
                                android.text.TextUtils.join("; ", score.getReasons().values())),
                        getString(R.string.admin_lf_confirm_match),
                        found.getItemId(),
                        lost.getReporterId()));
            }
        }
        for (DataSnapshot match : existingMatchesById.values()) {
            String matchId = match.getKey();
            if (isBlank(matchId)) continue;
            LostFoundItem lost = lostById.get(value(match, "lostItemId"));
            LostFoundItem found = foundById.get(value(match, "foundItemId"));
            String lostName = lost == null
                    ? value(match, "lostItemId") : displayName(lost);
            String foundName = found == null
                    ? value(match, "foundItemId") : displayName(found);
            Object scoreValue = match.child("score").getValue();
            String scoreLabel = scoreValue instanceof Number
                    ? getString(R.string.admin_lf_match_score, ((Number) scoreValue).intValue())
                    : getString(R.string.admin_lf_match_score_unavailable);
            refreshPossibleMatchScore(match, lost, found);
            allRows.add(new SectionRow(matchId, lostName + " ↔ " + foundName,
                    getString(R.string.admin_lf_match_status,
                            matchStatusLabel(value(match, "status")),
                            matchId + " · " + scoreLabel),
                    getString(R.string.admin_lf_review_match), matchId,
                    found == null ? "" : found.getReporterId()));
        }
        finishRows();
    }

    private void refreshPossibleMatchScore(
            DataSnapshot match,
            LostFoundItem lost,
            LostFoundItem found
    ) {
        if (lost == null || found == null
                || !"possible".equals(value(match, "status"))
                || !LostFoundItem.STATUS_OPEN.equals(lost.getStatus())
                || !LostFoundItem.STATUS_OPEN.equals(found.getStatus())
                || !"received".equals(found.getCustodyStatus())) return;
        LostFoundMatcher.MatchScore score = LostFoundMatcher.score(lost, found);
        if (!LostFoundMatcher.meetsThreshold(score, matchThreshold)) return;
        repository.updatePossibleMatchScore(
                match.getKey(), score.getScore(), score.getReasons())
                .addOnFailureListener(error -> {
                    if (isCurrentView()) showError(error, "itemMatches/" + match.getKey()
                            + " match score refresh");
                });
    }

    private void loadClaims() {
        repository.getFoundItems().addOnCompleteListener(requireActivity(), foundResult -> {
            if (!isCurrentView()) return;
            if (!foundResult.isSuccessful() || foundResult.getResult() == null) {
                showError(foundResult.getException(), "foundItems bounded admin query");
                return;
            }
            foundItems.clear();
            foundById.clear();
            List<Task<DataSnapshot>> tasks = new ArrayList<>();
            List<LostFoundItem> queriedItems = new ArrayList<>();
            for (DataSnapshot child : foundResult.getResult().getChildren()) {
                LostFoundItem item = LostFoundRepository.mapItem(child, true);
                if (item == null) continue;
                queriedItems.add(item);
                tasks.add(repository.getClaims(item.getItemId()));
            }
            Tasks.whenAll(tasks).addOnCompleteListener(requireActivity(), claimsResult -> {
                if (!isCurrentView()) return;
                if (!claimsResult.isSuccessful()) {
                    showError(claimsResult.getException(),
                            "claims/{foundItemId} admin list");
                    return;
                }
                claims.clear();
                foundItems.addAll(queriedItems);
                foundById.clear();
                for (LostFoundItem item : foundItems) foundById.put(item.getItemId(), item);
                for (int index = 0; index < tasks.size(); index++) {
                    LostFoundItem item = queriedItems.get(index);
                    for (DataSnapshot child : tasks.get(index).getResult().getChildren()) {
                        AdminClaim claim = mapClaim(item, child);
                        if (claim != null) claims.add(claim);
                    }
                }
                loadCatalogLabels(() -> {
                    allRows.clear();
                    for (AdminClaim claim : claims) {
                        if (!claimStatusFilter.isEmpty()
                                && !claimStatusFilter.equals(claim.status)) continue;
                        allRows.add(new SectionRow(
                                claim.key(),
                                displayName(claim.item),
                                labelOr(claim.item.getReference(), "") + " · "
                                        + getString(R.string.admin_lf_claimant, claim.claimantUid),
                                claim.statusLabel(),
                                claim.item.getItemId(),
                                claim.claimantUid));
                    }
                    finishRows();
                });
            });
        });
    }

    private void loadSettings() {
        Task<DataSnapshot> officeSettingsTask = repository.getSettings();
        Task<DataSnapshot> appConfigTask =
                FirebaseServices.database().getReference("settings/appConfig").get();
        Tasks.whenAll(officeSettingsTask, appConfigTask)
                .addOnCompleteListener(requireActivity(), result -> {
            if (!isCurrentView()) return;
            if (!result.isSuccessful()) {
                showError(result.getException(), "settings/lostFound and settings/appConfig");
                return;
            }
            DataSnapshot settings = officeSettingsTask.getResult();
            DataSnapshot appConfig = appConfigTask.getResult();
            if (settings == null || appConfig == null) {
                showError(new IllegalStateException("Settings are unavailable."),
                        "settings/lostFound and settings/appConfig");
                return;
            }
            binding.adminLfCampusName.setText(value(appConfig, "campusName"));
            binding.adminLfCampusAddress.setText(value(appConfig, "campusAddress"));
            binding.adminLfOfficeHours.setText(value(appConfig, "officeHours"));
            String prefix = value(appConfig, "referencePrefix");
            binding.adminLfReferencePrefix.setText(isBlank(prefix) ? "UF" : prefix);
            Long threshold = appConfig.child("lostFoundMatchThreshold").getValue(Long.class);
            binding.adminLfMatchThreshold.setText(
                    String.valueOf(threshold == null ? 50 : threshold));
            binding.adminLfOfficeName.setText(value(settings, "officeName"));
            binding.adminLfOfficeLocation.setText(value(settings, "officeLocation"));
            binding.adminLfHandoverInstructions.setText(value(settings, "handoverInstructions"));
            binding.adminLfCollectionInstructions.setText(
                    value(settings, "collectionInstructions"));
            binding.adminLfProgress.setVisibility(View.GONE);
        });
    }

    private void loadCatalogLabels(Runnable onLoaded) {
        Task<DataSnapshot> categories = catalogRepository.getItemCategories();
        Task<DataSnapshot> locations = catalogRepository.getLocations();
        Tasks.whenAll(categories, locations).addOnCompleteListener(requireActivity(), result -> {
            if (!isCurrentView()) return;
            if (!result.isSuccessful()) {
                showError(result.getException(), "itemCategories and locations");
                return;
            }
            categoryNames.clear();
            locationNames.clear();
            for (DataSnapshot child : categories.getResult().getChildren()) {
                Category category = child.getValue(Category.class);
                if (category != null && !isBlank(category.getName())) {
                    String id = isBlank(category.getCategoryId())
                            ? child.getKey() : category.getCategoryId();
                    if (!isBlank(id)) categoryNames.put(id, category.getName());
                }
            }
            for (DataSnapshot child : locations.getResult().getChildren()) {
                Location location = child.getValue(Location.class);
                if (location != null) {
                    String id = isBlank(location.getLocationId())
                            ? child.getKey() : location.getLocationId();
                    String label = locationLabel(location);
                    if (!isBlank(id) && !isBlank(label)) locationNames.put(id, label);
                }
            }
            onLoaded.run();
        });
    }

    private void finishRows() {
        binding.adminLfProgress.setVisibility(View.GONE);
        binding.adminLfError.setVisibility(View.GONE);
        binding.adminLfRetry.setVisibility(View.GONE);
        renderRows();
    }

    private void renderRows() {
        if (binding == null || adapter == null || selectedTab == TAB_SETTINGS) return;
        String query = normalize(searchText);
        List<SectionRow> visible = new ArrayList<>();
        for (SectionRow row : allRows) {
            String searchable = normalize(row.title + " " + row.subtitle + " " + row.status);
            if (query.isEmpty() || searchable.contains(query)) visible.add(row);
        }
        adapter.submitList(visible);
        binding.adminLfEmpty.setVisibility(visible.isEmpty() ? View.VISIBLE : View.GONE);
    }

    private void openRow(SectionRow row) {
        if (selectedTab == TAB_LOST) {
            for (LostFoundItem item : lostItems) {
                if (item.getItemId().equals(row.id)) {
                    showLostDetails(item);
                    return;
                }
            }
        } else if (selectedTab == TAB_FOUND) {
            LostFoundItem item = foundById.get(row.id);
            if (item != null) showFoundDetails(item);
        } else if (selectedTab == TAB_MATCHES) {
            for (MatchCandidate candidate : candidates) {
                if ((candidate.lost.getItemId() + "_" + candidate.found.getItemId())
                        .equals(row.id)) {
                    showMatchCandidate(candidate);
                    return;
                }
            }
            DataSnapshot match = existingMatchesById.get(row.id);
            if (match != null) showExistingMatchDetails(match);
        } else if (selectedTab == TAB_CLAIMS) {
            for (AdminClaim claim : claims) {
                if (claim.key().equals(row.id)) {
                    showClaimDetails(claim);
                    return;
                }
            }
        }
    }

    private void showExistingMatchDetails(@NonNull DataSnapshot match) {
        String matchId = match.getKey();
        if (isBlank(matchId)) return;
        repository.getClaims(value(match, "foundItemId")).addOnCompleteListener(
                requireActivity(), claimsTask -> {
                    if (!isCurrentView()) return;
                    if (!claimsTask.isSuccessful() || claimsTask.getResult() == null) {
                        showError(claimsTask.getException(),
                                "claims/" + value(match, "foundItemId"));
                        return;
                    }
                    renderExistingMatchDetails(match, claimsTask.getResult());
                });
    }

    private void renderExistingMatchDetails(
            @NonNull DataSnapshot match,
            @NonNull DataSnapshot matchClaims
    ) {
        String matchId = match.getKey();
        if (isBlank(matchId)) return;
        String status = value(match, "status");
        LostFoundItem lost = lostById.get(value(match, "lostItemId"));
        LostFoundItem found = foundById.get(value(match, "foundItemId"));
        Object scoreValue = match.child("score").getValue();
        String score = scoreValue instanceof Number
                ? getString(R.string.admin_lf_match_score, ((Number) scoreValue).intValue())
                : getString(R.string.admin_lf_match_score_unavailable);
        String message = getString(R.string.admin_lf_existing_match_details,
                lost == null ? getString(R.string.admin_lf_reference_unavailable)
                        : labelOr(lost.getReference(),
                                getString(R.string.admin_lf_reference_unavailable))
                                + " · " + displayName(lost),
                found == null ? getString(R.string.admin_lf_reference_unavailable)
                        : labelOr(found.getReference(),
                                getString(R.string.admin_lf_reference_unavailable))
                                + " · " + displayName(found),
                status, score, matchReasons(match));
        if ("verified".equals(status)) {
            boolean hasClaim = false;
            for (DataSnapshot claim : matchClaims.getChildren()) {
                String claimMatchId = value(claim, "matchId");
                String claimStatus = value(claim, "status");
                if (matchId.equals(claimMatchId)
                        && ("pending".equals(claimStatus)
                                || "more_evidence".equals(claimStatus)
                                || "approved".equals(claimStatus))) {
                    hasClaim = true;
                    break;
                }
            }
            if (!hasClaim) message += "\n\nWaiting for the student to submit an ownership claim.";
        }
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.admin_lf_review_match)
                .setMessage(message)
                .setNegativeButton(R.string.admin_lf_cancel, null);
        if ("possible".equals(status)) {
            builder.setPositiveButton(R.string.admin_lf_start_match_review, null);
            builder.setNeutralButton(R.string.admin_lf_dismiss_match, null);
        } else if ("under_review".equals(status)) {
            builder.setPositiveButton(R.string.admin_lf_verify_match, null);
            builder.setNeutralButton(R.string.admin_lf_dismiss_match, null);
        } else if ("verified".equals(status)) {
            builder.setPositiveButton(R.string.admin_lf_dismiss_match, null);
        }
        AlertDialog dialog = builder.create();
        dialog.setOnShowListener(ignored -> {
            if ("possible".equals(status)) {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button ->
                        changeMatchStatus(matchId, "under_review", dialog));
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(button ->
                        changeMatchStatus(matchId, "rejected", dialog));
            } else if ("under_review".equals(status)) {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button ->
                        changeMatchStatus(matchId, "verified", dialog));
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(button ->
                        changeMatchStatus(matchId, "rejected", dialog));
            } else if ("verified".equals(status)) {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(button ->
                        changeMatchStatus(matchId, "rejected", dialog));
            }
        });
        dialog.show();
    }

    private String matchReasons(DataSnapshot match) {
        DataSnapshot reasons = match.child("reasons");
        List<String> values = new ArrayList<>();
        for (String key : new String[] {
                "category", "name", "description", "location", "time"
        }) {
            String value = reasons.child(key).getValue(String.class);
            if (!isBlank(value)) values.add(value);
        }
        return values.isEmpty()
                ? getString(R.string.admin_lf_match_reasons_unavailable)
                : android.text.TextUtils.join("\n• ", values);
    }

    private void changeMatchStatus(
            String matchId,
            String status,
            @NonNull AlertDialog dialog
    ) {
        runAdminAction("itemMatches/" + matchId + "/status",
                () -> repository.changeMatchStatus(matchId, status), dialog);
    }

    private void showLostDetails(LostFoundItem item) {
        repository.getUser(item.getReporterId()).addOnCompleteListener(
                requireActivity(), result -> {
                    if (!isCurrentView()) return;
                    if (!result.isSuccessful() || result.getResult() == null) {
                        showError(result.getException(), "users/" + item.getReporterId());
                        return;
                    }
                    User reporter = result.getResult().getValue(User.class);
                    String message = getString(R.string.admin_lf_lost_details,
                            labelOr(item.getReference(), item.getItemId()),
                            categoryLabel(item.getItemCategory()),
                            locationLabel(item.getLocationId()),
                            formatTime(itemEventTime(item)),
                            item.getStatus(),
                            reporter == null ? item.getReporterId()
                                    : labelOr(reporter.getName(), item.getReporterId()),
                            item.getDescription());
                    new MaterialAlertDialogBuilder(requireContext())
                            .setTitle(displayName(item))
                            .setMessage(message)
                            .setPositiveButton(R.string.admin_lf_cancel, null)
                            .show();
                });
    }

    private void showFoundDetails(LostFoundItem item) {
        Task<DataSnapshot> userTask = repository.getUser(item.getReporterId());
        Task<DataSnapshot> custodyTask = repository.getCustody(item.getItemId());
        Task<DataSnapshot> historyTask = repository.getCustodyHistory(item.getItemId());
        Task<DataSnapshot> winnerTask = repository.getClaimWinner(item.getItemId());
        Task<DataSnapshot> claimsTask = repository.getClaims(item.getItemId());
        Tasks.whenAll(userTask, custodyTask, historyTask, winnerTask, claimsTask)
                .addOnCompleteListener(requireActivity(), result -> {
                    if (!isCurrentView()) return;
                    if (!result.isSuccessful()) {
                        showError(result.getException(),
                                "foundItems/" + item.getItemId()
                                        + ", users/" + item.getReporterId()
                                        + ", custody, custodyHistory, claims, claimWinners");
                        return;
                    }
                    User reporter = userTask.getResult().getValue(User.class);
                    DataSnapshot custody = custodyTask.getResult();
                    DataSnapshot winner = winnerTask.getResult();
                    String message = foundDetailsMessage(
                            item, reporter, custody, historyTask.getResult(), winner);
                    MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(
                            requireContext()).setTitle(displayName(item)).setMessage(message)
                            .setNegativeButton(R.string.admin_lf_cancel, null);
                    if (item.getCustodyStatus() == null
                            || "pending_handover".equals(item.getCustodyStatus())) {
                        builder.setPositiveButton(R.string.admin_lf_receive, (dialog, which) ->
                                showReceiptDialog(item));
                    } else if (item.getIsFound()
                            && !LostFoundItem.STATUS_RETURNED.equals(item.getStatus())
                            && winner.exists()) {
                        builder.setPositiveButton(R.string.admin_lf_return, (dialog, which) ->
                                openReturnDialog(item, winner, claimsTask.getResult()));
                    }
                    builder.show();
                });
    }

    private String foundDetailsMessage(
            LostFoundItem item,
            @Nullable User reporter,
            DataSnapshot custody,
            DataSnapshot history,
            DataSnapshot winner
    ) {
        StringBuilder text = new StringBuilder();
        text.append("Reference: ").append(labelOr(item.getReference(), "—"));
        text.append("\nCategory: ").append(categoryLabel(item.getItemCategory()));
        text.append("\nLocation: ").append(locationLabel(item.getLocationId()));
        text.append("\nFound: ").append(formatTime(itemEventTime(item)));
        text.append("\nStatus: ").append(labelOr(item.getStatus(), "—"));
        text.append("\n").append(getString(R.string.admin_lf_custody_status,
                "reserved".equals(item.getCustodyStatus())
                        ? "Reserved for the approved claimant"
                        : "returned".equals(item.getCustodyStatus())
                                ? "Returned to the claimant"
                                : "received".equals(item.getCustodyStatus())
                                        ? getString(R.string.admin_lf_custody_received)
                                        : getString(R.string.admin_lf_custody_pending)));
        text.append("\n").append(getString(R.string.admin_lf_found_reporter,
                reporterLabel(reporter, item.getReporterId())));
        if (custody.exists()) {
            text.append("\nStorage: ").append(labelOr(value(custody, "storageLocation"), "—"));
            text.append("\nInternal notes: ").append(labelOr(value(custody, "internalNotes"), "—"));
        }
        if (winner.exists()) {
            text.append("\n").append(getString(R.string.admin_lf_claim_winner,
                    labelOr(winner.getValue(String.class), "—")));
        }
        text.append("\n\n").append(getString(R.string.admin_lf_custody_history))
                .append(":\n").append(historyText(history));
        return text.toString();
    }

    private void openReturnDialog(
            LostFoundItem found,
            DataSnapshot winner,
            DataSnapshot claimsSnapshot
    ) {
        String claimantUid = winner.getValue(String.class);
        if (isBlank(claimantUid)) {
            showError(null, "claimWinners/" + found.getItemId());
            return;
        }
        DataSnapshot claim = claimsSnapshot.child(claimantUid);
        String lostItemId = claim.child("lostItemId").getValue(String.class);
        String matchId = claim.child("matchId").getValue(String.class);
        Task<DataSnapshot> linkedTask = !isBlank(lostItemId)
                ? repository.getLostItem(lostItemId)
                : !isBlank(matchId) ? repository.getMatch(matchId) : null;
        if (linkedTask == null) {
            showReturnDialog(found, claimantUid, null, null, null);
            return;
        }
        linkedTask.addOnCompleteListener(requireActivity(), result -> {
            if (!isCurrentView()) return;
            if (!result.isSuccessful() || result.getResult() == null) {
                showError(result.getException(), !isBlank(lostItemId)
                        ? "lostItems/" + lostItemId : "itemMatches/" + matchId);
                return;
            }
            DataSnapshot linked = result.getResult();
            String resolvedLostId = lostItemId;
            String lostReporterUid;
            if (isBlank(resolvedLostId) && !isBlank(matchId)) {
                resolvedLostId = linked.child("lostItemId").getValue(String.class);
                Task<DataSnapshot> lostTask = isBlank(resolvedLostId)
                        ? null : repository.getLostItem(resolvedLostId);
                if (lostTask == null) {
                    showReturnDialog(found, claimantUid, null, matchId, null);
                    return;
                }
                String finalMatchId = matchId;
                String finalLostId = resolvedLostId;
                lostTask.addOnCompleteListener(requireActivity(), lostResult -> {
                    if (!isCurrentView()) return;
                    if (!lostResult.isSuccessful() || lostResult.getResult() == null) {
                        showError(lostResult.getException(), "lostItems/" + finalLostId);
                        return;
                    }
                    String owner = lostResult.getResult()
                            .child("reporterId").getValue(String.class);
                    showReturnForLinkedLost(
                            found, claimantUid, finalLostId, finalMatchId, owner);
                });
                return;
            }
            lostReporterUid = linked.child("reporterId").getValue(String.class);
            showReturnForLinkedLost(
                    found, claimantUid, resolvedLostId, matchId, lostReporterUid);
        });
    }

    private void showReturnForLinkedLost(
            LostFoundItem found,
            String claimantUid,
            String lostItemId,
            @Nullable String matchId,
            @Nullable String lostReporterUid
    ) {
        String candidateMatchId = isBlank(matchId)
                ? lostItemId + "_" + found.getItemId() : matchId;
        repository.getMatch(candidateMatchId).addOnCompleteListener(requireActivity(), result -> {
            if (!isCurrentView()) return;
            if (!result.isSuccessful() || result.getResult() == null) {
                showError(result.getException(), "itemMatches/" + candidateMatchId);
                return;
            }
            DataSnapshot match = result.getResult();
            String status = value(match, "status");
            boolean returnableMatch = "possible".equals(status)
                    || "under_review".equals(status) || "verified".equals(status);
            showReturnDialog(found, claimantUid, lostItemId,
                    match.exists() && returnableMatch ? candidateMatchId : null,
                    lostReporterUid);
        });
    }

    private void showReturnDialog(
            LostFoundItem found,
            String claimantUid,
            @Nullable String lostItemId,
            @Nullable String matchId,
            @Nullable String lostReporterUid
    ) {
        repository.getUser(claimantUid).addOnCompleteListener(requireActivity(), result -> {
            if (!isCurrentView()) return;
            if (!result.isSuccessful() || result.getResult() == null
                    || !result.getResult().exists()) {
                showError(result.getException(), "users/" + claimantUid);
                return;
            }
            User claimant = result.getResult().getValue(User.class);
            if (claimant == null || isBlank(claimant.getName())) {
                showError(null, "users/" + claimantUid + " student profile");
                return;
            }
            TextInputLayout notesLayout = createInputLayout(
                    getString(R.string.admin_lf_return_notes), InputType.TYPE_CLASS_TEXT
                            | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, 500);
            TextInputEditText notes = (TextInputEditText) notesLayout.getEditText();
            String message = getString(R.string.admin_lf_confirm_return_message,
                    claimant.getName().trim(),
                    labelOr(claimant.getRollNumber(),
                            getString(R.string.admin_lf_roll_unavailable)));
            AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.admin_lf_return)
                    .setMessage(message)
                    .setView(dialogContainer(notesLayout))
                    .setNegativeButton(R.string.admin_lf_cancel, null)
                    .setPositiveButton(R.string.admin_lf_confirm, null)
                    .create();
            dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                    .setOnClickListener(button -> runAdminAction(
                            "foundItems/" + found.getItemId() + " return",
                            () -> repository.confirmReturned(
                                    found,
                                    claimantUid,
                                    lostItemId,
                                    lostReporterUid,
                                    matchId,
                                    adminUid,
                                    text(notes)),
                            dialog)));
            dialog.show();
        });
    }

    private void showReceiptDialog(LostFoundItem item) {
        TextInputLayout locationLayout = createInputLayout(
                getString(R.string.admin_lf_storage_location),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, 200);
        TextInputLayout notesLayout = createInputLayout(
                getString(R.string.admin_lf_internal_notes),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                        | InputType.TYPE_TEXT_FLAG_MULTI_LINE, 1000);
        TextInputEditText location = (TextInputEditText) locationLayout.getEditText();
        TextInputEditText notes = (TextInputEditText) notesLayout.getEditText();
        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.admin_lf_receive)
                .setMessage(R.string.admin_lf_confirm_receipt_message)
                .setView(dialogContainer(locationLayout, notesLayout))
                .setNegativeButton(R.string.admin_lf_cancel, null)
                .setPositiveButton(R.string.admin_lf_confirm, null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(button -> {
                    String storage = text(location);
                    if (storage.isEmpty()) {
                        locationLayout.setError(getString(R.string.admin_lf_storage_required));
                        return;
                    }
                    runAdminAction("foundItems/" + item.getItemId() + " receipt",
                            () -> repository.confirmReceived(
                                    item, adminUid, storage, text(notes)), dialog);
                }));
        dialog.show();
    }

    private void showMatchCandidate(MatchCandidate candidate) {
        String reasons = android.text.TextUtils.join(
                "\n• ", candidate.score.getReasons().values());
        String message = displayName(candidate.lost) + " (Lost)\n"
                + displayName(candidate.found) + " (Found)\n\n• " + reasons
                + "\n\n" + getString(R.string.admin_lf_match_score, candidate.score.getScore())
                + "\n\nA possible match is not proof of ownership.";
        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.admin_lf_confirm_match)
                .setMessage(message)
                .setNegativeButton(R.string.admin_lf_cancel, null)
                .setPositiveButton(R.string.admin_lf_confirm_match, null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(button ->
                        runAdminAction("itemMatches/" + candidate.matchId(),
                                () -> repository.confirmMatch(
                                        candidate.lost,
                                        candidate.found,
                                        candidate.score.getScore(),
                                        candidate.score.getReasons(),
                                        adminUid), dialog)));
        dialog.show();
    }

    private void showClaimDetails(AdminClaim claim) {
        List<Task<DataSnapshot>> tasks = new ArrayList<>();
        tasks.add(repository.getUser(claim.claimantUid));
        tasks.add(repository.getCustody(claim.item.getItemId()));
        tasks.add(repository.getCustodyHistory(claim.item.getItemId()));
        tasks.add(repository.getClaims(claim.item.getItemId()));
        tasks.add(repository.getClaimWinner(claim.item.getItemId()));
        if (!isBlank(claim.lostItemId)) tasks.add(repository.getLostItem(claim.lostItemId));
        if (!isBlank(claim.matchId)) tasks.add(repository.getMatch(claim.matchId));
        tasks.add(repository.getVerificationRequests(claim.claimantUid));
        Tasks.whenAll(tasks).addOnCompleteListener(requireActivity(), result -> {
            if (!isCurrentView()) return;
            if (!result.isSuccessful()) {
                showError(result.getException(),
                        "claims/" + claim.item.getItemId() + "/" + claim.claimantUid
                                + ", users, custody, custodyHistory, and linked report");
                return;
            }
            int index = 0;
            User claimant = tasks.get(index++).getResult().getValue(User.class);
            DataSnapshot custody = tasks.get(index++).getResult();
            DataSnapshot history = tasks.get(index++).getResult();
            DataSnapshot otherClaims = tasks.get(index++).getResult();
            DataSnapshot winner = tasks.get(index++).getResult();
            DataSnapshot linked = !isBlank(claim.lostItemId)
                    ? tasks.get(index++).getResult() : null;
            DataSnapshot match = !isBlank(claim.matchId)
                    ? tasks.get(index++).getResult() : null;
            DataSnapshot verificationRequests = tasks.get(index).getResult();
            String message = claimDetailsMessage(
                    claim, claimant, custody, history, otherClaims, winner, linked, match,
                    verificationRequests);
            String linkedLostId = linked != null && linked.exists()
                    ? claim.lostItemId : match == null ? null : value(match, "lostItemId");
            Task<DataSnapshot> lostPhotoTask = isBlank(linkedLostId)
                    ? Tasks.forResult(null) : catalogRepository.getImage("lostItems", linkedLostId);
            Task<DataSnapshot> foundPhotoTask =
                    catalogRepository.getImage("foundItems", claim.item.getItemId());
            Tasks.whenAll(lostPhotoTask, foundPhotoTask)
                    .addOnCompleteListener(requireActivity(), photoResult -> {
                if (!isCurrentView()) return;
                if (!photoResult.isSuccessful()) {
                    showError(photoResult.getException(),
                            "images/lostItems and images/foundItems for claim comparison");
                    return;
                }
                View detailsView = claimDetailsView(
                        message, lostPhotoTask.getResult(), foundPhotoTask.getResult());
                MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(requireContext())
                        .setTitle(displayName(claim.item))
                        .setView(detailsView)
                        .setNegativeButton(R.string.admin_lf_cancel, null);
            boolean actionable = ("pending".equals(claim.status)
                    || "more_evidence".equals(claim.status)) && !winner.exists();
            boolean custodyReceived = "received".equals(claim.item.getCustodyStatus());
            if (actionable && custodyReceived) {
                builder.setPositiveButton(R.string.admin_lf_approve_claim,
                        (dialog, which) -> confirmApproval(claim));
            } else if (actionable) {
                builder.setPositiveButton(R.string.admin_lf_approve_claim, null);
            }
            if (actionable) {
                builder.setNeutralButton(R.string.admin_lf_request_evidence,
                        (dialog, which) -> showEvidenceRequestDialog(claim));
            }
            if (actionable) {
                builder.setNegativeButton(R.string.admin_lf_reject_claim,
                        (dialog, which) -> showRejectionDialog(claim));
            }
            AlertDialog dialog = builder.create();
            dialog.setOnShowListener(ignored -> {
                if (actionable && !custodyReceived) {
                    dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
                }
            });
            dialog.show();
            });
        });
    }

    private View claimDetailsView(
            String message,
            @Nullable DataSnapshot lostPhoto,
            @Nullable DataSnapshot foundPhoto
    ) {
        ScrollView scroll = new ScrollView(requireContext());
        LinearLayout content = new LinearLayout(requireContext());
        content.setOrientation(LinearLayout.VERTICAL);
        int padding = (int) (20 * getResources().getDisplayMetrics().density);
        content.setPadding(padding, padding, padding, padding);
        TextView summary = new TextView(requireContext());
        summary.setText(message);
        content.addView(summary);
        addClaimPhoto(content, "Lost report photo", lostPhoto);
        addClaimPhoto(content, "Found item photo", foundPhoto);
        scroll.addView(content);
        return scroll;
    }

    private void addClaimPhoto(
            LinearLayout content,
            String label,
            @Nullable DataSnapshot imageSnapshot
    ) {
        TextView title = new TextView(requireContext());
        title.setText(label);
        title.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleMedium);
        title.setPadding(0, (int) (16 * getResources().getDisplayMetrics().density), 0, 0);
        content.addView(title);
        String encoded = imageSnapshot == null || !imageSnapshot.exists()
                ? null : value(imageSnapshot, "data");
        if (isBlank(encoded)) {
            TextView missing = new TextView(requireContext());
            missing.setText("No photo was saved.");
            content.addView(missing);
            return;
        }
        try {
            byte[] bytes = Base64.decode(encoded, Base64.DEFAULT);
            Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
            if (bitmap == null) {
                TextView error = new TextView(requireContext());
                error.setText("The saved photo could not be displayed.");
                content.addView(error);
                return;
            }
            ImageView image = new ImageView(requireContext());
            image.setImageBitmap(bitmap);
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            image.setContentDescription(label);
            int height = (int) (220 * getResources().getDisplayMetrics().density);
            content.addView(image, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, height));
        } catch (IllegalArgumentException error) {
            android.util.Log.e(TAG, "Invalid Base64 claim comparison photo.", error);
            TextView invalid = new TextView(requireContext());
            invalid.setText("The saved photo data is invalid.");
            content.addView(invalid);
        }
    }

    private String claimDetailsMessage(
            AdminClaim claim,
            @Nullable User claimant,
            DataSnapshot custody,
            DataSnapshot history,
            DataSnapshot otherClaims,
            DataSnapshot winner,
            @Nullable DataSnapshot linked,
            @Nullable DataSnapshot match,
            DataSnapshot verificationRequests
    ) {
        StringBuilder text = new StringBuilder();
        text.append("Reference: ").append(labelOr(claim.item.getReference(), "—"));
        text.append("\nCategory: ").append(categoryLabel(claim.item.getItemCategory()));
        text.append("\nLocation: ").append(locationLabel(claim.item.getLocationId()));
        text.append("\nClaim status: ").append(claim.statusLabel());
        text.append("\n").append(getString(R.string.admin_lf_claimant,
                reporterLabel(claimant, claim.claimantUid)));
        text.append("\n").append(getString(R.string.admin_lf_evidence, claim.evidence));
        if (!isBlank(claim.additionalEvidence)) {
            text.append("\n").append(getString(
                    R.string.admin_lf_additional_evidence, claim.additionalEvidence));
        }
        if (!isBlank(claim.adminRequest)) text.append("\nAdmin request: ").append(claim.adminRequest);
        text.append("\nVerification request history:");
        if (!verificationRequests.hasChildren()) {
            text.append("\nNo saved request history.");
        } else {
            for (DataSnapshot request : verificationRequests.getChildren()) {
                if (!claim.item.getItemId().equals(
                        value(request, "foundItemId"))) continue;
                text.append("\n• ")
                        .append(labelOr(value(request, "message"), "Request unavailable"))
                        .append(" [").append(labelOr(value(request, "status"), "unknown"))
                        .append("]");
                String response = value(request, "response");
                if (!isBlank(response)) text.append("\n  Response: ").append(response);
            }
        }
        if (!isBlank(claim.rejectionReason)) {
            text.append("\nRejection reason: ").append(claim.rejectionReason);
        }
        text.append("\nHandover: ").append(
                custodyStatusLabel(claim.item.getCustodyStatus()));
        if (linked != null && linked.exists()) {
            text.append("\nLinked Lost report: ")
                    .append(labelOr(value(linked, "name"), claim.lostItemId));
        } else if (match != null && match.exists()) {
            text.append("\nLinked Lost report: ")
                    .append(labelOr(value(match, "lostItemId"), "—"));
            text.append("\nMatch: ").append(matchStatusLabel(value(match, "status")));
        }
        text.append("\n").append(getString(R.string.admin_lf_other_claims,
                otherClaimSummary(otherClaims, claim.claimantUid)));
        if (winner.exists()) {
            text.append("\n").append(getString(R.string.admin_lf_claim_winner,
                    labelOr(winner.getValue(String.class), "—")));
        }
        text.append("\n\n").append(getString(R.string.admin_lf_custody_history))
                .append(":\n").append(historyText(history));
        if (!"received".equals(claim.item.getCustodyStatus())) {
            text.append("\n\n").append(getString(R.string.admin_lf_claim_custody_required));
        }
        if (custody.exists()) {
            text.append("\nStorage: ").append(labelOr(value(custody, "storageLocation"), "—"));
        }
        return text.toString();
    }

    private void confirmApproval(AdminClaim claim) {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.admin_lf_approve_claim)
                .setMessage(R.string.admin_lf_approval_message)
                .setNegativeButton(R.string.admin_lf_cancel, null)
                .setPositiveButton(R.string.admin_lf_approve_claim, (dialog, which) ->
                        runAdminAction("claims/" + claim.item.getItemId()
                                        + "/" + claim.claimantUid + " approval",
                                () -> repository.approveClaim(
                                        claim.item.getItemId(), claim.claimantUid), null))
                .show();
    }

    private void showEvidenceRequestDialog(AdminClaim claim) {
        TextInputLayout layout = createInputLayout(
                getString(R.string.admin_lf_evidence_request),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                        | InputType.TYPE_TEXT_FLAG_MULTI_LINE, 1000);
        TextInputEditText input = (TextInputEditText) layout.getEditText();
        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.admin_lf_request_evidence)
                .setView(dialogContainer(layout))
                .setNegativeButton(R.string.admin_lf_cancel, null)
                .setPositiveButton(R.string.admin_lf_confirm, null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(button -> {
                    String request = text(input);
                    if (request.trim().length() < 5) {
                        layout.setError(getString(R.string.admin_lf_request_required));
                        return;
                    }
                    runAdminAction("claims/" + claim.item.getItemId()
                                    + "/" + claim.claimantUid + " evidence request",
                            () -> repository.requestEvidence(
                                    claim.item.getItemId(), claim.claimantUid, request), dialog);
                }));
        dialog.show();
    }

    private void showRejectionDialog(AdminClaim claim) {
        TextInputLayout layout = createInputLayout(
                getString(R.string.admin_lf_rejection_reason),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                        | InputType.TYPE_TEXT_FLAG_MULTI_LINE, 500);
        TextInputEditText input = (TextInputEditText) layout.getEditText();
        AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.admin_lf_reject_claim)
                .setView(dialogContainer(layout))
                .setNegativeButton(R.string.admin_lf_cancel, null)
                .setPositiveButton(R.string.admin_lf_confirm, null)
                .create();
        dialog.setOnShowListener(ignored -> dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(button -> {
                    String reason = text(input);
                    if (reason.trim().length() < 5) {
                        layout.setError(getString(R.string.admin_lf_reason_required));
                        return;
                    }
                    runAdminAction("claims/" + claim.item.getItemId()
                                    + "/" + claim.claimantUid + " rejection",
                            () -> repository.rejectClaim(
                                    claim.item.getItemId(), claim.claimantUid, reason), dialog);
                }));
        dialog.show();
    }

    private void saveSettings() {
        String prefix = text(binding.adminLfReferencePrefix).toUpperCase(Locale.ROOT);
        String thresholdText = text(binding.adminLfMatchThreshold);
        int threshold;
        try {
            threshold = Integer.parseInt(thresholdText);
        } catch (NumberFormatException error) {
            showError(error, "settings/appConfig/lostFoundMatchThreshold must be an integer");
            return;
        }
        String office = text(binding.adminLfOfficeName);
        String location = text(binding.adminLfOfficeLocation);
        String campusName = text(binding.adminLfCampusName);
        String campusAddress = text(binding.adminLfCampusAddress);
        String officeHours = text(binding.adminLfOfficeHours);
        String handover = text(binding.adminLfHandoverInstructions);
        String collection = text(binding.adminLfCollectionInstructions);
        if (!prefix.matches("[A-Z]{2,5}") || threshold < 10 || threshold > 100
                || campusName.length() > 120 || campusAddress.length() > 300
                || officeHours.length() > 120 || office.isEmpty() || office.length() > 120
                || location.isEmpty() || location.length() > 300
                || handover.length() > 1000 || collection.length() > 1000) {
            showError(new IllegalArgumentException("Check settings and allowed field lengths."),
                    "settings/appConfig and settings/lostFound");
            return;
        }
        runAdminAction("settings/appConfig and settings/lostFound",
                () -> repository.saveSettings(
                        prefix,
                        threshold,
                        campusName,
                        campusAddress,
                        officeHours,
                        office,
                        location,
                        handover,
                        collection),
                null);
    }

    private void runAdminAction(String path, AdminWrite write, @Nullable AlertDialog dialog) {
        if (adminActionInProgress) return;
        adminActionInProgress = true;
        binding.adminLfSaveSettings.setEnabled(false);
        if (dialog != null && dialog.isShowing()) {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
            if (dialog.getButton(AlertDialog.BUTTON_NEUTRAL) != null) {
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(false);
            }
        }
        FirebaseServices.awaitDatabaseConnection().addOnCompleteListener(requireActivity(), online -> {
            if (!isCurrentView()) return;
            if (!online.isSuccessful() || !Boolean.TRUE.equals(online.getResult())) {
                finishAdminAction(dialog);
                showError(null, getString(R.string.admin_lf_offline));
                return;
            }
            Task<Void> task = write.run();
            task.addOnCompleteListener(requireActivity(), result -> {
                if (!isCurrentView()) return;
                if (!result.isSuccessful()) {
                    finishAdminAction(dialog);
                    showError(result.getException(), path);
                    return;
                }
                finishAdminAction(dialog);
                if (dialog != null && dialog.isShowing()) dialog.dismiss();
                Toast.makeText(requireContext(), R.string.admin_lf_action_saved,
                        Toast.LENGTH_SHORT).show();
                loadSelectedTab();
            });
        });
    }

    private void finishAdminAction(@Nullable AlertDialog dialog) {
        adminActionInProgress = false;
        if (binding != null) binding.adminLfSaveSettings.setEnabled(true);
        if (dialog != null && dialog.isShowing()) {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
            if (dialog.getButton(AlertDialog.BUTTON_NEUTRAL) != null) {
                dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setEnabled(true);
            }
        }
    }

    private void showError(@Nullable Exception error, String path) {
        if (binding == null) return;
        String message = error == null
                ? path : AuthErrorMessages.fromDatabase(error, path);
        android.util.Log.e(TAG, "Lost & Found admin operation failed path=" + path, error);
        binding.adminLfProgress.setVisibility(View.GONE);
        binding.adminLfError.setText(message);
        binding.adminLfError.setVisibility(View.VISIBLE);
        binding.adminLfRetry.setVisibility(View.VISIBLE);
    }

    private void clearError() {
        binding.adminLfError.setVisibility(View.GONE);
        binding.adminLfRetry.setVisibility(View.GONE);
        binding.adminLfEmpty.setVisibility(View.GONE);
    }

    private boolean isCurrentView() {
        return isAdded() && binding != null;
    }

    private SectionRow foundRow(LostFoundItem item) {
        return new SectionRow(item.getItemId(),
                displayName(item),
                labelOr(item.getReference(), "") + " · " + itemMeta(item)
                        + " · " + formatTime(itemEventTime(item)),
                custodyStatusLabel(item.getCustodyStatus()),
                item.getItemId(),
                item.getReporterId());
    }

    private SectionRow lostRow(LostFoundItem item) {
        return new SectionRow(item.getItemId(),
                displayName(item),
                labelOr(item.getReference(), "") + " · " + itemMeta(item)
                        + " · " + formatTime(itemEventTime(item)),
                LostFoundItem.STATUS_RETURNED.equals(item.getStatus())
                        ? getString(R.string.lost_found_status_resolved) : item.getStatus(),
                item.getItemId(),
                item.getReporterId());
    }

    private String custodyStatusLabel(@Nullable String status) {
        if ("returned".equals(status)) return getString(R.string.admin_lf_custody_returned);
        if ("reserved".equals(status)) return getString(R.string.admin_lf_custody_reserved);
        if ("received".equals(status)) return getString(R.string.admin_lf_custody_received);
        return getString(R.string.admin_lf_custody_pending);
    }

    private String matchStatusLabel(@Nullable String status) {
        return "returned".equals(status)
                ? getString(R.string.admin_lf_match_completed) : labelOr(status, "—");
    }

    private String itemMeta(LostFoundItem item) {
        return categoryLabel(item.getItemCategory()) + " · " + locationLabel(item.getLocationId());
    }

    private String categoryLabel(String id) {
        return labelOr(categoryNames.get(id), id);
    }

    private String locationLabel(String id) {
        return labelOr(locationNames.get(id), id);
    }

    private static String locationLabel(Location location) {
        List<String> parts = new ArrayList<>();
        if (!isBlank(location.getBuilding())) parts.add(location.getBuilding().trim());
        if (!isBlank(location.getFloor())) parts.add(location.getFloor().trim());
        if (!isBlank(location.getRoom())) parts.add(location.getRoom().trim());
        return parts.isEmpty() ? "" : android.text.TextUtils.join(", ", parts);
    }

    private String historyText(DataSnapshot history) {
        if (history == null || !history.exists() || !history.hasChildren()) {
            return getString(R.string.admin_lf_no_history);
        }
        List<String> entries = new ArrayList<>();
        for (DataSnapshot event : history.getChildren()) {
            String action = value(event, "action");
            String actor = value(event, "actorUid");
            Long createdAt = event.child("createdAt").getValue(Long.class);
            entries.add(labelOr(action, "event") + " · " + formatTime(createdAt == null ? 0 : createdAt)
                    + " · " + labelOr(actor, "—"));
        }
        return android.text.TextUtils.join("\n", entries);
    }

    private String otherClaimSummary(DataSnapshot snapshot, String selectedUid) {
        List<String> summaries = new ArrayList<>();
        for (DataSnapshot child : snapshot.getChildren()) {
            if (selectedUid.equals(child.getKey())) continue;
            summaries.add(labelOr(child.getKey(), "unknown")
                    + " (" + labelOr(value(child, "status"), "unknown") + ")");
        }
        return summaries.isEmpty() ? "None" : android.text.TextUtils.join(", ", summaries);
    }

    private String reporterLabel(@Nullable User user, String fallbackUid) {
        if (user == null) return labelOr(fallbackUid, "Unknown");
        String name = labelOr(user.getName(), fallbackUid);
        return isBlank(user.getEmail()) ? name : name + " · " + user.getEmail();
    }

    private String displayName(LostFoundItem item) {
        return isBlank(item.getName())
                ? getString(R.string.value_unavailable) : item.getName().trim();
    }

    private AdminClaim mapClaim(LostFoundItem item, DataSnapshot snapshot) {
        if (isBlank(snapshot.getKey())) return null;
        return new AdminClaim(
                item,
                snapshot.getKey(),
                value(snapshot, "status"),
                value(snapshot, "evidence"),
                value(snapshot, "additionalEvidence"),
                value(snapshot, "adminRequest"),
                value(snapshot, "rejectionReason"),
                value(snapshot, "lostItemId"),
                value(snapshot, "matchId"));
    }

    private String formatTime(long timestamp) {
        return timestamp <= 0 ? getString(R.string.value_unavailable)
                : DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                        .format(new Date(timestamp));
    }

    private static long itemEventTime(LostFoundItem item) {
        if (item.getFoundAt() != null) return item.getFoundAt();
        if (item.getLostAt() != null) return item.getLostAt();
        return item.getCreatedAt();
    }

    private static String value(DataSnapshot snapshot, String key) {
        String result = snapshot.child(key).getValue(String.class);
        return result == null ? "" : result;
    }

    private static String text(@Nullable TextInputEditText input) {
        return input == null || input.getText() == null ? "" : input.getText().toString().trim();
    }

    private static String normalize(@Nullable String value) {
        return value == null ? "" : value.trim().replaceAll("\\s+", " ")
                .toLowerCase(Locale.ROOT);
    }

    private static String labelOr(@Nullable String value, @Nullable String fallback) {
        return isBlank(value) ? (isBlank(fallback) ? "—" : fallback) : value;
    }

    private static boolean isBlank(@Nullable String value) {
        return value == null || value.trim().isEmpty();
    }

    private TextInputLayout createInputLayout(String hint, int inputType, int maxLength) {
        TextInputLayout layout = new TextInputLayout(requireContext());
        layout.setHint(hint);
        layout.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        TextInputEditText editText = new TextInputEditText(requireContext());
        editText.setInputType(inputType);
        editText.setMaxLines(inputType == InputType.TYPE_CLASS_TEXT
                ? 1 : 4);
        editText.setFilters(new InputFilter[] { new InputFilter.LengthFilter(maxLength) });
        layout.addView(editText);
        return layout;
    }

    private View dialogContainer(View... children) {
        LinearLayout container = new LinearLayout(requireContext());
        container.setOrientation(LinearLayout.VERTICAL);
        int horizontal = getResources().getDimensionPixelSize(R.dimen.space_4);
        int vertical = getResources().getDimensionPixelSize(R.dimen.space_2);
        container.setPadding(horizontal, vertical, horizontal, 0);
        for (View child : children) {
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            params.bottomMargin = vertical;
            container.addView(child, params);
        }
        return container;
    }

    @Override
    public void onDestroyView() {
        if (lostItemsQuery != null && lostItemsListener != null) {
            lostItemsQuery.removeEventListener(lostItemsListener);
        }
        if (foundItemsQuery != null && foundItemsListener != null) {
            foundItemsQuery.removeEventListener(foundItemsListener);
        }
        if (matchesQuery != null && matchesListener != null) {
            matchesQuery.removeEventListener(matchesListener);
        }
        if (appConfigReference != null && appConfigListener != null) {
            appConfigReference.removeEventListener(appConfigListener);
        }
        lostItemsQuery = null;
        foundItemsQuery = null;
        matchesQuery = null;
        appConfigReference = null;
        lostItemsListener = null;
        foundItemsListener = null;
        matchesListener = null;
        appConfigListener = null;
        if (binding != null) binding.adminLfList.setAdapter(null);
        adapter = null;
        binding = null;
        super.onDestroyView();
    }

    private interface AdminWrite {
        Task<Void> run();
    }

    private static final class MatchCandidate {
        private final LostFoundItem lost;
        private final LostFoundItem found;
        private final LostFoundMatcher.MatchScore score;

        private MatchCandidate(
                LostFoundItem lost,
                LostFoundItem found,
                LostFoundMatcher.MatchScore score
        ) {
            this.lost = lost;
            this.found = found;
            this.score = score;
        }

        private String matchId() {
            return lost.getItemId() + "_" + found.getItemId();
        }
    }

    private final class AdminClaim {
        private final LostFoundItem item;
        private final String claimantUid;
        private final String status;
        private final String evidence;
        private final String additionalEvidence;
        private final String adminRequest;
        private final String rejectionReason;
        private final String lostItemId;
        private final String matchId;

        private AdminClaim(
                LostFoundItem item,
                String claimantUid,
                String status,
                String evidence,
                String additionalEvidence,
                String adminRequest,
                String rejectionReason,
                String lostItemId,
                String matchId
        ) {
            this.item = item;
            this.claimantUid = claimantUid;
            this.status = status;
            this.evidence = evidence;
            this.additionalEvidence = additionalEvidence;
            this.adminRequest = adminRequest;
            this.rejectionReason = rejectionReason;
            this.lostItemId = lostItemId;
            this.matchId = matchId;
        }

        private String key() {
            return item.getItemId() + "/" + claimantUid;
        }

        private String statusLabel() {
            if ("pending".equals(status)) return "Verification pending";
            if ("more_evidence".equals(status)) return "More evidence needed";
            if ("approved".equals(status)) return "Ownership verified";
            if ("rejected".equals(status)) return "Rejected";
            if ("completed".equals(status)) return "Completed";
            return labelOr(status, "Unknown");
        }
    }
}
