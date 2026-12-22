package com.unifix.fragments;

import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;
import com.unifix.R;
import com.unifix.adapters.LostFoundAdapter;
import com.unifix.databinding.FragmentLostFoundBinding;
import com.unifix.models.Category;
import com.unifix.models.Location;
import com.unifix.models.LostFoundItem;
import com.unifix.repositories.LostFoundRepository;
import com.unifix.services.AuthErrorMessages;
import com.unifix.services.FirebaseServices;
import com.unifix.services.UserSession;
import com.unifix.utils.PhotoAttachmentController;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class LostFoundFragment extends Fragment {
    private static final String STATE_EVENT_TIME = "lost_found.event_time";

    private FragmentLostFoundBinding binding;
    private final LostFoundRepository repository = new LostFoundRepository();
    private final Map<String, String> locationIds = new HashMap<>();
    private final Map<String, String> itemCategoryNamesById = new HashMap<>();
    private final Map<String, String> itemCategoryIdsByName = new HashMap<>();
    private long eventTime;
    private boolean submitting;
    private ValueEventListener reportsListener;
    private ValueEventListener itemCategoriesListener;
    private Query itemCategoriesQuery;
    private boolean itemCategoriesLoaded;
    private PhotoAttachmentController photoController;
    private LostFoundAdapter browseAdapter;
    private final List<LostFoundItem> browseItems = new ArrayList<>();
    private final List<String> itemCategoryNames = new ArrayList<>();

    public LostFoundFragment() {
        super(R.layout.fragment_lost_found);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            eventTime = savedInstanceState.getLong(STATE_EVENT_TIME);
        }
        photoController = new PhotoAttachmentController(this);
        photoController.restoreState(savedInstanceState);
    }

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentLostFoundBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        photoController.bind(binding.photoAttachment);
        binding.toolbar.getRoot().setTitle(R.string.nav_lost_found);
        binding.toolbar.getRoot().setNavigationIcon(R.drawable.ic_arrow_back);
        binding.toolbar.getRoot().setNavigationOnClickListener(
                ignored -> NavHostFragment.findNavController(this).navigateUp());
        binding.eventDate.setOnClickListener(ignored -> chooseDate());
        binding.eventTime.setOnClickListener(ignored -> chooseTime());
        binding.reportLost.setOnClickListener(ignored -> submit(false));
        binding.reportFound.setOnClickListener(ignored -> submit(true));
        binding.hubReportLost.setOnClickListener(ignored -> binding.reportLost.requestFocus());
        binding.hubReportFound.setOnClickListener(ignored -> binding.reportFound.requestFocus());
        binding.hubBrowse.setOnClickListener(ignored -> loadBrowse());
        binding.hubMyReports.setOnClickListener(ignored -> observeMyReports());
        binding.hubMatches.setOnClickListener(ignored -> loadPossibleMatches());
        binding.hubVerificationRequests.setOnClickListener(ignored -> loadVerificationRequests());
        browseAdapter = new LostFoundAdapter(item ->
                showBrowseItem(item));
        binding.browseList.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.browseList.setAdapter(browseAdapter);
        setupBrowseFilters();
        observeItemCategories();
        loadLocations();
        observeMyReports();
    }

    private void chooseDate() {
        Calendar calendar = Calendar.getInstance();
        if (eventTime > 0) calendar.setTimeInMillis(eventTime);
        new DatePickerDialog(requireContext(), (picker, year, month, day) -> {
            Calendar chosen = Calendar.getInstance();
            chosen.set(year, month, day, 12, 0, 0);
            chosen.set(Calendar.MILLISECOND, 0);
            eventTime = chosen.getTimeInMillis();
            binding.eventDate.setText(android.text.format.DateFormat.getLongDateFormat(
                    requireContext()).format(eventTime));
        }, calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void chooseTime() {
        Calendar calendar = Calendar.getInstance();
        new TimePickerDialog(requireContext(), (picker, hour, minute) -> {
            if (eventTime <= 0) {
                eventTime = System.currentTimeMillis();
            }
            Calendar chosen = Calendar.getInstance();
            chosen.setTimeInMillis(eventTime);
            chosen.set(Calendar.HOUR_OF_DAY, hour);
            chosen.set(Calendar.MINUTE, minute);
            chosen.set(Calendar.SECOND, 0);
            chosen.set(Calendar.MILLISECOND, 0);
            eventTime = chosen.getTimeInMillis();
            if (eventTime > System.currentTimeMillis()) {
                eventTime = System.currentTimeMillis();
            }
            binding.eventTime.setText(android.text.format.DateFormat
                    .getTimeFormat(requireContext()).format(eventTime));
        }, calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), true).show();
    }

    private void setupBrowseFilters() {
        binding.browseCategory.setAdapter(new ArrayAdapter<>(
                requireContext(), android.R.layout.simple_spinner_dropdown_item,
                new ArrayList<>(java.util.Collections.singletonList(
                        getString(R.string.lost_found_all_categories)))));
        binding.browseStatus.setAdapter(new ArrayAdapter<>(
                requireContext(),
                android.R.layout.simple_spinner_dropdown_item,
                new String[]{"All statuses", "open", "matched", "returned"}));
        binding.browseSearch.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                renderBrowse();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        binding.browseCategory.setOnItemSelectedListener(
                new com.unifix.utils.SpinnerSelectionListener(this::renderBrowse));
        binding.browseStatus.setOnItemSelectedListener(
                new com.unifix.utils.SpinnerSelectionListener(this::renderBrowse));
    }

    private void observeItemCategories() {
        itemCategoriesQuery = FirebaseServices.database().getReference("itemCategories");
        itemCategoriesListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded() || binding == null) return;
                itemCategoryNames.clear();
                itemCategoryNamesById.clear();
                itemCategoryIdsByName.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    Category category = child.getValue(Category.class);
                    if (category == null || category.getName() == null) continue;
                    String categoryId = category.getCategoryId() == null
                            ? child.getKey() : category.getCategoryId();
                    String name = category.getName().trim();
                    if (categoryId == null || name.isEmpty()) continue;
                    itemCategoryNamesById.put(categoryId, name);
                    if (category.getIsActive()) {
                        itemCategoryNames.add(name);
                        itemCategoryIdsByName.put(name, categoryId);
                    }
                }
                itemCategoryNames.sort(String.CASE_INSENSITIVE_ORDER);
                itemCategoriesLoaded = true;
                if (browseAdapter != null) {
                    browseAdapter.setCategoryNames(itemCategoryNamesById);
                }
                binding.categorySpinner.setAdapter(new ArrayAdapter<>(
                        requireContext(), android.R.layout.simple_spinner_dropdown_item,
                        new ArrayList<>(itemCategoryNames)));
                List<String> browseCategories = new ArrayList<>();
                browseCategories.add(getString(R.string.lost_found_all_categories));
                browseCategories.addAll(itemCategoryNames);
                binding.browseCategory.setAdapter(new ArrayAdapter<>(
                        requireContext(), android.R.layout.simple_spinner_dropdown_item,
                        browseCategories));
                if (itemCategoryNames.isEmpty()) {
                    showMessage(getString(R.string.lost_found_no_active_categories), true);
                } else if (binding.message.getText() != null
                        && getString(R.string.lost_found_no_active_categories)
                        .contentEquals(binding.message.getText())) {
                    binding.message.setVisibility(View.GONE);
                }
                renderBrowse();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (!isAdded() || binding == null) return;
                itemCategoriesLoaded = false;
                showMessage(AuthErrorMessages.fromDatabase(error, "itemCategories"), true);
            }
        };
        itemCategoriesQuery.addValueEventListener(itemCategoriesListener);
    }

    private void loadBrowse() {
        binding.browsePanel.setVisibility(View.VISIBLE);
        binding.progress.setVisibility(View.VISIBLE);
        binding.reportsEmpty.setVisibility(View.GONE);
        repository.getBrowseLost().continueWithTask(lostTask -> {
            if (!lostTask.isSuccessful()) throw lostTask.getException();
            return repository.getBrowseFound().continueWithTask(foundTask -> {
                if (!foundTask.isSuccessful()) throw foundTask.getException();
                browseItems.clear();
                for (DataSnapshot child : lostTask.getResult().getChildren()) {
                    LostFoundItem item = lostFoundItem(child, true);
                    if (item != null) browseItems.add(item);
                }
                for (DataSnapshot child : foundTask.getResult().getChildren()) {
                    LostFoundItem item = lostFoundItem(child, false);
                    if (item != null) browseItems.add(item);
                }
                browseItems.sort((left, right) -> Long.compare(
                        eventTime(right),
                        eventTime(left)));
                if (isAdded()) {
                    binding.progress.setVisibility(View.GONE);
                    renderBrowse();
                }
                return com.google.android.gms.tasks.Tasks.forResult(null);
            });
        }).addOnFailureListener(requireActivity(), error ->
                showMessage(AuthErrorMessages.fromDatabase(
                        error, "lostItems and foundItems"), true));
    }

    private LostFoundItem lostFoundItem(DataSnapshot child, boolean lost) {
        LostFoundItem item = new LostFoundItem();
        item.setItemId(child.child("itemId").getValue(String.class));
        item.setIsFound(!lost);
        item.setReporterId(child.child("reporterId").getValue(String.class));
        item.setName(child.child("name").getValue(String.class));
        item.setNameNormalized(child.child("nameNormalized").getValue(String.class));
        item.setItemCategory(child.child("itemCategory").getValue(String.class));
        item.setDescription(child.child("description").getValue(String.class));
        item.setLocationId(child.child("locationId").getValue(String.class));
        item.setStatus(child.child("status").getValue(String.class));
        Long created = child.child("createdAt").getValue(Long.class);
        item.setCreatedAt(created == null ? 0 : created);
        if (lost) {
            Long at = child.child("lostAt").getValue(Long.class);
            item.setLostAt(at);
        } else {
            Long at = child.child("foundAt").getValue(Long.class);
            item.setFoundAt(at);
        }
        return item.getItemId() == null ? null : item;
    }

    private static long eventTime(LostFoundItem item) {
        if (item.getLostAt() != null) return item.getLostAt();
        if (item.getFoundAt() != null) return item.getFoundAt();
        return item.getCreatedAt();
    }

    private void renderBrowse() {
        if (binding == null || browseAdapter == null) return;
        String query = binding.browseSearch.getText() == null
                ? ""
                : binding.browseSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
        int categoryPosition = binding.browseCategory.getSelectedItemPosition();
        int statusPosition = binding.browseStatus.getSelectedItemPosition();
        List<LostFoundItem> visible = new ArrayList<>();
        for (LostFoundItem item : browseItems) {
            if (!query.isEmpty()
                    && (item.getName() == null
                    || !item.getName().toLowerCase(Locale.ROOT).contains(query))) continue;
            if (categoryPosition > 0 && (categoryPosition - 1 >= itemCategoryNames.size()
                    || !itemCategoryNames.get(categoryPosition - 1)
                    .equals(categoryDisplayName(item.getItemCategory())))) continue;
            if (statusPosition > 0) {
                String status = statusPosition == 1 ? "open"
                        : statusPosition == 2 ? "matched" : "returned";
                if (!status.equals(item.getStatus())) continue;
            }
            visible.add(item);
        }
        browseAdapter.submitList(visible);
        binding.reportsEmpty.setVisibility(
                visible.isEmpty() ? View.VISIBLE : View.GONE);
        if (visible.isEmpty()) {
            binding.reportsEmpty.setText(R.string.lost_found_no_browse_items);
        }
    }

    private void showBrowseItem(LostFoundItem item) {
        showItemDetails(item, null);
    }

    private void loadPossibleMatches() {
        String uid = UserSession.getCurrentUser() == null
                ? null : UserSession.getCurrentUser().getUid();
        if (uid == null) return;
        binding.progress.setVisibility(View.VISIBLE);
        repository.getMyMatches(uid).addOnCompleteListener(requireActivity(), task -> {
            if (!isAdded() || binding == null) return;
            binding.progress.setVisibility(View.GONE);
            if (!task.isSuccessful() || task.getResult() == null) {
                showMessage(AuthErrorMessages.fromDatabase(
                        task.getException(), "userMatches/" + uid), true);
                return;
            }
            int count = (int) task.getResult().getChildrenCount();
            if (count == 0) {
                binding.reportsEmpty.setVisibility(View.VISIBLE);
                binding.reportsEmpty.setText(R.string.lost_found_no_matches);
                return;
            }
            binding.reportsEmpty.setVisibility(View.GONE);
            List<String> matchIds = new ArrayList<>();
            for (DataSnapshot child : task.getResult().getChildren()) {
                if (Boolean.TRUE.equals(child.getValue(Boolean.class))) {
                    String matchId = child.getKey();
                    if (matchId != null) matchIds.add(matchId);
                }
            }
            showMatchClaims(matchIds);
        });
    }

    private void showMatchClaims(List<String> matchIds) {
        String[] labels = matchIds.toArray(new String[0]);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.lost_found_possible_matches)
                .setItems(labels, (dialog, position) -> loadMatchDetails(labels[position]))
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    private void loadMatchDetails(String matchId) {
        repository.getMatch(matchId).addOnCompleteListener(requireActivity(), task -> {
            if (!isAdded() || binding == null || !task.isSuccessful()
                    || task.getResult() == null) return;
            String lostId = task.getResult().child("lostItemId").getValue(String.class);
            String foundId = task.getResult().child("foundItemId").getValue(String.class);
            if (lostId == null || foundId == null) return;
            com.google.android.gms.tasks.Task<DataSnapshot> lostTask =
                    repository.getItem("lostItems", lostId);
            com.google.android.gms.tasks.Task<DataSnapshot> foundTask =
                    repository.getItem("foundItems", foundId);
            com.google.android.gms.tasks.Tasks.whenAll(lostTask, foundTask)
                    .addOnCompleteListener(requireActivity(), result -> {
                        if (!isAdded() || binding == null || !result.isSuccessful()) return;
                        LostFoundItem lost = lostFoundItem(lostTask.getResult(), true);
                        LostFoundItem found = lostFoundItem(foundTask.getResult(), false);
                        if (lost == null || found == null) return;
                        showMatchDetails(lost, found);
                    });
        });
    }

    private void showMatchDetails(LostFoundItem lost, LostFoundItem found) {
        LinearLayout content = new LinearLayout(requireContext());
        content.setOrientation(LinearLayout.VERTICAL);
        content.addView(createItemDetails(lost));
        content.addView(createItemDetails(found));
        androidx.core.widget.NestedScrollView scroll =
                new androidx.core.widget.NestedScrollView(requireContext());
        scroll.setPadding(
                getResources().getDimensionPixelSize(R.dimen.space_4),
                getResources().getDimensionPixelSize(R.dimen.space_2),
                getResources().getDimensionPixelSize(R.dimen.space_4),
                getResources().getDimensionPixelSize(R.dimen.space_2));
        scroll.addView(content);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.lost_found_possible_matches)
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private void showItemDetails(LostFoundItem item, @Nullable LinearLayout parent) {
        View details = createItemDetails(item);
        if (parent != null) {
            parent.addView(details);
            return;
        }
        androidx.core.widget.NestedScrollView scroll =
                new androidx.core.widget.NestedScrollView(requireContext());
        scroll.setPadding(
                getResources().getDimensionPixelSize(R.dimen.space_4),
                getResources().getDimensionPixelSize(R.dimen.space_2),
                getResources().getDimensionPixelSize(R.dimen.space_4),
                getResources().getDimensionPixelSize(R.dimen.space_2));
        scroll.addView(details);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(item.getName())
                .setView(scroll)
                .setPositiveButton(android.R.string.ok, null)
                .show();
    }

    private View createItemDetails(LostFoundItem item) {
        LinearLayout content = new LinearLayout(requireContext());
        content.setOrientation(LinearLayout.VERTICAL);
        ImageView photo = new ImageView(requireContext());
        photo.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                getResources().getDimensionPixelSize(R.dimen.lost_found_detail_photo_height)));
        photo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        photo.setImageResource(R.drawable.ic_item_category);
        photo.setContentDescription(getString(R.string.lost_found_item_thumbnail));
        content.addView(photo);
        addDetailsText(content, categoryDisplayName(item.getItemCategory()));
        addDetailsText(content, item.getStatus());
        addDetailsText(content, item.getDescription());
        if (canViewItemPhoto(item)) loadFullPhoto(item, photo);
        return content;
    }

    private void addDetailsText(LinearLayout container, String text) {
        com.google.android.material.textview.MaterialTextView view =
                new com.google.android.material.textview.MaterialTextView(requireContext());
        view.setText(text == null || text.trim().isEmpty()
                ? getString(R.string.value_unavailable) : text);
        view.setTextAppearance(R.style.TextAppearance_UniFix_Body);
        view.setPadding(0, getResources().getDimensionPixelSize(R.dimen.space_1), 0,
                getResources().getDimensionPixelSize(R.dimen.space_1));
        container.addView(view);
    }

    private void loadFullPhoto(LostFoundItem item, ImageView target) {
        String kind = item.getIsFound() ? "foundItems" : "lostItems";
        repository.getImage(kind, item.getItemId()).addOnCompleteListener(requireActivity(), task -> {
            if (!isAdded() || binding == null || !task.isSuccessful()
                    || task.getResult() == null) return;
            String encoded = task.getResult().child("data").getValue(String.class);
            if (encoded == null || encoded.isEmpty()) return;
            try {
                byte[] bytes = android.util.Base64.decode(encoded, android.util.Base64.DEFAULT);
                Bitmap bitmap = android.graphics.BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
                if (bitmap != null) target.setImageBitmap(bitmap);
            } catch (IllegalArgumentException ignored) {
                showMessage(getString(R.string.photo_load_error), true);
            }
        });
    }

    private boolean canViewItemPhoto(LostFoundItem item) {
        if (!isPrivateCategory(item.getItemCategory())) return true;
        com.unifix.models.User user = UserSession.getCurrentUser();
        return user != null && (com.unifix.models.User.ROLE_ADMIN.equals(user.getRole())
                || user.getUid().equals(item.getReporterId()));
    }

    private boolean isPrivateCategory(String categoryId) {
        String name = categoryDisplayName(categoryId);
        return "cat_lf_documents".equals(categoryId)
                || "cat_lf_wallets".equals(categoryId)
                || "cat_lf_accessories".equals(categoryId)
                || "Identity Cards".equalsIgnoreCase(name)
                || "Wallets".equalsIgnoreCase(name)
                || "ID Cards & Documents".equalsIgnoreCase(name);
    }

    private String categoryDisplayName(String category) {
        String name = itemCategoryNamesById.get(category);
        return name == null ? category : name;
    }

    private void loadVerificationRequests() {
        String uid = UserSession.getCurrentUser() == null
                ? null : UserSession.getCurrentUser().getUid();
        if (uid == null) return;
        binding.progress.setVisibility(View.VISIBLE);
        repository.getMyMatches(uid).addOnCompleteListener(requireActivity(), task -> {
            if (!isAdded() || binding == null) return;
            binding.progress.setVisibility(View.GONE);
            if (!task.isSuccessful() || task.getResult() == null) {
                showMessage(AuthErrorMessages.fromDatabase(
                        task.getException(), "userMatches/" + uid), true);
                return;
            }
            for (DataSnapshot matchChild : task.getResult().getChildren()) {
                if (!Boolean.TRUE.equals(matchChild.getValue(Boolean.class))) continue;
                String matchId = matchChild.getKey();
                if (matchId == null) continue;
                repository.getMatch(matchId).addOnCompleteListener(requireActivity(), matchTask -> {
                    if (!isAdded() || binding == null
                            || !matchTask.isSuccessful()
                            || matchTask.getResult() == null
                            || !matchTask.getResult().exists()) return;
                    DataSnapshot match = matchTask.getResult();
                    String status = match.child("status").getValue(String.class);
                    if (!"verified".equals(status) && !"under_review".equals(status)) return;
                    String foundItemId = match.child("foundItemId").getValue(String.class);
                    if (foundItemId == null) return;
                    showClaimDialog(matchId, foundItemId);
                });
            }
        });
    }

    private void showClaimDialog(String matchId, String foundItemId) {
        String uid = UserSession.getCurrentUser().getUid();
        repository.getClaim(foundItemId, uid).addOnCompleteListener(requireActivity(), task -> {
            if (!isAdded() || binding == null) return;
            if (task.isSuccessful() && task.getResult() != null && task.getResult().exists()) {
                String status = task.getResult().child("status").getValue(String.class);
                String reason = task.getResult().child("rejectionReason").getValue(String.class);
                if ("rejected".equals(status)) {
                    showMessage(getString(R.string.lost_found_claim_rejected,
                            reason == null || reason.isEmpty() ? "No reason provided" : reason), true);
                } else if ("approved".equals(status)) {
                    showMessage(getString(R.string.lost_found_claim_approved), false);
                } else {
                    showMessage(getString(R.string.lost_found_claim_pending), false);
                }
                return;
            }
            TextInputLayout inputLayout = new TextInputLayout(requireContext());
            inputLayout.setHint(getString(R.string.lost_found_claim_hint));
            inputLayout.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
            inputLayout.setLayoutParams(new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
            TextInputEditText input = new TextInputEditText(inputLayout.getContext());
            input.setMinLines(4);
            input.setMaxLines(8);
            inputLayout.addView(input);
            androidx.appcompat.app.AlertDialog dialog =
                    new MaterialAlertDialogBuilder(requireContext())
                            .setTitle(R.string.lost_found_claim_title)
                            .setView(inputLayout)
                            .setNegativeButton(android.R.string.cancel, null)
                            .setPositiveButton(android.R.string.ok, null)
                            .create();
            dialog.setOnShowListener(ignored -> dialog
                    .getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
                    .setOnClickListener(button -> {
                        String evidence = input.getText() == null
                                ? ""
                                : input.getText().toString().trim();
                        if (evidence.length() < 10 || evidence.length() > 2000) {
                            inputLayout.setError(getString(R.string.lost_found_claim_error));
                            return;
                        }
                        dialog.dismiss();
                        submitClaim(matchId, foundItemId, evidence, uid);
                    }));
            dialog.show();
        });
    }

    private void submitClaim(
            String matchId,
            String foundItemId,
            String evidence,
            String claimantUid
    ) {
        if (binding == null) return;
        FirebaseServices.awaitDatabaseConnection().addOnCompleteListener(
                requireActivity(), connectionTask -> {
                    if (!isAdded() || binding == null) return;
                    if (!connectionTask.isSuccessful()
                            || !Boolean.TRUE.equals(connectionTask.getResult())) {
                        showMessage(getString(R.string.offline_submission_blocked), true);
                        return;
                    }
                    repository.submitClaim(foundItemId, evidence)
                            .addOnCompleteListener(requireActivity(), task -> {
                                if (!isAdded() || binding == null) return;
                                if (!task.isSuccessful()) {
                                    showMessage(AuthErrorMessages.fromDatabase(
                                            task.getException(),
                                            "claims/" + foundItemId + "/" + claimantUid), true);
                                } else {
                                    showMessage(getString(R.string.lost_found_claim_saved), false);
                                }
                            });
                });
    }

    private void loadLocations() {
        repository.getActiveLocations().addOnCompleteListener(requireActivity(), task -> {
            if (!isAdded() || binding == null) return;
            if (!task.isSuccessful() || task.getResult() == null) {
                showMessage(AuthErrorMessages.fromDatabase(
                        task.getException(), "locations"), true);
                return;
            }
            List<String> labels = new ArrayList<>();
            locationIds.clear();
            for (DataSnapshot child : task.getResult().getChildren()) {
                Location location = child.getValue(Location.class);
                if (location == null || location.getLocationId() == null) continue;
                String label = location.getBuilding()
                        + (location.getFloor() == null || location.getFloor().isEmpty()
                        ? "" : ", " + location.getFloor())
                        + (location.getRoom() == null || location.getRoom().isEmpty()
                        ? "" : ", " + location.getRoom());
                labels.add(label);
                locationIds.put(label, location.getLocationId());
            }
            binding.locationSpinner.setAdapter(new ArrayAdapter<>(
                    requireContext(), android.R.layout.simple_spinner_dropdown_item, labels));
        });
    }

    private void observeMyReports() {
        String uid = UserSession.getCurrentUser() == null
                ? null : UserSession.getCurrentUser().getUid();
        if (uid == null) return;
        binding.progress.setVisibility(View.VISIBLE);
        repository.getMyLost(uid).continueWithTask(lostTask -> {
            if (!lostTask.isSuccessful()) throw lostTask.getException();
            return repository.getMyFound(uid).continueWithTask(foundTask -> {
                if (!foundTask.isSuccessful()) throw foundTask.getException();
                StringBuilder names = new StringBuilder();
                int count = 0;
                for (DataSnapshot child : lostTask.getResult().getChildren()) {
                    count++;
                    String name = child.child("name").getValue(String.class);
                    if (name != null) names.append(count > 1 ? "\n" : "").append("Lost: ").append(name);
                }
                for (DataSnapshot child : foundTask.getResult().getChildren()) {
                    count++;
                    String name = child.child("name").getValue(String.class);
                    if (name != null) names.append(names.length() == 0 ? "" : "\n")
                            .append("Found: ").append(name);
                }
                if (!isAdded() || binding == null) {
                    return com.google.android.gms.tasks.Tasks.forResult(null);
                }
                binding.progress.setVisibility(View.GONE);
                binding.reportsEmpty.setVisibility(View.VISIBLE);
                binding.reportsEmpty.setText(count == 0
                        ? getString(R.string.lost_found_no_reports)
                        : names.toString());
                return com.google.android.gms.tasks.Tasks.forResult(null);
            });
        }).addOnFailureListener(requireActivity(), error ->
                showMessage(AuthErrorMessages.fromDatabase(
                        error, "lostItems or foundItems reporterId query"), true));
    }

    private void submit(boolean found) {
        if (submitting || binding == null) return;
        if (!itemCategoriesLoaded || itemCategoryNames.isEmpty()) {
            showMessage(getString(R.string.lost_found_no_active_categories), true);
            return;
        }
        String name = text(binding.itemName);
        String description = text(binding.itemDescription);
        if (name.trim().length() < 2 || name.trim().length() > 100) {
            showMessage(getString(R.string.lost_found_name_error), true);
            return;
        }
        if (description.trim().length() < 5 || description.trim().length() > 1500) {
            showMessage(getString(R.string.lost_found_description_error), true);
            return;
        }
        if (eventTime <= 0 || eventTime > System.currentTimeMillis()) {
            showMessage(getString(R.string.lost_found_date_error), true);
            return;
        }
        if (photoController.isProcessing() || (found && !photoController.hasPhoto())) {
            photoController.showRequiredError();
            return;
        }
        photoController.clearError();
        Object locationObject = binding.locationSpinner.getSelectedItem();
        if (locationObject == null) {
            showMessage(getString(R.string.lost_found_location_error), true);
            return;
        }
        String locationId = locationIds.get(locationObject.toString());
        if (locationId == null) {
            showMessage(getString(R.string.lost_found_location_error), true);
            return;
        }
        Object selectedCategory = binding.categorySpinner.getSelectedItem();
        if (selectedCategory == null) {
            showMessage(getString(R.string.lost_found_category_error), true);
            return;
        }
        String categoryName = selectedCategory.toString();
        String category = itemCategoryIdsByName.get(categoryName);
        if (category == null) {
            showMessage(getString(R.string.lost_found_category_error), true);
            return;
        }
        String photoBase64 = photoController.getBase64();
        String thumbnailBase64 = photoController.getThumbnailBase64();
        submitting = true;
        binding.progress.setVisibility(View.VISIBLE);
        binding.message.setVisibility(View.GONE);
        FirebaseServices.awaitDatabaseConnection().addOnCompleteListener(
                requireActivity(), connectionTask -> {
            if (!isAdded() || binding == null) return;
            if (!connectionTask.isSuccessful()
                    || !Boolean.TRUE.equals(connectionTask.getResult())) {
                submitting = false;
                binding.progress.setVisibility(View.GONE);
                showMessage(getString(R.string.offline_submission_blocked), true);
                return;
            }
            com.google.android.gms.tasks.Task<Void> task = found
                    ? repository.reportFound(name, category, categoryName, description, locationId,
                            eventTime, photoBase64, thumbnailBase64)
                    : repository.reportLost(name, category, categoryName, description, locationId,
                            eventTime, photoBase64, thumbnailBase64);
            task.addOnCompleteListener(requireActivity(), result -> {
            if (!isAdded() || binding == null) return;
            submitting = false;
            binding.progress.setVisibility(View.GONE);
            if (!result.isSuccessful()) {
                String kind = found ? "foundItems" : "lostItems";
                showMessage(AuthErrorMessages.fromDatabase(
                        result.getException(), kind + " (report and photo paths)"), true);
                return;
            }
            binding.itemName.setText("");
            binding.itemDescription.setText("");
            photoController.clear();
            eventTime = 0;
            binding.eventDate.setText(R.string.lost_found_choose_date);
            showMessage(getString(found
                    ? R.string.lost_found_found_saved
                    : R.string.lost_found_lost_saved), false);
            });
        });
    }

    private void showMessage(String message, boolean error) {
        binding.message.setText(message);
        binding.message.setTextColor(error
                ? getResources().getColor(R.color.error, null)
                : getResources().getColor(R.color.success, null));
        binding.message.setVisibility(View.VISIBLE);
    }

    private static String text(android.widget.EditText input) {
        return input.getText() == null ? "" : input.getText().toString().trim();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        outState.putLong(STATE_EVENT_TIME, eventTime);
        if (photoController != null) photoController.saveState(outState);
        super.onSaveInstanceState(outState);
    }

    @Override
    public void onDestroyView() {
        if (photoController != null) photoController.unbind();
        if (itemCategoriesQuery != null && itemCategoriesListener != null) {
            itemCategoriesQuery.removeEventListener(itemCategoriesListener);
        }
        itemCategoriesQuery = null;
        itemCategoriesListener = null;
        if (reportsListener != null) {
            FirebaseServices.database().getReference("lostItems")
                    .removeEventListener(reportsListener);
            FirebaseServices.database().getReference("foundItems")
                    .removeEventListener(reportsListener);
        }
        if (binding != null && binding.browseList != null) {
            binding.browseList.setAdapter(null);
        }
        browseAdapter = null;
        binding = null;
        super.onDestroyView();
    }

    @Override
    public void onDestroy() {
        if (photoController != null) photoController.shutdown();
        super.onDestroy();
    }
}
