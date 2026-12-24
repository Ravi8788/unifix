package com.unifix.fragments;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.EditText;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;

import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.firebase.database.DataSnapshot;
import com.google.firebase.database.DatabaseError;
import com.google.firebase.database.Query;
import com.google.firebase.database.ValueEventListener;
import com.unifix.R;
import com.unifix.databinding.FragmentReportProblemBinding;
import com.unifix.models.Category;
import com.unifix.models.Complaint;
import com.unifix.models.Location;
import com.unifix.models.User;
import com.unifix.repositories.ComplaintRepository;
import com.unifix.services.AuthErrorMessages;
import com.unifix.services.FirebaseServices;
import com.unifix.services.UserSession;
import com.unifix.utils.ComplaintReferenceGenerator;
import com.unifix.utils.PhotoAttachmentController;

import java.util.ArrayList;
import java.util.List;

public final class ReportProblemFragment extends Fragment {
    private static final String STATE_COMPLAINT_ID = "complaint_id";
    private static final String STATE_REFERENCE = "complaint_reference";

    private FragmentReportProblemBinding binding;
    private final ComplaintRepository complaintRepository = new ComplaintRepository();
    private final List<Category> categories = new ArrayList<>();
    private final List<Location> locations = new ArrayList<>();
    private String complaintId;
    private String complaintReference;
    private boolean catalogReady;
    private boolean requestInProgress;
    private boolean referenceReady;
    private boolean categoriesLoaded;
    private boolean locationsLoaded;
    private String selectedPriority = Complaint.PRIORITY_MEDIUM;
    private String catalogErrorMessage;
    private PhotoAttachmentController photoController;
    private Query categoriesQuery;
    private Query locationsQuery;
    private ValueEventListener categoriesListener;
    private ValueEventListener locationsListener;

