package com.unifix.fragments;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.bottomsheet.BottomSheetDialog;
import com.google.android.material.chip.Chip;
import com.google.android.material.tabs.TabLayout;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;
import com.unifix.R;
import com.unifix.adapters.LostFoundAdapter;
import com.unifix.constants.LostFoundArguments;
import com.unifix.databinding.DialogLostFoundFiltersBinding;
import com.unifix.databinding.FragmentLostFoundItemsBinding;
import com.unifix.models.Category;
import com.unifix.models.Location;
import com.unifix.models.LostFoundItem;
import com.unifix.models.User;
import com.unifix.repositories.LostFoundRepository;
import com.unifix.services.AuthErrorMessages;
import com.unifix.services.FirebaseServices;
import com.unifix.services.UserSession;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class LostFoundItemsFragment extends Fragment {
    private FragmentLostFoundItemsBinding binding;
    private DialogLostFoundFiltersBinding activeFilterBinding;
    private BottomSheetDialog filterDialog;
    private final LostFoundRepository repository = new LostFoundRepository();
    private final Map<String, String> categoryNames = new HashMap<>();
    private final Map<String, String> locationNames = new HashMap<>();
    private final List<FilterOption> activeCategories = new ArrayList<>();
    private final List<FilterOption> activeLocations = new ArrayList<>();
    private final List<LostFoundItem> items = new ArrayList<>();
    private final Map<String, LostFoundItem> browseItems = new LinkedHashMap<>();
    private final List<BrowsePage> browsePages = new ArrayList<>();
    private final List<MyReportPage> myReportPages = new ArrayList<>();
    private ArrayAdapter<FilterOption> categoryFilterAdapter;
    private ArrayAdapter<FilterOption> locationFilterAdapter;
    private ArrayAdapter<FilterOption> statusFilterAdapter;
    private ArrayAdapter<FilterOption> dateSortAdapter;
    private LostFoundAdapter itemAdapter;
    private Query categoriesQuery;
    private Query locationsQuery;
    private ValueEventListener categoriesListener;
    private ValueEventListener locationsListener;
    private boolean myReports;
    private boolean oldestFirst;
    private int selectedTab;
    private int queryGeneration;
    private String selectedCategoryId = "";
    private String selectedLocationId = "";
    private String selectedStatus = "";
    private boolean hasMoreBrowseItems;
    private boolean loadingMoreBrowseItems;
    private boolean olderBrowsePageLoaded;

    public LostFoundItemsFragment() {
        super(R.layout.fragment_lost_found_items);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Bundle arguments = getArguments();
        myReports = arguments != null
                && arguments.getBoolean(LostFoundArguments.IS_MY_REPORTS, false);
        if (savedInstanceState != null) {
            selectedTab = savedInstanceState.getInt("lost_found_items.tab");
            selectedCategoryId = savedInstanceState.getString(
                    "lost_found_items.category", "");
            selectedLocationId = savedInstanceState.getString(
                    "lost_found_items.location", "");
            selectedStatus = savedInstanceState.getString(
                    "lost_found_items.status", "");
            oldestFirst = savedInstanceState.getBoolean("lost_found_items.oldest");
        }
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentLostFoundItemsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        binding.toolbar.getRoot().setTitle(
                myReports ? R.string.lost_found_my_reports_title : R.string.lost_found_browse_title);
        binding.toolbar.getRoot().setNavigationIcon(R.drawable.ic_arrow_back);
        binding.toolbar.getRoot().setNavigationOnClickListener(
                ignored -> NavHostFragment.findNavController(this).navigateUp());
        binding.reportLostAction.setOnClickListener(
                ignored -> NavHostFragment.findNavController(this)
                        .navigate(R.id.lostFoundReportLost));
        binding.reportFoundAction.setOnClickListener(
                ignored -> NavHostFragment.findNavController(this)
                        .navigate(R.id.lostFoundReportFound));
        setupTabs();
        setupFilters();
        itemAdapter = new LostFoundAdapter(this::openItem);
        binding.itemsList.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.itemsList.setAdapter(itemAdapter);
        binding.itemsRetry.setOnClickListener(ignored -> {
            loadCatalogs();
            loadItems();
        });
        binding.itemsLoadMore.setOnClickListener(ignored -> loadMoreBrowseItems());
        binding.itemsLoadMore.setVisibility(View.GONE);
        if (myReports) {
            binding.browseFilters.setVisibility(View.GONE);
        }
        loadCatalogs();
        loadItems();
    }

    private void setupTabs() {
        binding.itemTabs.removeAllTabs();
        if (myReports) {
            binding.itemTabs.addTab(binding.itemTabs.newTab().setText(R.string.lost_found_all_tab));
            binding.itemTabs.addTab(binding.itemTabs.newTab().setText(R.string.lost_found_lost_tab));
            binding.itemTabs.addTab(binding.itemTabs.newTab().setText(R.string.lost_found_found_tab));
        } else {
            binding.itemTabs.addTab(binding.itemTabs.newTab().setText(R.string.lost_found_lost_tab));
            binding.itemTabs.addTab(binding.itemTabs.newTab().setText(R.string.lost_found_found_tab));
        }
        selectedTab = Math.min(selectedTab, binding.itemTabs.getTabCount() - 1);
        binding.itemTabs.selectTab(binding.itemTabs.getTabAt(selectedTab));
        binding.itemTabs.addOnTabSelectedListener(new TabLayout.OnTabSelectedListener() {
            @Override
            public void onTabSelected(TabLayout.Tab tab) {
                selectedTab = tab.getPosition();
                loadItems();
            }

            @Override
            public void onTabUnselected(TabLayout.Tab tab) {
            }

            @Override
            public void onTabReselected(TabLayout.Tab tab) {
            }
        });
    }

    private void setupFilters() {
        categoryFilterAdapter = new ArrayAdapter<>(
                requireContext(), R.layout.item_lost_found_dropdown, new ArrayList<>());
        locationFilterAdapter = new ArrayAdapter<>(
                requireContext(), R.layout.item_lost_found_dropdown, new ArrayList<>());
        statusFilterAdapter = new ArrayAdapter<>(
                requireContext(), R.layout.item_lost_found_dropdown, statusOptions());
        dateSortAdapter = new ArrayAdapter<>(
                requireContext(), R.layout.item_lost_found_dropdown, dateSortOptions());
        binding.categoryFilter.setAdapter(categoryFilterAdapter);
        binding.locationFilter.setAdapter(locationFilterAdapter);
        binding.statusFilter.setAdapter(statusFilterAdapter);
        binding.dateSort.setAdapter(dateSortAdapter);
        binding.categoryFilter.setOnClickListener(ignored -> binding.categoryFilter.showDropDown());
        binding.locationFilter.setOnClickListener(ignored -> binding.locationFilter.showDropDown());
        binding.statusFilter.setOnClickListener(ignored -> binding.statusFilter.showDropDown());
        binding.dateSort.setOnClickListener(ignored -> binding.dateSort.showDropDown());
        binding.categoryFilter.setOnItemClickListener((parent, selected, position, id) -> {
            FilterOption option = categoryFilterAdapter.getItem(position);
            selectedCategoryId = option == null ? "" : option.value;
            renderItems();
        });
        binding.locationFilter.setOnItemClickListener((parent, selected, position, id) -> {
            FilterOption option = locationFilterAdapter.getItem(position);
            selectedLocationId = option == null ? "" : option.value;
            renderItems();
        });
        binding.statusFilter.setOnItemClickListener((parent, selected, position, id) -> {
            FilterOption option = statusFilterAdapter.getItem(position);
            selectedStatus = option == null ? "" : option.value;
            renderItems();
        });
        binding.dateSort.setOnItemClickListener((parent, selected, position, id) -> {
            FilterOption option = dateSortAdapter.getItem(position);
            oldestFirst = option != null && "oldest".equals(option.value);
            renderItems();
        });
        binding.itemSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence value, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence value, int start, int before, int count) {
                renderItems();
            }

            @Override
            public void afterTextChanged(Editable value) {
            }
        });
        binding.clearFilters.setOnClickListener(ignored -> clearFilters());
        binding.filterButton.setOnClickListener(ignored -> showFilterSheet());
        updateFilterText();
    }

    private void showFilterSheet() {
        if (binding == null) return;
        filterDialog = new BottomSheetDialog(requireContext());
        activeFilterBinding = DialogLostFoundFiltersBinding.inflate(
                LayoutInflater.from(requireContext()));
        DialogLostFoundFiltersBinding sheet = activeFilterBinding;
        sheet.categoryFilter.setAdapter(categoryFilterAdapter);
        sheet.locationFilter.setAdapter(locationFilterAdapter);
        sheet.statusFilter.setAdapter(statusFilterAdapter);
        sheet.dateSort.setAdapter(dateSortAdapter);
        sheet.categoryFilter.setOnClickListener(ignored -> sheet.categoryFilter.showDropDown());
        sheet.locationFilter.setOnClickListener(ignored -> sheet.locationFilter.showDropDown());
        sheet.statusFilter.setOnClickListener(ignored -> sheet.statusFilter.showDropDown());
        sheet.dateSort.setOnClickListener(ignored -> sheet.dateSort.showDropDown());
        sheet.categoryFilter.setOnItemClickListener((parent, selected, position, id) -> {
            FilterOption option = categoryFilterAdapter.getItem(position);
            selectedCategoryId = option == null ? "" : option.value;
            binding.categoryFilter.setText(option == null ? "" : option.label, false);
            renderItems();
        });
        sheet.locationFilter.setOnItemClickListener((parent, selected, position, id) -> {
            FilterOption option = locationFilterAdapter.getItem(position);
            selectedLocationId = option == null ? "" : option.value;
            binding.locationFilter.setText(option == null ? "" : option.label, false);
            renderItems();
        });
        sheet.statusFilter.setOnItemClickListener((parent, selected, position, id) -> {
            FilterOption option = statusFilterAdapter.getItem(position);
            selectedStatus = option == null ? "" : option.value;
            binding.statusFilter.setText(option == null ? "" : option.label, false);
            renderItems();
        });
        sheet.dateSort.setOnItemClickListener((parent, selected, position, id) -> {
            FilterOption option = dateSortAdapter.getItem(position);
            oldestFirst = option != null && "oldest".equals(option.value);
            binding.dateSort.setText(getString(oldestFirst
                    ? R.string.lost_found_oldest_first : R.string.lost_found_newest_first), false);
            renderItems();
        });
        sheet.clearFilters.setOnClickListener(ignored -> clearFilters());
        sheet.applyFilters.setOnClickListener(ignored -> filterDialog.dismiss());
        filterDialog.setOnDismissListener(ignored -> {
            activeFilterBinding = null;
            filterDialog = null;
        });
        filterDialog.setContentView(sheet.getRoot());
        updateCategoryFilter();
        updateLocationFilter();
        updateFilterText();
        filterDialog.show();
    }

    private void loadCatalogs() {
        removeCatalogListeners();
        categoriesQuery = FirebaseServices.database().getReference("itemCategories");
        categoriesListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded() || binding == null) return;
                categoryNames.clear();
                activeCategories.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    Category category = child.getValue(Category.class);
                    if (category == null) continue;
                    String id = category.getCategoryId() == null
                            ? child.getKey() : category.getCategoryId();
                    String name = trimToNull(category.getName());
                    if (id == null || name == null) continue;
                    categoryNames.put(id, name);
                    if (category.getIsActive()) activeCategories.add(new FilterOption(id, name));
                }
                activeCategories.sort(FilterOption.LABEL_ORDER);
                if (!containsValue(activeCategories, selectedCategoryId)) {
                    selectedCategoryId = "";
                }
                updateCategoryFilter();
                itemAdapter.setCategoryNames(categoryNames);
                renderItems();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (!isAdded() || binding == null) return;
                showError(AuthErrorMessages.fromDatabase(error, "itemCategories"));
            }
        };
        categoriesQuery.addValueEventListener(categoriesListener);

        locationsQuery = FirebaseServices.database().getReference("locations");
        locationsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded() || binding == null) return;
                locationNames.clear();
                activeLocations.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    Location location = child.getValue(Location.class);
                    if (location == null) continue;
                    String id = location.getLocationId() == null
                            ? child.getKey() : location.getLocationId();
                    String label = locationLabel(location);
                    if (id == null || label == null) continue;
                    locationNames.put(id, label);
                    if (location.getIsActive()) activeLocations.add(new FilterOption(id, label));
                }
                activeLocations.sort(FilterOption.LABEL_ORDER);
                if (!containsValue(activeLocations, selectedLocationId)) {
                    selectedLocationId = "";
                }
                updateLocationFilter();
                itemAdapter.setLocationNames(locationNames);
                renderItems();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (!isAdded() || binding == null) return;
                showError(AuthErrorMessages.fromDatabase(error, "locations"));
            }
        };
        locationsQuery.addValueEventListener(locationsListener);
    }

    private void updateCategoryFilter() {
        if (categoryFilterAdapter == null) return;
        categoryFilterAdapter.clear();
        categoryFilterAdapter.add(new FilterOption("", getString(R.string.lost_found_all_categories)));
        categoryFilterAdapter.addAll(activeCategories);
        categoryFilterAdapter.notifyDataSetChanged();
        FilterOption selected = findOption(categoryFilterAdapter, selectedCategoryId);
        String label = selected == null
                ? getString(R.string.lost_found_all_categories) : selected.label;
        binding.categoryFilter.setText(label, false);
        if (activeFilterBinding != null) {
            activeFilterBinding.categoryFilter.setText(label, false);
        }
    }

    private void updateLocationFilter() {
        if (locationFilterAdapter == null) return;
        locationFilterAdapter.clear();
        locationFilterAdapter.add(new FilterOption("", getString(R.string.lost_found_all_locations)));
        locationFilterAdapter.addAll(activeLocations);
        locationFilterAdapter.notifyDataSetChanged();
        FilterOption selected = findOption(locationFilterAdapter, selectedLocationId);
        String label = selected == null
                ? getString(R.string.lost_found_all_locations) : selected.label;
        binding.locationFilter.setText(label, false);
        if (activeFilterBinding != null) {
            activeFilterBinding.locationFilter.setText(label, false);
        }
    }

    private void loadItems() {
        if (binding == null) return;
        int generation = ++queryGeneration;
        clearBrowsePages();
        clearMyReportPages();
        binding.itemsProgress.setVisibility(View.VISIBLE);
        binding.itemsError.setVisibility(View.GONE);
        binding.itemsRetry.setVisibility(View.GONE);
        binding.itemsEmptyContainer.setVisibility(View.GONE);
        User user = UserSession.getCurrentUser();
        if (user == null || user.getUid() == null) {
            binding.itemsProgress.setVisibility(View.GONE);
            showError(getString(R.string.session_expired));
            return;
        }
        if (!myReports) {
            loadBrowseItems(generation);
        } else {
            loadMyReports(user.getUid(), generation);
        }
    }

    private void loadBrowseItems(int generation) {
        items.clear();
        browseItems.clear();
        itemAdapter.submitList(new ArrayList<>());
        boolean found = selectedTab == 1;
        attachBrowsePage(found, null, null, generation, true);
    }

    private void loadMoreBrowseItems() {
        if (binding == null || myReports || loadingMoreBrowseItems || !hasMoreBrowseItems) return;
        LostFoundItem oldest = null;
        for (LostFoundItem item : browseItems.values()) {
            if (oldest == null || item.getCreatedAt() < oldest.getCreatedAt()
                    || (item.getCreatedAt() == oldest.getCreatedAt()
                    && item.getItemId().compareTo(oldest.getItemId()) < 0)) {
                oldest = item;
            }
        }
        if (oldest == null) return;
        loadingMoreBrowseItems = true;
        updateLoadMoreButton();
        attachBrowsePage(selectedTab == 1, oldest.getCreatedAt(), oldest.getItemId(),
                queryGeneration, false);
    }

    private void attachBrowsePage(
            boolean found,
            @Nullable Long beforeCreatedAt,
            @Nullable String beforeItemId,
            int generation,
            boolean firstPage
    ) {
        Query query = repository.getBrowsePage(found, beforeCreatedAt, beforeItemId);
        BrowsePage page = new BrowsePage(query);
        page.listener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isCurrentQuery(generation)) return;
                for (DataSnapshot child : snapshot.getChildren()) {
                    LostFoundItem item = LostFoundRepository.mapItem(child, found);
                    if (item != null) browseItems.put(item.getItemId(), item);
                }
                if (firstPage) binding.itemsProgress.setVisibility(View.GONE);
                if (firstPage && !olderBrowsePageLoaded) {
                    hasMoreBrowseItems = snapshot.getChildrenCount()
                            >= LostFoundRepository.BROWSE_PAGE_SIZE;
                    updateLoadMoreButton();
                }
                if (!page.loaded) {
                    page.loaded = true;
                    if (!firstPage) {
                        olderBrowsePageLoaded = true;
                        hasMoreBrowseItems = snapshot.getChildrenCount()
                                >= LostFoundRepository.BROWSE_PAGE_SIZE;
                        loadingMoreBrowseItems = false;
                        updateLoadMoreButton();
                    }
                }
                items.clear();
                items.addAll(browseItems.values());
                renderItems();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (!isCurrentQuery(generation)) return;
                if (firstPage) binding.itemsProgress.setVisibility(View.GONE);
                loadingMoreBrowseItems = false;
                updateLoadMoreButton();
                showError(AuthErrorMessages.fromDatabase(
                        error, (found ? "foundItems" : "lostItems")
                                + " bounded realtime browse query"));
            }
        };
        browsePages.add(page);
        query.addValueEventListener(page.listener);
    }

    private void loadMyReports(String uid, int generation) {
        items.clear();
        itemAdapter.submitList(new ArrayList<>());
        if (selectedTab == 1) {
            attachMyReportPage(repository.observeMyLost(uid), false, "lostItems", uid, generation);
            return;
        }
        if (selectedTab == 2) {
            attachMyReportPage(repository.observeMyFound(uid), true, "foundItems", uid, generation);
            return;
        }
        attachMyReportPage(repository.observeMyLost(uid), false, "lostItems", uid, generation);
        attachMyReportPage(repository.observeMyFound(uid), true, "foundItems", uid, generation);
    }

    private void attachMyReportPage(
            Query query,
            boolean found,
            String path,
            String uid,
            int generation
    ) {
        MyReportPage page = new MyReportPage(query);
        page.listener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isCurrentQuery(generation)) return;
                page.items.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    LostFoundItem item = LostFoundRepository.mapItem(child, found);
                    if (item != null) page.items.add(item);
                }
                page.loaded = true;
                page.error = null;
                items.clear();
                boolean allLoaded = true;
                String reportError = null;
                for (MyReportPage reportPage : myReportPages) {
                    items.addAll(reportPage.items);
                    allLoaded &= reportPage.loaded;
                    if (reportError == null) reportError = reportPage.error;
                }
                if (allLoaded) binding.itemsProgress.setVisibility(View.GONE);
                if (reportError == null) {
                    binding.itemsError.setVisibility(View.GONE);
                    binding.itemsRetry.setVisibility(View.GONE);
                } else {
                    showError(reportError);
                }
                renderItems();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (!isCurrentQuery(generation)) return;
                page.loaded = true;
                page.error = AuthErrorMessages.fromDatabase(
                        error, path + " reporterId=" + uid);
                binding.itemsProgress.setVisibility(View.GONE);
                showError(page.error);
            }
        };
        myReportPages.add(page);
        query.addValueEventListener(page.listener);
    }

    private void renderItems() {
        if (binding == null || itemAdapter == null) return;
        List<LostFoundItem> visible = new ArrayList<>();
        String query = myReports || binding.itemSearch.getText() == null
                ? ""
                : binding.itemSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
        for (LostFoundItem item : items) {
            if (!myReports) {
                if (!matches(item.getName(), query) && !matches(item.getDescription(), query)) {
                    continue;
                }
                if (!selectedCategoryId.isEmpty()
                        && !selectedCategoryId.equals(item.getItemCategory())) continue;
                if (!selectedLocationId.isEmpty()
                        && !selectedLocationId.equals(item.getLocationId())) continue;
                if (!selectedStatus.isEmpty()
                        && !selectedStatus.equals(item.getStatus())) continue;
                if (selectedStatus.isEmpty()
                        && LostFoundItem.STATUS_RETURNED.equals(item.getStatus())) continue;
            }
            visible.add(item);
        }
        visible.sort((left, right) -> {
            int order = Long.compare(eventTime(left), eventTime(right));
            return oldestFirst ? order : -order;
        });
        itemAdapter.submitList(visible);
        binding.itemsEmptyContainer.setVisibility(visible.isEmpty() ? View.VISIBLE : View.GONE);
        binding.reportLostAction.setVisibility(myReports ? View.VISIBLE : View.GONE);
        binding.reportFoundAction.setVisibility(myReports ? View.VISIBLE : View.GONE);
        if (visible.isEmpty()) {
            binding.itemsEmpty.setText(emptyMessage());
        }
        updateActiveFilterChips();
    }

    private int emptyMessage() {
        if (!myReports) return R.string.lost_found_no_browse_items;
        if (selectedTab == 1) return R.string.lost_found_no_lost_reports;
        if (selectedTab == 2) return R.string.lost_found_no_found_reports;
        return R.string.lost_found_no_reports;
    }

    private void clearFilters() {
        if (binding == null) return;
        selectedCategoryId = "";
        selectedLocationId = "";
        selectedStatus = "";
        oldestFirst = false;
        binding.itemSearch.setText("");
        binding.categoryFilter.setText(getString(R.string.lost_found_all_categories), false);
        binding.locationFilter.setText(getString(R.string.lost_found_all_locations), false);
        binding.statusFilter.setText(getString(R.string.lost_found_all_statuses), false);
        binding.dateSort.setText(getString(R.string.lost_found_newest_first), false);
        if (activeFilterBinding != null) {
            activeFilterBinding.categoryFilter.setText(
                    getString(R.string.lost_found_all_categories), false);
            activeFilterBinding.locationFilter.setText(
                    getString(R.string.lost_found_all_locations), false);
            activeFilterBinding.statusFilter.setText(
                    getString(R.string.lost_found_all_statuses), false);
            activeFilterBinding.dateSort.setText(
                    getString(R.string.lost_found_newest_first), false);
        }
        renderItems();
    }

    private void updateFilterText() {
        if (binding == null) return;
        statusFilterAdapter.clear();
        statusFilterAdapter.addAll(statusOptions());
        dateSortAdapter.clear();
        dateSortAdapter.addAll(dateSortOptions());
        FilterOption selectedStatusOption = findOption(statusFilterAdapter, selectedStatus);
        binding.statusFilter.setText(selectedStatusOption == null
                ? getString(R.string.lost_found_all_statuses)
                : selectedStatusOption.label, false);
        binding.dateSort.setText(getString(oldestFirst
                ? R.string.lost_found_oldest_first : R.string.lost_found_newest_first), false);
        if (activeFilterBinding != null) {
            activeFilterBinding.statusFilter.setText(selectedStatusOption == null
                    ? getString(R.string.lost_found_all_statuses)
                    : selectedStatusOption.label, false);
            activeFilterBinding.dateSort.setText(getString(oldestFirst
                    ? R.string.lost_found_oldest_first : R.string.lost_found_newest_first), false);
        }
        updateActiveFilterChips();
    }

    private void updateActiveFilterChips() {
        if (binding == null) return;
        binding.activeFilters.removeAllViews();
        List<String> labels = new ArrayList<>();
        FilterOption category = findOption(categoryFilterAdapter, selectedCategoryId);
        if (category != null && !category.value.isEmpty()) {
            labels.add(getString(R.string.lost_found_category_label) + ": " + category.label);
        }
        FilterOption location = findOption(locationFilterAdapter, selectedLocationId);
        if (location != null && !location.value.isEmpty()) {
            labels.add(getString(R.string.lost_found_location_label) + ": " + location.label);
        }
        FilterOption status = findOption(statusFilterAdapter, selectedStatus);
        if (status != null && !status.value.isEmpty()) labels.add(status.label);
        if (oldestFirst) labels.add(getString(R.string.lost_found_oldest_first));
        for (String label : labels) {
            Chip chip = new Chip(requireContext());
            chip.setText(label);
            chip.setTextAppearance(R.style.TextAppearance_UniFix_Chip);
            chip.setTextColor(ContextCompat.getColor(requireContext(), R.color.primary_text));
            chip.setChipBackgroundColorResource(R.color.secondary_background);
            chip.setCheckable(false);
            chip.setClickable(false);
            binding.activeFilters.addView(chip);
        }
        binding.activeFilters.setVisibility(labels.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private List<FilterOption> statusOptions() {
        List<FilterOption> options = new ArrayList<>();
        options.add(new FilterOption("", getString(R.string.lost_found_all_statuses)));
        options.add(new FilterOption(
                LostFoundItem.STATUS_OPEN, getString(R.string.lost_found_status_open_value)));
        options.add(new FilterOption(
                LostFoundItem.STATUS_MATCHED, getString(R.string.lost_found_status_matched_value)));
        options.add(new FilterOption(
                LostFoundItem.STATUS_RETURNED, getString(R.string.lost_found_status_returned_value)));
        return options;
    }

    private List<FilterOption> dateSortOptions() {
        return new ArrayList<>(java.util.Arrays.asList(
                new FilterOption("newest", getString(R.string.lost_found_newest_first)),
                new FilterOption("oldest", getString(R.string.lost_found_oldest_first))));
    }

    private void showError(String message) {
        if (binding == null) return;
        binding.itemsError.setText(message);
        binding.itemsError.setVisibility(View.VISIBLE);
        binding.itemsRetry.setVisibility(View.VISIBLE);
    }

    private void clearBrowsePages() {
        for (BrowsePage page : browsePages) {
            if (page.listener != null) page.query.removeEventListener(page.listener);
        }
        browsePages.clear();
        browseItems.clear();
        hasMoreBrowseItems = false;
        loadingMoreBrowseItems = false;
        olderBrowsePageLoaded = false;
        if (binding != null) {
            binding.itemsLoadMore.setVisibility(View.GONE);
            binding.itemsLoadMore.setEnabled(true);
            binding.itemsLoadMore.setText(R.string.lost_found_load_more);
        }
    }

    private void clearMyReportPages() {
        for (MyReportPage page : myReportPages) {
            if (page.listener != null) page.query.removeEventListener(page.listener);
        }
        myReportPages.clear();
    }

    private void updateLoadMoreButton() {
        if (binding == null) return;
        binding.itemsLoadMore.setEnabled(!loadingMoreBrowseItems);
        binding.itemsLoadMore.setText(loadingMoreBrowseItems
                ? R.string.lost_found_loading_more : R.string.lost_found_load_more);
        binding.itemsLoadMore.setVisibility(
                hasMoreBrowseItems && !myReports ? View.VISIBLE : View.GONE);
    }

    private boolean isCurrentQuery(int generation) {
        return isAdded() && binding != null && generation == queryGeneration;
    }

    private void openItem(@NonNull LostFoundItem item) {
        Bundle arguments = new Bundle();
        arguments.putString(LostFoundArguments.ITEM_ID, item.getItemId());
        arguments.putString(
                LostFoundArguments.ITEM_KIND,
                item.getIsFound() ? "foundItems" : "lostItems");
        arguments.putBoolean(LostFoundArguments.IS_REPORT, myReports);
        NavHostFragment.findNavController(this).navigate(
                myReports
                        ? R.id.action_lostFoundMyReports_to_lostFoundReportDetails
                        : R.id.action_lostFoundBrowse_to_lostFoundItemDetails,
                arguments);
    }

    private void removeCatalogListeners() {
        if (categoriesQuery != null && categoriesListener != null) {
            categoriesQuery.removeEventListener(categoriesListener);
        }
        if (locationsQuery != null && locationsListener != null) {
            locationsQuery.removeEventListener(locationsListener);
        }
        categoriesQuery = null;
        locationsQuery = null;
        categoriesListener = null;
        locationsListener = null;
    }

    private static boolean matches(String value, String query) {
        return query.isEmpty() || value != null && value.toLowerCase(Locale.ROOT).contains(query);
    }

    private static long eventTime(LostFoundItem item) {
        if (item.getLostAt() != null) return item.getLostAt();
        if (item.getFoundAt() != null) return item.getFoundAt();
        return item.getCreatedAt();
    }

    private static String locationLabel(Location location) {
        List<String> parts = new ArrayList<>();
        addPart(parts, location.getBuilding());
        addPart(parts, location.getFloor());
        addPart(parts, location.getRoom());
        return parts.isEmpty() ? null : android.text.TextUtils.join(", ", parts);
    }

    private static void addPart(List<String> parts, String value) {
        String part = trimToNull(value);
        if (part != null) parts.add(part);
    }

    @Nullable
    private static String trimToNull(@Nullable String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static boolean containsValue(List<FilterOption> options, String value) {
        if (value == null || value.isEmpty()) return true;
        for (FilterOption option : options) {
            if (value.equals(option.value)) return true;
        }
        return false;
    }

    @Nullable
    private static FilterOption findOption(ArrayAdapter<FilterOption> adapter, String value) {
        for (int index = 0; index < adapter.getCount(); index++) {
            FilterOption option = adapter.getItem(index);
            if (option != null && value.equals(option.value)) return option;
        }
        return null;
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        outState.putInt("lost_found_items.tab", selectedTab);
        outState.putString("lost_found_items.category", selectedCategoryId);
        outState.putString("lost_found_items.location", selectedLocationId);
        outState.putString("lost_found_items.status", selectedStatus);
        outState.putBoolean("lost_found_items.oldest", oldestFirst);
        super.onSaveInstanceState(outState);
    }

    @Override
    public void onDestroyView() {
        queryGeneration++;
        removeCatalogListeners();
        clearBrowsePages();
        clearMyReportPages();
        if (filterDialog != null) {
            filterDialog.dismiss();
            filterDialog = null;
        }
        activeFilterBinding = null;
        if (binding != null) binding.itemsList.setAdapter(null);
        itemAdapter = null;
        binding = null;
        super.onDestroyView();
    }

    private static final class FilterOption {
        private static final java.util.Comparator<FilterOption> LABEL_ORDER =
                (left, right) -> String.CASE_INSENSITIVE_ORDER.compare(left.label, right.label);
        private final String value;
        private final String label;

        private FilterOption(String value, String label) {
            this.value = value;
            this.label = label;
        }

        @NonNull
        @Override
        public String toString() {
            return label;
        }
    }

    private static final class BrowsePage {
        private final Query query;
        private ValueEventListener listener;
        private boolean loaded;

        private BrowsePage(Query query) {
            this.query = query;
        }

    }

    private static final class MyReportPage {
        private final Query query;
        private final List<LostFoundItem> items = new ArrayList<>();
        private ValueEventListener listener;
        private boolean loaded;
        private String error;

        private MyReportPage(Query query) {
            this.query = query;
        }
    }
}
