package com.unifix.fragments;

import android.os.Bundle;
import android.text.InputType;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;
import com.unifix.R;
import com.unifix.adapters.CatalogAdapter;
import com.unifix.databinding.FragmentCatalogManagementBinding;
import com.unifix.models.CatalogRow;
import com.unifix.models.Category;
import com.unifix.models.Location;
import com.unifix.models.User;
import com.unifix.repositories.CatalogRepository;
import com.unifix.services.AuthErrorMessages;
import com.unifix.services.AuthNavigator;
import com.unifix.services.FirebaseServices;
import com.unifix.services.UserSession;
import com.unifix.utils.SpinnerSelectionListener;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class CatalogManagementFragment extends Fragment {
    private FragmentCatalogManagementBinding binding;
    private final CatalogRepository repository = new CatalogRepository();
    private final List<Category> categories = new ArrayList<>();
    private final List<Location> locations = new ArrayList<>();
    private CatalogAdapter adapter;
    private boolean categoryMode;
    private boolean itemCategoryMode;
    private String catalogType;
    private String searchText = "";
    private boolean saving;
    private boolean catalogLoaded;
    private Query catalogQuery;
    private ValueEventListener catalogListener;

    public CatalogManagementFragment() {
        super(R.layout.fragment_catalog_management);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentCatalogManagementBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        User user = UserSession.getCurrentUser();
        if (user == null || !User.ROLE_ADMIN.equals(user.getRole()) || !user.getIsActive()) {
            AuthNavigator.openLogin(this, getString(R.string.staff_admin_required));
            return;
        }
        catalogType = getArguments() == null
                ? "categories"
                : getArguments().getString("catalogType", "categories");
        categoryMode = !"locations".equals(catalogType);
        itemCategoryMode = "itemCategories".equals(catalogType);
        binding.toolbar.getRoot().setTitle(itemCategoryMode
                ? R.string.manage_item_categories
                : categoryMode ? R.string.manage_categories : R.string.manage_locations);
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
        binding.addItemButton.setText(categoryMode ? R.string.category_add_action
                : R.string.location_add_action);
        binding.addDefaultsButton.setVisibility(View.VISIBLE);
        binding.addDefaultsButton.setOnClickListener(ignored -> confirmAddDefaults());
        binding.addItemButton.setEnabled(false);
        binding.addItemButton.setOnClickListener(ignored -> showEditor(null));
        adapter = new CatalogAdapter(new CatalogAdapter.OnCatalogActionListener() {
            @Override
            public void onEdit(@NonNull CatalogRow row) {
                showEditor(row.getId());
            }

            @Override
            public void onToggleActive(@NonNull CatalogRow row) {
                toggleActive(row);
            }
        });
        binding.catalogList.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.catalogList.setAdapter(adapter);
        binding.retryButton.setOnClickListener(ignored -> load());
        binding.searchCatalog.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence value, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence value, int start, int before, int count) {
                searchText = value.toString().trim().toLowerCase(Locale.ROOT);
                renderCurrentCatalog();
            }

            @Override
            public void afterTextChanged(Editable value) {
            }
        });
        binding.catalogStatusFilter.setAdapter(new ArrayAdapter<>(
                requireContext(),
                android.R.layout.simple_spinner_dropdown_item,
                new String[]{
                        getString(R.string.filter_all),
                        getString(R.string.catalog_active),
                        getString(R.string.catalog_inactive)
                }));
        binding.catalogStatusFilter.setOnItemSelectedListener(
                new SpinnerSelectionListener(this::renderCurrentCatalog));
        load();
    }

    private void load() {
        if (binding == null) {
            return;
        }
        removeCatalogListener();
        binding.catalogProgress.setVisibility(View.VISIBLE);
        catalogLoaded = false;
        binding.addItemButton.setEnabled(false);
        binding.catalogMessage.setVisibility(View.GONE);
        binding.retryButton.setVisibility(View.GONE);
        String path = categoryMode
                ? itemCategoryMode ? "itemCategories" : "categories"
                : "locations";
        catalogQuery = categoryMode
                ? FirebaseServices.database().getReference(path).orderByChild("name")
                : FirebaseServices.database().getReference(path).orderByChild("building");
        catalogListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded() || binding == null) return;
                binding.catalogProgress.setVisibility(View.GONE);
                binding.catalogMessage.setVisibility(View.GONE);
                categories.clear();
                locations.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    if (categoryMode) {
                        Category category = child.getValue(Category.class);
                        if (category != null) {
                            if (category.getCategoryId() == null) {
                                category.setCategoryId(child.getKey());
                            }
                            categories.add(category);
                        }
                    } else {
                        Location location = child.getValue(Location.class);
                        if (location != null) {
                            if (location.getLocationId() == null) {
                                location.setLocationId(child.getKey());
                            }
                            locations.add(location);
                        }
                    }
                }
                catalogLoaded = true;
                binding.addItemButton.setEnabled(true);
                renderCurrentCatalog();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (!isAdded() || binding == null) return;
                binding.catalogProgress.setVisibility(View.GONE);
                catalogLoaded = false;
                binding.addItemButton.setEnabled(false);
                showError(AuthErrorMessages.fromDatabase(error.toException(), path));
            }
        };
        catalogQuery.addValueEventListener(catalogListener);
    }

    private void renderCurrentCatalog() {
        if (categoryMode) renderCategories();
        else renderLocations();
    }

    private void renderCategories() {
        List<CatalogRow> rows = new ArrayList<>();
        for (Category category : categories) {
            String name = nullToEmpty(category.getName());
            String description = nullToEmpty(category.getDescription());
            if (matchesStatus(category.getIsActive())
                    && matchesSearch(name, description)) {
                rows.add(new CatalogRow(category.getCategoryId(), name, description,
                        category.getIsActive()));
            }
        }
        adapter.submitList(rows);
        showEmptyIfNeeded(rows.isEmpty());
    }

    private void renderLocations() {
        List<CatalogRow> rows = new ArrayList<>();
        for (Location location : locations) {
            String label = locationLabel(location);
            String description = nullToEmpty(location.getDescription());
            if (matchesStatus(location.getIsActive())
                    && matchesSearch(label, description)) {
                rows.add(new CatalogRow(location.getLocationId(), label, description,
                        location.getIsActive()));
            }
        }
        adapter.submitList(rows);
        showEmptyIfNeeded(rows.isEmpty());
    }

    private boolean matchesSearch(String title, String details) {
            return searchText.isEmpty()
                    || title.toLowerCase(Locale.ROOT).contains(searchText)
                    || details.toLowerCase(Locale.ROOT).contains(searchText);
        }

    private boolean matchesStatus(boolean active) {
        if (binding == null || binding.catalogStatusFilter.getSelectedItemPosition() == 0) {
            return true;
        }
        return binding.catalogStatusFilter.getSelectedItemPosition() == 1
                ? active : !active;
    }

    private void removeCatalogListener() {
        if (catalogQuery != null && catalogListener != null) {
            catalogQuery.removeEventListener(catalogListener);
        }
        catalogQuery = null;
        catalogListener = null;
    }

    private void confirmAddDefaults() {
            if (saving || binding == null || !catalogLoaded) return;
            int message = itemCategoryMode ? R.string.catalog_defaults_item_confirmation
                    : categoryMode ? R.string.catalog_defaults_category_confirmation
                    : R.string.catalog_defaults_location_confirmation;
            new MaterialAlertDialogBuilder(requireContext())
                    .setTitle(R.string.catalog_add_defaults)
                    .setMessage(message)
                    .setNegativeButton(android.R.string.cancel, null)
                    .setPositiveButton(R.string.continue_action, (dialog, which) -> addDefaults())
                    .show();
        }

    private void addDefaults() {
            if (saving || binding == null || !catalogLoaded) return;
            saving = true;
            binding.addItemButton.setEnabled(false);
            binding.addDefaultsButton.setEnabled(false);
            FirebaseServices.awaitDatabaseConnection().addOnCompleteListener(
                    requireActivity(), connectionTask -> {
                        if (!isAdded() || binding == null) return;
                        if (!connectionTask.isSuccessful()
                                || !Boolean.TRUE.equals(connectionTask.getResult())) {
                            finishSave();
                            showError(getString(R.string.offline_submission_blocked));
                            return;
                        }
                        com.google.android.gms.tasks.Task<Void> task = categoryMode
                                ? repository.addMissingDefaultCategories(
                                        itemCategoryMode, defaultCategories(itemCategoryMode))
                                : repository.addMissingDefaultLocations(defaultLocations());
                        task.addOnCompleteListener(requireActivity(), result -> {
                            if (!isAdded() || binding == null) return;
                            finishSave();
                            if (!result.isSuccessful()) {
                                showError(AuthErrorMessages.fromDatabase(result.getException()));
                                return;
                            }
                            Snackbar.make(binding.getRoot(), R.string.catalog_defaults_added,
                                    Snackbar.LENGTH_LONG).show();
                            load();
                        });
                    });
        }

    private List<Category> defaultCategories(boolean itemCategoriesOnly) {
            String[] ids = itemCategoriesOnly
                    ? new String[]{"cat_lf_documents", "cat_lf_books_notebooks", "cat_lf_electronics",
                        "cat_lf_bags", "cat_lf_keys", "cat_lf_wallets", "cat_lf_clothing",
                        "cat_lf_stationery", "cat_lf_other"}
                    : new String[]{"cat_electrical", "cat_computer_it", "cat_internet_wifi",
                        "cat_classroom_equipment", "cat_furniture", "cat_laboratory_equipment",
                        "cat_water_supply", "cat_cleanliness", "cat_infrastructure", "cat_other"};
            String[] names = itemCategoriesOnly
                    ? new String[]{"Identity Cards", "Books and Notebooks", "Electronics", "Bags",
                        "Keys", "Wallets", "Clothing", "Stationery", "Other"}
                    : new String[]{"Electrical", "Computer and IT", "Internet and Wi-Fi",
                        "Classroom Equipment", "Furniture", "Laboratory Equipment", "Water Supply",
                        "Cleanliness", "Infrastructure", "Other"};
            List<Category> defaults = new ArrayList<>();
            for (int i = 0; i < ids.length; i++) {
                Category category = new Category();
                category.setCategoryId(ids[i]);
                category.setName(names[i]);
                category.setDescription(names[i] + (itemCategoriesOnly ? "" : " problems"));
                category.setIsActive(true);
                defaults.add(category);
            }
            return defaults;
        }

    private List<Location> defaultLocations() {
            String[] ids = {"loc_classroom", "loc_computer_laboratory", "loc_library",
                    "loc_college_canteen", "loc_seminar_hall", "loc_college_corridor",
                    "loc_administrative_office"};
            String[] names = {"Classroom", "Computer Laboratory", "Library", "College Canteen",
                    "Seminar Hall", "College Corridor", "Administrative Office"};
            List<Location> defaults = new ArrayList<>();
            for (int i = 0; i < ids.length; i++) {
                Location location = new Location();
                location.setLocationId(ids[i]);
                location.setBuilding(names[i]);
                location.setFloor("");
                location.setRoom("");
                location.setDescription(names[i]);
                location.setIsActive(true);
                defaults.add(location);
            }
            return defaults;
        }

    private void showEmptyIfNeeded(boolean empty) {
        if (empty) {
            binding.catalogMessage.setText(R.string.catalog_empty);
            binding.catalogMessage.setVisibility(View.VISIBLE);
        } else {
            binding.catalogMessage.setVisibility(View.GONE);
        }
    }

    private void showEditor(@Nullable String id) {
        if (saving || binding == null || !catalogLoaded) return;
        Category category = categoryMode ? findCategory(id) : null;
        Location location = categoryMode ? null : findLocation(id);
        if (id != null && categoryMode && category == null
                || id != null && !categoryMode && location == null) {
            showError(getString(R.string.record_changed_refresh));
            return;
        }
        LinearLayout form = new LinearLayout(requireContext());
        form.setOrientation(LinearLayout.VERTICAL);
        int sidePadding = getResources().getDimensionPixelSize(R.dimen.space_4);
        form.setPadding(sidePadding, sidePadding, sidePadding, 0);

        TextInputLayout first = input(
                categoryMode ? R.string.category_name_label : R.string.location_building_label,
                categoryMode ? R.string.category_name_hint : R.string.location_building_hint,
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        TextInputLayout second = categoryMode
                ? input(R.string.category_description_label, R.string.category_description_hint,
                        InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES)
                : input(R.string.location_floor_label, R.string.location_floor_hint,
                        InputType.TYPE_CLASS_TEXT);
        TextInputLayout third = categoryMode
                ? null
                : input(R.string.location_room_label, R.string.location_room_hint,
                        InputType.TYPE_CLASS_TEXT);
        TextInputLayout fourth = categoryMode
                ? null
                : input(R.string.location_description_label, R.string.location_description_hint,
                        InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        form.addView(first);
        form.addView(second);
        if (third != null) form.addView(third);
        if (fourth != null) form.addView(fourth);

        if (category != null) {
            value(first).setText(category.getName());
            value(second).setText(category.getDescription());
        } else if (location != null) {
            value(first).setText(location.getBuilding());
            value(second).setText(location.getFloor());
            value(third).setText(location.getRoom());
            value(fourth).setText(location.getDescription());
        }

        MaterialAlertDialogBuilder dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(categoryMode
                        ? (id == null ? R.string.category_add_action : R.string.category_edit_title)
                        : (id == null ? R.string.location_add_action : R.string.location_edit_title))
                .setView(form)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.save_action, null);
        androidx.appcompat.app.AlertDialog alertDialog = dialog.create();
        alertDialog.setOnShowListener(ignored ->
                alertDialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
                        .setOnClickListener(button -> saveItem(
                                id,
                                first,
                                second,
                                third,
                                fourth,
                                alertDialog)));
        alertDialog.show();
    }

    private TextInputLayout input(int label, int hint, int inputType) {
        TextInputLayout layout = new TextInputLayout(
                requireContext(),
                null,
                com.google.android.material.R.attr.textInputOutlinedStyle);
        layout.setHint(getString(label));
        layout.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        LinearLayout.LayoutParams layoutParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        layoutParams.topMargin = getResources().getDimensionPixelSize(R.dimen.space_2);
        layout.setLayoutParams(layoutParams);
        TextInputEditText editText = new TextInputEditText(layout.getContext());
        editText.setHint(hint);
        editText.setInputType(inputType);
        editText.setMaxLines(categoryMode && label == R.string.category_description_label ? 4 : 1);
        layout.addView(editText);
        return layout;
    }

    private void saveItem(
            String id,
            TextInputLayout first,
            TextInputLayout second,
            TextInputLayout third,
            TextInputLayout fourth,
            androidx.appcompat.app.AlertDialog dialog
    ) {
        if (saving || binding == null) return;
        String firstValue = text(value(first)).trim();
        String secondValue = text(value(second)).trim();
        String thirdValue = third == null ? "" : text(value(third)).trim();
        String fourthValue = fourth == null ? "" : text(value(fourth)).trim();
        if (categoryMode) {
            first.setError(firstValue.length() < 2 || firstValue.length() > 80
                    ? getString(R.string.category_name_error)
                    : duplicateCategory(firstValue, id)
                            ? getString(R.string.catalog_duplicate_error)
                            : null);
            second.setError(secondValue.length() > 300
                    ? getString(R.string.catalog_description_error)
                    : null);
            if (first.getError() != null || second.getError() != null) return;
        } else {
            first.setError(firstValue.isEmpty() || firstValue.length() > 80
                    ? getString(R.string.location_building_error)
                    : duplicateLocation(firstValue, secondValue, thirdValue, id)
                            ? getString(R.string.catalog_duplicate_error)
                            : null);
            second.setError(secondValue.length() > 40
                    ? getString(R.string.location_field_error)
                    : null);
            third.setError(thirdValue.length() > 40
                    ? getString(R.string.location_field_error)
                    : null);
            fourth.setError(fourthValue.length() > 300
                    ? getString(R.string.catalog_description_error)
                    : null);
            if (first.getError() != null
                    || second.getError() != null
                    || third.getError() != null
                    || fourth.getError() != null) return;
        }
        saving = true;
        binding.addItemButton.setEnabled(false);
        FirebaseServices.awaitDatabaseConnection().addOnCompleteListener(
                requireActivity(),
                connectionTask -> {
                    if (!isAdded() || binding == null) return;
                    if (!connectionTask.isSuccessful()
                            || !Boolean.TRUE.equals(connectionTask.getResult())) {
                        finishSave();
                        showError(getString(R.string.offline_submission_blocked));
                        return;
                    }
                    com.google.android.gms.tasks.Task<Void> saveTask;
                    if (categoryMode) {
                        Category item = findCategory(id);
                        if (id != null && item == null) {
                            finishSave();
                            showError(getString(R.string.record_changed_refresh));
                            return;
                        }
                        if (item == null) item = new Category();
                        item.setName(firstValue);
                        item.setDescription(secondValue);
                        saveTask = itemCategoryMode
                                ? repository.saveItemCategory(item)
                                : repository.saveCategory(item);
                    } else {
                        Location item = findLocation(id);
                        if (id != null && item == null) {
                            finishSave();
                            showError(getString(R.string.record_changed_refresh));
                            return;
                        }
                        if (item == null) item = new Location();
                        item.setBuilding(firstValue);
                        item.setFloor(secondValue);
                        item.setRoom(thirdValue);
                        item.setDescription(fourthValue);
                        saveTask = repository.saveLocation(item);
                    }
                    saveTask.addOnCompleteListener(requireActivity(), task -> {
                        if (!isAdded() || binding == null) return;
                        finishSave();
                        if (!task.isSuccessful()) {
                            showError(AuthErrorMessages.fromDatabase(task.getException()));
                            return;
                        }
                        dialog.dismiss();
                        Snackbar.make(binding.getRoot(), R.string.catalog_saved, Snackbar.LENGTH_LONG)
                                .show();
                        load();
                    });
                });
    }

    private void toggleActive(@NonNull CatalogRow row) {
        if (saving || binding == null || !catalogLoaded) return;
        String action = row.isActive()
                ? getString(R.string.catalog_deactivate)
                : getString(R.string.catalog_activate);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(action)
                .setMessage(getString(R.string.catalog_toggle_confirmation, row.getTitle(), action))
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(action, (dialog, which) -> setActive(row))
                .show();
    }

    private void setActive(CatalogRow row) {
        if (saving || binding == null || !catalogLoaded) return;
        saving = true;
        binding.addItemButton.setEnabled(false);
        FirebaseServices.awaitDatabaseConnection().addOnCompleteListener(
                requireActivity(),
                connectionTask -> {
                    if (!isAdded() || binding == null) return;
                    if (!connectionTask.isSuccessful()
                            || !Boolean.TRUE.equals(connectionTask.getResult())) {
                        finishSave();
                        showError(getString(R.string.offline_submission_blocked));
                        return;
                    }
                    com.google.android.gms.tasks.Task<Void> update;
                    if (categoryMode) {
                        Category category = findCategory(row.getId());
                        if (category == null) {
                            finishSave();
                            showError(getString(R.string.record_changed_refresh));
                            return;
                        }
                        update = itemCategoryMode
                                ? repository.setItemCategoryActive(category, !row.isActive())
                                : repository.setCategoryActive(category, !row.isActive());
                    } else {
                        Location location = findLocation(row.getId());
                        if (location == null) {
                            finishSave();
                            showError(getString(R.string.record_changed_refresh));
                            return;
                        }
                        update = repository.setLocationActive(location, !row.isActive());
                    }
                    update.addOnCompleteListener(requireActivity(), task -> {
                        if (!isAdded() || binding == null) return;
                        finishSave();
                        if (!task.isSuccessful()) {
                            showError(AuthErrorMessages.fromDatabase(task.getException()));
                            return;
                        }
                        Snackbar.make(binding.getRoot(), R.string.catalog_saved, Snackbar.LENGTH_LONG)
                                .show();
                        load();
                    });
                });
    }

    private void finishSave() {
        saving = false;
        if (binding != null) {
            binding.addItemButton.setEnabled(catalogLoaded);
            binding.addDefaultsButton.setEnabled(catalogLoaded);
        }
    }

    private void showError(String message) {
        binding.catalogMessage.setText(message);
        binding.catalogMessage.setVisibility(View.VISIBLE);
        binding.retryButton.setVisibility(View.VISIBLE);
    }

    private boolean duplicateCategory(String name, String id) {
        String normalized = normalize(name);
        for (Category category : categories) {
            if (!category.getCategoryId().equals(id)
                    && normalize(category.getName()).equals(normalized)) {
                return true;
            }
        }
        return false;
    }

    private boolean duplicateLocation(String building, String floor, String room, String id) {
        for (Location location : locations) {
            boolean sameLocation = normalize(building).equals(normalize(location.getBuilding()))
                    && normalize(floor).equals(normalize(location.getFloor()))
                    && normalize(room).equals(normalize(location.getRoom()));
            if (sameLocation && !location.getLocationId().equals(id)) return true;
        }
        return false;
    }

    private Category findCategory(String id) {
        if (id == null) return null;
        for (Category category : categories) {
            if (id.equals(category.getCategoryId())) return category;
        }
        return null;
    }

    private Location findLocation(String id) {
        if (id == null) return null;
        for (Location location : locations) {
            if (id.equals(location.getLocationId())) return location;
        }
        return null;
    }

    private static String normalize(String value) {
        return nullToEmpty(value).trim().replaceAll("\\s+", " ").toLowerCase(Locale.ROOT);
    }

    private static TextInputEditText value(TextInputLayout layout) {
        return (TextInputEditText) layout.getEditText();
    }

    private static String text(EditText editText) {
        return editText.getText() == null ? "" : editText.getText().toString();
    }

    private static String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private static String locationLabel(Location location) {
        StringBuilder label = new StringBuilder(location.getBuilding());
        if (location.getFloor() != null && !location.getFloor().isEmpty()) {
            label.append(" · ").append(location.getFloor());
        }
        if (location.getRoom() != null && !location.getRoom().isEmpty()) {
            label.append(" · ").append(location.getRoom());
        }
        return label.toString();
    }

    @Override
    public void onDestroyView() {
        removeCatalogListener();
        if (binding != null) binding.catalogList.setAdapter(null);
        adapter = null;
        binding = null;
        super.onDestroyView();
    }
}
