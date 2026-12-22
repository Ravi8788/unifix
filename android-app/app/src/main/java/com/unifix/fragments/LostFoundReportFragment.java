package com.unifix.fragments;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.format.DateFormat;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.datepicker.CalendarConstraints;
import com.google.android.material.datepicker.DateValidatorPointBackward;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;
import com.unifix.R;
import com.unifix.constants.LostFoundArguments;
import com.unifix.databinding.FragmentLostFoundReportBinding;
import com.unifix.models.Category;
import com.unifix.models.Location;
import com.unifix.models.User;
import com.unifix.repositories.LostFoundRepository;
import com.unifix.services.AuthErrorMessages;
import com.unifix.services.FirebaseServices;
import com.unifix.services.UserSession;
import com.unifix.utils.LostFoundReferenceGenerator;
import com.unifix.utils.PhotoAttachmentController;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.TimeZone;

public final class LostFoundReportFragment extends Fragment {
    private static final String STATE_DATE_UTC = "lost_found_report.date_utc";
    private static final String STATE_HAS_TIME = "lost_found_report.has_time";
    private static final String STATE_HOUR = "lost_found_report.hour";
    private static final String STATE_MINUTE = "lost_found_report.minute";
    private static final String STATE_CATEGORY_ID = "lost_found_report.category_id";
    private static final String STATE_LOCATION_ID = "lost_found_report.location_id";
    private static final String STATE_ITEM_ID = "lost_found_report.item_id";
    private static final String STATE_REFERENCE = "lost_found_report.reference";
    private enum CatalogState {
        LOADING,
        READY,
        EMPTY,
        ERROR
    }

    private FragmentLostFoundReportBinding binding;
    private final LostFoundRepository repository = new LostFoundRepository();
    private final List<CatalogOption> categoryOptions = new ArrayList<>();
    private final List<CatalogOption> locationOptions = new ArrayList<>();
    private ArrayAdapter<CatalogOption> categoryAdapter;
    private ArrayAdapter<CatalogOption> locationAdapter;
    private Query categoryQuery;
    private Query locationQuery;
    private ValueEventListener categoryListener;
    private ValueEventListener locationListener;
    private PhotoAttachmentController photoController;
    private CatalogState categoryState = CatalogState.LOADING;
    private CatalogState locationState = CatalogState.LOADING;
    private boolean found;
    private boolean submitting;
    private boolean restoringViewState = true;
    private int submissionGeneration;
    private long selectedDateUtc;
    private boolean hasEventTime;
    private int selectedHour;
    private int selectedMinute;
    private String selectedCategoryId;
    private String selectedLocationId;
    private String preparedItemId;
    private String preparedReference;

