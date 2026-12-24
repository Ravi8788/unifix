package com.unifix.fragments;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.fragment.NavHostFragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.database.DataSnapshot;
import com.unifix.R;
import com.unifix.adapters.StaffAdapter;
import com.unifix.databinding.FragmentStaffManagementBinding;
import com.unifix.models.Complaint;
import com.unifix.models.User;
import com.unifix.repositories.ComplaintRepository;
import com.unifix.repositories.StaffRepository;
import com.unifix.services.AuthErrorMessages;
import com.unifix.services.AuthNavigator;
import com.unifix.services.FirebaseServices;
import com.unifix.services.UserSession;
import com.unifix.validation.AuthValidation;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class StaffManagementFragment extends Fragment {
    private FragmentStaffManagementBinding binding;
    private final StaffRepository staffRepository = new StaffRepository();
    private final ComplaintRepository complaintRepository = new ComplaintRepository();
    private StaffAdapter staffAdapter;
    private final List<User> staffDirectory = new ArrayList<>();
    private boolean createInProgress;
    private boolean staffUpdateInProgress;

    public StaffManagementFragment() {
        super(R.layout.fragment_staff_management);
    }

    @Nullable
    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            @Nullable ViewGroup container,
            @Nullable Bundle savedInstanceState
    ) {
        binding = FragmentStaffManagementBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        User currentUser = UserSession.getCurrentUser();
        if (currentUser == null
                || !User.ROLE_ADMIN.equals(currentUser.getRole())
                || !currentUser.getIsActive()) {
            AuthNavigator.openLogin(this, getString(R.string.staff_admin_required));
            return;
        }

        binding.toolbar.getRoot().setTitle(R.string.staff_management_title);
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
        staffAdapter = new StaffAdapter(new StaffAdapter.OnStaffActionListener() {
            @Override
            public void onEdit(@NonNull User staff) {
                showEditStaffDialog(staff);
            }

            @Override
            public void onToggleActive(@NonNull User staff) {
                confirmToggleActive(staff);
            }
        });
        binding.staffList.setLayoutManager(new LinearLayoutManager(requireContext()));
        binding.staffList.setAdapter(staffAdapter);
        binding.staffSearch.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence value, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence value, int start, int before, int count) {
                renderStaffDirectory();
            }

            @Override
            public void afterTextChanged(Editable value) {
            }
        });
        binding.createStaffButton.setOnClickListener(ignored -> createStaff());
        binding.retryStaffListButton.setOnClickListener(ignored -> loadStaff());
        loadStaff();
    }

    private void createStaff() {
        if (createInProgress || binding == null) {
            return;
        }
        String name = text(binding.staffNameInput.getEditText()).trim();
        String email = text(binding.staffEmailInput.getEditText()).trim();
        String phone = text(binding.staffMobileInput.getEditText()).trim();
        String department = text(binding.staffDepartmentInput.getEditText()).trim();
        String specialization = text(binding.staffSpecializationInput.getEditText()).trim();
        String temporaryPassword = text(binding.staffTemporaryPasswordInput.getEditText());

        binding.staffNameInput.setError(AuthValidation.validateName(name));
        binding.staffEmailInput.setError(AuthValidation.validateEmail(email));
        binding.staffMobileInput.setError(AuthValidation.validatePhone(phone));
        binding.staffDepartmentInput.setError(
                AuthValidation.validateRequired(department, "department", 100));
        binding.staffSpecializationInput.setError(
                AuthValidation.validateRequired(specialization, "specialization", 100));
        binding.staffTemporaryPasswordInput.setError(
                AuthValidation.validatePassword(temporaryPassword));
        if (hasValidationErrors()) {
            showMessage(getString(R.string.validation_review));
            return;
        }

        setCreateInProgress(true);
        FirebaseServices.awaitDatabaseConnection()
                .addOnCompleteListener(requireActivity(), connectionTask -> {
                    if (!isAdded() || binding == null) {
                        return;
                    }
                    if (!connectionTask.isSuccessful()
                            || !Boolean.TRUE.equals(connectionTask.getResult())) {
                        setCreateInProgress(false);
                        showMessage(getString(R.string.offline_submission_blocked));
                        return;
                    }
                    staffRepository.createStaff(
                                    requireContext(),
                                    name,
                                    email,
                                    phone,
                                    department,
                                    specialization,
                                    temporaryPassword)
                            .addOnCompleteListener(requireActivity(), createTask -> {
                                if (!isAdded() || binding == null) {
                                    return;
                                }
                                setCreateInProgress(false);
                                if (!createTask.isSuccessful()) {
                                    showCreateError(createTask.getException());
                                    return;
                                }
                                StaffRepository.CreateResult result = createTask.getResult();
                                clearForm();
                                loadStaff();
                                int message = result != null && result.isResetEmailSent()
                                        ? R.string.staff_created_reset_sent
                                        : R.string.staff_created_reset_failed;
                                Snackbar.make(binding.getRoot(), message, Snackbar.LENGTH_LONG).show();
                            });
                });
    }

    private void confirmToggleActive(@NonNull User staff) {
        if (staffUpdateInProgress || binding == null) {
            return;
        }
        boolean activating = !staff.getIsActive();
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(activating
                        ? R.string.staff_activate_action
                        : R.string.staff_deactivate_action)
                .setMessage(activating
                        ? R.string.staff_activate_confirmation
                        : R.string.staff_deactivate_confirmation)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(
                        activating
                                ? R.string.staff_activate_action
                                : R.string.staff_deactivate_action,
                        (dialog, which) -> setStaffActive(staff, activating))
                .show();
    }

    private void setStaffActive(@NonNull User staff, boolean active) {
        if (staffUpdateInProgress || binding == null) {
            return;
        }
        staffUpdateInProgress = true;
        staffAdapter.setPendingUid(staff.getUid());
        FirebaseServices.awaitDatabaseConnection()
                .addOnCompleteListener(requireActivity(), connectionTask -> {
                    if (!isAdded() || binding == null) {
                        return;
                    }
                    if (!connectionTask.isSuccessful()
                            || !Boolean.TRUE.equals(connectionTask.getResult())) {
                        finishStaffUpdate();
                        showListError(getString(R.string.offline_submission_blocked));
                        return;
                    }
                    staffRepository.setStaffActive(staff.getUid(), active)
                            .addOnCompleteListener(requireActivity(), updateTask -> {
                                if (!isAdded() || binding == null) {
                                    return;
                                }
                                finishStaffUpdate();
                                if (!updateTask.isSuccessful()) {
                                    showListError(AuthErrorMessages.fromDatabase(
                                            updateTask.getException()));
                                    return;
                                }
                                Snackbar.make(
                                        binding.getRoot(),
                                        active
                                                ? R.string.staff_activated
                                                : R.string.staff_deactivated,
                                        Snackbar.LENGTH_LONG).show();
                                loadStaff();
                            });
                });
    }

    private void showEditStaffDialog(@NonNull User staff) {
        if (staffUpdateInProgress || binding == null) return;
        LinearLayout form = new LinearLayout(requireContext());
        form.setOrientation(LinearLayout.VERTICAL);
        int padding = getResources().getDimensionPixelSize(R.dimen.space_4);
        form.setPadding(padding, padding, padding, 0);
        TextInputLayout name = editInput(R.string.full_name_label, android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        TextInputLayout phone = editInput(R.string.mobile_label, android.text.InputType.TYPE_CLASS_PHONE);
        TextInputLayout department = editInput(
                R.string.department_label,
                android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        TextInputLayout specialization = editInput(
                R.string.staff_specialization_label,
                android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_WORDS);
        name.getEditText().setText(staff.getName());
        phone.getEditText().setText(staff.getPhone());
        department.getEditText().setText(staff.getDepartment());
        specialization.getEditText().setText(staff.getSpecialization());
        form.addView(name);
        form.addView(phone);
        form.addView(department);
        form.addView(specialization);
        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.staff_edit_action)
                .setView(form)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.save_action, null)
                .create();
        dialog.setOnShowListener(ignored ->
                dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
                        .setOnClickListener(button ->
                                saveStaffEdit(staff, name, phone, department, specialization, dialog)));
        dialog.show();
    }

    private TextInputLayout editInput(int hint, int inputType) {
        TextInputLayout layout = new TextInputLayout(
                requireContext(),
                null,
                com.google.android.material.R.attr.textInputOutlinedStyle);
        layout.setHint(hint);
        layout.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = getResources().getDimensionPixelSize(R.dimen.space_2);
        layout.setLayoutParams(params);
        TextInputEditText editText = new TextInputEditText(requireContext());
        editText.setInputType(inputType);
        editText.setSingleLine(true);
        layout.addView(editText);
        return layout;
    }

    private void saveStaffEdit(
            User staff,
            TextInputLayout name,
            TextInputLayout phone,
            TextInputLayout department,
            TextInputLayout specialization,
            androidx.appcompat.app.AlertDialog dialog
    ) {
        String nameValue = inputText(name).trim();
        String phoneValue = inputText(phone).trim();
        String departmentValue = inputText(department).trim();
        String specializationValue = inputText(specialization).trim();
        name.setError(AuthValidation.validateName(nameValue));
        phone.setError(AuthValidation.validatePhone(phoneValue));
        department.setError(AuthValidation.validateRequired(departmentValue, "department", 100));
        specialization.setError(
                AuthValidation.validateRequired(specializationValue, "specialization", 100));
        if (name.getError() != null
                || phone.getError() != null
                || department.getError() != null
                || specialization.getError() != null) {
            return;
        }
        if (staffUpdateInProgress || binding == null) return;
        staffUpdateInProgress = true;
        staffAdapter.setPendingUid(staff.getUid());
        FirebaseServices.awaitDatabaseConnection().addOnCompleteListener(
                requireActivity(),
                connectionTask -> {
                    if (!isAdded() || binding == null) return;
                    if (!connectionTask.isSuccessful()
                            || !Boolean.TRUE.equals(connectionTask.getResult())) {
                        finishStaffUpdate();
                        showListError(getString(R.string.offline_submission_blocked));
                        return;
                    }
                    staffRepository.updateStaffProfile(
                                    staff.getUid(),
                                    nameValue,
                                    phoneValue,
                                    departmentValue,
                                    specializationValue)
                            .addOnCompleteListener(requireActivity(), task -> {
                                if (!isAdded() || binding == null) return;
                                finishStaffUpdate();
                                if (!task.isSuccessful()) {
                                    showListError(AuthErrorMessages.fromDatabase(task.getException()));
                                    return;
                                }
                                dialog.dismiss();
                                Snackbar.make(
                                        binding.getRoot(),
                                        R.string.staff_profile_saved,
                                        Snackbar.LENGTH_LONG).show();
                                loadStaff();
                            });
                });
    }

    private void loadStaff() {
        if (binding == null) {
            return;
        }
        binding.staffListProgress.setVisibility(View.VISIBLE);
        binding.retryStaffListButton.setVisibility(View.GONE);
        binding.staffListMessage.setVisibility(View.GONE);
        staffRepository.getStaff().addOnCompleteListener(requireActivity(), task -> {
            if (!isAdded() || binding == null) {
                return;
            }
            binding.staffListProgress.setVisibility(View.GONE);
            if (!task.isSuccessful() || task.getResult() == null) {
                showListError(AuthErrorMessages.fromDatabase(task.getException()));
                return;
            }
            List<User> staff = new ArrayList<>();
            for (DataSnapshot snapshot : task.getResult().getChildren()) {
                User user = snapshot.getValue(User.class);
                if (user != null && User.ROLE_STAFF.equals(user.getRole())) {
                    staff.add(user);
                }
            }
            staff.sort(Comparator.comparing(User::getName, String.CASE_INSENSITIVE_ORDER));
            loadStaffWorkloads(staff);
        });
    }

    private void loadStaffWorkloads(List<User> staff) {
        complaintRepository.getAllAdminComplaints().addOnCompleteListener(
                requireActivity(),
                task -> {
                    if (!isAdded() || binding == null) return;
                    staffDirectory.clear();
                    staffDirectory.addAll(staff);
                    if (!task.isSuccessful() || task.getResult() == null) {
                        staffAdapter.setWorkloads(null);
                        renderStaffDirectory();
                        showListError(AuthErrorMessages.fromDatabase(task.getException()));
                        return;
                    }
                    Map<String, int[]> workloads = new HashMap<>();
                    for (DataSnapshot child : task.getResult().getChildren()) {
                        Complaint complaint = child.getValue(Complaint.class);
                        if (complaint == null || complaint.getAssignedStaffId() == null) continue;
                        int[] counts = workloads.computeIfAbsent(
                                complaint.getAssignedStaffId(),
                                ignored -> new int[2]);
                        if (Complaint.STATUS_ASSIGNED.equals(complaint.getStatus())
                                || Complaint.STATUS_IN_PROGRESS.equals(complaint.getStatus())) {
                            counts[0]++;
                        } else if (Complaint.STATUS_RESOLVED.equals(complaint.getStatus())
                                || Complaint.STATUS_CLOSED.equals(complaint.getStatus())) {
                            counts[1]++;
                        }
                    }
                    staffAdapter.setWorkloads(workloads);
                    renderStaffDirectory();
                    binding.retryStaffListButton.setVisibility(View.GONE);
                });
    }

    private void renderStaffDirectory() {
        if (binding == null || staffAdapter == null) return;
        String query = binding.staffSearch.getText() == null
                ? ""
                : binding.staffSearch.getText().toString().trim().toLowerCase(Locale.ROOT);
        List<User> visible = new ArrayList<>();
        for (User staff : staffDirectory) {
            String name = staff.getName() == null
                    ? ""
                    : staff.getName().toLowerCase(Locale.ROOT);
            String email = staff.getEmail() == null
                    ? ""
                    : staff.getEmail().toLowerCase(Locale.ROOT);
            String department = staff.getDepartment() == null
                    ? ""
                    : staff.getDepartment().toLowerCase(Locale.ROOT);
            if (query.isEmpty()
                    || name.contains(query)
                    || email.contains(query)
                    || department.contains(query)) {
                visible.add(staff);
            }
        }
        staffAdapter.submitList(visible);
        if (visible.isEmpty()) {
            binding.staffListMessage.setText(
                    staffDirectory.isEmpty()
                            ? R.string.staff_list_empty
                            : R.string.staff_no_matches);
            binding.staffListMessage.setVisibility(View.VISIBLE);
        } else {
            binding.staffListMessage.setVisibility(View.GONE);
        }
    }

    private boolean hasValidationErrors() {
        return binding.staffNameInput.getError() != null
                || binding.staffEmailInput.getError() != null
                || binding.staffMobileInput.getError() != null
                || binding.staffDepartmentInput.getError() != null
                || binding.staffSpecializationInput.getError() != null
                || binding.staffTemporaryPasswordInput.getError() != null;
    }

    private void showCreateError(Exception exception) {
        if (exception instanceof StaffRepository.ProvisioningException) {
            showMessage(getString(R.string.staff_rollback_failed));
        } else if (exception instanceof StaffRepository.OfflineException) {
            showMessage(getString(R.string.offline_submission_blocked));
        } else if (exception instanceof FirebaseAuthException) {
            showMessage(AuthErrorMessages.fromAuth(exception));
        } else {
            showMessage(AuthErrorMessages.fromDatabase(exception));
        }
    }

    private void showListError(String message) {
        if (binding == null) {
            return;
        }
        binding.staffListMessage.setText(message);
        binding.staffListMessage.setVisibility(View.VISIBLE);
        binding.retryStaffListButton.setVisibility(View.VISIBLE);
    }

    private void setCreateInProgress(boolean inProgress) {
        createInProgress = inProgress;
        binding.createStaffButton.setEnabled(!inProgress);
        binding.createStaffProgress.setVisibility(inProgress ? View.VISIBLE : View.GONE);
        binding.createStaffButton.setText(
                inProgress ? R.string.staff_creating : R.string.staff_create_action);
    }

    private void finishStaffUpdate() {
        staffUpdateInProgress = false;
        staffAdapter.setPendingUid(null);
    }

    private static String inputText(TextInputLayout layout) {
        return layout.getEditText() == null || layout.getEditText().getText() == null
                ? ""
                : layout.getEditText().getText().toString();
    }

    private void clearForm() {
        binding.staffNameInput.getEditText().setText("");
        binding.staffEmailInput.getEditText().setText("");
        binding.staffMobileInput.getEditText().setText("");
        binding.staffDepartmentInput.getEditText().setText("");
        binding.staffSpecializationInput.getEditText().setText("");
        binding.staffTemporaryPasswordInput.getEditText().setText("");
        binding.statusMessage.setVisibility(View.GONE);
    }

    private void showMessage(String message) {
        binding.statusMessage.setText(message);
        binding.statusMessage.setVisibility(View.VISIBLE);
    }

    private static String text(EditText field) {
        return field == null || field.getText() == null ? "" : field.getText().toString();
    }

    @Override
    public void onDestroyView() {
        if (binding != null) {
            binding.staffList.setAdapter(null);
        }
        staffAdapter = null;
        binding = null;
        super.onDestroyView();
    }
}