    public ReportProblemFragment() {
        super(R.layout.fragment_report_problem);
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        photoController = new PhotoAttachmentController(this);
        photoController.restoreState(savedInstanceState);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentReportProblemBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        photoController.bind(binding.photoAttachment);
        if (savedInstanceState == null) {
            String key = complaintRepository.newComplaintReference().getKey();
            if (key == null || key.isEmpty()) {
                showMessage(getString(R.string.complaint_key_error));
                binding.submitComplaintButton.setEnabled(false);
                return;
            }
            complaintId = key;
        } else {
            complaintId = savedInstanceState.getString(STATE_COMPLAINT_ID);
            complaintReference = savedInstanceState.getString(STATE_REFERENCE);
            referenceReady = complaintReference != null && !complaintReference.isEmpty();
        }

        binding.toolbar.getRoot().setNavigationOnClickListener(
                ignored -> NavHostFragment.findNavController(this).navigateUp());
        binding.retryCatalogButton.setOnClickListener(ignored -> loadCatalogs());
        binding.submitComplaintButton.setOnClickListener(ignored -> submit());
        binding.priorityToggleGroup.check(R.id.priority_medium_button);
        binding.priorityToggleGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (!isChecked) return;
            if (checkedId == R.id.priority_low_button) {
                selectedPriority = Complaint.PRIORITY_LOW;
            } else if (checkedId == R.id.priority_high_button) {
                selectedPriority = Complaint.PRIORITY_HIGH;
            } else {
                selectedPriority = Complaint.PRIORITY_MEDIUM;
            }
            binding.priorityError.setVisibility(View.GONE);
        });
        loadCatalogs();
    }

    private void loadCatalogs() {
        if (binding == null) {
            return;
        }
        removeCatalogListeners();
        catalogReady = false;
        categoriesLoaded = false;
        locationsLoaded = false;
        catalogErrorMessage = null;
        referenceReady = referenceReady || (complaintReference != null
                && !complaintReference.isEmpty());
        binding.catalogProgress.setVisibility(View.VISIBLE);
        binding.statusMessage.setVisibility(View.GONE);
        binding.retryCatalogButton.setVisibility(View.GONE);
        binding.submitComplaintButton.setEnabled(false);
        loadCategories();
        loadLocations();
        if (!referenceReady) loadComplaintReference();
    }

    private void loadCategories() {
        categoriesQuery = FirebaseServices.database().getReference("categories")
                .orderByChild("isActive").equalTo(true);
        categoriesListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded() || binding == null) return;
                categoriesLoaded = true;
                categories.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    Category category = child.getValue(Category.class);
                    if (category == null || !category.getIsActive()) continue;
                    if (category.getCategoryId() == null) {
                        category.setCategoryId(child.getKey());
                    }
                    categories.add(category);
                }
                ArrayList<String> labels = new ArrayList<>();
                for (Category category : categories) labels.add(category.getName());
                setDropdown(binding.categoryDropdown, labels.toArray(new String[0]));
                checkCatalogReadiness();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (isAdded() && binding != null) showCatalogError(error.toException());
            }
        };
        categoriesQuery.addValueEventListener(categoriesListener);
    }

    private void loadLocations() {
        locationsQuery = FirebaseServices.database().getReference("locations")
                .orderByChild("isActive").equalTo(true);
        locationsListener = new ValueEventListener() {
            @Override
            public void onDataChange(@NonNull DataSnapshot snapshot) {
                if (!isAdded() || binding == null) return;
                locationsLoaded = true;
                locations.clear();
                for (DataSnapshot child : snapshot.getChildren()) {
                    Location location = child.getValue(Location.class);
                    if (location == null || !location.getIsActive()) continue;
                    if (location.getLocationId() == null) {
                        location.setLocationId(child.getKey());
                    }
                    locations.add(location);
                }
                ArrayList<String> labels = new ArrayList<>();
                for (Location location : locations) labels.add(locationLabel(location));
                setDropdown(binding.locationDropdown, labels.toArray(new String[0]));
                checkCatalogReadiness();
            }

            @Override
            public void onCancelled(@NonNull DatabaseError error) {
                if (isAdded() && binding != null) showCatalogError(error.toException());
            }
        };
        locationsQuery.addValueEventListener(locationsListener);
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

    private void loadComplaintReference() {
        FirebaseServices.database().getReference("settings/appConfig").get()
                .addOnCompleteListener(requireActivity(), result -> {
                    if (!isAdded() || binding == null) return;
                    if (!result.isSuccessful() || result.getResult() == null) {
                        showCatalogError(result.getException());
                        return;
                    }
                    DataSnapshot appConfig = result.getResult();
                    String prefix = appConfig.exists()
                            ? appConfig.child("referencePrefix").getValue(String.class) : "UF";
                    if (prefix == null) prefix = "UF";
                    if (!prefix.matches("[A-Z]{2,5}")) {
                        showCatalogError(new IllegalArgumentException(
                                "Invalid settings/appConfig/referencePrefix."));
                        return;
                    }
                    complaintReference = ComplaintReferenceGenerator.generateCurrentYear(prefix);
                    referenceReady = true;
                    checkCatalogReadiness();
                });
    }

    private void checkCatalogReadiness() {
        if (!categoriesLoaded || !locationsLoaded || !referenceReady) {
            return;
        }
        binding.catalogProgress.setVisibility(View.GONE);
        if (catalogErrorMessage != null) {
            binding.statusMessage.setText(catalogErrorMessage);
            binding.statusMessage.setVisibility(View.VISIBLE);
            binding.retryCatalogButton.setVisibility(View.VISIBLE);
            binding.submitComplaintButton.setEnabled(false);
            catalogReady = false;
            return;
        }
        if (categories.isEmpty() || locations.isEmpty()) {
            binding.statusMessage.setText(categories.isEmpty()
                    ? R.string.report_catalog_categories_empty
                    : R.string.report_catalog_locations_empty);
            binding.statusMessage.setVisibility(View.VISIBLE);
            binding.submitComplaintButton.setEnabled(false);
            catalogReady = false;
            return;
        }
        catalogReady = true;
        binding.statusMessage.setVisibility(View.GONE);
        binding.submitComplaintButton.setEnabled(true);
    }

    private void showCatalogError(Exception exception) {
        if (binding == null) {
            return;
        }
        categoriesLoaded = true;
        locationsLoaded = true;
        binding.catalogProgress.setVisibility(View.GONE);
        catalogErrorMessage = AuthErrorMessages.fromDatabase(exception);
        DatabaseError databaseError = exception == null
                ? null
                : DatabaseError.fromException(exception);
        if (databaseError != null
                && databaseError.getCode() == DatabaseError.PERMISSION_DENIED) {
            catalogErrorMessage = getString(R.string.report_catalog_permission);
        }
        binding.statusMessage.setText(catalogErrorMessage);
        binding.statusMessage.setVisibility(View.VISIBLE);
        binding.retryCatalogButton.setVisibility(View.VISIBLE);
    }

    private void submit() {
        if (binding == null || requestInProgress || !catalogReady) {
            return;
        }
        User user = UserSession.getCurrentUser();
        if (user == null || !User.ROLE_STUDENT.equals(user.getRole())) {
            showMessage(getString(R.string.session_expired));
            return;
        }
        String title = text(binding.titleInput.getEditText()).trim();
        String description = text(binding.descriptionInput.getEditText()).trim();
        Category category = findCategory(text(binding.categoryDropdown).trim());
        Location location = findLocation(text(binding.locationDropdown).trim());
        String priority = selectedPriority;

        binding.titleInput.setError(title.length() < 5
                ? getString(R.string.complaint_title_error)
                : title.length() > 100 ? getString(R.string.complaint_title_error) : null);
        binding.categoryInput.setError(category == null
                ? getString(R.string.complaint_category_error)
                : null);
        binding.locationInput.setError(location == null
                ? getString(R.string.complaint_location_error)
                : null);
        binding.priorityError.setText(R.string.complaint_priority_error);
        binding.priorityError.setVisibility(priority == null ? View.VISIBLE : View.GONE);
        binding.descriptionInput.setError(description.length() < 20 || description.length() > 1000
                ? getString(R.string.complaint_description_error)
                : null);
        if (binding.titleInput.getError() != null
                || binding.categoryInput.getError() != null
                || binding.locationInput.getError() != null
                || binding.priorityError.getVisibility() == View.VISIBLE
                || binding.descriptionInput.getError() != null) {
            showMessage(getString(R.string.validation_review));
            return;
        }
        if (photoController.isProcessing() || !photoController.hasPhoto()) {
            photoController.showRequiredError();
            showMessage(getString(R.string.validation_review));
            return;
        }
        photoController.clearError();
        String photoBase64 = photoController.getBase64();

        Complaint complaint = new Complaint();
        complaint.setComplaintId(complaintId);
        complaint.setComplaintReference(complaintReference);
        complaint.setStudentId(user.getUid());
        complaint.setStudentName(user.getName());
        complaint.setTitle(title);
        complaint.setDescription(description);
        complaint.setCategoryId(category.getCategoryId());
        complaint.setLocationId(location.getLocationId());
        complaint.setPriority(priority);
        complaint.setStatus(Complaint.STATUS_SUBMITTED);

        setRequestInProgress(true);
        FirebaseServices.awaitDatabaseConnection().addOnCompleteListener(
                requireActivity(),
                connectionTask -> {
                    if (!isAdded() || binding == null) {
                        return;
                    }
                    if (!connectionTask.isSuccessful()
                            || !Boolean.TRUE.equals(connectionTask.getResult())) {
                        setRequestInProgress(false);
                        showMessage(getString(R.string.offline_submission_blocked));
                        return;
                    }
                    complaintRepository.submitStudentComplaint(
                                    complaint,
                                    getString(R.string.complaint_initial_history),
                                    photoBase64)
                            .addOnCompleteListener(requireActivity(), submitTask -> {
                                if (!isAdded() || binding == null) {
                                    return;
                                }
                                setRequestInProgress(false);
                                if (!submitTask.isSuccessful()) {
                                    showMessage(AuthErrorMessages.fromDatabase(
                                            submitTask.getException()));
                                    return;
                                }
                                Bundle arguments = new Bundle();
                                arguments.putString("complaintId", complaintId);
                                arguments.putString("complaintReference", complaintReference);
                                arguments.putString("complaintTitle", title);
                                arguments.putString("complaintStatus", Complaint.STATUS_SUBMITTED);
                                NavHostFragment.findNavController(this)
                                        .navigate(
                                                R.id.action_reportProblem_to_complaintSubmitted,
                                                arguments);
                            });
                });
    }

    private void setRequestInProgress(boolean inProgress) {
        requestInProgress = inProgress;
        binding.submitComplaintButton.setEnabled(!inProgress);
        binding.submitComplaintButton.setText(inProgress
                ? R.string.complaint_submitting
                : R.string.complaint_submit_action);
    }

    private void showMessage(String message) {
        if (binding == null) {
            return;
        }
        binding.statusMessage.setText(message);
        binding.statusMessage.setVisibility(View.VISIBLE);
    }

    private Category findCategory(String name) {
        for (Category category : categories) {
            if (category.getName().equals(name)) {
                return category;
            }
        }
        return null;
    }

    private Location findLocation(String label) {
        for (Location location : locations) {
            if (locationLabel(location).equals(label)) {
                return location;
            }
        }
        return null;
    }

    private static void setDropdown(MaterialAutoCompleteTextView view, String[] values) {
        view.setAdapter(new ArrayAdapter<>(
                view.getContext(),
                android.R.layout.simple_list_item_1,
                values));
    }

    private static String text(EditText field) {
        return field == null || field.getText() == null ? "" : field.getText().toString();
    }

    private static String text(MaterialAutoCompleteTextView field) {
        return field.getText() == null ? "" : field.getText().toString();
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
    public void onSaveInstanceState(@NonNull Bundle outState) {
        outState.putString(STATE_COMPLAINT_ID, complaintId);
        outState.putString(STATE_REFERENCE, complaintReference);
        if (photoController != null) photoController.saveState(outState);
        super.onSaveInstanceState(outState);
    }

    @Override
    public void onDestroyView() {
        removeCatalogListeners();
        if (photoController != null) photoController.unbind();
        binding = null;
        super.onDestroyView();
    }

    @Override
    public void onDestroy() {
        if (photoController != null) photoController.shutdown();
        super.onDestroy();
    }
}