    public LostFoundReportFragment() {
        super(R.layout.fragment_lost_found_report);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        Bundle arguments = getArguments();
        found = arguments != null
                && arguments.getBoolean(LostFoundArguments.IS_FOUND, false);
        photoController = new PhotoAttachmentController(this);
        if (savedInstanceState != null) {
            selectedDateUtc = savedInstanceState.getLong(STATE_DATE_UTC);
            hasEventTime = savedInstanceState.getBoolean(STATE_HAS_TIME);
            selectedHour = savedInstanceState.getInt(STATE_HOUR);
            selectedMinute = savedInstanceState.getInt(STATE_MINUTE);
            selectedCategoryId = savedInstanceState.getString(STATE_CATEGORY_ID);
            selectedLocationId = savedInstanceState.getString(STATE_LOCATION_ID);
            preparedItemId = savedInstanceState.getString(STATE_ITEM_ID);
            preparedReference = savedInstanceState.getString(STATE_REFERENCE);
        }
        photoController.restoreState(savedInstanceState);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentLostFoundReportBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        binding.toolbar.getRoot().setTitle(
                found ? R.string.lost_found_report_found_title : R.string.lost_found_report_lost_title);
        binding.toolbar.getRoot().setNavigationIcon(R.drawable.ic_arrow_back);
        binding.toolbar.getRoot().setNavigationOnClickListener(
                ignored -> NavHostFragment.findNavController(this).navigateUp());
        binding.reportIntro.setText(
                found ? R.string.lost_found_report_intro_found : R.string.lost_found_report_intro_lost);
        binding.photoRequirement.setText(found
                ? R.string.lost_found_photo_required_for_found
                : R.string.lost_found_photo_optional_for_lost);
        binding.eventDateLayout.setHint(found
                ? R.string.lost_found_event_date_found : R.string.lost_found_event_date_lost);
        binding.eventTimeLayout.setHint(found
                ? R.string.lost_found_event_time_found : R.string.lost_found_event_time_lost);
        binding.reportSubmit.setText(found
                ? R.string.lost_found_submit_found : R.string.lost_found_submit_lost);

        categoryAdapter = new ArrayAdapter<>(
                requireContext(), R.layout.item_lost_found_dropdown, categoryOptions);
        locationAdapter = new ArrayAdapter<>(
                requireContext(), R.layout.item_lost_found_dropdown, locationOptions);
        binding.categoryInput.setAdapter(categoryAdapter);
        binding.locationInput.setAdapter(locationAdapter);
        binding.categoryInput.setOnClickListener(ignored -> binding.categoryInput.showDropDown());
        binding.locationInput.setOnClickListener(ignored -> binding.locationInput.showDropDown());
        binding.categoryInput.setOnItemClickListener((parent, selected, position, id) -> {
            CatalogOption option = categoryAdapter.getItem(position);
            selectedCategoryId = option == null ? null : option.id;
            invalidatePreparedItemId();
            binding.categoryLayout.setError(null);
        });
        binding.locationInput.setOnItemClickListener((parent, selected, position, id) -> {
            CatalogOption option = locationAdapter.getItem(position);
            selectedLocationId = option == null ? null : option.id;
            invalidatePreparedItemId();
            binding.locationLayout.setError(null);
        });
        binding.categoryRetry.setOnClickListener(ignored -> loadCategories());
        binding.locationRetry.setOnClickListener(ignored -> loadLocations());
        binding.eventDate.setOnClickListener(ignored -> chooseDate());
        binding.eventTime.setOnClickListener(ignored -> chooseTime());
        binding.reportSubmit.setOnClickListener(ignored -> submitReport());
        addEditListener(binding.itemName);
        addEditListener(binding.itemDescription);

        photoController.setOnPhotoChangedListener(this::invalidatePreparedItemId);
        photoController.bind(binding.photoAttachment);
        updateDateTimeFields();
        showCategoryState(CatalogState.LOADING, getString(R.string.lost_found_category_loading));
        showLocationState(CatalogState.LOADING, getString(R.string.lost_found_location_loading));
        refreshFormControls();
        loadCategories();
        loadLocations();
    }

    @Override
    public void onViewStateRestored(@Nullable Bundle savedInstanceState) {
        super.onViewStateRestored(savedInstanceState);
        restoringViewState = false;
    }

    private void addEditListener(android.widget.EditText editText) {
        editText.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence value, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence value, int start, int before, int count) {
                invalidatePreparedItemId();
            }

            @Override
            public void afterTextChanged(Editable value) {
            }
        });
    }

    private void loadCategories() {
        removeCategoryListener();
        showCategoryState(CatalogState.LOADING, getString(R.string.lost_found_category_loading));
        refreshFormControls();
        categoryQuery = FirebaseServices.database().getReference("itemCategories")
                .orderByChild("isActive").equalTo(true);
        categoryListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded() || binding == null) return;
                categoryOptions.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    Category category = child.getValue(Category.class);
                    if (category == null || !category.getIsActive()) continue;
                    String id = category.getCategoryId() == null
                            ? child.getKey() : category.getCategoryId();
                    String name = trimToNull(category.getName());
                    if (id == null || name == null) continue;
                    categoryOptions.add(new CatalogOption(id, name));
                }
                categoryOptions.sort((left, right) ->
                        String.CASE_INSENSITIVE_ORDER.compare(left.label, right.label));
                categoryAdapter.notifyDataSetChanged();
                restoreCategorySelection();
                if (categoryOptions.isEmpty()) {
                    showCategoryState(CatalogState.EMPTY,
                            getString(R.string.lost_found_category_empty));
                } else {
                    showCategoryState(CatalogState.READY, "");
                }
                refreshFormControls();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (!isAdded() || binding == null) return;
                showCategoryState(CatalogState.ERROR,
                        AuthErrorMessages.fromDatabase(error, "itemCategories"));
                refreshFormControls();
            }
        };
        categoryQuery.addValueEventListener(categoryListener);
    }

    private void loadLocations() {
        removeLocationListener();
        showLocationState(CatalogState.LOADING, getString(R.string.lost_found_location_loading));
        refreshFormControls();
        locationQuery = FirebaseServices.database().getReference("locations")
                .orderByChild("isActive").equalTo(true);
        locationListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded() || binding == null) return;
                locationOptions.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    Location location = child.getValue(Location.class);
                    if (location == null || !location.getIsActive()) continue;
                    String id = location.getLocationId() == null
                            ? child.getKey() : location.getLocationId();
                    String label = locationLabel(location);
                    if (id == null || label == null) continue;
                    locationOptions.add(new CatalogOption(id, label));
                }
                locationOptions.sort((left, right) ->
                        String.CASE_INSENSITIVE_ORDER.compare(left.label, right.label));
                locationAdapter.notifyDataSetChanged();
                restoreLocationSelection();
                if (locationOptions.isEmpty()) {
                    showLocationState(CatalogState.EMPTY,
                            getString(R.string.lost_found_location_empty));
                } else {
                    showLocationState(CatalogState.READY, "");
                }
                refreshFormControls();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (!isAdded() || binding == null) return;
                showLocationState(CatalogState.ERROR,
                        AuthErrorMessages.fromDatabase(error, "locations"));
                refreshFormControls();
            }
        };
        locationQuery.addValueEventListener(locationListener);
    }

    private void restoreCategorySelection() {
        CatalogOption selected = findOption(categoryOptions, selectedCategoryId);
        if (selected == null) {
            if (selectedCategoryId != null) {
                selectedCategoryId = null;
                binding.categoryInput.setText("", false);
                binding.categoryLayout.setError(getString(R.string.lost_found_category_error));
            }
            return;
        }
        binding.categoryInput.setText(selected.label, false);
    }

    private void restoreLocationSelection() {
        CatalogOption selected = findOption(locationOptions, selectedLocationId);
        if (selected == null) {
            if (selectedLocationId != null) {
                selectedLocationId = null;
                binding.locationInput.setText("", false);
                binding.locationLayout.setError(getString(R.string.lost_found_location_error));
            }
            return;
        }
        binding.locationInput.setText(selected.label, false);
    }

    private void showCategoryState(CatalogState state, String message) {
        categoryState = state;
        binding.categoryState.setVisibility(state == CatalogState.READY ? View.GONE : View.VISIBLE);
        binding.categoryProgress.setVisibility(
                state == CatalogState.LOADING ? View.VISIBLE : View.GONE);
        binding.categoryStateText.setText(message);
        binding.categoryRetry.setVisibility(
                state == CatalogState.EMPTY || state == CatalogState.ERROR
                        ? View.VISIBLE : View.GONE);
    }

    private void showLocationState(CatalogState state, String message) {
        locationState = state;
        binding.locationState.setVisibility(state == CatalogState.READY ? View.GONE : View.VISIBLE);
        binding.locationProgress.setVisibility(
                state == CatalogState.LOADING ? View.VISIBLE : View.GONE);
        binding.locationStateText.setText(message);
        binding.locationRetry.setVisibility(
                state == CatalogState.EMPTY || state == CatalogState.ERROR
                        ? View.VISIBLE : View.GONE);
    }

    private void refreshFormControls() {
        if (binding == null) return;
        setTreeEnabled(binding.nameLayout, !submitting);
        setTreeEnabled(binding.categoryLayout,
                !submitting && categoryState == CatalogState.READY);
        setTreeEnabled(binding.categoryState, !submitting);
        setTreeEnabled(binding.locationLayout,
                !submitting && locationState == CatalogState.READY);
        setTreeEnabled(binding.locationState, !submitting);
        setTreeEnabled(binding.descriptionLayout, !submitting);
        setTreeEnabled(binding.eventDateLayout, !submitting);
        setTreeEnabled(binding.eventTimeLayout, !submitting);
        setTreeEnabled(binding.photoAttachment.getRoot(), !submitting);
        binding.reportSubmit.setEnabled(!submitting);
    }

    private static void setTreeEnabled(View view, boolean enabled) {
        view.setEnabled(enabled);
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int index = 0; index < group.getChildCount(); index++) {
                setTreeEnabled(group.getChildAt(index), enabled);
            }
        }
    }

    private void chooseDate() {
        long todayUtc = MaterialDatePicker.todayInUtcMilliseconds();
        CalendarConstraints constraints = new CalendarConstraints.Builder()
                .setEnd(todayUtc)
                .setValidator(DateValidatorPointBackward.before(todayUtc))
                .build();
        MaterialDatePicker<Long> picker = MaterialDatePicker.Builder.datePicker()
                .setTitleText(found
                        ? R.string.lost_found_event_date_found
                        : R.string.lost_found_event_date_lost)
                .setSelection(selectedDateUtc == 0 ? todayUtc : selectedDateUtc)
                .setCalendarConstraints(constraints)
                .build();
        picker.addOnPositiveButtonClickListener(selection -> {
            if (selection == null) return;
            selectedDateUtc = selection;
            invalidatePreparedItemId();
            binding.eventDateLayout.setError(null);
            if (hasEventTime && eventTimestamp() > System.currentTimeMillis()) {
                hasEventTime = false;
                binding.eventTimeLayout.setError(getString(R.string.lost_found_time_after_now));
            }
            updateDateTimeFields();
        });
        picker.show(getParentFragmentManager(), "lost_found_event_date");
    }

    private void chooseTime() {
        if (selectedDateUtc == 0) {
            binding.eventDateLayout.setError(getString(R.string.lost_found_choose_date_first));
            return;
        }
        Calendar now = Calendar.getInstance();
        int initialHour = hasEventTime ? selectedHour : now.get(Calendar.HOUR_OF_DAY);
        int initialMinute = hasEventTime ? selectedMinute : now.get(Calendar.MINUTE);
        MaterialTimePicker picker = new MaterialTimePicker.Builder()
                .setTimeFormat(DateFormat.is24HourFormat(requireContext())
                        ? TimeFormat.CLOCK_24H : TimeFormat.CLOCK_12H)
                .setHour(initialHour)
                .setMinute(initialMinute)
                .setTitleText(found
                        ? R.string.lost_found_event_time_found
                        : R.string.lost_found_event_time_lost)
                .build();
        picker.addOnPositiveButtonClickListener(ignored -> {
            selectedHour = picker.getHour();
            selectedMinute = picker.getMinute();
            hasEventTime = true;
            if (eventTimestamp() > System.currentTimeMillis()) {
                hasEventTime = false;
                binding.eventTimeLayout.setError(getString(R.string.lost_found_time_after_now));
                updateDateTimeFields();
                return;
            }
            invalidatePreparedItemId();
            binding.eventDateLayout.setError(null);
            binding.eventTimeLayout.setError(null);
            updateDateTimeFields();
        });
        picker.show(getParentFragmentManager(), "lost_found_event_time");
    }

    private long eventTimestamp() {
        if (selectedDateUtc == 0 || !hasEventTime) return 0;
        Calendar utcDate = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
        utcDate.setTimeInMillis(selectedDateUtc);
        Calendar localEvent = Calendar.getInstance();
        localEvent.clear();
        localEvent.set(
                utcDate.get(Calendar.YEAR),
                utcDate.get(Calendar.MONTH),
                utcDate.get(Calendar.DAY_OF_MONTH),
                selectedHour,
                selectedMinute,
                0);
        return localEvent.getTimeInMillis();
    }

    private void updateDateTimeFields() {
        if (binding == null) return;
        if (selectedDateUtc == 0) {
            binding.eventDate.setText("");
        } else {
            Calendar utcDate = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
            utcDate.setTimeInMillis(selectedDateUtc);
            Calendar localDate = Calendar.getInstance();
            localDate.clear();
            localDate.set(
                    utcDate.get(Calendar.YEAR),
                    utcDate.get(Calendar.MONTH),
                    utcDate.get(Calendar.DAY_OF_MONTH),
                    12,
                    0,
                    0);
            binding.eventDate.setText(DateFormat.getLongDateFormat(requireContext())
                    .format(new Date(localDate.getTimeInMillis())));
        }
        if (!hasEventTime) {
            binding.eventTime.setText("");
        } else {
            binding.eventTime.setText(DateFormat.getTimeFormat(requireContext())
                    .format(new Date(eventTimestamp())));
        }
    }

    private void submitReport() {
        if (submitting || binding == null) return;
        clearFieldErrors();

        String name = text(binding.itemName);
        String description = text(binding.itemDescription);
        if (name.length() < 2 || name.length() > 100) {
            binding.nameLayout.setError(getString(R.string.lost_found_name_error));
            binding.itemName.requestFocus();
            return;
        }
        if (categoryState != CatalogState.READY) {
            binding.categoryState.setVisibility(View.VISIBLE);
            return;
        }
        CatalogOption category = findOption(categoryOptions, selectedCategoryId);
        if (category == null) {
            binding.categoryLayout.setError(getString(R.string.lost_found_category_error));
            binding.categoryInput.requestFocus();
            return;
        }
        if (locationState != CatalogState.READY) {
            binding.locationState.setVisibility(View.VISIBLE);
            return;
        }
        CatalogOption location = findOption(locationOptions, selectedLocationId);
        if (location == null) {
            binding.locationLayout.setError(getString(R.string.lost_found_location_error));
            binding.locationInput.requestFocus();
            return;
        }
        if (description.length() < 5 || description.length() > 1500) {
            binding.descriptionLayout.setError(getString(R.string.lost_found_description_error));
            binding.itemDescription.requestFocus();
            return;
        }
        long eventTime = eventTimestamp();
        if (selectedDateUtc == 0) {
            binding.eventDateLayout.setError(getString(R.string.lost_found_date_error));
            return;
        }
        if (!hasEventTime || eventTime <= 0 || eventTime > System.currentTimeMillis()) {
            binding.eventTimeLayout.setError(getString(R.string.lost_found_time_error));
            return;
        }
        if (photoController.isProcessing() || (found && !photoController.hasPhoto())) {
            photoController.showRequiredError();
            return;
        }
        User user = UserSession.getCurrentUser();
        if (user == null || user.getUid() == null || user.getUid().isEmpty()) {
            showMessage(getString(R.string.session_expired), true);
            return;
        }

        if (preparedItemId == null) preparedItemId = repository.prepareItemId(found);
        if (preparedReference == null) {
            preparedReference = LostFoundReferenceGenerator.generateCurrentYear();
        }
        String itemId = preparedItemId;
        String reference = preparedReference;
        String kind = found ? "foundItems" : "lostItems";
        String photo = photoController.getBase64();
        String thumbnail = photoController.getThumbnailBase64();
        int generation = ++submissionGeneration;
        setSubmitting(true);
        binding.reportProgress.setVisibility(View.VISIBLE);
        binding.reportMessage.setVisibility(View.GONE);

        FirebaseServices.awaitDatabaseConnection().addOnCompleteListener(
                requireActivity(), connection -> {
                    if (!isCurrentSubmission(generation)) return;
                    if (!connection.isSuccessful()
                            || !Boolean.TRUE.equals(connection.getResult())) {
                        setSubmitting(false);
                        binding.reportProgress.setVisibility(View.GONE);
                        showMessage(getString(R.string.offline_submission_blocked), true);
                        return;
                    }
                    repository.reportWithId(
                                    itemId, reference, found, name, category.id, description,
                                    location.id, eventTime, photo, thumbnail)
                            .addOnCompleteListener(requireActivity(), result -> {
                                if (!isCurrentSubmission(generation)) return;
                                setSubmitting(false);
                                binding.reportProgress.setVisibility(View.GONE);
                                if (!result.isSuccessful()) {
                                    showMessage(AuthErrorMessages.fromDatabase(
                                            result.getException(),
                                            kind + "/" + itemId + " and associated image paths"), true);
                                    return;
                                }
                                openSuccess(
                                        itemId, reference, kind, name, category.label, location.label);
                            });
                });
    }

    private void openSuccess(
            String itemId,
            String reference,
            String kind,
            String name,
            String categoryName,
            String locationName
    ) {
        Bundle arguments = new Bundle();
        arguments.putString(LostFoundArguments.ITEM_ID, itemId);
        arguments.putString(LostFoundArguments.REFERENCE, reference);
        arguments.putString(LostFoundArguments.ITEM_KIND, kind);
        arguments.putString(LostFoundArguments.ITEM_NAME, name);
        arguments.putString(LostFoundArguments.CATEGORY_NAME, categoryName);
        arguments.putString(LostFoundArguments.LOCATION_NAME, locationName);
        arguments.putString(LostFoundArguments.STATUS, "open");
        NavHostFragment.findNavController(this).navigate(
                found
                        ? R.id.action_lostFoundReportFound_to_lostFoundReportSuccess
                        : R.id.action_lostFoundReportLost_to_lostFoundReportSuccess,
                arguments);
    }

    private void setSubmitting(boolean value) {
        submitting = value;
        if (binding != null) refreshFormControls();
    }

    private boolean isCurrentSubmission(int generation) {
        return isAdded() && binding != null && generation == submissionGeneration;
    }

    private void clearFieldErrors() {
        binding.nameLayout.setError(null);
        binding.categoryLayout.setError(null);
        binding.locationLayout.setError(null);
        binding.descriptionLayout.setError(null);
        binding.eventDateLayout.setError(null);
        binding.eventTimeLayout.setError(null);
        photoController.clearError();
        binding.reportMessage.setVisibility(View.GONE);
    }

    private void showMessage(String message, boolean error) {
        if (binding == null) return;
        binding.reportMessage.setText(message);
        binding.reportMessage.setTextColor(getResources().getColor(
                error ? R.color.error : R.color.success, requireContext().getTheme()));
        binding.reportMessage.setVisibility(View.VISIBLE);
    }

    private void invalidatePreparedItemId() {
        if (!submitting && !restoringViewState) {
            preparedItemId = null;
            preparedReference = null;
        }
    }

    private void removeCategoryListener() {
        if (categoryQuery != null && categoryListener != null) {
            categoryQuery.removeEventListener(categoryListener);
        }
        categoryQuery = null;
        categoryListener = null;
    }

    private void removeLocationListener() {
        if (locationQuery != null && locationListener != null) {
            locationQuery.removeEventListener(locationListener);
        }
        locationQuery = null;
        locationListener = null;
    }

    @Nullable
    private static CatalogOption findOption(List<CatalogOption> options, @Nullable String id) {
        if (id == null) return null;
        for (CatalogOption option : options) {
            if (id.equals(option.id)) return option;
        }
        return null;
    }

    @Nullable
    private static String locationLabel(Location location) {
        List<String> parts = new ArrayList<>();
        addPart(parts, location.getBuilding());
        addPart(parts, location.getFloor());
        addPart(parts, location.getRoom());
        return parts.isEmpty() ? null : android.text.TextUtils.join(", ", parts);
    }

    private static void addPart(List<String> parts, @Nullable String value) {
        String part = trimToNull(value);
        if (part != null) parts.add(part);
    }

    @Nullable
    private static String trimToNull(@Nullable String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static String text(@Nullable android.widget.EditText input) {
        return input == null || input.getText() == null
                ? "" : input.getText().toString().trim();
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        outState.putLong(STATE_DATE_UTC, selectedDateUtc);
        outState.putBoolean(STATE_HAS_TIME, hasEventTime);
        outState.putInt(STATE_HOUR, selectedHour);
        outState.putInt(STATE_MINUTE, selectedMinute);
        outState.putString(STATE_CATEGORY_ID, selectedCategoryId);
        outState.putString(STATE_LOCATION_ID, selectedLocationId);
        outState.putString(STATE_ITEM_ID, preparedItemId);
        outState.putString(STATE_REFERENCE, preparedReference);
        if (photoController != null) photoController.saveState(outState);
        super.onSaveInstanceState(outState);
    }

    @Override
    public void onDestroyView() {
        submissionGeneration++;
        submitting = false;
        removeCategoryListener();
        removeLocationListener();
        if (photoController != null) photoController.unbind();
        binding = null;
        super.onDestroyView();
    }

    @Override
    public void onDestroy() {
        if (photoController != null) photoController.shutdown();
        super.onDestroy();
    }

    private static final class CatalogOption {
        private final String id;
        private final String label;

        private CatalogOption(String id, String label) {
            this.id = id;
            this.label = label;
        }

        @NonNull
        @Override
        public String toString() {
            return label;
        }
    }
}
